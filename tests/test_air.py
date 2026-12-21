import gzip
import unittest
from tools import air


class AirTest(unittest.TestCase):
    def test_slot_and_repeats(self):
        xml = '''<tv><channel id="a"><display-name>TRT Spor HD</display-name></channel>
        <programme start="20261218200000 +0300" stop="20261218220000 +0300" channel="a">
        <title>Bursaspor - Ümraniyespor</title></programme></tv>'''
        def rows(raw, now=1797613200):
            return list(air.parse(gzip.compress(raw.encode()),'Turkey',now))
        self.assertEqual(rows(xml),[[1797613200000,1797620400000,'TRT Spor','Turkey','Bursaspor - Ümraniyespor']])
        self.assertFalse(rows(xml,1797620400))
        self.assertFalse(rows(xml,1797613199))
        early=gzip.compress(xml.replace(' - ',' contre ').encode())
        self.assertTrue(list(air.parse(early,'Turkey',1797611400,lookahead=1800)))
        self.assertFalse(list(air.parse(early,'Turkey',1797611399,lookahead=1800)))
        self.assertFalse(rows(xml.replace('</title>', ' (Tekrar)</title>')))
        self.assertFalse(rows(xml.replace('</title>', ' Highlights</title>')))

        self.assertEqual(rows(xml.replace('Bursaspor - Ümraniyespor','A / B'))[0][-1],'A / B')
        self.assertEqual(rows(xml.replace('Bursaspor - Ümraniyespor','A x B - Ao Vivo'))[0][-1],'A x B')
        self.assertFalse(rows(xml.replace('Bursaspor','VT - Bursaspor')))

    def test_subtitle_identity_and_replay(self):
        xml = """<tv><channel id="sports.2.tr"><display-name>Sports</display-name></channel>
        <programme start="20261218200000 +0300" stop="20261218220000 +0300" channel="sports.2.tr">
        <title>Live football</title><sub-title>Team One vs Team Two</sub-title></programme></tv>"""
        def parse(raw):
            return list(air.parse(gzip.compress(raw.encode()),'Turkey',1797613200,with_id=True))
        self.assertEqual(parse(xml)[0][-2:],['Team One vs Team Two','sports.2.tr'])
        self.assertFalse(parse(xml.replace('</programme>','<previously-shown/></programme>')))

    def test_timezones_titles_and_description(self):
        def parse(body):
            xml = f'''<tv><channel id="test"><display-name>Channel</display-name></channel>
            <programme channel="test" start="202612182000 +03:00" stop="20261218190000Z">
            {body}</programme></tv>'''
            return list(air.parse(gzip.compress(xml.encode()),'Turkey',1797613200))
        for sep in ('—',' @ ',' v.s. ',' karşısında '):
            title = 'Harbour'+sep+'Valley'
            self.assertEqual(parse(f'<title>{title}</title>')[0][-1],title)
        self.assertTrue(parse('<title>Football</title><desc>North vs East</desc>'))
        self.assertFalse(parse('<title>Football</title><desc>Replay North vs East</desc>'))
        self.assertFalse(parse('<title>News</title><desc>North vs East</desc>'))

    def test_additional_guide(self):
        page = ('data-copy="https://www.open-epg.com/files/turkey.xml.gz" '
                'data-copy="https://www.open-epg.com/files/../other.xml.gz" '
                'data-copy="https://test.example/files/unknown.xml.gz"')
        self.assertEqual(air.guide_list(page),{'turkey':'Turkey'})
        xml = '''<tv><channel id="a"><display-name>Test</display-name></channel>
        <programme start="20261218200000 +0300" stop="20261218220000 +0300" channel="a">
        <title>Test 19. HAFTA North - East - CANLI</title></programme></tv>'''
        self.assertEqual(list(air.parse(gzip.compress(xml.encode()),'Turkey',1797613200))[0][4],'North - East')
        with self.assertRaises(ValueError):
            list(air.elements(gzip.compress(xml.encode()),16))
        with self.assertRaises(ValueError):
            list(air.elements(gzip.compress(b'<!ENTITY x "bad">'),100))

    def test_cached_guide_rolls_forward(self):
        from pathlib import Path
        from tempfile import TemporaryDirectory
        from unittest.mock import patch
        xml = '''<tv><channel id="test.tr"><display-name>Test.tr</display-name></channel>
        <programme start="20261218200000 +0300" stop="20261218220000 +0300" channel="test.tr">
        <title>North - East</title></programme></tv>'''
        with TemporaryDirectory() as folder, patch.object(air,'CACHE',Path(folder)), \
                patch.object(air,'read',return_value=('',gzip.compress(xml.encode()))) as read, \
                patch.object(air.time,'time',return_value=1797609600) as now:
            import os
            self.assertEqual(air.supplemental(('turkey','Turkey')),[])
            os.utime(Path(folder)/'turkey.json',(1797609600,1797609600))
            now.return_value=1797613200
            self.assertEqual(air.supplemental(('turkey','Turkey'))[0][2],'Test')
            now.return_value=1797620400
            self.assertFalse(air.supplemental(('turkey','Turkey')))
            self.assertEqual(read.call_count,1)

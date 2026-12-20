import html
import json
import unittest
from unittest.mock import patch
from tools import football_hd as hd, streams


class FootballHD(unittest.TestCase):
    def test_reviewed_sources(self):
        urls = hd.BASE.read_text().splitlines()[2::2]
        self.assertEqual(len(urls), len(set(urls)))
        self.assertTrue(all(hd.stable(u) for u in urls))
        self.assertGreater(len(urls), 30)

    def test_matching_replacement_only(self):
        old = '#EXTINF:-1 tvg-id="Test.it",Test\nhttps://tv.example/live.m3u8\n'
        u = 'https://tv.example/new.m3u8'
        valid = dict(channel='Test.it', url=u)
        records = [valid, valid, dict(valid, channel='Test.de', url=u+'2.m3u8'),
                   dict(valid, url=u+'?key=secret'), dict(valid, url=u.replace('tv.', 'other.')),
                   dict(valid, url='https://tv.example/eyJsecret/index.m3u8'),
                   dict(valid, url='https://tv.example/ref.m3u8', referrer='protected')]
        self.assertEqual(list(hd.replacements(old, records)), [old.replace('live.', 'new.')])

    def test_match_window(self):
        url = 'https://wdr-event.ard-mcdn.de/sports/live.m3u8'
        item = dict(isGeoBlocked=False, meta={'title':'DFB-Pokal: Nord gegen Süd'},
                    live={'availFromDateTime':'2026-01-01T00:00:00Z'},
                    streams=[{'media':[{'url':url}]}])
        def events(time=1767225700):
            page = 'data-v="'+html.escape(json.dumps({'mc':item}))+'"'
            return list(hd.sportschau(page, time))
        self.assertEqual(events(), ['#EXTINF:-1,Nord vs Süd\n'+url+'\n'])
        self.assertFalse(events(1767225500))
        self.assertFalse(events(1767245700))
        item['isGeoBlocked'] = True
        self.assertFalse(events())
        item['isGeoBlocked'] = False
        for prefix in ('Handball', 'Bundesliga-Highlights', 'Live hören: Bundesliga'):
            item['meta']['title'] = prefix+': Nord gegen Süd'
            self.assertFalse(events())

    def test_missing_or_incorrect_size(self):
        url = 'https://media.example/live.m3u8'
        for declared, actual in [(0,1080), (2160,720), (720,1440)]:
            rows = [dict(candidates={url:'Channel'})]
            def mock_probe(url,stats):
                stats['height'] = declared
                return True, []
            with patch.object(streams,'profile',return_value=(actual,50)), patch.object(streams,'probe',side_effect=mock_probe):
                streams.verify(rows)
            self.assertEqual(rows[0]['checked'][0]['height'], actual)
            self.assertEqual(rows[0]['checked'][0]['fps'], 50)

    def test_measure_not_label(self):
        urls = ['https://tv.example/'+str(h)+'.m3u8' for h in [0,720,1080,1440,2160]]
        candidates = dict.fromkeys(urls, '4K')
        rows = [dict(candidates=candidates,hdCandidates=urls),
                dict(candidates={urls[-1]:'Other fixture'})]
        with patch.object(streams, 'profile',side_effect=lambda u:(int(u.split('/')[-1].split('.')[0]),50)):
            streams.verify(rows)
        self.assertEqual({r['height'] for r in rows[0]['checked']},{1080,1440})
        self.assertEqual(rows[1],{'checked':[]})
        self.assertEqual(set(rows[0]),{'checked'})

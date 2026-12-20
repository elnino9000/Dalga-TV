from unittest import TestCase
from unittest.mock import patch
import tempfile
from tools import picture, streams


class PictureTests(TestCase):
    def test_two_distinct_teams_and_score(self):
        row = dict(home="North Bridge",away="East Lake")
        self.assertTrue(picture.scoreboard(row,"NOR 2-0 EAS"))
        self.assertTrue(picture.scoreboard(row,"NBR 2-0 ELA"))
        self.assertFalse(picture.scoreboard(row,"NOR 2-0 NOR"))
        self.assertFalse(picture.scoreboard(row,"NOR EAS"))
        row['away']="North Park"
        self.assertFalse(picture.scoreboard(row,"NOR 2-0 NOR"))

    def test_sample_key_and_missing_picture(self):
        url='https://media.example/master.m3u8'
        row=dict(checked=[dict(url=url,height=2160)], picture={url:'teams'})
        with tempfile.TemporaryDirectory() as folder:
            picture.scan([row],folder)
            self.assertNotIn('picture',row)
            picture.sample_path(folder,url,2160).write_bytes(b'sample')
            with patch.object(picture,'evidence',return_value='pitch'):
                picture.scan([row],folder)
            self.assertEqual(row['picture'],{url:'pitch'})

    def test_regional_uhd_uses_http_measurement(self):
        url='http://media.example/uhd.m3u8'
        row=dict(candidates={url:'Sport UHD'},hdCandidates=[url])
        with patch.object(streams,'inspect_http',return_value=dict(height=2160,fps=50)):
            streams.verify([row],diagnostics=True)
        self.assertEqual(row["scan"],dict(candidates=1,ambiguous=0,failed=0,invalid=0))
        self.assertEqual(row['checked'][0]['height'],2160)

    def test_coverage_and_duplicate_samples(self):
        row=dict(videoHeights={'a':2160,'b':2160,'c':1080})
        with tempfile.TemporaryDirectory() as folder:
            for link,h in row['videoHeights'].items():
                picture.sample_path(folder,link,h).write_bytes(b'v'*65536)
            with patch.object(picture,'evidence',return_value='pitch'):
                picture.scan([row],folder)
        totals=picture.report([row,{},dict(routes={'x':'y'}),dict(videoHeights={'d':720})])
        self.assertEqual(totals,dict(fixtures=4,no_candidate=1,unmeasured=1,
            below_hd=1,full_hd=1,uhd=1,pitch_or_teams=1,same_sample=1))

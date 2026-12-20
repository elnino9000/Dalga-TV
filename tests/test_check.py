import unittest,json
from unittest.mock import patch
from tools import check
class TestCheck(unittest.TestCase):
    def test_repair(self):
        bad='https://tv.example/bad.m3u8'
        fresh='https://tv.example/tv/master.m3u8'
        page='https://tv.example/live'
        data={bad:b'<html>404</html>',page:f'<video src="{fresh}">'.encode(),fresh:b'#EXTM3U\n#EXT-X-STREAM-INF:RESOLUTION=1280x720\n720.m3u8','https://tv.example/tv/720.m3u8':b'#EXTM3U\n#EXTINF:4,\nsample.ts','https://tv.example/tv/sample.ts':(b'G'+b'0'*187)*6}
        with patch.object(check,'read',side_effect=lambda url,*args:(url,data[url])):
            result=check.update(dict(page=page,name='TV',category='Genel',urls=[bad]))
            self.assertEqual(result['urls'][0],fresh)
            self.assertEqual(result['reachable'],2)
            stats={}
            self.assertTrue(check.probe(fresh,stats=stats)[0])
            self.assertEqual(stats,{'height':720})
            data['https://tv.example/tv/sample.ts']=b'not a video'
            self.assertFalse(check.probe(fresh)[0])
    def test_separate_audio(self):
        base='https://tv.example/'
        data={'master.m3u8':b'#EXTM3U\n#EXT-X-STREAM-INF:RESOLUTION=1280x720\nsd.m3u8\n#EXT-X-STREAM-INF:RESOLUTION=2560x1440,AUDIO="tr"\nhd.m3u8',
              'hd.m3u8':b'#EXTM3U\n#EXTINF:4,\nvideo.ts','video.ts':(b'G'+b'0'*187)*6}
        stats={}
        with patch.object(check,'read',side_effect=lambda url,*args:(url,data[url[len(base):]])):
            self.assertEqual(check.probe(base+'master.m3u8',stats=stats),(True,[base+'sd.m3u8']))
        self.assertEqual(stats,{'height':1440})

    def test_safety(self):
        self.assertFalse(check.stable('https://example.org/channel.m3u8?token=temporary'))
        with self.assertRaises(ValueError):check.safe("https://127.0.0.1/file")
    def test_inventory(self):
        for row in json.loads(check.Path('channels.json').read_text()):
            self.assertTrue(1<=len(row['urls'])<=4)
            self.assertEqual(len(set(row['urls'])),len(row['urls']))
            for url in row['urls']:
                self.assertTrue(url.startswith('https://') and check.stable(url))

class TestMatchStreams(unittest.TestCase):
    def test_unique_media(self):
        from tools import streams
        a,b,c=['https://sample.example/'+k+'.m3u8' for k in 'abc']
        rows=[{'candidates':{a:'Channel',b:'Shared',c:'Offline'}},{'candidates':{b:'Shared'}}]
        with patch.object(streams,'profile',return_value=(0,0)), patch.object(streams,'probe',side_effect=lambda url,**kw:(url==a,[])):
            streams.verify(rows)
        self.assertEqual(rows,[{'checked':[{'name':'Channel','url':a}]},{'checked':[]}])

class TestArchive(unittest.TestCase):
    def test_retention_and_ephemeral_urls(self):
        from tools.archive import merge, TTL
        meta='#EXTINF:-1 tvg-id="Sport.es" group-title="Sports",Sport\n'
        url='https://tv.example/live.m3u8'
        data=merge('',[meta+url+'\n'+meta+url+'?token=transient'],100)
        self.assertEqual(data.count(url),1)
        self.assertEqual(merge(data,[],101),data)
        self.assertNotIn(url,merge(data,[],100+TTL))

class TestHD(unittest.TestCase):
    def test_rank(self):
        from tools.tv import rank
        links=['https://test.example/%d.m3u8'%h for h in (720,576,1080,2160,1440)]
        values=dict(zip(links,[(720,60),(576,50),(1080,25),(2160,25),(1440,50)]))
        self.assertEqual(rank({},links,values.get)['heights'],[2160,1440,1080,720])
        self.assertEqual(rank({},links[:2],values.get)['heights'],[720,0])

    def test_actual_height(self):
        from tools import tv
        data={'master':b'#EXTM3U\n#EXT-X-STREAM-INF:RESOLUTION=3840x2160\nhigh\n#EXT-X-STREAM-INF:RESOLUTION=1280x720\nlow',
              'low':b'#EXTM3U\n#EXT-X-MEDIA-SEQUENCE:1\n#EXTINF:4,\nsample.ts','sample.ts':b'video'}
        with patch.object(tv,'read',side_effect=lambda u,*a:(u,data[u.split('/')[-1]])),patch.object(tv,'frame',return_value=(720,50)):
            self.assertEqual(tv.measure('https://test.example/master'),720)

    def test_same_height_high_fps(self):
        from tools.tv import rank
        links=['https://test.example/%d.m3u8'%i for i in range(4)]
        data=dict(zip(links,[(1080,25),(720,60),(1080,50),(1440,25)]))
        self.assertEqual(rank({},links,data.get)['urls'],[links[3],links[2],links[0],links[1]])

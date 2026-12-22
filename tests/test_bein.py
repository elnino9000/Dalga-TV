import unittest
from unittest.mock import patch
from tools import bein


class TestBein(unittest.TestCase):
    def test_delivery_origin_uses_verified_video_only(self):
        parts=['https://edge.example/a.ts?key=private','https://edge.example/b.ts']
        with patch.object(bein,'read',side_effect=[('',b'a'*10000),('',b'b'*10000)]), patch.object(bein,'measure',return_value=(1920,1080,25)):
            row=bein.sample_variant('https://master.example/main.m3u8',(parts,None,None),bein.time.monotonic())
        self.assertEqual('https://edge.example',row['deliveryOrigin'])
        self.assertNotIn('private',str(row))

    def test_name_variants(self):
        for name in ["TR B.e.İ.N Sporst 01 UHD","BİEN Sports 1 Türkiye","TR bein spor 1 50 fps","beIN Sport 1 TR (7/24)","TR bein sprts 1","🇹🇷 BeIN 1"]:
            self.assertTrue(bein.tr_one(name),name)
        for name in ["TR bein 11","TR bein sports 2","beIN 1 France","beIN Sports 1 MAX TR","beIN Sports 1","TR beIN 1 FR"]:
            self.assertFalse(bein.tr_one(name),name)

    def test_highest_variant(self):
        base='https://tv.example/'
        layers=[(1080,60,8000000),(2160,25,7000000),(2160,50,5000000),(2160,50,6000000)]
        master='#EXTM3U\n'+''.join(f'#EXT-X-STREAM-INF:RESOLUTION=3840x{h},FRAME-RATE={fps},BANDWIDTH={rate}\n{i}.m3u8\n' for i,(h,fps,rate) in enumerate(layers))
        def read(url,limit):
            if url.endswith('master.m3u8'):
                return url,master.encode()
            self.assertEqual(url,base+'3.m3u8')
            return url,b'#EXTM3U\n#EXTINF:4,\na.ts\n#EXTINF:4,\nb.ts'
        with patch.object(bein,'read',side_effect=read):
            self.assertEqual(bein.playlist(base+'master.m3u8')[0][0],base+'a.ts')

    def test_region(self):
        text = '\n'.join('#EXTINF:-1 '+meta+'\nhttps://tv.example/'+str(i)+'.m3u8' for i,meta in enumerate([
            'tvg-id="beINSPORTS1.tr",beIN Sports 1 HD',
            'tvg-id="beINSPORTS1.fr",beIN Sports 1 TR',
            ',beIN SPORTS XTRA',',beIN Sports 2 TR',',beIN Sports 1 TR FHD',',beIN Sports 1','tvg-country="FR",beIN Sports 1 TR']))
        self.assertEqual(list(bein.discover(text)),['https://tv.example/0.m3u8','https://tv.example/4.m3u8'])

    def test_separate_audio(self):
        base='https://tv.example/'
        bodies={'master.m3u8':b'#EXTM3U\n#EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="a",URI="audio.m3u8"\n#EXT-X-STREAM-INF:RESOLUTION=1920x1080,AUDIO="a"\nvideo.m3u8',
                'video.m3u8':b'#EXTM3U\n#EXTINF:5,\none.ts\n#EXTINF:5,\ntwo.ts'}
        with patch.object(bein,'read',side_effect=lambda url,n:(url,bodies[url[len(base):]])):
            self.assertEqual(bein.playlist(base+'master.m3u8')[2],base+'audio.m3u8')
        video=[dict(codec_type='video',width=1920,height=1080,r_frame_rate='50/1')]
        with patch.object(bein,'streams',side_effect=[video,[dict(codec_type='audio')],video]):
            self.assertEqual(bein.measure(b'v',b'a'),(1920,1080,50))
            with self.assertRaises(ValueError):
                bein.measure(b'v')

    def test_recovery(self):
        r=bein.update({},dict(height=1080,score=90),1)
        for t in (900,910,1800,2700):
            r=bein.update(r,{},t)
        self.assertEqual(r['failures'],3)
        self.assertEqual(bein.update(r,dict(height=1080,score=92),3600)['failures'],0)

    def test_reject_static_and_low(self):
        with patch.object(bein,'variants',return_value=[(['first','last'],None,None)]),patch.object(bein,'read',return_value=('',b'a'*10000)),patch.object(bein,'measure',side_effect=[(1920,1080,50),(1280,720,50)]):
            self.assertEqual(bein.inspect('first'),{})
            self.assertEqual(bein.inspect('second'),{})

    def test_labels(self):
        names=['group-title="Türkiye | Spor",beIN Sport 1 HD','tvg-country="TR",beIN Sports 1',' ,TR | beIN Sports 1 50 FPS',',beIN Sports 10 TR',',beIN Sports 1 MAX TR']
        data='\n'.join('#EXTINF:-1 '+s+'\nhttps://tv.example/'+str(i)+'.m3u8' for i,s in enumerate(names))
        self.assertEqual(list(bein.discover(data)),['https://tv.example/'+str(i)+'.m3u8' for i in range(3)])

    def test_priority(self):
        urls={'https://tv.example/'+str(i)+'.m3u8' for i in range(130)}
        top='https://tv.example/129.m3u8'
        hints={}
        list(bein.discover('#EXTINF:-1,TR beIN Sports 1 UHD\n'+top,hints))
        old={'https://tv.example/1.m3u8':dict(height=1080,fps=50)}
        result=bein.ordered(urls,old,hints,0)
        self.assertEqual(result[:2],[top,*old])
        self.assertEqual(len(result),130)

    def test_retry_variants(self):
        master=b'#EXTM3U\n#EXT-X-STREAM-INF:RESOLUTION=1920x1080\n# comment\nlo.m3u8\n#EXT-X-STREAM-INF:RESOLUTION=3840x2160\nhi.m3u8'
        for failure,expected in [('playlist',1080),('media',1080),('label',2160),('none',2160)]:
            seen=[]
            def read(url,n):
                name=url.split('/')[-1]
                seen.append(name)
                if name=='master.m3u8':
                    return url,master
                if (name=='hi.m3u8' and failure=='playlist') or (name=='hi2' and failure=='media'):
                    raise TimeoutError()
                if name.endswith('.m3u8'):
                    return url,('#EXTM3U\n#EXTINF:3,\n'+name[:2]+'1\n#EXTINF:3,\n'+name[:2]+'2').encode()
                return url,name.encode()*4000
            def measure(data,audio):
                return (3840,2160,50) if data.startswith(b'hi')!=(failure=='label') else (1920,1080,50)
            with patch.object(bein,'read',side_effect=read),patch.object(bein,'measure',side_effect=measure):
                result=bein.inspect('https://tv.example/master.m3u8')
            self.assertEqual(seen[1],'hi.m3u8')
            self.assertEqual(result['height'],expected)

    def test_late_segment(self):
        def read(url,n):
            if url=='c':
                raise TimeoutError()
            return url,url.encode()*9000
        with patch.object(bein,'read',side_effect=read),patch.object(bein,'measure',return_value=(1920,1080,50)):
            self.assertEqual(bein.sample_variant('test',(['a','b','c'],None,None),0)['height'],1080)

    def test_recent_retry(self):
        calls=[]
        def inspect(url):
            calls.append(url)
            return dict(height=2160) if url=='recent' and calls.count(url)>1 else {}
        with patch.object(bein,'inspect',side_effect=inspect):
            result=bein.verify(['recent','new','expired'],{'recent':dict(lastOK=9999),'expired':dict(lastOK=1)},10000)
        self.assertEqual(result['recent']['height'],2160)
        self.assertEqual(len(calls),4)

    def test_rotation(self):
        pool={'https://a.example/'+str(i) for i in range(90)}|{'https://b.example/live'}
        a=bein.select(pool,0)
        self.assertEqual(set(a),pool)
        self.assertIn('https://b.example/live',a[:2])
        self.assertNotEqual(a,bein.select(pool,900))

    def test_mirrors(self):
        rows=[dict(height=1080,failures=0,url=str(i),samples=list(pair),discovered=True,matchOnly=i!=0)
              for i,pair in enumerate(['ab','cd','bc','ef'])]
        bein.group_mirrors(rows)
        self.assertEqual(len({r['group'] for r in rows}),2)
        self.assertFalse(rows[1]['matchOnly'])
        self.assertNotEqual(rows[0]['group'],rows[-1]['group'])

    def test_dynamic_catalogs(self):
        from tools import catalog_discovery as discovery
        repo = dict(full_name='sports/sample',private=False)
        self.assertTrue(discovery.feed(repo,'tr/list.m3u'))
        self.assertIsNone(discovery.feed(dict(repo,private=True),'list.m3u'))
        for name in ('../list.m3u','a.m3u?token=x','a.py','a//list.m3u'):
            self.assertIsNone(discovery.feed(repo,name))
        previous={'old':1,'offline':5,'active':2}
        observed={'old':set(),'offline':set(),'active':{'a'},'same':{'a'},'fixed':{'b'},'fresh':{'c'}}
        self.assertEqual(discovery.choose(previous,observed,{'b'},8),{'active':8,'offline':5,'fresh':8})

    def test_public_repository_fallback(self):
        from tools import catalog_discovery as discovery
        def mock_api(endpoint):
            if endpoint.startswith('search/code'):
                return {}
            if endpoint.startswith('search/repositories'):
                return {'items':[dict(private=False,full_name='test/test')]}
            return {'tree':[dict(path='sample.m3u',size=1234,type='blob')]}
        with patch.object(discovery,'api',side_effect=mock_api):
            self.assertEqual(len(discovery.search(0)),1)

    def test_plain_public_media(self):
        url="http://media.example:8080/live.m3u8"
        self.assertEqual(list(bein.discover("#EXTINF:-1,beIN Sports 1 TR\n"+url)),[url])
        with self.assertRaises(ValueError):
            bein.validate("http://127.0.0.1/live.m3u8")
        with self.assertRaises(ValueError):
            bein.validate("http://user:pass@media.example/live.m3u8")

    def test_short_numbered_channel(self):
        text='\n'.join('#EXTINF:-1,'+title+'\nhttp://media.example/'+str(i)+'.m3u8'
                       for i,title in enumerate(['beIN 1 TR','TR beIN 01 HD','beIN 11 TR','beIN 1 FR','beIN 1']))
        self.assertEqual(list(bein.discover(text)),['http://media.example/0.m3u8','http://media.example/1.m3u8'])

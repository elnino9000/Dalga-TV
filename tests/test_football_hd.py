import html
import json
import unittest
from unittest.mock import patch
from tools import football_hd as hd, streams


class FootballHD(unittest.TestCase):
    def test_regional(self):
        c = dict(id='Example.es', name='Example', country='ES', categories=['sports'],
                 alt_names=['Ejemplo', 'Bad\n#EXTINF:1'])
        r = dict(channel=c['id'], url='https://tv.example/master.m3u8')
        rows = list(hd.regional([c], [r, r, dict(r, url=r['url']+'?token=a'),
                    dict(r, url='https://tv.example/live/user/pass/9.m3u8'),
                    dict(r, url='https://tv.example/2.m3u8', user_agent='special')]))
        self.assertEqual(len(rows), 2)
        self.assertIn('Ejemplo', rows[1])
        hinted = list(hd.regional([c],[dict(r,feed="A",quality="720p")],
                      [dict(channel=c['id'],id="A",format="2160p",name="Main",alt_names=["Sport Extra"]),
                       dict(channel=c['id'],id="B",name="Wrong Sport")]))
        self.assertEqual(len(hinted), 3)
        self.assertIn('Sport Extra',hinted[-1])
        self.assertIn('scan-height="2160"',hinted[0])
        for item in [dict(c, closed='2024'), dict(c, country='DE'), dict(c, is_nsfw=True)]:
            self.assertFalse(list(hd.regional([item], [r])))

    def test_unlabelled_hd_after_720(self):
        from tools import tv
        master = (b'#EXTM3U\n#EXT-X-STREAM-INF:RESOLUTION=1280x720\nlow.m3u8\n'
                  b'#EXT-X-STREAM-INF:BANDWIDTH=8000000\nhigh.m3u8\n')
        def read(url, *args):
            if url.endswith('master.m3u8'):
                return url, master
            if url.endswith('.ts'):
                return url, b'1080' if 'high' in url else b'720'
            return url, b'#EXTM3U\n#EXT-X-MEDIA-SEQUENCE:1\n#EXTINF:4,\n'+url.encode()+b'.ts\n'
        with patch.object(tv, 'read', read), patch.object(tv, 'frame', lambda data:(int(data),50)):
            self.assertEqual(streams.profile('https://tv.example/master.m3u8'), (1080,50))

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

    def test_video_after_failed_precheck(self):
        url='https://tv.example/master.m3u8'
        rows=[dict(candidates={url:'Live'})]
        with patch.object(streams,'profile',return_value=(1080,50)), patch.object(streams,'probe',return_value=(False,[])):
            streams.verify(rows)
        self.assertEqual(rows[0]['checked'][0]['height'],1080)

    def test_late_variant(self):
        from tools import tv
        master='#EXTM3U\n'+''.join(f'#EXT-X-STREAM-INF:BANDWIDTH={9000000-i},RESOLUTION=1920x1080\n# hint\n{i}.m3u8\n' for i in range(14))
        def read(url,*args):
            if url.endswith('master.m3u8'):return url,master.encode()
            if url.endswith('.ts'):return url,b'2160' if '13.m3u8' in url else b'720'
            return url,b'#EXTM3U\n#EXT-X-MEDIA-SEQUENCE:1\n#EXTINF:4,\n'+url.encode()+b'.ts\n'
        with patch.object(tv,'read',read),patch.object(tv,'frame',lambda data:(int(data),50)):
            self.assertEqual(streams.profile('https://tv.example/master.m3u8'),(2160,50))

    def test_combined_quality(self):
        self.assertEqual(streams.quality_hint('720p / Full HD / 4K'),2160)
        self.assertEqual(streams.quality_hint('UHD 4320p60'),4320)
        self.assertLess(streams.priority(0),streams.priority(900))

    def test_retry_stale_measurement(self):
        u='https://tv.example/master.m3u8'
        rows=[dict(candidates={u:'720p / 4K'},hdCandidates=[u])]
        with patch.object(streams,'profile',side_effect=[OSError(),(2160,50)]):
            streams.verify(rows,{u:720})
        self.assertEqual(rows[0]['checked'][0]['height'],2160)

    def test_retry_unknown_link_and_keep_best(self):
        url='https://tv.example/live.m3u8'
        for initial,second,want in [(0,1080,1080),(720,0,720),(720,2160,2160)]:
            rows=[dict(candidates={url:'channel' if initial==0 else 'Full HD'})]
            with patch.object(streams,'profile',side_effect=[(initial,50),(second,50)]), patch.object(streams,'probe',return_value=(True,[])):
                streams.verify(rows)
            self.assertEqual(rows[0]['checked'][0]['height'],want)

    def test_late_retry(self):
        urls = [f'https://tv.example/{i}.m3u8' for i in range(75)]
        rows = [dict(candidates=dict.fromkeys(urls,'Sports'))]
        seen = set()
        def sample(url):
            if url in seen:
                return (1080,50)
            seen.add(url)
            raise OSError()
        with patch.object(streams,'profile',side_effect=sample):
            streams.verify(rows)
        self.assertEqual(len(rows[0]['checked']),75)

    def test_quality_queue(self):
        urls = ['https://tv.example/'+str(h)+'.m3u8' for h in [720,0,1080,2160,1440]]
        rows = [dict(candidates=dict.fromkeys(urls,'Channel'))]
        hints = dict(zip(urls,[720,0,1080,2160,1440]))
        class Pool:
            def __init__(self,*args):pass
            def __enter__(self):return self
            def __exit__(self,*args):pass
            def map(self,fn,items):return map(fn,items)
        with patch.object(streams.futures,'ThreadPoolExecutor',Pool), patch.object(streams,'profile',side_effect=lambda u:(hints[u] or 900,50)) as inspect:
            streams.verify(rows,hints)
        self.assertEqual([hints[c.args[0]] for c in inspect.call_args_list],[2160,1440,1080,0,720])
        self.assertEqual([r['height'] for r in rows[0]['checked']],[2160,1440,1080,900,720])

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

class ExtraCatalog(unittest.TestCase):
    def test_country_and_safe_sources(self):
        u='https://video.example/match.m3u8'
        row=dict(name='TV Sports',country='es',isGeoBlocked=False,
                 sources=dict(streams=[u,u,u+'?token=abc','https://server.example/live/abc/xyz/1.m3u8']))
        self.assertEqual(list(hd.international([row,row,dict(row,isGeoBlocked=True),
            dict(row,name='Bad\n#EXTINF'),dict(row,country='tr',name='beIN Sports 1'),
            dict(row,sources=None)])),['#EXTINF:-1 tvg-country="es",TV Sports\n'+u+'\n'])

    def test_simultaneous_broadcast_requires_unique_id(self):
        u='https://video.example/match.m3u8'
        for exact in ([False,True],[True,False],[False,False],[True,True]):
            rows=[dict(candidates={u:'Sports'},scheduledUrls=[u] if match else []) for match in exact]
            with patch.object(streams,'profile',return_value=(1080,50)) as probe:
                streams.verify(rows,diagnostics=True)
            self.assertEqual(probe.call_count,int(sum(exact)==1))
            for i,row in enumerate(rows):
                self.assertNotIn('scheduledUrls',row)
                self.assertEqual(bool(row['checked']),exact[i] and sum(exact)==1)

    def test_temporary_fixture_measurements(self):
        import hashlib
        a = 'https://test.example/a.m3u8?expires=2000000000'
        b = 'https://test.example/b.m3u8'
        c = 'https://test.example/c.m3u8'
        d = 'https://test.example/d.m3u8'
        with patch.object(streams, 'profile', side_effect=lambda u: (2160 if u == a else 720, 50)) as probe:
            result = streams.fixture_checks([{}, {'candidates': {d: 'Test'}}], [[a,a,b,c,d], [c]])
        self.assertEqual(probe.call_count, 2)
        self.assertEqual(result[0]['measured'], {hashlib.sha256(a.encode()).hexdigest():2160})
        self.assertEqual(result[0]['below'], 1)
        self.assertEqual(result[1]['candidates'], 0)
        self.assertNotIn('https:', json.dumps(result))

    def test_denied_origin_and_timeout(self):
        from urllib.error import HTTPError
        from collections import Counter
        a,b,c = ['https://media.example/'+x+'.m3u8' for x in 'abc']
        calls = Counter()
        def sample(u):
            calls[u] += 1
            if u == a:
                raise HTTPError(a,403,'denied',{},None)
            if u == b and calls[u] == 1:
                raise TimeoutError()
            return 1080,50
        with patch.object(streams,'profile',side_effect=sample):
            out = streams.fixture_checks([{}],[[a,b,c]])
        self.assertEqual(calls,{a:1,b:2,c:1})
        self.assertEqual(out[0]['reasons'],{'http_403':1})
        self.assertEqual(len(out[0]['measured']),2)
        self.assertNotIn('media.example',json.dumps(out))

    def test_denied_child_keeps_alternate(self):
        from tools import tv
        from urllib.error import HTTPError
        url = 'https://test.example/master.m3u8'
        def read(u,*args):
            if u == url:
                return u,b'#EXTM3U\n#EXT-X-STREAM-INF:RESOLUTION=3840x2160\nblocked.m3u8\n#EXT-X-STREAM-INF:RESOLUTION=1920x1080\nok.m3u8'
            if u.endswith('blocked.m3u8'):
                raise HTTPError(u,403,'denied',{},None)
            if u.endswith('ok.m3u8'):
                return u,b'#EXTM3U\n#EXT-X-MEDIA-SEQUENCE:2\n#EXTINF:3,\n1.ts'
            return u,b'media'
        with patch.object(tv,'read',read), patch.object(tv,'frame',return_value=(1080,50)):
            self.assertEqual(streams.profile(url),(1080,50))
            with self.assertRaises(HTTPError):
                streams.profile('https://test.example/blocked.m3u8')

    def test_fair_order_and_transport(self):
        a,b,c,d=['https://'+v+'.example/media.m3u8' for v in ('a','a2','c','d')]
        b=a.replace('media','media2')
        self.assertEqual(streams.diverse([a,b,c,d],{a:0,b:0,c:0,d:1},{},set()),[a,d,c,b])
        channel = dict(id='Example.qa',name='Example Network',country='QA',categories=['sports'],
                       website='https://example.org/live?ch=network')
        row = dict(channel='Example.qa',url='http://media.example/test.m3u8',quality='1080p')
        self.assertEqual(len(list(hd.regional([channel],[row]))),2)
        for changes in [dict(labels=['Geo-blocked']),dict(quality='720p'),dict(url=row['url']+'?token=x'),dict(referrer='test')]:
            self.assertFalse(list(hd.regional([channel],[dict(row,**changes)])))

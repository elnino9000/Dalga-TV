"""Publish observations for the Turkish beIN Sports 1 candidate pool only."""
import concurrent.futures as futures
import json
import hashlib
from collections import defaultdict
import re
import subprocess
import time
from pathlib import Path
from urllib.parse import urljoin, urlsplit
from urllib.request import build_opener, Request, HTTPRedirectHandler
if __package__:
    from .check import safe, normalize
else:
    from check import safe, normalize

CATALOGS = ('https://iptv-org.github.io/iptv/countries/tr.m3u',
            'https://iptv-org.github.io/iptv/categories/sports.m3u',
            'https://raw.githubusercontent.com/Free-TV/IPTV/master/playlist.m3u8')


def validate(url):
    p = urlsplit(url)
    if p.scheme == 'http' and p.hostname and p.port in (None,80,8000,8008,8080,8888) and p.username is None:
        safe('https://' + p.hostname)
    else:
        safe(url)
    return url


class Redirect(HTTPRedirectHandler):
    def redirect_request(self,req,fp,code,msg,headers,newurl):
        return super().redirect_request(req,fp,code,msg,headers,validate(newurl))


def read(url,limit):
    req = Request(validate(url),headers={'User-Agent':'Mozilla/5.0','Cache-Control':'no-cache'})
    with build_opener(Redirect()).open(req,timeout=8) as response:
        return response.geturl(),response.read(limit)


def near(a,b):
    if len(a)<len(b):
        return near(b,a)
    if len(a)-len(b)>1:
        return False
    for i,c in enumerate(b):
        if c!=a[i]:
            if len(a)>len(b):
                return a[i+1:]==b[i:]
            return a[i+1:]==b[i+1:] or (a[i:i+2]==b[i:i+2][::-1] and a[i+2:]==b[i+2:])
    return True


def tr_one(title,region=False):
    import unicodedata
    name=normalize(unicodedata.normalize('NFKC',title))
    name=re.sub(r'ultrahd|fullhd|uhd|fhd|hd|sd|4k|(?:720|1080|1440|2160)[pi](?:25|30|50|60)?|(?:25|30|50|60)fps','',name)
    name=re.sub(r'(?:macyayini|724)$','',name)
    tr=r'(turkiye|turkey|turkce|turk|tur|tr)?'
    m=re.fullmatch(tr+r'([a-z]{3,12})0?1'+tr,name)
    if not m or not (region or '🇹🇷' in title or m[1] or m[3]):
        return False
    return m[2] in ('bein','beinspor') or near(m[2],'beinsport') or near(m[2],'beinsports')


def discover(text):
    label = ''
    for line in map(str.strip,text.splitlines()):
        if line.startswith('#EXTINF:'):
            label = line
        elif line and not line.startswith('#'):
            meta,_,title = label.rpartition(',')
            label = ''
            group = re.search(r'(?i)\bgroup-title="([^"]+)"',meta)
            ident = re.search(r'(?i)\btvg-id="([^"]+)"',meta)
            country = re.search(r'(?i)\btvg-country="([^"]+)"',meta)
            if country and country[1].lower() not in ('tr','tur','turkey','türkiye','turkiye'):
                continue
            if ident and not tr_one(ident[1].split('@',1)[0]):
                continue
            region = ident or country or '🇹🇷' in title or (group and re.search(r'(?i)\b(tr|turkey|türkiye|turkiye)\b',group[1]))
            if not tr_one(title,region):
                continue
            if re.fullmatch(r'https?://[a-zA-Z0-9.-]+\.[a-zA-Z]{2,}(?::(?:80|8000|8008|8080|8888))?/[a-zA-Z0-9_./-]+\.m3u8',line) and not re.search(r'(?i)/live/[^/]+/[^/]+/|/(?:auth|token|private|password)/|/\.\./|/[^/]+/[^/]+/\d+\.m3u8$|[a-z0-9_-]{48,}',line):
                yield line


def playlist(url):
    audio = None
    for _ in range(3):
        url,raw = read(url,250000)
        text = raw.decode('utf-8-sig').strip()
        if not text.startswith('#EXTM3U') or any(tag in text for tag in ('#EXT-X-ENDLIST','#EXT-X-KEY:','#EXT-X-BYTERANGE')):
            raise ValueError()
        layers = re.findall(r'#EXT-X-STREAM-INF:([^\n]+)\n([^\n]+)',text)
        if not layers:
            parts = [urljoin(url,v.strip()) for v in text.splitlines() if v.strip() and not v.startswith('#')]
            if len(parts)<2 or '#EXTINF:' not in text:
                raise ValueError()
            init = re.search(r'#EXT-X-MAP:URI="([^"]+)"',text)
            return parts,(urljoin(url,init[1]) if init else None),audio
        def rank(pair):
            def number(pattern):
                return float((re.findall(pattern,pair[0],re.I) or [0])[0])
            return (number(r'RESOLUTION=\d+x(\d+)'),number(r'FRAME-RATE=([0-9.]+)'),number(r'(?<!-)BANDWIDTH=(\d+)'))
        meta,child = max(layers,key=rank)
        group = re.search(r'AUDIO="([^"]+)"',meta)
        if group:
            for tag in text.splitlines():
                if tag.startswith('#EXT-X-MEDIA:') and 'TYPE=AUDIO' in tag and 'GROUP-ID="'+group[1]+'"' in tag:
                    uri = re.search(r'URI="([^"]+)"',tag)
                    if uri:
                        audio = urljoin(url,uri[1])
                        break
        url = urljoin(url,child.strip())
    raise ValueError()


def streams(data):
    args = ['ffprobe','-v','error','-protocol_whitelist','pipe','-show_entries',
            'stream=codec_type,width,height,r_frame_rate','-of','json','-i','pipe:0']
    return json.loads(subprocess.run(args,input=data,capture_output=True,timeout=8,check=True).stdout)['streams']

def measure(data,audio=b''):
    tracks = streams(data)
    if not any(s['codec_type']=='audio' for s in tracks) and not (audio and any(s['codec_type']=='audio' for s in streams(audio))):
        raise ValueError()
    video = next(s for s in tracks if s['codec_type']=='video')
    n,d = video.get('r_frame_rate','0/1').split('/')
    return video['width'],video['height'],round(int(n)/max(int(d),1))


def inspect(url):
    try:
        start = time.monotonic()
        parts,init,alternate = playlist(url)
        head = read(init,300000)[1] if init else b''
        sample = read(parts[-2],1350000)[1]
        audio = b''
        if alternate:
            audio_parts,audio_init,_ = playlist(alternate)
            audio = (read(audio_init,150000)[1] if audio_init else b'')+read(audio_parts[-2],250000)[1]
        w,h,fps = measure(head+sample,audio)
        if __package__:from .picture import save
        else:from picture import save
        save(url,h,head+sample)
        if w<1920 or h<1080:
            return {}
        other = read(parts[-1],300000)[1]
        if len(other)<8192 or sample[:65536]==other[:65536]:
            return {}
        elapsed = time.monotonic()-start
        return dict(height=h,fps=fps,samples=[digest(data[:65536]) for data in (sample,other)],
                    transport=urlsplit(parts[-2]).scheme.upper(),score=min(100,87+min(fps,60)//5+min((h-1080)//90,10)-min(35,int(elapsed*2))))
    except Exception:
        return {}


def update(old,result,now):
    if result.get('height',0)>=1080:
        return dict(result,lastOK=now,checked=now,failures=0)
    failures = old.get('failures',0)
    if failures and now-old.get('checked',0)<600:
        return old
    return dict(old,checked=now,failures=min(3,failures+1),score=max(0,old.get('score',0)-25))


def scan(feed):
    try:
        return set(discover(read(feed,8000000)[1].decode('utf8','ignore')))
    except Exception:
        return set()


def digest(data):
    return hashlib.sha256(data).hexdigest()[:24]


def group_mirrors(rows):
    groups = {}
    for row in rows:
        if row['failures'] or not row.get('samples'):
            continue
        keys = {(row['height'],v) for v in row['samples']}
        merged = [row]
        for key in keys:
            for item in groups.get(key,[]):
                if item not in merged:
                    merged.append(item)
        for item in merged:
            for v in item['samples']:
                groups[item['height'],v] = merged
    for group in groups.values():
        first = min(group,key=lambda r:(r['matchOnly'],r['discovered'],r['url']))
        for row in group:
            row['group'] = 'tr-'+digest(first['url'].encode())
            row['matchOnly'] = first['matchOnly']


def select(candidates,now,limit=64):
    hosts = defaultdict(list)
    for url in sorted(candidates):
        hosts[urlsplit(url).hostname].append(url)
    result = []
    for values in hosts.values():
        offset = (now//900)%len(values)
        values[:] = values[offset:]+values[:offset]
    buckets = list(hosts.values())
    if buckets:
        offset = (now//900)%len(buckets)
        buckets = buckets[offset:]+buckets[:offset]
    while buckets and len(result)<limit:
        result.extend(v.pop() for v in buckets)
        buckets = [v for v in buckets if v]
    return result[:limit]


def config():
    return json.loads(Path('tools/bein_sources.json').read_text())


def catalogs(dynamic=True):
    state = Path("tools/bein_dynamic.json")
    extra = json.loads(state.read_text()) if dynamic and state.exists() else {}
    feeds = json.loads(Path('assets/sources.json').read_text())['catalogs']
    return sorted(set(CATALOGS).union(extra).union(config()["feeds"]).union(x for x in feeds if x.startswith('https://')))


def main():
    path = Path('bein.json')
    previous = json.loads(path.read_text())['sources'] if path.exists() else []
    old = {v['url']:v for v in previous}
    now = int(time.time())
    base = {r['url'] for r in json.loads(Path('events.json').read_text())['sports']
            if r.get('fixedTV') and r.get('region','tr')=='tr' and tr_one(r['name'],True)}
    fixed = {r['url']:r.get('matchOnly',False) for r in json.loads(Path('events.json').read_text())['sports'] if r['url'] in base}
    extra = config()['candidates']
    candidates = set(extra)
    feeds = catalogs()
    with futures.ThreadPoolExecutor(5) as pool:
        for result in pool.map(scan,feeds):
            candidates.update(result)
    print(len(feeds),'catalogs requested,',len(candidates-base),'additional candidates')
    candidates.update(x for x,r in old.items() if r.get('discovered') and now-r.get('lastOK',0)<604800)
    recent = {x for x in candidates if old.get(x,{}).get('failures')==0}
    priority = base | set(extra) | set(sorted(recent)[:48])
    urls = sorted(priority)+select(candidates-priority,now)
    output = []
    with futures.ThreadPoolExecutor(4) as pool:
        for url,result in zip(urls,pool.map(inspect,urls)):
            row = update(old.get(url,{}),result,now)
            if url in base or row.get('lastOK'):
                output.append(dict(row,url=url,discovered=url not in base,matchOnly=fixed.get(url,extra.get(url,False))))
    group_mirrors(output)
    print(len({r.get('group') for r in output if not r['failures']}),'distinct sample groups')
    print(len(urls),'checked,',sum(r['failures']==0 for r in output),'Full HD with audio')
    path.write_text(json.dumps(dict(updated=now,sources=output),indent=2)+'\n')


if __name__=='__main__':
    main()

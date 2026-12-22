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


def discover(text,hints=None):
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
                if hints is not None:
                    label_text=normalize(title)
                    size=next((h for h,tag in [(4320,'4320p|8k'),(2160,'2160p|4k|uhd'),(1440,'1440p|2k'),(1080,'1080[pi]|fullhd|fhd')] if re.search(tag,label_text)),0)
                    hints[line]=max(hints.get(line,0),size)
                yield line


def rank(meta):
    def number(pattern):
        match=re.search(pattern,meta,re.I)
        return float(match[1]) if match else 0
    return (number(r'RESOLUTION=\d+x(\d+)'),number(r'FRAME-RATE=(\d+(?:\.\d+)?)'),number(r'(?<!-)BANDWIDTH=(\d+)'))


def variants(url,deadline,depth=0,audio=None,seen=None):
    if depth>=3 or time.monotonic()>=deadline:
        return
    if seen is None:
        seen=set()
    if (url,audio) in seen:
        return
    seen.add((url,audio))
    url,raw=read(url,250000)
    text=raw.decode('utf-8-sig').strip()
    if not text.startswith('#EXTM3U') or any(tag in text for tag in ('#EXT-X-ENDLIST','#EXT-X-KEY:','#EXT-X-BYTERANGE')):
        return
    layers=[]
    pending=None
    parts=[]
    tracks={}
    for line in map(str.strip,text.splitlines()):
        if line.startswith('#EXT-X-STREAM-INF:'):
            pending=line
        elif line.startswith('#EXT-X-MEDIA:') and 'TYPE=AUDIO' in line:
            group=re.search(r'GROUP-ID="([^"]+)"',line)
            uri=re.search(r'URI="([^"]+)"',line)
            if group and uri:
                priority=('LANGUAGE="tr"' in line,'DEFAULT=YES' in line)
                if group[1] not in tracks or priority>tracks[group[1]][0]:
                    tracks[group[1]]=(priority,urljoin(url,uri[1]))
        elif line and not line.startswith('#'):
            if pending:
                layers.append((pending,line))
                pending=None
            else:
                parts.append(urljoin(url,line))
    if not layers:
        if len(parts)>=2 and '#EXTINF:' in text:
            init=re.search(r'#EXT-X-MAP:URI="([^"]+)"',text)
            yield parts,(urljoin(url,init[1]) if init else None),audio
        return
    for meta,child in sorted(layers,key=lambda pair:rank(pair[0]),reverse=True):
        group=re.search(r'AUDIO="([^"]+)"',meta)
        alt=tracks.get(group[1],(None,audio))[1] if group else audio
        try:
            yield from variants(urljoin(url,child),deadline,depth+1,alt,seen)
        except (OSError,ValueError,EOFError):
            continue


def playlist(url):
    return next(variants(url,time.monotonic()+20))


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


def sample_variant(url,variant,start):
    parts,init,alternate=variant
    head=read(init,300000)[1] if init else b''
    audio=b''
    if alternate:
        audio_parts,audio_init,_=playlist(alternate)
        audio=(read(audio_init,150000)[1] if audio_init else b'')+read(audio_parts[-2],250000)[1]
    # The newest segment may be listed before its upload is complete.
    for end in (-1,-2):
        if len(parts)<1-end:
            break
        try:
            sample=read(parts[end-1],1350000)[1]
            w,h,fps=measure(head+sample,audio)
            if w<1920 or h<1080:
                return {}
            other=read(parts[end],300000)[1]
            if min(len(sample),len(other))<8192 or sample[:65536]==other[:65536]:
                continue
            if __package__:from .picture import save
            else:from picture import save
            save(url,h,head+sample)
            elapsed=time.monotonic()-start
            target=urlsplit(parts[end-1])
            return dict(deliveryOrigin=target.scheme+'://'+target.netloc,height=h,fps=fps,samples=[digest(data[:65536]) for data in (sample,other)],
                        transport=urlsplit(parts[end-1]).scheme.upper(),score=min(100,87+min(fps,60)//5+min((h-1080)//90,10)-min(35,int(elapsed*2))))
        except (OSError,ValueError,KeyError,StopIteration,subprocess.SubprocessError,EOFError):
            continue
    return {}


def quality(row):
    return row.get('height',0),row.get('fps',0),row.get('score',0)


def inspect(url,*,report_root=False):
    start=time.monotonic()
    best={}
    try:
        for variant in variants(url,start+35):
            try:
                row=sample_variant(url,variant,start)
                if quality(row)>quality(best):
                    best=row
            except Exception:
                continue
    except Exception:
        if report_root:
            raise
    return best


def update(old,result,now):
    if result.get('height',0)>=1080:
        return dict(result,lastOK=now,checked=now,failures=0)
    failures = old.get('failures',0)
    if failures and now-old.get('checked',0)<600:
        return old
    return dict(old,checked=now,failures=min(3,failures+1),score=max(0,old.get('score',0)-25))


def scan(feed,hints=None):
    try:
        return set(discover(read(feed,8000000)[1].decode('utf8','ignore'),hints))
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


def select(candidates,now):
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
    while buckets:
        result.extend(v.pop() for v in buckets)
        buckets = [v for v in buckets if v]
    return result


def config():
    return json.loads(Path('tools/bein_sources.json').read_text())


def catalogs(dynamic=True):
    state = Path("tools/bein_dynamic.json")
    extra = json.loads(state.read_text()) if dynamic and state.exists() else {}
    feeds = json.loads(Path('assets/sources.json').read_text())['catalogs']
    return sorted(set(CATALOGS).union(extra).union(config()["feeds"]).union(x for x in feeds if x.startswith('https://')))


def ordered(candidates,old,hints,now):
    # Labels guide scheduling only. Only decoded samples can qualify.
    def priority(url):
        prev=old.get(url,{})
        height,fps,score=quality(prev)
        return max(height,hints.get(url,0)),height,fps,score
    return sorted(select(candidates,now),key=priority,reverse=True)


def verify(urls,old,now):
    with futures.ThreadPoolExecutor(4) as pool:
        results=dict(zip(urls,pool.map(inspect,urls)))
        retry=[u for u in urls if not results[u] and 0<=now-old.get(u,{}).get('lastOK',0)<7200]
        if retry:
            recovered=dict(zip(retry,pool.map(inspect,retry)))
            results.update(recovered)
            print(len(retry),'recent sources retried,',sum(bool(r) for r in recovered.values()),'recovered')
    return results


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
    hints={}
    per_feed=[{} for _ in feeds]
    with futures.ThreadPoolExecutor(5) as pool:
        for result,labels in zip(pool.map(scan,feeds,per_feed),per_feed):
            candidates.update(result)
            for url,size in labels.items():
                hints[url]=max(hints.get(url,0),size)
    print(len(feeds),'catalogs requested,',len(candidates-base),'additional candidates')
    candidates.update(x for x,r in old.items() if r.get('discovered') and now-r.get('lastOK',0)<604800)
    urls=ordered(candidates|base,old,hints,now)
    output = []
    for url,result in verify(urls,old,now).items():
        row = update(old.get(url,{}),result,now)
        if url in base or row.get('lastOK'):
            output.append(dict(row,url=url,discovered=url not in base,matchOnly=fixed.get(url,extra.get(url,False))))
    output.sort(key=quality,reverse=True)
    group_mirrors(output)
    print(len({r.get('group') for r in output if not r['failures']}),'distinct sample groups')
    print(len(urls),'checked,',sum(r['failures']==0 for r in output),'Full HD with audio')
    path.write_text(json.dumps(dict(updated=now,sources=output),indent=2)+'\n')


if __name__=='__main__':
    main()

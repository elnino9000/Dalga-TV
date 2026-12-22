"""Measure the video inside live HLS segments, without giving ffprobe a network URL."""
from fractions import Fraction
from urllib.error import HTTPError, URLError
import re, subprocess, json, time
from urllib.parse import urljoin
if __package__:
    from .check import read, stable
else:
    from check import read, stable

def frame(data):
    cmd=['ffprobe','-v','error','-protocol_whitelist','pipe','-select_streams','v:0',
         '-show_entries','stream=height,width,avg_frame_rate,r_frame_rate','-of','json','-i','pipe:0']
    p=subprocess.run(cmd,input=data,stdout=subprocess.PIPE,stderr=subprocess.DEVNULL,timeout=6)
    streams=json.loads(p.stdout).get('streams',[])
    def fps(s):
        for field in ('avg_frame_rate','r_frame_rate'):
            try:
                rate=float(Fraction(s.get(field,'0')))
                if 10<=rate<=120:return round(rate,2)
            except (ValueError,ZeroDivisionError,TypeError,OverflowError):pass
        return 0
    return max(((min(s.get('height',0),s.get('width',0)),fps(s)) for s in streams),default=(0,0))

def extra_layers(body,base):
    # Parse in memory only. Network requests still use the existing guarded reader.
    try:
        import m3u8
        for variant in m3u8.loads(body).playlists:
            info=variant.stream_info
            height=info.resolution[1] if info.resolution else 0
            if 0<=height<=4320 and variant.uri and not variant.uri.startswith('#'):
                yield height,float(info.frame_rate or 0),int(info.bandwidth or 0),urljoin(base,variant.uri)
    except (ImportError,ValueError,TypeError,AttributeError,IndexError,KeyError,OverflowError):
        return

def profile(url,depth=0,*,match=False,budget=None,root=None,report_root=False):
    try:
        if match:
            if root is None:root=url
            if budget is None:budget=[time.monotonic()+18]
            if time.monotonic()>=budget[0]:return (0,0)
        base,data=read(url)
        body=data.decode('utf-8-sig').strip()
        if not body.startswith('#EXTM3U') or '#EXT-X-ENDLIST' in body:return (0,0)
        if '#EXT-X-STREAM-INF:' in body:
            if depth>=2:return (0,0)
            if match:
                body='\n'.join(line.strip() for line in body.splitlines()
                    if line.strip() and not line.strip().startswith('# '))
            layers=[]
            for meta,path in re.findall(r'#EXT-X-STREAM-INF:([^\n]+)\n([^\n]+)',body):
                size=re.search(r'RESOLUTION=\d+[xX](\d+)',meta)
                h=int(size[1]) if size else 0
                fps=re.search(r'FRAME-RATE=([0-9.]+)',meta)
                rate=re.search(r'\bBANDWIDTH=([0-9]+)', meta) if match else None
                if match and (path.lstrip().startswith('#') or h>4320):continue
                if fps and not re.fullmatch(r'[0-9]+(?:[.][0-9]+)?',fps[1]):fps=None
                if match or not h or h>=720:
                    layers.append((h,float(fps[1]) if fps else 0,int(rate[1]) if rate else 0,urljoin(base,path.strip())))
            known={item[3] for item in layers}
            layers.extend(row for row in extra_layers(body,base) if row[3] not in known)
            best=(0,0)
            if match:
                # Sample unknown video before low tiers, even on a long ladder.
                layers.sort(key=lambda l:(l[0]>=1080, l[0]==0, l[0], l[2], l[1]),reverse=True)
            else:layers.sort(reverse=True)
            seen=set()
            for declared,_,_,child in layers:
                if child in seen:continue
                if match and time.monotonic()>=budget[0] or not match and len(seen)>=5:break
                seen.add(child)
                h=profile(child,depth+1,match=match,budget=budget,root=root)
                if h[0]>=720:
                    if not match:return h
                    best=max(best,h)
                    if best[0]>=4320:break
            return best
        if '#EXTINF:' not in body or '#EXT-X-MEDIA-SEQUENCE:' not in body:return (0,0)
        chunks=[urljoin(base,l.strip()) for l in body.splitlines() if l.strip() and not l.startswith('#')]
        init=re.search(r'#EXT-X-MAP:.*?URI="([^"]+)"',body)
        header=read(urljoin(base,init[1]),500000)[1] if init else b''
        for segment in chunks[-2:]+(chunks[-3:-2] if match else []):
            try:
                data=header+read(segment,1350000 if match else 800000)[1]
                h=frame(data)
                if match and h[0]:
                    if __package__:from .picture import save
                    else:from picture import save
                    save(root,h[0],data)
                if h[0]:return h
            except Exception:continue
    except (HTTPError, URLError, TimeoutError):
        # A denied child variant must never block the next variant.
        if report_root and depth == 0:
            raise
    except Exception:pass
    return (0,0)

def measure(url):
    return profile(url)[0]

def rank(row, candidates, inspect=profile):
    """Keep unverified URLs for the next scan only, never as an HD fallback."""
    links=list(dict.fromkeys(u for u in candidates if u.startswith('https://') and stable(u)))
    measured={u:inspect(u) for u in links}
    results={u:v[0] for u,v in measured.items()}
    live=[u for u in links if 720<=results[u]<=4320]
    live.sort(key=lambda u:measured[u],reverse=True)
    # Preserve unavailable addresses for recovery, behind all measured sources.
    urls=(live+[u for u in links if u not in live])[:4]
    row.update(urls=urls,heights=[results[u] if u in live else 0 for u in urls],
               reachable=min(4,len(live)))
    return row

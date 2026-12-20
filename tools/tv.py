"""Measure the video inside live HLS segments, without giving ffprobe a network URL."""
import re, subprocess, json
from urllib.parse import urljoin
if __package__:
    from .check import read, stable
else:
    from check import read, stable

def frame(data):
    cmd=['ffprobe','-v','error','-protocol_whitelist','pipe','-select_streams','v:0',
         '-show_entries','stream=height,width','-of','json','-i','pipe:0']
    p=subprocess.run(cmd,input=data,stdout=subprocess.PIPE,stderr=subprocess.DEVNULL,timeout=6)
    streams=json.loads(p.stdout).get('streams',[])
    return max((min(s.get('height',0),s.get('width',0)) for s in streams),default=0)

def measure(url,depth=0):
    try:
        base,data=read(url)
        body=data.decode('utf-8-sig').strip()
        if not body.startswith('#EXTM3U') or '#EXT-X-ENDLIST' in body:return 0
        if '#EXT-X-STREAM-INF:' in body:
            if depth>=2:return 0
            layers=[]
            for meta,path in re.findall(r'#EXT-X-STREAM-INF:([^\n]+)\n([^\n]+)',body):
                size=re.search(r'RESOLUTION=\d+x(\d+)',meta)
                h=int(size[1]) if size else 0
                if not h or h>=720:layers.append((h,urljoin(base,path.strip())))
            for _,child in sorted(layers,reverse=True)[:5]:
                h=measure(child,depth+1)
                if h>=720:return h
            return 0
        if '#EXTINF:' not in body or '#EXT-X-MEDIA-SEQUENCE:' not in body:return 0
        chunks=[urljoin(base,l.strip()) for l in body.splitlines() if l.strip() and not l.startswith('#')]
        init=re.search(r'#EXT-X-MAP:.*?URI="([^"]+)"',body)
        header=read(urljoin(base,init[1]),500000)[1] if init else b''
        for segment in chunks[-2:]:
            try:
                h=frame(header+read(segment,800000)[1])
                if h:return h
            except Exception:continue
    except Exception:pass
    return 0

def rank(row, candidates, inspect=measure):
    """Keep unverified URLs for the next scan only, never as an HD fallback."""
    links=list(dict.fromkeys(u for u in candidates if u.startswith('https://') and stable(u)))
    results={u:inspect(u) for u in links}
    live=[u for u in links if 720<=results[u]<=4320]
    live.sort(key=lambda u:-results[u])
    # Preserve unavailable addresses for recovery, behind all measured sources.
    urls=(live+[u for u in links if u not in live])[:4]
    row.update(urls=urls,heights=[results[u] if u in live else 0 for u in urls],
               reachable=min(4,len(live)))
    return row

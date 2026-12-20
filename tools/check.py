"""Check public HLS sources, retaining last known URLs on transient failures."""
import concurrent.futures as futures
import unicodedata, html, ipaddress, json, os, re, socket
from pathlib import Path
from urllib.parse import urlsplit, urljoin, parse_qs
from urllib.request import build_opener, Request, HTTPRedirectHandler

def safe(url):
    u=urlsplit(url)
    if u.scheme!='https' or u.username or u.port not in (443,None) or not u.hostname or '.' not in u.hostname: raise ValueError('host')
    for addr in socket.getaddrinfo(u.hostname,443):
        if not ipaddress.ip_address(addr[4][0]).is_global:raise ValueError('private')
    return url

class Redirect(HTTPRedirectHandler):
    def redirect_request(self,req,fp,code,msg,headers,newurl):
        return super().redirect_request(req,fp,code,msg,headers,safe(newurl))

def read(url,limit=512000):
    req=Request(safe(url),headers={'User-Agent':'LydiaLive/7.9.3 (catalog)'})
    with build_opener(Redirect()).open(req,timeout=12) as r:
        return r.geturl(),r.read(limit)

def stable(url):
    q=parse_qs(urlsplit(url).query,keep_blank_values=True)
    return all(k.lower() in ('platform','app','ce','quality','format') for k in q)

def probe(url,depth=0,stats=None):
    try:
        base,b=read(url)
        s=b.decode('utf-8-sig').strip()
        if not s.startswith('#EXTM3U') or '#EXT-X-ENDLIST' in s:return False,[]
        variants=[]
        layers=[]
        for meta,path in re.findall(r'#EXT-X-STREAM-INF:([^\n]+)\n([^\n]+)',s):
            size=re.search(r'RESOLUTION=\d+x(\d+)',meta)
            layers.append((int(size[1]) if size else 0,urljoin(base,path.strip())))
            # A separate audio group requires the master playlist for playback.
            if size and 'AUDIO=' not in meta:
                variants.append((int(size[1]),urljoin(base,path.strip())))
        if '#EXT-X-STREAM-INF:' in s and depth<2:
            for height,v in sorted(layers,reverse=True)[:3]:
                if probe(v,depth+1)[0]:
                    if stats is not None and height:
                        stats['height']=height
                    return True,[item for _,item in sorted(variants,reverse=True) if stable(item) and item.startswith('https://')]
            return False,[]
        segments=[l.strip() for l in s.splitlines() if l.strip() and not l.startswith('#')]
        if '#EXTINF:' not in s or not segments:return False,[]
        _,chunk=read(urljoin(base,segments[-min(2,len(segments))]),4096)
        return len(chunk)>=512 and (chunk[0]==71 and chunk[188]==71 or chunk[4:8] in (b'ftyp',b'styp',b'moof',b'sidx',b'emsg') or chunk.startswith(b'ID3') or '#EXT-X-KEY:METHOD=AES-128' in s and not chunk.lstrip().startswith(b'<')),[]
    except Exception:return False,[]

def discover(row):
    if not row['page']:return []
    try:
        base,data=read(row['page'],2000000)
        body=html.unescape(data.decode('utf8','ignore').replace(r'\/','/'))
        links=list(dict.fromkeys(urljoin(base,u) for u in re.findall(r"""(?:https:)?//[^\s<>"'\\]+?\.m3u8(?:\?[^\s<>"'\\]*)?""",body) if stable(u)))
        slug=re.sub('[^a-z0-9]','',row['name'].lower())
        return [u for u in links if u.startswith('https://') and (slug and slug in re.sub('[^a-z0-9]','',urlsplit(u).path.lower()) or len(links)==1 and urlsplit(base).path.strip('/'))][:5]
    except Exception:return []

def normalize(label):
    return re.sub('[^a-z0-9]','',unicodedata.normalize('NFD',label.lower().replace('ı','i')))

alternatives={}
def catalogs():
    for url in ['https://iptv-org.github.io/iptv/countries/tr.m3u','https://raw.githubusercontent.com/Free-TV/IPTV/master/playlist.m3u8']:
        try:
            _,data=read(url,3000000)
            for meta,link in re.findall(r'#EXTINF:([^\n]+)\n(https://[^\s]+)',data.decode('utf8','ignore')):
                if '.tr"' not in meta and '.tr@' not in meta:continue
                if not stable(link) or not urlsplit(link).path.endswith('.m3u8'):continue
                name=normalize(re.split(r' *[([]',meta.split(',')[-1])[0])
                if name:alternatives.setdefault(name,[]).append(link)
        except Exception:continue

def update(row):
    old=row['urls']
    good=[];variants=[];tested=set()
    def test(u):
        if normalize(row["name"])=="trtspor" and re.search(r"trtspor(?:-?yildiz|2)",u.lower()):return
        if u in tested:return
        tested.add(u)
        ok,extra=probe(u)
        if ok:good.append(u);variants.extend(extra)
    for u in old:test(u)
    if len(good)<len(old) or len(good)<3:
        for u in discover(row):test(u)
        if row['category']!='International':
            for u in alternatives.get(normalize(row['name']),[]):test(u)
    for v in list(variants):
        if len(good)>=4:break
        test(v)
    row['urls']=(good+[u for u in old if u not in good])[:4]
    row['reachable']=min(len(good),4)
    print(row['name'],len(tested),row['reachable'],flush=True)
    return row

def update_hd(row):
    if row['category']=='International':return update(row)
    if __package__:
        from .tv import rank
    else:
        from tv import rank
    name=normalize(row['name'])
    links=row['urls']+alternatives.get(name,[])+discover(row)
    if name=='trtspor':
        links=[u for u in links if not re.search(r'trtspor(?:-?yildiz|2)',u.lower())]
    return rank(row,links)

if __name__=='__main__':
    catalogs()
    file=Path('channels.json')
    rows=json.loads(file.read_text())
    with futures.ThreadPoolExecutor(10) as ex:rows=list(ex.map(update_hd,rows))
    rows_tv=[r for r in rows if r['category']!='International']
    count=sum(r['reachable']>0 for r in rows_tv)
    if count<max(len(rows_tv)//3, sum(bool(r.get("heights") and r["reachable"]) for r in json.loads(file.read_text()))*0.75):raise SystemExit('Too many failures, keeping previous catalog')
    file.with_suffix('.tmp').write_text(json.dumps(rows,ensure_ascii=False,indent=2)+'\n')
    file.with_suffix('.tmp').replace(file)
    if os.getenv('GITHUB_STEP_SUMMARY'):
        with open(os.environ['GITHUB_STEP_SUMMARY'],'a') as f:print(f"{count}/{len(rows_tv)} TV kanalında 720p veya üstü görüntü ölçüldü. {sum(r['reachable']>=3 for r in rows_tv)} kanalda iki veya daha fazla yedek var.",file=f)

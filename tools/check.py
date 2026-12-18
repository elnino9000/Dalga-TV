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
    req=Request(safe(url),headers={'User-Agent':'Mozilla/5.0 DalgaTV/2'})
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
        for meta,path in re.findall(r'#EXT-X-STREAM-INF:([^\n]+)\n([^\n]+)',s):
            size=re.search(r'RESOLUTION=\d+x(\d+)',meta)
            if size and 'AUDIO=' not in meta:
                variants.append((int(size[1]),urljoin(base,path.strip())))
        if '#EXT-X-STREAM-INF:' in s and depth<2:
            paths=[v for _,v in sorted(variants,reverse=True)] or [urljoin(base,v.strip()) for v in re.findall(r'#EXT-X-STREAM-INF:[^\n]+\n([^\n]+)',s)]
            for v in paths[:3]:
                if probe(v,depth+1)[0]:
                    if stats is not None:
                        for meta,path in re.findall(r'#EXT-X-STREAM-INF:([^\n]+)\n([^\n]+)',s):
                            size=re.search(r'RESOLUTION=\d+x(\d+)',meta)
                            if size and urljoin(base,path.strip())==v:
                                stats['height']=int(size[1])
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

if __name__=='__main__':
    catalogs()
    file=Path('channels.json')
    rows=json.loads(file.read_text())
    with futures.ThreadPoolExecutor(10) as ex:rows=list(ex.map(update,rows))
    count=sum(r['reachable']>0 for r in rows)
    if count<len(rows)//3:raise SystemExit('Too many failures, keeping previous catalog')
    file.with_suffix('.tmp').write_text(json.dumps(rows,ensure_ascii=False,indent=2)+'\n')
    file.with_suffix('.tmp').replace(file)
    if os.getenv('GITHUB_STEP_SUMMARY'):
        with open(os.environ['GITHUB_STEP_SUMMARY'],'a') as f:print(f"{count}/{len(rows)} kanal erişilebilir. {sum(r['reachable']>=3 for r in rows)} kanalda iki veya daha fazla yedek var.",file=f)

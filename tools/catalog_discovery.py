"""Find public playlist files. Only their URLs and last useful day are stored."""
import json
import re
import subprocess
import time
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from urllib.parse import quote, quote_plus
if __package__:
    from . import bein
else:
    import bein

STATE = Path("tools/bein_dynamic.json")
QUERIES = ('"beIN Sports 1 TR"', 'beinsports1.tr', '"TR beIN SPORTS 1"',
           '"beIN SPORTS 1 TURKEY"', '"TR | beIN Sports 1"', '"beIN Sports 1 Türkiye"',
           '"beIN Sports 1" "TRT 1"', '"beIN Sports 1" "Türkiye"')
TOPICS = ('iptv turkiye', 'turkish iptv', 'iptv spor', 'turk m3u',
          'iptv sports', 'm3u turkey', 'türk iptv', 'm3u futbol')


def api(endpoint):
    try:
        response = subprocess.run(['gh','api',endpoint],capture_output=True,timeout=12,check=True)
        return json.loads(response.stdout)
    except (OSError,ValueError,subprocess.SubprocessError):
        return {}


def public(repo):
    name = repo.get('full_name','')
    return (repo.get('private') is False and not repo.get('archived') and
            re.fullmatch(r'[A-Za-z0-9_-]+/[A-Za-z0-9_.-]+',name) and
            name.split('/')[-1] not in ('.','..'))


def feed(repo,path):
    if not public(repo) or not re.fullmatch(r'[\w. /%-]{1,180}\.m3u8?',path,re.I):
        return None
    if any(part in ('','.','..') for part in path.split('/')):
        return None
    return 'https://raw.githubusercontent.com/'+repo['full_name']+'/HEAD/'+quote(path)


def search(tick):
    found = set()
    for i in range(3):
        query = QUERIES[(tick*3+i)%len(QUERIES)]
        ext = 'm3u8' if i==2 else 'm3u'
        data = api('search/code?per_page=100&q='+quote_plus(query+' extension:'+ext))
        for item in data.get('items',[]):
            found.add(feed(item.get('repository',{}),item.get('path','')))
    print(len(found-{None}),'public code search matches')
    for i in range(2):
        query = TOPICS[(tick*2+i)%len(TOPICS)]+' is:public archived:false'
        repos = api('search/repositories?sort=updated&per_page=8&q='+quote_plus(query))
        for repo in repos.get('items',[]):
            if not public(repo) or repo.get('size',0)>100000:
                continue
            tree = api('repos/'+repo['full_name']+'/git/trees/HEAD?recursive=1')
            paths = [x['path'] for x in tree.get('tree',[]) if x.get('type')=='blob'
                     and 0<x.get('size',0)<=8000000 and feed(repo,x['path'])]
            paths.sort(key=lambda p:(not re.search('turk|spor|bein|tr[.]',p,re.I),len(p)))
            found.update(feed(repo,path) for path in paths[:5])
    return found-{None}


def choose(previous,observations,known,day):
    # Preserve useful files across transient failures. Prefer established copies.
    keep = {}
    for url in sorted(observations,key=lambda u:(u not in previous,u)):
        hits = observations[url]
        if hits-known:
            keep[url] = day
            known.update(hits)
        elif url in previous and day-previous[url]<7:
            keep[url] = previous[url]
    return dict(sorted(keep.items(),key=lambda item:-item[1])[:120])


def main():
    now = int(time.time())
    previous = json.loads(STATE.read_text()) if STATE.exists() else {}
    fixed = set(bein.catalogs(dynamic=False))
    pending = search(now//21600)-fixed-set(previous)
    batch = sorted(pending,key=lambda u:bein.digest((str(now//21600)+u).encode()))[:100]
    urls = sorted(set(previous)-fixed)+batch
    known = set(bein.config()['candidates'])
    known.update(row['url'] for row in json.loads(Path('events.json').read_text())['sports'] if row.get('fixedTV'))
    with ThreadPoolExecutor(6) as pool:
        for hits in pool.map(bein.scan,fixed):
            known.update(hits)
        observations = dict(zip(urls,pool.map(bein.scan,urls)))
    count = len(known)
    keep = choose(previous,observations,known,now//86400)
    print(len(batch),'new files checked,',len(keep),'dynamic catalogs,',len(known)-count,'additional candidate URLs')
    STATE.write_text(json.dumps(keep,indent=2,sort_keys=True)+'\n')


if __name__=='__main__':
    main()

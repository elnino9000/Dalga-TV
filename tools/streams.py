"""Publish playable station matches only after checking a live media segment."""
import concurrent.futures as futures
import json
import hashlib
import re
from pathlib import Path
if __package__:
    from .tv import profile as measure_video
    from .check import probe
    from .bein import inspect as inspect_http
else:
    from tv import profile as measure_video
    from check import probe
    from bein import inspect as inspect_http


def profile(url):
    return measure_video(url, match=True)


def priority(height):
    return -height if height >= 1080 else 0 if not height else 1080-height


def quality_hint(label):
    names = {'8k':4320,'4k':2160,'uhd':2160,'fhd':1080,'fullhd':1080}
    tokens = re.findall(r'(?i)\b(?:(4320|2160|1440|1080|900|720|576|540|480)[pi](?:24|25|30|50|60)?|(8k|4k|uhd|fhd|full[ -]?hd))\b',label)
    return max((int(n) if n else names[tag.lower().replace(' ','').replace('-','')] for n,tag in tokens),default=0)


def verify(rows, hints=None, diagnostics=False):
    hints = dict(hints or {})
    owners = {}
    hd = {url for row in rows for url in row.pop("hdCandidates", [])}
    for index, row in enumerate(rows):
        for url in row.get('candidates', {}):
            if re.fullmatch(r'https?://[a-zA-Z0-9.-]+[.][a-zA-Z]{2,}(?::(?:80|8000|8008|8080|8888))?/[^?# ]+[.]m3u8', url):
                owners.setdefault(url, set()).add(index)
                label = row['candidates'][url]
                hints[url] = max(hints.get(url,0),quality_hint(label))
    scheduled = [set(row.pop("scheduledUrls", [])) for row in rows]
    resolved = {}
    for url, ids in owners.items():
        if len(ids) < 2:
            continue
        exact = [i for i in ids if url in scheduled[i]]
        if len(exact) == 1:
            resolved[url] = exact[0]
    print("Conflicts resolved by unique current programme ID:",len(resolved))
    urls = [url for url, ids in owners.items() if len(ids) == 1 or url in resolved]
    urls.sort(key=lambda url:(priority(hints.get(url,0)),url not in hd))
    print('Match HLS: unique', len(urls), 'ambiguous', len(owners)-len(urls))
    def inspect(url):
        if url.startswith('http://'):
            measured=inspect_http(url)
            if not measured or (url in hd and measured['height']<1080):return None
            return {'height':measured['height'],'fps':measured.get('fps',0)}
        # A master may omit RESOLUTION, or advertise a different size than
        # the encoded frames. Preserve playback if ffprobe can't identify it.
        height, fps = profile(url)
        if url in hd and height < 1080:return None
        if 120 <= height <= 4320:
            return {'height':height, 'fps':fps}
        return {} if probe(url,stats={})[0] else None
    def isolated(url):
        try:
            return inspect(url)
        except (OSError,ValueError,TypeError,RuntimeError,KeyError):
            return None
    with futures.ThreadPoolExecutor(10) as pool:
        good = {url: result for url, result in zip(urls, pool.map(isolated, urls)) if result is not None}
        # Retry unmeasured links too. Give each fixture a turn before
        # spending the remaining retry budget on additional mirrors.
        buckets = {}
        for u in urls:
            height = good.get(u, {}).get('height', 0)
            if not height or (height < 1080 and hints.get(u, 0) >= 1080):
                owner = resolved.get(u, min(owners[u]))
                buckets.setdefault(owner, []).append(u)
        retry = []
        while buckets and len(retry) < 40:
            for owner in list(buckets):
                retry.append(buckets[owner].pop(0))
                if not buckets[owner]:
                    del buckets[owner]
                if len(retry) == 40:
                    break
        for url,result in zip(retry,pool.map(isolated,retry)):
            if result is not None and (url not in good or result.get('height',0)>good[url].get('height',0)):
                good[url]=result
    for u,ids in owners.items():
        outcome = ('ambiguous' if len(ids)>1 and u not in resolved else 'unverified' if u not in good else
                   str(good[u].get('height',0))+'p')
        print('HLS source', hashlib.sha256(u.encode()).hexdigest()[:12], outcome, 'retry' if u in retry else '')
    print("HD links matched:", len(hd.intersection(urls)), 'measured 1080p+:', len(hd.intersection(good)))
    for index,row in enumerate(rows):
        candidates = row.pop('candidates', {})
        if diagnostics:
            row["scan"] = dict(candidates=len(candidates),
                ambiguous=sum(len(owners.get(u,()))>1 and resolved.get(u)!=index for u in candidates),
                invalid=sum(u not in owners for u in candidates),
                failed=sum((len(owners.get(u,()))==1 or resolved.get(u)==index) and u not in good
                           for u in candidates))
        row['checked'] = [{'name': candidates[u], 'url': u, **good[u]}
                          for u in sorted((u for u in candidates if u in good and resolved.get(u,index)==index),
                               key=lambda u:(-good[u].get('height',0),-good[u].get('fps',0),len(u)))]
    print(f'{len(good)} of {len(urls)} distinct HLS sources returned media')


if __name__ == '__main__':
    path = Path('live.json')
    data = json.loads(path.read_text())
    try:
        hints = json.loads(Path("out/scan-hints.json").read_text())
    except (ValueError, OSError):
        hints = {}
    verify(data["matches"], hints, diagnostics=True)
    path.write_text(json.dumps(data, ensure_ascii=False, separators=(',', ':')))

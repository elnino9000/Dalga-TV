"""Publish playable station matches only after checking a live media segment."""
import concurrent.futures as futures
import json
import sys
import hashlib
import re
from collections import Counter, deque
from pathlib import Path
from urllib.error import HTTPError, URLError
from urllib.parse import urlsplit
if __package__:
    from .tv import profile as measure_video
    from .check import probe
    from .bein import inspect as inspect_http
else:
    from tv import profile as measure_video
    from check import probe
    from bein import inspect as inspect_http


def profile(url):
    return measure_video(url, match=True, report_root=True)


def failure(error):
    if isinstance(error, HTTPError):
        return 'http_' + str(error.code)
    if isinstance(getattr(error, 'reason', error), TimeoutError):
        return 'timeout'
    return 'network' if isinstance(error, OSError) else 'unmeasured'


def retryable(reason):
    # Don't repeat access denials, expired links or rate limits in this run.
    return not reason.startswith('http_4') or reason == 'http_408'


def diverse(urls, owners, hints, hd):
    # At equal priority, alternate matches and independent hosts before trying
    # more paths from the same origin. Keep all candidates.
    tiers = {}
    for url in urls:
        rank = (priority(hints.get(url,0)),url not in hd)
        hosts = tiers.setdefault(rank,{}).setdefault(owners[url],{})
        hosts.setdefault(urlsplit(url).hostname,deque()).append(url)
    ordered = []
    for rank in sorted(tiers):
        fixtures = tiers[rank]
        while fixtures:
            for i in list(fixtures):
                hosts = fixtures[i]
                host = next(iter(hosts))
                queue = hosts.pop(host)
                ordered.append(queue.popleft())
                if queue:
                    hosts[host] = queue
                if not hosts:
                    del fixtures[i]
    return ordered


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
    urls = diverse(urls,{u:resolved.get(u,min(owners[u])) for u in urls},hints,hd)
    errors = {}
    print('Match HLS: unique', len(urls), 'ambiguous', len(owners)-len(urls))
    def inspect(url):
        if url.startswith('http://'):
            measured=inspect_http(url,report_root=True)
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
        errors.pop(url,None)
        try:
            return inspect(url)
        except (OSError,ValueError,TypeError,RuntimeError,KeyError) as exc:
            errors[url] = failure(exc)
            return None
    with futures.ThreadPoolExecutor(10) as pool:
        good = {url: result for url, result in zip(urls, pool.map(isolated, urls)) if result is not None}
        # Round-robin one retry for every unresolved or downgraded candidate.
        buckets = {}
        for u in urls:
            height = good.get(u, {}).get('height', 0)
            if not retryable(errors.get(u,"")):continue
            if not height or (height < 1080 and hints.get(u, 0) >= 1080):
                owner = resolved.get(u, min(owners[u]))
                buckets.setdefault(owner, deque()).append(u)
        retry = []
        while buckets:
            for owner in list(buckets):
                retry.append(buckets[owner].popleft())
                if not buckets[owner]:
                    del buckets[owner]
        for url,result in zip(retry,pool.map(isolated,retry)):
            if result is not None and (url not in good or result.get('height',0)>good[url].get('height',0)):
                good[url]=result
    for u,ids in owners.items():
        outcome = ('ambiguous' if len(ids)>1 and u not in resolved else errors.get(u,'unverified') if u not in good else
                   str(good[u].get('height',0))+'p')
        print('HLS source', hashlib.sha256(u.encode()).hexdigest()[:12], outcome, 'retry' if u in retry else '')
    print("HD links matched:", len(hd.intersection(urls)), 'measured 1080p+:', len(hd.intersection(good)))
    for index,row in enumerate(rows):
        candidates = row.pop('candidates', {})
        if diagnostics:
            row["scan"] = dict(candidates=len(candidates),
                ambiguous=sum(len(owners.get(u,()))>1 and resolved.get(u)!=index for u in candidates),
                invalid=sum(u not in owners for u in candidates),
                reasons=dict(Counter(errors.get(u,"unmeasured") for u in candidates
                                     if u in owners and (len(owners[u])==1 or resolved.get(u)==index) and u not in good)),
                failed=sum((len(owners.get(u,()))==1 or resolved.get(u)==index) and u not in good
                           for u in candidates))
            if not row["scan"]["reasons"]:
                del row["scan"]["reasons"]
        specific = set(row.pop('fixtureUrls', [])) | scheduled[index]
        row['checked'] = [{'name': candidates[u], 'url': u, **good[u],
                           **({'association': 'fixture' if u in specific else 'station'} if 'home' in row else {})}
                          for u in sorted((u for u in candidates if u in good and resolved.get(u,index)==index),
                               key=lambda u:(-good[u].get('height',0),-good[u].get('fps',0),len(u)))]
    print(f'{len(good)} of {len(urls)} distinct HLS sources returned media')


def fixture_checks(rows, offers):
    """Return only anonymous quality hints. A device still has to match and test the live URL."""
    if len(rows) != len(offers):
        raise ValueError("fixture index mismatch")
    owners = {}
    for i, links in enumerate(offers):
        for u in links:
            if u.startswith("https://"):
                owners.setdefault(u, set()).add(i)
    for i, row in enumerate(rows):
        for u in row.get("candidates", {}):
            if u in owners:
                owners[u].add(i)
    urls = [u for u, ids in owners.items() if len(ids) == 1]

    urls = diverse(urls,{u:next(iter(owners[u])) for u in urls},{},set())
    errors = {}
    def measure(url):
        errors.pop(url,None)
        try:
            return profile(url)[0]
        except Exception as exc:
            errors[url] = failure(exc)
            return 0

    with futures.ThreadPoolExecutor(6) as pool:
        sizes = dict(zip(urls, pool.map(measure, urls)))
        retry = [u for u in urls if not sizes[u] and retryable(errors.get(u,""))]
        sizes.update(zip(retry, pool.map(measure, retry)))
    results = []
    for links in offers:
        unique = {u for u in links if u in sizes}
        measured = {hashlib.sha256(u.encode()).hexdigest(): sizes[u] for u in unique if 1080 <= sizes[u] <= 4320}
        results.append(dict(candidates=len(unique), measured=measured,
                            reasons=dict(Counter(errors.get(u,"unmeasured") for u in unique if not sizes[u])),
                            below=sum(0 < sizes[u] < 1080 for u in unique),
                            failed=sum(not sizes[u] for u in unique)))
    print("Fixture feeds: distinct", len(urls), "ambiguous", len(owners)-len(urls),
          "matches", sum(bool(r["candidates"]) for r in results),
          "1080p+ matches", sum(bool(r["measured"]) for r in results))
    print("Fixture failure reasons",dict(Counter(errors.get(u,"unmeasured") for u in urls if not sizes[u])))
    return results


if __name__ == '__main__':
    path = Path('live.json')
    data = json.loads(path.read_text())
    try:
        hints = json.loads(Path("out/scan-hints.json").read_text())
    except (ValueError, OSError):
        hints = {}
    rows = data["matches"]
    if "--fixtures" in sys.argv:
        offers = json.load(sys.stdin)
        # Start normal catalogue checks immediately while the private feeds run.
        with futures.ThreadPoolExecutor(1) as pool:
            job = pool.submit(fixture_checks, [{"candidates": list(r.get("candidates", {}))} for r in rows], offers)
            verify(rows, hints, diagnostics=True)
            for row, result in zip(rows, job.result()):
                if result["candidates"]:
                    row["fixtureScan"] = result
    else:
        verify(rows, hints, diagnostics=True)
    print("Station failure reasons",dict(sum((Counter(r.get("scan",{}).get("reasons",{})) for r in rows),Counter())))
    path.write_text(json.dumps(data, ensure_ascii=False, separators=(',', ':')))

"""Publish playable station matches only after checking a live media segment."""
import concurrent.futures as futures
import json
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


def verify(rows):
    owners = {}
    hd = {url for row in rows for url in row.pop("hdCandidates", [])}
    for index, row in enumerate(rows):
        for url in row.get('candidates', {}):
            if re.fullmatch(r'https?://[a-zA-Z0-9.-]+[.][a-zA-Z]{2,}(?::(?:80|8000|8008|8080|8888))?/[^?# ]+[.]m3u8', url):
                owners.setdefault(url, set()).add(index)
    urls = [url for url, ids in owners.items() if len(ids) == 1]
    print('Match HLS: unique', len(urls), 'ambiguous', len(owners)-len(urls))
    def inspect(url):
        if url in hd:
            height, fps = profile(url)
            return {'height': height, 'fps': fps} if 1080 <= height <= 4320 else None
        if url.startswith('http://'):
            measured=inspect_http(url)
            return {'height':measured['height']} if measured else None
        # A master may omit RESOLUTION, or advertise a different size than
        # the encoded frames. Preserve playback if ffprobe can't identify it.
        height, fps = profile(url)
        if 120 <= height <= 4320:
            return {'height':height, 'fps':fps}
        return {} if probe(url,stats={})[0] else None
    with futures.ThreadPoolExecutor(10) as pool:
        good = {url: result for url, result in zip(urls, pool.map(inspect, urls)) if result is not None}
    print('HD links matched:', len(hd.intersection(urls)), 'measured 1080p+:', len(hd.intersection(good)))
    for row in rows:
        candidates = row.pop('candidates', {})
        row['checked'] = [{'name': candidates[u], 'url': u, **good[u]}
                          for u in sorted(candidates, key=len) if u in good]
    print(f'{len(good)} of {len(urls)} distinct HLS sources returned media')


if __name__ == '__main__':
    path = Path('live.json')
    data = json.loads(path.read_text())
    verify(data['matches'])
    path.write_text(json.dumps(data, ensure_ascii=False, separators=(',', ':')))

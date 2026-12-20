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


def priority(height):
    return -height if height > 720 else 0 if not height else 1080-height


def verify(rows, hints=None):
    hints = dict(hints or {})
    owners = {}
    hd = {url for row in rows for url in row.pop("hdCandidates", [])}
    for index, row in enumerate(rows):
        for url in row.get('candidates', {}):
            if re.fullmatch(r'https?://[a-zA-Z0-9.-]+[.][a-zA-Z]{2,}(?::(?:80|8000|8008|8080|8888))?/[^?# ]+[.]m3u8', url):
                owners.setdefault(url, set()).add(index)
                label = row['candidates'][url]
                size = re.search(r'(?i)\b(4320|2160|1440|1080|900|720|576|480)[pi]',label)
                if size:hints.setdefault(url,int(size[1]))
    urls = [url for url, ids in owners.items() if len(ids) == 1]
    urls.sort(key=lambda url:(priority(hints.get(url,0)),url not in hd))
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
                          for u in sorted((u for u in candidates if u in good),
                               key=lambda u:(-good[u].get('height',0),-good[u].get('fps',0),len(u)))]
    print(f'{len(good)} of {len(urls)} distinct HLS sources returned media')


if __name__ == '__main__':
    path = Path('live.json')
    data = json.loads(path.read_text())
    try:
        hints = json.loads(Path("out/scan-hints.json").read_text())
    except (ValueError, OSError):
        hints = {}
    verify(data['matches'], hints)
    path.write_text(json.dumps(data, ensure_ascii=False, separators=(',', ':')))

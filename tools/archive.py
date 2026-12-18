"""Retain public, stable sports playlist entries across short publisher outages."""
from pathlib import Path
from urllib.parse import urlsplit
import json
import re
import time
from concurrent.futures import ThreadPoolExecutor

if __package__:
    from .check import read
else:
    from check import read

TTL = 7 * 86400
FILE = Path("sports.m3u")
SPORT = re.compile(r'sports?|spor\b|futbol|deportes|football|fussball|futebol|fútbol', re.I)


def candidates(body):
    meta = ""
    for line in body.splitlines():
        line = line.strip()
        if line.startswith("#EXTINF:"):
            meta = line if SPORT.search(line) and 'tvg-id="' in line else ""
        elif line.startswith(("#EXTVLCOPT", "#KODIPROP")):
            meta = ""
        elif meta and line and not line.startswith("#"):
            tv = re.search(r'tvg-id="([\w.-]+[.][a-zA-Z]{2}(?:@[\w.-]+)?)"', meta)
            name = meta.rsplit(",", 1)[-1][:100]
            meta = ""
            if not tv or not name or not re.fullmatch(r'https://[\w.-]+[.][a-zA-Z]{2,}/[\w./:-]+\.m3u8', line):
                continue
            if any(len(x) > 60 for x in urlsplit(line).path.split('/')):
                continue
            yield line, (tv[1], name)


def merge(old, lists, now):
    saved = {}
    for timestamp, station, label, url in re.findall(
            r'#EXTINF:-1 seen="(\d+)" tvg-id="([^"]+)",([^\n]+)\n(https://[^\n]+)',old):
        if 0 <= now - int(timestamp) < TTL:
            saved[url] = (int(timestamp), station, label)
    for body in lists:
        for url, (station, label) in candidates(body):
            saved[url] = (now, station, label)
    return '#EXTM3U\n' + ''.join(
        f'#EXTINF:-1 seen="{when}" tvg-id="{station}",{label}\n{url}\n'
        for url, (when, station, label) in sorted(saved.items(),key=lambda record:-record[1][0]))


def download(url):
    try:
        return read(url, 5_000_000)[1].decode('utf-8-sig', 'ignore')
    except Exception:
        return ''


if __name__ == '__main__':
    config = json.loads(Path('assets/sources.json').read_text())
    old = FILE.read_text() if FILE.exists() else ''
    with ThreadPoolExecutor(4) as pool:
        bodies = list(pool.map(download,config['catalogs']))
    if not any('#EXTINF:' in body for body in bodies):
        raise SystemExit('Catalogs unavailable. Archive retained.')
    data = merge(old,bodies,int(time.time())//86400*86400)
    FILE.write_text(data)
    print('Sports archive',data.count('#EXTINF:'))

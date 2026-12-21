"""Additional football sources for the shared index. No device or account data."""
from datetime import datetime
from html import unescape
import json
from pathlib import Path
import re
import time
from urllib.parse import urlsplit

if __package__:
    from .check import read
else:
    from check import read

BASE = Path('tools/football_hd.m3u')
API = 'https://iptv-org.github.io/api/streams.json'
ARD = 'https://www.sportschau.de/streams'
LINK = re.compile(r'https://[a-zA-Z0-9.-]+[.][a-zA-Z]{2,}/[a-zA-Z0-9_./:-]+[.]m3u8')


def stable(url):
    return (isinstance(url, str) and LINK.fullmatch(url) and
            all(len(part) <= 80 and part != '..' and not part.startswith('eyJ')
                for part in urlsplit(url).path.split('/')))


def replacements(playlist, records):
    """Only discover paths for reviewed channel + host pairs, never arbitrary URLs."""
    allowed = {}
    seen = set()
    for label, channel, url in re.findall(r'^(#EXTINF:-1 tvg-id="([^"]+)"(?: scan-height="[0-9]+")?,[^\n]+)\n(https://[^\n]+)', playlist, re.M):
        allowed[channel, urlsplit(url).hostname] = label
        seen.add(url)
    for row in records:
        url = row.get('url')
        if not stable(url) or url in seen or row.get('referrer') or row.get('user_agent'):
            continue
        key = row.get('channel'), urlsplit(url).hostname
        if key not in allowed:
            continue
        seen.add(url)
        yield allowed[key] + '\n' + url + '\n'


def sportschau(page, now):
    """Only current football video with both teams. No radio, highlights or geo blocks."""
    for raw in re.findall(r'data-v="([^"]+)"', page):
        if 'm3u8' not in raw:
            continue
        try:
            item = json.loads(unescape(raw))['mc']
            title = item['meta']['title']
            if item.get('isGeoBlocked') is not False or re.search(
                    'highlights|hören|radio|rückblick|handball|basketball|wiederholung', title, re.I):
                continue
            if not re.search('fußball|bundesliga|dfb-pokal|europa league|champions league|3[.] liga', title, re.I):
                continue
            start = datetime.fromisoformat(item['live']['availFromDateTime'].replace('Z','+00:00')).timestamp()
            if not 0 <= now - start <= 10800:
                continue
            pair = re.split(r': | [–-] ', title)
            teams = next((p for p in pair if p.count(' gegen ') == 1), '')
            if not re.fullmatch(r"[\w .’'&()-]{2,60} gegen [\w .’'&()-]{2,60}", teams):
                continue
            for stream in item['streams']:
                for media in stream['media']:
                    url = media.get('url')
                    if stable(url) and urlsplit(url).hostname.endswith(('.ard-mcdn.de','.akamaized.net','.br.de','.ndr.de')):
                        yield '#EXTINF:-1,' + teams.replace(' gegen ', ' vs ') + '\n' + url + '\n'
        except (ValueError, KeyError, TypeError, AttributeError):
            continue


def sports_transport(channel, row):
    """Additional public sports feeds on the legacy transport supported by the player."""
    url = row.get('url')
    return (isinstance(url,str) and 'sports' in channel.get('categories', [])
            and not row.get('labels') and row.get('quality') in (None,'1080p','1080i','1440p','2160p','4320p')
            and re.fullmatch(r'http://[a-zA-Z0-9.-]+[.][a-zA-Z]{2,}(?::(?:80|8000|8008|8080|8888))?/[a-zA-Z0-9_./-]+[.]m3u8',url)
            and not re.search(r'/live/[^/]+/[^/]+/[0-9]+[.]m3u8|[.]local/|/token/',url,re.I)
            and all(len(x)<=60 and x!='..' and not x.startswith('eyJ') for x in urlsplit(url).path.split('/')))


def regional(channels, records, feeds=()):
    """Country-qualified channel aliases. Directory metadata never proves quality."""
    active = {c['id']: c for c in channels if isinstance(c, dict) and
              re.fullmatch(r'[A-Za-z0-9_.+-]{1,90}[.][a-z]{2}', c.get('id') or '') and
              not (c.get('is_nsfw') or c.get('closed') or c.get('replaced_by')) and
              set(c.get('categories') or []) & {'general', 'sports', 'public', 'entertainment', 'outdoor', 'regional'}}
    seen = set()
    # Only exact channel + feed IDs can carry a regional format hint.
    editions = {(f.get('channel'),f.get('id')):f for f in feeds
               if isinstance(f,dict) and f.get('channel') in active and f.get('id')}
    for row in records:
        if not isinstance(row, dict):
            continue
        c = active.get(row.get('channel'))
        u = row.get('url')
        if not c or not (stable(u) or sports_transport(c,row)) or row.get('referrer') or row.get('user_agent'):
            continue
        if re.search(r'/live/[^/]+/[^/]+/[0-9]+[.]m3u8|[.]local/|/token/', u, re.I):
            continue
        code = c['id'][-2:]
        if code != c['country'].lower() or (code == 'tr' and 'bein' in c['id'].lower()):
            continue
        edition = editions.get((c['id'],row.get('feed')), {})
        heights = [int(v[:-1]) for v in (row.get("quality"),edition.get('format'))
                   if isinstance(v,str) and re.fullmatch(r'(1080|1440|2160|4320)[pi]',v)]
        if not heights and not set(c.get('categories') or []) & {'general','sports','public'}:
            continue
        hint = f' scan-height="{max(heights)}"' if heights else ''
        names = [c.get('name'), *(c.get('alt_names') or [])]
        # The broadcaster's own channel selector can provide a short guide name.
        # Accept only literal suffixes of the channel name, never a generic station.
        website = c.get('website')
        if isinstance(website,str) and 'sports' in c.get('categories',[]):
            match = re.search(r'[?&](?:ch|channel)=([a-zA-Z0-9]{5,30})(?:&|$)',website)
            if match and (c.get('name') or '').lower().endswith(' '+match[1].lower()) and not re.fullmatch(
                    'sport[s]?|channel|television|football|[0-9]+',match[1],re.I):
                names.append(match[1])
        for alias in [edition.get('name'), *(edition.get('alt_names') or [])]:
            if isinstance(alias, str) and re.search(r'\w{4}', alias) and not re.fullmatch(
                    r'main|default|east|west|north|south|international|national|local|backup|world|feed.*|[0-9]+[pi]?', alias, re.I):
                names.append(alias)
        for label in names:
            if not re.fullmatch(r"[\w .'’&+()-]{3,80}", label or '') or (label, code, u) in seen:
                continue
            seen.add((label, code, u))
            yield f'#EXTINF:-1 tvg-id="{c["id"]}"{hint},{label}\n{u}\n'


# Famelack channel metadata, MIT license in tools/Famelack-LICENSE.txt.
FAMELACK = 'https://raw.githubusercontent.com/famelack/famelack-channels/main/tv/categories/all.json'


def international(rows):
    """Country-qualified secondary directory. No special headers or URL parameters."""
    seen = set()
    for row in rows:
        if not isinstance(row, dict) or row.get('isGeoBlocked') is not False:
            continue
        label, code, sources = row.get('name'), row.get('country'), row.get('sources')
        if not isinstance(code, str) or not re.fullmatch('[a-z]{2}', code):
            continue
        if not isinstance(label, str) or not re.fullmatch(r"[\w .'’&+()-]{3,80}",label):
            continue
        if code == 'tr' and 'bein' in re.sub('[^a-z]', '', label.lower()):
            continue
        if not isinstance(sources,dict) or not isinstance(sources.get('streams'),list):
            continue
        for url in sources['streams']:
            if not stable(url) or re.search(r'/live/[^/]+/[^/]+/|/token/|[.]local/',url,re.I):
                continue
            if (label,code,url) in seen:
                continue
            seen.add((label,code,url))
            yield f'#EXTINF:-1 tvg-country="{code}",{label}\n{url}\n'


def build():
    target = Path("out/regional.m3u")
    target.write_text("#EXTM3U\n")
    playlist = BASE.read_text()
    try:
        records = json.loads(read(API, 10_000_000)[1])
        playlist += ''.join(replacements(playlist, records))
        channels = json.loads(read(API.replace('streams.json', 'channels.json'), 18_000_000)[1])
        try:
            feeds = json.loads(read(API.replace('streams.json', 'feeds.json'), 18_000_000)[1])
        except Exception:
            feeds = []
        extra = ''.join(regional(channels, records, feeds))
        target.write_text('#EXTM3U\n' + extra)
        print('Regional HLS targets:', len(set(extra.splitlines()[1::2])))
    except Exception as error:
        print('IPTV directory unavailable:', type(error).__name__)
    try:
        rows = json.loads(read(FAMELACK,5_000_000)[1])
        entries = list(international(rows))
        old = set(target.read_text().splitlines()[2::2])
        additional = {entry.splitlines()[1] for entry in entries} - old
        print('Famelack distinct extra regional URLs:',len(additional))
        with target.open('a') as output:
            output.writelines(entries)
    except Exception as error:
        print('Secondary directory unavailable:',type(error).__name__)
    try:
        page = read(ARD, 6_000_000)[1].decode('utf8')
        playlist += ''.join(dict.fromkeys(sportschau(page, time.time())))
    except Exception as error:
        print('Sportschau unavailable:', type(error).__name__)
    Path('out/football_hd.m3u').write_text(playlist)
    print('HD candidates before match and video checks:', playlist.count('#EXTINF:'))


if __name__ == '__main__':
    build()

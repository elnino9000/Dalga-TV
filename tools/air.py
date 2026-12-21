"""Select current programme titles from public regional XMLTV feeds for match lookup."""
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime
import gzip
import io
import json
from pathlib import Path
import re
import time
import xml.etree.ElementTree as ET
if __package__:
    from .check import read
else:
    from check import read

REGIONS = {'TR1':'Turkey', 'TR3':'Turkey', 'IL1':'Israel', 'SA2':'Saudi Arabia',
           'AE1':'United Arab Emirates', 'BEIN1':'Qatar', 'BB1':'Barbados',
           'JM1':'Jamaica', 'AR1':'Argentina', 'CL1':'Chile', 'CO1':'Colombia',
           'PT1':'Portugal', 'UY1':'Uruguay', 'MX1':'Mexico', 'PE1':'Peru',
           'UK1':'UK', 'BR1':'Brazil', 'BR2':'Brazil', 'FR1':'France',
           'DE1':'Germany', 'IT1':'Italy', 'ES1':'Spain', 'NL1':'Netherlands',
           'BE2':'Belgium', 'SSPORTPLUS1':'Turkey',
           'US_SPORTS1':'USA', 'AT1':'Austria', 'CH1':'Switzerland', 'IE1':'Ireland',
           'DK1':'Denmark', 'NO1':'Norway', 'SE1':'Sweden', 'PL1':'Poland',
           'RO1':'Romania', 'GR1':'Greece', 'CA2':'Canada', 'CR1':'Costa Rica',
           'EC1':'Ecuador', 'AU1':'Australia',
           'AL1':'Albania', 'BA1':'Bosnia and Herzegovina', 'BG1':'Bulgaria',
           'CY1':'Cyprus', 'CZ1':'Czechia', 'DO1':'Dominican Republic', 'FI1':'Finland',
           'HR1':'Croatia', 'HU1':'Hungary', 'LT1':'Lithuania', 'LU1':'Luxembourg',
           'LV1':'Latvia', 'MT1':'Malta', 'RO2':'Romania', 'RS1':'Serbia',
           'CA1':'Canada', 'EG1':'Egypt', 'SA1':'Saudi Arabia', 'ZA1':'South Africa',
           'NG1':'Nigeria', 'NZ1':'New Zealand', 'PA1':'Panama', 'SV1':'El Salvador',
           'KE1':'Kenya', 'JP1':'Japan', 'JP2':'Japan', 'KR1':'South Korea',
           'SPORTKLUB1':'Serbia', 'SK1':'Slovakia', 'UA1':'Ukraine',
           'VN1':'Vietnam', 'HK1':'Hong Kong', 'ID1':'Indonesia',
           'IN1':'India', 'IN2':'India', 'IN4':'India', 'KZ1':'Kazakhstan',
           'MN1':'Mongolia', 'MY1':'Malaysia', 'PH2':'Philippines',
           'SG1':'Singapore', 'TH1':'Thailand', 'US2':'USA', 'PEACOCK1':'USA'}
FIXTURE = re.compile(r'\s+(?:[/@:-]|v\.?s?\.?|x|contra|contre|gegen|versus|frente a|karşı|karşısında|مقابل|ضد|против)\s+|[–—]|[-_]vs[-_]', re.I)
FOOTBALL = re.compile(r'\b(?:football|soccer|futbol|fútbol|futebol|calcio|fußball|футбол)\b', re.I)
REPEAT = re.compile(r'\b(replay|repeat|highlights|tekrar|özet|özetler|rerun|repriza|repríza|ismétlés|повтор|VT|a venir|reprise|repetición)\b', re.I)


def timestamp(value):
    # XMLTV uses UTC in the absence of a zone.
    match = re.fullmatch(r'(\d{12}(?:\d{2})?)\s*(Z|UTC|[+-]\d{2}:?\d{2})?', value.strip())
    if not match:
        raise ValueError('invalid XMLTV date')
    date, zone = match.groups()
    return int(datetime.strptime(date.ljust(14, '0') + ('Z' if zone in (None,'UTC') else zone),
                                 '%Y%m%d%H%M%S%z').timestamp())


def parse(data, region, now, with_id=False, lookahead=0):
    with gzip.GzipFile(fileobj=io.BytesIO(data)) as stream:
        xml = stream.read(80_000_001)
    if len(xml)>80_000_000 or b'<!ENTITY' in xml:
        raise ValueError('XML limit')
    names = {}
    for _, node in ET.iterparse(io.BytesIO(xml)):
        if node.tag == 'channel':
            name = node.findtext('display-name','').strip()
            if node.get('id') == 'Beinsports.tr':
                name = 'beIN Sports 1'
            names[node.get('id')] = re.sub(r'\s+(?:HD|SD)$','',name,flags=re.I)
            node.clear()
        elif node.tag == 'programme':
            channel = node.get('channel','')
            name = names.get(channel)
            titles = [part.text.strip() for part in node if part.tag in ('title','sub-title') and part.text]
            if node.find('previously-shown') is not None or any(REPEAT.search(t) for t in titles):
                node.clear()
                continue
            # Prefer the match subtitle to a competition with a hyphen.
            title = ''
            for t in reversed(titles):
                cleaned = re.sub(r'(?i)\s+[-–—]\s+(?:ao vivo|live|en direct)$', '', t)
                if FIXTURE.search(cleaned):
                    title = cleaned
                    break
            if not title and FOOTBALL.search(' '.join(titles)):
                desc = node.findtext('desc','').strip()
                if len(desc) <= 120 and len(FIXTURE.findall(desc)) == 1 and not REPEAT.search(desc):
                    title = desc
            title = re.sub(r'(?i),? +(?:[0-9]+[.] +(?:kolo|forduló)|[(]uživo[)]|uživo|na żywo)$', '', title)
            start, stop = node.get('start',''), node.get('stop','')
            node.clear()
            if not name or not FIXTURE.search(title) or REPEAT.search(title):
                continue
            try:
                a,b = [timestamp(x) for x in (start,stop)]
            except ValueError:
                continue
            if a <= now + lookahead and now < b and 1800 <= b-a <= 18000:
                yield [a*1000,b*1000,name,region,title] + ([channel] if with_id else [])


def feed(key):
    try:
        _, body = read('https://epgshare01.online/epgshare01/epg_ripper_'+key+'.xml.gz',10_000_000)
        return list(parse(body,REGIONS[key],time.time(),with_id=True,lookahead=1800))
    except Exception as err:
        print(key,type(err).__name__)
        return []


if __name__=='__main__':
    with ThreadPoolExecutor(3) as pool:
        items = [row for rows in pool.map(feed,REGIONS) for row in rows]
    print('Current XMLTV event candidates',len(items))
    Path('out/air.json').write_text(json.dumps(items,ensure_ascii=False))

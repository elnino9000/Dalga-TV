"""Short-lived evidence for fixture ranking. Never publish images or OCR text."""
import concurrent.futures as futures
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import time
import unicodedata


def sample_path(folder, url, height):
    return Path(folder) / (hashlib.sha256(url.encode()).hexdigest() + '-' + str(height))


def save(url, height, data):
    folder = os.getenv('MATCH_SAMPLES')
    if folder and height:
        try:
            sample_path(folder, url, height).write_bytes(data)
        except OSError:
            pass


def tokens(text):
    text = unicodedata.normalize('NFKD', text.lower().replace('ı', 'i'))
    return re.findall('[a-z]+', ''.join(c for c in text if not unicodedata.combining(c)))


def codes(names):
    result = set()
    for name in names:
        words = [w for w in tokens(name) if w not in ('fc', 'fk', 'ac', 'cf', 'sc', 'sk', 'club', 'de')]
        if not words:
            continue
        # Some scoreboards omit a leading article common to both sides.
        if len(words)>1 and words[0] in ('al','el','la','le','the'):
            result.update(codes([' '.join(words[1:])]))
        word = words[0]
        if len(word) >= 3:
            result.add(word[:3])
            result.add(word)
            result.add(word[0]+re.sub('[aeiou]', '', word[1:])[:2])
        if len(words) >= 2:
            result.add(word[0]+words[1][:2])
            result.add(word[:2]+words[1][0])
            result.add(''.join(w[0] for w in words))
    return {code for code in result if len(code) >= 3}


def scoreboard(row, text):
    home = codes([row['home'], *row.get('homeNames', [])])
    away = codes([row['away'], *row.get('awayNames', [])])
    seen = set(tokens(text))
    return bool(seen & (home-away) and seen & (away-home) and re.search('[0-9]', text))


def evidence(row, data, ocr=True):
    # Decode one frame locally. No network access in the decoder.
    cmd = ['ffmpeg','-v','error','-protocol_whitelist','pipe','-threads','1','-i','pipe:0',
           '-frames:v','1','-filter_threads','1','-vf','scale=2048:1152:flags=lanczos','-pix_fmt','rgb24',
           '-threads','1','-f','rawvideo','pipe:1']
    pixels = subprocess.run(cmd, input=data, capture_output=True, timeout=4).stdout
    if len(pixels) != 2048*1152*3:
        return ''
    # Count pitch-like pixels across the middle and lower part of the frame.
    green = 0
    for y in range(288,1056,16):
        for x in range(64,1984,16):
            i = 3*(y*2048+x)
            r,g,b = pixels[i:i+3]
            green += g>48 and g>r*1.08 and g>b*1.18
    pitch = green > 0.27*48*120
    if ocr:
        # Magnify a high-contrast score bug without retaining any screen content.
        gray = bytearray()
        for y in range(184):
            start = y*6144
            channels = [pixels[start+k:start+2400:3] for k in range(3)]
            gray.extend(255-(r*3+g*6+b)//10 for r,g,b in zip(*channels))
        crop = b'P5\n800 184\n255\n'+gray
        try:
            text = subprocess.run(['tesseract','stdin','stdout','--psm','11'], input=crop,
                env=dict(os.environ,OMP_THREAD_LIMIT='1'),capture_output=True,timeout=2).stdout.decode(errors='ignore')
            if scoreboard(row, text):
                return 'teams'
        except (OSError,subprocess.TimeoutExpired):
            pass
    # A replay or a close-up can hide both signals. Never delete such a link.
    return 'pitch' if pitch else 'uncertain'


def scan(rows, folder, seconds=55):
    jobs = []
    for row in rows:
        row.pop('picture',None)
        row.pop('samples',None)
        sizes = dict(row.get('videoHeights', {}))
        sizes.update({c['url']:c.get('height',0) for c in row.get('checked',[])})
        for n,(url,h) in enumerate(sorted(sizes.items(),key=lambda pair:-pair[1])):
            path = sample_path(folder,url,h)
            if path.is_file():
                jobs.append((-h,n,path,row,url))
    until = time.monotonic()+seconds
    def check(job):
        neg_height,_,path,row,url = job
        if time.monotonic() >= until:
            return ''
        try:
            data=path.read_bytes()
            digest=hashlib.sha256(data).hexdigest()[:32] if neg_height<=-1080 and len(data)>=65536 else ''
            return evidence(row,data,neg_height<=-1080 or len(jobs)<100),digest
        except (OSError,subprocess.TimeoutExpired):
            return ''
    jobs.sort(key=lambda item:item[:2])
    counts = {}
    with futures.ThreadPoolExecutor(3) as pool:
        for job,result in zip(jobs,pool.map(check,jobs)):
            if not result:
                continue
            tag,digest=result
            if digest:
                job[3].setdefault('samples',{})[job[4]]=digest
            if tag:
                job[3].setdefault('picture',{})[job[4]]=tag
                counts[tag] = counts.get(tag,0)+1
    print('Frame evidence',len(jobs),counts)


def report(rows):
    totals = dict(fixtures=len(rows), no_candidate=0, unmeasured=0, below_hd=0,
                  full_hd=0, uhd=0, pitch_or_teams=0, same_sample=0)
    for row in rows:
        sizes = dict(row.get('videoHeights', {}))
        sizes.update({c['url']:c.get('height',0) for c in row.get('checked',[])})
        private = row.get('fixtureScan', {})
        sizes.update(private.get('measured', {}))
        top = max(sizes.values(), default=0)
        if top >= 1080:
            totals['full_hd'] += 1
            totals['uhd'] += int(top >= 2160)
            totals['pitch_or_teams'] += int(any(sizes.get(u,0)>=1080 and tag in ('pitch','teams')
                                                for u,tag in row.get('picture',{}).items()))
        elif top or private.get('below'):
            totals['below_hd'] += 1
        elif sizes or private.get("candidates") or row.get('scan',{}).get('candidates') or row.get('routes') or row.get('players'):
            totals['unmeasured'] += 1
        else:
            totals['no_candidate'] += 1
        samples = row.get('samples',{})
        totals['same_sample'] += len(samples)-len({(sizes.get(u),s) for u,s in samples.items()})
    return totals


if __name__ == '__main__':
    path = Path('live.json')
    data = json.loads(path.read_text())
    scan(data['matches'],os.environ['MATCH_SAMPLES'])
    totals=report(data['matches'])
    print('Match coverage',totals)
    if os.getenv('GITHUB_STEP_SUMMARY'):
        with open(os.environ['GITHUB_STEP_SUMMARY'],'a') as f:
            print('### Live catalogue checks',file=f)
            for k,v in totals.items():
                print('-',k.replace('_',' '),v,file=f)
    tmp = path.with_suffix('.tmp')
    tmp.write_text(json.dumps(data,ensure_ascii=False,separators=(',',':')))
    tmp.replace(path)

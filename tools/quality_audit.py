"""Offline catalog collision report and real media regression checks. No remote playback."""
import collections
import json
import re
import subprocess
from pathlib import Path
from unittest.mock import patch

from rapidfuzz.distance import DamerauLevenshtein
from tools import tv
from tools.guide_aliases import norm


def collisions():
    groups = collections.defaultdict(dict)
    for key, label, *_ in json.loads(Path("assets/stations.json").read_text()):
        name = norm(label)
        if len(name) >= 10:
            groups[key.rsplit(".",1)[-1], len(name), tuple(re.findall(r'\d+',name))][key] = name
    count = 0
    for group in groups.values():
        seen = []
        for key, name in group.items():
            for other, title in seen:
                if DamerauLevenshtein.distance(name,title,score_cutoff=1) <= 1:
                    count += 1
                    print("Review only:",key,other)
            seen.append((key,name))
    print("Regional pairs requiring review:",count)


def ladder():
    # Bandwidth alone would favour the low-resolution rendition.
    master = b"""#EXTM3U
#EXT-X-STREAM-INF:BANDWIDTH=9000000,RESOLUTION=1280x720
low
#EXT-X-STREAM-INF:BANDWIDTH=5000000,RESOLUTION=3840x2160
#note
high
#EXT-X-STREAM-INF:BANDWIDTH=4000000,RESOLUTION=1920x1080
backup"""
    video = subprocess.check_output(["ffmpeg","-v","error","-f","lavfi","-i",
        "color=size=1920x1080:rate=50","-frames:v","12","-c:v","mpeg2video","-f","mpegts","pipe:1"])
    calls = []
    def read(url,*args):
        item=url.rsplit("/",1)[-1]
        calls.append(item)
        if item=="high":
            raise TimeoutError()
        return url,{"master":master,"backup":b"#EXTM3U\n#EXT-X-MEDIA-SEQUENCE:1\n#EXTINF:4,\nvideo.ts",
                    "video.ts":video}[item]
    with patch.object(tv,"read",side_effect=read):
        actual=tv.profile("https://example.org/master",match=True)
    assert actual==(1080,50) and calls[:3]==["master","high","backup"], (actual,calls)
    print("Timed out UHD to real 1080p50 backup OK")


if __name__=="__main__":
    collisions()
    ladder()

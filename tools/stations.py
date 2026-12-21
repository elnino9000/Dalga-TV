"""Build the country-specific TVG alias index from the public iptv-org channel metadata."""
import json
from pathlib import Path
import sys
from urllib.request import urlopen

def index(rows):
    result = []
    for row in rows:
        if row.get("closed") or row.get("is_nsfw") or "sports" not in row.get("categories", []):
            continue
        code = row["id"]
        if not code.lower().endswith("."+row["country"].lower()):
            continue
        result.append([code,row["name"],*row.get("alt_names",[])])
    return sorted(result)

if __name__=="__main__":
    src = open(sys.argv[1],"rb") if len(sys.argv)>1 else urlopen("https://iptv-org.github.io/api/channels.json",timeout=20)
    with src:
        records=index(json.load(src))
    if not records:
        raise ValueError("Empty channel metadata")
    Path("assets/stations.json").write_text(json.dumps(records,ensure_ascii=False,indent=1)+"\n",encoding="utf-8")
    print(len(records),"channel IDs")

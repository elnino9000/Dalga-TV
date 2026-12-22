#!/usr/bin/env bash
# Disposable loopback-only HLS test. No catalog or credentials are used.
set -euo pipefail
id=lydia-lab-$$
docker network create "$id" >/dev/null
media= proxy= encoder=
cleanup(){
 if [[ -n "$encoder" ]]; then kill "$encoder" 2>/dev/null || true; wait "$encoder" || true; fi
 for container in "$proxy" "$media"; do
   if [[ -n "$container" ]]; then docker rm -f "$container" >/dev/null || true; fi
 done
 docker network rm "$id" >/dev/null || true
}
trap cleanup EXIT
media=$(docker run -d --network "$id" --network-alias media -p 127.0.0.1:18554:8554 -p 127.0.0.1:18888:8888 \
 -e MTX_HLSVARIANT=mpegts -e MTX_HLSALWAYSREMUX=yes -e MTX_HLSSEGMENTDURATION=1s \
 bluenviron/mediamtx@sha256:3634a1eed1288b93e8d22ed74694eae96d483fcf676cac5d0c91830ad1b86b3d)
proxy=$(docker run -d --network "$id" -p 127.0.0.1:18474:8474 -p 127.0.0.1:18889:8889 \
 ghcr.io/shopify/toxiproxy@sha256:9378ed52a28bc50edc1350f936f518f31fa95f0d15917d6eb40b8e376d1a214e)
sleep 1
ffmpeg -nostdin -v error -re -f lavfi -i color=size=1920x1080:rate=25 -t 50 -c:v libx264 -preset ultrafast -g 25 -pix_fmt yuv420p -rtsp_transport tcp -f rtsp rtsp://127.0.0.1:18554/test &
encoder=$!
api=http://127.0.0.1:18474/proxies
curl -fsS -H 'Content-Type: application/json' -d '{"name":"primary","listen":"0.0.0.0:8889","upstream":"media:8888"}' "$api" >/dev/null
sleep 6
python3 - <<'PY'
from tools import tv
import urllib.request as http
from unittest.mock import patch
from urllib.parse import urlsplit
def read(url,n=512000):
    assert urlsplit(url).netloc in ('127.0.0.1:18888','127.0.0.1:18889')
    with http.urlopen(url,timeout=3) as r:return url,r.read(n)
master='http://127.0.0.1:18889/test/index.m3u8'
backup=master.replace(':18889',':18888')
api='http://127.0.0.1:18474/proxies/primary/toxics'
def measure(url):
    result=tv.profile(url)
    print('Measured',urlsplit(url).port,result)
    return result
with patch.object(tv,'read',side_effect=read):
    assert measure(master)==(1080,25)
    http.urlopen(http.Request(api,data=b'{"name":"cut","type":"reset_peer","attributes":{"timeout":0}}',headers={'Content-Type':'application/json'}),timeout=3).close()
    assert measure(master)==(0,0)
    assert measure(backup)==(1080,25)
    http.urlopen(http.Request(api+'/cut',method='DELETE'),timeout=3).close()
    assert measure(master)==(1080,25)
PY

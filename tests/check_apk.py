"""Guard components reached through the manifest or reflection after R8."""
from zipfile import ZipFile
from pathlib import Path
import sys

with ZipFile(sys.argv[1]) as apk:
    code=b''.join(apk.read(name) for name in apk.namelist() if name.endswith('.dex'))
    for cls in ['app/dalgatv/izle/Main','app/dalgatv/izle/PlaybackService',
                'app/dalgatv/izle/LydiaCastOptions','app/dalgatv/izle/GuideVisitService',
                'androidx/media3/exoplayer/hls/HlsMediaSource$Factory',
                'androidx/media3/exoplayer/dash/DashMediaSource$Factory']:
        if ('L'+cls+';').encode() not in code:
            raise SystemExit('Missing Android component '+cls)
    if b'Lapp/dalgatv/izle/MatchScanService;' in code: raise SystemExit("Unexpected background scanner")
    if "assets/teams.json" in apk.namelist(): raise SystemExit("Unexpected static team index")
    if "assets/leagues.txt" in apk.namelist(): raise SystemExit("Unexpected static league index")
    for name in ['sources.json','tr_national.json','tr_services.json','tr_audience.json','guide_targets.json','guide_aliases.json']:
        if apk.read('assets/'+name)!=Path('assets',name).read_bytes():
            raise SystemExit('Unexpected asset '+name)
    print('APK player, Cast, launch components and bundled indexes OK')

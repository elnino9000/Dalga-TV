#!/usr/bin/env bash
set -euo pipefail
sdk=${ANDROID_HOME:-/tmp/sdk}
T=$sdk/build-tools/35.0.0
J=$sdk/platforms/android-35/android.jar
if [[ ! -f "$J" ]]; then T=$sdk/android-15; J=$sdk/android-35/android.jar; fi
python3 tools/deps.py
sha256sum -c deps.sha256
mkdir -p out
work=$(mktemp -d out/build.XXXXXX)
cp="$J:jsoup.jar:$(echo deps/*.jar|tr ' ' ':')"
mkdir "$work/classes"
if command -v javac >/dev/null; then
 javac -source 8 -target 8 -proc:none -encoding UTF-8 -classpath "$cp" -d "$work/classes" *.java
else
 java -jar /tmp/sdk/ecj.jar -8 -proc:none -nowarn -encoding UTF-8 -classpath "$cp" -d "$work/classes" *.java
fi
"$T/d8" --output "$work" --min-api 26 --lib "$J" jsoup.jar deps/*.jar "$work"/classes/app/dalgatv/izle/*.class
"$T/aapt2" compile --dir res -o "$work/res.zip"
"$T/aapt2" link -I "$J" --manifest AndroidManifest.xml -A assets -o "$work/base.apk" "$work/res.zip"
(cd "$work" && zip -q base.apk classes*.dex)
"$T/zipalign" -f 4 "$work/base.apk" out/unsigned.apk
if [[ -n "${KEYSTORE:-}" ]]; then
 "$T/apksigner" sign --ks "$KEYSTORE" --ks-pass env:PASS --out out/Lydia-Live-5.2.1.apk out/unsigned.apk
 "$T/apksigner" verify --verbose --print-certs out/Lydia-Live-5.2.1.apk
fi

#!/usr/bin/env bash
set -euo pipefail
mkdir -p out
grep '  jsoup.jar$' deps.sha256 | sha256sum -c -
gradle -p mobile --no-daemon assembleRelease
cp mobile/build/outputs/apk/release/*-release-unsigned.apk out/unsigned.apk
python3 tests/check_apk.py out/unsigned.apk
if [[ -n "${KEYSTORE:-}" ]]; then
 signer="${ANDROID_HOME}/build-tools/35.0.0/apksigner"
 "$signer" sign --ks "$KEYSTORE" --ks-pass env:PASS --out out/Lydia-Live-11.19.apk out/unsigned.apk
 "$signer" verify --verbose --print-certs out/Lydia-Live-11.19.apk
fi

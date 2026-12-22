#!/usr/bin/env bash
# Run on an attached test phone or Google TV with the channel list visible.
set -euo pipefail
package=app.dalgatv.izle
adb shell dumpsys gfxinfo "$package" reset >/dev/null
for direction in DOWN UP; do
  for ((i=0;i<15;i++)); do
    adb shell input keyevent "KEYCODE_DPAD_$direction"
  done
done
adb shell dumpsys gfxinfo "$package" framestats

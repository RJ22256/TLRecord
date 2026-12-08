#!/usr/bin/env bash
# Installs the APKs on a running emulator, walks through the app and captures screenshots.
# Writes everything to ci-out/ so CI can publish it. Used by .github/workflows/android.yml.
set -u
OUT=ci-out
SHOTS=$OUT/screens
mkdir -p "$SHOTS"
PKG=com.tlrecord.app
ACT=$PKG/.MainActivity
REL=app/build/outputs/apk/galaxy/release/app-galaxy-release.apk
DBG=app/build/outputs/apk/galaxy/debug/app-galaxy-debug.apk
RESULT=$OUT/smoke-result.txt
: > "$RESULT"
FAIL=0

log() { echo "[smoke] $*"; echo "$*" >> "$RESULT"; }
shot() { sleep "${2:-3}"; adb exec-out screencap -p > "$SHOTS/$1.png" && echo "[smoke] captured $1"; }
start() { adb shell am start -n "$ACT" "$@" > /dev/null; }

check_crash() {
  if adb logcat -d -b crash | grep -q "$PKG"; then
    log "CRASH during: $1"
    adb logcat -d -b crash >> "$OUT/crash.txt"
    adb logcat -c -b crash
    FAIL=1
  else
    log "ok: $1"
  fi
}

# Prints the centre "x y" of the first on-screen element whose text or description matches $1
# (with "bottom" as $2: the lowest one on screen, such as a tab rather than a title).
find_xy() {
  adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
  adb pull /sdcard/ui.xml /tmp/ui.xml > /dev/null 2>&1
  python3 - "$1" "${2:-first}" <<'PY'
import re, sys, xml.etree.ElementTree as ET
want, which = sys.argv[1], sys.argv[2]
found = []
for n in ET.parse("/tmp/ui.xml").iter("node"):
    if want in (n.get("text") or "") or want in (n.get("content-desc") or ""):
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
        found.append(((x1 + x2) // 2, (y1 + y2) // 2))
if found:
    x, y = max(found, key=lambda p: p[1]) if which == "bottom" else found[0]
    print(x, y)
PY
}

# Taps the first on-screen element whose text or description matches $1.
tap_text() {
  local xy
  xy=$(find_xy "$1")
  if [ -n "$xy" ]; then adb shell input tap $xy; return 0; fi
  log "could not find '$1' on screen"
  return 1
}

adb logcat -c
adb logcat -c -b crash

# --- 1. Release build: first launch and a real TikTok lookup ---
adb install -r "$REL" > /dev/null || { log "FAILED to install release APK"; exit 1; }
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
adb shell am start -W -n "$ACT" > /dev/null
shot 01-release-home-empty 5
check_crash "release first launch"
start --es tlrecord.screen library;  shot 02-release-library-empty
start --es tlrecord.screen settings; shot 03-release-settings
check_crash "release tabs"

# Share a profile link like the TikTok app would: opens the add sheet and looks the creator up for real.
adb shell am start -a android.intent.action.SEND -t text/plain \
  --es android.intent.extra.TEXT "https://www.tiktok.com/@tiktok" -n "$ACT" > /dev/null
shot 04-release-add-lookup 10
check_crash "add creator lookup"
if tap_text "Add to watchlist" || tap_text "anyway"; then
  sleep 2
  start --es tlrecord.screen home
  shot 05-release-home-watching 15
  check_crash "added creator, monitor running"
  start --es com.tlrecord.OPEN_PROFILE tiktok; shot 06-release-profile 4
  check_crash "profile screen"
fi

# End to end: CI's probe found someone LIVE right now. Add them and let auto-record do its job.
if [ -s "$OUT/live-user.txt" ]; then
  LU=$(cat "$OUT/live-user.txt")
  log "e2e: @$LU was LIVE during the probe"
  adb shell am start -a android.intent.action.SEND -t text/plain \
    --es android.intent.extra.TEXT "https://www.tiktok.com/@$LU" -n "$ACT" > /dev/null
  sleep 10
  shot 07-e2e-add 0
  if tap_text "Add to watchlist"; then
    sleep 2
    start --es tlrecord.screen home
    shot 08-e2e-home-recording 45
    start --es com.tlrecord.OPEN_PROFILE "$LU"
    shot 09-e2e-profile 4
    tap_text "Stop recording" && log "e2e: stopped recording"
    sleep 25
    start --es tlrecord.screen library
    shot 10-e2e-library 4
    adb shell ls -la /sdcard/Android/data/$PKG/files/Movies/TLRecord/ >> "$RESULT" 2>&1
    if adb shell ls /sdcard/Android/data/$PKG/files/Movies/TLRecord/ | grep -q "^${LU}_.*\.mp4"; then
      log "e2e ok: recorded and converted @$LU to MP4"
    elif adb shell ls /sdcard/Android/data/$PKG/files/Movies/TLRecord/ | grep -q "^${LU}_"; then
      log "e2e partial: recorded @$LU but no MP4 yet"
    else
      log "e2e: nothing recorded for @$LU (they may have ended)"
    fi
  fi
  check_crash "e2e recording"
fi
adb logcat -d | grep -iE "tlrecord|transformer|media3|exoplayer|muxer|AndroidRuntime" | tail -400 > "$OUT/logcat-release.txt"

# --- 2. Debug build with sample data, for design screenshots ---
adb install -r "$DBG" > /dev/null || { log "FAILED to install debug APK"; exit 1; }
adb shell pm clear $PKG > /dev/null
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
start --ez tlrecord.demo true; sleep 4
adb shell am force-stop $PKG
DIR=/sdcard/Android/data/$PKG/files/Movies/TLRecord
adb shell mkdir -p $DIR
for f in scripts/fixtures/*.mp4; do adb push "$f" $DIR/ > /dev/null; done
adb shell ls $DIR >> "$RESULT"

for mode in light dark; do
  if [ $mode = dark ]; then adb shell cmd uimode night yes; else adb shell cmd uimode night no; fi
  adb shell am force-stop $PKG
  adb shell am start -W -n "$ACT" --ez tlrecord.demo true > /dev/null
  shot 20-$mode-home 5
  start --es tlrecord.screen library; shot 21-$mode-library 5
  start --es com.tlrecord.OPEN_PROFILE nightdrive.fm; shot 22-$mode-profile 4
  adb shell input keyevent KEYCODE_BACK
  start --es tlrecord.screen settings; shot 23-$mode-settings 3
  check_crash "demo screens ($mode)"
done
adb shell cmd uimode night yes
start --es tlrecord.screen library; sleep 3
if tap_text "walnut cabinet"; then shot 24-dark-player 2; check_crash "player"; fi

# Frosted top bar with content scrolled under it.
adb shell input keyevent KEYCODE_BACK; sleep 1
start --es tlrecord.screen library; sleep 2
adb shell input swipe 540 1700 540 1100 400
shot 25-dark-library-scrolled 2
adb shell cmd uimode night no
start --es tlrecord.screen home; sleep 2
adb shell input swipe 540 1700 540 1000 400
shot 26-light-home-scrolled 2

# Liquid glass: hold the tab bar and drag, captured mid-drag while the lens is clear and swollen,
# then a held press on the round button (its light and glow).
if adb logcat -d | grep -q "Liquid glass ready"; then log "ok: liquid glass shader compiled"
else log "liquid glass shader did not compile:"; adb logcat -d | grep -A4 "Liquid glass unavailable" >> "$RESULT"; FAIL=1; fi
# The emulator draws on the CPU, so frames are slow: find the controls once, give every step time.
adb shell cmd uimode night no
start --es tlrecord.screen home; sleep 5
FROM=$(find_xy "Watching" bottom); TO=$(find_xy "Settings" bottom); BTN=$(find_xy "Add creator" bottom)
log "liquid glass: tabs at '$FROM' to '$TO', button at '$BTN'"
# Frame times on the home screen (CPU-drawn here, so only the comparison means anything):
# liquid glass, then the blurred glass it replaces.
frames() {
  adb shell dumpsys gfxinfo $PKG reset > /dev/null
  sleep 8
  { echo "== $1"; adb shell dumpsys gfxinfo $PKG | grep -E "Total frames|Janky frames:|50th|90th"; } >> "$OUT/gfxinfo-home.txt"
}
: > "$OUT/gfxinfo-home.txt"
frames "liquid glass"
adb shell am force-stop $PKG
adb shell am start -W -n "$ACT" --ez tlrecord.noliquid true > /dev/null; sleep 5
frames "blurred glass"
# Each liquid part on its own (1 bar, 2 lens, 4 button), to find any that keeps redrawing.
for parts in 0 1 2 4; do
  adb shell am force-stop $PKG
  adb shell am start -W -n "$ACT" --ei tlrecord.liquidparts $parts > /dev/null; sleep 5
  frames "liquid parts $parts"
done
adb shell am force-stop $PKG
adb logcat -c
adb shell am start -W -n "$ACT" --ez tlrecord.glasstrace true > /dev/null; sleep 8
adb logcat -d -s TLRecordGlass:D | tail -300 > "$OUT/glass-trace.txt"
adb shell am force-stop $PKG
for mode in light dark; do
  if [ $mode = dark ]; then adb shell cmd uimode night yes; else adb shell cmd uimode night no; fi
  start --es tlrecord.screen home; sleep 5
  if [ -n "$FROM" ] && [ -n "$TO" ]; then
    adb shell input swipe $FROM $TO 6000 &
    shot 29-$mode-lens-drag 3.5
    wait
    shot 30-$mode-lens-landed 6
    start --es tlrecord.screen home; sleep 4
  else
    log "could not find the tabs for the lens drag"
  fi
  if [ -n "$BTN" ]; then
    adb shell input swipe $BTN $BTN 3000 &
    shot 31-$mode-button-press 1.2
    wait
    # Letting go opens the Add creator sheet: close the keyboard, then the sheet.
    sleep 4; adb shell input keyevent KEYCODE_BACK; sleep 2; adb shell input keyevent KEYCODE_BACK; sleep 2
  fi
  check_crash "liquid glass ($mode)"
done
adb shell cmd uimode night no

# The Pro sheet (Galaxy Store isn't on the emulator, so it shows the unlock button without a price).
start --ez tlrecord.pro true
shot 27-light-pro-sheet 3
check_crash "pro sheet"
adb shell input keyevent KEYCODE_BACK; sleep 1
start --es tlrecord.screen settings
shot 28-light-settings-pro 3

# FLV -> MP4 conversion on a real device, with B-frames and AAC like TikTok sends.
adb push app/src/test/resources/sample.flv $DIR/convert_test.flv > /dev/null
start --es tlrecord.convert /storage/emulated/0/Android/data/$PKG/files/Movies/TLRecord/convert_test.flv
sleep 8
if adb shell ls $DIR/ | grep -q "convert_test.mp4"; then
  log "ok: FLV converted to MP4"
  adb pull $DIR/convert_test.mp4 "$OUT/convert_test.mp4" > /dev/null
else
  log "FLV conversion produced no MP4"
  FAIL=1
fi
adb logcat -d | grep -iE "tlrecord|haze|AndroidRuntime|MPEG4Writer|MediaMuxer" | tail -300 > "$OUT/logcat-debug.txt"

log "done (fail=$FAIL)"
exit $FAIL

#!/bin/bash
# 홈페이지 꾸민 홈 캡처: custom_homes.py 의 넷을 차례로 넣고 홈을 찍는다. library·photo 는 바형 화면(824×1648)으로 바꿔 찍는다.
#   ANDROID_SERIAL=emulator-5554 [SITE_LANG=en·zh-cn·zh-tw] tools/site/shoot-homes.sh <mock 폴더> <출력 폴더> [library record photo now …]
# 페블 에뮬(root 되는 것)에서. 시계를 SITE_DATE(기본: 2026-12-31 10:08)로 맞추고 끝나면 시계와 화면 크기를 되돌린다.
# mock 도 같은 날로 만든 것이어야 한다(SEED_TODAY=2026-12-31 mock.py). 홈페이지 그림은 images.py <출력 폴더> site/img [en-·zh-cn-·zh-tw-]
set -e
case "$ANDROID_SERIAL" in emulator-*) ;; *) echo "ANDROID_SERIAL=emulator-… 로 에뮬을 지정하세요(실기기 금지)" >&2; exit 1 ;; esac
here=$(dirname "$0"); mock=$1; out=$2; shift 2; mkdir -p "$out"
[ $# -gt 0 ] || set -- library record photo now
stamp=$(date -j -f "%Y-%m-%d %H:%M" "${SITE_DATE:-2026-12-31 10:08}" +%m%d%H%M%Y.00)
restore() { adb shell "wm size reset; settings put global auto_time 1; date $(date +%m%d%H%M%Y.%S)" </dev/null >/dev/null; adb unroot </dev/null >/dev/null; }
trap restore EXIT
adb root </dev/null >/dev/null; adb wait-for-device </dev/null  # 시계를 맞추려면(refresh.sh 는 끝나면 unroot 한다)
adb shell settings put global auto_time 0 </dev/null
for p in "$@"; do
  case $p in library|photo) size=824x1648 ;; *) size=reset ;; esac
  adb shell "wm size $size; date $stamp" </dev/null >/dev/null
  CUSTOM_HOME=$p bash "$here/load.sh" "$mock" >/dev/null
  sleep 2; adb exec-out screencap -p </dev/null > "$out/$p.png"
done

#!/bin/bash
# 홈페이지·README 화면 캡처: 홈 · 독서 기록 · 올해 읽은 책(페블은 별점·감상도, 한국어면 README 의 독서 기록 그래프·책 상세·모든 앱·숨긴 앱도)을 찍어 <폴더>/<이름>-home.png … 로 둔다.
#   ANDROID_SERIAL=emulator-5554 tools/site/shoot.sh <mock 폴더> <출력 폴더> <이름>
# SITE_LANG=en·zh-cn·zh-tw 면 그 언어 페이지용(load.sh·mock.py 도 같은 값을 본다).
set -e
here=$(dirname "$0")
# README 의 숨긴 앱 화면(한국어만): 에뮬의 기본 앱 넷을 숨긴다
if [ "${SITE_LANG:-ko}" = ko ]; then
  export HIDDEN="com.android.camera2/com.android.camera.CameraLauncher com.android.contacts/.activities.PeopleActivity com.google.android.apps.messaging/.ui.ConversationListActivity com.android.dialer/.main.impl.MainActivity"
fi
bash "$here/load.sh" "$1" >/dev/null
mkdir -p "$2"
size=$(adb shell wm size </dev/null | grep -o '[0-9]*x[0-9]*' | tail -1)
case $size in
  1072x1456) reading="470 1402"; year="960 1402" ;;
  824x1648) reading="370 1606"; year="740 1606" ;;
  *) echo "모르는 화면 $size" >&2; exit 1 ;;
esac
cap() { adb exec-out screencap -p > "$2/$3-$1.png"; }
sleep 2; cap home "$2" "$3"
adb shell input touchscreen tap $reading </dev/null; sleep 4; cap reading "$2" "$3"
# 페블 한국어만: README 의 독서 기록(그래프). `그래프` 를 누른다
if [ "$size" = 1072x1456 ] && [ "${SITE_LANG:-ko}" = ko ]; then
  adb shell input touchscreen tap 148 422 </dev/null; sleep 3; cap reading-graph "$2" "$3"
fi
adb shell input touchscreen tap $year </dev/null; sleep 4; cap year "$2" "$3"
adb shell input keyevent BACK </dev/null; sleep 1; adb shell input keyevent BACK </dev/null
# 페블만: 맨 앞 책을 길게 눌러 상세 → `완독` 을 눌러 별점·감상 메뉴(mock 의 별점·감상이 채워져 뜬다). 완독은 누르지 않고 닫는다
if [ "$size" = 1072x1456 ]; then
  sleep 2
  adb shell input touchscreen swipe 215 400 215 400 900 </dev/null; sleep 3
  adb shell input touchscreen tap 116 1045 </dev/null; sleep 3; cap review "$2" "$3"
  adb shell input keyevent BACK </dev/null; sleep 1
fi
# 페블 한국어만: README 의 책 상세(완독한 『1984』)·모든 앱·숨긴 앱. 밖에 열리지 않은 화면이라 root 로 연다
if [ "$size" = 1072x1456 ] && [ "${SITE_LANG:-ko}" = ko ]; then
  open() { adb shell am start -n com.woody.pebbledesk/."$@" </dev/null >/dev/null; sleep 4; }
  open AppListActivity; cap apps "$2" "$3"
  open AppListActivity --es mode HIDDEN; cap hidden "$2" "$3"
  open YearBooksActivity; adb shell input touchscreen tap 409 725 </dev/null; sleep 3; cap book-detail "$2" "$3"
  adb shell input keyevent BACK </dev/null; sleep 1; adb shell input keyevent HOME </dev/null
fi

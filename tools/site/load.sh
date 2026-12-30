#!/bin/bash
# 홈페이지 캡처: mock.py 가 만든 DB·표지와 설정을 에뮬의 디버그 빌드에 넣고 홈을 띄운다.
#   ANDROID_SERIAL=emulator-5554 tools/site/load.sh <mock.py 출력 폴더>
# 홈의 책 앱 이름이 보이려면 이북 앱(이름만 있는 빈 앱이라도)이 깔려 있어야 한다.
set -e
case "$ANDROID_SERIAL" in emulator-*) ;; *) echo "ANDROID_SERIAL=emulator-… 로 에뮬을 지정하세요(실기기 금지)" >&2; exit 1 ;; esac
P=com.woody.pebbledesk
D=/data/user_de/0/$P
adb shell rm -rf /data/local/tmp/mock </dev/null
adb push "$1" /data/local/tmp/mock </dev/null >/dev/null
adb shell chmod -R a+rX /data/local/tmp/mock </dev/null
# 설정: 올해 읽은 책 격자. 자주 쓰는 앱은 격자 한 줄(`줄` 낮춤, mock 책의 이북 앱 넷). 앱 언어는 SITE_LANG(없으면 한국어)대로.
# HIDDEN="패키지/화면 …" 이면 그 앱들을 숨긴 앱으로(README 의 숨긴 앱 화면)
kindle='"com.amazon.kindle/.UpgradePage"'
libby='"com.overdrive.mobile.android.libby/com.overdrive.mobile.android.nautilus.ui.Activity_Main"'
koreader='"org.koreader.launcher/.MainActivity"'
moon='"com.flyersoft.moonreader/.ActivityMain"'
favs="[$kindle,$libby,$koreader,$moon]"
chinese="[\"com.tencent.weread.eink/com.tencent.weread.LauncherActivity\",$kindle,$koreader,$moon]"
case "$SITE_LANG" in
  en) language=en ;;
  zh-cn) language=zh-Hans; favs=$chinese ;;
  zh-tw) language=zh-Hant; favs=$chinese ;;
  *) language=ko; favs='["kr.co.kyobobook.KEL/com.kyobo.ebook.kel.ui.intro.IntroActivity","kr.co.millie.eink/.SplashActivity","com.initialcoms.ridi/com.ridi.books.viewer.main.activity.SplashActivity","kr.co.aladin.ebook/.SplashActivity"]' ;;
esac
if [ -n "$CUSTOM_HOME" ]; then  # 꾸민 홈은 앱 여덟 개(두 줄)
  kobo='"com.kobobooks.android/.Main"'
  readest='"com.bilingify.readest/.MainActivity"'
  librera='"com.foobnix.pdf.reader/.Main"'
  bookfusion='"com.bookfusion.android.reader/.Main"'
  case "$SITE_LANG" in
    en) more="$kobo,$readest,\"com.hoopladigital.android/.Main\",$bookfusion" ;;
    zh-cn) more="$readest,$librera,$bookfusion,\"com.rookiestudio.perfectviewer/.Main\"" ;;
    zh-tw) more="$kobo,$readest,$librera,$bookfusion" ;;
    *) more="$kindle,$koreader,$moon,\"com.yes24.library.eink/com.yes24.library.MainActivity\"" ;;
  esac
  favs="${favs%]},$more]"
fi
hidden=""
if [ -n "$HIDDEN" ]; then
  hidden="    <set name=\"hidden\">"
  for k in $HIDDEN; do hidden="$hidden<string>$k</string>"; done
  hidden="$hidden</set>"
fi
# CUSTOM_HOME=<preset> 이면 홈 모양 `직접` 을 custom_homes.py 의 틀(frames)·꾸미기(styles)·사진(wallpaper.jpg·widget_bg_quote.jpg)·글꼴(font_*)로 꾸민다
custom=""
if [ -n "$CUSTOM_HOME" ]; then
  here=$(dirname "$0"); preset="/tmp/pebble-custom-$ANDROID_SERIAL"; rm -rf "$preset"
  "${PY:-python3}" "$here/custom_homes.py" "$CUSTOM_HOME" "$preset"
  frames=$(cat "$preset/frames.txt")
  styles=$(cat "$preset/styles.txt")
  custom="    <string name=\"home_style\">custom</string>
    <string name=\"home_frames\">$frames</string>
    <string name=\"home_widget_styles\">$styles</string>
    <int name=\"wallpaper_strength\" value=\"80\" />"
fi
cat > "/tmp/pebble-home-$ANDROID_SERIAL.xml" <<EOF
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <boolean name="onboarded" value="true" />
    <string name="language">$language</string>
    <boolean name="fav_grid" value="true" />
    <boolean name="fav_short" value="$([ -n "$CUSTOM_HOME" ] && echo false || echo true)" />
$hidden    <boolean name="year_grid" value="true" />
    <string name="favorite_list">$favs</string>
    <string name="update_skip">9.9.9</string>
$custom
</map>
EOF
adb push "/tmp/pebble-home-$ANDROID_SERIAL.xml" /data/local/tmp/mock/home.xml </dev/null >/dev/null
adb shell chmod 644 /data/local/tmp/mock/home.xml </dev/null
adb shell appops set $P GET_USAGE_STATS allow </dev/null
adb shell input keyevent HOME </dev/null; sleep 1
adb shell am start -a android.settings.SETTINGS </dev/null >/dev/null 2>&1; sleep 2
pid=$(adb shell pidof $P </dev/null | tr -d '\r')
[ -n "$pid" ] && adb shell "run-as $P kill $pid" </dev/null || true
for _ in $(seq 1 20); do [ -z "$(adb shell pidof $P </dev/null | tr -d '\r')" ] && break; sleep 0.5; done
adb shell "run-as $P sh -c 'rm -rf $D/databases/pebble.db* $D/files/books && mkdir -p $D/databases $D/files/books && cp /data/local/tmp/mock/pebble.db $D/databases/ && cp /data/local/tmp/mock/books/* $D/files/books/ && cp /data/local/tmp/mock/home.xml $D/shared_prefs/home.xml'" </dev/null
# 앞선 꾸민 홈이 남긴 배경·위젯 사진을 지운다(배경 사진은 파일만 있어도 보통 홈에 그려진다)
adb shell "run-as $P sh -c 'rm -f $D/files/wallpaper.jpg $D/files/widget_photo*.jpg $D/files/widget_bg*.jpg'" </dev/null
if [ -n "$CUSTOM_HOME" ]; then
  adb shell rm -rf /data/local/tmp/custom </dev/null
  adb push "$preset" /data/local/tmp/custom </dev/null >/dev/null
  adb shell chmod -R a+rX /data/local/tmp/custom </dev/null
  adb shell "run-as $P sh -c '
    mkdir -p $D/files/fonts
    for f in /data/local/tmp/custom/font_*; do cp \$f $D/files/fonts/\${f##*/font_}; done
    [ -f /data/local/tmp/custom/wallpaper.jpg ] && cp /data/local/tmp/custom/wallpaper.jpg $D/files/wallpaper.jpg
    [ -f /data/local/tmp/custom/widget_bg_quote.jpg ] && cp /data/local/tmp/custom/widget_bg_quote.jpg $D/files/
    true'" </dev/null
fi
# 앱을 끄면 자동 추가(접근성) 서비스도 멈춰 홈이 `멈춰 있습니다` 창을 띄운다 → 에뮬에서 껐다 켠다(실기기에서는 하지 않는다)
adb shell settings put secure enabled_accessibility_services null </dev/null; sleep 2
adb shell settings put secure enabled_accessibility_services $P/$P.ReaderWatchService </dev/null
adb shell settings put secure accessibility_enabled 1 </dev/null; sleep 2
adb shell input keyevent KEYCODE_WAKEUP </dev/null  # 화면이 꺼져 있으면 검게 찍히고 첫 탭이 깨우는 데 쓰인다
adb shell am start -n $P/.HomeActivity </dev/null >/dev/null; sleep 5

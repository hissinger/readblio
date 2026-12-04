# Perfect Viewer(CremaPebble_A11_Play, /sdcard/Comics 의 CBZ 셋, Perfect Viewer 저장소 허용·Readblio 책 파일 읽기 켬): 앱 열기(마지막 책 이어 열기) →
# 왼쪽 눌러 두 번 넘기기 → 홈 → 파일로 `나루토 03.cbz` 열기 → 한 번 넘기기 → 홈. 화면은 읽지 않고 Perfect Viewer DB 로 맞춘다.
a shell am start -n com.rookiestudio.perfectviewer/.TStartup >/dev/null; sleep 6
shot 1-viewer
tap 75 700 2
tap 75 700 2
home 5
a shell am start -a android.intent.action.VIEW -d "file:///storage/emulated/0/Comics/%EB%82%98%EB%A3%A8%ED%86%A0%2003.cbz" -n com.rookiestudio.perfectviewer/.TStartup >/dev/null; sleep 6
shot 2-file
tap 75 700 2
home 5

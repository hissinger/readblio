# Hoopla(도서관 계정 로그인, `CremaPebble_A13`): My Hoopla 의 빌린 책 줄이 하나일 때 표지의 ▶ 로 바로 열기 → 두 쪽 넘기기 → 두 쪽 되돌리기 → 나옴
#   → 줄을 눌러 책 상세 → Read → 나옴 → 홈. 읽는 화면은 화면 캡처를 막아 사진이 없다. 읽던 자리는 되돌려 둔다.
# Hoopla 만 강제 종료해 홈 탭에서 시작한다.
P=com.hoopladigital.android
a shell am force-stop $P
a shell am start -n $P/.MainActivity >/dev/null; sleep 14
tap 468 1383 5
shot 1-shelf
tap 142 630 10
tap 1040 760 2
tap 1040 760 4
tap 30 760 2
tap 30 760 4
key KEYCODE_BACK 5
shot 2-shelf
tap 700 630 5
shot 3-detail
tap 536 1170 9
key KEYCODE_BACK 5
shot 4-detail
home 4

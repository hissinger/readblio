# Hoopla 고정 쪽 전자책(`CremaPebble_A13`, 가장 최근에 읽은 빌린 책이 그림책이라 My Hoopla 첫 줄, 받아 두지 않은 것, 빌린 책은 여럿): 첫 줄 ▶(받는 동안 불러오는 화면)
#   → 여는 순간 메뉴의 제목으로 그 책 → 나옴 → 책 상세 → Read → 나옴 → Readblio 홈. 느린 네트워크로 불러오는 화면을 늘리려면 앞서 `adb emu network speed 400`.
P=com.hoopladigital.android
a shell am start -n $P/.MainActivity >/dev/null; sleep 4
tap 468 1383 5
shot 1-shelf
tap 142 630 25
key KEYCODE_BACK 4
shot 2-shelf
tap 700 630 6
tap 536 1090 12
key KEYCODE_BACK 3
tap 75 117 3
a shell am start -n com.woody.pebbledesk/.HomeActivity >/dev/null; sleep 4
shot 3-home

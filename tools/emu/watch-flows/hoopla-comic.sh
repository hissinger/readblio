# Hoopla 만화(`CremaPebble_A13`, 전자책과 만화를 한 권씩 빌려 가장 최근에 읽은 만화가 My Hoopla 의 첫 줄): 첫 줄의 ▶ 로 바로 열기(▶ 가 둘이어도 누른 만화로 기록) → 나옴
#   → 첫 줄을 눌러 책 상세 → Read → 세 쪽 넘기기 → 되돌리기 → 나옴 → 상세를 닫아 My Hoopla → Readblio 홈.
P=com.hoopladigital.android
a shell am force-stop $P
a shell am start -n $P/.MainActivity >/dev/null; sleep 14
tap 468 1383 5
shot 1-shelf
tap 142 630 8
key KEYCODE_BACK 4
tap 700 630 5
shot 2-detail
tap 536 1180 8
for i in 1 2 3; do a shell input swipe 900 700 150 700 200; sleep 1.5; done; sleep 3
for i in 1 2 3; do a shell input swipe 150 700 900 700 200; sleep 1.5; done
key KEYCODE_BACK 4
tap 75 117 4
shot 3-shelf
a shell am start -n com.woody.pebbledesk/.HomeActivity >/dev/null; sleep 4
shot 4-home

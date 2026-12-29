# WEBTOON(네이버 웹툰 글로벌판, 로그인 없이. `CremaPebble_A13`): My › Recent 첫 칸의 Continue → 나옴 → 『Tower of God』 상세(링크)의 탭 줄을 끌어 내렸다(표지) 다시 민 채로 화 열기 → 나옴
#   → 그대로 다시 열기 → 나옴 → 홈. Recent 첫 칸은 마지막에 읽은 작품이다.
P=com.naver.linewebtoon
link() { a shell am start -a android.intent.action.VIEW -d "'$1'" $P >/dev/null; sleep "$2"; }
a shell am force-stop $P
link "linewebtoon://main/my" 18
shot 1-recent
tap 980 386 7
key KEYCODE_BACK 3
link "linewebtoon://episodeList/webtoon?titleNo=95" 12
# 읽던 작품은 회차 목록까지 밀린 채 열린다: 위 탭 줄을 끌어 내려 표지를 자르게 하고 다시 민다
a shell input swipe 700 185 700 1100 600; sleep 7
shot 2-detail
a shell input swipe 536 1200 536 300 400; sleep 3
shot 3-collapsed
tap 536 1200 7
key KEYCODE_BACK 4
tap 536 1200 7
key KEYCODE_BACK 3
home 4

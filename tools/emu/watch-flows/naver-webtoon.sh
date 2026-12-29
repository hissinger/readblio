# 네이버 웹툰(국내판, 로그인 없이. `CremaPebble_A13`): MY › 최근 본 첫 칸의 이어보기 → 나옴 → 『화산귀환』 상세(링크) → 회차 목록의 한 화 → 메뉴 → 나옴
#   → 다시 그 자리 → 나옴 → 홈. 시작 화면(광고)이 몇 초 떠 있어 처음에 오래 기다린다. 『화산귀환』 은 읽던 것(처음 읽는 작품은 회차 목록 대신 `뷰어에서 이어보기` 가 뜬다).
P=com.nhn.android.webtoon
link() { a shell am start -a android.intent.action.VIEW -d "'$1'" $P >/dev/null; sleep "$2"; }
a shell am force-stop $P
link "webtoonkr://my/recentWebtoon" 18
shot 1-recent
tap 1007 535 7
key KEYCODE_BACK 3
link "webtoonkr://contentList?version=3&titleId=769209&league=WEBTOON" 12
shot 2-detail
tap 400 552 7
tap 536 700 3
key KEYCODE_BACK 4
tap 400 552 7
key KEYCODE_BACK 3
home 4

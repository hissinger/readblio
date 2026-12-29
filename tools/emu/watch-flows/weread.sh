# WeRead(`CremaPebble_A11_Play_WeRead`, 사용자가 위챗으로 로그인. 책장에 『红楼梦（人民文学版）』 하나): 첫 화면 둘째 표지(제목 없음 → 책 모름) → 나옴 → 책장 첫 칸(그 책) → 홈.
# 떠 있던 화면을 이어 보여 주므로 WeRead 만 강제 종료하고, 그래도 읽던 책으로 돌아오므로 뒤로 나갔다 다시 연다. 본문은 누르지 않는다(점선 밑줄을 누르면 다른 독자의 글이 뜬다).
P=com.tencent.weread.eink
a shell am force-stop $P
launch $P 7
key KEYCODE_BACK 2
launch $P 4
tap 67 1404 3
shot 1-discover
tap 405 570 6
shot 2-viewer
key KEYCODE_BACK 3
tap 202 1404 3
shot 3-shelf
tap 143 345 6
shot 4-viewer
home 4

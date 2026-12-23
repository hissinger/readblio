# Readwise Books(`CremaPebble_A11_Play_Readwise`, 사용자가 로그인. 올린 시험 EPUB 둘 『Winter Garden: A Test Story』·『Harbor Lantern Test』):
# Library → 둘째 칸 상세 → Read → 쪽 넘김 → 메뉴(장 제목은 책이 아니다) → 나옴 → 상세 닫음 → 첫 칸 상세만 보고 닫음 → 아래 막대 가운데(마지막 책) → 홈.
# 아래 막대 탭 수는 마지막 책이 있으면 다섯(가운데가 그 책)이다.
# 떠 있던 화면을 이어 보여 주므로 Readwise Books 만 강제 종료해 Home 에서 시작한다(Library 가 떠 있을 때 그 탭을 또 누르면 찾기 화면이 뜬다).
P=com.bookwise
a shell am force-stop $P
launch $P 10
tap 717 1400 5
shot 1-library
tap 344 950 4
shot 2-detail
tap 766 777 6
tap 1000 700 2
shot 3-viewer
tap 536 700 3
shot 4-menu
tap 59 60 5
tap 1008 210 3
tap 128 950 4
tap 1008 210 2
tap 535 1395 6
shot 5-tray
home 4

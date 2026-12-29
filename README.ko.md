# Readblio — 안드로이드 이북리더기 런처

1.8.1 까지의 이름은 Pebble Desk 다.

**이북리더기를 위한 전자잉크 런처.** 교보도서관·밀리의서재·킨들 같은 이북 앱에서 편 책이 홈 화면에 들어오고, 책마다 읽은 시간이 남는다. → [readblio.com](https://readblio.com/)

[English](README.md)

<p align="center"><img src="docs/screenshots/hero-ko.png" width="720" alt="크레마 페블과 BOOX 팔마의 홈 화면: 읽고 있는 책 데미안, 함께 읽는 책 세 권, 자주 쓰는 앱, 오늘 38분 · 14일째"></p>

## 기능

- **지금 읽는 책을 홈에**: 표지·제목·저자·진행률·반납일을 크게. 다른 책은 `함께 읽는 책` 줄에. 책을 누르면 그 앱이 열린다.
- **읽는 책 자동 추가**: [지원하는 앱](#지원하는-앱)에서 책을 펴면 표지와 함께 홈에 들어온다. 다른 앱의 책은 제목·저자만 적어 직접 넣고(인터넷 없이), 표지는 나중에 찾거나 기기의 사진에서 골라 붙인다.
- **책마다 읽은 시간**: 읽는 화면이 떠 있던 시간만 센다. 홈에 오늘 읽은 시간과 연속일, 독서 기록에 4주 달력·그래프, 하루 목표, 주·월·해 합계. 읽다 잠들어 시간이 늘었으면 달력에서 그날을 눌러 고치고, 종이책으로 읽은 시간도 넣는다.
- **완독**: 반 개 단위 별점과 짧은 감상. 다시 읽으면 회차마다 기록이 따로 남는다.
- **올해 읽은 책**: 그해 읽었거나 완독한 책을 목록·표지 격자로. 지난해도 고를 수 있다.
- **월간 결산**: 한 달 동안 읽은 시간과 책을 표지와 함께 그림 한 장으로. 파일로 저장하거나 다른 앱으로 보낸다(올해 읽은 책 › 메뉴 › `월 독서 결산`).
- **카테고리**: 책마다 카테고리(소설·공부·만화 등)를 하나 이상 붙여 독서 기록·올해 읽은 책·결산을 카테고리별로 보거나, 어떤 카테고리는 통계에서 뺀다. 올해 읽은 책에서 여러 권을 골라(책을 길게 누름) 카테고리를 한꺼번에 붙이거나 지울 수 있다.
- **자주 쓰는 앱·모든 앱**: 직접 정한 순서와 이름, 목록·격자(한 줄 4~6칸, 앱 이름 끄기), 높이 두 가지(낮추면 읽는 책 표지가 커진다). 모든 앱은 쪽으로 나누고 색인 글자로 건너뛴다. 안 쓰는 앱은 숨긴다.
- **전자잉크에 맞춤**: 흑백, 애니메이션 없음, 스크롤 대신 쪽, 바뀐 곳만 다시 그린다. 기기 버튼(음량 키·페이지 버튼)으로 쪽을 넘기려면 설정에서 직접 눌러 정한다.
- **화면**: 글자 크기 70–150%·줄 간격 80–150%, 컬러 전자잉크용 색 테마 여섯 가지, 아이콘 팩(Arcticons 등)·앱마다 아이콘 바꾸기, 가로 화면·바형 화면.
- **홈 배경 사진**: 고른 사진을 홈 바탕에 깔고 진하기를 조절한다(흑백 테마에서는 회색으로).
- **잠금 화면 표지**: 지금 읽는 책 표지를 고른 그림 파일에 계속 덮어쓴다. 기기에서 그 파일을 잠금 화면 그림으로 골라 두면 책을 바꿀 때 잠금 화면도 바뀐다(파일을 다시 읽는 기기만). 표지 아래에 제목·저자·진행률을 함께 넣을 수도 있다.
- **기기**: 크레마 페블 기준으로 만들고, 다른 안드로이드 전자잉크 기기(BOOX·메이북 등)는 같은 폭으로 맞춘다.
- **기기 안에만**: 기록은 밖으로 보내지 않는다. 업데이트는 앱 안에서 받아 설치한다.

| 홈 | 독서 기록 | 독서 기록(그래프) | 올해 읽은 책 |
|---|---|---|---|
| <img src="docs/screenshots/home.png" width="180"> | <img src="docs/screenshots/reading.png" width="180"> | <img src="docs/screenshots/reading-graph.png" width="180"> | <img src="docs/screenshots/year.png" width="180"> |
| **책 상세** | **모든 앱** | **숨긴 앱** | **설정** |
| <img src="docs/screenshots/book-detail.png" width="180"> | <img src="docs/screenshots/apps.png" width="180"> | <img src="docs/screenshots/hidden.png" width="180"> | <img src="docs/screenshots/settings.png" width="180"> |

## 지원하는 앱

앱마다 들어오는 책 정보(표지·제목·저자·진행률·반납일)는 설정 › 독서 › `자동 추가 안내`와 [docs/READER_APPS.md](docs/READER_APPS.md)에 있다.

<table>
<tr><td align="center" width="96"><img src="docs/screenshots/app-icons/kyobo-library.png" width="48"><br><sub>교보도서관</sub></td><td align="center" width="96"><img src="docs/screenshots/app-icons/kyobo-ebook.png" width="48"><br><sub>교보eBook</sub></td><td align="center" width="96"><img src="docs/screenshots/app-icons/millie.png" width="48"><br><sub>밀리의서재</sub></td><td align="center" width="96"><img src="docs/screenshots/app-icons/aladin.png" width="48"><br><sub>알라딘</sub></td><td align="center" width="96"><img src="docs/screenshots/app-icons/bookers.png" width="48"><br><sub>부커스</sub></td><td align="center" width="96"><img src="docs/screenshots/app-icons/ridi.png" width="48"><br><sub>리디</sub></td><td align="center" width="96"><img src="docs/screenshots/app-icons/yes24-library.png" width="48"><br><sub>YES24 전자도서관</sub></td></tr>
<tr><td align="center" width="96"><img src="docs/screenshots/app-icons/myyes.png" width="48"><br><sub>my YES</sub></td><td align="center" width="96"><img src="docs/screenshots/app-icons/yes24-ebook.png" width="48"><br><sub>YES24 eBook</sub></td><td align="center" width="96"><img src="docs/screenshots/app-icons/eco.png" width="48"><br><sub>이씨오 범용뷰어 3.0</sub></td><td align="center" width="96"><img src="docs/screenshots/app-icons/moonreader.png" width="48"><br><sub>Moon+ Reader</sub></td><td align="center" width="96"><img src="docs/screenshots/app-icons/ezviewer.png" width="48"><br><sub>이지뷰어</sub></td><td align="center" width="96"><img src="docs/screenshots/app-icons/cherieviewer.png" width="48"><br><sub>채리뷰어</sub></td><td align="center" width="96"><img src="docs/screenshots/app-icons/woojoo.png" width="48"><br><sub>우주뷰어</sub></td></tr>
<tr><td align="center" width="96"><img src="docs/screenshots/app-icons/kindle.png" width="48"><br><sub>Kindle</sub></td><td align="center" width="96"><img src="docs/screenshots/app-icons/libby.png" width="48"><br><sub>Libby</sub></td><td align="center" width="96"><img src="docs/screenshots/app-icons/koreader.png" width="48"><br><sub>KOReader</sub></td><td align="center" width="96"><img src="docs/screenshots/app-icons/readest.png" width="48"><br><sub>Readest</sub></td><td align="center" width="96"><img src="docs/screenshots/app-icons/bookfusion.png" width="48"><br><sub>BookFusion</sub></td><td align="center" width="96"><img src="docs/screenshots/app-icons/playbooks.png" width="48"><br><sub>Google Play 북</sub></td><td align="center" width="96"><img src="docs/screenshots/app-icons/mihon.png" width="48"><br><sub>Mihon</sub></td></tr>
<tr><td align="center" width="96"><img src="docs/screenshots/app-icons/kahon.png" width="48"><br><sub>Kahon</sub></td><td align="center" width="96"><img src="docs/screenshots/app-icons/komikku.png" width="48"><br><sub>Komikku</sub></td><td align="center" width="96"><img src="docs/screenshots/app-icons/kobo.png" width="48"><br><sub>Kobo</sub></td><td align="center" width="96"><img src="docs/screenshots/app-icons/futon.png" width="48"><br><sub>Futon</sub></td><td align="center" width="96"><img src="docs/screenshots/app-icons/kotatsu.png" width="48"><br><sub>Kotatsu</sub></td><td align="center" width="96"><img src="docs/screenshots/app-icons/kotatsu-redo.png" width="48"><br><sub>Kotatsu Redo</sub></td><td align="center" width="96"><img src="docs/screenshots/app-icons/librera.png" width="48"><br><sub>Librera</sub></td></tr>
<tr><td align="center" width="96"><img src="docs/screenshots/app-icons/librerax.png" width="48"><br><sub>LibreraX</sub></td><td align="center" width="96"><img src="docs/screenshots/app-icons/wattpad.png" width="48"><br><sub>Wattpad</sub></td><td align="center" width="96"><img src="docs/screenshots/app-icons/bookcube.png" width="48"><br><sub>북큐브</sub></td><td align="center" width="96"><img src="docs/screenshots/app-icons/pocketbook.png" width="48"><br><sub>PocketBook</sub></td><td align="center" width="96"><img src="docs/screenshots/app-icons/naver-series.png" width="48"><br><sub>네이버 시리즈</sub></td><td align="center" width="96"><img src="docs/screenshots/app-blank.png" width="48"><br><sub>BOOX 기본 리더</sub></td><td align="center" width="96"><img src="docs/screenshots/app-blank.png" width="48"><br><sub>iReader 기본 리더</sub></td></tr>
<tr><td align="center" width="96"><img src="docs/screenshots/app-icons/ridipaper.png" width="48"><br><sub>리디페이퍼 4 기본 앱</sub></td><td align="center" width="96"><img src="docs/screenshots/app-icons/kakao-page.png" width="48"><br><sub>카카오페이지</sub></td><td align="center" width="96"><img src="docs/screenshots/app-icons/perfect-viewer.png" width="48"><br><sub>Perfect Viewer</sub></td><td align="center" width="96"><img src="docs/screenshots/app-icons/welaaa.png" width="48"><br><sub>윌라</sub></td><td align="center" width="96"><img src="docs/screenshots/app-icons/comicdrive.png" width="48"><br><sub>ComicDrive</sub></td><td align="center" width="96"><img src="docs/screenshots/app-icons/readwise-books.png" width="48"><br><sub>Readwise Books</sub></td><td align="center" width="96"><img src="docs/screenshots/app-icons/hoopla.png" width="48"><br><sub>Hoopla</sub></td></tr>
<tr><td align="center" width="96"><img src="docs/screenshots/app-icons/weread.png" width="48"><br><sub>WeRead</sub></td><td align="center" width="96"><img src="docs/screenshots/app-icons/naver-webtoon.png" width="48"><br><sub>네이버 웹툰</sub></td></tr>
</table>

## 설치

1. [Releases](https://github.com/hissinger/readblio/releases)에서 `Readblio-<판>-release.apk` 를 받아 기기의 파일 관리자에서 눌러 설치한다. 다음 판부터는 설정 › 정보 › `업데이트`에서 받는다.
2. 설정 › 앱 관리 › `기본 홈 앱`에서 Readblio 를 고른다.
3. 처음 뜰 때 `시작하기`가 기본 기능 두 가지를 켜게 한다: **읽는 책 자동 추가**(안드로이드 접근성)와 **오늘 읽은 시간**(사용 기록 액세스). 안드로이드 13 이상에서 파일로 깐 앱은 먼저 앱 정보에서 **제한된 설정 허용**이 필요할 수 있다.

문제가 생기면 [docs/TROUBLESHOOTING.md](docs/TROUBLESHOOTING.md)를 보고, 그래도 안 되면 설정 › `기기 정보` 화면을 사진으로 찍어 보낸다.

## 권한

| 권한 | 쓰는 곳 |
|---|---|
| 접근성 서비스 (선택) | 읽는 책 자동 추가. 지원하는 이북 앱 화면만, 책 정보(제목·저자·진행률·반납일·표지)만 읽고 본문은 보지 않는다 |
| 사용 기록 액세스 (선택) | 오늘 읽은 시간 |
| 모든 파일에 액세스 (선택) | `책 파일 읽기`: KOReader 의 기록, 책 파일의 표지, Readest 데이터. 배경·위젯·표지에 쓸 사진 고르기. 읽기만 한다 |
| 인터넷 | 표지 검색, 책장 · 책 탑 위젯의 책등 그림·책 크기 받기(위젯을 넣었을 때, 책등을 `제목` 으로 하면 받지 않는다. 위젯에 보이는 책의 제목·저자를 YES24와, 외국 책은 Open Library 에 보낸다), 업데이트 확인, 만화 표지 풀기 도구(libarchive) 받기 |

## 후원

Readblio 가 마음에 드셨다면 커피 한 잔으로 응원해 주세요: [카카오페이](https://qr.kakaopay.com/FDngUrL7d) · [Ko-fi](https://ko-fi.com/hissinger) · [Buy Me a Coffee](https://buymeacoffee.com/hissinger). 기기에서는 설정 › 정보 › `커피 사주기`에 셋의 QR 이 있어 휴대폰 카메라로 찍으면 열린다.

## 빌드

Android Studio의 JDK로 빌드한다(minSdk 28, targetSdk 34).

```bash
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
./gradlew assembleRelease
adb install -r app/build/outputs/apk/release/Readblio-<판>-release.apk
```

화면 규격과 동작의 기준은 [DESIGN.md](DESIGN.md), 기기별 호환 조사는 [docs/DEVICES.md](docs/DEVICES.md)에 있다.

## 라이선스

[PolyForm Strict 1.0.0](LICENSE). 개인 용도(취미·공부·연구)와 비영리 단체(학교·공공기관·자선 단체 등)는 쓸 수 있다. 다시 배포하는 것(고친 판, APK 사본 포함)은 허용하지 않는다. 앱은 이 저장소의 [Releases](https://github.com/hissinger/readblio/releases)에서 받는다. 풀 리퀘스트는 받지 않는다.

추가 허락: 개인적·비상업적 용도로 자기가 쓰려고 고치는 것은 된다. 고친 판은 어떤 형태로도(소스 코드·공개 포크·패치·APK) 배포할 수 없다. 고친 것은 자기 컴퓨터나 비공개 저장소에만 둔다. 이 저장소의 GitHub 포크는 공개이므로, 고친 것을 포크에 올리면 배포가 된다. 고친 빌드는 지원하지 않는다.

상업적 이용(판매, 유료 제품·서비스·기기에 넣기, 회사의 영리 업무에 쓰기 등)은 허용하지 않는다. 필요하면 [GitHub 이슈](https://github.com/hissinger/readblio/issues)로 따로 문의한다.

`docs/screenshots/` 의 화면 그림에 보이는 책 표지·다른 앱 아이콘과, `hero-*.png` 의 기기 틀(크레마 페블은 YES24 상품 사진, BOOX 팔마는 BOOX 공식 사진)은 위 라이선스가 아니며 각 권리자의 것이다.

완독 도장 그림(`app/src/main/res/drawable-nodpi/stamp_completed.png`)은 위 라이선스가 아니다. Pixabay의 [TheDigitalArtist 'Approved Stamp'](https://pixabay.com/illustrations/approved-stamp-approval-business-5254258/)([Pixabay Content License](https://pixabay.com/service/license-summary/))를 고친 것이다(가운데 글자를 `COMPLETED`로, 흑백, `tools/stamp_completed.py`).

만화 표지 압축 해제용 libarchive 의 Java 부분(`app/src/main/java/me/zhanghai/android/libarchive/`)은 [libarchive-android](https://github.com/zhanghai/libarchive-android)(Apache-2.0)를 가져와 네이티브 라이브러리를 부르는 한 줄만 고친 것이다. 네이티브 라이브러리 `libarchive-jni.so` 는 앱에 넣지 않고 사용자가 설정에서 받는다(이 저장소의 릴리스 [`libarchive-1.1.7`](https://github.com/hissinger/readblio/releases/tag/libarchive-1.1.7), 그 안의 libarchive·bzip2·xz·lz4·zstd·Mbed TLS·zlib 라이선스는 같은 릴리스의 `NOTICE.txt`, 만드는 법은 `tools/libarchive/make-assets.sh`).

시작하기 화면의 예시 책 표지(`app/src/main/res/drawable-nodpi/sample_cover.jpg`)는 윤동주 『하늘과 바람과 별과 시』(정음사, 1948) 초판 표지로, 국립한글박물관 아카이브의 스캔을 Wikimedia Commons 에 올린 [퍼블릭 도메인 파일](https://commons.wikimedia.org/wiki/File:%EC%9C%A4%EB%8F%99%EC%A3%BC_%ED%95%98%EB%8A%98%EA%B3%BC_%EB%B0%94%EB%9E%8C%EA%B3%BC_%EB%B3%84%EA%B3%BC_%EC%8B%9C_(%EC%B4%88%ED%8C%90%EB%B3%B8,_1948).pdf)을 흑백으로 줄인 것이다(`tools/sample_cover.py`).

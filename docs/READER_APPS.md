# 이북 앱 분석 노트 (크레마 페블)

Readblio 가 이북 앱에서 무엇을 알아내고 무엇을 할 수 있는지 조사한 기록이다.
방법: 기기에 깔린 앱의 매니페스트·디컴파일 코드(jadx), 기기의 사용 기록(`dumpsys usagestats`)·알림·저장소 목록, 커널·이벤트 로그.
2026-10 기준 버전. 실제로 실행해 보지 않은 것은 **(미확인)** 으로 표시했다. 사용자는 주로 **교보도서관·밀리의서재** 를 쓴다.

## 한눈에

| 앱 | 읽는 화면(사용 기록으로 구분) | 특정 책 바로 열기 | 서재 열기 | 핀 바로가기 | 받은 책 위치 |
|---|---|---|---|---|---|
| 교보도서관 `kr.co.kyobobook.KEL` | O | X | 그냥 열면 서재 | X | `Android/data` (런처 접근 불가) |
| 밀리의서재 `kr.co.millie.eink` | O | ? (코드 암호화) | `BookshelfActivity` 직접 실행 (미확인) | X | 앱 전용 저장소 |
| 알라딘 `kr.co.aladin.ebook` | O | O (알라딘 상품번호) | O | O | `Android/data` |
| 리디 `com.initialcoms.ridi`(원스토어판 `com.ridi.books.onestore`) | O | O (리디 책 번호) | O `ridi://Library` | O | 앱 전용 저장소 |
| 리디페이퍼 4 앱 `com.ridi.paper`(RIDIPAPER 4 기기의 리디 앱 RP400_1.0.9, 32비트 ARM 만) | `EPubReaderActivityPaper` 등 | ? | 그냥 열면 서재(`MainActivityPaper`) | ? | 앱 전용 저장소 (미확인) |
| 교보eBook `com.kyobo.ebook.eink` | O | 기기 안 번호라 사실상 X | O `kyoboebookeink://mylibrary` | O | `Android/data` |
| 교보eBook 휴대폰 판 `com.kyobo.ebook.common.b2c` | O(크레마 판과 같은 화면 이름) | ? | ? | ? | ? |
| 밀리의서재 휴대폰 판 `kr.co.millie.millieshelf` | O | ? | ? | ? | 앱 전용 저장소 (미확인) |
| YES24 전자도서관 `com.yes24.library.eink`(휴대폰·태블릿판 `com.yes24.library`) | O(두 판 같은 뷰어 `com.yes24.ebook.fourth…EpubActivity`) | ? | ? | ? | 앱 전용 저장소 (미확인) |
| YES24 eBook `com.yes24.ebook.fourth`(휴대폰·태블릿용) | O | ? | ? | ? | 앱 전용 저장소 (미확인) |
| 문리더 `com.flyersoft.moonreader`(유료판 `com.flyersoft.moonreaderp`, 갤럭시 스토어판 `com.flyersoft.moonreaderpsum`. 내 파일, DRM 없음) | `ActivityTxt` | O (파일 위치를 알면 `ACTION_VIEW`) | O | X | 사용자가 둔 곳(공유 저장소) |
| 이지뷰어 `com.ezne.easyview.free`·`.n`·채리뷰어 `com.ezne.easyview.pro`(내 파일, DRM 없음) | `actViewText`·`actViewImage` | O (`file://` 를 `actMain` 으로, 읽던 쪽으로) | O | X | 사용자가 둔 곳(공유 저장소) |
| 킨들 `com.amazon.kindle`(휴대폰 판 하나, 한국어 없음) | O | ? | ? | ? | 앱 전용 저장소 (미확인) |
| Libby `com.overdrive.mobile.android.libby`(OverDrive, 휴대폰 판 하나) | X (액티비티 하나. 읽는 화면은 요소 `bifocalHolder`) | `https://libbyapp.com/…` 링크는 받는다 (책은 미확인) | ? | ? | 앱 전용 저장소 (미확인) |
| 네오리더 `com.onyx.kreader`(BOOX 기본 리더, 시스템 앱. 내 파일) | `ReaderTab1~4Activity`(책 하나에 탭 하나) | 파일 위치를 알면 `ACTION_VIEW` (미확인) | X (서재는 BOOX 런처 `com.onyx`) | X | 사용자가 둔 곳(공유 저장소) |
| KOReader `org.koreader.launcher`(F-Droid 판 `org.koreader.launcher.fdroid`. 오픈소스, 내 파일) | X (파일 목록·읽는 화면이 `MainActivity` 하나. 열림·닫힘은 KOReader 가 남기는 파일로) | O (파일 위치를 알면 `ACTION_VIEW` `file://`, 읽던 쪽으로) | X (그냥 열면 마지막 화면) | X | 사용자가 둔 곳(공유 저장소) |
| Readest `com.bilingify.readest`(Bilingify, 오픈소스 Tauri 앱. 내 파일을 가져와 앱 데이터에 복사) | X (액티비티 하나. 읽는 화면은 웹 화면 안 HTML id `titlebar-close`·`gridcell-<해시>`) | O `readest://book/<해시>`(위젯과 같다, 이어 읽던 쪽으로) | O (그냥 열면 서재) | ? | 기본은 앱 전용 저장소. `데이터 위치 변경` 으로 공유 저장소에 둘 수 있다 |
| BookFusion `com.bookfusion.android.reader`(내 EPUB·PDF 를 올리거나 스토어에서. 계정 없이도 올려 읽을 수 있다) | `o.getLayoutResId`(EPUB)·`o.writePhotoListTofacebook_common_release`(PDF). 난독화 이름이라 판마다 바뀐다(2.24.0·2.23.15 확인) | X (읽는 화면은 앱 안에서만 열리고, 받는 링크는 로그인 `bookfusion://auth` 뿐) | 그냥 열면 Bookshelf(읽던 책이 떠 있었으면 그 책) | X | 앱 전용 저장소 (미확인) |
| 우주 `com.inno.woojoo`(우주뷰어, 이노스페이스원. Librera Reader 를 고친 내 파일 리더) | `HorizontalViewActivity`(책 넘김)·`VerticalViewActivity`(스크롤) | O (`file://` 를 `com.inno.OpenerActivity` 로, 읽던 쪽으로) | O (그냥 열면 내 서재) | X | 사용자가 둔 곳(공유 저장소). 우주 기록은 `/sdcard/Woojoo` |
| Google Play 북 `com.google.android.apps.books`(구글, 휴대폰 판 하나) | `com.google.android.apps.play.books.ebook.activity.ReadingActivity` | ? | 그냥 열면 홈 탭(읽던 책이 떠 있었으면 그 책) | ? | 앱 전용 저장소 (미확인) |
| Mihon `app.mihon`·Kahon `com.amanoteam.kahon`·Komikku `app.komikku`(만화, 오픈소스. Kahon·Komikku 는 Mihon 포크) | `eu.kanade.tachiyomi.ui.reader.ReaderActivity` | ? | 그냥 열면 마지막 화면 | X | 사용자가 고른 저장 폴더(로컬 만화 `<폴더>/local/<작품>/<화>.cbz`) |
| Futon `io.github.landwarderer.futon`·Kotatsu `org.koitharu.kotatsu`·Kotatsu Redo `io.github.kotatsuredo.kotatsu`(만화·소설, 오픈소스. Futon·Kotatsu Redo 는 Kotatsu 포크, Kotatsu 는 2025-11 저장소 보관·GitHub 릴리스·F-Droid 에서 내려감. Kotatsu Redo 의 화면 이름은 Kotatsu 그대로 `org.koitharu.kotatsu.…`) | `<이름공간>.reader.ui.ReaderActivity`(Futon 은 소설·PDF `novel.ui.reader.NovelReaderActivity`·`…pdf.PdfReaderActivity` 도) | ? | 그냥 열면 마지막 화면 | X | 앱 전용 폴더(`Android/data/…/files/manga`, 불러오기로 복사) |
| Librera `com.foobnix.pdf.reader`(무료, 광고)·Librera Pro `com.foobnix.pro.pdf.reader`(Play 유료, GitHub·F-Droid 판도 이 패키지. 오픈소스 내 파일 리더, 우주의 원본) | `com.foobnix.pdf.search.activity.HorizontalViewActivity`(책 넘김)·`org.ebookdroid.ui.viewer.VerticalViewActivity`(스크롤) | O (`file://` 를 `com.foobnix.OpenerActivity` 로, 읽던 쪽으로) | O (그냥 열면 라이브러리) | ? | 사용자가 둔 곳(공유 저장소). Librera 기록은 `/sdcard/Librera`(모든 파일 액세스가 없으면 `Download/Librera`) |
| LibreraX `com.librerax`(Librera 개발자가 새로 만든 내 파일 리더, Compose) | X (액티비티 하나 `ComposeMainActivity`. 읽는 화면은 쪽 막대가 있는 메뉴가 보이거나 누를 수 있는 것이 없는 동안) | O (LibreraX 가 쓰는 경로로: 허용한 폴더의 문서 주소, 다른 앱이 열어 준 책은 LibreraX 폴더의 사본 `file://`. 사용자 저장소의 `file://` 는 못 연다) | O (그냥 열면 라이브러리, 읽던 책이 있으면 읽는 화면) | ? | 사용자가 허용한 폴더(SAF). 기록은 앱 전용이라 읽을 수 없다 |
| 아이리더 기본 리더 `com.zhangyue.iReader.Eink`(掌阅 iReader SmartOS 기기의 시스템 앱. Tango·Ocean 5C 에서 확인) | `com.zhangyue.iReader.Eink.Activity.ActivityRead`·`ActivityReadP1` | O (`ActivityAliasOpenBook` 에 파일 경로 `file`) | O (`ActivityAliasBookShelf`. 실행 화면은 기기에 따라 서점 별칭) | X | 앱 전용 DB |
| Wattpad `wp.wattpad`(웹 소설, 로그인 필요. 한국 Play 스토어에 없음) | `wp.wattpad.reader.ReaderActivity` | O `wattpad://story/<이야기 번호>`(읽던 자리. 번호는 공개 검색으로) | 그냥 열면 이어 보기 | ? | 앱 전용 저장소 (미확인) |
| 이씨오 범용뷰어 3.0 `com.mackerly.eco.ecobookviewer3`(도서관 전자책 대출. Play 라이선스 확인이 있어 Play 스토어 없는 기기에서는 열리지 않음) | `com.mackerly.eco.viewer.ViewerActivity` | X (책 정보를 앱 안 화면끼리만 넘긴다) | 그냥 열면 내 서재(로그인한 도서관) | X | 없음(웹 뷰어 `epub.eco.co.kr` 로 그때그때 받는다) |
| 북큐브 `com.bookcube.bookplayer`(북큐브네트웍스 전자책 서점·웹소설·웹툰. `도서관` 탭으로 공공·대학 전자도서관 대출도. 웹툰은 서점 웹 화면에서 바로 본다) | `com.bookcube.ui.Epub30ViewerActivity`·`PdfViewerActivityGL`(옛 PDF 뷰어 `PdfViewerActivity`. 메뉴는 따로 `EpubMenuActivity`·`PdfMenuActivityGL`) | ? | 그냥 열면 내서재(설정 › 앱 실행 시 메인 설정) | ? | `Android/data`(`bookimg`·`bookshelf`) |
| PocketBook reader `com.obreey.reader`(Pocketbook International, 내 파일·PocketBook Cloud·스토어 책. 한국어 화면 없음) | `com.obreey.bookviewer.ReaderActivity`(책 종류와 상관없이 하나) | X (`LauncherBookOpenActivity` 는 PocketBook 안의 책 번호가 있어야, 파일은 `file://` 를 `StartActivity` 로) | O (그냥 열면 홈 탭) | ? | 사용자가 둔 곳(공유 저장소). 책 DB 는 안드로이드 11 부터 앱 전용 |
| 네이버 시리즈 `com.nhn.android.nbooks`·원스토어 판 `시리즈 완전판` `com.nhn.android.nbooks.full`(네이버웹툰, 웹소설 NOVEL·만화 COMIX. 로그인 필요. 원스토어 판은 2026-12-05 원스토어 쪽에서 26.112.1 로 Play 판과 같은 판) | `com.naver.series.feature.viewer.novel.activity.NovelViewerActivity`(웹소설)·`…viewer.comic.ui.viewer.ComicViewerActivity`(만화) | ? (`ViewerSchemeProxyActivity` 가 있다, 미확인) | O `naverbooks://mylibrary/recent`(보관함 › 최근 본. 그냥 열면 홈 탭) | ? | 앱 전용 저장소(받은 화, 대여 기간이 있다) |
| 카카오페이지 `com.kakao.page`·원스토어 판 `KakaoPage: Complete Edition` `com.kakao.page.onestore`(카카오엔터테인먼트, 웹툰·웹소설·책. 로그인 필요. 원스토어 판은 2026-12-05 원스토어 쪽에서 7.34.0 으로 Play 판과 같은 판) | `com.kakaoent.presentation.viewer.image.UserComicViewerActivity`(웹툰)·`…viewer.ViewerActivity`(웹소설)·`…viewer.epub.activity.UserEpubViewer2Activity`(책, 미확인) | ? (링크 `link-page.kakao.com`·`kakaopage://open/…` 을 `SchemeActivity` 가 받는다, 작품 바로 열기는 미확인) | O `kakaopage://open/inven/recent`(보관함 › 최근 본. 그냥 열면 마지막 화면) | ? | 앱 전용 저장소(받은 화) |
| Perfect Viewer `com.rookiestudio.perfectviewer`(Rookie001, 내 파일 만화 뷰어: 만화 압축 파일·PDF·EPUB·그림 폴더) | `com.rookiestudio.perfectviewer.viewer.TViewerMain`(앱을 열면 바로 뜨고 마지막 책을 이어 연다)·`TViewerMain1` | O (`file://` 를 `TStartup` 으로) | X (파일 탐색기 `TFileBrowser`·책장 `TBookshelf` 는 실행 화면이 아니다. 그냥 열면 마지막 책) | ? | 사용자가 둔 곳(공유 저장소). 기록 DB 는 저장소 쓰기 권한이 있으면 공유 저장소 `PerfectViewer/perfectviewer.db`, 없으면 앱 전용 |
| 윌라 `kr.co.influential.youngkangapp`(인플루엔셜, 오디오북·전자책·오디오 웹소설·클래스 구독. 로그인 필요) | `kr.co.influential.youngkangapp.scene.activity.epub.ui.ViewerMainActivity`(전자책. 오디오북·웹소설은 `PlayerActivity`) | ? | 그냥 열면 홈 탭(E-ink 모드는 읽고 있는 책) | ? | 앱 전용 저장소(받은 책) |
| ComicDrive `com.zuarinware.comicdrive`(Zuarinware, 만화 뷰어: 기기·SD 카드·클라우드·NAS·OPDS 의 CBZ·CBR·CB7·PDF·EPUB 등. 무료, 일부 기능 유료) | `com.zuarinware.comicdrive.MainActivity`(Compose 화면 하나, 읽는 화면도 그 안) | ? (파일 열기를 받는다, 미확인) | 그냥 열면 홈(계속 읽기·최근 추가됨) | X | 사용자가 둔 곳(공유 저장소·클라우드) |
| Readwise Books `com.bookwise`(Readwise, 책 앱: 산 책·올린 EPUB. 로그인 필요) | `com.bookwise.MainActivity`(React Native 화면 하나, 읽는 화면도 그 안) | 링크 `bookwise://read-book/…` 가 코드에 있으나 책 번호를 화면에서 알 수 없다 | 그냥 열면 보던 화면이나 Home | X | 앱 전용 저장소 |
| Hoopla `com.hoopladigital.android`(미국·캐나다 도서관 대출, 도서관 카드 로그인) | `.MainActivity`(Compose), 읽는 화면 `.book.BookReaderActivity` | 책 상세 링크 `https://www.hoopladigital.com/title/<번호>` 로 상세까지(홈의 빌린 책 칸에서 번호를 본 책만) | 그냥 열면 보던 화면이나 Home | X | 앱 전용 저장소 |
| WeRead(微信读书) e-ink 판 `com.tencent.weread.eink`(텐센트, 위챗 로그인 필요) | `com.tencent.weread.WeReadFragmentActivity`(첫 화면·책장·서평·검색) | O `weread://reading?bId=<책 번호>`(번호는 공개 검색에서) | 그냥 열면 보던 화면이나 첫 화면 | X | 앱 전용 저장소 |
| 네이버 웹툰 `com.nhn.android.webtoon`(국내판)·WEBTOON `com.naver.linewebtoon`(글로벌판, 한국 Play 스토어에 없다). 둘 다 로그인 없이 볼 수 있다 | 국내판 `com.naver.webtoon.viewer.ViewerActivity`, 글로벌판 `com.naver.linewebtoon.episode.viewer.WebtoonViewerActivity`·`…CanvasViewerActivity`·`…brandedepisode.BrandedEpisodeViewerActivity` | 작품 상세까지: `webtoonkr://contentList?version=3&titleId=<번호>&league=WEBTOON`(베스트도전 `BEST_CHALLENGE`), `linewebtoon://episodeList/webtoon?titleNo=<번호>`(CANVAS 는 `/challenge`) | O `webtoonkr://my/recentWebtoon`(MY › 최근 본), `linewebtoon://main/my` | X | 앱 전용 저장소(임시저장) |
| YES24 `com.yes24.ebook.einkstore`(my YES, 시스템 앱. USB 디버깅 중에는 쓸 수 없음) | O | X (스토어 상세만) | O | X | `Android/data` |

- 사용 기록에는 **앱·화면 이름과 시각만** 남는다. 어떤 책인지는 알 수 없다.
- 받은 책 파일은 안드로이드 11 이후 다른 앱이 `Android/data` 를 열 수 없고, 내용도 DRM 으로 암호화돼 있다(알라딘 책 폴더에 `encryption.xml`·`rights.xml`).

## 자동 추가: 앱별로 가져오는 것

설정 › 독서 › `자동 추가 안내` 의 앱별 안내(`ReaderGuide`)가 이 절을 사용자 말로 줄여 보인다(2026-10-22). 화면에는 어디서 오는지는 적지 않고 `자동으로 들어오는 책 정보` 로 들어오는지만 적고, 안 들어오는 것은 이유(앱이 막고 있음·구독·내 파일)를 함께 적는다. 여기에는 앱마다 같은 틀로 자세히 적는다.

- **권한**: 그 앱에 필요한 안드로이드 권한.
- **할 것**: 그 이북 앱에서 바꿔 둘 설정·보기 방식, 책을 여는 길.
- **표지 · 제목 · 저자 · 진행률 · 반납일**: 어디서(서재 칸·읽는 화면·메뉴·파일) 가져오는지, 못 가져오면 왜인지.
- **제약**: 그 밖에 알아 둘 것.

근거는 이 문서의 앱별 절과 DESIGN.md `읽는 책 자동 추가`. 요소 이름은 거기에 있다.

### 새 앱을 지원할지 정하는 기준 (2027-01-02 사용자 결정)

- **사용자가 해도 되는 것**: 정해진 화면에서 책을 눌러 열고, 메뉴를 띄워 읽기를 끝내는 것까지. 이것만으로 어떤 책인지 알 수 있어야 한다. **처음 여는 책도** 같아야 한다.
- **보류하는 것**: 읽은 뒤 다른 화면에 들르기, 책을 열 때마다 목차 열기, 정렬 바꾸기처럼 따로 기억해서 할 일이 있어야 하거나, 새 책은 그 방법으로 들어오지 않는 앱.
- **틀린 책보다 모르는 책이 낫다**: 짐작이 틀릴 수 있으면 책 모름으로 둔다.
- **하지 않는 것**: 이북 앱 화면을 대신 조작하기, 책 본문 읽기(책을 알아보는 지문으로도).

### 모든 앱 공통

- **권한**
  - 읽는 책 자동 추가 = 안드로이드 접근성에서 Readblio 켜기. 모든 앱에 필요하다(KOReader 도: 앱이 앞에 오는 것을 이것으로 안다).
  - 오늘 읽은 시간 = 사용 기록 액세스. 책별로 나누는 것은 자동 추가가 켜져 있어야 한다(꺼진 동안 읽은 시간은 책 없이 하루 합계·연속일에만). Libby 는 읽는 화면이 요소라 자동 추가가 꺼져 있으면 시간도 세지 않는다.
  - 책 파일 읽기 = 모든 파일에 액세스. KOReader 는 꼭 있어야 하고, 네오리더·이지뷰어·채리뷰어는 표지(이지뷰어·채리뷰어는 책 정보도)를 책 파일에서 꺼낼 때, Readest 는 데이터 폴더를 공유 저장소로 옮겼을 때 그 데이터를 읽을 때 쓴다. Perfect Viewer 는 꼭 있어야 한다(저장소의 Perfect Viewer DB 로 어떤 책인지·진행률을 알고, 그 책 파일에서 표지를 꺼내고 홈에서 바로 연다). 다른 앱은 쓰지 않는다.
- **표지**: 표지가 없는 책이 서재 화면에 보이면 그 칸의 표지 그림을 화면 캡처에서 잘라 온다(서재 썸네일 크기라 홈에서 크게 보면 조금 흐리다). 서재가 1.5초 그대로일 때 자르고, 서재를 잠깐만 보는 앱(알라딘·부커스·YES24 전자도서관·YES24 eBook·문리더·밀리 휴대폰 판·킨들·Libby)은 보이는 대로 1초에 한 번 자른다(YES24 eBook 은 탭을 넘기는 중에 찍지 않게 1초 넘게 전에 읽었을 때와 같은 자리일 때만). 목록에 없는 책의 표지도 잘라 두었다가(제목별 최근 12권, 메모리) 그 책을 펴면 붙인다. 화면 캡처(`AccessibilityService.takeScreenshot`)는 안드로이드 11 부터라 안드로이드 9·10 에서는 화면에서 자르는 표지가 모두 빈 표지다(책 파일·앱 데이터에서 꺼내는 표지는 들어온다. 자동 추가 안내도 9·10 에서는 표지 줄을 그렇게 바꿔 보인다, `ReaderGuide.Info.coverBefore11`). 표지를 못 가져오면 빈 표지로 그리고, 책 상세 › `책 정보 고치기` › `인터넷에서 표지 찾기`(인터넷 표지 검색, 한국어는 YES24)나 `기기에서 표지 고르기`(기기의 사진)로 바꾼다.
- **제목**: 서재에서 누른 칸, 또는 읽는 화면 메뉴의 제목. 사용자가 고친 제목은 앱이 보인 제목(`seen_title`)으로도 알아봐 되돌아가지 않는다.
- **저자**: 비어 있을 때만 채운다. 직접 넣거나 고친 저자는 덮지 않는다. 저자를 보이지 않는 앱은 직접 넣는다(같은 메뉴의 `저자 입력`).
- **진행률**: 화면에 보일 때만 바뀐다. 읽는 화면의 값을 서재보다 믿는다(서재 값이 늦는 앱은 서재 값을 쓰지 않는다).
- **반납일**: `반납 4일 남음`·`D-15`·`14일 남음`·`만료일: 14일` 을 본 날짜로 셈해 날짜로 저장하고, 홈·목록은 그날에 맞춰 `반납 N일 남음`·`오늘 반납`·`반납 기한 지남` 으로 보인다. 서재에 반납이 보이는 대여 앱만 있다.

### 앱별 한눈에

서재 = 서재 칸에서, 메뉴 = 읽는 화면에서 메뉴(가운데 누름)를 띄우면, 읽는 화면 = 메뉴 없이 늘, 파일 = 책 파일·앱 데이터에서, X = 가져오지 않음.

| 앱 | 표지 | 제목 | 저자 | 진행률 | 반납일 |
|---|---|---|---|---|---|
| 교보도서관 | 서재(표지 보기는 누른 칸, 반납일 글자가 찍힘) | 서재(목록 보기)·메뉴 | 서재(목록 보기) | 서재·읽는 화면(하단 정보) | 서재(표지 보기는 누른 칸) |
| 교보eBook·교보eBook(e-ink) | X | 메뉴 | X | 읽는 화면(하단 정보) | X |
| 밀리의서재(e-ink) | 서재 | 서재·메뉴·검색 상세 | 검색 상세만 | 서재·읽는 화면 | X |
| 밀리의서재(휴대폰) | 서재 | 서재(표지)·메뉴 | 서재 | 메뉴 | X |
| 알라딘 | 서재 | 서재(목록 보기)·메뉴·최근 읽은 책 | 서재(목록 보기) | 서재(목록 보기)·읽는 화면 | 서재(목록 보기) |
| 부커스(1.x) | 서재 | 서재·메뉴 | 서재(리스트 보기) | 서재·읽는 화면(하단 정보)·메뉴 | 서재 |
| 부커스(2.0 부터) | 책 상세 | 메뉴 | 서재·책 상세 | 읽는 화면 | 서재 |
| 리디·리디(원스토어) | 서재 | 메뉴 | X | 서재(목록 보기)·읽는 화면(하단 좌/우 정보)·메뉴, 웹소설·웹툰은 메뉴(화) | X |
| 리디페이퍼 4 앱 | 서재(최근 본 작품 줄) | 메뉴·서재(최근 본 작품 줄) | X | 서재(최근 본 작품 줄)·읽는 화면(하단 좌/우 정보)·메뉴 | X |
| YES24 전자도서관(e-ink·휴대폰) | 서재 | 서재·메뉴 | 서재 | 읽는 화면 | 서재 |
| my YES | X | 서재·메뉴 | 서재 | 읽는 화면 | 기간만료만 |
| YES24 eBook | 서재 | 서재·메뉴 | 서재 | 읽는 화면(하단 정보)·메뉴 | X |
| 문리더·문리더 Pro | 서재 | 서재·메뉴 | 서재(목록 보기)·메뉴 | 서재·읽는 화면 | X |
| 이지뷰어·채리뷰어 | 서재·파일 | 서재·파일 | 서재(목록 보기)·파일 | 서재·읽는 화면 | X |
| 킨들 | 서재 | 서재·메뉴 | 서재 | 서재·메뉴 | X |
| Libby | 서재 | 읽는 화면 | 읽는 화면·서재 | 서재·메뉴 | 서재 |
| 네오리더(BOOX) | 파일 | 파일 | 파일 | 읽는 화면 | X |
| KOReader | 파일 | 파일 | 파일 | 파일 | X |
| Readest | 파일·서재 | 파일·서재·메뉴(목차) | 파일·메뉴(목차) | 파일·메뉴(진행 창)·읽는 화면 | X |
| BookFusion | 서재·책 상세 | 서재·책 상세 | 서재·책 상세 | 메뉴 | X |
| 우주 | 서재·파일 | 서재·메뉴·파일 | 서재·파일 | 서재·메뉴·파일 | X |
| Google Play 북 | 서재·스토어 상세 | 읽는 화면 | 서재·스토어 상세 | 읽는 화면·메뉴 | X |
| Mihon·Kahon·Komikku | 작품 상세 | 작품 상세·메뉴 | 작품 상세 | 메뉴(화 이름) | X |
| Kobo Books | 서재·책 상세 | 서재(돌아왔을 때 맨 위 칸)·책 상세 | 서재·책 상세 | 메뉴 | X |
| Futon·Kotatsu·Kotatsu Redo | 작품 상세 | 서재·작품 상세·메뉴 | 작품 상세 | 작품 상세(%)·메뉴(화 이름) | X |
| Librera·Librera Pro | 서재·파일 | 서재·메뉴·파일 | 서재·파일 | 서재·메뉴·파일 | X |
| LibreraX | LibreraX 가 내주는 표지(미디어 서비스의 최근 책) | 메뉴 | 메뉴·서재 | 메뉴·상태 줄·서재(리스트 보기) | X |
| iReader 기기 내장판 4.1.0 | 공개 Provider 의 표지 | 최근 책 Provider(펌웨어 식별자로 맞추거나, 없으면 맨 위 줄) | 최근 책 Provider | 저장한 진행률(`readpercent`, 읽는 화면을 나올 때) | X |
| Wattpad | 서재·이야기 화면 | 서재·이야기 화면·읽는 화면(화 처음의 툴바) | 서재(목록 보기)·이야기 화면 | 읽는 화면(화 이름) | X |
| 이씨오 범용뷰어 3.0(EPUB 책만) | 서재 | 읽는 화면(옆 메뉴 표지 단추) | 읽는 화면(옆 메뉴 표지 단추) | 읽는 화면(장 순서) | 서재 |
| 북큐브 | 북큐브 검색(인터넷이 안 되면 서재, 딱지째) | 서재(리스트형)·메뉴 | 서재(리스트형) | 서재·읽는 화면(EPUB 하단 좌/우 정보)·메뉴 | 서재(리스트형) |
| PocketBook | 서재(목록 보기)·홈 'Last opened book' | 서재(목록 보기)·홈 'Last opened book'·메뉴 | 서재(목록 보기)·홈 'Last opened book' | 서재·메뉴 | X |
| 네이버 시리즈 | 시리즈 검색(인터넷이 안 되면 보관함, 딱지째) | 보관함(최근 본·다운로드)·작품 화면·메뉴 | 보관함 최근 본·작품 화면·시리즈 검색 | 메뉴(화·권) | X |
| 카카오페이지 | 보관함·작품 화면(딱지째) | 보관함·작품 화면·메뉴(웹소설) | 보관함·작품 화면 | 메뉴(화) | X |
| Perfect Viewer | 책 파일(Perfect Viewer DB 의 경로, 책 파일 읽기) | 파일 이름(Perfect Viewer DB) | X | Perfect Viewer DB(쪽) | X |
| 윌라(전자책 EPUB·PDF 만) | 내서재·검색 칸·책 화면 | 내서재·검색 칸·책 화면·아래 막대 | 책 화면 | 메뉴·아래 막대 | X |
| ComicDrive | 홈 계속 읽기 카드·만화 상세·시리즈 화면 | 만화 상세·시리즈 화면·홈 계속 읽기 카드·메뉴 | 만화 상세 | 메뉴(시리즈는 권 이름, 시리즈가 없으면 쪽) | X |
| Readwise Books | 책 상세·Home·Library(% 딱지째) | 읽는 화면(메뉴가 닫혀 있을 때) | 책 상세·Home 의 읽기 기록 | 읽는 화면·서재 칸의 딱지 | X |
| Hoopla | 책 상세 | 책 상세, My Hoopla·Home 의 누른 칸 | 책 상세·Home | 읽는 화면 아래 `Page 1 of 197` | My Hoopla 의 Borrows |
| WeRead | WeRead 검색(인터넷이 안 되면 책장) | 책장·목차·책 정보 쪽 | WeRead 검색·책 정보 쪽 | 메뉴의 进度 | X |
| 네이버 웹툰(WEBTOON) | 국내판은 네이버 웹툰 검색(베스트도전·도전만화는 X), 글로벌판은 작품 화면 | 작품 화면·최근 본 | 작품 화면(국내판은 검색도) | 메뉴(화) | X |

#### 아이리더 기본 리더 `com.zhangyue.iReader.Eink`

- **구현**(2026-11-03): 기기 내장판 4.1.0용 `readers/IReader.kt`를 추가했다. 읽는 화면 `ActivityRead`·별도 프로세스의 `ActivityReadP1`에서 읽은 시간을 세고, 공개 최근 책 정보로 자동 추가한다(펌웨어가 지금 책 식별자를 내주면 그것으로 맞추고, 없으면 맨 위 줄). 목차를 열 필요는 없다. Ocean 5 Pro(펌웨어 4.1.0.215.0)에서 시험판 1.7.4.4 로 자동 추가·진행률·홈에서 열기를 확인했다(2026-11-03).
- **실기기 진단**(2026-11-03, Ocean 5 Pro `SM07A-CKDA` 안드로이드 14 펌웨어 4.1.0.215.0, 진단판 1.7.4.2): 펌웨어 기록 Provider 가 없었다(`rec 0`, `queryIntentContentProviders` 결과 0). 그래서 식별자로만 맞추던 1.7.4.1 에서는 책이 하나도 들어오지 않았다. 최근 책 Provider 는 막힘 없이 읽혀 지금 읽는 책(직접 넣은 EPUB, `is_encrypt=0`·`isnotebook=0`·type 5)이 맨 위 한 줄로 나왔다. 읽는 화면 알림·읽은 시간은 정상이고, 메뉴는 `SheetDialog` 창이다.
- **4.1.0 APK**(2026-11-03 사용자가 준 파일): package `com.zhangyue.iReader.Eink`, versionCode 19818, versionName `202610192016_cbdac667e3_v4.1.0`, minSdk 24·targetSdk 30. `android.uid.system` 공유 UID를 사용한다. APK에는 `.so`가 없어 원본은 에뮬에 `INSTALL_FAILED_SHARED_USER_INCOMPATIBLE`로 설치되지 않는다. 공유 UID만 제거하고 재서명한 임시본은 `--no-incremental` 설치 성공, 실행은 `libmmkv.so` 부재로 종료됐다. 추가로 Maven Central의 MMKV 1.3.14 AAR에서 arm64 `libmmkv.so`를 넣자 이 오류는 해소됐으나 다음에 `NoClassDefFoundError: android.eink.api.EinkAPI`로 종료됐다. MMKV 2.4.3 은 JNI 함수 인자가 APK와 달라 1.3.x를 사용했다. 이후 임시로 만든 `android.eink.*` 호환 클래스와 라이브러리를 넣어 Android 11 arm64 에뮬레이터에서 서재 실행·빈 책 정보 API 호출까지 성공했다. 본문 엔진 JNI 불일치로 독서·자동 추가 연결 시험은 미완료다(원본 APK는 수정하지 않았다).
- **공개 데이터**: `content://com.szzy.ireader.eink.ireaderdata`의 `IReaderDataSyncProvider`는 exported이고 읽기 권한 제한이 없다. `ContentResolver.call`의 `bookWallpaperInfo`가 `EXTRA_BOOK_NAME`·`EXTRA_BOOK_AUTHOR`·`EXTRA_BOOK_READ_TIME`을 준다. 마지막 값은 누적 독서 시간이 아니라 `BookItem.mReadTime` = DB `readlasttime`(epoch ms)이다. 지금 책을 따로 알려 주지 않고 최근 책 맨 위(노트·type 26/55·클라우드 태그·숨긴 책 제외, 읽은 때가 늦은 순 `p5f.n0`)를 고른다. `ReaderRecordApi`(`eink/plugin/mediacontrol/djd.java`)가 `com.szzy.ireader.ink.reader.process.READER_PROCESS_INFO_RECORDER` 액션으로 찾는 펌웨어 Provider를 읽기 전용으로 조회한다. 현재 액티비티·프로세스의 식별자(`ReaderRecordInfo`: `k_bi`, `k_an`, `k_pn`)가 하나일 때, `content://com.szzy.ireader.provider.notebookshelf/bookshelf/recent?limit=2`의 ID·경로·책 ID와 대조한다. 이 Provider는 제목·저자·열람 시각과 암호화/노트 여부를 반환한다(`NoteBookShelfProvider.query` → `ly0.W2`). 조회 전후 식별자가 같고 대응하는 잠기지 않은 책 행이 하나일 때만 기록한다. 펌웨어 Provider 가 있는데 식별자가 없거나 맞지 않으면 기록하지 않는다. **펌웨어 Provider 가 있는 기기는 아직 보지 못했다**(Ocean 5 Pro 에는 없음).
- **펌웨어 Provider 가 없을 때: 맨 위 줄**(APK 근거, `sources/` 는 jadx 로 푼 4.1.0): 책 열기가 끝나면 `ActivityRead.onBookOpenSuccess` 가 `mReadTime` 을 지금으로 저장한다(EPUB `Book_OEB.p0` 도 같다). 닫을 때 `FragmentTextReader` 가 다시 저장하고 `onDestroy` 에서도 조건부로 한 번 더 저장한다. 살아 있는 읽는 화면으로 돌아올 때(`onResume`)는 바꾸지 않는다. 위치 저장(`readposition`·`readpercent`·`readlasttime`)은 `onPause`·닫기·동기화 때다(쪽마다가 아니다). 파일 가져오기·저장소 훑기(`FileOptionsThread`)·블루투스 받기·바이두·AI 책 가져오기도 그 책의 `mReadTime` 을 지금으로 적는다. 최근 책 쿼리는 프로세스를 가르지 않는다(`:read1` 의 `ActivityReadP1` 과 섞인다). 그래서 정하는 법: 처음에는 맨 위 줄(읽은 때가 들어온 뒤면 바로, 아니면 이어 읽기로 3초 기다린 뒤), 정한 뒤에는 정한 책의 줄도 읽은 때가 바뀌었을 때만(닫고 연 흔적) 다른 맨 위 줄로 바꾼다(읽는 중 가져온 책으로 바뀌지 않게). `ActivityReadP1` 은 정하지 않는다. `createtime` 은 가져올 때 채우지 않는 길이 있어 쓰지 않는다. 메뉴 진행률(`getPositionPercent`)과 DB `readpercent`(`getPageStartPercentInBook`)는 셈이 달라 맞춰 보지 않는다. `readtotaltime` 에는 위치가 들어 있다(`database/a.java:412`). 다른 공개 창구(`ireaderdata` 의 call 57개, `mainProcess`·`cover`·`STORE_EXTERNAL`·`account`·`REFRESH_COUNTER` Provider, 런처 위젯, `recent_read`·`open_book` 받기, `ACTION_READ_PROCESS_CANDIDATE`)에는 지금 열린 책이 없다(codex 와 함께 봄).
- **목차 이름**: 목차(`TextChapterSubMenuFragment`)의 위 막대 `sub_menu_chapter_title_bar` 에 `toolbar.setTitle(책 이름)` 을 하고, 막대 제목은 `BaseToolbar` 의 `TextView` `IdToolTitle` 이다. 사용자는 읽을 때 목차를 열지 않아 쓰지 않는다(목차를 열게 하는 것도 하지 않기로 했다).
- **잠금(`is_encrypt`)**: DRM 이 아니라 사용자가 서재에서 비밀번호로 건 잠금이다(`FragmentShelfBase.A1` → `toSelectPwdType`, `NoteLockHandler`). 잠근 책도 최근 책 줄에 제목·저자가 있고 표지 API 도 거르지 않지만, 숨기려고 잠근 책을 홈에 보이지 않게 적지 않는다. 서점 DRM 책은 이 표시와 상관없어 들어온다.
- **표지**: 같은 Provider의 `getBookCoverWallpaper`가 `EXTRA_BOOK_COVER_URI`로 `com.zhangyue.iReader.Eink.SHARE_FILE` URI를 주고 호출자에게 읽기를 허용한다. 요청 전후 현재 책(펌웨어 식별자나 맨 위 줄로 다시 물은 책의 식별자·제목·저자)이 정한 책과 같고, `bookWallpaperInfo`의 제목·저자·열람 시각이 같은 때 읽은 최근 책 행과 같을 때만 그 책에 붙인다(열람 시각은 위치를 저장할 때마다 바뀌어 정한 책과는 비교하지 않는다). 일시적인 실패는 읽기 진입마다 책당 최대 3번 시도한다. 큰 표지는 원본, 작은 표지·표지 없는 책은 iReader가 만든 기본 표지가 될 수 있다. 모든 파일 액세스는 필요하지 않다.
- **진행률**: 최근 책 줄의 `readpercent`(0~1, `oj1` 이 위치를 저장할 때 `getPageStartPercentInBook`, 끝이면 1)를 쓴다. 읽는 화면을 떠날 때 저장하므로 홈에 오면 그 줄을 한 번 더 읽는다. 가운데를 눌러 뜨는 메뉴에는 진행률 숫자가 없고(아래 줄 디렉토리·참고·진행률·설정, 2026-11-03 Ocean 5 Pro 사진), `진행률` 단추로 여는 하위 메뉴(`TextProgressSubMenuFragment`)의 `Id_read_menu_progress_ui`(퍼센트 또는 전체 쪽)·PDF 메뉴의 `Id_reader_menu_pdf_progress_percent`가 보이면 그것을 먼저 쓴다. 본문·격자 서재를 훑지 않는다. 1초 제한 안의 마지막 변경은 다시 예약하고, 묻는 동안 화면이 바뀌면 그 답을 버리고 다시 묻는다. 앱을 떠났으면 응답을 버린다. 반환일은 제공하지 않는다.
- **에뮬 관련 참고**: [jdkruzr/ireader_ink_sdk_unofficial](https://github.com/jdkruzr/ireader_ink_sdk_unofficial)은 Musnap Ocean의 필기 API용 래퍼와 컴파일 전용 스텁뿐이며, 기기 바이너리·네이티브 라이브러리를 배포하지 않는다. 이 저장소로 빠진 `.so`를 보충할 수는 없다.
- **근거**: 사용자 두 사람의 기기 정보 사진(2026-10-31, Tango `PM06A-CKD` 시스템 4.1.0.215.0 · Ocean 5C `SM07A-CKDC` 4.1.0.214.0, Pebble Desk 1.7.1)의 `최근에 뜬 다른 화면` 에 `com.zhangyue.iReader.Eink / ActivityRead` 가 있었다(기기 정보는 클래스의 마지막 이름만 보여 마지막 이름으로 가린다). iReader 홈은 `com.szzy.ireader.ink.launcher / LauncherActivity`.
- **APK**(2026-10-31): 같은 패키지의 화웨이 MatePad Paper 용 `掌阅墨水屏版`(InkReaderEink) 1.8.3(versionCode 100901123, targetSdk 30, 3673.com 파일 `zsInkReaderEink_v1.8.3_3673.com.apk`, 사용자가 받음)을 보았다. 읽는 화면은 `com.zhangyue.iReader.Eink.Activity.ActivityRead`(기기 사진과 같은 이름), 서재는 `Eink.home.ActivityHome`. SmartOS 4.1 의 기본 리더와 같은 판인지는 **(미확인)**. 네이티브 라이브러리가 32비트 ARM(`armeabi-v7a`)뿐이라 Mac 의 64비트 전용 에뮬레이터에는 깔리지 않아(`INSTALL_FAILED_NO_MATCHING_ABIS`) jadx 로 레이아웃·코드만 보았다.
  - 서재: `Id_bookshelf_grid` 등이 `BookShelfView`(`View` 하나에 모든 책을 `drawText`·그림으로 직접 그림)라 접근성에 책 칸·제목이 없다. 목록 보기의 `bookshelf_bookitem_type_list`(`book_name`·`book_read_percent`)도 같은 뷰가 그린다.
  - 읽는 화면: 본문은 `BookView`(`HWSurfaceView`, 엔진 `libUiControl.so`). 메뉴 위 줄(`window_read_menu_title`)은 단추뿐이고 제목 칸이 없다. EPUB 목차(`book_chap_list_item`)도 장 이름뿐이다(제목은 PDF·오피스 목차 `tv_chap_list_title_name` 에만). 이 앱 코드에 `setContentDescription` 이 하나도 없다.
  - 데이터: 책·표지·기록 폴더가 `getExternalFilesDir(DOCUMENTS)/iReader/…`(= `Android/data/com.zhangyue.iReader.Eink/…`)라 모든 파일 액세스로도 읽을 수 없다(안드로이드 11+). DB `ireader2.db` 는 앱 전용.
  - 그래서 이 판 기준으로는 화면으로도 파일로도 어떤 책인지 알 길이 없다. 비슷한 이름의 `com.zhangyue.read.iReader.eink`(掌阅精选墨水屏版, 20.2.0 을 보니 휴대폰판 코드: 읽는 화면 `com.zhangyue.iReader.read.ui.Activity_BookBrowser_TXT`·서재 `bookshelf.ui.ActivityBookShelf`, `ActivityRead` 없음, 네이티브는 `armeabi` 뿐)·`com.zhangyue.read.ireadercn`(휴대폰판)·einkcn 의 옛 iReader(`com.chaozh.iReaderFree`)는 다른 앱이다.
- 위 1.8.3 분석은 과거 조사 기록이다. 이번 4.1.0도 서재는 직접 그리는 뷰지만 공개 Provider가 있어 별도 경로로 구현했다. 일반 설치판은 지원 대상으로 추가하지 않는다.

### Wattpad `wp.wattpad`

- **권한**: 공통.
- **할 것**: 이야기는 서재(Library › Current Reads)에서 누르거나 이야기 화면의 `Start reading`·`Continue reading` 으로 연다. 화 처음부터 열면 위 툴바에 이야기 제목이 보여 다른 길로 연 이야기도 들어오지만, 화 중간에서 이어 여는 다른 길(Wattpad 홈의 이어 읽기 등)은 툴바가 숨어 직전에 편 이야기로 적힌다.
- **표지**: 서재 칸·이야기 화면(옆으로 넘기는 상세)에서 잘라 온다. 읽는 화면 위의 그림은 표지를 크게 자른 것이라 쓰지 않는다.
- **제목**: 서재에서 누른 칸, 상세에서 연 이야기, 화 처음부터 연 읽는 화면의 툴바. 읽다가 넘기면 툴바가 숨어 제목이 없어지고, 화 중간에서 이어 열거나 앱을 다시 열면 툴바가 숨은 채 열려 그때는 Wattpad 에서 마지막으로 편 이야기로 이어 간다.
- **저자**: 서재 목록 보기의 저자(Wattpad 사용자 이름), 이야기 화면(거기서 연 이야기, 목록에 있는 이야기의 빈 저자). 격자 보기·읽는 화면에는 없다.
- **진행률**: % 는 없다(서재 칸의 막대·읽는 화면 아래 막대는 값을 내주지 않는다). 화마다 맨 위에 보이는 화 이름(작가가 붙인 이름 그대로, `Chapter IV`)을 읽는 화로 둔다(Mihon 과 같이 홈·목록·상세에 % 대신 화 이름). 화 중간에서 다시 열면 그 화의 머리가 보일 때까지 앞서 적은 화 그대로다. 몇 번째 화인지는 알 수 없다(목차 서랍도 지금 화를 색으로만 표시한다).
- **반납일**: 없다.
- **제약**: 이야기 하나를 책 한 권으로 본다. 로그인해야 쓸 수 있다. 한국 Play 스토어에서는 받을 수 없다. 홈에서 책을 누르면 `wattpad://story/<이야기 번호>` 로 그 이야기를 읽던 자리에서 바로 연다. 번호는 저자를 아는 책이 들어올 때 Wattpad 공개 검색으로 제목·저자가 같은 이야기를 찾아 둔 것이고(인터넷, 검색이 실패하면 다음에 그 책을 열 때 다시), 저자를 모르거나 못 찾았으면 앱을 연다.

### 이씨오 범용뷰어 3.0 `com.mackerly.eco.ecobookviewer3`

- **권한**: 공통.
- **할 것**: 없다(책은 대출한 책 목록에서만 열 수 있어 서재를 늘 거친다). 자동 추가 서비스가 다시 붙은 직후 앱이 읽는 화면으로 바로 떴는데 그 책이 아직 목록에 없으면 제목과 저자를 나눌 수 없어, 서재를 본 뒤 다시 열 때 들어온다(드물어 안내에는 적지 않았다).
- **표지**: 서재 칸(목록·격자 보기)에서 잘라 온다(안드로이드 11 부터). 읽는 화면은 화면 캡처가 막혀 있다.
- **제목·저자**: 읽는 화면 옆 메뉴의 표지 단추 글자 `표지 이미지 <제목> <저자>`(메뉴를 닫아도 있다). 한 글자에 붙어 있어 서재에서 본 제목·목록의 책 제목으로 앞부분을 맞춰 나눈다.
- **진행률**: 아래 메뉴의 장 순서 `7 / 12`(목차의 몇 번째 장, 메뉴를 닫아도 있다)로 셈한다(7/12 → 58%). 장 안의 쪽은 없다. 서재 칸의 진행 막대(서버의 읽은 %)는 읽어도 0 그대로라 쓰지 않는다.
- **반납일**: 서재 칸의 `반납예정일`.
- **PDF 책**: 지원하지 않는다(안내의 알아 둘 것). PDF 는 다른 웹 뷰어(앱 안의 pdf.js)로 열리는데, 문서 제목이 `PDF 뷰어` 로 고정이고 화면에는 쪽(`1` `/ 348`)·목차·도구 단추뿐이라 어느 책인지 알 길이 없다. PDF 파일은 DRM(드림인사이드 OPS)으로 암호화돼 앱 전용 저장소에 있고, 뷰어가 서버에서 받은 책 정보도 웹뷰 저장소에만 있다. 그래서 PDF 읽는 화면(쪽 수 요소 `numPages`)이 보이면 그 화면이 열린 때부터 책 모름으로 적는다(앞서 편 책에 시간이 붙지 않게, 시간은 하루 합계·연속일에만).
- **제약**: 서재·읽는 화면이 Compose 라 칸을 눌러도 누름 알림이 오지 않는다(편 책은 읽는 화면으로만 안다). 읽는 화면의 웹 화면은 창에서 훑어 닿지 않고 웹 화면이 보내는 내용 바뀜 알림의 요소로만 닿는다(공통 자리 `ReaderAdapter.onContent`). 뒤로를 2초 안에 두 번 눌러야 닫힌다.

### 북큐브 `com.bookcube.bookplayer`

- **권한**: 공통.
- **할 것**: 내서재 보기(위 오른쪽 `⋯`)를 `리스트형` 으로 둔다. `표지형` 칸에는 제목 글자가 없어 그렇게 연 책은 읽다가 메뉴를 띄워야 들어온다. 뷰어설정 › 하단 좌/우 정보 표시 한쪽을 `페이지 정보`(처음 설정 `챕터명 / 페이지 정보`)로 둔다.
- **표지**: 책이 들어오면 북큐브 공개 검색(`www.bookcube.com/book/m/search.asp`, 로그인 없이 제목만 보낸다. 웹소설 한 화는 `site=novel` 로 작품 제목)에서 제목·저자가 같은 결과의 원본 표지(`bookimg.bookcube.com/270/<책번호 앞 4자리>/<책번호>.jpg`, 웹소설 `serialimg.bookcube.com/270/<작품 번호>.jpg`, 딱지 없음)를 받아 바꾼다(사용자가 고른 표지는 그대로). 책마다 한 번(받았거나 검색에 없으면 다시 찾지 않는다), 인터넷이 안 되면 다음에 열 때 다시. 그 전·인터넷이 없을 때는 리스트형 칸에서 잘라 온다(안드로이드 11 부터). 표지 왼쪽 위에 늘 딱지(파일 종류 `EPUB`·`PDF`, 받고 아직 안 읽은 책은 `NEW`)가 겹쳐 있어 그 표지에는 딱지가 함께 찍힌다(사용자가 정함. 한때 딱지 아래만 잘랐으나 위·옆이 잘려 표지 위쪽 제목이 빠졌다). 받지 않은 칸·기간이 지난 칸은 표지를 어둡게 덮고 받기·만료 그림을 겹쳐 자르지 않는다. 읽는 화면은 화면 캡처가 막혀 있다.
- **제목·저자**: 리스트형 칸의 제목(미리보기 책은 서재에서만 앞에 붙는 `[미리보기]` 를 뗀다. 무료 책의 `[무료]` 는 상품 이름 그대로라 둔다)과 `저자 | 출판사` 의 저자. 메뉴 위 제목(`bookTitle`)으로도 안다.
- **진행률**: 리스트형 칸 오른쪽 진행 원의 %(`down_progress_text`, 읽는 화면과 같다), EPUB 읽는 화면 아래 왼쪽·오른쪽 정보 중 `페이지 정보`(`7/37(19%)`), 메뉴 아래 `progressRatio`(PDF `2/124(2%)`). PDF 읽는 화면에는 글자가 없어 메뉴를 띄우거나 서재로 돌아올 때 들어온다.
- **반납일**: 리스트형 칸의 대여 기간 `2026-11-23 23:50 만료`(도서관 대출·대여 책). 그 위 줄은 도서관 이름.
- **웹소설**: 화 하나가 책 파일 하나라 화마다 한 권(`포식으로 레벨업하는 군주님 2화`, 진행률은 그 화의 %). 내서재에는 작품 칸(`총 2화 ›`)이 있고 누르면 같은 화면에 화 칸(`… - 2화`)이 뜬다. 저자는 앞서 본 작품 칸에서 붙인다.
- **서점에서 바로 연 책·`다음 권`·`다음 화`**: 서재 칸을 거치지 않아 메뉴를 띄울 때까지 책 모름(메뉴 제목을 읽으면 열린 때부터 그 책).
- **웹툰**: 넣지 않는다(사용자가 정함). 내서재로 받지 않고 서점 웹 화면 안에서 보며, 뷰어에는 `1화`·`이전화`·`다음화` 뿐이다.

### PocketBook `com.obreey.reader`

- **권한**: 공통.
- **할 것**: Books 탭 보기를 목록으로 둔다(위 돋보기 옆 단추 `View`, 창 맨 위에 글자 없이 격자·목록 그림 둘). 격자 보기와 홈 탭의 `Last added books` 줄은 칸에 표지만 있어 그렇게 연 책은 읽다가 메뉴(가운데 누르기)를 띄워야 들어온다.
- **표지**: 서재(Books 탭 목록 보기·홈 `Last opened book`) 칸에서 잘라 온다(안드로이드 11 부터). 칸의 `thumbnail` 묶음은 둘레에 흰 여백이 있어 그 안의 그림(`android:id/icon`) 자리만 자른다. 책 파일 경로를 알 길이 없어(칸·책 정보 화면에 없고, 책 DB 는 앱 전용 폴더) 책 파일에서 꺼내지 않는다.
- **제목·저자**: 서재 칸의 `tv_title`·`tv_authors`(EPUB 정보의 제목·저자). 메뉴 위 막대 `title_view_book` 으로도 안다(저자는 없다). 그렇게 넣은 책도 뒤에 목록 보기·`Last opened book` 칸에 보이면 저자·표지가 붙는다(에뮬에서 『표지 있는 책』).
- **진행률**: 서재 칸 `tv_progress`(`25%`, 막 연 책은 빈 글자)와 메뉴의 `tv_progress`(`(30%)`)·쪽 `tv_pages`(`6 / 20`). 읽는 화면에는 글자가 없어(접근성 요소 `Reading screen` 하나) 메뉴를 띄우거나 서재로 돌아올 때 들어온다. 서재의 % 는 메뉴보다 조금 낮다(같은 쪽에서 메뉴 30%, 서재 25%): 앱이 보여 주는 대로 둔다.
- **반납일**: 없다(Adobe DRM 대출 책의 칸은 보지 못했다, 미확인).
- **홈에서 열기**: 앱을 연다(홈 탭의 `Last opened book` 이 맨 앞).

### 네이버 시리즈 `com.nhn.android.nbooks`

- **원스토어 판**: `시리즈 완전판` `com.nhn.android.nbooks.full`(원스토어 상품 0000700394, 2026-12-05 26.112.1). 판이 Play 판과 같아 같은 앱 파일에 패키지만 준 `NaverSeriesOneStore` 로 받는다(화면 이름은 같고 요소 이름의 앞만 그 패키지, Kotatsu Redo 와 같은 경우) 자동 추가 안내에는 따로 적지 않고 같은 안내를 쓴다. 1.9.5 까지는 Play 판 패키지만 받아 원스토어 판은 어느 길로 열어도 들어오지 않았다(iReader Neo 3 Ultra 사용자 제보). 고친 뒤 갤럭시 A23 에 Play 판과 함께 깔아(패키지가 달라 같이 깔린다) 보관함 › 최근 본 › 작품 화면 › 이어보기로 연 『탑아이돌의 막내 멤버가 되었다 [독점]』이 열린 때 들어오고 최근 본 칸도 읽히는 것을 확인했다(2026-12-05).

- **권한**: 공통.
- **할 것**: 작품은 보관함(최근 본·다운로드)이나 작품 화면에서 연다. 그 밖의 길(홈 탭 배너·알림 등)로 연 작품은 읽다가 메뉴(가운데 누르기)를 띄우면 들어온다. 읽는 화면은 열 때마다 메뉴를 띄웠다가 본문을 다 불러오고 2초 뒤 닫는다(접근성에서도 지운다, `NovelViewerActivity` 가 `onCreate` 에서 메뉴 조각 `SETTINGS` 를 붙이고 불러오기가 끝나면 `dismissSettingAfterFewSeconds` 2000ms). Readblio 는 그동안 메뉴 제목을 바로 읽어(들어온 때와 그 뒤 8초 동안 내용 바뀜마다) 대개는 따로 할 것이 없다. 다른 기기·앱에서 더 읽은 작품은 열 때 `이어보기` 확인 창(`이전에 읽은 페이지가 있습니다. 이어서 보시겠습니까?(날짜)`, `아니요`·`예`)이 먼저 뜨고 그동안 메뉴가 없어, 창이 닫혀 읽는 화면이 다시 앞에 오면 제목을 못 읽었을 때 8초를 다시 센다(창이 뜬 경우는 단위 시험만, 기기에서는 다시 띄우지 못해 보지 못했다). 2026-12-05 고치기 전에는 잠잠해진 뒤에만 읽어 메뉴가 이미 닫혀, 최근 본 `이어보기` 로 연 작품이 메뉴를 띄우기 전까지 들어오지 않았다(갤럭시 A23, 시리즈 26.112.1).
- **책 한 권**: 작품 하나(화·권마다 따로 만들지 않는다, Mihon·Wattpad 와 같다). 진행률 대신 메뉴 위 막대의 화(`1화`, 단행본 `1권`)를 둔다(홈에 `1화 읽는 중`). 메뉴 아래의 %(웹소설)·쪽(`0/199`, 만화)은 그 화 안의 것이라 쓰지 않는다.
- **표지**: 책이 들어오면 시리즈 공개 검색(`series.naver.com/search/search.series?t=all&fs=default&q=<제목>`, 로그인 없이 제목만 보낸다)에서 책이 들어온 읽는 화면의 종류(결과 주소 `/novel/`·`/comic/`)이고 표지 그림의 대체 글이 제목과 같은(글자 그대로 먼저, 없으면 공백 무시) 결과의 원본(`comicthumb-phinf.pstatic.net/…?type=m480`, 약 440×620. `m260` 은 173×250, 크기를 빼면 1500×2168·2.6MB, 그 사이 크기는 없다)을 받는다. 같은 작품의 웹소설 `화산귀환 [독점]` 과 만화 `화산귀환[독점]` 은 제목이 공백 하나만 다르고 작가(`비가`)도 함께 들어 있어 종류로 가른다. 책마다 한 번, 인터넷이 안 되면 다음에 열 때 다시. 그 전·인터넷이 없을 때는 최근 본·다운로드 칸에서 잘라 온다(최근 본 칸 표지에는 `매일10시무료` 시계 딱지가 겹치기도 한다). 읽는 화면은 화면 캡처를 막는다.
- **제목·저자**: 제목은 메뉴 위 막대 `viewer_title`(`나츠메 우인장 [단행본]` 처럼 앱이 보여 준 그대로), 보관함 최근 본 칸·다운로드 칸·작품 화면. 저자는 최근 본 칸의 `작가 차세나`, 작품 화면 머리(`… 코믹스 드라마 YUKI MIDORIKAWA`), 그래도 모르면 표지를 찾은 시리즈 검색의 작가.
- **진행률**: 화·권(위).
- **반납일**: 없다(받은 화 목록의 `2일 23시간 남음` 은 화마다의 무료 대여 기간이라 쓰지 않는다).
- **홈에서 열기**: 보관함 › 최근 본(`naverbooks://mylibrary/recent`)을 연다. 읽던 화면으로 바로 돌아가지는 않는다(`이어보기` 한 번 더).

### 카카오페이지 `com.kakao.page`

- **원스토어 판**: `KakaoPage: Complete Edition` `com.kakao.page.onestore`(원스토어 상품 0000768118, 2026-12-05 7.34.0.6616). 판이 Play 판과 같아 같은 앱 파일에 패키지만 준 `KakaoPageOneStore` 로 받는다(화면 이름은 같고 요소 이름의 앞만 그 패키지) 자동 추가 안내에는 따로 적지 않고 같은 안내를 쓴다. 홈에서 여는 `kakaopage://` 링크도 그 패키지로 보낸다. 갤럭시 A23 에 Play 판과 함께 깔아 보관함 › 최근 본 `이어보기` 로 연 『최강 패밀리가 왔다!』가 누른 칸으로 들어오고 메뉴에서 `1화` 를 읽는 것을 확인했다(2026-12-05).

- **권한**: 공통.
- **할 것**: 웹툰은 보관함(최근 본·내 서재·좋아요·구매 작품·다운로드)이나 작품 화면을 거쳐 연다(칸의 `이어보기` 도 된다). 홈 배너·알림 같은 다른 화면에서 연 웹툰은 메뉴에 작품 제목이 없어 들어오지 않는다(책 모름, 그동안의 시간은 하루 합계에만). 웹소설은 다른 화면에서 열어도 읽다가 메뉴(가운데 누르기)를 띄우면 들어온다. Readblio 홈에서 책을 누르면 보관함의 최근 본 화면이 열린다(아래 `홈에서 열기`).
- **책 한 권**: 작품 하나(화마다 따로 만들지 않는다, 네이버 시리즈·Mihon 과 같다). 진행률 대신 메뉴 위 막대의 화를 둔다: 웹툰은 화 이름(`3화 영웅`, 작품 제목으로 시작하는 `로열 셰프 영애님 01화` 는 앞을 떼 `01화`), 웹소설은 `<작품 제목> 1화` 의 뒤. 홈에는 `3화 읽는 중`. 화 안의 쪽은 쓰지 않는다.
- **표지**: 보관함 칸이나 작품 화면 머리에서 잘라 온다. 둘 다 표지 왼쪽 위에 `기다무`·`3다무` 시계 딱지가 겹쳐 그대로 찍힌다(카카오페이지 웹 검색은 화면에서 그리고, 그 뒤의 검색 API `bff-page.kakao.com/api/gateway/api/v2/search/series` 는 웹페이지에서 부를 때만 답해(그 밖에는 403) 쓰지 않는다). `첫 화 보기` 탭이 있는 작품 화면은 화면 캡처를 막아 보관함 칸에서만 잘린다. 읽는 화면도 캡처를 막는다.
- **제목·저자**: 제목은 보관함 칸 `tvTitle`·작품 화면 머리 `title`, 웹소설 메뉴. 저자는 보관함 칸 둘째 줄(`웹툰 · 액션 · 강풀` 의 셋째 칸부터)·작품 화면 머리 `author`(여럿이면 `앤트스튜디오,리샤` 그대로).
- **진행률**: 화(위).
- **반납일**: 없다(대여권·기다무의 남은 기간은 화마다라 쓰지 않는다).
- **홈에서 열기**: 보관함 › 최근 본(`kakaopage://open/inven/recent`)을 연다. 웹툰은 보관함·작품 화면을 거쳐야 어떤 작품인지 알 수 있어서다. 링크는 위 탭만 고른다(`recent`·`study` 내 서재·`like`·`paid` 구매 작품·`download`·`bookmark`, 그 밖의 `open/…` 은 `최신버전 앱에서 이용하실 수 있어요` 창). 거르기(전체·웹툰·웹소설·책)는 고를 수 없어 앱이 기억한 대로다. 읽던 화면으로 바로 돌아가지는 않는다(`이어보기` 한 번 더).

### Perfect Viewer `com.rookiestudio.perfectviewer`

- **권한**: 공통에 더해 책 파일 읽기가 **꼭 필요**하다. 화면에서는 아무것도 읽지 않고 Perfect Viewer 가 저장소에 두는 DB(`PerfectViewer/perfectviewer.db`)로 안다. Perfect Viewer 도 처음에 묻는 저장소(모든 파일) 접근을 허용해 두어야 한다(허용하지 않으면 DB 가 앱 전용 폴더에 생겨 읽을 수 없다).
- **할 것**: 없다. 파일 탐색기·책장·히스토리 어디서 열든, 앱을 열어 마지막 책을 이어 읽든 읽는 화면이 뜨면 들어온다.
- **표지**: 책 파일에서 꺼낸다(만화 압축 파일은 첫 그림, PDF 는 첫 쪽, EPUB 은 책의 표지, 그림 폴더는 첫 그림. CBR·CB7 은 압축 해제용 도구를 받았을 때). 경로를 하나로 되찾지 못한 책은 표지가 없다(인터넷에서 표지 찾기로).
- **제목·저자**: 제목은 파일 이름에서 확장자를 뗀 것(그림 폴더는 폴더 이름). 저자는 없다.
- **진행률**: DB 의 읽은 쪽 ÷ 전체 쪽. 쪽을 넘길 때마다 DB 에 적히고 Readblio 는 홈으로 돌아올 때(와 읽는 화면이 앞에 올 때) 맞춘다.
- **반납일**: 없다(내 파일).
- **홈에서 열기**: 파일을 아는 책은 그 파일을 `TStartup` 으로 바로 연다. 모르면 앱을 연다(마지막 책을 이어 연다).
- **한계**: DB 의 경로는 책장 폴더나 저장소 뿌리 뒤만이라(`/원피스 01권.cbz`) 책장 책의 전체 경로와 저장소 뿌리로 되찾는다. 같은 끝의 파일이 둘 이상이거나 원격(LAN·FTP·클라우드) 파일이면 파일 없이 제목으로만. Perfect Viewer 가 쓰는 순간에 읽으면 버리고 다음에 다시 읽는다. 읽는 화면 안에서 다음 파일로 넘기면 Perfect Viewer 가 앞 책 줄을 다시 쓰지 않아, 다음 책은 앞 책의 마지막 쪽을 넘긴 때부터로 센다(그 사이 시간이 다음 책으로 간다).

### 윌라 `kr.co.influential.youngkangapp`

- **권한**: 공통.
- **할 것**: 전자책은 내서재(읽고 있는 책)·검색 결과의 칸, 책 화면의 읽기 단추(`이어보기`·`미리보기`·`무료 바로보기`), 화면 아래 막대(마지막으로 읽은 책의 제목과 `보기` 단추)에서 연다. E-ink 모드에는 아래 막대·검색·책 화면이 없고 읽고 있는 책 목록뿐이라 그 칸에서 연다. 읽는 화면에 책 제목이 없어 그 밖의 길(홈 배너·알림 등)로 연 책은 들어오지 않는다(책 모름, 그동안의 시간은 하루 합계에만).
- **책 한 권**: 전자책 한 권(EPUB·PDF 모두, 같은 읽는 화면). 오디오북·웹소설은 듣는 것이라(웹소설도 낭독, 오디오북과 같은 플레이어) 넣지 않는다.
- **표지**: 내서재·검색 칸이나 책 화면의 큰 표지에서 잘라 온다(책 화면은 표지 아래에 겹친 종류 딱지 `전자책`·`PDF` 위까지). 읽는 화면은 화면 캡처를 막는다.
- **제목·저자**: 제목은 칸·책 화면·아래 막대(`GOD PARTS 1 무료체험판` 처럼 앱이 보여 준 그대로). 저자는 책 화면에서만(칸·아래 막대에는 없다. 책 화면이 없는 E-ink 모드에서는 들어오지 않는다).
- **진행률**: 읽는 화면 메뉴(가운데 누르기) 아래의 `1%`(PDF 도 같다, `(1 / 18)` 쪽 옆), 읽고 나오면 아래 막대의 `· 8%`(E-ink 모드는 목록 칸의 `6% · 26.12.05`). PDF 미리보기는 메뉴에 진행률이 없고 아래 막대에도 남지 않는다.
- **반납일**: 없다(구독).
- **홈에서 열기**: 앱을 연다(아래 막대의 `보기` 가 이어 읽기다). 특정 책 바로 열기는 찾지 않았다.
- **E-ink 모드**: 기기 모델이 윌라 서버의 이북리더기 목록에 있으면 처음부터 E-ink 모드(읽고 있는 책 목록 한 화면, 칸을 누르면 바로 읽는 화면)로 뜨고, 설정의 E-ink 모드 스위치도 그 기기에서만 보인다. E-ink 모드의 칸(표지·글자 어느 쪽을 눌러도)도 제목·진행률·표지로 읽는다. 받지 않은 책은 표지 위 받기 단추가 사라진 뒤(받은 뒤) 표지가 들어온다.

### ComicDrive `com.zuarinware.comicdrive`

- **권한**: 공통.
- **할 것**: 홈의 `계속 읽기`·만화 상세·시리즈 화면에서 열면 할 것이 없다. 폴더 화면에서 바로 연 만화나 다른 앱에서 파일로 연 만화는 가운데를 눌러 메뉴를 한 번 띄운다(메뉴 위의 권 이름으로 들어온다. 그 전까지는 책 모름, 메뉴를 띄우면 연 때부터). 시리즈 만화는 그 권을 본 적이 있어야 이렇게 열어도 들어온다(아래 한계, 안내에도 적음).
- **책 한 권**: ComicDrive 가 묶은 시리즈 하나(권마다 따로 만들지 않는다, Mihon·Kotatsu 와 같다). 시리즈는 ComicDrive 가 파일의 정보(ComicInfo)나 파일 이름으로 정한다. 시리즈가 없는 만화는 파일 하나가 한 권. 사용자가 시리즈를 묶을 일은 없다.
- **표지**: 만화 상세·시리즈 화면의 큰 표지, 홈 `계속 읽기` 큰 카드의 표지를 잘라 온다(위 막대에 가려 잘린 표지는 자르지 않는다). 시리즈는 처음 들어온 권의 표지.
- **제목·저자**: 제목은 시리즈 이름(시리즈가 없으면 만화 이름, 앱이 보여 준 그대로). 저자는 만화 상세에서만(만화 파일에 작가 정보가 있을 때).
- **진행률**: 시리즈는 % 대신 읽는 권 이름(`Moon Knight 02`, 홈에 `Moon Knight 02 읽는 중`). 읽는 화면 안에서 다음 권으로 넘겨도(`이슈 완료` 창의 `… 읽기`) 같은 시리즈의 권으로 바뀐다. 시리즈가 없는 만화는 메뉴·카드의 `8페이지 중 4페이지` 로 %.
- **반납일**: 없다(내 파일).
- **홈에서 열기**: 앱을 연다. 특정 만화 바로 열기는 찾지 않았다.
- **한계**: 어떤 권이 어느 시리즈인지는 권마다 화면에서 본 것을 기억해 안다: 만화 상세는 그 권과 `이전 이슈`·`다음 이슈`, 시리즈 화면은 목록에 보인 줄(화면 밖 줄은 요소로 오지 않는다), 홈 카드는 그 권. 읽는 화면 안에서 다음 권으로 넘긴 것은 앞 권의 시리즈로 기억한다(이름이 같은 다른 시리즈의 권 `02` 를 나중에 보았어도). 한 번도 본 적 없는 권을 폴더 화면·다른 앱에서 바로 열면 시리즈를 몰라 책 모름이다(그 권의 상세를 한 번 보면 다음부터 들어온다). 다른 앱에서 파일로 열면 ComicDrive 첫 화면이 잠깐 지나가 `계속 읽기` 큰 카드의 책을 연 것으로 먼저 적힌다: 메뉴를 띄우면 연 때부터 바로잡히지만, 띄우지 않으면 그 시간은 카드의 책에 붙고, 카드의 책은 바로잡힌 뒤에도 읽고 있는 책 목록에 남는다(없던 책이면 새로 들어온다).

### Readwise Books `com.bookwise`

- **권한**: 공통.
- **할 것**: 없다. 메뉴가 닫힌 읽는 화면 위에 늘 책 제목이 있어 어디서 열든(칸·책 상세·아래 막대 가운데의 마지막 책) 들어온다.
- **표지**: 책 상세·Home·Library·선반의 표지를 잘라 온다. 아직 안 읽은 책의 `NEW` 리본이 덮인 표지는 자르지 않아, 처음 연 책은 조금 읽고 나와 Home·Library·책 상세가 다시 보일 때 들어온다(1% 를 넘기 전에는 계속 `NEW` 다). 표지 위의 작은 % 딱지는 함께 잘려 그대로 남는다(싫으면 `인터넷에서 표지 찾기`). Home 의 읽기 기록 카드가 보이면 딱지 없는 표지를 쓴다.
- **저자**: 책 상세·Home 의 읽기 기록 카드에 보이면.
- **진행률**: 읽는 화면 아래의 `3%`. 그 자리를 눌러 남은 시간·Hidden 으로 바꾸면 읽는 동안은 모르고, 서재 칸의 딱지로 안다. 목차로 건너뛰면 그 자리의 % 가 적히고, 서재로 돌아오면 앱이 기억한 % 로 돌아간다.
- **반납일**: 없다.
- **홈에서 열기**: 앱을 연다(보던 책이 떠 있으면 그 책).
- **Readwise Reader**(`com.readermobile`, 저장한 글·RSS·PDF)는 다른 앱이고 지원하지 않는다.

### 네이버 웹툰 `com.nhn.android.webtoon`·글로벌판 WEBTOON `com.naver.linewebtoon`

- **권한**: 공통.
- **할 것**: MY › 최근 본(Recent)이나 작품 화면에서 연다. 읽는 화면의 메뉴에는 화 이름뿐이라, 알림처럼 다른 길로 바로 열면 책 모름.
- **책 한 권**: 작품 하나. 다음 화로 넘어가도, 댓글 등을 보고 돌아와도 같은 작품.
- **표지**: 국내판은 공개 검색의 원본(480×623), 글로벌판은 작품 화면 머리에서 잘라 온다(CANVAS 는 정사각. 읽던 작품은 화면이 회차 목록까지 저절로 밀려 열려, 위 탭 줄(Episodes)을 끌어 내려 표지가 보여야 한다). 베스트도전·도전만화는 가로로 긴 작은 그림뿐이라 넣지 않는다.
- **제목·저자**: 작품 화면·최근 본의 제목, 작품 화면의 작가. 최근 본에는 작가가 없어 국내판은 검색으로 채운다(베스트도전은 작가가 `노마****` 로 가려져 쓰지 않는다).
- **진행률**: % 대신 메뉴에 보이는 화 이름(`1화`, `[Season 1] Ep. 0`).
- **반납일**: 없다.
- **읽은 시간**: 읽는 화면만. 작품 화면의 살짝 보기(Preview), 글로벌판의 댓글·영상 화면은 세지 않는다.
- **홈에서 열기**: 국내판은 그 작품 화면(검색에서 번호를 찾지 못했으면 MY › 최근 본), 글로벌판은 My.

### Hoopla `com.hoopladigital.android`

- **권한**: 공통.
- **할 것**: 없다. 앱 안내의 `알아 둘 것` 에는 가급적 ▶ 말고 책 상세의 `Read` 로 열라고 적었다(2026-12-29 사용자 결정, 상세로 열면 늘 안다). 책 상세의 `Read` 로 열어도, My Hoopla·Home 의 표지 ▶ 로 바로 열어도 안다. Home 에서 제목(만화는 권호까지)이 화면 밖으로 잘린 칸을 ▶ 로 열면, 그 칸을 전에 온전히 본 적이 있을 때만 안다. 고정 쪽 전자책은 열 때 뜨는 메뉴에 제목이 있어 어떻게 열어도 안다.
- **표지**: 책 상세에서 잘라 온다. My Hoopla·Home 의 빌린 책 표지는 ▶ 가 크게 덮여 있어 자르지 않는다.
- **저자**: 책 상세·Home 의 빌린 책 칸. My Hoopla 의 줄은 저자 자리에 권호가 올 수도 있어(표시가 없다) Home·상세에서 같은 줄을 본 뒤에만 쓴다.
- **진행률**: 읽는 화면 아래 왼쪽 `Page 1 of 197`(메뉴 없이도 보인다). 만화는 그림의 설명 `Comic page 1 of 285`(메뉴 없이도)·메뉴의 `1/285`. 고정 쪽 전자책(그림책)은 메뉴의 `1 of 34`(열 때 메뉴가 떠 있다. 닫으면 안 보인다).
- **만화**: 권호를 제목에 붙인다(`Secret Wars: 1-9`. 상세의 부제 `Issues 1-9`, My Hoopla 줄의 저자 자리 `1-9`). 저자는 Hoopla 가 보여 주지 않는다. 권호 없이 저자가 있는 만화(『Dog Man』·일본 만화)는 제목 그대로와 저자.
- **홈에서 열기**: Hoopla 홈의 빌린 책 칸을 본 적이 있으면 그 책의 상세를 연다. 모르면 앱만. 제목이 `…` 로 잘린 칸(긴 제목)은 책도 번호도 쓰지 않는다.
- **반납일**: My Hoopla › Borrows 의 `Returns in 4 days`. 책 상세를 열면 `lending_message` 의 `Returns Jan 2`(하루가 안 남았으면 `Returns in 5 hours.`)로도. 연도 없이 기기 언어의 `MMM d` 로 적혀 있어(5.1.1 앱 코드) 오늘부터 90일 안의 날을 같은 꼴로 만들어 맞춰 본다. 같은 자리에 예약한 책의 `Expected Jan 5` 도 나오므로 반납 문구(여섯 언어)와 통째로 같을 때만 읽는다. 같은 제목의 오디오북·영화 상세의 반납일·표지가 책에 붙지 않게 제목 앞의 종류가 전자책·만화일 때만. Hoopla 홈의 칸에는 반납일이 없다.

### WeRead(微信读书) e-ink 판 `com.tencent.weread.eink`

- **권한**: 공통.
- **할 것**: 책은 책장(书架)에서 눌러 연다. 첫 화면(发现)의 책은 표지뿐이라 어떤 책인지 모른다: 그렇게 열었으면 메뉴의 `目录`(목차)를 한 번 연다(그 책을 연 때부터 센다). 처음 여는 책은 맨 앞 책 정보 쪽이 보여 그대로 들어온다.
- **표지·저자**: 책이 들어올 때 WeRead 공개 검색에서 받는다. 인터넷이 안 되면 표지는 책장에서 자른 것, 저자는 책 정보 쪽이 보일 때. 다음에 인터넷이 될 때 그 책을 열면 다시 찾는다(사용자가 고른 표지는 바꾸지 않는다). 같은 제목이 여럿인데 저자를 모르면 받지 못한다.
- **진행률**: 메뉴의 `进度` 를 눌렀을 때 보이는 정수 %.
- **반납일**: 없다.
- **홈에서 열기**: 공개 검색에서 책 번호를 찾은 책은 읽던 자리에서 바로 열린다(내려받은 책은 인터넷 없이도). 못 찾은 책은 앱을 연다.

### LibreraX `com.librerax`

- **권한**: 공통.
- **할 것**: 없다. 책을 열면 메뉴가 떠 있어 그 제목으로 들어온다.
- **표지**: LibreraX 가 내주는 그림(600×900px)을 받는다. 책을 열면 바로 붙고, 그때 LibreraX 가 표지를 아직 만들지 않았으면 읽는 동안·서재를 볼 때 다시 받는다. 서재 보기 방식과 상관없고 안드로이드 9·10 에서도 들어온다. 표지 그림이 없는 책은 LibreraX 가 그린 그림(바탕색에 제목, PDF 는 첫 쪽)이 들어온다. LibreraX 의 최근 책에서 빠진 책(오래전에 읽은 책)은 다시 열 때 들어온다.
- **제목·저자**: 메뉴 맨 위의 제목·저자(위에 뜬 TTS·설정 창 안의 글자는 제목으로 읽지 않는다). 책 정보가 없는 책은 제목이 파일 이름이고 저자 자리의 폴더(`[Download]`)는 넣지 않는다. PDF 는 파일 이름.
- **진행률**: 메뉴의 쪽(`3` · 막대 · `81`), 메뉴 없이 읽는 동안은 아래 상태 줄 `3 / 81`(LibreraX 설정 › 상태 표시줄에서 끄면 메뉴를 띄울 때만), 리스트 보기 칸의 `3%`.
- **반납일**: 없다(내 파일).
- **제약**: 홈에서 책을 누르면 그 책을 읽던 곳에서 연다. 경로는 LibreraX 의 최근 책에서 받아 두므로, 자동 추가가 꺼져 있던 동안 연 책·최근 책에서 밀려난 뒤 처음 보는 책은 경로를 몰라 앱을 연다(다시 열거나, 최근 책에 있는 동안 서재에 보이면 받는다). LibreraX 클라우드(구글 드라이브) 책은 경로가 `gdrive://…` 라 적지 않고 앱을 연다. 경로를 받았는지·홈에서 어느 길로 열었는지는 기기 정보 › 기록 보기의 `path …`·`open …` 줄로 본다. LibreraX 에서 그 책을 지웠거나 폴더 허용을 거두면 LibreraX 가 `이 책을 더 이상 열 수 없습니다` 를 보인다. 요소 이름이 없어 모양으로 가리므로 LibreraX 화면이 바뀌면 다시 맞춰야 한다. 스크롤 방식·2단 보기와 상태 줄을 위에 둔 모양은 시험하지 않았다(**미확인**).

## 교보도서관 `kr.co.kyobobook.KEL`

- **권한**: 공통만.
- **할 것**: 뷰어 설정 › `뷰어 하단 정보 표시` 를 `독서 진행률` 이 든 것(`독서 진행률` · `독서 진행률, 페이지 번호`)으로 둔다(`정보 표시 없음` 이면 아래 줄이 `- %` 라 읽는 중 진행률이 들어오지 않는다). 선택지는 교보eBook 과 같다(2.2.6 APK 문자열, 2026-10-22). 서재는 목록 보기를 권한다.
- **표지**: 목록 보기 서재 칸의 표지를 잘라 온다. 표지 보기 칸에는 제목이 없어 어느 책의 표지인지 몰라 자르지 않는다. 받는 중인 칸(표지 오른쪽 위 진행 원, 받기 묶음 `bookshelf_main_grid_item_download_layout`)도 자르지 않는다(2026-10-31 페블에서 원이 표지에 찍혔다. 같은 묶음의 받기 단추가 받지 않은 칸에 보이는지는 **(미확인)**, 받은 칸은 묶음이 감춰진다). 서재 쪽 넘기기(`vpBookShelf`)가 화면 밖에 둔 옆 쪽의 같은 책 칸(보이지 않음, 폭이 음수)은 읽지 않는다(그 칸이 먼저 잡혀 표지를 자르지 못했다, 2026-10-31 페블).
- **표지 보기 서재**: 칸에 제목이 없어 서재가 멈출 때 칸마다 표지를 칸 자리·반납일 글자 열쇠로 잘라 두고, 누른 칸(누름 글자 `15일`·`0%`)의 반납일·열쇠를 기억했다가 그 뒤 읽는 화면에서 메뉴 제목으로 책이 정해지면 반납일·표지를 붙인다. 칸의 반납일 글자(`15일`)가 표지 그림 아래쪽에 겹쳐 있어 표지에 같이 찍힌다(사용자 결정, 안내에 적음). 저자는 들어오지 않는다. 2026-11-20 갤럭시 A23(2.2.6, 고양시도서관센터 대출 책)에서 확인: 홈에 그 책이 표지·`반납 15일 남음` 과 함께 들어왔다.
- **제목**: 목록 보기 서재에서 누른 칸(읽는 화면이 열릴 때 편 것으로 본다. 받지 않은 칸은 누르면 받기만 해, 받기만 한 책은 들어오지 않는다). 표지 보기 서재로 연 책은 읽는 화면에서 메뉴를 띄우면 위 막대의 제목으로 들어온다. 읽는 화면은 책을 연 뒤 쪽수를 세는 동안(아래 줄 `- % ( - /326p)`) 본문 웹 화면·창 맨 바깥 묶음(`FrameLayout`)이 0.2~0.3초마다 내용 바뀜을 보내 잠잠해지지 않아, 그 동안 띄운 메뉴의 제목을 읽지 못했다(2026-11-20 갤럭시 A23: 7.7초에 116번, 가장 긴 틈 0.44초). 그 두 종류는 잠잠하기 판단에서 뺀다(`ignoresViewerContent`, 메뉴 `bottomNavLinear`·아래 줄 `bookIndicator` 는 그대로 본다).
- **저자**: 목록 보기 서재 칸.
- **진행률**: 서재 칸(`47%`), 읽는 화면 아래 줄(뷰어 하단 정보 표시에 독서 진행률이 있을 때).
- **반납일**: 서재 칸 `반납 4일 남음`, 표지 보기는 누른 칸의 `15일`. 표지 보기 칸은 반납까지 하루가 안 남으면 `5시간`, 한 시간이 안 남으면 `30분`(365일 넘게 남으면 `1년`)으로 쓴다(2.2.6 코드). 1.9.4 까지는 `5시간` 을 상태 글자로 알아보지 못해 그 칸을 누르면 `5시간` 이라는 책이 들어왔다(2026-12-04 사용자 제보, `STATUS_ONLY` 에 `시간`·`분`을 더함).
- **제약**: 표지 보기 서재에서는 읽다가 메뉴를 띄워야 책이 들어온다(메뉴 없이 서재로 돌아오면 누른 칸의 반납일·표지는 버린다).

### 교보eBook `com.kyobo.ebook.eink`(e-ink)·`com.kyobo.ebook.common.b2c`(휴대폰)

- **권한**: 공통만.
- **할 것**: 책을 펴면 메뉴를 한 번 띄운다. 뷰어 설정 › `뷰어 하단 정보 표시` 는 `독서 진행률` 이 든 것으로 둔다. 선택지는 `독서 진행률` · `페이지 번호` · `독서 진행률, 페이지 번호` · `시계` · `정보 표시 없음` 이고 처음 값은 `독서 진행률, 페이지 번호` 다(휴대폰 판 3.9.14 디컴파일: `PageInfoSettingActivity`, 설정 값 `viewer_page_info` 가 비면 "2"). 앱 설정 화면의 `뷰어 설정` 묶음과 읽는 화면의 뷰어 설정 두 곳에 있다(2026-10-22, 에뮬레이터에서는 로그인 없이 책을 열 수 없어 화면은 못 봄. e-ink 판은 같은 공통 코드라 같다고 본다).
- **표지**: 가져오지 않는다(서재가 Compose 라 요소 이름이 없어 서재를 읽지 않는다). 빈 표지 → `인터넷에서 표지 찾기`·`기기에서 표지 고르기`.
- **제목**: 읽는 화면 메뉴의 위 막대 제목(기본책장·내 책장 어디서 열어도).
- **저자**: 가져오지 않는다.
- **진행률**: 읽는 화면 아래 줄.
- **반납일**: 가져오지 않는다.
- **제약**: 메뉴를 띄우기 전까지는 책이 들어오지 않는다. 책을 열자마자 앱이 창(`AlertDialog`, 읽는 화면과 함께 캡처가 막혀 내용은 못 봄)을 띄우면 그 창이 떠 있는 동안은 진행률도 들어오지 않는다(2026-10-24 크레마 페블 1.4.14, 다 읽은 책을 열 때 떴고 닫은 뒤 1쪽이 되었다. 창이 없을 때는 아래 줄 진행률과 메뉴 한 번으로 들어왔다).

### 밀리의서재(e-ink) `kr.co.millie.eink`

- **권한**: 공통만.
- **할 것**: 따로 없다(읽는 화면 아래 오른쪽 진행률이 기본으로 보인다. `뷰어 설정 › 책 하단 정보 표시` 에서 왼쪽으로 옮겨도 된다).
- **표지**: 서재 칸의 표지(서재가 멈췄을 때만. 앱을 다시 열 때 잠깐 모든 칸을 한 책으로 그린다). 받지 않은 칸(받기 단추)·받는 중·서비스 끝난 책(흰 막)은 자르지 않는다. 검색 상세의 `바로 읽기` 로 연 책은 상세의 책 그림(서재 썸네일보다 크다. 상세가 멈췄을 때 잘라 두었다가 그 책이 들어오면 붙인다).
- **제목**: 서재에서 누른 칸(읽는 화면이 열릴 때 편 것으로 본다. 받지 않은 칸은 누르면 받기만 한다), 검색 상세의 `바로 읽기`, 읽는 화면 메뉴의 위 막대 제목.
- **저자**: 서재 칸에 저자가 없다. 검색 상세의 `바로 읽기` 로 연 책만(받는 동안 받기 창이 상세 위에 떠 있어도 그 상세의 책으로 본다).
- **진행률**: 서재 칸, 읽는 화면 아래 오른쪽, 없으면 왼쪽 `tv_viewer_add_on_left`(불러오는 동안의 `0%` 는 뺀다. 왼쪽은 장 제목도 오므로 글자 전체가 %·쪽일 때만. 2026-12-31 사용자 제보(4.0)로 더함, 레이아웃은 2.4.0.0 에서 확인, 왼쪽에 놓인 실제 글자 모양은 미확인).
- **반납일**: 없다(구독).
- **제약**: 없음.

### 밀리의서재(휴대폰) `kr.co.millie.millieshelf`

- **권한**: 공통만.
- **할 것**: 내서재에서 책 **표지**를 눌러 연다(제목·`⋮` 는 책 메뉴를 띄운다). 읽는 중 진행률은 메뉴를 띄워야 들어온다.
- **표지**: 내서재(웹 화면)의 표지 단추 자리를 잘라 온다(찍은 뒤에도 같은 자리일 때만).
- **제목·저자**: 표지 단추 글자(`제목/저자 지음 / 옮긴이 옮김 썸네일`), 읽는 화면 메뉴의 제목.
- **진행률**: 서재에 없다. 읽는 화면 메뉴의 `0%`(없으면 쪽). 아래 줄은 기본으로 비어 있다.
- **반납일**: 없다.
- **제약**: 읽는 화면은 화면 캡처가 막혀 있다(표지는 서재에서만).

### 알라딘 `kr.co.aladin.ebook`

- **권한**: 공통만.
- **할 것**: 서재는 목록 보기를 권한다(격자 보기 칸은 눌러도 알림이 없다).
- **표지**: 서재가 보이는 대로 잘라 온다(격자·목록). 서재를 거치지 않고 이어 읽기로 연 책은 서재로 돌아갈 때까지 빈 표지일 수 있다.
- **제목**: 목록 보기에서 누른 칸. 격자 보기·이어 읽기로 연 책은 읽는 화면 메뉴의 제목, 또는 서재로 돌아왔을 때 아래 '최근 읽은 책'(늦게 바뀌어, 바뀐 것을 볼 때까지 기다린다).
- **저자**: 목록 보기 칸(`한강 지음` → 한강).
- **진행률**: 목록 보기 칸, 읽는 화면 아래 쪽 표시(`6 / 368`, 쪽 ÷ 전체). PDF·만화는 메뉴의 쪽.
- **반납일**: 목록 보기 칸의 대여 기한.
- **제약**: 격자 보기 서재·이어 읽기로 연 책은 읽다가 메뉴를 띄워야 들어온다. 서재 편집 중에는 읽지 않는다.

### 부커스(1.x) `com.bookers.ebook`

- **권한**: 공통만.
- **할 것**: 뷰어 설정에서 하단 정보를 켠다(끄면 진행률은 메뉴를 띄울 때 쪽으로). 저자를 받으려면 리스트 보기.
- **표지**: 서재가 보이는 대로 잘라 온다.
- **제목**: 내서재에서 누른 칸(읽는 화면이 열릴 때 편 것으로 본다. 칸의 받기 단추를 눌러 받기만 한 책은 들어오지 않는다), 읽는 화면 메뉴의 제목.
- **저자**: 리스트 보기 칸(격자 보기에는 없다).
- **진행률**: 서재 칸, 읽는 화면 아래 줄(하단 정보) 또는 메뉴의 쪽(서재에 맞춰 올림).
- **반납일**: 다운로드 탭 칸의 대여 기한(`14일 남음`), 격자 보기 칸의 `9일 남음`.
- **제약**: 읽는 화면은 화면 캡처가 막혀 있다. 2.0.0 부터는 패키지만 같은 새 앱이라 아래 `부커스(2.0 부터)` 로 따로 읽는다(깔린 판의 versionCode 205 부터, `Bookers2.handles`). 1.0.33(versionCode 134, APKPure XAPK)의 매니페스트·자원에서 이 앱 파일이 쓰는 화면 `ui.purchase.PurchaseActivity`·`ui.viewer.epub.EpubActivity`와 요소 이름 여덟 개가 그대로인 것을 봤다(2026-10-24, 그 판에는 2.0.0 의 `com.bookers.app.MainActivity` 가 없다). 그 XAPK(서명이 Play 배포 인증서·source stamp 와 맞음)를 크레마 페블에 깔아 법원도서관 계정으로 시험했다(2026-10-24): 읽고 싶은 책 격자 칸의 받기 단추만 눌러도 책이 들어와(누르면 바로 편 것으로 봤다, 개편 전부터) 읽는 화면이 열려야 편 것으로 바꿨고(`openOnViewer`), 그 뒤 받기만 한 책은 들어오지 않고 열면 들어왔다(표지, 메뉴 `4 / 1068` → 1% 올림, 다운로드 탭 `13일 남음` → 반납일). 메뉴 제목도 서재처럼 `(접근성)` 이 붙어 같은 책으로 이어진다. 탭을 눌러도 책이 아니다.

### 부커스(2.0 부터) `com.bookers.ebook`(versionCode 205~)

- **권한**: 공통만.
- **할 것**: 따로 없다. 오늘 읽은 시간은 자동 추가를 켜 둬야 센다(읽는 화면이 서재 액티비티 안에 뜬다).
- **표지**: 책 상세(홈·검색에서 책을 누른 화면, 내 서재 칸의 `⋮` › `상세 보기`. `⋮` 는 인터넷에 연결돼 있을 때만 보인다)의 표지 그림. 내 서재의 칸은 `다운로드` 탭의 표지 위에 반납 딱지(`⏰ D-14`)가 그려져 자르지 않는다. 내 서재에서만 연 책은 빈 표지. 상세 제목과 메뉴 제목이 다른 책은 `같은 책` 이라 답한 뒤부터 붙는다.
- **제목**: 읽는 화면 메뉴의 제목(책을 열면 메뉴가 떠 있다. 처음 연 책은 첫 실행 안내가 가려 닫을 때까지 책 모름)으로만 넣는다. 메뉴의 제목은 EPUB 파일의 제목이라 서재·상세의 제목(도서관 상품 이름)과 다를 수 있다(`위버멘쉬` / `위버멘쉬 (30만부 기념 개정판)`). 그래서 내 서재 칸·책 상세 `바로읽기` 를 눌러 열어도 그 칸의 제목으로 넣지 않고(메뉴 제목을 읽을 때까지 책 모름, 연 때부터의 시간은 그 책에), 그 칸의 제목이 메뉴 제목과 다르면 홈에서 `같은 책인가요?` 로 묻는다(`같은 책` 이면 그 서재 제목의 칸·상세를 이 책으로 읽는다). 서재 제목이 메뉴 제목에 `(접근성)`(접근성 전자책)만 붙인 것이면 묻지 않고 같은 책으로 보고, 1.x·1.7.5 까지 `(접근성)` 을 붙여 들어간 책은 메뉴 제목으로 그 책을 찾는다. 1.7.5 까지는 누른 칸의 제목으로도 넣어 제목이 다른 책이 두 권이 됐다(2026-11-04 사용자 제보, 아래 `부커스 2.0.1`).
- **저자**: 내 서재 칸(격자·리스트, 끝의 읽는 사람 수 `12,335` 는 뺀다), 책 상세. 메뉴 제목과 서재 제목이 다르면 `같은 책` 이라 답한 뒤부터.
- **진행률**: 읽는 화면 아래 가운데 쪽(`7/343`, 메뉴 없이 늘 보인다). 서재 칸의 % 는 읽는 화면보다 늦게 바뀌어 쓰지 않는다.
- **반납일**: 내 서재 칸의 `D-14`(불러온 뒤에 붙는다).
- **제약**: 읽는 화면은 화면 캡처가 막혀 있다. PDF 책은 따로 뜨는 `com.bookers.app.pdf.PdfReaderActivity`(캡처 막힘)에서 열려 자동 추가가 보지 않는다. 갤럭시 A23(안드로이드 14)에서 확인, 크레마 페블에서는 앱 안 업데이트(`bookers.ota.updater`)가 두 번 실패해 되돌린 뒤 빈 화면만 보였다(2026-10-24). 2.0.1 은 에뮬레이터 `CremaPebble_A11_Play` 에서 확인(2026-11-04).

### 리디 `com.initialcoms.ridi`·리디(원스토어) `com.ridi.books.onestore`

- **권한**: 공통만.
- **할 것**: 뷰어 설정 › 하단 좌/우 정보 표시를 독서 진행률·페이지 번호로 둔다(꺼 두면 진행률은 메뉴의 쪽으로). 책을 펴면 메뉴를 한 번 띄운다.
- **표지**: 서재(내 서재 탭·작품 화면, 26.11 부터는 `모든 책장` 의 최근 본·구매 목록 등)에서 서재가 멈췄을 때 잘라 온다. 받지 않은 권은 자르지 않는다. 리디가 마지막 읽던 화면으로 바로 열려 서재를 거치지 않았거나 서재가 뜨자마자 책을 눌렀으면, 서재로 돌아와 표지가 2~3초 보일 때까지 빈 표지(자동 추가 안내에도 적었다).
- **제목**: 읽는 화면 메뉴의 제목(만화는 `1권` 까지). 서재는 칸을 눌러도 알림이 없어 쓰지 않는다.
- **웹소설·웹툰**: 한 화가 한 권이라 메뉴 제목이 `이세계 착각 헌터 1화`·`록사나 : 여주인공의 오빠를 지키는 방법 1화` 처럼 작품과 화다(26.11.4, 갤럭시 A23 2026-12-02. 웹소설은 `EPubReaderActivity`, 웹툰은 `WebtoonReaderActivity`. 작품 화면의 회차 줄도 `이세계 착각 헌터 1화`). 끝의 `<번호>화` 를 떼어 작품 하나를 책 한 권으로 두고(1.9.3 까지는 웹소설은 화마다 한 권, 웹툰은 읽는 화면으로 알지 못해 들어오지 않았다) 진행률 대신 화(`1화`)를 둔다(홈에 `1화 읽는 중`). 화 안의 쪽(`1 / 24`)·% 는 쓰지 않는다(메뉴가 닫힌 화면의 아래 좌·우 정보도, 편 책이 화로 읽는 작품이면). 메뉴의 `다음화` 로 넘어가면 같은 읽는 화면에서 제목만 바뀐다. 전자책·만화 권(`… 1권`)은 그대로 권마다 한 책. 외전·프롤로그처럼 `<번호>화` 로 끝나지 않는 화는 따로 한 권이 된다 **(미확인)**.
- **저자**: 가져오지 않는다(서재 칸 설명·메뉴 어디에도 없다).
- **진행률**: 목록 보기 서재 칸 설명 끝(`…, 소장, 48%`. 26.11 의 최근 본은 옆 `이어보기` 칸에 있어 읽지 않는다), 읽는 화면 아래 좌·우(`2%`·`15 / 640`. 둘 다 있으면 % 를 먼저), 꺼 두면 메뉴의 쪽(`14 / 626`).
- **반납일**: 가져오지 않는다.
- **제약**: 메뉴를 띄우기 전까지는 책이 들어오지 않는다. 원스토어판은 Play 판과 같은 코드라고 보고 읽는다 **(미확인)**. 26.10.2(2026-10-24 업데이트)도 크레마 페블에서 같게 들어왔다.

### Readwise Books `com.bookwise` (2026-12-23, 에뮬레이터 `CremaPebble_A11_Play_Readwise`(안드로이드 11), Play 스토어 7.5.1 (780), **지원**, hissinger/readblio#37)

- **받기**: Play 스토어. 로그인해야 쓴다. 시험 책은 직접 만든 EPUB 둘을 앱에서 올렸다(12장짜리 『Harbor Lantern Test』 Mina Example, 『Winter Garden: A Test Story』 Theo Sample).
- **화면**(uiautomator): React Native 라 액티비티는 `MainActivity` 하나이고 요소 이름은 패키지 없는 테스트 id. 읽는 화면은 `webviewContainer`, 위 막대는 설명 `Expand menu`(메뉴가 닫히면 책 제목, 띄우면 `backButton`·`tocButton` 과 장 제목), 아래 `reading-progress-view`(`3%`, 메뉴를 띄우면 `3% of book`), 건너뛴 뒤의 `ReturnToReadingButton`(`Return to 3%`, 진행률이 아니다). 읽는 화면·창 아래에 서재와 책 상세가 요소로 그대로 남는다.
- **서재 칸**: 설명이 제목인 단추, 안의 `ImageView` 가 표지 자리 그대로. 저자는 없고 딱지 글자(`3%`·`NEW`)만 있다. Library 의 칸은 책 상세를 띄우고, 아래 막대 가운데 표지(설명 `Continue reading current book`)는 제목 없이 마지막 책을 연다.
- **앱 데이터**: `content://com.bookwise.launcherdata` 창구가 있으나 Readwise 가 정한 서명의 앱에만 내준다(쓰지 않는다).
- **Readblio**(`readers/ReadwiseBooks.kt`, `ReadwiseBooksReader`): 위 `자동 추가: 앱별로 가져오는 것` 대로.
  - 에뮬에서 확인: 읽는 화면을 연 채 덮어 설치 → 그 책. Library 칸 → 상세 → `Read` → 『Harbor Lantern Test』·저자·표지. 『Winter Garden』 다섯 쪽 넘김 → 6%, 나오면 딱지 있는 표지. 『Harbor』 상세만 보고 닫은 뒤 아래 막대로 『Winter Garden』 → 『Winter Garden』. 메뉴를 띄운 채 나와도 장 제목이 책으로 들어오지 않음. 읽은 시간이 책마다 셈.
  - **(미확인)**: 산 책·무료 샘플, PDF, 듣기(TTS·오디오북) 화면, 실기기, 앱 언어(영어뿐으로 보인다)가 바뀐 판. 읽는 화면을 가르는 이름은 앱이 업데이트하면 바뀔 수 있다.

### 리디페이퍼 4 앱 `com.ridi.paper`

- **권한**: 공통만.
- **할 것**: 책을 펴면 메뉴를 한 번 띄운다(내 서재 격자 칸에는 제목이 없고, 목록 칸의 제목은 글자 자체가 `유시민의 ... ` 로 잘려 있어 서재에서 누른 책을 알 수 없다).
- **표지**: 내 서재 아래 `최근 본 작품` 줄(`recent_book_cover`)에서 잘라 온다(안드로이드 11 부터). 그 줄의 표지라 작다(갤럭시 A23 에서 133×175px). 읽는 화면은 화면 캡처를 막는다.
- **제목**: 읽는 화면 메뉴 위 막대 `title`(전체 제목). 최근 본 작품 줄을 누르면 그 줄의 `recent_book_title` 로도.
- **저자**: 가져오지 않는다(구매 목록 칸에 `author` 가 있지만 제목이 잘려 있어 맞출 수 없다. 최근 본 작품 줄·메뉴에는 없다).
- **진행률**: 메뉴의 쪽(`reader_toolbar_page_text` `1` · `reader_toolbar_max_page_text` `51`, 두 요소), 아래 좌·우 정보를 켰으면 그것(`reader_left_info`·`reader_right_info`), 최근 본 작품 줄 `recent_book_progress_text`(`1%`).
- **반납일**: 가져오지 않는다(대여 책 칸의 `remain_time` 은 목록 칸이라 제목이 잘려 있다).
- **제약**: 휴대폰 리디(`com.initialcoms.ridi`)와 다른 패키지라 따로 받는다. 32비트 ARM 라이브러리만 있어 arm64 전용 기기·에뮬레이터에는 깔리지 않는다.

### YES24 전자도서관 `com.yes24.library.eink`(e-ink)·`com.yes24.library`(휴대폰)

- **권한**: 공통만.
- **할 것**: 따로 없다(읽는 화면 아래 진행률이 기본으로 보인다. 하단 정보를 켜면 그 자리에 쪽). 도서관 화면의 책 상세에서 `도서 읽기` 로 열면 메뉴를 띄운다.
- **표지**: 내 서재가 보이는 대로 잘라 온다.
- **제목**: 내 서재에서 누른 칸(칸 안의 받기·반납·연장 단추도 같은 알림이라 읽는 화면이 열릴 때 편 것으로 본다), 읽는 화면 메뉴의 제목.
- **저자**: 서재 칸(`<정지원,염선형 저>` → 지은이만).
- **진행률**: 읽는 화면 아래(`8%`, 하단 정보면 쪽으로 셈해 올림), 메뉴의 쪽. 서재의 진행 막대는 읽는 화면과 맞지 않아 쓰지 않는다.
- **반납일**: 서재 칸 `D-15`(마지막 날은 `D-day`).
- **제약**: 읽는 화면은 화면 캡처가 막혀 있다. 상세의 `다운로드 받기`·서재 칸의 받기 단추로 받기만 한 책은 들어오지 않는다(크레마 페블 e-ink 1.0.27·갤럭시 휴대폰 1.0.63 에서 확인, 2026-10-24). 휴대폰 판은 책을 처음 열면 사용 안내가 읽는 화면을 덮어, 위 `닫기` 를 누르기 전에는 진행률이 들어오지 않는다.

### my YES `com.yes24.ebook.einkstore`(크레마 기본 서점)

- **권한**: 공통만.
- **할 것**: 따로 없다(안내 화면에는 USB 디버깅 이야기를 넣지 않는다. 개발자 모드를 켠 사람만 겪는다).
- **표지**: 가져오지 않는다(앱 화면 전체가 화면 캡처를 막는다). 빈 표지 → `인터넷에서 표지 찾기`·`기기에서 표지 고르기`.
- **제목**: 기본책장·구매목록 창에서 누른 칸(내려받기·기간 만료 안내가 먼저 뜰 수 있어 2분 안에 읽는 화면이 열릴 때 편 것으로 본다), 읽는 화면 메뉴의 제목.
- **저자**: 서재 칸(`<김호연> 저` → 김호연).
- **진행률**: 읽는 화면 아래(`28%`, 책을 막 열 때의 `페이지 계산중` 은 뺀다), 메뉴.
- **반납일**: 서재에 날짜가 없다. 기간이 지난 대여 책은 표지 위 `기간만료` 로 `반납 기한 지남`.
- **제약**: 앱이 누른 요소를 비워 보내면 놓치고, 그때는 메뉴를 띄우면 들어온다. USB 디버깅이 켜져 있으면 my YES 가 스스로 닫힌다(앱의 보안 정책).

### YES24 eBook `com.yes24.ebook.fourth`(휴대폰·태블릿)

- **권한**: 공통만.
- **할 것**: 뷰어 화면설정 › `하단 정보 표시` 를 진행률이나 페이지가 든 것으로 바꾼다(기본 `모두 표시 안함`. 그대로면 진행률은 메뉴를 띄울 때만).
- **표지**: 내서재가 보이는 대로 잘라 온다. 다만 화면이 바뀐 뒤 1초 쉬고 1초 넘게 같은 자리인 칸만 자르므로(멈춘 서재는 1.5초) 내서재가 뜨자마자(2초 안) 책을 누르면 그때는 못 자르고, 다음에 내서재에서 그 책이 보일 때 들어온다. 홈 단추로 나가면 YES24 eBook 이 다음에 읽는 화면으로 바로 열려 내서재를 거치지 않아 계속 빈 표지로 남는다(2026-11-20 갤럭시 A23 3.4.44 재현, 이슈 #20). 안내의 표지 줄과 `알아 둘 것` 에 적었다. 탭을 넘기는 중에는 자르지 않는데, 1초 안에 다른 탭으로 갔다 돌아오면 드물게 밀린 표지가 들어올 수 있어 안내의 `알아 둘 것` 에 적었다(고치는 법은 안내에 적지 않고 문제 해결 문서에).
- **제목**: 내서재(읽고 있는 책·책장·구매한 책)와 묶음 칸(`총 9권`)을 누르면 뜨는 시리즈 책 목록(`PurchaseMetaActivity`)에서 누른 칸, 읽는 화면 메뉴의 제목. 시리즈 책 목록을 서재로 보지 않으면 묶음 칸이 누른 칸으로 남아 시리즈 이름으로 들어왔다(2026-10-24 갤럭시, `크리스마스의 청혼` → `크리스마스의 청혼 (외전)`, `쿵후보이 친미 (개정판) 12권`).
- **저자**: 서재 칸.
- **진행률**: 읽는 화면 아래 줄(하단 정보), 메뉴의 쪽(`1 / 519`). 서재 칸의 % 는 읽는 화면보다 늦게 바뀌어 쓰지 않는다.
- **반납일**: 없다.
- **제약**: 읽는 화면은 화면 캡처가 막혀 있다.

### 문리더 `com.flyersoft.moonreader`·문리더 Pro `com.flyersoft.moonreaderp`·갤럭시 스토어판 `com.flyersoft.moonreaderpsum`

- **권한**: 공통(책 파일 읽기는 쓰지 않는다).
- **할 것**: 서재의 최근 목록·책장(목록·격자 보기)에서 책 칸을 눌러 연다. 홈 탭의 '최근 목록' 줄과 책장 보기(나무 선반)는 칸에 표지뿐이라 메뉴를 띄워야 한다. 문리더는 홈 탭의 줄과 그 오른쪽 `›` 로 들어가는 전체 화면을 둘 다 '최근 목록' 이라 불러 헷갈리므로, 앱 안내의 할 것에는 어디서 열든 통하는 메뉴 띄우기만 적고, 홈 탭 줄에서 연 책을 알 수 없는 까닭은 알아 둘 것에, `›` 목록은 표지 줄에 적는다(2026-12-24 에뮬 `Ocean5Pro_A14` 유료판 10.7: 홈 탭 줄은 메뉴를 띄워야, `›` 목록은 바로 들어온다).
- **표지**: 최근 목록 화면·책장 목록(목록·격자 보기) 칸의 표지를 보이는 대로 잘라 온다. 홈 탭 최근 줄·책장 보기로 연 책은 칸에 제목이 없어 표지를 자르지 못한다(그 책을 최근 목록 화면에서 한 번 보면 들어온다). 안드로이드 10 이하는 화면 캡처가 없어 들어오지 않는다.
- **제목**: 서재에서 누른 칸, 읽는 화면 메뉴의 제목(`제목 - 저자`. TXT 등은 파일 이름에서 확장자를 뗀 것).
- **저자**: 목록 보기 칸, 메뉴 제목의 ` - ` 뒤.
- **진행률**: 서재 칸, 읽는 화면 아래 상태 줄 오른쪽(`30.9%` → 30, 설정에 따라 쪽), 메뉴.
- **반납일**: 없다(내 파일).
- **제약**: 책장의 묶음 칸은 책으로 보지 않는다. 무료판이 읽는 화면을 닫을 때 띄우는 광고는 읽은 시간에서 빠진다.
- **홈에서 열기**: 앱을 연다(읽는 화면이 떠 있으면 그 화면으로 돌아가고, 닫혀 있으면 서재). 문리더는 연 파일 경로를 내놓지 않아(아래 `연 파일 경로를 밖에서 알 길`) 그 책을 바로 열 수 없다. 1.7.2 까지는 메뉴 제목으로 저장소 전체에서 EPUB 을 찾아 표지를 꺼냈고, 다음 판을 만들며 그 파일로 바로 열기도 시험했지만(2026-11-01, 사용자 댓글) 같은 책이 여러 폴더에 있으면 맞는 파일인지 알 수 없고 SD 카드는 찾지 못해 둘 다 뺐다.

### 이지뷰어 `com.ezne.easyview.n`·`.free`·채리뷰어 `com.ezne.easyview.pro`

- **권한**: 공통 + 책 파일 읽기(선택, 표지·책 정보, 서버에서 받은 파일).
- **할 것**: 이지뷰어 서재(파일 목록의 폴더·최근문서·즐겨찾기 탭)에서 책 칸을 눌러 연다. 읽는 화면 위 줄에 파일 이름과 쪽이 보여야 한다(이지뷰어 기본).
- **표지**: 목록 그림에서 아래 파일 종류 띠를 빼고 잘라 온다(작다). 글 파일(TXT 등)은 첫 쪽 미리 보기라 자르지 않는다. 책 파일 읽기를 켜면 EPUB 표지, CBZ 는 묶음 안 첫 그림을 꺼내 쓴다. 그림 폴더는 첫 그림.
- **제목**: 목록 보기 칸의 EPUB 책 정보, 없으면 파일 이름(확장자 뗌). 책 파일 읽기를 켜면 EPUB 책 정보로 바로잡는다. 읽는 화면·메뉴에는 파일 이름뿐이라 그 파일로 넣은 책을 찾는다.
- **저자**: 목록 보기 칸의 `저자:`, 책 파일 읽기를 켜면 EPUB 책 정보.
- **진행률**: 서재 칸(`23.5%`), 읽는 화면 위 줄(EPUB 은 장까지 셈, 그 밖은 쪽).
- **반납일**: 없다(내 파일).
- **제약**: 다른 앱으로 연 파일은 넣지 않는다. 폴더가 다르면 이름이 같아도 다른 책. 홈에서 책을 누르면 그 파일을 바로 연다. 채리뷰어는 같은 코드라고 보고 읽는다 **(미확인)**.

### 킨들 `com.amazon.kindle`

- **권한**: 공통만.
- **할 것**: 따로 없다(앱에 한국어가 없어 영어 화면). 받지 않았던 책·읽는 중 진행률은 메뉴를 띄운다.
- **표지**: 목록 보기 서재 칸의 표지. 격자 보기·홈 탭 칸은 표지 위에 진행률 띠·받음 표시를 그려 그런 칸은 자르지 않고, 읽고 서재로 돌아오면 이어 읽기 표지에서 가져온다(목록 보기보다 작다). 보낸 문서(Send to Kindle·이메일)는 킨들이 서재 칸에 기본 표지(`KINDLE`·파일 이름·`k`)를 그려 그것은 버리고, 읽고 서재로 돌아오면 이어 읽기 표지에서 가져온다(표지 없는 문서는 끝까지 기본 표지라 빈 표지).
- **제목**: 받은 책 칸을 누르면(읽는 화면이 열릴 때), 받지 않았던 책은 읽는 화면 메뉴의 제목.
- **저자**: 서재 칸(`Brontë, Emily` → Emily Brontë).
- **진행률**: 서재 칸 설명(`Reading is 4% completed`), 읽는 화면 메뉴(`Page 15 of 325 • 4%`). 읽는 화면 본문·아래 줄은 직접 그려 보이지 않는다.
- **반납일**: 없다.
- **제약**: 없음.

### Libby `com.overdrive.mobile.android.libby`

- **권한**: 공통. 오늘 읽은 시간은 자동 추가도 켜 둬야 센다(읽는 화면이 따로 화면이 아니라 앱 안의 요소라).
- **할 것**: 읽는 중 진행률은 메뉴를 띄운다.
- **표지**: 서가(대출 목록) 칸의 표지 자리를 잘라 온다(아래 탭 줄·'지금 읽고 있는 자료' 띠에 가린 칸은 빼고).
- **제목·저자**: 읽는 화면에 늘 있는 숨은 안내 글자(`… 제목, 저자 .`)로 메뉴 없이 안다. 서가 칸의 이름표에서도.
- **진행률**: 서가 칸(`0%를 읽음`), 읽는 화면 메뉴의 쪽(`페이지 6` · `총 50 페이지`).
- **반납일**: 서가 칸(`만료일: 14일`·`만료일: 2시간`·`지금 만료`, 영어도).
- **제약**: 서가에서는 제목 글자를 누른 칸만 칸으로 맞추고(읽는 화면이 열릴 때 편 것으로), 칸 안의 `책 열기`·`대출 관리` 는 가리려면 앱 언어 글자를 봐야 해 칸으로 보지 않는다(누르면 앞서 누른 칸은 버린다). 어느 쪽이든 읽는 화면의 안내 글자로 그 책이 다시 정해진다. 옛 WebView 는 진행률을 모를 수 있다.

### 네오리더(BOOX) `com.onyx.kreader`

- **권한**: 공통 + 책 파일 읽기(선택, 표지).
- **할 것**: 따로 없다. 책은 BOOX 런처의 서재·파일 관리자에서 연다(네오리더에는 서재가 없다).
- **표지**: 빈 표지. 책 파일 읽기를 켜면 EPUB 표지를 꺼낸다.
- **제목·저자**: 네오리더가 내놓은 데이터(연 책마다 제목·저자·파일 경로)로 메뉴 없이 안다(파일 안의 책 정보, 없으면 파일 이름). 책은 파일로 가른다.
- **진행률**: 읽는 화면 아래 상태 줄의 진행(`12/300`·`4.0%`), 메뉴의 쪽.
- **반납일**: 없다(내 파일).
- **제약**: 파일을 알 때만 넣는다. DJVU·책 정보 없는 만화처럼 다시 열 때 저장하지 않는 형식은 메뉴를 띄워야 안다. 홈에서 책을 누르면 그 파일을 네오리더로 바로 연다.

### KOReader `org.koreader.launcher`·`org.koreader.launcher.fdroid`

- **권한**: 공통 + 책 파일 읽기(**꼭 필요**). 없으면 책을 넣지 않고 읽은 시간은 앱이 앞에 있던 동안을 책 없이 센다.
- **할 것**: 따로 없다. KOReader 는 화면에 책을 드러내지 않아 KOReader 가 남기는 기록 파일을 읽는다.
- **표지**: EPUB 이면 책 파일의 표지, ZIP 만화(CBZ·ZIP)는 묶음 안 첫 그림. CBR·CB7 등 압축 만화는 설정 › 독서 › 만화 표지(CBR·CB7) 압축 해제용 도구(libarchive)를 받으면 같은 첫 그림. PDF 는 첫 쪽을 그린 그림(다음 판부터, Librera 와 같은 `BookFiles.withPdf`. 암호가 걸린 PDF 는 없다). 그 밖의 형식(DjVu 등)은 표지가 없다.
- **제목·저자**: 책 옆 `.sdr` 의 책 정보(KOReader 에서 고친 책 정보가 먼저). 처음 연 책은 EPUB 책 정보, 아니면 파일 이름.
- **진행률**: `.sdr` 의 진행률. 책을 닫거나 KOReader 에서 나올 때 쓰여, 그 뒤 홈에 돌아오면 바뀐다.
- **반납일**: 없다(내 파일).
- **제약**: 지켜보지 않고 KOReader 가 앞에 올 때와 홈으로 돌아올 때 한 번씩 맞춘다(그래서 KOReader 에서 연 책은 홈으로 돌아오면 들어온다). 읽은 시간은 책이 열려 있던 동안만. 홈에서 책을 누르면 그 파일을 바로 연다.

### Readest `com.bilingify.readest`

- **권한**: 공통 + 책 파일 읽기(Readest 데이터를 `/sdcard/0`·`/sdcard/1` 로 옮겼을 때 표지·저자·진행률). 읽은 시간은 Libby 처럼 읽는 화면이 보인 동안만(자동 추가가 꺼져 있으면 세지 않는다).
- **할 것**: Readest › 고급 설정 › `데이터 위치 변경` › `새 폴더 선택` 에서 `/sdcard/0`(내장 공유 저장소)이나 `/sdcard/1`(SD 카드)을 고르게 한다(고를 수 있는 자리: 저장소 맨 위·`Books`·`Documents`·`Download`·SD 카드, 직접 고른 폴더. `/sdcard/APPDATA/Documents` 는 실제로 `Android/data/com.bilingify.readest/files/Documents/Readest`(안드로이드 11+ 은 다른 앱이 읽을 수 없다)라 읽지 못한다(안내는 `/sdcard/0`·`/sdcard/1` 만 적는다). 책을 연 뒤 옮기면 실패할 수 있어 Readest 를 다시 켠 직후에). 옮기지 않으면 서재에서 책을 눌러 연다.
- **표지**: 데이터의 `cover.png`. 옮기지 않았으면 서재 칸(격자·목록 보기)을 자리로 셈해 잘라 온다.
- **제목**: 데이터의 제목. 옮기지 않았으면 서재에서 누른 칸, 다른 길로 연 책은 목차 창의 제목. 한 번 안 책은 읽는 화면의 책 해시로 다음부터 어떻게 열어도 안다.
- **저자**: 데이터의 저자. 옮기지 않았으면 목차 창을 열 때만(서재 칸에는 제목뿐).
- **진행률**: 데이터의 진행률(쪽을 넘길 때마다 바뀐다). 옮기지 않았으면 `읽기 진행 상황` 창을 열 때, 그 뒤로는 쪽을 넘길 때마다 쪽 안내 글자 ÷ 그 창에서 본 전체 쪽. 화면 아래 쪽 표시는 접근성에서 숨겨져 있다.
- **반납일**: 없다(내 파일).
- **제약**: 홈에서 책을 누르면 `readest://book/<해시>` 로 그 책을 바로 연다.

### BookFusion `com.bookfusion.android.reader`

- **권한**: 공통.
- **할 것**: 책은 Bookshelf 화면에서 눌러 연다(`You're currently reading` 줄·격자 보기 칸, 목록 보기 칸은 책 상세의 `Read`). 읽는 중 진행률은 가운데를 눌러 메뉴를 띄워야 들어온다.
- **표지**: 서재 칸(격자 보기, `You're currently reading` 줄)·책 상세에서 잘라 온다(목록 보기 칸은 읽지 않는다. 그 칸을 누르면 뜨는 상세에서).
- **제목·저자**: 서재에서 누른 칸, 목록 보기는 그 칸을 누르면 뜨는 책 상세. 읽는 화면에는 제목이 없어 다른 길로 연 책(앱을 다시 열어 이어진 읽는 화면은 앞서 연 책으로 본다)은 알 수 없고, 서재에서 넘어왔는데 누른 칸을 모르면 '책 모름'으로 둔다.
- **진행률**: 메뉴 아래 줄 오른쪽 끝(`14.5%`). 서재에는 없다.
- **반납일**: 없다.
- **제약**: 홈에서 책을 누르면 BookFusion 을 연다(특정 책 바로 열기는 없다). 계정 책 가운데 받지 않은 책은 서재에서 누르면 책 상세의 `Download` → `Read` 로 열고, 그렇게 연 책도 들어온다(표지는 받기 전 상세에서 자른다).

### 우주 `com.inno.woojoo`

- **권한**: 공통 + 책 파일 읽기(있으면 다른 길로 연 책도 메뉴 없이 알고, 홈에서 그 파일을 바로 연다).
- **할 것**: 책은 내 서재에서 눌러 연다. 책 파일 읽기가 없으면 다른 길로 연 책과 PDF·만화는 읽다가 가운데를 눌러 메뉴를 띄워야 들어온다.
- **표지**: 서재 칸에서 잘라 온다(EPUB 등). 파일을 알면 EPUB 파일의 표지, CBZ 는 묶음 안 첫 그림(우주로는 시험하지 않음). PDF·그 밖의 만화는 우주 기록의 표지 그림(`thumb_path`).
- **제목·저자**: 서재에서 누른 칸(저자는 목록 보기 `title2`, 격자 보기는 칸 설명), 메뉴 제목, 우주 기록 `Woojoo/RecentBooks/RecentBooks.json`. PDF·만화는 읽는 화면 제목이 파일 이름이라 파일 이름(확장자 뗌)으로 들어온다(서재 칸은 PDF 속 제목이라 쓰지 않는다).
- **진행률**: 서재 칸(`1%`), 메뉴 아래 줄 `(14%)`, 상태 표시줄(켰을 때 `13 / 96`), 책을 열 때 우주 기록에 적힌 것(지난번 닫은 곳), 읽는 동안 쪽마다 적히는 `app-Progress.json`(책 파일 읽기).
- **반납일**: 없다(내 파일).
- **제약**: 우주는 책을 닫을 때도 우주 기록에 적어, 닫고 곧(3초 안) 다른 칸을 누르면 메뉴 없이 묻는 기록 맨 앞이 닫은 책이다. 그래서 앞서 책을 편 것으로 적은 때보다 앞에 적힌 기록은 믿지 않는다(2026-10-24 에뮬, 고치기 전 세 번 모두 닫은 책으로 덮였다). 홈에서 책을 누르면 파일을 아는 책은 `OpenerActivity` 로 그 파일을 바로 연다(모르면 앱). 홈 버튼으로 나오면 그때의 진행률은 다음에 그 책을 열 때(또는 서재·메뉴에서) 맞춰진다.

### Google Play 북 `com.google.android.apps.books`

- **권한**: 공통.
- **할 것**: 없다.
- **표지**: 라이브러리(`내 도서`)의 칸에서 잘라 온다(직접 올린 책도). 격자 보기에서 받지 않은 책은 받기 아이콘이 겹쳐 받은 뒤에. 라이브러리에 들어가지 않는 무료 샘플은 스토어의 책 상세 화면에서.
- **제목**: 읽는 화면의 창 제목(메뉴 없이 늘). 책을 불러오는 동안의 `Play 북` 은 쓰지 않는다.
- **저자**: 라이브러리 칸·스토어 책 상세. 마지막으로 본 칸에 같은 책이 있으면 그 책을 열 때, 아니면 라이브러리를 다시 볼 때 채운다.
- **진행률**: 메뉴의 쪽(`6/110`), 메뉴가 없으면 본문 설명의 쪽. 앱이 그리는 % 와 1 차이가 날 수 있다.
- **반납일**: 없다.
- **제약**: 홈에서 책을 누르면 Play 북을 연다(책 바로 열기는 조사하지 않았다).

### Mihon `app.mihon`·Kahon `com.amanoteam.kahon`·Komikku `app.komikku`

- **권한**: 공통 + 책 파일 읽기(로컬 만화는 작품 폴더의 표지 그림. 온라인 소스 작품에는 쓸모가 없지만 책 파일 읽기가 필요한 앱으로 두어 시작하기·홈에서 묻는다).
- **할 것**: 화를 펴면 가운데를 눌러 메뉴를 한 번 띄운다(작품 화면에서 화를 눌러 연 화는 띄우지 않아도 바로 들어온다).
- **표지**: 서재 격자 칸·기록 탭 줄·작품 화면의 표지를 잘라 온다(위 막대·아래 탭 줄에 가려 있으면 자르지 않는다). 서재 칸 표지에는 Mihon 이 그 위에 그린 제목·읽지 않은 화 수·로컬 표시가 함께 들어간다(안내에 적음). 책 파일 읽기를 켜면 로컬 만화는 작품 폴더의 `cover.*` 로 바꾼다(사용자가 고른 표지는 그대로. 온라인 소스 작품의 표지 캐시는 `Android/data` 라 읽을 수 없다). 업데이트 탭·서재 목록 보기는 표지를 정사각형으로 잘라 그려 쓰지 않는다. Mihon 이 표지를 불러오기 전·못 불러왔을 때 그리는 빈 표지(옅은 회색 한 가지 색, 못 불러왔으면 가운데 같은 색 그림 아이콘)는 자르지 않는다(1.6.1 은 잘라 붙였다. 그런 책은 다음에 펴거나 상세를 볼 때 지우고 다시 자른다).
- **제목**: 작품 화면, 읽는 화면 메뉴 위 줄.
- **저자**: 화면에서는 작품 화면에만 있다(화를 열 때, 메뉴로 먼저 들어온 작품은 작품 화면을 볼 때 채운다). 책 파일 읽기를 켜면 책을 펼 때 로컬 만화 정보(`details.json`·`ComicInfo.xml`)·받은 화의 `ComicInfo.xml`·자동 백업(`.tachibk`)에서 찾아 채운다. 앱이 `작가 미상` 으로 보이면 넣지 않는다.
- **진행률**: % 는 없다(읽는 화면에 그 화의 쪽만 있다). 대신 메뉴 위 줄 아래의 화 이름(`Chapter 12`·`12화`, 소스가 쓴 그대로)을 % 자리에 보인다(DB `shelf.chapter`). 메뉴를 띄울 때만 바뀐다.
- **반납일**: 없다.
- **제약**: 작품 하나를 책 한 권으로 본다(화마다 따로 책을 만들지 않는다). 홈에서 책을 누르면 앱을 연다. 메뉴로 안 작품은 읽는 화면을 연 때부터 그 작품의 시간으로 센다(그 전까지 '책 모름').

### Kobo Books `com.kobobooks.android`

- **권한**: 공통.
- **할 것**: 책은 My Books(eBooks 탭, 정렬 `Recent Activity`)에서 눌러 열거나 책 상세의 `Read Preview`·`Save Preview` 같은 단추로 연다. 읽는 중 진행률은 가운데를 눌러 메뉴를 띄워야 들어온다.
- **표지**: My Books 칸·책 상세에서 잘라 온다(목록 위·아래 끝에 걸린 표지는 자르지 않는다). 홈의 스토어 줄은 읽지 않는다.
- **제목·저자**: 읽는 화면에는 제목이 어디에도 없고(메뉴·목차에도), My Books 칸은 Compose 라 눌러도 알림이 없다. 그래서 책 상세에서 단추로 연 책은 그 상세의 책, My Books 에서 연 책은 읽고 My Books 로 돌아왔을 때 맨 위 칸(최근 활동 순이면 방금 읽은 책이 맨 위로 온다)을 읽는 화면을 연 때부터의 책으로 적는다. 그 사이는 '책 모름'이고, 돌아와 처음 멈춘 서재가 그 화면(eBooks 탭·최근 활동 순·목록 맨 위)이 아니면 그 책을 알 수 없다.
- **진행률**: 메뉴 아래의 쪽(`13 of 41` → 31%). 화면 아래 `1 of 1 in chapter` 는 장 안의 쪽이라 쓰지 않는다. 서재에는 없다. My Books 로 연 책은 '책 모름'인 동안 메뉴로 읽은 진행률을 기억해 두었다가 책을 정할 때 함께 적는다.
- **반납일**: 없다.
- **제약**: 홈에서 책을 누르면 Kobo 를 연다(책 바로 열기는 조사하지 않았다). 앱에 한국어가 없어 한국어 기기에서도 영어다. 탭·정렬 이름은 Kobo 의 문자열을 기기 언어로 읽어 맞춘다(다른 언어는 시험하지 않았다).

### Futon `io.github.landwarderer.futon`·Kotatsu `org.koitharu.kotatsu`·Kotatsu Redo `io.github.kotatsuredo.kotatsu`

- **권한**: 공통.
- **할 것**: 화는 작품 화면의 `지금 읽기`·`계속`이나 화 목록으로 연다. 다른 길(최근에 본 만화 탭의 `계속` 단추)로 연 화는 가운데를 눌러 메뉴를 한 번 띄운다.
- **표지**: 작품 화면의 표지를 잘라 온다(넘겨서 위 막대 밑으로 들어가면 자르지 않는다). 서재·목록 격자 칸은 표지 위에 진행 고리·읽지 않은 화 수를 그려 자르지 않는다(Kotatsu Redo 는 표지 위 제목·그늘·`관심 없음` 단추·즐겨찾기 표시가 있어도).
- **제목**: 서재·목록 칸, 작품 화면, 읽는 화면 메뉴 위 막대.
- **저자**: 작품 화면 표의 저자(로컬 만화는 없다). 표 `card_details` 는 글자 없는 카드 바탕이고 글자는 그 옆 형제라(`layout_details_table` 의 `<merge>`, Kotatsu 원본도 같다) 카드 안에 없으면 카드의 형제에서 찾는다(같은 묶음 깊이 있는 관련 작품·댓글 칸에도 같은 이름이 있어 형제만. 2026-11-21 Kotatsu Redo 온라인 작품에서 저자·진행률이 비어 있던 것을 고침. 그 전 Futon·Kotatsu 시험은 저자 없는 내장 만화뿐이었다).
- **진행률**: 작품 화면 표의 진행률(`33%`, 앱이 읽은 화·쪽으로 셈). 읽는 화면에는 진행률이 없고, 메뉴 위 막대의 화 이름(`Unnamed chapter`·`1화`)을 읽는 화로 둔다(Mihon 과 같다). 화 이름을 알면 홈·목록·상세에는 % 대신 화 이름만 보인다.
- **반납일**: 없다.
- **제약**: 작품 하나를 책 한 권으로 본다. 홈에서 책을 누르면 앱을 연다. Kotatsu 는 두 소스의 레이아웃·읽는 화면 코드가 같아 같은 규칙을 쓴다(에뮬레이터에서도 확인). Kotatsu Redo 도 같다(아래). 시크릿 모드면 메뉴의 화 이름 자리에 `시크릿 모드` 가 보인다(그대로 들어간다).

### Librera `com.foobnix.pdf.reader`·Librera Pro `com.foobnix.pro.pdf.reader`

- **권한**: 공통 + 책 파일 읽기(있으면 다른 길로 연 책도 메뉴 없이 알고, 메뉴 없이 읽는 동안의 진행률도 들어오고, 홈에서 그 파일을 바로 연다).
- **할 것**: 책은 라이브러리에서 눌러 연다. 책 파일 읽기가 없으면 다른 길로 연 책과 PDF 는 읽다가 가운데를 눌러 메뉴를 띄워야 들어온다. Librera 의 최근 탭을 감추면 Librera 가 연 책을 적지 않아(`app-Recent.json`) 책 파일 읽기가 있어도 메뉴를 띄워야 한다.
- **표지**: 라이브러리 칸에서 잘라 온다(EPUB 등). 파일을 알면 EPUB 파일의 표지, 만화(CBZ, CBR 은 압축 해제용 도구를 받았을 때)는 묶음 안 첫 그림. PDF 는 파일을 알면 첫 쪽을 그린 그림(안드로이드 `PdfRenderer`. 암호 등으로 못 그리면 서재 칸으로 넘어간다). 그 밖의 PDF·DjVu 는 라이브러리 칸이 이 앱의 책과 맞을 때만 그 칸에서 잘라 온다: 칸 제목, 없으면 칸의 저자·제목을 이은 것이 책 제목(파일 이름)과 같을 때(책 안 제목이 없는 파일. `저자 - 제목` 꼴 이름도. 칸을 누른 것으로는 책을 정하지 않는다). 위 막대·아래 탭 줄에 걸린 칸은 자르지 않는다. DjVu 는 첫 쪽을 그리려면 DjVuLibre 가 필요해 하지 않는다.
- **제목·저자**: 라이브러리에서 누른 칸(`title1`·`title2`), 메뉴 제목, 책 파일 읽기가 있으면 Librera 기록으로 안 책 파일(EPUB 은 책 정보, 그 밖은 파일 이름). PDF·XPS·TIFF·DjVu 는 읽는 화면 제목이 파일 이름이라 파일 이름(확장자 뗌)으로 들어온다.
- **진행률**: 라이브러리 칸(`3%`), 메뉴의 쪽(`3` / `72`), 아래 상태 줄을 % 가 든 모양으로 바꿨으면 그 %(기본은 장 안의 쪽이라 쓰지 않는다), 읽는 동안 쪽마다 적히는 `app-Progress.json`(책 파일 읽기).
- **반납일**: 없다(내 파일).
- **제약**: 홈에서 책을 누르면 파일을 아는 책은 `OpenerActivity` 로 그 파일을 읽던 쪽에서 연다(모르면 앱). 스크롤 방식 읽는 화면(`VerticalViewActivity`)은 시험하지 않았다(**미확인**). Play 무료판은 모든 파일 액세스 권한이 없어 Librera 기록을 `Download/Librera` 에 두고(읽을 수 있다), 책은 Librera 전용 폴더(데모 책)나 폴더 허용(SAF)으로 읽어 기록의 경로가 읽을 수 없는 곳·`content:` 주소다: 그 책은 책 파일 읽기가 있어도 서재 칸·메뉴로만 들어오고(메뉴 없이 진행률·홈에서 파일 열기 없음) 표지는 서재 칸에서 자른다.

## 교보도서관 `kr.co.kyobobook.KEL`

- **읽는 화면**: EPUB `com.kyobo.ebook.kel.viewer.epub.B2BViewerEpubMainActivity`, PDF `...kel.viewer.pdf.B2BViewerPdfMainActivity`. 공통 모듈의 `ViewerEpubMainActivity`·`ViewerPdfMainActivity`·`ViewerComicMainActivity` 도 들어 있다.
- **오디오북**: `...kel.viewer.audio.B2BAudioPlayActivity`, `AudioPlaySubListActivity`(공통 `AudioPlayActivity`·`AudioListActivity`). → 듣는 시간을 읽은 시간과 따로 셀 수 있다(지금은 세지 않음).
- **다 읽음**: `ReadCompleteActivity` 가 들어 있지만 교보도서관에서는 아무도 띄우지 않는다(죽은 코드). 실제 완독 안내는 뷰어 안의 대화상자(`ReadCompletePopupManager`)라 사용 기록에 남지 않는다. → **사용 기록으로 완독은 알 수 없다.**
- 그 밖의 화면: 목차 `ContentsListActivity`, 댓글 `CommentsListActivity`, 동기화 로그 `ViewerSyncLogActivity`.
- 사용 기록에서 실제로 본 것: `ui.intro.IntroActivity` → `ui.main.MainActivity`(서재) → `B2BViewerEpubMainActivity`.
- **딥링크**
  - `kyobolibrarykel://` → `ApplinkActivity` → 다운로드만 처리한다.
  - `kyoboebook://` 도 등록돼 있어 교보eBook 과 겹친다. 교보 링크는 패키지를 꼭 지정한다.
  - 공통 코드의 `openBook`·`shortcut` 처리는 교보도서관에서는 동작하지 않는다(받아 쓰는 곳이 없음).
  - 그냥 실행하면 받은 책이 있을 때 서재가 먼저 나온다.
- **받은 책**: `/sdcard/Android/data/kr.co.kyobobook.KEL/files/KyoboEBookStore/contents/<번호>/<바코드>/<판>/` 에 책마다 폴더(조사 때 폴더 6개 중 1권만 내용이 있음, 나머지는 반납·미다운로드로 보임).
  - **암호화되지 않은 EPUB 이 풀려 있다.** `OEBPS/package.opf` 에 제목(`dc:title`)·저자(`dc:creator`)·표지 위치(`meta name="cover"` → `images/image-1.jpg`, 원본 JPEG 340KB).
  - `options.flk`(뷰어 글꼴·여백 설정, JSON)는 그 책을 열 때 고쳐진다 → 수정 시각 = **그 책을 마지막으로 연 시각**. 쪽 위치·진행률은 이 파일들에 없다.
  - **런처가 읽으려면**: 안드로이드 11 은 `Android/data` 를 일반 권한(‘모든 파일 접근’ 포함)으로 열어 주지 않는다. 시스템 파일 선택기(`ACTION_OPEN_DOCUMENT_TREE`, 처음 위치를 교보도서관 폴더로)로 사용자가 한 번 허락하면 될 가능성이 있다(안드로이드 13부터 막힘, 페블은 11·보안 패치 2021-06). **(미확인)**
- **알림**
  - 채널 `KEL_HIGH`·`KEL_LOW`(서버 푸시, 제목·내용은 서버가 정함 — 반납 안내를 보내는지는 도서관 서버에 달림), `TTS`(소리로 읽기), "오디오북 재생".
  - 다운로드 알림: 받는 동안 제목이 **책 제목**, 끝나면 마지막 책 제목과 `(전체 n / 성공 n / 실패 n)`. → 알림 접근 권한이 있으면 "새로 빌린 책"을 알 수 있다 **(미확인)**.
  - 반납 알림을 앱이 스스로 예약하는 코드는 없다. "반납 N일 남음"은 내 서재 화면에만 나온다.
- **오디오북**: 미디어 세션에 제목·저자·표지(`TITLE`·`AUTHOR`·`ALBUM_ART`)를 싣는다. 알림 접근 권한으로 재생 중일 때만 읽을 수 있다 **(미확인)**.
- **공개 진입점**: 파일 제공자·뷰어는 모두 비공개(`exported=false`), 위젯·정적 바로가기·책 관련 방송 없음. 핀 바로가기 코드는 공통 모듈에만 있고 교보도서관에서는 쓰이지 않는다.
- **화면 글자(접근성 서비스가 있다면)**: 내 서재 목록 항목에 `tvTitle`(제목)·`tvAuthor`·`tvRemainDate`("반납 N일 남음"/"만료")·`tvReadPercentageTxt`(읽은 %) 가 있다. 반납일·진행률을 얻는 유일한 길이지만 다른 앱 화면을 모두 읽는 권한이라 쓰지 않기로 했다.

## 밀리의서재 `kr.co.millie.eink`

- **코드는 분석 불가**: NHN AppGuard 로 암호화돼 있다(실제 코드는 `assets/classes*.jet`). 매니페스트와 리소스만 읽을 수 있다.
- **읽는 화면**: `epub.EPubViewActivity`, `pdf.PDFViewActivity`, `epub.StoryViewActivity`.
- 그 밖의 화면: 각주 `epub.FootNotePopupActivity`(뜨는 동안은 읽은 시간에서 빠진다), 글꼴 `MillieViewerFontSelectActivity`, 서재 `bookshelf.BookshelfActivity`·`BookShelfDetailActivity`·`BookShelfListActivity`, `MyLibraryBookListActivity`, 검색 `search.SearchActivity`.
- 외부에 공개된(intent-filter 없는) 화면: `BookshelfActivity`, `MyLibraryBookListActivity`, `EPubViewActivity`, `PDFViewActivity`, `SearchActivity`. 뷰어가 받는 값은 코드가 암호화돼 알 수 없다.
- 사용 기록에서 실제로 본 것: `SplashActivity` → `bookshelf.BookshelfActivity` → `epub.EPubViewActivity`.
- **딥링크**: 없다.
- **받은 책**: 외부 저장소(`Android/data/kr.co.millie.eink/files/millie/epub/`)에는 EPUB 뷰어 엔진 스크립트 `epub.eink.min.1.5.9.js`(400KB) 하나뿐이다 → 뷰어는 웹뷰로 EPUB 을 그린다. 책·표지·목록은 모두 앱 전용 저장소에 있어 어떤 방법으로도 읽을 수 없다.
- **공유 저장소**: 최근 7일 동안 `Android/` 밖에 남긴 파일이 없다(사진·다운로드·캐시 모두 없음).
- **알림**: 사실상 없다(푸시 서비스·포그라운드 서비스·부팅 수신 없음, 등록된 채널 없음). 대여 만료 문구(`book_expired_message`)는 앱 안에서만 보인다.
- **공개 데이터 제공자**: 라이브러리 것(Sentry, androidx startup, iconics)뿐.
- **서재 바로 열기**: `BookshelfActivity`·`MyLibraryBookListActivity` 는 외부 공개라 컴포넌트 이름으로 바로 열 수 있을 것이다 **(미확인)**. 뷰어는 필요한 값을 몰라 실패할 것.
- **화면 글자(접근성)**: 서재 칸 `tv_book_title`·`progress_book_reading`(진행률 막대), 뷰어 머리·꼬리에 제목·진행률을 띄우는 옵션이 있다. 쓰지 않기로 함.
- **읽는 화면 메뉴의 제목**(2026-10-16 페블에서 확인): 가운데를 누르면 위 막대 `epub_navibar`(뒤로 `epub_back_button`·책갈피 `epub_bookmark_button`) 가운데에 제목(`팩트풀니스`)이 **이름 없는** 글자로 뜬다(몇 초 뒤 닫힘). 이름으로 찾을 수 없어 위 막대 안의 글자 하나를 제목으로 읽는다(`Millie.readViewer`). 그래서 서재를 거치지 않고 다른 책으로 가도 메뉴를 한 번 띄우면 그 책으로 바뀐다. 화면 캡처는 막혀 있다(빈 그림).

## 그 밖의 앱 (사용자는 안 씀)

- **알라딘**
  - `aladinreader://?view=viewer&itemid=<알라딘 eBook ItemId>&isShortcut=true` 로 특정 책을 연다(없으면 내려받은 뒤 연다). 마지막과 같은 주소는 무시하므로 `&ts=…` 같은 값을 붙인다. 그 밖에 `view=purchase`(구매 목록), `setting` 등.
  - 읽는 화면 `epubreader.readonbook.bookrender.ReadONBookRenderActivity`(EPUB), `cpviewer.ViewerActivity`(PDF·만화 CPUB. 메뉴 `cpviewer.dialog.MenuDialogFragment` 의 제목 `viewer_header_title`, 쪽 `viewermenu_text_page_info`).
  - 표지를 `/sdcard/sleep/.bookcover/bookcover.png` 에 쓰고 `com.keph.crema.shine.book_cover_added` 를 방송하는 코드(`CremaUtil`)가 있다. 페블에는 그 폴더가 없다(다른 크레마 기종용으로 보임). 폴더를 만들어 두고 책을 열어 봐도 쓰지 않았다(2026-10-05).
  - 소리로 읽기(TTS) 음성 데이터, 책장 목록 `files/bookshelf.json`(런처 접근 불가).
- **리디**
  - `SplashActivity` 에 `book_id`(리디 책 번호, `ridibooks.com/books/<번호>`) 를 주면 그 책을 연다. `ridi://Library` 는 서재.
  - "최근 읽은 책" 위젯(`RecentBookWidgetProvider`)이 있어, 런처가 위젯을 품으면 마지막에 읽은 책을 알 수 있다(사용자 허락 필요).
  - 읽는 화면 `reader.epub.EPubReaderActivity`, `PDFReaderActivity`, `ComicBookReaderActivity`, `WebtoonReaderActivity`, `BomReaderActivity`.
- **교보eBook**
  - `kyoboebookeink://mylibrary`(서재).
  - 책 바로가기는 기기 안에서만 쓰는 번호(`books.oid`)라 런처가 알 수 없다.
  - 읽는 화면은 교보도서관과 같은 공통 모듈.
- **YES24(크레마 기본 서점)**
  - `com.keph.crema.lunar.ui.MainActivity` 에 `GoLibrary=GoPurchaseList`(구매 목록).
  - `ActProduct` 에 `ProductNo=<YES24 상품번호>` 로 스토어 상세 화면. Readblio 책 검색과 같은 번호라 "YES24에서 보기"에 쓸 수 있다.
  - 읽는 화면 `com.keph.crema.lunar.ui.viewer.{epub.CremaEPUBActivity, pdf.CremaPDFActivity, cpub.CremaCPUBActivity, txt.CremaTXTActivity}`.
  - 크레마 기기면(`Build.MODEL` 에 crema) 책을 열 때마다 그 책의 서점 표지(원본, 페블에서 260KB PNG)를 `Pictures/.bookcover/bookcover.png` 에 복사한다(`ViewerRunner.setCoverImage`). 대기 화면 설정과 상관없다(페블 `enable_standby_book=2` 에서도 씀, 2026-10-10). 직전과 같은 책이면 다시 쓰지 않고, 표지 주소가 없으면 지운다. '책 표지' 모드(`enable_standby_book=1`)면 그 파일로 대기 화면을 바꾸라고 크레마 설정에 보낸다(`com.haoqing.action.SET_WALLPAPER`). → 크레마 슬립 화면 표지는 원래 YES24 서점 앱이 채우는 것이다.
  - 방송 `com.keph.crema.shine.book_cover_added`/`_removed` 는 이노웨이브 화면보호기(`com.inno.screensaver`)에만 지정해 보낸다 → 다른 앱은 받을 수 없다.
  - 앱 화면 전체가 화면 캡처를 막는다: 모든 화면의 바탕 클래스(`com.keph.crema.module.ui.view.activity.b`)가 `onCreate` 에서 늘 `FLAG_SECURE`(`setFlags(8192, 8192)`), 푸는 코드 없음. 공개된 데이터 제공자·수신기·서비스도 없다.
  - → Readblio 가 MY YES 표지를 얻는 길은 위 표지 파일뿐이다. 숨김 폴더의 다른 앱 파일이라 targetSdk 30+ 앱은 '모든 파일 접근'(`MANAGE_EXTERNAL_STORAGE`) 이 있어야 읽을 수 있다(Cover Pebble 은 targetSdk 29 예전 저장소 방식). 권한이 넓어 보류(2026-10-10), 표지는 '인터넷에서 표지 찾기'.

## 핀 바로가기("홈 화면에 추가")로 얻는 것

알라딘·리디·교보eBook 은 책 화면에서 `ShortcutManager.requestPinShortcut` 을 부른다. 런처가 `LauncherApps.ACTION_CONFIRM_PIN_SHORTCUT` 을 받으면 다음을 얻는다.

| | 알라딘 | 리디 | 교보eBook |
|---|---|---|---|
| 앱 | O | O | O |
| 책 제목(바로가기 이름) | O | O | O |
| 표지(바로가기 아이콘) | 원본 그대로 | 아이콘 크기 정사각형, 아래 잘림 | 아이콘 크기 정사각형으로 찌그러짐 |
| 그 책 바로 열기(`LauncherApps.startShortcut`) | O | O | O |

이북 앱은 기본 런처가 핀 바로가기를 받을 수 있을 때만 버튼을 보여 준다. 크레마에서 실제로 버튼이 나오는지는 **(미확인)**.

## 크레마 시스템

- **슬립 화면 표지**: 크레마 런처(`com.wetao.cremalauncher`)가 `/sdcard/Pictures/.bookcover/` 를 감시하다가, 대기 화면이 '책 표지' 모드(`Settings.System enable_standby_book=1`)면 `bookcover.png` 를 대기 화면으로 쓴다. Cover Pebble 이 이 경로를 쓴다.
- **앱별 전자잉크 설정**
  - 시스템 UI 의 `content://com.android.systemui.eink/einksettingsupdate` 가 앱마다 DPI·명암·표백(bleach) 값을 준다.
  - 앱이 바뀔 때 `com.rockchip.eink.appcustom` 방송을 보내는데, `control_type=dpi` 면 액티비티를 다시 만들고 `bleach` 면 모든 `ImageView` 와 배경 있는 뷰 묶음을 다시 그린다(크레마가 고친 `Activity`·`View`). 표백 값은 `Settings.System app_bleach_filter`.
- **화면 갱신**
  - 커널 로그 `ebc-dev: frame start, mode = …` 가 실제 화면 갱신 한 번이다(깜빡임 세는 기준).
  - 15번마다 전체 갱신(`full_mode_num = 15`, 상단의 ⑮ = `persist.vendor.fullmode_cnt`).
- **부팅**
  - 일반 런처면 잠금이 풀릴 때까지 시스템 임시 홈(`FallbackHome`)이 먼저 뜬다.
  - 크레마 업데이트 앱(`com.reink.cremaupdate`)이 부팅 때 한 번 죽는다.
  - SD 카드가 꽂혀 있으면 몇 초 뒤 알림 때문에 화면이 한 번 더 갱신된다.
- **공유 저장소**: `/sdcard/.keph/` 에 크레마 샘플 책 3권뿐.

## 접근성 서비스 시험 결과 (2026-10-05, 실제 기기)

(처음 시험) 교보도서관·밀리의서재만 받도록 제한한(`packageNames`) 시험용 접근성 서비스를 켜고, 서재 → 책 열기 → 뒤로를 해 봤다. 시험 앱은 지웠다.

| | 밀리의서재 | 교보도서관 |
|---|---|---|
| 보안 솔루션 반응 | 막지 않음(AppGuard 경고·종료 없음) | – |
| 서재 화면 | `tv_book_title`·`bookshelf_cell_reading`: `달러구트 꿈 백화점 32%`, `팩트풀니스 54%` | `tvTitle`·`tvAuthor`·`tvRemainDate`·`tvReadPercentageTxt`: `렛뎀 이론 / 멜 로빈스 / 반납 4일 남음 / 47%` |
| 책 칸 누름(`TYPE_VIEW_CLICKED`) | 이벤트 글자 `[팩트풀니스, 54%]` | 이벤트 글자 `[렛뎀 이론, 멜 로빈스, 반납 4일 남음, 47%]` |
| 뷰어 화면 | 제목 `팩트풀니스` + 진행률 `tv_viewer_add_on_right=54%` (서재를 거치지 않아도 알 수 있음) | 제목 없음, `bookIndicator=- %`. 웹뷰에 **본문 글자**가 그대로 보인다 |

- 서재 화면은 뒤로 돌아올 때 `TYPE_WINDOW_STATE_CHANGED` 로 다시 읽힌다(갱신된 % 를 얻는 시점).
- 교보도서관 뷰어는 쪽을 넘길 때마다 `TYPE_WINDOW_CONTENT_CHANGED` 가 많이 온다. 본문을 읽지 않도록 뷰어 화면에서는 트리를 읽지 않는다.
- 밀리 읽는 화면은 책을 불러오는 처음 2초쯤 아래 오른쪽(`tv_viewer_add_on_right`)에 `0%`, 왼쪽(장 제목)은 비워 두고 보이다가 진짜 값으로 바꾼다. 불러오기 문구(`epub_loading_message` `도서를 불러오고 있습니다.`)는 그 뒤로도 20초쯤 남는다 → 문구가 보이는 동안의 `0%` 는 버린다(2026-10-06).
- 밀리 서재 제목은 부제가 빠진다(`달러구트 꿈 백화점` ↔ 등록된 `달러구트 꿈 백화점 : 잠들어야만 입장 가능합니다`). 제목 맞추기는 공백·기호를 무시하고 전부 같으면 같은 책으로 본다(1.5.3 까지는 앞부분만 같아도 같은 책). 부제(`:` 뒤)는 한쪽에만 있으면 무시하고, 둘 다 있는데 다르면 다른 책이다(`해리포터: 1권` ≠ `해리포터: 2권`, 1.7.8 까지는 부제를 늘 무시해 같은 책).
- YES24 표지 검색: `렛뎀 이론`(+저자)·`팩트풀니스` 는 첫 결과가 맞지만 `달러구트 꿈 백화점` 은 첫 결과가 다른 권(`… 0`). → 자동 추가 때는 검색하지 않기로 했다(표지는 사용자가 '인터넷에서 표지 찾기'로 고른다).

### 교보도서관 보기 방식 (2026-10-05)

- `정렬` 메뉴의 보기방식: 목록 보기(기본) / 표지 보기. 둘 다 `MainActivity`, 칸 요소 이름은 같다(`ivThumbnail`, `tvRemainDate`, `tvReadPercentageTxt`).
- **표지 보기 칸에는 제목(`tvTitle`)·저자가 없다.** 반납은 `4일` 처럼 짧게, 표지 그림에 설명 글(contentDescription)도 없다. 칸을 누르면 `[4일, 47%]` 클릭이 온다.
- → 표지 보기 서재에서는 어떤 책인지 알 수 없다. (표지 그림 특징값으로 목록의 책과 맞춰 보는 것은 해 봤고 되지만, 추측이라 넣지 않기로 했다.) 대신 읽는 화면의 메뉴 제목으로 안다(아래 교보eBook).

### 교보 읽는 화면 (교보도서관·교보eBook 공통, 2026-10-05)

- 본문은 웹 화면(`WebView`)이고, 위아래 막대는 이름 있는 일반 요소다. 웹 화면 안을 훑지 않고 이름으로만 찾을 수 있다.
- 늘 보이는 것: `bookIndicator` = `2% (4/226p)`(처음엔 `- % ( - /0p)`), `bookMarkDefault`.
- 가운데를 눌러 메뉴를 띄우면: `viewer_top_booktitle` = 책 제목(`어린 왕자(한글판 영문판)`), `viewer_bottom_pagecount` = `2% (4/226p)`, 목차·메모·설정 단추들.
- 창 바뀜 알림의 글자는 앱 이름(`교보eBook EInk`)뿐, 웹 화면 자체에도 제목이 없다. → 제목은 메뉴를 띄웠을 때만 알 수 있다.
- 교보eBook 서재 정렬 기본값은 `최근활동순`(필터). `내 책장` 탭은 사용자가 만든 책장 목록, 책장 안은 같은 격자·목록.
- 화면 이름: 교보eBook `com.kyobo.ebook.common.b2c.viewer.{epub.ViewerEpubMainActivity, pdf.ViewerPdfMainActivity, comic.ViewerComicMainActivity}`, 교보도서관 `com.kyobo.ebook.kel.viewer.{epub.B2BViewerEpubMainActivity, pdf.B2BViewerPdfMainActivity}`.

### 밀리 탭별 (2026-10-05)

- 다운로드·전체도서 탭은 `bookshelf.BookshelfActivity`, 책장 > 읽고있는 책 등은 `bookshelf.BookShelfDetailActivity`, 책장의 시리즈 칸(여러 권을 묶은 칸, 칸 제목은 시리즈 이름)을 누르면 권들이 보이는 `bookshelf.BookShelfSeriesActivity`(같은 격자 `bookshelf_list`, 2.14.3.0). 칸의 요소 이름은 모두 같다(`tv_book_title`, `iv_thumbnail`, `bookshelf_cell_reading`). 보기 방식(목록/격자) 설정은 없다.
- 시리즈 권 목록까지 모두 책 칸을 누르면 `TYPE_VIEW_CLICKED` 가 온다(시리즈 칸도 시리즈 이름으로 오지만 권 목록에서 누른 권이 그 뒤라 편 책이 된다, 2026-12-03 페블). 탭(`다운로드`·`책장`…)이나 책장 이름 줄을 눌러도 오므로, 책 칸이 아닌 곳은 넣으면 안 된다.
- 받지 않은 책 칸(전체도서 탭 등)은 누르면 받기만 하고 읽는 화면은 열리지 않는다(2026-10-17 사용자 제보: 받기만 했는데 자동 추가됨) → 누른 칸은 읽는 화면이 열릴 때 편 것으로 본다(`openOnViewer`).
- 받지 않은 책 칸은 표지 가운데에 받기 단추 `download_start` 를, 받는 중에는 진행 원 `dowload_progressBar`(앱의 철자)·취소 `download_cancel` 을 겹쳐 그린다. 서비스가 끝난 책은 흰 막 `container_not_service`(투명도 0.7), 공개 예정은 `container_coming_soon`. 이런 칸은 표지를 자르지 않는다(칸 레이아웃 `view_bookshelf_cell`, 2026-10-21 페블).
- 검색 탭은 같은 `BookshelfActivity` 안의 **웹 화면**. 책 상세에 제목·저자(`… 지음 / … 옮김`)·표지 그림·`내서재에 담기`·`바로 읽기` 가 글자로 보인다(요소 이름 없음). `바로 읽기` 를 누르면 글자 없는 `Button` 클릭이 오고 곧바로 `EPubViewActivity`. → 단추 줄 왼쪽에 맞춘 위의 글자가 제목·저자, 그 왼쪽 그림이 표지.
- 앱을 다시 열 때 책장 화면이 잠깐 **모든 칸을 같은 책·0%** 로 그렸다가 고친다(다운로드 탭에서 32% 책이 0% 로 보인 적이 있음). → 화면이 멈춘 뒤에 읽는다.

### 그 밖의 앱 (2026-10-05, 와이파이 꺼진 상태)

| 앱 | 서재 화면 | 읽을 수 있는 것 | 책 칸 누름 알림 | 결과 |
|---|---|---|---|---|
| 알라딘 | `kr.co.aladin.ebook.MainActivity` | 격자 보기: 제목 `txt_title`, 표지 `img_cover`. 목록 보기: 제목 `text_title`, 저자 `text_author`(`한강 지음`), 진행률 `txt_read_percent`, 대여 `text_rent_date`. 아래 '최근 읽은 책' `reading_book_tv_book_title` | 격자 보기는 안 옴, 목록 보기는 옴(`[제목, 저자, 45%]`) | **지원**. 읽는 화면(`ReadONBookRenderActivity`, 본문 웹 화면) 메뉴의 `viewer_header_title` 로도 안다. 아래 쪽 표시 `bookrender_txt_page_onepage`(`6 / 368　 저자소개`, 처음엔 높이 0 이라 늦게 그려진다)로 진행률. 메뉴에도 `viewermenu_text_pageinfo`(`6 / 368`) |
| 부커스 `com.bookers.ebook` | `ui.purchase.PurchaseActivity`(내서재) | 제목 `tv_title`, 표지 `iv_cover`, 진행률 `tv_percent`, 대여 기한 `tv_end_date`(`14일 남음`, 다운로드 탭). 리스트 보기에 저자 `tv_author`·출판 `tv_publisher` | 옴(글자에 제목) | **지원**. 읽는 화면 `ui.viewer.epub.EpubActivity`(본문 웹 화면)는 메뉴에 제목 `tv_title`·쪽 `tv_current_page`/`tv_total_page`(1/368 을 서재는 1% 로 보여 올림). 뷰어 설정의 하단 정보를 켜면 아래 줄 `ll_page_area`(이름 없는 글자 세 조각 `8`,` / `,`371`, 메뉴가 뜨면 빈다). 읽는 화면은 화면 캡처가 막혀 있다. 홈 탭은 오프라인이라 못 봄 |
| 교보eBook | `common.b2c.ui.mainV3.activity.MainV3Activity` | 화면 요소 이름이 없다(Compose). 격자 보기는 제목도 없고, 목록 보기에서만 제목·저자 글자 | 안 옴 | **지원**: 서재는 안 읽고, 읽는 화면 메뉴의 제목·진행률로 안다 |
| 리디 (26.8.1~26.10.1) | `main.activity.MainActivity`(React Native) | 칸 글자(제목, `소장`)·설명(`제목, 제목, 소장`, 목록 보기는 `제목, 26.7MB, 소장, 48%`)·표지 그림(`ImageView`, 격자 327px·목록 86px 폭)은 보이지만 요소 이름이 없다(있는 것도 `libraryGnbMenus` 처럼 `패키지:id/` 없이). 칸을 누르면 작품 화면(같은 책 묶음)을 거쳐 연다. 작품 화면이 떠 있어도 아래 서재 화면이 트리에 남아 있고 둘 다 '보임'이라, 나중에 그려지는 형제(drawingOrder)로 가린다. 홈·검색 탭으로 가면 서재는 트리에서 빠진다 | 안 옴 | **지원**: 서재에서는 표지만 잘라 두고(서재가 멈췄을 때만. 받지 않은 책의 `이어보기`·책 메뉴(`⋮`)는 서재 위에 어두운 막을 깔고 그 막이 화면 트리에 늦게 들어와, 누른 순간에 자르면 어두운 표지가 된다. 작품 화면 격자 보기는 받지 않은 권의 표지를 어둡게 덮고 오른쪽 위에 받기 단추(이름 `download`, `패키지:id/` 없이)를 얹어, 그 단추가 있는 칸은 자르지 않는다. 2026-10-21 페블), 읽는 화면 `reader.epub.EPubReaderActivity`·`pagebased.comic.ComicBookReaderActivity` 메뉴의 제목(26.10.1 은 머리 아래 줄 `reader_title_bar`, 머리의 `title` 은 비어 있다. 26.9.1 까지는 `title`)·쪽 `reader_toolbar_page_text`(`14 / 626`). 뷰어 설정 '하단 좌/우 정보 표시'(챕터 제목·페이지 번호·독서 진행률·시계)를 켜면 `reader_left_info`·`reader_right_info`(`15 / 640`, `2%`, 처음엔 `독서 진행률 계산 중입니다...`, 전체 쪽은 계산이 끝날 때까지 바뀐다) |
| 리디 (26.11.2) | `main.activity.MainActivity`(React Native) | 서재가 `모든 책장`(탭 최근 본·구매 목록·다운로드·내 책장·관심 작품, 설명 `구매 목록, 구매 목록`)으로 바뀌고 `libraryGnbMenus` 가 없어졌다(`패키지:id/` 없는 이름이 하나도 없다) → 1.7.11 까지는 서재 칸을 0개로 읽어 표지를 못 잘랐다(2026-11-13 사용자 문의, 갤럭시 A23 에서 확인). 머리 글자 `모든 책장` 으로 서재를 알아본다(홈·검색 탭에는 없다). 칸은 그대로 설명이 제목으로 시작하고 `ImageView` 표지(격자 315px·최근 본 목록 169px 폭)가 있다: 구매 목록 격자 `반딧불이의 혼례, 대여 만료`, 여러 권 묶음은 표지 위 `총 5권` 이 설명 앞에 붙는다(`총 5권, 본격 한중일 세계사, 이용 권한 없음`), 최근 본 목록 `시민의 교양, 2주 전 열람, 소장` 과 옆 칸 `이어보기, 0%`. 서재 아래 '읽고 있는 작품' 줄(`경제학이 필요한 시간, 경제학이 필요한 시간`, 표지 폰 98px = 35dp)도 같은 모양의 칸이라, 표지 최소 폭을 dp(42dp)로 재어 뺀다. 작품 화면은 서재 위에 뜨고(아래 서재가 트리에 남는다) 권 칸이 제목과 권 번호를 따로 둔다(글자 `본격 한중일 세계사 `·`1`, 설명 `본격 한중일 세계사 , 1, 본격 한중일 세계사 1, 이용 권한 없음`), 받지 않은 권은 표지 오른쪽 위에 이름 없는 받기 단추(설명 `다운로드`)만 얹고 표지를 어둡게 하지 않는다. 권 칸 책의 읽는 화면 제목은 확인하지 못했다(가진 권이 없음) | 안 옴 | **지원**: 읽는 화면 `reader_title_bar` 제목·`reader_toolbar_page_text` 쪽은 26.10.1 과 같다(`정의란 무엇인가`, 27%) |
| my YES(YES24 서점) 1.5.99 | `com.keph.crema.lunar.ui.MainActivity` | USB 디버깅이 켜져 있으면 "보안정책에 따라 USB 개발자모드 진입 시에는 어플리케이션 사용이 중지됩니다." 알림을 띄우고 닫힌다(코드에 `adb_enabled`) | 옴(구매목록 칸은 `[제목, 구매일, …, 저자, …, 열기]`, `열기` 단추는 누른 요소가 비어 오기도 함). 누른 요소의 창 번호가 뒤 창(첫 화면)의 번호로 온다 | **지원**(디버깅을 끈 채 화면 구조를 기기 안에 기록해 만듦): 첫 화면 기본책장 `textView_title`·`grid_book_cover`·`textView_author`(`<김호연> 저`), 구매목록 창 `tv_buylist_title`·`aiv_buylist_thumbnail`(96×124)·`tv_buylist_author`. 읽는 화면 `ui.viewer.epub.CremaEPUBActivity`: 아래 `bottom_page_no`(`28%`, 처음엔 `페이지 계산중 - 40%`), 메뉴에 `tv_book_title`·`tv_book_author`·`text_space_page`. **앱 화면 전체가 화면 캡처를 막아(검게 찍힘) 표지는 못 가져온다** |
| YES24 전자도서관 1.0.27 | `com.yes24.library.shelf.LibShelfActivity`(내 서재) | 격자·목록 보기 같은 이름: 제목 `tv_title`, 표지 `iv_cover`, 저자 `tv_author`(`<정지원,염선형 저>`, 목록은 `/ 미래의창` 이 붙음), 도서관 `tv_lib_name`, 반납 `tv_d_day`(`D-15`), 목록 보기에 `tv_end_date`(`(2026.10.20 까지)`), 진행 막대 `pb_read_percent`(글자 없음, 읽는 화면이 8% 인데 0 이라 안 씀). 개발자 모드에서도 쓸 수 있다 | 옴(`[고양시도서관센터, 제목, <저자>]`, 누른 요소는 없음) | **지원**. 읽는 화면 `com.yes24.ebook.fourth.ui.viewer.epub.EpubActivity`(본문 웹 화면, 화면 캡처 막힘): 아래 `tv_percent`(`8%`), 뷰어 설정의 하단 정보를 켜면 그 대신 아래 줄에 제목(이름 없음)·`ll_page_area`(`14`,`/`,`283`)·`tv_toc_title`(장 제목). 메뉴에 `tv_title`. 도서관 화면 책 상세(`lib.detail.LibDetailActivity`)의 `도서 읽기`로도 연다 |

- YES24 전자도서관 휴대폰·태블릿판 `com.yes24.library`(Play 스토어 `예스24 전자도서관 (리뉴얼)`, 1.0.61 APK): **지원**(1.5.6). Ocean 5 Pro 사용자가 진행률이 안 보인다고 했다(2026-10-18, 기기 정보의 최근 화면이 `com.yes24.library / LibShelfActivity`·`EpubActivity`) → e-ink 판(`com.yes24.library.eink`)만 받고 있어 이 앱은 자동 추가·진행률이 없었다(홈의 책은 `책 추가`로 넣은 것). APK 의 화면(`com.yes24.library.shelf.LibShelfActivity`, 뷰어 `com.yes24.ebook.fourth.ui.viewer.{epub.EpubActivity, pdf.PDFActivity, comic.ComicActivity}`)·요소 이름(`tv_title`·`iv_cover`·`tv_author`·`tv_d_day`·`tv_percent`·`ll_page_area`·`ll_menu_page_area`)이 e-ink 판과 같아 같은 읽기를 쓴다(`Yes24LibrarySpec`). 사용자 사진: 하단 정보를 켜면 아래 줄 `제목 · 25% · 장 제목`, 메뉴에 제목·`20 / 80`. 에뮬(CremaPebble_A11_Play, 고양시도서관센터 계정)에서 확인: 서재 칸에서 저자(`정지원,염선형`)·반납일(`D-2` → 10/20), 표지 잘라 오기, 읽는 화면 메뉴 `ll_menu_page_area`(`1 / 283`), 하단 정보(기본 `모두 표시 안함`, 고르면 아래 줄 이름 없는 제목·`ll_page_area` 안 `2%`·`tv_toc_title`)를 읽어 홈에 `6% 읽음`·`반납 2일 남음`.
  - 리뉴얼 판 서재 칸에는 `상세`·`반납`·`연장` 단추와 내려받기·지우기 단추가 칸 안에 있고, 어느 것을 눌러도 그 칸의 클릭(제목)이 온다 → 칸을 눌러도 읽는 화면이 열릴 때 편 것으로 본다(`openOnViewer`). 내려받기만 누르면 추가되지 않는 것을 확인했다.
  - 받지 않은 책은 칸에 내려받기 단추, 받은 뒤 표지를 누르면 처음 한 번 사용법 화면(`LibTutorialActivity`)이 뜨고 읽는 화면으로 넘어간다. 읽는 화면은 화면 캡처가 막혀 있다(`screencap` 이 빈 파일).
  - 처음 연 책에서 한 번 진행률이 51 로 들어갔다가 메뉴를 띄우자 1(`1 / 283`)로 바로잡혔다. 다시 해 보면 나오지 않았다(원인 모름).

- 알라딘 `txt_title` 은 `분야`·`필터` 단추에도 쓰인다 → 표지 그림이 들어 있는 묶음만 책 칸으로 본다.
- 알라딘 서재 아래 '최근 읽은 책' 줄은 읽는 화면에서 돌아온 직후에는 앞서 읽은 책을 보이다가 조금 뒤 바뀐다(격자 칸 순서는 바로 바뀐다, 2026-10-10 페블) → 읽는 화면 메뉴로 이미 안 책이면 그 줄을 보지 않는다.
- 부커스(1.x) 격자 보기 칸에는 저자가 없고, 누르면 `[제목, 9일 남음, 1%]` 가 온다(2026-10-10) → 두 번째 글자가 반납 문구면 저자가 아니라 반납일.
- 이벤트로 받은 요소(누른 요소)는 부모로 올라갈 수 없다 → 누른 곳의 가운데가 들어 있는 칸을 서재 화면에서 찾는다.
- 부커스 내서재는 탭마다 같은 책 칸이 화면 밖에도 있다(화면 밖 칸은 표지 크기가 0 이라 자르지 않는다).
- 리디 원스토어판 `com.ridi.books.onestore`(원스토어 표시 이름 `리디 완전판`, 2026-10 기준 버전 코드 `2026100663`(AAB 배포). 원스토어 앱 페이지의 `packageNm`): **지원(코드만, 미확인)**. Ocean 5 Pro 사용자가 원스토어판으로는 자동 추가·기록이 안 되고 Aura 스토어판(Play 와 같은 `com.initialcoms.ridi`)으로 바꿔 됐다고 했다(2026-10-14 댓글) → 패키지만 달라 받지 못한 것. 화면·요소 이름은 Play 판과 같은 코드라 보고 같은 읽기를 쓴다(`RidiSpec`). 요소 이름 앞은 `com.ridi.books.onestore:id/` 가 될 것 **(추정)**.

### 문리더(Moon+ Reader) `com.flyersoft.moonreader` (2026-10-10, 갤럭시 A23 안드로이드 14, 10.7 무료판, **지원**)

내 파일(EPUB·PDF·TXT 등)을 여는 일반 리더라 DRM 이 없다. 시험용 EPUB(제목·저자·표지 넣어 만든 것)으로 확인했다.

- **화면**: 서재 `com.flyersoft.moonreader.ActivityMain`(홈 탭·최근 목록·책장이 모두 이 화면 안), 읽는 화면 `com.flyersoft.moonreader.ActivityTxt`. 목차·설정은 대화상자(`PrefChapters` 등)라 사용 기록에 따로 남지 않는다. 무료판은 읽는 화면에서 나올 때 전면 광고 `com.google.android.gms.ads.AdActivity`(같은 패키지)가 뜬다. 읽은 시간에서는 빠진다.
  - 목차(`PrefChapters`) 등 대화상자도 이름이 `com.flyersoft.moonreader.` 로 시작해 화면 바뀜 알림이 온다. 닫힐 때는 알림이 다시 오지 않으므로 액티비티만 화면으로 본다.
- **읽는 화면**: 본문은 직접 그리는 뷰(`txtTextView01`)라 글자가 접근성에 드러나지 않는다. 아래 상태 줄에 `statusMiddle`(장 이름 `2장 시험 (5/8)`, 괄호 안은 장 안의 쪽)·`statusRight`(진행률)가 이름으로 늘 보인다.
  - `statusRight` 는 기본 `30.9%`(소수). 설정에 따라 `12/300`(전체 쪽), PDF 는 `쪽/전체`, 앞에 `…`·`◐ ` 가 붙기도 한다.
  - `30.9%` 는 30 으로 읽는다(서재 칸도 `30%`).
  - 메뉴 없이 책 이름이 보이는 때(2026-12-24 에뮬 `Ocean5Pro_A14` 유료판 10.7, Readblio 는 아직 쓰지 않는다): 장 이름을 상태 줄과 위아래로 따로 두면(옵션 값 `chapterOnBottom`=true, 처음은 false) 위쪽 칸 `aloneChapterTv` 에 장 첫 쪽(`statusMiddle` = `1/4`)에서는 책 제목, 그 밖의 쪽에서는 장 이름이 나온다. 장 중간에서 다시 열면 장 이름이다. 장이 거의 없는 TXT 는 처음 설정에서도 `statusMiddle` 에 파일 이름이 나온다(`plain book.txt (1/1)`). 처음 설정의 EPUB 은 `1장 (1/4)` 뿐이라 책을 알 수 없다. 스크롤로 읽을 때는 시험하지 않았다.
  - 가운데를 눌러 메뉴를 띄우면 `txtTitle` = `페블 시험 책 : 문리더 편 - 홍길동`(제목 ` - ` 저자), `txtTextViewPercent` = `0%`(정수). 메뉴 위쪽은 메뉴를 띄울 때만 트리에 생긴다.
- **서재**
  - 최근 목록·목록 보기 칸: 제목 `myBookName`, 저자 `myBookAuthor`, 진행률 `progresTv`(`30%`), 표지 `myBookImage`, 읽은 시간 `description`(`0.01시간, 500단어/분`).
  - 칸을 누르면 `TYPE_VIEW_CLICKED` 가 온다. 글자는 `[제목, 저자, 30%, 0.01시간, 500단어/분]`.
  - 홈 탭의 '최근 목록' 줄은 표지 그림(`myBookImage`)만 있다. 누르면 빈 클릭(`Text: []`)이 오므로, 이 경우는 읽는 화면 메뉴의 제목으로 안다.
  - 책장 보기(서랍 › `My Shelf`, 나무 선반 `shelfBookList`, 유료판 처음 보기)도 칸에 표지 `myBookImage`·⋮ `overflow1` 뿐이다(제목·진행률 없음). 표지 그림 자리에 나무 바탕이 둘레로 들고 ⋮ 점 셋이 표지 왼쪽 아래에 겹친다. 홈 탭 최근 줄 칸은 표지만 꽉 차지만 ⋮ 점이 겹친다. 그래서 이 두 곳의 표지는 자르지 않는다. 1.5.11~1.7.2 는 책 파일 읽기를 허용했으면 메뉴 제목으로 저장소의 EPUB(책 정보 제목이 같은 것, 얕은 폴더부터)을 찾아 파일 속 표지를 썼는데(2026-10-22 에뮬 `Palma_A11` 유료판 10.7 확인), 다음 판에서 뺐다(위 `홈에서 열기`).
  - 한 번 연 '최근 목록' 전체 화면(`recentLv`)은 책장 보기로 바꿔도 트리에 남아(보이지 않음) 책장 보기에서 누른 자리가 그 화면의 다른 책 칸으로 잡혔다(1.5.10 까지. 메뉴를 띄우면 바로잡혔다). 보이지 않는 칸은 읽지 않는다.
- **특정 책 바로 열기**: 된다. `ACTION_VIEW` + 파일(`file://`·`content://`, EPUB 등 MIME)을 `ActivityMain` 으로 보내면 곧바로 `ActivityTxt` 로 연다. 그 파일의 읽던 쪽으로 열린다(2026-11-01 에뮬 `CremaPebble_A11_Play_Readest` 10.7: 읽는 화면을 닫고 서재에 있을 때 보내도 9.7% 쪽). 다만 런처가 그 책의 파일 위치를 알아야 한다. 접근성으로는 제목만 보이고, 서재의 파일 위치는 앱 전용 DB 에 있다. 그래서 쓰지 않는다(위 `홈에서 열기`).
  - 공개 방송 `com.flyersoft.moonreader.open_broadcast`(extra `bookFile`=경로)로도 열 수 있다. 문리더가 이미 떠 있을 때만 된다.
  - **연 파일 경로를 밖에서 알 길**(2026-11-01, 10.8 APK 를 jadx 로 봄): 자동으로는 없다. 연 파일(`A.lastFile`)·서재 DB 는 앱 전용 저장소에 있고 `BookViewProvider` 는 공개되지 않는다(매니페스트에 `exported` 없음). 공유 저장소에 쓰는 것은 표지 캐시 `Books/.MoonReader/<파일 이름>_1.png`·EPUB 그림 캐시 `.MoonReader/cache<파일 이름>/`(파일 이름만, 폴더 없음)뿐이고, 읽던 쪽 `.Moon+/Cache/<파일 이름>.po`·`recent.list` 는 사용자가 켠 클라우드 동기화(Dropbox·WebDAV·Google Drive·FTP) 쪽에만 쓴다. 위젯은 없다. 그래서 Readblio 는 문리더 책의 파일을 쓰지 않는다(`홈에서 열기`).
  - 예외로 책 메뉴의 `바탕화면에 바로가기`(`A.addDesktopShortcut`)는 런처에 핀 바로가기를 요청하는데, 그 인텐트에 경로가 그대로 있다(`ActivityMain` + `ACTION_VIEW` `content://<경로>`, extra `bookFile`=경로·`fromWidget`, 이름은 책 제목). 기본 홈인 Readblio 가 `ACTION_CONFIRM_PIN_SHORTCUT` 을 받으면 사본이 여럿이어도 정확한 파일을 알 수 있다(책마다 사용자가 해야 한다. 구현 안 함).
  - 메뉴 제목 `txtTitle`: 책 종류가 TXT·HTML 등(`getBookType` 0·1)이면 파일 이름(`T.getFilename(lastFile)`), 그 밖(EPUB 등)은 서재 DB 의 책 이름(`A.getBookName`, 없으면 책 정보·파일 이름).
- **저장소**: 표지 캐시가 `/sdcard/Books/.MoonReader/<파일 이름>_1.png` 에 남는다. DB·진행률은 앱 전용 저장소에 있다. `BookViewProvider` 는 공개되지 않는다.
- 책장의 묶음 칸은 진행률 줄(`progressLay`)을 감춘다 → 진행률이 없는 칸은 책으로 보지 않는다.
- **유료판** `com.flyersoft.moonreaderp`(Moon+ Reader Pro, Play ₩19,000·Play Pass, 10.7): **지원**(2026-10-16 에뮬 MeebookE6_A11 에서 확인). 같은 코드로 만든 앱이라 무료판 읽기를 그대로 쓰되(`MoonReaderApp`), 화면 클래스는 그 패키지 아래 `com.flyersoft.moonreaderp.ActivityMain`·`com.flyersoft.moonreaderp.ActivityTxt` 다(1.5.3 은 무료판 이름으로 맞춰 봐 서재·읽는 화면을 알아보지 못해 자동 추가·읽은 시간이 동작하지 않았다). 그래서 화면 이름을 패키지 이름으로 만든다. 유료판은 광고 화면이 없다.
- **갤럭시 스토어판 유료판** `com.flyersoft.moonreaderpsum`(6.9): **지원(실기기 미확인)**. 갤럭시 스토어에 무료로 올라왔던 판으로 지금은 내려가 있다(2023-08 삼성 커뮤니티에 도용 앱 같다는 신고가 있고 재검증 결과는 찾지 못했다). 2026-12-24 iReader Ocean 5 Pro 사용자의 기기 정보 사진에서 패키지와 읽는 화면 `ActivityTxt` 를 확인했다. APK 는 구하지 못했다: 요소 이름은 무료판 6.9(APKPure, 서명이 10.5 와 같다)를 풀어 `myBookName`·`myBookAuthor`·`myBookImage`·`progresTv`·`txtTitle`(`제목 - 저자`, TXT 는 파일 이름)·`statusRight`·`txtTextViewPercent` 가 지금 판과 같은 것을 보았고(격자 보기의 `myAuthor` 만 없다), 화면 클래스의 이름공간은 몰라 자기 패키지·무료판·유료판 이름을 모두 받는다.

### 밀리의서재 휴대폰 판 `kr.co.millie.millieshelf` (2026-10-10, 갤럭시 A23 안드로이드 14, 5.47.0.0, **지원**)

크레마의 `kr.co.millie.eink` 와 다른 앱이다(코드도 화면 이름도 다르다).

- **화면**: 첫 화면 `kotlin.ui.MainTabActivity`(아래 탭: 투데이·웹툰웹소·검색·피드·내서재). 읽는 화면 `kotlin.ui.viewer.millieviewer.MillieViewerActivity`, 그 밖에 `StoryViewerActivity`·`webtoon.ui.WebtoonViewerActivity`·`pdf.ui.PdfViewerActivity`·`viewer.pdf.ui.PDFWebViewActivity`, 챗북 `legacy.ui.chatbook.ChatBookActivity`, 오디오 `StoryAudioViewerActivity`·`MillieViewerMp3Activity`. '최근 책' 위젯(`AppWidgetConfigureActivity`)이 있다.
- **내서재 탭**: 통째로 웹 화면(`mWebview`). 접근성 트리는 처음 한 번 요청받은 뒤에야 채워진다.
  - 도서 줄의 책마다 단추 둘: 표지 `팩트풀니스/한스 로슬링, 올라 로슬링, 안나 로슬링 뢴룬드 지음 / 이창신 옮김 썸네일`, 제목 `팩트풀니스 한스 로슬링, …`. 오디오북은 앞에 `오디오북 리더 오디오북 리더 완독 완독` 같은 표시가 붙는다. 진행률은 없다.
  - 책장 줄은 `도서 섬네일 빌려쓰는 책장_영성 9 권`(설명).
  - 책을 누르면 `TYPE_VIEW_CLICKED`(`Button`) 의 글자는 비어 있다. 누른 요소의 글자로 안다.
  - 표지를 누르면 (받지 않은 책도) 곧바로 읽는 화면이 열린다. 제목 단추를 누르거나 그 오른쪽 `⋮`(별도 요소가 아니라 제목 단추로 온다)를 누르면 책 메뉴(책 정보·독서 기록·글쓰기·독서 상태·`다운로드`/`다운로드 완료`·책장에 담기…)가 아래에서 뜬다. `다운로드` 는 다운로드 화면(`다운로드 시작`)으로 받기만 한다(2026-10-17, 5.47.0.1) → 표지 단추만 책 칸으로 보고, 읽는 화면이 열릴 때 편 것으로 본다.
  - 아래에 '이어 읽기' 막대(`compose_player_container`, 표지·제목)가 떠서 도서 줄 아래를 가린다.
- **읽는 화면**: 화면 캡처가 막혀 있다. 열 때 '○○일 ○○시에 읽던 페이지가 있습니다' 안내 창(`common.dialog.DialogCommon`, 제목 `tv_title`=`안내`, `btn_two_cancel`·`btn_two_confirm`)이 뜨기도 한다(다른 기기에서 읽던 자리. 취소하면 앞쪽 자리가 저장될 수 있다).
  - 가운데를 눌러 메뉴: 위 막대 `viewer_top_bar` 에 제목 `tv_title`·`tv_content`, 아래에 쪽 `tv_current_page`/`tv_total_page`(`2`/`1518`), 종이책 쪽 `tv_paper_page`, 진행률 `tv_per`(`0%`). 몇 초 뒤 저절로 닫힌다.
  - 아래 줄 `tv_viewer_add_on_left`/`tv_viewer_add_on_right_parent`(e-ink 판과 같은 이름)는 기본으로 비어 있다.
- **시험 때 주의**: 실제로 읽는 책을 휴대폰에서 열면 그 자리가 서버에 저장돼 다른 기기(페블)의 위치가 바뀔 수 있다.

### YES24 eBook `com.yes24.ebook.fourth` (2026-10-10, 갤럭시 A23 안드로이드 14, 3.4.43, **지원**)

휴대폰·태블릿용 YES24 eBook. 크레마에 깔린 my YES(`com.yes24.ebook.einkstore`)와 다른 앱이고, YES24 도서관·부커스와 같은 회사 코드다(읽는 화면 `ui.viewer.epub.EpubActivity` 는 YES24 도서관이 쓰는 그 뷰어). USB 디버깅이 켜져 있어도 쓸 수 있다.

- **화면**: 내서재 `ui.purchase.PurchaseActivity`(읽고 있는 책·책장·구매한 책 탭), 읽는 화면 `ui.viewer.epub.EpubActivity`·`ui.viewer.pdf.PDFActivity`·`ui.viewer.comic.ComicActivity`(듣기 `ui.viewer.audio.AudioActivity`). 처음 책을 열면 사용법 화면 `ui.tutorial.TutorialActivity` 이 먼저 뜬다.
- **서재 칸**: 제목 `tv_title`(띄어쓰기가 줄바꿈 없는 공백 U+00A0), 저자 `tv_author`, 표지 `iv_cover`, 진행률 `tv_read_percent`·`pb_read_percent`(받은 책). 받지 않은 책은 `btn_download`(`다운로드`, 묶음은 `총 13권`).
  - 칸을 누르면 `TYPE_VIEW_CLICKED` 글자 `[제목, 저자, 0%]`.
  - 칸의 진행률은 읽는 화면보다 늦게 바뀐다(읽는 화면 1% 인데 서재·누른 글자 모두 0%) → 쓰지 않는다.
- **읽는 화면**: 본문은 웹 화면(글자가 접근성에 드러난다 → 훑지 않는다). 화면 캡처가 막혀 있다.
  - 뷰어 화면설정 › `하단 정보 표시` 기본이 `모두 표시 안함`. 고르면 아래 줄 `bottomInfoView` 안에 이름 없는 제목, `ll_page_area`(안의 이름 없는 글자 `1%`, 페이지를 고르면 쪽), 장 제목 `tv_toc_title`. 선택지: 모두 표시 안함 / 페이지만 / 독서진행률만 / 시간만 / 책 제목·페이지·목차 / 책 제목·페이지·시간 / 책 제목·독서진행률·목차 / 책 제목·독서진행률·시간.
  - 가운데를 눌러 메뉴: 제목 `tv_title`, 쪽 `ll_menu_page_area`(`1 / 519`), 단추 `듣기`·`목차`·`독서노트`·`보기설정`·`화면설정`. 제목은 위 막대 `cl_top_area` 안에 있다(3.4.44 에뮬, EPUB·PDF·만화 메뉴 모두. YES24 도서관 APK 의 `epub_menu_layout`·`pdf_menu_layout`·`comic_menu_layout` 도 같다).
  - 볼륨키 안내 창(`volume_key_guide`: 제목 `tv_title` `볼륨키로 페이지를 넘겨보세요.`, `tv_description`, `btn_accept` `확인`, `ib_close`)도 제목 이름이 `tv_title` 이라, 1.7.9 까지는 이 글자가 책 제목으로 들어왔다(2026-11-10 크레마 페블 사용자 사진). 그 뒤로 위 막대 안의 제목만 읽는다. 에뮬(Play 스토어판 페블 규격)에서는 이 창이 뜨지 않았다(기기에 따라 뜨는 듯, 미확인).
- **표지**: 내서재 위 탭(읽고 있는 책·책장·구매한 책)은 옆으로 넘기는 화면이라, 넘기는 중에 찍으면 표지 자리에 옆 글자(크레마클럽 띠·제목·저자·`다운로드` 상자)나 옆 탭(빈 책장의 점선 상자)이 찍혔다(1.7.9 까지, 크레마 페블 사용자 사진).
  - 에뮬 재현(2026-11-10, CremaPebble_A11_Play, 3.4.44): 표지 없는 책을 목록에 넣고 빈 `책장` 탭 ↔ `구매한 책` 탭을 다섯 번 오가면 1.7.9 는 세 권 모두 밀린 표지. 찍은 뒤 다시 읽기만 더하면 덜 밀렸지만 여전히 깨졌다: 넘기기가 끝나 갈 때 요소 자리(`iv_cover`)는 이미 멈춘 자리이고 찍힌 화면은 30px 쯤 덜 온 상태라 찍기 전후 자리가 같다.
  - 그래서 바로 자르기는 앞서(1초 넘게 전) 읽었을 때와 표지 자리가 같은 칸만 하고, 찍은 뒤에도 그 자리인지 본다. 넘긴 직후의 표지는 멈춘 서재(1.5초)에서 잘린다. 같은 시험(넘기기 0.3·0.6·1초)에서 깨진 표지 없음.
  - 남은 한계: 1초 안에 다른 탭으로 갔다가 같은 탭으로 돌아오고 그 사이 한 번도 읽지 않았으면 앞서 읽은 자리와 같아 보여, 돌아오는 끝에 찍힐 수 있다(드물어 막지 않음).

## 런처에서 쓸 수 있는 것

- **지금 권한(사용 기록 액세스)으로 되는 것**
  - 오늘 읽은 시간·연속일·앱별 시간(사용 중). 접근성 서비스가 편 책을 알면 책별 시간(사용 중)
  - 오디오북 듣기 시간 따로 세기(교보 오디오 화면)
  - 앱별 저장공간 **(미확인)**
  - (교보 완독 감지는 안 된다: 완독 안내가 뷰어 안 대화상자라 기록에 남지 않음)
- **폴더 허락 한 번으로 될 수 있는 것** **(미확인)**
  - 교보도서관에 받아 둔 책의 제목·저자·원본 표지, 마지막으로 연 책 → 지금 읽는 교보도서관 책 자동 등록
- **조건이 붙는 것**
  - 핀 바로가기로 책 추가·바로 열기(알라딘·리디·교보eBook)
  - 리디 최근 책 위젯
  - 알림 접근 권한으로 교보도서관 다운로드 알림(빌린 책 제목)·서버 푸시, 오디오북 재생 정보(제목·표지) 읽기 **(미확인)**
  - 밀리의서재·교보도서관 서재 화면 바로 열기 **(미확인)**
- **안 되는 것**
  - 어떤 책을 읽는지(사용 기록엔 화면 이름뿐)
  - 진행률·반납일·밑줄·서재 목록(화면 글자를 읽는 접근성 서비스 말고는 길이 없음)
  - 받은 책 파일
  - 교보도서관·밀리의서재의 특정 책 바로 열기

### 교보eBook 휴대폰 판 `com.kyobo.ebook.common.b2c` (2026-10-11, 갤럭시 A23 안드로이드 14, 3.9.14, **지원**)

크레마의 `com.kyobo.ebook.eink` 와 다른 앱이지만 같은 공통 코드다. 화면 이름·요소 이름이 크레마 판과 같다.

- **서재**: `common.b2c.ui.mainV3.activity.MainV3Activity`(Compose, 탭 기본책장·내 책장·다운로드). 요소 이름이 없다. 격자 보기 칸은 표지·`소장` 뿐 제목이 없고, 목록 보기 칸에 제목·저자 글자(이름 없음). 묶음(시리즈) 칸은 `9권`. 서재는 읽지 않는다.
- **읽는 화면**: `com.kyobo.ebook.common.b2c.viewer.epub.ViewerEpubMainActivity`(PDF·만화도 크레마 판과 같은 이름). 화면 캡처가 막혀 있다(빈 그림).
  - 늘 보이는 `bookIndicator` = `0% (1/1755p)`(처음엔 `- % ( - /787p)`).
  - 처음 열면 사용 안내 겹 화면(`viewer_guide_layout`)이 뜬다. 누르면 닫힌다.
  - 가운데를 눌러 메뉴를 띄우면 `viewer_top_booktitle` = `1984(한글판+영문판)`, `viewer_bottom_pagecount` = `0% (1/1755p)`.
- 책 칸을 누르면 받지 않은 책은 내려받기만 하고, 받은 책은 바로 읽는 화면을 연다.

### 킨들 `com.amazon.kindle` (2026-10-12, 에뮬레이터 `CremaPebble_A11` 안드로이드 11, 8.158.0.100, **지원**)

e-ink 판이 따로 없다(킨들 단말기는 안드로이드가 아니다). 크레마·BOOX 에서도 Play 스토어의 이 앱 하나를 쓴다(minSdk 30). 한국어가 없어 한국어 기기에서도 화면·설명이 영어다. 로그인 전에는 서재가 비어 있다(무료 고전으로 시험).

- **화면**: 첫 화면 `com.amazon.kindle.UpgradePage`(별칭) → `ThirdPartyUpgradePage` → 서재 `com.amazon.kcp.oob.MainActivity`(아래 탭 Home·Library·More, Compose). 책을 열면 `com.amazon.kindle.bookopen.content.BookOpenActivity` 를 거쳐 읽는 화면 `com.amazon.kcp.reader.StandAloneBookReaderActivity`. 그 밖의 읽는 화면 `SimplifiedStandAloneBookReaderActivity`·`StandAlonePdfReaderActivity`·`StandAloneMopReaderActivity`·`MopReaderActivity`(매니페스트).
- **서재 칸**: 설명이 `제목, 성, 이름, , 상태, 크기`. 상태는 `Book not downloaded.` 또는 `Book downloaded.Reading is 4% completed.`, 오디오북이 딸리면 앞에 `Audible companion available `.
  - 저자 뒤 빈 칸은 구독으로 빌린 책이면 구독 이름이다: `Kindle Unlimited`(앱 안에서 `Kindle+` 로 이름을 바꾸는 중, 둘 다)·`Prime Reading`·`Comixology Unlimited`·`Wait for Free`(APK 8.158.0.100 을 풀어 확인, 설명을 만드는 곳 `com.amazon.kcp.util.f1`. 문구는 영어만 봤고 일본·프랑스·중국 마켓은 다른 이름). 1.6.0 까지는 `, , ` 로만 갈라 구독 책 칸을 책으로 보지 않아 표지를 자르지 못하고 누른 칸도 몰랐다(2026-10-25 사용자 댓글: Kindle Unlimited 책 표지가 안 나온다). 구독 책은 계정이 없어 에뮬레이터에서 보지 못했다 **(미확인)**. 사용자 사진(2026-10-26, Musnap Ocean C 의 Library 격자 보기)에서 구독 책은 표지 아래에 검은 띠와 주황 `kindle+` 를 그린다. 앱 코드로는 구독 표시(`SubscriptionBadgeProvider`)가 아래 띠 자리 `bottom_section_center_badge` 에 격자 보기·홈 탭 줄에만 그려지고 목록 보기에는 없다. 그래서 그 칸은 다른 표시처럼 자르지 않는다(`Kindle.BADGES`).
  - 보낸 문서(Send to Kindle 웹·이메일·공유, 2026-10-26 에뮬): 제목은 파일 이름(EPUB 안 제목이 아니다), 저자는 EPUB 안의 것(없으면 목록 보기에 `UNKNOWN`). 서재 칸 표지는 킨들이 그린 기본 표지(연한 회색 바탕, 위쪽에 주황 띠와 흰 `KINDLE`, 파일 이름, 큰 회색 `k`)다. 받기 전에는 어디서나, 받아 연 뒤에도 홈 탭 칸은 한동안 그대로이고, 목록 보기 칸·'이어 읽기' 표지는 열면 EPUB 의 표지로 바뀐다(홈 탭 칸도 나중에 바뀌었다). 그림 하나짜리 문서(JPG)는 열어도 기본 표지 그대로. 1.6.0 까지는 받기 전 칸이나 목록 보기 칸에서 이 기본 표지를 잘라 붙였고, 표지는 한 번 붙으면 다시 자르지 않아 굳었다(2026-10-25 사용자 댓글: 이메일로 보낸 책 표지가 안 나온다). 지금은 밝기 모양으로 알아봐(`Kindle.placeholderCover`, 크레마 화면 대비로 어두워진 캡처도 알아보게 바탕 밝기에 견준다) 버린다. 킨들 어두운 테마와 크레마 실기기에서는 보지 않았다 **(미확인)**.
  - 격자 보기·홈 탭 `From Your Library` 줄: 단추 `badgeable_cover`(설명) 안에 표지 `cover_image` 뿐. 표지 위에 진행률 띠 `top_right_badge`(`4%`)·받음 ✓ `bottom_right_badge`·오디오 `top_right_corner_badge` 를 그린다. APK(`badgeable_cover_content`·`com.amazon.kcp.cover.badge.b`)에는 이 밖에 `Read`·`Sample`·`New` 등 오른쪽 위 띠 `top_right_sash_badge`, 왼쪽 아래 `bottom_left_badge`, 아래 띠 자리의 구독·Wait for Free·광고 `bottom_section_center_badge`, 글자 표시 `bottom_label`·`bottom_left_label`·`bottom_right_label`·`bottom_left_section_label`·`bottom_section_center_label`, 흐리게 덮는 `dim_view` 가 있다. 모두 `ViewStub` 이라 보일 때 만들어지고, 칸을 다시 쓰면 숨겨 두므로 보이는 것만 표시로 센다.
  - 목록 보기: 이름 없는 단추(설명) 안에 표지 `cover_image`, 제목 `lib_book_row_title`, 저자 `lib_book_row_author`(`BRONTË, EMILY`, 대문자), 크기 `lib_book_row_file_size`, 진행률(`4%`). 표시는 표지 밖 오른쪽.
  - 홈 탭의 추천 줄은 설명이 `제목 by 저자` 로 다르다.
  - 시리즈 묶음 칸(겹친 표지와 권수 ⓶, 누르면 시리즈 화면)은 설명이 `Series: 제목, 2 items, (구독), 저자` 다(APK 문자열 `speak_series_content_description_with_subscription*`). 1.6.0 은 이것을 제목 `Series: 제목`·저자 `2 items` 인 책 칸으로 읽었다. 지금은 책 칸이 아니다.
  - 저자가 여럿이면 `;` 로 잇는다(`Shirtaloon; Deverell, Travis`, `TheFirstDefier;Brink, JF`, 사용자 사진 2026-10-26). 1.6.0 은 이것을 통째로 뒤집어 `Travis Shirtaloon; Deverell` 로 적었다. 지금은 한 사람씩 바꿔 `Shirtaloon, Travis Deverell` 로 적는다.
  - 칸을 누르면 `TYPE_VIEW_CLICKED` 가 오는데 요소는 단추를 감싼 묶음(`FrameLayout`, 같은 자리, 글자·설명 없음)이다. 받지 않은 책은 Library 탭에서 누르면 내려받기만 하고(다시 눌러야 열린다), 홈 탭 `From Your Library` 줄에서는 받은 뒤 바로 열었다. 받은 책은 바로 연다.
  - 아래 탭 줄 왼쪽에 마지막으로 읽은 책의 '이어 읽기' 표지(그림 `book_in_bottom_bar`, 이름 없는 묶음 `[89,1297][179,1432]` 안, 탭 줄 위로 43px 솟음)가 늘 떠 있다. 누르면 그 책을 열고, 누름 알림은 오지 않는다. 설명은 `Most recent book. ` 뒤에 책 칸과 같은 꼴(`A Tale of Two Cities, Dickens, Charles, , Book downloaded.Reading is 0% completed., `)이고 표시가 없다. 앞 문장은 영어 화면(`. ` 로 끝남)에서만 확인했다. 그림은 세로 135px 에 맞추고 가로로 긴 표지(David's Writing Journey, 앞뒤 펼친 그림)는 요소 밖으로 넘친다(2026-10-22 에뮬 `CremaPebble_A11`).
- **표지**: 받은 책은 격자 보기·홈 탭 칸에 늘 ✓ 가(읽은 책은 진행률 띠도) 표지의 큰 부분을 덮어 자르지 않는다. 1.5.10 까지는 목록 보기 칸에서만 표지가 들어왔다. 지금은 '이어 읽기' 표지도 그 책의 칸으로 읽어, 읽고 돌아오면 방금 읽은 책의 표지가 들어온다(페블에서 90×135px, 목록 보기 칸은 120×180). '이어 읽기' 그림 자리는 늘 세로로 길어 가로로 긴 표지는 자리 밖으로 넘쳐 그려지므로, 같은 책의 서재 칸 표지가 표지 모양이 아니면 자르지 않는다(그 칸이 안 보이면 알 수 없다).
- **읽는 화면**: 본문·위 제목(`WUTHERING HEIGHTS`)·아래 `Learning reading speed`·`0%` 가 모두 직접 그리는 뷰(`KRFView`)라 드러나지 않는다. 가운데를 눌러 메뉴를 띄우면 제목 `command_bar_title_bottom`(`Wuthering Heights`)·진행률 `nln_text_secondary`(`Location 1 of 4559  •  0%`, 쪽이 있는 책은 `Page 15 of 325  •  4%`)·진행 막대 `krx_location_control`. 화면 캡처는 막혀 있지 않다.
- **진행률**: 서재 칸 설명의 `Reading is 4% completed.` 는 읽는 화면을 닫고 돌아오면 바로 바뀐다.
- **특정 책 바로 열기**: **안 된다**(다른 서점 앱들처럼 그냥 앱을 연다). 2026-10-27 APK 8.158.0.100 을 풀어 보고 에뮬(`CremaPebble_A11`)에서 시험했다(사용자 댓글: 홈에서 고른 책이 아니라 마지막 책이 열린다).
  - 링크는 있다: `kindle://book?action=open&asin=…`(`KindleProtocol`)·`https://read.amazon.com/application/home?action=open&asin=…`(`HomeDeeplinkHandler`, `ThirdPartyUpgradePage` 가 받는다). 둘 다 그 책의 **ASIN** 이 있어야 한다.
  - ASIN 을 얻을 길이 없다: 서재 칸 설명·접근성에는 제목·저자·상태뿐(표지 칸 `BadgeableCover`·목록 줄 `LibraryBookRow` 의 접근성 대리자는 클래스 이름만 바꾼다). 책 목록을 내주는 공개 프로바이더가 없고, 책 파일은 `Android/data/com.amazon.kindle`(SD 카드에 받기도 그 앱 폴더)라 안드로이드 11 부터 모든 파일 액세스로도 못 읽는다. 보낸 문서는 스토어 ASIN 이 없다. '마지막으로 읽은 책' 위젯(`LastReadBookWidgetReceiver`)은 마지막 책만 연다. 제목으로 스토어를 검색해 ASIN 을 찾으면 다른 판(무료판·AmazonClassics 판)이 열릴 수 있어 쓰지 않는다.
  - 제목 검색 링크 `kindle://application?action=search&searchTerms=제목` 은 된다: 검색 화면이 그 제목으로 열리고 `In your library` 에 그 책이 바로 나온다(한 번 더 눌러야 열리고 화면 키보드가 뜬다. 첫 실행에는 `Filter by language` 안내가 덮는다). 억지로 붙이지 않기로 했다.
  - 홈에서 누르면 킨들 앱을 연다. 킨들이 읽는 화면에 머물러 있으면 안드로이드가 그 화면을 다시 띄워 마지막 책이 보이고, 킨들이 꺼져 있었으면 홈 탭이 열린다.
  - 내 파일(PDF·EPUB)은 `ACTION_VIEW` 로 받는다.

### Libby `com.overdrive.mobile.android.libby` (2026-10-16, 갤럭시 A23 안드로이드 14 · WebView 154, 에뮬레이터 `CremaPebble_A11_Play`(안드로이드 11) · WebView 155, 옛 `CremaPebble_A11` · WebView 91, 9.5.0, **지원**)

OverDrive 의 도서관 앱. 도서관 카드로 로그인해 빌린다. 카드 없이도 도서관을 골라 검색하고 `샘플 읽기` 는 된다. 한국에서 만들 수 있는 카드: 한국문학번역원 한국문학 디지털도서관(Libby 에서 `Literature Translation Institute of Korea (LTI Korea)`, 무료, 영어 등 번역서), Queens Public Library(연 $50, 해외 거주자도 온라인 신청). 시험 계정은 LTI(사용자 가입).

- **화면**: 매니페스트에 액티비티가 `com.overdrive.mobile.android.nautilus.ui.Activity_Main` **하나뿐**이다. 모든 화면이 웹 화면이고, 서재·검색은 `clientHolder` › `fragment_webview` › `webViewHolder` 안, 책을 열면(샘플·빌린 책 모두) 그 자리에 읽는 화면 `bifocalHolder` › `fragment_webview_bifocal` 이 뜬다(닫으면 다시 `clientHolder`). 그래서 **사용 기록으로는 서재와 읽는 화면을 가를 수 없다**.
- 링크: `https://libbyapp.com/library/<도서관>`, `https://libbyapp.com/search/<도서관>/search/query-<검색어>/page-1` 를 `Activity_Main` 이 받는다(NYPL `nypl`, LTI `lti`). 그 밖에 `libby:`, `dewey-oauth:`.
- 웹 화면 요소: HTML id 가 요소 이름으로 나온다(앞에 패키지 없음. `footer-nav-shelf`, `aria-3a9f6c60` 처럼 바뀌는 것). 화면마다 숨은 글자 `현재 위치: 서가.`(검색 결과·도서관 등)가 있다. 아래 탭: 검색·도서관·메뉴·서가·태그.
- **서가(서재)**: `대출 1`·`예약 0`·`타임라인`·`공지` 줄 아래 '최근 대출 자료', `대출` 을 누르면 대출 목록. 칸은 한 목록 아래 형제로
  - 이름표 `책: Peace Under Heaven, Man-Sik Chae Kyung-Ja Chun별`(안에 제목 글자 `Peace Under Heaven`)
  - 상태 단추 `도서 상태: 대출됨, 100% 다운로드 완료`
  - 할 일 묶음: `책 열기`, `대출 관리`, `만료일: 14일`, `0%를 읽음`.
  - 표지는 요소가 없다(배경 그림). 할 일 묶음 왼쪽에 이름표 왼쪽 끝부터 할 일 묶음 왼쪽까지·할 일 묶음 높이로 그려지고, 오른쪽·아래에 회색 그림자(폭의 3% 남짓)가 붙는다.
  - 검색 결과 칸도 이름표·상태 단추(`도서 상태: 대기 목록, ~8주`)·할 일(`대출`·`예약`·`샘플 읽기`·`저장`) 모양이 같고 진행률이 없다.
  - 아래 탭 위에 '지금 읽고 있는 자료' 띠(`지금 읽고 있는 자료: 제목.`·`대출 관리`·`지금 읽고 있는 자료 삭제` 단추, 탭 줄 바로 위에서 끝난다)가 떠 있고 누르면 그 책을 다시 연다. 목록은 이 띠와 탭 줄 밑으로도 이어져, 칸의 아래가 가려진다.
  - 옛 WebView(91, 에뮬레이터)는 Libby 를 오래 쓰다 보면 웹 화면 안쪽을 통째로 내놓지 않는다(uiautomator 덤프도 `Null child`, Libby 를 다시 시작해도 그대로). 이때는 서가를 읽지 못한다.
- **읽는 화면**: 열면 처음에 메뉴가 떠 있다. 늘 있는 숨은 안내 글자 `페이지 모드를 사용 중입니다. Pride and Prejudice, Jane Austen .`(메뉴가 떠 있으면 `탐색 모드를…`).
  - 메뉴: 위 `책 닫기`(`뒤로`)·`모양`·`책에서 검색`·`책갈피`, 아래 `책 정보`(둥근 표지), `페이지 6`(단추)·`총 50 페이지`(같은 줄), 장 이름 `Chapter 1 . 목차`, 장 앞뒤(`챕터 시작 . 2 페이지로 돌아가기`. 새 WebView 에서는 설명, 옛 WebView 에서는 글자).
  - 책을 막 열면 잠깐 `1%`·`페이지 계산 중...` 이 보인다.
  - **본문**: 웹 화면이 책 본문 문단을 접근성 요소로 내놓는다(쪽들을 옆으로 이어 붙인 띠, 가로 -5364~32175. 지금 쪽만 화면 안). 그래서 읽는 화면 밖으로 나가는 묶음은 훑지 않는다.
  - 옛 WebView(91)의 웹 화면 요소에는 문서 제목(= 책 제목, 서재는 `Libby - 검색 결과`)이 글자로 있다. 새 WebView(154)는 비어 있다. 옛 WebView 는 메뉴를 몇 번 열고 닫으면 안쪽 요소를 내놓지 않는다(자식이 null, `refresh()` 도 실패).
- 시험(`CremaPebble_A11_Play`, WebView 155): 서가 › 대출 칸에서 표지(그림자 없이)·반납일(14일)을 읽고, `책 열기` → 안내 글자로 제목·저자가 새 책으로 들어가고 메뉴의 5/292쪽이 1%, 리더를 연 동안만 '오늘 1분'. 리더를 연 채 Readblio 를 덮어 깔면 '닫힘'을 적었다가 Libby 의 다음 알림에서 '열림'으로 다시 적는다.
- 표지와 '지금 읽고 있는 자료' 띠: 서가 첫 화면에서 칸 아래가 띠 밑으로 들어가 있으면 칸(진행률·반납일)은 읽되 표지는 자르지 않았고, 칸을 띠 위로 올린 뒤 다시 읽으면 깨끗한 표지를 잘라 왔다. 다만 웹 화면을 밀어 올릴 때는 내용 바뀜 알림이 오지 않아(밀기 알림만 오는 듯, 받지 않는다) 그 자리에서 바로 다시 읽지는 않고, 다른 화면에 갔다 오거나 내용이 바뀔 때 읽는다.
- **영어**(Libby 메뉴 › 언어. 읽는 화면은 Libby 설정이 아니라 시스템 언어를 따른다): 서가 이름표 `Book: Peace Under Heaven, by Man-Sik Chae`, 할 일 `Open Book`·`Manage Loan`·`Due In 14 Days`·`You Have Read 2 Percent`(`%` 가 아니라 낱말), 띠 `Reading now: 제목.`. 읽는 화면 안내 글자 `You are in page mode. 제목, 저자 .`(메뉴 `You are in navigating mode. …`), 메뉴 쪽 `Page 5` · `292 pages in total`. 모두 확인했다(서가 진행률 2%·반납일 14일 뒤·저자에서 `by` 뺌, 읽는 화면 제목·1%).
- 읽는 화면의 `모양`(Aa) 설정은 글자 크기·밝기(밝게·세피아·어둡게)·책 디자인(출판사 기본·가독성 높음·학술적·페이퍼백·OpenDyslexic·맞춤: 글꼴·정렬·행간·굵기)뿐이다. 메뉴 없이 쪽·% 를 늘 보이게 하는 옵션은 없다.
- 반납일 문구(에뮬레이터 날짜를 옮겨 확인, 반납 10/30 03:1x): 10/29 23시 `만료일: 1일`/`Due In 1 Day`, 10/30 01시 `만료일: 2시간`/`Due In 2 Hours`, 03:10 `만료일: 3분`/`Due In 3 Minutes`, 04시 `지금 만료`/`Due Now`. 반납이 가까우면 칸 위 저자 자리에 `곧 만료 예정. 갱신하시겠습니까?`(`Expiring soon. Renew?`)가 뜬다. Readblio 는 앞의 셋을 10/30, `지금 만료` 를 지난 것(10/29)으로 적었다.
- 진행률: 서가 칸의 `0%를 읽음`, 읽는 화면 메뉴의 쪽(전체 쪽 수는 화면 크기·글자 크기에 따라 다르다. 오만과 편견 샘플이 휴대폰 59쪽, 페블 50쪽).

### 네오리더(NeoReader) `com.onyx.kreader` (2026-10-16, BOOX Palma2 펌웨어 4.2(2026-08)의 38994, 에뮬레이터 `Poke3Dpi350_A10`(안드로이드 10), BOOX 실기기(사용자, 2026-10-17), **지원**)

BOOX 기기에 들어 있는 리더(시스템 앱, 펌웨어의 `system/app/kreader2-release`. 받기·풀기는 docs/DEVICES.md › Onyx BOOX 펌웨어). 내 파일(EPUB·PDF·DJVU·CBZ·MOBI·TXT·DOCX 등)과 BOOX 서점 책을 연다.

- **서재가 없다.** 실행 화면(LAUNCHER)도 없어 앱 목록에 나오지 않는다. 책은 BOOX 런처(`com.onyx`, 실행 화면 `com.onyx.StartupActivity` 'ONYX Launcher')의 서재나 파일 관리자에서 열어 `ui.ReaderHomeActivity`(파일·공유를 받아 탭으로 넘기고 바로 닫힌다)로 들어온다. 링크 없이 열면 아무것도 열지 않는다.
- **읽는 화면**: `com.onyx.kreader.ui.ReaderTab1Activity`~`ReaderTab4Activity`. 책 하나에 탭 하나(여러 책을 동시에 열 수 있다, 최대 4), 탭마다 다른 프로세스·작업(singleTask). 여러 탭 끄기(BOOX 설정)면 한 탭을 다시 쓴다 **(추정)**. 본문은 `SurfaceView` 라 글자가 드러나지 않는다.
- **진행률**: 아래 상태 줄(`reader_status_bar`)의 진행 칸 `page_name`. 기본 `12/300`(쪽), 설정 `진행률 % 보기` 면 `4.0%`, 쪽 이름(PDF 쪽 라벨)이 있으면 `iv(12/300)`, 새 엔진이 쪽을 세는 동안 `.`·`..`·`...`. 상태 줄 칸(시각·배터리·남은 시간·장·진행)은 사용자가 고르고 옮길 수 있다.
- **제목**: 메뉴(가운데 누르기)의 아래 진행 칸(`progress_menu_layout`)에 제목 `tv_book_title`·장 `tv_book_chapter`·쪽 `page_num`(상태 줄과 같은 글자, 막대를 끄는 동안은 끌고 있는 쪽). 제목은 `ReaderBundleHelper.getDocTitle`: BOOX 설정 `책 제목 사용`(`OnyxSystemConfig.isLibraryUseBookTitle`)이 켜져 있으면 책 정보의 제목, 아니면 파일 이름(확장자 포함), 둘 다 없으면 경로의 파일 이름. 저자는 없다.
- 책을 둘 이상 열면 메뉴 맨 위에 탭 줄(`doc_bar`, 탭마다 같은 제목 글자. 요소 이름 없음)이 나오고 상주 설정이면 읽는 화면 위에도(`reader_doc_bar`). 지금 탭은 `activated` 로만 표시돼 접근성으로는 알 수 없다.
- 그 밖의 화면: 설정 `ui.settings.MainSettingsActivity` 등, 웹 `ui.WebViewActivity`.
- **Readblio**: 읽는 화면만 본다(`readers/NeoReader.kt`). 어떤 책인지는 데이터 창구 `Metadata` 로 메뉴 없이 안다(아래 '책 정보 창구'): 열 때 저장하며 바뀌는 `updatedAt` 이 읽는 화면이 열린 뒤인 줄, 메뉴 제목이 보이면 제목이나 파일 이름이 같은 줄. **파일 경로를 알 때만 넣고, 책은 파일로 가른다**(1.5.11 까지는 `lastAccess` 로 찾아 다시 연 책을 놓쳤고, 그러면 메뉴 제목만으로 넣어 경로 없는 책이 생겼고, 같은 제목의 다른 파일은 한 권으로 합쳐졌다. 아래 2026-10-22). 진행률은 `page_name` → `page_num` 순. 탭마다 마지막으로 편 책의 id 를 기억해(`NeoReaderReader`) 탭을 오가면 그 탭의 책을 맨 앞으로 하고 진행률을 그 책에 적는다(그 책이 목록에 있을 때만). 처음 보는 탭은 '책 모름'으로 두었다가 창구로 알면 그 탭이 열린 때부터 그 책으로 센다. 창구에 늦게 적힐 수 있어 읽는 화면이 앞에 온 뒤 1초 간격으로 5번 더 본다. 표지는 없다(빈 표지, 책 파일 읽기를 켜면 EPUB 표지). 책의 앱은 `네오리더(BOOX)`(파일을 받는 `ReaderHomeActivity`)라 홈에서 누르면 그 책의 파일을 네오리더로 연다. 파일을 모르거나 그 파일이 없으면 `Metadata` 에서 다시 찾아 적고 열고, 없으면 `이 책의 파일을 찾지 못했습니다` 창(네오리더에서 그 책을 한 번 열면 `Metadata` 에 적힌다). 1.7.2 까지는 `Metadata` 에 없으면 저장소 전체에서 파일 이름이 같은 첫 책 파일도 찾았는데, 폴더마다 같은 이름이 있으면(만화 `01.cbz`) 다른 책이 열리고 SD 카드는 찾지 못해 뺐다. 모든 앱·자주 쓰는 앱·읽고 있는 앱 고르기에는 보이지 않는다(자동 추가로만 책에 붙는다).
- **에뮬레이터에서 돌리기**(2026-10-16, `Poke3Dpi350_A10` 안드로이드 10. 요소 이름 확인용, 만든 APK 는 scratchpad 밖으로 내보내지 않았다):
  1. 펌웨어의 APK 는 v2 서명이 벗겨져 그대로는 깔리지 않는다 → `META-INF` 서명을 지우고 시험 키(디버그 키)로 다시 서명.
  2. 네이티브 라이브러리는 APK 밖(`system/lib64`)이다. 코드의 `System.loadLibrary` 이름에서 ELF NEEDED 를 따라 에뮬레이터에 없는 31개(`libc++_shared`·`libmmkv`·`libneo_*`·`libonyx_*`·`libopencv_java4` 등, 129MB)를 `lib/arm64-v8a` 에 무압축으로 넣는다(`extractNativeLibs=false`).
  3. 안드로이드 10 저장소 제한: `appops set --uid com.onyx.kreader LEGACY_STORAGE allow`(패키지 단위로는 안 된다) 뒤 `Download/` 의 파일을 `ACTION_VIEW`(`file://`, `ReaderHomeActivity`)로 연다. 앱 전용 폴더(`Android/data/…/files`)는 파일 제공자 경로를 되돌리지 못해 열리지 않았다.
  4. 문서를 열기 직전 **기기 검사**(`OpenWithOptionsRequest.c()`: `Build.MANUFACTURER`·`BRAND`·지문에 `onyx` 가 없으면 `ReaderException(101)` → `Failed to open the document`, 늘 켜짐)가 있어, 시험판에서만 apktool 로 `classes12.dex` 의 이 메서드가 바로 참을 돌려주게 고쳤다.
  - 그러면 EPUB 이 열린다(엔진 `NReaderPlugin`). 처음 열면 `Spacing Adjustment Notice` 창이 한 번 뜬다.
- **확인한 요소**(uiautomator): 읽는 화면 `ReaderTab1Activity` 아래 상태 줄 `tv_time`(`03:26 PM`)·`tv_battery`(`100%`)·`tvChapter`(`1장 (1/35)`, 장 안의 쪽이라 쓰지 않는다)·`page_name`(`1/70`), 본문은 `surfaceview_content`(글자 없음). 가운데를 누르면 메뉴의 진행 칸이 기본으로 떠 `tv_book_title`(`neo-test.epub`, 에뮬레이터는 `책 제목 사용` 이 꺼진 상태라 파일 이름)·`tv_book_chapter`(`1장`)·`page_num`(`1/70`). 메뉴 위 줄 단추(`Doc`·`Sync`·`Share`·`Search`·`More`)와 아래 탭(`Contents`·`Progress`·`Style`·`Refresh`·`Display`)은 이름 없는 글자.
- **자동 추가 시험**(진짜 네오리더): 탭을 처음 열면(메뉴 전) 책을 넣지 않음 → 메뉴를 띄우면 `neo-test`(확장자 뗌) 1% 로 새 책 → 메뉴 없이 쪽 6번 넘김 → 상태 줄 `7/70` 으로 10%. `reader_watch` 에 `tab_…ReaderTab1Activity = neo-test`.
- 시험(에뮬레이터 `Poke3Dpi350_A10`, 흐름만): 같은 패키지·탭 이름·요소 이름의 가짜 앱(탭 2개, 메뉴를 켜고 끔)과 가짜 `com.onyx` 런처로: 모르는 탭은 책을 넣지 않음, 메뉴 → `가짜 첫 책.epub` 이 `가짜 첫 책` 4%(12/300), 탭 2 → 둘째 책 25%(`iv(50/200)`), 탭을 오가면 그 책이 맨 앞·진행률 10%·50%, `8.0%` → 8%, 같은 탭에 다른 책(`.pdf`)을 메뉴로 → 새 책·앱 `com.onyx/.StartupActivity`.
- **책 정보 창구**(2026-10-17 확인): 네오리더가 권한 없이 공개한 데이터 창구 `content://com.onyx.content.database.ContentProvider`(`ContentDatabaseContentProvider`, exported, 권한·호출자 확인 없음)의 `Metadata` 표에 연 책마다 한 줄이 있다. 에뮬레이터에서 책을 열고 메뉴 없이 쪽만 넘긴 뒤 `content query` 로 `title=네오 시험 책`(EPUB 안의 제목. 메뉴 제목은 파일 이름 `neo-test.epub` 이었다), `authors=홍길동`, `name=neo-test.epub`, `nativeAbsolutePath=/storage/emulated/0/Download/neo-test.epub`, `lastAccess`(연 때, ms), `type=epub`, `readingStatus=1`, `coverUrl=NULL` 을 읽었다. `progress=346/10000` 은 화면의 `6/70`(8.6%)과 맞지 않아 진행률로 쓰지 않는다. 같은 창구에 `Thumbnail`(비어 있었다)·`Library`·`Annotation`·`Bookmark` 등도 있다. → 메뉴 없이 방금 연 책(가장 늦은 `lastAccess`)의 제목·저자·파일 경로를 알 수 있고, 경로로 그 책을 바로 열 수도 있다. `lastAccess` 는 책을 여는 동안 적힌다(읽는 화면이 뜬 지 약 1초 뒤). Readblio 에 넣고 에뮬레이터에서 확인(2026-10-17): 메뉴 없이 연 EPUB 이 `네오 시험 책 · 홍길동` 으로 들어가고 경로가 저장됐다. 네오리더를 닫고 홈에서 누르니 `ReaderHomeActivity` 가 `openFile: /storage/emulated/0/Download/neo-test.epub` 로 그 책을 열었다. (그 뒤 고르기에서는 빼기로 해서, 깔려 있어도 고르기에 보이지 않는 것을 확인했다.) BOOX 런처는 이 창구를 쓰지 않는다(런처의 `com.onyx.system.database.ContentProvider` 는 설정 값만).
- **실기기 확인**(2026-10-17, 1.5.4, 사용자 Onyx Page 또는 Go6, 기록 사진): 파일 관리자에서 PDF 를 네오리더로 열고 메뉴를 띄웠다 닫으니 `화면 ReaderTab1Activity · 읽는 화면` → `편 책 20261013_english_phrases_go6_bw (2) · 새로 넣음`(메뉴 제목 = 파일 이름, `.pdf` 를 뗐다) → 메뉴 없이 `진행률 20%`(상태 줄). 책의 앱은 `ONYX 런처`(BOOX 런처 한국어 이름)로 들어갔고, 사용자는 홈에서 눌렀을 때 파일 관리자가 열리도록 `책 정보 고치기` 에서 앱을 BOOX `파일` 로 바꿔 썼다(실행 화면이 없는 네오리더는 고르기에 없다).
- 사용자 보고(2026-10-17, 1.5.4, Onyx Page·Go6, 위 확인 전): 파일 관리자 › 연결 프로그램 › 네오리더로 EPUB 을 읽었는데 자동 추가가 안 됐다. 메뉴를 띄웠는지는 모른다(지금은 메뉴의 제목으로만 넣는다). 직접 넣은 책의 `읽고 있는 앱 고르기` 에 네오리더가 없다(실행 화면이 없어서). 카페에 올라온 `OnyxLauncher_56372_fix.apk` 를 깔아도 같았다고 했는데, 이것은 네오리더가 아니라 **BOOX 런처 수정판**이다(패키지 `com.onyx`, 56372판, 실행 화면 `com.onyx.reader.main.ui.MainActivity`·HOME, 다른 키 `CN=qwertycvb` 로 다시 서명, 네오리더 코드 없음). 그래서 네오리더(`com.onyx.kreader`)는 그대로이고 이 APK 와 자동 추가는 상관없다. 원본 런처(펌웨어 57287)와 비교해 찾은 고친 곳: 런처는 시작할 때 네오리더의 책 정보 창구(`com.onyx.content.database.ContentProvider` 의 `Metadata`)에 바뀜 감시를 걸어 '최근 읽은 책'을 갱신하는데(`FilesChangedReceiverAction`), 원본은 창구가 없으면 여기서 죽는다. 카페판은 `resolveContentProvider` 로 먼저 보고 없으면(또는 `SecurityException`) 죽지 않고 `NeoReader를 설치한 후 이용해 주세요.` 를 띄운다(한국어 문구가 박힌 곳은 여기뿐, 런처에는 `onyx` 기기 검사가 없다). 즉 네오리더가 없는(꺼진) 기기에서 런처를 쓰려는 수정이고, 네오리더를 앱 목록에 보이게 하는 수정은 아니다. BOOX 런처는 따로 Onyx 앱 목록을 두어(57287 태블릿판 `LoadAppManageDataListAction` 의 `com.onyx.note`·`com.onyx.kreader`·`com.onyx.kime`) 실행 화면이 없는 네오리더도 보일 수 있다 **(추정)**. → 이 창구가 BOOX 의 '최근 읽은 책' 원천이라는 뜻이기도 하다. Readblio 가 읽을 때도 창구가 없으면 조용히 넘어가야 한다.
- **파일 없이 띄우기**(2026-10-17, 에뮬레이터 `Poke3Dpi350_A10`, 네오리더 38994): 책을 연 뒤 홈으로 나와 `ReaderHomeActivity` 를 파일 없이 띄워도 마지막 책으로 돌아가지 않았다. 네오리더가 살아 있을 때·프로세스만 죽였을 때(`am kill`)·완전히 껐을 때(`force-stop`) 모두 같다. 액션 없이(`am start -n …`) 띄우면 `OpenFileProcessor.safelyHandleIntent` 가 `Handle intent failed` 로 바로 끝나고(코드도 액션이 없으면 그냥 돌아간다), `MAIN`·`VIEW` 액션을 붙이면 파일이 없다고 보고 안내(Toast)를 띄우려다 이 에뮬(안드로이드 10)에 없는 `Toast.Callback` 으로 죽었다(실기기 안드로이드 11+ 에서는 안내만 뜰 것 **(추정)**). 2022년 MobileRead 글(Lumi 2, https://www.mobileread.com/forums/showthread.php?p=4235854)에서는 같은 `am start -n` 으로 읽던 PDF 로 돌아갔다고 해, 그 뒤 판에서 바뀐 것으로 본다. → 네오리더를 '앱'으로 띄워 이어 읽게 할 수는 없다(하려면 Readblio 가 데이터 창구의 마지막 책 파일을 열어야 한다).
- **읽기 통계 창구**(2026-10-22, Go6 펌웨어 4.2(2026-05-25)의 네오리더를 풀어 보고 에뮬레이터 `Poke3Dpi350_A10` 에서 확인, **쓰지 않는다**): 네오리더 매니페스트에 `com.onyx.kreader.statistics.provider`(`OnyxStatisticsContentProvider_Provider`, exported, 권한 없음). 표 `OnyxStatisticsModel` 의 칸 `id`·`type`·`eventTime`(ms)·`path`·`title`·`name`·`docId` 등. 책을 열 때(`DocumentOpenSuccessEvent`)와 탭이 앞에 올 때(`DocumentActivatedEvent`) `type=0` 줄을 그 파일 경로로 적고(`title`·`name` 은 메뉴 제목과 같은 값), 닫을 때 `type=5`(경로 없음, 진행률·읽은 시간). 열 때 바로 저장한다(클라우드 전송은 그 뒤 따로). BOOX 설정 통계(`OnyxSystemConfig.isEnableStatistics`, 기본 켜짐)를 끄면 적지 않는다. 그림 파일을 열어도 적는다. 에뮬레이터: 같은 탭에 PDF 두 개를 번갈아 열면 열 때마다 `type=0` 줄이 바로 생겼다. 한때 이것을 먼저 보게 만들었다가, `Metadata` 의 `updatedAt` 만으로 다시 연 책을 알 수 있어 창구를 하나로 두려고 뺐다(실기기에서 이미 읽힌 창구, 그림 파일·통계 설정과 상관없음). DJVU 등 다시 열 때 `Metadata` 를 저장하지 않는 형식까지 메뉴 없이 알아야 하면 이것을 더한다.
- **책 정보 창구를 열 때 적는 방식**(같은 날, 같은 코드): 열 파일의 경로로 줄을 찾고(`LoadDocumentOptionsRequest`, 해시로 잇는 것은 견과 클라우드 캐시의 PDF 뿐), 없으면 새 줄(`name` 은 지금 파일 이름). 제목은 문서에서 읽은 제목이 비어 있지 않을 때만 덮어쓴다(`ContentSdkDataUtils.saveMetadata`, PDF 는 문서 정보의 `Title`). 에뮬레이터: `Title=사진` 을 넣은 `246-319.pdf` 는 `title=사진`·`name=246-319.pdf`, 제목 없는 PDF 는 `title` 이 비었다. **이미 있는 줄은 다시 열어도 `lastAccess` 를 닫을 때에야 고친다**(새 줄만 열 때 적는다). 그래서 1.5.11 까지의 '메뉴 없이 연 때로 찾기'는 전에 연 책을 다시 열면 못 찾았다. 대신 **`updatedAt` 은 열 때마다 바뀐다**: 열 때 문서의 책 정보를 읽어 줄을 `save()` 하고(`BaseData.beforeSave` 가 `updatedAt` 을 지금으로), 닫을 때·진행률은 `update()` 라 바뀌지 않는다. 에뮬레이터에서 아는 PDF 를 다시 열 때·최근 앱에서 탭을 앞으로 가져올 때 모두 열린 때에 바뀌었다. 책 정보를 못 읽는 형식(DJVU·CAJ·책 정보 없는 만화 등, `readMetadata` false)은 다시 열 때 저장하지 않는다(에뮬레이터: 그림 두 장짜리 CBZ 를 네오리더를 끈 뒤 다시 열어도 `updatedAt` 그대로. 탭을 오갈 때 떠나는 책은 저장한다). 그림 파일(`ImagesReaderPlugin`)은 줄을 아예 만들지 않는다(그래서 책으로 들어가지 않는다. 다만 읽는 화면이 같아 본 시간은 '책 모름' 읽은 시간에 들어가고, 책을 보던 탭을 다시 쓰면 탭 기억의 책 시간으로 들어갈 수 있다. 그림을 네오리더로 여는 일은 드물어 두기로 했다(2026-10-22). 가리려면 통계 창구의 연 기록이나 메뉴 제목의 확장자로). 적을 때마다 `com.onyx.kreader.action.DOCUMENT_SAVED` 방송(받는 앱·권한 없음, 경로는 안 담김)을 보낸다. 파일 앱에서 `content://` 로 넘겨도 네오리더가 실제 경로로 바꾼다(`OpenFileProcessor`, 못 바꾸면 `Download/` 에 복사해 연다). 탭마다 연 파일(`SlotPool`)은 네오리더 전용 MMKV 에만 있고 `UPDATE_TAB_DATA` 방송에는 담기지 않는다. 표의 칸: `title`·`authors`·`publisher`·`language`·`ISBN`·`description`·`series`·`tags`·`rating`·`favorite`·`type`·`name`·`nativeAbsolutePath`·`nocasePath`·`location`·`idString`·`size`·`lastModified`·`hashTag`(MD5)·`storageId`·`lastAccess`·`progress`·`readingStatus`·`extraAttributes`(읽기 설정 JSON)·`extraInfo`·`id`·`uuid`·`guid`·`createdAt`·`updatedAt`·`status`(1 이면 서재에서 뺌)·클라우드 칸들.
- 사용자 보고(2026-10-22, 1.5.11, BOOX Page·Go6, 댓글 사진): 아이폰에서 PDF 를 만들 때 `사진`·`파일` 로 된 것을 LocalSend 로 보내며 `246-319`·`복습` 으로 이름을 바꿨는데 홈에는 `사진`·`파일` 로 보였다(PDF 안의 제목, 위). 가끔 누르면 튕겨서 원래 런처로 간다, 전날은 옛 이름·새 이름 두 권이 같이 떠 있었다. → 경로 있는 `사진`(통계 없이 `Metadata` 로) 과 경로 없는 `246-319`(메뉴 제목만으로) 두 권이 생겼고, 경로 없는 책을 누르면 BOOX 런처가 열렸다 **(추정)**. 위처럼 고쳤다. 에뮬레이터 시험(Go6 네오리더 시험판): 아는 PDF 다시 열기, 파일 안의 제목이 같은 다른 PDF(따로 들어감), 메뉴 제목으로 찾기, 최근 앱에서 탭을 앞으로, **여러 탭**(시험판에서 `DeviceConfig.isSupportMultipleTabs` 를 참으로 고쳐 Tab2·Tab3·Tab4 에 따로 열고 최근 앱으로 오가기: 탭 기억으로 바로 그 책이 맨 앞에, `updatedAt` 도 돌아온 책으로), CBZ 다시 열기(탭 기억이 없으면 메뉴 없이는 '책 모름', 메뉴를 띄우면 메뉴 제목으로 경로와 함께 들어감), **경로 없이 들어가 있던 책**: 홈에서 누르면 `Metadata` 로(같은 제목 `사진` 의 파일이 여럿이면 다른 책에 붙지 않은 `다른.pdf`), `Metadata` 에 없으면 저장소에서(대소문자가 다른 `Case Test.PDF`) 찾아 경로를 적고 열기, 그 파일이 이미 다른 책에 붙었으면(`246-319`) 열기만 하고 읽은 기록은 그 책으로, 네오리더에서 직접 열어도 경로 없던 같은 이름의 책(`옛책`)에 경로가 붙음(새 책 없음), 못 찾으면 안내 창(두 번 눌러도 하나).
- **에뮬레이터 시험판 다시 만들기**(2026-10-22, Go6 4.2 의 APK, 만든 APK 는 scratchpad 밖으로 내보내지 않았다): `apktool d -r` → `smali_classes12/.../OpenWithOptionsRequest.smali` 의 `c()Z` 첫 줄에 참 돌려주기 → `apktool b` → `system/lib64` 에서 ELF NEEDED 를 따라 에뮬레이터에 없는 33개(130MB, `libengine_sdk` 가 PDF 엔진)를 `lib/arm64-v8a` 에 무압축 → `zipalign -p 4` → 디버그 키로 서명. 그 뒤 저장소 권한 둘 `pm grant` 와 위 `LEGACY_STORAGE`.
- BOOX 런처 서재의 책 칸(표지·진행률)을 읽는 것은 하지 않았다(런처 전체 화면을 받게 되고 실기기로 확인할 수 없음).

### KOReader `org.koreader.launcher` (2026-10-18, 에뮬레이터 `CremaPebble_A11_Play`(안드로이드 11), GitHub 릴리스 v2026.07.1 arm64, **지원**(책 파일 읽기 필요))

- 화면: 액티비티는 `org.koreader.launcher.MainActivity`(NativeActivity, `singleInstance`) 하나. 파일 목록·책·메뉴를 모두 Lua 가 직접 그려 접근성에는 빈 `android.view.View` 하나만 보인다(`uiautomator dump` 로 확인). 화면 바뀜 알림은 앱이 앞에 올 때만 오고, 앱 안에서 책을 열고 닫아도 아무 알림이 없다. 창 제목·최근 앱 설명·알림·방송·데이터 창구(ContentProvider)도 책을 드러내지 않는다(소스 분석: `Screen:setWindowTitle` 은 Lua 안에만 두고, `Device:notifyBookState` 는 안드로이드에서 빈 함수).
- 데이터 폴더: `/storage/emulated/0/koreader`(KOReader 는 '모든 파일 액세스'가 있어야 뜬다). 처음 켜면 안내서 `koreader/help/quickstart-*.html` 을 책처럼 연다. 안내서만 빼고 koreader 폴더 안에 둔 책은 넣는다(1.5.6 은 koreader 폴더 안을 모두 빼 거기 둔 책이 들어오지 않았다. 사용자 제보 2026-10-18).
- `koreader/history.lua`: `return { [1] = { ["time"] = <초>, ["file"] = "<실제 경로>" }, … }`(최근 것부터, 경로는 `realpath` 라 `/sdcard` 가 아니라 `/storage/emulated/0`). 책을 열 때 바로 쓰고(`ReadHistory:addItem`), 닫을 때 맨 앞 줄의 때만 다시 쓴다(`updateLastBookTime`).
- 열 때 `addItem` 이 책 파일의 **접근 시각(atime)** 을 history 의 때와 같은 초로 맞춘다(`lfs.touch`, 최근 읽은 순 정렬용). 닫을 때는 건드리지 않는다. 저장소는 `noatime`(`/storage/emulated` fuse, `/data` ext4) 이라 읽기만으로는 바뀌지 않는다. 그래서 접근 시각 = history 의 때면 열림, history 가 늦으면 닫힘(닫은 때 = history 의 때). 시험: test-b 를 19:05:26 에 열고 19:05:49 에 닫음 → 접근 시각 19:05:25, history 19:05:48. 같은 초에 열고 닫으면 열림으로 보이고, 기록이 얼어 있는 설정(`history_freeze_finished_books`, 기본 꺼짐)에서 완독한 책은 history 에 오르지 않는다.
- 쓰는 순서(파일 시각으로 확인): 열기 → history.lua, 20ms 뒤 `settings.reader.lua`. 처음 연 책은 `.sdr` 을 만들지 않는다. 닫기(메뉴 › 파일 목록) → history.lua, 50~300ms 뒤 `.sdr` 의 `metadata.<확장자>.lua`·`settings.reader.lua`. 읽다가 홈으로 → `.sdr`·`settings.reader.lua` 만. `settings.reader.lua` 의 `lastfile` 은 늦게 써져 history 와 다를 수 있다(쓰지 않는다).
- 책 정보: 책 옆 `<확장자 뗀 경로>.sdr/metadata.<확장자>.lua` 의 `doc_props`(`title`, `authors` 는 여럿이면 줄바꿈), `percent_finished`(0~1), `summary.status`. 고친 책 정보는 같은 폴더 `custom_metadata.lua` 의 `custom_props`. KOReader 설정 '책 메타데이터 위치'에 따라 `koreader/docsettings/<전체 경로>.sdr`·`koreader/hashdocsettings/<md5 앞 두 자>/<부분 MD5>.sdr` 일 수도 있다(부분 MD5 = 0·1K·4K·…·1G 자리에서 1K 씩).
- 책 열기: `ACTION_VIEW` + `file://` + 형식, 컴포넌트 `MainActivity`. 떠 있으면 그 책으로 바꿔 읽던 쪽으로 연다. 런처가 targetSdk 34 라 여는 동안만 `StrictMode` 를 끈다(네오리더와 같은 `openFile`).
- **Readblio**(`readers/KOReader.kt`): KOReader 를 지켜보지 않는다. KOReader 가 앞에 올 때(0.7초 뒤)와 Readblio 홈으로 돌아올 때만 history.lua·책 접근 시각·`.sdr` 을 읽어, 지난번 뒤에 열고 닫은 책을 파일에 적힌 때로 한꺼번에 적는다(Lua 값 파일은 `readers/LuaData.kt`, 바뀐 파일만. 처음 맞출 때는 지금 책만). 시험: KOReader 안에서 test-a 를 열고(19:25:08) 닫은 뒤(19:25:20) 표지 있는 책을 열고(19:25:25) 홈으로 → 열림 19:25:08 · 닫힘 19:25:18 · 열림 19:25:24, 표지 있는 책이 맨 앞. 설정 › 독서 › `책 파일 읽기`('모든 파일에 액세스')가 있어야 한다. 시험(에뮬레이터, 지켜보던 때): 책을 열면 들어옴(EPUB 제목·저자, 연 때부터 시간), 앱 안에서 다른 책으로 바꿔도 앎, EPUB 표지, 나간 뒤 진행률 34%, 홈에서 누르면 그 파일을 읽던 쪽으로, 뺀 책은 같은 파일을 다시 열어도 되살아나지 않음, 열기·닫기 시각이 `viewer_mark` 에 1초 안으로 맞게 적힘(10초만 열었다 닫아도).
- 만화 표지(2026-10-26, 사용자 댓글: KOReader 에는 cbr·cb7 만화 표지가 보이는데 런처에는 안 나온다): 표지는 책 파일에서 꺼내는데(`BookFiles.cover`, 지금은 `BookFiles.Covers`) EPUB 만 읽어 만화는 모두 비었다. CBZ(ZIP)는 묶음 안 첫 그림(항목 경로 이름 순, 숫자는 크기 순. KOReader 의 MuPDF 도 이 순서로 쪽을 놓는다. 숨긴 항목·`__MACOSX` 는 뺀다)을 쓴다. 에뮬레이터: `pages/p10.jpg`·`p2.jpg`·`p1.jpg` 순으로 넣은 CBZ 를 KOReader 로 열고 홈으로 → 표지가 p1(600×900)이고 KOReader 첫 쪽(1 / 3)과 같다. 책 파일 표지는 공통이라(`ShelfRecorder.coverFromFile`) 연 파일을 아는 다른 앱도 CBZ 는 화면에서 자르지 않고 첫 그림을 쓴다: 이지뷰어 최근문서에서 연 `comic_test.cbz` 의 표지가 p1 원본(600×900)으로 붙었다(에뮬레이터 `CremaPebble_A11_Play`, `watch-e2e.sh easyview`). 네오리더·우주로는 보지 않았다.
  - 미리 꺼내기(같은 날): 책 파일 표지는 파일을 적을 때(`BookShelf.setFilePath`) 뒤에서 꺼내 두고 못 했으면 그릴 때 꺼낸다. 앱마다 CBZ(첫 그림을 색으로 구별한 1600×2400 그림 셋)를 열어 확인: KOReader(`CremaPebble_A11`)·우주(`CremaPebble_A11_Play`, 다른 길로 연 파일을 우주 기록으로 앎)는 그 앱이 아직 앞에 있을 때 이미 표지(`<id>.jpg`, 이름 순 첫 그림 600×900)가 있고 홈이 그리는 줄인 표지는 아직 없었다. 이지뷰어(최근문서에서 엶)는 첫 그림이 표지로 붙었다. 네오리더(`Poke3Dpi350_A10`, 펌웨어 38809 시험판)는 CBZ 를 열면(1/3) 책 정보 창구 `Metadata` 에 `type=cbz`·`nativeAbsolutePath` 가 적히고, 메뉴를 띄우자(책 정보 없는 만화는 다시 열 때 저장하지 않아 메뉴로 안다) `neo_comic` 33% 로 들어와 첫 그림이 표지로 붙었다.
  - KOReader 가 여는 만화(소스 2026-10-24 `frontend/document/pdfdocument.lua`): cbz·cbr·cbt(tar)·zip, 모두 MuPDF(압축은 libarchive). cb7 은 등록돼 있지 않아 기본으로는 파일 목록에 보이지 않고, 다른 앱에서 넘기면 글자 파일로 열려 깨진 글자가 보인다. 그래도 파일을 길게 눌러 `다음으로 열기…` 에서 `MuPDF ~지원되지 않음` 을 고르면(`이 파일 형식에 항상 이 엔진을 사용합니다` 를 켜면 그 뒤로 목록에도 보인다, `settings.reader.lua` 의 `provider`) 열린다: MuPDF 는 압축을 libarchive 로 모든 형식(`archive_read_support_format_all`)을 열고, KOReader 의 안드로이드 빌드는 LZMA 를 켜 두었다(`thirdparty/libarchive`, 애플·데스크톱 에뮬레이터 빌드만 끔). 에뮬레이터: `7zz` 로 만든 cb7(LZMA2)이 MuPDF 로 1 / 2 쪽까지 보이고 `cover.jpg` 도 그 표지로 써졌다(파일 목록의 `지원하지 않는 파일 보기` 는 시험 뒤 다시 끔). 표지는 첫 쪽을 화면 크기로 그린 것(`KoptInterface:getCoverPageImage`), 사용자가 정한 표지가 있으면 그것(`DocSettings:findCustomCoverFile`).
  - **표지 그림 플러그인**(KOReader 기본 플러그인 `plugins/coverimage.koplugin`, 안드로이드에서 켜진다. 잠금 화면 그림을 만들려는 것): KOReader 의 설정(톱니) › 화면 › `표지 그림` › `표지 이미지 저장` 을 켜면(기본 꺼짐, `settings.reader.lua` 의 `cover_image_enabled`) 책을 열 때마다(`onReaderReady`) 그 책의 표지(`getCoverImage`, 위와 같은 그림)를 `cover_image_path`(안드로이드 기본 `<저장소>/cover.jpg`, Tolino 등 `ntx_6sl` 은 `suspend_others.jpg`)에 쓰고 `koreader/cache/cover_image.cache/cover_<md5>.jpg`(파일 이름·설정으로 만든 열쇠, 36개까지)에도 둔다. 화면 비와 8% 안으로 다르면 화면 크기로 늘리고, 더 다르면 화면 크기에 맞춰 줄이고 남는 곳을 검정(설정 `크기와 배경, 형식` 에서 흰색·회색·`원본 이미지`)으로 채운다. 책을 닫아도 그대로 둔다(대체 이미지를 켰을 때만 바꾼다). 에뮬레이터: 켜자 곧 지금 책(CBR) 표지가 `cover.jpg` 971×1456(화면 1072×1456 과 비가 같아 그대로)로 써졌고, CBZ 를 열자 그 표지로 바뀌었다(파일 시각 = 연 때). 형식(EPUB·CBR·PDF 등)과 상관없이 원래 크기 JPEG 이라 풀 것이 없다. 다만 사용자가 KOReader 에서 켜야 한다. `cover.jpg` 는 지금 책 하나뿐이지만 캐시 파일은 책마다 남고 이름을 계산할 수 있다: `md5(파일 이름(폴더 없이) .. 사용자 표지의 수정 시각(없으면 빈 글자) .. cover_image_quality(75) .. cover_image_stretch_limit(8) .. cover_image_background("black") .. cover_image_format("auto") .. 흑백 여부("false") .. 화면 회전(0~3) .. ("_rotated_", cover_image_rotate 일 때))`, 괄호는 설정이 없을 때 값(`getCacheFile`). 에뮬레이터의 두 파일 이름과 맞았다(`cover_test.cbz758blackautofalse0_rotated_` → `aae298eb…`). 같은 책을 다시 열면 그 파일을 `cover.jpg` 로 복사하고 시각만 고친다. 파일 이름만 열쇠라 다른 폴더의 같은 이름 파일(`A/01.cbz`·`B/01.cbz`)은 한 파일을 함께 써서 KOReader 의 `cover.jpg` 도 먼저 연 책의 표지가 된다. 오래된 것부터 36개·5MB 를 넘으면 지운다(캐시 설정, 끌 수도 있다). 사용자가 KOReader 에서 정한 표지는 `.sdr` 폴더의 `cover.<확장자>`(`findCustomCoverFile`)라 플러그인 없이도 읽을 수 있다.
  - CBR(RAR)은 안드로이드에 풀 도구가 없다. junrar 를 넣으면 릴리스 APK 705KB → 779KB(+74KB, RAR5 는 못 연다), commons-compress·xz 로 7z 까지면 964KB(잠깐 넣어 잰 값). 그 밖의 라이브러리(2026-10-26 찾음, 받아서 잰 값): libarchive 안드로이드판 `me.zhanghai.android.libarchive:library` 1.1.4(Apache-2.0, libarchive 는 BSD)는 RAR5·7z·zstd 까지 되지만 네이티브라 `libarchive-jni.so` 가 arm64 1.6MB·armv7 1.2MB(네 종류 합 6.4MB, AGP 는 minSdk 23 부터 .so 를 압축하지 않고 넣는다). zstd-jni 1.5.7-3 은 arm64 0.6MB. 안드로이드에서 도는 순수 Java zstd 풀기는 찾지 못했다(aircompressor·noop-dev 모두 `Unsafe`).
  - MuPDF 를 앱에 넣는 길(조사만, 2026-10-26): 공식 안드로이드 라이브러리 `com.artifex.mupdf:fitz` 1.28.5(maven.ghostscript.com, AAR 21.6MB)는 arm64 `libmupdf_java.so` 만 10.8MB 이고 libarchive 없이 빌드돼(`libarchive support not included`) CBR·CB7 을 열지 못한다. 라이선스도 AGPL(또는 상용)이라 이 앱의 PolyForm 라이선스(1.8.1 까지 Noncommercial, 1.9.0 부터 Strict)와 함께 배포할 수 없다. KOReader 에 든 MuPDF 를 빌려 쓰려면 네이티브 코드를 직접 붙여야 하고 KOReader 판마다 깨질 수 있어 쓰지 않는다.
  - **받아 쓰는 libarchive**(시험만, 2026-10-26): 만화를 보는 사람만 받게 하려고 `libarchive-jni.so` 를 앱 폴더(`files/addons/`)에 두고 읽기 전용으로 바꾼 뒤 `System.load` 로 불렀다. Java 부분(`Archive`·`ArchiveEntry`·`ArchiveException`, Apache-2.0, 13KB)은 앱에 넣어야 하고 시작할 때의 `System.loadLibrary("archive-jni")` 한 줄만 뺀다(네이티브 함수는 이름으로 이어져 받은 파일로 그대로 된다, 의존은 liblog·libm·libdl·libc 뿐). 에뮬레이터 안드로이드 10(Poke3_A10)·11(CremaPebble_A11)·14(Tango_A14) arm64 모두 불러와 직접 만든 CBR(RAR4)·CB7(LZMA2)의 첫 그림을 10~40ms 에 꺼냈다. 1.1.4 의 arm64 파일은 4KB 페이지 정렬이라 16KB 페이지 기기에서 못 부르고, 1.1.7 은 16KB 정렬이지만 arm64 2.4MB·armv7 1.8MB 로 크다(armv7 은 4KB 정렬, 32비트 기기는 4KB 페이지). 이어서 확인한 것(같은 날, 디버그 빌드에만 둔 시험 화면이 앱 폴더의 .so 와 시험 묶음만 읽고 모든 항목을 풀어 이은 크기·CRC32 를 Mac 의 `bsdtar -xOf` 값과 견줌):
    - 16KB 페이지: `system-images;android-35;google_apis_ps16k;arm64-v8a` 에뮬레이터(`getconf PAGE_SIZE` 16384)에서 1.1.7 은 불러와 표지를 꺼냈고, 1.1.4 는 `dlopen failed: empty/missing DT_HASH/DT_GNU_HASH` 로 실패했다. 1.1.7 을 쓴다.
    - 32비트: 크레마 페블 실기기(RK3566, abilist `arm64-v8a,armeabi-v7a,armeabi`)에 `adb install --abi armeabi-v7a` 로 깔아 32비트로 돌리고(`Process.is64Bit()` false) armv7 파일로 RAR4·RAR5·7z 를 모두 맞게 풀었다. 받을 파일은 기기 목록이 아니라 `Process.is64Bit()` 로 고른다. 네이티브 코드가 없는 앱은 `--abi` 로 정한 실행 방식이 다시 깔아도 남아(`primaryCpuAbi`), 시험 뒤 `--abi arm64-v8a` 로 다시 깔아 64비트(zygote64)로 돌려놨다.
    - RAR5: Homebrew 의 `rar` 는 Gatekeeper 검사를 통과하지 못해 2026-09-01 부터 막혀 있어, libarchive 저장소(v3.8.1)의 RAR5 시험 파일(저장·압축·여러 파일·솔리드·ARM 필터·BLAKE2·유니코드 이름·win32)을 썼다. 에뮬레이터(arm64)와 크레마(armv7) 모두 Mac 과 같은 크기·CRC 였다. 그림이 든 RAR5 만화로는 보지 못했다(푸는 길은 같다). 폴더 항목을 풀려 하면 `Can't decompress an entry marked as a directory` 가 나므로 그림 항목만 푼다.
  - **넣음**(같은 날, `readers/ArchiveLib.kt`. 만화 묶음의 첫 그림을 쓰는 것은 앱이 표지 길로 고른다 `ReaderApp.fileCovers = BookFiles.WITH_COMICS`: KOReader·네오리더·이지뷰어·채리뷰어·우주(뒤에 Librera·Perfect Viewer 도), 새 앱은 기본 `BOOKS`(EPUB·그림 폴더)): 설정 › 독서 › `만화 표지(CBR·CB7) 압축 해제용 도구` 에서 받는다. 받을 파일은 이 저장소 릴리스 `libarchive-1.1.7`(시험판·최신 아님, 앱 업데이트의 `releases/latest` 는 그대로 v1.6.x)의 `libarchive-jni-<abi>.so.gz`, 크기·SHA-256(gzip 과 푼 .so 둘 다)은 코드에 박고 Maven Central AAR 의 SHA-1 으로 출처를 확인했다(`tools/libarchive/make-assets.sh`, 같은 입력이면 같은 파일). 앱이 64비트로 돌면 arm64, 32비트면 armv7(`Process.is64Bit`). 받은 .so 는 기기 보호 저장소 `files/addons/` 에 읽기 전용으로 두고, 불러올 때마다(앱이 뜬 뒤 한 번) SHA-256 을 다시 본다. 따로 떨어진 프로세스 대신 풀기 전에 `files/addons/archive_working` 에 그 파일(경로·수정 시각·길이)을 적고 끝나면 지워, 풀다가 앱이 죽으면 다음에 `archive_bad` 로 옮겨 다시 열지 않는다(홈이 계속 죽지 않게. 시스템이 메모리 때문에 앱을 죽여도 같이 기억되므로, 다시 받으면 이 기억을 지운다). 첫 그림은 한 번 훑으며 지금까지 가장 앞 이름보다 앞인 그림만 읽는다(묶음 순서가 이름 순이 아니어도 이름 순 첫 그림). 압축 만화는 화면 스레드에서 풀지 않고(그릴 때는 뒤로 넘긴다), `WITH_COMICS.has` 는 열어 보지 않고 받았으면 참(이지뷰어·우주 화면 자르기를 건너뛴다). 받으면 표지 없는 읽고 있는 책들을 뒤에서 채운다. APK 는 +25KB(Java 부분·받기). 시험(에뮬레이터 `CremaPebble_A11`): 받기 전 KOReader 로 연 CBR(묶음 순서 010·001·002)·CB7(솔리드)은 빈 표지 → `받기 (1.1MB)` 로 GitHub 에서 받아 `받음` → 홈에 돌아가기 전에 두 책 표지가 이름 순 첫 그림(주황·청록)으로 → 받은 뒤 연 CBR 은 KOReader 가 앞에 있는 동안 표지 → 릴리스 빌드(R8)에서도 CB7 표지 → `지우기` 로 `받기`. 앱마다(같은 날, 각 에뮬레이터에서 설정으로 받은 뒤, 첫 그림을 색으로 구별한 RAR4·솔리드 7z): 이지뷰어(`CremaPebble_A11_Play`) CBR·CB7 모두 최근문서에서 열어 들어오고 첫 그림이 표지(이지뷰어는 CB7 을 글자 파일로 열고 목록 그림도 깨진 글자다. 받기 전에는 그 그림을 잘라 올 수 있다 **(미확인)**). 우주(같은 에뮬) CBR 은 다른 길로 열어도 들어와 표지, CB7 은 보기 의도를 받지만(`application/octet-stream`) 빈 화면으로 열지 못한다. 네오리더(`Poke3Dpi350_A10`) CBR 은 처음 열 때 바로 들어와 표지, CB7 은 `This format is not supported`. KOReader 는 위와 같다(CB7 은 MuPDF 로 고르면). 앱이 멈춘 기록 없음. 표지 길을 앱이 고르게 바꾼 뒤(같은 날, `ReaderApp.fileCovers`) 다시: KOReader(`CremaPebble_A11`) CBZ 는 받기 전에도 첫 그림, CBR·CB7 은 받기 전 빈 표지(제목) → 설정에서 받으면 홈에 돌아가기 전에 첫 그림, EPUB 은 책 정보 표지. 네오리더(`Poke3Dpi350_A10`) CBZ 첫 그림, CBR 은 받기 전 빈 표지 → 받은 뒤 첫 그림(묶음 순서 002·001 이어도 001). 이지뷰어(`CremaPebble_A11_Play`) 받기 전 CBZ 는 첫 그림, CBR 은 목록 그림을 잘라(101×121), CB7 은 깨진 글자 목록 그림을 잘라 붙인다(위 **(미확인)** 을 확인). 우주 받기 전 CBR 은 우주가 만든 표지 그림(300×450, 첫 쪽). 받은 뒤 새로 연 이지뷰어 CB7·우주 CBR 은 첫 그림(600×900). **받기 전에 잘라 둔 표지는 받은 뒤에도 그대로**다(표지가 있는 책은 다시 꺼내지 않는다). 홈은 뒤에서 표지가 생겨도 책 목록이 그대로면 다시 그리지 않아 받은 뒤 빈 표지가 남던 것을 고쳤다(책마다 표지가 있는지를 비교 값에). 자동 추가 순서(우주·BookFusion·이지뷰어 한 바퀴, `koreader`·`moonreader`·`easyview2`·`kohome`·`moonsearch`)는 바꾸기 전 빌드와 같은 상태에서 같았다(이지뷰어의 진행률 -1 알림 한 줄은 같은 빌드 두 바퀴에서도 오가는 때 차이).
  - KOReader 표지 캐시(커버 브라우저 `plugins/coverbrowser.koplugin/bookinfomanager.lua`): `koreader/settings/bookinfo_cache.sqlite3`(WAL 모드라 최근 것은 `-wal` 에 있다) 표 `bookinfo` 의 `directory`(끝에 `/`)·`filename` 줄에 `has_cover='Y'`, `cover_w`·`cover_h`, `cover_bb_type`(0 BB4·1 BB8·2 BB8A·3 RGB16·4 RGB24·5 RGB32(바이트 순서 R·G·B·A)), `cover_bb_stride`, `cover_bb_data`(그 픽셀을 zstd 로 압축, `28 B5 2F FD` 로 시작). KOReader 가 그 파일을 표지 칸에 그릴 때 만들고, 칸보다 큰 표지가 필요하면 다시 만든다(`isCachedCoverInvalid`). 파일 목록 기본 보기가 표지 있는 상세 목록(`list_image_meta`), 최근 내역·컬렉션은 모자이크라 기본 설정에서도 쌓인다. 에뮬레이터(1072×1456): CBZ·CBR(직접 만든 압축 없는 RAR4) 모두 들어왔고 zstd 로 풀어 원래 색이 나왔다. 크기는 상세 목록 79×118, 모자이크(3×3) 257×386(홈 큰 표지는 약 287px 폭), `cover_sizetag` 는 그린 원래 크기 971×1456. 이 길이면 PDF·DJVU·MOBI 등 KOReader 가 표지를 그리는 모든 형식이 되지만, 안드로이드에는 zstd 를 푸는 공개 API 가 없다. 순수 Java 의 aircompressor 0.27(+25KB)은 `sun.misc.Unsafe.ARRAY_BYTE_BASE_OFFSET` 이 없어 안드로이드 11 에서 `NoSuchFieldError` 로 멈췄다. zstd-jni 는 기기 종류마다 네이티브 라이브러리가 든다. 쓰려면 zstd 푸는 코드를 직접 써야 한다.
- 권한 없이 알아내는 길(조사만, 2026-10-18): koreader 폴더만 폴더 고르기로 허락받고 KOReader 의 '책 메타데이터 위치'를 koreader 폴더로 바꾸면 history·`.sdr` 은 읽히지만 책 파일(접근 시각·표지)은 못 본다. KOReader 플러그인(`koreader/plugins/*.koplugin`)이 열기·닫기 때 방송을 보내게 할 수 있으나 사용자가 압축을 그 폴더에 풀어 설치해야 한다. 진행률 동기화(KOSync) 서버를 흉내 내면 책 경로가 오지 않는다. 그래서 '모든 파일 액세스'로 정했다.

### 이지뷰어·채리뷰어 `com.ezne.easyview.free`·`.n`·`.pro` (2026-10-21, 에뮬레이터 `CremaPebble_A11_Play`(안드로이드 11), 이지뷰어 26.10.20(`.free`), **지원**(채리뷰어는 미확인))

Cherie Soft(원스토어 개발사 이름 cherie.papa.soft)의 내 파일 리더(EPUB·TXT·PDF·만화 압축 파일·MOBI 등, 서점 없음). 패키지 셋이 같은 코드다: Play 의 `이지뷰어-TTS,만화,…` `com.ezne.easyview.n`(이 에뮬레이터와 호환되지 않는다고 나와 받지 못함)·`이지뷰어-만화,소설,…` `com.ezne.easyview.free`, 유료판 채리뷰어(`CherieViewer`, Play ₩5,000) `com.ezne.easyview.pro`. 원스토어의 이지뷰어(`.n`)·채리뷰어(`.pro`, 10,890원)도 Play 와 같은 패키지다(원스토어 앱 페이지의 `packageNm`). 무료판의 권한 안내 그림에도 `채리뷰어` 가 찍혀 있고, 두 판의 Play 업데이트 날짜가 같다(2026-10-20).
- **코드**(`.free` 를 jadx 로): 앱 클래스 `com.ezne.easyview.MyApp`, 화면도 `com.ezne.easyview.` 아래(리소스 클래스만 `com.ezne.easyview.free.R`). 유료 기능은 실행 중에 정한다: 리소스 `APP_PERM_PRO` 가 참이거나 패키지 이름이 `.pro` 로 끝나면 동기화·제한 없음·광고 없음(`x.F9`). 문의 메일 제목에 `.n` 판이면 `.N` 을 붙이는 것 말고는 패키지로 갈리는 곳이 없다. 그래서 채리뷰어도 같은 화면·요소 이름일 것으로 본다.
- 읽는 화면 위 줄 제목(`TEzViewBase.W`)은 늘 파일 경로에서 만든다: 파일 이름(설정 `View.Title.FileName.NoPath`·`NoExt` 로 경로·확장자 빼기) + EPUB 은 `#장 번호` 와 줄바꿈 뒤 목차 제목. 책 정보의 제목을 쓰는 설정은 없다. 목록 칸의 저자 줄은 문자열 `item_book_author`(`저자:`·`Author:`·`作者:`·`作者：`).

- **화면**: 액티비티는 `com.ezne.easyview.actMain`(파일 목록. 폴더·최근문서·즐겨찾기·책갈피 탭이 모두 이 안, 탭은 옆으로 넘기는 쪽이라 화면 밖 탭의 칸도 트리에 남는다)·`actViewText`(EPUB·TXT)·`actViewImage`(PDF·만화)·`actOption`(보기설정) 등. 패키지가 `.free` 인데도 클래스는 `com.ezne.easyview.` 아래(패키지 이름으로 바뀌지 않는다). 채리뷰어는 받아 보지 못해 `com.ezne.easyview.pro.actMain` 같은 이름도 같이 받는다(문리더 유료판은 이 부분이 달랐다).
- **파일 목록 칸**(목록 보기): 파일 이름 `txtFileName`(`ezview_test1.epub`), 그림 `imgFileIcon`(EPUB 은 표지, TXT 는 첫 쪽 미리 보기, 아래에 파일 종류 띠 `txtFileExt` `EPUB` 가 겹친다), EPUB 책 정보 `txtFileMemo`(`제목\n저자: 홍길동`), 읽은 비율 `txtFilePer`(`23.5%`, 연 적 있는 파일만), 최근문서 탭은 경로 `txtFilePath`(`#휴대폰/Books`)도. 폴더 칸도 같은 이름이다(`txtFileExt` `FOLDER`). 격자 보기는 그림과 파일 이름뿐. 칸을 누르면 `TYPE_VIEW_CLICKED` 가 오고 바로 읽는 화면이 열린다. 오른쪽 아래 ▶(`btnMainFileOpen_Last`)는 마지막 파일을 연다.
- **읽는 화면**: 본문은 그림(`EzViewText`·`EzViewImg`)이라 글자가 드러나지 않는다. 위 상태 줄 `txtFileName_TitleBar`(파일 이름, EPUB 은 `이름.epub#3 3장`), `txtPageInfo_TitleBar`: EPUB `2/5[3/12]`(장 안 쪽/장 쪽 수[장/전체 장]), TXT `6/101`, PDF `2/5`, 만화 `3/8`. 메뉴(가운데 누름)의 제목 `txtFileName` 도 파일 이름이다. 처음 열면 '터치영역 보이기' 안내 창이 뜨고, 떠 있는 동안 쪽 넘김 키가 먹지 않는다.
- **Readblio**(`readers/EasyView.kt`): 목록 칸 가운데 책 파일 확장자인 것만 책으로 보고(폴더·그림 빼기), 제목·저자는 `txtFileMemo`, 없으면 파일 이름(확장자 뗌). 눌러도 읽는 화면이 열려야 편 것으로 본다. 진행률은 서재 `txtFilePer` 와 읽는 화면 `txtPageInfo_TitleBar`(EPUB 은 `(장 − 1 + 쪽/장 쪽 수) ÷ 전체 장`. 앱이 보이는 % 와 조금 다르고 서재로 돌아오면 앱의 % 로 바뀐다). 표지는 목록 그림에서 아래 띠를 빼고 자른다(작다, 100px 쯤). 글 파일(TXT 등)은 미리 보기라 자르지 않는다. 보이지 않는 칸(옆 탭)은 읽지 않는다(최근문서 탭은 다시 열 때까지 읽은 비율이 그대로라 덮어쓴다). 최근문서 탭은 같은 파일이 경로 표기(`#휴대폰/Books`·`/sdcard/Books`)마다 따로 오르고 읽은 비율도 따로라 같은 책은 맨 위 칸만 읽는다.
- **파일로 책 맞추기**(2026-10-21): 읽는 화면·메뉴 › 도서정보·▶ 확인 창 어디에도 책 제목은 없고 파일 이름(·경로)뿐이다. 그래서 서재에서 책을 펼 때 칸의 위치 + 파일 이름을 실제 경로로 바꿔 책의 파일(DB `book_file`, KOReader·네오리더와 같은 표)로 적고, 읽는 화면 위 줄의 파일 이름으로 그 책을 찾는다(`BookShelf.idsByFileName`, 확장자를 숨기는 설정도 이름만 같으면). 첫 화면 위 `+` 는 서버 등록(FTP·SFTP·SMB·WebDAV·드롭박스·구글 드라이브·원드라이브)이고 경로 줄은 그 이름(`#macftp` · `novels`)이다. 원격 파일은 열 때 받아 두는데, 받는 곳은 이지뷰어 설정 › 네트워크 및 파일 캐시 › 다운로드 경로(`App.Cache.Down.Path`): 시스템 설정(처음 값)은 이지뷰어 전용 캐시(`getCacheDir()/ezview/ftp/…`)라 읽을 수 없고, 휴대폰·SD카드면 그 저장소의 `easyview/down/<서버 번호>/<원격 폴더>/<파일>`(이름이 50자를 넘으면 줄인다, `u51.Z(…, 3)`·`xq4`). 그래서 위치를 모르는 칸은 책 파일 읽기가 켜져 있으면 `easyview/down/<서버 번호>/` 아래에서 칸의 원격 경로(`novels/a.epub`)가 맞는 받은 파일을 찾고(하나뿐일 때)(서재에서 누를 때 아직 받기 전이면 읽는 화면에서 처음 볼 때 다시), 원격 칸(`#서버/…`, 이지뷰어의 저장소 이름이 아닌 곳)은 위치(서버 이름)·이름 → 책도 따로 적어 두어 받은 파일을 못 찾아도, 나중에 찾아도 같은 책으로 본다(같은 제목의 로컬 파일 책과는 섞지 않는다, 2026-10-24). 그 밖에 위치를 모르는 칸은 이 앱에서 마지막으로 편 파일(위치·이름)만 기억해, 서재 칸끼리는 위치·이름이 모두 같을 때, 읽는 화면에서는 서재에서 막 편 직후에만 그 책으로 본다. 받은 파일은 기본 3일 뒤 지워지므로(설정 › 다운로드 파일) 그 뒤 홈에서 누르면 앱을 연다(표지는 남는다). 원격 칸은 받기 전에는 책 정보(`txtFileMemo`)가 없고 그림도 파일 종류 아이콘이다(받은 뒤에는 책 정보·표지가 보인다). 시험: Mac 의 FTP 서버(pyftpdlib, 에뮬에서 `10.0.2.2:2121`)를 등록하고 다운로드 경로를 휴대폰으로 → 연 책의 파일이 `/storage/emulated/0/easyview/down/1792587018447/novels/ftp_book.epub` 로 적히고 EPUB 표지, 홈에서 누르면 받아 둔 파일이 읽던 쪽으로 열림(다시 받지 않음). 책은 서재에서 칸을 눌러 열 때와 ▶·다음 파일의 열기 확인 창으로 위치를 알 때 넣는다(2026-10-22 정함. 다른 앱으로 처음 연 파일도 알아보려고 저장소를 뒤져 같은 이름의 파일을 찾거나, 서재 칸의 마지막으로 연 때 `txtButtonMenu_ReadDate` 로 나중에 맞추는 방법을 만들어 시험했으나 짐작이 끼고 복잡해 뺐다). 다른 앱으로 연 파일은 넣지 않고 그때부터 책 모름(앞 책에 붙이지 않는다). ▶(마지막 파일)·마지막 쪽의 다음 파일은 열기 전 확인 창(`chkOpenFirstPage` 가 있는 창)에 파일 이름 `txtFileName`·위치 `txtFilePath` 가 보여, 그 창이 뜰 때·`확인`을 누를 때 기억해 두고 그 뒤 처음 보는 그 이름의 파일에 한 번만 써서(창을 본 뒤 30초 안에 열린 읽는 화면만) 그 파일로 넣은 책을 찾고, 없으면 서재에서 연 것처럼 넣는다. 홈에서 바로 연 파일은 서재에서 누른 칸처럼 본다(`HomeSignals.fileOpened`: 그 파일 이름이 읽는 화면에 보이면 그 책. 홈에서 열 때 이지뷰어는 같은 읽는 화면 알림을 두 번 보내, 두 번째 알림에 기억을 지우지 않는다). **그림 폴더**: 이지뷰어는 그림 파일(`P02.jpg`)을 열면 그 폴더의 그림을 차례로 보이고(`2/3`), 위 줄에는 지금 그림 이름(`p02.jpg`)만 보인다. 폴더 칸을 열 수는 없고, 폴더를 `file://` 로 넘기면 엉뚱한 파일이 열린다. 그래서 그림 칸을 누르면 그 폴더를 한 권으로 넣는다(제목은 폴더 이름, 표지는 첫 그림(이름 순, 숫자는 크기 순) `BookFiles.BOOKS`, 책의 파일은 마지막으로 본 그림이라 홈에서 그 그림부터 연다. 같은 폴더의 그림이면 같은 책 `BookShelf.idByFolder`, 쪽을 넘겨 그림 이름이 바뀌어도 그 폴더의 그림이면 같은 책). 어느 폴더인지 모르는 그림 칸은 책으로 보지 않는다. 원칙은 확인한 것만 쓰고 짐작하지 않는다(모르면 책 모름, 다른 책에 붙이지 않는다): 읽는 화면의 파일 이름으로는 서재에서 눌러 이 읽는 화면을 연 책(그 책을 읽는 화면이 열릴 무렵에 폈을 때)과 확인 창의 파일로 넣은 책만 그 책으로 보고, 같은 이름의 책이 한 권뿐이어도 확인 없이 그 책으로 보지 않는다. 폴더가 다르면 이름·제목이 같아도 다른 책이다(`만화A/01.zip`·`만화B/01.zip`, 2026-10-21 정함): 이지뷰어 책은 제목이 아니라 파일로 찾고(실제 경로로 넣은 책, 없으면 제목이 같고 파일이 적히지 않은 책. `fileBookId`), 나간 책도 그 책만 되살리고, 서재 칸의 진행률·표지도 그 칸의 파일의 책에 붙인다. 위치를 모르는 파일(원격 등)은 서재 칸끼리, 그리고 ▶ 확인 창의 위치(`#macftp/novels`)와 서재에서 마지막으로 편 칸이 위치·이름이 모두 같을 때만 같은 책으로 본다. 한 읽는 화면에서 같은 파일을 보는 동안은 처음 정한 대로 둔다. 경로는 대소문자를 무시하고 비교한다. 서재에서 누른 칸은 읽는 화면에 그 파일 이름이 보일 때 편 것으로 본다(열린 뒤 5초 넘게 파일 이름이 한 번도 보이지 않으면, 곧 위 줄·파일명을 끈 설정이면 누른 칸으로. 칸 안의 작은 버튼을 누른 뒤 2분 안에 다른 앱으로 다른 파일을 열면 그 칸의 책으로 잘못 들어갔다. 목록이 바뀌는 중에 읽힌 칸은 제목·폴더·파일 이름이 다른 칸과 섞이기도 했다). 시험(에뮬, 2026-10-21): 서재에서 연 `ComicA/01.zip`·`ComicB/01.zip`·`ComicC/01.zip` 이 각각 따로 들어오고 경로·진행률·표지(빨강·파랑)도 따로, 다른 앱으로 연 `ComicA/01.zip`(넣은 책)·`ComicC/01.zip`(넣기 전)은 책 모름(진행률을 어느 책에도 적지 않음), ▶ 로 다시 연 `ComicA` 는 A 로 알아봐 맨 앞으로. 시험(에뮬, 2026-10-22): 그림 폴더 `Manga/원피스 1권` 의 `P02.jpg` 를 누르면 `원피스 1권` 한 권(표지는 p01 원본 600×900), 쪽을 넘기면 책의 파일이 p03 으로, 홈에서 누르면 p03 부터 열려 그 책으로, 다른 앱으로 연 `NewPlay/new_play.epub`(책 모름)을 ▶ 로 다시 열면 책 정보(`새로 이어 본 책`·홍길동)로 들어옴. 책 파일 읽기를 끄고 서재에서 연 원격 `#macftp/novels/Ftp_Book5.epub`(경로 모름)을 ▶ 로 다시 열면 그 책으로(책 모름을 적지 않음). 위치 표기: 최근문서 칸 `txtFilePath`(`#휴대폰/Books`, 다른 앱이 연 파일은 `/sdcard/Download`), 폴더 탭 위 경로 줄 `txtPath`(`#휴대폰` · `Books`, 실제 경로로 들어간 폴더는 맨 앞 `/` 없이 `sdcard` · `Download`). 이지뷰어 안에서 경로는 `#SD`(내부 저장소, 보일 때 `#` + 문자열 `storage_internal` `휴대폰`), `#EXT_SD_<카드 번호>`(`#USB_1234-5678`), `#EXT_SD`(`#` + `storage_usb` `USB메모리`), 사용자가 더한 장치는 그 이름(`ye` 의 경로 표시 함수). 실제 경로를 알면 홈에서 책을 누를 때 그 파일을 `actMain` 으로 바로 열고(`file://` 보기를 받는다, 읽던 쪽으로), 책 파일 읽기가 켜져 있으면 EPUB 에서 표지를 꺼내 쓴다(화면에서 자른 작은 표지를 두지 않는다). 예전에 넣은 책은 서재에서 한 번 다시 펴야 파일이 적힌다. 시험(에뮬레이터): 폴더 탭(`#휴대폰/Books`)·최근문서(`/sdcard/Download`)에서 연 책의 경로가 `/storage/emulated/0/…` 로 적힘, 읽는 화면의 파일 이름으로 그 책을 알아봐 진행률, 처음 보는 파일은 책 모름(넣지 않음·앞 책 진행률 그대로), 홈에서 누르면 그 파일이 열려 열린 때부터 그 책, EPUB 표지(600×900 원본).
- **제목·표지 바로잡기**(2026-10-21): 칸의 제목은 보기 방식·받기 전후로 파일 이름이기도 책 정보이기도 해서, 서재에서 펼 때 제목으로 못 찾으면 같은 파일(실제 경로, 모르면 파일 이름)로 넣은 책으로 본다(같은 책이 두 번 들어가지 않게). 파일 이름이 제목인 책은 칸에 책 정보가 보이면 그 제목·저자로, 책 파일 읽기가 켜져 있고 파일이 EPUB 이면 책 정보로 바꾼다(앱이 보인 제목은 `seen_title` 로 남아 서재 칸과 계속 맞는다. `seen_title` 은 넣을 때부터 제목과 같아서 둘이 다르면 사용자가 고친 제목으로 보고 그대로 둔다). 이지뷰어는 그림이 없는 파일(만들기 전·받기 전)에 파일 종류 아이콘(`ic_file_ebook`·`ic_file_pdf`·`ic_file_zip`·`ic_file_txt` 등. 흰 모양을 회색으로 칠함)을 그리는데, 표지는 한 번 붙으면 다시 찍지 않으므로 자른 그림이 이 아이콘 모양이면 버린다(이지뷰어 리소스의 아이콘을 그려 불투명한 곳의 모양과, 자른 그림에서 바탕과 밝기가 40 넘게 다른 곳의 모양을 24×24 칸으로 줄여 겹침(IoU) 0.7 이상·가로세로 비 20% 안이면 아이콘. 에뮬 화면으로 잰 값: 아이콘 0.89, EPUB 표지·만화·PDF 첫 쪽·TXT 미리 보기 0.33 아래). 시험: 받기 전 FTP 책을 펴도 아이콘은 표지로 붙지 않고, 다시 서재를 보면 진짜 표지가 잘림, 파일 이름으로 넣은 원격 책을 받은 뒤 다시 펴면 같은 책으로 맞춰 제목·저자가 바뀜(중복 없음).
- **이지뷰어 설정의 영향**: 목록 › 폴더/파일명 처리 › `첫글자를 대문자로`(`File.Name.Type`)는 목록의 파일·폴더 이름을 첫 글자만 대문자, 나머지는 소문자로 보인다(`DCIM` → `Dcim`, `CaseTest.epub` → `Casetest.epub`. 위 경로 줄의 폴더 이름과 읽는 화면 위 줄은 그대로) → 파일 이름은 대소문자를 무시하고 맞추고, 책 파일 읽기가 켜져 있으면 실제 경로를 조각마다 폴더 목록에서 찾아 실제 대소문자로 적는다(공유 저장소는 대소문자를 가리지 않아 보이는 대로도 열리지만 다른 앱이 적은 같은 파일의 경로와 맞게). 시험(에뮬): `MyBooks/CaseTest.epub` 이 `Casetest.epub` 로 보여도 `/storage/emulated/0/MyBooks/CaseTest.epub` 로 적히고 EPUB 표지·홈에서 열기(그때 함께 시험한 다른 앱이 소문자 경로로 연 것은 이제 넣지 않는다). 읽는 화면 위 줄(시간/파일 정보바 › 설정): 표시 끄기·파일명 항목 끄기면 파일 이름을 못 읽어 서재에서 편 책에 진행률을 적던 예전 방식으로, 쪽 항목 끄기면 읽는 화면 진행률이 없다(서재로 돌아오면 앱의 % 로). 확장자 숨김(`View.Title.FileName.NoExt`)·경로 숨김은 이름만 같으면 맞춘다. 위 줄을 아래로 옮겨도 요소 이름이 같다. 처음/마지막 쪽에서 `파일 열기`(다음 파일)로 넘어가면 위 줄 파일 이름이 바뀌어 그 책으로 바꿔 센다.

### Readest `com.bilingify.readest` (2026-10-22, 에뮬레이터 `CremaPebble_A11_Play`(안드로이드 11) · WebView 155, GitHub 릴리스 v0.12.16 arm64, **지원**)

Bilingify 의 오픈소스 리더(https://github.com/readest/readest, Tauri). 내 파일(EPUB·PDF·MOBI·AZW3·FB2·CBZ·TXT 등)을 가져와 앱 데이터에 복사해 둔다. 로그인하면 클라우드로 서재를 맞춘다(로그인 없이 시험).

- **화면**: 액티비티가 `com.bilingify.readest.MainActivity`(singleTask) **하나뿐**이고 서재·읽는 화면이 모두 그 안의 웹 화면 하나다(Next.js 경로만 바뀐다). 그래서 사용 기록으로는 가를 수 없다. 웹 화면의 HTML id 가 요소 이름으로 나오되(앞에 패키지 없음) 안드로이드 요소 이름 찾기(`findAccessibilityNodeInfosByViewId`)로는 찾을 수 없어 훑어야 한다. 접근성 트리는 처음 요청받은 뒤 조금 늦게 채워진다.
- **서재**(격자·목록·책장 보기, 격자가 기본): 책 칸이 `role=button` 단추 하나이고 설명이 제목(시리즈로 묶어 보면 `제목 #2`, 묶음(그룹) 칸은 묶음 이름)이다. 단추가 안쪽을 묶어 표지·제목·저자·진행률(`30%`)은 나오지 않는다(서재 칸의 `data-book-hash` 도 나오지 않는다). 칸을 누르면 `TYPE_VIEW_CLICKED`(Button)가 오지만 알림의 글자·설명은 비어 있다. 표지는 요소가 없어 칸 자리로 셈한다: 격자는 칸 폭 그대로 28:41 이 위에 작은 여백(페블 18px)을 두고, 목록은 칸 왼쪽에 위아래 여백을 두고 세로 가운데. 칸을 길게 누르면 아래 메뉴(`열기`·`그룹`·`세부정보`…), `세부정보` 창에 제목·저자·출판사·페이지 수(81) 등(진행률은 없다).
- **읽는 화면**: 늘 있는 요소 `gridcell-<책 해시 32자리>-<번호>`(책 칸, 병렬 읽기면 여럿)·`foliate-view-<해시>-<번호>`(본문)·`titlebar-close`(책 닫기, 머리 막대가 숨어 있어도 있다). 해시는 Readest 가 책 파일로 매기는 고정 값(데이터 폴더 이름, `statistics.db` 의 `md5` 와 같다).
  - 제목: 머리 막대의 제목은 폭이 640 CSS px 미만이면(페블 572dp) CSS 로 숨어 나오지 않는다. 목차 창(`NavigationView`)을 열면 맨 위에 표지 단추(`책 표지 보기`) 다음 글자로 제목·저자.
  - 진행률: 화면 아래 쪽 표시(`24 / 81`·남은 쪽·시계·배터리)는 감싼 줄이 `aria-hidden` 이다. 바깥 묶음의 설명 `On 24 of 81 page` 는 `role=presentation` 에 달려 Chrome 이 버린다(Readest #4418 에서 `tabIndex` 를 지운 뒤로 보인다. 그 전에는 초점을 받을 수 있어 설명이 남았을 것, 미확인). 어떤 설정을 켜도 드러나지 않는다. `읽기 진행 상황` 창을 열면 쪽 칸 `3 / 81`(EditText)·`4%`. 늘 있는 것은 화면 읽기용 알림 `3 페이지`(`sr-only` `aria-live`)와 앞뒤 쪽 단추 설명 `이전 페이지, 3 페이지` 뿐(전체 쪽 없음).
  - 본문 문단이 접근성 요소로 나온다(`foliate-view-…` 안).
- **링크**: `readest://book/<해시>` 를 `MainActivity` 로 보내면 그 책을 이어 읽던 쪽에서 연다(Readest 를 끈 상태에서도. 위젯이 쓰는 것). 매니페스트의 `readest` 링크 받기는 `auth-callback` 뿐이라 화면 이름을 정해서 보낸다. 책 파일 열기(`ACTION_VIEW`)는 `content://` 만 받는다(`file://` 는 asset scope 로 막힘): 처음 보는 파일은 서재에 넣고(기본 `파일 열 때 자동 가져오기`) 바로 읽는 화면, 이미 넣은 파일은 같은 책을 이어서 연다.
- **데이터 폴더**: 기본 `/data/user/0/com.bilingify.readest/Readest`(다른 앱은 읽을 수 없다). 서재 ≡ › `고급 설정` › `데이터 위치 변경` 에서 `/sdcard/0`·`/sdcard/0/Books`·`/sdcard/0/Documents`·`/sdcard/0/Download`·SD 카드·직접 고른 폴더 아래 `Readest` 로 옮긴다(Readest 가 모든 파일 관리 허용을 묻는다). 책을 연 뒤 옮기면 `File statistics.db failed to copy` 로 실패했고, Readest 를 다시 띄운 직후에 옮기면 됐다. 옮긴 뒤:
  - `Readest/Books/library.json`: 책마다 `hash`·`title`·`author`·`pageCount`·`progress` `[지금 쪽, 전체 쪽]`·`updatedAt`·`deletedAt`. 책을 닫을 때 쓴다.
  - `Readest/Books/<해시>/config.json`: 그 책의 `progress`·`location`(CFI). 쪽을 넘길 때마다 1초쯤 뒤에 쓴다. 같은 폴더에 `cover.png`·`nav.json`·책 파일(`<제목>.epub`).
  - `Readest/statistics.db`(SQLite, WAL): KOReader 통계와 같은 꼴(`book`·`page_stat_data` 쪽마다 읽은 때·시간). 쓰지 않는다.
  - Readest 의 진행률 % 는 반올림(24/81 → 30%, 3/81 → 4%).
- **Readblio**(`readers/Readest.kt`): 읽는 화면은 `titlebar-close`·`gridcell-…` 가 있을 때(`MainActivity#reader`), 책은 해시로 가른다. 처음 보는 해시는 데이터 폴더의 제목 → 서재에서 누른 칸 → 목차 창 순으로 알고, 그 해시를 그 책에 적어 둔다. 진행률·저자·표지는 데이터 폴더에서(옮겼고 책 파일 읽기를 켰을 때), 아니면 화면으로(진행 창, 그 뒤 쪽 안내 ÷ 기억한 전체 쪽, 서재 칸 자리를 잘라 표지). 홈에서 누르면 `readest://book/<해시>`.
- 시험(`CremaPebble_A11_Play` 복제본):
  - 데이터를 옮기고 책 파일 읽기를 켜고: 서재(목록 보기) 칸을 눌러 열면 `페블 시험 책 : 이지뷰어 편`·홍길동·30% 와 `cover.png` 표지로 새 책, 쪽을 넘기면 31%. 홈에서 `Readest ›` 를 누르니 Readest 가 서재를 잠깐 보인 뒤 그 책 25/81 쪽을 열었다. 서재를 거치지 않고 파일로 연 책(`다섯 번째 시험 책`)도 데이터의 제목·저자(허준)·표지로 바로 들어왔다.
  - 책 파일 읽기를 끄고(화면만): 파일로 연 처음 보는 책은 책 모름 → 목차 창을 여니 `두 번째 시험 책`·김철수가 읽는 화면이 열린 때부터 그 책으로 → 진행 창 `4 / 81` 에서 5% → 창을 닫고 쪽만 넘기니 `7 / 81` 에서 9%. 서재 목록 보기·격자 보기 칸에서 자른 표지가 깨끗했다(격자 317×462).
  - 2026-10-22 추가 시험: 모르는 책 K → 아는 책 A → 다시 K 를 열면 K 를 연 때 편 책 기록에 '책 모름'이 다시 적혀 K 의 시간이 A 에 붙지 않았다. Readest 메타데이터 편집으로 제목을 `Renamed Fifth` 로 바꾼 책을 열어도 같은 책(해시)으로 맨 앞에 올라갔다(새 책 없음). 영어(Readest 설정 › 언어)에서도 `Page 7`·`Previous Page, Page 7`·목차 창으로 제목·저자·진행률이 들어왔다. 가로 화면(두 쪽 펼침)은 위 막대에 제목이 보이고 아래 줄에 `9 / 81` 이 늘 나오며 그대로 읽혔다. 데이터를 못 찾을 때(폴더 이름을 잠깐 바꿈) 약 3분 동안 홈으로 10번 돌아와도 알려진 자리 확인 3번(1분 간격)·저장소 훑기 1번, 되돌리면 다음 확인에서 찾았다.
  - 책장(≡ 옆 보기 메뉴의 `책장` › `최근 읽은 책` 켬): 서재 위에 캐러셀 줄이 생겨 같은 책 칸이 두 번 보인다. 찍은 뒤 다시 볼 때 제목마다 칸 하나만 맞춰 보아 표지를 자르지 못했던 것을 고쳤다(Readest 만: 그 제목의 칸 가운데 하나와 같으면 자른다. 서비스 공통 확인은 그대로 두고 `ReaderApp.coverStill` 로 뺐다). 캐러셀 칸을 누르면 클릭 알림이 오지 않는다(격자 칸은 온다).
  - 서재 위에 뜬 설정 창(책장 편집)의 스위치를 누르면 알림의 요소가 책 칸이 아니라 누른 자리로 맞췄더니 그 뒤에 깔린 칸을 누른 것으로 보았다. 누른 요소와 자리가 똑같은 칸만 칸으로 본다.
  - 병렬 읽기(목차 창 ≡ › `Parallel Read`): 두 책이 나란히 뜨면 Readblio 는 먼저 연 책(트리의 첫 `gridcell-`) 하나만 편 책으로 보고 읽은 시간·진행률을 그 책에 적는다(Readest 는 두 쪽을 같이 넘겼다).

### BookFusion `com.bookfusion.android.reader` (2026-10-23, 에뮬레이터 `CremaPebble_A11_Play`(안드로이드 11) · WebView 155, Play 스토어 2.24.1, **지원**)

- **받기·시험 책**: Play 스토어(무료, 인앱 구매). 처음 열면 `Welcome to BookFusion` 창에서 `Later` 로 계정 없이 쓸 수 있고, 내 EPUB 을 올려 읽는다(`ExternalContentActivity` 가 EPUB·PDF 의 `ACTION_VIEW` 를 받는다. `file://` 은 저장소 권한이 없어 열지 못하고, `content://media/…` 로 보내면 Bookshelf 에 들어가며 바로 열린다). 시험 책은 직접 만든 EPUB 두 권(`퓨전 첫 책`·홍길동, `퓨전 둘째 책, 이야기`·김철수, 표지 그림 포함). 계정 책(동기화·받기)은 계정이 없어 보지 못했다.
- **앱 구조**: 코드가 난독화돼 있다(액티비티·클래스 이름이 `o.getLayoutResId` 같은 다른 라이브러리의 메서드 이름들). 화면: `activities.SplashActivity` → `activities.HomeActivity`(Bookshelf·책 상세·서재 메뉴가 모두 이 안, 일부는 Compose) → 읽는 화면 EPUB `o.getLayoutResId`(조각 `EpubBookFragment`)·PDF `o.writePhotoListTofacebook_common_release`(`PdfBookFragment`), 두 액티비티는 같은 바탕 클래스. 그 밖의 `o.` 액티비티는 업데이트 안내(`o.setExpiresIn`)·로그인(`o.createInstancedefault`)·권한 요청·자격 증명·'Save Article'(`o.getFlushBehavior`)이다. e-ink 모드는 이 시험에서 따로 켜지 않았다.
- **요소 이름**: 리소스 이름도 줄여 대부분 `패키지:id/`(이름 없음)이고, 남은 것은 `title_text_view`·`cover_image_layout`·`action_button`·`tags_chip_group`·`highlight_text_view` 등 몇 개.
- **서재(Bookshelf)**: `You're currently reading` 줄(가로 목록)과 `My bookshelf`(목록·격자 보기, `Date` 정렬). 줄·격자 칸은 안드로이드 뷰: 칸 `ViewGroup`(누를 수 있음) 아래 표지 `cover_image_layout`(그림은 Compose 라 그림 요소 없음)·이름 없는 저자 글자·제목 `title_text_view`, 표지 오른쪽 위 칸(받는 중·올리는 중에만 진행 표시가 들어간다, 코드에서 확인), 줄 칸에는 진행 고리와 `Continue`(진행률 글자는 없다). 목록 보기 칸은 Compose: 누를 수 있는 묶음 아래 표지 자리(안에 그림 요소 하나)·저자·제목 글자, 이름 없음. 서재 어디에도 진행률 글자는 없다. `You're currently reading` 줄의 순서는 읽은 순서가 아니다(둘째 책을 마지막에 읽어도 첫 책이 왼쪽).
- **누름 알림**: 줄·격자 칸은 누르면 `TYPE_VIEW_CLICKED`(누른 요소가 칸이라 제목을 읽을 수 있다). Compose(목록 보기 칸·책 상세의 `Read`)는 손가락으로 누르면 알림이 없다. 줄 칸은 바로 읽는 화면을 열고, 격자·목록 칸은 책 상세(Compose: 뒤로·메뉴 단추, 저자·제목(가장 큰 글자)·`Language`·`Format`·`Size`, `Read` 단추(안에 `Button` 요소), 표지 자리)를 먼저 띄운다. `Read` 를 누르면 상세가 먼저 사라지고 조금 뒤 읽는 화면이 뜬다.
- **읽는 화면**: 본문은 웹 화면(`HorizontalScrollView` 안, 쪽마다 문단 글자). 제목은 어디에도 없다(목차 창도 Compose 라 글자가 나오지 않는다). 가운데를 누르면 위에 단추(`Back`·`Search`·`Contents`·`Highlights`·`Settings` 설명), 아래에 듣기 단추·막대·장 이름·`3 pages left`(`Last page`)·진행률 `0.0%`·`14.5%`(이름 없는 글자). 설정(`General`·`Advanced`)에 화면 아래 진행률을 늘 보이게 하는 것은 없었다.
- **책 바로 열기**: 받는 링크는 `bookfusion://auth`(로그인)뿐이고, 읽는 화면은 내보내지 않은 액티비티에 앱 안의 책 객체(Parcelable `book`·`initState`)를 넘겨 연다 → 홈에서는 앱만 연다. 앱을 다시 열면 떠 있던 읽는 화면이 그대로 나온다.
- **Readblio**(`readers/BookFusion.kt`): 읽는 화면은 깔린 판의 매니페스트에서 `singleTop` + `configChanges` 0x1fb4 인 액티비티(`ReaderApp.isViewer`, 이름은 보지 않는다. 예전 판의 읽는 화면 이름도 기억해 두어 업데이트 전에 읽은 시간을 업데이트 뒤에 셀 때 쓴다), 서재는 `HomeActivity`. 줄·격자 칸을 누르면 그 칸(`openOnViewer`), 목록 칸·격자 칸 뒤의 책 상세는 1초마다 기억해(`webBook`, 사라진 상세를 3초 둔다 — `DetailReader`) 그 뒤 읽는 화면이 열리면 그 책. 모른 채 서재에서 넘어오면 '책 모름'(`DetailReader` 의 `clickOnly`). 목록 보기 칸은 읽지 않는다(처음에는 모양으로 읽어 표지를 미리 잘라 두었으나, 책을 열 때 거치는 상세에서 표지·저자를 똑같이 얻어 뺐다). 진행률은 메뉴의 `%` 글자(본문 웹 화면은 훑지 않는다).
  - 에뮬레이터에서 확인: 줄 칸을 눌러 `퓨전 둘째 책, 이야기 · 김철수` 가 새 책으로 들어가고 메뉴로 16%, 서재로 돌아와 표지(줄 칸에서 자름)가 붙었다. 목록 칸 → 책 상세 → `Read` 로 `퓨전 첫 책 · 홍길동` 이 새 책으로(표지는 상세에서 자름), 격자 칸 → 상세 → `Read` 로 둘째 책이 맨 앞으로(`OPENED` 한 번). 상세의 `Read` 를 기억이 지우던 문제(상세가 사라진 뒤 1초 확인에서 지움)를 고친 뒤 확인했다. 목록 칸만 눌러 상세 없이 넘어가는 길은 없다.
- **판마다 바뀌는 이름**(2026-10-23, Uptodown 에서 받은 2.24.0·2.23.15. 서명 인증서가 Play 판과 같은 것(`CN=Peng`, SHA-256 `c533c28c…7b26d307`)을 확인하고 씀): 2.24.0 → 2.24.1 같은 작은 판에서도 `o.` 아래 이름이 **모두** 바뀐다. 읽는 화면(EPUB·PDF)은 2.23.15 `o.startlambda1`·`o.CameraEffectTextures`, 2.24.0 `o.onSuccesslambda10`·`o.getCaption`, 2.24.1 `o.getLayoutResId`·`o.writePhotoListTofacebook_common_release`. 그래서 이름을 적지 않는다. 처음에는 `o.` 아래를 모두 읽는 화면으로 봤다가(로그인·업데이트 안내 같은 다른 `o.` 화면도 들어간다), 매니페스트 속성으로 바꿨다: 세 판 모두 읽는 화면 둘만 `launchMode=singleTop`·`configChanges=0x1fb4`(다른 `o.` 화면은 standard·`0x4b4`·`0x5a0` 이나 없음, `HomeActivity` 는 singleInstance·`0xd80`). `activities.HomeActivity`·`SplashActivity`·`externalcontent.ExternalContentActivity` 와 남은 요소 이름(`title_text_view`·`cover_image_layout` 등 8개)은 세 판이 같다(2.23.15 에는 `server.ServerActivity` 가 없다).
  - 에뮬레이터에서 두 판을 깔아 확인: 2.24.0 은 격자 칸 → 책 상세 → `Read` 로 `퓨전 셋째 책 · 이영희` 가 새 책, 6%. 2.23.15 는 서재에 목록·격자 전환 단추가 없고(격자만) 격자 칸 → 책 상세(2.24.1 과 같은 Compose 화면) → `Read` 로 둘째 책이 맨 앞으로, 8%. 두 판 모두 서비스가 그 판의 읽는 화면 이름을 VIEWER 로 적었다.
  - 매니페스트 속성으로 바꾼 뒤(2026-10-23) 같은 에뮬레이터에서 2.23.15 를 새로 깔고 2.24.0 → 2.24.1 로 덮어 업데이트하며(자동 추가 서비스는 켠 채) 판마다 `You're currently reading` 칸으로 책을 열었다: 세 판 모두 그 판의 읽는 화면(`startlambda1`·`onSuccesslambda10`·`getLayoutResId`)을 읽는 화면으로 적고 `퓨전 첫 책` 을 맨 앞으로, 메뉴의 진행률(6%·8%·10%)을 적었다. 2.24.1 에서 책을 70초 펴 두니 오늘 읽은 시간이 1분 늘었다(사용 기록 쪽도 같은 판단).
- **계정**(2026-10-23, 사용자가 에뮬레이터에서 가입·로그인): 서재 머리에 `Welcome <이름>!`, 계정 없이 올린 책은 계정 서재로 올라간다. 책을 길게 누른 메뉴의 `Remove from Device` 로 기기에서만 지우면("서재에는 남고 다시 받을 수 있다") 받지 않은 책이 된다.
  - 받지 않은 책: 줄·격자 칸 표지에 어두운 막과 오른쪽 위 받기 아이콘(칸의 오른쪽 위 묶음 안 `ImageView`, 누를 수 있음)이 붙고, 목록 보기 칸에는 `Download book` 설명의 단추가 하나 더 붙는다. Readblio 는 줄·격자 칸은 그 묶음에 무엇이 들어 있어 표지를 자르지 않고, 목록 칸은 칸으로 읽지 않는다.
  - 받지 않은 책은 '지금 읽는 책' 줄에서 눌러도 바로 열리지 않고 책 상세가 뜬다(단추 `Download (157KB)`, 표지는 막 없이 깨끗하다). 받으면 같은 자리 단추가 `Read` 로 바뀐다.
  - 확인: 둘째 책(목록에 있음)을 기기에서 지우고 줄 칸 → 상세 → `Download` → `Read` 로 열어 맨 앞으로, 진행률 4%(클라우드에서 맞춘 값). 새로 올린 넷째 책을 기기에서 지우고 격자 칸 → 상세 → `Download` → `Read` 로 열어 새 책 `퓨전 넷째 책 · 박민수`, 표지는 막·아이콘 없는 상세의 표지.

### 우주 `com.inno.woojoo` (2026-10-23, 에뮬레이터 `CremaPebble_A11_Play`(안드로이드 11), 사용자가 받은 APK 1.0.22, **지원**)

- **앱**: 이노스페이스원의 우주(Woojoo, 앱 이름 `우주`). 오픈소스 Librera Reader(`com.foobnix`)를 `com.inno` 로 고친 것(MuPDF 1.11, 서재·설정·`AppProfile` 구조가 같다). 처음 열면 모든 파일 액세스를 묻고, 저장소 `Woojoo/`(`Document` 사용 가이드 PDF·`profile.Woojoo/device.<모델>/app-*.json`·`RecentBooks`)를 만든다.
- **서재** `com.inno.ui2.MainTabs2`: 내 서재 · 전체/즐겨찾기/SD카드 탭, 격자·목록 보기, 쪽 넘김(`1 / 5`). 책 칸 `card_view`(설명 `도서 <저자> <제목> <확장자>`, `FileMetaAdapter`) 안에 `browserItemIcon`·`title1`·`idPercentText`(격자: 읽지 않은 책도 `0%`), 목록 보기는 `title2`(저자)·`browserExt`·`browseDate`·`starIcon`, 진행률은 칸 옆(`card_view` 밖, 읽지 않은 책은 `INVISIBLE` 만). SD카드 탭의 폴더 칸은 `text1`.
- **읽는 화면**: `com.inno.pdf.search.activity.HorizontalViewActivity`(읽기 방식 `readingMode` 2, 기본), 스크롤 방식은 `org.ebookdroid.ui.viewer.VerticalViewActivity`(설정 화면에서 바꾸는 곳은 찾지 못함). 본문은 직접 그린 뷰. 가운데를 누르면(0.25초 뒤) 위에 `책 닫기`·제목 `title`·장 `chapter`, 아래에 `currentPage`·`maxPage`·`pagePercent` `(14%)`. 뒤로 키는 `책 닫기`·`앱 종료` 창. 에뮬레이터에서 PDF 는 가운데를 눌러도 메뉴가 뜨지 않았다.
- **제목**: `HorizontalModeController.getTitle` 은 `BookType.hasTitle`(EPUB·FB2·MOBI·TXT·HTML·DOC 등)이면 우주 DB 의 책 정보 제목, 아니면(PDF·XPS·TIFF·CBZ·CBR·DjVu) 파일 이름(확장자 포함). 서재 칸은 PDF 를 PDF 속 제목(`우주 사용가이드_v3.0`)으로 보이다가 연 뒤에는 파일 이름(`우주 사용가이드.pdf`)으로 보이기도 한다.
- **우주 기록**: `Woojoo/RecentBooks/RecentBooks.json`(`RecentBookUtils`, 최근 10권, 때 순): 책을 불러온 뒤와 `onStop` 에 `{title, author, progress:"14%", file_path, thumb_path(표지 300×450 PNG), time}` 을 적는다(`saveRecentBookInfo`, 제목은 메뉴 제목과 같은 `dc.getTitle()`, 진행률은 `pagePercent` 글자). `profile.Woojoo/device.<모델>/app-Recent.json` 은 연 파일(`internal-storage:/Download/a.epub`)과 때, `app-Progress.json` 은 파일 이름 → 진행 비율 `p`(쪽을 넘길 때마다 다시 쓴다). 읽는 화면의 상태 표시줄(`bottomIndicators`: 시각 `pagesTime`·쪽 `pagesCountIndicator` `13 / 96`·배터리)은 우주 설정 `statusBarPosition` 이 기본 0(없음)이라 보이지 않는다.
- **책 바로 열기**: `com.inno.OpenerActivity` 가 `ACTION_VIEW`(`*/*`·책 형식들)를 받는다. `file://` 경로를 주면 그 책을 읽던 쪽으로 연다. 실행 화면 `MainTabs2` 는 파일 보기를 받지 않는다.
- **Readblio**(`readers/Woojoo.kt`): 서재 칸·메뉴·우주 기록(`Woojoo.dataBook`, 책 파일 읽기). 홈에서는 파일을 아는 책을 `OpenerActivity` 로(`Woojoo.open`).
  - 에뮬레이터에서 확인: 목록 보기에서 칸을 눌러 `우주 시험 둘 · 라마바` 가 새 책으로, 진행률 1%(우주 기록)·파일 경로가 붙고 EPUB 표지, 메뉴로 14%. 홈에서 그 책을 누르면 읽던 13쪽으로 바로 열렸다. `OpenerActivity` 로 연 `우주 시험 하나` 는 메뉴 없이 우주 기록으로 맨 앞에 오고 파일이 붙었다. PDF 칸을 누르면 '책 모름' 뒤 우주 기록으로 `우주 사용가이드`(파일 포함)가 들어왔다.
  - 메뉴 없이 PDF 쪽을 넘기면 진행률이 13% → 21% 로 `app-Progress.json`(0.214)을 따라갔고, 표지가 없던 PDF 책에 우주 기록의 표지 그림이 붙었다.
  - 앞 책의 읽는 화면이 남은 채(홈으로 나와) 다른 책을 `OpenerActivity` 로 열면 우주가 네이티브로 죽었다(SIGBUS, `MuPdfDocument.getMeta`, 두 번). 만든 EPUB(한 장에 문단 400개)을 열 때도 MuPDF 가 죽었다(스택 넘침). 둘 다 우주 쪽 문제로 보고, 실기기는 확인하지 못했다.

### 부커스 2.0.0 `com.bookers.ebook` (2026-10-24, 갤럭시 A23 안드로이드 14, Play 2.0.0 versionCode 205, 법원도서관 계정, **지원**)

1.x 와 패키지만 같은 새 앱이다. 액티비티가 `com.bookers.app.MainActivity` 하나(매니페스트에 그 하나뿐)이고, 화면은 `FrameLayout` 안에 Compose 자리(`E0.v0`, 난독화 이름)와 웹 화면이 겹쳐 있다.

- **홈·내 서재·책 상세**: 웹 화면(`View #root` 아래, 요소 이름 없이 글자·설명만). 단추는 안의 글자를 한 줄로 합쳐 내놓는다(아이 요소 없음). 아래 탭 `홈`·`내 서재`·`독서라운지`·`설정`, 내 서재 탭 `읽고 싶은 책`·`다운로드`·`독서감상문`·`독서노트`·`독서기록`.
  - 격자 보기 칸: 단추 하나 `(접근성)직장 노예 D-14 0% (접근성)직장 노예 김형준 43`(표지 그림 설명 · 반납 · 진행률 · 제목 · 저자 · 읽는 사람 수. 반납 `D-14` 는 처음 그린 뒤 조금 있다 붙는다).
  - 리스트 보기 칸: 묶음 아래 표지 단추 `D-14 3%`(표지와 진행 막대를 품는다) · 제목 · 저자 · 출판사 글자 · `더보기` · 읽는 사람 수 · `독서 감상문 쓰기`·`독서토론 가기`. 서비스가 보는 트리는 uiautomator 와 같은 모양이었다.
  - 칸 단추를 누르면 `TYPE_VIEW_CLICKED`(`android.widget.Button`, 알림 글자는 비었고 누른 요소의 글자로 안다), 받은 책이면 바로 읽는 화면이 뜬다.
  - 표지: 칸 단추 위쪽, 폭의 8% 아래부터 폭의 1.47 배 높이(격자·리스트 모두. 1080px 화면 격자 칸 298px 폭에 표지 293×432). 대출한 책은 표지 위에 `⏰ D-14` 딱지가 그려져(반납 글자와 같이 붙는다는 보장이 없다) 서재에서는 자르지 않는다.
  - 책 상세: 위 막대 제목, 표지 `Image`(설명이 제목, 딱지 없음), 분류 · 제목 · 부제 · 저자 · `출판사` `|` `날짜`, 아래 `내서재에 추가`·`다운로드`·`바로읽기`(받은 뒤 `내서재에 삭제`).
  - 서재 진행률: 343쪽 가운데 12쪽까지 읽고 닫았을 때 `1%`, 몇 분 뒤 `3%`(읽는 화면 쪽으로는 3~4%). 늦게 바뀌어 쓰지 않는다.
- **읽는 화면**: 웹 화면 위에 Compose 자리가 채워진다(서재에서는 그 자리에 아이가 없다). 열고 닫을 때 화면 바뀜 알림은 없고 내용 바뀜만 온다. 화면 캡처는 막힌다(`screencap` 이 빈 파일).
  - 메뉴 없이: 아래 가운데 `7/343`(TextView), 오른쪽 위 `책갈피 저장`(설명).
  - 메뉴(가운데 누름, 책을 열면 떠 있다): `닫기`(설명) · 제목 `직장 노예`(서재의 `(접근성)` 없이) · `검색` · `책갈피`, 아래 `듣기`·`목차`·`독서노트`·`틈새독서`·`보기설정`·`뷰어설정`, `이전` · `진행바` · `7/343`.
- **시험**(디버그 빌드, 갤럭시): 격자 칸 → `직장 노예 · 김형준`, 반납 10/14 뒤, 쪽으로 진행률(2→3%), 열림·닫힘 표시. 리스트 칸 표지 단추 → 같은 책(FRONT). 홈 › 책 상세 › `바로읽기` → 같은 책, 상세 표지(439×630). 탭 누름은 책이 아님(단위 테스트).

### 부커스 2.0.1 `com.bookers.ebook` (2026-11-04, 에뮬레이터 `CremaPebble_A11_Play`(안드로이드 11), Play 2.0.1 versionCode 206, 법원도서관 계정)

사용자 제보: 홈에 `위버멘쉬 (30만부 기념 개정판)`(표지 없음, 반납 13일 남음)과 `위버멘쉬`(사용자가 `표지 다시 찾기` 로 표지를 넣음, 9% 읽음) 두 권. 같은 책을 받아 그대로 재현했다.

- **두 제목**: 서재·상세·홈 카드의 제목은 도서관에 등록된 상품 이름(`위버멘쉬 (30만부 기념 개정판)`), 읽는 화면 메뉴의 제목은 EPUB 파일의 제목(`위버멘쉬`)이다. 읽는 화면(`assets/epubjs-host/reader.html`, `https://epub.local/epubjs-host/reader.html` 로 뜬다)이 `book.loaded.metadata.title` 을 `epubManifest` 로 앱에 넘기고, 앱은 머리 제목을 그것으로만 채운다(처음엔 빈 글자, 서버 제목은 쓰지 않는다. 1.x 는 메뉴에 서버 제목이었다). 1.7.5 는 서재 칸을 눌러 연 때 서버 제목으로 넣고 메뉴 제목을 읽자 다른 책으로 또 넣어, 열 때마다 두 책을 오가며 반납일은 앞 책에, 진행률·읽은 시간은 뒤 책에 붙었다. `(접근성)스무살, 나답게 산다는 것` / `스무살, 나답게 산다는 것` 처럼 `(접근성)` 만 다른 책은 예전 규칙으로 맞았다.
- **책 식별자**: 밖에서 읽을 수 있는 것이 없다. 책 코드(`bookCode`·`ucmId`·`content_id`)·대출 번호(`order_id`)는 웹 화면 상태·네이티브 호출(`viewer.open`·`library.list`)·앱 전용 저장소에만 있다. 웹 화면(앱에 든 `assets/webapp`, 앱 업데이트 없이 OTA 로 바뀐다)의 책 칸은 `<button>` 이고 화면 이동은 클릭 코드라 링크·HTML id·`data-*` 에 코드가 없다. 공개 ContentProvider 가 없고(`fileprovider`·`firebaseinitprovider`·`androidx-startup` 모두 비공개), 공개 서비스는 `듣기`(TTS)·오디오북 재생 중에만 세션이 있는 MediaSession 두 개, 딥링크(`bookers://home/book/<코드>`, `bookersebook://`, `https://app.bookers.life`)는 들어가는 방향뿐이다. 웹 화면 디버깅도 꺼 두었다(`setWebContentsDebuggingEnabled(false)`). 표지 파일은 `files/covers`(앱 전용).
- **반납 딱지**: `다운로드` 탭의 칸만 표지 오른쪽 위(3px 안쪽, 높이 28px, 폭 최대 66px, 표지 폭 104px)에 `⏰ D-14`·`만료` 를 그린다(`getRemainingRentDays`, 대여 기한이 있으면 늘). `읽고 싶은 책` 탭과 홈 카드는 그리지 않는다.
- **서재 진행률**: 2.0.1 은 `다운로드` 탭 % 를 앱이 기기에 저장한 진행률(`library.list` 의 `progressPercent`)로 덮는다(2.0.0 의 늦게 바뀌던 값과 다를 수 있다, 확인하지 않음).
- **`최근 본 도서` 카드**(부커스 홈): 누를 수 있는 묶음 안에 빈 표지 단추·제목·저자 글자, 누르면 받기와 함께 바로 읽는 화면이 열린다(누른 칸으로 읽지 못해 메뉴 제목으로만 안다).
- **첫 실행 안내**: 처음 연 책의 읽는 화면에 `화면 중앙을 터치하시면 메뉴 화면이 올라와요!`(`설정 화면 닫기`·`다시 보지 않기`)가 메뉴의 `닫기`·제목을 가린다. 닫을 때까지 제목을 못 읽는다.
- **읽는 사람 수**: 서재 격자 칸 끝의 수가 `12,335` 처럼 쉼표로 끊겨, 1.7.5 는 저자 끝에 `12,` 가 붙었다.
- **Readblio**: 책은 메뉴 제목으로만 넣는다. 연 칸의 제목이 메뉴 제목과 다르면 홈에서 `같은 책인가요?` 로 묻고(DESIGN.md), `같은 책` 이면 그 서재 제목의 칸·상세를 이 책으로 읽는다. 에뮬레이터에서 확인: `위버멘쉬` 를 서재에서 열자 칸 제목으로 넣지 않고 `위버멘쉬` 로(연 때부터), 홈에 `같은 책인가요?`, `같은 책` 뒤 서재 저자 `프리드리히 니체 (지은이),어나니머스 (옮긴이)` 와 `⋮` › `상세 보기` 의 표지가 `위버멘쉬` 에 붙었다. 시험 `Bookers2OpenTest`(실제 WatchCore·DB).

### Google Play 북 `com.google.android.apps.books` (2026-10-26, 에뮬레이터 `CremaPebble_A11_Play`(안드로이드 11), Play 스토어 2026.9.18 (389836), minSdk 29, **지원**)

- **받기·시험 책**: Play 스토어(무료). 에뮬레이터에 로그인된 사용자 계정으로 유료 책 세 권의 `무료 샘플`(`CSS Secrets`·`실무로 통하는 클린 코드`·`Clean Code Professional Certificate 시험 대비 가이드`)을 열었다. 샘플은 라이브러리(`내 도서`)에 들어가지 않는다. 그래서 직접 만든 EPUB 두 권(`플레이 첫 책`·홍길동, `플레이 둘째 책`·김철수, 표지 포함)을 올렸다: `upload.UploadActivityEpub` 가 EPUB 의 `ACTION_VIEW` 를 받아(`content://media/…` 로 보냄) `Play 북에 업로드` 확인 창 → 라이브러리에 `pb-first.epub · 처리 중` 으로 보였다가 1분 안에 제목·저자·표지가 채워진다.
- **화면**: 홈·라이브러리 `play.books.home.HomeActivity`(아래 탭 `bottom_home`·`bottom_library`·`bottom_wishlist`·`bottom_shop`, 라이브러리 위 탭 `내 도서`·`서가`·`시리즈`·`예정`), 스토어 책 상세 `navigation.activity.ArbitraryFragmentActivity`, 검색 결과 `catalog.search.searchresults.SearchResultsActivity`, 읽는 화면 `ebook.activity.ReadingActivity`. 홈의 추천 칸은 `book_card_root`·`book_card_image`(설명 `제목, 정가 …`).
- **스토어 책 상세**: 머리 줄 하나에 표지 `thumbnail`(안에 `book_card_cover_card`·`book_card_image`)과 `detail_page_header_description_line_container` 안의 `multiline_description_widget_description_line` 들(제목 `CSS Secrets: Better Solutions to Everyday Web Design Problems`·저자 `Lea Verou`·`2015년 6월 4일 출시`, 출시일이 없는 책도 있다). 아래에 `무료 샘플`·`₩23,329에 구매` 단추(무료 책은 `무료로 받기` 하나). 창 제목은 `도서 세부정보: <제목>`.
- **읽는 화면**: 본문은 웹 화면(`webview_holder`, 보이지 않는 쪽들의 글자까지 0×0 으로 드러난다)과 그림 쪽(`book_view` 안 `ImageView`). `book_view` 의 설명이 늘 `<장 제목>, 511페이지 중 12페이지` 다. 아래 오른쪽의 `3%`·`현재 샘플 106페이지 남음` 은 직접 그려 드러나지 않는다(`reading_progress_overlay`). 가운데를 누르면 위 `action_bar` 에 `책에서 나가기`·제목 글자(이름 없음, `CSS Secrets`)·`menu_search`·`menu_reader_settings`, 아래 `reader_scrub_bar` 에 `toc_icon`·`scrub_track`·쪽 `position_label`(`1/511`, 설명 `페이지 1/511`), 샘플이면 `skim_buy_button`.
- **라이브러리**(`내 도서`, `books_view_pager` 안 Compose): 위에 필터 줄(`모든 필터 표시`·`최근 날짜`·`업로드` 등), 그 아래 칸. 보기는 목록·작은 격자·큰 격자(`모든 필터 표시` › 보기). 칸은 누를 수 있는 묶음 하나에 표지 자리(글자 없음, 안에 그림 자리)·제목·저자(글자, 이름 없음). 목록 보기는 그 아래 `24% 완료`(읽은 책만)와 오른쪽 받음 표시(`다운로드됨`·`다운로드되지 않음` 설명), 격자 보기는 표지 자리 안 오른쪽 아래에 받음 표시(받은 책은 2×2px 로 감추고, 받지 않은 책은 46px 받기 아이콘). 칸을 누르면(Compose, 알림 없음) 받지 않은 책도 받으며 바로 읽는 화면이 열린다. 홈 탭의 `멈춘 부분부터 계속` 줄은 스토어 상세를 연다.
- **창 제목**: 읽는 화면의 창 제목(`AccessibilityWindowInfo`, `dumpsys accessibility` 의 `title=`)이 메뉴 없이도 책 제목(`CSS Secrets`)이다. 앱을 새로 띄워 책을 열면 처음 2초쯤은 `Play 북`(읽는 화면의 이름. 앱 이름은 `Google Play 북`, 응답 없음 창에 그렇게 나온다)이다.
- **% 와 쪽**: 1/511쪽 `1%`, 12/511쪽 `3%`, 6/110쪽 `5%` — 쪽 비율의 올림·버림 어느 것과도 다 맞지는 않는다(글자 위치로 세는 듯).
- **Readblio**(`readers/PlayBooks.kt`): 서재는 `HomeActivity`(라이브러리 칸)·`ArbitraryFragmentActivity`(스토어 상세 머리), 읽는 화면은 `ReadingActivity`. 제목은 `book_view` 에 설명이 붙은 창의 제목(앱·읽는 화면 이름이면 거름, `PlayBooksReader`), 진행률은 `position_label` 또는 `book_view` 설명의 쪽(올림).
  - 에뮬레이터에서 확인: 스토어 상세 → `무료 샘플` 로 연 `CSS Secrets` 가 새 책(3%), 상세에서 자른 표지가 붙고 상세를 다시 보자 저자 `Lea Verou`. 고치기 전에는 불러오는 동안의 창 제목 `Play 북` 이 책으로 먼저 들어갔다(앱 이름 `Google Play 북` 만 걸렀다). 고친 뒤 앱을 새로 띄워 연 `실무로 통하는 클린 코드`(1%)·`Clean Code Professional Certificate 시험 대비 가이드: 250개 객관식 문제`(저자 `FoxExams Korea`, 1%)는 바로 새 책으로, 표지도 붙었다. 메뉴 없이 쪽을 넘기면 진행률이 1% → 6%(6/110쪽, 앱은 5%)로 따라왔다.
  - 올린 책: 라이브러리 목록 칸을 눌러 연 `플레이 첫 책` 이 창 제목으로 새 책(24%, 라이브러리 `24% 완료` 와 같음). 라이브러리 칸을 읽게 고친 뒤 라이브러리를 보자 저자 `홍길동` 과 큰 격자의 표지(318×477)가 붙었다. 받지 않은 `플레이 둘째 책` 은 큰 격자에서 받기 아이콘이 겹쳐 표지를 자르지 않고, 칸을 눌러 열자 저자 `김철수` 와 함께 새 책으로(마지막으로 본 칸의 저자), 받은 뒤 라이브러리로 돌아오자 아이콘 없는 표지가 붙었다.

### Mihon `app.mihon`·Kahon `com.amanoteam.kahon`·Komikku `app.komikku` (2026-10-26, Komikku 는 2026-11-27, 에뮬레이터 `CremaPebble_A11_Play`(안드로이드 11), Mihon GitHub 릴리스 v0.21.2 arm64·Kahon GitHub 릴리스 v0.20.6, **지원**)

- **앱**: Mihon 은 Tachiyomi 를 이은 오픈소스 만화 앱(확장으로 사이트의 만화를 읽거나 로컬 만화), Kahon 은 Mihon 포크(AmanoTeam, 패키지만 다르고 화면은 거의 같다). Komikku(`app.komikku`, GitHub 릴리스 v1.14.1, 이슈 #27)도 Mihon 포크로, 화면 이름(`eu.kanade.tachiyomi.ui.main.MainActivity`·`ui.reader.ReaderActivity`)·요소 이름(`reader_container`·`compose_overlay`, 이름공간은 패키지 `app.komikku`)·`unknown_author`(`작가 미상`)가 Mihon 과 같아 `MihonApp` 에 패키지만 준다(Kotatsu Redo 같은 `ns` 는 필요 없다). 찾아보기에 `피드`·`데이터 이전` 탭 등 Komikku 만의 화면이 더 있다(자동 추가는 보지 않는다). 처음 열면 `환영합니다!`(테마 → 저장 폴더 고르기(시스템 폴더 고르기, 에뮬레이터에서 항목을 누르면 반응이 없어 키보드로 골랐다) → 권한·익명 기록 보내기 → 시작). 시험 만화는 직접 만든 CBZ(`<폴더>/local/<작품>/Chapter N.cbz`, `cover.jpg`·`details.json` 의 제목·저자): `Red Moon Story`·`Blue Sky Manga`(화 셋), 저자 없는 `Green Leaf`, 화 열다섯 `Long Story`.
- **화면**: 액티비티는 `eu.kanade.tachiyomi.ui.main.MainActivity`(서재·업데이트·기록·찾아보기·더 보기 탭과 작품 상세, 모두 Compose)와 읽는 화면 `ui.reader.ReaderActivity` 둘. Compose 라 요소 이름이 없고(읽는 화면의 `compose_overlay`·`reader_pager` 등 안드로이드 뷰만 이름이 있다) 눌러도 알림이 없다. 창 제목은 둘 다 `Mihon`.
- **서재**: 격자 칸(누를 수 있는 묶음) 안에 표지 그림 자리·아래 그늘·제목 글자·소스 표시(로컬은 폴더 아이콘)가 겹친다(표지 위에 제목이 그려진다). 칸을 누르면 작품 상세가 같은 화면에 뜬다.
- **작품 상세**: 뒤 그림 · 표지(Mihon: 설명 `표지` 인 단추, Kahon: 누를 수 있는 묶음 안에 설명 `표지` 인 요소와 단추) · 제목(누를 수 있는 글자) · 저자 줄(아이콘 + 저자, 모르면 `작가 미상`(`unknown_author`)) · 상태 줄(`연재 중 • 로컬 저장소`)이 형제로 이어진다. 그 아래 `서재에 추가됨`·설명·장르·`총 3화`·화 줄들, 오른쪽 아래 `시작`(읽던 화가 있으면 이어 읽기). 위로 넘기면 머리가 위 막대(`[0,0][1072,165]`) 밑으로 들어가는데 표지 자리는 가려진 채 그대로 온다. 가로 840dp 이상이면 왼쪽에 머리(큰 표지·제목·저자), 오른쪽에 화 목록인 두 칸이 되고 차례는 같다(에뮬레이터 밀도를 160 으로 낮춰 확인).
- **기록 탭**: 줄마다 표지(설명 없는 단추)·제목·`2화 - 오전 4:22`·삭제. 줄을 누르면 작품 상세를 거치지 않고 그 화의 읽는 화면이 열린다.
- **읽는 화면**: 본문은 그림(`reader_pager`). 메뉴 없이 아래 끝에 그 화의 쪽 `1 / 8`(Compose 글자)만 있다. 가운데를 누르면 `compose_overlay` 위에 `위로 이동`·작품 제목 `Red Moon Story`·화 이름 `Chapter 1`·`챕터 북마크`, 아래에 쪽 막대·`읽기 모드`·`회전 설정`·`모서리 자르기`·`설정`.
- **Readblio**(`readers/Mihon.kt`): `DetailReader` 로 작품 상세를 기억해 그 뒤 열린 읽는 화면을 그 작품으로, 상세 없이 열리면 '책 모름', 메뉴 위 줄로 제목. `작가 미상` 은 저자로 넣지 않는다(`MihonReader`).
  - 에뮬레이터에서 확인(Mihon): 서재 → 상세 → 화로 `Blue Sky Manga · Kim Author`·`Red Moon Story · Lee Writer` 가 새 책(표지는 상세에서 자른 188×282), 기록 탭에서 연 화는 '책 모름' 뒤 메뉴로 `Blue Sky Manga` 가 맨 앞으로, `Green Leaf` 는 저자 없이, 상세를 끝까지 넘긴 채 연 `Long Story` 는 표지 없이 들어오고 상세를 맨 위로 되돌리자 표지가 붙었다. 시험 순서 `tools/emu/watch-flows/mihon.sh`.
  - 에뮬레이터에서 확인(Kahon): 처음에는 표지가 단추가 아니라 상세를 찾지 못했다. 표지 규칙을 넓힌 뒤 로컬 저장소 → `Red Moon Story` 상세 → 화로 그 작품이 맨 앞으로, 메뉴 위 줄로도 제목.
  - 에뮬레이터에서 확인(Komikku, 2026-11-27, `CremaPebble_A11_Play` `-read-only`, GitHub 릴리스 v1.14.1 arm64): 처음 설정의 저장 폴더는 시스템 폴더 고르기에서 항목을 눌러도 반응이 없어 키보드로 새 폴더(`KomikkuData`)를 만들어 골랐다. 로컬 만화 두 권(`Red Moon Story`·`Blue Sky Manga`, `details.json` 저자·`cover.jpg`)을 찾아보기 › 로컬 저장소에서 길게 눌러 서재에 넣고, 서재 첫 칸 → 작품 상세 → `Ch. 2` → 가운데(메뉴 위 줄 `Red Moon Story`·`Ch. 2`) → 홈. 편 책 `app.komikku` · `Red Moon Story`, 함께 읽는 책에 `Red Moon Story · Kim Writer · Ch. 2`, 표지는 작품 폴더의 `cover.jpg` 로 바뀌었다(책 파일 읽기 켜짐).
  - 메뉴로 안 작품의 시간(2026-10-26): 기록 탭에서 `Red Moon Story` 를 열고 70초 뒤 메뉴를 띄우니 편 책 기록이 메뉴를 띄운 때(10:10:06)가 아니라 연 때(10:08:55)로 적혔고, 이어 4분 반 더 읽자 이번 주 읽은 책에 6분(연 때부터, 메뉴부터라면 4분대)으로 나왔다.
  - 상세에서 뒤로 나와 1초 안에 기록 탭의 다른 작품을 열기(2026-10-26): 고치기 전에는 앞 작품(`Blue Sky Manga`)으로 들어갔다(상세를 1초에 한 번 보고, 사라진 상세를 3초 더 기억). 앞 화면이 읽는 화면이 아닌데 상세가 없으면 0.2초 간격으로 바로 잊게 고친 뒤 같은 순서로 열자 '책 모름'으로 남았고, 메뉴로 `Red Moon Story` 를 연 때(10:22:10)부터 적었다. 상세 → 화로 여는 보통 길은 그대로 그 작품.
  - 기록 탭 표지·작품 화면 저자(2026-10-26): 새 작품 `Purple Night`(저자 `Park Artist`)을 작품 화면이 멈추기 전(1.3초)에 `시작` 으로 열어 표지 없이 들어온 뒤, 상세에서 멈추지 않고 기록 탭으로 가자 그 줄의 표지(100×150)가 붙었다. Kahon 기록 탭 줄은 표지가 단추가 아니라 그림·단추를 품은 묶음이었다(규칙을 넓힘). 메뉴로 먼저 들어온 작품의 저자는 작품 화면을 볼 때 채운다(단위 테스트).
  - 서재 칸 표지(2026-10-26): 서재 보기는 작은 격자(기본)·보기 편한 격자·표지만 있는 격자·목록, 오버레이는 읽지 않은 챕터·로컬 소스가 기본으로 켜짐(받은 챕터·언어·계속 읽기 버튼은 꺼짐). 보기 편한 격자는 제목이 표지 아래지만 위 모서리 표시는 그대로 겹친다. 사용자가 정해 표시가 겹쳐도 자른다: 찾아보기에서 길게 눌러 서재에 넣은 `Orange Day` 를 서재에서 열자(작품 화면이 멈추기 전에 `시작`) 새 책으로 들어오며 미리 잘라 둔 238×357 표지(아래 그늘과 제목 글자가 든)가 붙었다.
  - 로컬 만화 표지 파일(2026-10-26): 책 파일 읽기를 켜고(에뮬레이터에서만 adb `appops`, 시험 뒤 되돌림) 서재 칸 표지(238×357, 제목 글자 든)가 붙어 있던 `Orange Day` 를 다시 열자 작품 폴더의 `cover.jpg`(600×900)로 바뀌었고, 한 번 더 열어도 다시 쓰지 않았다.
  - 넘긴 작품 상세(2026-10-26, Mihon v0.21.3, 120화 로컬 만화 `Long Journey`, 115화까지 읽음 표시. Reddit 댓글 '읽던 만화는 들어오지 않는다'. 댓글은 Kahon 에서 시험한 것이고 재현·확인은 Mihon 으로 했다. Kahon 은 확인 안 함): `계속` 단추로 연 것은 들어왔지만, 상세를 아래로 넘겨 화를 고르면 머리 요소가 없어져 1.6.1 은 '책 모름'(재현). 넘기면 위 막대가 `뒤로(설명 위로 이동) · 제목 글자 · 필터 · 기타 옵션` 이 된다. 고친 판은 그 제목으로 `Long Journey` 를 맨 앞으로 했다.
  - 빈 표지(2026-10-26, Mihon GitHub 릴리스 v0.21.3, 표지 그림 없는 로컬 만화 셋. Reddit 댓글 '새 만화가 표지 없이 들어온다'. 댓글은 Kahon 에서 시험한 것이고 재현·확인은 Mihon 으로 했다. Kahon 은 확인 안 함): 1.6.1 은 서재·찾아보기 칸의 빈 표지(회색 바탕·그림 아이콘·제목 그늘)를 먼저 잘라 두어, 상세에서 Mihon 이 첫 쪽으로 표지를 만든 뒤에도 빈 표지가 붙었다(재현). 고친 판: 새 작품은 상세의 진짜 표지로 들어오고, 빈 표지가 붙어 있던 작품은 상세를 열자(Red Moon Story) 또는 기록 탭에서 펴고 돌아오자(Green Forest Tale, 기록 탭 줄 표지) 진짜 표지로 바뀌었다. 에뮬레이터의 책 표지 16권은 빈 표지로 보지 않았다(가운데 부분이 한 밝기 안인 비율 0.97 아래).
  - 파일의 저자(2026-10-26, 책 파일 읽기를 adb 로 켜고 시험 뒤 되돌림): 저자가 빈 `Long Story` 의 작품 폴더에 `details.json`(author `Long Writer`)을 두고 기록 탭에서 열어 메뉴를 띄우자 저자가 채워졌다. 저자가 빈 `Green Leaf` 는 Mihon 이 받은 화에 넣는 모양 그대로 `downloads/Test Source (EN)/Green Leaf/Chapter 1/ComicInfo.xml`(Writer `Green Writer`)을 만들어 두고 같은 길로 열자 채워졌다(시험 뒤 지움). 자동 백업은 에뮬레이터에 아직 백업이 없어(설치 뒤 12시간 안) 단위 테스트로만 확인했다.
  - 처음 한 번은 상세를 거쳤는데도 '책 모름'이 적혔다. 서재 필터 창을 닫은 직후였고, 같은 순서로 다시 해도 재현되지 않았다(그 뒤로는 모두 그 작품으로 들어왔다).

### Kobo Books `com.kobobooks.android` (2026-10-27, 에뮬레이터 `CremaPebble_A11_Play`(안드로이드 11) · WebView 155, Play 스토어 11.1.2 (40389), minSdk 29, **지원**)

- **받기·시험 책**: Play 스토어(무료, 236MB). Reddit 댓글로 요청받음. 처음 열면 로그인 화면(`ui.SignInOptionsActivity`)의 `Continue as Guest` 로 계정 없이 쓸 수 있다. 게스트도 책 상세의 `Save Preview` 로 미리보기를 My Books 에 넣고 읽을 수 있어, `The Hollow`(Michael Connelly)·`Pride and Prejudice`(Jane Austen, 검색)의 미리보기로 시험했다. 산 책(계정)은 보지 못했다.
- **화면**: `SplashActivity` → `MainActivity`(아래 탭 Home·Search·My Books·Wishlist·Account, 책 상세도 이 안. 모두 Compose 라 요소 이름이 없고 눌러도 `TYPE_VIEW_CLICKED` 가 없다. Search 결과는 웹 화면) → 읽는 화면 `com.kobobooks.reader.ui.ReaderActivity`(React Native, 요소 이름이 패키지 없는 testID `epub-reader-…`). 그 밖에 `manga_reader.ui.MangaReaderActivity`·`pdf_reader.ui.PDFReaderActivity`·`audiobook_player.ui.AudiobookPlayerActivity`·`itemdetails.ItemDetailsActivity`. 앱에 한국어 문자열이 없다(기본 영어만, 언어는 분할 APK).
- **My Books**: 위 탭 `eBooks`(고른 탭은 눌리지 않는 글자, 다른 탭은 누를 수 있는 묶음)·`Audiobooks`·`Authors`·`Series`·`Collections`, `Sort: Recent Activity`(Kobo 문자열 `core_ui_sort` `Sort: %s` + `core_ui_sort_recent`)·`Filter` 단추, `2 Books`, 칸(누를 수 있는 묶음: 표지 자리(글자 없음)·제목·`By 저자`·`PREVIEW`, 오른쪽 위 `Menu options` 단추. 메뉴는 `Item Details`·`Add to Collection`·`Rate & Review`·`Share`·`Remove`, 게스트에서 `Item Details` 는 아무것도 안 했다). 칸을 누르면 바로 읽는 화면. 정렬이 최근 활동 순이면 읽고 돌아오는 순간(1초 안) 그 책이 맨 위로 온다.
- **홈**: 게스트는 `Browse Catalogue`·`New Releases`·`Popular Audiobooks` 줄(칸: 표지 자리·제목·`By 저자`, 메뉴 단추 없음, 누르면 책 상세). 미리보기를 넣으면 `Latest Purchases` 줄이 생긴다(누르면 책 상세. 바로 다시 정렬되지는 않는다).
- **책 상세**: 넘기는 묶음 안에 가운데 표지 자리 · 제목 · 부제 · 시리즈 링크(`Book 6.0 - A Court of Thorns and Roses`, 눌리는 글자) · `by ` + 저자 링크(눌리는 글자, 같은 줄) · 별점 · `Buy the eBook`·가격 · 단추(`Add To Cart`·`Buy Now`·`Save Preview`/`Read Preview`·`Add To Wishlist`, 글자 + `Button` 요소). `Save Preview` 는 My Books 에 넣고 바로 연다(그 뒤 `Read Preview`). 넣지 않은 책도 `Read Preview` 가 나오기도 한다(그렇게 연 미리보기는 My Books 에 들어가지 않는다).
- **읽는 화면**: 본문은 웹 화면(`BookView`·`ReadingOrderView` 아래 장마다 `<무작위 id>-<장 이름>` 요소, 연 때마다 id 가 바뀐다). 아래에 `page-footer-text`(`1 of 1 in chapter`). 가운데를 누르면 위 줄에 단추만(`Close the book`·`Open table of contents`·`Search in book`·`Open reading settings`·`Create bookmark`·`Open more options`), 아래에 장 이름 `epub-reader-rx-scrubber-headerText`·쪽 `epub-reader-rx-scrubber-bookLocation`(`13 of 41`). 목차 창에도 책 제목은 없다. 창 제목·최근 앱 이름도 앱 이름이다. 처음 열면 사용법 안내(`Skip`).
- **Readblio**(`readers/Kobo.kt`): 서재는 `MainActivity`·`ItemDetailsActivity`, 읽는 화면은 EPUB·만화·PDF 셋. 책 상세는 1초마다 기억해 단추로 연 책을 안다(`DetailReader`, `clickOnly`). 상세 없이 서재에서 넘어오면 '책 모름'으로 적고 연 때를 기억했다가, 읽고 돌아와 처음 멈춘 서재가 eBooks 탭·`Sort: Recent Activity`(Kobo 문자열을 기기 언어로) 단추가 보이는 My Books 면 그 아래 첫 칸을 연 때에 편 것으로 적는다(멈추기 전이라도 맨 위 칸이 열기 전과 달라졌으면 바로, 같으면 돌아오고 1초가 지나면. `KoboReader`, 편 책 기록은 때 순이라 '책 모름' 뒤에 같은 때로 들어가 그 뒤 시간이 그 책에). My Books 칸은 메뉴 단추가 있는 칸만(홈 스토어 줄의 표지를 잘라 두지 않게). 진행률은 메뉴 아래 쪽의 비율(버림).
  - 에뮬레이터에서 확인: My Books 둘째 칸을 열고 메뉴(14%)를 띄운 뒤 돌아오자 맨 위로 온 `Pride and Prejudice · Jane Austen` 이 새 책으로, `The Hollow` 도 같은 길로(둘을 번갈아 네 번 모두 연 책). 책 상세(`Save Preview`·`Read Preview`)로 연 `The Hollow · Michael Connelly`·`Pride and Prejudice` 는 읽는 화면이 열릴 때 바로 그 책. 표지는 My Books 칸(146×219)·상세(266×399)에서 잘려 붙었다.
  - 처음 판은 홈을 넘긴 화면(왼쪽 위 빈 자리 + `New Releases` + `View More` 단추)을 책 상세로 읽어 `New Releases` 가 책으로 들어갔다 → 상세 표지는 가운데에 놓인 것만 본다. 시리즈 링크가 저자로 들어가지 않게 저자는 `by ` 와 같은 줄의 링크로 본다.
  - 처음 판은 My Books 로 연 책의 진행률을 버렸다('책 모름'인 동안 메뉴로 읽은 14% 가 적히지 않아 `Pride and Prejudice` 가 진행률 없이 들어옴). 고친 뒤 `The Hollow` 가 48% 로 들어왔다.
  - 돌아오자마자(2초 안) 뒤로 키로 홈 탭에 가면 서재가 멈추기 전이라 처음에는 '책 모름'으로 남았다 → 열기 전의 맨 위 칸과 달라졌으면 바로 정하게 고친 뒤 같은 순서에서 그 책으로 들어왔다.
  - `uiautomator dump` 를 한 직후에는 서비스가 새로 붙어 상세 기억이 비어, 상세에서 연 책도 '책 모름'이 된다(시험할 때 주의, 실제 사용과 무관).

### Futon `io.github.landwarderer.futon` (2026-10-28, 에뮬레이터 `CremaPebble_A11`(안드로이드 11), GitHub 릴리스 v9.9 (90900), minSdk 23, **지원**)

- **앱**: Kotatsu(2025-11 보관) 포크. 만화·소설(웹 소설 소스)을 읽고, 위 막대 오른쪽 단추로 만화·소설 모드를 바꾼다. 처음 열면 안내(`Skip`), 탐색 탭에서 맞춤 추천 묻기(`No thanks`). 화면은 XML 뷰라 요소 이름이 있다(Kotatsu 와 같은 이름. 두 소스(Futon devel·Kotatsu v9.4.1)의 `activity_details`·`layout_details_table`·`item_manga_grid`·`item_manga_list`·`activity_reader` 를 맞춰 봤다: 다른 것은 Futon 상세의 흐린 배경 하나).
- **시험 만화**: 직접 만든 만화 두 편(`Sea Song`·`별빛 도서관`, 6쪽 JPEG 를 묶은 `.zip`. `.cbz` 는 시스템 파일 선택 화면에서 고를 수 없었다). 탐색 › 내장 메모리 › 불러오기 › 코믹스 모음. 파일 선택 화면은 에뮬레이터에서 탭을 받지 않아 방향키·Enter 로 골랐다. 앱 폴더(`Android/data/…/files/manga`)에는 adb 로 넣을 수 없었다(권한 없음).
- **화면**: 최근에 본 만화 탭·내장 메모리 목록(`search.ui.MangaListActivity`)의 격자 칸 `imageView_cover`·`textView_title`·표지 위 진행 고리 `progressView`(`33%`). 탐색 탭의 소스 칸은 `imageView_icon`. 작품 상세(`details.ui.DetailsActivity`) `imageView_cover`·`textView_title`·표 `card_details`(`textView_author`·`textView_chapters` `1화 중 1화`·`textView_progress` `33%`), 아래 시트에 `button_read`(`지금 읽기`, 읽던 화가 있으면 `계속`)와 화 목록. 읽는 화면(`reader.ui.ReaderActivity`)은 처음엔 그림뿐이고 가운데를 누르면 위 막대 `appbar_top` › `toolbar` 에 이름 없는 글자 둘(`Sea Song` · `Unnamed chapter`), 불러오는 동안은 `불러오는 중…` 하나뿐(소스 `onUiStateChanged`). 아래 정보 줄 `infoBar` 는 그림으로 그려 글자가 없다.
- **Readblio**(`readers/Kotatsu.kt`): 요소 이름으로 칸을 읽고, 상세는 `DetailReader` 로 기억해 그 뒤 열린 읽는 화면을 그 작품으로. 처음엔 바탕(칸을 누르면 바로 편 것)으로 두었더니 상세가 뜨기만 해도 편 것으로 적고, 상세의 `지금 읽기` 는 아래 시트의 화 목록 `textView_title` 들 때문에 누른 칸으로 잡히지 않아 4.5초 뒤 읽는 화면이 열릴 때 '책 모름'이 되었다 → `openOnViewer` + `DetailReader`.
  - 에뮬레이터에서 확인: 내장 메모리 → `Sea Song` 상세 → `계속` 으로 읽는 화면이 열린 때에 `Sea Song` 이 맨 앞(표지는 상세에서, 진행률 33%). 최근에 본 만화 탭의 `계속` 단추로 바로 연 화는 '책 모름' 뒤 메뉴로 같은 때부터 `Sea Song`, 읽는 화 `Unnamed chapter`. `별빛 도서관` 은 상세의 진행률 16% 로. 시험 순서 `tools/emu/watch-flows/futon.sh`.

### Kotatsu `org.koitharu.kotatsu` (2026-10-28, 에뮬레이터 `CremaPebble_A11`(안드로이드 11), 9.4.1 (1033), **지원**)

- **받기**: 2025-11 저장소가 보관되며 GitHub 릴리스·F-Droid 에서 내려갔다. 사용자가 Uptodown 에서 받은 APK(SHA-256 `79b5698c…376be184`)의 서명 인증서가 Kotatsu README 의 지문(SHA-1 `2C:19:C7:E8:07:61:2B:8E:94:51:1B:FD:72:67:07:64:5D:C2:58:AE`, `CN=Vasily Nikitin`)과 같아 깔았다.
- **화면**: 처음 열면 `환영합니다` 시트(소스 언어·종류 고르기, 뒤로 닫음), 탐색 탭에서 맞춤 추천 묻기(`No thanks`). 소설 모드 단추가 없는 것 말고는 Futon 과 같다: 내장 메모리 격자 칸·작품 상세·읽는 화면 위 막대의 요소 이름과 자리까지 같았다(같은 시험 만화를 같은 길로 불러옴).
- 에뮬레이터에서 확인: 내장 메모리 → `별빛 도서관` 상세 → `지금 읽기` 로 읽는 화면이 열린 때에 그 작품으로(편 책 기록에 같은 때 '책 모름' 다음 `별빛 도서관`), 메뉴의 화 이름 `Unnamed chapter`. Futon 으로 먼저 넣은 같은 제목의 책에 이어 붙었다(제목이 같으면 앱이 달라도 같은 책, #4).

### Kotatsu Redo `io.github.kotatsuredo.kotatsu` (2026-11-21, 에뮬레이터 `CremaPebble_A11_Play`(안드로이드 11)·`CremaPebble_A13`(안드로이드 13), 9.8.7 (2049), **지원**, 이슈 #18)

- **받기·앱**: Kotatsu 가 보관된 직후(2025-11-05) 시작한 포크로 계속 판이 나온다(GitHub 릴리스 `app-release.apk`, minSdk 23, 서명 `CN=uwu` SHA-256 `ffd9c991…a35c661a`). 사용자 댓글 요청.
- **패키지·이름공간**: 패키지만 `io.github.kotatsuredo.kotatsu` 로 바꾸고 코드 이름공간(`namespace`)은 Kotatsu 그대로라 액티비티는 `org.koitharu.kotatsu.reader.ui.ReaderActivity`·`…details.ui.DetailsActivity` 등 Kotatsu 와 같다. 요소 이름의 앞(자원 패키지)은 앱 패키지(`aapt2 dump resources`: `Package name=io.github.kotatsuredo.kotatsu`). 그래서 Futon 과 달리 `KotatsuApp` 에 이름공간 `ns` 를 따로 준다. 소설 읽는 화면은 없다.
- **화면**: 처음 열면 `환영합니다` 시트(지역 만화 디렉토리 단추가 있다), 커뮤니티(댓글·평점) 켜기 창(`Not now`), 탐색 탭 `Not interested` 안내(`Got it`). 탭은 최근에 본 만화·즐겨찾기·탐색·Source·피드, 내장 메모리는 Source 탭. 작품 상세(`activity_details`·`layout_details_table`)·읽는 화면 위 막대(`appbar_top` › `toolbar`)·격자·목록 칸의 요소 이름은 Kotatsu 와 같다(소스와 에뮬레이터). 더해진 것: 격자 칸의 표지 위 제목 `textView_title_overlay`·그늘 `view_scrim`(Expressive 테마에서만 보이고 그때 `textView_title` 은 숨는다. Expressive 는 동적 색이라 안드로이드 12 부터. 안드로이드 11 에뮬레이터에는 테마 목록에 없다. Expressive 에서는 아래 탭이 떠 있는 막대가 되고 최근에 본 만화·내장 메모리·탐색 격자가 모두 표지 위 제목이다), 탐색 표지의 `관심 없음` 단추 `button_dismiss`, 즐겨찾기 표시 `imageView_favourite`·고정·저장 표시 `iconsView`, 상세의 흐린 배경 `imageView_cover_bg`.
- **시험 만화**: `Sea Song.cbz`(3쪽)를 `/sdcard/RedoManga` 에 넣고 `환영합니다` › 지역 만화 디렉토리 › 추가 → 모든 파일 액세스 허용 → 폴더 고르기(탭을 받지 않아 방향키·Enter, `이 폴더 사용` 은 탭) → 허용. 앱 폴더(`Android/data/…/files/manga`)에는 adb 로 넣을 수 없었다. `CremaPebble_A13`(google_apis, root)에서는 `adb root` 뒤 앱 안쪽 폴더 `/data/data/io.github.kotatsuredo.kotatsu/files/manga` 에 넣고 주인을 앱 uid 로(`chown`·`restorecon`) 바꾼 뒤 내장 메모리를 끌어내려 새로 고쳤다.
- 에뮬레이터에서 확인(`CremaPebble_A11_Play`): Source › 내장 메모리 → `Sea Song` 상세 → `지금 읽기` 로 읽는 화면이 열린 때에 새 책 `Sea Song`(편 책 기록에 '책 모름' 다음 `Sea Song`, 표지 있음), 메뉴의 화 이름 `Unnamed chapter` 가 읽는 화. 이 에뮬레이터에서 고른 MangaDex 작품 둘은 `챕터 없음`(연재 전·고른 소스 언어의 화 없음)이라 읽지 못했다. 시험 순서 `tools/emu/watch-flows/kotatsu-redo.sh`.
- 에뮬레이터에서 확인(`CremaPebble_A13`, 안드로이드 13, 영어, Expressive): 내장 메모리 격자(표지 위 제목·그늘)의 `Sea Song` 을 눌러 그 제목으로 읽고 상세 → `Read` 로 새 책, 표지는 상세에서 깨끗하게(표지 위 제목이 박히지 않음), 화 `Unnamed chapter`. 온라인 작품: 탐색 탭(표지마다 `관심 없음` 단추) → ArvenScans `Shadow Slave` 상세 → `Read` 로 새 책, 저자 `Guiltythree`·진행률 0%(상세 표)·표지·화 `Chapter 1`. `Secret Family`·`Solo Max-Level Newbie`(저자 `Maslow`)도 같다. MangaPill `Grand Blue` 는 저자 칸이 없고 그림을 서버가 막아 표지 없이 제목·화만(앱 화면에도 그림이 없다).
- **읽는 화면 안내**: 처음 읽는 화면(앞에 크레딧·배너가 있는 화)에 `Erase what you never want to see` 안내가 뜨고 그 안의 손가락 그림이 계속 움직인다. 그동안은 화면이 잠잠해지지 않아(uiautomator 도 `could not get idle state`) 메뉴의 화 이름을 읽지 못한다(책은 상세로 안다). `Skip` 하거나 따라 해서 안내가 사라지면 다음부터 화 이름이 들어온다.

### Librera `com.foobnix.pro.pdf.reader` (2026-10-29, 에뮬레이터 `CremaPebble_A11_Play`(안드로이드 11) · WebView 155, GitHub 릴리스 Librera.Pro-10.0.7-mupdf-arm64(versionCode 7476)·Play 무료판 `com.foobnix.pdf.reader` 10.0.11(7492), **지원**)

- **받기·판**: 사용자 메일(독일, Librera Pro 10.0.7 mupdf 를 GitHub 에서 받아 씀)로 조사했다. 소스 foobnix/LibreraReader 의 `app/build.gradle` 은 한 코드에서 패키지만 바꿔 판을 만든다: `librera` → `com.foobnix.pdf.reader`(Play 무료판, AdMob 광고), `pro`·`fdroid`·`fdroidJS`·`proJS` → `com.foobnix.pro.pdf.reader`(GitHub 릴리스의 Pro·Fdroid·JS 판이 모두 이 패키지). 그 밖에 이름을 바꾼 판(`pdf.pdf.reader`·`epub.reader` 등)도 정의돼 있다(배포 여부는 보지 않음). LibreraX 는 따로 떨어진 새 앱이다. 우주(`com.inno.woojoo`)는 이 코드를 고친 것이다.
- **서재** `com.foobnix.ui2.MainTabs2`: 라이브러리·폴더·최근(한국어 `최근 폴더`)·즐겨찾기·북마크 탭(아래), 격자 보기는 저장소를 훑은 책 칸을 스크롤로 보인다. 칸 `card_view`(설명 `도서 <저자> <제목> <확장자>`) 안에 `browserItemIcon`·`title1`·`title2`(저자)·`browserExt`·`idPercentText`(읽지 않은 책은 빈 글자)·`starIcon`·`itemMenu`. 우주와 이름이 같다.
- **읽는 화면** `com.foobnix.pdf.search.activity.HorizontalViewActivity`(책 넘김, 기본)·`org.ebookdroid.ui.viewer.VerticalViewActivity`(스크롤). 10.0 부터 EPUB 등은 foliate-js 를 돌리는 웹 화면이 화면 밖에서 쪽을 그림으로 그려(`FoliateRenderer`, 창에 붙이되 액티비티 밖에 둔다) 접근성에는 웹 화면이 나오지 않았다. 처음 열면 메뉴가 떠 있다: 위 `title`(제목)·`chapter`(`1장`), 아래 최근 책 줄(`playListName` `최근 폴더`), `currentSeek` `1`·`maxSeek` `72`(전체 쪽), `modeName` `페이지 넘김`. 메뉴가 없을 때도 아래 상태 줄 `pagesCountIndicator` 가 보이는데, 글자 모양은 Librera 설정 `chapterFormat` 을 따른다(`OutlineHelper.getForamtingInfo`): 기본은 장 안의 쪽 `1장 – 2 ∕ 6`(장이 없으면 전체 쪽 `3 ∕ 5`), 다른 모양은 `12%  3 ∕ 72  (5)`·`12%  3 ∕ 72`·`3 ∕ 72`. 빗금은 나눗셈 빗금(U+2215)이다. 스크롤 방식은 상태 줄 `currentPageIndex`·제목 `bookName`(설정 `isShowPanelBookNameScrollMode` 면 메뉴 없이도 보인다, 소스로만 확인).
- **제목**: `HorizontalModeController.getTitle` 은 `BookType.hasTitle` 이면 Librera DB 의 책 정보 제목, 아니면 파일 이름(확장자 포함). 10.0.7 에서 거짓인 것은 PDF·XPS·TIFF·DjVu(·OKULAR·폴더)이고 CBZ·CBR 은 참이다(우주 1.0.22 와 다르다).
- **Librera 기록**: 모든 파일 액세스가 있으면 `/sdcard/Librera/profile.<프로필>/device.<Build.MODEL, 빈칸은 _>/`, 없으면 `Download/Librera/…`(Librera 가 만든 파일은 Librera 만 쓴다), 그것도 안 되면 앱 전용 폴더. 프로필 이름은 릴리스가 `Librera`, 로그를 켠 빌드는 `BETA`(GitHub 10.0.7 은 `profile.BETA` 였다). `app-Recent.json` 은 `[{"path":"internal-storage:/Download/a.epub","time":…}]`(저장소 뿌리를 `internal-storage:` 로, 그 밖의 경로는 그대로 `/sdcard/…`): 책을 불러온 뒤(`AppDB.addRecent`) 그 책을 지우고 끝에 다시 적는다. 닫을 때는 적지 않는다. 최근 탭을 감추면(`UITab.isShowRecent`) 적지 않는다. `app-Progress.json` 은 파일 이름 → `{p: 진행 비율, t: 때, pt: 쪽 글자 …}`(쪽을 넘길 때마다). 우주의 `RecentBooks.json`(제목·저자·표지 그림)은 없다.
- **책 바로 열기**: `com.foobnix.OpenerActivity` 가 `ACTION_VIEW`(`file`·`content`, 책 형식들)를 받는다. `MainTabs2` 는 파일 보기를 받지 않는다.
- **Readblio**(`readers/Librera.kt`, 우주와 코드를 나눔): 서재 칸·메뉴·Librera 기록(`LibreraApp.dataBook`, 책 파일 읽기). 홈에서는 파일을 아는 책을 `OpenerActivity` 로(`LibreraApp.open`).
  - 에뮬레이터에서 확인(책 파일 읽기 없이): 라이브러리 칸 `코리더 새 책 갑` 을 눌러 새 책으로(저자 `정갑동`, 칸에서 자른 표지), 메뉴의 `1` / `72` 로 1%.
  - 책 파일 읽기를 켜고: 다른 앱처럼 `OpenerActivity` 로 연 `ko-n.epub` 이 메뉴 없이 `코리더 새 책 을 · 정을동` 으로 들어와 읽는 화면이 열린 때부터 그 책, 파일·EPUB 표지가 붙고 메뉴 없이 쪽을 넘긴 진행률 4%(`app-Progress.json`). 홈에서 그 책을 누르면 읽던 3쪽으로 열렸다. 읽는 화면 아래 최근 책 줄에서 `ko-p.epub` 으로 바꾸자 앞서 칸으로 넣은 `코리더 새 책 갑` 이 맨 앞으로 오고 파일이 붙었다. PDF(`ezview_doc.pdf`)는 메뉴 없이 `ezview_doc` 으로 들어오고 메뉴 제목 `ezview_doc.pdf` 와 같은 책으로 남았다(2/5쪽 40%, 표지 없음). 그 PDF 를 `Download` 에 복사해 라이브러리에 보이자 칸 제목이 파일 이름 `ezview_doc`(PDF 속 제목 없음)이라, 서재가 멈췄을 때 그 칸의 첫 쪽 그림이 표지로, 칸의 `60%` 가 진행률로 붙었다(`LibreraReader.onShelf`). 같은 PDF 를 다른 이름(`pdf-cover-test.pdf`, PDF 속 제목 `우주 사용가이드_v3.0`, 10MB)으로 복사해 다른 앱처럼 열자 서재 칸 없이 첫 쪽(우주 사용가이드 표지)이 표지로 붙었다(`BookFiles.withPdf`).
  - **DjVu**(2026-10-29, 예제는 djvu.js 저장소 `library/assets` 의 `boy.djvu`·`DjVu3Spec_bundled.djvu`·`czech_1-3.djvu` 를 이름을 바꿔 `Download` 에): Librera 의 라이브러리 칸 제목은 책 안 제목(DjVu 메타데이터 `title`, `DjvuExtract`)이 있으면 그것, 없으면 파일 이름을 손본 것이다(`TxtUtils.getTitleAuthorByPath`: 확장자를 떼고, ` - `·` _ ` 등이 있으면 앞은 저자·뒤는 제목, 끝의 `(…)`(10자 넘음)도 저자, 첫 글자를 대문자로, `-`·`—`·`_` 은 빈칸으로. PDF 도 이름에 ` - ` 가 있으면 같다). 그래서 `djvu-notitle.djvu` 는 `Djvu notitle`, `djvu-spec.djvu` 는 `Djvu spec` 로 보였고, 읽는 화면 제목(파일 이름)으로 넣은 책 `djvu-notitle`·`djvu-spec` 과 정리한 제목(`normTitle`, 대소문자·빈칸·기호 무시)이 같아 서재 칸의 첫 쪽이 표지로 붙었다. `Kim Author - Czech Pages.djvu` 는 칸이 제목 `Czech Pages`·저자 `Kim Author` 라 칸 제목만으로는 책 `Kim Author - Czech Pages` 와 맞지 않아, 칸의 저자·제목을 이은 것으로도 맞춘다(제목·저자 순서도. 고친 뒤 `Park Writer - Boy Again.djvu` 에 표지와 저자 `Park Writer` 가 붙었다). 라이브러리 격자는 위 막대(`filterLayout`)·아래 탭 줄(`slidingTabs2`) 밑까지 이어져, 넘긴 서재의 첫 줄 칸을 자르면 위 막대가 표지에 찍혔다(`Czech Pages`): 막대에 걸린 칸은 자르지 않는다(걸린 동안 `Boy Again` 은 표지 없음 → 맨 위로 올리자 붙음). 한 가지 색(검은 첫 쪽 `Czech Again`)은 공통 규칙대로 표지로 두지 않는다. 책 안 제목이 든 DjVu 는 시험하지 못했다(직접 `ANTa` 묶음으로 제목을 넣은 한 쪽짜리 파일은 Librera 가 제목으로 읽지 않았다. 문서 전체 메타데이터는 공유 주석 파일에 두는 것으로 보인다).
  - Librera 를 뒤로 나올 때 Play 스토어 평가 창(`InAppReviewActivity`)이 한 번 떴다(Librera 동작).
  - **무료판**(Play 10.0.11, 광고 포함, minSdk 24): 매니페스트에 저장소 권한이 없다. 처음 열면 라이브러리에 데모 책 둘(`Alice's Adventures in Wonderland`·`The Count of Monte Cristo`, Librera 전용 폴더 `Android/data/com.foobnix.pdf.reader/files/TempDownloads/`)과 `다운로드 폴더를 검색하도록 허용` 띠(폴더 허용, SAF)가 보인다. 기록은 `Download/Librera/profile.BETA/device.<기기>/` 에 적힌다(`app-Recent.json` 경로가 `internal-storage:/Android/data/…`). 화면 요소 이름은 Pro 와 같다. 칸을 눌러 연 `The Count of Monte Cristo` 가 저자 `Alexandre Dumas, Auguste Maquet` 와 함께 들어왔다. 그 전에 `uiautomator` 를 돌린 바로 뒤 연 `Alice's Adventures in Wonderland` 는 누름을 놓쳐 메뉴 제목으로 저자 없이 들어왔다가, 서재를 다시 볼 때 칸의 저자 `Lewis Carroll` 이 채워졌다(시험 도구 탓). 기록의 책 파일을 Readblio 가 읽을 수 없어 메뉴 없이 쪽을 넘긴 진행률은 들어오지 않는다(예상대로).

### Wattpad `wp.wattpad` (2026-11-04, 에뮬레이터 `CremaPebble_A11_Play`(안드로이드 11) · WebView 155, APKPure XAPK 11.42.0 (3836), minSdk 29, **지원**)

- **받기**: 한국 Play 스토어에서는 `거주 국가에서 사용할 수 없는 항목` 이라 사용자가 APKPure XAPK 를 받았다(서명 `O=WP Technology Inc.` SHA-256 `012de458…03ef`, Google 출처 도장). 네이티브 라이브러리가 `armeabi-v7a` 분할뿐이라 arm64 에뮬에는 그 분할을 빼고 깔았다(그래도 실행·읽기는 된다). 처음 열면 가입·로그인 화면(`onboarding.MainActivity`)만 있고 손님 모드는 없다(사용자가 로그인).
- **화면**: 홈 `home.WattpadHomeActivity`, 서재 `library.activities.LibraryActivity`, 이야기 상세 `discover.storyinfo.activities.StoryInfoComposeActivity`, 읽는 화면 `reader.ReaderActivity`(읽는 화면 규칙 `ReaderActivity` 에도 맞는다).
  - 서재(Current Reads 탭): 격자 칸 `grid_item_card` 안에 표지 `dimmable_cover_cover`·제목 `story_title`·진행 막대 `reading_progress`(값 없음)·오프라인 단추 `offline_state`. 목록 보기는 `story_author`·`story_status`(`Completed`)·`overflow_menu` 도. 칸을 누르면 상세 없이 바로 읽는 화면. 아래 추천 줄은 제목이 `title` 이다.
  - 상세(Compose, 요소 이름 없음, 옆으로 넘겨 다른 이야기): 표지 그림(설명 = 제목) → 제목 글자 → 저자 묶음(글자 `JaneAusten`) → `10.6M Reads`·`61 parts` → Summary/Parts 탭 → 아래 `Start reading`·`story_details_add_button`.
  - 읽는 화면: 툴바 `wattpad_activity_toolbar` 의 글자(이야기 제목 `Pride and Prejudice (1813)`, 뒤로·받기·글자 설정·목차 `reader_story_drawer` 단추), 화마다 머리 `reader_part_title`(`Chapter I`)·`dedication_label`·읽은 수, 본문 `content` TextView 들, 아래 `progress_seek_bar`(SeekBar, 값이 dump 에 없음). 넘기면 툴바가 숨어 요소가 없어지고, 앱을 다시 열어도 툴바가 숨은 채 돌아온다. 다음 화로 넘어가면 그 화의 머리부터 다시 보인다(`Chapter IV`). 목차 서랍은 표지·제목·저자·화 목록인데 지금 화는 주황 글자로만 표시된다(`selected` 아님). 읽는 화면을 뒤로 나오면 서재에 없는 이야기는 `Add to Library` 창이 뜬다. 아래 광고 띠를 누르면 Chrome 이 열린다.
- **Readblio**(`readers/Wattpad.kt`, 바탕 `ScreenReader`): 서재 칸(누른 칸은 읽는 화면이 열릴 때 편 것으로, `openOnViewer`: 칸 안의 오프라인·메뉴 단추도 칸 클릭으로 온다)·상세(표지·저자, `Wattpad.detail`)·읽는 화면 툴바 제목·화 머리(창 위쪽 반에서 가장 아래, `Wattpad.currentPart`).
  - 에뮬레이터에서 확인: 서재 목록 보기에서 `Pride and Prejudice (1813)` 을 눌러 읽는 화면을 열자 저자 `JaneAusten`·서재 칸에서 자른 표지·읽는 화 `Chapter IV`(이어 읽던 화)로 들어왔다.
    다시 서재에서 열자 Wattpad 가 Chapter VI 중간에서 툴바 없이 이어 열었고(누른 칸으로 그 책), 넘겨 Chapter VII 머리가 지나가자 읽는 화가 `Chapter VII` 로 바뀌었다(빠르게 넘긴 Chapter VIII 머리는 잠잠해지기 전에 지나가 놓쳤다).
    홈 탭 추천 → 상세 `Don't Give Up` → `Start reading`(Chapter 1 처음, 툴바 보임)으로 새 책이 들어왔다(처음 판은 상세를 서재 칸으로만 읽어 저자가 비었다 → `WattpadReader` 로 상세에서 연 이야기·목록에 있는 이야기의 저자 `RiceLover` 를 채움).
    서재에서 P&P 를 연 뒤 홈 탭 → 상세 `Don't Give Up` → `Start reading`(화 중간, 툴바 없음)으로 열자 편 책이 `Don't Give Up` 으로 바뀌었다. 홈으로 나갔다 앱을 다시 열어 이어 읽어도 '책 모름' 없이 그대로였다.
  - **책 바로 열기**: `wattpad://story/<이야기 번호>`(매니페스트에 `www.wattpad.com/story/…` 도)가 상세 없이 읽는 화면을 읽던 자리에서 연다(툴바 없음). 이야기 번호는 화면에 없고, 공개 검색 `https://www.wattpad.com/api/v3/stories?query=<제목>&fields=stories(id,title,user(name))` 이 로그인 없이 제목·사용자 이름과 함께 준다(`Pride and Prejudice (1813)`·`JaneAusten` → 6630775, `Don't Give Up`·`RiceLover` → 1536667. 같은 제목이 많아 저자까지 맞춰야 한다). 넣었다(`WattpadReader.findStory`·`Wattpad.open`): 서재에서 P&P 를 다시 열자 번호 6630775, 상세로 연 `The Cellar`(natashapreston) 는 73997 이 찾아졌고, The Cellar 를 마지막으로 편 뒤 Readblio 홈에서 P&P 를 누르자 Wattpad 가 읽던 자리(툴바 없음)로 열리고 편 책이 P&P 로 바뀌었다(`HomeSignals.bookOpened`). 바로 열기 전 판에서 넣은 책은 Wattpad 에서 한 번 다시 열어야 번호가 찾아진다.

### 이씨오 범용뷰어 3.0 `com.mackerly.eco.ecobookviewer3` (2026-11-07, 에뮬레이터 `CremaPebble_A11_Play`(안드로이드 11) · WebView 155, Play 스토어 3.0.44 (44), minSdk 23, 경기도서관 계정, **지원**)

- **받기**: Pixel_Tablet 에서 Play 로 받아 꺼낸 분할 APK 를 `CremaPebble_A11`(Play 없음)에 깔면 켜자마자 닫힌다: pairip 라이선스 확인(`com.pairip.licensecheck.LicenseActivity`). Play 가 있는 `CremaPebble_A11_Play` 에 Play 로 깔았다.
- **코드**(jadx): 이씨오가 짠 코드는 작다(`ui.IntroActivity`·`LibraryListActivity`(도서관 고르기)·`LoginActivity`·`MyWorkspaceActivity`(내 서재), `com.mackerly.eco.viewer.ViewerActivity`). 화면은 모두 Compose. 읽는 화면은 Compose `AndroidView` 안의 `WebView` 로 `https://epub.eco.co.kr/Viewer/index.html?userId=…&contentKey=…`(PDF 는 `…/minified/web/viewer.html`)를 연다. 책 파일을 기기에 받지 않는다. 책 정보 `LoanItem`(제목·표지 주소·EPUB/PDF·대출일·반납 예정일·`readingProgress`)은 인텐트 extra 로만 넘긴다. 읽는 화면은 `FLAG_SECURE`, 뒤로는 2초 안에 두 번, EPUB 는 음량 키로 쪽을 넘긴다. JS 다리 `bridge` 는 화면 방향·닫기·TTS 상태뿐이다.
- **서재**: 목록·격자 보기(위 오른쪽 단추) 모두 누를 수 있는 칸 > 묶음 > [표지 묶음(그림 설명 `책 표지 이미지` + `ProgressBar`), 제목 `TextView`, `대출일`·`반납예정일`·두 날짜 `2026. 11. 7.`·`2026. 11. 14.`, `반납`(·`연장`) 단추]. 진행 막대는 `readingProgress × 0.01` 인데 7/12 장까지 읽고 새로고침해도 0 이었다. 칸을 눌러도 `TYPE_VIEW_CLICKED` 가 오지 않는다(Compose 는 터치 누름을 알리지 않는다). 누르면 `도서를 여는 중입니다.` 창(`Z0.t`)이 뜬 뒤 읽는 화면.
- **읽는 화면**: `uiautomator dump` 도 서비스의 창 뿌리 훑기도 Compose 묶음 아래 빈 `View` 둘뿐이다(뷰 계층에는 `B0.u0 › Y0.o › WebView` 가 있지만 Compose 가 내보내지 않는다). 그런데 웹 화면이 `TYPE_WINDOW_CONTENT_CHANGED`(요소 `WebView`·`View`)를 보내고, 그 요소에서 웹 화면 안을 다 훑을 수 있다: 본문, 아래 메뉴(`3. 할아버지와 손자`, `7` `/` `12`, 진행 막대 위 `7 / 12`, `이전 페이지`·`음성재생`), 위 메뉴 단추(`목차 메뉴`·`뷰어 종료`·`책갈피 설정`·`메뉴`), 화면 밖 옆 메뉴(`표지 이미지 레 미제라블 3(한글판) 빅토르 위고`, 책갈피·하이라이트·메모 수, 보기 설정), 목차(`7 3. 할아버지와 손자` 등, 번호는 장 순서). 메뉴를 닫아도 이 글자들은 그대로 있다. `7 / 12` 의 12 는 목차 장 수다(장 안 쪽 번호는 없다).
- **Readblio**(`readers/EcoViewer.kt`, `ScreenReader` 상속): 서재 칸은 모양으로 찾고(표지·반납일, 진행률은 버림), 웹 화면은 내용 바뀜 알림의 요소에서 가장 바깥 `WebView` 를 붙잡아 두었다가(`onContent`, 읽는 화면에 새로 들어올 때마다 다시) 잠잠해지면 표지 단추와 장 순서를 읽는다. 표지 단추 글자는 서재에서 본 제목·목록의 책 제목 가운데 가장 긴 앞부분을 제목, 나머지를 저자로 나눈다.
  - **PDF 책**(2026-11-07 대출 6권 중 2권: 『셜록 홈즈 전집 2』 348쪽, 『박영규 선생님의 만화 조선왕조실록 2』 212쪽): `ViewerActivity` 가 assets 의 `PdfViewer/minified/web/viewer.html`(이씨오가 고친 pdf.js, `<title>PDF 뷰어</title>`)을 연다. `epub.eco.co.kr`·`/book_content/<contentKey>.pdf` 요청은 앱이 가로채(`i3.j.shouldInterceptRequest`) assets 와 DRM 라이브러리 `com.drminside.opsclientv2.OpsPdf` 로 푼 바이트를 내준다(그 주소는 실제로 없다). 고친 pdf.js 에는 PDF 정보의 제목을 문서 제목에 쓰는 코드가 없고(`setTitleUsingUrl` 만), 서버 `INIT` 응답은 웹뷰 localStorage `init-<contentKey>` 에만 둔다. 접근성 트리: HTML id 가 그대로 보인다(`pageNumber` `1`, `numPages` `/ 348`, `outlineView` 의 목차 `1. 셜록 홈즈` … `아서 코난 도일`, 도구 단추). 웹 화면 요소의 덧정보 `SUPPLEMENTAL_DESCRIPTION_KEY=PDF 뷰어`, 창 제목은 앱 이름. 끝 쪽까지 읽고 서재를 새로고침해도 진행 막대는 0. 서재 목록 보기는 화면에 보이는 칸만 트리에 나온다(6권 중 위 5칸, 내린 뒤 4칸).
  - 에뮬레이터에서 확인: 격자 보기 서재를 본 뒤 칸을 누르자 `레 미제라블 3(한글판)`·저자 `빅토르 위고`·58%(7/12)로 들어왔고 표지는 서재에서 잘렸다. 서재로 돌아오자 반납일 2026-11-14, 목록 보기로 다시 열어 목차에서 다음 장으로 옮기자 66%(8/12). 홈 함께 읽는 책에 `이씨오 범용뷰어 · 66% 읽음 · 반납 7일 남음`.

### 북큐브 `com.bookcube.bookplayer` (2026-11-14, 에뮬레이터 `CremaPebble_A11_Play`(안드로이드 11), Play 스토어 3.0.43 (206), minSdk 24·targetSdk 36, 경산시립 멀티전자도서관 계정, **지원**)

- **받기**: Play 스토어(북큐브네트웍스, 50만 회 이상)로 `CremaPebble_A11_Play` 에 깔았다. 분할 APK 아님, 라이선스 확인 없음. 로그인 없이도 내서재에 무료 책 6권이 있다.
- **코드**(jadx, 일반 View 와 RecyclerView): 내서재 `ui.BookShelfActivity`(위 탭 `내서재`·`도서관`(웹 화면, 도서관 고르기·로그인·대출), 목록 칸 `book_list_row`, 표지형 칸 `book_grid_row`). 목록 칸 그리기 `BookListAdapter`: 제목 `row_text`(미리보기 책 `service_type 4` 는 `[미리보기]` + 제목), `row_text2` = `저자 | 출판사`, `down_progress_text` = 읽은 %(`read_progress`), `row_text3` = 대여 기간 `setExpireText`(`yyyy-MM-dd HH:mm` + ` 만료`, 받기 전 대여는 `다운로드 시점으로부터 N일`), `row_text4` = 도서관 이름(`service_type 3`·`11`). 받지 않은 칸·기간 지난 칸은 `down_back_color`·`list_img_down_icon` 을 보인다. 왼쪽 위 딱지 `list_icon`(`list_file_type_icon` `EPUB`·`PDF`·`MP3`·`IMG`, 받고 안 읽은 책은 `list_img_ribbon_icon` `NEW`). 책 그림은 `Android/data/com.bookcube.bookplayer/files/bookimg` 라 다른 앱이 읽을 수 없다.
- **칸 누르기**: 줄 전체(이름 없는 `LinearLayout`)가 누른 요소로 온다. 받지 않은 칸은 `ViewNextBookActivity`(`책파일 다운로드 중입니다.`, 대출 책 약 85초) 뒤 읽는 화면, 받은 칸은 `LoadActivity` 뒤 읽는 화면. 표지형 칸은 `grid_click_layout`(글자 없음, 반납일은 표지 위 띠 `grid_img_line_text`).
- **읽는 화면**: `Epub30ViewerActivity`(화면 캡처 막힘). 본문은 그림(`bookPage`), 아래 `addInfoLeft`·`addInfoRight`(뷰어설정 › 하단 좌/우 정보 표시: 챕터명·페이지 정보·현재 시각·표시 안함, 처음은 왼쪽 챕터명·오른쪽 페이지 정보 `7/37(19%)`). 가운데를 누르면 메뉴가 **따로 액티비티** `EpubMenuActivity`(PDF 는 `PdfMenuActivityGL`): 위 `bookTitle`, 아래 `progressRatio` `7/37(19%)`·`첫 페이지`·`이전 권`·`다음 권`·목차·스크랩·서평·보기설정·뷰어설정. 본문 그림 크게 보기 `ImageViewerActivity`.
- **Readblio**(`readers/Bookcube.kt`, `ScreenReader` 를 상속한 `BookcubeReader`): 메뉴 액티비티와 그림 보기도 읽는 화면으로 둔다(메뉴를 띄운 동안도 읽은 시간, 메뉴 제목으로 책). 받지 않은 칸은 눌러도 받기만 할 수 있어 읽는 화면이 열려야 편 것으로 본다(`openOnViewer`). 표지는 북큐브 검색의 원본, 인터넷이 안 되면 서재에서 딱지째.
  - 에뮬레이터에서 확인: 도서관 탭에서 경산시립 멀티전자도서관에 로그인해 『우울해서 빵을 샀어』를 빌리자 리스트형 칸에 `경산시립 멀티전자도서관`·`2026-11-23 23:50 만료`. 받지 않은 칸을 누르자 받기 뒤 읽는 화면이 열려 제목·저자 `안드레아 카스프르작`·반납일 2026-11-23 으로 들어왔고, 메뉴에서 제목·1%, 서재로 돌아오자 서재에서 자른 표지가 붙었다(그때는 딱지 아래만 잘라 98×132, 지금은 검색 원본으로 바꾼다). 다시 서재 첫 칸으로 열어 2%. 홈 맨 앞 책에 `반납 9일 남음`·`북큐브`·`2% 읽음`.
  - PDF(같은 도서관 교재 『세상 편한 집밥』, 칸 딱지 `PDF`, 124쪽): 받기 뒤 `PdfViewerActivityGL`(요소는 `pdf_view` 하나, 글자 없음). 메뉴 `PdfMenuActivityGL` 에 `bookTitle`·`progressRatio` `2/124(2%)`. 누른 칸으로 제목·저자 `박미란`·반납일이 들어오고 진행률은 메뉴를 띄울 때 2%. 메뉴 없이 쪽만 넘기고 서재로 돌아오자 칸의 %로 4% → 9%.
  - 웹소설(북큐브 계정, 『포식으로 레벨업하는 군주님』 무료 1·2화): 서재 작품 칸 `포식으로 레벨업하는 군주님`·`아이박슨 | 연필`·`총 1화 ›`(진행 원 없음, 딱지 없음, `service_type 2`), 누르면 같은 `BookShelfActivity` 안에 위 막대 `serial_menu_title`(작품)·화 칸 `포식으로 레벨업하는 군주님 - 1화`·둘째 줄 `1화`·진행 원(그 화의 %). 읽는 화면은 EPUB 과 같고 메뉴 제목 `포식으로 레벨업하는 군주님 1화`·`이전 화`·`다음 화`. 서점에서 받아 `바로보기` 하면 `DownloadActivity` → `ViewNextBookActivity` → 읽는 화면(서재 칸 없음): 책 모름으로 열었다가 메뉴에서 `… 2화` 로. 처음엔 작품 한 권 + 읽는 화로 만들었다가 사용자 결정으로 화마다 한 권으로 바꿨다. 화 칸에서 열자 `포식으로 레벨업하는 군주님 2화`·`아이박슨`·20%·표지.
  - 웹툰(『사상최강의 데릴사위』 1화): 서점 웹 화면(`BookShelfActivity` 안, HTML `view-header`·`viewer`·`view-footer`)에서 바로 본다. 위 막대에 `1화` 뿐(작품 제목은 그 전 작품 화면에만), 그림은 설명이 uuid. 사용자가 제외하기로 했다.
  - 표지 원본(같은 날): 딱지 `list_icon`(`list_file_type_icon`·`list_img_ribbon_icon`)과 표지 `list_img` 는 다른 요소지만 화면 캡처에는 겹쳐 찍힌다. 앱 코드(`hyoyeon.job.BookImgDownloader`)의 표지 주소 `bookimg.bookcube.com/{150|200|270}/<책번호 앞 4자리>/<책번호>.jpg`(웹소설 `serialimg…`). 책번호는 서재 화면에 없고 앱 데이터(`Android/data/…/bookimg`)는 읽을 수 없어, 공개 검색(서점 `site=book`, 웹소설 `site=novel`)의 결과 칸(표지 그림 대체 글 = 제목, 글자 줄 제목·저자·출판사)에서 찾는다. 에뮬에서 『세상 편한 집밥』(181200079, 270×309)·『포식으로 레벨업하는 군주님 2화』(작품 sf6719, 270×411)가 딱지 없는 원본으로 바뀌었다.
  - 시험 중 알게 된 것: mobile-mcp(mobilecli `DeviceServer`)·`uiautomator` 가 UiAutomation 을 잡고 있는 동안 다른 접근성 서비스가 풀린다(`dumpsys accessibility` 의 `Bound services:{}`). 그 프로세스를 끝내면 다시 붙는다.

### PocketBook reader `com.obreey.reader` (2026-11-28, 에뮬레이터 `CremaPebble_A11`(안드로이드 11), Play 스토어 5.66.2.44246 (56600200), minSdk 26·targetSdk 36, **지원**)

- **받기**: Play 스토어(Pocketbook International SA, 1천만 회 이상, 무료)로 `Pixel_Tablet` 에 깔아 분할 APK 셋(base·arm64·xhdpi)을 꺼내 `CremaPebble_A11` 에 깔았다. 처음 열 때 개인정보처리방침·이용약관 동의 창, 첫 책을 열면 손가락 안내 화면(움직이는 동안 `uiautomator dump` 가 실패한다). 앱 화면에 한국어가 없다.
- **코드**(jadx): 홈 탭 `bookshelf.ui.home.HomeActivity`, Books 탭 `bookshelf.ui.library.LibraryActivity`, 읽는 화면 `com.obreey.bookviewer.ReaderActivity`. 책 DB `books.db` 는 `AppDirs.getDatabaseDirectory`: 앱 데이터 `databases` 또는 `<sdCardDir>/<외부 자원 폴더>` 인데 `StartActivity` 가 `sdCardDir` 을 `getExternalFilesDir`(`Android/data/com.obreey.reader/files`)로 두어 안드로이드 11 부터 읽을 수 없다. Provider(`prefs`·`appwidgets` 표지·`opds`)는 모두 내보내지 않는다. `LauncherBookOpenActivity`(내보냄)는 `open_by_id` 에 PocketBook 의 책 번호를 받아 그 경로를 `file://` 로 `StartActivity` 에 넘긴다.
- **화면**(uiautomator): 홈 탭 `Last opened book` 칸 `cardContent` 에 `thumbnail`(속 그림 `android:id/icon`)·`tv_title`·`tv_authors`·`tv_format`·`tv_progress`, `Last added books` 줄은 `thumbnail` 만. Books 탭 목록 보기 칸 `root_layout` 에 같은 이름(`swipe_view` › `book_item`), 격자 보기(`GridView books`)는 `thumbnail` 만. 읽는 화면은 `the_frame`(`Reading screen`) 하나, 가운데를 누르면 같은 창에 위 막대 `ll_top`(`title_view_book`)·아래 `tv_pages` `1 / 20`·`tv_progress` `(5%)`·설정 단추 줄(이름 `tv_title` `Text`·`View`…).
- **Readblio**(`readers/PocketBook.kt`, 바탕 `ScreenReader` 그대로): 요소 이름 선언과 표지 자리(`thumbnail` 안 그림)만. 홈을 잠깐만 보고 `Last opened book` 을 누르기도 해서 표지는 바로 자르되 찍은 뒤 다시 읽어 자리가 같은 칸만(`eagerCovers`·`recheckCovers`).
  - 에뮬레이터에서 확인(`tools/emu/watch-flows/pocketbook.sh`): Books 탭 목록 보기 칸을 누르자 『은빛 마법사의 각성 (1화 ~ 2화)』가 새 책으로 들어오고 표지는 여백 없이 잘렸다. 메뉴에서 30%, 서재로 돌아오자 25%. 홈 탭 `Last opened book` 칸으로 다시 열자 맨 앞으로, `Last added books` 의 표지만 있는 칸으로 연 『표지 있는 책』은 메뉴를 띄우자 그 제목으로 들어왔다(저자 없이).
  - 이미 다른 앱(KOReader)으로 넣은 같은 제목·저자의 책(`시험 책`·`홍길동`)은 그 책으로 잡혔다(공통 규칙).

### 네이버 시리즈 `com.nhn.android.nbooks` (2026-12-01, 갤럭시 A23(안드로이드 14), Play 스토어 26.112.0 (26112011), minSdk 26·targetSdk 36, **지원**)

- **받기**: Play 스토어(NAVER WEBTOON, 무료·인앱 구매)로 갤럭시 A23 에 깔았다(분할 APK: base·arm64·xxhdpi·언어). 처음 화면이 `네이버로 로그인` 이라 사용자가 로그인했다. 무료 회차로 시험: 웹소설 『1달러로 산 망한 나라가 1,000조를 벌어옴』 1화, 만화 『나츠메 우인장 [단행본]』 1권(`무료로 첫권보기`).
- **매니페스트**: 홈 `com.naver.series.feature.main.MainActivity`(아래 탭 홈·무료박스·이벤트·검색·보관함), 작품 상세 `feature.contents.home.ContentsHomeActivity`, 받은 화 목록 `locker.storage.volume.ContentFileStorageActivity`, 읽는 화면 `feature.viewer.novel.activity.NovelViewerActivity`·`feature.viewer.comic.ui.viewer.ComicViewerActivity`. 옛 EPUB 뷰어 `old.com.nhn.android.nbooks.viewer.activities.PocketViewerEpub2Activity`·`PocketViewerEpub3Activity`·`PocketViewerCardBookActivity` 가 남아 있지만 리소스에 그 화면의 요소가 없고 앱에서 여는 길을 찾지 못해 넣지 않았다(앱 홈은 NOVEL·COMIX 두 갈래뿐).
- **화면**(uiautomator): 보관함 탭 `locker_tabs`(최근 본·대여･소장·관심·독서노트·다운로드). 최근 본은 Compose 라 요소 이름이 없고 칸이 단추 둘: 왼쪽 설명 `<제목>, 새 회차 업데이트, 매일10시무료 적용, 작가 차세나, 방금 본, 새 이야기 99+`(누르면 작품 상세), 오른쪽 `이어보기 1화, <제목>`(누르면 읽는 화면). 표지는 칸 왼쪽(갤럭시 174×253px). 다운로드는 옛 뷰: 칸 `textview_title`·`textview_volume_number`(`총 1화`)·`imageview_home_list_item_thumbnail`, 누르면 받은 화 목록(위 `toolbar_title` 작품 제목, 화 칸 `volume_title` `1화`·`remain_date` `2일 23시간 남음`). 작품 상세 머리 단추 설명 `<제목> 노블 현판 차세나`·`나츠메 우인장 [단행본] 코믹스 드라마 YUKI MIDORIKAWA` 다음에 `총 182화`·`총 33권` 글자, 화 칸 `182화 전 세계를…`·단추 `다운로드, 무료, 1권`, 아래 `이어보기`(`1화 남들이 버린…`)·`무료로 첫권보기`. 읽는 화면은 빈 그림으로 찍히고 요소가 `compose_epub_view`(웹소설)·`toonviewer_cut_view`(만화) 뿐, 가운데를 누르면 위 `viewer_title`·`viewer_display_volume`(`1화`·`1권`), 아래 웹소설 `text_seekbar_percent` `0%`, 만화 `viewer_seekbar_percent` `0/199`.
- **Readblio**(`readers/NaverSeries.kt`, `DetailReader` 를 상속한 `NaverSeriesReader`): 위 화면들을 칸으로 읽고, 작품 상세는 1초마다 기억해 그 상세에서 연 읽는 화면을 그 작품으로. 상세도 누른 칸도 없이 서재 화면에서 열리면 책 모름(메뉴 제목을 읽으면 열린 때부터).
  - 보관함 링크(2026-12-02): 매니페스트의 `naverbooks` 스킴(호스트 `mylibrary`·`library`·`home` 등, 경로 `/recent`·`/storage`·`/lendorown`·`/favorite` 등). 갤럭시에서 홈 탭·보관함 › 다운로드 탭에 둔 채 `naverbooks://mylibrary/recent` 를 보내자 보관함 › 최근 본이 열렸다. `naverbooks://home` 은 홈 탭이 아니라 보관함이 떴다. 기기 언어를 영어로 바꿔도 앱 화면은 한국어 그대로다(번역 없음).
  - 갤럭시 A23 에서 확인: 최근 본 웹소설 `이어보기` → 열리자 뜬 메뉴의 제목으로 새 책(`1화`), 최근 본 칸 → 작품 상세 → `이어보기` → 읽는 화면이 열린 때 상세의 작품으로, 최근 본 만화 `이어보기` → 책 모름이었다가 1.5초 뒤 메뉴 제목으로 열린 때부터 『나츠메 우인장 [단행본]』(`1권`), 다운로드 칸 → 받은 화 목록 → `1권` → 그 작품. 『나츠메 우인장 [단행본]』은 메뉴 제목으로만 들어왔는데 검색에서 작가 `YUKI MIDORIKAWA` 가 붙고 표지가 원본으로 바뀌었다. Compose 단추(최근 본·상세)를 누를 때는 누름 알림이 오지 않았다(다운로드 탭·받은 화 목록의 옛 뷰는 온다). 책별 오늘 읽은 시간은 보지 않았다 **(미확인)**. 크레마 페블에서는 시험하지 않았다 **(미확인)**.

### 카카오페이지 `com.kakao.page` (2026-12-01, 갤럭시 A23(안드로이드 14), Play 스토어 7.34.0.6616 (29006616), minSdk 29·targetSdk 36, **지원**)

- **받기**: Play 스토어(Kakao Entertainment Corp., 무료·광고·인앱 구매)로 갤럭시 A23 에 깔았다(base 하나 121MB). 처음 권한 안내 뒤 카카오계정 로그인(사용자가 했다). 결제 없이 시험: 웹툰 『무빙』 3화(기다무)·『로열 셰프 영애님』 01화, 웹소설 『최강 패밀리가 왔다!』 1화(`뷰어로 첫 화 보기`). 사용자가 `카카오 스토리` 라고 한 것은 SNS 카카오스토리(`com.kakao.story`)가 아니라 이 앱이었다.
- **매니페스트**: 홈·보관함 `com.kakaoent.presentation.gnb.GnbActivity`(아래 탭 홈·요일연재·알림·선물함·보관함), 작품 상세 `contentshome.ContentsHomeActivity`, 검색 `search.SearchActivity`, 읽는 화면 `viewer.ViewerActivity`(웹소설 EPUB, 메뉴는 Compose)·`viewer.image.UserComicViewerActivity`(웹툰)·`viewer.epub.activity.UserEpubViewer2Activity`·`viewer.slide.activity.UserSlideViewerActivity`·`viewer.talk.UserTalkViewerActivity`·`viewer.audio.UserAudioPlayerViewerActivity2`·`viewer.video.UserVideoViewerActivity`, 중계 `viewer.ViewerFallbackRelayActivity`, 시작 화면 `com.kakao.page.activity.SplashActivity`. 링크는 `SchemeActivity` 가 `https://link-page.kakao.com` 을 받는다(특정 작품 열기는 시험하지 않았다).
- **화면**(uiautomator): 보관함은 옛 뷰라 요소 이름이 있다. 위 탭(최근 본·내 서재·좋아요·구매 작품·다운로드)·거르기(전체·웹툰·웹소설·책), 칸 `layoutContents`(설명 `작품, 무빙, 기다무, 웹툰, 액션, 작가 강풀, 23년 10월 03일 열람, …`)에 `ivThumbnail`(갤럭시 225×321px, 위에 딱지 `layoutBadgeInfo` ComposeView)·`tvTitle`·`tvSubtitle`(`웹툰   액션   강풀`, 공백 셋)·`tvDescription`·`ivIcon`(`이어보기`). 홈 추천 칸도 `layoutContents`·`tvTitle`·`ivThumbnail` 이지만 `tvSubtitle` 이 없다. 작품 상세 머리 `lay_summary` 에 `thumbnail`(설명 `작품 섬네일 크게보기`)·`lay_info` 안 `title`·`author`(설명 `작가 강풀`)·`category`·`genre`. 회차 칸도 `title`·`thumbnail`(설명 `섬네일 크게보기, <화>`), 아래 `lay_continue` 안 `lay_info` 에 `이어보기`·`title`(`3화 영웅`). 아래로 밀면 머리가 접혀 `lay_summary` 가 트리에서 빠진다. 웹소설 작품은 `첫 화 보기` 탭(그 화면 캡처를 막는다)이 처음이고 열자마자 그 탭으로 밀려 머리가 접힌다. 웹툰 읽는 화면: 가운데를 누르면 위 `viewer_menu_title`(화 이름만)·아래 `seekbar_current_page`/`seekbar_total_page`(그 화의 쪽). 웹소설 읽는 화면: 본문은 `WebView`, 메뉴 `viewerMenuLayout`(Compose) 의 `뒤로가기` 단추 옆 글자 `최강 패밀리가 왔다! 1화`, 아래 `페이지 위치 조절기, 총 17 페이지`. 처음 여는 화면마다 튜토리얼 창(`exit_guide` `닫기`)이 뜬다.
- **Readblio**(`readers/KakaoPage.kt`, `DetailReader` 를 상속한 `KakaoPageReader`): 보관함 칸(`layoutContents` 이고 `tvSubtitle` 이 있는 것만)·작품 상세 머리(`lay_info` 에 `title`·`author` 가 다 있는 것)로 책을 안다. 누른 칸은 읽는 화면이 열려야 편 것으로(`openOnViewer`), 칸이 아닌 것(거르기·탭)을 누르면 앞서 누른 칸을 잊는다. 상세의 머리가 접혀도 상세 화면에 있는(상세에서 넘어오는) 동안은 그 작품(`keepsHidden`). 둘 다 없이 읽는 화면이 아닌 곳에서 열리면 책 모름(웹소설은 메뉴 제목을 읽으면 열린 때부터 그 작품. 끝이 `1화`·`외전 3화`·`프롤로그`·`에필로그` 인 것만 나눈다), 읽는 화면에서 읽는 화면으로(다음 편) 넘어가면 같은 작품.
  - 갤럭시 A23 에서 확인: 웹소설 작품 상세(머리 접힘) → `이어보기` → 열린 때부터 『최강 패밀리가 왔다!』(작가 `고은채`, 메뉴에서 `1화`). 보관함 최근 본(웹툰 거르기) 『무빙』 `이어보기` → 그 작품(`강풀`, `3화 영웅`), 『로열 셰프 영애님』 `이어보기` → 그 작품(`앤트스튜디오,리샤`, `로열 셰프 영애님 01화` → 고친 뒤 `01화`). 세 작품 모두 보관함 칸에서 딱지째 표지가 잘렸다. 앞서 웹소설 거르기에 작품이 하나뿐일 때 아래 `보관함` 탭을 누르자 화면 전체가 그 칸으로 읽혀(아래 탭이 목록 자리에 겹친다) 다음에 연 웹툰이 그 웹소설로 들어갔다: 칸을 `layoutContents` 로만 보게 고친 뒤 같은 순서에서 탭 누름은 빈 누름, 다음 `이어보기` 는 맞는 작품. 카카오페이지를 다시 연 직후 등 `이어보기` 누름이 칸 없이 온 적이 두 번 있다(누르자마자 앱이 작은 창 `dr` 을 띄워 보관함 창을 다시 찾지 못한 것으로 보인다): `이어보기` 단추 누름은 방금 읽어 둔 보관함 칸 가운데 그 자리가 든 칸으로 보게 한 뒤 같은 순서(Readblio 홈 → 카카오페이지 → 바로 `이어보기`)에서 그 작품으로 들어왔다.
  - 책별 읽은 시간: 보관함에서 연 『무빙』을 6분 열어 둔 뒤 Readblio 책 상세에 `6분` 이 붙었다(웹툰 읽는 화면이 사용 기록의 읽는 화면으로 잡힌다). 다른 작품(『로열 셰프 영애님』 1분 남짓)에는 붙지 않았다(하루 5분 미만은 상세에 보이지 않는다).
  - 기기 언어를 영어로 바꾸면 카카오페이지도 영어 화면이다: 보관함 `Library`, 위 탭 `Recent`·`Bookshelf`·`Liked`·`Purchased`·`Downloaded`, 거르기 `All`·`Comic`·`Novel`·`Book`, 칸의 `이어보기` 는 `Continue`, 둘째 줄 `Novel   Romance Fantasy   고은채`(장르에 띄어쓰기가 있어도 칸 사이는 공백 셋), 상세 표지 설명 `Enlarge thubnail`(오타 그대로), 웹소설 메뉴의 뒤로가기 설명 `Go back`. 요소 이름은 같다. 처음에는 상세 표지·웹소설 메뉴 제목을 한국어 설명(`작품 섬네일 크게보기`·`뒤로가기`)으로 찾아 영어 화면에서 놓치므로, 머리 묶음 `lay_summary` 의 `thumbnail`·메뉴의 첫 단추와 같은 줄로 찾게 고쳤다. 영어 화면에서 보관함 Novel `Continue` → 『최강 패밀리가 왔다!』·`1화` 확인. 작품·화 이름은 영어 화면에서도 한국어 그대로다.
  - 보관함 링크: 앱 코드(jadx, `presentation.navigation.PathType`·`SchemeActivity`)에서 `kakaopage://open/inven/<탭>` 을 찾았다. 갤럭시에서 홈 탭에 둔 채 `kakaopage://open/inven/recent` 를 보내자 보관함 › 최근 본이 열렸다(거르기는 마지막에 둔 `웹툰`). `kakaopage://inven`·`kakaopage://open/inven?tab=recent`·`open/storage`·`open/library` 는 업데이트 안내 창.
  - 책(`UserEpubViewer2Activity`)·슬라이드·톡 뷰어는 무료로 열 작품을 찾지 못해 보지 않았다 **(미확인)**. 크레마 페블에서는 시험하지 않았다 **(미확인)**.

### Perfect Viewer `com.rookiestudio.perfectviewer` (2026-12-04, 에뮬레이터 `CremaPebble_A11_Play`(안드로이드 11), Play 스토어 5.0.4.5 (30000738), minSdk 19·targetSdk 36, **지원**)

- **받기**: Play 스토어(Rookie001, 500만 회 이상, 무료·광고)로 `CremaPebble_A11_Play` 에 깔았다(base 하나 15MB). 처음 열면 외부 저장소 허용 안내(에뮬에서는 `appops set … MANAGE_EXTERNAL_STORAGE allow`)·간단 설정·프로그램 정보 창·메인 메뉴 버튼 안내가 차례로 뜬다. 시험 파일은 PIL 로 만든 CBZ 셋(`/sdcard/Comics/원피스 01권.cbz`·`나루토 03.cbz`·`Blue Period v02.cbz`, 8쪽, 첫 쪽 색만 다르다).
- **매니페스트**: 실행 화면 `TStartup`(`file`·`content`·`smb`·`ftp`·`sftp` 보기를 받는다) → 읽는 화면 `viewer.TViewerMain`(·`TViewerMain1`), 파일 탐색기 `TFileBrowser`, 책장 `TBookshelf`, 다운로드 관리자 `TDownloadManager`, 즐겨찾기 `TFavoritesBrowser`. 앱을 열면 서재가 아니라 읽는 화면이 바로 뜨고(처음에는 빈 화면과 터치 영역 안내) 다시 열면 마지막 책을 이어 연다.
- **화면**(uiautomator): 읽는 화면은 `MainLayout` › `PageLayout` › `viewer`(View 하나, 글자 없음)와 위 가운데 메뉴 단추 `imageButton1`. 가운데를 누르면 같은 액티비티 안에 메인 메뉴(탭 여섯, 첫 탭 `파일 탐색기`·`책장`·`열기`…, 히스토리 탭 칸 `ItemFileName` 은 `/storage/emulated/0/Comics/원피스 01권` 처럼 확장자 없는 전체 경로·`ItemPageNo` `3 페이지`), 아래 가운데를 누르면 탐색 바(파일 이름 `textBookTitle` `원피스 01권.cbz`, 쪽 그림 줄 `ThumbListView`, 쪽 `textView1` `8`·`seekBar1`·`textView2` `3`, 아래 단추 줄 `QuickBarButtons`). 오른쪽에서 왼쪽으로 넘기는 만화 모드에서는 왼쪽 칸이 전체 쪽, 오른쪽이 지금 쪽이었다. 파일 탐색기는 위 막대 제목 `label_title`(`Comics`, 맨 위는 `0`)·부제 `label_subtitle`(`/storage/emulated/0`)이 지금 폴더이고, 칸(목록·큰 목록·격자 세 보기)에 그림 `ItemImage`(만화도 `ZIP` 아이콘. 읽은 비율 막대는 그림 위에 그려져 글자가 없다)·이름 `ItemFileName`(확장자 숨김)·날짜 `ItemFileDate`·크기 `ItemFileSize`(파일 칸, 목록 보기만). 책장은 책장 폴더(`책장 폴더 관리` 로 더함)의 책을 칸 `BookImage` 로 그리고 제목도 그림 안이라 글자가 없다.
- **기록 DB**: Perfect Viewer 는 저장소 쓰기 권한이 있으면 DB 를 공유 저장소 `PerfectViewer/perfectviewer.db`(`thumbdata.db` 와 함께, `.nomedia`)에 둔다(없으면 앱 전용 폴더, 코드 `ApplicationContext.checkDatabase`). 제공자는 비공개 FileProvider·startup 뿐이다. 표는 책장 `bookfolder`(전체 경로 `book_path`·표지 그림)·읽은 기록 `bookhistory2`(`relative_path`·`file_name`·`last_date`(ms)·`read_page`·`total_page`·`book_direction`)·책갈피 `bookmark`·`bookshelf`. 읽은 기록은 책을 열 때·쪽을 넘길 때마다·닫을 때 그 책 줄을 다시 쓴다(`THistoryManager`, `insertWithOnConflict` 로 바꿔 넣어 줄 번호도 바뀐다). 마지막 책을 이어 열 때는 쪽을 넘길 때까지 쓰지 않는다. `relative_path` 는 책장 폴더(`Config.GetFileBookshelfFolder`, 설정에 있다)·서버·저장소 뿌리 뒤만이다(`Global.extractRelativePath`: `/원피스 01권.cbz`, `/ComicA/01.zip`). 그림 폴더는 폴더가 한 줄이고 `file_name` 이 지금 그림, 압축 파일은 `file_name` 이 그림 순번. `read_page` 는 1부터(탐색 바의 지금 쪽과 같다). 저널은 쓰는 동안만 내용이 있다(평소 0바이트).
- **Readblio**(`readers/PerfectViewer.kt`, `ScreenReader` 를 상속한 `PerfectViewerReader`, KOReader 처럼 `readsContent` 끔): 화면은 읽지 않는다. 읽는 화면이 앞에 와 잠잠해질 때(새로 연 책의 줄이 그 뒤에 적히기도 해 1.5초 간격으로 두 번 더)와 홈으로 돌아올 때 DB 를 Readblio 캐시에 복사해(쓰는 중이면 버림) 최근 20줄을 읽고, 경로를 책장 책의 전체 경로 가운데 끝이 같은 것과 저장소 뿌리 + 경로 가운데 실제로 있는 것 하나로 되찾는다. 지난번에 맞춘 뒤 쓴 줄들은 오래된 것부터 앞 줄의 때(앞 책을 닫은 때)에 편 것으로(첫 줄은 읽는 화면이 열린 때), 읽는 화면에 있는데 맨 위 줄이 편 책 기록과 다르면 읽는 화면이 열린 때에 편 것으로. 책은 그 파일로 넣은 책 → 파일 없이 같은 제목으로 넣은 책 → 새 책.
  - 처음 판(같은 날)은 화면을 읽었다(파일 탐색기 칸 이름으로 지금 폴더의 파일 찾기, 책장·이어 열기는 탐색 바의 파일 이름). 탐색 바를 띄우는 것은 흔한 동작이 아니라 이어 읽는 책·진행률이 거의 들어오지 않아 DB 로 바꾸고, 책 파일 읽기가 꺼져 있으면 화면도 읽지 않기로 했다.
  - 에뮬레이터에서 확인: DB 를 받아 보니 쪽을 넘길 때마다 그 책 줄의 때·쪽이 바로 바뀌었다(3→5쪽). Readblio 홈 → Perfect Viewer 열기(마지막 책 『Blue Period v02』 이어 열기, DB 줄은 그대로) → 읽는 화면이 열린 때에 그 책(12%, 1/8쪽), `file://` 로 `ComicA/01.zip` 을 열고 한 쪽 넘김 → 『01』 이 파일 `/storage/emulated/0/ComicA/01.zip`·표지·100%(3/3)로, Readblio 홈에서 『나루토 03』 을 눌러 열고 한 쪽 넘긴 뒤 홈 → 그 책이 맨 앞·50%(4/8).
  - 다시 시험(같은 날): 읽는 화면에 들어왔을 때 한 번만 맞추면 새로 연 책의 줄이 아직 적히지 않아 홈으로 돌아올 때까지 앞 책으로 셌다 → 두 번 더 맞추게 해 파일 셋을 잇달아 열 때마다 읽는 화면에서 바로 그 책. 그림 폴더(`Manga/원피스 1권`) → 폴더 이름·지금 그림 경로·66%(2/3). 탐색 바의 다음 파일 단추로 『나루토 03』 → 『Blue Period v02』 → 홈에서 『Blue Period v02』 가 『나루토 03』 의 마지막 줄을 쓴 때(마지막 쪽을 넘긴 때)부터. 책 파일 읽기를 끄자 아무것도 들어오지 않고 홈에 책 파일 읽기 안내 창이 떴으며, 다시 켜고 홈으로 오자 꺼진 동안 읽은 책이 그때 연 읽는 화면의 때부터 들어왔다.
  - 크레마 페블 실기기·SD 카드의 파일·EPUB·PDF·그림 폴더는 시험하지 않았다 **(미확인)**.

### 윌라 `kr.co.influential.youngkangapp` (2026-12-05, 에뮬레이터 `CremaPebble_A11_Play`(안드로이드 11), Play 스토어 3.9.110 (894), minSdk 24·targetSdk 36, **지원**)

- **받기**: Play 스토어(인플루엔셜, 무료·구독)로 `CremaPebble_A11_Play` 에 깔았다(base 하나 98MB). 로그인(구글)은 사용자가 했다. 결제 없이 시험: 전자책 『GOD PARTS 1 무료체험판』(노란벽돌길)·『GOD PARTS 1』 미리보기, PDF 『2024 hoa 무료 동영상 강의를 제공하는 전산회계운용사 2급 실기』 미리보기·『박학다식 문해력 수학 초등 6학년 1단계(체험판)』(무료). 웹소설은 `PlayerActivity` 로 열려 낭독을 듣는 것이었다(글로 읽는 화면이 없다).
- **매니페스트**: 모든 화면이 `scene.activity.MainActivity` 안의 조각(홈·내서재·검색·책 상세)이고, 전자책 읽는 화면만 `scene.activity.epub.ui.ViewerMainActivity`(EPUB·PDF 둘 다, 안의 조각이 `fragment_pdf_*` 로 다르다. `FLAG_SECURE`, 캡처하면 빈 그림. 접근성 글자는 읽힌다), 오디오북·웹소설은 `PlayerActivity`. 제공자(Provider)는 모두 내보내지 않은 라이브러리 것뿐이다(사진 자르기 FileProvider·androidx startup·Facebook·Airbridge·Firebase·Sentry). 책·진행률을 다른 앱에 내주는 창구가 없어 화면으로만 안다.
- **화면**(uiautomator): 내서재 › 읽고 있는 책·검색 결과 칸(설명 `<제목>, <종류>`)에 표지 `image_view_cover`·종류 `text_view_content_type`(`전자책`·`오디오북`·`웹소설`)·제목 `text_view_title`. 책 상세는 머리 `constraint_layout_content` 안 `text_view_title`·`text_view_author`, 표지 넘기기의 `image_view_main_cover`·종류 딱지 `text_view_type`, 읽기 단추 `constraint_layout_play`(글자가 `이어보기 (0%)`·`미리보기` 등으로 바뀐다). 모든 탭·상세 위 아래 막대 `constraint_layout_player` 에 그림 `mini_group_image`·장 `mini_subtitle`·제목 `mini_group_title`·진행률 `text_total_percent`(`· 1%`)와, 전자책이면 `보기` 단추 `button_epub_open`(오디오북은 재생 단추 `mini_btn_play`). 읽는 화면은 가운데를 누르면 메뉴: 장 이름 `text_view_list_title`·진행률 `text_view_current_percent`(`1%`)·쪽 `text_view_page`(`(1 / 81)`). 책 제목은 EPUB 읽는 화면 어디에도 없다. PDF 는 같은 요소 이름에 메뉴 위 `text_view_list_title` 이 책 제목·아래 `text_view_current_percent` `6%`·`text_view_total_percent` `(1 / 18)`(미리보기는 위 막대에 `미리보기` 뿐)이지만, EPUB 과 같은 이름이라 위 글자를 제목으로 쓰지 않는다. 검색 칸은 PDF 책도 종류가 `전자책` 이고, 상세의 종류 딱지(`linear_layout_type` 의 `text_view_type`, 표지 아래에 겹친다)만 `PDF`·버튼은 `PDF 미리보기`·`PDF 무료 보기`.
- **E-ink 모드**(코드, jadx): `EReaderDetector.isEReader()` 가 `Build.MODEL` 을 서버가 내려 준 이북리더기 목록과 맞춘다. 설정 `WELAAA` 의 `IS_EINK_DEVICE` 가 있으면 그 값이 우선이고, E-ink 모드 스위치 `buttonEinkMode` 는 `isEReader()` 일 때만 보인다. E-ink 모드는 같은 `MainActivity` 에 `윌라 E-ink` 머리와 읽고 있는 책 격자 `recycler_recent`(쪽 번호로 넘김)만 둔다. 칸 `constraint_layout_thumbnail_container` 안에 누를 곳이 둘: 표지 `layout_contents_cover`(`image_view_cover`, 받지 않은 책은 위에 받기 단추 `layout_download_button`)와 글자 `constraint_layout_info`(제목 `text_view_title`·`text_view_progress` `6% · 26.12.05`). 편집 중에는 `image_view_edit`. 받지 않은 책을 누르면 먼저 받고(모바일 데이터면 `이동통신망 사용 알림`) 읽는 화면을 연다. 읽는 화면·메뉴 요소는 일반 모드와 같다. 에뮬(루트되는 `CremaPebble_A11_Edit`)에서 `IS_EINK_DEVICE` 를 넣어 띄웠다.
- **Readblio**(`readers/Welaaa.kt`, `DetailReader` 를 상속한 `WelaaaReader`, `clickOnly`): 칸은 종류가 `전자책` 이거나 종류 글자가 없는 것(E-ink 모드)만, 상세는 종류가 `전자책`·`PDF` 인 것만(처음에는 `전자책` 만 받아 PDF 책 상세를 버렸다), 상세 표지는 종류 딱지 위까지. 받기 단추가 보이는 칸의 표지는 자르지 않는다(`coverOverlays`). 누른 칸·상세는 읽는 화면이 열려야 편 것으로(`openOnViewer`). 상세의 읽기 단추(`constraint_layout_play`) 누름은 칸으로 보지 않는다(PDF 시험에서 상세 뒤에 남은 검색 결과 칸 『…4학년 1단계(체험판)』 으로 읽혔다. 읽는 화면이 1초 안에 뜨면 그 칸이 상세보다 앞설 수 있었다). 아래 막대를 누르면 막대의 전자책(상세 위에서 눌러도 막대가 먼저): 누르자마자 앱이 작은 창을 띄워 누른 순간 막대를 못 읽기도 해서(두 번에 한 번꼴) 서재 화면이 바뀔 때마다 1초 간격으로 막대를 읽어 둔다. 서재 화면이 멈추면 막대의 진행률을 윌라에서 넣은 같은 제목의 책에 적는다(다른 앱에서 넣은 같은 제목의 책은 두지 않는다).
  - 에뮬에서 확인: 아래 막대 `보기` → 『GOD PARTS 1 무료체험판』. 검색 → 상세 → `미리보기` → 『GOD PARTS 1』(저자 `노란벽돌길`, 표지는 상세에서). 내서재 칸 → 상세 → `이어보기` → 다시 『GOD PARTS 1 무료체험판』, 저자가 채워짐. 읽고 나온 뒤 아래 막대의 `· 8%` 가 그 책 진행률로.
  - E-ink 모드(`CremaPebble_A11_Edit`, 사용자가 로그인): 칸 글자 쪽을 누르면 알림 글자(제목·`6% · …`)로 그 책, 표지는 받은 뒤 받기 단추 없이 잘렸다. 표지 쪽을 누르면 앱이 곧바로 작은 창을 띄워 누른 요소에서 칸을 못 찾고 알림 글자도 없어 책 모름이었다 → 방금 읽어 둔 칸 가운데 누른 표지가 든 칸으로 보게 고친 뒤 그 책.
  - PDF: 검색 → 상세 → `PDF 미리보기` → 『2024 hoa 무료 동영상 강의를 제공하는 전산회계운용사 2급 실기』(박명희), `PDF 무료 보기` → 『박학다식 문해력 수학 초등 6학년 1단계(체험판)』(`최수일,문해력 수학 연구팀`)·메뉴 6%·나와서 아래 막대 12%, 표지는 딱지 위까지. 상세의 단추를 누른 알림이 뒤에 남은 검색 결과 칸(『…4학년 1단계(체험판)』)으로 읽혔지만 읽는 화면이 열릴 때 상세의 책이 앞선다. 한 계정으로 두 에뮬에서 읽는 화면을 열면 `동시에 여러 기기로 이용할 수 없어요`(약 1분 뒤 다시).
  - 크레마 페블 실기기(윌라 서버 목록에 있어 E-ink 모드로 뜨는지) **(미확인)**.

### ComicDrive `com.zuarinware.comicdrive` (2026-12-21, 에뮬레이터 `CremaPebble_A11_Play`(안드로이드 11), Play 스토어 3.38 (121), minSdk 29·targetSdk 36, **지원**)

- **받기**: Play 스토어(Zuarinware, 무료)로 깔았다(base·arm64·ko·xhdpi 나눈 APK). 시험 만화는 직접 만든 CBZ(`Comics/` 폴더): ComicInfo 에 시리즈·권 번호·작가가 있는 `Star Pilot 01`·`02`(Test Writer), 파일 이름만으로 묶인 `Moon Knight 01`·`02`, 시리즈 없는 `Cat Detective v01`·`Lone Book`, 이름이 `원피스 01권`·`02권` 인 것.
- **화면**(uiautomator): 액티비티는 `MainActivity` 하나(Compose)이고 요소 이름(resource id)이 거의 없다. 읽는 화면은 테스트 태그가 그대로 요소 이름으로 오는 `reader` 요소(이름공간 없이)로만 가린다. 누름 알림(TYPE_VIEW_CLICKED)이 오지 않는다. 글자는 앱 리소스의 것: 표지 설명 `표지 보기`(`cover_viewer_open`), 쪽 `8페이지 중 4페이지`(`page_info`), 상세 머리 `이슈 1`(`series_issue_position`)·시리즈 칸 `전체 2권 중 1권`(`comic_detail_issue_position`)·`다음 이슈`·`이전 이슈`, 시리즈 화면 `2개 이슈`·`2권 중 1권 읽음`, 상세 읽음 상태 `읽음`·`읽지 않음`, 메뉴의 `이 시리즈의 이슈` 단추(시리즈 만화에만). Readblio 는 이 글자들을 ComicDrive 의 리소스에서 꺼내 쓴다(앱 언어를 따라 바뀌므로).
- **열기 길**: 모든 만화·최근 추가됨·홈 작은 카드·시리즈 화면의 줄·폴더 화면의 칸 → 만화 상세 → `읽기`·`계속 읽기`·`다시 읽기`. 홈 `계속 읽기` 큰 카드의 단추만 바로 읽는 화면. 권을 다 읽으면 아래에서 따로 뜬 창 `이슈 완료`(`Moon Knight 02 읽기`·`시리즈로 돌아가기`·`여기 머무르기`), 시리즈 마지막 권이면 `시리즈 완료`. 이 창이 뜬 동안 창 목록에는 그 창만 있고 아래 읽는 화면 창은 없다.
- **Readblio**(`readers/ComicDrive.kt`, `DetailReader` 를 상속한 `ComicDriveReader`, `clickOnly`): 누름 알림이 없어 상세·카드는 보고 있는 화면의 것을 기억했다가 읽는 화면이 열리면 그 책(`DetailReader`). 상세에서 본 권 → 시리즈를 `reader_watch` 설정에 기억해 두고, 읽는 화면 메뉴의 권 이름을 그 시리즈로 바꾼다. 연 만화(`expected`)이거나 `이슈 완료` 창·이슈 목록으로 이어 연 권이면 기억보다 지금 읽는 시리즈(`viewerSeries`)가 먼저다. 메뉴에 `이 시리즈의 이슈` 단추가 있는데 시리즈를 모르는 권이면 적지 않고, 다른 책으로 적어 두었으면 연 때부터 책 모름으로 되돌린다. 읽는 화면인지는 액티비티 화면 창(`action_bar_root` 가 있는 창)으로 정하고, 따로 뜬 창(`이슈 완료`·Play 리뷰 창)만 보이는 동안은 화면을 그대로 둔다.
  - 에뮬에서 확인: 시리즈 화면 → `Star Pilot 02` 상세 → 읽기 → 『Star Pilot』(Test Writer, `Star Pilot 02`, 표지). 모든 만화 → `Cat Detective v01` → 메뉴 → 『Cat Detective v01』 12%(1/8쪽). 최근 추가됨 → `Moon Knight 01` → 『Moon Knight』(`Moon Knight 01`) → 끝까지 읽고 `이슈 완료` 창의 `Moon Knight 02 읽기` → 같은 책이 `Moon Knight 02` 로(처음에는 그 창 동안 읽는 화면을 떠난 것으로 보아 책 모름이었다 → 고침). 홈 `계속 읽기` 큰 카드 → 『Cat Detective v01』 50%. 상세 머리의 앞에 그림 없는 `읽음` 글자를 처음에 저자로 읽었다 → 고침.
  - 2026-12-22 에뮬에서 고침: ① 두 시리즈의 파일 이름이 같을 때(`Alpha/01·02.cbz`, `Beta/01·02.cbz`) Beta `02` 상세를 본 뒤 홈 카드로 Alpha `01` 을 열어 `이슈 완료` › `02 읽기` 로 넘기면 『Beta』로 들어왔다 → 『Alpha』 `02`. ② `파일` 앱에서 처음 보는 만화를 ComicDrive 로 열면 새 `MainActivity` 가 떠 첫 화면이 약 2초 보이고, 그 `계속 읽기` 카드의 시리즈로 적히고 그 시리즈의 권으로 기억까지 남았다 → 시리즈 없는 만화는 연 때부터 그 만화, 시리즈를 모르는 권은 연 때부터 책 모름. 연 직후 Play 리뷰 창이 뜨기도 해 따로 뜬 창은 `Alpha을(를) 모두 읽었습니다.`(`reader_series_complete_body`)처럼 지금 읽는 시리즈 이름이 나온 `이슈 완료` 창만 이어 읽기로 본다(다른 앱에서 연 만화를 메뉴 없이 다 읽고 넘긴 권이 카드의 시리즈로 기억되지 않게).
  - 크레마 페블 실기기·클라우드·NAS·OPDS 만화 **(미확인)**.

### WeRead(微信读书) e-ink 판 `com.tencent.weread.eink` (2026-12-29, 에뮬레이터 `CremaPebble_A11_Play_WeRead`(안드로이드 11), Play 스토어 1.9.3 (10244349), **지원**, hissinger/readblio#39)

- **받기**: Play 스토어(이름이 같은 `com.novelss.weread` 는 다른 회사의 앱이다). 위챗 QR 로 로그인해야 쓴다.
- **화면**(uiautomator): 책장 칸 `book_cover`·`book_grid_item_name`(내려받은 책은 `[icon]<제목>`), 묶음 칸은 `archive_book_cover`(코드로만 봄), 편집 중에는 `book_grid_item_checkbox`. 읽는 화면 메뉴 `reader_chapter`(目录)·`reader_note`·`reader_progress`(进度)·`reader_font` 어디에도 책 제목이 없다. 본문 아래 쪽 번호(`150 / 3612`)는 그림이라 요소에 없다. 앱을 강제 종료하고 다시 열면 읽던 책이 바로 열린다. `进度` 창의 % 는 앱이 셈한 정수라 쪽으로 나눈 것과 다르고, 처음 연 책도 1% 로 보인다.
- **링크**: `weread://reading?bId=<번호>`. 앱이 꺼져 있어도, 인터넷이 없어도(내려받은 책) 읽던 자리에서 열린다. 열 때마다 읽는 화면을 새로 쌓는다(13겹까지 쌓인 것을 보았다) → 앞 화면을 비우고 열면 하나만 남고, 뒤로 가면 책장이 나온다.
- **공개 검색**: `https://weread.qq.com/web/search/global?keyword=<제목>`(로그인 없이) JSON 의 `books[].bookInfo` 에 `bookId`·`title`·`author`·`cover`. 표지 파일 이름의 `s_`(폭 70)를 `t9_`(폭 428)로 바꾸면 큰 그림이다.
- **앱 데이터**: 다른 앱에 내주는 창구가 없다(서비스·Provider 가 막혀 있고 공유 저장소에 파일을 남기지 않는다). WeRead 의 Skill API 는 사용자마다 키를 받아야 해 쓰지 않는다.
- **Readblio**(`readers/WeRead.kt`, `WeReadReader`): 위 `자동 추가: 앱별로 가져오는 것` 대로.
  - 에뮬에서 확인: 책장 칸 → 제목·저자·원본 표지·번호. 첫 화면 표지 → 책 모름 → 목차를 열면 연 때부터 그 책. 다른 책의 책 정보 쪽 → 그 책·저자. `进度` → 1%. 책장 편집에서 고르기만 한 책은 들어오지 않음. 서평에 갔다 `返回` → 읽던 책 그대로. 홈에서 두 책을 번갈아 열기, 인터넷을 끄고 내려받은 책 열기. 읽은 시간이 셈.
  - 일부러 깨 보기(2026-12-30, 에뮬): 인터넷 없이 들어온 책은 다시 연결하고 열면 저자·번호·원본 표지가 채워진다. 빠르게 열고 닫기·두 번 겹쳐 누르기·여는 도중 WeRead 강제 종료·읽는 중 Readblio 재설치에서 다른 책이 적히지 않는다(재설치 동안은 책 모름).
  - **(미확인)**: 책장의 묶음, 몰래 읽기·체험판 책, 올린 파일, 만화·오디오북, 실기기, 휴대폰판 `com.tencent.weread`(지원하지 않는다).
  - 알려진 한계: WeRead 안에서 책을 읽다 추천으로 다른 책을 열고 뒤로 돌아오면, 목차를 열 때까지 앞 책의 시간과 그때 띄운 `进度` 의 % 가 뒤 책에 붙는다.

### 리디페이퍼 4 앱 `com.ridi.paper` (2026-11-29, 갤럭시 A23(안드로이드 14), 사용자가 받은 `RidiPaper4_allfix.apk` RP400_1.0.9 (2024042901), minSdk 19·targetSdk 29, **지원**)

- **앱**: RIDIPAPER 4 기기의 리디 앱(이름 `RIDIPAPER 4`, 아이콘은 파란 바탕 흰 `RIDI`). `allfix` 는 다른 기기에서 돌게 고친 판으로 보인다. 휴대폰 리디가 React Native 로 바뀌기 전의 안드로이드 화면이라 요소 이름이 다 있다. 네이티브 라이브러리(realm·pspdfkit 등)가 armeabi-v7a 뿐이라 arm64 전용 에뮬레이터(이 Mac 의 API 26~36 이미지 모두)에는 `INSTALL_FAILED_NO_MATCHING_ABIS` 로 깔리지 않는다. 크레마 페블·갤럭시 A23 에는 깔리고 처음 화면(`SetupWizardActivity`, `환영합니다!`)까지 뜬다.
- **화면**(uiautomator, 갤럭시): 서재 `com.ridi.books.viewer.main.activity.MainActivityPaper`(탭 `내 서재`·`구매 목록`·`독서노트`·`서점`). 내 서재 격자 칸 `cover_frame` 에 `cover`(View)·`cover_border`·`reading_progress_text`(`1%`) 뿐(제목 없음). 아래 `recent_book_bar` 에 `recent_book_cover`·`recent_book_title`(전체 제목)·`recent_book_progress_text`·목록 단추 `open_recent_book_button`. 구매 목록 칸은 `title`(`유시민의 ... `, 글자 자체가 잘림)·`author`·`file_size`·`remain_time`(`대여 만료`)·받기 `download_icon`. 처음 열면 안내 말풍선(`anchor_arrow`) 셋이 차례로 뜬다(뒤로 가기로 닫힌다).
- **읽는 화면**: `com.ridi.books.viewer.reader.epub.EPubReaderActivityPaper`(그 밖에 매니페스트의 `EPubReaderActivity`·`BomReaderActivity`·`PDFReaderActivity`·`ComicBookReaderActivity`·`WebtoonReaderActivity`). 가운데를 누르면 위 `reader_actionbar` 에 `title`(`유시민의 항소이유서`), 아래 `reader_toolbar` 에 `reader_toolbar_page_text` `1`·` / `·`reader_toolbar_max_page_text` `51`. 화면 캡처는 빈 그림이다. 처음 열면 `듣기(TTS) 사용하기` 안내 창.
- **Readblio**(`readers/RidiPaper.kt`, 바탕 `ScreenReader`): 서재 칸은 최근 본 작품 줄 하나(`shelfCells`, 기본 칸 찾기는 격자까지 품은 서재 묶음을 그 줄의 칸으로 잡았다). 누른 칸은 누른 글자(`최근 본 작품`·제목·`1%`·`최근 본 작품 목록`) 가운데 방금 본 줄의 제목(`clickedCell`): 누른 순간 화면이 읽는 화면으로 넘어가는 중이라 창에서 줄을 다시 찾지 못했다(누른 요소는 `recent_book_bar_container`). 격자·목록 칸을 누르면 책 모름 → 메뉴 제목.
  - 갤럭시 A23 에서 확인: 내 서재 격자 칸을 눌러 열고 메뉴를 띄우자 『유시민의 항소이유서』가 새 책(진행률 1%)으로 들어오고, 표지는 최근 본 작품 줄에서 잘렸다(133×175px). 최근 본 작품 줄을 누르자 누른 때 그 책으로 들어왔다. 오늘 읽은 시간은 보지 않았다 **(미확인)**. 크레마 페블에서는 깔고 띄우기만 했다.

### Fabularium `io.davidar.fabularium` (2026-11-12, 에뮬레이터 `CremaPebble_A11`(안드로이드 11), F-Droid 1.5.1 (27), minSdk 16·targetSdk 28, **지원하지 않기로 함**)

- **요청**: 이슈 #14(OldMateX, 자기 e-ink 포크를 읽는 앱으로). 인터랙티브 픽션(글로 된 어드벤처 게임: 장면 글을 읽고 `go north` 같은 명령을 쳐 나아간다. Z-code·Glulx·TADS 등) 실행기다. 작품마다 제목·저자·표지가 있고 서재에서 골라 여는 구조는 이북 앱과 같지만 쪽·진행률은 없다.
- **하지 않기로 한 까닭**: 쓰는 사람이 아주 적다(Play 스토어에는 원본·포크 모두 없고 F-Droid 뿐, GitHub 별은 원본 tccowper 51·davidar 33·Aex12 e-ink 포크 1·OldMateX 0). 아래처럼 되는 것은 조사해 두었으니 다시 요청이 오면 여기서 이어 간다. 코드는 넣지 않았다.
- **판**: 원본 tccowper/fabularium(Play `com.luxlunae.fabularium`, 2019 에 멈춤) → davidar(F-Droid `io.davidar.fabularium`) → Aex12/fabularium-eink(고대비 테마·빌드 도구 갱신) → OldMateX/fabularium-eink(2026-11-12 까지 README 만 고침, 코드는 Aex12 와 같다). 포크는 모두 `applicationId` 가 `io.davidar.fabularium` 이라 어느 포크가 깔렸는지 가를 수 없다(versionCode 도 모두 27). 클래스 이름공간은 어느 판이나 `com.luxlunae`. 관련 파일(칸·격자 레이아웃·`GLKLogger`·매니페스트·표지 불러오기)은 davidar 와 OldMateX 가 같다.
- **서재** `com.luxlunae.fabularium.MainActivity`(탭 PLAY·EXPLORE·CREATE): PLAY 탭 격자 `gvGames`(설명 `Game Library`) 바로 아래에 칸 `tvGameInfo`(TextView 하나, 글자 = 제목). 표지는 그 글자 위에 붙이는 장식 그림(48dp 정사각형, 페블에서 90×90px)이라 표지 요소가 없고, 표지 없는 작품은 앱 아이콘이 나온다. 저자는 칸에 없다(길게 누르기 › About 창에만). 칸을 누르면 글자 `[제목]` 이 든 `TYPE_VIEW_CLICKED` 가 온다. 길게 누르면 `About`·`Get metadata`·`Remove` 메뉴.
  - 제목은 메타데이터가 있으면 그것, 없으면 파일 이름(확장자 뗌): `LostPig.z8` → `LostPig`. `Get metadata`(IFDB 에서 내려받기)를 누르면 `Lost Pig` 로 바뀐다(공백·기호만 다르면 `sameTitle` 로 같은 책이지만 글자가 다르면 다른 책이 된다).
  - CREATE 탭의 프로젝트 칸도 같은 레이아웃(`gvGames`·`tvGameInfo`)이고 누르면 편집기(`TextEditorActivity`)가 열린다. About 창의 글도 `tvGameInfo` 다. 책 칸으로 읽으려면 PLAY 탭이 골라진 때(탭 요소 설명 `PLAY`, `selected`)의 격자만 봐야 한다.
  - 바탕 칸 읽기(`ReaderApp.cellOf`)는 표지 요소가 없는 묶음을 책 칸으로 보지 않아, 앱 파일에서 `shelfCells`·`clickedCell` 을 덮어야 한다.
- **읽는 화면** `com.luxlunae.glk.GLKActivity`(별도 프로세스 `:GLKActivity`, 반투명 창, exported 아님): 본문은 직접 그리는 뷰(설명 `text grid 3` 등)이고 제목 요소가 없다. 아래는 자체 키보드(`glk_keyboard`, 글쇠마다 설명). 새 글이 나올 때마다 본문을 `TYPE_ANNOUNCEMENT` 로 통째로 보낸다(첫 화면 글에 작품 제목이 섞여 있지만 형식이 제각각이라 쓰지 않는다). 읽는 화면 이름 규칙(`READER`)에는 안 맞아 `viewers` 에 적어야 한다. 사용 기록에는 `GLKActivity` 의 앞·뒤가 정상으로 남는다.
  - 읽는 화면을 여는 곳은 서재 칸과 CREATE 탭 편집기의 시험 실행 둘뿐이다(EXPLORE 탭에서는 열지 않는다).
  - 작품을 연 채 홈으로 나갔다가 앱을 다시 열면 서재를 거치지 않고 읽는 화면으로 돌아온다(누름 알림 없음 → 공통 흐름대로 마지막으로 편 책에 이어진다).
  - **프로세스가 죽은 뒤**(작품을 연 채 나간 뒤 `am kill`) 다시 열면 내용 없는 투명한 `GLKActivity` 가 서재 위에 뜬다: 눈에는 서재가 보이지만 눌리지 않고, 뒤로를 누르면 `Exit game` 창. 그동안은 읽는 화면이 앞에 있는 것으로 기록된다(Fabularium 의 문제).
  - 뒤로를 누르면 `Exit game` 확인 창(`YES` 를 눌러야 서재로).
- **Fabularium 이 남기는 파일**(공용 저장소 `/sdcard/Fabularium/`, 설정 `Root path` 로 옮길 수 있고 그 값은 앱 전용 설정이라 밖에서 모른다): `Games/`(작품 파일, `Game path` 로 따로 옮김)·`GameData/<IFID 소문자>/`(저장·표지 `cover.png`, `Game data path`)·`fab.ini`·`fab.log`(서재 새로 고침 기록)·`glk.log`·`terp.log`. 메타데이터 DB `IFictionMetadata.db` 는 앱 전용 저장소. 데이터 창구(ContentProvider)는 없다.
  - `glk.log`: 읽는 화면을 만들 때마다 새로 쓰고(`GLKLogger`, 늘 켜짐) `  Command: 'bocfel /storage/emulated/0/Fabularium/Games/LostPig.z8'`(실행기 이름 + 작품 파일 전체 경로) 줄이 든다. 버퍼에 있다가 읽는 화면이 멈출 때(`onPause` 등의 `flush`) 디스크에 쓰여, 연 뒤 1·3·8초에는 없고 홈으로 나간 뒤에 보였다. `terp.log` 에도 `Running bocfel <경로>`. `GameData` 폴더를 처음 만들 때만 IFID 가 든 줄(`The directory …/GameData/<IFID> does not exist…`)이 있다. 프로세스가 죽은 뒤 되살아난 읽는 화면은 `Restoring state of GLKActivity...` 한 줄로 덮어쓴다(경로 없음).
  - 표지 `GameData/<IFID>/cover.png`: 표지가 든 Blorb 작품도 한 번 열고(그때 폴더가 생긴다) 서재를 다시 새로 고쳐야 생겼다(960×960). Blorb 가 아닌 작품은 `Get metadata` 를 누르면 IFDB 표지가 내려와 생긴다(`zcode-1-070917-994e/cover.png`).
  - 저장소 읽기 권한 없이 새로 고침을 누르면 Fabularium 이 죽는다(`listFiles` null).
- **Blorb 작품 파일**(`.zblorb`·`.gblorb`, IFF `FORM…IFRS`): `Bronze.zblorb` 를 풀어 보니 `RIdx`(자원 번호 → 자리)·`IFmd`(iFiction XML: `<title>Bronze`·`<author>Emily Short`·`<ifid>`)·`Fspc`(표지 그림 번호)·`JPEG`(표지 약 130KB)가 들어 있다. 파일 경로만 알면 EPUB 처럼 제목·저자·표지를 꺼낼 수 있다. Blorb 가 아닌 파일(`.z8` 등)에는 없다.
- **넣는다면**(설계만): 앱 파일 하나(`io.davidar.fabularium`, 원본까지면 패키지만 다른 객체 하나 더), `openOnViewer`(파일이 없으면 눌러도 안 열린다), 서재는 PLAY 탭 격자의 `tvGameInfo` 를 제목만 있는 칸으로. 읽는 화면을 떠날 때(서재 멈춤·홈) 책 파일 읽기가 있으면 `glk.log` 의 경로를 이 서비스가 방금 편 책에 붙이고(`setFile`), Blorb 면 `fileCovers` 를 그 앱 파일의 Blorb 표지로·저자를 `IFmd` 에서. 표지 줄이기는 `BookFiles.scaledJpeg` 를 열어야 한다(지금 private).
  - 되는 것: 제목·읽은 시간은 모든 작품, 저자·표지는 Blorb 작품만(책 파일 읽기가 켜져 있고 `Root path` 가 기본일 때). 진행률·반납일·홈에서 그 작품 바로 열기는 안 된다.
  - Blorb 가 아닌 작품의 표지(`GameData/<IFID>/cover.png`)는 IFID 가 있어야 하는데 파일에서 IFID 를 셈하는 규칙(Babel)이 형식마다 달라 하지 않는다. 포크가 `glk.log` 에 IFID 를 매번 적어 주면 된다.
  - 어긋나는 경우: CREATE 탭 시험 실행의 시간이 마지막으로 편 작품에 붙는다(로그의 경로가 다르면 거를 수 있다), 제목이 같은 작품 둘은 한 책이 된다, `Get metadata` 로 제목 글자가 바뀌면 다른 책이 된다.
- 시험에 쓴 작품: IF Archive 의 `LostPig.z8`(메타데이터 없음)·`Bronze.zblorb`(표지·메타데이터 있음).

### LibreraX `com.librerax` (2026-11-13, 에뮬레이터 `CremaPebble_A11_Play`(안드로이드 11) · WebView 155, GitHub 릴리스 LibreraX-PRO-1.2.87 (10287), minSdk 24·targetSdk 36, **지원**)

이슈 #15(sw1002)의 요청. 먼저 접근성 서비스에 패키지를 넣지 않은 채 화면 구조·알림·인텐트를 보고(`uiautomator dump`·`events`), 어댑터를 붙여 확인했다.

- **앱**: Librera 개발자(foobnix)가 Librera 의 다음 판으로 새로 만든 앱(Android·iOS·macOS, Compose). Play `com.librerax`(5천+, Librera 이름으로 배포), GitHub 은 foobnix/LibreraReader 릴리스에 `LibreraX-PRO-<판>.apk` 로 같이 올린다. 그 저장소의 소스는 Librera 가 LibreraX 로 책을 넘기는 다리(`com.foobnix.librerax`)뿐이고 LibreraX 본체 소스는 보이지 않았다. EPUB 등은 웹 화면(foliate-js), PDF 는 PDFium. Librera(`com.foobnix.*`)와 패키지·화면·요소 이름·기록 파일이 모두 달라 `LibreraApp` 으로는 잡히지 않는다.
- **권한**: 매니페스트에 저장소 권한이 하나도 없다(모든 파일 액세스도 없음). 책은 `폴더 추가`·`책 추가`(시스템 파일 고르기, SAF)로 허용한 곳과 `무료 도서`(받는 책)만 읽는다.
- **액티비티 하나**: 서재·읽는 화면이 모두 `com.librerax.ComposeMainActivity` 안이다. `com.librerax.reader.ReaderActivity` 는 그 액티비티의 별칭(다른 앱이 책을 열 때)이라 책을 열어도 앞 액티비티는 그대로이고 창 바뀜 알림도 없다 → 읽는 화면은 클래스 이름으로 가릴 수 없고 화면 내용으로 가려야 한다(Libby·부커스 2.0 처럼 `screenInsideActivity`·`markedScreens`).
- **서재**(요소 id 가 없다, Compose): 위 탭 `라이브러리`·`지금 읽는 중`·`최근 폴더`·`즐겨찾기`·`읽지 않음`·`읽음`, 아래 탭 `라이브러리`·`폴더`·`클라우드`·`노트`·`설정`. 책 칸은 누르기·길게 누르기가 되는 `View` 이고 그 안 글자가 차례로 제목·저자·형식(`이어 보기 책`·`남궁억`·`EPUB`). 표지가 없는 책은 LibreraX 가 그린 표지 안에 제목·저자·형식 글자가 한 번 더 있다(같은 칸 안, 앞쪽). `무료 도서` 줄의 칸은 글자가 없다(표지만).
- **읽는 화면, 메뉴 있음**(책을 열면 메뉴가 떠 있다): 맨 위에 제목·저자(`이어 보기 책`·`남궁억`, PDF 는 파일 이름 `ezview_doc` 만), 아래에 서재 줄(`라이브러리`·`최근 폴더`·`즐겨찾기` 탭과 책 칸들: 서재 칸과 같은 글자라 서재로 잘못 읽지 않게 해야 한다), 쪽 `1` · `SeekBar` · `81`, `< 페이지 >`.
- **읽는 화면, 메뉴 없음**: 아래 상태 줄만 보인다: `남은 페이지: ` `7`, 시계 `00:24`, 배터리 `100`, `1` ` / 81`(자리 맞춤용 `000` 글자가 같이 있다). PDF 는 왼쪽이 `ezview_doc`, 오른쪽 `1` ` / 5`. 제목은 없다. 본문 웹 화면은 `uiautomator dump` 에 나오지 않았지만 알림은 `WebView` 에서 온다(`WINDOW_CONTENT_CHANGED`). 상태 줄은 읽기 설정 › `상태 표시줄`(`전체 · 아래` 등)에서 바꾸거나 끌 수 있다(끈 모양은 보지 않았다). 읽기 설정 창은 따로 뜨는 창이라 그동안 맨 앞 창에는 메뉴가 없다.
- **알림**: 칸·화면을 누르면 `TYPE_VIEW_CLICKED`(클래스 `android.widget.TextView`, 글자 없음)가 온다. 이 알림은 내용 바뀜 알림보다 늦게 와서, 서재 칸을 눌렀을 때는 화면이 이미 읽는 화면(불러오는 중)으로 넘어간 뒤다: 누른 칸으로는 책을 알 수 없다. 쪽 넘김·메뉴는 `WINDOW_CONTENT_CHANGED`.
- **LibreraX 가 남기는 것**: 공유 저장소에 아무것도 쓰지 않았다(`/sdcard` 에 폴더·책 옆 파일 없음, 기록은 앱 전용).
- **LibreraX 가 내주는 것**(2026-11-13, dex 를 풀어 보고 Readblio 디버그 빌드에 임시 코드를 넣어 확인. 표지 받기에 쓴다: `LibreraX.recent`): 내보낸 미디어 서비스 `com.librerax.media.BookMediaService`(`android.media.browse.MediaBrowserService`, 자동차·시계용)에 `MediaBrowser` 로 붙으면(호출 앱을 가리지 않았다) 뿌리 `__root__` 아래 `__recent__`(최근 폴더)·`__favorites__`(즐겨찾기)가 있고, `__recent__` 의 항목이 최근에 연 책이다(맨 앞이 방금 연 책, 여섯 줄을 받았다): 미디어 id `book:<LibreraX 의 책 경로>`, 제목, 부제 = 저자(없으면 빈 글자), 아이콘 = 표지 주소 `content://com.librerax.covers/<숫자>`(표지를 만들지 않은 책은 없다: `이상한 나라의 앨리스`). 숫자는 책 경로 글자의 `String.hashCode()`(`<캐시>/covers/<숫자>.jpg`), 그 주소는 내보낸 `CoverProvider` 가 다른 앱에도 JPEG 로 내준다(600×900px. 표지 그림이 든 EPUB 은 그 그림, 없는 책은 LibreraX 가 그린 것·PDF 는 첫 쪽). 책 경로는 허용한 폴더의 책이면 문서 주소(`content://com.android.externalstorage.documents/tree/primary%3ABooks/document/primary%3ABooks%2Fplay_book.epub`), 다른 앱이 열어 준 책이면 LibreraX 가 자기 폴더에 베낀 사본(`/storage/emulated/0/Android/data/com.librerax/files/Books/cover-test.epub`)이다. 진행률은 내주지 않는다. `query` 에는 줄이 없다.
- **홈에서 열기**: `ReaderActivity` 로 `file://` 를 보내면(허용한 폴더 안 파일이어도) `이 책을 더 이상 열 수 없습니다…` 가 뜬다. LibreraX 가 허용받은 폴더의 문서 주소(`content://com.android.externalstorage.documents/tree/primary%3ABooks/document/primary%3ABooks%2F<파일>`)는 읽던 곳으로 열렸다. 이 주소는 아래 미디어 서비스의 최근 책 항목(`book:<주소>`)으로 알 수 있다(조사 처음에는 몰랐다). 다른 앱이 열어 준 책은 LibreraX 폴더의 사본 경로(`/storage/emulated/0/Android/data/com.librerax/files/Books/…`)이고, 그 `file://` 로도 그 책이 열렸다(LibreraX 가 앞에 있으면 `its current task has been brought to the front` 경고가 나와도 책은 바뀐다).
- **Readblio**(`readers/LibreraX.kt`, Librera 와 코드를 나누지 않는다): 읽는 화면 = 쪽 막대(`SeekBar`, 바로 앞·뒤 형제가 글자 요소. 쪽은 숫자일 때만 진행률로)가 있는 메뉴가 보이거나, 화면 자체에 누를 수 있는 것이 하나도 없는 동안(`showsViewer`·`viewerIn`: 그 앱의 창을 모두 보아 읽기 설정 창이 떠 있어도 읽는 화면). 책 = 메뉴 맨 위 제목·저자(쪽 막대보다 위에서 가장 위의, 누를 수 있고 아래가 글자 한둘뿐인 묶음), 들어와 처음 읽은 제목의 책은 들어온 때부터. 진행률 = 메뉴의 쪽·상태 줄·리스트 보기 칸. 표지 = LibreraX 가 내주는 그림(아래. 처음에는 서재 칸의 첫 요소(표지 묶음)를 잘랐다). 탭 글자는 앱 언어마다 달라 쓰지 않는다.
  - 에뮬 확인(디버그 빌드, `uiautomator` 없이 누르고 DB·기록으로): 리스트 보기 서재 `SHELF 5` → 넷째 칸 `다섯 번째 시험 책` 을 누르자 읽는 화면(불러오는 중) → 서재 → 읽는 화면으로 0.7~1.2초 사이 두 번 바뀐 뒤(책을 여는 사이 누를 수 있는 것이 잠깐 보인다) 메뉴 제목으로 `다섯 번째 시험 책 · 허준` 이 들어오고 표지가 붙었다. 메뉴를 닫고 두 쪽 넘기자 상태 줄 `3 / 81` 로 3%. ✕ 로 닫으면 서재, 다른 칸 `이어 보기 책` 은 읽는 화면에 들어온 때(`viewer_mark` 열림과 7ms 차이)부터 편 책으로 적혔다. Readblio 를 덮어 설치해 서비스가 다시 붙은 뒤 메뉴 없는 읽는 화면으로 돌아오면 진행률만 읽고, 메뉴를 띄우자 그 책으로 맞췄다.
  - 다른 앱처럼 열기(LibreraX 를 끝낸 뒤 별칭 `ReaderActivity` 로): 액티비티 기록은 별칭 이름(`com.librerax/.reader.ReaderActivity`)이지만 안드로이드 11 의 사용 기록에는 `ComposeMainActivity` 로 남았다. 별칭 이름으로 남는 판에 대비해 그 이름도 표시로 자르는 액티비티에 넣었다(`markedScreens`). 책은 메뉴 제목으로 들어왔다(`페블 시험 책 : 이지뷰어 편`).
  - 표지 그림이 든 EPUB(`cover-test.epub`, 직접 만든 것. `표지 있는 시험 책 · 장영실`)을 다른 앱처럼 열자 표지 없이 들어오고(Books 폴더에 넣기만 해서는 라이브러리 탭에 뜨지 않았다. 당겨도 다시 훑지 않는다), `지금 읽는 중` 탭(리스트 보기)에서 그 칸이 보이자 책의 표지 그림이 붙었다. 리스트 보기 칸의 표지는 89×135px 로 작아 홈 맨 앞 책에서는 흐리다(그리드 보기 칸은 331×497px). 표지 그림이 없는 시험 책들은 LibreraX 가 그린 단색 표지(바탕색에 작은 제목)가 들어왔다.
  - **표지를 LibreraX 가 내주는 것으로 바꿈**(같은 날): 위처럼 서재 칸에서 자르면 리스트 보기에서 흐리고 서재를 봐야만 붙어서, 화면에서는 자르지 않고(`capturesCovers` = false, 칸에 표지 자리를 두지 않는다) 미디어 서비스의 최근 책에서 표지 주소를 받아 읽는다(`LibreraX.recent`·`LibreraXReader.wantCovers`). 에뮬 확인: LibreraX 책 네 권의 표지 파일을 지우고 서재(`지금 읽는 중` 탭)를 열자 `cover 4/4` 로 네 권 모두 붙었고(`표지 있는 시험 책` 은 책의 표지 그림, 29KB), 한 권의 표지를 다시 지우고 그 책을 열자 편 것으로 적은 50ms 뒤 `cover 1/1` 로 붙었다. Readblio 를 덮어 설치한 직후에는 편 책을 몰라(책 모름) 서재에 보이는 책으로 받는다.
  - 주소를 받지 못한 책만 서재 칸에서 잘라 오는 것도 넣어 보았다가 뺐다: LibreraX 서재 칸의 표지와 표지 주소는 같은 캐시 파일(`covers/<hashCode>.jpg`, 서재가 없으면 만들어 둔다)이라 주소가 없는 책은 서재에도 LibreraX 가 글자로 그린 표지뿐이다(`이상한 나라의 앨리스`). 쓸모 있는 경우는 진짜 표지가 있는데 최근 책 목록에서 밀려난 책뿐이고, 그 책도 다시 열면 목록 맨 앞으로 와 표지를 받는다.
  - **홈에서 바로 열기**(같은 날): 최근 책 항목의 경로를 책을 폈을 때 받아 `reader_watch` 설정(`book_path_com.librerax_<책 id>`)에 적고(`LibreraXReader.askRecent`, 책 파일 경로 자리 `book_file` 은 실제 파일을 전제로 쓰여 쓰지 않는다), 홈에서 `LibreraX.open` 이 그 경로를 `reader.ReaderActivity` 로 보낸다. 에뮬 확인: `이어 보기 책` 은 문서 주소, `표지 있는 시험 책` 은 사본 경로로 적혔고, LibreraX 에 다른 책을 띄워 둔 채 홈의 함께 읽는 책에서 각각 누르자 그 책이 읽던 곳에서 열렸다.
  - 책을 여는 사이 읽는 화면 → 서재 → 읽는 화면으로 잠깐 바뀌던 것(열림·닫힘 표시가 1초쯤 사이에 세 줄): 메뉴가 먼저 뜨고 쪽 글자가 아직 숫자가 아닌 동안을 메뉴로 보지 않아서였다. 쪽 막대 양옆이 글자 요소면 숫자가 아니어도 메뉴로 보게 고친 뒤(`LibreraX.menu`) 한 번만 바뀌었다(`SCREEN … VIEWER` 한 줄).
  - **이슈 #15 의 두 문제**(2026-11-14, 에뮬레이터 `CremaPebble_A11_Play`, GitHub 릴리스 LibreraX-PRO-1.2.90, `다운로드` 폴더 허용): 사용자가 (1) 책이 아닌 `Engine` 이 읽는 책에 들어오고 (2) 홈에서 책을 누르면 그 책이 아니라 LibreraX 의 마지막 화면이 열린다고 했다(기기·LibreraX 판은 모름).
    - `Engine` 은 LibreraX 글자 가운데 TTS 창의 `엔진` 줄(`tts_engine`)뿐이다. TTS 창(메뉴 › 아래 왼쪽 둘째 단추)은 머리 `TTS`, 넘기는 줄(`ScrollView`) 안에 누를 수 있는 이름 · 값 줄(`엔진`·`Google TTS 엔진`, `음성`·`한국어`)과 속도·음높이(`−`·`+` 단추)다. 화면 전체를 덮는 따로 뜬 창이라 그동안 접근성 창 목록에는 그 창만 있고(아래 메뉴 창은 빠진다) 쪽 막대가 없어 서재로 보인다(`SCREEN … SHELF`). 1.2.90 에서는 그래서 제목을 읽지 않아 재현되지 않았다. 제목 묶음을 메뉴(쪽 막대)가 있는 창이 아니어도 모든 창에서 찾았으므로, 메뉴 창이 함께 보이는데 위 제목 줄이 없거나 TTS 창에 앞뒤가 글자인 막대가 있는 판이면 `엔진` 줄이 제목이 된다. 고침: 제목은 메뉴가 있는 창에서만, 넘기는 줄 안의 묶음은 빼고 찾는다. 쪽 막대가 있는 창이 여럿이면 제목이 있는 창, 없으면 쪽이 숫자인 창을 쓴다(`LibreraX.readViewer`·`menuTitle`, 단위 시험 `TTS 창의 엔진 줄은 책 제목이 아니다`).
    - 홈에서 열기는 1.2.90 에서 됐다: `다운로드` 폴더 책의 경로는 `content://com.android.providers.downloads.documents/tree/raw%3A…/document/raw%3A…%2Fmn-p.epub` 로 적혔고, LibreraX 에 다른 책을 띄워 둔 채로도, LibreraX 를 끝낸 뒤에도 홈에서 누른 책이 열렸다. 앱만 열리는 것은 경로를 모를 때(편 때 최근 책에 아직 없었고 읽는 화면에서 다섯 번 물어도 없었던 책, 자동 추가가 꺼진 동안 연 책)·BOOX 가 얼린 앱일 때·`Engine` 처럼 책이 아닌 것을 눌렀을 때다. 경로를 모르는 책은 서재가 멈출 때도 최근 책에서 받게 했다(`LibreraXReader.askRecent`). 사용자 기기의 원인은 확인하지 못했다.
    - 사용자 답(같은 날): 메이북 M8, 안드로이드 14, Play 판 LibreraX 1.2.90 PRO, 홈의 책 아래 앱 이름은 `LibreraX`. 그래서 안드로이드 14 에뮬레이터(`Ocean5Pro_A14`, GitHub 판 1.2.90, 영어 화면, `Downloads` 폴더·무료 도서)와 `CremaPebble_A11_Play` 에 Play 스토어로 깐 Play 판 1.2.90(광고·인앱 구매가 있는 18MB 빌드. 별칭 `reader.ReaderActivity`·미디어 서비스·`com.librerax.covers` 는 GitHub 판과 같다)에서 다시 했고, 모두 홈에서 누른 책이 열렸다(무료 도서는 사본 경로 `/storage/emulated/0/Android/data/com.librerax/files/OPDS/<제목>.epub`). 재현되지 않았다.
    - 남은 까닭 후보: LibreraX 가 그 책의 경로를 문서 주소·절대 경로가 아닌 모양으로 주는 경우(코드에 클라우드 책 `gdrive://<id>/<이름>` 이 있다. 적지 않아 앱을 연다), 그 기기에서 미디어 서비스가 답하지 않는 경우(그러면 LibreraX 표지도 안 붙는다). 가리려고 기록을 더했다: 최근 책에서 경로를 받을 때 `path <모양>`(`content <주소를 내주는 곳>`·`file`·`gdrive skip`·`none`·`no list`), 홈에서 열 때 `open <모양>`(`no path`·`frozen`), 표지는 `cover 1/1`·`cover none`·`cover no list`(전에는 `cover` 만 보였다. 기록 줄(`NOTE`)은 `arg` 만 보인다). 파일 이름은 남기지 않는다(`LibreraX.pathKind`).
    - **원인: PDF**(같은 날, 1.8.0 의 기록 사진): 사용자의 책은 모두 와이파이 전송으로 넣은 로컬 폴더에 있고, EPUB 은 홈에서 열리는데 PDF 만 서재가 열렸다. 기록은 PDF(`SPIEGEL_2026_46`)를 폈을 때 `path none`, 홈에서 `open no path`. PDF 는 LibreraX 메뉴에 파일 이름이 보여 그 이름으로 넣는데, 최근 책 항목의 제목은 파일 안의 제목(LibreraX 의 책 제목은 파일 정보의 제목이 먼저)이라 제목으로 맞는 줄이 없었다. 에뮬(`CremaPebble_A11_Play`, GitHub 판 1.2.90)에서 파일 정보의 제목이 다른 PDF(`SPIEGEL_TEST_46.pdf`, 제목 `DER SPIEGEL Testausgabe`)로 같은 기록(`path none`·`cover none`)을 재현했다. 고침: 제목이 맞는 줄이 없으면 경로의 파일 이름(확장자 뺌)이 그 책의 제목인 줄(`LibreraX.recentFor`·`fileTitle`). 고친 뒤 `path content com.android.providers.downloads.documents`·`cover 1/1`, 다른 책을 띄워 둔 채 홈에서 누르자 그 PDF 가 열렸다.
    - 같이 본 것: 홈에서 연 책의 쪽이 읽던 쪽(2)이 아니라 1 로 열렸다(1.2.87 에서는 읽던 곳). 1.2.90 은 책을 불러오는 동안 메뉴에 쪽 막대가 없어 열 때 읽는 화면 → 서재 → 읽는 화면으로 다시 잠깐 바뀐다. 같은 제목의 책이 다른 앱(Librera·KOReader)으로 이미 있으면 그 책에 붙어 홈에서 그 앱으로 연다(공통 규칙).
  - 남은 것: 스크롤 방식·2단 보기·상태 줄 위/끔(**미확인**), 실기기.

### Hoopla `com.hoopladigital.android` (2026-12-15, 에뮬레이터 `CremaPebble_A11_Play`(안드로이드 11), 사용자가 받은 APK 5.1.1 (1132), minSdk 29·targetSdk 36, **지원**(2026-12-29, 사용자가 빌려준 계정으로 확인))

- **요청**: 사용자 댓글(영어, Hoopla 를 바란다). 미국·캐나다 공공도서관 카드로 전자책·오디오북·만화·영화·음악을 빌리는 앱(Midwest Tape). 화면은 기기 언어를 따라 영어·스페인어·프랑스어·말레이어·타밀어·중국어(한국어는 없어 영어로 나온다).
- **받기**: 한국 Play 스토어에서는 `거주 국가에서 사용할 수 없는 항목` 이라 받지 못했다. 사용자가 받은 APK 의 서명은 Midwest Tapes(Toledo, Ohio) 인증서(SHA-256 `488a5fa7…154a`)로 정식 판이 맞다.
- **처음에 막힌 것**(2026-12-15): 책을 빌려 열려면 참여 도서관 카드로 로그인해야 한다(체험 없음). 계정이 없어 읽는 화면·My Hoopla 의 빌린 책·진행률은 실행해 보지 못했다. 앱 안의 시험 읽는 화면 `book.test.TestBookReaderActivity`(exported, `https://www.hoopladigital.com/test/media/reflowable`·`/fixedlayout`)는 따로 받는 media key 가 있어야 열린다(`That link is not a test reader link, or it is missing its media key.`). 사용자에게 계정을 잠깐 빌려 달라고 답했다(2026-12-15).
- **구조**(jadx): 앱은 Compose 액티비티 하나 `MainActivity`(바로 열기 링크도 여기). 읽는 화면만 따로 `com.hoopladigital.android.book.BookReaderActivity`(exported 아님, 콘텐츠 번호 extra `EXTRA_CONTENT_ID`), 영상은 `video.VideoPlayerActivity`. 클래스 이름이 `READER` 규칙에 걸리는지는 미확인.
  - 전자책(흐르는 글)은 웹 화면 `book.ebook.reflowable.ReflowableWebView`, 고정 쪽은 `book.ebook.fixedlayout.FixedLayoutViewPager`, 만화는 `book.comic.ComicViewPager`.
  - 레이아웃의 요소: 흐르는 글 `reader_chapter_title`·`reader_book_location`·`reader_chapter_location`·`previous`/`next`(`Previous Chapter`/`Next Chapter`)·`chapter_title`, 고정 쪽 `compat_toolbar`·`secondary_title`·`pagination`·`seek_bar`, 만화 `marker`·`pagination`·`seek_bar`. 책 제목·%가 어디에 들어가는지는 **미확인**.
  - 읽는 화면은 정식 판에서 늘 화면 캡처를 막는다(`BookReaderActivity.onCreate` 의 `setFlags(8192, 8192)`). `MainActivity` 도 어떤 상태 값이 켜지면 `FLAG_SECURE` 를 건다(읽는 화면이 떠 있는 동안으로 보임, 미확인. 둘러보기·상세는 캡처됐다). 표지는 읽는 화면에서 자를 수 없다.
  - 음량 키를 읽는 화면이 직접 받는다(쪽 넘기기로 보임).
  - 내보낸 `playback.HooplaMediaLibraryService`(MediaBrowserService)·`playback.CoverArtProvider` 는 오디오·음악 재생용이라 LibreraX 처럼 최근 책을 받는 길이 아니다.
- **둘러보기**(로그인 없이 `Explore Hoopla`, 한국에서도 됨): Compose 요소에 이름이 `resource-id` 로 드러난다.
  - 첫 화면 `explore`·`sign_up`·`login`. 홈 탭 `home`·`kind-5`(eBooks)·`kind-8`(Audiobooks)·`kind-10`(Comics) 등, 아래 메뉴 `home`·`myhoopla`·`search`·`settings`.
  - 서재·목록 칸 `thumbnail` 에는 제목 글자·설명이 없다 → 칸으로는 책을 모르고 상세나 읽는 화면 제목에 기대야 한다.
  - 책 상세: 종류 글자 `eBook`, 표지 그림(설명 = 제목), 제목 `title_detail_title`, 부제(이름 없는 글자, `A Novel`), 저자 `artist_link_button`, 평점 `rating_label`, `title_details_chip_pages`(`504 pages`)·`_year`·`_language`·`_publisher`, 뒤로 `back`. 로그인하면 `action_button` 이 빌리기·읽기로 바뀔 것(미확인). `DetailReader` 방식이 맞아 보인다.
- **바로 열기**: `https://www.hoopladigital.com/title/<번호>`·`/ebook/`·`/comic/`·`/my`, `hoopladigital://open`, `https://hoopla.app.link`(Branch). `/title/<번호>` 는 전자책·만화·그림책 모두 책 상세를 연다(앱이 꺼져 있어도, 2026-12-29 에뮬). 읽는 화면을 바로 여는 링크는 찾지 못했다. `MainActivity` 가 `singleTask` 라 링크든 앱 실행이든 런처에서 열면 떠 있던 읽는 화면이 닫힌다. 책을 열 때 Hoopla 가 밖으로 보내는 방송은 Braze(마케팅) 것뿐이다(그림책으로 확인).
- **만화 표기**(2026-12-29, 만화 탭·Manga 목록): 제목 아래는 `Issues 1-9`·`Issue 1`·`Issues 21-26` 이나 저자(`Dav Pilkey`·`Hajime Isayama`, 권수는 제목에 `Vol. 1`). 상세도 같고 저자는 `artist_link_button`, 제목 앞에 종류 글자 `Comic`·`eBook`. 칸의 긴 제목은 100자쯤에서 `…` 로 잘린다. 앱 코드(jadx)도 같다: 만화는 권호가 있으면 권호, 비어 있으면 저자를 보인다(My Hoopla 줄·홈 칸·상세 모두).
- **로그인한 뒤**(2026-12-29, `CremaPebble_A13`(안드로이드 13), APKMirror 의 5.1.1 (1132) `.apkm`. 서명은 위와 같고 안드로이드 12L(minSdk 32) 이상용이라 11 에뮬에는 깔리지 않는다):
  - My Hoopla › Borrows: `myhoopla_borrowed_row_0`(`title`·`subtitle` 저자·`action_text` `Returns in 4 days`·`cover_art` 위 `progress_bar` 단추 설명 `Read`), 아래 `Recently Returned` 는 `myhoopla_returned_row_`. Home `Recently Borrowed` 는 `thumbnail` 안의 `card_play_button_<번호>`.
  - 책 상세: `action_button` 글자가 `Read`, 반납은 `Returns Jan 2`. 읽기를 누르면 책을 받아 `Downloaded` 로 바뀐다.
  - 읽는 화면(흐르는 글): 아래 `reader_book_location` `Page 1 of 197`·`reader_chapter_location` `Last page in chapter`, 가운데를 누르면 메뉴(`back_button`·`search_button`·`navigation_button`·`settings_button`·`bookmark_button`, 아래 `chapter_title`·`book_progress`·`book_location`). **책 제목은 메뉴·목차(`ebook_navigation_container`)·창 제목(`Hoopla`) 어디에도 없다.**
  - Compose 화면을 누르면 누름 알림(`TYPE_VIEW_CLICKED`)이 오지 않는다.
  - **▶ 로 누른 칸**: ▶ 를 누르면 불러오는 화면의 닫기 단추(이름 없는 Button, 설명 `Close`)가 `TYPE_WINDOW_CONTENT_CHANGED` 를 보내고, 이어 **누른 칸 하나만**(`thumbnail`·`myhoopla_borrowed_row_N`, 제목·권호까지 든 채) 같은 알림을 보낸다. 누른 표지가 불러오는 화면으로 커지는 전환 때문이다. ▶ 가 셋인 Home·My Hoopla 에서 세 권을 두 번씩 눌러 12번 모두 맞았다. 그때 창 뿌리를 읽으면 아직 앞 화면이고, 바쁜 에뮬에서는 칸의 알림이 1초 넘게 늦었으므로 화면·시간이 아니라 순서로 가른다. 누른 칸만 보내는 까닭은 앱 코드에 있다: 누른 책의 번호를 적어 두고 번호가 같은 칸에만 전환을 건다.
  - **요소 번호**: 앱이 바빠 답이 늦으면 알림의 요소를 읽지 못하지만(null), 알림에는 요소 번호(`AccessibilityRecord.getSourceNodeId`)가 들어 있고 화면을 훑을 때 얻는 칸의 번호(`AccessibilityNodeInfo.mSourceNodeId`)와 같다. 그래서 앞서 본 칸으로 책을 안다(`nodeKey`). 공개 API 가 아니라 리플렉션으로 읽고, 못 읽으면 요소를 얻을 때만 안다. 부하가 큰 에뮬에서는 닫기 단추의 알림까지 읽지 못한 때가 있어(2026-12-29), 칸의 화면에서 처음 보는 번호의 알림을 못 읽은 것도 시작으로 보되 더 엄하게 가른다: 읽기 단추가 있는 칸만, 다른 칸의 알림이 섞이지 않고, 상세를 거치지 않고 15초 안에 열렸을 때만. 알림의 요소를 하나도 못 읽게 한 진단 빌드로 Home·My Hoopla 에서 여섯 번 눌러 모두 맞았다.
  - **책을 정하는 데 쓰지 않는 것**: 쪽수(만화도 전자책도. 상세와 읽는 화면의 쪽수가 다른 책이 있고 글자 크기로도 바뀐다. 2026-12-29 사용자 결정), 본문 웹 화면의 문서 제목(출판사가 붙인 이름 `cover`·`bicycleraceepub`), My Hoopla 의 순서. 앱의 데이터 창구·방송·미디어 세션·창 제목에는 책이 드러나지 않는다.
  - 만화(한 권 빌려 확인, 『Secret Wars』 Issues 1-9): 처음 열면 사용법 창(`comic_tutorial_bg`). 쪽 그림 `comic_image` 의 설명이 `Comic page 1 of 285. Double tap …`(메뉴 없이도), 메뉴에 `close`·`seek_bar`·`pagination` `1/285`. 제목은 없다. My Hoopla 줄은 `subtitle` 이 저자가 아니라 권호 `1-9`, Home 칸은 이름 없는 글자 `Issues 1-9`.
  - 고정 쪽 전자책(한 권 빌려 확인, 『Summer Games Picture Book』): 열면 메뉴가 떠 있고 제목이 `secondary_title`(넓은 화면은 `compat_toolbar` 안의 이름 없는 글자), 쪽이 `pagination` `1 of 34`(가로는 두 쪽씩 `1 of 18`). 이 두 요소는 고정 쪽 읽는 화면(`fixed_layout_reader`)에만 있다. 가운데를 눌러 메뉴를 닫으면 웹 화면뿐이라 제목도 쪽도 없다.
  - **읽는 화면이 뜨기 직전의 목록**: 느린 에뮬에서는 불러오는 화면이 걷히고 읽는 화면이 뜨기까지 0.03~0.5초 동안 뒤의 목록이 다시 보인다(2026-12-29, 신호 기록). 이것을 열기를 그만둔 것으로 보면 누른 책을 잊어 책 모름이 된다. 그래서 목록으로 돌아온 뒤 2초 안에 읽는 화면이 열리면 그 전에 알아 둔 누른 칸을 그대로 쓰고(돌아온 뒤에 처음 온 칸의 알림은 쓰지 않는다), 지났거나 다시 불러오는 화면이 보이거나 상세로 들어가면 잊는다.
  - **인터넷이 없을 때**(2026-12-29): 앱 전체가 받은 책 목록 `Downloads`(`offline_container`) 하나로 바뀐다. 줄은 이름이 없고(안에 `title`·`subtitle`·`action_text`·`cover_art` 위 `progress_bar`), 만화도 권호 없이 저자만 보인다. 줄을 눌러도 상세가 없고, ▶ 를 눌러도 **누른 줄이 알림을 보내지 않는다**. 그래서 여기서 연 책은 책 모름이다(고정 쪽 전자책만 메뉴의 제목으로 안다). 끊기기 전에 본 상세나 누른 칸은 잊는다(`Hoopla.offline`). 홈에서 누를 때 인터넷이 없으면 먼저 알린다(`needsInternet`). 누른 순간 그 줄의 ▶ 만 화면에서 사라지지만 그동안 앱이 멈춰 요소를 제때 읽을 수 없고, 화면 캡처는 바로 찍으면 아직 그대로, 0.08초 뒤면 이미 캡처가 막힌 읽는 화면이라 쓰지 못한다. 흐르는 글의 본문은 읽히므로 전에 읽은 장이면 글로 맞출 수 있지만 하지 않기로 했다(2026-12-29 사용자 결정). 인터넷이 있을 때 상세의 `Read` 로 연 뒤 읽는 도중 끊긴 것은 그 책 그대로이고 진행률도 읽는다(에뮬에서 확인).
  - **일부러 어긋나게 연 것**(2026-12-29 에뮬): 맞음 = ▶ 연타, 취소 뒤 다른 ▶, 여는 중·읽는 중 화면 끄기, 여는 중 홈으로 나가기, Hoopla 강제 종료 뒤 첫 ▶(네 번 중 세 번), 검색에서 제목이 같은 다른 책의 상세를 본 뒤 만화 상세, 프랑스어. 글자 150% 는 다섯 번 중 두 번(빗나간 세 번은 모두 누른 칸의 알림이 오지 않은 것이다). 책 모름 = ▶ 둘을 동시에, 여는 중 화면 돌리기. 취소하자마자 다른 책의 상세에서 `Read` 는 앞의 책으로 적힐 수 있어 고쳤다(칸이 있는 화면에서 상세로 들어가면 누른 칸을 잊는다). 바쁜 에뮬에서는 닫기 단추의 알림만 오고 누른 칸의 알림이 끝까지 오지 않은 때가 있다(책 모름).
  - 읽는 화면은 `MainActivity` 에서만 열린다(앱 코드): 만화 끝에서 다음 권으로 바로 넘어가는 길은 없고, 홈 화면 위젯은 오디오북·음악뿐이다. ▶ 는 My Hoopla 와 홈의 `Recently Borrowed` 에서 보았고 Comics·검색 결과의 빌린 책에는 없다(상세를 거친다).
  - 계정 없이 볼 자료(화면 구조·신호 기록·5.1.1 APK)는 저장소 밖 `design-review/hoopla-5.1.1`(git 제외)에 있다.
  - 빌리면 저절로 받는다(`Downloaded`). 받아 두지 않은 책을 열면 표지와 닫기 단추(설명 `Close`)뿐인 불러오는 화면이 받는 동안 떠 있고, 다 받고도 읽는 화면이 뜨기까지 빈 화면이 몇 초~10초 넘게 이어지기도 한다(에뮬에서 400kbps 로). 그동안 글자가 하나도 없으므로 글자가 보일 때까지 연 책을 기억해 둔다. ▶ 단추는 받는 동안에도 그대로다.
  - My Hoopla 의 줄은 최근에 읽은 순서로 보이고 새로 빌린 책은 맨 아래다(읽고 돌아온 직후에는 아직 바뀌지 않을 때가 있어 연 책을 순서로 정하지 않는다). Home 의 칸은 화면 끝에 걸리면 제목 없이 ▶ 만 보이거나 만화의 권호 줄만 빠지므로, 온전히 보일 때 번호(`card_play_button_<번호>`)마다 제목·저자를 적어 둔다.
  - 그림책은 표지가 정사각이라 공통 규칙(세로로 긴 것만)에 걸려 버려졌다. Hoopla 만 `usableCover` 를 덮어 상세의 표지를 자른다.
- **남은 것**: 읽어 주는 그림책(Read-Along), 권호 없는 만화를 빌려 열기, 실기기(모두 **미확인**). 영어 말고 다른 언어의 글자는 앱 자원에서 꺼냈다(스페인어는 에뮬에서 My Hoopla 의 ▶ 와 상세의 `Leer` 로, 프랑스어는 My Hoopla 의 ▶ 로 확인, 나머지는 **미확인**).

### 네이버 웹툰 `com.nhn.android.webtoon` 2.50.0·WEBTOON `com.naver.linewebtoon` 26.122.1 (2026-12-30, 에뮬레이터, 로그인 없이)

- 국내판은 Play 스토어(`CremaPebble_A11_Play`), 글로벌판은 한국 Play 에 없어 사용자가 받은 APK(서명이 국내판·`m.webtoons.com` 의 assetlinks 와 같다)를 `CremaPebble_A13` 에 깔았다. 두 앱은 서로 다른 앱이다(요소 이름·화면 이름이 모두 다르다).
- 국내판 제목은 글자 사이마다 폭 없는 공백(U+200B)이 있다(상세·베스트도전). 최근 본에는 없다. 상세의 위 막대 `text_episodelist_appbar_title` 은 밀어도 남는다. 베스트도전 상세는 Compose 라 이름이 없다.
- 글로벌판 상세는 아래로 밀면 머리(`title_text`·`author_name`·`poster_thumbnail`)가 요소에서 사라진다. 화를 읽고 돌아와도 밀린 그대로라 창 번호로 기억한다. CANVAS 작가 글자 뒤에는 ` icon` 이 붙는다(작가 표시 그림).
- 읽는 화면은 둘 다 화면 캡처를 막고, 메뉴는 열 때 몇 초 떠 있다 사라진다.
- 최근 본의 `이어보기` 는 누르자마자 읽는 화면이 떠 누름 알림의 요소를 얻지 못했다(에뮬, 책 모름이 되었다). 알림에 남은 요소 번호(`nodeKey`, Hoopla 와 같은 방법)로 앞서 본 단추의 칸을 찾는다(`Click.key`). 요소를 얻어도 서재가 멈추기 전이면 칸을 몰라 같은 방법으로 찾고, 누른 것이 다른 요소면 번호가 겹쳐도 찾지 않는다.
- 글로벌판은 읽던 작품의 상세를 열면 머리가 보이기 전에 회차 목록까지 밀려 있다. 요소로는 잠깐 있어 처음 보는 창은 내용이 바뀔 때마다 읽고, 끝내 못 읽으면 앞서 본 상세의 작품이 아니라 책 모름으로 둔다. 위 탭 줄을 끌어 내리면 머리(표지)가 펴진다.
- 국내판 공개 검색 `https://comic.naver.com/api/search/all?keyword=<제목>`(robots.txt 가 막지 않는다): `searchWebtoonResult`·`searchBestChallengeResult`·`searchChallengeResult` 의 `searchViewList[]` 에 `titleId`·`titleName`·`webtoonLevelCode`·`displayAuthor`·`thumbnailUrl`. 글로벌판 웹 검색은 robots.txt 가 막아 쓰지 않는다.
- **미확인**: 실기기, 로그인한 계정, 유료 화, 컷툰, 임시저장·Downloads 에서 열기, 도전만화.

### Legimi `legimi.android.main` (2027-01-02, 갤럭시 A23(안드로이드 14), 3.31.0, 무료 전자책 두 권, **보류**, hissinger/readblio#42)

폴란드 전자책 구독 앱(.NET MAUI). 시험한 에뮬레이터에서는 실행을 막아 실기기가 필요하다. 아래에서 (코드)는 APK 의 .NET 코드에서 읽은 것이고 시험한 것이 아니다.

- **보류한 까닭**: 위 `새 앱을 지원할지 정하는 기준` 에 맞지 않는다. 이미 연 적 있는 책은 첫 탭에서 열고 나오면 알 수 있지만, 첫 탭에는 한 번이라도 연 책만 나와(코드) **새 책은 책장에서 열어야 하고**, 책장에서 연 책은 읽고 나와도 어떤 책인지 알 수 없다. 나머지 방법은 사용자가 따로 기억해서 할 일이 있다.
- **다시 볼 때**: Legimi 가 아래 셋 가운데 하나라도 해 주면. 그러면 평소처럼 책을 열어 읽기만 해도 될 것으로 보인다(Legimi 가 바뀌기 전에는 시험할 수 없다).

| Legimi 가 해 줄 것 | 책 | 저자 | 표지 |
|---|---|---|---|
| 1. 읽는 화면의 창 제목을 `제목 – 저자` 로(아마 가장 간단, Google Play 북도 창 제목으로 책을 안다) | 어디서 열어도 | 창 제목에 넣으면 | 없음. 제목이 보이는 화면(책장 목록 보기·첫 탭)에서 같은 제목의 칸을 잘라 올 수 있고, 격자 보기에서는 안 된다 |
| 2. 책을 열 때 제목·저자·표지 그림·진행률을 담은 브로드캐스트 인텐트 | 어디서 열어도 | 있음 | 원본 |
| 3. 책장·첫 탭에서 누른 책의 누름 알림에 제목·저자 | 거기서 눌러 연 책만 | 있음 | 누른 칸에서 잘라 올 수 있다 |

- 특정 책을 열어 주기만 하는 인텐트로는 모자란다: Legimi 안에서 연 책은 여전히 모른다.
- 진행률은 지금도 읽는 화면에 보인다. 표지가 없어도 책과 읽은 시간은 적을 수 있고, 표지는 사용자가 `인터넷에서 표지 찾기` 로 넣을 수 있다.
- **책을 알 수 없는 까닭**
  - 책을 눌러도 누름 알림이 없다(아래 탭 단추는 온다).
  - 읽는 화면 `legimi.activities.ViewerActivity`: 화면·메뉴·창 제목(`Legimi e-books`)·알림·숨은 요소 어디에도 제목이 없다. 메뉴 없이 위치 `BookPositionLabel`(`7%`·`Strona 2 z 8`)과 장의 남은 쪽 `LeftTextLabel` 만 보이고, 두 책이 똑같이 `3%`·`17 stron do końca rozdziału` 여서 위치로도 가를 수 없다.
  - 목록 칸에 책 번호가 없다: 고유번호(`uniqueId`)·extras·상태·설명이 모두 비어 있고 칸 번호(`CollectionItemInfo`)는 자리의 번호다. 책 id 는 앱 안에서만 쓴다.
- **되지만 따로 할 일이 있는 방법**

| 방법 | 사용자가 할 일 |
|---|---|
| 첫 탭 `Moje Legimi` 의 `Ostatnio czytane`(최근 읽은 책) 맨 앞 | 읽은 뒤 그 탭에 들르기 |
| 목차(제목은 `GoBackButton` 옆의 이름 없는 글자) | 책을 열 때마다 목차 열기 |
| 책장 `Półka` 의 맨 위 | 정렬을 `Ostatnio otwarte` 로, 보기를 목록으로 바꾸기. 처음 정렬(`Ostatnio dodane`)이면 **다른 책이 들어온다**. 지금 정렬은 책장 화면에서 읽을 수 없다 |

- **첫 탭**: 어디에서 열었든 마지막으로 연 책이 맨 앞이다. 두 책을 번갈아 첫 탭에서 연 다섯 번, 책장에서 열고 첫 탭에 들른 네 번 모두 맞았고 옛 순서는 보이지 않았다.
  - 목록 `LastReadList` 안의 칸 번호 0 만 본다(`Title`·`Author`). 아래 추천 줄도 `Title` 이름을 쓴다. 추천 줄을 옆으로 밀면 보이는 첫 칸이 2번으로 나와 밀린 것을 가를 수 있다.
  - 다 내려받았고 한 번이라도 연 책을 마지막으로 연 순서(`LastAccess`)로 12권까지, 탭을 열 때마다 새로 읽는다(코드). 오디오북도 섞이고, 짝인 전자책이 있으면 그 전자책으로 보인다(코드).
  - 전자책을 열면 재생 중이던 오디오가 꺼진다(무료 샘플로 확인, 코드도 같다). 재생은 사용 기록에 포그라운드 서비스 `legimi.player.AudioService` 의 시작·끝으로 남는다.
  - **미확인**: 처음 여는 책, 읽다가 홈으로 나간 뒤 나중에 들르기, 무료 미리 보기, 다른 기기에서 읽고 동기화.
- **책장**: 처음 보기는 격자(표지뿐, 제목 없음), 목록 보기에만 `Title`·`Author`. 표지 위에 ⋮ 단추·형식 딱지·진행률 막대가 겹친다.
- **홈에서 열기**: 특정 책을 여는 공개된 길을 찾지 못했다(`ViewerActivity`·`MainActivity` 는 내보내지 않는다). `SplashActivity` 를 앞 화면을 비우고 열면 첫 탭이 뜬다.
- **읽은 시간만 세기**: 읽는 화면이 따로 된 액티비티라 될 것으로 보인다(만들지도 시험하지도 않았다).
- **쓰지 않는 것**: Legimi 화면을 대신 조작하기(목차 열기·덮개로 가로채기), 책 본문을 읽어 알아보기(웹 화면 본문이 요소로 읽히지만 쓰지 않는다, 모두 사용자 결정). 투명 덮개로 누른 자리 얻기는 다른 앱 위의 누름이 0,0 으로 와서 안 된다(안드로이드 11·14). 누른 줄의 강조는 책이 열리기 전에 사라지고 때를 알 알림이 없다. `AudioService`(MediaBrowserService)는 연결을 거절한다.
- **미확인**: BOOX 등 전자잉크 기기, 구독 책, 반납일(`RentalStatus` 요소가 있으나 화면에서 보지 못했다).

### Empik Go `com.empik.empikgo` (2027-01-02, 에뮬레이터 `CremaPebble_A11_Play_Legimi`(안드로이드 11), Play 스토어 3.17.9, 로그인 없이 무료 EPUB 샘플 하나, **보류**(유료 구독 필요), hissinger/readblio#43)

- 책을 읽으려면 유료 구독이 필요하다(7일 무료 체험도 결제 카드를 넣어야 한다). 로그인하지 않으면 서재가 비어 있어 서재에서 여는 것은 보지 못했다.
- **Legimi 보다 쉬워 보인다**: 읽는 화면 메뉴에 제목이 있고 누름 알림이 온다(상세의 샘플 읽기, 아래 작은 재생 막대).
- 읽는 화면은 EPUB `EbookActivity`·PDF `PdfReaderActivity`, 오디오북은 `AudioBookPlayerActivity` 로 나뉜다.
  - 메뉴 없이: `percentCounterTextView` `Przeczytane 7%`·`pagesCounterTextView` `Strona 7/91`.
  - 메뉴: 책 제목 `ebookToolbarTitleTextView`, 장 제목은 따로 `readerBottomBarChapterTitle`.
- 책 상세: `productDetailsTitleTextView`·`productDetailsAuthorsTextView`(`Prus Bolesław` 처럼 성이 앞)·종류 `lightBookCoverBookType`(`e-book`), 표지 위쪽에 종류 딱지가 겹친다.
- 아래 탭 위의 작은 막대에 마지막으로 연 책 `miniPlayerTitleTextView` 와 남은 쪽.
- **미확인**(구독 필요): 서재 칸(배치 파일에는 `libraryItemTitleTextView`·`libraryItemAuthorTextView`·`libraryItemCoverView`)과 누름 알림, PDF 화면(`pdfReaderTooolbarTitle`·`pdfReaderBottomBarProgressionText`), 제목·저자가 같은 다른 판, `empikgo://` 링크로 열기, 이용 기한 `productDetailsLicenseEndDateText`, 전자잉크 기기.

### Storytel `grit.storytel.app` (2027-01-02, 에뮬레이터 `CremaPebble_A11_Play_Legimi`(안드로이드 11), Play 스토어 26.51, 로그인 화면까지만, **보류**(유료 구독 필요), hissinger/readblio#44)

- 첫 화면이 계정 만들기·로그인뿐이고 읽으려면 유료 구독이 필요하다(무료 체험도 결제 수단을 넣어야 한다, 싱가포르 사이트 기준). 서재·상세·읽는 화면은 보지 못했고 아래는 APK 에서 본 것이다.
- 액티비티가 `grit.storytel.app.MainActivity` 하나라 이름으로 읽는 화면을 가를 수 없다. 전자책과 오디오북이 한 화면을 쓰는 것으로 보여(`frag_audio_and_epub`·`fragment_container_view_epub`) 읽기와 듣기도 갈라야 한다.
- `MainActivity` 가 책 상세 웹 링크(`/…/books/…`)를 받는다(열어 보지 않았다).
- **미확인**(구독 필요): 읽는 화면 가르기, 메뉴 안팎의 제목·진행률, 서재·상세의 칸과 누름 알림, 홈에서 링크로 열기, 전자잉크 기기.

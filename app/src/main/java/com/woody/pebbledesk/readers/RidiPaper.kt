package com.woody.pebbledesk.readers

import android.view.accessibility.AccessibilityNodeInfo

/**
 * RIDIPAPER 4 기기의 리디 앱(`com.ridi.paper`, RP400_1.0.9. 휴대폰 리디가 React Native 로 바뀌기 전의 안드로이드 화면이라 요소 이름이 다 있다.
 * 2026-11-29 갤럭시 A23 에서 확인). 32비트 ARM 라이브러리만 있어 arm64 전용 에뮬레이터에는 깔리지 않는다.
 * 서재 `MainActivityPaper` 의 칸은 제목을 믿을 수 없다: 내 서재 격자 칸은 표지·진행률뿐이고, 목록 칸(구매 목록·내 서재 목록 보기)의 `title` 은
 * 글자 자체가 `유시민의 ... ` 처럼 잘려 있다. 그래서 책은 읽는 화면 메뉴 위 막대의 제목(`title`, 전체 제목)으로 알고,
 * 서재에서는 내 서재 아래 `최근 본 작품` 줄(전체 제목 `recent_book_title`·표지 `recent_book_cover`·진행률 `recent_book_progress_text`)만 칸으로 읽는다.
 * 진행률은 아래 좌·우 정보(뷰어 설정에서 켰을 때 `reader_left_info`·`reader_right_info`), 없으면 메뉴의 쪽 `1` · `51`(두 요소).
 * 읽는 화면은 화면 캡처를 막아(갤럭시에서 빈 그림) 표지는 서재의 최근 본 작품 줄에서만 자른다.
 */
object RidiPaper : ReaderApp(
    pkg = "com.ridi.paper", classPrefix = "com.ridi",
    shelves = setOf("com.ridi.books.viewer.main.activity.MainActivityPaper"),
    viewers = setOf(
        "com.ridi.books.viewer.reader.epub.EPubReaderActivityPaper",
        "com.ridi.books.viewer.reader.epub.EPubReaderActivity",
        "com.ridi.books.viewer.reader.bom.BomReaderActivity",
        "com.ridi.books.viewer.reader.pagebased.pdf.PDFReaderActivity",
        "com.ridi.books.viewer.reader.pagebased.comic.ComicBookReaderActivity",
        "com.ridi.books.viewer.reader.pagebased.comic.webtoon.WebtoonReaderActivity",
    ),
    titles = listOf("recent_book_title"), thumbs = listOf("recent_book_cover"), authors = emptyList(), progress = "recent_book_progress_text", due = null,
    viewerProgress = listOf("reader_right_info", "reader_left_info"), viewerTitle = "title",
    viewerPages = "reader_toolbar_page_text" to "reader_toolbar_max_page_text",
) {
    /**
     * 서재 칸은 최근 본 작품 줄 하나. 기본 칸 찾기(제목에서 위로 올라가며 제목이 하나뿐인 가장 큰 묶음)는 격자·목록이 다 든
     * 서재 묶음을 칸으로 잡아, 격자 칸을 눌러도 최근 본 작품 책이 되었다.
     */
    override fun shelfCells(root: AccessibilityNodeInfo): List<Cell> = root.byId(pkg, RECENT_BAR).mapNotNull(::readCell)

    /**
     * 누른 것이 최근 본 작품 줄일 때만 그 책: 누른 글자(`최근 본 작품`·제목·`1%`·`최근 본 작품 목록`) 가운데 방금 본 줄([last])의 제목과 같은 것.
     * 누른 순간 화면이 읽는 화면으로 넘어가는 중이라 창에서 줄을 다시 찾을 수 없고(갤럭시 A23), 기본의 누른 글자 읽기는 맨 앞 `최근 본 작품` 을 제목으로 잡는다.
     * 오른쪽 `최근 본 작품 목록` 단추는 목록을 여는 것이라 뺀다. 격자·목록 칸은 제목이 없거나 잘려 있어 책 모름으로 두고 메뉴의 제목으로 안다.
     */
    override fun clickedCell(source: AccessibilityNodeInfo?, text: List<CharSequence>, windows: AppWindows, last: List<Cell>?): Cell? {
        if (source?.viewIdResourceName == "$pkg:id/$RECENT_LIST") return null
        val texts = text.map(::plain).toSet()
        return last?.firstOrNull { it.title in texts }?.copy(stale = true)
    }

    /** 내 서재 아래 최근 본 작품 줄 */
    private const val RECENT_BAR = "recent_book_bar"

    /** 최근 본 작품 줄 오른쪽의 목록 단추 */
    private const val RECENT_LIST = "open_recent_book_button"
}

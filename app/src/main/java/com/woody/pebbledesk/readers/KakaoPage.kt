package com.woody.pebbledesk.readers

import android.content.Intent
import android.graphics.Rect
import android.net.Uri
import android.view.accessibility.AccessibilityNodeInfo
import com.woody.pebbledesk.ShelfBook

/**
 * 카카오페이지(`com.kakao.page`, 웹툰·웹소설·책. 로그인해야 보관함이 보인다. 7.34.0, 2026-12-01 갤럭시 A23 에서 확인).
 * 작품 하나를 책 한 권으로 보고 읽는 화(`3화`)를 진행률 대신 둔다(네이버 시리즈·Mihon 과 같다. 화 안의 쪽은 쓰지 않는다).
 * - 보관함(`gnb.GnbActivity` 안, 탭 최근 본·내 서재·좋아요·구매 작품·다운로드): 작품 칸(`layoutContents`)에 제목 `tvTitle`·`웹툰   액션   강풀`
 *   (종류 · 장르 · 작가) `tvSubtitle`·표지 `ivThumbnail`(왼쪽 위에 `기다무` 딱지가 겹친다)·`이어보기` 단추(`ivIcon`). 칸을 누르면 작품 상세,
 *   `이어보기` 는 바로 읽는 화면. 같은 화면의 홈 추천 칸도 `tvTitle`·`ivThumbnail` 이지만 `tvSubtitle` 이 없어 칸으로 보지 않는다([readCell]).
 * - 작품 상세(`contentshome.ContentsHomeActivity`): 머리 `lay_info` 안에 제목 `title`·작가 `author`, 표지는 머리 묶음 `lay_summary` 의 `thumbnail`(설명은 앱 언어마다 다르다,
 *   딱지가 겹친다). 회차 칸도 `title`·`thumbnail` 을 쓰지만 `author` 가 없다([detail]). 아래로 밀면 머리가 접혀 사라지는데(`첫 화 보기` 탭은 열자마자
 *   접히기도 한다) 그동안도 같은 작품이라 상세 화면에 있는 동안은 잊지 않는다([KakaoPageReader.keepsHidden]). `첫 화 보기` 탭이 있는 상세는 화면 캡처를 막는다.
 * - 읽는 화면: 웹툰 `viewer.image.UserComicViewerActivity`(옛 뷰, 메뉴 위 막대 `viewer_menu_title` 은 화 이름 `3화 영웅`·`로열 셰프 영애님 01화` 이라 작품 제목을 알 수 없다),
 *   웹소설 `viewer.ViewerActivity`(메뉴가 Compose `viewerMenuLayout`: 첫 단추(`뒤로가기`·영어 `Go back`) 옆 글자가 `작품 제목 1화`). 둘 다 화면 캡처를 막는다.
 *   책(`epub.activity.UserEpubViewer2Activity`)·슬라이드(`slide.activity.UserSlideViewerActivity`)·톡(`talk.UserTalkViewerActivity`) 뷰어는 무료로 열 작품이 없어 보지 못했다.
 * 표지는 상세·보관함 칸에서 잘라 와 딱지가 함께 찍힌다(카카오페이지 웹 검색은 화면에서 그리고, 그 뒤의 검색 API 는 웹페이지에서 부를 때만 답해 쓰지 않는다).
 * 원스토어 판(`KakaoPage: Complete Edition`, [KakaoPageOneStore])은 패키지만 다르다: 2026-12-05 원스토어 쪽에서 7.34.0 으로 Play 판과 같은 판이라
 * 화면 이름(코드 이름공간 `com.kakaoent.presentation`)은 같고 요소 이름의 앞만 그 패키지로 본다(Kotatsu Redo 와 같은 경우. 2026-12-05 갤럭시 A23 에서 보관함 이어보기로 확인).
 */
open class KakaoPageApp(pkg: String) : ReaderApp(
    pkg = pkg, classPrefix = "com.kakaoent.presentation",
    shelves = setOf(
        "com.kakaoent.presentation.gnb.GnbActivity",
        DETAIL,
        "com.kakaoent.presentation.search.SearchActivity",
    ),
    viewers = setOf(
        "com.kakaoent.presentation.viewer.ViewerActivity",
        "com.kakaoent.presentation.viewer.image.UserComicViewerActivity",
        "com.kakaoent.presentation.viewer.epub.activity.UserEpubViewer2Activity",
        "com.kakaoent.presentation.viewer.slide.activity.UserSlideViewerActivity",
        "com.kakaoent.presentation.viewer.talk.UserTalkViewerActivity",
    ),
    titles = listOf("tvTitle"), thumbs = listOf("ivThumbnail"), authors = emptyList(), progress = null, due = null,
    viewerProgress = emptyList(), openOnViewer = true,
) {
    override fun newAdapter(): ReaderAdapter = KakaoPageReader(this)

    /**
     * 홈에서 열기: 보관함 › 최근 본(`kakaopage://open/inven/recent`). 웹툰은 보관함·작품 화면을 거쳐야 어떤 작품인지 알 수 있어서다.
     * 링크는 위 탭만 고르고 거르기(전체·웹툰·웹소설·책)는 앱이 기억한 대로. BOOX 가 얼린 앱은 런처로 풀어야 해서 앱을 연다
     */
    override fun open(ctx: HomeContext, book: ShelfBook): OpenResult =
        if (ctx.frozen) OpenResult.Launch else OpenResult.Start(Intent(Intent.ACTION_VIEW, Uri.parse(RECENT_LINK)).setPackage(pkg))

    /**
     * 보관함 거르기(`웹툰`)·아래 탭을 누르고 다른 작품을 열면 앞서 누른 칸을 버린다(누른 칸은 읽는 화면이 열려야 편 것으로 본다)
     */
    override val forgetsClickOnOtherTap: Boolean get() = true

    /**
     * 누른 칸. 보관함 칸의 `이어보기` 를 누르자마자 앱이 작은 창(`dr`)을 띄워 보관함 창을 다시 찾지 못하기도 해서(누름이 빈 칸으로 왔다),
     * 그 단추면 방금 읽어 둔 보관함 칸([last]) 가운데 단추 자리가 든 칸으로 본다. 다른 요소는 하지 않는다(같은 화면의 홈 추천 칸·상세의 회차 칸이
     * 앞서 읽은 보관함 칸 자리와 겹칠 수 있다)
     */
    override fun clickedCell(source: AccessibilityNodeInfo?, text: List<CharSequence>, windows: AppWindows, last: List<Cell>?): Cell? =
        super.clickedCell(source, text, windows, last) ?: source?.let { cellAt(it.viewIdResourceName, it.bounds(), last) }

    /** 누른 요소 [id] 가 `이어보기` 단추면 방금 읽어 둔 칸 [last] 가운데 [at] 이 통째로 든 칸(오래됐을 수 있어 [Cell.stale]). 아니면 null */
    internal fun cellAt(id: String?, at: Rect, last: List<Cell>?): Cell? =
        if (id?.substringAfter(":id/") !in CONTINUE) null else last?.firstOrNull { it.cell.contains(at) }?.copy(stale = true)

    /**
     * 보관함 칸: 작품 칸 묶음(`layoutContents`)이고 `tvSubtitle`(종류 · 장르 · 작가)이 있는 것만, 작가는 그 줄의 셋째 칸부터.
     * 목록에 작품이 한 권뿐이면 아래 탭을 눌러도 위로 올라가며 화면 전체가 그 한 권의 칸으로 보였다(아래 탭이 목록 자리에 겹친다)
     */
    override fun readCell(cell: AccessibilityNodeInfo): Cell? {
        if (cell.viewIdResourceName != "$pkg:id/$CELL") return null
        val base = super.readCell(cell) ?: return null
        var subtitle: String? = null
        fun walk(n: AccessibilityNodeInfo, depth: Int) {
            if (subtitle != null) return
            if (n.viewIdResourceName == "$pkg:id/$SUBTITLE") n.text?.let(::plain)?.let { subtitle = it }
            if (depth < WALK_DEPTH) for (i in 0 until n.childCount) n.getChild(i)?.let { walk(it, depth + 1) }
        }
        walk(cell, 0)
        val line = subtitle ?: return null
        return base.copy(author = subtitleAuthor(line))
    }

    /** `웹툰   액션   강풀` → `강풀`(종류·장르 뒤가 작가, 여럿이면 `앤트스튜디오,리샤` 그대로). 칸이 둘 이하면 "" */
    internal fun subtitleAuthor(line: String): String = line.trim().split(GAP).drop(2).joinToString(" ").trim()

    /**
     * 작품 상세의 머리: `lay_info` 안에 `title`·`author` 가 둘 다 있는 것. 표지는 머리 묶음 `lay_summary` 안의 `thumbnail`
     * (회차 칸도 `thumbnail` 이고, 설명은 앱 언어마다 다르다: `작품 섬네일 크게보기`·`Enlarge thubnail`). 없으면 null
     */
    fun detail(root: AccessibilityNodeInfo): Cell? {
        var head: Cell? = null
        var thumb: Rect? = null
        fun walk(n: AccessibilityNodeInfo, depth: Int, inSummary: Boolean) {
            val id = n.viewIdResourceName?.substringAfter(":id/")
            if (id == HEAD && head == null) head = headOf(n)
            if (id == "thumbnail" && inSummary && thumb == null) thumb = n.bounds()
            if (depth < DEEP_WALK_DEPTH) for (i in 0 until n.childCount) n.getChild(i)?.let { walk(it, depth + 1, inSummary || id == SUMMARY) }
        }
        walk(root, 0, false)
        return head?.copy(thumb = thumb?.takeIf(::usableThumb))
    }

    /** 머리 묶음 [n] 의 제목·작가(둘 중 하나라도 없으면 회차 칸·`이어보기` 단추라 null) */
    private fun headOf(n: AccessibilityNodeInfo): Cell? {
        val texts = HashMap<String, String>()
        fun walk(c: AccessibilityNodeInfo, depth: Int) {
            val id = c.viewIdResourceName?.substringAfter(":id/")
            val t = c.text?.let(::plain)
            if (id != null && !t.isNullOrEmpty()) texts.putIfAbsent(id, t)
            if (depth < WALK_DEPTH) for (i in 0 until c.childCount) c.getChild(i)?.let { walk(it, depth + 1) }
        }
        walk(n, 0)
        val title = texts["title"] ?: return null
        val author = texts["author"] ?: return null
        return Cell(title, author, -1, -1, null, n.bounds())
    }

    /** 읽는 화면은 모르는 작품으로 읽는다([viewerInfo]) */
    override fun readViewer(windows: AppWindows): ViewerInfo = viewerInfo(windows, null)

    /**
     * 메뉴 위 막대: 웹툰은 화 이름이라 화로([comicChapter]), 웹소설은 `작품 제목 1화` 를 [known](편 책 기록의 작품 제목)으로 나눈다([splitNovel]).
     * 메뉴가 닫혀 있으면 아무것도 모른다
     */
    fun viewerInfo(windows: AppWindows, known: String?): ViewerInfo {
        windows.all.flatMap { it.byId(pkg, COMIC_TITLE) }.firstNotNullOfOrNull { it.text?.let(::plain)?.takeIf(String::isNotEmpty) }
            ?.let { return ViewerInfo(null, "", -1, chapter = comicChapter(it, known)) }
        val menu = windows.all.flatMap { it.byId(pkg, NOVEL_MENU) }.firstOrNull() ?: return ViewerInfo(null, "", -1)
        val nodes = ArrayList<Triple<String?, String?, Rect>>()
        fun walk(n: AccessibilityNodeInfo, depth: Int) {
            nodes += Triple(n.text?.let(::plain), n.contentDescription?.let(::plain), n.bounds())
            if (depth < WALK_DEPTH) for (i in 0 until n.childCount) n.getChild(i)?.let { walk(it, depth + 1) }
        }
        walk(menu, 0)
        val text = novelMenuTitle(nodes) ?: return ViewerInfo(null, "", -1)
        val (title, chapter) = splitNovel(text, known) ?: return ViewerInfo(null, "", -1)
        return ViewerInfo(title, "", -1, chapter = chapter)
    }

    /** 웹툰 화 이름 [text] 이 작품 제목 [known] 으로 시작하면(`로열 셰프 영애님 01화`) 뗀 뒤 글자, 아니면(`3화 영웅`) 그대로 */
    internal fun comicChapter(text: String, known: String?): String =
        known?.let { afterTitle(text, it) }?.takeIf(String::isNotEmpty) ?: text

    /**
     * 웹소설 메뉴의 (글자, 설명, 자리)들(앞에서부터)에서 첫 단추(글자 없이 설명만 있는 맨 앞 것, `뒤로가기`·`Go back`)와 같은 줄의 글자.
     * 설명은 앱 언어마다 달라 보지 않는다. 없으면 null
     */
    internal fun novelMenuTitle(nodes: List<Triple<String?, String?, Rect>>): String? {
        val back = nodes.firstOrNull { (text, desc, _) -> text.isNullOrEmpty() && !desc.isNullOrEmpty() }?.third ?: return null
        return nodes.firstOrNull { (text, _, r) -> !text.isNullOrEmpty() && r.centerY() in back.top..back.bottom }?.first
    }

    /**
     * 웹소설 메뉴 글자 `최강 패밀리가 왔다! 1화` → 작품 제목·화. [known] 으로 시작하면(공백 무시) 그 작품과 뒤의 화,
     * 아니면 끝이 화(`1화`·`외전 3화`·`프롤로그`·`에필로그`)인 것만 나눈다. 나눌 수 없으면 null
     */
    internal fun splitNovel(text: String, known: String?): Pair<String, String>? {
        if (known != null) {
            val rest = afterTitle(text, known)
            if (rest != null) return known to rest
        }
        val m = NOVEL_EPISODE.matchEntire(text.trim()) ?: return null
        return m.groupValues[1].trim() to m.groupValues[2].trim()
    }

    /** [text] 가 [title] 로 시작하면(공백 무시) 그 뒤 글자, 아니면 null */
    private fun afterTitle(text: String, title: String): String? {
        val want = title.filterNot(Char::isWhitespace)
        if (want.isEmpty()) return null
        var matched = 0
        for ((i, ch) in text.withIndex()) {
            if (ch.isWhitespace()) continue
            if (matched == want.length) return text.substring(i).trim()
            if (ch != want[matched]) return null
            matched++
        }
        return if (matched == want.length) "" else null
    }

    /** 보관함 › 최근 본(위 탭 `recent`·`study`·`like`·`paid`·`download`·`bookmark`, 7.34.0 SchemeActivity) */
    private val RECENT_LINK = "kakaopage://open/inven/recent"
    private val CELL = "layoutContents"
    private val SUBTITLE = "tvSubtitle"
    /** 보관함 칸의 `이어보기` 단추와 그 묶음 */
    private val CONTINUE = setOf("ivIcon", "layoutEndItem")
    private val HEAD = "lay_info"
    private val SUMMARY = "lay_summary"
    private val COMIC_TITLE = "viewer_menu_title"
    private val NOVEL_MENU = "viewerMenuLayout"
    /** 보관함 칸 둘째 줄의 칸 사이(공백 셋) */
    private val GAP = Regex("""\s{2,}""")
    private val NOVEL_EPISODE = Regex("""(.+?)\s+((?:외전\s*)?\d+\s*화.*|프롤로그.*|에필로그.*)""")
}

/** 카카오페이지 Play 판 */
object KakaoPage : KakaoPageApp("com.kakao.page")

/** 카카오페이지 원스토어 판(`KakaoPage: Complete Edition`, 패키지만 다르다) */
object KakaoPageOneStore : KakaoPageApp("com.kakao.page.onestore")

/**
 * 카카오페이지의 판단: 작품 상세에서 읽는 화면을 열면 그 상세의 작품([DetailReader], 머리가 접혀도 상세에 있는 동안은 기억), 보관함 칸(`이어보기` 도)은 누른 칸.
 * 둘 다 모른 채 열리면 책 모름(웹툰은 메뉴에 작품 제목이 없어 모름 그대로, 웹소설은 메뉴 제목을 읽으면 열린 때부터 그 작품). 다음 편으로 넘어간 읽는 화면은 같은 작품.
 */
private class KakaoPageReader(private val kakao: KakaoPageApp) : DetailReader(kakao, clickOnly = false, kakao::detail) {
    /** 이번 읽는 화면 진입에서 바탕 흐름이 상세·누른 칸의 책을 폈는가 */
    private var openedOnEnter = false

    override fun openCell(ctx: AppContext, cell: Cell, at: Long?) {
        openedOnEnter = true
        super.openCell(ctx, cell, at)
    }

    /** 지금 들어오는 읽는 화면의 앞 화면([onEnterViewer] 동안만) */
    private var enteringFrom: String? = null

    /** 상세의 머리가 접혀 사라져도 상세 화면에 있는(상세에서 읽는 화면으로 넘어오는) 동안은 그 작품 */
    override fun keepsHidden(ctx: AppContext, gone: Long): Boolean = ctx.screen == DETAIL || enteringFrom == DETAIL

    override fun onEnterViewer(ctx: AppContext, from: String?, again: Boolean) {
        openedOnEnter = false
        enteringFrom = from
        super.onEnterViewer(ctx, from, again)
        enteringFrom = null
        // 상세도 누른 칸도 없이 읽는 화면이 아닌 곳에서 열렸다: 책 모름(앞서 편 작품에 시간이 붙지 않게). 다음 편(읽는 화면 → 읽는 화면)은 같은 작품
        val fromViewer = from != null && app.isViewer(ctx.context, from)
        if (!again && !openedOnEnter && !fromViewer && ctx.unknownOpenAt == null) {
            ctx.unknownOpenAt = ctx.now
            ctx.unknown(ctx.now)
        }
    }

    /** 메뉴 제목을 편 책 기록의 작품 제목으로 나눠 읽는다(웹소설 `작품 제목 1화`) */
    override fun onViewer(ctx: AppContext) {
        val windows = ctx.windows().takeIf { it.all.isNotEmpty() } ?: return ctx.noWindow()
        val known = ctx.recorder.recordedBook(ctx.pkg)?.let { it.seenTitle.ifBlank { it.title } }
        val shown = kakao.viewerInfo(windows, known)
        logShown(ctx, shown)
        retryProgress(ctx, shown.progress)
        recordShown(ctx, shown)
    }
}

/** 작품 상세 */
private const val DETAIL = "com.kakaoent.presentation.contentshome.ContentsHomeActivity"

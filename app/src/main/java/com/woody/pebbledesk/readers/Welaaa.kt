package com.woody.pebbledesk.readers

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import com.woody.pebbledesk.WatchLog

/**
 * 윌라(`kr.co.influential.youngkangapp`, 오디오북·전자책·오디오 웹소설·클래스. 3.9.110, 2026-12-04 에뮬에서 확인).
 * 글로 읽는 것은 전자책(EPUB·PDF, 읽는 화면은 같다)뿐이다(웹소설은 낭독을 듣는 것이라 오디오북과 같은 플레이어 `PlayerActivity` 로 연다). 그래서 전자책만 책으로 본다.
 * 화면은 모두 `MainActivity` 안의 조각이고 읽는 화면만 따로 `epub.ui.ViewerMainActivity`(화면 캡처를 막는다).
 * 기기 모델 이름이 윌라 서버의 이북리더기 목록에 있으면 처음부터 E-ink 모드(같은 `MainActivity`, 읽고 있는 책 목록 한 화면)로 뜬다.
 * - 내서재 › 읽고 있는 책·검색 결과 칸: 제목 `text_view_title`·표지 `image_view_cover`·종류 `text_view_content_type`(`전자책`·`오디오북`·`웹소설`).
 *   칸을 누르면 책 상세가 뜬다([openOnViewer]). 전자책이 아닌 칸은 읽지 않는다([readCell]).
 * - E-ink 모드의 읽고 있는 책(`recycler_recent`, 칸 `constraint_layout_thumbnail_container`): 제목 `text_view_title`·진행률 `text_view_progress`(`6% · 26.12.05`)·표지 `image_view_cover`.
 *   누를 곳은 표지 `layout_contents_cover`·글자 `constraint_layout_info` 둘, 누르면 바로 읽는 화면. 받지 않은 책은 표지 위에 받기 단추 `layout_download_button`(그동안 표지를 자르지 않는다).
 *   편집(지우기) 중에는 칸마다 고르기 그림 `image_view_edit` 가 보인다([shelfEditing]).
 * - 책 상세(조각): 머리 `constraint_layout_content` 안에 제목 `text_view_title`·저자 `text_view_author`, 표지 `image_view_main_cover`·종류 `text_view_type`,
 *   읽기 단추 `constraint_layout_play`(`무료 바로보기`·`미리보기`·`이어보기 (0%)`, 글자가 늘 바뀌어 보지 않는다). [detail]
 * - 아래 막대(모든 탭·상세 위): 마지막으로 읽은 것의 제목 `mini_group_title`·장 `mini_subtitle`·진행률 `· 1%`(`text_total_percent`).
 *   전자책이면 `보기` 단추(`button_epub_open`)가 있고 막대 어디를 눌러도 그 책의 읽는 화면이 열린다([miniBook]). 오디오북이면 재생 단추라 책으로 보지 않는다.
 * - 읽는 화면: 메뉴(가운데를 누름)에 지금 장 이름 `text_view_list_title`(`판권 페이지`)·진행률 `text_view_current_percent`(`1%`)·쪽 `(1 / 81)`.
 *   PDF 는 같은 요소에 장 대신 책 제목이 오지만 EPUB 과 가를 수 없어 쓰지 않는다. 그래서 책은 누른 칸·상세·아래 막대로만 안다
 *   (그 밖에서 열리면 책 모름, [DetailReader] clickOnly).
 * 홈에서 책 바로 열기는 없다(앱을 연다. 앱의 아래 막대가 이어 읽기다).
 */
object Welaaa : ReaderApp(
    pkg = "kr.co.influential.youngkangapp", classPrefix = "kr.co.influential.youngkangapp.scene",
    shelves = setOf(MAIN),
    viewers = setOf("kr.co.influential.youngkangapp.scene.activity.epub.ui.ViewerMainActivity"),
    titles = listOf("text_view_title"), thumbs = listOf("image_view_cover"), coverOverlays = listOf("layout_download_button"), authors = emptyList(),
    progress = "text_view_progress", due = null,
    viewerProgress = listOf("text_view_current_percent"), openOnViewer = true,
    shelfEditing = "image_view_edit",
) {
    override fun newAdapter(): ReaderAdapter = WelaaaReader(this)

    /** 전자책이 아닌 칸(종류 글자가 [EBOOKS] 가 아닌 것: 오디오북·웹소설·클래스)은 책 칸이 아니다. 종류 글자가 없는 칸(E-ink 모드)은 모두 전자책 */
    override fun readCell(cell: AccessibilityNodeInfo): Cell? {
        val base = super.readCell(cell) ?: return null
        val type = textIn(cell, CONTENT_TYPE)
        return base.takeIf { type == null || type in EBOOKS }
    }

    /**
     * 책 상세의 읽기 단추는 칸이 아니다(누른 알림이 상세 뒤에 남은 검색 결과 칸으로 읽혔다, 2026-12-05 에뮬): 칸 아닌 누름이라 상세의 책을 기억한다([DetailReader]).
     * E-ink 모드 칸의 표지를 누르면 앱이 곧바로 작은 창을 띄워 누른 요소에서 칸을 찾지 못하고 알림에 글자도 없다(2026-12-05 에뮬):
     * 그러면 방금 읽어 둔 칸 [last] 가운데 누른 표지가 통째로 든 칸(오래됐을 수 있어 [Cell.stale])
     */
    override fun clickedCell(source: AccessibilityNodeInfo?, text: List<CharSequence>, windows: AppWindows, last: List<Cell>?): Cell? =
        if (source?.viewIdResourceName?.substringAfter(":id/") == PLAY) null
        else super.clickedCell(source, text, windows, last) ?: source?.let { coverCellAt(it.viewIdResourceName, it.bounds(), last) }

    /** 누른 요소 [id] 가 칸의 표지면 [last] 가운데 [at] 이 통째로 든 칸. 아니면 null */
    internal fun coverCellAt(id: String?, at: Rect, last: List<Cell>?): Cell? =
        if (id?.substringAfter(":id/") != CELL_COVER) null else last?.firstOrNull { it.cell.contains(at) }?.copy(stale = true)

    /** 누른 요소 [id](`패키지:id/` 를 뗀 것)가 아래 막대인가 */
    internal fun isMini(id: String?): Boolean = id?.substringAfter(":id/") in MINI_PARTS

    /** 아래 막대의 전자책(제목·진행률). `보기` 단추가 없으면(오디오북·비어 있음) null */
    fun miniBook(windows: AppWindows): Cell? {
        for (root in windows.all) {
            if (root.byId(pkg, MINI_OPEN).isEmpty()) continue
            val title = root.byId(pkg, MINI_TITLE).firstNotNullOfOrNull { it.text?.let(::plain)?.takeIf(String::isNotEmpty) } ?: continue
            val progress = root.byId(pkg, MINI_PERCENT).firstNotNullOfOrNull { it.text?.let(::percent)?.takeIf { p -> p >= 0 } } ?: -1
            return Cell(title, "", progress, -1, null, Rect())
        }
        return null
    }

    /**
     * 책 상세의 머리: `constraint_layout_content` 안에 제목·저자가 둘 다 있는 것, 표지는 `image_view_main_cover`.
     * 종류(`text_view_type`)가 `전자책`·`PDF` 가 아니면(오디오북·웹소설 상세) null.
     * 종류 딱지(`linear_layout_type`)가 표지 아래에 겹쳐 있어 표지는 딱지 위까지만 자른다
     */
    fun detail(root: AccessibilityNodeInfo): Cell? {
        var head: Cell? = null
        var thumb: Rect? = null
        var type: String? = null
        var badge: Rect? = null
        fun walk(n: AccessibilityNodeInfo, depth: Int) {
            when (n.viewIdResourceName?.substringAfter(":id/")) {
                HEAD -> if (head == null) head = headOf(n)
                COVER -> if (thumb == null) thumb = n.bounds()
                TYPE -> if (type == null) type = n.text?.let(::plain)
                BADGE -> if (badge == null) badge = n.bounds()
            }
            if (depth < DEEP_WALK_DEPTH) for (i in 0 until n.childCount) n.getChild(i)?.let { walk(it, depth + 1) }
        }
        walk(root, 0)
        if (type != null && type !in EBOOKS) return null
        val cover = thumb?.let { t -> badge?.takeIf { Rect.intersects(it, t) && it.top > t.top }?.let { Rect(t.left, t.top, t.right, it.top) } ?: t }
        return head?.copy(thumb = cover?.takeIf(::usableThumb))
    }

    private fun headOf(n: AccessibilityNodeInfo): Cell? {
        val title = textIn(n, "text_view_title") ?: return null
        val author = textIn(n, "text_view_author") ?: return null
        return Cell(title, author, -1, -1, null, n.bounds())
    }

    /** [n] 아래 이름이 [id] 인 첫 요소의 글자(이벤트로 받은 요소에서는 이름으로 찾기가 안 되어 직접 훑는다) */
    private fun textIn(n: AccessibilityNodeInfo, id: String): String? {
        val full = "$pkg:id/$id"
        fun walk(c: AccessibilityNodeInfo, depth: Int): String? {
            if (c.viewIdResourceName == full) c.text?.let(::plain)?.takeIf(String::isNotEmpty)?.let { return it }
            if (depth < WALK_DEPTH) for (i in 0 until c.childCount) c.getChild(i)?.let { walk(it, depth + 1) }?.let { return it }
            return null
        }
        return walk(n, 0)
    }

    /** 글로 읽는 것의 종류 글자: 칸은 PDF 책도 `전자책`, 상세의 종류 딱지는 EPUB `전자책`·PDF `PDF` */
    private val EBOOKS = setOf("전자책", "PDF")
    private const val CELL_COVER = "layout_contents_cover"
    private const val PLAY = "constraint_layout_play"
    private const val CONTENT_TYPE = "text_view_content_type"
    private const val HEAD = "constraint_layout_content"
    private const val COVER = "image_view_main_cover"
    private const val TYPE = "text_view_type"
    private const val BADGE = "linear_layout_type"
    private const val MINI_TITLE = "mini_group_title"
    private const val MINI_PERCENT = "text_total_percent"
    private const val MINI_OPEN = "button_epub_open"
    /** 아래 막대 묶음 */
    const val MINI_BAR = "constraint_layout_player"
    /** 아래 막대에서 누를 수 있는 것(막대 묶음·표지·`보기` 단추) */
    private val MINI_PARTS = setOf(MINI_BAR, "mini_group_image", MINI_OPEN)
}

/**
 * 윌라의 판단: 아래 막대를 눌러 연 읽는 화면은 막대의 전자책(상세 위에서 눌러도 상세보다 먼저), 상세에서 연 것은 그 상세의 책([DetailReader]),
 * 서재 칸(E-ink 모드는 바로 열린다)은 누른 칸. 셋 다 모른 채 서재에서 열리면 책 모름(읽는 화면에 제목이 없다).
 */
private class WelaaaReader(app: Welaaa) : DetailReader(app, clickOnly = true, app::detail) {
    /** 아래 막대를 눌렀을 때 그 전자책과 누른 때 */
    private var mini: Pair<Cell, Long>? = null

    /** 서재 화면에서 마지막으로 본 아래 막대의 전자책(막대가 오디오북이면 null)과 읽은 때 */
    private var lastMini: Cell? = null
    private var lastMiniRead = 0L

    /**
     * 아래 막대를 누르면 앱이 곧바로 작은 창을 띄워 누른 순간 막대를 못 읽기도 해서(두 번에 한 번꼴, 2026-12-05 에뮬) 서재 화면이 바뀔 때마다 1초 간격으로 막대를 읽어 둔다.
     * 막대가 없는 화면(다른 창만 보임)이면 앞서 읽은 것을 둔다
     */
    override fun onShelfLive(ctx: AppContext, force: Boolean) {
        super.onShelfLive(ctx, force)
        val now = ctx.now
        if (!force && now - lastMiniRead < THROTTLE_MS) return
        lastMiniRead = now
        val root = ctx.root ?: return
        if (root.byId(app.pkg, Welaaa.MINI_BAR).isNotEmpty()) lastMini = Welaaa.miniBook(AppWindows(root, listOf(root)))
    }

    /**
     * 서재 화면이 멈췄다: 바탕 흐름 뒤 아래 막대의 진행률(`· 8%`, 읽는 화면에서 나올 때 바뀐다)을 그 책에 적는다
     * (읽는 화면의 진행률은 메뉴를 띄워야 보인다). 같은 제목이라도 다른 앱에서 넣은 책은 건드리지 않는다
     */
    override fun onShelf(ctx: AppContext) {
        super.onShelf(ctx)
        val root = ctx.root ?: return
        val book = Welaaa.miniBook(AppWindows(root, listOf(root)))?.takeIf { it.progress >= 0 } ?: return
        val found = ctx.recorder.lookup.byTitle(book.title)?.takeIf { it.app?.substringBefore('/') == ctx.pkg } ?: return
        ctx.recorder.status(found.id, book.progress)
    }

    override fun onClick(ctx: AppContext, click: Click) {
        if (ctx.screen in app.shelves && Welaaa.isMini(click.source?.viewIdResourceName)) {
            val book = Welaaa.miniBook(ctx.windows()) ?: lastMini
            ctx.log(WatchLog.Kind.CLICK, book?.title.orEmpty())
            mini = book?.let { it to ctx.now }
            if (book != null) return
        }
        super.onClick(ctx, click)
    }

    override fun onEnterViewer(ctx: AppContext, from: String?, again: Boolean) {
        val book = mini?.takeIf { ctx.now - it.second < CLICK_OPEN_MS }?.first
        mini = null
        if (book == null) return super.onEnterViewer(ctx, from, again)
        // 막대가 상세 위에 겹쳐 있어도 막대의 책이다(앞서 누른 칸은 버린다)
        takeClicked(ctx)
        openCell(ctx, book)
    }

    override fun beforeOpened(ctx: AppContext) {
        super.beforeOpened(ctx)
        mini = null
    }
}

private const val MAIN = "kr.co.influential.youngkangapp.scene.activity.MainActivity"

package com.woody.pebbledesk.readers

import android.view.accessibility.AccessibilityNodeInfo

/**
 * 웹툰 앱의 판단(쓰는 앱: 네이버 웹툰·WEBTOON. 바꾸면 둘 다 시험한다): 작품 하나를 책 한 권으로 보고, 읽는 화면의 메뉴에는 화 이름뿐이라
 * 작품은 열기 전 화면으로만 안다. 작품 상세에서 열면 그 상세의 작품([DetailReader]), 최근 본 칸의 `이어보기` 는 누른 칸.
 * 둘 다 모른 채 서재 화면·앱 시작([doors])에서 열리면 책 모름(앞서 읽던 작품에 시간이 붙지 않게).
 * 다음 화(읽는 화면 → 읽는 화면)와 댓글·쿠키 화면 등에 갔다가 돌아온 것은 같은 작품.
 */
open class WebtoonReader private constructor(
    app: ReaderApp, private val pages: DetailPages, private val details: Set<String>, private val doors: Set<String>,
    private val button: String, private val page: String,
) : DetailReader(app, clickOnly = false, pages::of) {
    /** [details]: 작품 상세 화면들, [doors]: 링크·알림으로 읽는 화면을 바로 여는 화면들, [button]: 최근 본 칸의 이어보기 단추 이름,
     * [page]: 상세 화면 자체(위에 뜬 창이 아니다)에 늘 있는 요소 이름 */
    constructor(app: ReaderApp, detail: (AccessibilityNodeInfo) -> Cell?, details: Set<String>, doors: Set<String>, button: String, page: String) :
        this(app, DetailPages(detail), details, doors, button, page)

    /** 최근 본에 보이는 이어보기 단추의 요소 번호 → 그 칸 */
    private var buttons: Map<Long, Cell> = emptyMap()
    private var lastButtons = 0L

    private fun readButtons(ctx: AppContext) {
        lastButtons = ctx.now
        val root = ctx.root ?: return
        val shown = root.byId(ctx.pkg, button).ifEmpty { return }
        val cells = app.shelfCells(root)
        buttons = shown.mapNotNull { b ->
            val at = b.bounds()
            nodeKey(b)?.let { key -> cells.firstOrNull { it.cell.contains(at) }?.let { key to it.copy(stale = true) } }
        }.toMap()
    }

    /** 지금 상세는 아직 제목을 읽지 못한 것이다(앞서 본 상세의 작품으로 보지 않게) */
    private var unread = false

    /**
     * 읽던 작품의 상세는 머리가 잠깐 있다가 밀려 사라진다: 아직 모르는 창이면 바탕의 1초 간격을 기다리지 않고 내용이 바뀔 때마다 읽는다
     * (읽은 것은 [DetailPages] 가 기억해 바탕이 다음에 볼 때 그 작품이다)
     */
    private fun readPage(ctx: AppContext) {
        if (ctx.screen !in details) { unread = false; return }
        val root = ctx.root ?: return
        if (pages.of(root) != null) unread = false
        else if (root.byId(ctx.pkg, page).isNotEmpty()) unread = true
    }

    override fun onShelfLive(ctx: AppContext, force: Boolean) {
        readPage(ctx)
        super.onShelfLive(ctx, force)
        if (force || ctx.now - lastButtons >= THROTTLE_MS) readButtons(ctx)
    }

    override fun onShelf(ctx: AppContext) {
        super.onShelf(ctx)
        readButtons(ctx)
    }

    /** 이어보기는 누르자마자 읽는 화면이 떠 누른 요소를 얻지 못하거나, 얻어도 그 칸을 모른다(서재가 멈추기 전):
     * 그때는 알림에 남은 요소 번호로 찾는다. 누른 것이 다른 요소면 번호가 겹쳐도 찾지 않는다 */
    override fun onClick(ctx: AppContext, click: Click) {
        val before = clicked
        super.onClick(ctx, click)
        if (ctx.screen !in app.shelves || (clicked != null && clicked !== before)) return
        if (click.source != null && click.source.viewIdResourceName != "${ctx.pkg}:id/$button") return
        click.key?.let(buttons::get)?.let { clicked = it to ctx.now }
    }

    /** 이번 읽는 화면 진입에서 바탕 흐름이 상세·누른 칸의 책을 폈는가 */
    private var openedOnEnter = false
    /** 지금 들어오는 읽는 화면의 앞 화면([onEnterViewer] 동안만) */
    private var enteringFrom: String? = null

    override fun openCell(ctx: AppContext, cell: Cell, at: Long?) {
        openedOnEnter = true
        super.openCell(ctx, cell, at)
    }

    /** 상세 위에 안내 창(로그인·이용 등급)이 오래 떠 있다 열려도 그 작품. 제목을 못 읽은 다른 상세로 넘어왔으면 아니다 */
    override fun keepsHidden(ctx: AppContext, gone: Long): Boolean = !unread && (ctx.screen in details || enteringFrom in details)

    override fun onEnterViewer(ctx: AppContext, from: String?, again: Boolean) {
        openedOnEnter = false
        enteringFrom = from
        super.onEnterViewer(ctx, from, again)
        enteringFrom = null
        val fresh = from == null || from in app.shelves || from in doors
        if (!openedOnEnter && fresh) {
            ctx.unknownOpenAt = ctx.now
            ctx.unknown(ctx.now)
        }
    }
}

/**
 * 작품 상세를 창마다 기억한다: 아래로 밀면 제목이 든 머리가 요소에서 사라지고, 화를 읽고 돌아온 상세도 그대로 밀려 있어 제목을 다시 볼 수 없다.
 * 액티비티마다 창 번호가 달라 같은 창이면 같은 작품이다(관련 작품의 상세를 열었다 돌아와도 섞이지 않는다). 표지 자리는 머리가 보일 때만
 */
internal class DetailPages(private val detail: (AccessibilityNodeInfo) -> Cell?) {
    private val seen = LinkedHashMap<Int, Cell>()

    fun of(root: AccessibilityNodeInfo): Cell? {
        val window = root.windowId
        val now = detail(root)
        if (window < 0) return now
        if (now == null) return seen[window]
        seen.remove(window)
        seen[window] = now.copy(thumb = null)
        if (seen.size > MAX_PAGES) seen.remove(seen.keys.first())
        return now
    }

    private companion object {
        /** 기억하는 상세 수(겹쳐 연 상세) */
        const val MAX_PAGES = 20
    }
}

/** [last] 가운데 누른 요소 [source] 가 이름이 [button] 인 단추이고 그 자리가 통째로 든 칸(누르자마자 화면이 넘어가 창에서 다시 못 찾을 때). 아니면 null */
internal fun cellOfButton(source: AccessibilityNodeInfo?, button: String, last: List<Cell>?): Cell? {
    if (source?.viewIdResourceName?.substringAfter(":id/") != button) return null
    val at = source.bounds()
    return last?.firstOrNull { it.cell.contains(at) }?.copy(stale = true)
}

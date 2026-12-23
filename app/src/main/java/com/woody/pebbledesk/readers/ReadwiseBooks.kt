package com.woody.pebbledesk.readers

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Readwise Books(`com.bookwise`, 7.5.1. 글을 모아 읽는 Readwise Reader `com.readermobile` 와 다른 앱): React Native 앱이라 액티비티가 `MainActivity` 하나이고,
 * 요소 이름은 앞에 패키지가 없는 테스트 id 다(이름으로 찾기가 안 되어 직접 훑는다). 앱 글자는 영어뿐이다. (2026-12-23 에뮬레이터)
 * - 읽는 화면: 본문 묶음 [VIEWER] 가 있는 동안([showsViewer]). 서재·책 상세는 그 아래에 그대로 남아 있다. 위 막대(설명 [HEADER])에는 메뉴가 닫혀 있으면 책 제목이,
 *   메뉴를 띄우면(뒤로 단추 [BACK]) 장 제목이 보인다. 그래서 메뉴가 닫혀 있을 때만 제목으로 읽는다. 아래 [PROGRESS] 에 `3%`(메뉴를 띄우면 `3% of book`. 사용자가
 *   남은 시간·숨김으로 바꿀 수 있다). `Return to 3%` 단추는 진행률이 아니다.
 * - 책 칸(Home·Library·선반·검색): 설명이 책 제목인 단추 안에 표지 그림과, 있으면 표지 위 딱지(`3%`, 아직 안 읽은 책은 비스듬한 `NEW` 리본).
 * - 책 상세(칸을 누르면 뜨는 창): 표지 단추의 설명이 `Read <제목>`, 그 아래 제목·저자. Home 의 읽기 기록 카드: 딱지 없는 표지 단추 옆에 제목·저자.
 * 칸을 누르면 책 상세가 뜨거나 바로 읽는 화면이 열리고, 아래 막대 가운데 표지는 마지막 책을 제목 없이 연다. 읽는 화면에 늘 제목이 있어 누른 칸은 쓰지 않는다([ReadwiseBooksReader]).
 */
object ReadwiseBooks : ReaderApp(
    pkg = "com.bookwise", classPrefix = "com.bookwise",
    shelves = setOf(MAIN),
    viewers = setOf("$MAIN#$VIEWER"),
    titles = emptyList(), thumbs = emptyList(), authors = emptyList(), progress = null, due = null,
    viewerProgress = emptyList(), viewerHolder = VIEWER,
) {
    override fun newAdapter(): ReaderAdapter = ReadwiseBooksReader()

    override val tellsTitle get() = true

    /** 창이 아래에서 밀려 올라오고 서재가 옆으로 넘어간다: 찍은 뒤에도 같은 자리에 있는 표지만 자른다 */
    override val recheckCovers get() = true

    override fun showsViewer(root: AccessibilityNodeInfo): Boolean = find(root) { it.viewIdResourceName == VIEWER } != null

    /** 누른 칸으로는 책을 정하지 않는다(상세만 보고 닫은 뒤 아래 막대로 다른 책을 열 수 있다. 읽는 화면의 제목으로 안다) */
    override fun clickedCell(source: AccessibilityNodeInfo?, text: List<CharSequence>, windows: AppWindows, last: List<Cell>?): Cell? = null

    /** 읽는 화면: 메뉴가 닫혀 있으면 위 막대의 책 제목(저자는 그 아래 남아 있는 책 상세·카드에 있으면), 아래의 진행률 */
    override fun readViewer(windows: AppWindows): ViewerInfo {
        val root = windows.all.firstOrNull(::showsViewer) ?: return ViewerInfo(null, "", -1)
        val title = find(root) { it.contentDescription?.toString() == HEADER }
            ?.takeIf { bar -> find(bar) { it.viewIdResourceName == BACK } == null }
            ?.let(::firstLabel)
        val progress = find(root) { it.viewIdResourceName == PROGRESS }?.let(::firstLabel)?.let(::percent) ?: -1
        val author = title?.let { t -> books(root, covered = true).firstOrNull { it.title == t && it.author.isNotEmpty() }?.author }
        return ViewerInfo(title, author.orEmpty(), progress)
    }

    /** 보이는 책 칸·책 상세·읽기 기록 카드. 같은 책이 여럿이면 하나로: 표지는 딱지 없는 것, 그다음 있는 것 */
    override fun shelfCells(root: AccessibilityNodeInfo): List<Cell> =
        books(root, covered = false).groupBy { it.title }.values.map { same ->
            val best = same.firstOrNull { it.thumb != null && it.progress < 0 } ?: same.firstOrNull { it.thumb != null } ?: same.first()
            best.copy(
                author = same.firstOrNull { it.author.isNotEmpty() }?.author.orEmpty(),
                progress = same.maxOf { it.progress },
            )
        }

    /**
     * 화면의 책들(그리는 차례로). 화면을 다 덮는 창(책 상세·안내 창)은 뒤에 그려지고 아래 화면이 요소로 그대로 남으므로, 그런 창을 만나면 앞서 본 것을 버린다
     * ([covered] 면 버리지 않는다: 읽는 화면 아래의 책 상세에서 저자를 찾을 때)
     */
    private fun books(root: AccessibilityNodeInfo, covered: Boolean): List<Cell> {
        val screen = root.bounds()
        val found = ArrayList<Cell>()
        // 아래 막대의 위 끝(가운데 표지가 막대 위로 조금 솟는다). 그 밑에 깔린 표지는 자르지 않는다
        var tray = screen.bottom
        // 바로 앞의 책 단추(설명·칸)와 그 뒤의 글자들: 책 상세·카드의 제목·저자를 맞춘다
        var button: Pair<String, Cell>? = null
        val after = ArrayList<AccessibilityNodeInfo>()
        fun endButton() {
            button?.let { (desc, cell) -> found += named(desc, cell, after) }
            button = null
            after.clear()
        }
        fun walk(n: AccessibilityNodeInfo, depth: Int) {
            if (!n.isVisibleToUser || n.viewIdResourceName == VIEWER) return
            if (n.isClickable) {
                endButton()
                val r = n.bounds()
                if (!covered && depth > 0 && r.width() >= screen.width() && r.height() >= screen.height() * COVERS_PCT / 100) {
                    found.clear()
                    tray = screen.bottom
                }
                if (n.viewIdResourceName?.startsWith(TRAY) == true) tray = minOf(tray, r.top - r.height() / 2)
                bookButton(n, screen)?.let { button = it; return }
            } else if (button != null && n.label() != null) after += n
            if (depth < DEEP_WALK_DEPTH) for (k in n.kids()) walk(k, depth + 1)
        }
        walk(root, 0)
        endButton()
        return found.map { c -> if (c.thumb != null && c.thumb.bottom > tray) c.copy(thumb = null) else c }
    }

    /**
     * 표지 단추 뒤의 글자로: 설명이 `Read <제목>` 이고 다음 글자가 그 제목이면 책 상세, 설명과 다음 글자가 같으면 읽기 기록 카드(그다음 글자가 저자).
     * 아니면 서재 칸(설명이 제목)
     */
    private fun named(desc: String, cell: Cell, after: List<AccessibilityNodeInfo>): Cell {
        val title = after.firstOrNull()?.label()?.takeIf { it == desc || desc.endsWith(" $it") } ?: return cell
        val under = after[0].bounds()
        val author = after.getOrNull(1)?.takeIf { it.bounds().let { r -> r.top >= under.centerY() && r.top - under.bottom < under.height() } }?.label()
        return cell.copy(title = title, author = author.orEmpty())
    }

    /**
     * 표지 단추 [n] 이면 설명과 칸: 설명이 있고 안에 세로로 긴 그림이 있으며, 글자는 딱지(`3%`·`NEW`)뿐이다. `NEW` 리본은 표지를 크게 가려 표지 자리를 두지 않는다
     * (표지는 한 번 붙으면 다시 찍지 않는다. 책을 펴고 나면 작은 `3%` 딱지로 바뀐다). 옆이 화면 밖으로 잘린 표지도 두지 않는다
     */
    private fun bookButton(n: AccessibilityNodeInfo, screen: Rect): Pair<String, Cell>? {
        val desc = n.contentDescription?.let(::plain)?.ifEmpty { null } ?: return null
        var image: Rect? = null
        val badges = ArrayList<String>()
        fun walk(c: AccessibilityNodeInfo, depth: Int) {
            if (image == null && c.className?.endsWith("ImageView") == true) image = c.bounds()
            c.label()?.let { badges += it }
            if (depth < WALK_DEPTH) for (k in c.kids()) walk(k, depth + 1)
        }
        walk(n, 0)
        val cover = image?.takeIf(::usableThumb) ?: return null
        if (desc == TRAY_BOOK || badges.any { it != NEW && !PERCENT_ONLY.matches(it) }) return null
        val whole = cover.left > screen.left && cover.right < screen.right && cover.height() <= cover.width() * MAX_COVER_RATIO
        val progress = badges.firstNotNullOfOrNull { percent(it).takeIf { p -> p >= 0 } } ?: -1
        return desc to Cell(desc, "", progress, -1, cover.takeIf { whole && NEW !in badges }, n.bounds())
    }

    /** 보이는 요소 가운데 [match] 인 첫 요소(본문 묶음 안은 보지 않는다) */
    private fun find(root: AccessibilityNodeInfo, match: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        fun walk(n: AccessibilityNodeInfo, depth: Int): AccessibilityNodeInfo? {
            if (!n.isVisibleToUser) return null
            if (match(n)) return n
            if (n.viewIdResourceName == VIEWER || depth >= DEEP_WALK_DEPTH) return null
            return n.kids().firstNotNullOfOrNull { walk(it, depth + 1) }
        }
        return walk(root, 0)
    }

    private fun firstLabel(bar: AccessibilityNodeInfo): String? = find(bar) { it.label() != null }?.label()

    private fun AccessibilityNodeInfo.kids(): Sequence<AccessibilityNodeInfo> = (0 until childCount).asSequence().mapNotNull { getChild(it) }
    private fun AccessibilityNodeInfo.label(): String? =
        text?.takeIf { className?.endsWith("TextView") == true }?.let(::plain)?.ifEmpty { null }
}

/**
 * Readwise Books 의 판단: 읽는 화면이 열리면 바로 그 위 막대의 제목으로 책을 편 것으로 적는다(바탕은 멈춘 뒤에 읽는다). 제목이 아직 없으면(불러오는 중·메뉴가 떠 있음)
 * 서재에서 온 것은 책 모름으로 두고, 바탕([onViewer])이 제목을 읽으면 연 때부터 그 책으로 바꾼다.
 */
class ReadwiseBooksReader : ScreenReader(ReadwiseBooks) {
    override fun onEnterViewer(ctx: AppContext, from: String?, again: Boolean) {
        val shown = app.readViewer(ctx.windows())
        if (shown.title != null) {
            // 막 열렸을 때의 진행률은 아직 자리를 찾기 전일 수 있어 멈춘 뒤에 적는다
            recordShown(ctx, ViewerInfo(shown.title, shown.author, -1), force = !again)
        } else if (!again && from in app.shelves && ctx.unknownOpenAt == null) {
            // 서재에서 무엇인가를 눌러 들어왔으면 바탕 흐름이 이미 책 모름으로 적었다
            ctx.unknownOpenAt = ctx.now
            ctx.unknown(ctx.now)
        }
    }
}

private const val MAIN = "com.bookwise.MainActivity"
/** 읽는 화면의 본문 묶음 */
private const val VIEWER = "webviewContainer"
/** 읽는 화면 위 막대의 설명(메뉴가 떠 있어도 같다) */
private const val HEADER = "Expand menu"
/** 메뉴를 띄웠을 때만 있는 뒤로 단추 */
private const val BACK = "backButton"
private const val PROGRESS = "reading-progress-view"
/** 아래 막대의 탭들(`bottom-tray-Home` 등)과 가운데 표지(마지막 책) */
private const val TRAY = "bottom-tray-"
private const val TRAY_BOOK = "Continue reading current book"
private const val NEW = "NEW"
private val PERCENT_ONLY = Regex("""\d+\s*%""")
/** 화면 높이의 이만큼(%)을 덮는 누를 수 있는 묶음은 아래를 덮는 창 */
private const val COVERS_PCT = 90
/** 세로 ÷ 가로가 이보다 크면 옆이 잘린 표지 */
private const val MAX_COVER_RATIO = 1.9f

package com.woody.pebbledesk.readers

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import com.woody.pebbledesk.BookRecorder
import com.woody.pebbledesk.OpenSteps
import com.woody.pebbledesk.Seen
import com.woody.pebbledesk.ShelfBook
import com.woody.pebbledesk.Target
import com.woody.pebbledesk.WatchLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Readwise Books 화면 읽기와 읽는 화면이 열릴 때의 판단(자리·글자는 7.5.1 화면, 2026-12-23 에뮬레이터) */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReadwiseBooksTest {
    private val main = "com.bookwise.MainActivity"
    private val viewer = "$main#webviewContainer"

    private fun node(cls: String, r: Rect, text: String? = null, desc: String? = null, click: Boolean = false, id: String? = null, vararg kids: AccessibilityNodeInfo) =
        AccessibilityNodeInfo.obtain().apply {
            className = cls
            setBoundsInScreen(r)
            text?.let { this.text = it }
            desc?.let { contentDescription = it }
            id?.let { viewIdResourceName = it }
            isClickable = click
            isVisibleToUser = true
            kids.forEach { shadowOf(this).addChild(it) }
        }
    private val full = Rect(0, 0, 1072, 1456)
    private fun group(vararg kids: AccessibilityNodeInfo, r: Rect = full, desc: String? = null, click: Boolean = false, id: String? = null) =
        node("android.view.ViewGroup", r, null, desc, click, id, *kids)
    private fun text(l: Int, t: Int, r: Int, b: Int, s: String) = node("android.widget.TextView", Rect(l, t, r, b), s)

    private fun cover(desc: String, r: Rect, badge: String? = null) = node("android.widget.Button", Rect(r.left, r.top - 19, r.right, r.bottom + 30), null, desc, true, null,
        group(node("android.widget.ImageView", r), *listOfNotNull(badge?.let { text(r.right - 47, r.top + 13, r.right - 24, r.top + 33, it) }).toTypedArray(), r = r))

    private fun tray() = group(
        node("android.widget.Button", Rect(82, 1353, 264, 1451), null, "Home", true, "bottom-tray-Home", text(146, 1413, 198, 1436, "Home")),
        node("android.widget.Button", Rect(445, 1349, 627, 1428), null, "Continue reading current book", true, null, node("android.widget.ImageView", Rect(486, 1307, 585, 1456))),
    )
    private val gardenAt = Rect(30, 788, 225, 1080)
    private val harborAt = Rect(247, 788, 441, 1080)
    private fun library() = group(
        node("android.widget.Button", Rect(30, 694, 405, 739), null, "Currently Reading shelf", true, null, text(82, 695, 348, 737, "Currently Reading")),
        cover("Winter Garden: A Test Story", gardenAt, "NEW"), cover("Harbor Lantern Test", harborAt, "3%"),
        node("android.widget.Button", Rect(30, 1144, 263, 1189), null, "Finished shelf", true, null, text(82, 1145, 205, 1187, "Finished")),
        tray(), id = "library-container")

    private val detailAt = Rect(425, 244, 649, 582)
    private fun detail(title: String = "Harbor Lantern Test", author: String = "Mina Example", badge: String = "3%") = group(
        text(469, 214, 586, 240, "Tap to read"), cover("Read $title", detailAt, badge),
        text(364, 612, 708, 659, title), text(364, 666, 708, 704, author),
        node("android.widget.Button", Rect(32, 746, 527, 806), null, "Currently Reading", true, null, text(169, 760, 392, 793, "Currently Reading")),
        text(335, 848, 737, 882, "Uploaded on December 23rd, 2026"), click = true)

    private fun reader(title: String, percent: String = "66%", menu: Boolean = false) = group(
        group(node("android.webkit.WebView", full, null, null, true, null, text(71, 391, 999, 459, "Part 1")), id = "webviewContainer"),
        if (menu) group(group(r = Rect(29, 30, 89, 90), desc = "Back", click = true, id = "backButton"), text(280, 44, 794, 77, title), r = Rect(23, 30, 1050, 90), desc = "Expand menu")
        else group(text(280, 44, 794, 77, title), r = Rect(23, 30, 1050, 90), desc = "Expand menu", click = true),
        group(text(425, 1242, 625, 1284, "Return to 3%"), r = Rect(366, 1224, 706, 1302), desc = "Return to 3%", click = true, id = "ReturnToReadingButton"),
        group(text(510, 1368, 562, 1401, percent), r = Rect(283, 1360, 789, 1408), desc = "Reading progress", click = true, id = "reading-progress-view"))

    private fun windows(root: AccessibilityNodeInfo) = AppWindows(root, listOf(root))

    @Test fun `서재 칸은 설명이 제목이고 NEW 리본이 덮은 표지는 자르지 않는다`() {
        val cells = ReadwiseBooks.shelfCells(library())
        assertEquals(listOf("Winter Garden: A Test Story", "Harbor Lantern Test"), cells.map { it.title })
        assertEquals(listOf(null, harborAt), cells.map { it.thumb })
        assertEquals(listOf(-1, 3), cells.map { it.progress })
    }

    @Test fun `책 상세가 덮으면 아래 서재 칸은 읽지 않는다`() {
        val c = ReadwiseBooks.shelfCells(group(library(), detail())).single()
        assertEquals("Harbor Lantern Test", c.title)
        assertEquals("Mina Example", c.author)
        assertEquals(detailAt, c.thumb)
        assertEquals(3, c.progress)
    }

    @Test fun `다른 창이 화면을 덮어도 아래 칸을 읽지 않는다`() {
        assertTrue(ReadwiseBooks.shelfCells(group(library(), group(text(260, 574, 812, 627, "Filters"), click = true))).isEmpty())
    }

    @Test fun `Home 의 읽기 기록 카드는 딱지 없는 표지와 저자를 준다`() {
        val card = Rect(64, 987, 199, 1190)
        val home = group(
            node("android.widget.Button", Rect(30, 142, 225, 389), null, "Try a free sample", true, null, node("android.widget.ImageView", Rect(30, 142, 225, 389)), text(52, 299, 210, 367, "Try a free sample")),
            cover("Harbor Lantern Test", Rect(247, 492, 442, 784), "3%"),
            group(cover("Harbor Lantern Test", card), text(214, 987, 1010, 1028, "Harbor Lantern Test"), text(214, 1031, 1010, 1062, "Mina Example"), text(244, 1091, 291, 1122, "300"),
                r = Rect(0, 825, 1072, 1358), click = true),
            tray())
        val c = ReadwiseBooks.shelfCells(home).single()
        assertEquals(card, c.thumb)
        assertEquals("Mina Example", c.author)
        assertEquals(3, c.progress)
    }

    @Test fun `아래 막대에 깔리거나 옆이 잘린 표지는 자르지 않는다`() {
        val cells = ReadwiseBooks.shelfCells(group(cover("A", Rect(30, 1100, 225, 1392)), cover("B", Rect(900, 492, 1072, 784)), tray()))
        assertEquals(listOf("A", "B"), cells.map { it.title })
        assertEquals(listOf(null, null), cells.map { it.thumb })
    }

    @Test fun `읽는 화면은 메뉴가 닫혀 있을 때만 책 제목이고 돌아가기 단추의 숫자는 진행률이 아니다`() {
        val closed = ReadwiseBooks.readViewer(windows(group(library(), detail(), reader("Harbor Lantern Test"))))
        assertEquals("Harbor Lantern Test", closed.title)
        assertEquals("Mina Example", closed.author)
        assertEquals(66, closed.progress)
        val menu = ReadwiseBooks.readViewer(windows(group(library(), reader("Part 9", "66% of book", menu = true))))
        assertNull(menu.title)
        assertEquals(66, menu.progress)
        assertEquals(-1, ReadwiseBooks.readViewer(windows(group(library(), reader("Harbor Lantern Test", "44 mins")))).progress)
    }

    @Test fun `읽는 화면은 본문 묶음으로 가린다`() {
        assertTrue(ReadwiseBooks.showsViewer(group(library(), reader("Harbor Lantern Test"))))
        assertFalse(ReadwiseBooks.showsViewer(group(library(), detail())))
    }

    private inner class Ctx : AppContext {
        /** 편 책 `제목/저자@때`(책 모름은 `?`) */
        val lines = mutableListOf<String>()
        var opened: String? = null
        var t = 1_000L
        var rootNow: AccessibilityNodeInfo? = null
        override val context: Context = RuntimeEnvironment.getApplication()
        override val app: ReaderApp get() = ReadwiseBooks
        override val recorder: BookRecorder = object : FakeRecorder(pendingTitles = true, covers = true, openedTitle = { opened }) {
            override fun status(bookId: String, progress: Int, due: Long, author: String, chapter: String) { lines += "$bookId $progress%" }
        }
        override fun opened(seen: Seen, at: Long?, target: Target, coverKey: String?, steps: OpenSteps?): ShelfBook {
            lines += "${seen.title}/${seen.author}@${at ?: t}"
            unknownOpenAt = null
            opened = seen.title
            return ShelfBook("id-${seen.title}", seen.title, "", null, 0)
        }
        override fun unknown(at: Long) { lines += "?"; opened = null }
        override var unknownOpenAt: Long? = null
        override val now: Long get() = t
        override var screen: String? = main
        override var viewerOpenedAt: Long? = null
        override var lastTransition: Long = 0
        override val lastOpenedAt: Long? = null
        override val root: AccessibilityNodeInfo? get() = rootNow
        override fun windows() = AppWindows(rootNow, listOfNotNull(rootNow))
        override val prefs: SharedPreferences get() = context.getSharedPreferences("readwise_test", Context.MODE_PRIVATE)
        override fun log(kind: WatchLog.Kind, arg: String, detail: String) {}
        override fun noWindow() {}
        override val canShoot = false
        override fun capture(spots: List<CoverSpot>, retry: Boolean) {}
        override fun viewerAgain(ms: Long) {}
        override fun viewerRetry() = false
        override fun <T> inBackground(work: () -> T, done: (Result<T>) -> Unit) = done(runCatching(work))
    }

    private fun enter(ctx: Ctx, a: ReaderAdapter, root: AccessibilityNodeInfo, again: Boolean = false) {
        ctx.rootNow = root
        assertEquals(viewer, a.screenName(ctx, main))
        ctx.screen = viewer
        a.onScreen(ctx, viewer, main, again, byWindow = false)
    }

    @Test fun `읽는 화면이 열리면 그 제목의 책을 바로 편 것으로 적고 진행률은 멈춘 뒤에 적는다`() {
        val ctx = Ctx()
        val a = ReadwiseBooks.newAdapter()
        enter(ctx, a, group(library(), detail(), reader("Harbor Lantern Test", "0%")))
        ctx.rootNow = group(library(), detail(), reader("Harbor Lantern Test", "3%"))
        a.onViewer(ctx)
        assertEquals(listOf("Harbor Lantern Test/Mina Example@1000", "id-Harbor Lantern Test 3%"), ctx.lines)
    }

    @Test fun `제목이 늦게 보이면 책 모름이었다가 연 때부터 그 책이다`() {
        val ctx = Ctx().apply { opened = "앞서 읽던 책" }
        val a = ReadwiseBooks.newAdapter()
        enter(ctx, a, group(library(), group(id = "webviewContainer")))
        ctx.t = 9_000
        ctx.rootNow = group(library(), reader("Harbor Lantern Test"))
        a.onViewer(ctx)
        assertEquals(listOf("?", "Harbor Lantern Test/@1000"), ctx.lines)
    }

    @Test fun `메뉴를 띄워 장 제목이 보여도 다른 책으로 적지 않는다`() {
        val ctx = Ctx()
        val a = ReadwiseBooks.newAdapter()
        enter(ctx, a, group(library(), reader("Harbor Lantern Test")))
        ctx.rootNow = group(library(), reader("Part 9", "66% of book", menu = true))
        a.onViewer(ctx)
        enter(ctx, a, ctx.rootNow!!, again = true)
        assertEquals(listOf("Harbor Lantern Test/@1000", "id-Harbor Lantern Test 66%"), ctx.lines)
    }
}

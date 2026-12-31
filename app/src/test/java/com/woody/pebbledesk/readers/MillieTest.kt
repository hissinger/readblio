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
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * 밀리 e-ink([Millie]). 읽는 화면 아래 줄의 진행률과, 책장의 시리즈 칸(여러 권을 묶은 칸, 칸 제목은 시리즈 이름): 누르면 권 목록 `BookShelfSeriesActivity` 가 뜨고,
 * 거기서 누른 권이 편 책이다. 권 목록이 서재가 아니면 누른 권을 놓쳐 시리즈 이름으로 책이 들어갔다(2026-12-03 페블, `죽은 남편이 돌아왔다 2`).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [Yes24ViewerTest.Nodes::class])
class MillieTest {
    private val pkg = Millie.pkg
    private val detail = "kr.co.millie.eink.bookshelf.BookShelfDetailActivity"
    private val series = "kr.co.millie.eink.bookshelf.BookShelfSeriesActivity"
    private val viewer = "kr.co.millie.eink.epub.EPubViewActivity"

    private fun node(cls: String, r: Rect, id: String? = null, text: String? = null, vararg kids: AccessibilityNodeInfo) =
        AccessibilityNodeInfo.obtain().apply {
            className = cls
            setBoundsInScreen(r)
            id?.let { viewIdResourceName = "$pkg:id/$it" }
            text?.let { this.text = it }
            isVisibleToUser = true
            kids.forEach { shadowOf(this).addChild(it) }
        }

    /** 창 [window] 의 요소로 굳힌다(아래 요소까지) */
    private fun seal(n: AccessibilityNodeInfo, window: Int = 1): AccessibilityNodeInfo {
        for (i in 0 until n.childCount) seal(n.getChild(i), window)
        AccessibilityNodeInfo::class.java.getDeclaredField("mWindowId").apply { isAccessible = true }.setInt(n, window)
        AccessibilityNodeInfo::class.java.getMethod("setSealed", Boolean::class.javaPrimitiveType).invoke(n, true)
        return n
    }

    /** 서재 칸(`view_bookshelf_cell`): 표지·제목 */
    private fun cell(title: String) = node("android.widget.FrameLayout", Rect(0, 300, 300, 800), null, null,
        node("android.widget.ImageView", Rect(0, 300, 300, 700), "iv_thumbnail"),
        node("android.widget.TextView", Rect(0, 710, 300, 760), "tv_book_title", title),
    ).apply { isClickable = true }

    /** 서재 창: 격자 `bookshelf_list` 안의 칸 하나 */
    private fun shelfWindow(c: AccessibilityNodeInfo) = seal(node("android.widget.FrameLayout", Rect(0, 0, 1072, 1456), null, null,
        node("android.widget.GridView", Rect(0, 200, 1072, 1300), "bookshelf_list", null, c)))

    /** 가짜 앱 문맥: 편 책은 [opened] 에 적는다 */
    private inner class Ctx(var t: Long = 1_000_000L) : AppContext {
        val opened = mutableListOf<String>()
        var windowsNow = AppWindows(null, emptyList())
        override val context: Context = RuntimeEnvironment.getApplication()
        override val app: ReaderApp = Millie
        override val recorder: BookRecorder = FakeRecorder()
        var adapter: ReaderAdapter? = null
        override fun opened(seen: Seen, at: Long?, target: Target, coverKey: String?, steps: OpenSteps?): ShelfBook {
            adapter?.beforeOpened(this)
            opened += seen.title
            return ShelfBook("id-${seen.title}", seen.title, "", null, 0)
        }
        override fun unknown(at: Long) {}
        override var unknownOpenAt: Long? = null
        override val now: Long get() = t
        override var screen: String? = detail
        override var viewerOpenedAt: Long? = null
        override val lastTransition: Long = 0
        override val lastOpenedAt: Long? = null
        override val root: AccessibilityNodeInfo? get() = windowsNow.active
        override fun windows() = windowsNow
        override val prefs: SharedPreferences get() = context.getSharedPreferences("millie_test", Context.MODE_PRIVATE)
        override fun log(kind: WatchLog.Kind, arg: String, detail: String) {}
        override fun noWindow() {}
        override val canShoot = false
        override fun capture(spots: List<CoverSpot>, retry: Boolean) {}
        override fun viewerAgain(ms: Long) {}
        override fun viewerRetry() = false
        override fun <T> inBackground(work: () -> T, done: (Result<T>) -> Unit) = done(runCatching(work))
    }

    private fun show(ctx: Ctx, a: ReaderAdapter, cls: String, from: String?, window: AccessibilityNodeInfo) {
        ctx.windowsNow = AppWindows(window, listOf(window))
        ctx.screen = cls
        if (cls == viewer) ctx.viewerOpenedAt = ctx.t
        a.onScreen(ctx, cls, from, again = false, byWindow = true)
    }

    @Test fun `시리즈 칸을 누른 뒤 권 목록에서 누른 권이 편 책이다`() {
        val seriesCell = cell("죽은 남편이 돌아왔다")
        val volume = cell("죽은 남편이 돌아왔다 2")
        val ctx = Ctx()
        val a = Millie.newAdapter().also { ctx.adapter = it }
        show(ctx, a, detail, null, shelfWindow(seriesCell))
        a.onClick(ctx, Click(seriesCell.getChild(0), emptyList()))
        ctx.t += 1_000
        show(ctx, a, series, detail, shelfWindow(volume))
        ctx.t += 2_000
        a.onClick(ctx, Click(volume.getChild(0), emptyList()))
        ctx.t += 1_000
        show(ctx, a, viewer, series, seal(node("android.widget.FrameLayout", Rect(0, 0, 1072, 1456)), 2))
        assertEquals(listOf("죽은 남편이 돌아왔다 2"), ctx.opened)
    }

    /** 읽는 화면의 아래 줄(왼쪽·오른쪽)에서 읽은 진행률 */
    private fun progress(left: String?, right: String?, loading: Boolean = false): Int {
        val kids = listOfNotNull(
            node("android.widget.TextView", Rect(20, 1400, 500, 1440), "tv_viewer_add_on_left", left),
            node("android.widget.TextView", Rect(520, 1400, 1050, 1440), "tv_viewer_add_on_right", right),
            if (loading) node("android.widget.TextView", Rect(300, 700, 800, 760), "epub_loading_message", "도서를 불러오고 있습니다.") else null,
        )
        val w = seal(node("android.widget.FrameLayout", Rect(0, 0, 1072, 1456), null, null, *kids.toTypedArray()), 2)
        return Millie.readViewer(AppWindows(w, listOf(w))).progress
    }

    @Test fun `진행률은 오른쪽, 없으면 왼쪽에서 읽는다`() {
        assertEquals(54, progress("1장", "54%"))
        assertEquals(54, progress("54%", null))
        assertEquals(54, progress("54%", "1장"))
        assertEquals(25, progress("85 / 340", null))
        assertEquals(0, progress("0%", null))
    }

    @Test fun `왼쪽의 장 제목과 불러오는 동안의 0% 는 진행률이 아니다`() {
        assertEquals(-1, progress("상위 1%의 비밀", null))
        assertEquals(-1, progress("상위 1%의 비밀", "0%", loading = true))
        assertEquals(-1, progress("0%", null, loading = true))
        assertEquals(-1, progress("12", null))
    }
}

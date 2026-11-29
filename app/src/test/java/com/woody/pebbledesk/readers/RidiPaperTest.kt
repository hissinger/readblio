package com.woody.pebbledesk.readers

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.RealObject
import org.robolectric.shadows.ShadowAccessibilityNodeInfo

/**
 * RIDIPAPER 4 앱(RP400_1.0.9). 자리는 갤럭시 A23(1080×2408) 화면 덤프 그대로(2026-11-29):
 * 내 서재 격자 칸 `cover_frame` (30,368)-(297,758)(제목 없음), 아래 최근 본 작품 줄 `recent_book_bar` (0,2000)-(1080,2273).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [RidiPaperTest.Nodes::class])
class RidiPaperTest {
    /** Robolectric 에는 요소 이름으로 찾기가 없어 안드로이드처럼 나무를 훑어 찾는다 */
    @Implements(AccessibilityNodeInfo::class)
    class Nodes : ShadowAccessibilityNodeInfo() {
        @RealObject lateinit var node: AccessibilityNodeInfo
        @Implementation
        protected fun findAccessibilityNodeInfosByViewId(id: String): List<AccessibilityNodeInfo> = ArrayList<AccessibilityNodeInfo>().apply {
            fun walk(n: AccessibilityNodeInfo) {
                if (n.viewIdResourceName == id) add(n)
                for (i in 0 until n.childCount) n.getChild(i)?.let(::walk)
            }
            walk(node)
        }
    }

    private val pkg = RidiPaper.pkg

    private fun node(cls: String, l: Int, t: Int, r: Int, b: Int, id: String? = null, text: String? = null, vararg kids: AccessibilityNodeInfo) =
        AccessibilityNodeInfo.obtain().apply {
            className = cls
            setBoundsInScreen(Rect(l, t, r, b))
            id?.let { viewIdResourceName = "$pkg:id/$it" }
            text?.let { this.text = it }
            isVisibleToUser = true
            kids.forEach { shadowOf(this).addChild(it) }
        }

    private fun seal(n: AccessibilityNodeInfo): AccessibilityNodeInfo {
        for (i in 0 until n.childCount) seal(n.getChild(i))
        AccessibilityNodeInfo::class.java.getMethod("setSealed", Boolean::class.javaPrimitiveType).invoke(n, true)
        return n
    }

    /** 내 서재: 기본 책장 머리(`title`)·격자 칸 하나·최근 본 작품 줄 */
    private fun myLibrary(recent: String?) = seal(node("android.widget.FrameLayout", 0, 66, 1080, 2273, "library_fragment_container", null,
        node("android.widget.TextView", 0, 184, 390, 319, "title", "기본 책장 1"),
        node("android.widget.GridView", 0, 319, 1080, 2000, "grid_view", null,
            node("android.view.ViewGroup", 30, 368, 297, 758, "cover_frame", null, node("android.view.View", 30, 384, 283, 758, "cover"),
                node("android.widget.ImageView", 30, 384, 283, 758, "cover_border")),
            node("android.widget.TextView", 30, 765, 75, 811, "reading_progress_text", "1%")),
        node("android.widget.RelativeLayout", 0, 2000, 1080, 2273, "recent_book_bar", null,
            *(if (recent == null) arrayOf(node("android.widget.TextView", 172, 2000, 908, 2196, "recent_book_bar_empty", "최근 본 작품이 없습니다."))
            else arrayOf(
                node("android.view.ViewGroup", 313, 2018, 447, 2195, "cover_container", null,
                    node("android.view.View", 313, 2018, 447, 2195, "recent_book_cover")),
                node("android.widget.TextView", 498, 2026, 649, 2072, null, "최근 본 작품"),
                node("android.widget.TextView", 498, 2087, 644, 2140, "recent_book_title", recent),
                node("android.widget.TextView", 720, 2102, 757, 2140, "recent_book_progress_text", "1%"),
                node("android.widget.ImageView", 782, 2045, 894, 2157, "open_recent_book_button"),
            )),
        ),
    ))

    @Test fun `서재 칸은 최근 본 작품 줄 하나`() {
        val c = RidiPaper.shelfCells(myLibrary("유시민의 항소이유서")).single()
        assertEquals("유시민의 항소이유서", c.title)
        assertEquals(1, c.progress)
        assertEquals(Rect(313, 2018, 447, 2195), c.thumb)
        assertEquals(Rect(0, 2000, 1080, 2273), c.cell)
    }

    @Test fun `최근 본 작품이 없으면 칸이 없다`() {
        assertTrue(RidiPaper.shelfCells(myLibrary(null)).isEmpty())
    }

    private val recent = listOf(Cell("유시민의 항소이유서", "", 1, -1, Rect(313, 2018, 447, 2195), Rect(0, 2000, 1080, 2273)))

    /** 누른 알림(누른 순간 화면이 넘어가 창에서 줄을 다시 찾을 수 없다): 누른 요소·글자와 방금 본 서재 칸 */
    private fun click(id: String, vararg text: String) = RidiPaper.clickedCell(
        node("android.widget.LinearLayout", 172, 2000, 908, 2196, id), text.toList(), AppWindows(null, emptyList()), recent)

    @Test fun `최근 본 작품 줄을 누르면 그 책, 목록 단추는 아니다`() {
        assertEquals("유시민의 항소이유서", click("recent_book_bar_container", "최근 본 작품", "유시민의 항소이유서", "1%", "최근 본 작품 목록")?.title)
        assertNull(click("open_recent_book_button", "최근 본 작품 목록"))
    }

    @Test fun `격자 칸을 눌러도 최근 본 작품 책이 되지 않는다`() {
        assertNull(click("cover_frame", "1%"))
    }

    @Test fun `구매 목록의 잘린 제목 칸은 책이 아니다`() {
        assertNull(click("title", "유시민의 ... ", "유시민", "5.1MB"))
    }

    /** 읽는 화면 메뉴: 위 막대 제목, 아래 쪽 `1` · ` / ` · `51` */
    private fun viewerMenu(title: String?) = seal(node("android.view.ViewGroup", 0, 0, 1080, 2273, null, null,
        node("android.widget.FrameLayout", 0, 0, 1080, 2273, "reader_layout", null,
            node("android.widget.LinearLayout", 0, 2061, 1080, 2273, "reader_toolbar", null,
                node("android.widget.TextView", 207, 2150, 223, 2188, "reader_toolbar_page_text", "1"),
                node("android.widget.TextView", 223, 2150, 249, 2188, null, " / "),
                node("android.widget.TextView", 249, 2150, 281, 2188, "reader_toolbar_max_page_text", "51"))),
        node("android.view.ViewGroup", 0, 66, 1080, 184, "reader_actionbar", null,
            *listOfNotNull(title?.let { node("android.widget.TextView", 77, 76, 357, 144, "title", it) }).toTypedArray()),
    ))

    @Test fun `메뉴의 제목과 두 요소로 나뉜 쪽`() {
        val root = viewerMenu("유시민의 항소이유서")
        val v = RidiPaper.readViewer(AppWindows(root, listOf(root)))
        assertEquals("유시민의 항소이유서", v.title)
        assertEquals(1, v.progress)
    }

    @Test fun `아래 좌우 정보를 켰으면 그 진행률`() {
        val root = seal(node("android.widget.FrameLayout", 0, 0, 1080, 2273, "reader_layout", null,
            node("android.widget.TextView", 40, 2220, 300, 2260, "reader_left_info", "15 / 640"),
            node("android.widget.TextView", 800, 2220, 1040, 2260, "reader_right_info", "2%")))
        val v = RidiPaper.readViewer(AppWindows(root, listOf(root)))
        assertNull(v.title)
        assertEquals(2, v.progress)
    }
}

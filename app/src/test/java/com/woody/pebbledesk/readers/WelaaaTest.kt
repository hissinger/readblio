package com.woody.pebbledesk.readers

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
 * 윌라(3.9.110). 글자·자리는 CremaPebble_A11_Play 에뮬(1072×1456) 화면 덤프 그대로(2026-12-04).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [WelaaaTest.Nodes::class])
class WelaaaTest {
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

    private val pkg = Welaaa.pkg

    private fun node(cls: String, l: Int, t: Int, r: Int, b: Int, id: String? = null, text: String? = null, desc: String? = null, vararg kids: AccessibilityNodeInfo) =
        AccessibilityNodeInfo.obtain().apply {
            className = cls
            setBoundsInScreen(Rect(l, t, r, b))
            id?.let { viewIdResourceName = "$pkg:id/$it" }
            text?.let { this.text = it }
            desc?.let { contentDescription = it }
            isVisibleToUser = true
            kids.forEach { shadowOf(this).addChild(it) }
        }

    private fun group(id: String?, l: Int, t: Int, r: Int, b: Int, vararg kids: AccessibilityNodeInfo) =
        node("android.view.ViewGroup", l, t, r, b, id, null, null, *kids)

    private fun text(id: String?, l: Int, t: Int, r: Int, b: Int, text: String) = node("android.widget.TextView", l, t, r, b, id, text)

    /** 내서재 › 읽고 있는 책 칸 하나 */
    private fun libraryCell(left: Int, type: String, title: String) = node("android.widget.Button", left, 708, left + 187, 1142, null, null, "$title, $type",
        group("layout_contents_cover", left, 708, left + 187, 1002, node("android.widget.ImageView", left, 721, left + 187, 1002, "image_view_cover")),
        group(null, left, 1002, left + 187, 1142,
            text("text_view_content_type", left, 1048, left + 187, 1076, type),
            text("text_view_title", left, 1084, left + 187, 1142, title),
        ),
    )

    @Test fun `내서재 칸은 전자책만`() {
        val root = group(null, 0, 0, 1072, 1456,
            group("constraint_layout_section_header", 0, 626, 1072, 708, text("text_view_title", 41, 649, 185, 685, "읽고 있는 책")),
            node("androidx.recyclerview.widget.RecyclerView", 0, 708, 1072, 1142, "recycler_view_contents", null, null,
                libraryCell(38, "전자책", "GOD PARTS 1 무료체험판"),
                libraryCell(240, "웹소설", "[완결] 화산파 천재검귀"),
            ),
        )
        val cells = Welaaa.shelfCells(root)
        assertEquals(listOf("GOD PARTS 1 무료체험판"), cells.map { it.title })
        assertEquals(Rect(38, 721, 225, 1002), cells[0].thumb)
        assertEquals(-1, cells[0].progress)
    }

    /** E-ink 모드의 읽고 있는 책 칸(종류 글자 없음). [download] 면 받기 단추가 표지 위에 */
    private fun einkCell(download: Boolean) = group("constraint_layout_thumbnail_container", 39, 271, 378, 827,
        group("constraint_layout_thumbnail", 95, 271, 322, 605,
            node("android.widget.FrameLayout", 95, 271, 322, 605, "layout_contents_cover", null, null,
                node("android.widget.ImageView", 97, 271, 320, 605, "image_view_cover"),
                *(if (download) arrayOf(group("layout_download_button", 156, 386, 261, 491)) else emptyArray()),
            ),
        ),
        group("constraint_layout_info", 95, 651, 322, 739,
            text("text_view_title", 95, 651, 322, 707, "GOD\u00a0PARTS\u00a01\u00a0무료체험판"),
            text("text_view_progress", 95, 711, 322, 739, "6% · 26.12.05"),
        ),
    )

    @Test fun `E-ink 모드 칸은 제목·진행률·받은 책만 표지`() {
        fun shelf(download: Boolean) = group(null, 0, 0, 1072, 1456,
            node("android.widget.GridView", 0, 226, 1072, 1338, "recycler_recent", null, null, einkCell(download)))
        val cell = Welaaa.shelfCells(shelf(download = false)).single()
        assertEquals("GOD PARTS 1 무료체험판" to 6, cell.title to cell.progress)
        assertEquals(Rect(97, 271, 320, 605), cell.thumb)
        assertNull(Welaaa.shelfCells(shelf(download = true)).single().thumb)
        // 표지를 누르면 방금 읽은 칸 가운데 그 표지가 든 칸, 다른 것(받기 단추)은 아니다
        assertEquals(cell.title, Welaaa.coverCellAt("$pkg:id/layout_contents_cover", Rect(95, 271, 322, 605), listOf(cell))?.title)
        assertNull(Welaaa.coverCellAt("$pkg:id/layout_download_button", Rect(156, 386, 261, 491), listOf(cell)))
        assertNull(Welaaa.coverCellAt("$pkg:id/layout_contents_cover", Rect(500, 271, 700, 605), listOf(cell)))
    }

    /** 책 상세: 표지 넘기기(종류 딱지) 아래 머리(제목·저자)와 읽기 단추 */
    private fun detailPage(type: String) = group("recycler_view", 0, 0, 1072, 1456,
        group(null, 0, 0, 1072, 703,
            node("android.widget.ImageView", 364, 129, 708, 643, "image_view_main_cover"),
            group("linear_layout_type", 442, 609, 630, 677, text("text_view_type", 526, 627, 592, 658, type)),
        ),
        group("constraint_layout_root", 0, 703, 1072, 1358,
            group("constraint_layout_content", 0, 718, 1072, 834,
                text("text_view_title", 38, 718, 933, 763, "GOD PARTS 1 무료체험판"),
                node("android.widget.Button", 38, 782, 182, 818, "linear_layout_author", null, "노란벽돌길",
                    text("text_view_author", 38, 782, 158, 818, "노란벽돌길")),
            ),
            node("android.widget.Button", 38, 1037, 936, 1127, "constraint_layout_play", null, "이어보기 (0%), 0%",
                text("text_view_play_button", 64, 1064, 910, 1100, "이어보기 (0%)")),
        ),
    )

    @Test fun `상세는 전자책의 제목·저자·큰 표지`() {
        val d = Welaaa.detail(detailPage("전자책"))!!
        assertEquals("GOD PARTS 1 무료체험판" to "노란벽돌길", d.title to d.author)
        // 표지는 종류 딱지 위까지
        assertEquals(Rect(364, 129, 708, 609), d.thumb)
        // PDF 책은 종류 딱지가 `PDF`
        assertEquals("GOD PARTS 1 무료체험판", Welaaa.detail(detailPage("PDF"))?.title)
        // 오디오북·웹소설 상세는 책이 아니다
        assertNull(Welaaa.detail(detailPage("오디오북")))
        // 읽기 단추를 누른 것은 칸이 아니다(알림 글자가 뒤에 남은 칸 제목과 같아도)
        val page = detailPage("PDF")
        val play = Welaaa.clickedCell(page.getChild(1).getChild(1), listOf("GOD PARTS 1 무료체험판"), AppWindows(page, listOf(page)),
            listOf(Cell("GOD PARTS 1 무료체험판", "", -1, -1, null, Rect(0, 0, 1072, 1456))))
        assertNull(play)
        // 머리가 없으면(다른 탭) 상세가 아니다
        assertNull(Welaaa.detail(group(null, 0, 0, 1072, 1456, text("text_view_title", 37, 862, 357, 924, "GOD PARTS 1"))))
    }

    /** 아래 막대. [ebook] 이면 `보기` 단추, 아니면(오디오북) 재생 단추 */
    private fun miniBar(ebook: Boolean) = group(null, 0, 0, 1072, 1456,
        group("constraint_layout_player", 15, 1257, 1057, 1355,
            node("android.widget.ImageView", 26, 1269, 101, 1344, "mini_group_image"),
            text("mini_subtitle", 112, 1264, 890, 1292, "판권 페이지"),
            text("mini_group_title", 112, 1314, 388, 1345, "GOD PARTS 1 무료체험판"),
            text("text_total_percent", 396, 1314, 443, 1345, "· 1%"),
            if (ebook) node("android.widget.Button", 913, 1268, 1046, 1344, "button_epub_open", "보기")
            else node("android.widget.ImageView", 989, 1276, 1049, 1336, "mini_btn_play"),
        ),
    )

    @Test fun `아래 막대는 보기 단추가 있을 때만 전자책`() {
        val root = miniBar(ebook = true)
        val book = Welaaa.miniBook(AppWindows(root, listOf(root)))!!
        assertEquals("GOD PARTS 1 무료체험판" to 1, book.title to book.progress)
        val audio = miniBar(ebook = false)
        assertNull(Welaaa.miniBook(AppWindows(audio, listOf(audio))))
        assertTrue(Welaaa.isMini("$pkg:id/button_epub_open"))
        assertTrue(Welaaa.isMini("$pkg:id/constraint_layout_player"))
        assertFalse(Welaaa.isMini("$pkg:id/constraint_layout_play"))
        assertFalse(Welaaa.isMini(null))
    }

    @Test fun `읽는 화면은 메뉴의 진행률만`() {
        val menu = group(null, 0, 0, 1072, 1456,
            text("text_view_list_title", 114, 78, 231, 109, "판권 페이지"),
            text("text_view_current_percent", 51, 1297, 81, 1325, "1%"),
            text("text_view_page", 953, 1297, 1023, 1325, "(1 / 81)"),
        )
        val info = Welaaa.readViewer(AppWindows(menu, listOf(menu)))
        assertNull(info.title)
        assertEquals(1, info.progress)
    }
}

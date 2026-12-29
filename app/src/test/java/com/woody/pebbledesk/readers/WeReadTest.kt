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

/** WeRead: 책장 칸, 목차 서랍·책 정보 쪽의 제목, 공개 검색 맞추기. 에뮬레이터 페블(1.9.3)에서 본 요소와 자리. 요소 나무 때문에 Robolectric */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WeReadTest {
    private fun node(
        cls: String, l: Int, t: Int, r: Int, b: Int, vararg kids: AccessibilityNodeInfo, text: String? = null, id: String? = null, visible: Boolean = true,
    ) = AccessibilityNodeInfo.obtain().apply {
        className = cls
        setBoundsInScreen(Rect(l, t, r, b))
        text?.let { this.text = it }
        id?.let { viewIdResourceName = "${WeRead.pkg}:id/$it" }
        isVisibleToUser = visible
        kids.forEach { shadowOf(this).addChild(it) }
    }

    private fun group(l: Int, t: Int, r: Int, b: Int, vararg kids: AccessibilityNodeInfo, id: String? = null) =
        node("android.widget.RelativeLayout", l, t, r, b, *kids, id = id)
    private fun text(l: Int, t: Int, r: Int, b: Int, s: String, id: String? = null) = node("android.widget.TextView", l, t, r, b, text = s, id = id)
    private fun cover(l: Int, t: Int, r: Int, b: Int, visible: Boolean = true) =
        group(l, t, r, b, node("android.widget.ImageView", l, t, r, b, id = "book_cover_imageview", visible = visible))

    private fun shelfCell(title: String) = group(30, 183, 256, 609,
        group(38, 191, 248, 494, node("android.widget.ImageView", 38, 191, 248, 494, id = "book_cover_imageview"), id = "book_cover"),
        text(38, 511, 248, 579, title, id = "book_grid_item_name"))

    @Test fun `책장 칸은 내려받기 그림 글자를 떼고, 모아 둔 글 칸은 책이 아니다`() {
        val cell = WeRead.readCell(shelfCell("[icon]红楼梦（人民文学版）"))!!
        assertEquals("红楼梦（人民文学版）", cell.title)
        assertEquals(Rect(38, 191, 248, 494), cell.thumb)
        assertEquals("红楼梦（人民文学版）", WeRead.readCell(shelfCell("红楼梦（人民文学版）"))!!.title)
        assertNull(WeRead.readCell(shelfCell("文章收藏")))
        assertNull(WeRead.readCell(shelfCell("[icon]")))
    }

    @Test fun `누르자마자 화면이 넘어가면 누른 글자를 방금 본 칸과 맞춘다`() {
        val seen = listOf(WeRead.readCell(shelfCell("[icon]红楼梦（人民文学版）"))!!)
        val none = AppWindows(null, emptyList())
        assertEquals("红楼梦（人民文学版）", WeRead.clickedCell(null, listOf("[icon]红楼梦（人民文学版）"), none, seen)?.title)
        assertNull(WeRead.clickedCell(null, listOf("文章收藏"), none, seen))
    }

    /** 목차 서랍(머리와 목록) */
    private fun drawer(title: String, mark: String) = group(0, 0, 1072, 1456, group(358, 45, 1072, 1351,
        node("android.view.ViewGroup", 358, 45, 1072, 253,
            text(395, 76, 930, 119, title),
            node("android.view.ViewGroup", 945, 76, 1044, 117, node("android.widget.ImageView", 954, 85, 969, 108), text(969, 81, 1035, 112, mark))),
        node("androidx.recyclerview.widget.RecyclerView", 358, 253, 1072, 1351,
            node("android.widget.LinearLayout", 358, 253, 1072, 365,
                text(461, 255, 962, 332, "第二回 贾夫人仙逝扬州城", "chapter_name"), text(988, 280, 1012, 311, "95", "chapter_page_number")))))

    @Test fun `목차 서랍 머리의 글자가 책 제목, 필기 서랍은 아니다`() {
        assertEquals("红楼梦（人民文学版）", WeRead.catalogTitle(drawer("红楼梦（人民文学版）", "去底部")))
        assertEquals("红楼梦（人民文学版）", WeRead.catalogTitle(drawer("红楼梦（人民文学版）", "去顶部")))
        assertNull(WeRead.catalogTitle(drawer("笔记", "仅显示书签")))
    }

    private fun page(vararg kids: AccessibilityNodeInfo) = group(0, 0, 1072, 1456, group(0, 0, 1072, 1456, *kids), id = "book_page")

    @Test fun `책 정보 쪽은 가운데 표지 하나 뒤의 제목과 저자`() {
        assertEquals("圆圈正义：作为自由前提的信念" to "罗翔", WeRead.infoPage(page(
            cover(401, 163, 671, 552), text(235, 575, 837, 637, "圆圈正义：作为自由前提的信念"), text(503, 646, 569, 690, "罗翔"),
            group(75, 780, 997, 940, text(75, 780, 285, 821, "微信读书推荐值")))))
    }

    @Test fun `책 끝의 추천 책은 다른 책이라 보지 않는다`() {
        assertNull(WeRead.infoPage(page(
            cover(75, 300, 345, 690), text(75, 700, 345, 740, "活着"), text(75, 745, 345, 780, "余华"),
            cover(401, 300, 671, 690), text(401, 700, 671, 740, "兄弟"), text(401, 745, 671, 780, "余华"))))
        assertNull(WeRead.infoPage(page(cover(75, 300, 345, 690), text(75, 700, 345, 740, "活着"), text(75, 745, 345, 780, "余华"))))
        assertNull(WeRead.infoPage(page(text(75, 300, 997, 400, "第一回"))))
    }

    /** 공개 검색 결과(2026-12-29 받은 것을 줄임): 판마다 같은 제목이 많다 */
    private val search = """{"books":[
        {"bookInfo":{"bookId":"34615967","title":"红楼梦（人民文学版）","author":"曹雪芹著 无名氏续","cover":"https://cdn.weread.qq.com/weread/cover/45/YueWen_34615967/s_YueWen_34615967.jpg"}},
        {"bookInfo":{"bookId":"316606","title":"红楼梦","author":"[清]曹雪芹","cover":"http://a/s_316606.jpg"}},
        {"bookInfo":{"bookId":"23303684","title":"红楼梦","author":"[清]曹雪芹 [清]高鹗","cover":""}}]}"""

    @Test fun `검색은 제목이 같은 책이 하나일 때만, 여럿이면 저자로`() {
        val found = WeRead.matchBook(search, "红楼梦（人民文学版）", "")!!
        assertEquals("34615967", found.id)
        assertEquals("https://cdn.weread.qq.com/weread/cover/45/YueWen_34615967/t9_YueWen_34615967.jpg", found.cover)
        assertNull(WeRead.matchBook(search, "红楼梦", ""))
        assertEquals("316606", WeRead.matchBook(search, "红楼梦", "[清]曹雪芹")!!.id)
        // https 가 아니거나 빈 표지 주소는 쓰지 않는다
        assertNull(WeRead.matchBook(search, "红楼梦", "[清]曹雪芹")!!.cover)
        assertNull(WeRead.matchBook(search, "红楼梦（人民文学版）", "余华"))
        assertNull(WeRead.matchBook(search, "红楼", ""))
        assertNull(WeRead.matchBook("""{"books":[{"bookInfo":{"bookId":"1&x=2","title":"A","author":"B","cover":""}}]}""", "A", "B"))
    }

    @Test fun `검색 결과의 빈 값(null)은 글자 null 로 읽지 않는다`() {
        val found = WeRead.matchBook("""{"books":[{"bookInfo":{"bookId":"1","title":"A","author":null,"cover":null}}]}""", "A", "")!!
        assertEquals("", found.author)
        assertNull(found.cover)
        assertNull(WeRead.matchBook("""{"books":[{"bookInfo":{"bookId":"1","title":null}}]}""", "null", ""))
        assertNull(WeRead.matchBook("""{"books":[{"bookInfo":{"bookId":null,"title":"A"}}]}""", "A", ""))
    }

    @Test fun `검색 결과가 아닌 응답(와이파이 로그인 쪽·오류)은 없는 책이 아니라 실패`() {
        for (bad in listOf("", "<html>login</html>", "{", "[]", "null", "{}", """{"errcode":-2012}""", """{"books":{}}""", """{"books":null}""", "[".repeat(100_000)))
            assertTrue(bad.take(20), runCatching { WeRead.matchBook(bad, "A", "") }.isFailure)
        // 결과는 맞는데 안이 이상한 것은 건너뛴다
        assertNull(WeRead.matchBook("""{"books":[]}""", "A", ""))
        assertEquals("7", WeRead.matchBook("""{"books":[null,1,"x",[],{},{"bookInfo":5},{"bookInfo":{}},{"bookInfo":{"bookId":7,"title":"A"}}]}""", "A", "")!!.id)
    }

    @Test fun `이상한 제목과 아무렇게나 자른 응답에도 죽지 않는다`() {
        val odd = listOf("", " ", "::", "：", "[icon]", "[icon][icon]", "null", "\u0000", "\uD83D", "\u200B", "📚红楼梦", "a".repeat(100_000), "%&#?=/\\\"'<b>", "\n\t")
        for (t in odd) {
            WeRead.readCell(shelfCell(t)); WeRead.searchUrl(t); WeRead.cleanTitle(t)
            WeRead.catalogTitle(drawer(t, "去底部")); WeRead.matchBook(search, t, t)
        }
        for (i in search.indices) runCatching { WeRead.matchBook(search.take(i), "红楼梦（人民文学版）", "") }.getOrNull()?.let { error("잘린 응답에서 찾음 $i") }
        val r = java.util.Random(7)
        repeat(5_000) {
            val s = StringBuilder(search); repeat(1 + r.nextInt(6)) { s.setCharAt(r.nextInt(s.length), (32 + r.nextInt(95)).toChar()) }
            runCatching { WeRead.matchBook(s.toString(), "红楼梦（人民文学版）", "") }.getOrNull()?.let {
                assertTrue(it.id, it.id.matches(Regex("[A-Za-z0-9_]+")))
                it.cover?.let { c -> assertTrue(c, c.startsWith("https://")) }
            }
        }
    }

    @Test fun `아주 깊거나 넓은 화면도 읽다 죽지 않는다`() {
        var deep = text(0, 0, 10, 10, "x")
        repeat(3_000) { deep = group(0, 0, 1072, 1456, deep) }
        assertNull(WeRead.catalogTitle(deep)); assertNull(WeRead.infoPage(deep))
        val wide = page(*Array(3_000) { text(0, 0, 10, 10, "x$it") })
        assertNull(WeRead.catalogTitle(wide)); assertNull(WeRead.infoPage(wide))
        // 요소도 자식도 없는 화면
        assertNull(WeRead.infoPage(page())); assertNull(WeRead.catalogTitle(AccessibilityNodeInfo.obtain()))
    }
}

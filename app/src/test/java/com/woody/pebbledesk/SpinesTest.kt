package com.woody.pebbledesk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 알라딘 검색 결과에서 책등 고르기([Spines]) */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SpinesTest {
    private fun box(title: String, author: String, spine: String?) = """<div class="ss_book_box" itemId="1"><div class="flipcover_in">
        ${spine?.let { """<img src="https://image.aladin.co.kr/product/1/2/SpineShelf/$it" class="left_cover">""" }.orEmpty()}
        <img src="https://image.aladin.co.kr/product/1/2/cover200/k1_2.jpg" class="front_cover"></div>
        <li><span class="tit_category">[국내도서]</span>&nbsp;<a href="https://www.aladin.co.kr/shop/wproduct.aspx?ItemId=1" class="bo3">$title</a> <a href="x" class="ss_f_g2">총서</a></li>
        <li><a href="/Search/wSearchResult.aspx?AuthorSearch=x@1&BranchType=1">$author</a> (지은이)</li></div>"""

    private fun pick(title: String, author: String, vararg boxes: String) =
        Spines.find(Spines.parse("<html>" + boxes.joinToString("")), title, author)?.spine?.substringAfterLast('/')

    @Test fun `제목·저자·책등을 읽는다`() {
        val r = Spines.parse("<html>" + box("A &amp; B <b>이야기</b>", "김호연", "S1_d.jpg") + box("책등 없음", "한강", null))
        assertEquals("A & B 이야기", r[0].title)
        assertEquals(listOf("김호연"), r[0].authors)
        assertEquals("https://image.aladin.co.kr/product/1/2/SpineShelf/S1_d.jpg", r[0].spine)
        assertEquals("1", r[0].item)
        assertNull(r[1].spine)
        assertTrue(Spines.parse("<html>결과 없음").isEmpty())
    }

    @Test fun `특별판보다 보통 판, 세트·다른 권·다른 책은 빼고`() {
        assertEquals("plain.jpg", pick("불편한 편의점", "김호연",
            box("불편한 편의점 (벚꽃 에디션)", "김호연", "cherry.jpg"), box("[세트] 불편한 편의점", "김호연", "set.jpg"),
            box("불편한 편의점 2", "김호연", "two.jpg"), box("불편한 편의점", "김호연", "plain.jpg")))
        // 보통 판이 없으면 특별판이라도
        assertEquals("cherry.jpg", pick("불편한 편의점", "김호연", box("불편한 편의점 2", "김호연", "two.jpg"), box("불편한 편의점 (벚꽃 에디션)", "김호연", "cherry.jpg")))
        assertNull(pick("불편한 편의점", "김호연", box("불편한 편의점 2", "김호연", "two.jpg")))
    }

    @Test fun `저자가 다르면 쓰지 않는다, 저자를 모르면 한 저자뿐일 때만`() {
        assertNull(pick("모순", "양귀자", box("모순", "다른이", "x.jpg")))
        assertEquals("x.jpg", pick("코스모스", "칼 세이건 지음, 홍승수 옮김", box("코스모스", "칼 세이건", "x.jpg")))
        assertEquals("x.jpg", pick("모순", "", box("모순", "양귀자", "x.jpg")))
        assertNull(pick("모순", "", box("모순", "양귀자", "x.jpg"), box("모순", "다른이", "y.jpg")))
    }

    @Test fun `상품 정보에서 책 높이를 읽는다`() {
        fun page(info: String) = """<img src="//image/210x270.jpg"><div class="conts_info_list1"><ul><li>양장본</li><li>312쪽</li>$info<li>437g</li></ul></div><img src="640x430.jpg">"""
        assertEquals(209, Spines.parseHeight(page("<li>135*209mm</li>")))
        assertEquals(312, Spines.parsePages(page("<li>135*209mm</li>")))
        assertEquals(0, Spines.parsePages("<html>100쪽"))
        assertEquals(188, Spines.parseHeight(page("<li>128*188mm (B6)</li>")))
        assertEquals(225, Spines.parseHeight(page("<li>152 x 225 x 30 mm</li>")))
        // 크기가 없으면 광고 그림의 크기를 읽지 않는다
        assertEquals(0, Spines.parseHeight(page("")))
        assertEquals(0, Spines.parseHeight("<html>로그인 210x270mm"))
    }

    @Test fun `외국 책은 판본들의 크기에서 높이를 읽는다`() {
        assertEquals(230, Spines.parseDimensions("23 x 16 x 4 centimeters"))
        assertEquals(203, Spines.parseDimensions("7.99 x 5.2 x 1.04 inches"))
        // 순서가 뒤바뀐 것, 두께가 빈 것
        assertEquals(165, Spines.parseDimensions("1 x 4 x 6.5 inches"))
        assertEquals(229, Spines.parseDimensions("9 x 6 x  inches"))
        // 한 변뿐 · 단위 없음 · 책 같지 않은 값
        assertEquals(0, Spines.parseDimensions("24 x  x  centimeters"))
        assertEquals(0, Spines.parseDimensions("23 x 16"))
        assertEquals(0, Spines.parseDimensions("230 x 160 centimeters"))
        assertEquals(203, Spines.editionHeight("""{"entries":[{"title":"a"},{"physical_dimensions":"7.99 x 5.2 inches"},{"physical_dimensions":"30 x 20 centimeters"},{"physical_dimensions":"17 x 10 centimeters"}]}"""))
        assertEquals(0, Spines.editionHeight("""{"entries":[{"title":"a"}]}"""))
        assertEquals(410, Spines.editionPages("""{"entries":[{"number_of_pages":54},{"title":"a"},{"number_of_pages":410},{"number_of_pages":900}]}"""))
        val w = Spines.parseWorks("""{"docs":[{"key":"/works/OL1W","title":"Dune","author_name":["Frank Herbert"]},{"key":"/works/OL2W","title":"X"}]}""")
        assertEquals(listOf("/works/OL1W", "/works/OL2W"), w.map { it.item })
        assertEquals(listOf("Frank Herbert"), w[0].authors)
    }

    @Test fun `검색어는 괄호·부제·옮긴이를 뺀다`() {
        assertEquals("코스모스 칼 세이건", Spines.query("코스모스 (개정판)", "칼 세이건 지음, 홍승수 옮김"))
        assertEquals("사피엔스 유발 하라리", Spines.query("사피엔스: 유인원에서 사이보그까지", "유발 하라리"))
        assertEquals("모순", Spines.query("모순", ""))
    }

    @Test fun `받는 사이 홈이 새로 만들어지면 새 홈에 알리고, 그때 온 요청도 이어서 받는다`() {
        val real = Spines.fetchBook
        val entered = java.util.concurrent.CountDownLatch(1)
        val go = java.util.concurrent.CountDownLatch(1)
        val asked = java.util.Collections.synchronizedList(ArrayList<String>())
        Spines.fetchBook = { _, b, _ -> asked += b.title; entered.countDown(); go.await(5, java.util.concurrent.TimeUnit.SECONDS) }
        try {
            val app = org.robolectric.RuntimeEnvironment.getApplication()
            var old = 0
            var new = 0
            Spines.fetch(app, true, listOf(ShelfBook("1", "하나", "", null, 0)), emptyList()) { old++ }
            assertTrue(entered.await(5, java.util.concurrent.TimeUnit.SECONDS))
            // 화면을 돌렸다: 옛 홈이 멈추고 새 홈이 다른 책으로 부른다
            Spines.stop()
            Spines.fetch(app, true, listOf(ShelfBook("2", "둘", "", null, 0)), emptyList()) { new++ }
            go.countDown()
            val until = System.currentTimeMillis() + 5_000
            while (new < 2 && System.currentTimeMillis() < until) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); Thread.sleep(5) }
            assertEquals(listOf("하나", "둘"), asked.toList())
            assertEquals(0, old)
            assertEquals(2, new)
        } finally {
            go.countDown()
            Spines.stop()
            Spines.fetchBook = real
        }
    }

    @Test fun `파일 이름은 제목·저자마다`() {
        assertEquals(Spines.key("모순", "양귀자"), Spines.key(" 모순", "양귀자 "))
        assertNotEquals(Spines.key("모순", "양귀자"), Spines.key("모순", ""))
        assertTrue(Spines.atAladin(ShelfBook("1", "모순", "", null, 0), korean = false))
        assertFalse(Spines.atAladin(ShelfBook("1", "Dune", "", null, 0), korean = false))
    }
}

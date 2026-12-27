package com.woody.pebbledesk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 책장 위젯의 책등·책 크기 찾기([Spines]) */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SpinesTest {
    private fun found(title: String, authors: String, item: String) = Spines.Found(title, authors.split(", "), item)

    private fun pick(title: String, author: String, vararg results: Spines.Found) = Spines.matches(results.toList(), title, author).map { it.item }

    @Test fun `보통 판을 특별판보다 먼저, 세트·다른 권·다른 책은 빼고`() {
        assertEquals(listOf("plain", "big"), pick("불편한 편의점", "김호연",
            found("불편한 편의점 (큰글자도서)", "김호연", "big"), found("불편한 편의점 세트", "김호연", "set"),
            found("불편한 편의점 2", "김호연", "two"), found("불편한 편의점", "김호연", "plain")))
        assertTrue(pick("불편한 편의점", "김호연", found("불편한 편의점 2", "김호연", "two")).isEmpty())
    }

    @Test fun `합본·세트는 빼고, 권 번호 없는 책은 보통 판이 없으면 첫 권`() {
        val dream = arrayOf(found("달러구트 꿈 백화점 0", "이미예", "zero"), found("달러구트 꿈 백화점 2", "이미예", "two"),
            found("달러구트 꿈 백화점 (200만 부 기념 합본호 : 아메리칸드림 에디션)", "이미예", "both"),
            found("달러구트 꿈 백화점 (큰글자도서)", "이미예", "big"), found("달러구트 꿈 백화점 1", "이미예", "one"))
        assertEquals(listOf("one", "big"), pick("달러구트 꿈 백화점 : 잠들어야만 입장 가능합니다", "이미예", *dream))
        assertEquals(listOf("two"), pick("달러구트 꿈 백화점 2", "이미예", *dream))
        // 맞는 보통 판이 있으면 첫 권은 뺀다(저자를 몰라도), 다른 저자의 보통 판은 상관없다
        assertEquals(listOf("plain"), pick("모순", "양귀자", found("모순 1", "양귀자", "one"), found("모순", "양귀자", "plain")))
        assertEquals(listOf("plain"), pick("모순", "", found("모순 1", "다른이", "one"), found("모순", "양귀자", "plain")))
        assertEquals(listOf("one"), pick("모순", "양귀자", found("모순 1", "양귀자", "one"), found("모순", "다른이", "plain")))
        // 숫자로 끝나는 제목에는 1 을 붙이지 않는다
        assertTrue(pick("불편한 편의점 2", "김호연", found("불편한 편의점 21", "김호연", "x")).isEmpty())
        // 합본을 읽었으면 합본
        assertEquals(listOf("both"), pick("달러구트 꿈 백화점 합본", "이미예", found("달러구트 꿈 백화점 합본", "이미예", "both")))
    }

    @Test fun `저자가 다르면 쓰지 않는다, 저자를 모르면 한 저자뿐일 때만`() {
        assertTrue(pick("모순", "양귀자", found("모순", "다른이", "x")).isEmpty())
        assertEquals(listOf("x"), pick("코스모스", "칼 세이건 지음, 홍승수 옮김", found("코스모스", "칼 세이건, 홍승수", "x")))
        assertEquals(listOf("x"), pick("모순", "", found("모순", "양귀자", "x")))
        assertTrue(pick("모순", "", found("모순", "양귀자", "x"), found("모순", "다른이", "y")).isEmpty())
    }

    @Test fun `상품 정보에서 책 크기와 쪽수를 읽는다`() {
        fun info(v: String) = Spines.parseInfo("""<img src="//image/210*270mm.jpg"><tr><th class="txt" scope="row">쪽수, 무게, 크기</th>
            <td class="txt lastCol">$v</td></tr><li>640*430mm</li>""").toString()
        assertEquals("209 484 30", info("484쪽 | 686g | 135*209*30mm"))
        assertEquals("224 216 0", info("216쪽 | 301g | 153*224mm"))
        assertEquals("210 0 0", info("148*210*0mm"))
        assertEquals("0 312 0", info("312쪽 | 크기확인중"))
        assertEquals("224 2382 62", info("2,382쪽 | 3,404g | 152*224*62mm"))
        // 아직 모르는 책은 적지 않는다(30일 뒤 다시)
        assertFalse(Spines.parseInfo("<th>쪽수, 무게, 크기</th><td>쪽수확인중 | 크기확인중</td>").known)
        // 그 줄이 없으면 다른 자리의 숫자를 읽지 않는다
        assertFalse(Spines.parseInfo("<html>로그인 100쪽 210*270mm").known)
    }

    @Test fun `세로로 긴 그림만 책등, 큰 그림은 줄여 읽는다`() {
        assertTrue(Spines.isSpine(96, 1200))
        // 책등이 없는 책에 오는 `준비 중` 그림
        assertFalse(Spines.isSpine(420, 600))
        assertFalse(Spines.isSpine(-1, -1))
        assertEquals(2, Spines.sample(1200, 340))
        assertEquals(1, Spines.sample(1200, 700))
        assertEquals(1, Spines.sample(200, 340))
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

    /** [done] 이 될 때까지 화면 스레드의 일을 처리한다(5초까지) */
    private fun waitFor(done: () -> Boolean) {
        val until = System.currentTimeMillis() + 5_000
        while (!done() && System.currentTimeMillis() < until) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); Thread.sleep(5) }
    }

    /** 받기를 끝까지 마치고 되돌린다(받는 중으로 남으면 다음 시험의 받기가 시작하지 않는다) */
    private fun finishFetch(real: (android.content.Context, ShelfBook, Boolean) -> Boolean) {
        Spines.stop()
        waitFor { !Spines.running }
        Spines.fetchBook = real
        assertFalse(Spines.running)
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
            waitFor { new >= 2 }
            assertEquals(listOf("하나", "둘"), asked.toList())
            assertEquals(0, old)
            assertEquals(2, new)
        } finally {
            go.countDown()
            finishFetch(real)
        }
    }

    @Test fun `받는 사이 빠진 책은 묻지 않는다`() {
        val real = Spines.fetchBook
        val entered = java.util.concurrent.CountDownLatch(1)
        val go = java.util.concurrent.CountDownLatch(1)
        val asked = java.util.Collections.synchronizedList(ArrayList<String>())
        Spines.fetchBook = { _, b, _ -> asked += b.title; entered.countDown(); go.await(5, java.util.concurrent.TimeUnit.SECONDS); false }
        try {
            val app = org.robolectric.RuntimeEnvironment.getApplication()
            val (one, two, three) = listOf("하나", "둘", "셋").map { ShelfBook(it, it, "", null, 0) }
            Spines.fetch(app, true, listOf(one, two), listOf(three)) {}
            assertTrue(entered.await(5, java.util.concurrent.TimeUnit.SECONDS))
            // `둘` 만 있던 책장을 `제목` 으로 바꿨다
            Spines.fetch(app, true, listOf(one), listOf(three)) {}
            go.countDown()
            waitFor { !Spines.running }
            assertTrue("셋" in asked)
            assertFalse("둘" in asked)
        } finally {
            go.countDown()
            finishFetch(real)
        }
    }

    @Test fun `시간 초과는 한 번만 다시 받고, 또 나면 멈춘다`() {
        val real = Spines.fetchBook
        val asked = java.util.Collections.synchronizedList(ArrayList<String>())
        // 둘은 한 번, 넷은 늘 시간 초과
        Spines.fetchBook = { _, b, _ ->
            asked += b.title
            if (b.title == "넷" || b.title == "둘" && asked.count { it == "둘" } == 1) throw java.net.SocketTimeoutException()
            true
        }
        try {
            var drawn = 0
            val books = listOf("하나", "둘", "셋", "넷", "다섯").map { ShelfBook(it, it, "", null, 0) }
            Spines.fetch(org.robolectric.RuntimeEnvironment.getApplication(), true, books, emptyList()) { drawn++ }
            waitFor { !Spines.running }
            assertEquals(listOf("하나", "둘", "둘", "셋", "넷", "넷"), asked.toList())
            assertEquals(1, drawn)
        } finally {
            finishFetch(real)
        }
    }

    @Test fun `파일 이름은 제목·저자마다`() {
        assertEquals(Spines.key("모순", "양귀자"), Spines.key(" 모순", "양귀자 "))
        assertNotEquals(Spines.key("모순", "양귀자"), Spines.key("모순", ""))
        assertTrue(Spines.atYes24(ShelfBook("1", "모순", "", null, 0), korean = false))
        assertFalse(Spines.atYes24(ShelfBook("1", "Dune", "", null, 0), korean = false))
    }
}

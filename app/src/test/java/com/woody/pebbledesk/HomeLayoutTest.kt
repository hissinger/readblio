package com.woody.pebbledesk

import com.woody.pebbledesk.HomeLayout.Input
import com.woody.pebbledesk.HomeLayout.Main
import com.woody.pebbledesk.HomeLayout.Plan
import com.woody.pebbledesk.HomeLayout.Shelf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 홈 위젯 구조의 높이 나누기([HomeLayout]). 1dp = 1px 로 넣는다(짧은 변 572dp). 시안 `design-review/neo3-side/gap-a.png`·`gap-b.png`(GAP 16dp)의
 * 화면들: 책 자리는 맨 앞 책 표지 위 ~ 자주 쓰는 앱 구역 제목 글자 위.
 */
class HomeLayoutTest {
    private val gap = 10
    /** 표지 아래 글자 칸: ③ 제목 + 앱 이름 + 진행률, ② 제목 + 진행률, ① 진행률 막대 */
    private val texts = listOf(66, 46, 16)
    private val inner = 572 - 2 * Ui.MARGIN
    private val main = Main(needH = 150, capW = 180)

    /** 기본 모양: ③, 3칸(칸 108dp 이상이면 4칸), 한 줄 */
    private fun basic(room: Int, m: Main = main, startText: Int = 0) = HomeLayout.split(
        Input(room, gap, m, Shelf(headerH = 37, innerW = inner, colGap = 12, texts = texts, startText = startText, cols = 3, moreCols = 4, moreMinCellW = 108, capW = 156, minW = 40)),
    )

    /** 서재: ②, 4열(칸 118dp), 줄은 표지를 줄이지 않는 만큼 */
    private fun library(room: Int) = HomeLayout.split(
        Input(room, gap, null, Shelf(headerH = 37, innerW = inner, colGap = 12, texts = texts, startText = 1, cols = 4, rowGap = 8, maxRows = 5, capW = 156, minW = 40)),
    )

    /** 표지: ①, 4열, 줄은 넓이 합이 가장 큰 것, 두 표지 높이는 1 : 0.714 */
    private fun cover(room: Int) = HomeLayout.split(
        Input(room, gap, main.copy(capW = 572 - 2 * Ui.MARGIN - 24 - 200 - 2), Shelf(headerH = 37, innerW = inner, colGap = 10, texts = texts, startText = 2, cols = 4, rowGap = 10, maxRows = 3, capW = 116, minW = 40, ratio = 1 / 1.4f)),
    )

    private fun Plan.height(textH: Int, headerH: Int = 37, rowGap: Int = 0) =
        (if (mainW > 0) mainBoxH + HomeLayout.BORDER else 0) + gapAbove +
            (if (rows > 0) headerH + rows * (coverW * 3 / 2 + HomeLayout.BORDER + textH) + (rows - 1) * rowGap else 0) + gapBelow

    @Test fun `기본 - 페블 세로 격자 2줄은 맨 앞 책과 함께 읽는 책 표지를 2 대 1, 4칸`() {
        val p = basic(409)
        assertEquals(0, p.text)
        assertEquals(4, p.cols)
        assertEquals(1, p.rows)
        assertTrue("맨 앞 책 $p", p.mainW in 118..126)
        assertTrue("함께 읽는 책 $p", p.coverW in 58..63)
        assertEquals(gap, p.gapAbove)
        assertEquals(gap, p.gapBelow)
    }

    @Test fun `기본 - 바형처럼 넉넉하면 두 표지가 상한, 간격은 그대로 남는 높이는 책 목록 안에`() {
        val p = basic(800, main.copy(capW = 230))
        assertEquals(230, p.mainW)
        assertEquals(3, p.cols)
        assertEquals(156, p.coverW)
        assertEquals(gap, p.gapAbove)
        assertEquals(gap, p.gapBelow)
        assertTrue(p.spare > 0)
    }

    @Test fun `간격은 어떤 높이에서도 늘 같고 위젯이 책 자리를 꽉 채운다`() {
        for (room in 300..1400 step 7) for (p in listOf(basic(room), library(room), cover(room))) if (p.rows > 0) {
            assertEquals("room $room $p", gap, p.gapBelow)
            if (p.mainW > 0) assertEquals("room $room $p", gap, p.gapAbove)
        }
        for (room in 300..1400 step 7) basic(room).let { p -> if (p.rows > 0) assertEquals("room $room $p", room, p.height(texts[p.text]) + p.spare) }
    }

    @Test fun `기본 - 낮으면 글자 단계를 내린다`() {
        val p = basic(260)
        assertTrue("$p", p.text > 0)
        assertTrue(p.mainH >= main.needH)
    }

    @Test fun `기본 - 맨 앞 책 최소도 들지 않으면 함께 읽는 책 없이`() {
        val p = basic(150)
        assertEquals(0, p.rows)
    }

    @Test fun `기본 - 어떤 높이에서도 책 자리를 넘지 않는다`() {
        for (room in 120..1200 step 3) basic(room).let { p ->
            assertTrue("room $room $p", p.height(texts[p.text]) <= room)
            if (p.rows > 0) assertTrue("room $room $p", p.gapAbove == gap && p.gapBelow == gap)
        }
    }

    @Test fun `기본 - 글자 단계는 높이가 낮을수록 같거나 작아진다`() {
        var last = 0
        for (room in 1200 downTo 200 step 5) basic(room).let { p ->
            if (p.rows == 0) return
            assertTrue("room $room $p", p.text >= last)
            last = p.text
        }
    }

    @Test fun `서재 - 페블은 두 줄, 표지는 칸 폭`() {
        val p = library(560)
        assertEquals(1, p.text)
        assertEquals(4, p.cols)
        assertEquals(118, p.coverW)
        assertEquals(2, p.rows)
        assertEquals(0, p.mainW)
    }

    /** 바형(Tango): 줄을 늘려 표지가 작아지면(칸 사이가 비어 보였다) 늘리지 않는다 */
    @Test fun `서재 - 줄을 늘려 표지가 10% 넘게 작아지면 늘리지 않는다`() {
        assertEquals(118, library(840).coverW)
    }

    @Test fun `서재 - 아주 높아도 표지는 가장 적은 줄 표지의 90% 이상`() {
        for (room in 400..1400 step 5) library(room).let { p -> assertTrue("room $room $p", p.coverW >= 118 * 9 / 10 - 1 || p.rows == 1) }
    }

    @Test fun `서재 - 남는 높이가 없으면 줄을 늘리지 않는다(표지를 작게 만들지 않는다)`() {
        for (room in 400..640 step 3) library(room).let { p -> assertTrue("room $room $p", p.rows <= 2) }
    }

    @Test fun `서재 - 낮으면 한 줄, 아주 낮으면 글자를 내린다`() {
        assertEquals(1, library(300).rows)
        assertTrue(library(120).text > 1 || library(120).rows == 0)
    }

    @Test fun `서재 - 넘지 않는다`() {
        for (room in 60..1400 step 3) library(room).let { p ->
            assertTrue("room $room $p", p.height(texts[p.text], rowGap = 8) <= room)
        }
    }

    @Test fun `표지 - 넘지 않고, 맨 앞 책 최소를 지킨다`() {
        for (room in 200..1400 step 3) cover(room).let { p ->
            assertTrue("room $room $p", p.height(texts[p.text], rowGap = 10) <= room)
            if (p.rows > 0) assertTrue("room $room $p", p.mainH >= main.needH)
        }
    }

    /** 맨 앞 책 글자가 표지 상한보다 높으면(글자 칸이 표지 아래로 늘어난다) 그 몫을 남기고 책 목록을 둔다 */
    @Test fun `기본 - 맨 앞 책 글자가 상한 표지보다 높아도 책 목록을 둔다`() {
        val m = Main(needH = 300, capW = 180)
        val p = basic(600, m)
        assertEquals(180, p.mainW)
        assertEquals(300, p.mainBoxH)
        assertEquals(1, p.rows)
        assertTrue("$p", p.height(texts[p.text]) <= 600)
    }

    @Test fun `책 목록이 없으면 맨 앞 책만, 상한까지`() {
        val p = HomeLayout.split(Input(600, gap, main, null))
        assertEquals(180, p.mainW)
        assertEquals(0, p.rows)
    }
}

package com.woody.pebbledesk

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** 숫자 통계 위젯의 값([NumberStats.compute]) */
class NumberStatsTest {
    private val today = LocalDate.of(2026, 12, 17)
    private fun min(m: Int) = m * 60_000L
    private fun days(vararg d: Pair<LocalDate, Long>): ReadingDays = d.associate { (day, ms) -> day to mapOf(ReadKey("app") to ms) }

    @Test fun `이번 달 · 연속 · 올해 읽은 날`() {
        val d = days(
            today to min(40), today.minusDays(1) to min(20), today.minusDays(2) to min(3),  // 사흘 전은 5분이 안 돼 읽은 날이 아니다
            LocalDate.of(2026, 11, 30) to min(60),  // 지난달: 이번 달·평균에는 들지 않고 올해 읽은 날에는 든다
            LocalDate.of(2025, 12, 31) to min(90),  // 지난해
        )
        val v = NumberStats.compute(d, finishedYear = 3, goals = { 30 }, since = null, today = today)
        assertEquals(min(40), v.todayMs)
        assertEquals(2, v.streak)
        assertEquals(2, v.longest)
        assertEquals(min(63), v.monthMs)
        // 평균은 이번 달 읽은 날(5분 이상) 이틀로 나눈다
        assertEquals(min(63) / 2, v.monthAvgMs)
        assertEquals(3, v.finishedYear)
        // 목표 30분: 1 ~ 17일 가운데 오늘만 채웠다
        assertEquals(1, v.goalDone)
        assertEquals(17, v.goalDays)
        assertEquals(3, v.daysYear)
    }

    @Test fun `목표는 기록 시작일부터, 목표가 없던 날은 세지 않는다`() {
        val d = days(today to min(10))
        val v = NumberStats.compute(d, 0, goals = { day -> if (day.dayOfMonth % 2 == 0) 0 else 10 }, since = LocalDate.of(2026, 12, 10), today = today)
        // 10 ~ 17일 가운데 목표가 있는 홀수 날: 11 · 13 · 15 · 17
        assertEquals(4, v.goalDays)
        assertEquals(1, v.goalDone)
    }

    @Test fun `읽은 날이 없으면 평균은 0`() {
        val v = NumberStats.compute(emptyMap(), 0, { 30 }, null, today)
        assertEquals(0L, v.monthAvgMs)
        assertEquals(0, v.streak)
        assertEquals(0, v.daysYear)
    }

    @Test fun `값과 단위로 나눈다`() {
        assertEquals(listOf("10" to true, "분" to false), NumberStats.parts("10분"))
        assertEquals(listOf("1" to true, "시간 " to false, "20" to true, "분" to false), NumberStats.parts("1시간 20분"))
        // 단위가 앞에 와도, 사이 공백이 든 값(`12 / 17`)도
        assertEquals(listOf("day " to false, "5" to true), NumberStats.parts("day 5"))
        assertEquals(listOf("12 / 17" to true, "일" to false), NumberStats.parts("12 / 17일"))
        assertEquals(listOf("—" to true), NumberStats.parts("—"))
        assertEquals(emptyList<Pair<String, Boolean>>(), NumberStats.parts(""))
    }
}

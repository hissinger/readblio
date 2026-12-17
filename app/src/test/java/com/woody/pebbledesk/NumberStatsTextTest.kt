package com.woody.pebbledesk

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 숫자 통계 위젯에 보이는 글([NumberStats.text], 한국어) */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ko")
class NumberStatsTextTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private fun values(streak: Int = 0, goalDone: Int = 0, goalDays: Int = 0) =
        NumberValues(
            todayMs = 0, streak = streak, longest = 0, monthMs = 0, monthAvgMs = 0, finishedYear = 0,
            goalDone = goalDone, goalDays = goalDays, daysYear = 0,
        )

    @Test fun `연속 읽기는 0이면 0일, 그 밖은 일째`() {
        assertEquals("0일", NumberStats.text(context, NumberStat.STREAK, values(streak = 0)))
        assertEquals("5일째", NumberStats.text(context, NumberStat.STREAK, values(streak = 5)))
    }

    @Test fun `목표가 있던 날이 없거나 값이 없으면 줄표`() {
        assertEquals("—", NumberStats.text(context, NumberStat.GOAL_MONTH, values(goalDays = 0)))
        assertEquals("12 / 17일", NumberStats.text(context, NumberStat.GOAL_MONTH, values(goalDone = 12, goalDays = 17)))
        assertEquals("—", NumberStats.text(context, NumberStat.TODAY, null))
    }
}

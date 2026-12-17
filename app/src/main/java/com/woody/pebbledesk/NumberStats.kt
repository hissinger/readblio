package com.woody.pebbledesk

import android.content.Context
import java.time.LocalDate

/**
 * 홈 `직접` 의 숫자 통계 위젯([NumberWidget])이 보이는 통계(2026-12-17 사용자 결정: 시안의 여덟 가지). 위젯마다 하나를 고른다([WidgetStyle.stat]).
 * 순서는 위젯 메뉴 `통계` 고르기의 순서이고, 저장 값은 [ordinal] 이라 뒤에만 더한다.
 */
enum class NumberStat(val label: Int) {
    TODAY(R.string.num_today),
    STREAK(R.string.num_streak),
    LONGEST(R.string.num_longest),
    MONTH(R.string.num_month),
    MONTH_AVG(R.string.num_month_avg),
    FINISHED_YEAR(R.string.num_finished_year),
    GOAL_MONTH(R.string.num_goal_month),
    DAYS_YEAR(R.string.num_days_year),
}

/**
 * 숫자 통계 값들(통계에서 뺀 카테고리의 책은 빼고 센다, 홈 하단 · 독서 기록의 `전체` 와 같게).
 * 읽은 날은 연속일과 같은 기준([ReadingLog.MIN_DAY_MS] 이상).
 */
data class NumberValues(
    val todayMs: Long, val streak: Int, val longest: Int,
    /** 이번 달 읽은 시간과 이번 달 읽은 날의 하루 평균(읽은 날이 없으면 0) */
    val monthMs: Long, val monthAvgMs: Long,
    /** 올해 완독한 책 수(한 해에 두 번 완독해도 한 권, 올해 읽은 책 화면의 `완독` 과 같게) */
    val finishedYear: Int,
    /** 이번 달 하루 목표를 채운 날 / 목표가 있던 날(이달 1일 또는 기록 시작일 ~ 오늘) */
    val goalDone: Int, val goalDays: Int,
    /** 올해 읽은 날 수 */
    val daysYear: Int,
)

object NumberStats {
    /** [days] 는 거른 기록, [goals] 는 날마다 하루 목표(분, 0 이면 목표 없음), [since] 는 기록이 시작된 날 */
    fun compute(days: ReadingDays, finishedYear: Int, goals: (LocalDate) -> Int, since: LocalDate?, today: LocalDate = LocalDate.now()): NumberValues {
        val monthStart = today.withDayOfMonth(1)
        val month = generateSequence(monthStart) { it.plusDays(1) }.takeWhile { it <= today }.toList()
        val monthMs = month.sumOf { days.total(it) }
        val monthRead = month.count { days.total(it) >= ReadingLog.MIN_DAY_MS }
        val goalDays = month.filter { (since == null || it >= since) && goals(it) > 0 }
        return NumberValues(
            todayMs = days.total(today),
            streak = ReadingLog.streak(days, today),
            longest = ReadingLog.longestStreak(days),
            monthMs = monthMs,
            monthAvgMs = if (monthRead == 0) 0 else monthMs / monthRead,
            finishedYear = finishedYear,
            goalDone = goalDays.count { days.total(it) >= goals(it) * 60_000L },
            goalDays = goalDays.size,
            daysYear = days.keys.count { it.year == today.year && it <= today && days.total(it) >= ReadingLog.MIN_DAY_MS },
        )
    }

    /** 올해 완독한 책 수: 숨기지 않은 책 가운데 통계에 드는 책([filter]) 중 올해 완독한 날이 있는 책 */
    fun finishedYear(context: Context, filter: StatsFilter, today: LocalDate = LocalDate.now()): Int =
        BookRecord.all(context).count { !it.hidden && filter.keepsBook(it.book.id) && it.finishes.any { d -> d.year == today.year } }

    /** 값(숫자·`/`·`—`, 사이 공백 포함)과 그 뒤 단위 */
    private val VALUE = Regex("([0-9][0-9 /.,:]*[0-9]|[0-9]|—)?([^0-9—]*)")

    /** 숫자 글을 값과 단위 조각으로(값이면 true): `1시간 20분` → `1`·`시간 `·`20`·`분`. 위젯은 단위를 작게 그린다 */
    fun parts(s: String): List<Pair<String, Boolean>> =
        VALUE.findAll(s).flatMap { m -> listOf(m.groupValues[1] to true, m.groupValues[2] to false) }.filter { it.first.isNotEmpty() }.toList()

    /** 위젯에 보이는 숫자(`42분` · `5일째` · `12 / 17일`). 값이 없으면(사용 기록 권한 없음) `—` */
    fun text(context: Context, stat: NumberStat, v: NumberValues?): String {
        v ?: return "—"
        return when (stat) {
            NumberStat.TODAY -> context.duration(v.todayMs)
            // 이어 읽지 않았으면 `0일째` 대신 `0일`
            NumberStat.STREAK -> context.getString(if (v.streak == 0) R.string.num_days else R.string.num_streak_value, v.streak)
            NumberStat.LONGEST -> context.getString(R.string.num_days, v.longest)
            NumberStat.MONTH -> context.duration(v.monthMs)
            NumberStat.MONTH_AVG -> context.duration(v.monthAvgMs)
            NumberStat.FINISHED_YEAR -> context.getString(R.string.num_books, v.finishedYear)
            NumberStat.GOAL_MONTH -> if (v.goalDays == 0) "—" else context.getString(R.string.num_goal, v.goalDone, v.goalDays)
            NumberStat.DAYS_YEAR -> context.getString(R.string.num_days, v.daysYear)
        }
    }
}

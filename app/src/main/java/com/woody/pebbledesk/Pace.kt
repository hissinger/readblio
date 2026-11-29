package com.woody.pebbledesk

import android.content.Context

/**
 * 홈 맨 앞 책의 읽은 시간·남은 시간(어림). 읽은 시간은 진행 중인 회차에 읽은 시간([BookRecord.Round.ms]),
 * 남은 시간은 그 시간과 지금 진행률로 센 예상치: 읽은 시간 × (100 − 진행률) ÷ 진행률(2026-11-29 사용자 결정: 단순하게).
 * 진행률을 따로 저장하지 않으니 Readblio 가 세기 전에 읽은 부분이 있으면 짧게 나온다(어림).
 */
object Pace {
    /** 남은 시간을 내려면 진행률과 읽은 시간이 이만큼은 있어야 한다(조금 읽은 것으로 어림하면 크게 흔들린다) */
    private const val MIN_PERCENT = 5
    private const val MIN_READ_MS = 30 * 60_000L

    /**
     * [book] 의 지금 회차에 읽은 시간(ms). 오늘 읽은 시간(사용 기록 액세스)이 꺼져 있으면 셀 수 없어 null(읽은·남은 시간 칸 모두 없다).
     * 읽은 기록이 없는 책은 0(`0분`·`계산 중`, 2026-11-29 사용자 결정: 칸을 비우지 않고). 남은 시간은 [estimate].
     */
    fun readMs(context: Context, book: ShelfBook): Long? {
        if (!ReadingLog.hasAccess(context)) return null
        return BookRecord.of(context, book).rounds.lastOrNull()?.takeIf { !it.finished }?.ms ?: 0L
    }

    /** 읽은 시간 [readMs] 에 진행률 [percent] 까지 읽었을 때 남은 % 를 읽는 데 걸릴 시간(다 읽었으면 0). 진행률·읽은 시간이 적으면 null */
    fun estimate(readMs: Long, percent: Int): Long? {
        if (percent >= 100) return 0
        if (percent < MIN_PERCENT || readMs < MIN_READ_MS) return null
        return readMs * (100 - percent) / percent
    }

    /** 남은 시간 글자: 한 시간 아래는 10분 단위(가장 짧게 10분), 그 위는 30분 단위로 반올림해 `약 3시간 30분`. 다 읽었으면 `다 읽음`(2026-11-29 사용자 결정) */
    fun Context.leftText(ms: Long): String {
        if (ms <= 0) return getString(R.string.time_left_done)
        val min = ms / 60_000.0
        val rounded = if (min < 60) maxOf(10L, Math.round(min / 10) * 10) else Math.round(min / 30) * 30
        return getString(R.string.time_left_about, duration(rounded * 60_000))
    }
}

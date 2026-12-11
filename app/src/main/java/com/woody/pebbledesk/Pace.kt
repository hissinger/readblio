package com.woody.pebbledesk

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.woody.pebbledesk.Db.rows

/**
 * 홈 맨 앞 책의 읽은 시간·남은 시간(어림). 읽은 시간은 진행 중인 회차에 읽은 시간([BookRecord.Round.ms]),
 * 남은 시간은 남은 % × 1% 를 읽는 데 걸린 시간(2026-12-11 사용자 결정: KOReader 가 쪽마다 머문 시간으로 쪽당 평균을 내듯이).
 * 1% 에 걸린 시간은 홈에 올 때마다 진행률이 오른 만큼과 그사이 읽은 시간을 쌓아 낸다([Track]). 시간에 비해 너무 많이 오른 구간(쪽 건너뛰기·
 * 다른 기기에서 읽고 맞춘 진행률)은 쌓지 않아, 건너뛴 만큼 빨리 읽은 것으로 세지 않는다. 쌓인 것이 모자라면 읽은 시간 × (100 − 진행률) ÷ 진행률
 * (2026-11-29 사용자 결정, 이 회차를 Readblio 가 처음부터 셌으면 같다).
 */
object Pace {
    /** 남은 시간을 내려면 진행률과 읽은 시간이 이만큼은 있어야 한다. 읽은 시간은 5분(2026-12-11 사용자 결정: 처음에 흔들려도 읽을수록 맞아 간다, 전에는 30분) */
    private const val MIN_PERCENT = 5
    private const val MIN_READ_MS = 5 * 60_000L

    /** 1% 를 이보다 빨리 읽었으면 건너뛴 것(쪽을 넘겨 보기만 한 것에 가깝다. KOReader 는 5초 안에 넘긴 쪽을 세지 않는다) */
    private const val MIN_MS_PER_PERCENT = 5_000L
    /**
     * 지금까지의 속도보다 이만큼 넘게 빠르면 건너뛴 것. 견주는 속도는 [MIN_PERCENT] 이상 쌓였을 때만 쓴다: 조금 쌓인 속도가 느리면(읽는 화면을 켜 둔 채
     * 쉰 시간) 그보다 세 배 빠른 보통 읽기를 모두 건너뛴 것으로 보고 버려 속도가 다시 쌓이지 않았다
     */
    private const val SKIP_FACTOR = 3
    /**
     * 쌓인 속도가 아직 없을 때 한 번에 [MAX_FIRST_STEP] 넘게 오르면서 1% 에 [MIN_FIRST_MS_PER_PERCENT] 도 안 걸렸으면 건너뛴 것
     * (견줄 속도가 없어 크게 뛴 것만 거른다. 두꺼운 책을 한 번에 오래 읽어 10% 넘게 오른 것은 쌓는다)
     */
    private const val MAX_FIRST_STEP = 10
    private const val MIN_FIRST_MS_PER_PERCENT = 60_000L

    /**
     * 한 책의 읽는 속도: 마지막으로 본 진행률 [atPercent] 와 그때 읽은 시간 [atMs], 건너뛰지 않고 오른 진행률의 합 [percent] 와 그동안 읽은 시간의 합 [ms].
     */
    data class Track(val atPercent: Int, val atMs: Long, val percent: Int, val ms: Long) {
        /** 1% 에 걸린 시간(남은 시간을 낼 만큼 쌓였을 때만) */
        val msPerPercent: Long? get() = if (percent > 0 && ms >= MIN_READ_MS) ms / percent else null
    }

    /**
     * [book] 의 지금 회차에 읽은 시간(ms). 오늘 읽은 시간(사용 기록 액세스)이 꺼져 있으면 셀 수 없어 null(읽은·남은 시간 칸 모두 없다).
     * 읽은 기록이 없는 책은 0(`0분`·`계산 중`, 2026-11-29 사용자 결정: 칸을 비우지 않고). 남은 시간은 [left].
     */
    fun readMs(context: Context, book: ShelfBook): Long? {
        if (!ReadingLog.hasAccess(context)) return null
        return BookRecord.of(context, book).rounds.lastOrNull()?.takeIf { !it.finished }?.ms ?: 0L
    }

    /** [book] 을 [readMs] 만큼 읽고 진행률이 지금 값일 때 남은 시간(다 읽었으면 0, 셀 만큼 쌓이지 않았으면 null). 그 책의 속도([Track])를 고쳐 둔다 */
    fun left(context: Context, book: ShelfBook, readMs: Long): Long? {
        val db = Db.get(context)
        val old = load(db, book.id)
        // 잠금 해제 전(부팅 직후 홈)에는 오늘 읽은 시간을 세지 못해 [readMs] 가 오늘 몫만큼 적다: 속도는 그대로 두고 어림만
        if (!Storage.isUnlocked(context)) return estimate(old, readMs, book.progress)
        val track = next(old, book.progress, readMs)
        if (track != old) save(db, book.id, track)
        return estimate(track, readMs, book.progress)
    }

    /** 지난 속도 [old](처음이면 null)에서 진행률이 [percent], 읽은 시간이 [readMs] 가 되었을 때의 속도 */
    fun next(old: Track?, percent: Int, readMs: Long): Track {
        // 처음 보는 책은 여기서부터 센다
        if (old == null) return Track(percent, readMs, 0, 0)
        // 읽은 시간이 줄었으면(새 회차·고친 읽은 시간) 그 구간은 버리고 여기서부터. 쌓인 속도는 같은 책을 읽은 빠르기라 그대로 둔다
        if (readMs < old.atMs) return old.copy(atPercent = percent, atMs = readMs)
        val dp = percent - old.atPercent
        val dm = readMs - old.atMs
        return when {
            // 진행률이 그대로면 시간만 흐른다(다음에 오른 진행률과 함께 쌓는다)
            dp == 0 -> old
            // 앞으로 돌아갔거나 건너뛰었으면 그 구간은 버리고 여기서부터
            dp < 0 || skipped(old, dp, dm) -> old.copy(atPercent = percent, atMs = readMs)
            else -> Track(percent, readMs, old.percent + dp, old.ms + dm)
        }
    }

    /** [dm] 동안 진행률이 [dp] 오른 것이 읽은 것이 아니라 건너뛴 것인지 */
    private fun skipped(old: Track, dp: Int, dm: Long): Boolean {
        if (dm < dp * MIN_MS_PER_PERCENT) return true
        val pace = old.msPerPercent?.takeIf { old.percent >= MIN_PERCENT } ?: return dp > MAX_FIRST_STEP && dm < dp * MIN_FIRST_MS_PER_PERCENT
        return dm * SKIP_FACTOR < dp * pace
    }

    /** 진행률 [percent] 의 남은 시간: 쌓인 속도 [track] 로, 모자라면 읽은 시간 [readMs] ÷ 진행률로. 진행률·읽은 시간이 적으면 null, 다 읽었으면 0 */
    fun estimate(track: Track?, readMs: Long, percent: Int): Long? {
        if (percent >= 100) return 0
        if (percent < MIN_PERCENT) return null
        track?.msPerPercent?.let { return it * (100 - percent) }
        if (readMs < MIN_READ_MS) return null
        return readMs * (100 - percent) / percent
    }

    private fun load(db: SQLiteDatabase, id: String): Track? =
        db.rows("SELECT at_progress, at_ms, progress, ms FROM pace WHERE book_id = ?", arrayOf(id)) {
            Track(it.getInt(0), it.getLong(1), it.getInt(2), it.getLong(3))
        }.firstOrNull()

    /** 홈에서 셀 때 고쳐 쓰는 값이라 [Db.tx] 로 쓰지 않는다(기록이 바뀐 것으로 세면 떠 있던 메뉴가 닫힌다, [Sheet.dismissStale]) */
    private fun save(db: SQLiteDatabase, id: String, t: Track) {
        db.insertWithOnConflict(
            "pace", null,
            Db.values("book_id" to id, "at_progress" to t.atPercent, "at_ms" to t.atMs, "progress" to t.percent, "ms" to t.ms),
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    /** 남은 시간 글자: 한 시간 아래는 10분 단위(가장 짧게 10분), 그 위는 30분 단위로 반올림해 `약 3시간 30분`. 다 읽었으면 `다 읽음`(2026-11-29 사용자 결정) */
    fun Context.leftText(ms: Long): String {
        if (ms <= 0) return getString(R.string.time_left_done)
        val min = ms / 60_000.0
        val rounded = if (min < 60) maxOf(10L, Math.round(min / 10) * 10) else Math.round(min / 30) * 30
        return getString(R.string.time_left_about, duration(rounded * 60_000))
    }
}

package com.woody.pebbledesk

import com.woody.pebbledesk.Pace.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 홈 맨 앞 책의 남은 시간 어림([Pace]): 건너뛰지 않고 오른 % 에 걸린 시간으로, 모자라면 읽은 시간 × (100 − 진행률) ÷ 진행률 */
class PaceTest {
    private val min = 60_000L
    private val hour = 60 * min

    /** [steps] (진행률, 읽은 시간) 를 차례로 홈에서 본 속도 */
    private fun track(vararg steps: Pair<Int, Long>): Track? =
        steps.fold(null as Track?) { t, (p, ms) -> Pace.next(t, p, ms) }

    @Test fun `쌓인 속도가 없으면 읽은 시간과 진행률로 어림한다`() {
        // 3시간에 48% → 남은 52% 는 3시간 15분
        assertEquals(3 * hour + 15 * min, Pace.estimate(null, 3 * hour, 48))
        assertEquals(hour, Pace.estimate(null, hour, 50))
    }

    @Test fun `진행률이 작거나 읽은 시간이 짧으면 모른다`() {
        assertNull(Pace.estimate(null, 5 * hour, 4))
        assertNull(Pace.estimate(null, 4 * min, 50))
        assertEquals(5 * min, Pace.estimate(null, 5 * min, 50))
    }

    @Test fun `다 읽었으면 남은 시간은 0`() {
        assertEquals(0L, Pace.estimate(null, 5 * hour, 100))
        assertEquals(0L, Pace.estimate(null, 0, 100))
    }

    @Test fun `읽으며 오른 진행률과 그동안 읽은 시간을 쌓는다`() {
        // 10% 에서 처음 보고, 20분에 4% → 1% 에 5분
        val t = track(10 to 0L, 12 to 10 * min, 14 to 20 * min)!!
        assertEquals(Track(14, 20 * min, 4, 20 * min), t)
        assertEquals(86 * 5 * min, Pace.estimate(t, 20 * min, 14))
    }

    @Test fun `진행률이 그대로면 시간은 다음에 오른 진행률과 함께 쌓는다`() {
        val t = track(10 to 0L, 10 to 10 * min, 12 to 20 * min)!!
        assertEquals(Track(12, 20 * min, 2, 20 * min), t)
    }

    @Test fun `60% 로 건너뛰어도 1% 에 걸린 시간은 그대로이고 남은 % 만 준다`() {
        // 10% → 20% 를 100분에(1% 10분), 그다음 2분 만에 60% 로
        val read = track(10 to 0L, 15 to 50 * min, 20 to 100 * min)!!
        val jumped = Pace.next(read, 60, 102 * min)
        assertEquals(Track(60, 102 * min, 10, 100 * min), jumped)
        assertEquals(40 * 10 * min, Pace.estimate(jumped, 102 * min, 60))
        // 그 뒤 다시 읽으면 이어서 쌓는다
        assertEquals(Track(62, 122 * min, 12, 120 * min), Pace.next(jumped, 62, 122 * min))
    }

    @Test fun `쌓인 속도보다 세 배 넘게 빠르면 건너뛴 것이다`() {
        val t = track(10 to 0L, 20 to 100 * min)!! // 1% 10분
        assertEquals(Track(30, 130 * min, 10, 100 * min), Pace.next(t, 30, 130 * min)) // 10% 를 30분: 1% 3분
        assertEquals(Track(30, 140 * min, 20, 140 * min), Pace.next(t, 30, 140 * min)) // 10% 를 40분: 1% 4분
    }

    @Test fun `조금 쌓인 느린 속도로는 거르지 않아 보통 읽기를 버리지 않는다`() {
        // 2% 에 60분(읽는 화면을 켜 둔 채 쉼) → 1% 30분. 그다음 5% 를 25분에 읽은 것은 쌓는다
        val slow = track(10 to 0L, 12 to 60 * min)!!
        assertEquals(Track(17, 85 * min, 7, 85 * min), Pace.next(slow, 17, 85 * min))
    }

    @Test fun `1% 를 5초 안에 오르면 쌓인 속도가 없어도 건너뛴 것이다`() {
        assertEquals(Track(15, 20_000L, 0, 0), track(10 to 0L, 15 to 20_000L))
    }

    @Test fun `쌓인 속도가 없을 때 한 번에 10% 넘게 오르면서 1% 에 1분도 안 걸렸으면 건너뛴 것이다`() {
        assertEquals(Track(60, 10 * min, 0, 0), track(10 to 0L, 60 to 10 * min))
        assertEquals(Track(20, 5 * min, 10, 5 * min), track(10 to 0L, 20 to 5 * min))
        // 두꺼운 책을 한 번에 두 시간 읽어 12% 오른 것은 쌓는다
        assertEquals(Track(22, 120 * min, 12, 120 * min), track(10 to 0L, 22 to 120 * min))
    }

    @Test fun `앞으로 돌아가면 그 구간은 버린다`() {
        val t = track(10 to 0L, 20 to 100 * min)!!
        assertEquals(Track(5, 110 * min, 10, 100 * min), Pace.next(t, 5, 110 * min))
    }

    @Test fun `읽은 시간이 줄면(새 회차·고친 시간) 기준만 다시 잡고 쌓인 속도는 둔다`() {
        val t = track(10 to 0L, 20 to 100 * min)!!
        assertEquals(Track(0, 0, 10, 100 * min), Pace.next(t, 0, 0))
        assertEquals(Track(20, 90 * min, 10, 100 * min), Pace.next(t, 20, 90 * min))
    }

    @Test fun `쌓인 시간이 5분이 안 되면 읽은 시간 전체로 어림한다`() {
        // Readblio 가 세기 전에 60% 까지 읽은 책: 쌓이기 전에는 짧게 나오고, 쌓이면 맞는다
        val early = track(60 to 10 * min, 61 to 14 * min)!!
        assertEquals(14 * min * 39 / 61, Pace.estimate(early, 14 * min, 61))
        val later = Pace.next(early, 62, 20 * min)
        assertEquals(38 * 5 * min, Pace.estimate(later, 20 * min, 62))
    }
}

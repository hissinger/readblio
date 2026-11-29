package com.woody.pebbledesk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 홈 맨 앞 책의 남은 시간 어림([Pace.estimate]): 읽은 시간 × (100 − 진행률) ÷ 진행률 */
class PaceTest {
    private val hour = 3_600_000L

    @Test fun `읽은 시간과 진행률로 남은 시간을 어림한다`() {
        // 3시간에 48% → 남은 52% 는 3시간 15분
        assertEquals(3 * hour + 15 * 60_000L, Pace.estimate(3 * hour, 48))
        assertEquals(hour, Pace.estimate(hour, 50))
    }

    @Test fun `진행률이 작거나 읽은 시간이 짧으면 모른다`() {
        assertNull(Pace.estimate(5 * hour, 4))
        assertNull(Pace.estimate(29 * 60_000L, 50))
    }

    @Test fun `다 읽었으면 남은 시간은 0`() {
        assertEquals(0L, Pace.estimate(5 * hour, 100))
        assertEquals(0L, Pace.estimate(0, 100))
    }
}

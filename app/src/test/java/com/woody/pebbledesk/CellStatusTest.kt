package com.woody.pebbledesk

import android.telephony.TelephonyManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 상태 줄의 모바일 데이터 세대 글자 */
class CellStatusTest {
    @Test fun generations() {
        assertEquals("5G", CellStatus.generation(TelephonyManager.NETWORK_TYPE_NR))
        assertEquals("4G", CellStatus.generation(TelephonyManager.NETWORK_TYPE_LTE))
        assertEquals("4G", CellStatus.generation(19)) // LTE_CA
        assertEquals("3G", CellStatus.generation(TelephonyManager.NETWORK_TYPE_HSPAP))
        assertEquals("2G", CellStatus.generation(TelephonyManager.NETWORK_TYPE_EDGE))
        assertNull(CellStatus.generation(TelephonyManager.NETWORK_TYPE_UNKNOWN))
        assertNull(CellStatus.generation(TelephonyManager.NETWORK_TYPE_IWLAN))
    }

    /** LTE 에 5G 를 더한 망(NSA)은 5G, LTE 를 묶은 것(LTE_CA·LTE_ADVANCED_PRO)은 4G */
    @Test fun overrides() {
        for (nr in 3..5) assertEquals("5G", CellStatus.generation(TelephonyManager.NETWORK_TYPE_LTE, nr))
        for (lte in 1..2) assertEquals("4G", CellStatus.generation(TelephonyManager.NETWORK_TYPE_LTE, lte))
    }
}

package com.woody.pebbledesk

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate

/** 표지 위 반납일 딱지 글자([dueTag])와 홈 모양 값. 배치 계산은 [HomeLayoutTest]. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HomeShelfTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val today = LocalDate.of(2026, 11, 12)
    private fun book(due: Long) = ShelfBook("b-1", "Sea Song", "", null, 0, 33, due)

    @Test fun `딱지 - 남은 날 · 오늘 · 지남`() {
        assertEquals(context.getString(R.string.due_tag_days, 9), context.dueTag(book(today.toEpochDay() + 9), today))
        assertEquals(context.getString(R.string.due_tag_today), context.dueTag(book(today.toEpochDay()), today))
        assertEquals(context.getString(R.string.due_tag_over), context.dueTag(book(today.toEpochDay() - 2), today))
    }

    @Test fun `딱지 - 반납일을 모르면 없다`() = assertNull(context.dueTag(book(-1), today))

    @Test fun `홈 모양 - 모르는 값은 기본`() {
        assertEquals(HomeStyle.BASIC, HomeStyle.of(null))
        assertEquals(HomeStyle.BASIC, HomeStyle.of("x"))
        assertEquals(HomeStyle.LIBRARY, HomeStyle.of("library"))
    }
}

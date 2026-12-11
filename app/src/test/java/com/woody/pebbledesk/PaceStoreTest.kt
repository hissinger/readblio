package com.woody.pebbledesk

import com.woody.pebbledesk.Db.rows
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 읽는 속도([Pace.left])를 책마다 DB `pace` 에 두고 이어 센다 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PaceStoreTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val min = 60_000L

    @After fun tearDown() {
        Db.closeForTest()
        Storage.of(app).getDatabasePath("pebble.db").parentFile?.deleteRecursively()
    }

    private fun book(progress: Int) = ShelfBook("b-1", "데미안", "", null, 0, progress = progress)

    @Test fun `홈에 올 때마다 이어 세고, 기록이 바뀐 것으로 세지 않는다`() {
        val before = Db.changes()
        Pace.left(app, book(10), 0)
        Pace.left(app, book(15), 50 * min)
        // 1% 10분 → 남은 85% 는 850분. DB 를 다시 열어도 이어진다
        Db.closeForTest()
        assertEquals(85 * 10 * min, Pace.left(app, book(15), 50 * min))
        // 건너뛰면 1% 에 걸린 시간은 그대로
        assertEquals(40 * 10 * min, Pace.left(app, book(60), 51 * min))
        assertEquals(before, Db.changes())
        assertEquals(listOf(listOf(60L, 51 * min, 5L, 50 * min)),
            Db.get(app).rows("SELECT at_progress, at_ms, progress, ms FROM pace WHERE book_id = 'b-1'") { c -> (0..3).map { c.getLong(it) } })
    }
}

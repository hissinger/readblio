package com.woody.pebbledesk

import com.woody.pebbledesk.Db.rows
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate

/** 독서 기록에서 고친 그날 읽은 시간([ReadingLog.setEdit]·[ReadingLog.withEdits]·[ReadingLog.dayEntries]) */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReadingEditTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val db get() = Db.get(app)
    private val today = LocalDate.now()
    private val day = today.minusDays(2)
    private val min = 60_000L

    @Before fun setUp() {
        BookShelf.clearCaches()
        ReadingLog.clearCache()
    }

    @After fun tearDown() {
        BookShelf.clearCaches()
        ReadingLog.clearCache()
        Db.closeForTest()
        Storage.of(app).getDatabasePath("pebble.db").parentFile?.deleteRecursively()
    }

    private fun read(d: LocalDate, m: Int, pkg: String = "pkg", book: String = "", title: String = "") =
        db.execSQL("INSERT INTO reading_day VALUES (${d.toEpochDay()}, '$pkg', '$title', '$book', ${m * min})")

    private fun meta(since: LocalDate = today.minusDays(10)) =
        db.execSQL("INSERT INTO reading_meta VALUES ('through', '${today.minusDays(1)}'), ('since', '$since')")

    private fun bookMs(d: LocalDate, book: String) = ReadingLog.savedDays(app)[d].orEmpty().filterKeys { it.book == book }.values.sum()

    @Test fun `책 시간을 줄이면 그 책의 모든 앱 칸이 한 칸으로 줄고 원래 줄은 그대로다`() {
        read(day, 200, pkg = "a", book = "b1", title = "데미안")
        read(day, 20, pkg = "b", book = "b1", title = "데미안")
        read(day, 12, book = "b2", title = "월든")
        meta()
        assertTrue(ReadingLog.setEdit(app, day, "b1", "", 40 * min, 220 * min))
        assertEquals(40 * min, bookMs(day, "b1"))
        assertEquals(12 * min, bookMs(day, "b2"))
        assertEquals(52 * min, ReadingLog.savedDays(app).total(day))
        assertEquals(3L, db.rows("SELECT COUNT(*) FROM reading_day") { it.getLong(0) }.single())
        val e = ReadingLog.dayEntries(app, day).first { it.book == "b1" }
        assertEquals(220 * min, e.original)
        assertEquals(40 * min, e.ms)
        assertTrue(e.edited)
    }

    @Test fun `원래대로 하면 고친 것이 지워진다`() {
        read(day, 30, book = "b1", title = "데미안")
        meta()
        ReadingLog.setEdit(app, day, "b1", "", 10 * min, 30 * min)
        ReadingLog.setEdit(app, day, "b1", "", 30 * min, 30 * min)
        assertEquals(0L, db.rows("SELECT COUNT(*) FROM reading_edit") { it.getLong(0) }.single())
        assertEquals(30 * min, bookMs(day, "b1"))
    }

    @Test fun `기록 없던 책(종이책)의 시간을 넣으면 그날 합계에 들어간다`() {
        meta()
        assertTrue(ReadingLog.setEdit(app, day, "m-1", "", 60 * min, 0))
        assertEquals(60 * min, ReadingLog.savedDays(app).total(day))
        val e = ReadingLog.dayEntries(app, day).single()
        assertEquals("m-1", e.book)
        assertEquals(0L, e.original)
    }

    @Test fun `책을 모르는 시간은 앱마다 고친다`() {
        read(day, 30, pkg = "a")
        read(day, 8, pkg = "b")
        meta()
        ReadingLog.setEdit(app, day, "", "a", 0, 30 * min)
        assertEquals(8 * min, ReadingLog.savedDays(app).total(day))
        assertEquals(listOf("b" to 8 * min, "a" to 0L), ReadingLog.dayEntries(app, day).map { it.pkg to it.ms })
    }

    @Test fun `오늘과 기록 시작 전 날은 고치지 않는다`() {
        meta(since = day)
        assertFalse(ReadingLog.setEdit(app, today, "b1", "", 10 * min, 0))
        assertFalse(ReadingLog.setEdit(app, day.minusDays(1), "b1", "", 10 * min, 0))
        assertTrue(ReadingLog.setEdit(app, day, "b1", "", 10 * min, 0))
    }

    @Test fun `고친 책 시간이 남아 있지 않은 모르는 앱 칸은 다시 더하지 않는다`() {
        val days = mapOf(day to mapOf(ReadKey("a", "데미안", "b1") to 30 * min))
        val out = ReadingLog.withEdits(days, listOf(ReadingLog.Edit(day, "", "a", 5 * min)))
        assertEquals(30 * min, out.total(day))
    }

    @Test fun `한 달 지우기는 고친 시간도 지운다`() {
        val month = java.time.YearMonth.from(day)
        read(day, 30, book = "b1", title = "데미안")
        meta(since = month.atDay(1).minusMonths(1))
        ReadingLog.setEdit(app, day, "m-1", "", 60 * min, 0)
        ReadingLog.dropMonth(app, month)
        assertEquals(0L, db.rows("SELECT COUNT(*) FROM reading_edit") { it.getLong(0) }.single())
    }

    @Test fun `그날 메뉴는 1분 미만 줄을 0점 몇 분으로 보인다`() {
        db.execSQL("INSERT INTO reading_day VALUES (${day.toEpochDay()}, 'millie', '', '', 20000)")
        read(day, 59, book = "b1", title = "데미안")
        meta()
        val short = ReadingLog.dayEntries(app, day).single { it.pkg == "millie" }
        assertEquals(20_000L, short.ms)
        assertEquals(app.getString(R.string.dur_m_tenth, "0.3"), app.dayDuration(20_000))
        assertEquals(app.getString(R.string.dur_m_tenth, "0.1"), app.dayDuration(2_000))
        assertEquals(app.getString(R.string.dur_m_tenth, "0.9"), app.dayDuration(59_999))
        assertEquals(app.duration(0), app.dayDuration(0))
        assertEquals(app.duration(60_000), app.dayDuration(60_000))
    }

    @Test fun `1분 미만 줄도 삭제하면 0분이 되고 원래대로 하면 돌아온다`() {
        db.execSQL("INSERT INTO reading_day VALUES (${day.toEpochDay()}, 'millie', '', '', 20000)")
        meta()
        assertTrue(ReadingLog.setEdit(app, day, "", "millie", 0, 20_000))
        val e = ReadingLog.dayEntries(app, day).single()
        assertTrue(e.edited)
        assertEquals(0L, e.ms)
        assertEquals(0L, ReadingLog.savedDays(app).total(day))
        ReadingLog.setEdit(app, day, "", "millie", 20_000, 20_000)
        assertEquals(0L, db.rows("SELECT COUNT(*) FROM reading_edit") { it.getLong(0) }.single())
        assertEquals(20_000L, ReadingLog.savedDays(app).total(day))
    }
}

package com.woody.pebbledesk

import com.woody.pebbledesk.Db.tx
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** 책장 위젯: 꽂을 책([Bookcase.books])·칸 나누기([Bookcase.rows])·쪽([BookcaseWidget])·저장 글자 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BookcaseTest {
    private val app get() = RuntimeEnvironment.getApplication()

    @After fun tearDown() {
        Categories.clearCache()
        BookShelf.clearCaches()
        ReadingLog.clearCache()
        Db.closeForTest()
        Storage.of(app).getDatabasePath("pebble.db").parentFile?.deleteRecursively()
    }

    private fun slot(w: Int = 10, cover: Int = 0, halves: Int = 0) = Bookcase.Slot(w, cover, halves)

    @Test fun `폭에 드는 만큼 순서대로 꽂고 넘치면 다음 칸`() {
        // 10 + 2 + 10 + 2 + 10 = 34
        assertEquals(listOf(0..2, 3..4), Bookcase.rows(List(5) { slot() }, 34, 2).map { it.books })
        assertEquals(listOf(0..1, 2..3, 4..4), Bookcase.rows(List(5) { slot() }, 33, 2).map { it.books })
        // 칸보다 넓은 책도 한 칸에 하나는 꽂는다
        assertEquals(listOf(0..0, 1..1), Bookcase.rows(List(2) { slot(50) }, 34, 2).map { it.books })
        assertTrue(Bookcase.rows(emptyList(), 34, 2).isEmpty())
    }

    @Test fun `정면 표지는 칸마다 한 권, 별점이 가장 높은 책, 같으면 앞의 책`() {
        val s = listOf(slot(cover = 30, halves = 8), slot(cover = 30, halves = 10), slot(cover = 30, halves = 10), slot(cover = 30, halves = 10))
        val r = Bookcase.rows(s, 80, 0)
        assertEquals(1, r[0].front)
        // 모두 별점이 같아도 한 권만
        val same = Bookcase.rows(List(20) { slot(cover = 30, halves = 10) }, 100, 0)
        assertTrue(same.all { row -> row.front == row.books.first })
        // 표지 그림이 없는 책은 세우지 않는다
        assertEquals(-1, Bookcase.rows(List(3) { slot(halves = 10) }, 80, 0)[0].front)
    }

    @Test fun `세우면 그 책이 밀려나는 칸 끝의 책은 세우지 않는다`() {
        val s = List(4) { i -> slot(cover = 30, halves = if (i == 3) 10 else 0) }
        val r = Bookcase.rows(s, 40, 0)
        assertEquals(0, r[0].front)
        // 빠지거나 두 번 꽂히는 책이 없다
        assertEquals(listOf(0, 1, 2, 3), r.flatMap { it.books })
        assertTrue(r.all { it.front < 0 || it.front in it.books })
    }

    @Test fun `책 높이가 최소를 넘을 때만 칸을 더한다`() {
        assertEquals(1, Bookcase.shelves(100, 150, 20))
        assertEquals(1, Bookcase.shelves(339, 150, 20))
        assertEquals(2, Bookcase.shelves(340, 150, 20))
    }

    @Test fun `고른 단 수는 드는 만큼까지, 자동은 높이로`() {
        fun shelves(hDp: Int, n: Int) = widget(120, 532, hDp, WidgetStyle(caseShelves = n)).let { it.pageCount to it.maxShelves }
        // 단을 줄이면 책이 커져 쪽이 늘어난다
        assertTrue(shelves(570, 1).first > shelves(570, 0).first)
        assertTrue(shelves(570, 4).first < shelves(570, 0).first)
        // 고를 수 있는 단은 고른 값과 상관없이 높이로만
        assertEquals(4, shelves(570, 1).second)
        // 위젯이 낮아 들지 않으면 드는 만큼만
        assertEquals(2, shelves(280, 4).second)
        assertEquals(shelves(280, 2), shelves(280, 4))
    }

    @Test fun `책 높이는 실제 높이대로, 너무 크거나 작은 책은 칸에 맞춘다`() {
        assertEquals(188 / 225f, Bookcase.heightRatio(188), 0.001f)
        assertEquals(1f, Bookcase.heightRatio(292), 0.001f)
        assertEquals(0.5f, Bookcase.heightRatio(90), 0.001f)
    }

    @Test fun `그린 책등의 색은 표지에서 가장 넓은 색, 글자는 대비가 큰 쪽`() {
        val white = 0xFFFAFAFA.toInt(); val red = 0xFFD02020.toInt(); val navy = 0xFF203A70.toInt()
        // 흰 표지의 빨간 제목은 책등을 빨갛게 하지 않는다
        assertEquals(white, Bookcase.coverColor(IntArray(100) { if (it < 12) red else white }))
        assertEquals(navy, Bookcase.coverColor(IntArray(100) { if (it < 40) white else navy }))
        assertEquals(android.graphics.Color.WHITE, Bookcase.inkOn(navy))
        assertEquals(0xFF141414.toInt(), Bookcase.inkOn(white))
        // 중간 회색에서도 4.0 : 1 을 넘는다
        for (v in 0..255) {
            val bg = android.graphics.Color.rgb(v, v, v)
            val a = android.graphics.Color.luminance(bg) + 0.05f
            val b = android.graphics.Color.luminance(Bookcase.inkOn(bg)) + 0.05f
            assertTrue("$v", maxOf(a, b) / minOf(a, b) > 4f)
        }
    }

    @Test fun `최소 두께는 책이 낮으면 함께 줄어든다`() {
        assertEquals(18f, Bookcase.minSpine(300f), 0f)
        assertEquals(18f, Bookcase.minSpine(150f), 0f)
        assertEquals(15f, Bookcase.minSpine(125f), 0.01f)
        assertEquals(12f, Bookcase.minSpine(94f), 0f)
    }

    @Test fun `그린 책등의 두께는 실제 두께로, 모르면 쪽수로`() {
        assertEquals(30f / 225, Bookcase.thicknessRatio(30, 484), 0.001f)
        assertEquals(25.2f / 225, Bookcase.thicknessRatio(0, 484), 0.001f)
        assertEquals(60f / 225, Bookcase.thicknessRatio(0, 5000), 0f)
    }

    @Test fun `로마자 제목은 둥근 따옴표·줄표가 있어도 눕히고, 두 칸짜리 글자는 쪼개지 않는다`() {
        for (t in listOf("Can’t Hurt Me", "Dune — Part One…", "Émile", "Read 📚")) assertFalse(t, Bookcase.stacks(t))
        for (t in listOf("모순", "SQL 첫걸음", "三体", "ノルウェイの森", "𠮷野家")) assertTrue(t, Bookcase.stacks(t))
        assertEquals(listOf("책", " ", "📚", "𠮷"), Bookcase.letters("책 📚𠮷"))
    }

    private fun finish(title: String, day: LocalDate, at: Long, halves: Int = 0): String {
        val b = BookShelf.add(app, title, "저자")
        Db.get(app).tx {
            insertOrThrow("finish", null, Db.values("book_id" to b.id, "day" to day.toEpochDay(), "at" to at, "stars" to halves, "uid" to "u$title$at"))
        }
        BookShelf.clearCaches()
        return b.id
    }

    @Test fun `카테고리로 거르고, 직접 넣은 읽는 중인 책도 꽂는다`() {
        val today = LocalDate.now()
        val old = finish("지난해", today.minusYears(1), 5)
        finish("완독", today, 2, halves = 9)
        BookShelf.add(app, "읽는 중", "저자")
        fun titles(filter: StatsFilter = StatsFilter.of(app)) = Bookcase.books(app, filter, false).map { it.book.title }
        assertEquals(listOf("완독", "읽는 중", "지난해"), titles().sorted())
        val cat = Categories.add(app, "소설")!!
        Categories.assign(app, old, setOf(cat.id))
        assertEquals(listOf("지난해"), titles(StatsFilter.of(app, setOf(cat.id))))
        assertEquals(listOf("완독", "읽는 중"), titles(StatsFilter.of(app, setOf(Categories.NONE))).sorted())
        assertEquals(9, Bookcase.books(app, StatsFilter.of(app), true).first { it.book.title == "완독" }.halves)
    }

    @Test fun `읽는 중인 책과 읽다가 뺀 책도 꽂고, 지운 책·숨긴 책은 뺀다`() {
        val today = LocalDate.of(2026, 12, 27)
        fun rec(id: String, day: LocalDate, state: BookRecord.State, min: Int = 30, hidden: Boolean = false, home: Boolean = false, done: LocalDate? = null) =
            BookRecord(ShelfBook(id, id, "저자", null, 0, homeHidden = home), state, hidden,
                listOfNotNull(done?.let { BookShelf.Finish(1, it, null, null, null) }), mapOf(day to min * 60_000L))
        val reading = BookRecord.State.READING
        val past = BookRecord.State.PAST
        val all = listOf(
            rec("지난해 그만둔 책", today.minusYears(1), past), rec("그만둔 책", today.minusDays(9), past),
            rec("완독", today.minusDays(5), past, done = today.minusDays(5)), rec("읽는 중", today, reading, done = today.minusYears(1)),
            rec("잠깐 연 책", today, reading, min = 2), rec("지운 책", today, past, hidden = true), rec("숨긴 책", today, reading, home = true),
        )
        // 지난해 완독하고 올해 다시 읽는 책은 두 해에 있어도 한 번만
        fun ids(year: Boolean) = Bookcase.pick(all, year, today).map { it.book.id }
        assertEquals(listOf("읽는 중", "완독", "그만둔 책"), ids(true))
        assertEquals(listOf("읽는 중", "완독", "그만둔 책", "지난해 그만둔 책"), ids(false))
    }

    @Test fun `기간과 카테고리를 저장한다`() {
        val m = mapOf("bookcase" to WidgetStyle(caseYear = true, caseCats = setOf(3, Categories.NONE)), "bookcase2" to WidgetStyle(caseCats = setOf(12), caseDepth = false, caseShelves = 3),
            "stack" to WidgetStyle(caseDrawn = true))
        assertEquals("bookcase:zy,zm-1.3;bookcase2:zx,zn3,zm12;stack:zd", WidgetStyles.format(m))
        assertEquals(m, WidgetStyles.parse(WidgetStyles.format(m)))
    }

    private fun widget(n: Int, wDp: Int, hDp: Int, style: WidgetStyle = WidgetStyle(), kind: HomeWidget = HomeWidget.BOOKCASE) =
        widget(List(n) { CaseBook(ShelfBook("$it", "책 제목 $it", "저자", null, 0), 0, false, null) }, wDp, hDp, style, kind)

    private fun widget(list: List<CaseBook>, wDp: Int, hDp: Int, style: WidgetStyle, kind: HomeWidget) = BookcaseWidget(app, kind, style, false).apply {
        books = list
        val w = context.dp(wDp)
        val h = context.dp(hDp)
        measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        layout(0, 0, w, h)
        picture(this)
    }

    private fun picture(v: View): Bitmap = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }

    @Test fun `책이 많으면 쪽으로 나누고 끝에서 멈춘다, 작은 칸에서도 그린다`() {
        val v = widget(60, 532, 200)
        assertTrue(v.pageCount > 1)
        v.prev()
        assertEquals(0, v.page)
        repeat(100) { v.next() }
        assertEquals(v.pageCount - 1, v.page)
        // 모든 책이 어느 쪽엔가 있다
        assertTrue(v.shownFirst().first.isNotEmpty())
        assertEquals(60, v.shownFirst().let { it.first.size + it.second.size })
        assertEquals(1, widget(3, 532, 200).pageCount)
        for ((w, h) in listOf(40 to 40, 60 to 400, 532 to 60, 532 to 700)) widget(30, w, h)
        widget(0, 300, 200)
    }

    @Test fun `책 탑은 오래된 책부터 채우고, 새로 쌓는 탑이 첫째`() {
        // 0 이 가장 최근 책. 세 권씩 차고, 최근 두 권이 새 탑
        assertEquals(listOf(0..1, 2..4, 5..7), Bookcase.towers(List(8) { slot() }, 30).map { it.books })
        assertEquals(listOf(0..2, 3..5), Bookcase.towers(List(6) { slot() }, 30).map { it.books })
        assertEquals(listOf(0..0), Bookcase.towers(List(1) { slot(50) }, 30).map { it.books })
        assertTrue(Bookcase.towers(emptyList(), 30).isEmpty())
    }

    @Test fun `책 탑은 넓으면 탑을 나란히 세우고, 넘치면 쪽으로 나누며, 첫 쪽에 최근 책`() {
        fun stack(n: Int, w: Int, h: Int, st: WidgetStyle = WidgetStyle()) = widget(n, w, h, st, HomeWidget.STACK)
        val narrow = stack(60, 190, 400)
        val wide = stack(60, 532, 400)
        assertTrue(narrow.pageCount > wide.pageCount)
        assertEquals(1, stack(3, 190, 400).pageCount)
        // 첫 쪽은 최근 책부터 빠짐없이, 마지막 쪽까지 가면 멈춘다
        val first = narrow.shownFirst().first.map { it.id }
        assertEquals(List(first.size) { "$it" }, first)
        repeat(100) { narrow.next() }
        assertEquals(narrow.pageCount - 1, narrow.page)
        assertTrue("59" in narrow.shownFirst().first.map { it.id })
        // 고른 단 수는 책장만 쓴다
        assertEquals(narrow.pageCount, stack(60, 190, 400, WidgetStyle(caseShelves = 1)).pageCount)
        for ((w, h) in listOf(50 to 50, 60 to 400, 532 to 60, 532 to 700)) for (d in listOf(true, false)) stack(30, w, h, WidgetStyle(caseDrawn = d, caseDepth = d))
        stack(0, 190, 300)
    }

    @Test fun `낮은 책 탑의 두꺼운 책은 놓을 자리까지만 두껍다`() {
        val thick = listOf(CaseBook(ShelfBook("a", "두꺼운 책", "저자", null, 0), 0, false, Spines.Size(0, 0, 225, 900, 45)))
        for ((w, h) in listOf(532 to 60, 330 to 56)) {
            val b = picture(widget(thick, w, h, WidgetStyle(title = false, caseDepth = false), HomeWidget.STACK))
            // 제목이 없으면 위 6dp 뒤가 책 그림이고, 책 위 5dp 는 늘 빈다. 책은 그 아래에 그려져 있다
            fun filled(dp: Int) = (0 until b.width).count { android.graphics.Color.alpha(b.getPixel(it, app.dp(dp))) != 0 }
            assertEquals("$w $h", 0, filled(8))
            assertTrue("$w $h", filled(20) > b.width / 4)
        }
    }

    @Test fun `얇은 책등에 긴 제목을 써도 짧은 제목보다 글자가 커지지 않는다`() {
        // 책 탑의 얇은 책 한 권에 쓴 제목의 높이(px): 제목 자리에서 색이 둘 이상인 줄의 수
        fun height(title: String): Int {
            val thin = listOf(CaseBook(ShelfBook("a", title, "", null, 0), 0, false, Spines.Size(0, 0, 225, 60, 5)))
            val b = picture(widget(thin, 340, 100, WidgetStyle(title = false, caseDrawn = true, caseDepth = false), HomeWidget.STACK))
            return (0 until b.height).count { y -> (b.width / 6 until b.width / 2).map { b.getPixel(it, y) }.distinct().size > 1 }
        }
        val short = height("가나다라마바사")
        val long = height("가나다라마바사".repeat(8))
        assertTrue("$short", short > 3)
        assertTrue("$short → $long", long <= short + 1)
    }

    @Test fun `입체 효과의 명암이 그린 책등의 글자를 덮지 않는다`() {
        // 밝은 책등에 쓴 글자색 그대로인 점의 수
        fun ink(kind: HomeWidget, depth: Boolean): Int {
            val v = widget(12, 300, 700, WidgetStyle(caseDrawn = true, caseDepth = depth), kind)
            assertEquals("모두 한 쪽에", 1, v.pageCount)
            val b = picture(v)
            return IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }.count { it == 0xFF141414.toInt() }
        }
        for (kind in listOf(HomeWidget.BOOKCASE, HomeWidget.STACK)) {
            val flat = ink(kind, false)
            val round = ink(kind, true)
            assertTrue("$kind", flat > 100)
            assertTrue("$kind $flat → $round", round > flat * 0.7)
        }
    }

    @Test fun `그리는 사이 책등 그림이 생겨도 홈이 알려 줄 때까지 그린 책등으로`() {
        val book = ShelfBook("b-new", "새 책", "저자", null, 0)
        val key = Spines.key(book)
        val dir = java.io.File(Storage.of(app).filesDir, "spines").apply { mkdirs() }
        val image = java.io.File(dir, "$key.jpg")
        image.outputStream().use { Bitmap.createBitmap(100, 1200, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it) }
        try {
            // 높이만 아는 책 · 아무것도 모르는 책
            for (spine in listOf(null, Spines.Size(0, 0, 200))) {
                widget(listOf(CaseBook(book, 0, false, spine)), 300, 200, WidgetStyle(), HomeWidget.BOOKCASE)
            }
            assertEquals(Spines.Size(100, 1200, 0), Spines.size(app, key))
        } finally {
            image.delete()
        }
    }
}

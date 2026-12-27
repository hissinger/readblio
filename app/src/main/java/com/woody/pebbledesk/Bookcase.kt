package com.woody.pebbledesk

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.text.TextPaint
import android.text.TextUtils
import android.util.LruCache
import android.view.MotionEvent
import java.time.LocalDate
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tan

/** 책장에 꽂은 책 하나: 마지막 별점(반 개 단위, 없으면 0), 표지 그림이 있는지와 그 그림의 도장([cover], 표지를 바꾸면 다시 그린다), 받은 책등·높이의 크기(없으면 null, 받으면 달라져 다시 그린다) */
data class CaseBook(val book: ShelfBook, val halves: Int, val hasCover: Boolean, val spine: Spines.Size?, val cover: String = "")

/** 책장 위젯의 책 고르기와 꽂기(화면 없이 시험한다, `BookcaseTest`) */
object Bookcase {
    /**
     * 꽂을 수 있는 책: 올해 읽은 책에 보이는 책 그대로([YearBooksActivity.yearRows]. 읽는 중·완독·읽다가 뺀 책, [thisYear] 가 아니면 모든 해의 것을
     * 합쳐 책마다 한 번), 최근에 읽은(완독한) 책부터(2026-12-27 사용자 결정). 지운 책과 홈에서 숨긴 책은 뺀다.
     */
    fun records(context: Context, thisYear: Boolean): List<BookRecord> = pick(BookRecord.all(context), thisYear, LocalDate.now())

    internal fun pick(all: List<BookRecord>, thisYear: Boolean, today: LocalDate): List<BookRecord> {
        val shown = all.filter { !it.hidden && !it.book.homeHidden }
        val years = if (thisYear) listOf(today.year) else YearBooksActivity.years(shown, today)
        return years.flatMap { YearBooksActivity.yearRows(shown, it) }.map { it.record }.distinctBy { it.book.id }
    }

    /** 위젯에 꽂을 책: [records] 가운데 [filter] 에 드는 책 */
    fun books(context: Context, filter: StatsFilter, thisYear: Boolean): List<CaseBook> =
        records(context, thisYear).filter { filter.keepsBook(it.book.id) }.map { r ->
            val halves = r.rounds.lastOrNull { (it.review?.halves ?: 0) > 0 }?.review?.halves ?: 0
            CaseBook(r.book, halves, BookShelf.hasCover(context, r.book.id), Spines.size(context, Spines.key(r.book)), BookShelf.coverStamp(context, r.book.id))
        }

    /** 꽂을 책의 폭(px): 책등 [spineW], 정면 표지 [coverW](세울 수 없으면 0), 별점 [halves] */
    class Slot(val spineW: Int, val coverW: Int, val halves: Int)

    /** 한 칸: 책 순번들과 그 가운데 정면으로 세운 책(없으면 −1) */
    data class Row(val books: IntRange, val front: Int)

    /**
     * 순서대로 폭 [width] 의 칸마다 꽂는다(책 사이 [gap]). 칸마다 정면 표지는 많아야 하나: 그 칸에 꽂힐 책 가운데 별점이 가장 높은 책,
     * 같거나 없으면 앞의 책(최근에 읽은 책). 세우면 그 책이 칸 밖으로 밀려나는 책은 고르지 않는다(2026-12-27 사용자 결정).
     */
    fun rows(slots: List<Slot>, width: Int, gap: Int): List<Row> {
        val out = ArrayList<Row>()
        var at = 0
        // [front] 를 세웠을 때 이 칸의 마지막 책
        fun last(from: Int, front: Int): Int {
            var x = 0
            var i = from
            while (i < slots.size) {
                x += if (i == front) slots[i].coverW else slots[i].spineW
                if (x > width && i > from) break
                x += gap
                i++
            }
            return i - 1
        }
        while (at < slots.size) {
            val plain = last(at, -1)
            val front = (at..plain).filter { slots[it].coverW > 0 }.sortedByDescending { slots[it].halves }.firstOrNull { it <= last(at, it) } ?: -1
            val end = if (front < 0) plain else last(at, front)
            out += Row(at..end, front)
            at = end + 1
        }
        return out
    }

    /** 칸에 꽂는 가장 큰 책의 높이(mm) */
    private const val TALL_MM = 225f

    /** 책 높이(칸에 꽂는 가장 큰 책이 1): 실제 높이 [mm] 대로(2026-12-27 사용자 결정) */
    fun heightRatio(mm: Int): Float = (mm / TALL_MM).coerceIn(0.5f, 1f)

    /** 그린 책등의 두께([heightRatio] 와 같은 잣대): 실제 두께 [thick] mm, 모르면 쪽수로 어림한다(248쪽 13mm · 484쪽 25mm). 아주 두꺼운 책은 60mm 까지 */
    fun thicknessRatio(thick: Int, pages: Int): Float = minOf(60f, if (thick > 0) thick.toFloat() else 1f + pages * 0.05f) / TALL_MM

    /**
     * 책등의 최소 두께(dp): 칸의 책 높이 [bookDp] 가 150dp 이상이면 18dp, 낮으면 높이만큼 줄여 12dp 까지
     * (낮은 책장에서 18dp 그대로면 키만 줄어 책이 뚱뚱해 보인다. 함께 줄이기는 2026-12-27 사용자 결정, 12dp 는 제목이 읽히게 어림한 값)
     */
    fun minSpine(bookDp: Float): Float = (18f * bookDp / 150f).coerceIn(12f, 18f)

    /**
     * 그린 책등의 바탕색: 표지 픽셀 [px] 에서 가장 넓은 색(색상 열두 칸 · 어두운 · 중간 · 밝은 무채색 가운데 가장 많은 칸의 평균).
     * 월 결산([Recap.dominantHue])처럼 눈에 띄는 색을 고르지 않는다: 흰 표지는 책등도 희다.
     */
    fun coverColor(px: IntArray): Int {
        val n = IntArray(15)
        val sum = Array(3) { LongArray(15) }
        val hsv = FloatArray(3)
        for (p in px) {
            Color.colorToHSV(p, hsv)
            val k = when {
                hsv[2] < 0.2f -> 12
                hsv[1] >= 0.2f -> (hsv[0] / 30f).toInt().coerceIn(0, 11)
                hsv[2] < 0.65f -> 13
                else -> 14
            }
            n[k]++
            sum[0][k] += Color.red(p).toLong(); sum[1][k] += Color.green(p).toLong(); sum[2][k] += Color.blue(p).toLong()
        }
        val k = n.indices.maxBy { n[it] }
        val c = maxOf(1, n[k])
        return Color.rgb((sum[0][k] / c).toInt(), (sum[1][k] / c).toInt(), (sum[2][k] / c).toInt())
    }

    /** [bg] 위에서 더 잘 읽히는 글자색: 흰색과 거의 검은색 가운데 대비가 큰 쪽 */
    fun inkOn(bg: Int): Int {
        val l = Color.luminance(bg)
        return if (1.05f / (l + 0.05f) >= (l + 0.05f) / (Color.luminance(DARK_INK) + 0.05f)) Color.WHITE else DARK_INK
    }
    private const val DARK_INK = 0xFF141414.toInt()

    /** 책등에 세워 쌓는 글(한글·한자·가나가 있는 글). 아니면 눕힌다: `Can’t Hurt Me` 의 둥근 따옴표나 줄표는 세울 까닭이 아니다 */
    fun stacks(text: String): Boolean = text.codePoints().anyMatch {
        Character.isIdeographic(it) || when (Character.UnicodeScript.of(it)) {
            Character.UnicodeScript.HANGUL, Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA -> true
            else -> false
        }
    }

    /** 글자 하나씩(두 칸짜리 이모지·한자를 쪼개지 않게) */
    fun letters(text: String): List<String> = ArrayList<String>().apply {
        var i = 0
        while (i < text.length) {
            val n = Character.charCount(text.codePointAt(i))
            add(text.substring(i, i + n))
            i += n
        }
    }

    /** 높이 [h] 에 놓을 칸 수: 책 높이가 [minBook] 이상일 때만 칸을 더한다(칸마다 책 밖에 [extra]) */
    fun shelves(h: Int, minBook: Int, extra: Int): Int = maxOf(1, h / (minBook + extra))
}

/**
 * 책장 위젯(DESIGN.md `책장`): 올해 읽은 책에 보이는 책을 최근 책부터 선반에 꽂는다. 책등은 받아 둔 실제 그림([Spines]), 없으면 제목·저자로 그린다. 칸마다 한 권은 정면 표지.
 * 높이에 따라 칸이 늘고 넘치면 쪽으로(제목 줄 `‹ 1 / 2 ›`·밀기). 책은 원래 색(흑백 테마는 회색)이고 내용 색은 제목 줄에만 쓴다.
 */
@SuppressLint("ClickableViewAccessibility")
class BookcaseWidget(context: Context, kind: HomeWidget, style: WidgetStyle, land: Boolean) : WidgetBox(context, kind, style, land), Paged {
    override val inkLayer get() = false

    /** 꽂을 책. 보이는 것이 같으면 다시 그리지 않는다(읽는 중인 책은 진행률이 늘 바뀌는데 책장에는 보이지 않는다) */
    var books: List<CaseBook> = emptyList()
        set(v) {
            val same = v.map(::look) == field.map(::look)
            field = v
            if (!same) { laidFor = null; invalidate() }
        }

    /** 책장에 보이는 것 */
    private fun look(b: CaseBook) = listOf(b.book.id, b.book.title, b.book.author, b.halves, b.hasCover, b.spine, b.cover)

    /** 쪽을 넘기면(홈이 위젯을 새로 만들어도 보던 쪽을 잇게) */
    var onPage: ((Int) -> Unit)? = null
    /** 쪽 표시 밖을 누르면 */
    var onOpen: (() -> Unit)? = null

    override var page = 0
        private set
    override val pageCount: Int get() = maxOf(1, (rows.size + shelves - 1) / shelves)
    override fun next() = showPage(page + 1)
    override fun prev() = showPage(page - 1)

    /** [p] 쪽으로(아직 배치하지 않았으면 그때 범위에 맞춘다) */
    fun showPage(p: Int) {
        val to = if (laidFor == null) maxOf(0, p) else p.coerceIn(0, pageCount - 1)
        if (to == page) return
        page = to
        onPage?.invoke(to)
        invalidate()
    }

    /** 지금 쪽의 책 / 나머지 책(책등을 받을 순서) */
    fun shownFirst(): Pair<List<ShelfBook>, List<ShelfBook>> {
        val now = pageRows().flatMap { it.books }.toSet()
        return if (now.isEmpty()) books.take(FIRST).map { it.book } to books.drop(FIRST).map { it.book }
        else books.filterIndexed { i, _ -> i in now }.map { it.book } to books.filterIndexed { i, _ -> i !in now }.map { it.book }
    }

    private val color = Palette.current.color
    private val depth = style.caseDepth
    private val tone = Crema.contrastTone(context)
    private val title = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Ui.bold; textSize = context.spf(13f) }
    private val count = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Ui.regular; textSize = context.spf(13f) }
    private val linePaint = Paint()

    private var rows: List<Bookcase.Row> = emptyList()
    private var slots: List<Bookcase.Slot> = emptyList()
    private var shelves = 1
    /** 지금 높이에서 고를 수 있는 가장 많은 단(책 높이 [MIN_BOOK_DP] 이상, 그린 뒤에 안다) */
    var maxShelves = 1
        private set
    private var bookH = 0
    /** 배치한 칸 크기(책이 바뀌면 null) */
    private var laidFor: Pair<Int, Int>? = null
    /** 쪽 표시를 누르는 자리(위젯 안, 쪽이 하나면 빈 자리) */
    private val pageTouch = RectF()

    init {
        var downX = -1f
        var downY = -1f
        setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = e.x; downY = e.y }
                MotionEvent.ACTION_CANCEL -> { downX = -1f; downY = -1f }
            }
            false
        }
        setOnClickListener {
            if (pageTouch.contains(downX, downY)) { if (downX < pageTouch.centerX()) prev() else next() } else onOpen?.invoke()
        }
    }

    private fun px(dp: Float) = Math.round(context.dpf(dp))

    override fun drawContent(canvas: Canvas, w: Int, h: Int) {
        val pad = px(PAD_X_DP)
        val inner = w - 2 * pad
        if (inner <= 0 || h <= 0) return
        val titled = style.titleOf(kind)
        val head = headHeight(titled)
        lay(inner, h - head)
        if (titled) drawHead(canvas, pad.toFloat(), (w - pad).toFloat(), h) else pageTouch.setEmpty()
        if (bookH < px(MIN_DRAW_DP)) return
        val bmp = picture(inner, h - head)
        canvas.drawBitmap(bmp, pad.toFloat(), head.toFloat(), null)
        if (books.isEmpty()) {
            title.color = ink?.ink ?: Ui.GRAY
            val s = TextUtils.ellipsize(context.getString(R.string.bookcase_empty), title, inner.toFloat(), TextUtils.TruncateAt.END).toString()
            canvas.drawText(s, pad + (inner - title.measureText(s)) / 2, head + px(ABOVE_DP) + bookH / 2f, title)
        }
    }

    // 제목 줄: 다른 통계 위젯([StatWidget])과 같은 자리(위 6dp, 글자 아래 8dp 에 구분선 1dp, 내용은 그 아래)
    private fun base() = Math.round(context.dpf(6) - title.ascent())
    private fun lineY() = base() + title.fontMetricsInt.descent + context.dp(8)
    private fun thick() = context.dp(1).coerceAtLeast(1)
    private fun headHeight(titled: Boolean) = when {
        !titled -> px(6f)
        style.showLine(kind) -> lineY() + thick() + px(4f)
        else -> base() + title.fontMetricsInt.descent
    }

    private fun drawHead(canvas: Canvas, left: Float, right: Float, h: Int) {
        val main = ink?.ink ?: Ui.GRAY
        title.color = main
        count.color = main
        WidgetInk.boldText(title, boldPx)
        WidgetInk.boldText(count, boldPx)
        val y = base().toFloat()
        // 오른쪽 끝 `‹   1 / 2   ›`(여러 쪽일 때, 갈 수 없는 쪽 화살표는 흐리게)
        var end = right
        pageTouch.setEmpty()
        if (pageCount > 1) {
            val prev = "‹   "
            val mid = "${page + 1} / $pageCount"
            val next = "   ›"
            val pw = title.measureText(prev) + title.measureText(mid) + title.measureText(next)
            var x = right - pw
            for ((s, on) in listOf(prev to (page > 0), mid to true, next to (page < pageCount - 1))) {
                title.alpha = if (on) 255 else 70
                canvas.drawText(s, x, y, title)
                x += title.measureText(s)
            }
            title.alpha = 255
            end = right - pw - context.dpf(16)
            // 누르는 자리는 글자보다 넓게(제목 줄 위아래 전체와 왼쪽 24dp)
            pageTouch.set(paddingLeft + right - pw - context.dpf(24), 0f, width.toFloat(), paddingTop + lineY() + context.dpf(8))
        }
        val name = context.getString(kind.label)
        val n = if (books.isEmpty()) "" else context.getString(R.string.year_books_count, books.size)
        val gap = context.dpf(10)
        val nw = if (n.isEmpty()) 0f else gap + count.measureText(n)
        val s = TextUtils.ellipsize(name, title, maxOf(0f, end - left - nw), TextUtils.TruncateAt.END).toString()
        canvas.drawText(s, left, y, title)
        if (n.isNotEmpty() && left + title.measureText(s) + nw <= end) canvas.drawText(n, left + title.measureText(s) + gap, y, count)
        if (style.showLine(kind)) {
            linePaint.color = ink?.ink ?: Ui.BLACK
            canvas.drawRect(left, lineY().toFloat(), right, (lineY() + thick()).toFloat(), linePaint)
        }
    }

    /** 칸 수·책 높이와 칸마다 꽂을 책을 정한다 */
    private fun lay(w: Int, h: Int) {
        if (laidFor == w to h) return
        val extra = px(ABOVE_DP) + px(BOARD_DP) + px(BELOW_DP)
        maxShelves = Bookcase.shelves(h, px(MIN_BOOK_DP), extra)
        shelves = if (style.caseShelves > 0) minOf(style.caseShelves, maxShelves) else Bookcase.shelves(h, px(ROW_BOOK_DP), extra)
        bookH = maxOf(0, h / shelves - extra)
        val room = w - 2 * px(SIDE_DP)
        val fronts = bookH >= px(FRONT_MIN_DP)
        slots = if (bookH <= 0) emptyList() else books.map { b ->
            val (sw, _) = spineSize(b)
            Bookcase.Slot(sw, if (fronts && b.hasCover) coverWidth(b).takeIf { it <= room / 3 } ?: 0 else 0, b.halves)
        }
        rows = Bookcase.rows(slots, room, px(GAP_DP))
        laidFor = w to h
        val p = page.coerceIn(0, pageCount - 1)
        if (p != page) { page = p; onPage?.invoke(p) }
    }

    private fun pageRows() = rows.drop(page * shelves).take(shelves)

    /** 책등의 폭·높이(px): 그림은 실제 비율, 폭은 [Bookcase.minSpine] 이상(2026-12-27 사용자 결정). 모르는 값은 다른 책과 비슷하게(책마다 정해진 값) */
    private fun spineSize(b: CaseBook): Pair<Int, Int> {
        val s = b.spine
        val seed = seed(b.book)
        val h = (bookH * (if (s != null && s.mm > 0) Bookcase.heightRatio(s.mm) else 0.87f + seed / 20 % 50 / 50f * 0.12f)).toInt()
        val w = when {
            s?.hasImage == true -> s.w.toFloat() / s.h * h
            s != null && (s.thick > 0 || s.pages > 0) -> Bookcase.thicknessRatio(s.thick, s.pages) * bookH
            else -> (0.07f + seed % 20 / 20f * 0.045f) * bookH
        }
        return maxOf(px(Bookcase.minSpine(bookH / context.dpf(1))), Math.round(w)) to h
    }

    private fun seed(book: ShelfBook) = (book.title + "|" + book.author).hashCode() and 0x7FFFFFFF

    private fun coverHeight() = Math.round(bookH * 0.955f)
    private fun coverWidth(b: CaseBook): Int {
        val (cw, ch) = BookShelf.coverSize(context, b.book.id) ?: return 0
        // 정사각 표지도 있고 잘못 잘린 표지도 있어 너무 넓거나 좁은 것은 세우지 않는다
        val ratio = cw.toFloat() / ch
        return if (ratio !in 0.5f..1.05f) 0 else Math.round(coverHeight() * ratio) + px(PAGES_DP)
    }

    // ── 그리기. 색은 모두 화면에 보일 색으로 정하고 크레마 화면 대비만큼 미리 밝힌다([Crema.undoContrast]) ──

    private fun toned(v: Int) = Math.round(255 * (v / 255f).pow(tone))
    private fun shade(c: Int) = Color.rgb(toned(Color.red(c)), toned(Color.green(c)), toned(Color.blue(c)))
    /** 흰 바탕에 진하기 [a] 로 보일 그늘의 투명도(검정을 이만큼) */
    private fun dark(a: Float) = Color.argb(Math.round(255 * (1 - (1 - a).pow(tone))), 0, 0, 0)

    /** 지금 쪽의 책장 그림. 책·크기·쪽이 같으면 만들어 둔 것(홈의 다른 위젯이 바뀌어 새로 만들어져도) */
    private fun picture(w: Int, h: Int): Bitmap {
        val shown = pageRows()
        val align = style.alignOf(kind)
        val key = listOf(w, h, shelves, color, depth, tone, align, HomePrefs(context).appFont, shown.map { r -> r.books.map { i -> listOf(look(books[i]), i == r.front) } }).toString()
        pictures.get(key)?.let { return it }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val rowH = h / shelves
        for (r in 0 until shelves) {
            val floor = r * rowH + px(ABOVE_DP) + bookH
            drawShelf(c, w, floor, shown.getOrNull(r), align, last = page * shelves + r == rows.lastIndex)
        }
        pictures.put(key, out)
        return out
    }

    private class Placed(val bmp: Bitmap, val x: Float, val lean: Float)

    /** 한 칸: 선반 윗면 → 책 그늘 → 책 → 선반 앞면과 밑 그늘. [floor] 는 책이 서는 y */
    private fun drawShelf(c: Canvas, w: Int, floor: Int, row: Bookcase.Row?, align: Int, last: Boolean) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val surface = if (color) 0xFFE9E3D8.toInt() else 0xFFECECEC.toInt()
        val face = if (color) 0xFFFAF7F0.toInt() else Color.WHITE
        val edge = if (color) 0xFF968A78.toInt() else 0xFF555555.toInt()
        val thin = maxOf(1, px(0.6f)).toFloat()
        val lip = floor + px(1.6f).toFloat()
        val top = floor - px(7f).toFloat()
        c.drawRect(0f, top, w.toFloat(), lip, p.apply { this.color = shade(surface) })
        c.drawRect(0f, top, w.toFloat(), top + thin, p.apply { this.color = shade(if (this@BookcaseWidget.color) 0xFFD4CCBE.toInt() else 0xFFBBBBBB.toInt()) })

        val placed = place(row, w, align, last)
        c.save()
        c.clipRect(0f, 0f, w.toFloat(), lip)
        val blur = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = dark(if (this@BookcaseWidget.color) 0.32f else 0.42f)
            maskFilter = BlurMaskFilter(context.dpf(3), BlurMaskFilter.Blur.NORMAL)
        }
        val dx = context.dpf(3)
        val dy = context.dpf(2)
        if (depth) for (b in placed) {
            c.save()
            c.rotate(-b.lean, b.x, floor.toFloat())
            c.drawRect(b.x + dx, floor - b.bmp.height + dy, b.x + b.bmp.width + dx, floor + dy, blur)
            c.restore()
        }
        // 책이 선반에 닿는 자리의 진한 선(기댄 책은 모서리만 닿아 긋지 않는다)
        p.color = dark(0.75f)
        if (depth) for (b in placed) if (b.lean == 0f) c.drawRect(b.x + thin, floor - thin, b.x + b.bmp.width - thin, floor + thin, p)
        c.restore()
        val smooth = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        for (b in placed) {
            c.save()
            c.rotate(-b.lean, b.x, floor.toFloat())
            c.drawBitmap(b.bmp, b.x, (floor - b.bmp.height).toFloat(), if (b.lean == 0f) null else smooth)
            c.restore()
        }

        val bottom = floor + px(BOARD_DP).toFloat()
        c.drawRect(0f, lip, w.toFloat(), bottom, p.apply { this.color = shade(face) })
        c.drawRect(0f, lip, w.toFloat(), lip + thin, p.apply { this.color = shade(edge) })
        c.drawRect(0f, bottom - thin, w.toFloat(), bottom, p)
        // 밑 그늘(위에서 아래로 옅어진다)
        val under = px(BELOW_DP)
        if (depth) for (i in 0 until under) {
            p.color = dark((if (color) 0.27f else 0.43f) * (1 - i / under.toFloat()).pow(1.5f))
            c.drawRect(0f, bottom + i, w.toFloat(), bottom + i + 1, p)
        }
    }

    /** 칸의 책 그림과 자리: 정렬대로, 마지막 칸에 자리가 남으면 맨 끝 책은 옆 책에 기댄다 */
    private fun place(row: Bookcase.Row?, w: Int, align: Int, last: Boolean): List<Placed> {
        row ?: return emptyList()
        val side = px(SIDE_DP)
        val gap = px(GAP_DP)
        val list = row.books.map { i -> if (i == row.front) cover(books[i], slots[i].coverW) ?: spine(books[i]) else spine(books[i]) }
        val used = list.sumOf { it.width } + gap * (list.size - 1)
        val lean = last && list.size > 1 && row.front != row.books.last && w - 2 * side - used > bookH * 0.35f
        var x = WidgetStyle.startX(align, used + if (lean) bookH * 0.16f else 0f, side.toFloat(), (w - side).toFloat())
        val out = ArrayList<Placed>()
        list.forEachIndexed { k, b ->
            if (lean && k == list.lastIndex) {
                // 왼쪽 위 모서리가 옆 책에 닿게(옆 책이 낮으면 그 위 모서리에)
                val a = Math.toRadians(LEAN_DEG.toDouble())
                val prev = list[k - 1].height
                val off = if (prev >= b.height * cos(a)) b.height * sin(a) else prev * tan(a)
                out += Placed(b, x - gap + off.toFloat(), LEAN_DEG)
            } else out += Placed(b, x, 0f)
            x += b.width + gap
        }
        return out
    }

    /** 책등 그림: 실제 책등(얇으면 [MAX_STRETCH] 배까지 넓히고 모자란 폭은 가장자리 색으로)이나 그린 책등에 둥근 명암 */
    private fun spine(b: CaseBook): Bitmap {
        val (w, h) = spineSize(b)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        // 위젯이 책등을 아는 책만(뒤에서 방금 받은 그림은 홈이 알려 준 뒤에)
        val image = b.spine?.takeIf { it.hasImage }
        val src = image?.let { Spines.load(context, Spines.key(b.book), it, h) }
        if (image == null || src == null) drawSpine(c, b, w, h)
        else {
            val natural = image.w.toFloat() / image.h * h
            val iw = Math.round(minOf(w.toFloat(), natural * MAX_STRETCH))
            val x = (w - iw) / 2
            val paint = paint()
            if (iw < w) {
                // 가장자리 몇 줄의 색을 세로로 뭉개 옆을 채운다(무늬가 줄로 번지지 않게)
                val edge = maxOf(1, src.width / 10)
                for ((from, to) in listOf(Rect(0, 0, edge, src.height) to Rect(0, 0, x + 1, h), Rect(src.width - edge, 0, src.width, src.height) to Rect(x + iw - 1, 0, w, h))) {
                    val strip = Bitmap.createBitmap(src, from.left, 0, from.width(), src.height)
                    val soft = Bitmap.createScaledBitmap(strip, 1, 24, true)
                    c.drawBitmap(soft, null, to, paint)
                }
            }
            c.drawBitmap(src, null, Rect(x, 0, x + iw, h), paint)
            src.recycle()
        }
        if (!depth) return finish(out, c)
        // 둥근 책등: 빛은 왼쪽 위, 오른쪽으로 갈수록 그늘
        val k = if (color) 1f else 1.15f
        across(c, w, h, 0, k, floatArrayOf(0f, .06f, .16f, .4f, .62f, .82f, .94f, 1f), floatArrayOf(.38f, .2f, .03f, 0f, .06f, .22f, .42f, .6f))
        across(c, w, h, 255, k, floatArrayOf(0f, .1f, .2f, .3f, .46f, 1f), floatArrayOf(0f, .1f, .42f, .26f, 0f, 0f))
        return finish(out, c)
    }

    /** 정면 표지: 왼쪽 접히는 홈, 오른쪽 책배(종이 두께). 읽지 못하면 null */
    private fun cover(b: CaseBook, w: Int): Bitmap? {
        val h = coverHeight()
        val pages = px(PAGES_DP)
        val cw = w - pages
        val src = BookShelf.shareCover(context, b.book, cw, gray = !color) ?: return null
        val face = Bitmap.createBitmap(cw, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(face)
        c.drawBitmap(src, null, Rect(0, 0, cw, h), paint())
        val g = 0.045f
        // 납작하게면 접히는 홈은 가는 선 하나로
        if (!depth) c.drawRect(cw * g, 0f, cw * g + context.dpf(0.7f), h.toFloat(), Paint().apply { this.color = Color.argb(110, 0, 0, 0) })
        else across(c, cw, h, 0, 1f, floatArrayOf(0f, g, g + .003f, g + .02f, g + .03f, .96f, 1f), floatArrayOf(.3f, 0f, .55f, .2f, 0f, 0f, .32f))
        if (depth) across(c, cw, h, 255, 1f, floatArrayOf(0f, .008f, .02f, g - .015f, g - .005f, g, g + .03f, g + .04f, g + .06f, 1f), floatArrayOf(0f, .4f, 0f, 0f, .38f, 0f, 0f, .28f, 0f, 0f))
        val book = finish(face, c)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val oc = Canvas(out)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val r = context.dpf(1.6f)
        val back = RectF(cw - 2 * r, context.dpf(2), w.toFloat(), h - context.dpf(1.5f))
        oc.drawRoundRect(back, r, r, p.apply { this.color = shade(0xFF464646.toInt()) })
        val line = context.dpf(0.6f)
        back.inset(line, line)
        oc.drawRoundRect(back, r, r, p.apply { this.color = shade(if (this@BookcaseWidget.color) 0xFFEEE8DA.toInt() else 0xFFECECEC.toInt()) })
        val mid = cw + (pages - line) / 2
        oc.drawRect(mid, back.top + r, mid + line, back.bottom - r, p.apply { this.color = shade(0xFF969696.toInt()) })
        oc.drawBitmap(book, 0f, 0f, null)
        return out
    }

    private fun paint() = if (color) Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG) else Ui.grayPaint()

    /** 가로로 바뀌는 명암: 자리 [at] 마다 [v](검정 0 · 흰색 255)를 [alpha] 만큼 */
    private fun across(c: Canvas, w: Int, h: Int, v: Int, k: Float, at: FloatArray, alpha: FloatArray) {
        val colors = IntArray(alpha.size) { Color.argb(Math.round(255 * minOf(1f, alpha[it] * k)), v, v, v) }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { shader = LinearGradient(0f, 0f, w.toFloat(), 0f, colors, at, Shader.TileMode.CLAMP) })
    }

    /** 위 모서리 빛 · 아래 그늘, 화면 대비 보정, 둥근 모서리와 바깥선 */
    private fun finish(bmp: Bitmap, c: Canvas): Bitmap {
        val w = bmp.width.toFloat()
        val h = bmp.height.toFloat()
        fun down(from: Float, to: Float, v: Int, a: Float) {
            val col = Color.argb(Math.round(255 * a), v, v, v)
            c.drawRect(0f, minOf(from, to), w, maxOf(from, to), Paint().apply { shader = LinearGradient(0f, from, 0f, to, col, col and 0xFFFFFF, Shader.TileMode.CLAMP) })
        }
        if (depth) {
            down(context.dpf(0.5f), context.dpf(2.6f), 255, 0.55f)
            down(h, h - context.dpf(3.2f), 0, 0.5f)
        }
        val r = context.dpf(2.1f)
        val line = context.dpf(0.7f)
        val box = RectF(line / 2, line / 2, w - line / 2, h - line / 2)
        c.drawRoundRect(box, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.STROKE; strokeWidth = line; this.color = Color.argb(if (this@BookcaseWidget.color) 150 else 205, 20, 20, 20)
        })
        Crema.undoContrast(bmp, tone)
        val out = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
        Canvas(out).drawRoundRect(0f, 0f, w, h, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) })
        return out
    }

    /** 그린 책등: 표지에서 가장 넓은 색(표지가 없으면 책마다 정해진 색) 바탕에 위아래 띠, 제목과 저자(한글·한자는 세워 쌓고, 로마자는 오른쪽으로 눕힌다) */
    private fun drawSpine(c: Canvas, b: CaseBook, w: Int, h: Int) {
        val book = b.book
        val bg = (coverColor(b) ?: COLORS[seed(book) / 7 % COLORS.size]).let { if (color) it else WidgetStyle.gray(WidgetStyle.grayPct(it)) }
        val inkColor = Bookcase.inkOn(bg)
        c.drawColor(bg)
        val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { this.color = inkColor }
        for (y in floatArrayOf(h * 0.03f, h * 0.965f)) c.drawRect(0f, y, w.toFloat(), y + maxOf(1f, h * 0.005f), p)
        p.typeface = Ui.bold
        val name = book.title.substringBefore(':').ifBlank { book.title }.trim()
        column(c, name, p, w, h * 0.07f, h * (if (book.author.isBlank()) 0.93f else 0.64f), minOf(w * 0.62f, h * 0.08f), h * 0.034f, end = false)
        p.typeface = Ui.regular
        column(c, book.author.split(',', '/').first().trim(), p, w, h * 0.68f, h * 0.94f, minOf(w * 0.42f, h * 0.045f), h * 0.026f, end = true)
    }

    private fun coverColor(b: CaseBook): Int? {
        val src = (if (b.hasCover) BookShelf.shareCover(context, b.book, 24, gray = false) else null) ?: return null
        val px = IntArray(src.width * src.height)
        src.getPixels(px, 0, src.width, 0, 0, src.width, src.height)
        return Bookcase.coverColor(px)
    }

    /** [top]~[bottom] 에 글자를 세로로: [max] 부터 줄이고 [min] 에도 들지 않으면 끝을 `…`. [end] 면 아래에 붙인다 */
    private fun column(c: Canvas, text: String, p: TextPaint, w: Int, top: Float, bottom: Float, max: Float, min: Float, end: Boolean) {
        if (text.isEmpty()) return
        val room = bottom - top
        if (!Bookcase.stacks(text)) {
            p.textSize = max
            val wide = p.measureText(text)
            if (wide > room) p.textSize = maxOf(min, max * room / wide)
            val s = TextUtils.ellipsize(text, p, room, TextUtils.TruncateAt.END).toString()
            c.save()
            c.translate(w / 2f, if (end) bottom - p.measureText(s) else top)
            c.rotate(90f)
            c.drawText(s, 0f, -(p.ascent() + p.descent()) / 2, p)
            c.restore()
            return
        }
        fun step(ch: String, size: Float) = if (ch == " ") size * 0.4f else size * 1.1f
        var s = Bookcase.letters(text)
        val unit = s.sumOf { step(it, 1f).toDouble() }.toFloat()
        val size = (room / unit).coerceIn(min, maxOf(min, max))
        if (unit * size > room) {
            while (s.isNotEmpty() && s.sumOf { step(it, size).toDouble() } + step("…", size) > room) s = s.dropLast(1)
            s = s.dropLastWhile { it == " " } + "…"
        }
        p.textSize = size
        val fm = p.fontMetrics
        var y = if (end) bottom - s.sumOf { step(it, size).toDouble() }.toFloat() else top
        for (ch in s) {
            val sh = step(ch, size)
            if (ch == "…") { c.save(); c.rotate(90f, w / 2f, y + sh / 2) }
            c.drawText(ch, (w - p.measureText(ch)) / 2, y + sh / 2 - (fm.ascent + fm.descent) / 2, p)
            if (ch == "…") c.restore()
            y += sh
        }
    }

    companion object {
        /** 단을 둘 이상 고를 때의 최소 책 높이(2026-12-27 사용자 결정. 1단은 위젯 높이대로) */
        private const val MIN_BOOK_DP = 100f
        /** `자동` 이 칸을 더할 때의 최소 책 높이, 정면 표지를 세우는 최소 책 높이, 이보다 낮으면 책을 그리지 않는다 */
        private const val ROW_BOOK_DP = 150f
        private const val FRONT_MIN_DP = 110f
        private const val MIN_DRAW_DP = 24f
        /** 책 위 · 선반 두께 · 선반 밑 그늘, 칸 양 끝, 책 사이, 정면 표지의 책배 */
        private const val ABOVE_DP = 5f
        private const val BOARD_DP = 9f
        private const val BELOW_DP = 6f
        private const val SIDE_DP = 8f
        private const val GAP_DP = 1.6f
        private const val PAGES_DP = 3.6f
        private const val PAD_X_DP = 8f
        private const val LEAN_DEG = 8f
        /** 얇은 책등을 옆으로 늘리는 한도(더 늘리면 글자가 납작해진다) */
        private const val MAX_STRETCH = 1.35f
        /** 배치하기 전에 책등을 먼저 받을 책 수 */
        private const val FIRST = 40
        /** 표지가 없는 책의 그린 책등 바탕색 */
        private val COLORS = intArrayOf(
            0xFF2F4858.toInt(), 0xFFB5533C.toInt(), 0xFFE4D9C0.toInt(), 0xFF5B7553.toInt(), 0xFF7A4E6D.toInt(), 0xFFD9A441.toInt(),
            0xFF3E6A8A.toInt(), 0xFF8C2F39.toInt(), 0xFFC9D3CF.toInt(), 0xFF1F1F24.toInt(), 0xFFA98467.toInt(), 0xFFF1EDE4.toInt(),
        )
        /** 만든 책장 그림(쪽을 앞뒤로 넘기거나 홈이 위젯을 새로 만들 때 다시 그리지 않게, 앱 메모리의 1/16 까지) */
        private val pictures = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 16).toInt()) {
            override fun sizeOf(key: String, value: Bitmap) = value.byteCount
        }
    }
}

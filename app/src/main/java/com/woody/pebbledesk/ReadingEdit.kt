package com.woody.pebbledesk

import android.app.Activity
import android.content.Context
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/*
 * 독서 기록 달력·그래프의 날을 눌러 그날 읽은 시간을 고친다(잠든 사이 넘치게 잡힌 시간 줄이기, 종이책 시간 넣기).
 * 원래 기록은 그대로 두고 고친 값만 따로 둔다([ReadingLog.setEdit], DB `reading_edit`). 오늘은 사용 기록으로 계속 다시 세므로 보기만 한다.
 */

/**
 * 그날 메뉴: 머리 `10월 2일 (목)` / `4시간 0분` · 안내, 줄마다 책(책을 모르면 `책 모름` 과 앱 이름)과 시간(고쳤으면 아래 `고침 · 원래 3시간 40분`,
 * 원래 없던 책은 `직접 넣음`), 맨 아래 `+ 책 추가`. 줄을 누르면 시간 고치기([editReadingTime]), 닫히면 이 메뉴로 돌아온다. 고치면 [onChange].
 * 1분 미만 줄(이북 앱·책을 몇 초 연 것)도 고칠 수 있게 보이고 시간은 `0.3분`([dayDuration]).
 * 오늘은 책별 시간만 보인다(고치지 않는다). 거르기(카테고리)와 상관없이 그날의 모든 책.
 */
fun Context.showReadingDay(day: LocalDate, onChange: () -> Unit) {
    val today = LocalDate.now()
    val date = day.format(DateTimeFormatter.ofPattern(getString(R.string.day_fmt), resources.configuration.locales[0]))
    if (day >= today) {
        showTodayReading(date)
        return
    }
    val entries = ReadingLog.dayEntries(this, day)
    val books = knownBooks()
    val total = entries.sumOf { it.ms }
    val sheet = Sheet(this).header(date, if (entries.isEmpty()) getString(R.string.day_no_record) else "${duration(total)}\n${getString(R.string.day_edit_hint)}")
    entries.forEach { e ->
        val label = entryLabel(e, books)
        sheet.item(label, right = dayDuration(e.ms), sub = entrySub(e)) {
            editReadingTime(day, date, e, label, entries.filter { it !== e }.sumOf { it.ms }, onChange)
        }
    }
    sheet.item(getString(R.string.day_add_book), bold = true) { pickReadingBook(day, date, entries, onChange) }
    sheet.show()
}

/** 오늘을 눌렀을 때: 책별 시간(누르지 않는 줄)과 `오늘 시간은 내일 고칠 수 있습니다` */
private fun Context.showTodayReading(date: String) {
    val keys = ReadingLog.days(this, ReadingLog.readerPackages(this))?.get(LocalDate.now()).orEmpty()
    val books = knownBooks()
    val rows = keys.entries.groupBy { (k, _) -> if (k.book.isNotEmpty()) k.book to "" else "" to k.pkg }
        .map { (key, list) ->
            val top = list.maxByOrNull { it.value }!!.key
            ReadingLog.DayEntry(key.first, key.second, if (key.first.isEmpty()) top.title else "", 0, list.sumOf { it.value }, false)
        }.filter { it.ms >= 60_000 }.sortedByDescending { it.ms }
    val sheet = Sheet(this).header(getString(R.string.day_today, date), "${duration(rows.sumOf { it.ms })}\n${getString(R.string.day_today_note)}")
    rows.forEach { sheet.info(entryLabel(it, books), duration(it.ms)) }
    sheet.show()
}

/** 그날 메뉴의 줄 시간: 1분 미만은 `0.3분`(0.1분 단위 버림, 몇 초여도 0.1분), 그 밖은 [duration] */
internal fun Context.dayDuration(ms: Long): String =
    if (ms in 1 until 60_000) getString(R.string.dur_m_tenth, "0.${maxOf(1, ms / 6_000)}") else duration(ms)

/** 읽고 있는 책·나간 책(id → 책) */
private fun Context.knownBooks(): Map<String, ShelfBook> =
    BookShelf.history(this).associate { it.book.id to it.book } + BookShelf.list(this).associateBy { it.id }

/** 줄 이름: 책 제목, 책을 모르면 편 책 제목(목록에 없던 책) 또는 `책 모름` */
private fun Context.entryLabel(e: ReadingLog.DayEntry, books: Map<String, ShelfBook>): String =
    books[e.book]?.title ?: e.title.ifEmpty { getString(R.string.day_unknown_book) }

/** 줄 설명: 책을 모르면 앱 이름, 고쳤으면 `고침 · 원래 3시간 40분`(원래 없던 책은 `직접 넣음`) */
private fun Context.entrySub(e: ReadingLog.DayEntry): String? = listOfNotNull(
    if (e.book.isEmpty()) AppStore.readerLabel(this, e.pkg) ?: e.pkg else null,
    when {
        !e.edited -> null
        e.original == 0L -> getString(R.string.day_manual)
        else -> getString(R.string.day_edited, dayDuration(e.original))
    },
).joinToString(" · ").ifEmpty { null }

/**
 * 시간 고치기: 머리 책 이름 / `10월 2일 (목) · 원래 3시간 40분`, 가운데 `‹ 0 시간 ›  ‹ 40 분 ›`(분은 5분씩, 그날 모두 합쳐 24시간까지), `삭제`(0분으로)·
 * `원래대로`(고친 것을 지움, 고쳤을 때만), 맨 아래 `취소` / `저장`. 닫히면 그날 메뉴로 돌아간다.
 */
private fun Context.editReadingTime(day: LocalDate, date: String, e: ReadingLog.DayEntry, label: String, others: Long, onChange: () -> Unit) {
    val cap = maxOf(DAY_MS - others, e.ms)
    var minutes = (e.ms / 60_000).toInt()
    fun save(ms: Long) {
        if (ReadingLog.setEdit(this, day, e.book, e.pkg, ms, e.original)) onChange()
    }
    val picker = TimePicker(this, minutes, (cap / 60_000).toInt()) { minutes = it }
    val sub = if (e.original > 0) getString(R.string.day_original, date, dayDuration(e.original)) else date
    val sheet = Sheet(this).header(label, sub).note(picker)
    if (e.ms > 0) sheet.item(getString(R.string.day_delete)) { save(0) }
    if (e.edited && e.original > 0) sheet.item(getString(R.string.day_restore)) { save(e.original) }
    sheet.footer(getString(R.string.cancel)) {}
        .done(getString(R.string.save)) { if (minutes.toLong() != e.ms / 60_000) save(minutes * 60_000L) }
        .onDismiss { if (alive()) showReadingDay(day, onChange) }
        .show()
}

/**
 * `+ 책 추가`: 그날 줄이 없는 읽고 있는 책·나간 책(지운 책은 빼고) 중에서 고르거나 `+ 새 책` 으로 제목·저자만 적어 넣고(종이책, [BookShelf.add])
 * 그 책의 시간을 넣는다([editReadingTime]). 닫히면 그날 메뉴로.
 */
private fun Context.pickReadingBook(day: LocalDate, date: String, entries: List<ReadingLog.DayEntry>, onChange: () -> Unit) {
    val have = entries.mapTo(HashSet()) { it.book }
    val others = entries.sumOf { it.ms }
    val shelf = BookShelf.list(this)
    val past = BookShelf.history(this).asReversed().filter { !it.hidden && !it.timeDropped }.map { it.book }
    val books = (shelf + past).distinctBy { it.id }.filter { it.id !in have }
    var leaving = false
    fun add(book: ShelfBook) {
        leaving = true
        editReadingTime(day, date, ReadingLog.DayEntry(book.id, "", "", 0, 0, false), book.title, others, onChange)
    }
    val sheet = Sheet(this).header(getString(R.string.day_pick_book), getString(R.string.day_pick_sub, date))
    books.forEach { b ->
        val app = if (b.manual) getString(R.string.day_manual_book) else b.app?.substringBefore('/')?.let { AppStore.readerLabel(this, it) }
        sheet.item(b.title, sub = app) { add(b) }
    }
    sheet.item(getString(R.string.day_new_book), bold = true) {
        leaving = true
        // 넣지 않고 닫으면(취소·뒤로 가기) 그날 메뉴로
        var added = false
        Sheet(this).header(getString(R.string.add_book_title), getString(R.string.day_new_book_desc))
            .inputs(listOf("" to getString(R.string.book_query_hint), "" to getString(R.string.add_book_author_hint)), getString(R.string.add_book_save)) { (title, author) ->
                added = true
                add(BookShelf.add(this, title, author))
            }
            .onDismiss { if (!added && alive()) showReadingDay(day, onChange) }
            .show()
    }
    sheet.onDismiss { if (!leaving && alive()) showReadingDay(day, onChange) }.show()
}

/** 하루 최대(그날 모든 줄 합쳐) */
private const val DAY_MS = 24 * 60 * 60_000L

private fun Context.alive(): Boolean = (this as? Activity)?.let { !it.isFinishing && !it.isDestroyed } ?: true

/**
 * 시간·분 고르기: `‹ 0 시간 ›   ‹ 40 분 ›`. 시간은 1시간씩, 분은 5분씩(5분 단위가 아니면 먼저 가까운 5분으로) 0 ~ [max]분. 바뀔 때마다 [onChange](분).
 * 키보드 없이 누르기만 한다(전자잉크).
 */
private class TimePicker(context: Context, private var minutes: Int, private val max: Int, private val onChange: (Int) -> Unit) : LinearLayout(context) {
    private val hours = context.text("", 40f, Ui.bold).apply { gravity = Gravity.END }
    private val mins = context.text("", 40f, Ui.bold).apply { gravity = Gravity.END }

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER
        setPadding(0, context.dp(20), 0, context.dp(20))
        addView(unit(hours, R.string.day_hours, { set(minutes - 60) }, { set(minutes + 60) }), LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        addView(unit(mins, R.string.day_minutes, { set(if (minutes % 5 != 0) minutes / 5 * 5 else minutes - 5) }, { set(minutes / 5 * 5 + 5) }),
            LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        show()
    }

    private fun unit(value: TextView, unit: Int, less: () -> Unit, more: () -> Unit) = LinearLayout(context).apply {
        gravity = Gravity.CENTER
        fun arrow(s: String, action: () -> Unit) = context.text(s, 36f, Ui.bold).apply {
            gravity = Gravity.CENTER
            minWidth = context.dp(56)
            setOnClickListener { action() }
        }
        addView(arrow("‹", less))
        // 숫자 칸은 두 자리가 들 만큼(글자를 키우면 함께 넓어진다)
        value.minWidth = context.dp(64)
        addView(value, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        addView(context.text(context.getString(unit), 18f), LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginStart = context.dp(4) })
        addView(arrow("›", more))
    }

    private fun set(m: Int) {
        minutes = m.coerceIn(0, max)
        show()
        onChange(minutes)
    }

    private fun show() {
        hours.text = (minutes / 60).toString()
        mins.text = (minutes % 60).toString()
    }
}

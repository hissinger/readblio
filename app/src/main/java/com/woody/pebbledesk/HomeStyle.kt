package com.woody.pebbledesk

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import java.time.LocalDate

/**
 * 홈 모양(설정 › 화면 › 홈 모양, DESIGN.md `홈 모양`): 책 자리를 어떻게 채우는가. 자주 쓰는 앱·상단·하단은 어느 모양이든 같다.
 * 모두 위젯 구조(DESIGN.md `홈은 위젯 구조`, 배치 계산은 [HomeLayout]):
 * - [BASIC] 맨 앞 책 + 책 목록(표지 아래 제목·앱 이름·진행률). 처음 값.
 * - [COVER] 맨 앞 책 + 책 목록(표지 아래 진행률 막대만).
 * - [LIBRARY] 책 목록만(맨 앞 책 포함, 표지 아래 제목·진행률).
 * - [CUSTOM] 직접 배치: 사용자가 위젯([HomeWidget]: 시계 · 상태·맨 앞 책·함께 읽는 책·자주 쓰는 앱·최근 7일·독서 달력·사진)의 자리·크기를
 *   10dp 씩 정한다([WidgetFrames], 홈 편집).
 *   자리는 세로·가로 홈마다 따로(들고 있는 방향을 편집한다), 꾸미기·사진도 따로.
 */
enum class HomeStyle(val key: String, val label: Int) {
    BASIC("basic", R.string.home_style_basic),
    COVER("cover", R.string.home_style_cover),
    LIBRARY("library", R.string.home_style_library),
    CUSTOM("custom", R.string.home_style_custom);

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: BASIC
    }
}

/**
 * 표지 위 반납일 딱지 글자(서재·표지 모양, 기본 모양의 함께 읽는 책): `9일` · `오늘` · `지남`. 반납일을 모르면 null.
 * 기본 모양 맨 앞 책과 목록·상세의 반납일([bookStatus])은 `반납 9일 남음` 그대로다.
 */
fun Context.dueTag(book: ShelfBook, today: LocalDate = LocalDate.now()): String? {
    if (book.due < 0) return null
    val left = book.due - today.toEpochDay()
    return when {
        left > 0 -> getString(R.string.due_tag_days, left.toInt())
        left == 0L -> getString(R.string.due_tag_today)
        else -> getString(R.string.due_tag_over)
    }
}

/**
 * 반납일 딱지: 흰 바탕·둥근 모서리·가는 회색 테두리 안에 굵은 글자. 높이 [HEIGHT_DP](키운 글자만큼 높아진다), 좌우 [PAD_DP].
 * 글자는 줄 높이가 아니라 획 높이로 가운데에 둔다(한글은 받침 쪽으로 치우쳐 보인다). 위아래 기준은 딱지마다 같게 숫자와 세 낱말로 잰다.
 * 표지보다 넓으면 표지 밖으로 나간다(줄이지 않는다, 부모가 자르지 않게 둔다).
 */
class DueTagView(context: Context, private val label: String) : View(context) {
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Ui.BLACK
        typeface = Ui.bold
        textSize = context.spf(TEXT_SP)
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = BORDER
        strokeWidth = maxOf(1f, context.dpf(0.5f))
    }
    private val ink = Rect().also { textPaint.getTextBounds(label, 0, label.length, it) }
    private val ref = Rect().also { r ->
        val s = "0123456789" + context.getString(R.string.due_tag_days, 0) + context.getString(R.string.due_tag_today) + context.getString(R.string.due_tag_over)
        textPaint.getTextBounds(s, 0, s.length, r)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) =
        setMeasuredDimension(ink.width() + 2 * context.dp(PAD_DP), (context.dp(HEIGHT_DP) * Ui.textGrow).toInt())

    override fun onDraw(canvas: Canvas) {
        val half = border.strokeWidth / 2
        val r = context.dpf(RADIUS_DP)
        canvas.drawRoundRect(half, half, width - half, height - half, r, r, fill)
        canvas.drawRoundRect(half, half, width - half, height - half, r, r, border)
        canvas.drawText(label, (width - ink.width()) / 2f - ink.left, (height - ref.height()) / 2f - ref.top, textPaint)
    }

    companion object {
        const val TEXT_SP = 12.5f
        const val HEIGHT_DP = 16
        const val PAD_DP = 4
        const val RADIUS_DP = 3
        /** 표지 가장자리(위·오른쪽)에서 띄우는 거리 */
        const val INSET_DP = 4
        private const val BORDER = 0xFF787878.toInt()
    }
}

/**
 * 홈 모양 고르기 창의 그림 한 장: 홈을 선과 회색 칸으로만 줄인 것(진한 칸 = 맨 앞 책, 연한 칸 = 다른 표지, 가는 막대 = 글자,
 * 아래 동그라미 넷 = 자주 쓰는 앱, 맨 아래 선 = 하단 줄). 높이는 폭의 [RATIO] 배. 고른 것([picked])은 굵은 검정 테두리.
 * [oneBook] 이 있으면 책이 한 권일 때 모습(홈 모양 창의 `책이 한 권일 때` 작은 그림, 기본 모양으로: true = 맨 앞 책을 크게,
 * false = 두 권 이상일 때 크기 그대로 아래를 비움).
 */
class HomeStyleThumb(context: Context, private val style: HomeStyle, private val oneBook: Boolean? = null) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    var picked = false
        set(v) { if (field != v) { field = v; invalidate() } }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        setMeasuredDimension(w, (w * RATIO).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        // 그림은 폭 60 칸으로 그린다(u = 한 칸)
        val u = width / 60f
        fun box(x: Float, y: Float, w: Float, h: Float, color: Int) {
            paint.style = Paint.Style.FILL
            paint.color = color
            canvas.drawRect(x * u, y * u, (x + w) * u, (y + h) * u, paint)
        }
        fun cover(x: Float, y: Float, w: Float, main: Boolean = false) = box(x, y, w, w * 1.5f, if (main) Ui.LIGHT_GRAY else Ui.DIVIDER)
        fun line(x: Float, y: Float, w: Float, strong: Boolean = false) = box(x, y, w, 2.2f, if (strong) Ui.LIGHT_GRAY else Ui.DIVIDER)
        fun rule(y: Float, x0: Float, x1: Float) {
            paint.color = Ui.LIGHT_GRAY
            paint.strokeWidth = context.dpf(1)
            canvas.drawLine(x0 * u, y * u, x1 * u, y * u, paint)
        }
        canvas.drawColor(Color.WHITE)
        val left = 6f
        val inner = 60f - 2 * left
        val top = 7f
        // 맨 앞 책: 표지 옆 제목·저자, 아래 끝에 진행률. 한 권 크게면 표지를 키우고 진행률을 그 아래 끝에
        fun mainBook() {
            val w = if (oneBook == true) 24f else 17f
            cover(left, top, w, main = true)
            line(left + w + 4, top + 2, 22f - (w - 17), strong = true)
            line(left + w + 4, top + 8, 14f - (w - 17))
            line(left + w + 4, top + w * 1.5f - 4.5f, inner - w - 4)
        }
        when (style) {
            HomeStyle.BASIC -> {
                mainBook()
                if (oneBook == null) for (i in 0 until 3) {
                    val x = left + i * inner / 3
                    cover(x, top + 31, 5.5f)
                    line(x + 7.5f, top + 32, 7f)
                    line(x + 7.5f, top + 36, 5f)
                }
            }
            HomeStyle.COVER -> {
                mainBook()
                val w = (inner - 3 * 2.5f) / 4
                for (i in 0 until 4) cover(left + i * (w + 2.5f), top + 30, w)
            }
            HomeStyle.CUSTOM -> {
                // 처음 배치는 기본과 같아서, 위젯을 더한 홈으로 그린다: 맨 앞 책, 그 아래 최근 7일(한 줄 전체), 작은 표지 줄
                mainBook()
                box(left, top + 29, inner, 7f, Ui.DIVIDER)
                val w = (inner - 3 * 2.5f) / 4
                for (i in 0 until 4) cover(left + i * (w + 2.5f), top + 39, w * 0.7f)
            }
            HomeStyle.LIBRARY -> {
                val w = inner / 3 - 4.7f
                for (r in 0 until 2) for (i in 0 until 3) {
                    val x = left + i * inner / 3 + 1
                    val y = top + r * 25
                    cover(x, y, w, main = r == 0 && i == 0)
                    line(x, y + w * 1.5f + 1.5f, w)
                }
            }
        }
        // 자주 쓰는 앱과 하단 줄
        val h = height / u
        rule(h - 20, left, left + inner)
        paint.style = Paint.Style.FILL
        paint.color = Ui.DIVIDER
        for (i in 0 until 4) canvas.drawCircle((left + inner / 4 * (i + 0.5f)) * u, (h - 14) * u, 3 * u, paint)
        rule(h - 7, 0f, 60f)
        // 테두리: 고른 것은 굵은 검정
        paint.style = Paint.Style.STROKE
        paint.color = if (picked) Ui.BLACK else Ui.LIGHT_GRAY
        paint.strokeWidth = context.dpf(if (picked) PICKED_DP else 1f)
        val half = paint.strokeWidth / 2
        canvas.drawRect(half, half, width - half, height - half, paint)
    }

    companion object {
        const val RATIO = 1.36f
        private const val PICKED_DP = 3f
    }
}

/**
 * 홈 모양 고르기 창(설정 › 화면 › 홈 모양): 세 모양의 그림([HomeStyleThumb])을 나란히, 아래에 이름. 지금 값은 굵은 테두리 · 굵은 이름 + ✓.
 * 이름만으로는 뜻이 잘 전해지지 않아 다른 고르기 창([choose])과 달리 그림으로 고른다. 그림 폭은 [THUMB_DP] 까지(좁으면 칸 폭에 맞춘다).
 * 그 아래 `책이 한 권일 때` 와 작은 그림 둘 `크게` · `그대로`([HomePrefs.oneBookBig], 기본·표지 모양만. 서재면 흐리게 두고 누르지 않는다).
 * 그림·이름·크게·그대로를 누르면 바로 저장하고([onChange]) 창은 그대로 두어 그 자리에서 바뀐다(닫기·바깥 누르기로 닫는다).
 */
fun Context.chooseHomeStyle(prefs: HomePrefs, onChange: () -> Unit) {
    val styles = HomeStyle.entries
    val inner = resources.displayMetrics.widthPixels - 2 * dp(Ui.MARGIN)
    val w = minOf(dp(THUMB_DP), (inner - (styles.size - 1) * dp(THUMB_GAP_MIN_DP)) / styles.size)
    // 세로는 세 장을 폭에 고르게, 가로(넓은 화면)는 왼쪽부터 같은 간격으로
    val gap = if (landscape()) dp(THUMB_GAP_WIDE_DP) else (inner - styles.size * w) / (styles.size - 1)
    val thumbs = styles.map { HomeStyleThumb(this, it) }
    val names = styles.map { text("", THUMB_LABEL_SP) }
    val oneLabel = text(getString(R.string.one_book), 24f, lines = 2)
    val oneHint = text(getString(R.string.one_book_hint), 15f, color = Ui.GRAY, lines = 2)
    val miniW = minOf(dp(ONE_BOOK_THUMB_DP), w * 2 / 3)
    // `책이 한 권일 때` 고르는 칸: 값 · 이름 글자 · 누르는 칸(그림 + 이름) · 그림 · 이름
    class Choice(val big: Boolean, val label: String, val cell: LinearLayout, val thumb: HomeStyleThumb, val name: TextView)
    val choices = listOf(true, false).map { big ->
        Choice(big, getString(if (big) R.string.one_book_big else R.string.one_book_keep), vbox(), HomeStyleThumb(this, HomeStyle.BASIC, oneBook = big), text("", ONE_BOOK_LABEL_SP))
    }
    // 고른 것은 굵은 이름 + ✓. 키운 글자로 이름이 그림 폭에 들지 않으면(영어 `Standard  ✓`) 기준 크기까지 줄인다
    fun TextView.markPicked(label: String, on: Boolean, sp: Float, width: Int) {
        text = label + if (on) "  ✓" else ""
        typeface = if (on) Ui.bold else Ui.regular
        setSp(sp)
        fitLines(sp, width)
    }
    // 직접 배치면 홈 편집으로(홈을 띄워 편집을 연다)
    val edit = text(getString(R.string.home_edit), 20f, Ui.bold).apply {
        setPadding(0, dp(8), 0, dp(8))
        setOnClickListener {
            startActivity(android.content.Intent(this@chooseHomeStyle, HomeActivity::class.java).putExtra(HomeActivity.EXTRA_EDIT, true))
        }
    }
    // 지금 값으로 그림·이름·한 권 줄을 다시 칠한다(바뀐 것만 다시 그려진다)
    fun refresh() {
        edit.visibility = if (prefs.homeStyle == HomeStyle.CUSTOM) View.VISIBLE else View.GONE
        val style = prefs.homeStyle
        val big = prefs.oneBookBig
        styles.forEachIndexed { i, s ->
            val on = s == style
            thumbs[i].picked = on
            names[i].markPicked(getString(s.label), on, THUMB_LABEL_SP, w)
        }
        // 직접 배치는 위젯을 고른 대로 그려 이 값을 쓰지 않는다
        val usable = style == HomeStyle.BASIC || style == HomeStyle.COVER
        oneLabel.setTextColor(if (usable) Ui.BLACK else Ui.LIGHT_GRAY)
        oneHint.setTextColor(if (usable) Ui.GRAY else Ui.LIGHT_GRAY)
        choices.forEach { c ->
            val on = c.big == big
            c.thumb.picked = on
            c.thumb.alpha = if (usable) 1f else DISABLED_ALPHA
            c.name.markPicked(c.label, on, ONE_BOOK_LABEL_SP, miniW)
            c.name.setTextColor(if (usable) Ui.BLACK else Ui.LIGHT_GRAY)
            c.cell.isEnabled = usable
        }
    }
    val row = hbox().apply {
        gravity = Gravity.TOP
        styles.forEachIndexed { i, style ->
            addView(vbox().apply {
                addView(thumbs[i], lp(w, WRAP))
                addView(names[i].apply { gravity = Gravity.CENTER_HORIZONTAL }, lp(MATCH, WRAP).apply { topMargin = dp(12) })
                contentDescription = getString(style.label)
                setOnClickListener {
                    if (prefs.homeStyle == style) return@setOnClickListener
                    prefs.homeStyle = style
                    refresh()
                    onChange()
                }
            }, lp(w, WRAP).apply { if (i > 0) marginStart = gap })
        }
    }
    val oneBook = hbox().apply {
        gravity = Gravity.TOP
        addView(vbox().apply {
            addView(oneLabel)
            addView(oneHint)
        }, lp(0, WRAP, 1f))
        choices.forEach { c ->
            addView(c.cell.apply {
                addView(c.thumb, lp(miniW, WRAP))
                addView(c.name.apply { gravity = Gravity.CENTER_HORIZONTAL }, lp(MATCH, WRAP).apply { topMargin = dp(8) })
                contentDescription = c.label
                setOnClickListener {
                    if (prefs.oneBookBig == c.big) return@setOnClickListener
                    prefs.oneBookBig = c.big
                    refresh()
                    onChange()
                }
            }, lp(miniW, WRAP).apply { marginStart = dp(ONE_BOOK_GAP_DP) })
        }
    }
    refresh()
    Sheet(this).header(getString(R.string.home_style)).note(row).note(oneBook).note(edit).show()
}

private const val THUMB_DP = 148
/** `책이 한 권일 때` 작은 그림 폭(dp, 모양 그림의 2/3 까지)·이름 크기·사이 */
private const val ONE_BOOK_THUMB_DP = 80
private const val ONE_BOOK_LABEL_SP = 18f
private const val ONE_BOOK_GAP_DP = 28
/** 서재일 때 `책이 한 권일 때` 작은 그림의 진하기 */
private const val DISABLED_ALPHA = 0.35f
private const val THUMB_LABEL_SP = 20f
private const val THUMB_GAP_MIN_DP = 12
private const val THUMB_GAP_WIDE_DP = 24

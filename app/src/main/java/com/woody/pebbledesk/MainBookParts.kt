package com.woody.pebbledesk

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextPaint
import android.text.TextUtils
import android.text.style.ReplacementSpan
import android.view.View

/*
 * 홈 맨 앞 책 글자 칸의 부품(2026-11-29 사용자와 시안으로 정함, `design-review/home-stats/final3-*.png`):
 * 카테고리 줄의 꽉 찬 태그 아이콘([TagIconSpan]·[categoriesLine]), 읽은 시간·남은 시간(만화는 읽는 화) 두 칸([MainTimesView]).
 */

/**
 * 꽉 찬 태그(가격표) 아이콘 하나와 그 앞뒤 빈칸. 글자 줄의 획 가운데에 맞춘다. 크기 [sizePx], 아이콘 → 이름 [gapPx],
 * 앞 카테고리와의 사이 [leadPx](첫 카테고리는 0). 가운데 구멍은 뚫는다(바탕이 비친다).
 */
class TagIconSpan(private val sizePx: Int, private val gapPx: Int, private val leadPx: Int, private val color: Int) : ReplacementSpan() {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; this.color = this@TagIconSpan.color }
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND; this.color = this@TagIconSpan.color
        // 모서리를 둥글게: 바깥선만 같은 색으로 한 번 더(구멍은 그대로). 24 단위 격자의 2
        strokeWidth = sizePx / 12f
    }
    private val ink = Rect()
    /** 아이콘 모양(왼쪽 위가 0,0 인 [sizePx] 칸, 24 단위 격자). 그릴 때마다 만들지 않는다 */
    private val u = sizePx / 24f
    private val outline = Path().apply {
        moveTo(3 * u, 10.5f * u); lineTo(3 * u, 3 * u); lineTo(10.5f * u, 3 * u); lineTo(21 * u, 13.5f * u); lineTo(13.5f * u, 21 * u)
        close()
    }
    private val body = Path(outline).apply {
        addCircle(7.3f * u, 7.3f * u, 1.9f * u, Path.Direction.CW)
        fillType = Path.FillType.EVEN_ODD
    }

    override fun getSize(paint: Paint, text: CharSequence?, start: Int, end: Int, fm: Paint.FontMetricsInt?) = leadPx + sizePx + gapPx

    override fun draw(canvas: Canvas, text: CharSequence?, start: Int, end: Int, x: Float, top: Int, y: Int, bottom: Int, paint: Paint) {
        // 글자 획(`가`)의 가운데 높이에 아이콘 가운데를
        paint.getTextBounds("가", 0, 1, ink)
        val cy = y + (ink.top + ink.bottom) / 2f
        canvas.save()
        canvas.translate(x + leadPx, cy - sizePx / 2f)
        canvas.drawPath(body, fill)
        canvas.drawPath(outline, edge)
        canvas.restore()
    }
}

/** 카테고리 이름들을 `🏷소설  🏷미스터리` 한 줄 글자로(아이콘 [TagIconSpan], 아이콘 13dp·아이콘 → 이름 6dp·카테고리 사이 16dp) */
fun Context.categoriesLine(names: List<String>, color: Int): CharSequence = SpannableStringBuilder().apply {
    names.forEachIndexed { i, name ->
        val at = length
        append("￼")
        setSpan(TagIconSpan(dp(TAG_ICON_DP), dp(TAG_GAP_DP), if (i == 0) 0 else dp(TAG_BETWEEN_DP), color), at, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        append(name)
    }
}

private const val TAG_ICON_DP = 13
private const val TAG_GAP_DP = 6
private const val TAG_BETWEEN_DP = 16

/**
 * 만화 앱이 보여 준 읽는 화(`Ch. 112`·`Chapter 112`·`제112화`·`112화`)에서 화 번호를 뽑는다(없으면 null). 화 이름 뒤에 붙은 부제의 숫자
 * (`Chapter 112: 2부`)보다 `Ch`·`Chapter`·`제`·`화` 에 붙은 번호를 먼저, 없으면 글자 전체가 번호일 때만.
 */
fun chapterNumber(chapter: String): String? {
    val n = "(\\d+(?:\\.\\d+)?)"
    return Regex("(?i)(?:\\bch(?:apter|\\.)?|제)\\s*$n").find(chapter)?.groupValues?.get(1)
        ?: Regex("$n\\s*화").find(chapter)?.groupValues?.get(1)
        ?: chapter.trim().takeIf { Regex(n).matches(it) }
}

/**
 * 아래 묶음 두 칸: 왼쪽 끝에 `3시간 12분`/`읽은 시간`([read] 가 null 이면 없음), 오른쪽 끝에 `약 3시간 30분`/`남은 시간`([left], 모르면 없음)
 * 또는 화 이름만 아는 만화의 읽는 화([chapter], 2026-11-29 사용자 결정 `design-review/home-stats/comic-midnum.png` 28sp): 화 번호를 크게
 * ([CHAPTER_NUMBER_SP]) `112화`(영어 `Chapter 112`, 번호 밖 글자는 [CHAPTER_UNIT_SP]), 이름 없이 아래 끝을 왼쪽 이름 아래 끝에 맞춘다. 번호를 못 뽑으면
 * 화 이름 그대로(숫자 크기, 칸에 넘치면 `…`).
 * 숫자는 저자와 같은 크기·색([Ui.GRAY]), 그 아래 작은 회색 이름([LABEL_SP], [Ui.LIGHT_GRAY]). 줄 높이가 아니라 획 높이로 쌓는다
 * (한글 글꼴은 줄 위아래가 넓어 글자 칸 두 개로는 숫자와 이름이 떨어져 보였다). 키운 글자만큼 높아진다. 읽는 화 글자가 바탕선 아래로 내려가면(`Chapter` 의 p) 그만큼 더 높다.
 */
class MainTimesView(
    context: Context, private val read: String?, private val readLabel: String, private val left: String?, private val leftLabel: String,
    chapter: String?,
) : View(context) {
    private val value = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Ui.GRAY; typeface = Ui.regular; textSize = context.spf(VALUE_SP) }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Ui.LIGHT_GRAY; typeface = Ui.regular; textSize = context.spf(LABEL_SP) }
    private val number = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Ui.GRAY; typeface = Ui.regular; textSize = context.spf(CHAPTER_NUMBER_SP) }
    private val unit = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Ui.GRAY; typeface = Ui.regular; textSize = context.spf(CHAPTER_UNIT_SP) }
    /** 읽는 화를 번호 앞 글자·번호·번호 뒤 글자로(`112화` → "", 112, "화" / `Chapter 112` → "Chapter ", 112, ""). 번호를 못 뽑으면 화 이름 그대로 */
    private val chapterNum = chapter?.let(::chapterNumber)
    private val chapterParts: Triple<String, String, String>? = chapter?.let { c ->
        chapterNum?.let { num ->
            val text = context.getString(R.string.chapter_number, num)
            val at = text.indexOf(num)
            Triple(text.substring(0, at), num, text.substring(at + num.length))
        } ?: Triple("", c, "")
    }
    private val valueInk = Rect().also { r -> "0123456789${read.orEmpty()}${left.orEmpty()}".let { value.getTextBounds(it, 0, it.length, r) } }
    private val labelInk = Rect().also { r -> "$readLabel$leftLabel".let { label.getTextBounds(it, 0, it.length, r) } }
    private val gap = context.dpf(LABEL_GAP_DP)
    private val ink = Rect()
    private val valueBase get() = -valueInk.top.toFloat()
    private val labelBase get() = valueBase + valueInk.bottom + gap - labelInk.top
    /** 두 줄(숫자·이름)의 아래 끝 */
    private val blockBottom get() = labelBase + labelInk.bottom
    /** 읽는 화 글자가 바탕선([blockBottom]) 아래로 내려가는 만큼(`Chapter` 의 p, 화 이름의 g. 칸 아래에서 잘리지 않게 높이에 넣는다) */
    private val chapterDescent = chapterParts?.let { (before, num, after) ->
        val r = Rect()
        if (chapterNum == null) value.getTextBounds(num, 0, num.length, r) else "$before$after".let { unit.getTextBounds(it, 0, it.length, r) }
        maxOf(0, r.bottom)
    } ?: 0

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) =
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), Math.ceil((blockBottom + chapterDescent).toDouble()).toInt())

    override fun onDraw(canvas: Canvas) {
        var used = 0f
        if (read != null) {
            val valueX = leftX(value, read)
            val labelX = leftX(label, readLabel)
            canvas.drawText(read, valueX, valueBase, value)
            canvas.drawText(readLabel, labelX, labelBase, label)
            used = maxOf(valueX + value.measureText(read), labelX + label.measureText(readLabel)) + context.dpf(16f)
        }
        val right = width.toFloat()
        chapterParts?.let { (before, num, after) -> drawChapter(canvas, before, num, after, right, right - used); return }
        if (left == null) return
        canvas.drawText(left, rightX(value, left, right), valueBase, value)
        canvas.drawText(leftLabel, rightX(label, leftLabel, right), labelBase, label)
    }

    /** [s] 를 칸 왼쪽 끝에 그릴 x: 획이 글자 시작보다 왼쪽으로 뻗으면(필기체) 그만큼 안으로(칸 밖에서 잘리지 않게) */
    private fun leftX(paint: Paint, s: String): Float {
        paint.getTextBounds(s, 0, s.length, ink)
        return maxOf(0, -ink.left).toFloat()
    }

    /**
     * [s] 를 오른쪽 끝 [right] 에 맞춰 그릴 x: 글자 폭의 끝과 획의 끝 중 더 바깥 것을 [right] 에. 기울어진 필기체는 끝 획이 글자 폭 밖으로 뻗어
     * 글자 폭으로 맞추면 칸 밖에서 잘렸다(2026-11-29 Other Hand). 획이 글자 폭 안에 있는 글꼴(기본 글꼴)은 글자 폭으로 맞추던 그대로.
     */
    private fun rightX(paint: Paint, s: String, right: Float): Float {
        paint.getTextBounds(s, 0, s.length, ink)
        return right - maxOf(paint.measureText(s), ink.right.toFloat())
    }

    /** 읽는 화를 오른쪽 끝 [right] 에, 아래 끝을 [blockBottom] 에(번호는 바탕선 아래로 내려가지 않는다). 쓸 수 있는 폭은 [room] */
    private fun drawChapter(canvas: Canvas, before: String, num: String, after: String, right: Float, room: Float) {
        val base = blockBottom
        if (chapterNum == null) {
            val text = TextUtils.ellipsize(num, value, maxOf(0f, room), TextUtils.TruncateAt.END).toString()
            canvas.drawText(text, rightX(value, text, right), base, value)
            return
        }
        // 마지막 조각(번호 뒤 글자, 없으면 번호)의 끝 획이 글자 폭 밖으로 뻗으면 그만큼 안으로
        val (lastPaint, last) = if (after.isNotEmpty()) unit to after else number to num
        val end = rightX(lastPaint, last, right) + lastPaint.measureText(last)
        var x = end - unit.measureText(before) - number.measureText(num) - unit.measureText(after)
        canvas.drawText(before, x, base, unit); x += unit.measureText(before)
        canvas.drawText(num, x, base, number); x += number.measureText(num)
        canvas.drawText(after, x, base, unit)
    }

    companion object {
        /** 시간 숫자: 맨 앞 책의 저자·앱 이름과 같은 크기(HomeActivity `MAIN_TEXT_SP`) */
        private const val VALUE_SP = 16f
        private const val LABEL_SP = 13f
        /** 숫자 획 아래 끝 → 이름 획 위 끝 */
        private const val LABEL_GAP_DP = 4f
        /** 만화 읽는 화의 번호와 그 밖 글자(`화`·`Chapter`) */
        private const val CHAPTER_NUMBER_SP = 28f
        private const val CHAPTER_UNIT_SP = 18f
    }
}

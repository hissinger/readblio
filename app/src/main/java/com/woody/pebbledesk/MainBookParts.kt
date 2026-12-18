package com.woody.pebbledesk

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.view.View

/*
 * 홈 맨 앞 책 글자 칸의 부품(2026-11-29 사용자와 시안으로 정함, `design-review/home-stats/final3-*.png`):
 * 읽은 시간·남은 시간 두 칸([MainTimesView])과 만화의 읽는 화 글자([chapterText]).
 */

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

/** 읽는 화 글자: 화 번호를 뽑으면 `112화`(영어 `Chapter 112`), 못 뽑으면 화 이름 그대로(홈 맨 앞 책 진행률 줄 자리 `112화 읽는 중`) */
fun Context.chapterText(chapter: String): String = chapterNumber(chapter)?.let { getString(R.string.chapter_number, it) } ?: chapter

/**
 * 아래 묶음 두 칸: 왼쪽 끝에 `3시간 12분`/`읽은 시간`([read] 가 null 이면 없음), 오른쪽 끝에 `약 3시간 30분`/`남은 시간`([end]·[endLabel], 모르면 그 칸 없음).
 * 숫자는 저자와 같은 크기·색([Ui.GRAY]), 그 아래 작은 회색 이름([LABEL_SP], [Ui.LIGHT_GRAY]). 줄 높이가 아니라 획 높이로 쌓는다
 * (한글 글꼴은 줄 위아래가 넓어 글자 칸 두 개로는 숫자와 이름이 떨어져 보였다). 키운 글자만큼 높아진다.
 */
class MainTimesView(
    context: Context, private val read: String?, private val readLabel: String, private val end: String?, private val endLabel: String,
) : View(context), BoldText {
    private val value = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Ui.GRAY; typeface = Ui.regular; textSize = context.spf(VALUE_SP) }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Ui.LIGHT_GRAY; typeface = Ui.regular; textSize = context.spf(LABEL_SP) }
    private val valueInk = Rect().also { r -> "0123456789${read.orEmpty()}${end.orEmpty()}".let { value.getTextBounds(it, 0, it.length, r) } }
    private val labelInk = Rect().also { r -> "$readLabel$endLabel".let { label.getTextBounds(it, 0, it.length, r) } }
    private val gap = context.dpf(LABEL_GAP_DP)
    private val ink = Rect()
    private val valueBase get() = -valueInk.top.toFloat()
    private val labelBase get() = valueBase + valueInk.bottom + gap - labelInk.top

    override fun bold(px: Float) {
        WidgetInk.boldText(value, px)
        WidgetInk.boldText(label, px)
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) =
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), Math.ceil((labelBase + labelInk.bottom).toDouble()).toInt())

    override fun onDraw(canvas: Canvas) {
        if (read != null) {
            canvas.drawText(read, leftX(value, read), valueBase, value)
            canvas.drawText(readLabel, leftX(label, readLabel), labelBase, label)
        }
        if (end == null) return
        val right = width.toFloat()
        canvas.drawText(end, rightX(value, end, right), valueBase, value)
        canvas.drawText(endLabel, rightX(label, endLabel, right), labelBase, label)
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

    companion object {
        /** 시간 숫자: 맨 앞 책의 저자·앱 이름과 같은 크기(HomeActivity `MAIN_TEXT_SP`) */
        private const val VALUE_SP = 16f
        private const val LABEL_SP = 13f
        /** 숫자 획 아래 끝 → 이름 획 위 끝 */
        private const val LABEL_GAP_DP = 4f
    }
}

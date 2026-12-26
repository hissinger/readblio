package com.woody.pebbledesk

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.TextUtils
import android.view.View
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Implements
import java.time.DayOfWeek
import java.util.Locale

/** 독서 달력 위젯([StatWidget])의 요일 · 달 이름과 통계 위젯 제목의 말줄임. 글자 폭을 재므로 진짜 글꼴로 그린다(NATIVE) */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [ReadingCalendarWidgetTest.RealTextUtils::class])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReadingCalendarWidgetTest {
    /** Robolectric 의 `TextUtils.ellipsize` 는 폭이 아니라 글자 수로 자른다 → 덮은 것이 없는 섀도로 바꿔 안드로이드 코드를 그대로 쓴다 */
    @Implements(TextUtils::class)
    class RealTextUtils

    private val defaultLocale: Locale = Locale.getDefault()
    @After fun reset() { Locale.setDefault(defaultLocale) }

    private class Text(val text: String, val x: Float, val y: Float, val paint: Paint) {
        val right get() = x + paint.measureText(text)
        val mid get() = y + (paint.ascent() + paint.descent()) / 2
    }

    /** 그린 글자와 네모를 적어 두는 캔버스 */
    private class Recorder(w: Int, h: Int) : Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)) {
        val texts = ArrayList<Text>()
        val rects = ArrayList<RectF>()
        override fun drawText(text: String, x: Float, y: Float, paint: Paint) { texts += Text(text, x, y, paint) }
        override fun drawRect(left: Float, top: Float, right: Float, bottom: Float, paint: Paint) { rects += RectF(left, top, right, bottom) }

        /** 하루 칸(정사각). 제목 아래 구분선은 뺀다 */
        val cells get() = rects.filter { Math.abs(it.width() - it.height()) < 0.01f }
        /** 위에서부터 일곱 줄의 가운데 y */
        val rows get() = cells.map { Math.round(it.centerY() * 10) / 10f }.distinct().sorted()
        val names get() = texts.map { it.text }
    }

    private fun context(lang: String): Context {
        val app = RuntimeEnvironment.getApplication()
        return app.createConfigurationContext(Configuration(app.resources.configuration).apply { setLocale(Locale(lang)) })
    }

    private fun draw(lang: String, wDp: Int, hDp: Int, firstDay: DayOfWeek = DayOfWeek.MONDAY, style: WidgetStyle = WidgetStyle()): Recorder {
        val ctx = context(lang)
        val w = ctx.dp(wDp)
        val h = ctx.dp(hDp)
        val view = StatWidget(ctx, HomeWidget.GRASS, style, false, firstDay)
        view.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, w, h)
        return Recorder(w, h).also(view::draw)
    }

    private fun Recorder.assertWeekday(name: String, row: Int) {
        val t = texts.single { it.text == name }
        assertEquals("$name 줄", rows[row], t.mid, 0.2f)
        assertTrue("$name 이 칸을 덮는다", t.right < cells.minOf { it.left })
    }

    @Test fun weekdaysBesideTheirRows() {
        val r = draw("ko", 532, 210)
        assertEquals(7, r.rows.size)
        r.assertWeekday("월", 0)
        r.assertWeekday("수", 2)
        r.assertWeekday("금", 4)
    }

    @Test fun weekdaysFollowFirstDayOfWeek() {
        val r = draw("en", 532, 210, DayOfWeek.SUNDAY)
        r.assertWeekday("Mon", 1)
        r.assertWeekday("Wed", 3)
        r.assertWeekday("Fri", 5)
    }

    @Test fun cellsStayInsideWithEveryAlignment() {
        for (align in listOf(WidgetStyle.ALIGN_LEFT, WidgetStyle.ALIGN_CENTER, WidgetStyle.ALIGN_RIGHT)) {
            val r = draw("en", 260, 150, style = WidgetStyle(align = align))
            // 내용은 좌우 8dp 안쪽
            val left = context("en").dpf(8)
            val right = context("en").dpf(260 - 8)
            assertTrue("정렬 $align 왼쪽", r.texts.single { it.text == "Mon" }.x >= left - 0.01f)
            assertTrue("정렬 $align 오른쪽", r.cells.maxOf { it.right } <= right + 0.01f)
        }
    }

    @Test fun smallWidgetsDropWeekdaysButKeepCells() {
        // 낮은 위젯(요일 글자가 두 줄 높이보다 크다) · 좁은 위젯(요일이 폭의 1/5 을 넘는다)
        for ((w, h) in listOf(260 to 80, 80 to 150)) {
            val r = draw("en", w, h)
            assertTrue("$w × $h 요일", r.names.none { it in listOf("Mon", "Wed", "Fri") })
            assertEquals("$w × $h 칸", 7, r.rows.size)
        }
    }

    @Test fun monthNamesUseAppLanguage() {
        // 기기는 한국어, 앱은 영어(2026-12-26: `9월` 이 영어 화면에 나왔다)
        Locale.setDefault(Locale.KOREA)
        val names = draw("en", 532, 210).names
        val months = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        assertTrue("$names", names.any { it in months })
        assertTrue("$names", names.none { it.endsWith("월") })
    }

    @Test fun longTitleIsEllipsizedInsideTheWidget() {
        val full = context("en").getString(R.string.widget_grass)
        // 80 × 50 은 이름 한 줄만 그리는 낮은 위젯
        for ((w, h) in listOf(80 to 150, 80 to 50)) {
            val t = draw("en", w, h).texts.first()
            assertTrue("$w × $h ${t.text}", t.text.endsWith("…") && full.startsWith(t.text.dropLast(1)))
            assertTrue("$w × $h 폭", t.right <= context("en").dp(w - 8) + 0.5f)
        }
        assertEquals(full, draw("en", 260, 150).texts.first().text)
    }
}

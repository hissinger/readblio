package com.woody.pebbledesk

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** 위젯 내용 색([WidgetInk], [WidgetStyle.inkOf]) */
@RunWith(RobolectricTestRunner::class)
class WidgetInkTest {
    @After fun reset() { Palette.current = Palette.MONO }

    private fun gray(c: Int) = c and 0xFF

    @Test fun lightBackgroundKeepsColors() {
        assertNull(WidgetStyle().inkOf())
        assertNull(WidgetStyle(fill = WidgetStyle.gray(30)).inkOf())
    }

    @Test fun darkBackgroundTurnsWhite() {
        val ink = WidgetStyle(fill = Ui.BLACK).inkOf()!!
        assertEquals(Color.WHITE, ink.ink)
        assertEquals(Color.WHITE, ink.map(Ui.BLACK))
        // 들어 올리지 않는다: 흰색은 배경 그대로, 회색은 진하기 그대로 옮긴다(0x55 → 0xAA)
        assertEquals(Ui.BLACK, ink.map(Color.WHITE))
        assertEquals(0xAA, gray(ink.map(0xFF555555.toInt())))
    }

    @Test fun monoBrightnessIsGrayInk() {
        // 흑백 `밝기`: 고른 회색이 배경과 상관없이 내용 색
        val ink = WidgetStyle(fill = Ui.BLACK, ink = WidgetStyle.gray(30)).inkOf()!!
        assertEquals(WidgetStyle.gray(30), ink.map(Ui.BLACK))
        assertEquals(WidgetStyle.gray(30), WidgetStyle(ink = WidgetStyle.gray(30)).inkOf()!!.map(Ui.BLACK))
        // 컬러 테마에서 고른 색은 같은 밝기의 회색으로
        assertEquals(WidgetStyle.shown(0xFFF4EC96.toInt()), WidgetStyle(fill = WidgetStyle.gray(10), ink = 0xFFF4EC96.toInt()).inkOf()!!.ink)
    }

    @Test fun colorThemeUsesChosenColor() {
        Palette.current = Palette.INDIGO
        val yellow = 0xFFF4EC96.toInt()
        val ink = WidgetStyle(fill = 0xFF34506B.toInt(), ink = yellow).inkOf()!!
        assertEquals(yellow, ink.map(Ui.BLACK))
        assertEquals(0xFF34506B.toInt(), ink.map(Color.WHITE))
    }

    @Test fun darkChosenOnLight() {
        Palette.current = Palette.INDIGO
        val brown = 0xFF7A4500.toInt()
        val ink = WidgetStyle(fill = 0xFFF4EC96.toInt(), ink = brown).inkOf()!!
        assertEquals(0xFFF4EC96.toInt(), ink.map(Color.WHITE))
        assertEquals(brown, ink.map(Ui.BLACK))
    }

    @Test fun opacityMixesWithWhite() {
        // 검정 30% 는 밝은 회색 → 자동은 검정(바꾸지 않음)
        assertNull(WidgetStyle(fill = Ui.BLACK, fillOpacity = 30).inkOf())
    }

    @Test fun darkWallpaperUnderNoFill() {
        // 배경 색이 없으면 홈 배경 사진의 그 자리 색이 배경
        assertEquals(Color.WHITE, WidgetStyle().inkOf(under = 0xFF202020.toInt())!!.ink)
        // 반투명 흰 배경 색이 어두운 사진을 밝히면 다시 검정(바꾸지 않음)
        assertNull(WidgetStyle(fill = Color.WHITE, fillOpacity = 90).inkOf(under = 0xFF202020.toInt()))
    }

    @Test fun widgetPhotoCoversFill() {
        // 위젯 배경 사진은 배경 색을 덮는다: 사진 평균 색이 배경
        assertEquals(Color.WHITE, WidgetStyle(fill = Color.WHITE, image = true).inkOf(photo = 0xFF303030.toInt())!!.ink)
        assertNull(WidgetStyle(fill = Ui.BLACK, image = true).inkOf(photo = 0xFFE0E0E0.toInt()))
    }

    @Test fun averageOfRegion() {
        val bmp = Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.WHITE)
            for (x in 0 until 5) for (y in 0 until 10) setPixel(x, y, Ui.BLACK)
        }
        assertEquals(Ui.BLACK, WidgetInk.average(bmp, Rect(0, 0, 5, 10), 1f))
        assertEquals(Color.WHITE, WidgetInk.average(bmp, Rect(5, 0, 10, 10), 1f))
        assert(Math.abs((WidgetInk.average(bmp, Rect(0, 0, 10, 10), 1f)!! and 0xFF) - 0x80) <= 1)
        // 화면 밖은 없음
        assertNull(WidgetInk.average(bmp, Rect(20, 20, 30, 30), 1f))
    }

    @Test fun tokenRoundTrip() {
        val st = WidgetStyle(fill = Ui.BLACK, ink = 0xFF7A4500.toInt())
        assertEquals(st, WidgetStyles.parse(WidgetStyles.format(mapOf("cal" to st)))["cal"])
    }

    @Test fun noFillDropsThemeField() {
        // 배경 색 `없음` 이면 맨 앞 책이 칠한 테마 색면도 남지 않는다(컬러 테마, 2026-12-22 제보)
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        val main = android.widget.FrameLayout(ctx).apply { setBackgroundColor(0xFFF0DEB6.toInt()) }
        ContentWidget(ctx, HomeWidget.MAIN, WidgetStyle(), false, main, 400, 0)
        assertNull(main.background)
    }
}

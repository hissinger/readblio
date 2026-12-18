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

    @Test fun darkBackgroundTurnsWhiteWithLift() {
        val ink = WidgetStyle(fill = Ui.BLACK).inkOf()!!
        assertEquals(Color.WHITE, ink.ink)
        assertEquals(Color.WHITE, ink.map(Ui.BLACK))
        // 흰색(검정 동그라미 안 오늘 날짜 등)도 들어 올린 만큼 배경에서 내용 색 쪽으로
        assertEquals(WidgetInk.mix(Ui.BLACK, Color.WHITE, WidgetInk.LIFT), ink.map(Color.WHITE))
        // 회색 글자는 들어 올려 더 밝게(그대로 옮기면 0x55 → 0xAA)
        assert(gray(ink.map(Ui.GRAY)) > 0xC0)
    }

    @Test fun monoIgnoresChosenColor() {
        assertNull(WidgetStyle(fill = WidgetStyle.gray(10), ink = 0xFFF4EC96.toInt()).inkOf())
    }

    @Test fun colorThemeUsesChosenColor() {
        Palette.current = Palette.INDIGO
        val yellow = 0xFFF4EC96.toInt()
        val ink = WidgetStyle(fill = 0xFF34506B.toInt(), ink = yellow).inkOf()!!
        assertEquals(yellow, ink.map(Ui.BLACK))
        assertEquals(WidgetInk.mix(0xFF34506B.toInt(), yellow, WidgetInk.LIFT), ink.map(Color.WHITE))
    }

    @Test fun darkChosenOnLightIsNotLifted() {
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

    @Test fun monoLiftDarkensGraysOnWhite() {
        assertEquals(0, WidgetStyle().autoLift())
        val ink = WidgetStyle(inkLift = 100).inkOf()!!
        assertEquals(Ui.BLACK, ink.map(Ui.GRAY))
        assertEquals(Ui.BLACK, ink.map(Color.WHITE))
        // 0 이면(밝은 배경의 자동과 같아) 바꾸지 않는다
        assertNull(WidgetStyle(inkLift = 0).inkOf())
    }

    @Test fun monoLiftOnDark() {
        assertEquals(30, WidgetStyle(fill = Ui.BLACK).autoLift())
        val flat = WidgetStyle(fill = Ui.BLACK, inkLift = 0).inkOf()!!
        assertEquals(0xFF555555.toInt() xor 0xFFFFFF or 0xFF000000.toInt(), flat.map(Ui.GRAY))
    }

    @Test fun colorIgnoresLift() {
        Palette.current = Palette.INDIGO
        assertNull(WidgetStyle(inkLift = 100).inkOf())
    }

    @Test fun darkWallpaperUnderNoFill() {
        // 배경 색이 없으면 홈 배경 사진의 그 자리 색이 배경
        assertEquals(Color.WHITE, WidgetStyle().inkOf(under = 0xFF202020.toInt())!!.ink)
        assertEquals(30, WidgetStyle().autoLift(under = 0xFF202020.toInt()))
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
        val st = WidgetStyle(fill = Ui.BLACK, ink = 0xFF7A4500.toInt(), inkLift = 60)
        assertEquals(st, WidgetStyles.parse(WidgetStyles.format(mapOf("cal" to st)))["cal"])
    }
}

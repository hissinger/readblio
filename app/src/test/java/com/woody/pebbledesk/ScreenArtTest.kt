package com.woody.pebbledesk

import android.graphics.Bitmap
import android.graphics.Color
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** 투명배경이미지([ScreenArt]): 찍은 화면 위에 투명 그림과 그림자 얹기(실제로 그려 점의 색을 본다) */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenArtTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val overlay by lazy { File(Storage.of(app).filesDir, "screen_art.png") }

    @After fun tearDown() {
        overlay.delete()
        HomePrefs(app).screenArtShadow = ArtShadow.NONE
        HomePrefs(app).palette = Palette.MONO
    }

    /** 흰 화면(572×800, 1dp = 1px)에 빨간 네모(가로 [left]..[left]+99, 세로 200..299)만 있는 투명 그림을 얹는다. 그림은 [scale] 배 작게 저장해 둔다 */
    private fun compose(shadow: ArtShadow, scale: Int = 1, left: Int = 200): Bitmap {
        val art = Bitmap.createBitmap(572 / scale, 800 / scale, Bitmap.Config.ARGB_8888)
        for (x in left / scale until (left + 100) / scale) for (y in 200 / scale until 300 / scale) art.setPixel(x, y, Color.RED)
        overlay.parentFile?.mkdirs()
        overlay.outputStream().use { art.compress(Bitmap.CompressFormat.PNG, 100, it) }
        HomePrefs(app).screenArtShadow = shadow
        val shot = Bitmap.createBitmap(572, 800, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        return ScreenArt.compose(app, shot)
    }

    @Test fun withoutShadowOnlyThePictureIsDrawn() {
        val out = compose(shadow = ArtShadow.NONE)
        assertEquals(Color.RED, out.getPixel(250, 250))
        assertEquals(Color.WHITE, out.getPixel(302, 250))
        assertEquals(Color.WHITE, out.getPixel(250, 302))
    }

    @Test fun shadowFallsToTheChosenLowerSideOnly() {
        for (scale in listOf(1, 2)) for (side in listOf(ArtShadow.LEFT, ArtShadow.RIGHT)) {
            val out = compose(shadow = side, scale = scale)
            // 고른 쪽 바깥 [d] 점(왼쪽이면 199 에서 왼쪽으로, 오른쪽이면 300 에서 오른쪽으로)
            fun outside(d: Int, toShadow: Boolean) = out.getPixel(if (toShadow == (side == ArtShadow.RIGHT)) 299 + d else 200 - d, 250)
            // 그림 자체는 그대로, 고른 쪽과 아래는 옅은 회색, 반대쪽·위·먼 곳은 바탕 그대로
            assertEquals(Color.RED, out.getPixel(250, 250))
            val p = outside(4, toShadow = true)
            assertTrue("$side ${Color.red(p)}", Color.red(p) in 135..160)
            assertEquals(Color.red(p), Color.blue(p))
            assertTrue(Color.red(out.getPixel(250, 302)) in 135..225)
            assertEquals(Color.WHITE, outside(4, toShadow = false))
            assertEquals(Color.WHITE, out.getPixel(250, 194))
            assertEquals(Color.WHITE, outside(40, toShadow = true))
        }
    }

    @Test fun shadowIsLighterInColorThemes() {
        val mono = Color.red(compose(shadow = ArtShadow.RIGHT).getPixel(303, 250))
        HomePrefs(app).palette = Palette.AMBER
        val color = Color.red(compose(shadow = ArtShadow.RIGHT).getPixel(303, 250))
        assertTrue("mono $mono color $color", color in 170..195 && mono < color - 20)
    }

    /** 화면 끝에 닿은 그림의 그림자가 끝에서 끊기지 않는다(그림자를 옮긴 만큼 비지 않게) */
    @Test fun shadowReachesTheScreenEdge() {
        val right = compose(shadow = ArtShadow.LEFT, left = 472)
        assertTrue(Color.red(right.getPixel(571, 302)) in 135..225)
        assertEquals(right.getPixel(520, 302), right.getPixel(571, 302))
        val left = compose(shadow = ArtShadow.RIGHT, left = 0)
        assertTrue(Color.red(left.getPixel(0, 302)) in 135..225)
        assertEquals(left.getPixel(50, 302), left.getPixel(0, 302))
    }
}

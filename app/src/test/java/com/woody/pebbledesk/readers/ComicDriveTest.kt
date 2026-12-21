package com.woody.pebbledesk.readers

import android.content.Context
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * ComicDrive(3.38). 글자·자리는 CremaPebble_A11_Play 에뮬(1072×1456, 앱 언어 한국어) 화면 덤프 그대로(2026-12-21).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ComicDriveTest {
    private val texts = ComicDrive.Texts.DEFAULT

    private fun node(cls: String, l: Int, t: Int, r: Int, b: Int, text: String? = null, desc: String? = null, click: Boolean = false, id: String? = null, vararg kids: AccessibilityNodeInfo) =
        AccessibilityNodeInfo.obtain().apply {
            className = cls
            setBoundsInScreen(Rect(l, t, r, b))
            text?.let { this.text = it }
            desc?.let { contentDescription = it }
            id?.let { viewIdResourceName = it }
            isClickable = click
            isVisibleToUser = true
            kids.forEach { shadowOf(this).addChild(it) }
        }

    private fun view(l: Int, t: Int, r: Int, b: Int, vararg kids: AccessibilityNodeInfo, desc: String? = null, click: Boolean = false, id: String? = null) =
        node("android.view.View", l, t, r, b, null, desc, click, id, *kids)

    private fun text(l: Int, t: Int, r: Int, b: Int, text: String) = node("android.widget.TextView", l, t, r, b, text)

    private fun bar() = node("android.widget.ProgressBar", 285, 449, 1042, 464)

    private fun screen(vararg kids: AccessibilityNodeInfo) = view(0, 0, 1072, 1456, view(0, 0, 1072, 1456, *kids))

    /** 상세·시리즈 화면의 표지 묶음 */
    private fun cover(top: Int = 195) = view(30, top, 255, top + 336, view(30, top, 255, top + 336, view(30, top, 255, top + 336, desc = "표지 보기"), click = true))

    /** 만화 상세: 시리즈(ComicInfo)·`이슈 2`·작가가 있는 만화 */
    private fun detailStarPilot() = screen(
        node("android.widget.ScrollView", 0, 165, 1072, 1456, null, null, false, null,
            cover(),
            view(255, 195, 1042, 531),
            text(285, 218, 524, 269, "Star Pilot 02"),
            text(285, 284, 409, 319, "Star Pilot"),
            text(285, 334, 345, 366, "이슈 2"),
            text(285, 381, 415, 411, "Test Writer"),
            bar(),
            text(285, 472, 499, 509, "8페이지 중 1페이지"),
            view(30, 561, 1042, 651, text(538, 587, 588, 625, "읽기"), click = true),
            view(30, 681, 1042, 1140,
                text(60, 734, 144, 778, "시리즈"),
                text(60, 824, 169, 854, "Star Pilot"),
                text(60, 860, 203, 892, "전체 2권 중 2권"),
            ),
        ),
    )

    /** 만화 상세: 파일 이름으로 묶인 시리즈(`이슈` 줄이 없다) */
    private fun detailMoonKnight() = screen(
        node("android.widget.ScrollView", 0, 165, 1072, 1456, null, null, false, null,
            cover(),
            view(255, 195, 1042, 531),
            text(285, 275, 591, 326, "Moon Knight 01"),
            text(285, 341, 459, 376, "Moon Knight"),
            text(311, 414, 415, 451, "읽음"),
            view(30, 681, 1042, 1140,
                text(60, 734, 144, 778, "시리즈"),
                text(60, 824, 208, 854, "Moon Knight"),
                text(60, 860, 203, 892, "전체 2권 중 1권"),
                view(555, 922, 675, 1102),
                text(698, 981, 779, 1010, "다음 이슈"),
                text(698, 1014, 885, 1044, "Moon Knight 02"),
            ),
        ),
    )

    /** 만화 상세: 시리즈가 없는 만화 */
    private fun detailSingle(writer: String? = null) = screen(
        node("android.widget.ScrollView", 0, 165, 1072, 1456, null, null, false, null,
            *listOfNotNull(
                cover(),
                view(255, 195, 1042, 531),
                text(285, 300, 623, 351, "Cat Detective v01"),
                writer?.let { text(285, 360, 415, 390, it) },
                view(246, 363, 336, 453),
                text(311, 389, 415, 426, "읽지 않음"),
                view(30, 561, 1042, 651, text(538, 587, 588, 625, "읽기"), click = true),
            ).toTypedArray(),
        ),
    )

    @Test
    fun detailWithIssueNumber() {
        val p = ComicDrive.page(detailStarPilot(), texts)!!
        assertEquals("Star Pilot", p.cell.title)
        assertEquals("Test Writer", p.cell.author)
        assertEquals("Star Pilot 02", p.issue)
        assertEquals(mapOf("Star Pilot 02" to "Star Pilot"), p.series)
        assertEquals(Rect(30, 195, 255, 531), p.cell.thumb)
    }

    @Test
    fun detailSeriesFromSection() {
        val p = ComicDrive.page(detailMoonKnight(), texts)!!
        assertEquals("Moon Knight", p.cell.title)
        // 앞에 그림 없이 붙은 읽음 상태는 작가가 아니다
        assertEquals("", p.cell.author)
        assertEquals("Moon Knight 01", p.issue)
        assertEquals(mapOf("Moon Knight 01" to "Moon Knight", "Moon Knight 02" to "Moon Knight"), p.series)
    }

    @Test
    fun detailWithoutSeries() {
        val p = ComicDrive.page(detailSingle(), texts)!!
        assertEquals("Cat Detective v01", p.cell.title)
        assertNull(p.issue)
        assertTrue(p.series.isEmpty())
        assertEquals("Test Writer", ComicDrive.page(detailSingle("Test Writer"), texts)!!.cell.author)
    }

    /** 넘겨서 표지가 위 막대 밑으로 들어가면 표지 자리는 두지 않는다 */
    @Test
    fun scrolledCoverNotCut() {
        val root = screen(
            node("android.widget.ScrollView", 0, 165, 1072, 1456, null, null, false, null,
                cover(top = 120),
                text(285, 165, 623, 170, "Cat Detective v01"),
            ),
        )
        val p = ComicDrive.page(root, texts)!!
        assertEquals("Cat Detective v01", p.cell.title)
        assertNull(p.cell.thumb)
    }

    @Test
    fun seriesScreen() {
        fun row(top: Int, n: Int, name: String) = view(30, top, 1042, top + 219,
            view(30, top + 19, 150, top + 198, view(30, top + 19, 150, top + 198, desc = name)),
            text(176, top + 55, 237, top + 87, "이슈 $n"),
            text(176, top + 95, 321, top + 125, name),
            click = true,
        )
        val root = screen(
            view(0, 165, 1072, 1456,
                view(30, 188, 255, 524, view(30, 188, 255, 524, desc = "표지 보기"), click = true),
                view(255, 188, 1042, 524),
                text(285, 279, 464, 330, "Star Pilot"),
                text(285, 345, 380, 382, "2개 이슈"),
                text(285, 397, 456, 434, "2권 중 1권 읽음"),
                node("android.widget.ProgressBar", 30, 554, 1042, 569),
                row(940, 1, "Star Pilot 01"),
                row(1159, 2, "Star Pilot 02"),
            ),
        )
        val p = ComicDrive.page(root, texts)!!
        assertEquals("Star Pilot", p.cell.title)
        assertNull(p.issue)
        assertEquals(mapOf("Star Pilot 01" to "Star Pilot", "Star Pilot 02" to "Star Pilot"), p.series)
        assertEquals(Rect(30, 188, 255, 524), p.cell.thumb)
    }

    private fun home(vararg lines: String) = screen(
        node("android.widget.ScrollView", 0, 165, 1072, 1456, null, null, false, null,
            text(30, 218, 892, 262, "계속 읽기"),
            view(892, 196, 1042, 286, text(915, 222, 1019, 260, "모두 보기"), click = true),
            view(30, 308, 1042, 711,
                view(30, 308, 300, 711, click = true),
                *lines.mapIndexed { i, t -> text(330, 374 + i * 62, 553, 421 + i * 62, t) }.toTypedArray(),
                view(330, 556, 524, 646, text(375, 582, 479, 620, "계속 읽기"), click = true),
                click = true,
            ),
            view(30, 734, 255, 1202, text(30, 1085, 255, 1151, "Star Pilot"), text(30, 1159, 139, 1185, "Test Writer"), click = true),
        ),
    )

    @Test
    fun continueCard() {
        val p = ComicDrive.page(home("Moon Knight", "Moon Knight 01", "8페이지 중 1페이지"), texts)!!
        assertEquals("Moon Knight", p.cell.title)
        assertEquals("Moon Knight 01", p.issue)
        assertEquals(mapOf("Moon Knight 01" to "Moon Knight"), p.series)
        assertEquals(Rect(30, 308, 300, 711), p.cell.thumb)

        val single = ComicDrive.page(home("Cat Detective v01", "8페이지 중 4페이지"), texts)!!
        assertEquals("Cat Detective v01", single.cell.title)
        assertEquals(50, single.cell.progress)
        assertNull(single.issue)
    }

    private fun reader(menu: Boolean, page: Int = 1, series: Boolean = true) = screen(
        view(0, 0, 1072, 1456,
            *listOfNotNull(
                view(0, 0, 1072, 1456, view(0, 0, 1072, 1456, desc = "$page 페이지")),
                if (menu) null else view(486, 1387, 586, 1433, desc = "8페이지 중 ${page}페이지"),
                if (!menu) null else view(0, 0, 1072, 165,
                    view(8, 60, 98, 150, view(31, 83, 76, 128, desc = "뒤로"), click = true),
                    text(106, 88, 319, 123, "Moon Knight 01"),
                    view(614, 60, 704, 150, view(637, 83, 682, 128, desc = if (series) "이 시리즈의 이슈" else "즐겨찾기에 추가"), click = true),
                ),
                if (!menu) null else view(409, 1172, 663, 1262, text(432, 1201, 614, 1233, "8페이지 중 ${page}페이지"), click = true),
            ).toTypedArray(),
            id = "reader",
        ),
    )

    @Test
    fun readerScreen() {
        assertTrue(ComicDrive.showsViewer(reader(menu = false)))
        assertFalse(ComicDrive.showsViewer(detailStarPilot()))
        assertNull(ComicDrive.page(reader(menu = true), texts))

        val hidden = ComicDrive.shown(AppWindows(null, listOf(reader(menu = false, page = 4))), texts)!!
        assertNull(hidden.name)
        assertEquals(50, hidden.progress)

        val shown = ComicDrive.shown(AppWindows(null, listOf(reader(menu = true, page = 2))), texts)!!
        assertEquals("Moon Knight 01", shown.name)
        assertEquals(25, shown.progress)
        assertTrue(shown.inSeries)
        assertFalse(hidden.inSeries)
        assertFalse(ComicDrive.shown(AppWindows(null, listOf(reader(menu = true, series = false))), texts)!!.inSeries)

        assertNull(ComicDrive.shown(AppWindows(null, listOf(detailStarPilot())), texts))
    }

    /** `이슈 완료` 창은 따로 뜬 창이라 화면 창이 아니다(그동안은 읽는 화면을 떠난 것으로 보지 않는다) */
    @Test
    fun separateWindowIsNotScreen() {
        val screen = view(0, 0, 1072, 1456, view(0, 0, 1072, 1456, id = "com.zuarinware.comicdrive:id/action_bar_root"))
        val sheet = view(0, 0, 1072, 1456, view(0, 0, 1072, 1456, id = "android:id/content"))
        assertTrue(ComicDrive.isScreenWindow(screen))
        assertFalse(ComicDrive.isScreenWindow(sheet))
    }

    @Test
    fun formats() {
        assertEquals(37, texts.pages("8페이지 중 3페이지"))
        assertEquals(45, texts.pages("Page 45 of 100"))
        assertEquals(45, texts.pages("100페이지 중 45페이지 · 45%"))
        assertEquals(-1, texts.pages("3 페이지"))
        assertTrue(texts.issueNumber("이슈 12"))
        assertFalse(texts.issueNumber("이슈 12개를 읽음으로 표시했습니다"))
        assertTrue(texts.position("2 of 10 issues"))
        assertTrue(texts.issueCount("1 issue"))
        assertTrue(texts.readCount("10권 중 3권 읽음"))
        assertEquals(mapOf(1 to "3", 2 to "1234"), ComicDrive.Format("Page %1\$d of %2\$,d").find("Page 3 of 1,234"))
    }

    /** 만화 이름 → 시리즈 이름 기억(제목 맞추기로: 띄어쓰기·대소문자 무시) */
    @Test
    fun remembersSeries() {
        val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("t", Context.MODE_PRIVATE)
        assertNull(ComicDrive.seriesOf(prefs, "Star Pilot 02"))
        ComicDrive.remember(prefs, mapOf("Star Pilot 02" to "Star Pilot"))
        assertEquals("Star Pilot", ComicDrive.seriesOf(prefs, "Star Pilot 02"))
        assertTrue(ComicDrive.isSeries(prefs, "Star Pilot"))
        assertFalse(ComicDrive.isSeries(prefs, "Star Pilot 02"))
    }
}

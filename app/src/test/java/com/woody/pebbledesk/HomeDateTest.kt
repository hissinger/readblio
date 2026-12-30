package com.woody.pebbledesk

import android.content.Context
import android.content.res.Configuration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.Locale

/** 홈 상단 날짜 형식(설정 › 화면 › 날짜)과 자주 쓰는 앱 격자 칸 수·앱 이름 설정 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HomeDateTest {
    /** 2026-11-16(월) */
    private val day = Calendar.getInstance().apply { clear(); set(2026, Calendar.NOVEMBER, 16, 9, 30) }.time
    private val context get() = RuntimeEnvironment.getApplication()
    private fun lang(l: AppLanguage): Context =
        context.createConfigurationContext(Configuration(context.resources.configuration).apply { setLocale(l.locale) })
    private val ko get() = lang(AppLanguage.KOREAN)
    private val en get() = lang(AppLanguage.ENGLISH)
    private val hans get() = lang(AppLanguage.CHINESE_SIMPLIFIED)
    private val hant get() = lang(AppLanguage.CHINESE_TRADITIONAL)

    @Before fun clear() {
        Storage.of(context).getSharedPreferences(HomePrefs.FILE, Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test fun `앱 언어 형식은 1_9_0 까지와 같다`() {
        assertEquals("Mon, Nov 16", HomeDate.format(DateStyle.APP, en, day, Locale.GERMANY))
        assertEquals("11월 16일 월요일", HomeDate.format(DateStyle.APP, ko, day, Locale.GERMANY))
    }

    @Test fun `일_월_년은 요일만 앱 언어로`() {
        assertEquals("Mon, 16.11.2026", HomeDate.format(DateStyle.DMY, en, day, Locale.GERMANY))
        assertEquals("Monday, 16.11.2026", HomeDate.format(DateStyle.DMY_FULL, en, day, Locale.GERMANY))
        assertEquals("월, 16.11.2026", HomeDate.format(DateStyle.DMY, ko, day, Locale.GERMANY))
        assertEquals("월요일, 16.11.2026", HomeDate.format(DateStyle.DMY_FULL, ko, day, Locale.GERMANY))
    }

    @Test fun `중국어 날짜와 일력`() {
        assertEquals("11月16日 星期一", HomeDate.format(DateStyle.APP, hans, day, Locale.GERMANY))
        assertEquals("11月16日 星期一", HomeDate.format(DateStyle.APP, hant, day, Locale.GERMANY))
        assertEquals("周一, 16.11.2026", HomeDate.format(DateStyle.DMY, hans, day, Locale.GERMANY))
        assertEquals("週一, 16.11.2026", HomeDate.format(DateStyle.DMY, hant, day, Locale.GERMANY))
        assertFalse(DateStyle.DAY_MONTH in DateStyle.choices(AppLanguage.CHINESE_SIMPLIFIED))
        assertEquals(Triple("星期一", "11月", "16"), TopBarView.dayText(hans, day))
        assertEquals(Triple("월요일", "11월", "16"), TopBarView.dayText(ko, day))
        assertEquals(Triple("Mon", "Nov", "16"), TopBarView.dayText(en, day))
    }

    @Test fun `기기 지역 형식은 안드로이드 언어·지역을 따른다`() {
        assertEquals("Mo., 16.11.2026", HomeDate.format(DateStyle.DEVICE, en, day, Locale.GERMANY))
        // 앱 언어와 상관없다
        assertEquals("Mo., 16.11.2026", HomeDate.format(DateStyle.DEVICE, ko, day, Locale.GERMANY))
        assertTrue(HomeDate.format(DateStyle.DEVICE, en, day, Locale.KOREA).contains("2026"))
    }

    @Test fun `일 월은 영어만, 한국어 화면이면 앱 언어 형식`() {
        assertEquals("Mon, 16 Nov", HomeDate.format(DateStyle.DAY_MONTH, en, day, Locale.GERMANY))
        assertEquals("11월 16일 월요일", HomeDate.format(DateStyle.DAY_MONTH, ko, day, Locale.GERMANY))
        assertTrue(DateStyle.DAY_MONTH in DateStyle.choices(AppLanguage.ENGLISH))
        assertFalse(DateStyle.DAY_MONTH in DateStyle.choices(AppLanguage.KOREAN))
    }

    @Test fun `처음은 앱 언어 형식, 모르는 값도 앱 언어 형식`() {
        val prefs = HomePrefs(context)
        assertEquals(DateStyle.APP, prefs.dateStyle)
        prefs.dateStyle = DateStyle.DEVICE
        assertEquals(DateStyle.DEVICE, HomePrefs(context).dateStyle)
        assertEquals(DateStyle.APP, DateStyle.of("iso"))
    }

    @Test fun `격자는 처음 4칸·이름 켜짐, 고를 수 없는 칸 수는 4칸`() {
        val prefs = HomePrefs(context)
        assertEquals(4, prefs.favColumns)
        assertTrue(prefs.favNames)
        prefs.favColumns = 6
        prefs.favNames = false
        assertEquals(6, HomePrefs(context).favColumns)
        assertFalse(HomePrefs(context).favNames)
        prefs.favColumns = 9
        assertEquals(4, HomePrefs(context).favColumns)
    }
}

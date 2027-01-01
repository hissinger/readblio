package com.woody.pebbledesk

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.io.File

/** BOOX 런처 안의 화면이 앱 목록에 나오기 */
@RunWith(RobolectricTestRunner::class)
class BooxScreensTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val storage = ComponentName("com.onyx", "com.onyx.Storage").flattenToShortString()

    private fun screen(name: String, label: String?, open: Boolean) = ActivityInfo().apply {
        packageName = "com.onyx"
        this.name = name
        nonLocalizedLabel = label
        exported = open
        applicationInfo = ApplicationInfo().apply { packageName = "com.onyx" }
    }

    /** 앱 목록은 한 번 읽으면 메모리와 파일에 담아 두므로, 다른 시험의 목록을 쓰지도 이 시험의 목록을 남기지도 않게 비운다. */
    @After fun clearApps() {
        AppStore::class.java.getDeclaredField("cachedApps").apply { isAccessible = true }.set(null, null)
        File(Storage.of(context).filesDir, "apps.json").delete()
    }

    @Before fun install() {
        clearApps()
        shadowOf(context.packageManager).installPackage(PackageInfo().apply {
            packageName = "com.onyx"
            applicationInfo = ApplicationInfo().apply { packageName = "com.onyx" }
            activities = arrayOf(
                screen("com.onyx.Storage", "Storage", true),
                screen("com.onyx.Usb", null, true),
                screen("com.onyx.Closed", "Closed", false),
            )
        })
    }

    @Test fun `이름이 있는 화면은 열 수 없어도 모두 앱 목록에 나온다`() {
        assertEquals(listOf("Closed", "Storage"), AppStore.load(context).filter { it.pkg == "com.onyx" }.map { it.label })
    }

    @Test fun `없어진 화면은 다른 화면으로 바뀌지 않고 자주 쓰는 앱에서 빠진다`() {
        val prefs = HomePrefs(context)
        val gone = "com.onyx/.Gone"
        prefs.favorites = setOf(storage, gone)
        AppStore.loadAndPrune(context, prefs)
        assertEquals(setOf(storage), prefs.favorites)
    }

    /** [cls] 를 눌러 띄운 화면(여럿이면 마지막 것, 그다음 `nextStartedActivity` 가 그 앞의 것) */
    private fun opened(cls: String): Intent {
        AppStore.launch(context, AppEntry(ComponentName("com.onyx", cls), "x"))
        return shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity
    }

    @Test fun `라이브러리는 그 화면이 아는 액션으로 연다`() {
        val intent = opened("com.onyx.common.library.ui.LibraryActivity")
        assertEquals("com.onyx.action.LIBRARY", intent.action)
        assertEquals("com.onyx.common.library.ui.LibraryActivity", intent.component?.className)
    }

    @Test fun `노트는 닫힌 화면 대신 BOOX 첫 화면에 열어 달라고 한다`() {
        val request = opened("com.onyx.common.note.ui.NoteActivity")
        assertEquals("com.onyx.intent.action.MAIN_ACTIVITY", request.action)
        assertEquals("com.onyx", request.`package`)
        assertEquals(null, request.component)
        assertEquals("OPEN_NOTE", JSONObject(request.getStringExtra("json")!!).getString("action"))
        // 요청 없이 먼저 띄웠다: 요청으로 띄우면 첫 화면이 앞에 올 때마다 노트를 다시 연다.
        val first = shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity
        assertEquals("com.onyx.intent.action.MAIN_ACTIVITY", first.action)
        assertEquals(false, first.hasExtra("json"))
    }

    @Test fun `그 밖의 BOOX 화면은 보통 앱처럼 연다`() {
        val intent = opened("com.onyx.common.shop.ui.ShopContainerActivity")
        assertEquals(Intent.ACTION_MAIN, intent.action)
        assertEquals("com.onyx.common.shop.ui.ShopContainerActivity", intent.component?.className)
    }
}

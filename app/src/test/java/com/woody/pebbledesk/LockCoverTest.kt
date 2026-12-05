package com.woody.pebbledesk

import android.graphics.BitmapFactory
import android.graphics.Rect
import android.net.Uri
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/** 잠금 화면 표지([LockCover]): 표지를 놓을 자리, 맨 앞 책이 바뀔 때만 다시 쓰기 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w572dp-h777dp-xhdpi")
class LockCoverTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val target by lazy { File(app.cacheDir, "cover.jpg") }

    @After fun tearDown() {
        HomePrefs(app).lockCoverUri = null
        HomePrefs(app).lockCoverName = null
        HomePrefs(app).lockCoverWritten = null
        HomePrefs(app).lockCoverInfo = false
        target.delete()
        // 시험용 Provider 의 파일·정적 값(테스트가 실패해도 다음 테스트로 넘어가지 않게)
        File(app.cacheDir, "next.jpg").delete()
        SwitchingProvider.file?.delete()
        SwitchingProvider.file = null
        SwitchingProvider.switchTo = null
        BookShelf.clearCaches()
        Db.closeForTest()
        Storage.of(app).getDatabasePath("pebble.db").parentFile?.deleteRecursively()
        File(Storage.of(app).filesDir, "books").deleteRecursively()
    }

    @Test fun fitStretchesNearRatioAndCentersOthers() {
        // 비율 차이가 8% 안이면 꽉 채운다(700×960 을 페블 1072×1456 에: 차이 약 1%)
        assertEquals(Rect(0, 0, 1072, 1456), LockCover.fit(700, 960, 1072, 1456))
        // 2:3 표지는 차이가 약 9% 라 양옆에 흰 띠를 두고 가운데
        assertEquals(Rect(51, 0, 1021, 1456), LockCover.fit(400, 600, 1072, 1456))
        // 넓은 그림은 폭에 맞추고 위아래 가운데
        assertEquals(Rect(0, 460, 1072, 996), LockCover.fit(1000, 500, 1072, 1456))
        // 좁은 그림은 높이에 맞추고 양옆 가운데
        assertEquals(Rect(354, 0, 718, 1456), LockCover.fit(250, 1000, 1072, 1456))
    }

    @Test fun writesFrontBookOnlyWhenItChanges() {
        org.robolectric.shadows.ShadowEnvironment.addExternalDir("sdcard")
        val prefs = HomePrefs(app)
        // 책이 없으면 쓰지 않는다(대체 그림은 없다)
        prefs.lockCoverUri = Uri.fromFile(target).toString()
        prefs.lockCoverName = "cover.jpg"
        assertNull(LockCover.write(app))
        assertTrue(!target.exists())

        // 표지 그림이 없는 책도 쓰지 않는다(빈 표지를 그리지 않는다, KOReader 와 같게)
        val first = BookShelf.add(app, "데미안", "헤르만 헤세")
        assertNull(LockCover.write(app))
        assertTrue(!target.exists())
        assertNull(prefs.lockCoverWritten)
        // 표지가 생기면 쓴다
        BookShelf.setCover(app, first.id, jpeg())
        assertNull(LockCover.write(app))
        val picture = BitmapFactory.decodeFile(target.path)
        // 기기 화면의 실제 크기(세로) 그대로
        val screen = android.graphics.Point().also {
            @Suppress("DEPRECATION")
            app.getSystemService(android.hardware.display.DisplayManager::class.java).getDisplay(android.view.Display.DEFAULT_DISPLAY).getRealSize(it)
        }
        assertEquals(minOf(screen.x, screen.y), picture.width)
        assertEquals(maxOf(screen.x, screen.y), picture.height)
        val written = prefs.lockCoverWritten
        assertTrue(written!!.startsWith(first.id))

        // 그대로면 다시 쓰지 않는다
        target.delete()
        assertNull(LockCover.write(app))
        assertTrue(!target.exists())

        // 맨 앞 책이 바뀌면 다시 쓴다
        val second = BookShelf.add(app, "수레바퀴 아래서", "헤르만 헤세")
        BookShelf.setCover(app, second.id, jpeg())
        assertNull(LockCover.write(app))
        assertTrue(target.length() > 0)
        assertTrue(prefs.lockCoverWritten!!.startsWith(second.id))
    }

    /** 표지 아래 글자: 앱의 다른 화면과 같게 읽는 화를 알면 % 대신 화만(막대 없이), 진행률만 알면 막대와 `42%`, 둘 다 모르면 그 줄 없이 */
    @Test fun infoFollowsAppStatusRule() {
        fun book(progress: Int, chapter: String) = ShelfBook("b", "데미안", "헤르만 헤세", null, 0L, progress = progress, chapter = chapter)
        fun lang(locale: java.util.Locale) = app.createConfigurationContext(android.content.res.Configuration(app.resources.configuration).apply { setLocale(locale) })
        val ko = lang(java.util.Locale.KOREAN)
        LockCover.infoOf(ko, book(42, "")).let {
            assertEquals(42, it.percent)
            assertEquals("42%", it.status)
        }
        LockCover.infoOf(ko, book(-1, "Ch. 485")).let {
            assertEquals(-1, it.percent)
            assertEquals("485화 읽는 중", it.status)
        }
        assertEquals("On Chapter 485", LockCover.infoOf(lang(java.util.Locale.ENGLISH), book(-1, "Ch. 485")).status)
        // 화와 진행률을 둘 다 알면 화만(홈과 같게)
        LockCover.infoOf(ko, book(17, "Ch. 485")).let {
            assertEquals(-1, it.percent)
            assertEquals("485화 읽는 중", it.status)
        }
        LockCover.infoOf(ko, book(-1, "")).let {
            assertEquals(-1, it.percent)
            assertNull(it.status)
            assertEquals("데미안", it.title)
            assertEquals("헤르만 헤세", it.author)
        }
    }

    /** 제목·진행률을 켜면 진행률만 바뀌어도 다시 쓴다(끄면 표지가 그대로면 쓰지 않는다) */
    @Test fun infoRewritesWhenProgressChanges() {
        org.robolectric.shadows.ShadowEnvironment.addExternalDir("sdcard")
        val prefs = HomePrefs(app)
        prefs.lockCoverUri = Uri.fromFile(target).toString()
        prefs.lockCoverName = "cover.jpg"
        val book = BookShelf.add(app, "데미안", "헤르만 헤세")
        BookShelf.setCover(app, book.id, jpeg())
        assertNull(LockCover.write(app))

        // 꺼져 있으면 진행률이 바뀌어도 쓰지 않는다
        BookShelf.updateStatus(app, book.id, 17, -1)
        target.delete()
        assertNull(LockCover.write(app))
        assertTrue(!target.exists())

        // 켜면 쓰고, 진행률이 바뀌면 다시 쓴다
        prefs.lockCoverInfo = true
        assertNull(LockCover.write(app))
        assertTrue(target.length() > 0)
        target.delete()
        BookShelf.updateStatus(app, book.id, 18, -1)
        assertNull(LockCover.write(app))
        assertTrue(target.length() > 0)
    }

    /**
     * 쓰는 사이 사용자가 다른 파일을 고르면(설정 화면의 `choose` 가 "마지막으로 쓴 것"을 비운 뒤) 앞 쓰기가 그 기록을 다시 채우지 않는다:
     * 채우면 새 파일의 첫 쓰기가 "이미 쓴 것"으로 건너뛰어진다. 앞 파일을 여는 순간 다른 파일로 바꾸는 시험용 Provider 로 끼어들기를 흉내 낸다.
     */
    @Test fun fileChangedWhileWritingIsNotSkipped() {
        org.robolectric.shadows.ShadowEnvironment.addExternalDir("sdcard")
        val prefs = HomePrefs(app)
        val next = File(app.cacheDir, "next.jpg").also { it.delete() }
        SwitchingProvider.file = File(app.cacheDir, "old.jpg")
        SwitchingProvider.switchTo = Uri.fromFile(next).toString()
        org.robolectric.Robolectric.setupContentProvider(SwitchingProvider::class.java, SwitchingProvider.AUTHORITY)
        prefs.lockCoverUri = "content://${SwitchingProvider.AUTHORITY}/old.jpg"
        prefs.lockCoverName = "old.jpg"
        BookShelf.setCover(app, BookShelf.add(app, "데미안", "헤르만 헤세").id, jpeg())

        // 앞 파일에는 썼지만, 그사이 고른 파일이 바뀌어 기록은 남기지 않는다
        assertNull(LockCover.write(app))
        assertTrue(SwitchingProvider.file!!.length() > 0)
        assertEquals(Uri.fromFile(next).toString(), prefs.lockCoverUri)
        assertNull(prefs.lockCoverWritten)

        // 그래서 새 파일에 바로 쓴다
        assertNull(LockCover.write(app))
        assertTrue(next.length() > 0)
        assertTrue(prefs.lockCoverWritten != null)
    }

    /** 표지 그림 하나(2:3, JPEG) */
    private fun jpeg(): ByteArray = java.io.ByteArrayOutputStream().also { out ->
        android.graphics.Bitmap.createBitmap(200, 300, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.RED) }
            .compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, out)
    }.toByteArray()

    /** 열릴 때 설정의 잠금 화면 표지 파일을 [switchTo] 로 바꾸고(사용자가 그 순간 다른 파일을 고른 것처럼) [file] 을 내주는 시험용 Provider */
    class SwitchingProvider : android.content.ContentProvider() {
        override fun onCreate() = true
        override fun openFile(uri: Uri, mode: String): android.os.ParcelFileDescriptor {
            HomePrefs(context!!).lockCoverUri = switchTo
            return android.os.ParcelFileDescriptor.open(file!!, android.os.ParcelFileDescriptor.parseMode(mode))
        }
        override fun query(uri: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?): android.database.Cursor? = null
        override fun getType(uri: Uri): String = "image/jpeg"
        override fun insert(uri: Uri, values: android.content.ContentValues?): Uri? = null
        override fun delete(uri: Uri, s: String?, a: Array<String>?) = 0
        override fun update(uri: Uri, values: android.content.ContentValues?, s: String?, a: Array<String>?) = 0

        companion object {
            const val AUTHORITY = "test.lockcover"
            var file: File? = null
            var switchTo: String? = null
        }
    }
}

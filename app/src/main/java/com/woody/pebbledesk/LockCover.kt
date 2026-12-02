package com.woody.pebbledesk

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Point
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.view.Display

/**
 * 잠금 화면 표지(설정 › 잠금 화면 그림 › 책 표지): 홈 맨 앞 책의 표지를 사용자가 고른 그림 파일 하나에 덮어쓴다(KOReader 의 Cover image 플러그인과 같은 방식).
 * 기기 설정에서 그 파일을 잠금(대기) 화면 그림으로 골라 두면, 이북 앱에서 다른 책을 열 때 잠금 화면 표지가 바뀐다. 다만 기기가 그 파일을 다시 읽어야 바뀐다:
 * BOOX C69 3.2.2 는 바뀐다는 사용자 답이 있고, Faust5 3.3.2 는 고를 때 시스템 폴더로 복사해 다시 골라야 할 것으로 본다(docs/DEVICES.md › 슬립·종료 그림).
 * 파일은 시스템 파일 고르기 창으로 받아(새로 만들기 `CREATE_DOCUMENT` · 있는 파일 `OPEN_DOCUMENT`) 그 파일 하나의 쓰기 권한만 남긴다(모든 파일 액세스는 쓰지 않는다).
 * 책이 없으면 그대로 둔다(대체 그림은 두지 않는다, 2026-12-02 사용자 결정).
 */
object LockCover {
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var app: Context? = null
    private val sync = Runnable { app?.let { c -> Bg.run({ write(c) }) {} } }

    /** 고른 파일의 이름(설정 줄 값). 고르지 않았으면 null */
    fun name(context: Context): String? = HomePrefs(context).lockCoverName

    /** 파일을 받았다: 새 파일의 쓰기 권한을 남기고(받지 못하면 예외, 쓰던 파일 그대로) 전 파일의 권한은 돌려준 뒤 바로 쓴다(쓰지 못하면 예외). */
    fun choose(context: Context, uri: Uri) {
        val resolver = context.contentResolver
        resolver.takePersistableUriPermission(uri, FLAGS)
        val prefs = HomePrefs(context)
        prefs.lockCoverUri?.let { old -> if (old != uri.toString()) runCatching { resolver.releasePersistableUriPermission(Uri.parse(old), FLAGS) } }
        prefs.lockCoverUri = uri.toString()
        prefs.lockCoverName = displayName(context, uri)
        prefs.lockCoverWritten = null
        write(context)?.let { throw it }
    }

    /** 그만 쓰기: 권한만 돌려준다(파일은 지우지 않는다, 기기 잠금 화면이 쓰고 있을 수 있다). */
    fun clear(context: Context) {
        val prefs = HomePrefs(context)
        prefs.lockCoverUri?.let { runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(it), FLAGS) } }
        prefs.lockCoverUri = null
        prefs.lockCoverName = null
        prefs.lockCoverWritten = null
    }

    /**
     * 읽고 있는 책이나 표지가 바뀌었다([BookShelf]): 잠깐 뒤 한 번 맨 앞 책을 보고 바뀌었으면 쓴다
     * (책을 넣고 표지를 잘라 오기까지 잇따라 바뀌어도 한 번만, 바꾸는 쪽의 잠금·트랜잭션이 끝난 뒤에).
     */
    fun changed(context: Context) {
        if (HomePrefs(context).lockCoverUri == null) return
        app = context.applicationContext
        main.removeCallbacks(sync)
        main.postDelayed(sync, DELAY_MS)
    }

    /**
     * 맨 앞 책(홈에서 숨긴 책은 빼고)의 표지를 파일에 쓴다. 지난번에 쓴 책·표지·화면 크기와 같으면 쓰지 않는다. 쓰지 못했으면 그 오류, 아니면 null.
     * 화면 스레드에서 부르지 않는다.
     */
    @Synchronized fun write(context: Context): Throwable? {
        val prefs = HomePrefs(context)
        val uri = prefs.lockCoverUri?.let(Uri::parse) ?: return null
        val book = BookShelf.onHome(context).firstOrNull() ?: return null
        val size = screenSize(context)
        val stamp = "${book.id}@${book.updatedAt}@${BookShelf.coverStamp(context, book.id)}@${size.x}x${size.y}"
        if (stamp == prefs.lockCoverWritten) return null
        val png = prefs.lockCoverName.orEmpty().endsWith(".png", ignoreCase = true)
        val written = runCatching {
            val picture = render(context, book, size.x, size.y)
            try {
                val resolver = context.contentResolver
                // `wt` 로 비우고 쓴다(앞 그림보다 작아도 끝이 남지 않게). `wt` 를 받지 않는 곳이면 `w`
                val out = runCatching { resolver.openOutputStream(uri, "wt") }.getOrNull() ?: resolver.openOutputStream(uri, "w")
                out!!.use { picture.compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, QUALITY, it) }
            } finally {
                picture.recycle()
            }
        }
        // 그리거나 쓰지 못했으면(메모리·파일을 지웠거나 권한이 풀림) 기기 정보 › 기록 보기에 한 줄 남기고, 다음에 바뀔 때 다시 해 본다
        written.exceptionOrNull()?.let { e ->
            WatchLog.add(context, WatchLog.Kind.NOTE, arg = "lock cover failed ${e.javaClass.simpleName}: ${e.message.orEmpty().take(80)}")
            return e
        }
        // 쓰는 사이 다른 파일을 골랐거나 그만 쓰기를 했으면 남기지 않는다(새 파일의 첫 쓰기를 이미 쓴 것으로 건너뛰지 않게)
        if (prefs.lockCoverUri == uri.toString()) prefs.lockCoverWritten = stamp
        return null
    }

    /**
     * 화면 크기([w]×[h], 세로) 그림: 흰 바탕 가운데에 표지를 화면에 맞춰(비율이 거의 같으면 꽉 채워). 화면 대비 보정·완독 띠는 넣지 않는다(시스템이 그린다).
     * 표지 그림이 없으면 제목으로 그린 빈 표지([BlankCover]).
     */
    private fun render(context: Context, book: ShelfBook, w: Int, h: Int): Bitmap {
        val cover = BookShelf.shareCover(context, book, w, gray = false)
            ?: BlankCover.draw(book.title, book.author, book.app?.let { AppStore.find(context, it)?.label }, w)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(out).apply {
            drawColor(Color.WHITE)
            drawBitmap(cover, null, fit(cover.width, cover.height, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
        }
        cover.recycle()
        return out
    }

    /** [iw]×[ih] 그림을 [w]×[h] 에 놓을 자리: 비율 차이가 [STRETCH] 보다 작으면 꽉 채우고(조금 늘림), 아니면 가운데에 맞춤 */
    internal fun fit(iw: Int, ih: Int, w: Int, h: Int): Rect {
        val ratio = (iw.toFloat() / ih) / (w.toFloat() / h)
        if (kotlin.math.abs(1 - ratio) < STRETCH) return Rect(0, 0, w, h)
        val scale = minOf(w.toFloat() / iw, h.toFloat() / ih)
        val sw = (iw * scale).toInt()
        val sh = (ih * scale).toInt()
        val left = (w - sw) / 2
        val top = (h - sh) / 2
        return Rect(left, top, left + sw, top + sh)
    }

    /** 기기 화면의 실제 픽셀(세로로: 짧은 변 × 긴 변) */
    private fun screenSize(context: Context): Point {
        val p = Point()
        @Suppress("DEPRECATION")
        context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY).getRealSize(p)
        return Point(minOf(p.x, p.y), maxOf(p.x, p.y))
    }

    private fun displayName(context: Context, uri: Uri): String =
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment.orEmpty().substringAfterLast('/')

    private const val FLAGS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    private const val DELAY_MS = 1500L
    private const val QUALITY = 90
    /** KOReader 의 기본값(늘려 채우는 비율 차이 8%) */
    private const val STRETCH = 0.08f
}

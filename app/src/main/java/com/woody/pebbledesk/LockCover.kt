package com.woody.pebbledesk

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Point
import android.graphics.Rect
import android.graphics.RectF
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.view.Display
import java.util.Locale

/**
 * 잠금 화면 표지(설정 › 잠금 화면 › 책 표지): 홈 맨 앞 책의 표지를 사용자가 고른 그림 파일 하나에 덮어쓴다(KOReader 의 Cover image 플러그인과 같은 방식).
 * 기기 설정에서 그 파일을 잠금(대기) 화면 그림으로 골라 두면, 이북 앱에서 다른 책을 열 때 잠금 화면 표지가 바뀐다. 다만 기기가 그 파일을 다시 읽어야 바뀐다:
 * BOOX C69 3.2.2 는 바뀐다는 사용자 답이 있고, Faust5 3.3.2 는 고를 때 시스템 폴더로 복사해 다시 골라야 할 것으로 본다(docs/DEVICES.md › 슬립·종료 그림).
 * 파일은 시스템 파일 고르기 창으로 받아(새로 만들기 `CREATE_DOCUMENT` · 있는 파일 `OPEN_DOCUMENT`) 그 파일 하나의 쓰기 권한만 남긴다(모든 파일 액세스는 쓰지 않는다).
 * 책이 없거나 맨 앞 책에 표지 그림이 없으면 그대로 둔다(대체 그림·제목으로 그린 빈 표지는 쓰지 않는다, KOReader 와 같게. 2026-12-02 사용자 결정).
 * `제목 · 진행률` 을 켜면([HomePrefs.lockCoverInfo], 2026-12-03 사용자 결정) 표지 아래에 제목·저자·진행률 막대·`42%`(화를 알면 `485화 읽는 중`)를 그린다.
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
     * 맨 앞 책(홈에서 숨긴 책은 빼고)의 표지를 파일에 쓴다. 지난번에 쓴 책·표지·화면 크기와 같거나 표지 그림이 없으면 쓰지 않는다
     * (표지가 없으면 남기지 않아 표지가 생기면 쓴다. 그사이 새로 만든 파일은 빈 채로 둔다, KOReader 와 같게). 쓰지 못했으면 그 오류, 아니면 null.
     * 화면 스레드에서 부르지 않는다.
     */
    @Synchronized fun write(context: Context): Throwable? {
        val prefs = HomePrefs(context)
        val uri = prefs.lockCoverUri?.let(Uri::parse) ?: return null
        val book = BookShelf.onHome(context).firstOrNull() ?: return null
        val size = screenSize(context)
        val info = prefs.lockCoverInfo
        // 제목·진행률을 그리면 그 글자(앱 언어로)가 바뀌어도 다시 쓴다
        val text = if (info) "@${book.title}@${book.author}@${book.progress}@${book.chapter}@${HomePrefs.isEnglish(context)}" else ""
        val stamp = "${book.id}@${book.updatedAt}@${BookShelf.coverStamp(context, book.id)}@${size.x}x${size.y}$text"
        if (stamp == prefs.lockCoverWritten) return null
        val png = prefs.lockCoverName.orEmpty().endsWith(".png", ignoreCase = true)
        val written = runCatching {
            val cover = BookShelf.shareCover(context, book, size.x, gray = false) ?: return null
            val picture = render(cover, size.x, size.y, if (info) infoOf(localized(context), book) else null)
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
     * 표지 아래 글자: 제목·저자, 막대에 그릴 진행률([percent], 없으면 -1), 맨 아래 줄 [status]. 앱의 다른 화면과 같게([bookStatus]) 읽는 화를 알면
     * % 대신 화만 `485화 읽는 중`(홈 맨 앞 책과 같은 글자, 막대 없이), 아니면 진행률 `42%`, 둘 다 모르면 막대·그 줄 없이.
     */
    internal class Info(val title: String, val author: String, val percent: Int, val status: String?)

    internal fun infoOf(context: Context, book: ShelfBook): Info = when {
        book.chapter.isNotEmpty() -> Info(book.title, book.author, -1, context.getString(R.string.chapter_reading, context.chapterText(book.chapter)))
        book.percentShown -> Info(book.title, book.author, book.progress, "${book.progress}%")
        else -> Info(book.title, book.author, -1, null)
    }

    /** 앱 언어(설정의 언어)로 글자를 꺼낼 Context: 이 쓰기는 화면 밖(Application)에서도 불린다 */
    private fun localized(context: Context): Context = context.createConfigurationContext(Configuration(context.resources.configuration).apply {
        setLocale(if (HomePrefs.isEnglish(context)) Locale.ENGLISH else Locale.KOREAN)
    })

    /**
     * 화면 크기([w]×[h], 세로) 그림: 흰 바탕 가운데에 [cover] 를 화면에 맞춰(비율이 거의 같으면 꽉 채워). 화면 대비 보정·완독 띠는 넣지 않는다(시스템이 그린다).
     * [info] 가 있으면 [drawWithInfo]. [cover] 는 정리한다.
     */
    private fun render(cover: Bitmap, w: Int, h: Int, info: Info?): Bitmap {
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(out).apply {
            drawColor(Color.WHITE)
            if (info == null) drawBitmap(cover, null, fit(cover.width, cover.height, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
            else drawWithInfo(this, cover, info, w, h)
        }
        cover.recycle()
        return out
    }

    /**
     * 표지(화면 폭의 [COVER_WIDTH] 까지, 비율 그대로) 아래에 제목·저자·진행률 막대·`42%`(화를 알면 `485화 읽는 중`)를 가운데 맞춰 쌓고, 그 묶음을 화면 위아래 가운데에
     * (2026-12-03 사용자 결정). 글자가 길어 높이가 모자라면 표지를 줄인다. 크기는 화면 폭 572dp 기준.
     */
    private fun drawWithInfo(canvas: Canvas, cover: Bitmap, info: Info, w: Int, h: Int) {
        val u = w / DESIGN_WIDTH_DP
        val textW = (w - 2 * MARGIN_DP * u).toInt()
        fun paint(sp: Float, color: Int, bold: Boolean) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = sp * u; this.color = color; typeface = if (bold) Ui.bold else Ui.regular
        }
        fun layout(s: String, paint: TextPaint, lines: Int): StaticLayout =
            StaticLayout.Builder.obtain(s, 0, s.length, paint, textW).setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END).build()
        val title = layout(info.title, paint(TITLE_SP, Ui.BLACK, true), 2)
        val author = info.author.ifBlank { null }?.let { layout(it, paint(AUTHOR_SP, Ui.GRAY, false), 1) }
        val status = info.status?.let { layout(it, paint(STATUS_SP, Ui.GRAY, false), 1) }
        val bar = info.percent >= 0
        val textH = title.height + (author?.let { AUTHOR_GAP_DP * u + it.height } ?: 0f) +
            (if (bar) BAR_TOP_DP * u + BAR_DP * u else 0f) + (status?.let { (if (bar) BAR_GAP_DP else BAR_TOP_DP) * u + it.height } ?: 0f)
        // 표지: 폭은 화면의 [COVER_WIDTH] 까지, 높이는 위아래 여백과 글자를 뺀 만큼까지
        val maxW = w * COVER_WIDTH
        val maxH = maxOf(1f, h - 2 * EDGE_DP * u - COVER_GAP_DP * u - textH)
        val scale = minOf(maxW / cover.width, maxH / cover.height)
        val cw = cover.width * scale
        val ch = cover.height * scale
        var y = (h - (ch + COVER_GAP_DP * u + textH)) / 2
        canvas.drawBitmap(cover, null, RectF((w - cw) / 2, y, (w + cw) / 2, y + ch), Paint(Paint.FILTER_BITMAP_FLAG))
        y += ch + COVER_GAP_DP * u
        val left = MARGIN_DP * u
        fun put(l: StaticLayout) {
            canvas.save(); canvas.translate(left, y); l.draw(canvas); canvas.restore()
            y += l.height
        }
        put(title)
        author?.let { y += AUTHOR_GAP_DP * u; put(it) }
        if (bar) {
            // 가는 선 위에 읽은 만큼 굵은 막대(선 가운데에 맞춰)
            y += BAR_TOP_DP * u
            val barW = w * BAR_WIDTH
            val x0 = (w - barW) / 2
            val mid = y + BAR_DP * u / 2
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Ui.GRAY }
            canvas.drawRect(RectF(x0, mid - u / 2, x0 + barW, mid + u / 2), p)
            p.color = Ui.BLACK
            canvas.drawRect(RectF(x0, mid - BAR_DP * u / 2, x0 + barW * info.percent.coerceIn(0, 100) / 100f, mid + BAR_DP * u / 2), p)
            y += BAR_DP * u
        }
        status?.let { y += (if (bar) BAR_GAP_DP else BAR_TOP_DP) * u; put(it) }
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
    // 표지 아래 글자(dp·sp, 화면 폭 572dp 기준)
    private const val DESIGN_WIDTH_DP = 572f
    /** 표지 폭의 최대(화면 폭에 대한 비율) */
    private const val COVER_WIDTH = 0.6f
    /** 묶음 위아래 최소 여백 */
    private const val EDGE_DP = 24f
    private const val MARGIN_DP = 48f
    private const val COVER_GAP_DP = 20f
    private const val TITLE_SP = 24f
    private const val AUTHOR_SP = 16f
    private const val AUTHOR_GAP_DP = 8f
    private const val STATUS_SP = 13f
    private const val BAR_TOP_DP = 18f
    private const val BAR_DP = 4f
    private const val BAR_GAP_DP = 10f
    /** 막대 폭(화면 폭에 대한 비율) */
    private const val BAR_WIDTH = 0.5f
    /** KOReader 의 기본값(늘려 채우는 비율 차이 8%) */
    private const val STRETCH = 0.08f
}

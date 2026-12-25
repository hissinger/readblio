package com.woody.pebbledesk

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.DocumentsContract
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** 투명배경이미지의 그림자: 없음, 또는 떨어지는 쪽([dir]: 왼쪽 −1 · 오른쪽 1, 늘 아래로) */
enum class ArtShadow(val key: String, val label: Int, val dir: Int) {
    NONE("none", R.string.none, 0),
    LEFT("left", R.string.screen_art_shadow_left, -1),
    RIGHT("right", R.string.screen_art_shadow_right, 1);

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: NONE
    }
}

/**
 * 투명배경이미지(설정 › 투명배경이미지): 이북 앱 읽는 화면에 띄운 단추([ScreenArtButton])를 누르면 지금 화면을 찍어 미리 고른 투명 그림(PNG)을 얹고,
 * 사용자가 고른 폴더에 PNG 로 저장한다(2026-12-01 사용자 결정: 그림은 투명 그림 하나, 바탕 그림·지우기는 두지 않는다).
 * 화면 캡처는 자동 추가 서비스(접근성)의 것이라 안드로이드 11 부터, 캡처를 막는 앱(읽는 화면이 검게 찍힘)에서는 만들지 않는다.
 * 고른 투명 그림은 기기 보호 저장소에 복사해 둔다(원본을 지우거나 옮겨도 그대로).
 */
object ScreenArt {
    private const val OVERLAY = "screen_art.png"

    /** 화면 캡처가 되는 기기인가(접근성 `takeScreenshot`) */
    val supported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    private fun overlayFile(context: Context) = File(Storage.of(context).filesDir, OVERLAY)

    fun hasOverlay(context: Context) = overlayFile(context).isFile

    /** 단추를 띄울 수 있는가: 켜 두었고, 투명 그림과 쓸 수 있는 저장할 폴더가 있다 */
    fun ready(context: Context): Boolean =
        supported && HomePrefs(context).screenArtButton && hasOverlay(context) && writableFolder(context) != null

    /** 고른 폴더(문서 트리 주소). 쓰기 권한이 남아 있지 않으면(받지 못했거나 시스템이 거둠) null: 단추를 띄우지 않고 설정에 `없음` 으로 보인다. */
    private fun writableFolder(context: Context): Uri? {
        val tree = HomePrefs(context).screenArtFolder?.let(Uri::parse) ?: return null
        return tree.takeIf { context.contentResolver.persistedUriPermissions.any { it.uri == tree && it.isWritePermission } }
    }

    /** 고른 투명 그림을 복사한다(뒤에서 부른다). 화면 긴 변까지만 줄이고(키우지 않는다) 투명한 곳은 그대로 PNG 로. 읽지 못하면 예외. */
    fun saveOverlay(context: Context, uri: Uri) {
        val dst = overlayFile(context)
        val long = Resources.getSystem().displayMetrics.let { max(it.widthPixels, it.heightPixels) }
        val bmp = PickImage.decode(context, uri, keepAlpha = true) { w, h -> long.toFloat() / max(w, h) }
        // 반쯤 쓴 파일이 남지 않게 다른 이름으로 다 쓴 뒤 바꾼다(실패하면 지운다)
        val tmp = File(dst.parentFile, "${dst.name}.tmp")
        try {
            tmp.outputStream().use { if (!bmp.compress(Bitmap.CompressFormat.PNG, 100, it)) error("compress") }
            if (!tmp.renameTo(dst)) error("rename")
        } finally {
            bmp.recycle()
            tmp.delete()
        }
    }

    /**
     * 캡처를 막은 창은 검게 찍힌다: 가운데 80% 에서 고르게 뽑은 점이 모두 같은 어두운 색이면 막힌 것으로 본다.
     * 어두운 바탕의 읽는 화면도 글자가 있어 점이 갈리고, 흰 빈 쪽(장 끝)은 막힌 것이 아니다.
     */
    fun blank(shot: Bitmap): Boolean {
        val first = shot.getPixel(shot.width / 2, shot.height / 2)
        if (maxOf(Color.red(first), Color.green(first), Color.blue(first)) > DARK) return false
        for (i in 0 until SAMPLES) for (j in 0 until SAMPLES) {
            val x = (shot.width * (0.1f + 0.8f * i / (SAMPLES - 1))).toInt().coerceIn(0, shot.width - 1)
            val y = (shot.height * (0.1f + 0.8f * j / (SAMPLES - 1))).toInt().coerceIn(0, shot.height - 1)
            if (shot.getPixel(x, y) != first) return false
        }
        return true
    }

    /**
     * 찍은 화면 위에 투명 그림을 얹는다. 크기는 찍은 화면 그대로, 그림은 화면을 채워 가운데 자르기.
     * `그림자` 를 골랐으면([HomePrefs.screenArtShadow]) 그림 모양대로 그쪽 아래에 부드러운 그림자를 먼저 깐다.
     * 투명 그림을 읽지 못하면 예외(그림 없는 캡처만 조용히 저장하지 않는다).
     */
    fun compose(context: Context, shot: Bitmap): Bitmap {
        val overlay = BitmapFactory.decodeFile(overlayFile(context).path) ?: error("overlay")
        val w = shot.width
        val h = shot.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawBitmap(shot, 0f, 0f, null)
        val prefs = HomePrefs(context)
        val side = prefs.screenArtShadow
        if (side != ArtShadow.NONE) drawShadow(canvas, overlay, w, h, side, if (prefs.palette.color) SHADOW_ALPHA else SHADOW_ALPHA_MONO)
        drawCover(canvas, overlay, w, h)
        overlay.recycle()
        return out
    }

    /**
     * [bmp] 의 불투명한 곳 모양으로 그림자를 그린다. 화면에 놓일 크기로 먼저 그린 뒤 흐려, 투명 그림의 해상도와 관계없이 그림자 크기가 같다
     * (화면 짧은 변 [Ui.DESIGN_WIDTH_DP]dp 기준). 반투명한 곳은 그만큼 옅다.
     * 화면 끝에 닿은 그림은 끝의 모양이 밖으로 이어진 것으로 보고 사방으로 넓혀 그린다(옮긴 그림자가 화면 끝에서 끊기지 않게).
     */
    private fun drawShadow(canvas: Canvas, bmp: Bitmap, w: Int, h: Int, side: ArtShadow, strength: Int) {
        val dp = min(w, h) / Ui.DESIGN_WIDTH_DP.toFloat()
        val pad = ceil((SHADOW_X_DP + 2 * SHADOW_BLUR_DP) * dp).toInt()
        val s = max(w.toFloat() / bmp.width, h.toFloat() / bmp.height)
        val cover = Matrix().apply { setScale(s, s); postTranslate(pad + (w - bmp.width * s) / 2, pad + (h - bmp.height * s) / 2) }
        val placed = Bitmap.createBitmap(w + 2 * pad, h + 2 * pad, Bitmap.Config.ARGB_8888)
        Canvas(placed).drawPaint(Paint(Paint.FILTER_BITMAP_FLAG).apply {
            shader = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(cover) }
        })
        val at = IntArray(2)
        val shadow = placed.extractAlpha(Paint().apply { maskFilter = BlurMaskFilter(SHADOW_BLUR_DP * dp, BlurMaskFilter.Blur.NORMAL) }, at)
        placed.recycle()
        val paint = Paint().apply { color = Color.BLACK; alpha = strength }
        canvas.drawBitmap(shadow, at[0] - pad + side.dir * SHADOW_X_DP * dp, at[1] - pad + SHADOW_Y_DP * dp, paint)
        shadow.recycle()
    }

    /** [bmp] 를 w×h 에 채워(가운데 자르기) 그린다 */
    private fun drawCover(canvas: Canvas, bmp: Bitmap, w: Int, h: Int) =
        canvas.drawBitmap(bmp, Wallpaper.crop(bmp.width, bmp.height, w, h), Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG))

    /**
     * [bmp] 를 고른 폴더에 `Readblio-20261201-213045.png` 로 저장하고 저장된 파일 이름을 돌려준다(뒤에서 부른다). 같은 이름이 있으면
     * 폴더 쪽이 이름을 바꿔(`… (1).png`) 저장하므로 실제 이름을 다시 읽는다. 실패하면 예외.
     */
    fun saveToFolder(context: Context, bmp: Bitmap): String {
        val tree = writableFolder(context) ?: error("no folder")
        val resolver = context.contentResolver
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val name = "Readblio-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val doc = DocumentsContract.createDocument(resolver, parent, "image/png", name) ?: error("create")
        try {
            resolver.openOutputStream(doc)?.use { if (!bmp.compress(Bitmap.CompressFormat.PNG, 100, it)) error("compress") } ?: error("open")
        } catch (e: Exception) {
            runCatching { DocumentsContract.deleteDocument(resolver, doc) }
            throw e
        }
        return displayName(context, doc) ?: "$name.png"
    }

    /** 문서의 표시 이름(읽지 못하면 null) */
    private fun displayName(context: Context, doc: Uri): String? = runCatching {
        context.contentResolver.query(doc, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull()

    /** 고른 폴더의 이름(설정 줄에 보인다, 쓸 수 없으면 null). 폴더 이름을 읽지 못하면 트리 이름(`primary:Pictures` 의 뒤). */
    fun folderName(context: Context): String? {
        val tree = writableFolder(context) ?: return null
        val id = runCatching { DocumentsContract.getTreeDocumentId(tree) }.getOrNull() ?: return null
        return displayName(context, DocumentsContract.buildDocumentUriUsingTree(tree, id)) ?: id.substringAfter(':').ifEmpty { id }
    }

    /** 그림자([drawShadow]): 옆·아래로 옮기는 거리, 흐리는 반지름, 진하기(0~255, 약 30%). 사용자가 보낸 참고 사진(컬러 기기)의 그림자를 재서 맞췄다 */
    private const val SHADOW_X_DP = 9f
    private const val SHADOW_Y_DP = 4f
    private const val SHADOW_BLUR_DP = 4f
    private const val SHADOW_ALPHA = 77
    /** 흑백 테마의 진하기(약 45%): 흑백 전자잉크에서는 30% 가 옅어 보인다(페블, 2026-12-26 사용자 결정) */
    private const val SHADOW_ALPHA_MONO = 115
    /** 가운데 80% 에서 가로·세로로 뽑는 점 수([blank]) */
    private const val SAMPLES = 24
    /** 막힌 캡처로 볼 만큼 어두운 색의 가장 밝은 값([blank]) */
    private const val DARK = 32
}

/**
 * 이북 앱 읽는 화면 오른쪽 아래에 뜨는 투명배경이미지 단추(접근성 덧창, 따로 권한이 없다). 단추 자리만 누르기를 받고 나머지는 이북 앱으로 간다.
 * 이 앱의 홈이 앞에 있고 메뉴·창이 없을 때도 띄운다(홈 화면을 바탕으로). 홈은 화면이 꽉 차 있어 하단 줄 안, 설정 아이콘 왼쪽 빈자리에.
 * 서비스가 이북 앱 알림을 받을 때마다 [update] 하고, 단추를 켜 두었고 맨 앞이 이북 앱인 동안은 [RECHECK_MS] 마다 다시 본다
 * (다른 앱으로 가도 이북 앱 알림은 오지 않고, 메뉴를 닫고 읽는 화면으로 돌아올 때 알림이 없는 앱도 있다). 화면이 꺼져 있으면 보지 않고 쉰다.
 * 누르면 단추를 거두고 화면이 다시 그려질 때까지 기다린 뒤 찍어([shoot]) 합성·저장하고 결과를 짧게 알린다.
 */
class ScreenArtButton(
    private val context: Context,
    /** 지금 맨 앞이 자동 추가가 지켜보는 이북 앱인가 */
    private val frontReader: () -> Boolean,
    /** 지금 맨 앞이 이 앱의 홈인가(메뉴·창 없이) */
    private val frontHome: () -> Boolean,
    /** 지금 맨 앞이 이북 앱의 읽는 화면인가 */
    private val frontViewer: () -> Boolean,
    /** 화면을 한 번 찍는다(실패하면 null, 메인 스레드) */
    private val shoot: ((Bitmap?) -> Unit) -> Unit,
) {
    private val handler = Handler(Looper.getMainLooper())
    private val wm = context.getSystemService(WindowManager::class.java)
    private var view: View? = null
    /** 떠 있는 단추가 홈 자리(하단 줄 위)인가 */
    private var onHome = false
    /** 찍고 저장하는 중(그동안 단추를 띄우지 않는다) */
    private var busy = false
    private val recheck = Runnable { update() }
    /** 화면이 켜지면 다시 본다(꺼져 있는 동안은 보지 않고, 켜질 때 이북 앱 알림이 오지 않기도 한다) */
    private val screenOn = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = update()
    }
    private var listening = false
    private var lastCheck = 0L
    /** 서비스가 끝났다(저장이 끝나 [done] 이 불려도 다시 띄우지 않는다) */
    private var closed = false

    /** 이북 앱의 알림: 화면이 바뀌었으면 바로, 내용만 바뀐 것(읽는 화면이 서재 안에 뜨는 앱)이면 [EVENT_CHECK_MS] 에 한 번 본다 */
    fun onEvent(screenChanged: Boolean) {
        val now = System.currentTimeMillis()
        if (!screenChanged && now - lastCheck < EVENT_CHECK_MS) return
        update()
    }

    fun update() {
        if (closed) return
        lastCheck = System.currentTimeMillis()
        handler.removeCallbacks(recheck)
        val ready = ScreenArt.ready(context)
        if (ready && !listening) listening = runCatching { context.registerReceiver(screenOn, IntentFilter(Intent.ACTION_SCREEN_ON)) }.isSuccess
        val awake = context.getSystemService(PowerManager::class.java)?.isInteractive != false
        val home = ready && awake && frontHome()
        when {
            busy || !ready || !awake -> hide()
            home -> show(home = true)
            frontViewer() -> show(home = false)
            else -> hide()
        }
        // 홈은 앞에 오고 갈 때 홈이 알려 주므로 이북 앱이 앞일 때만 다시 본다
        if (ready && awake && !home && (view != null || frontReader())) handler.postDelayed(recheck, RECHECK_MS)
    }

    fun close() {
        closed = true
        handler.removeCallbacksAndMessages(null)
        if (listening) runCatching { context.unregisterReceiver(screenOn) }
        listening = false
        hide()
    }

    private fun show(home: Boolean) {
        if (view != null && onHome == home) return
        hide()
        val density = context.resources.displayMetrics.density
        // 읽는 화면: 오른쪽 아래 모서리(크레마 패널의 가려지는 아래 8px 보다 넉넉히 띄운다).
        // 홈: 하단 줄 안, 설정 아이콘 왼쪽에 줄 아이콘에 맞춰 조금 작게, 줄 높이 가운데(가려지는 8px 에 걸리지 않게)
        val sizeDp = if (home) HOME_SIZE_DP else SIZE_DP
        val size = (sizeDp * density).roundToInt()
        val x = ((if (home) HOME_RIGHT_DP else MARGIN_DP) * density).roundToInt()
        val y = ((if (home) (Ui.FOOTER_DP - HOME_SIZE_DP) / 2f else MARGIN_DP.toFloat()) * density).roundToInt()
        val v = ButtonView(context).apply { setOnClickListener { press() } }
        val lp = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.END
            this.x = x
            this.y = y
        }
        if (runCatching { wm.addView(v, lp) }.isSuccess) { view = v; onHome = home }
    }

    private fun hide() {
        val v = view ?: return
        view = null
        runCatching { wm.removeView(v) }
    }

    private fun press() {
        busy = true
        hide()
        // 단추가 빠진 화면이 다시 그려진 뒤(전자잉크 갱신 포함) 찍는다
        handler.postDelayed({ take(retry = true) }, SETTLE_MS)
    }

    private fun take(retry: Boolean) {
        shoot { shot ->
            when {
                // 1초에 한 번만 찍을 수 있다(자동 추가가 표지를 막 찍었으면): 한 번 더
                shot == null && retry -> handler.postDelayed({ take(retry = false) }, RETRY_MS)
                shot == null -> fail("screenshot", null)
                ScreenArt.blank(shot) -> { shot.recycle(); done(R.string.screen_art_blocked) }
                else -> Bg.run({
                    val art = ScreenArt.compose(context, shot)
                    shot.recycle()
                    try { ScreenArt.saveToFolder(context, art) } finally { art.recycle() }
                }) { result ->
                    result.fold({ done(R.string.screen_art_saved, it) }, { fail("save", it) })
                }
            }
        }
    }

    /** 실패: 사용자에게는 한 줄, 원인은 자동 추가 기록에(기기 정보 › 기록 보기, 사진으로 받아 원인을 가린다) */
    private fun fail(step: String, e: Throwable?) {
        WatchLog.add(context, WatchLog.Kind.ERROR, "screen_art", "$step ${e?.javaClass?.simpleName.orEmpty()}".trim(), e?.message.orEmpty().take(80))
        done(R.string.screen_art_failed)
    }

    private fun done(message: Int, arg: String? = null) {
        busy = false
        val text = if (arg != null) context.getString(message, arg) else context.getString(message)
        runCatching { Toast.makeText(context, text, Toast.LENGTH_SHORT).show() }
        update()
    }

    /** 흰 원에 검은 테두리, 가운데 사진기 모양(전자잉크에서 잘 보이게 굵은 선만) */
    private class ButtonView(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var pressedDown = false

        override fun onDraw(canvas: Canvas) {
            val d = resources.displayMetrics.density
            val r = width / 2f
            paint.style = Paint.Style.FILL
            paint.color = if (pressedDown) Color.LTGRAY else Color.WHITE
            canvas.drawCircle(r, r, r - d, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2 * d
            paint.color = Color.BLACK
            canvas.drawCircle(r, r, r - 2 * d, paint)
            // 사진기: 몸통(둥근 네모)·렌즈(원)·위 돌기
            val bw = width * 0.46f
            val bh = width * 0.32f
            val top = r - bh / 2 + d
            canvas.drawRoundRect(r - bw / 2, top, r + bw / 2, top + bh, 3 * d, 3 * d, paint)
            canvas.drawCircle(r, top + bh / 2, bh * 0.28f, paint)
            canvas.drawLine(r - bw * 0.22f, top - 2.5f * d, r + bw * 0.02f, top - 2.5f * d, paint)
        }

        @android.annotation.SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> { pressedDown = true; invalidate() }
                // 단추 밖으로 끌고 나가 뗀 것은 누른 것이 아니다
                MotionEvent.ACTION_UP -> {
                    pressedDown = false
                    invalidate()
                    if (event.x in 0f..width.toFloat() && event.y in 0f..height.toFloat()) performClick()
                }
                MotionEvent.ACTION_CANCEL -> { pressedDown = false; invalidate() }
            }
            return true
        }
    }

    companion object {
        private const val SIZE_DP = 48
        private const val HOME_SIZE_DP = 40
        private const val MARGIN_DP = 16
        /** 홈에서 단추 오른쪽 끝과 화면 오른쪽 사이(설정 아이콘 칸 왼쪽) */
        private const val HOME_RIGHT_DP = 72
        private const val RECHECK_MS = 1500L
        private const val EVENT_CHECK_MS = 1000L
        private const val SETTLE_MS = 700L
        private const val RETRY_MS = 1100L
    }
}

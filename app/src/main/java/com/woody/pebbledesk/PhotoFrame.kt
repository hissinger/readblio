package com.woody.pebbledesk

import android.annotation.SuppressLint
import android.app.Dialog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.RectF
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import java.io.File
import kotlin.math.min

/**
 * 틀 옮기기 화면(DESIGN.md `직접` 사진의 보일 자리): 사진 전체 위에 위젯 비율([ratio])의 틀. 틀 안이 위젯에 보일 부분이고 틀 밖은 옅게 덮는다.
 * 틀을 끌어 놓거나 보일 곳을 누르면 틀이 옮겨 가고(끄는 동안에는 그리지 않고 손을 뗄 때 한 번, 전자잉크), `확대  −  100%  +` 로 틀을 줄인다.
 * 아래 줄 `취소 · 가운데로 · 확인`, 확인하면 [onDone] 에 정한 자리. 사진을 읽지 못하면 아무것도 하지 않는다.
 */
object PhotoFrame {
    fun show(context: Context, title: String, file: File, ratio: Float, start: PhotoFocus, color: Boolean, onDone: (PhotoFocus) -> Unit) {
        val screen = context.resources.displayMetrics
        val bmp = runCatching {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val s = min(screen.widthPixels.toFloat() / info.size.width, screen.heightPixels.toFloat() / info.size.height)
                if (s < 1f) decoder.setTargetSize((info.size.width * s).toInt().coerceAtLeast(1), (info.size.height * s).toInt().coerceAtLeast(1))
            }
        }.getOrNull() ?: return
        val dialog = Dialog(context, android.R.style.Theme_Light_NoTitleBar_Fullscreen)
        val view = PhotoFrameView(context, bmp, ratio, start, color)
        fun c(v: Number) = context.dp(v)
        val zoomText = context.text("", 21f, color = Ui.GRAY)
        lateinit var minus: View
        lateinit var plus: View
        fun refreshZoom() {
            zoomText.text = "${view.focus.zoom}%"
            minus.alpha = if (view.focus.zoom > 100) 1f else 0.3f
            plus.alpha = if (view.focus.zoom < PhotoFocus.ZOOM_MAX) 1f else 0.3f
        }
        fun zoomBy(d: Int) {
            val z = (view.focus.zoom + d).coerceIn(100, PhotoFocus.ZOOM_MAX)
            if (z == view.focus.zoom) return
            view.setFocus(view.focus.copy(zoom = z))
            refreshZoom()
        }
        fun button(label: String, bold: Boolean = false, action: () -> Unit) = context.text(label, 21f, if (bold) Ui.bold else Ui.regular).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(c(Ui.MARGIN), 0, c(Ui.MARGIN), 0)
            setOnClickListener { action() }
        }
        minus = context.text("−", 26f, Ui.bold).apply { gravity = Gravity.CENTER; setOnClickListener { zoomBy(-PhotoFocus.ZOOM_STEP) } }
        plus = context.text("+", 26f, Ui.bold).apply { gravity = Gravity.CENTER; setOnClickListener { zoomBy(PhotoFocus.ZOOM_STEP) } }
        val root = context.vbox().apply {
            setBackgroundColor(android.graphics.Color.WHITE)
            addView(context.text(title, 26f, Ui.bold).apply { setPadding(c(Ui.MARGIN), c(20), c(Ui.MARGIN), c(4)) }, lp(MATCH, WRAP))
            addView(context.text(context.getString(R.string.photo_frame_hint), 15f, color = Ui.GRAY).apply { setPadding(c(Ui.MARGIN), 0, c(Ui.MARGIN), c(12)) }, lp(MATCH, WRAP))
            addView(view, lp(MATCH, 0, 1f))
            addView(context.hline(1, Ui.DIVIDER))
            addView(context.hbox().apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(context.text(context.getString(R.string.photo_frame_zoom), 21f).apply { setPadding(c(Ui.MARGIN), 0, 0, 0) }, lp(0, WRAP, 1f))
                addView(minus, lp(c(56), MATCH))
                addView(zoomText.apply { gravity = Gravity.CENTER }, lp(c(72), WRAP))
                addView(plus, lp(c(56), MATCH).apply { marginEnd = c(Ui.MARGIN - 16) })
            }, lp(MATCH, c(Ui.ROW_DP)))
            addView(context.hline(1, inset = false))
            addView(context.hbox().apply {
                addView(button(context.getString(R.string.cancel)) { dialog.dismiss() }, lp(WRAP, MATCH))
                addView(button(context.getString(R.string.photo_frame_center)) { view.setFocus(PhotoFocus()); refreshZoom() }.apply { gravity = Gravity.CENTER }, lp(0, MATCH, 1f))
                addView(button(context.getString(R.string.widget_ok), bold = true) { dialog.dismiss(); onDone(view.focus) }, lp(WRAP, MATCH))
            }, lp(MATCH, c(56)))
            Crema.reserveHiddenBottom(this)
        }
        refreshZoom()
        dialog.setContentView(root, ViewGroup.LayoutParams(MATCH, MATCH))
        dialog.window?.setWindowAnimations(0)
        dialog.setOnDismissListener { bmp.recycle() }
        dialog.show()
    }
}

/** 틀 옮기기 화면의 사진과 틀. 사진은 칸 가운데에 다 보이게 줄이고, 틀은 [PhotoFocus.frame] 그대로. */
@SuppressLint("ViewConstructor")
private class PhotoFrameView(context: Context, private val bmp: Bitmap, private val ratio: Float, start: PhotoFocus, color: Boolean) : View(context) {
    var focus = start
        private set
    private val photo = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(Wallpaper.wash(100, color)) }
    private val veil = Paint().apply { this.color = 0x96FFFFFF.toInt() }
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Ui.BLACK; style = Paint.Style.STROKE; strokeWidth = context.dpf(3) }
    private val knob = Paint().apply { this.color = Ui.BLACK }
    private val pad = context.dpf(Ui.MARGIN)
    private var downX = 0f
    private var downY = 0f
    private var downInside = false

    /** 사진이 그려지는 칸(칸 가운데, 다 보이게) */
    private fun photoRect(): RectF {
        val aw = width - 2 * pad
        val ah = height - 2 * pad
        val s = min(aw / bmp.width, ah / bmp.height)
        val w = bmp.width * s
        val h = bmp.height * s
        return RectF((width - w) / 2, (height - h) / 2, (width + w) / 2, (height + h) / 2)
    }

    /** 화면 위 틀 */
    private fun frameRect(p: RectF = photoRect()): RectF {
        val f = focus.frame(p.width(), p.height(), ratio)
        return RectF(p.left + f.left, p.top + f.top, p.left + f.right, p.top + f.bottom)
    }

    fun setFocus(f: PhotoFocus) {
        focus = f
        invalidate()
    }

    /**
     * 틀 가운데를 화면 [x]·[y] 로. 저장하는 값은 사용자가 고른 곳 그대로이고 그릴 때 사진 밖으로 나가지 않게 막는다([PhotoFocus.frame]):
     * 그래서 틀이 사진 폭을 꽉 채워 옆으로 못 갈 때 누른 곳도, 확대하거나 위젯 비율이 바뀌면 그쪽으로 간다.
     */
    private fun centerAt(x: Float, y: Float) {
        val p = photoRect()
        setFocus(focus.copy(x = ((x - p.left) / p.width() * 1000).toInt().coerceIn(0, 1000), y = ((y - p.top) / p.height() * 1000).toInt().coerceIn(0, 1000)))
    }

    override fun onDraw(canvas: Canvas) {
        val p = photoRect()
        canvas.drawBitmap(bmp, null, p, photo)
        val f = frameRect(p)
        canvas.drawRect(p.left, p.top, p.right, f.top, veil)
        canvas.drawRect(p.left, f.bottom, p.right, p.bottom, veil)
        canvas.drawRect(p.left, f.top, f.left, f.bottom, veil)
        canvas.drawRect(f.right, f.top, p.right, f.bottom, veil)
        canvas.drawRect(f, edge)
        val k = context.dpf(6)
        for (x in listOf(f.left, f.right)) for (y in listOf(f.top, f.bottom)) canvas.drawRect(x - k, y - k, x + k, y + k, knob)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { downX = e.x; downY = e.y; downInside = frameRect().contains(e.x, e.y) }
            MotionEvent.ACTION_UP -> {
                // 틀 안에서 끌었으면 끈 만큼, 아니면 누른 곳을 가운데로
                val f = frameRect()
                if (downInside) centerAt(f.centerX() + e.x - downX, f.centerY() + e.y - downY) else centerAt(e.x, e.y)
            }
        }
        return true
    }
}

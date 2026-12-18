package com.woody.pebbledesk

import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import java.io.File
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 홈 `직접` 의 위젯 사진(DESIGN.md `직접`): 사진 위젯([HomeWidget.PHOTOS])마다 사진 `files/widget_photo.jpg`(둘째부터 `widget_photo_<위젯>.jpg`, [fileOf])와 위젯마다 배경 사진
 * `files/widget_bg_<위젯>.jpg`([background]). 가로 홈은 세로와 따로 `widget_photo_land_<위젯>.jpg`·`widget_bg_land_<위젯>.jpg`. 고른 사진을 복사해 두고 크기에 가운데 자르기로 그린다(흑백 테마면 회색, 연하게는 흰색과 섞기,
 * 크레마 대비 되돌리기). 홈 배경 사진([Wallpaper])과 같은 길.
 */
object WidgetPhoto {
    private const val PHOTO = "widget_photo.jpg"
    private const val BG = "widget_bg_"
    private const val QUALITY = 90

    /** 사진 위젯 [w] 의 사진 파일 이름([land] 면 가로 홈의 것. 세로 첫째는 사진 위젯이 하나뿐이던 때의 이름 그대로) */
    fun fileOf(w: HomeWidget, land: Boolean) = when {
        land -> "widget_photo_land_${w.key}.jpg"
        w == HomeWidget.PHOTO -> PHOTO
        else -> "widget_photo_${w.key}.jpg"
    }

    /** [land] 홈의 모든 사진 위젯 사진의 [stamp](홈을 다시 그릴지 가린다) */
    fun photoStamps(context: Context, land: Boolean): String = HomeWidget.PHOTOS.joinToString(",") { stamp(context, fileOf(it, land)) }

    /** [land] 홈의 [keep] 에 없는 사진 위젯의 사진 파일을 지운다(홈에서 뺀 사진 위젯) */
    fun dropPhotos(context: Context, keep: Set<HomeWidget>, land: Boolean) {
        HomeWidget.PHOTOS.filter { it !in keep }.forEach { file(context, fileOf(it, land)).delete() }
    }

    /** 위젯 [key] 의 배경 사진 파일 이름([land] 면 가로 홈의 것) */
    fun background(key: String, land: Boolean) = if (land) "${BG}land_$key.jpg" else "$BG$key.jpg"

    private fun file(context: Context, name: String) = File(Storage.of(context).filesDir, name)

    fun exists(context: Context, name: String) = file(context, name).isFile

    /** 바뀌면 달라지는 값(홈을 다시 그릴지 가린다). 사진이 없으면 "". */
    fun stamp(context: Context, name: String): String = file(context, name).let { if (it.isFile) "${it.lastModified()}/${it.length()}" else "" }

    /** [land] 홈의 모든 배경 사진의 [stamp](홈을 다시 그릴지 가린다) */
    fun backgroundStamps(context: Context, land: Boolean): String = HomeWidget.entries.joinToString(",") { stamp(context, background(it.key, land)) }

    /** [land] 홈에서 꾸미기에 배경 사진을 쓰지 않는 위젯([keep] 에 없는 위젯)의 배경 사진 파일을 지운다 */
    fun dropBackgrounds(context: Context, keep: Set<String>, land: Boolean) {
        HomeWidget.entries.filter { it.key !in keep }.forEach { file(context, background(it.key, land)).delete() }
    }

    /** [uri] 의 사진을 [name] 으로 복사한다(뒤에서 부른다). 화면 긴 변을 덮는 데까지만 줄인다. 읽지 못하면 예외(있던 사진은 그대로). */
    fun save(context: Context, uri: Uri, name: String) {
        val long = Resources.getSystem().displayMetrics.let { max(it.widthPixels, it.heightPixels) }
        val bmp = PickImage.decode(context, uri) { w, h -> max(long.toFloat() / w, long.toFloat() / h) }
        val dst = file(context, name)
        val tmp = File(dst.parentFile, "$name.tmp")
        try {
            tmp.outputStream().use { if (!bmp.compress(Bitmap.CompressFormat.JPEG, QUALITY, it)) error("compress") }
            if (!tmp.renameTo(dst)) error("rename")
        } finally {
            bmp.recycle()
            tmp.delete()
        }
    }

    /** [w]×[h] 를 채운 그림(사진이 [strength]% 남게 흰색과 섞는다). 사진이 없거나 읽지 못하면 null. */
    fun render(context: Context, w: Int, h: Int, color: Boolean, name: String, strength: Int = 100, focus: PhotoFocus = PhotoFocus()): Bitmap? {
        val f = file(context, name)
        if (w <= 0 || h <= 0 || !f.isFile) return null
        val src = runCatching {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(f)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                // 확대하면 그만큼 크게 읽는다(보일 부분이 작아진다)
                val s = max(w.toFloat() / info.size.width, h.toFloat() / info.size.height) * focus.zoom / 100f
                if (s < 1f) decoder.setTargetSize(ceil(info.size.width * s).toInt(), ceil(info.size.height * s).toInt())
            }
        }.getOrNull() ?: return null
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(Wallpaper.wash(strength, color)) }
        Canvas(out).drawBitmap(src, focus.crop(src.width, src.height, w, h), Rect(0, 0, w, h), paint)
        src.recycle()
        Crema.undoContrast(out, Crema.contrastTone(context))
        return out
    }
}

/** 사진 위젯: 내용 칸을 사진으로 채운다. 사진이 없으면 옅은 칸에 `편집에서 사진을 고르세요`. */
class PhotoWidget(context: Context, kind: HomeWidget, style: WidgetStyle, land: Boolean) : WidgetBox(context, kind, style, land) {
    private val name = WidgetPhoto.fileOf(kind, land)
    private val color = Palette.current.color
    private var bmp: Bitmap? = null
    private var made = ""
    private val empty = Paint().apply { color = 0xFFF2F2F2.toInt() }
    private val hint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Ui.GRAY; textSize = context.spf(13f); textAlign = Paint.Align.CENTER }
    // 사진은 그대로(내용 색을 걸지 않는다)
    override val inkLayer get() = false

    override fun drawContent(canvas: Canvas, w: Int, h: Int) {
        val key = "${WidgetPhoto.stamp(context, name)}/$w/$h/${style.focus}"
        if (key != made) { made = key; bmp = WidgetPhoto.render(context, w, h, color, name, focus = style.focus) }
        val b = bmp
        if (b != null) { canvas.drawBitmap(b, 0f, 0f, null); return }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), empty)
        canvas.drawText(context.getString(R.string.widget_photo_empty), w / 2f, h / 2f - (hint.ascent() + hint.descent()) / 2, hint)
    }
}

/**
 * 위젯 사진의 보일 자리([WidgetStyle.focus], 틀 옮기기 화면 [PhotoFrame] 에서 정한다): 사진에서 보일 곳의 가운데 [x]·[y](천분율, 500 이 가운데)와
 * 확대 [zoom](%, 100 이면 위젯 비율로 사진을 꽉 채우는 가장 큰 틀). 위젯 크기가 바뀌어도 같은 곳을 가운데로 새 비율에 맞춰 자른다.
 * 저장은 `x.y.z`(처음 값이면 적지 않는다).
 */
data class PhotoFocus(val x: Int = 500, val y: Int = 500, val zoom: Int = 100) {
    override fun toString() = "$x.$y.$zoom"

    /** 사진([sw]×[sh])에서 [w]×[h] 비율로 보일 부분 */
    fun crop(sw: Int, sh: Int, w: Int, h: Int): Rect {
        val r = frame(sw.toFloat(), sh.toFloat(), w.toFloat() / h)
        return Rect(r.left.roundToInt(), r.top.roundToInt(), r.right.roundToInt().coerceAtMost(sw), r.bottom.roundToInt().coerceAtMost(sh))
    }

    /** 사진([sw]×[sh]) 안에서 비율 [ratio](폭/높이) 틀: 가장 큰 틀을 [zoom] 만큼 줄이고 가운데를 [x]·[y] 에, 사진 밖으로 나가지 않게 */
    fun frame(sw: Float, sh: Float, ratio: Float): android.graphics.RectF {
        var fw = sw
        var fh = sw / ratio
        if (fh > sh) { fh = sh; fw = sh * ratio }
        // 틀이 사진 한 변을 꽉 채우면 소수 오차로 범위가 뒤집힐 수 있어 사진 크기 안으로 먼저 줄인다
        fw = min(sw, fw * 100 / zoom)
        fh = min(sh, fh * 100 / zoom)
        val cx = (sw * x / 1000).coerceIn(fw / 2, max(fw / 2, sw - fw / 2))
        val cy = (sh * y / 1000).coerceIn(fh / 2, max(fh / 2, sh - fh / 2))
        return android.graphics.RectF(cx - fw / 2, cy - fh / 2, cx + fw / 2, cy + fh / 2)
    }

    companion object {
        const val ZOOM_MAX = 300
        const val ZOOM_STEP = 25
        fun parse(v: String): PhotoFocus? = v.split('.').mapNotNull { it.toIntOrNull() }.takeIf { it.size == 3 }?.let {
            PhotoFocus(it[0].coerceIn(0, 1000), it[1].coerceIn(0, 1000), it[2].coerceIn(100, ZOOM_MAX))
        }
    }
}

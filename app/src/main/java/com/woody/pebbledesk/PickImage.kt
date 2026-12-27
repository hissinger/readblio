package com.woody.pebbledesk

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.net.Uri
import kotlin.math.max
import kotlin.math.roundToInt

/** 사진 고르기 화면([PhotoPickActivity])에서 고른 사진 읽기와 실패 진단 한 줄. */
object PickImage {
    /** 사진을 읽지 못했을 때의 진단 한 줄 */
    fun failed(uri: Uri, e: Throwable) = "${uri.scheme}://${uri.authority} · ${e.javaClass.simpleName}: ${e.message.orEmpty().take(80)}"

    /**
     * [uri] 의 사진을 읽는다(뒤에서 부른다). 사진 크기 w×h 를 [scale] 배로 줄여 읽고(1 이상이면 그대로, 키우지 않는다), 회전 정보는 [ImageDecoder] 가 맞춘다.
     * JPEG 으로 저장하면 투명한 곳이 검게 남으므로(투명 배경 PNG) 흰 바탕에 얹는다. [keepAlpha] 면 투명한 곳을 그대로 둔다(투명배경이미지의 투명 그림 [ScreenArt]).
     * 읽지 못하면 예외.
     */
    fun decode(context: Context, uri: Uri, keepAlpha: Boolean = false, scale: (w: Int, h: Int) -> Float): Bitmap {
        val decoded = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val (w, h) = info.size.width to info.size.height
            val s = scale(w, h)
            if (s < 1f) decoder.setTargetSize(max(1, (w * s).roundToInt()), max(1, (h * s).roundToInt()))
        }
        if (keepAlpha || !decoded.hasAlpha()) return decoded
        return Bitmap.createBitmap(decoded.width, decoded.height, Bitmap.Config.ARGB_8888).also {
            Canvas(it).apply { drawColor(Color.WHITE); drawBitmap(decoded, 0f, 0f, null) }
            decoded.recycle()
        }
    }
}

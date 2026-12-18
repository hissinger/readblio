package com.woody.pebbledesk

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.view.InputDevice
import android.view.View
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 상태 줄에 보여 줄 기기 상태 */
data class DeviceStatus(
    val battery: Int,
    val charging: Boolean,
    /** 와이파이에 연결돼 있다(켜져 있기만 하면 아니다) */
    val wifi: Boolean,
    val bluetooth: Boolean,
    /** 블루투스 기기(이어폰·리모컨 등)가 연결돼 있다. 안드로이드 12+ 는 소리 출력·외부 입력 장치로 짐작한다 */
    val bluetoothConnected: Boolean,
    val light: Boolean,
    /** 잔상 제거(전체 새로고침) 주기. 0 이면 표시하지 않는다. */
    val refreshEvery: Int,
) {
    companion object {
        /** [lostWifi]: 끊겼다고 알려 온 와이파이. 시스템 목록에 아직 남아 있어도 연결로 치지 않는다 */
        fun read(context: Context, lostWifi: Set<Network>): DeviceStatus {
            val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            val plugged = (battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
            return DeviceStatus(
                battery = if (level >= 0 && scale > 0) level * 100 / scale else -1,
                charging = plugged,
                wifi = wifiConnected(context, lostWifi),
                bluetooth = bluetoothOn(),
                bluetoothConnected = bluetoothConnected(context),
                light = Device.lightOn(context),
                refreshEvery = refreshEvery(),
            )
        }

        @SuppressLint("MissingPermission")
        @Suppress("DEPRECATION")
        private fun bluetoothOn() = runCatching { BluetoothAdapter.getDefaultAdapter()?.isEnabled == true }
            .getOrDefault(false)

        @Suppress("DEPRECATION")
        private fun wifiConnected(context: Context, lost: Set<Network> = emptySet()) = runCatching {
            val cm = context.getSystemService(ConnectivityManager::class.java)
            cm.allNetworks.any { it !in lost && cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true }
        }.getOrDefault(false)

        /** 이어폰(A2DP·헤드셋)·키보드·리모컨(HID, 숨은 상수 4) 중 하나라도 연결돼 있으면 */
        private fun bluetoothConnected(context: Context) = profileStates(context).any { it.second == BluetoothProfile.STATE_CONNECTED }

        /**
         * [BT_PROFILES] 마다 (이름, 연결 상태 0 끊김·1 연결 중·2 연결됨·3 끊는 중). 꺼져 있으면 빈 목록, 물을 수 없으면 -1.
         * 안드로이드 12+ 는 프로필 상태를 물으려면 '근처 기기'(BLUETOOTH_CONNECT) 권한이 있어야 하는데 이 앱은 선언하지 않아 묻지 않는다.
         * 그래서 권한 없이 보이는 것으로 0·2 만 정한다: A2DP·HFP 는 블루투스 소리 출력 장치가 있는지, HID 는 외부 키 입력 장치
         * (USB·블루투스로 붙은 키보드·리모컨. USB 와 가르지 못한다. 기기 안 터치·펜 패널이 외부로 잡혀도 세지 않게 키를 내는 것만)가
         * 있는지. 1.7.5 까지는 12+ 에서 늘 몰라 연결 아이콘이 나오지 않았다(안드로이드 14 팬톤, 2026-11-03 댓글).
         */
        @SuppressLint("MissingPermission")
        @Suppress("DEPRECATION")
        private fun profileStates(context: Context): List<Pair<String, Int>> {
            val bt = runCatching { BluetoothAdapter.getDefaultAdapter()?.takeIf { it.isEnabled } }.getOrNull() ?: return emptyList()
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return BT_PROFILES.map { (name, profile) ->
                name to runCatching { bt.getProfileConnectionState(profile) }.getOrDefault(-1)
            }
            val outputs = runCatching {
                context.getSystemService(AudioManager::class.java).getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { it.type }
            }.getOrNull()
            val external = runCatching {
                InputDevice.getDeviceIds().any { id ->
                    InputDevice.getDevice(id)?.let { it.isExternal && it.supportsSource(InputDevice.SOURCE_KEYBOARD) } == true
                }
            }.getOrNull()
            fun state(connected: Boolean?) = when (connected) {
                null -> -1
                true -> BluetoothProfile.STATE_CONNECTED
                false -> BluetoothProfile.STATE_DISCONNECTED
            }
            return listOf(
                "A2DP" to state(outputs?.any { it in BT_MEDIA_OUTPUTS }),
                "HFP" to state(outputs?.contains(AudioDeviceInfo.TYPE_BLUETOOTH_SCO)),
                "HID" to state(external),
            )
        }

        /** 이어폰·스피커로 소리를 내는 블루투스 출력(예전 A2DP 와 LE 오디오) */
        private val BT_MEDIA_OUTPUTS = setOf(
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER,
        )

        private val BT_PROFILES = listOf("A2DP" to BluetoothProfile.A2DP, "HFP" to BluetoothProfile.HEADSET, "HID" to 4)

        /**
         * 기기 정보에 보이는 와이파이·블루투스 지금 값: 와이파이 켜짐·연결, 블루투스 켜짐, [BT_PROFILES] 연결 상태.
         * 상태 줄이 기기에서 맞게 보이는지 사진으로 보려고 둔다(크레마 팬톤에서 연결 없는 와이파이가 보인다는 댓글, 2026-10-28).
         */
        fun radios(context: Context) = Radios(
            wifiOn = runCatching {
                (context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager).isWifiEnabled
            }.getOrDefault(false),
            wifiLinked = wifiConnected(context),
            btOn = bluetoothOn(),
            profiles = profileStates(context),
        )

        /** 크레마 상단바와 같은 값(persist.vendor.fullmode_cnt). */
        private fun refreshEvery(): Int =
            Device.prop("persist.vendor.fullmode_cnt").toIntOrNull()?.takeIf { it in 1..99 } ?: 0
    }
}

/** [DeviceStatus.radios]. [profiles] 는 (A2DP·HFP·HID, 연결 상태 0 끊김·1 연결 중·2 연결됨·3 끊는 중, -1 물을 수 없음) */
class Radios(val wifiOn: Boolean, val wifiLinked: Boolean, val btOn: Boolean, val profiles: List<Pair<String, Int>>)

/**
 * 홈 맨 위 두 줄.
 *   [crema Pebble 로고]                 18:24
 *              10월 3일 토요일 · 100% · 와이파이 · BT · 조명 · ⑮
 * 안드로이드 상단바 대신 쓰므로 시계·배터리·와이파이 등을 직접 그린다.
 */
class TopBarView(context: Context) : View(context), BoldText {
    private val logo: Drawable? = Crema.logo(context)
    private val clockPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Ui.regular
        textSize = context.spf(CLOCK_SP)
        color = Ui.BLACK
        letterSpacing = -0.02f
    }
    private val statusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Ui.regular
        textSize = context.spf(STATUS_SP)
        color = Ui.BLACK
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Ui.BLACK }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = context.dpf(1.4f)
        color = Ui.BLACK
    }
    private val ringTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Ui.bold
        textSize = context.spf(11f)
        color = Ui.BLACK
        textAlign = Paint.Align.CENTER
    }

    /** 시계 · 상태 위젯이 밝은 내용 색일 때 글자를 굵힌다([WidgetInk.boldText]) */
    override fun bold(px: Float) {
        listOf(clockPaint, statusPaint, ringTextPaint).forEach { WidgetInk.boldText(it, px) }
        invalidate()
    }
    private val icons = mapOf(
        "wifi" to context.getDrawable(R.drawable.ic_wifi)!!,
        "bt" to context.getDrawable(R.drawable.ic_bluetooth)!!,
        "btOn" to context.getDrawable(R.drawable.ic_bluetooth_connected)!!,
        "light" to context.getDrawable(R.drawable.ic_light)!!,
        "bolt" to context.getDrawable(R.drawable.ic_bolt)!!,
    )
    /** 시계·날짜를 영어로. 언어를 바꾸면 화면을 새로 만들므로 만들 때 적용된 언어로 한 번 정한다. */
    private val english = context.resources.configuration.locales[0].language == Locale.ENGLISH.language
    private val time24 = SimpleDateFormat("HH:mm", Locale.KOREA)
    private val time12 = SimpleDateFormat("h:mm", Locale.KOREA)
    private val ampmKo = SimpleDateFormat("a", Locale.KOREA)
    private val ampmEn = SimpleDateFormat("a", Locale.US)
    private val timeFormat get() = if (use24Hour) time24 else time12
    /** 날짜 형식기([dateStyle] 를 바꾸면 다시 만든다) */
    private var dateFormat: SimpleDateFormat = HomeDate.formatter(DateStyle.APP, english)

    /**
     * 상단 날짜 형식(설정 › 화면 › 날짜). 기기 지역 형식은 그사이 안드로이드 언어를 바꿨을 수 있어 정할 때마다 형식기를 다시 만들고,
     * 지금 날짜가 다르게 써질 때만 다시 그린다.
     */
    var dateStyle: DateStyle = DateStyle.APP
        set(v) {
            field = v
            val f = HomeDate.formatter(v, english)
            val changed = f.format(now) != dateFormat.format(now)
            dateFormat = f
            if (changed) invalidate()
        }

    /** 24시간(18:24) / 12시간. 12시간이면 작은 오전·오후를 한국어는 시각 앞(오후 6:24), 영어는 뒤(6:24 PM)에 붙인다. */
    var use24Hour = true
        set(v) {
            if (v == field) return
            field = v
            invalidate()
        }


    private var status: DeviceStatus? = null
    private var now = Date()

    private val padTop = context.dp(20)
    /** 아래 여백: 맨 앞 책(컬러면 색면)과 붙어 보이지 않게. 세로가 남는 바형 화면은 더 띄운다. [compactBottom] 이면 [COMPACT_PAD_DP]. */
    private var padBottom = 0

    /**
     * 아래 여백을 [COMPACT_PAD_DP] 로 줄이고 그만큼 낮게: 세로 홈(바로 아래 위젯 안 위 여백과 겹쳐 비어 보였다,
     * 2026-12-03 사용자 결정. 맨 앞 책 위젯은 안에 위 여백을 두어 표지가 상단에 붙지 않는다). 가로 홈·다른 화면은 그대로.
     */
    var compactBottom = false
        set(v) {
            if (field == v) return
            field = v
            fitHeight()
            requestLayout()
            invalidate()
        }
    private val lineGap = context.dp(16)
    private val logoHeight = context.dp(32)
    /** 상태 줄 아이콘·원문자는 상태 글자처럼 글자 배율을 따른다 */
    private var iconSize = context.dp(19 * Ui.textScale)
    private val sepGap = context.dpf(5)
    private var clockCap = capHeight(clockPaint)
    private var statusCap = capHeight(statusPaint)

    /**
     * 홈 `직접` 의 상단 위젯([HomeWidget.TOP])으로 쓸 때: 시계·상태 줄의 크기(%, 100 이 기본 모양)와 정렬([WidgetStyle.ALIGN_LEFT] 등).
     * 높이는 위젯이 정하고 시계와 상태 줄 두 줄 묶음을 그 가운데에 둔다(위젯 내용은 가운데, 2026-12-17 사용자 결정). 들지 않으면 상태 줄을 빼고 시계만.
     * 로고는 시계가 오른쪽일 때만(왼쪽 자리가 빌 때) 그린다.
     */
    fun asWidget(clockScale: Int, clockAlign: Int, statusScale: Int, statusAlign: Int, clockFace: android.graphics.Typeface? = null) {
        widget = true
        // 시계 글꼴(위젯에서 고른 것, 없으면 앱 글꼴)
        clockPaint.typeface = clockFace ?: Ui.regular
        this.clockAlign = clockAlign
        this.statusAlign = statusAlign
        clockPaint.textSize = context.spf(CLOCK_SP) * clockScale / 100f
        statusPaint.textSize = context.spf(STATUS_SP) * statusScale / 100f
        ringTextPaint.textSize = context.spf(11f) * statusScale / 100f
        iconSize = context.dp(19 * Ui.textScale * statusScale / 100f)
        ringScale = statusScale / 100f
        clockCap = capHeight(clockPaint)
        statusCap = capHeight(statusPaint)
        requestLayout()
        invalidate()
    }
    private var widget = false
    private var clockAlign = WidgetStyle.ALIGN_RIGHT
    private var statusAlign = WidgetStyle.ALIGN_RIGHT
    private var ringScale = 1f
    /** 상태 줄 폭을 재는 동안: 그리지 않고 자리만 센다 */
    private var measuring = false

    /**
     * 높이는 글자 100%·기기 글꼴 100% 일 때로 고정한다(홈 틀이 글자 설정에 따라 움직이지 않게).
     * 키운 글자는 위 여백·아래 여백을 먼저, 그다음 시계와 상태 줄 사이를 [MIN_PAD_DP] 까지 줄여 받고(시계와 상태 줄이 붙어 보이지 않게),
     * 그래도 들지 않으면 상태 줄을 그리지 않는다(반쯤 잘린 줄을 보이지 않게).
     * 기기가 앱의 밀도를 덮어써도 고정한다(홈 위젯 높이는 글자 크기로 바뀌지 않는다, 2026-12-03 사용자 결정. 1.9.3 까지는 그때 글자 크기대로).
     */
    private var fixedHeight = 0
    private var drawPadTop = padTop
    private var drawLineGap = lineGap
    private var showStatus = true

    init {
        fitHeight()
    }

    private fun fitHeight() {
        padBottom = context.dp(if (compactBottom) COMPACT_PAD_DP else if (Ui.tallScreen) 18 else 14)
        drawPadTop = padTop
        drawLineGap = lineGap
        showStatus = true
        val baseStatus = Paint(statusPaint).apply { textSize = context.dpf(STATUS_SP) }
        val textOf = { clock: Int, paint: Paint -> clock + capHeight(paint) + paint.fontMetricsInt.descent }
        fixedHeight = padTop + lineGap + padBottom + textOf(capHeight(Paint(clockPaint).apply { textSize = context.dpf(CLOCK_SP) }), baseStatus)
        val room = fixedHeight - textOf(clockCap, statusPaint)
        val full = padTop + lineGap + padBottom
        val min = context.dp(MIN_PAD_DP)
        if (room < full) {
            if (room >= 3 * min) {
                // 모자란 만큼 위 여백 → 아래 여백 → 줄 사이 순으로 줄인다(아래 여백은 그리고 남는 자리라 따로 두지 않는다)
                var lack = full - room
                val fromTop = minOf(lack, padTop - min).also { lack -= it }
                lack -= minOf(lack, maxOf(0, padBottom - min))
                drawPadTop = padTop - fromTop
                drawLineGap = lineGap - minOf(lack, lineGap - min)
            } else {
                showStatus = false
                drawPadTop = maxOf(0, (fixedHeight - clockCap) / 2)
            }
        }
    }

    /** 시계·상태가 실제로 바뀌었을 때만 다시 그린다(전자잉크 부분 갱신을 줄이기 위해). */
    fun update(status: DeviceStatus) {
        val now = Date()
        val changed = status != this.status || timeFormat.format(now) != timeFormat.format(this.now) ||
            dateFormat.format(now) != dateFormat.format(this.now)
        this.status = status
        this.now = now
        if (changed) invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), if (widget) MeasureSpec.getSize(heightMeasureSpec) else fixedHeight)
    }

    /** 위젯일 때 시계 글자 위 자리·상태 줄을 그릴지: 두 줄 묶음을 높이 가운데에, 들지 않으면 시계만 가운데 */
    private fun widgetLayout(): Pair<Int, Boolean> {
        val block = clockCap + lineGap + statusCap + statusPaint.fontMetricsInt.descent
        return if (block <= height) (height - block) / 2 to true else maxOf(0, (height - clockCap) / 2) to false
    }

    /** 폭 [w] 를 정렬 [align] 에 따라 [left]~[right] 안에 둘 때의 왼쪽 끝 */
    private fun startX(align: Int, w: Float, left: Float, right: Float) = when (align) {
        WidgetStyle.ALIGN_LEFT -> left
        WidgetStyle.ALIGN_CENTER -> (left + right - w) / 2
        else -> right - w
    }

    override fun onDraw(canvas: Canvas) {
        val left = context.dp(Ui.MARGIN).toFloat()
        val right = width - context.dp(Ui.MARGIN).toFloat()
        val (padTop, statusShown) = if (widget) widgetLayout() else drawPadTop to showStatus
        val clockBase = (padTop + clockCap).toFloat()

        // 로고: 아랫선을 시계 글자 아랫선에 맞춘다(위젯이면 시계가 오른쪽일 때만).
        logo?.takeIf { !widget || clockAlign == WidgetStyle.ALIGN_RIGHT }?.let {
            val w = logoHeight * it.intrinsicWidth / it.intrinsicHeight.coerceAtLeast(1)
            it.setBounds(left.toInt() - context.dp(2), clockBase.toInt() - logoHeight, left.toInt() + w, clockBase.toInt())
            it.draw(canvas)
        }

        // 시계(12시간이면 작은 오전·오후: 한국어는 앞, 영어는 뒤). 묶음 폭을 재고 정렬대로 놓는다
        val time = timeFormat.format(now)
        val gap = context.dpf(6)
        val timeW = clockPaint.measureText(time)
        val ampm = if (use24Hour) null else if (english) ampmEn.format(now) else ampmKo.format(now)
        val ampmW = ampm?.let { statusPaint.measureText(it) + gap } ?: 0f
        var cx = startX(if (widget) clockAlign else WidgetStyle.ALIGN_RIGHT, timeW + ampmW, left, right)
        if (ampm != null && !english) { canvas.drawText(ampm, cx, clockBase, statusPaint); cx += ampmW }
        canvas.drawText(time, cx, clockBase, clockPaint)
        if (ampm != null && english) canvas.drawText(ampm, cx + timeW + gap, clockBase, statusPaint)

        // 상태 줄: 오른쪽부터 왼쪽으로 쌓는다(위젯이면 먼저 폭을 재어 정렬대로 오른쪽 끝을 정한다).
        val s = status?.takeIf { statusShown } ?: return
        val base = clockBase + (if (widget) lineGap else drawLineGap) + statusCap
        val mid = base - statusCap / 2f
        val items = ArrayList<(Float) -> Float>().apply {
            add { x -> drawText(canvas, dateFormat.format(now), x, base) }
            if (s.battery >= 0) add { x ->
                val textLeft = drawText(canvas, "${s.battery}%", x, base)
                if (s.charging) drawIcon(canvas, "bolt", textLeft - context.dpf(1), mid, iconSize * 0.8f) else textLeft
            }
            if (s.wifi) add { x -> drawIcon(canvas, "wifi", x, mid) }
            if (s.bluetooth) add { x -> drawIcon(canvas, if (s.bluetoothConnected) "btOn" else "bt", x, mid) }
            if (s.light) add { x -> drawIcon(canvas, "light", x, mid) }
            if (s.refreshEvery > 0) add { x -> drawRing(canvas, s.refreshEvery, x, mid) }
        }
        val dotW = 2 * sepGap + 2 * context.dpf(1.6f)
        var x = right
        if (widget && statusAlign != WidgetStyle.ALIGN_RIGHT) {
            // 폭 재기: 그리지 않고([measuring]) 한 번 쌓아 왼쪽 끝을 얻는다
            var px = 0f
            measuring = true
            items.asReversed().forEachIndexed { i, draw -> if (i > 0) px -= dotW; px = draw(px) }
            measuring = false
            x = startX(statusAlign, -px, left, right) - px
        }
        items.asReversed().forEachIndexed { i, draw ->
            if (i > 0) {
                x -= sepGap
                val r = context.dpf(1.6f)
                canvas.drawCircle(x - r, mid, r, dotPaint)
                x -= 2 * r + sepGap
            }
            x = draw(x)
        }
    }

    /** 오른쪽 끝을 [right] 에 맞춰 쓰고 왼쪽 끝을 돌려준다. */
    private fun drawText(canvas: Canvas, text: String, right: Float, base: Float): Float {
        val w = statusPaint.measureText(text)
        if (!measuring) canvas.drawText(text, right - w, base, statusPaint)
        return right - w
    }

    private fun drawIcon(canvas: Canvas, name: String, right: Float, mid: Float, size: Float = iconSize.toFloat()): Float {
        val d = icons.getValue(name)
        val half = size / 2f
        d.setBounds((right - size).toInt(), (mid - half).toInt(), right.toInt(), (mid + half).toInt())
        if (!measuring) d.draw(canvas)
        return right - size
    }

    /** 원문자(⑮): 크레마 상단바처럼 원 안에 숫자 */
    private fun drawRing(canvas: Canvas, n: Int, right: Float, mid: Float): Float {
        val r = context.dpf(9.5f * Ui.textScale * ringScale)
        val cx = right - r - ringPaint.strokeWidth / 2
        if (!measuring) {
            canvas.drawCircle(cx, mid, r, ringPaint)
            val b = Rect().also { ringTextPaint.getTextBounds("0", 0, 1, it) }
            canvas.drawText(n.toString(), cx, mid + b.height() / 2f, ringTextPaint)
        }
        return cx - r - ringPaint.strokeWidth / 2
    }

    private fun capHeight(p: Paint): Int = Rect().also { p.getTextBounds("0", 0, 1, it) }.height()

    private companion object {
        /** 시계·상태 줄 글자 크기(sp, 글자 배율을 곱한다) */
        const val CLOCK_SP = 37f
        const val STATUS_SP = 15.5f
        /** 키운 글자를 받을 때 위 여백·줄 사이·아래 여백의 최소 */
        const val MIN_PAD_DP = 8
        /** 홈 세로의 상단 아래 여백(2026-12-03 사용자 결정: 14 → 8 → 4dp) */
        const val COMPACT_PAD_DP = 4
    }
}

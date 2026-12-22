package com.woody.pebbledesk

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.telephony.PhoneStateListener
import android.telephony.ServiceState
import android.telephony.SubscriptionManager
import android.telephony.TelephonyDisplayInfo
import android.telephony.TelephonyManager

/**
 * 상태 줄의 모바일 데이터.
 * [level] 신호 막대 0~4, [generation] `4G`·`5G` 등(모르거나 데이터를 꺼 두면 null), [noService] 유심은 있는데 망에 붙지 못했다.
 */
data class CellStatus(val level: Int, val generation: String?, val noService: Boolean) {
    companion object {
        /** 망 종류 → 세대 글자. [override] 는 5G 를 LTE 와 함께 쓰는 망(NSA)처럼 상단 바에만 다르게 보이는 종류 */
        fun generation(type: Int, override: Int = 0): String? = when {
            override in NR_OVERRIDES -> "5G"
            else -> when (type) {
                TelephonyManager.NETWORK_TYPE_NR -> "5G"
                TelephonyManager.NETWORK_TYPE_LTE, LTE_CA -> "4G"
                TelephonyManager.NETWORK_TYPE_UMTS, TelephonyManager.NETWORK_TYPE_HSDPA, TelephonyManager.NETWORK_TYPE_HSUPA,
                TelephonyManager.NETWORK_TYPE_HSPA, TelephonyManager.NETWORK_TYPE_HSPAP, TelephonyManager.NETWORK_TYPE_TD_SCDMA,
                TelephonyManager.NETWORK_TYPE_EVDO_0, TelephonyManager.NETWORK_TYPE_EVDO_A, TelephonyManager.NETWORK_TYPE_EVDO_B,
                TelephonyManager.NETWORK_TYPE_EHRPD -> "3G"
                TelephonyManager.NETWORK_TYPE_GSM, TelephonyManager.NETWORK_TYPE_GPRS, TelephonyManager.NETWORK_TYPE_EDGE,
                TelephonyManager.NETWORK_TYPE_CDMA, TelephonyManager.NETWORK_TYPE_1xRTT -> "2G"
                else -> null
            }
        }

        /** 숨은 상수 `NETWORK_TYPE_LTE_CA` */
        private const val LTE_CA = 19
        /** `OVERRIDE_NETWORK_TYPE_NR_NSA`·`NR_NSA_MMWAVE`(예전 이름)·`NR_ADVANCED` */
        private val NR_OVERRIDES = setOf(3, 4, 5)
    }
}

/**
 * 모바일 데이터 상태 읽기. 홈이 보이는 동안만 듣는다([start]·[stop]). 새 권한은 쓰지 않는다:
 * 신호 세기·유심·서비스 상태는 권한이 없어도 되고, 망 종류는 안드로이드 12+ 는 표시 정보 알림, 11 까지는 연결된 모바일 망의 정보로 안다
 * (그래서 11 까지는 와이파이를 쓰는 동안 세대 글자가 없을 수 있다).
 *
 * 신호 세기는 자주 바뀌어 듣지 않는다. 상태 줄을 다시 읽을 때(1분마다·배터리 등)의 값만 보여 전자잉크가 신호 때문에 자주 깜빡이지 않는다.
 */
@Suppress("DEPRECATION")
class CellWatch(private val context: Context, private val onChange: () -> Unit) {
    private val cm = context.getSystemService(ConnectivityManager::class.java)
    private var tm: TelephonyManager? = null
    private var inService: Boolean? = null
    private var displayed: String? = null
    private var suspended = false
    /** 끊긴 모바일 망. 시스템은 끊김을 알린 뒤에 목록에서 빼므로 다시 연결될 때까지 뺀다(홈의 `lostWifi` 와 같다) */
    private val lost = mutableSetOf<Network>()

    /** 알림은 만든 스레드(메인)로 온다. 듣기 시작하면 지금 값이 한 번 온다 */
    private val listener = object : PhoneStateListener() {
        override fun onServiceStateChanged(state: ServiceState?) {
            val now = state?.state == ServiceState.STATE_IN_SERVICE
            if (now == inService) return
            inService = now
            onChange()
        }

        override fun onDisplayInfoChanged(info: TelephonyDisplayInfo) {
            val now = CellStatus.generation(info.networkType, info.overrideNetworkType)
            if (now == displayed) return
            displayed = now
            onChange()
        }
    }

    /** 모바일 데이터를 켜고 끌 때, 망이 멈추고 풀릴 때 */
    private val network = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            lost.remove(network)
            onChange()
        }

        override fun onLost(network: Network) {
            lost.add(network)
            onChange()
        }

        /** 신호 세기가 바뀌어도 오므로 멈춤·풀림이 바뀔 때만([connected]) */
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            val now = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_SUSPENDED)
            if (now == suspended) return
            suspended = now
            onChange()
        }
    }

    fun start() {
        // 유심이 둘이면 데이터를 쓰는 쪽
        val base = context.getSystemService(TelephonyManager::class.java)?.takeIf { it.phoneType != TelephonyManager.PHONE_TYPE_NONE } ?: return
        val sub = SubscriptionManager.getDefaultDataSubscriptionId()
        val phone = if (SubscriptionManager.isValidSubscriptionId(sub)) base.createForSubscriptionId(sub) else base
        tm = phone
        // 안드로이드 11 의 표시 정보 알림은 전화 권한을 묻는다
        val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PhoneStateListener.LISTEN_DISPLAY_INFO_CHANGED else 0
        runCatching { phone.listen(listener, PhoneStateListener.LISTEN_SERVICE_STATE or display) }
        runCatching {
            cm.registerNetworkCallback(
                NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR).build(),
                network, Handler(Looper.getMainLooper()),
            )
        }
    }

    /** 서비스 상태와 망 종류는 남겨 둔다: 지우면 홈에 돌아올 때 막대만 그렸다가 글자를 붙여 두 번 그린다. 다시 들으면 지금 값으로 맞는다 */
    fun stop() {
        val phone = tm ?: return
        runCatching { phone.listen(listener, PhoneStateListener.LISTEN_NONE) }
        runCatching { cm.unregisterNetworkCallback(network) }
        tm = null
        suspended = false
        lost.clear()
    }

    /** 지금 상태. 쓸 수 있는 유심이 없거나 비행기 모드면 null(상태 줄에 넣지 않는다). [wifi] 는 와이파이에 연결돼 있는지 */
    fun read(wifi: Boolean): CellStatus? {
        val phone = tm ?: return null
        return runCatching {
            if (phone.simState != TelephonyManager.SIM_STATE_READY) return null
            if (Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) != 0) return null
            val level = phone.signalStrength?.level ?: 0
            val linked = connected()
            // 서비스 상태는 통화 망의 것이라 데이터 전용 유심은 붙어 있어도 아니라고 할 수 있다: 연결된 모바일 망이 없고,
            // 와이파이를 쓰는 동안(모바일 망이 쉰다)은 신호도 없을 때만. 신호 값은 끊긴 뒤에도 잠깐 옛 값이라 와이파이가 없으면 보지 않는다.
            // 표시 정보([displayed])는 망이 끊겨도 마지막 종류가 남아 있어 보지 않는다(안드로이드 16 에뮬)
            val noService = inService == false && linked == null && (level == 0 || !wifi)
            CellStatus(
                level = if (noService) 0 else level,
                generation = if (noService || !phone.isDataEnabled) null else displayed ?: linked?.let(::generationOf),
                noService = noService,
            )
        }.getOrNull()
    }

    /** 연결된 모바일 데이터 망. 서비스가 끊기면 망이 멈춤(suspended)으로 남기도 해 그것은 뺀다(안드로이드 11 에뮬) */
    private fun connected(): Network? = cm.allNetworks.firstOrNull { n ->
        n !in lost && cm.getNetworkCapabilities(n)?.let {
            it.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) && it.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                it.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_SUSPENDED)
        } == true
    }

    /** 연결된 모바일 망의 종류(표시 정보를 받지 못하는 안드로이드 11 까지) */
    private fun generationOf(network: Network) = cm.getNetworkInfo(network)?.let { CellStatus.generation(it.subtype) }
}

package com.woody.pebbledesk

import android.app.Dialog
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.content.pm.ApplicationInfo
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Typeface
import android.hardware.input.InputManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.text.TextUtils
import android.text.style.TypefaceSpan
import android.text.style.ForegroundColorSpan
import android.text.Spanned
import android.text.SpannableStringBuilder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.woody.pebbledesk.Pace.leftText
import com.woody.pebbledesk.readers.BookFiles
import com.woody.pebbledesk.readers.ReaderApps
import java.time.LocalDate
import kotlin.math.pow

/** ① 홈: 맨 위 두 줄 · 지금 읽는 책과 읽고 있는 앱 · 자주 쓰는 앱 · 하단 줄 */
class HomeActivity : EinkActivity() {
    private lateinit var topBar: TopBarView
    /**
     * 홈 틀(상단·책 자리·함께 읽는 책 줄·자주 쓰는 앱)을 글자 · 간격 설정과 상관없이 고정하는가. 기기가 앱의 밀도를 덮어써
     * 화면이 작아졌으면(BOOX 앱 최적화의 앱별 DPI) 고정하지 않고 글자 · 간격대로 잡는다(글자를 줄여 함께 읽는 책 줄을 맞출 수 있게).
     * 덮어썼어도 화면이 오히려 넓어졌으면(iReader, 이슈 #29) 고정한다([Ui.screenShrunk]). 홈 모양은 이것과 상관없다([homeStyle]).
     */
    private val fixedFrame by lazy { !Ui.screenShrunk(this) }

    /** 틀 높이를 잴 때: 고정이면 기준 크기 글자로, 아니면 지금 글자대로 */
    private fun <T> frameText(block: () -> T): T = if (fixedFrame) Ui.atBaseText(block) else block()

    /** 시험용 위젯 테두리([HomePrefs.debugWidgetBorders], 디버그 빌드만) */
    private val widgetBorders by lazy { (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0 && prefs.debugWidgetBorders }
    private fun View.widget(): View = apply {
        if (widgetBorders) foreground = GradientDrawable().apply { setStroke(maxOf(2, dp(1)), Color.RED) }
    }

    /**
     * 가로 화면: 상단은 세로와 같고, 그 아래 왼쪽 칸에 책 자리(세로 화면 폭 [Ui.DESIGN_WIDTH_DP] 까지), 오른쪽 칸에 자주 쓰는 앱을 높이만큼 둔다.
     * 칸마다 세로 화면과 같은 좌우 여백이고 두 칸 사이에 옅은 세로 선.
     */
    private val wide by lazy { landscape() }

    /** 바형 세로 화면(맨 앞 책 위를 조금 더 띄운다, [heroPad]). 가로면 책 자리가 낮아 보통 화면처럼 둔다. */
    private val tall get() = Ui.tallScreen && !wide

    /** 맨 앞 책 글자 칸 간격(지금 · 가장 줄인 간격 = 최소. [buildHero] 가 정한다, 색면 위아래 여백 [heroPad] 도 이것으로) */
    private var mainLevel = MAIN_NORMAL

    /** 함께 읽는 책 줄의 모양(아래 글자·옆 글자·글자만, 여백·제목 줄 수·표지 폭. [buildHero] 가 정한다) */
    private var alsoLevel = SIDE
    /** 큰 표지 모양에서 맨 앞 책을 키울 때 함께 읽는 책 제목 위 여백에서 뺀 dp([ALSO_COMPACT_TOP_DP]) */
    private var alsoTopTrim = 0

    /** 함께 읽는 책을 표지 아래 글자로 그리는가(아니면 표지 옆 글자, 또는 글자만) */
    private val bigAlso get() = alsoLevel.big

    /**
     * 세로 홈 자주 쓰는 앱이 낮은가([HomePrefs.favShort], 가로는 늘 false). [refresh] 가 정한다.
     * 낮으면 책 자리 맨 아래 여백을 [SHORT_PAD_BOTTOM_DP] 로 줄인다(남는 높이는 홈 배치 규칙대로 책 자리에서 나눈다, [buildHero]).
     */
    private var short = false

    /**
     * 홈 모양(설정 › 화면). 어떤 경우에도 고른 그대로다: 밀도를 덮어써도, 책 자리가 아주 낮아도 그 모양 안에서 줄인다([libraryShelf]·[coverShelf]).
     * (1.9.1 까지는 덮어쓰거나 낮으면 기본 모양으로 그려, iReader 가 밀도를 무시하는 동안 고른 모양이 먹히지 않았다. 이슈 #29)
     */
    private val homeStyle get() = prefs.homeStyle

    /** 자주 쓰는 앱 격자 칸 수: 설정한 값([HomePrefs.favColumns]). 가로 페블처럼 오른쪽 칸이 좁으면 3칸. [refresh] 가 정한다 */
    private var gridColumns = HomePrefs.FAV_COLUMNS.first()
    /** 자주 쓰는 앱 격자에 이름을 보이는가([HomePrefs.favNames]). [refresh] 가 정한다 */
    private var gridNames = true

    /** 가로 홈 오른쪽 칸이 좁아 격자를 3칸으로 두는가 */
    private val narrowPane by lazy { wide && resources.displayMetrics.widthPixels - heroPaneWidth() - 2 * dp(Ui.MARGIN) < dp(GRID_NARROW_DP) }

    /** 가로 화면 왼쪽(책) 칸 폭: 화면의 [HERO_PANE_RATIO], 세로 화면 폭까지 */
    private fun heroPaneWidth() = minOf(dp(Ui.DESIGN_WIDTH_DP), (resources.displayMetrics.widthPixels * HERO_PANE_RATIO).toInt())

    /** 글자 칸 묶음: 틀을 고정하면 다 들지 않는 줄을 그리지 않는다([FitColumn]). 고정하지 않으면 1.5.3 까지와 같다. */
    private fun column(): LinearLayout = if (fixedFrame) FitColumn(this) else vbox()
    /** 읽고 있는 책 자리. 자주 쓰는 앱 높이가 고정이라 남는 높이를 모두 차지하고, 책이 한 권이면 표지가 그만큼 커진다. */
    private lateinit var hero: FrameLayout
    private var heroHeight = 0
    /**
     * 자주 쓰는 앱 제목 줄과 그 기본 높이, 지금 그 위 여백에서 줄여 책 자리에 준 높이(px). 큰 표지 모양에서 맨 앞 책이 최대보다 작을 때만 줄인다([buildHero]).
     * 책 자리 높이([heroHeight])는 이만큼 커져 있어, 모양은 늘 줄이기 전 높이로 고른다(줄였다 폈다 오가지 않게).
     */
    private var favHeader: View? = null
    private var favHeaderH = 0
    private var favTrim = 0
    /** 자주 쓰는 앱 제목 줄: 왼쪽 제목, 오른쪽 끝에 페이지(여러 쪽일 때만) */
    private lateinit var favPage: TextView
    private lateinit var favLine: View
    private lateinit var favRows: PagedRows
    /** 함께 읽는 책 쪽: 지금 쪽, 쪽 수, 그 책들과 한 쪽의 책 수(둘 중 하나가 바뀌면 1쪽부터) */
    private var alsoPage = 0
    private var alsoCount = 0
    private var alsoIds: List<String> = emptyList()
    private var alsoPerPage = ALSO_COLS
    /** 그린 함께 읽는 책 줄(밀기를 여기서 시작했는지 본다)과, 쪽을 바꿔 그 줄의 칸만 다시 채우는 함수. 줄이 없으면 null. */
    private var alsoView: View? = null
    private var fillAlso: ((Int) -> Unit)? = null
    private val alsoPaged = object : Paged {
        override val page get() = alsoPage
        override val pageCount get() = alsoCount
        override fun next() = showAlso(alsoPage + 1)
        override fun prev() = showAlso(alsoPage - 1)
    }
    /** 이번 손가락이 함께 읽는 책 줄에서 시작했는가(그 줄을 밀면 책을, 다른 곳을 밀면 자주 쓰는 앱을 넘긴다) */
    private var touchOnAlso = false

    private fun showAlso(page: Int) {
        if (page !in 0 until alsoCount || page == alsoPage) return
        alsoPage = page
        fillAlso?.invoke(page)
    }

    /** 하단 가운데: 오늘 읽은 시간 · 연속 독서일(켜 두었고 권한이 있을 때만) */
    private lateinit var readingText: TextView

    private var apps: List<AppEntry> = emptyList()
    /**
     * 지난번에 그린 책 자리와 자주 쓰는 앱의 내용. 같으면 다시 만들지 않는다(빠른 설정을 닫거나 앱에서 돌아올 때 불필요한 전자잉크 갱신을 막는다).
     * 둘을 따로 보아 바뀐 쪽만 다시 만든다(책 자리 높이가 정해지거나 책이 바뀌어도 자주 쓰는 앱은 그대로).
     */
    private var shownHero: List<Any?>? = null
    /** 맨 앞 책의 시간 글자([refresh] 가 한 번 세어 책 자리를 다시 그릴지 가르고 [mainInfo] 가 쓴다) */
    private var mainExtras = MainExtras()
    private var shownFavs: List<Any?>? = null

    /** 홈 맨 바깥 뷰(흰 바탕과 배경 사진을 직접 칠한다) */
    private lateinit var root: LinearLayout
    /** 배경 사진([Wallpaper.spec], 홈으로 돌아올 때마다 [refresh] 가 정한다). null 이면 흰 바탕 */
    private var wallpaperSpec: Wallpaper.Spec? = null
    private val wallpaper = Wallpaper.Cache()

    private val statusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            updateStatus()
            // 날이 바뀌면 오늘 읽은 시간을 0 부터. 부팅 직후 잠금이 풀리면 그때부터 읽은 시간을 셀 수 있다.
            if (intent.action == Intent.ACTION_DATE_CHANGED || intent.action == Intent.ACTION_USER_UNLOCKED) {
                updateReading()
                // 반납일 글자(`반납 1일 남음` → `오늘 반납`)는 날에 따라 바뀐다(바뀐 책 자리만 다시 그린다)
                refresh()
                // 끝난 날을 저장했으면 떠 있던 메뉴는 옛 기록이다
                Sheet.dismissStale(this@HomeActivity)
            }
            // BOOX 런처는 잠금이 풀려야 띄울 수 있고, 화면이 꺼진 동안 죽었을 수 있다.
            if (intent.action == Intent.ACTION_USER_UNLOCKED || intent.action == Intent.ACTION_SCREEN_ON) Device.keepBooxLauncher(context)
        }
    }
    private val lightObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = updateStatus()
    }
    /**
     * 끊긴 와이파이. 시스템은 끊김(onLost)을 알린 뒤에 네트워크 목록에서 빼서, 알림을 받자마자 읽으면 끊긴 와이파이가
     * 아직 남아 있을 수 있다(안드로이드 14 기기에서 끊어도 아이콘이 남았다가 다른 화면에 다녀오면 지워졌다). 다시 연결될 때까지 뺀다.
     */
    private val lostWifi = mutableSetOf<Network>()
    /** 와이파이 연결·끊김(연결 방송은 안드로이드 11 에뮬에서 오지 않았다) */
    private val wifiCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            lostWifi.remove(network)
            updateStatus()
        }
        override fun onLost(network: Network) {
            lostWifi.add(network)
            updateStatus()
        }
    }
    /**
     * 블루투스 이어폰·리모컨이 붙고 떨어질 때. 안드로이드 12+ 는 연결 방송(`ACTION_CONNECTION_STATE_CHANGED`)이 '근처 기기' 권한
     * 없이는 오지 않아, 상태 줄이 연결을 짐작하는 소리 출력·외부 입력 장치의 바뀜으로 다시 읽는다([DeviceStatus]).
     */
    private val audioCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) = updateStatus()
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) = updateStatus()
    }
    private val inputListener = object : InputManager.InputDeviceListener {
        override fun onInputDeviceAdded(deviceId: Int) = updateStatus()
        override fun onInputDeviceRemoved(deviceId: Int) = updateStatus()
        override fun onInputDeviceChanged(deviceId: Int) = Unit
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildViews()
    }

    override fun onResume() {
        super.onResume()
        if (recreating) return
        // KOReader 처럼 지켜보지 않고 데이터로 아는 앱에서 그사이 열고 닫은 책을 먼저 맞춘다(책 자리·읽은 시간을 그리기 전에)
        if (Storage.isUnlocked(this)) ReaderWatchService.syncFileApps()
        refresh()
        // 읽은 시간은 다른 앱에서 돌아올 때만 바뀐다(레이아웃 때의 refresh 에서는 다시 세지 않는다).
        updateReading()
        // 시작하기를 띄웠으면 그것이 자동 추가를 설명한다. 화면 크기 안내 · 자동 추가 안내 · 책 파일 읽기 안내 순(앞의 것이 뜨면 뒤의 것은 다음에 돌아올 때. 가운데 창이 겹치지 않게)
        // 새 판 창이 떠 있으면 다른 안내는 다음에 돌아올 때(가운데 창이 겹치지 않게)
        if (!OnboardingActivity.showOnce(this, prefs) && updateDialog?.isShowing != true) {
            warnDensity()
            if (densityDialog?.isShowing != true) warnAutoOff()
            if (densityDialog?.isShowing != true && autoOffDialog?.isShowing != true) warnFileAccess()
            if (densityDialog?.isShowing != true && autoOffDialog?.isShowing != true && fileDialog?.isShowing != true) askSameBook()
        }
        Update.onChange = { updates.onChange(); offerUpdate() }
        updates.onChange()
        offerUpdate()
        Update.checkFromHome(this)
        Device.keepBooxLauncher(this)
    }

    /**
     * 홈이 앞에서 입력을 받고 있는가(메뉴·창이 떠 있지 않다): 투명배경이미지 단추가 홈에도 뜨는 때([ScreenArtButton]).
     * 바뀔 때마다 자동 추가 서비스에 알린다(홈은 이북 앱이 아니라 서비스가 알림을 받지 않는다).
     */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        focused = hasFocus
        ReaderWatchService.refreshScreenArt()
    }

    override fun onPause() {
        super.onPause()
        if (focused) { focused = false; ReaderWatchService.refreshScreenArt() }
        handler.removeCallbacks(stalledLater)
        Update.onChange = null
    }

    override fun onDestroy() {
        updates.dismiss()
        super.onDestroy()
    }

    /** 새 판 창·받는 중 창 */
    private val updates = UpdateSheets(this)
    /** 떠 있는 새 판 창 */
    private var updateDialog: Dialog? = null

    /**
     * 새 판이 나왔으면 화면 가운데에 알린다(바뀐 점과 `설치`, [UpdateSheets.notice]). 판마다 하루 한 번까지: `닫기` 면 다음 날 다시,
     * `이 버전은 알리지 않기` 면 그 판은 다시 띄우지 않는다(설정 › 업데이트에는 그대로 보인다). 다른 가운데 창이 떠 있거나 시작하기 전이면 다음에.
     */
    private fun offerUpdate() {
        val release = (Update.state as? Update.State.Available)?.release ?: return
        fun today() = "${release.version}@${LocalDate.now()}"
        if (!prefs.onboarded || prefs.updateSkip == release.version || prefs.updateShown == today()) return
        if (listOf(updateDialog, densityDialog, autoOffDialog, fileDialog).any { it?.isShowing == true }) return
        val maxHeight = window.decorView.height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels
        // 닫는 날을 띄운 날로 적는다(회전으로 사라지면 다시 띄운다). 설치 허용 안내로 갔으면 허용하고 돌아왔을 때(시스템이 앱을 다시 시작한다) 다시.
        updateDialog = updates.notice(release, maxHeight, onSkip = { prefs.updateSkip = release.version }) { askedAllow ->
            prefs.updateShown = if (askedAllow) null else today()
        }
    }

    /** 떠 있는 '자동 추가가 꺼져 있습니다'·'멈춰 있습니다' 창(홈에 돌아올 때마다 하나만) */
    private var autoOffDialog: android.app.Dialog? = null
    /** 떠 있는 창이 '멈춰 있습니다' 인가(아니면 '꺼져 있습니다') */
    private var autoOffStalled = false
    private val handler = Handler(Looper.getMainLooper())
    /** 켜져 있는데 붙지 않은 채 [STALLED_WAIT_MS] 가 지났으면 '멈춰 있습니다' 창(홈이 앞에 있을 때만, onPause 에서 거둔다) */
    private val stalledLater = Runnable {
        if (ReaderWatchService.isEnabled(this) && !ReaderWatchService.bound && !(autoOffDialog?.isShowing == true && autoOffStalled) &&
            densityDialog?.isShowing != true && updateDialog?.isShowing != true && fileDialog?.isShowing != true) warnStalled()
    }

    /**
     * 읽는 책 자동 추가(접근성)가 꺼져 있으면 홈에 돌아올 때마다 화면 가운데에 알린다: 편 책이 읽고 있는 책에 들어오지 않고 읽은 시간도
     * 어느 책인지 모르게 된다(업데이트·시스템이 저절로 끄기도 한다). 켜져 있는데 서비스가 붙지 않은 채면 조금 기다렸다 '멈춰 있습니다'([warnStalled]).
     * 켜져 붙어 있으면 뜨지 않는다(떠 있던 창도 닫는다). 두 창의 `다시 보지 않기` 를 누른 뒤로 서비스가 한 번도 붙지 않았으면 뜨지 않는다([autoNoticeSkipped]).
     */
    private fun warnAutoOff() {
        handler.removeCallbacks(stalledLater)
        if (!prefs.onboarded || !Storage.isUnlocked(this)) return
        val on = ReaderWatchService.isEnabled(this)
        val shown = autoOffDialog?.takeIf { it.isShowing }
        // 켜져 붙어 있으면 그사이 켠 것이다: 떠 있던 안내는 닫는다
        if (on && ReaderWatchService.bound) { shown?.dismiss(); return }
        if (autoNoticeSkipped()) { shown?.dismiss(); return }
        // 떠 있는 창이 지금 상태와 다르면(꺼짐 창이 떠 있는데 켰으나 멈춰 있음 등) 닫고 맞는 창을
        if (shown != null) { if (autoOffStalled == on) return; shown.dismiss() }
        // 켜져 있는데 아직 안 붙었다: 앱이 막 떠 붙는 중일 수 있어 조금 기다렸다 본다([warnStalled])
        if (on) { handler.postDelayed(stalledLater, STALLED_WAIT_MS); return }
        val restricted = ReaderWatchService.mayBeRestricted
        // BOOX 는 다른 앱으로 넘어가고 5분이 지나면 이 앱을 강제 종료해 접근성이 꺼진다: 다시 켜기 전에 백그라운드 `무제한` 을(줄여도 남긴다)
        val boox = Device.hasBooxLauncher(this)
        fun sheet(hints: Boolean): Sheet {
            val desc = listOfNotNull(
                R.string.auto_off_desc, R.string.boox_background_hint.takeIf { boox },
                R.string.allow_hint.takeIf { hints }, R.string.restricted_hint.takeIf { hints && restricted },
            ).joinToString("\n\n") { getString(it) }
            val sheet = autoNotice(R.string.auto_off_title, desc, einkCenter = boox)
            if (restricted) sheet.item(getString(R.string.open_app_info)) { ReaderWatchService.openAppInfo(this) }
            return sheet.skipItem()
        }
        // 글자를 키워 화면을 넘으면 켜는 법 안내(허용·제한된 설정)를 빼고 첫 설명과 버튼만(설정 › 독서의 같은 안내에 다 있다)
        val full = sheet(hints = true)
        autoOffDialog = (if (full.height() <= window.decorView.height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels) full else sheet(hints = false)).show()
        autoOffStalled = false
    }

    /**
     * 자동 추가 창에서 `다시 보지 않기` 를 누른 뒤로 서비스가 한 번도 붙지 않았다([HomePrefs.autoNoticeSkip]): 이미 본 상태라 다시 알리지 않는다.
     * 한 번도 붙지 않는 기기(Viwoods AiPaper Mini 펌웨어 3.16.4 전)나 일부러 끈 사람은 이것으로 조용해지고, 잘 돌다 멈추는 기기(BOOX 얼리기·메모리 정리)는
     * 멈추기 전에 붙어 연결 때가 바뀌므로 다시 알린다.
     */
    private fun autoNoticeSkipped(): Boolean = prefs.autoNoticeSkip == ReaderWatchService.lifeLog(this).first

    /**
     * 자동 추가 안내 창의 맨 아래 `다시 보지 않기`: 창을 만든 때의 연결 때 [at] 을 적는다([autoNoticeSkipped]). 누르는 때의 값을 적으면
     * 창이 떠 있는 동안 서비스가 다시 붙었을 때 그 뒤의 멈춤까지 알리지 않게 된다.
     */
    private fun Sheet.skipItem(at: Long = ReaderWatchService.lifeLog(this@HomeActivity).first): Sheet =
        item(getString(R.string.dont_show_again)) { prefs.autoNoticeSkip = at }

    /**
     * 자동 추가 안내 창(화면 가운데, 기록이 바뀌어도 닫지 않는다)과 `접근성 설정 열기`. [freeze] 면 그 위에 `얼리기 설정 열기`,
     * [einkCenter] 면 그 위에 `E-Ink 센터 열기`(BOOX 백그라운드 `무제한`)
     */
    private fun autoNotice(title: Int, desc: String, freeze: Boolean = false, einkCenter: Boolean = false): Sheet =
        Sheet(this).header(getString(title), desc).centered().keepOnChange().apply {
            if (freeze) item(getString(R.string.boox_freeze_settings), bold = true) { Device.openBooxFreezeSettings(this@HomeActivity) }
            if (einkCenter) item(getString(R.string.boox_eink_center), bold = true) { Device.openBooxOptimization(this@HomeActivity, componentName) }
        }.item(getString(R.string.open_accessibility), bold = true) { ReaderWatchService.openSettings(this) }

    /**
     * 접근성에서는 켜져 있는데 서비스가 붙어 있지 않다(켜진 채 강제 중지되거나 메모리 정리로 죽은 뒤 다시 켜면 시스템이 '멈춘 서비스'로 두고 붙이지 않는다.
     * 껐다 켜거나 앱을 업데이트해야 붙는다. 2026-10-16 에뮬레이터(안드로이드 11)에서 확인): 그동안은 편 책을 모르니 꺼짐과 같이 화면 가운데에 알린다.
     * BOOX 가 얼렸다 푼 뒤에도 이렇게 된다(2026-10-20 에뮬레이터에서 `pm disable-user`·`enable` 로 확인). 이 앱이 BOOX 얼리기
     * 대상이면([Device.booxAutoFreeze]) 얼리기에서 빼라는 말과 `얼리기 설정 열기` 를 더한다(빼지 않으면 다시 켜도 또 멈춘다).
     * 한 번도 붙은 적이 없으면(Viwoods AiPaper Mini 펌웨어 3.16.4 전: 켜져 있는데 시스템이 붙이지 않는다) 껐다 켜도 안 되면 이 기기에서는 동작하지 않는다고,
     * `다시 보지 않기` 를 누르고 책을 직접 넣으라고 한다.
     */
    private fun warnStalled() {
        autoOffDialog?.takeIf { it.isShowing }?.dismiss()
        val freeze = Device.booxAutoFreeze(this) == true
        val connected = ReaderWatchService.lifeLog(this).first
        val fix = when { freeze -> R.string.auto_stalled_boox; connected == 0L -> R.string.auto_stalled_never; else -> R.string.auto_stalled_fix }
        val desc = getString(R.string.auto_stalled_desc) + "\n\n" + getString(fix)
        autoOffDialog = autoNotice(R.string.auto_stalled_title, desc, freeze).skipItem(connected).show()
        autoOffStalled = true
    }

    /** 떠 있는 '책 파일 읽기를 켜 주세요' 창 */
    private var fileDialog: Dialog? = null

    /**
     * 책 파일 읽기 안내: 책 파일 읽기가 필요한 앱(KOReader·문리더·네오리더·이지뷰어)으로 꺼진 채 읽었으면
     * 홈으로 돌아올 때 그 앱마다 화면 가운데에 묻는다(`모든 파일에 액세스 열기` / `다시 보지 않기`). 그 앱을 쓸 때만 적히므로
     * 깔아만 둔 앱은 묻지 않는다([HomePrefs.fileNoticeWanted]). 띄우면 그 앱은 지우고, 다음에 그 앱으로 읽고 돌아오면 또 묻는다(`다시 보지 않기` 를 누를 때까지).
     */
    private fun warnFileAccess() {
        if (fileDialog?.isShowing == true) return
        val wanted = prefs.fileNoticeWanted
        if (wanted.isEmpty()) return
        if (BookFiles.canRead(this)) { prefs.fileNoticeWanted = emptySet(); return }
        val pkg = wanted.first()
        prefs.fileNoticeWanted = wanted - pkg
        if (pkg in prefs.fileNoticeSkip) return
        // 그 사이 업데이트로 책 파일 읽기를 쓰지 않게 된 앱(1.7.2 까지의 문리더)은 묻지 않는다
        if (ReaderApps.forPackage(this, pkg)?.needsBookFiles != true) return
        val name = AppStore.readerLabel(this, pkg) ?: return
        // 앱 이름이 길면(1.7.2 까지 묻던 Moon+ Reader Pro) 낱말 가운데서 줄이 나뉘어('가 / 져오려면') 띄어쓴 곳에서만 나누게
        fileDialog = Sheet(this).header(keepWords(getString(R.string.file_notice_title, name)), getString(R.string.file_notice_desc)).centered().keepOnChange()
            .item(getString(R.string.open_file_access), bold = true) { BookFiles.request(this) }
            .item(getString(R.string.dont_show_again)) { prefs.fileNoticeSkip = prefs.fileNoticeSkip + pkg }
            .show()
    }

    /** 떠 있는 '같은 책인가요?' 창 */
    private var sameBookDialog: Dialog? = null

    /**
     * 같은 책인지 묻기: 이북 앱의 서재 제목과 읽는 화면 제목이 달랐던 짝([HomePrefs.sameBookAsk])을 홈으로 돌아올 때 하나씩 묻는다(아래 메뉴, `같은 책` / `다른 책`).
     * 답하면 [HomePrefs.sameBooks]·[HomePrefs.otherBooks] 로 옮기고, 답하지 않고 닫으면 다음에 다시 묻는다. 읽는 화면 제목의 책이 없으면(지움) 묻지 않고 버린다
     */
    private fun askSameBook() {
        if (sameBookDialog?.isShowing == true) return
        val keys = prefs.sameBookAsk
        val key = keys.firstOrNull() ?: return
        val pair = TitlePair.of(key)
        if (pair == null || (BookShelf.findByTitle(this, pair.read) == null && BookShelf.findLivePast(this, pair.read) == null)) {
            prefs.sameBookAsk = keys - key
            return
        }
        val app = AppStore.readerLabel(this, pair.pkg) ?: pair.pkg
        fun answer(same: Boolean) {
            prefs.sameBookAsk = prefs.sameBookAsk - key
            if (same) prefs.sameBooks = prefs.sameBooks + key else prefs.otherBooks = prefs.otherBooks + key
        }
        val titles = vbox().apply {
            fun row(label: Int, title: String, top: Int) {
                addView(text(getString(label), 15f, color = Ui.LIGHT_GRAY), lp(MATCH, WRAP).apply { topMargin = dp(top) })
                addView(text(title, 19f, Ui.bold, lines = 2), lp(MATCH, WRAP).apply { topMargin = dp(4) })
            }
            row(R.string.same_book_read, pair.read, 0)
            row(R.string.same_book_shelf, pair.shelf, 14)
            addView(text(getString(R.string.same_book_note), 14f, color = Ui.LIGHT_GRAY, lines = 3), lp(MATCH, WRAP).apply { topMargin = dp(16) })
        }
        sameBookDialog = Sheet(this).header(getString(R.string.same_book_title), getString(R.string.same_book_desc, app)).noClose().keepOnChange()
            .note(titles)
            .item(getString(R.string.same_book_yes), bold = true) { answer(true) }
            .item(getString(R.string.same_book_no)) { answer(false) }
            .show()
    }

    /** 떠 있는 '화면이 크게 보입니다' 창(홈에 돌아올 때마다 하나만) */
    private var densityDialog: Dialog? = null

    /**
     * 앱이 맞춘 밀도([Ui.designDpi])가 먹히지 않고 기기가 정한 더 높은 밀도로 그려지면(BOOX 앱 최적화의 앱별 DPI 등, [Ui.screenShrunk]) 홈에 돌아올 때마다 알린다.
     * 더 낮은 밀도(iReader 펌웨어가 재부팅 전까지 무시, 이슈 #29)는 화면이 작게 보여 알리지 않는다.
     * 화면 전체가 크게 보이고 홈의 함께 읽는 책 줄이 들지 않을 수 있다. 바꾸는 곳이 기기마다 달라 안내만 한다(BOOX 는 그 방법을 적는다).
     * `다시 보지 않기` 를 누르면 그 값(`지금/맞출 값`)으로는 다시 알리지 않는다.
     */
    private fun warnDensity() {
        val actual = resources.displayMetrics.densityDpi
        val pair = "$actual/${Ui.designDpi}"
        if (fixedFrame || prefs.densityWarnSkip == pair || densityDialog?.isShowing == true) return
        val desc = getString(
            if (Device.hasBooxLauncher(this)) R.string.density_changed_desc_boox else R.string.density_changed_desc,
            actual, Ui.designDpi,
        )
        densityDialog = Sheet(this).header(getString(R.string.density_changed_title), desc).centered().keepOnChange()
            .item(getString(R.string.dont_show_again)) { prefs.densityWarnSkip = pair }
            .show()
    }

    /**
     * 상태 줄은 홈이 보이는 동안 계속 갱신한다. 빠른 설정 창이 위에 떠 있으면 홈은 멈춤(pause) 상태지만
     * 뒤에 보이므로, 거기서 와이파이·조명 등을 바꾸면 바로 반영되어야 한다.
     */
    override fun onStart() {
        super.onStart()
        topBar.use24Hour = prefs.clock24h
        topBar.dateStyle = prefs.dateStyle
        registerReceiver(statusReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_USER_UNLOCKED)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED)
        })
        val main = Handler(Looper.getMainLooper())
        runCatching {
            getSystemService(ConnectivityManager::class.java).registerNetworkCallback(
                NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(),
                wifiCallback, main,
            )
        }
        runCatching { getSystemService(AudioManager::class.java).registerAudioDeviceCallback(audioCallback, main) }
        runCatching { getSystemService(InputManager::class.java).registerInputDeviceListener(inputListener, main) }
        Device.lightKeys.forEach { contentResolver.registerContentObserver(Settings.System.getUriFor(it), false, lightObserver) }
        updateStatus()
    }

    override fun onStop() {
        runCatching { unregisterReceiver(statusReceiver) }
        runCatching { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(wifiCallback) }
        lostWifi.clear()
        runCatching { getSystemService(AudioManager::class.java).unregisterAudioDeviceCallback(audioCallback) }
        runCatching { getSystemService(InputManager::class.java).unregisterInputDeviceListener(inputListener) }
        contentResolver.unregisterContentObserver(lightObserver)
        super.onStop()
    }

    /** 홈 버튼을 다시 누르면 첫 페이지로(자주 쓰는 앱·함께 읽는 책 모두) */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (::favRows.isInitialized) favRows.showPage(0)
        showAlso(0)
    }

    /** 홈에서 뒤로 가기는 아무것도 하지 않는다. */
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() = Unit

    /** 함께 읽는 책 줄에서 시작한 밀기는 책을, 그 밖은 자주 쓰는 앱을 넘긴다. 책이 한 쪽뿐이면 자주 쓰는 앱. */
    override fun onSwipe(toLeft: Boolean): Boolean {
        val rows: Paged = if (touchOnAlso && alsoCount > 1) alsoPaged else favRows
        if (rows.pageCount <= 1) return false
        if (toLeft) rows.next() else rows.prev()
        return true
    }

    /**
     * 페이지 버튼은 설정 `홈에서 넘길 곳` 의 줄만 넘긴다(마지막으로 만진 줄을 따라가지 않는다).
     * 그 줄이 한 쪽뿐이거나 그려져 있지 않으면(칸에 들지 않음) 키를 먹지 않는다.
     */
    override fun onPageKey(next: Boolean): Boolean = when {
        prefs.pageKeysAlso -> alsoView?.let(::drawn) == true && alsoPaged.turn(next)
        ::favRows.isInitialized -> favRows.turn(next)
        else -> false
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) touchOnAlso = alsoView?.let { touches(it, ev) } == true
        return super.dispatchTouchEvent(ev)
    }

    /** [view] 가 그려져 있는가(칸에 다 들지 않아 그리지 않은 줄([FitColumn])은 보이게 둬도 빼고) */
    private fun drawn(view: View): Boolean {
        val parent = view.parent as? View ?: return false
        return view.isShown && view.bottom <= parent.height
    }

    /** [view] 가 그려져 있고 손가락이 그 안에서 눌렸는가 */
    private fun touches(view: View, ev: MotionEvent): Boolean {
        if (!drawn(view)) return false
        val at = IntArray(2).also { view.getLocationInWindow(it) }
        return ev.x >= at[0] && ev.x < at[0] + view.width && ev.y >= at[1] && ev.y < at[1] + view.height
    }

    /**
     * 홈에서는 안드로이드 상단바를 숨긴다. 위에서 아래로 쓸면 잠깐 나온다.
     * 설정 `기기 상단 바` 를 `보이기` 로 하면 보인다(교보 sam 7 처럼 빠른 설정이 상단 바 버튼뿐인 기기).
     * 그때는 시각·배터리 등이 겹치지 않게 홈 상단(로고·시계·상태 줄)을 빼고, 그 자리에 빈 띠를 두어 상단 바와 띄운다
     * (컬러면 색면 위에. 색면 안 표지 위아래 여백은 그대로 같다).
     */
    override fun applyStatusBar() {
        val show = prefs.showStatusBar
        topBar.visibility = if (show) View.GONE else View.VISIBLE
        (topBar.parent as View).setPadding(0, if (show) dp(STATUS_BAR_GAP_DP) else 0, 0, 0)
        super.applyStatusBar()
    }

    /** 화면이 꺼져 있을 때는 그리지 않는다(슬립화면 위에 덧그리지 않도록). 켜지면 SCREEN_ON 으로 다시 부른다. */
    private fun updateStatus() {
        if (!::topBar.isInitialized || !getSystemService(PowerManager::class.java).isInteractive) return
        topBar.update(DeviceStatus.read(this, lostWifi))
    }

    private fun buildViews() {
        // 흰 바탕은 배경(background)으로 두지 않고 직접 칠한다. 크레마는 앱이 바뀔 때마다 배경이 있는 뷰 묶음(창의 맨 바깥 포함)에
        // 명암 필터를 다시 걸고 다시 그려, 홈으로 돌아올 때 전자잉크가 한 번 더 깜빡인다. 창 배경도 그래서 비운다. 배경 사진도 여기서 그린다.
        root = object : LinearLayout(this) {
            override fun dispatchDraw(canvas: Canvas) {
                canvas.drawColor(Color.WHITE)
                // 사진이 바뀌었으면 그리기 전에 그 자리에서 만든다(흰 바탕을 한 번 그린 뒤 사진을 덧그리면 전자잉크가 깜빡인다)
                wallpaper.get(context, wallpaperSpec, width, height)?.let { canvas.drawBitmap(it, 0f, 0f, null) }
                super.dispatchDraw(canvas)
            }
        }.apply { orientation = LinearLayout.VERTICAL }
        // 상단 위젯 높이는 늘 고정(기기가 밀도를 덮어써도, 2026-12-03 사용자 결정)
        topBar = TopBarView(this).apply { setOnClickListener { Device.openQuickSettings(this@HomeActivity) } }
        root.addView(topBar.widget(), lp(MATCH, WRAP))

        hero = FrameLayout(this)
        // 가로면 책 자리와 자주 쓰는 앱을 나란히(오른쪽 칸은 아래에서 채운다)
        val body = if (wide) hbox().apply { gravity = Gravity.TOP } else root
        if (wide) {
            root.addView(body, lp(MATCH, 0, 1f))
            body.addView(hero, lp(heroPaneWidth(), MATCH))
            body.addView(vline(PANE_LINE_INSET_DP))
        } else root.addView(hero, lp(MATCH, 0, 1f))
        // 높이가 정해지면(보통 처음 한 번) 이번 그리기를 건너뛰고 그 높이에 맞춰 책 자리를 채운 뒤 그린다.
        // (다음 차례로 미루면 빈 자리를 한 번 그린 뒤 다시 그리게 되어 전자잉크가 깜빡인다.)
        hero.viewTreeObserver.addOnPreDrawListener {
            if (hero.height == heroHeight) true else { shownHero = null; refresh(); false }
        }

        // 자주 쓰는 앱: 책 수와 상관없이 늘 목록 세 줄(격자는 그 높이 안에 두 줄) 높이. 낮게([HomePrefs.favShort])면 목록 두 줄 · 격자 한 줄
        // 홈의 틀(상단·책 자리·함께 읽는 책 줄·자주 쓰는 앱·하단 줄)은 글자 · 간격 설정과 상관없이 높이가 같다. 줄 간격은 홈에 쓰지 않고 글자만 키운다.
        // 가로면 상단 바로 아래라 조금 더 내린다. 쪽 표시는 목록을 만든 뒤 연결한다.
        val (favHeader, page) = pagedHeader(getString(R.string.favorites), if (wide) FAV_TITLE_TOP_WIDE_DP else FAV_TITLE_TOP_DP) { favRows }
        favPage = page
        this.favHeader = favHeader
        favHeaderH = favHeader.layoutParams.height
        favTrim = 0
        favLine = hline(1)
        // 가로면 오른쪽 칸 높이에 들어가는 만큼(책 자리와 따로라 줄 수를 고정하지 않아도 책 자리가 움직이지 않는다)
        favRows = PagedRows(this, if (fixedFrame) dp(Ui.ROW_DP) else rowDp(Ui.ROW_DP), fixedRows = if (wide) 0 else FAV_ROWS).apply { header = listOf(favHeader, favLine) }
        favRows.widget()
        if (wide) body.addView(favRows, lp(0, MATCH, 1f)) else root.addView(favRows, lp(MATCH, WRAP))

        root.addView(hline(1, inset = false))
        val footer = FrameLayout(this)
        // 왼쪽 모든 앱(사각형 넷)·오른쪽 설정(톱니)은 거울처럼 같은 칸이다
        footer.addView(footerIcon(R.drawable.ic_all_apps, R.string.all_apps, Gravity.START) {
            startActivity(AppListActivity.intent(this, AppListActivity.Mode.ALL))
        })
        readingText = text("", 15f, color = Ui.GRAY).apply {
            gravity = Gravity.CENTER
            setPadding(dp(16), 0, dp(16), 0)
            setOnClickListener { startActivity(ReadingActivity.intent(this@HomeActivity)) }
        }
        footer.addView(readingText, FrameLayout.LayoutParams(WRAP, MATCH, Gravity.CENTER))
        footer.addView(footerIcon(R.drawable.ic_settings, R.string.settings, Gravity.END) {
            startActivity(Intent(this, SettingsActivity::class.java))
        })
        root.addView(footer.widget(), lp(MATCH, dp(Ui.FOOTER_DP)))

        favRows.onPageChanged = {
            favPage.text = pageLabel(favRows)
        }
        setContentView(root)
        window.setBackgroundDrawable(null)
    }

    /** 하단 줄 양 끝 아이콘: 여백 쪽에 그림 칸, 안쪽에 누르는 자리를 더 둔다([side] 는 붙는 쪽 START·END) */
    private fun footerIcon(icon: Int, name: Int, side: Int, onClick: () -> Unit): View = PictureView(this).apply {
        drawable = getDrawable(icon)
        contentDescription = getString(name)
        val v = dp((Ui.FOOTER_DP - FOOTER_ICON_DP) / 2)
        val (start, end) = if (side == Gravity.START) Ui.MARGIN to FOOTER_TAP_DP else FOOTER_TAP_DP to Ui.MARGIN
        setPadding(dp(start), v, dp(end), v)
        setOnClickListener { onClick() }
        layoutParams = FrameLayout.LayoutParams(dp(Ui.MARGIN + FOOTER_ICON_BOX_DP + FOOTER_TAP_DP), MATCH, side)
    }

    /** 앱 목록과 설정을 다시 읽어 그린다. 홈으로 돌아올 때마다 부른다. */
    private fun refresh() {
        val changedPkgs = AppIcons.clearChangedPackages(this)
        apps = AppStore.loadAndPrune(this, prefs)
        // 맨 앞 책은 크게, 나머지는 함께 읽는 책 줄에서 쪽으로 넘긴다. 홈에서 숨긴 책은 건너뛴다.
        val books = BookShelf.onHome(this)
        // 맨 앞 책의 앱이 곧 읽고 있는 앱이다.
        val reading = books.firstOrNull()?.app?.let(::findApp)
        // 자주 쓰는 앱은 직접 넣고 뺀 그대로 보인다(위의 책·앱과 상관없다).
        val favs = favoriteApps(apps, prefs)
        val icons = prefs.showIcons
        // 설정에서 고른 팩과 아이콘을 가져오는 팩들(바꾸거나 업데이트하면 달라진다), 앱마다 고른 아이콘(그 앱이 보이는 자리만 다시 그린다).
        // 고른 팩을 따로 넣는다: 앱마다 고른 아이콘이 같은 팩이면 `기본` 으로 바꿔도 쓰는 팩들은 그대로다.
        val packs = prefs.iconPack to AppIcons.usedPacks(this).associateWith { IconPacks.stamp(this, it) }
        val ownIcons = prefs.iconOverrides
        val grid = prefs.favGrid
        short = prefs.favShort && !wide
        gridColumns = if (narrowPane) GRID_NARROW_COLUMNS else prefs.favColumns
        gridNames = prefs.favNames

        heroHeight = hero.height
        // 배경 사진(설정에서 고르거나 진하기를 바꾸고 돌아오면 바탕을 다시 그린다). 사진이 있으면 맨 앞 책 색면을 칠하지 않는다(책 자리를 다시 만든다).
        val wall = Wallpaper.spec(this, prefs.wallpaperStrength, Palette.current.color)
        if (wall != wallpaperSpec) { wallpaperSpec = wall; root.invalidate() }
        // 책이 없으면 자리 표시의 안내 줄이 자동 추가 켜짐에 따라 달라진다
        val watching = books.isEmpty() && ReaderWatchService.isEnabled(this)
        // 진행률·반납일 글자(반납일은 날이 바뀌면 달라진다)
        val status = books.map { bookStatus(it) }
        // 표지가 생겼는지(책 파일 표지는 뒤에서 꺼내 둔다: 압축 만화·만화 표지 도구를 받은 뒤. 책 목록이 그대로여도 다시 그리게)
        val covers = books.map { BookShelf.hasCover(this, it.id) }
        // 맨 앞 책의 읽은·남은 시간(다른 앱에서 읽고 오면 달라진다)
        // 보이는 글자로 비교한다(몇 초 더 읽어 분이 그대로면 다시 그리지 않게). 서재 모양은 맨 앞 책 글자 칸이 없다
        mainExtras = books.firstOrNull()?.takeIf { homeStyle != HomeStyle.LIBRARY }?.let(::mainExtras) ?: MainExtras()
        val heroState = listOf(books, reading, icons, packs, ownIcons[reading?.key], heroHeight, watching, status, covers, mainExtras, short, homeStyle, prefs.oneBookBig, wall != null)
        // 아이콘이 바뀌었을 수 있는 앱(그사이 업데이트된 앱)이 보이는 자리만 다시 그린다(다른 앱 업데이트로 홈 전체가 깜빡이지 않게).
        if (reading?.pkg in changedPkgs || heroState != shownHero) {
            shownHero = heroState
            buildHero(books, reading)
        }
        val favState = listOf(favs, icons, packs, favs.map { ownIcons[it.key] }, grid, short, gridColumns, gridNames)
        if (favs.none { it.pkg in changedPkgs } && favState == shownFavs) return
        shownFavs = favState
        // 격자 한 줄은 목록 세 줄 높이를 두 줄로 나눈 높이(낮게면 그 한 줄만). 가로는 높이에 들어가는 만큼.
        when {
            wide -> favRows.setShape(if (grid) PagedRows.GRID_AUTO else 0, 0)
            grid -> favRows.setShape(favGridRows(short), FAV_ROWS, favRows.listHeightPx(FAV_ROWS) / GRID_ROWS)
            else -> favRows.setShape(0, favListRows(short))
        }
        favRows.setRows(
            if (favs.isEmpty()) listOf {
                text(getString(R.string.favorites_empty), 18f, color = Ui.LIGHT_GRAY, lines = 2).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(Ui.MARGIN), 0, dp(Ui.MARGIN), 0)
                }
            } else if (grid) favs.chunked(gridColumns).let { lines ->
                // 한 쪽의 몇째 줄인지와, 그 쪽이 한 줄뿐인지(위 줄 모양으로 둔다). 한 쪽 줄 수는 그릴 때 정해져 있다(가로면 높이에 따라).
                lines.mapIndexed { i, line ->
                    {
                        val per = maxOf(1, favRows.perPage)
                        gridRow(line, i % per, per, lastAlone = i == lines.lastIndex && i % per == 0)
                    }
                }
            }
            else favs.map { app ->
                {
                    appRow(app, app.label, Ui.ROW_ICON_DP, Ui.ROW_SP, showIcon = icons).apply {
                        setOnClickListener { AppStore.launch(this@HomeActivity, app) }
                        setOnLongClickListener { showAppMenu(app, rename = true) { refresh() }; true }
                    }
                }
            }
        )
    }

    /**
     * 격자 한 줄([pos]: 한 쪽 [per] 줄 중 몇째 줄): 아이콘(흑백, 컬러 [Palette] 면 원래 색) 아래 이름 한 줄. 칸 수는 [gridColumns].
     * 줄들이 한 묶음으로 보이게 바깥(위 선 → 첫 줄, 끝 줄 → 하단 선)은 [GRID_OUTER_DP], 줄 사이는 [GRID_INNER_DP] 로 좁게 둔다.
     * 줄 높이(목록 높이를 줄 수로 나눈 값)에서 여백·이름 한 줄을 뺀 만큼 아이콘을 키우고(최대 [GRID_ICON_MAX_DP]), 그래도 남는 높이는 바깥으로 보낸다
     * (첫 줄은 아래에, 끝 줄은 위에, 가운데 줄(가로 화면)은 가운데에 붙인다). 한 줄뿐인 쪽([lastAlone])은 첫 줄 모양으로 위에 붙인다.
     * 칸이 좁으면(5·6칸) 아이콘을 칸 폭의 [GRID_ICON_WIDTH_RATIO] 까지 줄인다(이름 한 줄과 어울리게, 이름은 길면 `…`).
     * 이름을 끄면([gridNames]) 아이콘 크기는 이름이 있을 때의 높이로 정한 그대로 두고(칸 폭에는 들게), 줄 높이도 그대로(구역 높이가 변하지 않는다) 두고,
     * 구역(제목 선 아래 ~ 하단 선)의 위 여백·줄 사이·아래 여백을 모두 같게 한다: 남는 높이를 (줄 수 + 1)로 나눈 [namelessGap].
     * 몇째 줄이든 그 줄 칸 안에서 아이콘 위 여백은 gap × (줄 수 − 몇째) ÷ 줄 수(한 줄이면 가운데). 한 줄만 남은 쪽은 첫 줄 자리.
     * 격자에서는 '앱 아이콘' 설정과 상관없이 아이콘을 그린다.
     */
    private fun gridRow(line: List<AppEntry>, pos: Int, per: Int, lastAlone: Boolean): View = hbox().apply {
        // 함께 읽는 책 줄과 같은 칸(좌우 여백 + 칸 사이 간격)으로 나누고, 칸마다 아이콘과 이름을 가운데에 맞춘다.
        val first = pos == 0
        val last = pos == per - 1
        val inner = GRID_INNER_DP / 2
        // 이름이 있으면 줄 묶음 모양으로 붙이고 여백을 둔다(이름이 없으면 아이콘 크기를 정한 뒤 아래에서 정한다)
        if (gridNames) {
            gravity = when {
                first && last -> Gravity.CENTER_VERTICAL
                first && !lastAlone -> Gravity.BOTTOM
                first || last -> Gravity.TOP
                else -> Gravity.CENTER_VERTICAL
            }
            setPadding(dp(Ui.MARGIN), dp(if (first) GRID_OUTER_DP else inner), dp(Ui.MARGIN), dp(if (last) GRID_OUTER_DP else inner))
        }
        // 이름은 한 줄(길면 `…`)이라 글자를 키워도 이름 칸은 한 줄만큼만 커진다. 남는 높이를 아이콘에 준다.
        val labelH = text("가", 13f).run { measure(0, 0); measuredHeight }
        // 한 쪽이 한 줄이면(격자 1줄) 위아래 모두 바깥 여백
        val pads = if (first && last) 2 * GRID_OUTER_DP else GRID_OUTER_DP + inner
        val byHeight = (favRows.rowHeightPx - dp(pads + GRID_LABEL_GAP_DP) - labelH).coerceIn(dp(32), dp(GRID_ICON_MAX_DP))
        // 칸 폭(좌우 여백·칸 사이 간격을 뺀 폭을 칸 수로)
        val rowWidth = favRows.width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
        val cell = (rowWidth - 2 * dp(Ui.MARGIN) - (gridColumns - 1) * dp(GAP_DP)) / gridColumns
        val icon = if (gridNames) minOf(byHeight, maxOf(dp(32), (cell * GRID_ICON_WIDTH_RATIO).toInt()))
            else minOf(byHeight, cell - dp(GRID_ICON_SIDE_DP))
        if (!gridNames) {
            // 이름 없이: 위·줄 사이·아래 여백을 같게(한 줄만 남은 마지막 쪽은 pos 0 이라 앞 쪽 첫 줄 자리)
            gravity = Gravity.TOP
            setPadding(dp(Ui.MARGIN), namelessGap(icon, per) * (per - pos) / per, dp(Ui.MARGIN), 0)
        }
        line.forEachIndexed { i, app ->
            addView(vbox().apply {
                gravity = Gravity.CENTER_HORIZONTAL
                addView(picture(AppIcons.icon(context, app, icon)), lp(icon, icon))
                if (gridNames) addView(text(app.label, 13f).apply { gravity = Gravity.CENTER; ellipsize = TextUtils.TruncateAt.END }, lp(MATCH, WRAP).apply { topMargin = dp(GRID_LABEL_GAP_DP) })
                else contentDescription = app.label
                setOnClickListener { AppStore.launch(this@HomeActivity, app) }
                setOnLongClickListener { showAppMenu(app, rename = true) { refresh() }; true }
            }, lp(0, WRAP, 1f).apply { if (i > 0) marginStart = dp(GAP_DP) })
        }
        // 덜 찬 줄도 칸 폭이 같도록 빈 칸을 채운다.
        repeat(gridColumns - line.size) { addView(View(context), lp(0, 1, 1f).apply { marginStart = dp(GAP_DP) }) }
    }

    /** 이름 없는 격자의 여백(px): 한 쪽 [per] 줄의 높이에서 아이콘 [icon] 줄들을 뺀 높이를 위·줄 사이·아래([per] + 1 곳)에 똑같이 */
    private fun namelessGap(icon: Int, per: Int) = maxOf(0, per * (favRows.rowHeightPx - icon) / (per + 1))

    /**
     * 구역 제목(함께 읽는 책 · 자주 쓰는 앱): 작은 회색 굵은 글자, 아래에 가는 선. 높이는 기준 크기 글자일 때로 고정하고
     * 글자를 아래(선 쪽)에 붙여, 키운 글자는 위 여백([topDp])으로 자란다.
     */
    private fun sectionTitle(title: String, topDp: Int) = text(title, 13f, Ui.bold, Ui.GRAY).apply {
        val baseH = frameText { text(title, 13f, Ui.bold).run { measure(0, 0); measuredHeight } }
        layoutParams = lp(MATCH, dp(topDp) + baseH + dp(8))
        gravity = Gravity.BOTTOM
        setPadding(dp(Ui.MARGIN), 0, dp(Ui.MARGIN), dp(8))
    }

    /**
     * 구역 제목([sectionTitle])의 키운 글자가 위 여백을 [SECTION_GAP_MIN_DP](여백이 그보다 작으면 그 여백)보다 더 먹는가.
     * 함께 읽는 책 제목은 그러면 맨 앞 책 표지·그림자에 붙으므로 칸 높이는 그대로 두고 제목·쪽 표시 글자를 그리지 않는다([pagedHeader]).
     */
    private fun titleTooTall(title: String, topDp: Int): Boolean {
        val baseH = frameText { text(title, 13f, Ui.bold).run { measure(0, 0); measuredHeight } }
        val textH = text(title, 13f, Ui.bold).run { measure(0, 0); measuredHeight }
        return textH - baseH > dp(topDp) - dp(minOf(topDp, SECTION_GAP_MIN_DP))
    }

    /**
     * 쪽으로 넘기는 구역(함께 읽는 책 · 자주 쓰는 앱)의 제목 줄: 왼쪽 [sectionTitle], 오른쪽 끝에 쪽 표시 `‹ 1 / 2 ›`(제목과 같은 글자·여백,
     * 글자는 부르는 쪽이 채운다). 쪽 표시의 왼쪽 절반은 앞 쪽, 오른쪽 절반은 다음 쪽([rows]).
     */
    private fun pagedHeader(title: String, topDp: Int, hideTall: Boolean = false, rows: () -> Paged): Pair<LinearLayout, TextView> {
        val titleView = sectionTitle(title, topDp)
        val page = text("", 13f, Ui.bold, Ui.GRAY).apply {
            gravity = Gravity.BOTTOM
            setPadding(dp(24), 0, dp(Ui.MARGIN), dp(8))
            pagesClick(rows)
        }
        val header = hbox().apply {
            layoutParams = lp(MATCH, titleView.layoutParams.height)
            addView(titleView, lp(0, MATCH, 1f))
            addView(page, lp(WRAP, MATCH))
            // 키운 글자가 위 칸에 붙을 만큼이면 글자를 그리지 않는다(칸 높이는 그대로. 쪽은 밀어서 넘긴다)
            if (hideTall && titleTooTall(title, topDp)) { titleView.visibility = View.INVISIBLE; page.visibility = View.INVISIBLE }
        }
        return header to page
    }

    private fun findApp(key: String): AppEntry? = AppStore.find(this, key, apps)

    /** 하단 가운데의 `오늘 42분 · 5일째`(바형 화면은 `오늘` 없이). 사용 기록 액세스가 없으면(= 오늘 읽은 시간 꺼짐) 비운다. */
    private fun updateReading() {
        // 하루 합계(통계에서 뺀 카테고리의 책은 빼고). 권한이 없으면 null.
        val summary = ReadingLog.summary(this, ReadingLog.readerPackages(this))
        // 긴 것부터: `오늘 42분 · 5일째` → `42분 · 5일째` → `42분`(연속일은 이틀째부터). 바형은 `42분 · 5일째` 부터
        val lines = summary?.let {
            val time = duration(it.todayMs)
            fun withStreak(s: String) = if (it.streak >= 2) s + "  ·  " + getString(R.string.reading_streak, it.streak) else s
            val full = if (Ui.tallScreen) null else withStreak(getString(R.string.reading_today, time))
            listOfNotNull(full, withStreak(time), time).distinct()
        } ?: listOf("")
        fitReading(lines)
    }

    /**
     * 하단 가운데 글자는 화면 가운데에 두되, 모든 앱·설정 아이콘에 닿으면 둘 사이 가운데로 옮기고 그래도 들지 않으면 짧은 글로 바꾼다
     * (기기가 앱의 밀도를 덮어써 폭이 좁은 화면·키운 글자. HiBreak 에서 1.7.9 까지의 `모든 앱 ›` 글자에 겹쳤다). [lines] 는 긴 것부터.
     */
    private fun fitReading(lines: List<String>) {
        val width = resources.displayMetrics.widthPixels
        // 양쪽 아이콘 칸([footerIcon])의 안쪽 누르는 자리에는 글자가 들어가도 된다
        val left = dp(Ui.MARGIN + FOOTER_ICON_BOX_DP + FOOTER_GAP_DP)
        val right = width - dp(Ui.MARGIN + FOOTER_ICON_BOX_DP + FOOTER_GAP_DP)
        val paint = readingText.paint
        val line = lines.firstOrNull { paint.measureText(it) <= right - left } ?: lines.last()
        val half = paint.measureText(line) / 2
        val center = width / 2f
        readingText.translationX = if (center - half >= left && center + half <= right) 0f else (left + right) / 2f - center
        if (readingText.text.toString() != line) readingText.text = line
    }

    /** 파일을 다시 찾고 있는 책([openBook]. 그동안 같은 책을 또 누르면 무시한다) */
    private var findingFile: String? = null

    /**
     * 그 책의 앱을 연다(파일로만 여는 이북 앱은 그 책의 파일). 앱을 아직 안 정했거나 지워졌으면 고르러 간다.
     * 파일로만 여는 앱의 책인데 그 파일을 모르거나 없으면 뒤에서 다시 찾아 열고([AppStore.findBookFile]), 그래도 없으면(지워짐·옮겨짐)
     * 그 앱에서 한 번 열어 달라고 알린다.
     */
    private fun openBook(book: ShelfBook) {
        val app = book.app?.let(::findApp)
        if (app == null) return startActivity(AppListActivity.intent(this, AppListActivity.Mode.PICK_READER, book.id))
        if (AppStore.openBook(this, book, app) || findingFile == book.id) return
        findingFile = book.id
        Bg.run({ AppStore.findBookFile(this, book, app) }) { result ->
            findingFile = null
            if (isDestroyed) return@run
            val path = result.getOrNull()
            if (path == null || !AppStore.openFoundFile(this, book, app, path)) fileMissing(app)
        }
    }

    /** 파일로만 여는 이북 앱 [app] 의 책인데 그 파일을 찾지 못했다 */
    private fun fileMissing(app: AppEntry) {
        Sheet(this).header(getString(R.string.book_file_missing_title), getString(R.string.book_file_missing_desc, app.label)).centered().show()
    }

    /**
     * 함께 읽는 책 한 쪽의 잰 줄 높이: (표지 폭, 모양([alsoLevel]), 한 쪽의 칸 수, 책 자리 폭, 색면 아래 여백(테마·[mainLevel]), 글자 크기, 그 쪽 책마다 제목·앱 이름·진행률 글자)
     * → 높이([buildHero]). 높이를 바꾸는 값은 모두 열쇠에 넣는다(테마를 바꾸고 돌아오면 구역 제목 위 여백이 달라진다).
     */
    private val alsoHeights = HashMap<List<Any?>, Int>()

    /**
     * 읽고 있는 책 자리(DESIGN.md `홈 배치 규칙`). 없으면 같은 모양의 스켈레톤, 한 권이면 맨 앞 책(자주 쓰는 앱 위를 비우고),
     * 여러 권이면 맨 앞 책(최소 ~ 최대) + 아래 '함께 읽는 책' 줄(큰 표지부터 [ALSO_STEPS]).
     * 맨 앞 책·함께 읽는 책 높이는 지금 글자 크기로 잰다(책 자리 높이는 틀이라 기준 크기). 그래도 칸에 다 들지 않는 줄은 그리지 않는다([FitColumn]).
     */
    private fun buildHero(books: List<ShelfBook>, reading: AppEntry?) {
        // 서재 모양이면 상단 아래 여백을 줄인다(높이가 바뀌면 책 자리 높이가 바뀌어 다시 그린다, [hero] preDraw)
        topBar.compactBottom = homeStyle == HomeStyle.LIBRARY && !wide
        // 모양은 자주 쓰는 앱 제목 위 여백을 줄이기 전 높이로 고른다. 줄일 때만 [buildHeroIn] 이 [heroHeight] 를 늘려 둔다
        if (heroHeight > 0) heroHeight -= favTrim
        trimWanted = 0
        alsoTopTrim = 0
        buildHeroIn(books, reading)
        if (trimWanted != favTrim) favHeader?.let { h ->
            favTrim = trimWanted
            h.layoutParams.height = favHeaderH - favTrim
            h.requestLayout()
        }
    }
    private var trimWanted = 0

    private fun buildHeroIn(books: List<ShelfBook>, reading: AppEntry?) {
        hero.removeAllViews()
        mainLevel = MAIN_NORMAL
        alsoView = null
        fillAlso = null
        // 홈 모양이 표지·서재면 책 자리를 표지로 채운다(책이 없으면 어느 모양이든 같은 스켈레톤)
        val style = homeStyle
        // 표지 모양에서 책이 한 권이고 `크게`([HomePrefs.oneBookBig])면 기본 모양과 같이 맨 앞 책을 크게.
        // 책 자리가 아주 낮아도 기본 모양으로 바꾸지 않는다(고른 모양 안에서 줄인다. 기본 모양이 더 높이가 든다, 이슈 #29)
        if (style != HomeStyle.BASIC && books.isNotEmpty() && !(style == HomeStyle.COVER && books.size == 1 && prefs.oneBookBig)) {
            if (heroHeight <= 0) return
            hero.addView(bookWidgets(books, reading, style), FrameLayout.LayoutParams(MATCH, MATCH))
            return
        }
        // 함께 읽는 책(맨 앞 책 다음)을 [perPage] 권씩 쪽으로. 책이 바뀌었으면(누른 책이 맨 앞으로 올라감 등) 1쪽부터.
        // 칸 수는 모양을 3칸으로 고른 뒤 정한다(아래, [ALSO_COLS_BIG]). 책 자리 높이를 모를 때는 지난번 칸 수 그대로(쪽이 1쪽으로 돌아가지 않게).
        val rest = books.drop(1)
        // 지난번이 표지·서재 모양이었으면 그 한 쪽의 책 수(가로 표지 모양은 함께 읽는 책 줄이 없어 0)라 3칸으로
        var perPage = if (alsoPerPage == ALSO_COLS_BIG) ALSO_COLS_BIG else ALSO_COLS
        var pages = rest.chunked(perPage)
        setPages(rest, pages.size, perPage)
        if (heroHeight <= 0) return
        val view: View = when {
            // 함께 읽는 책 줄이 없으면 맨 앞 책이 책 자리를 다 채우지 않고 자주 쓰는 앱 위를 [NO_ALSO_GAP_DP] 비운다
            books.isEmpty() -> skeleton(soloCoverWidth())
            // 한 권이면 크게(처음). `그대로`면 아래처럼 두 권 이상일 때와 같은 크기로 재고 함께 읽는 책 자리는 비운다(쪽이 없어 그 줄을 그리지 않는다)
            books.size == 1 && prefs.oneBookBig -> mainBook(books.first(), reading, soloCoverWidth(), mainRoom())
            @Suppress("KotlinConstantConditions") true -> bookWidgets(books, reading, HomeStyle.BASIC)
            // 1.9.3 까지의 기본 모양(단계 `ALSO_STEPS`). 위젯 구조로 옮겨 쓰지 않는다(PR-6 에서 지운다)
            else -> {
                /**
                 * [measureOnly] 면 표지 그림 대신 같은 크기의 빈 칸(높이만 잴 때. 표지는 폭마다 줄인 파일을 남긴다).
                 * 잴 때는 칸을 내용 높이로, 그릴 때는 잰 높이를 채우게 둔다(높이를 모를 때 채우는 칸은 높이 계산에서 빠진다).
                 */
                fun LinearLayout.alsoCells(coverW: Int, shown: List<ShelfBook>, measureOnly: Boolean) {
                    shown.forEachIndexed { i, book ->
                        addView(smallBook(book, coverW, measureOnly), lp(0, if (measureOnly || !fixedFrame) WRAP else MATCH, 1f).apply { if (i > 0) marginStart = dp(GAP_DP) })
                    }
                    // 덜 찬 쪽도 표지 폭·자리가 같도록 빈 칸을 채운다.
                    repeat(perPage - shown.size) { addView(View(context), lp(0, 1, 1f).apply { marginStart = dp(GAP_DP) }) }
                }
                fun alsoRow(coverW: Int, shown: List<ShelfBook>, measureOnly: Boolean = false) = vbox().apply {
                    // 컬러면 맨 앞 책 색면이 그만큼 아래로 내려와 있어 위 여백을 줄인다(색면 아래 [FIELD_GAP_DP] 는 남긴다, [belowFieldDp]).
                    val (header, pageText) = pagedHeader(getString(R.string.also_reading), belowFieldDp(alsoLevel.headerTopDp - alsoTopTrim), hideTall = true) { alsoPaged }
                    if (!measureOnly) pageText.text = pageLabel(alsoPaged)
                    addView(header)
                    addView(hline(1))
                    val cells = hbox().apply {
                        gravity = Gravity.TOP
                        clipChildren = false
                        setPadding(dp(Ui.MARGIN), dp(alsoLevel.cellTopDp), dp(Ui.MARGIN), 0)
                        alsoCells(coverW, shown, measureOnly)
                    }
                    addView(cells, lp(MATCH, 0, 1f))
                    if (!measureOnly) {
                        alsoView = this
                        // 쪽을 넘기면 칸과 쪽 표시만 바꾼다(맨 앞 책은 다시 그리지 않는다).
                        fillAlso = { p ->
                            cells.removeAllViews()
                            cells.alsoCells(coverW, pages[p], false)
                            pageText.text = pageLabel(alsoPaged)
                        }
                    }
                }
                fun View.measuredIn(): Int {
                    measure(
                        View.MeasureSpec.makeMeasureSpec(hero.width, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                    )
                    return measuredHeight
                }
                // 쪽마다 줄 높이(제목 줄 수·진행률)가 다를 수 있어 가장 높은 쪽으로 잰다(넘겨도 맨 앞 책 표지 크기가 그대로).
                // 쪽마다 잰 높이는 그 쪽에 보이는 글자로 기억해 둔다(진행률 하나가 바뀌어도 모든 쪽을 다시 만들어 재지 않게).
                fun alsoHeight(coverW: Int): Int {
                    if (alsoHeights.size > ALSO_HEIGHTS_MAX) alsoHeights.clear()
                    return pages.indices.maxOf { p ->
                        val key = listOf(coverW, alsoLevel, alsoTopTrim, perPage, hero.width, fieldBottom, Ui.textScale, pages[p].map { listOf(it.title, it.app?.let(::findApp)?.label, bookStatus(it, withDue = false)) })
                        alsoHeights.getOrPut(key) { alsoRow(coverW, pages[p], measureOnly = true).measuredIn() }
                    }
                }
                // 모양은 늘 3칸으로 고른다(4칸은 그 뒤에 표지를 줄이지 않을 때만)
                perPage = ALSO_COLS
                pages = rest.chunked(perPage)
                val base = if (short) SHORT_PAD_BOTTOM_DP else HERO_PAD_BOTTOM_DP
                var padBottom = base
                // 칸 폭(표지 테두리 빼고)
                fun cellWidth(cols: Int) = (hero.width - 2 * dp(Ui.MARGIN) - (cols - 1) * dp(GAP_DP)) / cols - dp(2)
                val cellW = cellWidth(ALSO_COLS)
                val mainMax = mainMaxW()
                // 맨 앞 책이 먼저다: 가장 긴 글자(제목 두 줄·저자·읽고 있는 앱·반납일·진행률)가 다 드는 표지 높이(지금 간격 / 가장 줄인 간격).
                // 지금 책이 아니라 가장 긴 글자로 봐서 책이 바뀌어도 같은 기기에서 모양이 바뀌지 않는다. 글자 크기 설정은 그대로 넣어 잰다.
                val mainNeed = HashMap<MainLevel, Int>()
                fun need(level: MainLevel) = mainNeed.getOrPut(level) { mainNeedHeight(reading, level, mainMax) }
                // 가장 긴 글자의 칸 셋(제목은 두 줄에서 잘리고, 앱·진행률·반납일). 앱 줄은 앱을 아는 책이 있을 때만(이름은 그 앱으로)
                val worst = ShelfBook(
                    id = "", title = "가".repeat(60), author = "", updatedAt = 0, progress = 100, due = LocalDate.now().toEpochDay() + 30,
                    // 한 권(`그대로`)이면 함께 읽는 책도 그 책의 앱일 것으로 본다(두 권이 되어도 맨 앞 책 크기가 그대로이게)
                    app = (rest.ifEmpty { books }).firstNotNullOfOrNull { b -> b.app?.takeIf { findApp(it) != null } },
                )
                val worstLabel = worst.app?.let(::findApp)?.label
                fun worstRow(level: AlsoLevel, coverW: Int): Int {
                    alsoLevel = level
                    return alsoHeights.getOrPut(listOf("worst", level, alsoTopTrim, coverW, perPage, hero.width, fieldBottom, worstLabel, Ui.textScale)) {
                        alsoRow(coverW, List(perPage) { worst }, measureOnly = true).measuredIn()
                    }
                }
                // 함께 읽는 책 줄 높이. 한 권(`그대로`)이면 쪽이 없어 가장 긴 글자의 줄로 잰다(그 줄은 그리지 않고 비운다)
                fun rowHeight(coverW: Int) = if (pages.isEmpty()) worstRow(alsoLevel, coverW) else alsoHeight(coverW)
                var chosen: AlsoLevel? = null
                var mainW = 0
                var alsoW = dp(SMALL_COVER_DP)
                // 함께 읽는 책 모양과 맨 앞 책 간격([ALSO_STEPS]): 처음 드는 것. 아래 글자(큰 표지) 모양은 두 표지를 2 : 1 로 나눈다([HomeShelf.bigAlso]:
                // 함께 읽는 책 [BIG_ALSO_MIN_DP] 이상, 맨 앞 책은 최소(지금 간격의 가장 긴 글자가 다 드는 높이) 이상·최대 [mainMaxW] 까지).
                // 함께 읽는 책 [BIG_ALSO_MIN_DP] 를 두면 맨 앞 책이 최소보다 작아지면 다음 단계. 옆 글자·글자만 모양은 남는 높이를 맨 앞 책에(최대까지), 그래도 남으면 그 줄 아래 빈칸.
                // 기기가 앱의 밀도를 덮어써 틀을 고정하지 않을 때도 같다(높이는 실제 화면에서 잰다. 1.8.1 까지는 늘 작은 표지에 남는 높이를 맨 앞 책에 주어
                // 바형(미니파워)에서 함께 읽는 책 아래가 크게 비었다).
                for ((level, ml) in ALSO_STEPS) {
                    mainLevel = ml
                    val need = need(ml)
                    val pad = level.padBottomDp?.let { minOf(it, base) } ?: base
                    // 맨 앞 책 표지 높이와 함께 읽는 책 줄이 쓸 수 있는 높이
                    val room = mainRoom(0, pad)
                    if (level.big) {
                        val minW = dp(BIG_ALSO_MIN_DP)
                        if (wide || cellW < minW) continue
                        val text = worstRow(level, minW) - (minW * 3 / 2 + dp(2))
                        // 두 표지의 높이(맨 앞 책 + 함께 읽는 책). 맨 앞 책이 상한이면 글자 칸이 표지 아래로 늘어난다([mainBook])
                        val (mw, aw) = HomeShelf.bigAlso(room - text - dp(2), need, minW, mainMax, cellW) ?: continue
                        mainW = mw
                        alsoW = aw
                    } else {
                        val coverW = if (level.textOnly) 0 else dp(SMALL_COVER_DP)
                        mainW = HomeShelf.sideMain(room - worstRow(level, coverW), need, mainMax) ?: continue
                        alsoW = coverW
                    }
                    chosen = level
                    padBottom = pad
                    break
                }
                // 어느 모양으로도 안 되면(책 자리가 아주 낮거나 글자가 아주 큼) 맨 앞 책은 최소, 함께 읽는 책 줄은 그리지 않는다
                val noAlso = chosen == null
                alsoLevel = chosen ?: TEXT1
                if (noAlso) {
                    mainLevel = MAIN_MIN
                    mainW = minOf(mainMax, (need(MAIN_MIN) * 2 + 2) / 3)
                }
                // 아래 글자 모양은 표지 말고 줄 높이가 표지 크기와 상관없어 가장 작은 표지로 잰 것에 표지 높이만 더한다(모든 쪽을 다시 재지 않게)
                fun alsoRowH() = when {
                    noAlso -> 0
                    bigAlso -> dp(BIG_ALSO_MIN_DP).let { minW -> rowHeight(minW) - (minW * 3 / 2 + dp(2)) } + alsoW * 3 / 2 + dp(2)
                    else -> rowHeight(alsoW)
                }
                var alsoH = alsoRowH()
                // 큰 표지면 표지를 줄이지 않고 4칸(칸 [ALSO_CELL_BIG_MIN_DP] 이상)이 들 때 4권씩([HomeShelf.bigAlsoFits]). 글자 크기는 보지 않는다
                // (키워서 제목이 짧아지는 것은 사용자가 고른 것, 2026-11-27 사용자 결정). 칸이 좁아 앱 이름·진행률이 두 줄이 되어, 가장 긴 글자의 줄이 높아지거나
                // 지금 책들의 줄이 3칸으로 고를 때 남겨 둔 높이(가장 긴 글자의 줄, 제목은 잘린 한 줄)를 넘으면 3칸 그대로: 맨 앞 책 표지는 3칸으로 고른 그대로다.
                // 남겨 둔 높이와 비교한다(지금 책들의 3칸 줄과 비교하면 3칸에선 다 보이고 4칸에서만 `…` 로 잘리는 제목이 그 줄을 몇 px 높여 책에 따라 3칸이 됐다).
                if (!noAlso && bigAlso && pages.isNotEmpty() && HomeShelf.bigAlsoFits(cellWidth(ALSO_COLS_BIG), alsoW, dp(ALSO_CELL_BIG_MIN_DP))) {
                    val minW = dp(BIG_ALSO_MIN_DP)
                    val worst3 = worstRow(alsoLevel, minW)
                    val reserved = maxOf(alsoH, worst3 - (minW * 3 / 2 + dp(2)) + alsoW * 3 / 2 + dp(2))
                    perPage = ALSO_COLS_BIG
                    pages = rest.chunked(perPage)
                    val alsoH4 = alsoRowH()
                    if (worstRow(alsoLevel, minW) > worst3 || alsoH4 > reserved) {
                        perPage = ALSO_COLS
                        pages = rest.chunked(perPage)
                    } else alsoH = maxOf(alsoH, alsoH4)
                }
                setPages(rest, pages.size, perPage)
                // 큰 표지 모양에서 맨 앞 책이 최대보다 작으면 함께 읽는 책 줄 아래(자주 쓰는 앱 제목 위까지) 여백을 줄여 그만큼 맨 앞 책을 키운다
                // (함께 읽는 책 줄·그 위 간격은 그대로. 2026-12-03 사용자 결정, Neo 3 Ultra 사진). 다른 모양·맨 앞 책이 최대인 화면은 그대로다.
                if (!noAlso && bigAlso && !wide && mainW < mainMax) {
                    val trim = dp(FAV_TITLE_TOP_DP - FAV_TITLE_TOP_TRIM_DP)
                    // 함께 읽는 책 제목 위 여백도 [ALSO_COMPACT_TOP_DP] 까지 줄인다(줄 높이에서 그만큼 빠진다)
                    val top = belowFieldDp(alsoLevel.headerTopDp) - belowFieldDp(minOf(alsoLevel.headerTopDp, ALSO_COMPACT_TOP_DP))
                    alsoTopTrim = alsoLevel.headerTopDp - minOf(alsoLevel.headerTopDp, ALSO_COMPACT_TOP_DP)
                    alsoH -= dp(top)
                    val gain = trim + dp(top) + dp(padBottom) - dp(minOf(padBottom, BIG_COMPACT_PAD_DP))
                    padBottom = minOf(padBottom, BIG_COMPACT_PAD_DP)
                    mainW = minOf(mainMax, (mainW * 3 / 2 + gain) * 2 / 3)
                    heroHeight += trim
                    trimWanted = trim
                }
                val main = mainBook(books.first(), reading, mainW, mainRoom(alsoH, padBottom))
                // 책 자리에 남는 높이(아래 여백, 맨 앞 책이 최대라 남는 높이)도 함께 읽는 책 줄에 준다(빈칸은 그 줄 아래).
                // 어느 모양도 들지 않으면 그 줄을 두지 않는다(그리지 않은 줄이 누르기를 받지 않게).
                FitColumn(this@HomeActivity).apply {
                    addView(main)
                    val left = heroHeight - main.measuredIn()
                    if (!noAlso && pages.isNotEmpty() && alsoH <= left) addView(alsoRow(alsoW, pages[alsoPage]), lp(MATCH, left))
                }
            }
        }
        hero.addView(view, FrameLayout.LayoutParams(MATCH, WRAP))
    }

    /**
     * 쪽으로 넘기는 책들([paged])과 쪽 수, 한 쪽의 책 수([perPage])를 적어 둔다.
     * 책이 바뀌었거나(누른 책이 맨 앞으로 올라감 등) 한 쪽의 책 수가 바뀌었으면(함께 읽는 책 3칸 ↔ 4칸 등) 1쪽부터.
     */
    private fun setPages(paged: List<ShelfBook>, count: Int, perPage: Int) {
        val ids = paged.map { it.id }
        if (ids != alsoIds || perPage != alsoPerPage) alsoPage = 0
        alsoIds = ids
        alsoPerPage = perPage
        alsoCount = count
        alsoPage = alsoPage.coerceIn(0, maxOf(0, count - 1))
    }

    /**
     * 표지로 채우는 구역([header]: 제목 줄과 그 쪽 표시 [pageText], 선, 칸들): 쪽마다 [rows] 줄 × [cols] 칸. 줄들이 높이를 똑같이 나누고
     * (남는 높이는 줄 사이로) 덜 찬 칸은 비운다. 딱지가 표지 밖으로 나가도 자르지 않는다. 쪽을 넘기면 칸과 쪽 표시만 바꾼다.
     */
    private fun shelfSection(
        header: View, pageText: TextView, pages: List<List<ShelfBook>>, cols: Int, rows: Int, colGap: Int, padBottom: Int,
        rowH: Int = 0, rowGap: Int = 0, cell: (ShelfBook) -> View,
    ): View = vbox().apply {
        val cells = vbox().apply {
            clipChildren = false
            setPadding(dp(Ui.MARGIN), dp(SHELF_CELL_TOP_DP), dp(Ui.MARGIN), padBottom)
        }
        fun fill(page: Int) {
            cells.removeAllViews()
            for (r in 0 until rows) cells.addView(hbox().apply {
                gravity = Gravity.TOP
                clipChildren = false
                for (c in 0 until cols) {
                    val book = pages[page].getOrNull(r * cols + c)
                    addView(book?.let(cell) ?: View(context), lp(0, if (book == null) 1 else MATCH, 1f).apply { if (c > 0) marginStart = colGap })
                }
            }, (if (rowH > 0) lp(MATCH, rowH) else lp(MATCH, 0, 1f)).apply { if (r > 0) topMargin = rowGap })
            pageText.text = pageLabel(alsoPaged)
        }
        fill(alsoPage)
        addView(header)
        addView(hline(1))
        addView(cells, if (rowH > 0) lp(MATCH, WRAP) else lp(MATCH, 0, 1f))
        alsoView = this
        fillAlso = ::fill
    }

    /** 표지와 그 위 오른쪽 위의 반납일 딱지(가장자리에서 [DueTagView.INSET_DP], 반납일을 모르면 표지만) */
    private fun taggedCover(book: ShelfBook, widthPx: Int): View = FrameLayout(this).apply {
        clipChildren = false
        addView(coverView(book, widthPx), FrameLayout.LayoutParams(MATCH, MATCH))
        dueTag(book)?.let {
            addView(DueTagView(context, it), FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.END).apply {
                topMargin = dp(DueTagView.INSET_DP)
                marginEnd = dp(DueTagView.INSET_DP)
            })
        }
    }

    /** 표지를 누르면 맨 앞으로 올리고 그 앱을 연다. 길게 누르면 책 상세. */
    private fun View.opensBook(book: ShelfBook) {
        setOnClickListener {
            BookShelf.moveToFront(this@HomeActivity, book.id)
            openBook(book)
        }
        setOnLongClickListener { showBookMenu(book); true }
    }

    /**
     * 표지 아래 글자 칸 높이(px, 글자 100% 로 잰다. 위젯 높이는 글자 크기로 바뀌지 않는다, docs/home-widget-plan.md): ③ 제목 + 앱 이름 + 진행률,
     * ② 제목 + 진행률 막대(또는 읽는 화), ① 진행률 막대. [now] 면 지금 글자 크기로(옆 글자로 바꿀지 볼 때).
     */
    private fun shelfTexts(inner: Int, now: Boolean = false): List<Int> {
        fun h(sp: Float, face: Typeface = Ui.regular) = text("가", sp, face).apply { isFallbackLineSpacing = false }.heightAt(inner)
        fun measure(): List<Int> {
            val title = h(16f, Ui.bold)
            val status = h(13f)
            val two = dp(SHELF_TITLE_GAP_DP) + title + dp(SHELF_STATUS_GAP_DP) + status
            return listOf(two + dp(SHELF_STATUS_GAP_DP) + status, two, dp(COVER_ROW_EXTRA_DP))
        }
        return if (now) measure() else frameText(::measure)
    }

    /**
     * 책 목록 위젯([HomeLayout.Shelf])의 칸: 표지(반납일 딱지) 아래 글자 단계 [text](② 제목 · 진행률 막대(읽는 화), ① 막대). 글자가 커서 표지 아래 [textH] 에
     * 들지 않으면([side]) 같은 칸 높이 안에서 표지를 줄이고 글자를 옆에(제목 두 줄). 들지 않는 줄은 그리지 않는다.
     */
    private fun shelfCell(book: ShelfBook, coverW: Int, text: Int, textH: Int, side: Boolean, cellW: Int): View {
        fun line(value: String, sp: Float, face: Typeface = Ui.regular, color: Int = Ui.BLACK) =
            text(value, sp, face, color).apply { isFallbackLineSpacing = false }
        fun status(box: LinearLayout, w: Int) = when {
            // ③ 앱 이름 · 진행률 글자(기본 모양 함께 읽는 책)
            text == 0 -> {
                book.app?.let(::findApp)?.let { box.addView(line(it.label, 13f, color = Ui.GRAY), lp(w, WRAP).apply { topMargin = dp(SHELF_STATUS_GAP_DP) }) }
                bookStatus(book, withDue = false).forEach { box.addView(line(it, 13f, color = Ui.GRAY), lp(w, WRAP).apply { topMargin = dp(SHELF_STATUS_GAP_DP) }) }
            }
            text == 1 && book.chapter.isNotEmpty() -> box.addView(line(book.chapter, 13f, color = Ui.GRAY), lp(w, WRAP).apply { topMargin = dp(SHELF_STATUS_GAP_DP) })
            book.percentShown -> box.addView(ProgressLine(this, SHELF_BAR_DP).apply { percent = book.progress }, lp(w, WRAP).apply { topMargin = dp(if (text == 2) COVER_BAR_GAP_DP else SHELF_STATUS_GAP_DP + 4) })
            else -> Unit
        }
        fun FitColumn.centered() = apply { for (i in 0 until childCount) (getChildAt(i) as? TextView)?.gravity = Gravity.CENTER_HORIZONTAL }
        val rowH = coverW * 3 / 2 + dp(2) + textH
        if (side) return hbox().apply {
            gravity = Gravity.TOP
            clipChildren = false
            val w = minOf(cellW / 2, (rowH - dp(2)) * 2 / 3)
            addView(taggedCover(book, w), lp(w + dp(2), w * 3 / 2 + dp(2)))
            addView(FitColumn(context).apply {
                if (text <= 1) addView(line(book.title, 16f, Ui.bold).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END })
                status(this, MATCH)
            }, lp(0, rowH, 1f).apply { marginStart = dp(10) })
            opensBook(book)
        }
        return vbox().apply {
            gravity = Gravity.CENTER_HORIZONTAL
            clipChildren = false
            addView(FitColumn(context).apply {
                clipChildren = false
                gravity = Gravity.CENTER_HORIZONTAL
                addView(taggedCover(book, coverW), lp(coverW + dp(2), coverW * 3 / 2 + dp(2)))
                if (text <= 1) addView(line(book.title, 16f, Ui.bold), lp(MATCH, WRAP).apply { topMargin = dp(SHELF_TITLE_GAP_DP) })
                status(this, MATCH)
                if (text == 0) centered()
            }, lp(if (text == 0) MATCH else coverW + dp(2), rowH))
            opensBook(book)
        }
    }

    /**
     * 세로 홈의 책 자리(위젯 구조, docs/home-widget-plan.md): 맨 앞 책 위젯과 책 목록 위젯, 사이는 [WIDGET_GAP_DP](남는 높이는 두 간격에 반씩).
     * - 기본: 맨 앞 책 + 함께 읽는 책 한 줄(③ 제목 · 앱 · 진행률, 3칸 · 칸이 넓으면 4칸, 두 표지 2 : 1)
     * - 표지: 맨 앞 책 + 함께 읽는 책 표지(① 진행률 막대, 4열, 줄은 표지 넓이의 합이 가장 큰 것, 두 표지 1 : 0.714)
     * - 서재: 책 목록만(맨 앞 책 포함, ② 제목 · 진행률, 3열)
     * 위젯 높이는 글자 100% 로 잰다(글자 크기로 바뀌지 않는다). 키운 글자가 표지 아래에 들지 않으면 책 목록 안에서 옆 글자로.
     * 자주 쓰는 앱 제목 위 여백은 [FAV_TITLE_TOP_TRIM_DP] 만 남긴다(키운 글자가 위로 자랄 자리. 그 여백도 위젯 사이 간격에 든다).
     */
    private fun bookWidgets(books: List<ShelfBook>, reading: AppEntry?, style: HomeStyle): View {
        // 세로만: 자주 쓰는 앱 제목 위 여백을 줄여 그만큼 책 자리를 키운다(가로는 자주 쓰는 앱이 오른쪽 칸이라 책 자리와 상관없다)
        val trim = if (wide) 0 else dp(FAV_TITLE_TOP_DP - FAV_TITLE_TOP_TRIM_DP)
        heroHeight += trim
        trimWanted = trim
        val inner = hero.width - 2 * dp(Ui.MARGIN)
        val library = style == HomeStyle.LIBRARY
        val title = getString(if (library) R.string.now_reading else R.string.also_reading)
        // 구역 제목 위 [FAV_TITLE_TOP_TRIM_DP] 는 위젯 안(키운 글자가 자랄 자리. 자주 쓰는 앱 제목과 같다)
        val headerTop = FAV_TITLE_TOP_TRIM_DP
        val texts = shelfTexts(inner)
        val headerH = pagedHeader(title, headerTop) { alsoPaged }.first.layoutParams.height + dp(1) + dp(SHELF_CELL_TOP_DP)
        // 4칸 칸 폭이 제목이 읽히는 폭 이상이면 4칸, 아니면 3칸(기본·서재)
        // 칸 수: 표지 사이 [SHELF_COVER_GAP_DP] 를 두고 칸이 최소 폭 이상인 가장 많은 칸(여백은 적게, 표지는 많이. 2026-12-03 사용자 결정).
        // 최소 폭은 표지 아래 글자가 정한다: 제목이 있으면 [ALSO_CELL_BIG_MIN_DP](한국어 6~7자), 진행률 막대만이면 [COVER_WIDE_CELL_DP]
        val shelfGap = dp(SHELF_COVER_GAP_DP)
        fun mostCols(minCell: Int) = (SHELF_MAX_COLS downTo ALSO_COLS).firstOrNull { n -> (inner - (n - 1) * shelfGap) / n - dp(2) >= minCell } ?: ALSO_COLS
        val fourCols = mostCols(dp(ALSO_CELL_BIG_MIN_DP))
        val shelf = when (style) {
            HomeStyle.LIBRARY -> HomeLayout.Shelf(
                // 칸이 [ALSO_CELL_BIG_MIN_DP] 이상이면 4열(표지는 칸 폭까지 줄인다. 한 줄에 더 많이, 2026-12-03 사용자 결정)
                headerH = headerH, innerW = inner, colGap = shelfGap, texts = texts, startText = 1, cols = fourCols,
                rowGap = dp(LIB_ROW_GAP_DP), maxRows = LIB_MAX_ROWS, capW = dp(LIB_COVER_MAX_DP), minW = dp(LIB_CELL_MIN_DP),
            )
            HomeStyle.COVER -> HomeLayout.Shelf(
                headerH = headerH, innerW = inner, colGap = shelfGap, texts = texts, startText = 2, cols = mostCols(dp(COVER_WIDE_CELL_DP)),
                rowGap = dp(COVER_ROW_GAP_DP), maxRows = COVER_MAX_ROWS, capW = dp(COVER_ALSO_MAX_DP), minW = dp(COVER_ALSO_MIN_DP), ratio = COVER_RATIO,
            )
            HomeStyle.BASIC -> HomeLayout.Shelf(
                // 칸이 [ALSO_CELL_BIG_MIN_DP] 이상이면 4칸(표지가 커도 칸 폭까지 줄여 한 줄에 더 많이, 2026-12-03 사용자 결정. 바형도)
                headerH = headerH, innerW = inner, colGap = shelfGap, texts = texts, startText = 0, cols = fourCols,
                capW = Int.MAX_VALUE, minW = dp(SHELF_COVER_MIN_DP),
                // 두 표지가 상한이라 많이 남으면(바형) 한 줄 더(빈 간격 없이 위젯으로 채운다)
                rowGap = dp(LIB_ROW_GAP_DP), maxRows = 2,
            )
        }
        // 바형이면 맨 앞 책 표지 오른쪽 끝이 화면 가운데에서 [MAIN_CENTER_INSET_DP] 안쪽을 넘지 않는다(옆 글자가 화면 가운데에서 시작.
        // 절반을 넘으면 옆 글자 칸이 좁아 보였다, 2026-12-03 사용자 결정)
        val mainCapW = minOf(if (tall) hero.width / 2 - dp(Ui.MARGIN) - dp(MAIN_CENTER_INSET_DP) - dp(2) else Int.MAX_VALUE,
            if (style == HomeStyle.COVER) inner - dp(24) - dp(COVER_INFO_MIN_DP) - dp(2) else mainMaxW())
        val gap = dp(WIDGET_GAP_DP)
        // 맨 앞 책 위젯 아래 여백: 표지 그림자가 위젯 안에 들게(컬러면 색면 아래 여백, 그 안에 그림자 몫이 든다)
        val mainBottom = maxOf(dp(fieldBottom), dpf(SHADOW_DP + SHADOW_BLUR_DP).toInt() + 1)
        fun plan(level: MainLevel): HomeLayout.Plan {
            mainLevel = level
            val main = if (library) null else HomeLayout.Main(frameText { mainNeedHeight(reading, level, mainCapW) }, mainCapW, minOf(mainCapW, mainMaxW()) * 3 / 2)
            return HomeLayout.split(HomeLayout.Input(heroHeight - (if (library) 0 else mainBottom), gap, main, shelf))
        }
        // 지금 간격으로 책 목록이 들지 않으면 맨 앞 책을 가장 줄인 간격으로
        var plan = plan(MAIN_NORMAL)
        if (!library && (plan.rows == 0 || plan.text > shelf.startText)) {
            val tight = plan(MAIN_MIN)
            plan = if (tight.rows > 0 && (plan.rows == 0 || tight.text < plan.text)) tight else plan(MAIN_NORMAL)
        }
        val textH = texts[plan.text]
        // 지금 글자 크기의 글자 칸이 100% 로 잰 칸보다 높으면 옆 글자(칸이 넓어야 해 4칸이면 3칸)
        val side = shelfTexts(inner, now = true)[plan.text] > textH
        val cols = if (side && plan.cols > ALSO_COLS) plan.cols - 1 else plan.cols
        val list = if (library) books else books.drop(1)
        val perPage = cols * maxOf(plan.rows, 1)
        val pages = if (plan.rows == 0) emptyList() else list.chunked(perPage)
        setPages(list, pages.size, perPage)
        return vbox().apply {
            // 상단 바로 아래(상단·하단 줄과는 간격을 두지 않는다, 2026-12-03 사용자 결정)
            if (!library) addView(mainBook(books.first(), reading, plan.mainW, plan.mainBoxH).apply { setPadding(paddingLeft, 0, paddingRight, mainBottom) }.widget(), lp(MATCH, WRAP))
            if (pages.isEmpty()) return@apply
            // 위젯 사이 간격은 위젯 바깥(여백)에. 구역 제목은 책 목록 위젯의 맨 위(늘 그린다. 키운 글자는 위 간격으로 자란다, 10dp 라 표지에 닿지 않는다)
            val (header, pageText) = pagedHeader(title, headerTop) { alsoPaged }
            addView(shelfSection(header, pageText, pages, cols, plan.rows, shelf.colGap, 0,
                rowH = plan.coverW * 3 / 2 + dp(2) + textH + plan.spare / maxOf(plan.rows, 1), rowGap = shelf.rowGap) { book ->
                shelfCell(book, plan.coverW, plan.text, textH + plan.spare / maxOf(plan.rows, 1), side, shelf.cellW(cols) + dp(2))
            }.widget(), lp(MATCH, WRAP).apply {
                topMargin = plan.gapAbove
                bottomMargin = plan.gapBelow
            })
        }
    }

    /**
     * 서재 모양(DESIGN.md `홈 모양`): 모든 책을 같은 크기 표지 격자로. 구역 제목 `읽고 있는 책`(오른쪽 끝 쪽 표시) 아래 세로 3열 ·
     * 가로 두 줄, 칸마다 표지(반납일 딱지) · 제목 한 줄 · 진행률 막대(읽는 화를 알면 그 글자). 줄 수·표지 크기는 [HomeShelf].
     * 책 수와 상관없이 같은 크기라 책이 적으면 칸이 빈다. 넘치는 책은 쪽으로 넘긴다(함께 읽는 책과 같은 밀기·페이지 버튼).
     * 책 자리가 아주 낮으면 한 줄까지 줄이고, 그래도 모자라면 표지를 더 작게(하한 없음. 기본 모양으로 바꾸지 않는다).
     */
    private fun libraryShelf(books: List<ShelfBook>): View {
        val inner = hero.width - 2 * dp(Ui.MARGIN)
        val colGap = dp(GAP_DP)
        val (header, pageText) = pagedHeader(getString(R.string.now_reading), SHELF_TITLE_TOP_DP) { alsoPaged }
        // 표지 아래 글자 한 줄: 다른 글꼴의 글자(잘린 제목의 `…`, 라틴 글자 사이의 한글)가 줄을 높이지 않게 한다
        // (칸마다 줄 높이가 달라 제목·진행률 줄이 어긋나고, 고정한 높이에서 아래가 잘렸다). 잴 때와 그릴 때 같은 글자 칸을 쓴다.
        fun line(value: String, sp: Float, face: Typeface = Ui.regular, color: Int = Ui.BLACK) =
            text(value, sp, face, color).apply { isFallbackLineSpacing = false }
        // 제목 한 줄 + 진행률 줄(지금 글자 크기로), 표지 테두리 2dp
        val titleH = line("가", 16f, Ui.bold).heightAt(inner)
        val statusH = line("가", 13f).heightAt(inner)
        val textH = dp(2) + dp(SHELF_TITLE_GAP_DP) + titleH + dp(SHELF_STATUS_GAP_DP) + statusH
        val padBottom = dp(if (short) SHORT_PAD_BOTTOM_DP else HERO_PAD_BOTTOM_DP)
        val room = heroHeight - header.layoutParams.height - dp(1) - dp(SHELF_CELL_TOP_DP) - padBottom
        val grid = if (wide) HomeShelf.libraryWide(room, textH, dp(LIB_ROW_GAP_DP), inner, colGap, dp(LIB_COVER_MAX_DP), dp(LIB_COVER_MIN_DP), LIB_COLS).let {
            // 책 자리가 아주 낮아 표지가 [LIB_CELL_MIN_DP] 보다 작으면 열 수는 그 칸 폭으로 센다(표지 폭으로 세면 열이 수십 개가 되어 제목이 안 보인다)
            val cols = if (it.coverW >= dp(LIB_CELL_MIN_DP)) it.cols else maxOf(LIB_COLS, (inner + colGap) / (dp(LIB_CELL_MIN_DP) + colGap))
            it.copy(cols = cols, coverW = minOf(it.coverW, (inner - (cols - 1) * colGap) / cols - dp(2)))
        } else HomeShelf.library(room, textH, dp(LIB_ROW_GAP_DP), (inner - (LIB_COLS - 1) * colGap) / LIB_COLS - dp(2), dp(LIB_COVER_MAX_DP), dp(LIB_COVER_MIN_DP), LIB_COLS)
        // 표지 그림이 0 이 되지 않게(책 자리가 글자 줄보다도 낮을 때)
        val w = maxOf(grid.coverW, dp(1))
        val pages = books.chunked(grid.cols * grid.rows)
        setPages(books, pages.size, grid.cols * grid.rows)
        // 진행률 막대는 읽는 화 글자 줄 높이의 가운데에(책마다 줄 높이가 같게)
        val barTop = (statusH - dp(SHELF_BAR_DP)) / 2
        return shelfSection(header, pageText, pages, grid.cols, grid.rows, colGap, padBottom) { book ->
            vbox().apply {
                gravity = Gravity.CENTER_HORIZONTAL
                clipChildren = false
                addView(vbox().apply {
                    clipChildren = false
                    addView(taggedCover(book, w), lp(w + dp(2), w * 3 / 2 + dp(2)))
                    // 줄 높이는 잰 값으로 고정한다(책마다 같게)
                    addView(line(book.title, 16f, Ui.bold), lp(MATCH, titleH).apply { topMargin = dp(SHELF_TITLE_GAP_DP) })
                    when {
                        book.chapter.isNotEmpty() -> addView(line(book.chapter, 13f, color = Ui.GRAY), lp(MATCH, statusH).apply { topMargin = dp(SHELF_STATUS_GAP_DP) })
                        // 진행률은 막대만(% 글자는 두지 않는다, 표지 모양의 함께 읽는 책과 같다)
                        book.progress >= 0 -> addView(ProgressLine(context, SHELF_BAR_DP).apply { percent = book.progress }, lp(MATCH, WRAP).apply { topMargin = dp(SHELF_STATUS_GAP_DP) + barTop })
                    }
                }, lp(w + dp(2), WRAP))
                opensBook(book)
            }
        }
    }

    /**
     * 표지 모양(DESIGN.md `홈 모양`): 맨 앞 책(기본 모양과 같은 표지 옆 글자) 아래 `함께 읽는 책`을 표지로만(세로 4열, 높이에 드는 만큼 줄,
     * 표지에 반납일 딱지 · 아래에 진행률 막대). 두 표지 크기는 [HomeShelf]: 맨 앞 책은 가장 긴 글자가 드는 높이(최소)를 먼저 지키고,
     * 책 수와 상관없이 같은 크기다(한 권이면 아래가 빈다. 한 권이고 [HomePrefs.oneBookBig] 면 부르지 않고 기본 모양의 한 권으로 그린다).
     * 책 자리가 아주 낮아 함께 읽는 책 줄이 들지 않으면 맨 앞 책만 그린다(가로와 같다. 기본 모양으로 바꾸지 않는다).
     */
    private fun coverShelf(books: List<ShelfBook>, reading: AppEntry?): View {
        val inner = hero.width - 2 * dp(Ui.MARGIN)
        val colGap = dp(COVER_COL_GAP_DP)
        val rowGap = dp(COVER_ROW_GAP_DP)
        val rowExtra = dp(2) + dp(COVER_ROW_EXTRA_DP)
        val padBottom = dp(if (short) SHORT_PAD_BOTTOM_DP else HERO_PAD_BOTTOM_DP)
        // 맨 앞 책 표지 폭 상한: 세로는 옆 글자 칸을 [COVER_INFO_MIN_DP] 남기는 폭, 가로는 기본 모양과 같다
        val mainCapW = if (wide) mainMaxW() else inner - dp(24) - dp(COVER_INFO_MIN_DP) - dp(2)
        // 구역 제목 줄(컬러면 맨 앞 책 색면 아래 여백만큼 위 여백을 줄인다: [mainLevel] 에 따라 달라진다)
        fun header() = pagedHeader(getString(R.string.also_reading), belowFieldDp(COVER_TITLE_TOP_DP)) { alsoPaged }
        // 함께 읽는 책 구역(제목 줄·선·위 여백)의 높이
        fun alsoHead() = header().first.layoutParams.height + dp(1) + dp(SHELF_CELL_TOP_DP)
        // 두 표지와 줄들이 나눌 높이
        fun room() = heroHeight - dp(heroPad) - dp(2) - dp(fieldBottom) - alsoHead() - padBottom
        // 함께 읽는 책 줄이 들지 않으면(줄 0) 그 구역의 높이도 맨 앞 책에 준다(글자 간격도 이 높이로 고른다)
        fun shelf() = room().let { room ->
            (if (wide) HomeShelf.coverWide(room, rowExtra, inner, colGap, dp(COVER_WIDE_CELL_DP), COVER_COLS, dp(COVER_ALSO_MIN_DP), mainCapW * 3 / 2)
            else HomeShelf.cover(
                room, rowExtra, rowGap, COVER_COLS, minOf(dp(COVER_ALSO_MAX_DP), (inner - (COVER_COLS - 1) * colGap) / COVER_COLS - dp(2)),
                dp(COVER_ALSO_MIN_DP), dp(MAIN_MAX_DP) * 3 / 2, mainNeedHeight(reading, MAIN_MIN, mainCapW), mainCapW * 3 / 2,
            )).let { if (it.rows == 0) it.copy(mainH = minOf(room + alsoHead(), mainCapW * 3 / 2)) else it }
        }
        var shelf = shelf()
        // 지금 간격으로 글자가 다 들지 않으면 가장 줄인 간격으로 다시 잰다(색면 여백도 줄어 높이가 조금 는다).
        // 함께 읽는 책 줄이 들지 않을 때도 가장 줄인 간격으로 재 보고, 그래도 들지 않으면 지금 간격 그대로(맨 앞 책만)
        val mainFits = shelf.mainH >= mainNeedHeight(reading, MAIN_NORMAL, mainCapW)
        if (!mainFits || shelf.rows == 0) {
            mainLevel = MAIN_MIN
            val tight = shelf()
            if (!mainFits || tight.rows > 0) shelf = tight else mainLevel = MAIN_NORMAL
        }
        val rest = books.drop(1)
        val pages = if (shelf.rows == 0) emptyList() else rest.chunked(shelf.cols * shelf.rows)
        setPages(rest, pages.size, shelf.cols * shelf.rows)
        val w = shelf.alsoW
        val alsoH = if (shelf.rows == 0) 0 else shelf.rows * (w * 3 / 2 + rowExtra) + (shelf.rows - 1) * rowGap
        val main = mainBook(books.first(), reading, maxOf(shelf.mainH * 2 / 3, dp(1)), if (shelf.rows == 0) room() + alsoHead() else room() - alsoH)
        return vbox().apply {
            addView(main)
            if (pages.isEmpty()) return@apply
            val (header, pageText) = header()
            addView(shelfSection(header, pageText, pages, shelf.cols, shelf.rows, colGap, padBottom) { book ->
                vbox().apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                    clipChildren = false
                    addView(taggedCover(book, w), lp(w + dp(2), w * 3 / 2 + dp(2)))
                    if (book.percentShown) addView(ProgressLine(context, SHELF_BAR_DP).apply { percent = book.progress }, lp(w + dp(2), WRAP).apply { topMargin = dp(COVER_BAR_GAP_DP) })
                    opensBook(book)
                }
            }, lp(MATCH, 0, 1f))
        }
    }

    /**
     * 맨 앞 책 표지 폭: 책 자리 높이에서 표지 위 여백·테두리·색면 아래 여백, 그 아래에 비워 둘 높이([reserved])와
     * 책 자리 맨 아래 여백을 뺀 만큼, [COVER_MIN_DP] ~ [mainMaxW]. 함께 읽는 책 줄이 없을 때(책 한 권·스켈레톤, [soloCoverWidth]).
     */
    private fun coverWidth(reserved: Int): Int {
        val max = mainMaxW()
        return (mainRoom(reserved) * 2 / 3).coerceIn(minOf(dp(COVER_MIN_DP), max), max)
    }

    /**
     * 맨 앞 책 표지 폭 상한(px): 리더 화면 [MAIN_MAX_DP], 바형 [MAIN_MAX_TALL_DP]. 가로면 칸이 좁아 칸 폭의 [WIDE_COVER_RATIO] 를
     * 넘지 않게(옆 제목 칸을 남긴다).
     */
    private fun mainMaxW(): Int =
        if (wide) minOf(dp(MAIN_MAX_DP), ((hero.width - 2 * dp(Ui.MARGIN)) * WIDE_COVER_RATIO).toInt())
        else dp(if (tall) MAIN_MAX_TALL_DP else MAIN_MAX_DP)

    /** 함께 읽는 책 줄이 없을 때(책 한 권·스켈레톤) 맨 앞 책 표지 폭: 자주 쓰는 앱 위를 [NO_ALSO_GAP_DP] 비우고 남는 만큼, 상한까지 */
    private fun soloCoverWidth(): Int = coverWidth(reserved = dp(NO_ALSO_GAP_DP))

    /** 맨 앞 책에 쓸 수 있는 높이(표지 높이로 셈, px): 표지 폭 상한·하한으로 막기 전 */
    private fun mainRoom(reserved: Int = 0, padBottom: Int = HERO_PAD_BOTTOM_DP) =
        heroHeight - dp(heroPad) - dp(2) - dp(fieldBottom) - dp(padBottom) - reserved

    /**
     * 맨 앞 책 표지 위 여백(dp, 컬러면 홈 색면 안에서 표지 위 여백. 아래 여백은 이것 + 그림자 몫 [fieldBottom]). 상단 줄 바로 아래라 좁게 두고,
     * 세로가 남는 바형 화면([tall])은 조금 더 띄운다.
     */
    private val heroPad get() = mainLevel.padDp ?: if (tall) HERO_PAD_TALL_DP else HERO_PAD_TOP_DP

    /**
     * 컬러면 맨 앞 책 자리를 칠하는 색면의 아래 여백(dp): 표지 위 여백 + [MAIN_SHADOW_REACH_DP](표지 그림자를 넣은 뒤 그림자 아래 여백이
     * 줄어 보였다, 2026-11-29 사용자 지적). 흑백이면 0.
     */
    private val fieldBottom get() = if (Palette.current.color) heroPad + MAIN_SHADOW_REACH_DP else 0

    /**
     * 맨 앞 책 아래 구역 제목(함께 읽는 책)의 위 여백(dp): 컬러면 색면이 [fieldBottom] 만큼 내려와 있어 그만큼 줄이되(줄 높이는 같게),
     * 색면 아래에 [FIELD_GAP_DP] 는 남긴다(간격을 줄인 모양·표지 모양에서 제목이 색면에 붙었다).
     */
    private fun belowFieldDp(topDp: Int) = HomeShelf.belowField(topDp, fieldBottom, FIELD_GAP_DP)

    /**
     * 맨 앞 책 자리(표지·제목): 컬러면 테마 색면([Palette.field])을 칠하고 아래로 [fieldBottom] 만큼 넓힌다.
     * 배경 사진이 있으면 색면은 칠하지 않는다(사진을 가리지 않게. 여백은 그대로 두어 배치가 바뀌지 않는다).
     */
    private fun View.heroField() {
        setPadding(dp(Ui.MARGIN), dp(heroPad), dp(Ui.MARGIN), dp(fieldBottom))
        if (wallpaperSpec == null) Palette.current.field?.let { setBackgroundColor(it) }
    }

    /**
     * 책이 없을 때: 표지 자리에 `+` 상자, 제목·저자·앱 자리에 회색 막대, 자동 추가가 켜져 있으면 그 아래 회색 안내
     * `이북 앱에서 책을 펴면 여기에 들어옵니다`. 누르면 책을 넣는 법 안내([showAddGuide]).
     */
    private fun skeleton(coverW: Int): View = hbox().apply {
        gravity = Gravity.TOP
        heroField()
        val coverH = coverW * 3 / 2
        addView(DashedBox(context), lp(coverW + dp(2), coverH + dp(2)))
        val info = vbox()
        // 책이 들어오면 채워질 자리: 제목 · 저자 · (아래) 읽고 있는 앱. 폭은 비율로(그리기 전에 정해지게 weight 로).
        fun bar(widthFrac: Float, heightDp: Int) = hbox().apply {
            addView(View(context).apply { setBackgroundColor(Ui.DIVIDER) }, lp(0, dp(heightDp), widthFrac))
            addView(View(context), lp(0, dp(heightDp), 1f - widthFrac))
        }
        info.addView(bar(0.7f, 26), lp(MATCH, WRAP).apply { topMargin = dp(14) })
        info.addView(bar(0.45f, 14), lp(MATCH, WRAP).apply { topMargin = dp(14) })
        info.addView(bar(0.4f, 18), lp(MATCH, WRAP).apply { topMargin = dp(30) })
        if (ReaderWatchService.isEnabled(context)) {
            info.addView(text(getString(R.string.home_empty_hint), 18f, color = Ui.GRAY, lines = 3), lp(MATCH, WRAP).apply { topMargin = dp(30) })
        }
        addView(info, lp(0, coverH + dp(2), 1f).apply { marginStart = dp(24) })
        setOnClickListener { showAddGuide() }
    }

    /**
     * 책을 넣는 법(빈 홈의 책 자리를 누르면): 책은 이북 앱에서 펴면 자동 추가가 넣는다. 자동 추가가 꺼져 있으면 `자동 추가 켜기 ›`(시스템 접근성 설정,
     * 꺼짐 안내 창의 `접근성 설정 열기` 와 같다)를 먼저, 그 아래 `직접 추가 ›`(지원하지 않는 이북 앱용, 책 추가 ⑨). 읽고 있는 책 목록의 `책 추가 ›` 는 이 안내 없이 바로 ⑨.
     */
    private fun showAddGuide() {
        val on = ReaderWatchService.isEnabled(this)
        val sheet = Sheet(this).header(getString(R.string.add_guide_title), getString(if (on) R.string.add_guide_on else R.string.add_guide_off))
        if (!on) sheet.item(getString(R.string.add_guide_turn_on), bold = true) { ReaderWatchService.openSettings(this) }
        sheet.item(getString(R.string.add_guide_manual)) { addBookSheet() }.show()
    }

    /** 표지 자리: 연한 회색으로 채우고 점선 테두리, 가운데에 + */
    private class DashedBox(context: Context) : View(context) {
        private val fill = Paint().apply { color = Ui.DIVIDER }
        private val plus = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Ui.GRAY
            strokeWidth = context.dpf(3)
            strokeCap = Paint.Cap.ROUND
        }
        private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Ui.LIGHT_GRAY
            strokeWidth = context.dpf(1.5f)
            pathEffect = DashPathEffect(floatArrayOf(context.dpf(6), context.dpf(5)), 0f)
        }
        override fun onDraw(canvas: Canvas) {
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fill)
            val inset = border.strokeWidth / 2
            canvas.drawRect(inset, inset, width - inset, height - inset, border)
            val cx = width / 2f
            val cy = height / 2f
            val arm = width * 0.11f
            canvas.drawLine(cx - arm, cy, cx + arm, cy, plus)
            canvas.drawLine(cx, cy - arm, cx, cy + arm, plus)
        }
    }

    /**
     * 맨 앞 책: 왼쪽 표지, 오른쪽 위 묶음(제목 두 줄까지·저자·읽고 있는 앱 · 반납일)과 아래 묶음(읽은 시간·남은 시간, 진행률 `55% 읽음` 과
     * 그 오른쪽 막대 한 줄. 글자 칸 아래 끝 = 표지 아래 끝). 시간은 꼭 있어야 하는 줄이 다 들고 남는 높이에만 둔다([mainInfo]).
     * 간격은 [mainLevel](지금, 책 자리가 정하면 가장 줄인 간격). 표지가 폭에 막혀(가로 화면의 좁은 칸) 그래도 모자라면
     * 글자 칸만 표지 아래로 늘린다(맨 앞 책에 쓸 수 있는 높이 [roomH] 까지, 필요한 만큼만). 그래도(글자를 키워) 모자라면 아래 줄부터 그리지 않는다
     * (글자 · 간격을 줄이는 것은 사용자가). 다 들도록 책 자리가 함께 읽는 책을 먼저 줄인다([buildHero]).
     */
    private fun mainBook(book: ShelfBook, reading: AppEntry?, coverW: Int, roomH: Int): View = hbox().apply {
        gravity = Gravity.TOP
        heroField()
        val coverH = coverW * 3 / 2
        addView(coverView(book, coverW, main = true), lp(coverW + dp(2), coverH + dp(2)))
        // 칸 높이는 표지 높이. 키운 글자가 다 들지 않으면 아래 줄부터 그리지 않는다.
        val infoW = mainInfoWidth(coverW)
        var infoH = coverH + dp(2)
        // 책 자리가 정한 간격([mainLevel]: 지금 간격 또는 가장 줄인 간격)
        val level = mainLevel
        val main = mainInfo(book, reading, infoW, level)
        val needH = mainInfoHeight(main, infoW, level)
        if (needH > infoH) infoH = minOf(needH, maxOf(infoH, roomH + dp(2)))
        // 위 묶음(제목·저자·앱 줄)과 아래 묶음(읽은·남은 시간·진행률 줄, 표지 아래 끝). 다 들지 않으면(글자를 키워) 위 묶음만 둔다
        val column = if (needH > infoH) main.top.apply {
            addView(main.app, lp(MATCH, WRAP).apply { topMargin = dp(level.lineGapDp) })
        }
        else {
            // 읽은·남은 시간은 꼭 있어야 하는 줄이 다 들고 남는 높이에만(2026-11-29 사용자 결정. 홈 배치 규칙의 예외: 안 보여도 된다)
            val times = main.times?.takeIf {
                it.heightAt(infoW) + dp(if (main.progress != null) MAIN_TIMES_GAP_DP else level.groupGapDp) <= infoH - needH
            }
            main.top.addView(main.app, lp(MATCH, WRAP).apply { topMargin = dp(level.lineGapDp) })
            FrameLayout(context).apply {
                addView(main.top, FrameLayout.LayoutParams(MATCH, WRAP))
                addView(vbox().apply {
                    times?.let { addView(it, lp(MATCH, WRAP)) }
                    main.progress?.let { addView(it, lp(MATCH, WRAP).apply { if (times != null) topMargin = dp(MAIN_TIMES_GAP_DP) }) }
                }, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM))
            }
        }
        addView(column, lp(0, infoH, 1f).apply { marginStart = dp(24) })
        setOnClickListener { openBook(book) }
        setOnLongClickListener { showBookMenu(book); true }
    }

    /** 맨 앞 책 옆 글자 칸 폭: 화면 − 좌우 여백 − 표지 − 사이 */
    private fun mainInfoWidth(coverW: Int) = hero.width - 2 * dp(Ui.MARGIN) - (coverW + dp(2)) - dp(24)

    /**
     * 맨 앞 책 글자 칸: 위 묶음 제목·저자([top]) 아래에 읽고 있는 앱 · 반납일 줄([app]),
     * 아래 묶음(표지 아래 끝)에 읽은 시간·남은 시간([times], 모르거나 자리가 모자라면 빠진다)과 진행률 줄([progress]: `55% 읽음` 막대, 화 이름만 아는
     * 책(만화)은 `112화 읽는 중`, 둘 다 모르면 null). [progress] 는 꼭 있는 줄이라 자리가 모자라도 빠지지 않는다.
     */
    private class MainText(val top: LinearLayout, val app: View, val times: View?, val progress: View?)

    /**
     * 맨 앞 책 글자 칸([MainText], 2026-11-29 사용자와 시안으로 정함 `design-review/home-stats/final3-*.png`). 줄 사이 간격은 [level].
     * 제목은 30sp, 30sp 로 두 줄이 되면 28sp(28sp 에서 한 줄에 들면 한 줄). 두 줄 간격은 글꼴의 글자 높이로([inkLineSpacing]), 첫 줄 기준 글자 위 끝을
     * 표지 위 끝에서 [MainLevel.titleTopDp] 에([inkTopOffset]). 글자를 키웠을 때 긴 제목이 두 줄에서 잘리지 않게 줄인다([fitLines]).
     * 저자·앱 이름·반납일·숫자·진행률은 모두 16sp(작은 이름 `읽은 시간`·`남은 시간` 13sp).
     * 앱 줄은 앱 이름(굵게) 바로 옆에 반납일 글자 `· 반납 9일 남음`(보통 굵기, 상자 없이). 화 이름만 아는 만화의 읽는 화는 진행률 줄 자리에 `112화 읽는 중`(늘 있다). [extras] 가 false 면(높이를 잴 때)
     * 시간은 만들지 않는다.
     */
    private fun mainInfo(book: ShelfBook, reading: AppEntry?, infoW: Int, level: MainLevel, extras: Boolean = true): MainText {
        val top = column()
        val title = text(book.title, MAIN_TITLE_SP, Ui.heavy, Palette.current.title(Palette.Area.HOME), lines = 2).apply {
            fitLines(MAIN_TITLE_SP, infoW)
            if (lineCountAt(infoW) > 1) {
                setSp(MAIN_TITLE_TWO_SP)
                fitLines(MAIN_TITLE_TWO_SP, infoW)
            }
            inkLineSpacing(infoW)
        }
        top.addView(title, lp(MATCH, WRAP).apply { topMargin = dp(level.titleTopDp) - title.inkTopOffset(infoW) })
        if (book.author.isNotBlank()) {
            top.addView(text(book.author, MAIN_TEXT_SP, color = Ui.GRAY), lp(MATCH, WRAP).apply { topMargin = dp(level.authorTopDp) })
        }
        val label = reading?.label ?: getString(R.string.pick_reader_link)
        val line = SpannableStringBuilder(label).apply { setSpan(TypefaceSpan(Ui.bold), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
        val appLabel = text(line, MAIN_TEXT_SP, color = if (reading != null) Ui.BLACK else Ui.LIGHT_GRAY)
        val app = hbox().apply {
            gravity = Gravity.CENTER_VERTICAL
            reading?.takeIf { prefs.showIcons }?.let { addView(picture(AppIcons.icon(context, it, dp(MAIN_APP_ICON_DP))), lp(dp(MAIN_APP_ICON_DP), dp(MAIN_APP_ICON_DP)).apply { marginEnd = dp(8) }) }
            val dueLine = dueText(book)
            if (dueLine == null) addView(appLabel, lp(0, WRAP, 1f))
            else {
                // 반납일은 앱 이름 바로 옆에 글자로(상자 없이. 오른쪽 끝 딱지는 색면 위에서 따로 놀았다, 2026-11-29 사용자 결정). 앱 이름이 길면 앱 이름을 줄이고 반납일은 자르지 않는다
                val due = text(SpannableStringBuilder("·  ").apply {
                    setSpan(ForegroundColorSpan(Ui.LIGHT_GRAY), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    append(dueLine)
                }, MAIN_TEXT_SP)
                val iconW = if (reading != null && prefs.showIcons) dp(MAIN_APP_ICON_DP + 8) else 0
                val gap = dp(MAIN_DUE_GAP_DP)
                appLabel.maxWidth = maxOf(0, infoW - iconW - gap - Math.ceil(due.paint.measureText(due.text, 0, due.text.length).toDouble()).toInt())
                addView(appLabel, lp(WRAP, WRAP))
                addView(due, lp(WRAP, WRAP).apply { marginStart = gap })
            }
        }
        // 읽은 시간·남은 시간(오늘 읽은 시간이 꺼져 있거나 화로 표시하는 책이면 없다, [mainExtras])
        val chapter = book.chapter.ifEmpty { null }
        val read = if (extras) mainExtras.read else null
        val times = if (read == null) null else MainTimesView(this, read, getString(R.string.read_time), mainExtras.left, getString(R.string.time_left))
        val progress = when {
            // 화 이름만 아는 책(만화)은 진행률 줄 자리에 `112화 읽는 중`(굵게 회색, 왼쪽. 2026-11-29 사용자 결정: 오른쪽 아래 큰 `112화` 는 따로 놀았고,
            // 읽는 화는 진행률처럼 아래에 늘 있게. 진행률 줄과 같은 한 줄이라 자리가 모자라도 빠지지 않고 앱 줄로 옮기지도 않는다)
            chapter != null -> text(getString(R.string.chapter_reading, chapterText(chapter)), MAIN_TEXT_SP, Ui.bold, Ui.GRAY).apply { padInkOverflow() }
            !book.percentShown -> null
            // `55% 읽음 ▬▬▬───` 한 줄: 글자 오른쪽에 칸 끝까지 막대(글자 줄 가운데 높이)
            else -> hbox().apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(text(getString(R.string.progress_pct, book.progress), MAIN_TEXT_SP, color = Ui.GRAY).apply { padInkOverflow() })
                addView(ProgressLine(context, PROGRESS_DP).apply { percent = book.progress }, lp(0, WRAP, 1f).apply { marginStart = dp(12) })
            }
        }
        return MainText(top, app, times, progress)
    }

    /**
     * 맨 앞 책의 보일 읽은 시간([read], 오늘 읽은 시간이 꺼져 있거나 화로 표시하는 책이면 null)·남은 시간([left]: `약 3시간 30분`,
     * 아직 셀 만큼 읽지 않았으면 `계산 중`, % 를 모르거나 [read] 가 없으면 null)
     */
    private data class MainExtras(val read: String? = null, val left: String? = null)

    private fun mainExtras(book: ShelfBook): MainExtras {
        // 화로 표시하는 책(만화·웹소설 `112화 읽는 중`)은 시간 칸을 두지 않는다: 읽은 시간은 작품 전체에 쌓인 시간이라 화 옆에 두면 그 화만 읽은 시간처럼 보이고,
        // 남은 시간이 없어 왼쪽 한 칸만 따로 떠 보였다(2026-12-01 사용자 결정. 읽은 시간은 책 상세에 있다)
        if (book.chapter.isNotEmpty()) return MainExtras()
        val read = Pace.readMs(this, book)
        // 남은 시간을 셀 만큼 아직 읽지 않았으면 `계산 중`
        val left = if (read == null || !book.percentShown) null else Pace.estimate(read, book.progress)?.let { leftText(it) } ?: getString(R.string.time_left_pending)
        return MainExtras(read?.let { duration(it) }, left)
    }

    /** 맨 앞 책 글자 칸이 다 들려면 필요한 높이(꼭 있어야 하는 줄만): 제목·저자, 앱 줄(위 간격 [MainLevel.lineGapDp]), 진행률 줄(위 묶음과 [MainLevel.groupGapDp]) */
    private fun mainInfoHeight(main: MainText, infoW: Int, level: MainLevel) =
        main.top.heightAt(infoW) + dp(level.lineGapDp) + main.app.heightAt(infoW) +
            (main.progress?.let { dp(level.groupGapDp) + it.heightAt(infoW) } ?: 0)

    /**
     * 맨 앞 책의 가장 긴 글자(제목 두 줄·저자·읽고 있는 앱·반납일·진행률, 간격 [level])가 다 드는 표지 높이(px).
     * 글자 크기 설정을 그대로 넣어 잰다(글자를 키우면 맨 앞 책이 커지고 함께 읽는 책이 더 줄어 어느 줄도 빠지지 않게).
     * 글자 칸 폭은 표지가 가장 클 때([maxCoverW])로 잰다(가장 좁다).
     */
    private fun mainNeedHeight(reading: AppEntry?, level: MainLevel, maxCoverW: Int): Int = run {
        // 제목은 '딱 두 줄'로 잰다. 두 줄에 들지 않는 긴 글자는 키운 글자를 기준 크기까지 줄여([fitLines]) 실제 두 줄 제목보다 낮게 잰다
        // (글자 150% 에서 진행률이 빠졌다).
        val worst = ShelfBook(
            id = "", title = "가\n가", author = "가", updatedAt = 0, progress = 100, due = LocalDate.now().toEpochDay() + 30, app = null,
        )
        val w = mainInfoWidth(maxCoverW)
        // 글자 칸 높이는 표지 높이 + 2dp(테두리)
        mainInfoHeight(mainInfo(worst, reading, w, level, extras = false), w, level) - dp(2)
    }

    /**
     * 함께 읽는 책 한 칸. 누르면 맨 앞으로 올리고 그 앱을 연다. 모양은 [alsoLevel]:
     * 옆 글자(작은 표지 옆에 제목·앱·진행률, [AlsoLevel.titleOnly] 면 제목만), 아래 글자([bigAlso], 표지·글자 모두 칸 가운데, 올해 읽은 책 격자처럼),
     * 글자만(표지 없이 제목). 반납일은 글자 줄이 아니라 표지 오른쪽 위 딱지([taggedCover], 표지·서재 모양과 같다. 좁은 표지에서는 밖으로 나간다).
     * 표지 폭은 [w](px), [measureOnly] 면 표지 그림 없이 자리만(높이를 잴 때).
     */
    private fun smallBook(book: ShelfBook, w: Int, measureOnly: Boolean = false): View = (if (bigAlso || alsoLevel.textOnly) vbox() else hbox()).apply {
        gravity = if (bigAlso) Gravity.CENTER_HORIZONTAL else Gravity.TOP
        clipChildren = false
        val title = text(book.title, 16f, Ui.bold, lines = alsoLevel.titleLines)
        if (alsoLevel.textOnly) addView(title, lp(MATCH, WRAP))
        else {
            addView(if (measureOnly) View(context) else taggedCover(book, w), lp(w + dp(2), w * 3 / 2 + dp(2)))
            val info = column()
            info.addView(title)
            // 글자 칸은 칸 폭으로(글자 폭에 딱 맞추면 글자 크기가 소수점일 때 마지막 글자 끝이 잘렸다: 90% 에서 `15% read` 의 d)
            if (!alsoLevel.titleOnly) {
                book.app?.let(::findApp)?.let {
                    info.addView(text(it.label, 13f, color = Ui.GRAY), lp(MATCH, WRAP).apply { topMargin = dp(4) })
                }
                bookStatus(book, withDue = false).forEach { info.addView(text(it, 12f, color = Ui.GRAY), lp(MATCH, WRAP).apply { topMargin = dp(2) }) }
            }
            if (bigAlso) addView(info.apply {
                gravity = Gravity.CENTER_HORIZONTAL
                for (i in 0 until childCount) (getChildAt(i) as? TextView)?.gravity = Gravity.CENTER_HORIZONTAL
            }, (if (measureOnly || !fixedFrame) lp(MATCH, WRAP) else lp(MATCH, 0, 1f)).apply { topMargin = dp(alsoLevel.textGapDp) })
            else addView(info, lp(0, if (measureOnly || !fixedFrame) WRAP else MATCH, 1f).apply { marginStart = dp(10) })
        }
        opensBook(book)
    }

    /** 홈 표지와 그 그림자([ShadowFrame]). [main] 이면 맨 앞 책의 넓은 그림자, 아니면 작은 표지(함께 읽는 책·표지·서재 모양)의 그림자 */
    private fun coverView(book: ShelfBook, widthPx: Int, main: Boolean = false): View = ShadowFrame(this, hero, main).apply {
        // 홈 표지 테두리는 검정(그림자와 함께 표지 윤곽을 또렷하게. 그 밖의 화면은 [coverImage] 의 회색 그대로)
        addView(coverImage(BookShelf.cover(context, book, widthPx)).apply { setBackgroundColor(Ui.BLACK) }, FrameLayout.LayoutParams(MATCH, MATCH))
    }

    /**
     * 표지 그림자(2026-11-29 시안 ⑥ `design-review/cover-shadow/border-shadow-6-full.png`, 끝까지 진한 회색 판, 그 바깥만 [SHADOW_BLUR_DP] 흐림): 표지를 오른쪽·아래로 비낀
     * 자리에 뷰 밖으로 그린다(배치는 그대로). 오른쪽과 아래는 같은 폭이다. 밖에 그리려고 [stopAt] 까지 위 묶음의 잘라 그리기를 끈다.
     * 화면에 [SHADOW_GRAY] 로 보이게 크레마 화면 대비만큼 미리 밝힌다([Crema.contrastTone]: 페블은 #dc 를 그려 #aa 로 보인다).
     */
    private class ShadowFrame(context: Context, private val stopAt: View, main: Boolean) : FrameLayout(context) {
        private val off = context.dpf(if (main) SHADOW_DP else SHADOW_SMALL_DP)
        private val tone = Crema.contrastTone(context)
        private val blur = context.dpf(SHADOW_BLUR_DP)
        // 흐림의 표준편차(스키아가 반경을 바꾸는 식)와, 판 끝이 거의 진한 채 남도록 흐린 판을 바깥으로 키우는 폭(2σ), 그림 여백(흐림이 퍼지는 5σ)
        private val sigma = 0.57735f * blur + 0.5f
        private val grow = 2 * sigma
        private val ext = (5 * sigma).toInt() + 1
        private var shadow: Bitmap? = null

        init { setWillNotDraw(false) }

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            var p = parent
            while (p is ViewGroup) {
                p.clipChildren = false
                p.clipToPadding = false
                if (p === stopAt) break
                p = p.parent
            }
        }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            shadow = null
        }

        override fun draw(canvas: Canvas) {
            (shadow ?: makeShadow())?.let { canvas.drawBitmap(it, -ext.toFloat(), -ext.toFloat(), null) }
            super.draw(canvas)
        }

        /**
         * 그림자 판 바깥으로만 [blur] 로 흐린 그림(판은 끝까지 진하게: 꽉 찬 판 위에 [grow] 만큼 키워 흐린 판을 겹친다. 판 자체를 흐리면 안쪽도
         * 깎여 진한 곳이 몇 px 뿐이었다). 흰 바탕에서 화면에 [SHADOW_GRAY] 까지 보이게 화소마다 검정 투명도를 정한다
         * (덮는 정도 c 면 화면 회색 D = 255 − c·(255 − 그림자), 그릴 회색 = 255·(D/255)^tone, 투명도 = 1 − 그릴 회색/255).
         */
        private fun makeShadow(): Bitmap? {
            if (width <= 0 || height <= 0) return null
            // 같은 크기 표지(함께 읽는 책·서재 칸)와 다시 그린 홈은 만들어 둔 그림을 쓴다(표지마다·홈을 그릴 때마다 큰 그림을 새로 만들지 않게)
            val key = "$width:$height:$off:$blur:$tone"
            shadowCache.get(key)?.let { shadow = it; return it }
            val bmp = Bitmap.createBitmap(width + off.toInt() + 2 * ext + 1, height + off.toInt() + 2 * ext + 1, Bitmap.Config.ARGB_8888)
            val l = ext + off
            val t = ext + off
            val r = l + width
            val b = t + height
            val canvas = Canvas(bmp)
            canvas.drawRect(l - grow, t - grow, r + grow, b + grow, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
            })
            canvas.drawRect(l, t, r, b, Paint().apply { color = Color.BLACK })
            val lut = IntArray(256) { c ->
                val shown = 255f - c / 255f * (255 - SHADOW_GRAY)
                val drawn = 255f * (shown / 255f).pow(tone)
                ((1f - drawn / 255f) * 255 + 0.5f).toInt().coerceIn(0, 255)
            }
            val px = IntArray(bmp.width * bmp.height)
            bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
            for (i in px.indices) px[i] = lut[px[i] ushr 24] shl 24
            bmp.setPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
            shadowCache.put(key, bmp)
            shadow = bmp
            return bmp
        }
    }

    /** 책을 길게 누르면 올해 읽은 책과 같은 책 상세([showBookDetail]) */
    private fun showBookMenu(book: ShelfBook) = showBookDetail(BookRecord.of(this, book)) { refresh() }

    companion object {
        /** 홈이 앞에서 입력을 받고 있다(메뉴·창이 떠 있지 않다, [onWindowFocusChanged]) */
        @Volatile var focused = false
            private set

        /** 하단 가운데 글자와 양쪽(모든 앱·설정 아이콘) 사이 최소 간격 */
        private const val FOOTER_GAP_DP = 12
        /** 하단 아이콘: 그림 크기, 그림 칸 폭(여백 쪽), 칸 안쪽에 더 둔 누르는 자리 */
        private const val FOOTER_ICON_DP = 28
        private const val FOOTER_ICON_BOX_DP = 32
        private const val FOOTER_TAP_DP = 24
        /** 자주 쓰는 앱 고정 줄 수 */
        private const val FAV_ROWS = 3
        /** 기억해 두는 함께 읽는 책 쪽 높이 수(넘으면 비운다) */
        private const val ALSO_HEIGHTS_MAX = 200
        /** 켜져 있는데 안 붙은 서비스를 '멈춤'으로 보기까지 기다리는 때(앱이 막 뜨면 붙는 데 1~2초 걸린다) */
        private const val STALLED_WAIT_MS = 5_000L
        /**
         * 맨 앞 책 표지 폭 상한(리더 화면 / 바형). 하한은 가장 긴 글자가 다 드는 높이([mainNeedHeight], 페블 글자 100% 에서 약 151dp)이고,
         * [COVER_MIN_DP] 는 책 한 권일 때 표지가 너무 작아지지 않게 막는 값. (1.7.10 까지 160~230dp, 여러 권이면 136dp 부터)
         */
        private const val MAIN_MAX_DP = 180
        private const val MAIN_MAX_TALL_DP = 230
        /** 바형 화면 맨 앞 책 표지 오른쪽 끝 ~ 화면 가운데(표지 → 옆 글자 사이와 같아 옆 글자가 가운데에서 시작한다) */
        private const val MAIN_CENTER_INSET_DP = 24
        private const val COVER_MIN_DP = 110
        /** 함께 읽는 책 줄이 없을 때(책 한 권) 맨 앞 책과 자주 쓰는 앱 사이 빈칸 */
        private const val NO_ALSO_GAP_DP = 48
        /** 맨 앞 책 진행률 막대 높이 */
        private const val PROGRESS_DP = 6
        /** 맨 앞 책 제목 글자 크기(아주 굵게, 두 줄까지). 1.7.10 까지 34sp: 줄여서 그 높이를 함께 읽는 책에 준다(2026-11-11 34·32·30 비교, `design-review/title-size/`) */
        private const val MAIN_TITLE_SP = 30f
        /** 표지 그림자가 화면에 보이는 회색(#c1 은 옅었다)과 오른쪽·아래로 같게 비끼는 폭(맨 앞 책 / 작은 표지). 흐림 없는 같은 폭 3·2dp·5·3dp 는 페블에서 잘 안 보였고, 바깥 흐림을 더한 5·7dp·3·4dp 는 작은 표지 그림자가 표지 모양 진행 막대에 닿았고 4·6dp·2·3dp 도 컸다. 오른쪽이 아래보다 좁은(3·5dp) 것은 오른쪽이 덜 보여 같게 했다 */
        private const val SHADOW_GRAY = 0xAA
        private const val SHADOW_DP = 4.5f
        private const val SHADOW_SMALL_DP = 2.5f
        /** 그림자 가장자리 흐림 반경(흐림 없는 판은 끝이 딱딱해 보였다. 판 밖 약 6px 에 걸쳐 16단계 회색에서도 띠 없이 옅어진다) */
        private const val SHADOW_BLUR_DP = 1f
        /**
         * 컬러 색면 아래 여백에 표지 그림자 몫으로 더하는 길이([fieldBottom]). 그림자가 흐림까지 뻗는 만큼(8dp) 다 더하면 그림자 아래가 표지 위 여백과
         * 같지만 넓어 보여 2dp(갤럭시 A23 그림자 아래 11 → 15px, 위 26px. 2026-11-29 사용자 결정, 0·2·3·4·6·8dp 비교 `design-review/cover-shadow/galaxy-field-reach*.png`)
         */
        private const val MAIN_SHADOW_REACH_DP = 2
        /** 만들어 둔 흐린 그림자 그림(표지 크기마다. 맨 앞 책·작은 표지·회전·홈 모양이 바뀌어도 몇 가지뿐) */
        private val shadowCache = android.util.LruCache<String, Bitmap>(8)
        /** 맨 앞 책 제목 말고 모든 글자(저자·앱 이름·반납일·진행률·시간 숫자) 크기(2026-11-29 사용자 결정)와 읽고 있는 앱 아이콘 */
        private const val MAIN_TEXT_SP = 16f
        private const val MAIN_APP_ICON_DP = 22
        /** 30sp 로 두 줄이 되는 제목의 크기(2026-11-29 사용자 결정, `design-review/home-stats/title2-zoom.png`) */
        private const val MAIN_TITLE_TWO_SP = 28f
        /** 앱 이름 → 그 옆 반납일 글자 */
        private const val MAIN_DUE_GAP_DP = 10
        /** 읽은·남은 시간 → 진행률 줄 */
        private const val MAIN_TIMES_GAP_DP = 8
        /**
         * 맨 앞 책 글자 칸 간격(dp): 표지 위 끝 → 제목 첫 줄 기준 글자 위 끝, 제목 → 저자, 저자 → 앱 줄(같은 간격),
         * 위 묶음과 아래 묶음 사이(가장 가까울 때. 아래 묶음은 표지 아래 끝에 붙는다), 색면 위아래 여백(null 이면 [HERO_PAD_TOP_DP]·바형 [HERO_PAD_TALL_DP]).
         */
        private class MainLevel(
            val titleTopDp: Int, val authorTopDp: Int, val lineGapDp: Int, val groupGapDp: Int, val padDp: Int?,
        )

        /**
         * 지금 간격 / 가장 줄인 간격(맨 앞 책의 최소, 사용자 결정 2026-11-11 시안 `design-review/home-v2/h720-min2.png` ④).
         * 제목 기준 글자 위 끝은 어느 간격이든 표지 위 끝 + 5dp(2026-11-29 사용자 결정, 그 전에는 글자 칸 위 10dp(가장 줄이면 4dp)로 약 14dp). 앱 줄은 저자 아래에
         * 같은 간격으로(2026-11-29 사용자 결정. 그 전에는 진행률 바로 위, 1.9.2 까지 저자 아래 반납일 줄·26dp 띄운 앱 줄).
         * 제목 → 저자 · 저자 → 앱 줄은 가장 줄여도 3dp(0dp 는 iReader·세로 720dp 처럼 책 자리가 빠듯한 화면에서 페블보다 붙어 보였다, 2026-11-29 사용자 결정).
         */
        private val MAIN_NORMAL = MainLevel(5, 3, 3, 12, null)
        private val MAIN_MIN = MainLevel(5, 3, 3, 6, 4)

        /**
         * 함께 읽는 책 줄의 모양: 아래 글자([big]) / 옆 글자 / 글자만([textOnly]), 구역 제목 위 여백(컬러면 맨 앞 책 색면 아래 여백을 빼되 [FIELD_GAP_DP] 는 남긴다, [belowFieldDp]),
         * 선 아래 → 칸 위 여백, 줄 아래 여백(null 이면 [HERO_PAD_BOTTOM_DP], 낮춤이면 [SHORT_PAD_BOTTOM_DP], 값이 있으면 그것과 둘 중 작은 것),
         * 책 제목 줄 수, 아래 글자 모양의 표지 → 제목 간격, 옆 글자에서 제목만 둘지([titleOnly], 앱·진행률을 빼고 표지를 남긴다).
         */
        private class AlsoLevel(
            val big: Boolean, val textOnly: Boolean, val headerTopDp: Int, val cellTopDp: Int, val padBottomDp: Int?, val titleLines: Int,
            val textGapDp: Int = BIG_TEXT_GAP_DP, val titleOnly: Boolean = false,
        )

        // 함께 읽는 책 줄의 모양: 아래 글자(제목 한 줄, 간격 그대로 → 줄임 → 가장 줄임), 옆 글자(제목 두 줄, 간격 그대로 → 줄임 → 가장 줄임), 글자만
        private val BIG = AlsoLevel(true, false, 28, 14, null, 1)
        private val BIG_TIGHT = AlsoLevel(true, false, 16, 8, 8, 1)
        private val BIG_TIGHTEST = AlsoLevel(true, false, 8, 6, 6, 1, textGapDp = 6)
        private val SIDE = AlsoLevel(false, false, 20, 10, null, 2)
        private val SIDE_TIGHT = AlsoLevel(false, false, 16, 8, 8, 2)
        private val SIDE_TIGHTEST = AlsoLevel(false, false, 8, 6, 6, 2)
        /** 옆 글자에서 앱·진행률을 빼고 표지와 제목(두 줄, 표지 높이 안에 든다)을 남긴다 */
        private val SIDE_TITLE = AlsoLevel(false, false, 8, 6, 6, 2, titleOnly = true)
        private val TEXT2 = AlsoLevel(false, true, 8, 6, 6, 2)
        private val TEXT1 = AlsoLevel(false, true, 8, 6, 6, 1)

        /**
         * 함께 읽는 책 모양과 맨 앞 책 간격을 고르는 순서. 처음 드는 것을 쓴다([buildHero]). 아래 글자(큰 표지)를 먼저 둔다:
         * 맨 앞 책 간격 그대로 → 가장 줄인 간격(맨 앞 책의 최소), 그다음 함께 읽는 책 줄의 간격을 줄여서(16·8 → 8·6),
         * 그래도 맨 앞 책이 최소보다 작아지면 옆 글자(작은 표지, 제목 두 줄) → 작은 표지·제목만(앱·진행률을 뺀다) → 글자만(글자가 크거나 줄 높이가 큰 글꼴을 위해.
         * 글자만으로 바로 떨어지면 표지가 빠지고 남는 높이를 맨 앞 책이 가져가 최대까지 커졌다: 손글씨 글꼴, 2026-11-14 댓글).
         * 아래 글자 모양의 제목은 늘 한 줄(칸이 좁아 두 줄도 대개 잘리고, 그 줄을 비워 두면 함께 읽는 책 아래가 빈다. 사용자 결정 2026-11-13).
         * 진행률은 한 줄, 반납일은 표지 위 딱지([taggedCover]).
         */
        private val ALSO_STEPS: List<Pair<AlsoLevel, MainLevel>> = listOf(
            BIG to MAIN_NORMAL, BIG to MAIN_MIN, BIG_TIGHT to MAIN_MIN, BIG_TIGHTEST to MAIN_MIN,
            SIDE to MAIN_NORMAL, SIDE_TIGHT to MAIN_NORMAL, SIDE_TIGHTEST to MAIN_MIN,
            SIDE_TITLE to MAIN_MIN, TEXT2 to MAIN_MIN, TEXT1 to MAIN_MIN,
        )
        /** 맨 앞 책 표지 위 여백(바형은 [HERO_PAD_TALL_DP]). 컬러면 홈 색면 안에서 표지 아래 여백은 이것 + 그림자 몫([fieldBottom]). */
        private const val HERO_PAD_TOP_DP = 8
        private const val HERO_PAD_TALL_DP = 14
        /** 책 자리 맨 아래(함께 읽는 책 줄 또는 맨 앞 책 아래 → 자주 쓰는 앱 구역) 여백. 1.7.10 까지는 22dp 에 표지 테두리·색면 아래 여백이 묻혀 있었다([coverWidth]). */
        private const val HERO_PAD_BOTTOM_DP = 12
        /** 기기 상단 바를 보일 때(홈 상단을 뺄 때) 상단 바 아래 빈 띠 */
        private const val STATUS_BAR_GAP_DP = 16
        /** 함께 읽는 책 한 쪽의 칸 수(맨 앞 책과 함께 [BookShelf.HOME]). 모양은 이 칸 수로 고른다. */
        private const val ALSO_COLS = BookShelf.HOME - 1
        /**
         * 아래 글자(큰 표지) 모양에서 표지를 줄이지 않고 들면 쓰는 칸 수와 그 칸 폭의 가장 작은 값(16sp 제목이 글자 100% 에서 한국어 6~7자 보이는 폭).
         * 페블 세로 112dp → 4칸(글자 크기와 상관없이), 가로는 큰 표지가 아니라 3칸, 바형은 표지 154dp 가 들지 않아 3칸. 홈이 허전해 보여 남는 폭을 채우려고(이슈 #28).
         */
        private const val ALSO_COLS_BIG = 4
        private const val ALSO_CELL_BIG_MIN_DP = 108
        /** 함께 읽는 책 표지 폭 */
        private const val SMALL_COVER_DP = 50
        /**
         * 아래 글자 모양 함께 읽는 책의 표지 폭 가장 작은 값(1.7.10 까지 80dp). 두 표지를 2 : 1 로 나눌 때 이보다 작아지지 않고,
         * 이만큼을 두면 맨 앞 책이 최소보다 작아지면 다음 모양(간격 줄임 → 옆 글자).
         */
        private const val BIG_ALSO_MIN_DP = 60
        /** 아래 글자 모양 표지 → 글자(제목) 간격 */
        private const val BIG_TEXT_GAP_DP = 10
        /** 자주 쓰는 앱이 낮을 때([HomePrefs.favShort]) 책 자리 맨 아래 여백 */
        private const val SHORT_PAD_BOTTOM_DP = 6

        /** 서재 모양: 세로 열 수(가로는 이 수부터 폭에 드는 만큼), 표지 폭 상한·한 줄 더 둘 때의 하한, 줄 사이 */
        private const val LIB_COLS = 3
        private const val LIB_COVER_MAX_DP = 156
        private const val LIB_COVER_MIN_DP = 80
        private const val LIB_ROW_GAP_DP = 8
        private const val LIB_MAX_ROWS = 5
        /** 책 목록 표지 사이 가장 작은 간격(표지가 칸을 채워도 답답해 보이지 않게, 2026-12-03 사용자 결정: 16 → 20dp), 칸 수 상한 */
        private const val SHELF_COVER_GAP_DP = 20
        private const val SHELF_MAX_COLS = 6
        /** 책 목록 표지가 이보다 작아지면 글자 단계를 내린다(docs/home-widget-plan.md) */
        private const val SHELF_COVER_MIN_DP = 40
        /** 표지 모양: 줄 수 상한, 함께 읽는 책 표지 높이 ÷ 맨 앞 책 표지 높이 */
        private const val COVER_MAX_ROWS = 3
        private const val COVER_RATIO = 1 / 1.4f
        /** 위젯 사이 간격(docs/home-widget-plan.md `GAP`, 2026-12-03 사용자 결정: 16 → 12 → 10dp) */
        private const val WIDGET_GAP_DP = 10
        /** 서재 가로: 표지가 이보다 작아도(아주 낮은 책 자리) 열 수는 이 칸 폭으로 센다 */
        private const val LIB_CELL_MIN_DP = 40
        /**
         * 서재·표지 모양: 서재 구역 제목 위 여백, 선 아래 → 첫 줄 표지, 표지 → 제목(표지 그림자 [SHADOW_SMALL_DP]·흐림이 제목에 붙지 않게.
         * 그림자 전에는 6dp), 제목 → 진행률 줄(막대·읽는 화가 줄 칸 가운데라 줄 칸 위 여백이 있어 1dp. 4dp 에서는 막대가 제목에서 떨어져 보였다), 진행률 막대 높이
         */
        private const val SHELF_TITLE_TOP_DP = 6
        private const val SHELF_CELL_TOP_DP = 12
        private const val SHELF_TITLE_GAP_DP = 10
        private const val SHELF_STATUS_GAP_DP = 1
        private const val SHELF_BAR_DP = 5
        /**
         * 표지 모양: 함께 읽는 책 세로 열 수(가로는 이 수부터 칸 [COVER_WIDE_CELL_DP] 가 드는 만큼), 표지 폭 상한·하한(더 작아지면 그 줄을 두지 않는다),
         * 칸 사이·줄 사이, 표지 아래(막대와 그 위아래) 높이, 표지 → 막대, 구역 제목 위 여백, 세로에서 맨 앞 책 옆 글자 칸에 남기는 폭.
         */
        private const val COVER_COLS = 4
        private const val COVER_WIDE_CELL_DP = 90
        private const val COVER_ALSO_MAX_DP = 116
        private const val COVER_ALSO_MIN_DP = 40
        private const val COVER_COL_GAP_DP = 10
        private const val COVER_ROW_GAP_DP = 10
        private const val COVER_ROW_EXTRA_DP = 16
        private const val COVER_BAR_GAP_DP = 8
        private const val COVER_TITLE_TOP_DP = 14
        /** 컬러 색면 아래 → 구역 제목 가장 작은 여백([belowFieldDp]) */
        private const val FIELD_GAP_DP = 10
        private const val COVER_INFO_MIN_DP = 200

        /** 세로 홈 자주 쓰는 앱 목록 줄 수(낮게면 한 줄 적게) */
        fun favListRows(short: Boolean) = if (short) FAV_ROWS - 1 else FAV_ROWS
        /** 세로 홈 자주 쓰는 앱 격자 줄 수(낮게면 한 줄, 줄 높이는 그대로) */
        fun favGridRows(short: Boolean) = if (short) GRID_ROWS - 1 else GRID_ROWS

        /** 자주 쓰는 앱 격자: 칸 수는 설정([HomePrefs.FAV_COLUMNS]), 가로 홈 오른쪽 칸이 좁으면 3칸. 2줄(목록과 같은 높이 안에), 아이콘 최대 크기 */
        private const val GRID_NARROW_COLUMNS = 3
        /** 함께 읽는 책·격자 칸 사이 간격(두 줄의 칸을 맞춘다) */
        private const val GAP_DP = 12
        private const val GRID_ROWS = 2
        private const val GRID_ICON_MAX_DP = 56
        /** 격자: 바깥(위 선 → 첫 줄 아이콘, 둘째 줄 이름 → 하단 선), 줄 사이(첫 줄 이름 → 둘째 줄 아이콘), 아이콘과 이름 사이 */
        private const val GRID_OUTER_DP = 11
        private const val GRID_INNER_DP = 12
        private const val GRID_LABEL_GAP_DP = 6
        /** 이름이 있는 격자의 아이콘: 칸 폭에 대한 상한(4칸은 높이가, 5·6칸은 폭이 정한다) */
        private const val GRID_ICON_WIDTH_RATIO = 0.6f
        /** 이름 없는 격자의 아이콘: 칸 폭에서 뺄 양옆 여백(이웃 아이콘과 붙지 않게) */
        private const val GRID_ICON_SIDE_DP = 8
        /** 가로 화면: 책 칸 폭(화면 폭에 대한 비율, 세로 화면 폭까지), 두 칸 사이 세로 선의 위아래 여백, 표지 폭 상한(칸 폭에 대한 비율) */
        private const val HERO_PANE_RATIO = 0.6f
        private const val PANE_LINE_INSET_DP = 16
        private const val WIDE_COVER_RATIO = 0.42f
        /** 오른쪽 칸(여백 안)이 이보다 좁으면 자주 쓰는 앱 격자를 3칸으로 */
        private const val GRID_NARROW_DP = 360
        /** 가로 화면 자주 쓰는 앱 제목 위 여백(세로는 18dp) */
        private const val FAV_TITLE_TOP_WIDE_DP = 34
        /** 자주 쓰는 앱 제목 위 여백(세로). 큰 표지 모양에서 맨 앞 책이 최대보다 작으면 [FAV_TITLE_TOP_TRIM_DP] 로 줄이고 함께 읽는 책 줄 아래 여백도 [BIG_COMPACT_PAD_DP] 로 */
        private const val FAV_TITLE_TOP_DP = 18
        private const val FAV_TITLE_TOP_TRIM_DP = 8
        private const val BIG_COMPACT_PAD_DP = 4
        /** 그때 함께 읽는 책 제목 위 여백([BIG] 28dp → 이것, [BIG_TIGHT] 와 같다) */
        private const val ALSO_COMPACT_TOP_DP = 16
        /** 구역 제목 위 가장 작은 여백(키운 글자가 이보다 더 먹으면 함께 읽는 책 제목을 그리지 않는다, [titleTooTall]). 맨 앞 책 표지 그림자(4.5dp)를 넘어 띄운다 */
        private const val SECTION_GAP_MIN_DP = 12

    }
}

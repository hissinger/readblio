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
import android.os.SystemClock
import android.provider.Settings
import android.text.TextUtils
import android.text.style.TypefaceSpan
import android.text.style.ForegroundColorSpan
import android.text.Spanned
import android.text.SpannableStringBuilder
import android.view.Gravity
import android.view.MotionEvent
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.woody.pebbledesk.Pace.leftText
import com.woody.pebbledesk.readers.BookFiles
import com.woody.pebbledesk.readers.ReaderApps
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import kotlin.math.pow

/** ① 홈: 맨 위 두 줄 · 지금 읽는 책과 읽고 있는 앱 · 자주 쓰는 앱 · 하단 줄 */
class HomeActivity : EinkActivity(), WallpaperUnder {
    private lateinit var topBar: TopBarView
    /** 홈 `직접` 의 시계 · 상태와 그것을 나눈 위젯([HomeWidget.isTopBar], 여러 개일 수 있다)의 그림. 시계·상태는 [topBar] 와 같이 고친다 */
    private val topWidgets = HashMap<HomeWidget, TopBarView>()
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
    /** 직접 모양 자주 쓰는 앱 위젯에서 정한 아이콘 크기(dp, 0 이면 저절로) */
    private var favIconDp = 0
    /** 자주 쓰는 앱 정렬(홈 `직접` 의 기본 설정 `정렬`, 그 밖은 왼쪽): 격자는 덜 찬 줄, 목록은 줄마다 아이콘 · 이름([appRow]) */
    private var favAlign = WidgetStyle.ALIGN_LEFT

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
    private var favHeader: LinearLayout? = null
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
    /** 하단 줄의 평소 칸(모든 앱 · 오늘 읽은 시간 · 설정)과 홈 편집 중의 단추 줄 */
    private lateinit var footerMain: FrameLayout
    private lateinit var editBar: LinearLayout

    /** `직접 배치` 홈 모양으로 그리는가(세로·가로 모두, 자리는 방향마다 따로 [savedFrames]) */
    private val custom get() = homeStyle == HomeStyle.CUSTOM

    /** 지금 방향(세로·가로)의 저장된 위젯 자리 */
    private var savedFrames: Map<HomeWidget, WidgetFrame>?
        get() = if (wide) prefs.homeFramesLand else prefs.homeFrames
        set(v) { if (wide) prefs.homeFramesLand = v else prefs.homeFrames = v }

    /** 지금 방향의 저장된 꾸미기(세로·가로 따로) */
    private val savedStyles: Map<String, WidgetStyle> get() = if (wide) prefs.homeStylesLand else prefs.homeStyles

    /**
     * 홈 편집 중의 값(DESIGN.md `직접`): 고치는 위젯 자리(dp, null 이면 처음 자리로 그린 뒤 그것)·꾸미기, 편집을 열 때의 기기 상단 바(취소하면 되돌린다),
     * 고른 위젯([selected])과 그 크기 손잡이([handle], 변 [WidgetEditOverlay.EDGE_RIGHT] 등). 편집 중이 아니면 null.
     */
    private class EditState(
        var port: Map<HomeWidget, WidgetFrame>?, var land: Map<HomeWidget, WidgetFrame>?, private val wide: Boolean,
        var portStyles: Map<String, WidgetStyle>, var landStyles: Map<String, WidgetStyle>, val statusBar: Boolean, val fav: FavLook,
    ) {
        /** 지금 방향(들고 있는 방향)의 자리: 세로면 [port], 가로면 [land] */
        var frames: Map<HomeWidget, WidgetFrame>?
            get() = if (wide) land else port
            set(v) { if (wide) land = v else port = v }
        /** 지금 방향의 꾸미기 */
        var styles: Map<String, WidgetStyle>
            get() = if (wide) landStyles else portStyles
            set(v) { if (wide) landStyles = v else portStyles = v }
        var selected: HomeWidget? = null
        var handle: Int? = null
        /** 고른 위젯에 크기 손잡이를 보이는지(아니면 옮기기 단추) */
        var sizing = false
        /** 미리 보기: 편집 층·단추 줄 없이 저장될 홈을 보인다(아무 데나 누르거나 뒤로 가기면 편집으로) */
        var preview = false
        /** 자리·꾸미기를 바꿨는지(취소할 때 위젯을 다시 만들어야 하는지) */
        var dirty = false
    }
    private var editing: EditState? = null
    /** 직접 배치를 칸에 맞춰 줄인 자리와 그때의 책 자리 높이(px): 그 높이로 그릴 때 저장한다([buildCustom]) */
    private var fittedFrames: Pair<Int, Map<HomeWidget, WidgetFrame>>? = null
    /** 홈이 앞에 있다([onResume] ~ [onPause]). 아니면 [fittedFrames] 를 남기지 않는다 */
    private var resumed = false

    /** 자주 쓰는 앱 보기 설정(설정 › 자주 쓰는 앱과 같은 값): 격자 · 격자 칸 수 · 앱 이름. 홈 편집의 앱 위젯 메뉴가 바꾸고, 취소하면 되돌린다 */
    private data class FavLook(val grid: Boolean, val columns: Int, val names: Boolean)
    private fun favLook() = FavLook(prefs.favGrid, prefs.favColumns, prefs.favNames)
    private fun setFavLook(v: FavLook) {
        if (v == favLook()) return
        prefs.favGrid = v.grid
        prefs.favColumns = v.columns
        prefs.favNames = v.names
        editChanged()
    }

    /** 마지막으로 센 읽은 시간 요약([updateReading])과 그것을 그리는 통계 위젯들 */
    private var summary: ReadingSummary? = null
    private val statViews = mutableListOf<StatWidget>()
    /** 홈의 숫자 통계 위젯과 그 값(위젯이 있을 때만 센다: 올해 완독은 모든 책 기록을 모은다) */
    private val numberViews = mutableListOf<NumberWidget>()
    private var numbers: NumberValues? = null
    /** 홈의 책장 · 책 탑 위젯과 위젯마다 보던 쪽(위젯을 새로 만들어도 잇는다) */
    private val bookcaseViews = mutableMapOf<HomeWidget, BookcaseWidget>()
    private val bookcasePages = HashMap<HomeWidget, Int>()
    /** 손가락을 댄 책장 · 책 탑(밀면 그 위젯의 쪽을 넘긴다) */
    private var touchedCase: BookcaseWidget? = null
    /** 직접 배치에서 맨 앞 책을 그리는 폭(px, 여백 포함 = 홈 폭에 해당). 0 이면 홈 폭. [mainInfoWidth] 가 쓴다. */
    private var customMainW = 0
    /** 직접 배치를 마지막으로 그린 잣대(편집의 크기 바꾸기·위젯 넣기가 쓴다) */
    private var customMetrics: CustomMetrics? = null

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

    // 위젯 내용 색의 배경: 위젯이 덮는 자리의 홈 배경 사진 평균 색(홈 바탕과 같은 그림, 2026-12-18 사용자 결정)
    override fun wallpaperUnder(v: View): Int? {
        val spec = wallpaperSpec ?: return null
        if (!::root.isInitialized || root.width <= 0) return null
        val bmp = wallpaper.get(this, spec, root.width, root.height) ?: return null
        val at = IntArray(2).also(v::getLocationInWindow)
        val origin = IntArray(2).also(root::getLocationInWindow)
        val x = at[0] - origin[0]
        val y = at[1] - origin[1]
        return WidgetInk.average(bmp, android.graphics.Rect(x, y, x + v.width, y + v.height), spec.tone)
    }

    private val statusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            updateStatus()
            // 달력 위젯의 오늘은 읽은 시간이 같아도(사용 기록 권한이 없어 늘 null 이어도) 날에 따라 바뀐다. 자정은 날짜 바뀜,
            // 사용자가 날짜·시간대를 직접 바꾸면 시간 바뀜 · 시간대 바뀜만 온다
            if (intent.action == Intent.ACTION_DATE_CHANGED || intent.action == Intent.ACTION_TIME_CHANGED || intent.action == Intent.ACTION_TIMEZONE_CHANGED)
                statViews.forEach { it.dayChanged() }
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
    /** 상태 줄의 모바일 데이터(유심이 있는 기기만) */
    private val cell by lazy { CellWatch(this) { updateStatus() } }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 사진을 고르는 동안 돌려 홈이 새로 만들어져도 어느 위젯·방향의 사진인지 잃지 않게
        savedInstanceState?.let { b ->
            b.getString(STATE_PICK_PHOTO)?.let(HomeWidget::of)?.let { pickPhotoFor = it }
            pickBgFor = b.getString(STATE_PICK_BG)?.let(HomeWidget::of)
            pickLand = b.getBoolean(STATE_PICK_LAND)
        }
        buildViews()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_PICK_PHOTO, pickPhotoFor.key)
        outState.putString(STATE_PICK_BG, pickBgFor?.key)
        outState.putBoolean(STATE_PICK_LAND, pickLand)
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        if (recreating) return
        // KOReader 처럼 지켜보지 않고 데이터로 아는 앱에서 그사이 열고 닫은 책을 먼저 맞춘다(책 자리·읽은 시간을 그리기 전에)
        if (Storage.isUnlocked(this)) ReaderWatchService.syncFileApps()
        refresh()
        // 읽은 시간은 다른 앱에서 돌아올 때만 바뀐다(레이아웃 때의 refresh 에서는 다시 세지 않는다).
        updateReading()
        // 설정 › 화면 › 홈 모양의 `홈 편집하기 ›` 로 띄웠으면 편집을 연다
        if (intent.getBooleanExtra(EXTRA_EDIT, false)) { intent.removeExtra(EXTRA_EDIT); startEdit() }
        // 편집 초안이 남아 있으면(편집 중에 화면을 돌렸거나 앱이 다시 떴다) 그 편집을 이어 간다. 그사이 홈 모양을 바꿨으면 버린다
        if (editing == null && prefs.homeEditDraft != null) { if (custom) startEdit() else prefs.homeEditDraft = null }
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
        // 기다리는 동안 메뉴를 열었으면 그 위로 앱이나 안내 창이 뜨지 않게
        if (!hasFocus) cancelOffline()
        ReaderWatchService.refreshScreenArt()
    }

    override fun onPause() {
        super.onPause()
        resumed = false
        if (focused) { focused = false; ReaderWatchService.refreshScreenArt() }
        handler.removeCallbacks(stalledLater)
        cancelOffline()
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
        for (bar in listOf(topBar) + topWidgets.values) {
            bar.use24Hour = prefs.clock24h
            bar.dateStyle = prefs.dateStyle
        }
        registerReceiver(statusReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_USER_UNLOCKED)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED)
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
        runCatching { getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(internetCallback, main) }
        cell.start()
        runCatching { getSystemService(AudioManager::class.java).registerAudioDeviceCallback(audioCallback, main) }
        runCatching { getSystemService(InputManager::class.java).registerInputDeviceListener(inputListener, main) }
        Device.lightKeys.forEach { contentResolver.registerContentObserver(Settings.System.getUriFor(it), false, lightObserver) }
        updateStatus()
    }

    override fun onStop() {
        runCatching { unregisterReceiver(statusReceiver) }
        runCatching { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(wifiCallback) }
        lostWifi.clear()
        runCatching { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(internetCallback) }
        online = false
        Spines.stop()
        cell.stop()
        runCatching { getSystemService(AudioManager::class.java).unregisterAudioDeviceCallback(audioCallback) }
        runCatching { getSystemService(InputManager::class.java).unregisterInputDeviceListener(inputListener) }
        contentResolver.unregisterContentObserver(lightObserver)
        super.onStop()
    }

    /** 홈 버튼을 다시 누르면 첫 페이지로(자주 쓰는 앱·함께 읽는 책 모두) */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // 편집하러 왔으면 [onResume] 이 편집을 연다(쪽은 그대로)
        if (intent.getBooleanExtra(EXTRA_EDIT, false)) { setIntent(intent); return }
        if (::favRows.isInitialized) favRows.showPage(0)
        showAlso(0)
        bookcasePages.clear()
        bookcaseViews.values.forEach { it.showPage(0) }
    }

    /** 홈에서 뒤로 가기는 아무것도 하지 않는다. */
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // 편집 중이면 고른 것을 놓고, 고른 것이 없으면 편집을 취소한다
        val e = editing ?: return
        if (e.preview) { setPreview(false); return }
        if (e.selected != null || e.handle != null) { e.selected = null; e.handle = null; editPicked() } else endEdit(save = false)
    }

    /** 함께 읽는 책 줄에서 시작한 밀기는 책을, 책장 · 책 탑 위면 그 위젯을, 그 밖은 자주 쓰는 앱을 넘긴다. 책이 한 쪽뿐이면 자주 쓰는 앱. */
    override fun onSwipe(toLeft: Boolean): Boolean {
        if (editing != null) return false
        touchedCase?.takeIf { it.pageCount > 1 }?.let { if (toLeft) it.next() else it.prev(); return true }
        // 직접 배치에서 자주 쓰는 앱을 뺐으면 홈에 없다
        if (!(touchOnAlso && alsoCount > 1) && !favRows.isAttachedToWindow) return false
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
        editing != null -> false
        prefs.pageKeysAlso -> alsoView?.let(::drawn) == true && alsoPaged.turn(next)
        ::favRows.isInitialized -> favRows.turn(next)
        else -> false
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        // 미리 보기 중에는 위젯·하단 줄이 눌리지 않고, 손을 떼면 편집으로 돌아간다
        if (editing?.preview == true) {
            if (ev.actionMasked == MotionEvent.ACTION_UP) setPreview(false)
            return true
        }
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            touchOnAlso = alsoView?.let { touches(it, ev) } == true
            touchedCase = bookcaseViews.values.firstOrNull { touches(it, ev) }
        }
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
        (topBar.parent as View).setPadding(0, if (show) dp(STATUS_BAR_GAP_DP) else 0, 0, 0)
        applyTopFrame()
        super.applyStatusBar()
    }

    /**
     * 홈 `직접` 에서는 틀의 상단을 빼고 그 자리까지 위젯 칸으로 쓴다(상단은 위젯 [HomeWidget.TOP], 2026-12-17 사용자 결정).
     * 기기 상단 바를 보이면 틀의 상단은 어느 모양이든 빼고 홈 위에 띠를 둔다([applyStatusBar], 상단 바와 위젯이 겹치지 않게).
     */
    private fun applyTopFrame() {
        if (!::topBar.isInitialized) return
        val v = if (custom || prefs.showStatusBar) View.GONE else View.VISIBLE
        if (topBar.visibility != v) topBar.visibility = v
    }

    /** 화면이 꺼져 있을 때는 그리지 않는다(슬립화면 위에 덧그리지 않도록). 켜지면 SCREEN_ON 으로 다시 부른다. */
    private fun updateStatus() {
        if (!::topBar.isInitialized || !getSystemService(PowerManager::class.java).isInteractive) return
        val status = DeviceStatus.read(this, lostWifi, cell)
        topBar.update(status)
        topWidgets.values.forEach { it.update(status) }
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
            paneLine = vline(PANE_LINE_INSET_DP)
            body.addView(paneLine)
        } else root.addView(hero, lp(MATCH, 0, 1f))
        // 높이가 정해지면(보통 처음 한 번) 이번 그리기를 건너뛰고 그 높이에 맞춰 책 자리를 채운 뒤 그린다.
        // (다음 차례로 미루면 빈 자리를 한 번 그린 뒤 다시 그리게 되어 전자잉크가 깜빡인다.)
        hero.viewTreeObserver.addOnPreDrawListener {
            if (hero.height == heroHeight && hero.width == heroWidth) {
                // 다른 화면(사진 고르기 등)이 홈을 덮은 동안은 기기 상단 바가 잠깐 보여 칸이 낮다: 줄인 자리로 그리기만 하고 남기지 않는다
                fittedFrames?.let { (h, f) -> if (h == hero.height && resumed) editing?.let { it.frames = f } ?: run { savedFrames = f } }
                fittedFrames = null
                true
            } else { shownHero = null; refresh(); false }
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
        footerMain = FrameLayout(this)
        footer.addView(footerMain, FrameLayout.LayoutParams(MATCH, MATCH))
        editBar = hbox().apply { visibility = View.GONE; setPadding(dp(Ui.MARGIN) / 2, 0, dp(Ui.MARGIN) / 2, 0) }
        footer.addView(editBar, FrameLayout.LayoutParams(MATCH, MATCH))
        // 왼쪽 모든 앱(사각형 넷)·오른쪽 설정(톱니)은 거울처럼 같은 칸이다
        footerMain.addView(footerIcon(R.drawable.ic_all_apps, R.string.all_apps, Gravity.START) {
            startActivity(AppListActivity.intent(this, AppListActivity.Mode.ALL))
        })
        readingText = text("", 15f, color = Ui.GRAY).apply {
            gravity = Gravity.CENTER
            setPadding(dp(16), 0, dp(16), 0)
            setOnClickListener { startActivity(ReadingActivity.intent(this@HomeActivity)) }
        }
        footerMain.addView(readingText, FrameLayout.LayoutParams(WRAP, MATCH, Gravity.CENTER))
        footerMain.addView(footerIcon(R.drawable.ic_settings, R.string.settings, Gravity.END) {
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
        val favStyle = if (custom) (editing?.styles ?: savedStyles)[HomeWidget.FAV.key] ?: WidgetStyle() else null
        favIconDp = favStyle?.icon ?: 0
        favAlign = favStyle?.alignOf(HomeWidget.FAV) ?: WidgetStyle.ALIGN_LEFT

        // 홈 모양을 바꾸면 틀의 상단을 빼거나 되돌린다(높이가 바뀌면 그리기 전에 다시 부른다)
        applyTopFrame()
        heroHeight = hero.height
        heroWidth = hero.width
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
        val heroState = listOf(books, reading, icons, packs, ownIcons[reading?.key], heroHeight, heroWidth, watching, status, covers, mainExtras, short, homeStyle, prefs.oneBookBig,
            // 배경 사진(바꾸거나 진하기를 바꾸면 위젯 내용 색의 배경도 달라진다)
            wall,
            custom, savedFrames, savedStyles, photoStamps(), Palette.current, grid,
            // 넣은 글꼴(설정에서 뺀 글꼴을 쓰던 시계 · 문구 위젯을 앱 글꼴로 다시 그리게, 새로 넣은 것은 상관없지만 같이 센다)
            if (custom) Fonts.list(this).map { it.id } else null)
        // 아이콘이 바뀌었을 수 있는 앱(그사이 업데이트된 앱)이 보이는 자리만 다시 그린다(다른 앱 업데이트로 홈 전체가 깜빡이지 않게).
        if (adoptHero) { adoptHero = false; shownHero = heroState }
        if (reading?.pkg in changedPkgs || heroState != shownHero) {
            shownHero = heroState
            buildHero(books, reading)
        }
        val favState = listOf(favs, icons, packs, favs.map { ownIcons[it.key] }, grid, short, gridColumns, gridNames, favIconDp, favAlign)
        if (favs.none { it.pkg in changedPkgs } && favState == shownFavs) return
        shownFavs = favState
        shapeFavs(grid)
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
                        gridRow(line, i % per, per)
                    }
                }
            }
            else favs.map { app ->
                {
                    appRow(app, app.label, favIconDp.takeIf { it > 0 } ?: Ui.ROW_ICON_DP, Ui.ROW_SP, showIcon = icons, align = favAlign).apply {
                        setOnClickListener { AppStore.launch(this@HomeActivity, app) }
                        setOnLongClickListener { showAppMenu(app, rename = true) { refresh() }; true }
                    }
                }
            }
        )
    }

    /** 자주 쓰는 앱 줄 모양: 격자 한 줄은 목록 세 줄 높이를 두 줄로 나눈 높이(낮게면 그 한 줄만). 가로는 높이에 들어가는 만큼. */
    private fun shapeFavs(grid: Boolean) = when {
        // 직접 모양은 위젯을 그릴 때 줄 수를 정했다([buildCustom])
        custom -> Unit
        wide -> favRows.setShape(if (grid) PagedRows.GRID_AUTO else 0, 0)
        grid -> favRows.setShape(favGridRows(short), FAV_ROWS, favRows.listHeightPx(FAV_ROWS) / GRID_ROWS)
        else -> favRows.setShape(0, favListRows(short))
    }

    /** 자주 쓰는 앱 위젯 높이(px, 세로): 제목 줄 + 선 + 줄들([shapeFavs] 와 같은 셈) */
    private fun favHeight(grid: Boolean): Int {
        val rows = if (grid) favGridRows(short) * (favRows.listHeightPx(FAV_ROWS) / GRID_ROWS) else favRows.listHeightPx(favListRows(short))
        return (favHeaderH - favTrim) + dp(1) + rows
    }

    /**
     * 격자 한 줄([pos]: 한 쪽 [per] 줄 중 몇째 줄): 아이콘(흑백, 컬러 [Palette] 면 원래 색) 아래 이름 한 줄. 칸 수는 [gridColumns].
     * 줄 높이(목록 높이를 줄 수로 나눈 값)에서 여백([GRID_OUTER_DP] · [GRID_INNER_DP])·이름 한 줄을 뺀 만큼 아이콘을 키운다(최대 [GRID_ICON_MAX_DP]).
     * 칸이 좁으면(5·6칸) 아이콘을 칸 폭의 [GRID_ICON_WIDTH_RATIO] 까지 줄인다(이름 한 줄과 어울리게, 이름은 길면 `…`).
     * 이름을 끄면([gridNames]) 아이콘 크기는 이름이 있을 때의 높이로 정한 그대로 두고(칸 폭에는 들게), 줄 높이도 그대로 둔다(구역 높이가 변하지 않는다).
     * 줄 자리: 이름이 있으면 첫 줄은 제목 선 아래 [SHELF_CELL_TOP_DP], 줄 사이 [GRID_INNER_DP], 남는 높이는 맨 아래로(2026-12-18 사용자 결정: 위젯마다
     * 선 아래 간격을 같게). 이름이 없으면 줄 사이는 첫 줄을 선 아래 12dp 에 두고 줄 사이와 아래 여백을 같게 한 값, 줄 묶음은 위아래 가운데(2026-12-20
     * 사용자 결정). 한 줄뿐인 쪽은 첫 줄 자리.
     * 격자에서는 '앱 아이콘' 설정과 상관없이 아이콘을 그린다.
     */
    private fun gridRow(line: List<AppEntry>, pos: Int, per: Int): View = hbox().apply {
        // 함께 읽는 책 줄과 같은 칸(좌우 여백 + 칸 사이 간격)으로 나누고, 칸마다 아이콘과 이름을 가운데에 맞춘다.
        val first = pos == 0
        val last = pos == per - 1
        // 이름은 한 줄(길면 `…`)이라 글자를 키워도 이름 칸은 한 줄만큼만 커진다. 남는 높이를 아이콘에 준다.
        val labelH = text("가", 13f).run { measure(0, 0); measuredHeight }
        // 한 쪽이 한 줄이면(격자 1줄) 위아래 모두 바깥 여백
        val pads = if (first && last) 2 * GRID_OUTER_DP else GRID_OUTER_DP + GRID_INNER_DP / 2
        // 줄이 여백·이름·가장 작은 아이콘보다 낮으면(직접 모양에서 위젯을 낮춤) 여백을 먼저 줄이고, 그래도 모자라면 아이콘을
        // [GRID_ICON_TINY_DP] 까지 줄인다(자동 크기는 위젯 높이를 따라 작아진다, 2026-12-18 사용자 지적)
        val room = favRows.rowHeightPx - labelH
        val padPx = dp(pads + GRID_LABEL_GAP_DP)
        val shrink = if (gridNames && room - padPx < dp(GRID_ICON_MIN_DP)) ((room - dp(GRID_ICON_MIN_DP)).coerceAtLeast(0).toFloat() / padPx).coerceAtMost(1f) else 1f
        fun shrunk(v: Int) = Math.round(dp(v) * shrink)
        val byHeight = (room - Math.round(padPx * shrink)).coerceIn(dp(if (gridNames) GRID_ICON_TINY_DP else GRID_ICON_MIN_DP), dp(GRID_ICON_MAX_DP))
        // 칸 폭(좌우 여백·칸 사이 간격을 뺀 폭을 칸 수로)
        val rowWidth = favRows.width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
        val cell = (rowWidth - 2 * dp(Ui.MARGIN) - (gridColumns - 1) * dp(GAP_DP)) / gridColumns
        // 직접 모양에서 정한 크기면 그대로(줄에 들지 않으면 잘린다)
        val icon = if (favIconDp > 0) dp(favIconDp)
            else if (gridNames) minOf(byHeight, maxOf(dp(32), (cell * GRID_ICON_WIDTH_RATIO).toInt()))
            // 이름 없는 칸은 위젯이 아주 좁으면(직접 모양 50dp) 0 이하가 된다: 가장 작은 아이콘으로 그리고 칸 밖은 잘린다
            else minOf(byHeight, cell - dp(GRID_ICON_SIDE_DP)).coerceAtLeast(dp(GRID_ICON_MIN_DP))
        // 줄 자리(위 설명): 선 아래 [SHELF_CELL_TOP_DP] 는 함께 읽는 책 표지 · 통계 위젯과 같다.
        // 줄 칸 높이는 고정이라, 칸 안에서 내리는 만큼은 위 여백으로, 올리는 만큼은 줄을 위로 옮겨(translationY) 놓는다.
        // 한 줄만 남은 마지막 쪽은 pos 0 이라 첫 줄 자리
        val top0 = dp(SHELF_CELL_TOP_DP)
        val block = if (gridNames) icon + shrunk(GRID_LABEL_GAP_DP) + labelH else icon
        val between = if (gridNames) shrunk(GRID_INNER_DP) else maxOf(0, (per * favRows.rowHeightPx - top0 - per * icon) / per)
        // 이름이 없으면 줄 사이는 그대로 두고 줄 묶음을 위아래 가운데로(위 · 아래 여백이 같게, 2026-12-20 사용자 결정)
        val firstY = if (gridNames) top0 else (top0 + between) / 2
        val y = firstY + pos * (block + between) - pos * favRows.rowHeightPx
        gravity = Gravity.TOP
        setPadding(dp(Ui.MARGIN), maxOf(0, y), dp(Ui.MARGIN), 0)
        translationY = minOf(0, y).toFloat()
        // 덜 찬 줄도 칸 폭이 같게, 빈 칸 몫은 정렬대로([favAlign])
        alignedCells(line.map { app ->
            vbox().apply {
                gravity = Gravity.CENTER_HORIZONTAL
                addView(picture(AppIcons.icon(context, app, icon)), lp(icon, icon))
                if (gridNames) addView(text(app.label, 13f).apply { gravity = Gravity.CENTER; ellipsize = TextUtils.TruncateAt.END }, lp(MATCH, WRAP).apply { topMargin = shrunk(GRID_LABEL_GAP_DP) })
                else contentDescription = app.label
                setOnClickListener { AppStore.launch(this@HomeActivity, app) }
                setOnLongClickListener { showAppMenu(app, rename = true) { refresh() }; true }
            }
        }, gridColumns, dp(GAP_DP), favAlign, WRAP)
    }

    /**
     * 칸 [cols] 개 폭의 줄에 [cells] 를 같은 폭(칸 사이 [gap], 높이 [cellH])으로 넣고, 덜 차면 빈 칸 몫을 정렬 [align] 대로 앞 · 뒤에 둔다
     * (왼쪽이면 뒤에만: 그 전과 같다). 빈 칸 몫은 칸 폭과 칸 사이를 함께 옮겨 칸 폭이 꽉 찬 줄과 같다. 자주 쓰는 앱 격자 · 함께 읽는 책
     */
    private fun LinearLayout.alignedCells(cells: List<View>, cols: Int, gap: Int, align: Int, cellH: Int) {
        val empty = (cols - cells.size).coerceAtLeast(0)
        val before = when (align) { WidgetStyle.ALIGN_LEFT -> 0f; WidgetStyle.ALIGN_CENTER -> empty / 2f; else -> empty.toFloat() }
        val after = empty - before
        // 빈 칸 몫의 칸 사이: 앞 몫을 반올림하고 뒤 몫은 나머지(합이 칸 사이 빈 칸 수만큼이라 칸 폭이 꽉 찬 줄과 1px 도 다르지 않게)
        val gapBefore = Math.round(gap * before)
        if (before > 0f) addView(View(context), lp(0, 1, before))
        cells.forEachIndexed { i, v ->
            addView(v, lp(0, cellH, 1f).apply { marginStart = if (i > 0) gap else gapBefore })
        }
        if (after > 0f) addView(View(context), lp(0, 1, after).apply { marginStart = gap * empty - gapBefore })
    }

    /**
     * 구역 제목(함께 읽는 책 · 자주 쓰는 앱): 작은 회색 굵은 글자, 아래에 가는 선. 높이는 기준 크기 글자일 때로 고정하고
     * 글자를 아래(선 쪽)에 붙여, 키운 글자는 위 여백([topDp])으로 자란다.
     */
    private fun sectionTitle(title: String, topDp: Int) = text(title, 13f, Ui.bold, Ui.GRAY).apply {
        val baseH = frameText { text(title, 13f, Ui.bold).run { measure(0, 0); measuredHeight } }
        layoutParams = lp(MATCH, dp(topDp) + baseH + dp(8))
        gravity = Gravity.BOTTOM
        setPadding(dp(Ui.MARGIN), 0, dp(Ui.MARGIN), dp(8))
        setTag(R.id.widget_accent, true)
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
            setTag(R.id.widget_accent, true)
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

    /**
     * 구역 제목 줄([pagedHeader]) 아래 선과의 사이: 선이 있으면 [TITLE_LINE_GAP_DP], 선을 끄면(직접 모양의 기본 설정) 0 으로 그만큼 내용이 올라온다.
     * 줄 높이는 부르는 쪽이 같은 만큼 줄인다.
     */
    private fun lineGap(header: ViewGroup, line: Boolean) {
        val pad = if (line) dp(TITLE_LINE_GAP_DP) else 0
        for (i in 0 until header.childCount) header.getChildAt(i).let { it.setPadding(it.paddingLeft, it.paddingTop, it.paddingRight, pad) }
    }

    private fun findApp(key: String): AppEntry? = AppStore.find(this, key, apps)

    /** 숫자 통계 위젯의 값(통계에서 뺀 카테고리의 책은 빼고). 사용 기록 권한이 없으면 null */
    private fun numberValues(): NumberValues? {
        val filter = StatsFilter.of(this)
        val days = ReadingLog.days(this, ReadingLog.readerPackages(this))?.let(filter::days) ?: return null
        return NumberStats.compute(days, NumberStats.finishedYear(this, filter), prefs.readingGoals(), ReadingLog.since(this))
    }

    /** 책장 · 책 탑마다 보일 책을 다시 고른다(같으면 다시 그리지 않는다) */
    private fun fillBookcases() = bookcaseViews.forEach { (w, v) -> fillBookcase(v, styleOf(w)) }

    private fun fillBookcase(v: BookcaseWidget, st: WidgetStyle) {
        v.books = Bookcase.books(this, StatsFilter.of(this, st.caseCats), st.caseYear)
    }

    /** 책장 · 책 탑에 보이는 책의 없는 책등을 뒤에서 받는다(묻지 않고, 인터넷이 될 때, 홈이 보이는 동안만. `책등` 이 `제목` 인 위젯은 받지 않는다). 다 받으면 한 번에 다시 그린다 */
    private fun fetchSpines() {
        if (!online) return
        val cases = bookcaseViews.values.filter { it.usesPhotos }
        // `사진` 을 `제목` 으로 바꿨으면 받던 것도 멈춘다
        if (cases.isEmpty()) { Spines.stop(); return }
        // 앱이 새로 뜨면 인터넷이 된다는 알림이 책장을 그리기보다 먼저 온다: 보이는 책이 정해지면([BookcaseWidget.onLaid]) 다시 불린다
        if (cases.any { !it.laid }) return
        val korean = !HomePrefs.isEnglish(this)
        val parts = cases.map { it.shownFirst() }
        fun pick(books: List<ShelfBook>) = books.distinctBy { it.id }.filter { it.title.isNotBlank() }
        Spines.fetch(this, korean, pick(parts.flatMap { it.first }), pick(parts.flatMap { it.second })) { if (!isDestroyed) fillBookcases() }
    }

    /** 인터넷이 된다(로그인 화면이 뜨는 와이파이는 아직 아니다). 되기 시작하면 책등을 받는다 */
    private var online = false
    private val internetCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            val on = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)
            if (on == online) return
            online = on
            fetchSpines()
        }
        override fun onLost(network: Network) { online = false }
    }

    /** 하단 가운데의 `오늘 42분 · 5일째`(바형 화면은 `오늘` 없이). 사용 기록 액세스가 없으면(= 오늘 읽은 시간 꺼짐) 비운다. */
    private fun updateReading() {
        // 하루 합계(통계에서 뺀 카테고리의 책은 빼고). 권한이 없으면 null.
        val summary = ReadingLog.summary(this, ReadingLog.readerPackages(this))
        this.summary = summary
        statViews.forEach { it.summary = summary }
        numbers = if (numberViews.isEmpty()) null else numberValues()
        numberViews.forEach { it.values = numbers }
        fillBookcases()
        fetchSpines()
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
     * 그 책의 앱을 연다([startBook]). 앱을 아직 안 정했거나 지워졌으면 고르러 간다. 인터넷 없이 열면 어떤 책인지 모르는 앱인데
     * 인터넷이 없으면 먼저 알린다([offlineNotice])
     */
    private fun openBook(book: ShelfBook) {
        val app = book.app?.let(::findApp)
        if (app == null) return startActivity(AppListActivity.intent(this, AppListActivity.Mode.PICK_READER, book.id))
        cancelOffline()
        if (warnsOffline(app)) {
            // 화면을 켠 직후면 와이파이가 다시 붙는 중일 수 있다: 켜져 있으면 조금 기다려 본다
            offlineOpen = Triple(book, app, SystemClock.uptimeMillis() + if (DeviceStatus.wifiOn(this)) OFFLINE_WAIT_MS else 0)
            return offlineLater.run()
        }
        startBook(book, app)
    }

    /** 인터넷이 없어 [offlineLater] 가 기다리는 책·앱과 기다릴 때까지의 때 */
    private var offlineOpen: Triple<ShelfBook, AppEntry, Long>? = null
    private val offlineLater: Runnable = object : Runnable {
        override fun run() {
            val (book, app, until) = offlineOpen ?: return
            if (Update.online(this@HomeActivity)) { offlineOpen = null; startBook(book, app) }
            else if (SystemClock.uptimeMillis() < until) handler.postDelayed(this, OFFLINE_CHECK_MS)
            else { offlineOpen = null; offlineNotice(book, app) }
        }
    }

    private fun cancelOffline() { handler.removeCallbacks(offlineLater); offlineOpen = null }

    /** 인터넷 없이 열면 어떤 책인지 모르는 이북 앱([com.woody.pebbledesk.readers.ReaderApp.needsInternet])인데 인터넷이 없다. 자동 추가가 꺼져 있으면 어차피 모르므로 알리지 않는다 */
    private fun warnsOffline(app: AppEntry): Boolean = ReaderApps.forPackage(this, app.pkg)?.needsInternet == true &&
        app.pkg !in prefs.offlineNoticeSkip && ReaderWatchService.isEnabled(this) && !Update.online(this)

    /** 인터넷 없이 열면 이 책에 기록되지 않는다고 알리고 고르게 한다. `다시 보지 않기` 도 누른 책은 연다 */
    private fun offlineNotice(book: ShelfBook, app: AppEntry) {
        Sheet(this).header(keepWords(getString(R.string.offline_notice_title, app.label)), keepWords(getString(R.string.offline_notice_desc, app.label))).centered()
            .item(getString(R.string.open_wifi_settings), bold = true) {
                runCatching { startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }.onFailure { runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) } }
            }
            .item(getString(R.string.open_anyway)) { startBook(book, app) }
            .item(getString(R.string.dont_show_again)) { prefs.offlineNoticeSkip = prefs.offlineNoticeSkip + app.pkg; startBook(book, app) }
            .show()
    }

    /**
     * [book] 을 [app] 으로 연다(파일로만 여는 이북 앱은 그 책의 파일). 그 파일을 모르거나 없으면 뒤에서 다시 찾아 열고([AppStore.findBookFile]),
     * 그래도 없으면(지워짐·옮겨짐) 그 앱에서 한 번 열어 달라고 알린다
     */
    private fun startBook(book: ShelfBook, app: AppEntry) {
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
     * 읽고 있는 책 자리(DESIGN.md `홈은 위젯 구조`). 없으면 스켈레톤, 한 권이면 맨 앞 책(자주 쓰는 앱 위를 비우고),
     * 여러 권이면 맨 앞 책 + 책 목록 위젯([bookWidgets]). 위젯 높이는 글자 100% 로 잰다. 칸에 다 들지 않는 줄은 그리지 않는다([FitColumn]).
     */
    private fun buildHero(books: List<ShelfBook>, reading: AppEntry?) {
        // 세로면 상단 아래 여백을 줄인다(바로 아래 위젯 안 여백과 겹쳐 비어 보였다. 높이가 바뀌면 책 자리 높이가 바뀌어 다시 그린다, [hero] preDraw)
        topBar.compactBottom = !wide
        if (custom) return buildCustom(books, reading)
        restoreFavs()
        // 모양은 자주 쓰는 앱 제목 위 여백을 줄이기 전 높이로 고른다. 줄일 때만 [buildHeroIn] 이 [heroHeight] 를 늘려 둔다
        if (heroHeight > 0) heroHeight -= favTrim
        trimWanted = 0
        buildHeroIn(books, reading)
        if (trimWanted != favTrim) favHeader?.let { h ->
            favTrim = trimWanted
            h.layoutParams.height = favHeaderH - favTrim
            h.requestLayout()
        }
    }
    private var trimWanted = 0

    /** 자주 쓰는 앱을 평소 자리(책 자리 아래)로. 직접 배치가 위젯 사이로 옮겼거나 뺐으면 되돌린다. */
    private fun restoreFavs() {
        customMainW = 0
        favHeader?.let { lineGap(it, true); it.visibility = View.VISIBLE; it.layoutParams.height = favHeaderH - favTrim }
        favLine.visibility = View.VISIBLE
        favRows.setPadding(favRows.paddingLeft, 0, favRows.paddingRight, favRows.paddingBottom)
        if (wide) {
            // 가로: 책 칸 | 선 | 자주 쓰는 앱(직접 배치가 판을 화면 폭으로 넓혔으면 되돌린다)
            paneWidth(heroPaneWidth())
            if (favRows.parent !== paneLine?.parent) {
                (favRows.parent as? ViewGroup)?.removeView(favRows)
                (paneLine?.parent as? ViewGroup)?.addView(favRows, lp(0, MATCH, 1f))
            }
        } else if (favRows.parent !== root) {
            (favRows.parent as? ViewGroup)?.removeView(favRows)
            root.addView(favRows, root.indexOfChild(hero) + 1, lp(MATCH, WRAP))
        }
        statViews.clear()
        numberViews.clear()
        bookcaseViews.clear()
    }

    /** 가로 홈의 책 칸과 자주 쓰는 앱 사이 선(세로 홈이면 null) */
    private var paneLine: View? = null
    private var heroWidth = 0

    /** 가로 홈의 책 칸 폭을 [w] 로(MATCH 면 화면 폭 전체, 선도 숨긴다). 바꿨으면 true */
    private fun paneWidth(w: Int): Boolean {
        val lp = hero.layoutParams as LinearLayout.LayoutParams
        val full = w == MATCH
        paneLine?.visibility = if (full) View.GONE else View.VISIBLE
        if (full == (lp.weight > 0f) && (full || lp.width == w)) return false
        hero.layoutParams = if (full) lp(0, MATCH, 1f) else lp(w, MATCH)
        return true
    }

    /** 편집 중 위젯 위의 층(편집 중이 아니면 null) */
    private var editOverlay: WidgetEditOverlay? = null
    /** 직접 배치: 지금 그린 위젯 상자와 그때의 맨 앞 책 앱(옮기기만 했으면 다시 만들지 않고 자리만 바꾼다, [moveWidgets]) */
    private val customBoxes = HashMap<HomeWidget, View>()
    private var customReading: AppEntry? = null
    /** 직접 배치: 위젯을 담은 판과 그때의 책(꾸미기·크기를 바꾼 위젯만 다시 만들 때, [rebuildWidgets]) */
    private var customArea: FrameLayout? = null
    private var customBooks: List<ShelfBook> = emptyList()

    /**
     * `직접`(DESIGN.md `직접`): 상단·하단 줄 사이 위젯 칸에 위젯마다 사용자가 정한 자리·크기([WidgetFrames], dp)로 그린다. 빈 곳은 그대로 둔다.
     * 처음(정한 것이 없음)은 [defaultFrames]. 칸이 줄어 밖으로 나간 위젯은 안으로 밀어 넣는다(저장 값은 편집에서 바꿀 때까지 그대로).
     * 위젯 안 내용은 크기에 맞춘다. 맨 앞 책이 없으면 함께 읽는 책이 모든 책(`읽고 있는 책`). 자주 쓰는 앱 목록([favRows])은 그 자리로 옮겨 쓴다.
     * 편집 중이면 위에 [WidgetEditOverlay].
     */
    private fun buildCustom(books: List<ShelfBook>, reading: AppEntry?, only: Set<HomeWidget>? = null) {
        if (only == null) resetCustom()
        // 가로 홈은 판을 화면 폭으로(책 칸 | 자주 쓰는 앱 나누기 없이). 폭이 바뀌면 [hero] preDraw 가 새 폭으로 다시 그린다
        if (wide && paneWidth(MATCH)) return
        // 자주 쓰는 앱 제목 위 여백은 [FAV_TITLE_TOP_TRIM_DP] 만(위젯 사이는 사용자가 띄운다)
        val trim = dp(FAV_TITLE_TOP_DP - FAV_TITLE_TOP_TRIM_DP)
        trimWanted = trim
        if (favTrim != trim) favHeader?.let { h ->
            favTrim = trim
            h.layoutParams.height = favHeaderH - trim
            h.requestLayout()
        }
        val e = editing
        val height = hero.height
        val width = hero.width
        if (height <= 0 || width <= 0) { setPages(emptyList(), 0, alsoPerPage); return }
        val styles = e?.styles ?: savedStyles
        val m = CustomMetrics(width, height, styles)
        // 편집 중에는 편집의 자리만(`기본 배치로 되돌리기` 면 null → 처음 자리). 편집을 열 때 저장된 자리를 넣어 둔다
        val stored = (if (e != null) e.frames else savedFrames) ?: defaultFrames(m, reading)
        // [WidgetFrames.STEP] 보다 작은 위젯은 보이지도 고르지도 못하니 뺀다(1.9.6 이후 시험판의 처음 배치가 남긴 1dp 함께 읽는 책)
        val kept = stored.filterValues { it.w >= WidgetFrames.STEP && it.h >= WidgetFrames.STEP }
        // 칸이 낮아졌으면 겹치지 않게 줄인 자리로 그리고, 그 높이로 실제로 그릴 때 저장한다([fittedFrames]).
        // 바로 넣지 않는 것은 홈 모양을 막 `직접` 으로 바꾼 첫 그리기의 칸이 아직 앞 모양의 책 자리 높이라서다(그 높이로 줄인 자리가 저장됐다)
        val frames = WidgetFrames.fitBoard(kept, m.bw, m.bh) { w -> minHDp(w) }
        e?.frames = kept
        // 이 방향에 없는 위젯을 고른 채면 놓는다(다른 방향에서 고르고 돌렸다)
        if (e != null && e.selected != null && e.selected !in frames) { e.selected = null; e.handle = null; renderEditBar() }
        // 다 줄여도 들지 않아 칸 안으로 밀어 넣은(겹친) 자리는 저장하지 않는다(가려진 위젯이 그대로 남는다)
        fittedFrames = if (frames != kept && !WidgetFrames.overlapping(frames) && (e != null || savedFrames != null)) height to frames else null
        customMetrics = m
        // [only] 만 다시 만든다: 같은 판에 같은 위젯들이 있을 때만(아니면 모두)
        val area = customArea?.takeIf { only != null && it.parent === hero && customBoxes.keys == frames.keys }
        if (only != null && area == null) resetCustom()
        // 다시 만들 위젯: [only] 와 크기가 달라진 위젯
        val redo = if (area == null) emptySet() else only.orEmpty() + frames.filter { (w, f) ->
            val lp = frameLp(f)
            customBoxes.getValue(w).layoutParams.let { it.width != lp.width || it.height != lp.height }
        }.keys
        if (area != null) {
            if (HomeWidget.MAIN in redo) mainLevel = MAIN_NORMAL
            if (HomeWidget.ALSO in redo) { alsoView = null; fillAlso = null }
            topWidgets.keys.removeAll(redo)
            if (HomeWidget.FAV in redo) (favRows.parent as? ViewGroup)?.removeView(favRows)
            statViews.removeAll { it in redo.mapNotNull(customBoxes::get) }
            numberViews.removeAll { it in redo.mapNotNull(customBoxes::get) }
            bookcaseViews.keys.removeAll(redo)
            editOverlay?.let(area::removeView)
            editOverlay = null
        }
        customBooks = books
        val hasMain = HomeWidget.MAIN in frames
        if (HomeWidget.ALSO !in frames) setPages(emptyList(), 0, alsoPerPage)
        val outer = m.outer
        val title = getString(if (hasMain) R.string.also_reading else R.string.now_reading)
        fun mainWidget(boxW: Int, boxH: Int): View {
            customMainW = boxW + 2 * outer
            val capW = m.mainCapW(boxW)
            if (boxH < m.mainFrame() + m.need(reading, MAIN_NORMAL, capW)) mainLevel = MAIN_MIN
            val roomH = maxOf(0, boxH - m.mainFrame())
            val coverW = minOf(capW, roomH * 2 / 3)
            return if (books.isEmpty()) skeleton(coverW)
            else mainBook(books.first(), reading, coverW, roomH).apply { setPadding(paddingLeft, dp(heroPad), paddingRight, m.mainBottom()) }
        }
        fun alsoWidget(boxW: Int, boxH: Int, st: WidgetStyle): View {
            val list = if (hasMain) books.drop(1) else books
            val shelf = m.shelf(boxW, st.shelfText)
            val g = dp(WIDGET_GAP_DP)
            val plan = HomeLayout.split(HomeLayout.Input(boxH + g, g, null, shelf))
            return shelfWidget(list, plan, shelf, title, shelf.texts, shelf.innerW, level = st.shelfText, align = st.alignOf(HomeWidget.ALSO))?.also { v ->
                // 제목 줄 · 구분선 끄기(기본 설정): 첫째가 제목 줄, 둘째가 선([shelfSection])
                (v as? ViewGroup)?.let { sec ->
                    val line = st.showLine(HomeWidget.ALSO)
                    sec.getChildAt(0)?.let { h ->
                        h.visibility = if (st.titleOf(HomeWidget.ALSO)) View.VISIBLE else View.GONE
                        if (!line && h is ViewGroup) { lineGap(h, false); h.layoutParams.height -= dp(TITLE_LINE_GAP_DP) }
                    }
                    sec.getChildAt(1)?.visibility = if (line) View.VISIBLE else View.GONE
                }
            } ?: View(this) // 함께 읽는 책이 없으면 위젯을 비워 둔다(제목·구분선도 그리지 않는다, 2026-12-17 사용자 결정)
        }
        // 줄 수는 위젯 높이에 드는 만큼(앱이 든 줄까지)
        fun favWidget(boxH: Int, st: WidgetStyle): View {
            val line = st.showLine(HomeWidget.FAV)
            favHeader?.let { h ->
                h.visibility = if (st.titleOf(HomeWidget.FAV)) View.VISIBLE else View.GONE
                lineGap(h, line)
                h.layoutParams.height = favHeaderH - favTrim - if (line) 0 else dp(TITLE_LINE_GAP_DP)
            }
            favLine.visibility = if (line) View.VISIBLE else View.GONE
            // 앱이 든 줄보다 많은 줄은 두지 않는다(빈 줄 몫까지 자리를 잡아 아이콘이 아래로 내려가 보였다)
            val favCount = favoriteApps(apps, prefs).size
            val lines = maxOf(1, if (m.grid) (favCount + gridColumns - 1) / gridColumns else favCount)
            val n = minOf(favFit(boxH, m, st), lines)
            // 격자: 줄이 위젯에 다 들면 남는 높이를 줄마다 나눠 아이콘이 위젯 가운데에 오게(남는 높이가 아래에 몰려 아이콘이 내려가 보였다),
            // 들지 않으면 그 줄 높이 그대로 잘린다
            val avail = boxH - m.favHead(st)
            // (이름이 있으면 줄 묶음 모양이라 늘리지 않는다: 늘리면 첫 줄이 아래로 붙어 제목과 사이가 벌어졌다)
            // 이름이 없으면 칸이 줄보다 낮아도 칸 높이를 나눠 아이콘을 줄인다(작은 아이콘까지).
            // 이름이 있어도 위젯이 한 줄보다 낮으면 줄을 위젯 높이로 낮춰 자동 아이콘이 따라 작아지게(잘리지 않게, 2026-12-18 사용자 지적)
            val rowPx = when {
                !gridNames && avail >= n * dp(GRID_ICON_MIN_DP) -> avail / n
                gridNames && avail in 1 until n * m.gridRowPx -> avail / n
                else -> m.gridRowPx
            }
            if (m.grid) favRows.setShape(n, n, rowPx) else favRows.setShape(0, n)
            // 내용은 제목(·구분선) 아래 남은 칸의 가운데에(모든 위젯 공통): 줄 묶음이 칸보다 작으면 위에 남는 높이의 절반
            val used = if (m.grid) n * rowPx else favRows.listHeightPx(n)
            favRows.setPadding(favRows.paddingLeft, maxOf(0, (avail - used) / 2), favRows.paddingRight, favRows.paddingBottom)
            return favRows
        }
        fun statWidget(w: HomeWidget, st: WidgetStyle) = StatWidget(this, w, st, wide, prefs.firstDayOfWeek).apply {
            summary = this@HomeActivity.summary
            statViews += this
            if (w.base == HomeWidget.GRASS || w.base == HomeWidget.STREAK) goals = prefs.readingGoals()
            setOnClickListener { startActivity(ReadingActivity.intent(this@HomeActivity)) }
        }
        fun topWidgetView(w: HomeWidget, st: WidgetStyle) = TopBarView(this).apply {
            val parts = w.topBarParts ?: TopBarView.PARTS_BOTH
            asWidget(st.clockScale, st.alignOf(w), st.statusScale, Fonts.typeface(this@HomeActivity, st.clockFont), parts)
            // 일력의 회색 월: 흑백 테마는 글자를 내용 색 하나로(글자만 그리는 뷰 [R.id.widget_text])
            if (parts == TopBarView.PARTS_DAY) setTag(R.id.widget_text, true)
            use24Hour = prefs.clock24h
            dateStyle = prefs.dateStyle
            update(DeviceStatus.read(this@HomeActivity, lostWifi, cell))
            // 상태 줄이 든 위젯만 빠른 설정을 연다(시간 · 날짜 · 일력은 눌러도 아무 일도 없다, 2026-12-20 사용자 지적)
            if (parts == TopBarView.PARTS_BOTH || parts == TopBarView.PARTS_STATUS) setOnClickListener { Device.openQuickSettings(this@HomeActivity) }
            topWidgets[w] = this
        }
        val board = area ?: FrameLayout(this)
        // 맨 앞 책부터 그린다(맨 앞 책 폭 [customMainW] 를 먼저 정하게)
        for ((w, f) in frames.entries.sortedBy { it.key.ordinal }) {
            val lp = frameLp(f)
            val old = if (area != null) customBoxes[w] else null
            if (old != null && w !in redo) {
                // 다시 만들지 않는 위젯은 자리만 맞춘다
                place(old, lp)
                continue
            }
            val st = styles[w.key] ?: WidgetStyle()
            // 내용 칸: 꾸미기의 내부 여백 안쪽
            val cw = lp.width - dp(st.padLeft + st.padRight)
            val chh = lp.height - dp(st.padTop + st.padBottom) - WidgetBox.headHeight(this, w, st)
            val box: WidgetBox = when (w.base) {
                HomeWidget.MAIN -> ContentWidget(this, w, st, wide, mainWidget(cw, chh).widget(), cw, outer)
                HomeWidget.ALSO -> ContentWidget(this, w, st, wide, alsoWidget(cw, chh, st).widget(), cw, outer)
                HomeWidget.FAV -> ContentWidget(this, w, st, wide, favWidget(chh, st).widget(), cw, outer)
                HomeWidget.PHOTO -> PhotoWidget(this, w, st, wide)
                HomeWidget.QUOTE -> QuoteWidget(this, w, st, wide)
                HomeWidget.NUM -> NumberWidget(this, w, st, wide).apply {
                    numberViews += this
                    values = numbers ?: numberValues().also { numbers = it }
                    setOnClickListener { startActivity(ReadingActivity.intent(this@HomeActivity)) }
                }
                HomeWidget.BOOKCASE, HomeWidget.STACK -> BookcaseWidget(this, w, st, wide).apply {
                    bookcaseViews[w] = this
                    fillBookcase(this, st)
                    showPage(bookcasePages[w] ?: 0)
                    onPage = { bookcasePages[w] = it }
                    onOpen = { startActivity(YearBooksActivity.intent(this@HomeActivity)) }
                    onLaid = { fetchSpines() }
                }
                // 시계 · 상태와 그것을 나눈 위젯: 모두 누르면 빠른 설정([topWidgetView])
                HomeWidget.TOP, HomeWidget.CLOCK, HomeWidget.DATE, HomeWidget.DAY, HomeWidget.STATUS ->
                    ContentWidget(this, w, st, wide, topWidgetView(w, st).widget(), cw, outer)
                else -> statWidget(w, st)
            }
            customBoxes[w] = box
            if (old != null) {
                val at = board.indexOfChild(old)
                board.removeView(old)
                board.addView(box, at, lp)
            } else board.addView(box, lp)
        }
        customReading = reading
        if (e != null && !e.preview) {
            val overlay = WidgetEditOverlay(this)
            overlay.boxes = frames.map { (w, f) -> editBox(w, f, frames, m) }
            overlay.selected = e.selected?.ordinal
            overlay.picked = e.handle
            overlay.sizing = e.sizing
            overlay.onTapBox = { i -> val w = HomeWidget.entries[i]; e.handle = null; e.selected = if (e.selected == w) null else w; editPicked() }
            overlay.onTapHandle = { k -> e.handle = if (e.handle == k) null else k; editPicked() }
            overlay.onTapEmpty = { x, y ->
                // 고른 위젯이 있으면 놓기만. 없으면 누른 빈 곳에 넣을 위젯을 고르게(그 빈 곳을 채워 넣는다, 2026-12-17 사용자 결정)
                if (e.selected != null || e.handle != null) { e.selected = null; e.handle = null; editPicked() }
                // 지금 자리로(옮기기만 하면 이 판을 다시 만들지 않아 [frames] 는 옛 자리다)
                else WidgetFrames.emptyAt(e.frames ?: frames, Math.round(x / dpf(1)), Math.round(y / dpf(1)), Math.round(m.outer / dpf(1)), m.bw, m.bh)?.let { addWidgetSheet(it) }
            }
            overlay.onArrow = { i, dir ->
                val s = WidgetEditOverlay.STEP_DP
                val (dx, dy) = when (dir) { WidgetEditOverlay.UP -> 0 to -s; WidgetEditOverlay.DOWN -> 0 to s; WidgetEditOverlay.LEFT -> -s to 0; else -> s to 0 }
                val w = HomeWidget.entries[i]
                e.selected = w
                val now = e.frames ?: frames
                editFrames(WidgetFrames.step(now, w, dx, dy, m.bw, m.bh) { o -> minWDp(o) to minHDp(o) })
            }
            overlay.onMove = { i, dx, dy ->
                val w = HomeWidget.entries[i]
                e.selected = w
                e.handle = null
                editFrames(WidgetFrames.moveTo(e.frames ?: frames, w, dx, dy, m.bw, m.bh))
            }
            overlay.onSwap = { a, b ->
                e.selected = HomeWidget.entries[a]
                e.handle = null
                val now = e.frames ?: frames
                editFrames(WidgetFrames.swap(now, HomeWidget.entries[a], HomeWidget.entries[b], m.bw, m.bh) { w ->
                    val f = now.getValue(w)
                    minWDp(w) to minHDp(w)
                })
            }
            overlay.onResize = { k, by -> resizeSelected(k, by) }
            board.addView(overlay, FrameLayout.LayoutParams(MATCH, MATCH))
            editOverlay = overlay
        }
        if (area == null) {
            hero.addView(board, FrameLayout.LayoutParams(MATCH, MATCH))
            customArea = board
        }
        // 책장을 모두 뺐으면 받던 것을 멈춘다(남은 책장이 있으면 다시 만들며 그 책만 받는다)
        if (bookcaseViews.isEmpty()) Spines.stop()
    }

    /** 직접 배치를 처음부터: 홈 자리를 비우고 위젯마다 남긴 것을 지운다 */
    private fun resetCustom() {
        hero.removeAllViews()
        (favRows.parent as? ViewGroup)?.removeView(favRows)
        mainLevel = MAIN_NORMAL
        alsoView = null
        fillAlso = null
        statViews.clear()
        numberViews.clear()
        bookcaseViews.clear()
        topWidgets.clear()
        editOverlay = null
        customBoxes.clear()
        customArea = null
    }

    /** 위젯 [w] 의 꾸미기 내부 여백(dp, 편집 중이면 편집의 것) */
    private fun styleOf(w: HomeWidget) = (editing?.styles ?: savedStyles)[w.key] ?: WidgetStyle()

    /**
     * 편집에서 줄일 수 있는 가장 좁은 너비·가장 낮은 높이(dp): 모든 위젯 [WidgetFrames.MIN_DP](내용이 들지 않으면 그 위젯이 그리지 않거나 잘린다,
     * 2026-12-17 사용자 결정). 내부 여백이 크면 여백 둘레 + [WidgetFrames.STEP]
     */
    private fun minWDp(w: HomeWidget) = maxOf(WidgetFrames.MIN_DP, styleOf(w).let { it.padLeft + it.padRight } + WidgetFrames.STEP)
    private fun minHDp(w: HomeWidget) = maxOf(WidgetFrames.MIN_DP, styleOf(w).let { it.padTop + it.padBottom + headDp(w, it) } + WidgetFrames.STEP)

    /** 상자가 그리는 제목 줄의 높이(dp, 올림, [WidgetBox.headHeight]) */
    private fun headDp(w: HomeWidget, st: WidgetStyle) = Math.ceil(WidgetBox.headHeight(this, w, st) / dpf(1).toDouble()).toInt()

    /** 편집 층의 위젯 하나: 자리(px), 갈 수 있는 화살표, 크기 손잡이 범위 */
    private fun editBox(w: HomeWidget, f: WidgetFrame, frames: Map<HomeWidget, WidgetFrame>, m: CustomMetrics): WidgetEditOverlay.Box {
        val s = WidgetEditOverlay.STEP_DP
        val arrows = listOf(
            WidgetEditOverlay.LEFT to (-s to 0), WidgetEditOverlay.UP to (0 to -s),
            WidgetEditOverlay.DOWN to (0 to s), WidgetEditOverlay.RIGHT to (s to 0),
        ).filter { (_, d) ->
            WidgetFrames.step(frames, w, d.first, d.second, m.bw, m.bh) { o -> minWDp(o) to minHDp(o) } != frames
        }.map { it.first }
        val minW = minOf(f.w, minWDp(w))
        val minH = minOf(f.h, minHDp(w))
        val edges = listOf(WidgetFrames.RIGHT, WidgetFrames.BOTTOM, WidgetFrames.LEFT, WidgetFrames.TOP).map { k ->
            WidgetFrames.edgeRange(frames, w, k, minW, minH, m.bw, m.bh).let { r -> dp(r.first)..dp(r.last) }
        }
        return WidgetEditOverlay.Box(w.ordinal, Rect(dp(f.x), dp(f.y), dp(f.right), dp(f.bottom)), arrows, edges)
    }

    /**
     * 직접 배치의 잣대: 위젯 칸 크기(px·dp [bw]·[bh]), 위젯마다 최소 크기와 크기에 따라 달라지는 것(맨 앞 책 표지 상한·책 목록 칸 수).
     * 상자는 화면 여백 안쪽 [BOX_PAD_DP] 바깥까지(처음 자리), 내용은 상자 안 [BOX_PAD_DP].
     */
    private inner class CustomMetrics(val width: Int, val height: Int, val styles: Map<String, WidgetStyle>) {
        val bw = (width / dpf(1)).toInt()
        val bh = (height / dpf(1)).toInt()
        val outer = dp(Ui.MARGIN - BOX_PAD_DP)
        val grid = prefs.favGrid
        private val alsoTitleH = pagedHeader(getString(R.string.also_reading), FAV_TITLE_TOP_TRIM_DP) { alsoPaged }.first.layoutParams.height
        private fun styleOf(w: HomeWidget) = styles[w.key] ?: WidgetStyle()
        /** 책 목록: 제목 줄 + 선(기본 설정에서 끄면 뺀다) + 표지 위 여백 */
        val headerH: Int get() = styleOf(HomeWidget.ALSO).let { st ->
            (if (st.titleOf(HomeWidget.ALSO)) alsoTitleH - (if (st.showLine(HomeWidget.ALSO)) 0 else dp(TITLE_LINE_GAP_DP)) else 0) + (if (st.showLine(HomeWidget.ALSO)) dp(1) else 0) + dp(SHELF_CELL_TOP_DP)
        }
        /** 자주 쓰는 앱: 제목 줄 + 선(기본 설정에서 끄면 뺀다), 격자 한 줄은 기본 홈과 같은 높이 */
        fun favHead(st: WidgetStyle = styleOf(HomeWidget.FAV)) =
            (if (st.titleOf(HomeWidget.FAV)) favHeaderH - favTrim - (if (st.showLine(HomeWidget.FAV)) 0 else dp(TITLE_LINE_GAP_DP)) else 0) + (if (st.showLine(HomeWidget.FAV)) dp(1) else 0)
        val gridRowPx = favRows.listHeightPx(FAV_ROWS) / GRID_ROWS

        fun mainBottom() = maxOf(dp(fieldBottom), dpf(SHADOW_DP + SHADOW_BLUR_DP).toInt() + 1)
        /** 맨 앞 책 위젯에서 표지 높이 말고 드는 것: 위 여백 · 테두리 · 아래 여백(그림자·색면) */
        fun mainFrame() = dp(heroPad) + dp(2) + mainBottom()
        fun mainCapW(boxW: Int): Int = minOf(
            if (tall) width / 2 - dp(Ui.MARGIN) - dp(MAIN_CENTER_INSET_DP) - dp(2) else Int.MAX_VALUE, mainMaxW(),
            ((boxW - 2 * dp(BOX_PAD_DP)) * MAIN_COVER_RATIO).toInt(),
        )
        fun need(reading: AppEntry?, level: MainLevel, capW: Int) = frameText { mainNeedHeight(reading, level, capW) }

        /** 함께 읽는 책 위젯: 상자 폭 [boxW] 에 드는 칸 수, 2줄까지, 글자는 위젯에서 고른 단계 [level]([WidgetStyle.shelfText]) 하나 */
        fun shelf(boxW: Int, level: Int): HomeLayout.Shelf {
            val inner = boxW - 2 * dp(BOX_PAD_DP)
            val gap = dp(SHELF_COVER_GAP_DP)
            val cols = (SHELF_MAX_COLS downTo 1).firstOrNull { n -> (inner - (n - 1) * gap) / n - dp(2) >= dp(ALSO_CELL_BIG_MIN_DP) } ?: 1
            return HomeLayout.Shelf(
                headerH = headerH, innerW = inner, colGap = gap, texts = listOf(shelfTexts(inner)[level]), startText = 0, cols = cols,
                capW = Int.MAX_VALUE, minW = dp(SHELF_COVER_MIN_DP), rowGap = dp(LIB_ROW_GAP_DP), maxRows = 2,
            )
        }

        /** 내용이 드는 가장 낮은 높이(px): 맨 앞 책은 가장 줄인 글자가 드는 높이, 책 목록은 가장 작은 표지 한 줄 */
        fun minH(w: HomeWidget, boxW: Int, reading: AppEntry?): Int = when (w.base) {
            HomeWidget.MAIN -> mainFrame() + need(reading, MAIN_MIN, mainCapW(boxW))
            HomeWidget.ALSO -> headerH + dp(SHELF_COVER_MIN_DP) * 3 / 2 + dp(2) + shelf(boxW, styleOf(HomeWidget.ALSO).shelfText).texts.single()
            // 처음 배치에서만 쓴다(맨 앞 책·책 목록). 편집에서 줄일 수 있는 크기는 모든 위젯 [WidgetFrames.MIN_DP]
            else -> 0
        }

        /** [minH] 를 [WidgetFrames.STEP] 단위 dp 로 올림 */
        fun minHDp(w: HomeWidget, boxWDp: Int, reading: AppEntry?): Int {
            val d = Math.ceil(minH(w, dp(boxWDp), reading) / dpf(1).toDouble()).toInt()
            return (d + WidgetFrames.STEP - 1) / WidgetFrames.STEP * WidgetFrames.STEP
        }
    }

    /**
     * 처음 자리(정한 것이 없을 때, `기본 배치로 되돌리기`): 홈 모양 `기본` 과 같게(2026-12-17 사용자 결정) 시계 · 상태 / 맨 앞 책 / 함께 읽는 책 / 자주 쓰는 앱을
     * 위에서부터(시계 · 상태와 맨 앞 책은 붙여) 사이 10dp 로. 자주 쓰는 앱은 지금 줄 수 높이, 맨 앞 책과 함께 읽는 책은 남는 높이를 기본 모양처럼 나눈다([HomeLayout]).
     */
    private fun defaultFrames(m: CustomMetrics, reading: AppEntry?): Map<HomeWidget, WidgetFrame> {
        val gapDp = WIDGET_GAP_DP
        val gap = dp(gapDp)
        // 가로 홈은 기본 모양의 가로처럼 왼쪽 책 칸(맨 앞 책 · 함께 읽는 책) | 오른쪽 자주 쓰는 앱(상단 아래 칸 높이 전체)
        val boxW = (if (wide) heroPaneWidth() else m.width) - 2 * m.outer
        val favH = if (wide) 0 else favHeight(m.grid)
        // 상단 위젯은 기본 모양의 상단 높이(맨 앞 책과 붙인다)
        val topH = topBarDp
        val flex = m.height - dp(topH) - favH - (if (wide) 1 else 2) * gap
        val capW = m.mainCapW(boxW)
        val shelf = m.shelf(boxW, styleOf(HomeWidget.ALSO).shelfText)
        fun plan(level: MainLevel) = HomeLayout.split(HomeLayout.Input(flex - dp(heroPad) - m.mainBottom() + 2 * gap, gap,
            HomeLayout.Main(m.need(reading, level, capW), capW, minOf(capW, mainMaxW()) * 3 / 2), shelf))
        var p = plan(MAIN_NORMAL)
        if (p.rows == 0 || p.text > shelf.startText) plan(MAIN_MIN).let { t -> if (t.rows > 0 && (p.rows == 0 || t.text < p.text)) p = t }
        val mainH = maxOf(m.minH(HomeWidget.MAIN, boxW, reading), m.mainFrame() + p.mainBoxH)
        fun d(px: Int) = Math.round(px / dpf(1))
        val x = d(m.outer)
        val w = if (wide) d(boxW) else m.bw - 2 * x
        val y2 = topH + d(mainH) + gapDp
        // 함께 읽는 책 아래 끝: 세로는 자주 쓰는 앱 위, 가로는 칸 맨 아래
        val y3 = if (wide) m.bh + gapDp else m.bh - d(favH)
        val alsoH = y3 - gapDp - y2
        val favX = x + w + gapDp
        return linkedMapOf(
            HomeWidget.TOP to WidgetFrame(x, 0, m.bw - 2 * x, topH),
            HomeWidget.MAIN to WidgetFrame(x, topH, w, d(mainH)),
            HomeWidget.FAV to if (wide) WidgetFrame(favX, topH, m.bw - x - favX, m.bh - topH) else WidgetFrame(x, y3, w, d(favH)),
        ).apply {
            // 함께 읽는 책은 남는 높이가 그 최소만큼 될 때만(책이 한 권이면 맨 앞 책이 다 차지해 1dp 짜리 보이지 않는 위젯이 생겨 다른 위젯을 막았다, 2026-12-17)
            if (alsoH >= m.minHDp(HomeWidget.ALSO, w, reading)) put(HomeWidget.ALSO, WidgetFrame(x, y2, w, alsoH))
        }
    }

    /**
     * 기본 모양의 상단 높이(dp, [WidgetFrames.STEP] 으로 올림): 상단 위젯의 처음·최소 높이. 편집 층이 물을 때마다 뷰를 만들어 재지 않게
     * 한 번만(높이는 글자 100% 로 고정이라 바뀌지 않는다)
     */
    private val topBarDp: Int by lazy {
        val bar = TopBarView(this).apply { compactBottom = true }
        bar.measure(View.MeasureSpec.makeMeasureSpec(resources.displayMetrics.widthPixels, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED)
        val d = Math.ceil(bar.measuredHeight / dpf(1).toDouble()).toInt()
        (d + WidgetFrames.STEP - 1) / WidgetFrames.STEP * WidgetFrames.STEP
    }

    /** 편집 중 자리가 바뀌었다(같으면 아무것도 안 함) */
    private fun editFrames(f: Map<HomeWidget, WidgetFrame>) {
        val e = editing ?: return
        if (f == e.frames) return
        e.frames = f
        e.dirty = true
        if (moveWidgets(f)) return renderEditBar()
        // 크기가 바뀐 위젯만 다시 만든다(위젯이 늘거나 줄었으면 모두)
        val resized = f.filter { (w, fr) -> customBoxes[w]?.layoutParams?.let { it.width to it.height } != frameLp(fr).let { it.width to it.height } }.keys
        editChanged(resized.takeIf { customBoxes.keys == f.keys })
    }

    /** 위젯 자리(dp) → 판 안의 자리(px) */
    private fun frameLp(f: WidgetFrame) = FrameLayout.LayoutParams(dp(f.right) - dp(f.x), dp(f.bottom) - dp(f.y)).apply { leftMargin = dp(f.x); topMargin = dp(f.y) }

    /** [view] 를 [lp] 자리로(같으면 그대로 두어 다시 배치하지 않는다) */
    private fun place(view: View, lp: FrameLayout.LayoutParams) {
        val o = view.layoutParams as FrameLayout.LayoutParams
        if (o.leftMargin != lp.leftMargin || o.topMargin != lp.topMargin || o.width != lp.width || o.height != lp.height) view.layoutParams = lp
    }

    /**
     * 위젯 크기는 그대로 자리만 바뀌었으면(화살표·끌기·크기가 같은 자리 바꾸기) 위젯을 다시 만들지 않고 자리만 옮긴다.
     * 다시 만들면 한 번에 40ms 남짓 더 들고 홈 전체가 다시 그려졌다(전자잉크는 바뀐 자리만 다시 그리는 게 낫다). 못 하면 false.
     */
    private fun moveWidgets(f: Map<HomeWidget, WidgetFrame>): Boolean {
        val e = editing ?: return false
        val m = customMetrics ?: return false
        val overlay = editOverlay ?: return false
        if (customBoxes.keys != f.keys || f.values.any { it.x < 0 || it.y < 0 || it.right > m.bw || it.bottom > m.bh }) return false
        // 자리를 px 로 바꿀 때 반올림 때문에 1px 달라지는 것은 크기가 같은 것으로 본다
        val lps = f.mapValues { (_, fr) -> frameLp(fr) }
        if (lps.any { (w, lp) -> val old = customBoxes.getValue(w).layoutParams; Math.abs(old.width - lp.width) > 1 || Math.abs(old.height - lp.height) > 1 }) return false
        for ((w, lp) in lps) place(customBoxes.getValue(w), lp)
        overlay.boxes = f.map { (w, fr) -> editBox(w, fr, f, m) }
        overlay.selected = e.selected?.ordinal
        overlay.picked = e.handle
        overlay.sizing = e.sizing
        overlay.invalidate()
        return true
    }

    /** 고른 위젯의 변 [edge] 를 [byDp] 만큼(오른쪽·아래로 +): 최소 밑으로, 다른 위젯·칸 밖으로는 가지 않는다(끝은 딱 붙는다) */
    private fun resizeSelected(edge: Int, byDp: Int) {
        val e = editing ?: return
        val w = e.selected ?: return
        val m = customMetrics ?: return
        val frames = e.frames ?: return
        val f = frames[w] ?: return
        editFrames(WidgetFrames.resizeEdge(frames, w, edge, byDp, minWDp(w), minHDp(w), m.bw, m.bh))
    }

    /**
     * 홈 편집을 연다(직접 배치, 들고 있는 방향의 자리를 고친다): 하단 줄을 편집 단추로 바꾸고 위젯 위에 편집 층을 덮는다.
     * 초안([HomePrefs.homeEditDraft])이 있으면 그것으로 이어 간다(화면을 돌려 홈이 새로 만들어졌다)
     */
    private fun startEdit() {
        if (!custom || editing != null) return
        val d = prefs.homeEditDraft
        editing = if (d == null) EditState(prefs.homeFrames, prefs.homeFramesLand, wide, prefs.homeStyles, prefs.homeStylesLand, prefs.showStatusBar, favLook())
        else EditState(d.port, d.land, wide, d.portStyles, d.landStyles, d.statusBar, FavLook(d.favGrid, d.favColumns, d.favNames)).apply {
            // 다른 방향에서 고른 위젯은 이 방향에 없을 수 있다(그러면 [buildCustom] 이 놓는다)
            selected = d.selected
            sizing = d.sizing
            dirty = true
        }
        // 초안이 없을 때만 지금 사진을 적어 둔다(이어 가면 편집을 열 때의 사진을 모른다: 취소하면 홈을 다시 만든다)
        editPhotos = if (d == null) photoStamps() else null
        footerMain.visibility = View.INVISIBLE
        editBar.visibility = View.VISIBLE
        renderEditBar()
        keepWidgets()
    }

    /** 편집을 열 때의 사진 위젯·위젯 배경 사진(취소할 때 그사이 고른 사진이 있으면 다시 그린다) */
    private var editPhotos: Any? = null
    /** 지금 방향의 사진 위젯 사진·위젯 배경 사진(바뀌면 홈을 다시 그린다) */
    private fun photoStamps() = WidgetPhoto.photoStamps(this, wide) to WidgetPhoto.backgroundStamps(this, wide)

    /**
     * 위젯은 그대로 두고 편집 층만 넣거나 거둔다(편집 열기·닫기·미리 보기: 위젯 내용은 편집과 상관없다).
     * 모두 다시 만들면 한 번에 140~170ms 들었다. 못 하면 홈 전체를 다시 만든다.
     */
    private fun keepWidgets() {
        if (rebuildWidgets(emptySet())) adoptHero = true else shownHero = null
        refresh()
    }

    /** [refresh] 가 지금 그린 홈을 그대로 받아들인다(다시 만들지 않는다, [keepWidgets]) */
    private var adoptHero = false

    /** 저장된 자리에 있는 위젯(null 이면 처음 자리: 시계 · 상태 · 맨 앞 책 · 함께 읽는 책 · 자주 쓰는 앱) */
    private fun usedWidgets(saved: Map<HomeWidget, WidgetFrame>?): Set<HomeWidget> =
        saved?.keys ?: setOf(HomeWidget.TOP, HomeWidget.MAIN, HomeWidget.ALSO, HomeWidget.FAV)

    /** 편집 중인 것을 초안으로 남긴다(화면을 돌려 홈이 새로 만들어지거나 다른 앱으로 갔다 와도 이어 가게) */
    private fun saveDraft() {
        val e = editing ?: return
        prefs.homeEditDraft = HomePrefs.EditDraft(e.port, e.land, e.portStyles, e.landStyles, e.statusBar, e.fav.grid, e.fav.columns, e.fav.names, e.selected, e.sizing)
    }

    /** 편집을 닫는다. [save] 면 세로·가로 자리와 꾸미기를 저장하고, 아니면 편집 중 바꾼 기기 상단 바·앱 보기를 되돌린다. 어느 쪽이든 초안은 지운다. */
    private fun endEdit(save: Boolean) {
        val e = editing ?: return
        editing = null
        prefs.homeEditDraft = null
        if (save) {
            e.port?.let { prefs.homeFrames = it }
            e.land?.let { prefs.homeFramesLand = it }
            prefs.homeStyles = e.portStyles
            prefs.homeStylesLand = e.landStyles
        } else {
            if (prefs.showStatusBar != e.statusBar) { prefs.showStatusBar = e.statusBar; applyStatusBar() }
            setFavLook(e.fav)
        }
        // 저장된 홈에서 쓰지 않는 사진을 지운다(뺀 사진 위젯·배경 사진을 끈 위젯. 같은 자리에 새로 넣으면 빈 사진부터)
        for (land in listOf(false, true)) {
            val used = usedWidgets(if (land) prefs.homeFramesLand else prefs.homeFrames)
            val styles = if (land) prefs.homeStylesLand else prefs.homeStyles
            WidgetPhoto.dropBackgrounds(this, styles.filter { (k, st) -> st.image && HomeWidget.of(k) in used }.keys, land)
            WidgetPhoto.dropPhotos(this, used, land)
        }
        editBar.visibility = View.GONE
        footerMain.visibility = View.VISIBLE
        // 저장했거나 바꾼 것이 없으면 보이는 위젯이 그대로 맞다
        if (save || (!e.dirty && photoStamps() == editPhotos)) keepWidgets() else { shownHero = null; refresh() }
    }

    /** 미리 보기를 켜고 끈다: 켜면 편집 층·단추 줄을 거두고 원래 하단 줄을 보인다 */
    private fun setPreview(on: Boolean) {
        val e = editing ?: return
        if (e.preview == on) return
        e.preview = on
        e.selected = null
        e.handle = null
        editBar.visibility = if (on) View.GONE else View.VISIBLE
        footerMain.visibility = if (on) View.VISIBLE else View.INVISIBLE
        renderEditBar()
        keepWidgets()
    }

    /** 자리·꾸미기가 바뀌었다: 위젯을 다시 그리고 단추 줄을 맞춘다 */
    private fun editChanged(only: Set<HomeWidget>? = null) {
        editing?.dirty = true
        renderEditBar()
        if (only != null && rebuildWidgets(only)) return
        shownHero = null
        refresh()
    }

    /**
     * 꾸미기·크기를 바꾼 위젯 [only] 만 다시 만든다(다른 위젯은 그대로 두어 만들기·그리기가 줄고 전자잉크는 그 자리만 바뀐다).
     * 자주 쓰는 앱은 앱 줄까지 다시 채워야 해서([refresh]) 빼고, 못 하면 false(홈 전체를 다시 만든다).
     */
    private fun rebuildWidgets(only: Set<HomeWidget>): Boolean {
        if (!custom || HomeWidget.FAV in only || customArea?.parent !== hero) return false
        buildCustom(customBooks, customReading, only)
        return true
    }

    /** 고른 것만 바뀌었다: 편집 층과 단추 줄만 다시 그린다 */
    private fun editPicked() {
        val e = editing ?: return
        editOverlay?.apply {
            selected = e.selected?.ordinal
            picked = e.handle
            sizing = e.sizing
            invalidate()
        }
        renderEditBar()
    }

    /**
     * 편집 중 하단 줄: 아무것도 고르지 않았으면 `+ 위젯 · 상단 · 미리 보기 · 취소 · 완료`, 위젯을 골랐으면 `빼기 · 확인`(옮기기는 화살표·끌기),
     * 크기 손잡이를 골랐으면 `◀ · ▶`(높이는 `▲ · ▼`, 누를 때마다 10dp. 크기 글자는 보이지 않는다) `· 확인`.
     */
    private fun renderEditBar() {
        val e = editing ?: return
        // 단추 줄은 편집이 바뀔 때마다 다시 그리므로 여기서 초안을 남긴다
        saveDraft()
        editBar.removeAllViews()
        fun button(label: String, bold: Boolean = false, action: () -> Unit) {
            editBar.addView(text(label, 16f, if (bold) Ui.bold else Ui.regular, Ui.BLACK).apply {
                gravity = Gravity.CENTER
                setOnClickListener { action() }
            }, lp(0, MATCH, 1f))
        }
        val sel = e.selected
        val k = e.handle
        val step = WidgetEditOverlay.STEP_DP
        when {
            sel != null && k != null -> {
                val wide = k == WidgetEditOverlay.EDGE_RIGHT || k == WidgetEditOverlay.EDGE_LEFT
                button(if (wide) "◀" else "▲") { resizeSelected(k, -step) }
                button(if (wide) "▶" else "▼") { resizeSelected(k, step) }
                button(getString(R.string.widget_ok), bold = true) { e.handle = null; editPicked() }
            }
            // 옮기기 · 크기 중 하나만 위젯에 보인다(지금 것은 굵게), 편집(꾸미기) · 삭제
            sel != null -> {
                button(getString(R.string.widget_mode_move), bold = !e.sizing) { if (e.sizing) { e.sizing = false; editPicked() } }
                button(getString(R.string.widget_mode_size), bold = e.sizing) { if (!e.sizing) { e.sizing = true; editPicked() } }
                button(getString(R.string.widget_edit)) { styleSheet(sel) }
                button(getString(R.string.widget_delete)) { confirmRemove(sel) }
                button(getString(R.string.widget_ok), bold = true) { e.selected = null; editPicked() }
            }
            else -> {
                button(getString(R.string.widget_add)) { addWidgetSheet() }
                button(getString(R.string.widget_top)) { topSheet() }
                button(getString(R.string.widget_preview)) { setPreview(true) }
                button(getString(R.string.cancel)) { endEdit(save = false) }
                button(getString(R.string.widget_done), bold = true) { endEdit(save = true) }
            }
        }
    }

    /** 위젯 지우기 아이콘: 묻고 나서 뺀다 */
    private fun confirmRemove(w: HomeWidget) {
        Sheet(this).header(getString(R.string.widget_remove_title, getString(w.label)))
            .footer(getString(R.string.cancel)) {}
            .done(getString(R.string.widget_delete)) { removeWidget(w) }
            .show()
    }

    /** 위젯을 홈에서 뺀다(다른 위젯은 그대로). 꾸미기도 지운다: 남기면 같은 위젯을 다시 넣을 때 옛 배경·모서리가 살아났다(2026-12-18 사용자 지적) */
    private fun removeWidget(w: HomeWidget) {
        val e = editing ?: return
        e.frames = e.frames?.minus(w)
        e.styles = e.styles - w.key
        if (e.selected == w) { e.selected = null; e.handle = null }
        editChanged()
    }

    /**
     * `+ 위젯`: 홈에 없는 위젯(누르면 가장 넓은 빈 곳을 채워 넣고 고른다)과 맨 아래 `기본 배치로 되돌리기`.
     * 빈 곳을 눌러 열면([at]) 그 빈 곳을 채운다
     */
    private fun addWidgetSheet(at: WidgetFrame? = null) {
        val e = editing ?: return
        val m = customMetrics ?: return
        val frames = e.frames ?: return
        // 위젯 종류마다 한 칸(여러 개 넣는 위젯은 여섯 자리를 한 칸으로, 비어 있는 첫 자리에 넣는다). 넣을 수 없는(홈에 있는·여섯 개) 칸은 흐리게 뒤로(2026-12-17 사용자 결정)
        val kinds = HomeWidget.entries.filter { it.base == it }.map { k ->
            k to (HomeWidget.COPIES[k] ?: listOf(k)).firstOrNull { it !in frames }
        }.sortedBy { it.second == null }
        // 아래 줄 오른쪽은 `닫기` 대신 `취소`(아무것도 넣지 않고 닫는다, 2026-12-17 사용자 결정)
        val sheet = Sheet(this).header(getString(R.string.widget_add_title)).done(getString(R.string.cancel)) {}
        var dialog: android.app.Dialog? = null
        fun add(w: HomeWidget) {
            // 빈 곳을 눌렀으면 그 빈 곳, `+ 위젯` 이면 가장 넓은 빈 곳을 채운다(크기는 사용자가 고친다, 2026-12-17 사용자 결정)
            val f = at ?: WidgetFrames.largestEmpty(frames, Math.round(m.outer / dpf(1)), m.bw, m.bh)
            if (f == null) {
                android.widget.Toast.makeText(this, R.string.widget_no_room, android.widget.Toast.LENGTH_LONG).show()
                return
            }
            e.frames = frames + (w to f)
            // 새로 넣은 위젯은 처음 꾸미기로(전에 뺀 위젯의 꾸미기가 남아 있을 수 있다)
            e.styles = e.styles - w.key
            // 전에 뺀 책장 · 책 탑이 보던 쪽도 잊는다(첫 쪽부터)
            bookcasePages.remove(w)
            e.selected = w
            e.handle = null
            editChanged()
            // 사진이 아직 없으면 바로 고르게
            if (w.isPhoto && !WidgetPhoto.exists(this, WidgetPhoto.fileOf(w, wide))) pickPhoto(w)
        }
        // 그림 칸으로 한 줄에 넷(설명 글 없이 단순한 그림과 이름, 2026-12-17 사용자 결정). 누르면 닫고 넣는다
        sheet.note(vbox().apply {
            setPadding(0, dp(4), 0, 0)
            val lines = kinds.chunked(ADD_COLUMNS)
            lines.forEachIndexed { li, line ->
                addView(hbox().apply {
                    for (i in 0 until ADD_COLUMNS) {
                        val cell = line.getOrNull(i)
                        // 빈 칸은 Space(높이 0): 빈 View 는 높이를 모를 때 화면 높이를 다 차지해 아래 `취소` 가 밀려 안 보였다
                        addView(if (cell == null) android.widget.Space(context) else vbox().apply {
                            val (kind, target) = cell
                            addView(WidgetThumb(context, kind, target != null), lp(MATCH, WRAP))
                            addView(text(getString(kind.label), 16f, color = if (target != null) Ui.BLACK else Ui.LIGHT_GRAY).apply {
                                gravity = Gravity.CENTER; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                            }, lp(MATCH, WRAP).apply { topMargin = dp(6) })
                            contentDescription = getString(kind.label)
                            isEnabled = target != null
                            if (target != null) setOnClickListener { dialog?.dismiss(); add(target) }
                        }, lp(0, WRAP, 1f).apply { if (i > 0) marginStart = dp(ADD_GAP_DP) })
                    }
                }, lp(MATCH, WRAP).apply { if (li < lines.lastIndex) bottomMargin = dp(14) })
            }
        })
        sheet.item(getString(R.string.widget_default)) {
            e.frames = null
            e.styles = emptyMap()
            e.selected = null
            e.handle = null
            editChanged()
        }
        dialog = sheet.show()
    }

    /** 보일 자리 글자: 가운데 그대로면 `가운데`, 아니면 `직접`(확대했으면 `직접 · 150%`) */
    private fun focusName(f: PhotoFocus): String = when {
        f == PhotoFocus() -> getString(R.string.photo_frame_centered)
        f.zoom == 100 -> getString(R.string.photo_frame_custom)
        else -> getString(R.string.photo_frame_custom) + " · " + f.zoom + "%"
    }

    /**
     * 위젯 [w] 사진의 틀 옮기기 화면([PhotoFrame]): 사진 위젯은 그 사진(내용 칸 비율), 다른 위젯은 배경 사진(위젯 상자 비율).
     * 확인하면 그 위젯 꾸미기의 보일 자리([WidgetStyle.focus])를 바꾼다.
     */
    private fun openFrame(w: HomeWidget) {
        val e = editing ?: return
        val f = e.frames?.get(w) ?: return
        val st = e.styles[w.key] ?: WidgetStyle()
        val photo = w.isPhoto
        val bw = if (photo) f.w - st.padLeft - st.padRight else f.w
        val bh = if (photo) f.h - st.padTop - st.padBottom - WidgetBox.headHeight(this, w, st) / dpf(1) else f.h.toFloat()
        if (bw <= 0 || bh <= 0) return
        val file = java.io.File(Storage.of(this).filesDir, if (photo) WidgetPhoto.fileOf(w, wide) else WidgetPhoto.background(w.key, wide))
        if (!file.isFile) return
        PhotoFrame.show(this, getString(w.label) + " · " + getString(R.string.photo_frame_title), file, bw / bh, st.focus, Palette.current.color) { focus ->
            val now = e.styles[w.key] ?: WidgetStyle()
            e.styles = e.styles + (w.key to now.copy(focus = focus))
            editChanged(setOf(w))
        }
    }

    /** 시계 · 문구 위젯의 글꼴 목록 메뉴([FontMenu], 글꼴 넣기 결과는 [onActivityResult]) */
    private val fontMenu = FontMenu(this, PICK_FONT_FILES, PICK_FONT_FOLDER)

    /** 사진을 고르는 사진 위젯([pickPhoto] → [onActivityResult]) */
    private var pickPhotoFor: HomeWidget = HomeWidget.PHOTO
    /** 사진을 고르기 시작한 방향(고르는 동안 기기를 돌려도 그 방향의 위젯에 넣는다. 셋 다 [onSaveInstanceState] 에 남긴다) */
    private var pickLand = false

    /** 사진 위젯 [w] 의 사진을 고른다([PhotoPickActivity]). 결과는 [onActivityResult]. */
    private fun pickPhoto(w: HomeWidget) {
        pickPhotoFor = w
        pickLand = wide
        startActivityForResult(PhotoPickActivity.intent(this, getString(R.string.widget_photo_pick)), PICK_PHOTO)
    }

    /** 배경 사진을 고르는 위젯([pickBackground] → [onActivityResult]) */
    private var pickBgFor: HomeWidget? = null

    /** 위젯 [w] 의 배경 사진을 고른다. 고르면 그 위젯 꾸미기의 배경 사진을 켠다. */
    private fun pickBackground(w: HomeWidget) {
        pickBgFor = w
        pickLand = wide
        startActivityForResult(PhotoPickActivity.intent(this, getString(R.string.widget_photo_pick)), PICK_BG)
    }

    @Deprecated("사진 고르기 결과")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (fontMenu.onResult(requestCode, resultCode, data)) return
        if (requestCode != PICK_PHOTO && requestCode != PICK_BG) return
        val uri = data?.data ?: return
        val bgFor = pickBgFor.takeIf { requestCode == PICK_BG }
        val land = pickLand
        val name = bgFor?.let { WidgetPhoto.background(it.key, land) } ?: WidgetPhoto.fileOf(pickPhotoFor, land)
        Bg.run({ WidgetPhoto.save(this, uri, name) }) { result ->
            if (result.isFailure) android.widget.Toast.makeText(this, R.string.widget_photo_failed, android.widget.Toast.LENGTH_LONG).show()
            // 고르는 동안 돌려 홈이 새로 만들어졌으면 편집은 아직 초안에만 있을 수 있다([onResume] 보다 먼저 올 때): 이어 연 뒤 넣는다
            if (editing == null && custom && prefs.homeEditDraft != null) startEdit()
            val e = editing
            // 새 사진은 가운데부터, 고른 뒤 바로 틀 옮기기 화면. 사진이 없던 위젯은 진하기 100% 부터(앞 시험판은 사진 없이도 연하게를 남겼다)
            val w = bgFor ?: pickPhotoFor
            if (result.isSuccess && e != null) {
                fun set(styles: Map<String, WidgetStyle>) =
                    styles + (w.key to (styles[w.key] ?: WidgetStyle()).let { if (bgFor != null && !it.image) it.copy(image = true, fade = 0) else it }.copy(focus = PhotoFocus()))
                if (land) e.landStyles = set(e.landStyles) else e.portStyles = set(e.portStyles)
                saveDraft()
            }
            shownHero = null
            refresh()
            if (result.isSuccess && e != null && land == wide) openFrame(w)
        }
    }

    /**
     * 자주 쓰는 앱 위젯 메뉴의 `앱` 묶음: 아이콘 크기 · 칸(격자 한 줄 앱 수, − · +) / 앱 이름(켜짐 · 꺼짐, 격자만) · 보기(목록 · 아이콘). 보기를 바꾸면 항목이 달라져 [reopen] 으로 메뉴를 다시 연다.
     */
    private fun favItems(sheet: Sheet, w: HomeWidget, reopen: () -> Unit) {
        val e = editing ?: return
        fun st() = e.styles[w.key] ?: WidgetStyle()
        // 줄 수는 위젯 높이에 드는 만큼(따로 정하지 않는다, 2026-12-17 사용자 결정)
        val sizes = WidgetStyle.ICON_SIZES
        sheet.stepper(getString(R.string.widget_fav_icon), Sheet.Steps(
            now = { st().icon.let { if (it == 0) getString(R.string.widget_auto) else "${it}dp" } },
            can = { d -> sizes.indexOf(st().icon).coerceAtLeast(0) + d in sizes.indices },
            by = { d -> e.styles = e.styles + (w.key to st().copy(icon = sizes[sizes.indexOf(st().icon).coerceAtLeast(0) + d])); editChanged() },
        ), heading = getString(R.string.widget_fav_heading))
        if (prefs.favGrid) {
            val cols = HomePrefs.FAV_COLUMNS
            sheet.stepper(getString(R.string.fav_columns), Sheet.Steps(
                now = { "${prefs.favColumns}" },
                can = { d -> cols.indexOf(prefs.favColumns) + d in cols.indices },
                by = { d -> setFavLook(favLook().copy(columns = cols[cols.indexOf(prefs.favColumns) + d])) },
            ))
            fun names() = getString(if (prefs.favNames) R.string.on else R.string.off)
            sheet.item(getString(R.string.fav_names), right = names(), stay = ::names) { setFavLook(favLook().copy(names = !prefs.favNames)) }
        }
        sheet.item(getString(R.string.fav_view), right = getString(if (prefs.favGrid) R.string.widget_fav_icons else R.string.fav_view_list)) {
            setFavLook(favLook().copy(grid = !prefs.favGrid))
            reopen()
        }
    }

    private fun favFit(boxH: Int, m: CustomMetrics, st: WidgetStyle): Int =
        if (m.grid) maxOf(1, (boxH - m.favHead(st)) / m.gridRowPx)
        else maxOf(1, (1..FAV_MAX_ROWS).lastOrNull { favRows.listHeightPx(it) <= boxH - m.favHead(st) } ?: 1)

    /**
     * 책장 · 책 탑에 보일 카테고리 고르기: 보기 메뉴([showStatsFilter])와 같은 줄과 규칙, 오른쪽은 고른 기간의 권수.
     * `확인` 이면 [put], 그리고 `취소`·뒤로 가기도 위젯 메뉴로([back])
     */
    private fun bookcaseCategories(w: HomeWidget, st: WidgetStyle, back: () -> Unit, put: (Set<Long>) -> Unit) {
        val f = StatsFilter.of(this, st.caseCats)
        val sheet = Sheet(this).header(getString(R.string.category), getString(w.label))
        if (f.categories.isEmpty()) {
            sheet.info(getString(R.string.filter_no_category), getString(R.string.filter_no_category_sub)).done(getString(R.string.cancel), back).onBack(back).show()
            return
        }
        val books = Bookcase.records(this, st.caseYear)
        val picked = f.picked.toMutableSet()
        categoryRows(sheet, f, picked) { g -> getString(R.string.year_books_count, books.count { g.keepsBook(it.book.id) }).let { v -> { v } } }
        sheet.footer(getString(R.string.cancel), back).done(getString(R.string.filter_done)) { put(f.with(picked).picked); back() }.onBack(back).show()
    }

    /**
     * 위젯의 연필(꾸미기, 모든 위젯이 같은 메뉴 [WidgetBox]): 한 쪽에 `테두리` 체크와 항목마다 지금 값(누르면 고르는 메뉴, 고르면 이 메뉴로 돌아온다).
     * 고르면 바로 홈에 맞춘다. `취소` 는 이 메뉴를 처음 열 때([before])로 되돌린다(고른 사진 파일은 그대로).
     */
    private fun styleSheet(
        w: HomeWidget, before: WidgetStyle? = editing?.styles?.get(w.key), beforeFrame: WidgetFrame? = editing?.frames?.get(w),
        beforeFav: FavLook = favLook(), common: Boolean = false,
    ) {
        val e = editing ?: return
        val st = e.styles[w.key] ?: WidgetStyle()
        /** 지금 꾸미기(메뉴 안에서 체크를 바꿨을 수 있다) */
        fun now() = e.styles[w.key] ?: WidgetStyle()
        fun set(v: WidgetStyle) {
            e.styles = e.styles + (w.key to v)
            // 여백을 늘려 내용이 최소보다 작아지면 위젯을 그만큼 키운다(오른쪽·아래로, 이웃 위젯·칸 끝까지)
            val m = customMetrics
            val frames = e.frames
            val f = frames?.get(w)
            if (m != null && frames != null && f != null) {
                var r = WidgetFrames.resizeEdge(frames, w, WidgetFrames.RIGHT, maxOf(0, minWDp(w) - f.w), minWDp(w), 0, m.bw, m.bh, snap = false)
                val g = r[w] ?: f
                r = WidgetFrames.resizeEdge(r, w, WidgetFrames.BOTTOM, maxOf(0, minHDp(w) - g.h), 0, minHDp(w), m.bw, m.bh, snap = false)
                e.frames = r
            }
            editChanged(setOf(w))
        }
        fun pad(p: Int) = "${p}dp"
        /** 고르는 메뉴: 고르거나 `취소` 하면 이 메뉴로 */
        fun choose(title: Int, options: List<Pair<String, (WidgetStyle) -> WidgetStyle>>) {
            val back = { styleSheet(w, before, beforeFrame, beforeFav, common = true) }
            val sheet = Sheet(this).header(getString(title))
            val cur = now()
            options.forEach { (name, change) ->
                val on = change(cur) == cur
                sheet.item(name, bold = on, right = if (on) "✓" else null) { if (!on) set(change(now())); back() }
            }
            sheet.footer(getString(R.string.cancel)) { back() }
            sheet.show()
        }
        /**
         * 컬러 테마의 색 고르기(배경 색·문구 글자 색): 색 칸([SwatchGrid])을 누르거나 [none](`없음`·`기본`), 글자 색은 검정 · 흰색도, `직접 입력` 은 `#RRGGBB`.
         * 고르거나 `취소` 하면 [back]
         */
        fun colorSheet(title: Int, cur: Int?, none: Int, back: () -> Unit, put: (Int?) -> Unit) {
            fun hex(c: Int) = "#" + WidgetStyle.hex(c)
            var dialog: android.app.Dialog? = null
            // 색 칸은 메뉴 줄이 아니라 누르면 메뉴가 저절로 닫히지 않는다: 닫고 고른다
            val sheet = Sheet(this).header(getString(title))
                .note(SwatchGrid(this, cur) { c -> dialog?.dismiss(); put(c); back() })
            sheet.item(getString(none), bold = cur == null, right = if (cur == null) "✓" else null) { if (cur != null) put(null); back() }
            // 글자 색 · 내용 색에는 색 칸에 없는 검정 · 흰색도
            if (title == R.string.widget_text_color || title == R.string.widget_ink) for ((name, c) in listOf(R.string.widget_text_black to Ui.BLACK, R.string.widget_text_white to Color.WHITE)) {
                sheet.item(getString(name), bold = cur == c, right = if (cur == c) "✓" else null) { if (cur != c) put(c); back() }
            }
            sheet.item(getString(R.string.widget_fill_custom), right = cur?.takeIf { it !in WidgetStyle.SWATCHES }?.let(::hex)) {
                Sheet(this).header(getString(R.string.widget_fill_custom), getString(R.string.widget_fill_custom_hint))
                    .input(cur?.let(::hex) ?: "#", check = { t -> getString(R.string.widget_fill_custom_wrong).takeIf { WidgetStyle.parseHex(t) == null } }) { t ->
                        WidgetStyle.parseHex(t)?.let(put); back()
                    }.onBack(back).show()
            }
            sheet.footer(getString(R.string.cancel)) { back() }
            dialog = sheet.show()
        }
        // 취소: 처음 열 때의 꾸미기·자리(여백 때문에 키운 것)·앱 보기로
        fun cancel() {
            val frame = e.frames?.get(w)
            setFavLook(beforeFav)
            if (e.styles[w.key] == before && frame == beforeFrame) return
            e.styles = if (before == null) e.styles - w.key else e.styles + (w.key to before)
            if (beforeFrame != null && frame != null) e.frames = e.frames?.plus(w to beforeFrame)
            editChanged(setOf(w))
        }
        // 모든 위젯이 같은 모양: 위젯 메뉴(두 칸) 맨 위 `기본 설정 ›`(모든 위젯 같은 항목) 아래에 위젯마다 다른 항목(앱 · 표지 · 사진 · 최근 7일 아이콘 · 시계와 상태 줄)
        if (!common) {
            val own = Sheet(this).columns().header(getString(w.label))
            own.item(getString(R.string.widget_style), right = "›") { styleSheet(w, before, beforeFrame, beforeFav, common = true) }
            if (w == HomeWidget.FAV) favItems(own, w) { styleSheet(w, before, beforeFrame, beforeFav) }
            if (w == HomeWidget.MAIN || w == HomeWidget.ALSO) {
                fun shadowName() = getString(if (now().shadow) R.string.widget_bg_photo_on else R.string.widget_fill_none)
                own.item(getString(R.string.widget_cover_shadow), right = shadowName(), heading = getString(R.string.widget_cover), stay = ::shadowName) {
                    set(now().copy(shadow = !now().shadow))
                }
                if (w == HomeWidget.ALSO) {
                    // 누를 때마다 전부 → 제목 + 진행률 → 진행률
                    fun textName() = getString(when (now().shelfText) {
                        WidgetStyle.SHELF_TITLE_BAR -> R.string.widget_shelf_title_bar
                        WidgetStyle.SHELF_BAR -> R.string.widget_shelf_bar
                        else -> R.string.widget_shelf_full
                    })
                    own.item(getString(R.string.widget_shelf_text), right = textName(), stay = ::textName) {
                        set(now().copy(shelfText = (now().shelfText + 1) % 3))
                    }
                }
            }
            if (w.isPhoto) {
                own.item(getString(R.string.widget_photo_pick), heading = getString(R.string.widget_photo)) { pickPhoto(w) }
                if (WidgetPhoto.exists(this, WidgetPhoto.fileOf(w, wide))) own.item(getString(R.string.photo_frame_title), right = focusName(st.focus)) { openFrame(w) }
            }
            val back = { styleSheet(w, before, beforeFrame, beforeFav) }
            if (w.showsSpines) {
                val stack = w.base == HomeWidget.STACK
                fun yearName() = getString(if (now().caseYear) R.string.bookcase_this_year else R.string.filter_all)
                own.item(getString(R.string.bookcase_period), right = yearName(), heading = getString(if (stack) R.string.stack_books else R.string.bookcase_books), stay = ::yearName) {
                    set(now().copy(caseYear = !now().caseYear))
                }
                own.item(getString(R.string.category), right = filterName(StatsFilter.of(this, now().caseCats)) + " ›") {
                    bookcaseCategories(w, now(), back) { set(now().copy(caseCats = it)) }
                }
                // 단 수: 자동(위젯 높이로) 또는 지금 높이에 드는 만큼까지. 위젯을 줄여 들지 않게 된 값은 그 줄만 더 보인다
                fun shelvesName(n: Int) = if (n > 0) getString(R.string.bookcase_shelves_count, n) else getString(R.string.widget_auto)
                if (!stack) own.item(getString(R.string.bookcase_shelves), right = shelvesName(now().caseShelves) + " ›") {
                    val sheet = Sheet(this).header(getString(R.string.bookcase_shelves), getString(R.string.widget_bookcase))
                    val cur = now().caseShelves
                    for (n in ((0..(bookcaseViews[w]?.maxShelves ?: 1)) + cur).distinct()) {
                        sheet.item(shelvesName(n), bold = n == cur, right = if (n == cur) "✓" else null) { if (n != cur) set(now().copy(caseShelves = n)); back() }
                    }
                    sheet.footer(getString(R.string.cancel)) { back() }.onBack(back).show()
                }
                // 책등: 실제 책등 사진 ↔ 제목을 쓴 그린 책등
                fun spineName() = getString(if (now().caseDrawn) R.string.spine_title else R.string.spine_photo)
                own.item(getString(R.string.spine), right = spineName(), stay = ::spineName) { set(now().copy(caseDrawn = !now().caseDrawn)) }
                fun depthName() = getString(if (now().caseDepth) R.string.on else R.string.off)
                own.item(getString(R.string.bookcase_depth), right = depthName(), stay = ::depthName) { set(now().copy(caseDepth = !now().caseDepth)) }
            }
            /**
             * 글꼴 줄(시계 · 문구 글 · 출처): 지금 글꼴 이름(처음은 `앱 글꼴`), 누르면 글꼴 목록([FontMenu], 맨 위 `앱 글꼴` 줄에 지금 앱 글꼴 이름). 고르거나 닫으면 이 메뉴로
             */
            fun fontRow(title: Int, font: (WidgetStyle) -> String?, with: (WidgetStyle, String?) -> WidgetStyle) {
                val id = font(now())
                val name = if (id == Fonts.DEVICE) getString(R.string.font_device) else Fonts.name(this, id) ?: getString(R.string.font_app)
                own.item(getString(R.string.font), right = name) {
                    val app = Fonts.name(this, prefs.appFont) ?: getString(R.string.font_device)
                    fontMenu.show(getString(title), font(now()), follow = app, back = back) { v -> set(with(now(), v)); back() }
                }
            }
            /** 색: 흑백 테마는 진하기 `− 100% +`, 컬러 테마는 색 고르기 */
            fun colorOf(color: (WidgetStyle) -> Int?, default: Int, withColor: (WidgetStyle, Int?) -> WidgetStyle) {
                if (Palette.current.color) {
                    fun colorName() = color(now())?.let { "#" + WidgetStyle.hex(it) } ?: getString(R.string.widget_text_color_default)
                    own.item(getString(R.string.widget_text_color), right = colorName()) {
                        colorSheet(R.string.widget_text_color, color(now()), R.string.widget_text_color_default, back) { v -> set(withColor(now(), v)) }
                    }
                } else {
                    // 흑백 테마: 배경 색과 같이 회색 진하기 `− 100% +`(5% 씩, 0 이면 흰색. 처음은 글 검정 · 출처 회색)
                    fun pctNow() = (WidgetStyle.grayPct(color(now()) ?: default) + WidgetStyle.GRAY_STEP / 2) / WidgetStyle.GRAY_STEP * WidgetStyle.GRAY_STEP
                    own.stepper(getString(R.string.widget_text_color), Sheet.Steps(
                        now = { "${pctNow()}%" },
                        can = { d -> pctNow() + d * WidgetStyle.GRAY_STEP in 0..100 },
                        by = { d -> set(withColor(now(), WidgetStyle.gray(pctNow() + d * WidgetStyle.GRAY_STEP))) },
                    ))
                }
            }
            /** 문구 위젯의 글 · 출처 마다 `크기 − 100% +` 와 색(흑백은 진하기, 컬러는 색 고르기) */
            fun sizeAndColor(scale: (WidgetStyle) -> Int, withScale: (WidgetStyle, Int) -> WidgetStyle,
                             color: (WidgetStyle) -> Int?, default: Int, withColor: (WidgetStyle, Int?) -> WidgetStyle) {
                own.stepper(getString(R.string.widget_text_size), Sheet.Steps(
                    now = { "${scale(now())}%" },
                    can = { d -> scale(now()) + d * WidgetStyle.SCALE_STEP in WidgetStyle.SCALE_MIN..WidgetStyle.SCALE_MAX },
                    by = { d -> set(withScale(now(), scale(now()) + d * WidgetStyle.SCALE_STEP)) },
                ))
                colorOf(color, default, withColor)
            }
            if (w.base == HomeWidget.NUM) {
                // 통계 고르기: 하나(고르면 이 메뉴로)
                fun statName() = getString(NumberStat.entries.getOrElse(now().stat) { NumberStat.TODAY }.label)
                own.item(getString(R.string.widget_number_stat), right = statName(), heading = getString(R.string.widget_number)) {
                    val sheet = Sheet(this).header(getString(R.string.widget_number_stat))
                    NumberStat.entries.forEachIndexed { i, ns ->
                        // 메뉴 줄은 누르면 닫히고(체크 줄은 남는다) 이 메뉴로
                        val on = now().stat == i
                        sheet.item(getString(ns.label), bold = on, right = if (on) "✓" else null) { if (!on) set(now().copy(stat = i)); back() }
                    }
                    sheet.footer(getString(R.string.cancel)) { back() }.onBack(back).show()
                }
                // 크기는 칸 크기로 저절로(사용자 결정), 색만
                colorOf({ it.textColor }, Ui.BLACK) { v, c -> v.copy(textColor = c) }
                // 이름: 켬·끔(누르면 닫지 않고 바뀐다, 제목 값을 쓴다)·색
                fun labelName() = getString(if (now().titleOf(w)) R.string.on else R.string.off)
                own.item(getString(R.string.widget_number_label), right = labelName(), heading = getString(R.string.widget_number_label), stay = ::labelName) {
                    set(now().copy(title = !now().titleOf(w)))
                }
                colorOf({ it.noteColor }, Ui.GRAY) { v, c -> v.copy(noteColor = c) }
            }
            if (w.base == HomeWidget.QUOTE) {
                // `문구`: 글(여러 줄)·크기·색·정렬(글·출처 함께), `출처`: 글(한 줄)·크기·색. 비워 저장하면 지운다(2026-12-17 사용자 결정: 크기·색은 각각)
                fun short(t: String) = t.lineSequence().firstOrNull()?.takeIf { it.isNotBlank() }?.let { if (it.length > 12) it.take(12) + "…" else it }
                own.item(getString(R.string.widget_quote_text), right = short(now().text), heading = getString(R.string.widget_quote)) {
                    Sheet(this).header(getString(R.string.widget_quote_text)).textInput(now().text) { t -> set(now().copy(text = t)); back() }.onBack(back).show()
                }
                sizeAndColor({ it.textScale }, { v, x -> v.copy(textScale = x) }, { it.textColor }, Ui.BLACK) { v, c -> v.copy(textColor = c) }
                fontRow(R.string.font_quote, { it.textFont }) { v, f -> v.copy(textFont = f) }
                own.item(getString(R.string.widget_quote_text), right = short(now().note), heading = getString(R.string.widget_quote_note)) {
                    Sheet(this).header(getString(R.string.widget_quote_note)).input(now().note, allowEmpty = true) { t -> set(now().copy(note = t)); back() }.onBack(back).show()
                }
                sizeAndColor({ it.noteScale }, { v, x -> v.copy(noteScale = x) }, { it.noteColor }, Ui.GRAY) { v, c -> v.copy(noteColor = c) }
                fontRow(R.string.font_note, { it.noteFont }) { v, f -> v.copy(noteFont = f) }
            }
            if (w.base.isTopBar) {
                // 시계 · 상태 줄마다(나눈 위젯은 제 것만: 시간 · 날짜 · 일력은 시계 자리 값, 상태는 상태 줄 자리 값) 크기(− 100% +, 10% 씩 50 ~ 200%).
                // 정렬은 기본 설정에(모든 위젯 같은 항목, 2026-12-20 사용자 결정)
                fun part(heading: Int, scale: (WidgetStyle) -> Int, with: (WidgetStyle, Int) -> WidgetStyle) {
                    own.stepper(getString(R.string.widget_text_size), Sheet.Steps(
                        now = { "${scale(now())}%" },
                        can = { d -> scale(now()) + d * WidgetStyle.SCALE_STEP in WidgetStyle.SCALE_MIN..WidgetStyle.SCALE_MAX },
                        by = { d -> set(with(now(), scale(now()) + d * WidgetStyle.SCALE_STEP)) },
                    ), heading = getString(heading))
                }
                val (heading, font) = when (w.base) {
                    HomeWidget.DATE -> R.string.widget_date_name to R.string.font_date
                    HomeWidget.DAY -> R.string.widget_day_name to R.string.font_day
                    else -> R.string.widget_clock to R.string.font_clock
                }
                if (w.base != HomeWidget.STATUS) {
                    part(heading, { it.clockScale }) { v, sc -> v.copy(clockScale = sc) }
                    // 시계(시간 · 날짜 · 일력의 글자)만 글꼴을 따로(상태 줄은 앱 글꼴, 2026-12-18 사용자 결정)
                    fontRow(font, { it.clockFont }) { v, f -> v.copy(clockFont = f) }
                }
                if (w.base == HomeWidget.DATE) {
                    // 날짜 형식: 설정 › 화면 › 날짜와 같은 값(홈의 모든 날짜가 함께 바뀐다)
                    val english = HomePrefs.isEnglish(this)
                    val styles = DateStyle.choices(english)
                    val today = java.util.Date()
                    val current = prefs.dateStyle.takeIf { it in styles } ?: DateStyle.APP
                    own.item(getString(R.string.widget_date_format), right = HomeDate.format(current, english, today) + " ›") {
                        val pick = Sheet(this).header(getString(R.string.widget_date_format))
                        for (st in styles) pick.item(HomeDate.format(st, english, today), bold = st == current, right = if (st == current) "✓" else null) {
                            prefs.dateStyle = st
                            for (bar in listOf(topBar) + topWidgets.values) bar.dateStyle = st
                            back()
                        }
                        pick.onBack(back).show()
                    }
                }
                if (w.base == HomeWidget.TOP || w.base == HomeWidget.STATUS) {
                    part(R.string.widget_status_line, { it.statusScale }) { v, sc -> v.copy(statusScale = sc) }
                }
            }
            if (w.base == HomeWidget.STREAK) {
                // 누를 때마다 불꽃 → 고양이 발바닥 → 원(독서 기록의 링)
                fun markName() = getString(when (now().mark) {
                    WidgetStyle.MARK_PAW -> R.string.widget_mark_paw
                    WidgetStyle.MARK_RING -> R.string.widget_mark_ring
                    else -> R.string.widget_mark_flame
                })
                own.item(getString(R.string.widget_mark), right = markName(), heading = getString(R.string.widget_streak), stay = ::markName) {
                    val marks = WidgetStyle.MARKS
                    set(now().copy(mark = marks[(marks.indexOf(now().mark) + 1) % marks.size]))
                }
            }
            if (w.base == HomeWidget.CAL) {
                // 누를 때마다 일요일 ↔ 월요일(처음은 설정 › 독서 › 한 주 시작)
                fun startName() = (now().weekStart ?: prefs.firstDayOfWeek).getDisplayName(TextStyle.FULL, resources.configuration.locales[0])
                own.item(getString(R.string.week_starts), right = startName(), heading = getString(R.string.widget_calendar), stay = ::startName) {
                    val cur = now().weekStart ?: prefs.firstDayOfWeek
                    set(now().copy(weekStart = if (cur == DayOfWeek.SUNDAY) DayOfWeek.MONDAY else DayOfWeek.SUNDAY))
                }
            }
            own.footer(getString(R.string.cancel)) { cancel() }
            own.done(getString(R.string.widget_ok)) {}
            own.show()
            return
        }
        // 기본 설정(모든 위젯 같은 항목). 한 칸, 묶음마다 소제목: 테두리(선 · 모서리) / 배경(색 · 사진, 연하게) / 내부 여백(위 · 아래, 왼쪽 · 오른쪽).
        // 위젯마다 다른 항목이 있으면 `확인` 은 그 메뉴로 돌아간다
        val sheet = Sheet(this).columns().header(getString(R.string.widget_style))
        // 제목이 있는 위젯: 제목 · 제목 아래 구분선(누르면 닫지 않고 바뀐다)
        // 숫자 통계는 위젯 메뉴의 `이름` 이 제목 값을 쓴다. 제목 줄이 원래 없던 위젯은 처음 꺼짐([HomeWidget.boxTitle], 2026-12-20 사용자 결정)
        if (w.base != HomeWidget.NUM) {
            fun onOff(v: Boolean) = getString(if (v) R.string.on else R.string.off)
            fun titleName() = onOff(now().titleOf(w))
            // 제목을 끄면 제목 줄이 통째로 빠져 구분선도 없다(그동안 누르면 아무것도 하지 않는다, 정한 값은 남는다)
            fun lineName() = onOff(now().showLine(w))
            sheet.item(getString(R.string.widget_title), right = titleName(), heading = getString(R.string.widget_title_heading), stay = ::titleName) {
                set(now().copy(title = !now().titleOf(w)))
            }
            sheet.item(getString(R.string.widget_title_line), right = lineName(), stay = ::lineName) {
                if (now().titleOf(w)) set(now().copy(line = !(now().line ?: w.lineByDefault)))
            }
        }
        // 선은 켬·끔 글자 줄(체크 줄은 항목보다 먼저 그려져 제목 묶음 위로 갔다)
        fun borderName() = getString(if (now().border) R.string.on else R.string.off)
        sheet.item(getString(R.string.widget_border_line), right = borderName(), heading = getString(R.string.widget_border), stay = ::borderName) {
            set(now().copy(border = !now().border))
        }
        // 모서리는 각지게 · 둥글게 둘(누르면 닫지 않고 바뀐다)
        fun cornerName() = getString(if (now().radius > 0) R.string.widget_corner_round else R.string.widget_corner_none)
        sheet.item(getString(R.string.widget_corner), right = cornerName(), stay = ::cornerName) {
            set(now().copy(radius = if (now().radius > 0) 0 else WidgetStyle.ROUND))
        }
        // 배경 색을 빼면 진하기도 처음 값으로(저장되지 않는 진하기가 메뉴에 남지 않게)
        fun fillTo(v: Int?) = now().copy(fill = v, fillOpacity = if (v == null) 100 else now().fillOpacity)
        if (Palette.current.color) {
            // 컬러 테마: 색 칸·`#RRGGBB` 로 고른다(테마 색면은 어느 색인지 알 수 없어 넣지 않는다, 2026-12-17 사용자 결정)
            sheet.item(getString(R.string.widget_bg_color), right = st.fill?.let { "#" + WidgetStyle.hex(it) } ?: getString(R.string.widget_fill_none),
                heading = getString(R.string.widget_bg)) { colorSheet(R.string.widget_fill, now().fill, R.string.widget_fill_none, { styleSheet(w, before, beforeFrame, beforeFav, common = true) }) { v -> set(fillTo(v)) } }
        } else {
            // 흑백 테마: `없음 · 흰색 · 5% … 100%`(회색 진하기 5% 씩). 흰색은 없음과 따로 둔다: 배경 사진 위에서는 흰 바탕과 바탕 없음이 다르게
            // 그려지는데 둘 다 `없음` 으로 보였다(2026-12-17). 컬러 테마에서 고른 색은 같은 밝기의 회색에서 시작한다
            fun grayNow() = now().fill?.let { (WidgetStyle.grayPct(it) + WidgetStyle.GRAY_STEP / 2) / WidgetStyle.GRAY_STEP * WidgetStyle.GRAY_STEP } ?: NO_FILL
            fun grayStep(d: Int): Int = when (val g = grayNow()) {
                NO_FILL -> if (d > 0) 0 else NO_FILL
                0 -> if (d > 0) WidgetStyle.GRAY_STEP else NO_FILL
                else -> g + d * WidgetStyle.GRAY_STEP
            }
            val steps = Sheet.Steps(
                now = { when (val g = grayNow()) { NO_FILL -> getString(R.string.widget_fill_none); 0 -> getString(R.string.widget_fill_white); else -> "$g%" } },
                can = { d -> grayNow() != grayStep(d) && grayStep(d) <= 100 },
                by = { d -> val g = grayStep(d); set(fillTo(if (g == NO_FILL) null else WidgetStyle.gray(g))) },
            )
            sheet.stepper(getString(R.string.widget_bg_color), steps, heading = getString(R.string.widget_bg))
        }
        // 배경 색 진하기 `− 100% +`(10% 씩, 10% 까지): 낮추면 홈 배경 사진이 비친다(2026-12-17 사용자 요청). 배경 색이 없으면 바꿀 수 없다
        sheet.stepper(getString(R.string.widget_fill_strength), Sheet.Steps(
            now = { "${now().fillOpacity}%" },
            can = { d -> now().fill != null && (now().fillOpacity + d * WidgetStyle.OPACITY_STEP) in WidgetStyle.OPACITY_MIN..100 },
            by = { d -> set(now().copy(fillOpacity = now().fillOpacity + d * WidgetStyle.OPACITY_STEP)) },
        ))
        // 배경 사진 고르기·빼기(보일 자리는 고른 뒤 바로 여는 틀 옮기기 화면에서 정한다)
        val photoMenu: () -> Unit = {
            val menu = Sheet(this).header(getString(R.string.widget_bg_photo))
                .item(getString(R.string.widget_photo_pick)) { pickBackground(w) }
            if (now().image) menu.item(getString(R.string.widget_bg_photo_remove)) { set(now().copy(image = false, fade = 0)); styleSheet(w, before, beforeFrame, beforeFav, common = true) }
            menu.footer(getString(R.string.cancel)) { styleSheet(w, before, beforeFrame, beforeFav, common = true) }.show()
        }
        if (st.image) {
            // 사진이 있으면 `사진  − 70% +`: 사진 진하기(100 − 연하게, 배경 색의 % 와 같이 클수록 진하다), 이름을 누르면 고르기·빼기
            val strength = { 100 - now().fade }
            sheet.stepper(getString(R.string.widget_bg_image), Sheet.Steps(
                now = { "${strength()}%" },
                can = { d -> (strength() + d * WidgetStyle.FADE_STEP) in (100 - WidgetStyle.FADE_MAX)..100 },
                by = { d -> set(now().copy(fade = now().fade - d * WidgetStyle.FADE_STEP)) },
                open = photoMenu,
            ))
        } else sheet.item(getString(R.string.widget_bg_image), right = getString(R.string.widget_fill_none)) { photoMenu() }
        // `내용` 묶음(2026-12-18 사용자 결정: 배경 묶음 안은 이상하다). 컬러 테마는 색: 위젯 안 글자 · 선 · 그림 · 독서 달력 칸의 색
        if (Palette.current.color) sheet.item(getString(R.string.widget_bg_color), right = st.ink?.let { "#" + WidgetStyle.hex(it) } ?: getString(R.string.widget_ink_auto),
            heading = getString(R.string.widget_ink_section)) {
            colorSheet(R.string.widget_ink, now().ink, R.string.widget_ink_auto, { styleSheet(w, before, beforeFrame, beforeFav, common = true) }) { v -> set(now().copy(ink = v)) }
        }
        // 흑백 테마의 `내용` 묶음은 색 대신 밝기 `−  자동  +`(10% 씩, 0% 검정 ~ 100% 흰색, 배경과 상관없이): 내용 색을 그 회색으로.
        // `자동`(배경에서 대비가 큰 검정 · 흰색, 배경을 따라간다)은 0% 아래 한 칸: 자동 → 0% → … → 100%, 0% 에서 `−` 면 다시 자동.
        // 자동 값과 같은 숫자도 숫자로 둔다(늘 100% · 늘 0% 를 고를 수 있게). 어두우면 사용자가 바꾼다(2026-12-18 사용자 결정)
        if (!Palette.current.color) {
            fun brightNow() = now().ink?.let { 100 - WidgetStyle.grayPct(it) }
            // 다음 10% 칸(컬러 테마에서 고른 색은 92% 처럼 칸 사이일 수 있어 가까운 칸으로)
            fun next(b: Int, d: Int) = if (d > 0) (b / INK_BRIGHT_STEP + 1) * INK_BRIGHT_STEP else ((b + INK_BRIGHT_STEP - 1) / INK_BRIGHT_STEP - 1) * INK_BRIGHT_STEP
            sheet.stepper(getString(R.string.widget_ink_brightness), Sheet.Steps(
                now = { brightNow()?.let { "$it%" } ?: getString(R.string.widget_ink_auto) },
                can = { d -> brightNow().let { b -> if (b == null) d > 0 else d < 0 && b == 0 || next(b, d) in 0..100 } },
                by = { d ->
                    val b = brightNow()
                    set(now().copy(ink = when {
                        b == null -> WidgetStyle.gray(100)
                        b == 0 && d < 0 -> null
                        else -> WidgetStyle.gray(100 - next(b, d))
                    }))
                },
            ), heading = getString(R.string.widget_ink_section))
        }
        // `내용` 묶음의 정렬(모든 위젯, 누를 때마다 왼쪽 → 가운데 → 오른쪽): 글자는 그 정렬로, 칸 · 아이콘 묶음은 위젯보다 좁을 때 그 묶음을.
        // 처음은 위젯마다 그 전의 모양([HomeWidget.defaultAlign]), 2026-12-20 사용자 결정
        fun alignName() = getString(when (now().alignOf(w)) {
            WidgetStyle.ALIGN_LEFT -> R.string.align_left
            WidgetStyle.ALIGN_CENTER -> R.string.align_center
            else -> R.string.align_right
        })
        sheet.item(getString(R.string.widget_align), right = alignName(), stay = ::alignName) {
            set(now().copy(align = (now().alignOf(w) + 1) % 3))
        }
        listOf<Triple<Int, (WidgetStyle) -> Int, (WidgetStyle, Int) -> WidgetStyle>>(
            Triple(R.string.widget_pad_top, { it.padTop }, { v, p -> v.copy(padTop = p) }),
            Triple(R.string.widget_pad_bottom, { it.padBottom }, { v, p -> v.copy(padBottom = p) }),
            Triple(R.string.widget_pad_left, { it.padLeft }, { v, p -> v.copy(padLeft = p) }),
            Triple(R.string.widget_pad_right, { it.padRight }, { v, p -> v.copy(padRight = p) }),
        ).forEachIndexed { k, (name, get, put) ->
            // 칸 안 `−  값  +` 로 10dp 씩(메뉴를 닫지 않는다)
            val steps = Sheet.Steps(
                now = { pad(get(now())) },
                can = { d -> (get(now()) + d * WidgetFrames.STEP) in 0..WidgetStyle.PADS.last() },
                by = { d -> set(put(now(), get(now()) + d * WidgetFrames.STEP)) },
            )
            sheet.stepper(getString(name), steps, heading = getString(R.string.widget_pad).takeIf { k == 0 })
        }
        sheet.footer(getString(R.string.cancel)) { cancel() }
        // `확인`·뒤로 가기는 바꾼 것을 둔 채 위젯 메뉴로
        sheet.done(getString(R.string.widget_ok)) { styleSheet(w, before, beforeFrame, beforeFav) }
        sheet.onBack { styleSheet(w, before, beforeFrame, beforeFav) }
        sheet.show()
    }

    /** `상단`: 홈 시계 / 기기 상단 바(설정 › 화면 › 기기 상단 바와 같은 값, 모든 화면에 적용). 고르면 바로 홈에 맞춘다. */
    private fun topSheet() {
        val on = prefs.showStatusBar
        fun pick(show: Boolean) {
            if (prefs.showStatusBar == show) return
            prefs.showStatusBar = show
            applyStatusBar()
        }
        Sheet(this).header(getString(R.string.widget_top), getString(R.string.widget_top_hint))
            .item(getString(R.string.widget_top_clock), bold = !on, right = if (!on) "✓" else null) { pick(false) }
            .item(getString(R.string.status_bar), bold = on, right = if (on) "✓" else null) { pick(true) }
            .show()
    }

    private fun buildHeroIn(books: List<ShelfBook>, reading: AppEntry?) {
        hero.removeAllViews()
        mainLevel = MAIN_NORMAL
        alsoView = null
        fillAlso = null
        // 직접 배치는 [buildCustom] 이 그린다(여기는 다른 세 모양)
        val style = homeStyle
        // 책이 없으면 어느 모양이든 같은 스켈레톤, 한 권이고 `크게`([HomePrefs.oneBookBig])면 맨 앞 책을 크게(서재는 그대로 책 목록).
        // 둘 다 책 목록 없이 맨 앞 책이 책 자리를 다 채우지 않고 자주 쓰는 앱 위를 [NO_ALSO_GAP_DP] 비운다
        val solo = books.isEmpty() || (books.size == 1 && prefs.oneBookBig && style != HomeStyle.LIBRARY)
        if (solo) setPages(emptyList(), 0, alsoPerPage)
        if (heroHeight <= 0) return
        hero.addView(when {
            books.isEmpty() -> skeleton(soloCoverWidth())
            solo -> mainBook(books.first(), reading, soloCoverWidth(), mainRoom())
            // 위젯 구조(docs/home-widget-plan.md): 맨 앞 책 + 책 목록, 서재는 책 목록만
            else -> bookWidgets(books, reading, style)
        }, FrameLayout.LayoutParams(MATCH, if (solo) WRAP else MATCH))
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
        header: View, pageText: TextView, pages: List<List<ShelfBook>>, cols: Int, rows: Int, colGap: Int,
        rowH: Int, rowGap: Int, align: Int, cell: (ShelfBook) -> View,
    ): View = vbox().apply {
        val cells = vbox().apply {
            clipChildren = false
            setPadding(dp(Ui.MARGIN), dp(SHELF_CELL_TOP_DP), dp(Ui.MARGIN), 0)
        }
        fun fill(page: Int) {
            cells.removeAllViews()
            for (r in 0 until rows) cells.addView(hbox().apply {
                gravity = Gravity.TOP
                clipChildren = false
                // 덜 찬 줄은 빈 칸 몫을 정렬대로(홈 `직접` 의 기본 설정 `정렬`, 그 밖은 왼쪽)
                alignedCells((0 until cols).mapNotNull { pages[page].getOrNull(r * cols + it) }.map(cell), cols, colGap, align, MATCH)
            }, lp(MATCH, rowH).apply { if (r > 0) topMargin = rowGap })
            pageText.text = pageLabel(alsoPaged)
        }
        fill(alsoPage)
        addView(header)
        addView(hline(1))
        addView(cells, lp(MATCH, WRAP))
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
            // 홈 `직접` 은 위젯 안에 표지 아래 그림자 자리를 남긴다(칸 높이 가득 표지면 그림자가 위젯 밖으로 나왔다)
            val w = minOf(cellW / 2, (rowH - dp(2) - (if (custom) dp(SIDE_SHADOW_DP) else 0)) * 2 / 3)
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
     * 책 자리(위젯 구조, DESIGN.md `홈은 위젯 구조`): 맨 앞 책 위젯과 책 목록 위젯, 사이는 [WIDGET_GAP_DP](남는 높이는 위젯 안, [HomeLayout]).
     * 가로는 왼쪽 칸에 같은 계산. 칸 수는 표지 사이 [SHELF_COVER_GAP_DP] 를 두고 최소 폭 이상인 가장 많은 칸.
     * - 기본: 맨 앞 책 + 함께 읽는 책(③ 제목 · 앱 · 진행률, 두 표지 2 : 1, 2줄까지)
     * - 표지: 맨 앞 책 + 함께 읽는 책 표지(① 진행률 막대, 두 표지 1 : 0.714, 3줄까지)
     * - 서재: 책 목록만(맨 앞 책 포함, ② 제목 · 진행률, 5줄까지)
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
        // 칸 수: 표지 사이 [SHELF_COVER_GAP_DP] 를 두고 칸이 최소 폭 이상인 가장 많은 칸(여백은 적게, 표지는 많이. 2026-12-03 사용자 결정).
        // 최소 폭은 표지 아래 글자가 정한다: 제목이 있으면 [ALSO_CELL_BIG_MIN_DP](한국어 6~7자), 진행률 막대만이면 [COVER_WIDE_CELL_DP]
        val shelfGap = dp(SHELF_COVER_GAP_DP)
        fun mostCols(minCell: Int) = (SHELF_MAX_COLS downTo ALSO_COLS).firstOrNull { n -> (inner - (n - 1) * shelfGap) / n - dp(2) >= minCell } ?: ALSO_COLS
        val fourCols = mostCols(dp(ALSO_CELL_BIG_MIN_DP))
        val shelf = when (style) {
            HomeStyle.LIBRARY -> HomeLayout.Shelf(
                headerH = headerH, innerW = inner, colGap = shelfGap, texts = texts, startText = 1, cols = fourCols,
                rowGap = dp(LIB_ROW_GAP_DP), maxRows = LIB_MAX_ROWS, capW = dp(LIB_COVER_MAX_DP), minW = dp(LIB_CELL_MIN_DP),
            )
            HomeStyle.COVER -> HomeLayout.Shelf(
                headerH = headerH, innerW = inner, colGap = shelfGap, texts = texts, startText = 2, cols = mostCols(dp(COVER_WIDE_CELL_DP)),
                rowGap = dp(COVER_ROW_GAP_DP), maxRows = COVER_MAX_ROWS, capW = dp(COVER_ALSO_MAX_DP), minW = dp(COVER_ALSO_MIN_DP), ratio = COVER_RATIO,
            )
            HomeStyle.BASIC, HomeStyle.CUSTOM -> HomeLayout.Shelf(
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
            return HomeLayout.split(HomeLayout.Input(heroHeight - (if (library) 0 else dp(heroPad) + mainBottom), gap, main, shelf))
        }
        // 지금 간격으로 책 목록이 들지 않으면 맨 앞 책을 가장 줄인 간격으로
        var plan = plan(MAIN_NORMAL)
        if (!library && (plan.rows == 0 || plan.text > shelf.startText)) {
            val tight = plan(MAIN_MIN)
            plan = if (tight.rows > 0 && (plan.rows == 0 || tight.text < plan.text)) tight else plan(MAIN_NORMAL)
        }
        val list = if (library) books else books.drop(1)
        val shelfView = shelfWidget(list, plan, shelf, title, texts, inner)
        return vbox().apply {
            // 상단 바로 아래(상단·하단 줄과는 간격을 두지 않는다, 2026-12-03 사용자 결정). 위젯 안 위 여백 [heroPad] 는 둔다
            // (컬러면 색면 안에서 표지가 상단에 붙어 보였다, 같은 날)
            if (!library) addView(mainBook(books.first(), reading, plan.mainW, plan.mainBoxH).apply { setPadding(paddingLeft, dp(heroPad), paddingRight, mainBottom) }.widget(), lp(MATCH, WRAP))
            // 위젯 사이 간격은 위젯 바깥(여백)에
            shelfView?.let { addView(it, lp(MATCH, WRAP).apply { topMargin = plan.gapAbove; bottomMargin = plan.gapBelow }) }
        }
    }

    /**
     * 책 목록 위젯([plan] 대로, 책 [list] 를 쪽으로 나눔). 쪽을 적어 두고([setPages]) 줄이 없으면 null.
     * 구역 제목은 위젯의 맨 위(늘 그린다. 키운 글자는 위 간격으로 자란다, 10dp 라 표지에 닿지 않는다).
     */
    private fun shelfWidget(
        list: List<ShelfBook>, plan: HomeLayout.Plan, shelf: HomeLayout.Shelf, title: String, texts: List<Int>, inner: Int, level: Int? = null,
        align: Int = WidgetStyle.ALIGN_LEFT,
    ): View? {
        // 표지 아래 글자 칸: 100% 로 잰 높이 + 위젯 안에 남는 높이(줄마다)
        val textH = texts[plan.text] + plan.spare / maxOf(plan.rows, 1)
        // 옆 글자는 표지 아래에 글자가 들어갈 공간이 없을 때만: 지금 글자 크기의 글자 칸이 이 칸(위젯 안에 남는 높이 포함)보다 높으면
        // (칸이 넓어야 해 4칸이면 3칸. 글자 크기만 보고 바꾸지 않는다, 바형 비우즈에서 아래가 비었는데 옆으로 갔다, 2026-12-04 사용자 결정)
        // 홈 `직접` 은 위젯에서 고른 글자 단계 [level](전부 · 제목 + 진행률 · 진행률, [texts] 는 그 단계 하나)이고, 제목이 있는 단계에서
        // 위젯이 낮아 표지가 칸 폭의 반도 안 되면 글자를 옆에(제목이 표지 폭에서 `채식…` 으로 잘렸다, 2026-12-17 사용자 결정)
        val textLevel = level ?: plan.text
        val tight = level != null && level != WidgetStyle.SHELF_BAR && (plan.coverW + dp(2)) * 2 <= shelf.cellW(plan.cols)
        val side = textLevel != WidgetStyle.SHELF_BAR && (tight || shelfTexts(inner, now = true)[textLevel] > textH)
        val cols = if (side && plan.cols > ALSO_COLS) plan.cols - 1 else plan.cols
        val perPage = cols * maxOf(plan.rows, 1)
        val pages = if (plan.rows == 0) emptyList() else list.chunked(perPage)
        setPages(list, pages.size, perPage)
        if (pages.isEmpty()) return null
        val (header, pageText) = pagedHeader(title, FAV_TITLE_TOP_TRIM_DP) { alsoPaged }
        return shelfSection(header, pageText, pages, cols, plan.rows, shelf.colGap,
            rowH = plan.coverW * 3 / 2 + dp(2) + textH, rowGap = shelf.rowGap, align = align) { book ->
            shelfCell(book, plan.coverW, textLevel, textH, side, shelf.cellW(cols) + dp(2))
        }.widget()
    }

    /**
     * 맨 앞 책 표지 폭 상한(px): 리더 화면 [MAIN_MAX_DP], 바형 [MAIN_MAX_TALL_DP]. 가로면 칸이 좁아 칸 폭의 [WIDE_COVER_RATIO] 를
     * 넘지 않게(옆 제목 칸을 남긴다).
     */
    private fun mainMaxW(): Int =
        if (wide) minOf(dp(MAIN_MAX_DP), ((hero.width - 2 * dp(Ui.MARGIN)) * WIDE_COVER_RATIO).toInt())
        else dp(if (tall) MAIN_MAX_TALL_DP else MAIN_MAX_DP)

    /**
     * 책 목록이 없을 때(책 한 권·스켈레톤) 맨 앞 책 표지 폭: 책 자리에서 자주 쓰는 앱 위를 [NO_ALSO_GAP_DP] 비우고 남는 만큼,
     * [COVER_MIN_DP] ~ [mainMaxW].
     */
    private fun soloCoverWidth(): Int {
        val max = mainMaxW()
        return ((mainRoom() - dp(NO_ALSO_GAP_DP)) * 2 / 3).coerceIn(minOf(dp(COVER_MIN_DP), max), max)
    }

    /** 맨 앞 책에 쓸 수 있는 높이(표지 높이로 셈, px): 표지 위 여백·테두리·색면 아래 여백·책 자리 맨 아래 여백을 뺀 것 */
    private fun mainRoom() = heroHeight - dp(heroPad) - dp(2) - dp(fieldBottom) - dp(HERO_PAD_BOTTOM_DP)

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
     * 맨 앞 책 자리(표지·제목): 컬러면 테마 색면([Palette.field])을 칠하고 아래로 [fieldBottom] 만큼 넓힌다.
     * 배경 사진이 있으면 색면은 칠하지 않는다(사진을 가리지 않게. 여백은 그대로 두어 배치가 바뀌지 않는다).
     * 홈 모양 `직접` 은 이 색면을 [ContentWidget] 이 지운다(위젯 바탕은 꾸미기에서 고른 것뿐).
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
    private fun mainInfoWidth(coverW: Int) = (if (customMainW > 0) customMainW else hero.width) - 2 * dp(Ui.MARGIN) - (coverW + dp(2)) - dp(24)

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
            // 강조: 내용 색이 있는 위젯에서는 컬러 테마도 단계 없이 내용 색 그대로(ContentWidget)
            setTag(R.id.widget_accent, true)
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
            ?.apply { setTag(R.id.widget_text, true) }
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
        val left = if (read == null || !book.percentShown) null else Pace.left(this, book, read)?.let { leftText(it) } ?: getString(R.string.time_left_pending)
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

    /** 표지 그림자를 그리는가: 홈 모양 `직접` 이면 그 위젯(맨 앞 책 / 함께 읽는 책) 꾸미기의 표지 그림자, 다른 모양은 늘 */
    private fun coverShadow(main: Boolean) = !custom || styleOf(if (main) HomeWidget.MAIN else HomeWidget.ALSO).shadow

    /** 홈 표지와 그 그림자([ShadowFrame]). [main] 이면 맨 앞 책의 넓은 그림자, 아니면 작은 표지(함께 읽는 책·표지·서재 모양)의 그림자 */
    private fun coverView(book: ShelfBook, widthPx: Int, main: Boolean = false): View = ShadowFrame(this, hero, main, coverShadow(main)).apply {
        // 홈 표지 테두리는 검정(그림자와 함께 표지 윤곽을 또렷하게. 그 밖의 화면은 [coverImage] 의 회색 그대로)
        addView(coverImage(BookShelf.cover(context, book, widthPx)).apply { setBackgroundColor(Ui.BLACK) }, FrameLayout.LayoutParams(MATCH, MATCH))
    }

    /**
     * 표지 그림자(2026-11-29 시안 ⑥ `design-review/cover-shadow/border-shadow-6-full.png`, 끝까지 진한 회색 판, 그 바깥만 [SHADOW_BLUR_DP] 흐림): 표지를 오른쪽·아래로 비낀
     * 자리에 뷰 밖으로 그린다(배치는 그대로). 오른쪽과 아래는 같은 폭이다. 밖에 그리려고 [stopAt] 까지 위 묶음의 잘라 그리기를 끈다.
     * 화면에 [SHADOW_GRAY] 로 보이게 크레마 화면 대비만큼 미리 밝힌다([Crema.contrastTone]: 페블은 #dc 를 그려 #aa 로 보인다).
     */
    private class ShadowFrame(context: Context, private val stopAt: View, main: Boolean, private val drawShadow: Boolean) : FrameLayout(context), KeepsInk {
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
            if (drawShadow) (shadow ?: makeShadow())?.let { canvas.drawBitmap(it, -ext.toFloat(), -ext.toFloat(), null) }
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
    private fun showBookMenu(book: ShelfBook) = showBookDetail(BookRecord.of(this, book)) {
        refresh()
        // 별점·카테고리는 책 자리를 바꾸지 않아 다시 그리지 않는다: 책장은 정면 표지·거르기가 달라진다
        fillBookcases()
    }

    companion object {
        /** 홈을 띄우며 홈 편집을 연다(설정 › 화면 › 홈 모양의 `홈 편집하기 ›`) */
        const val EXTRA_EDIT = "home_edit"
        /** 홈 편집에서 경계를 한 번 옮기는 높이(dp) */
        private const val EDIT_STEP_DP = 10
        /** 반 폭 위젯 둘 사이(dp) */
        private const val HALF_GAP_DP = 24
        /** 꾸미기 상자 안쪽 여백(상자 가장자리 ~ 내용, 전체 폭 위젯은 여백 28dp 에서 이만큼 바깥에 상자) */
        private const val BOX_PAD_DP = 8
        /** 사진 위젯의 사진 고르기 */
        private const val PICK_PHOTO = 41
        private const val PICK_BG = 42
        /** 흑백 내용 밝기(%) 한 번에 바꾸는 만큼 */
        private const val INK_BRIGHT_STEP = 10
        private const val PICK_FONT_FILES = 43
        private const val PICK_FONT_FOLDER = 44
        private const val STATE_PICK_PHOTO = "pick_photo"
        private const val STATE_PICK_BG = "pick_bg"
        private const val STATE_PICK_LAND = "pick_land"
        /** 직접 배치 맨 앞 책 표지는 위젯 안 폭의 이만큼까지(좁은 위젯에서도 글자 칸을 남긴다) */
        private const val MAIN_COVER_RATIO = 0.42f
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
        /** 직접 모양 자주 쓰는 앱 위젯에서 정할 수 있는 가장 많은 줄 */
        private const val FAV_MAX_ROWS = 10
        /** 기억해 두는 함께 읽는 책 쪽 높이 수(넘으면 비운다) */
        /** 켜져 있는데 안 붙은 서비스를 '멈춤'으로 보기까지 기다리는 때(앱이 막 뜨면 붙는 데 1~2초 걸린다) */
        private const val STALLED_WAIT_MS = 5_000L
        /** 와이파이가 켜져 있는데 인터넷이 없을 때 다시 붙기를 기다리는 때와 그동안 보는 사이([offlineLater]) */
        private const val OFFLINE_WAIT_MS = 2_000L
        private const val OFFLINE_CHECK_MS = 250L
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

        /** 맨 앞 책 표지 위 여백(바형은 [HERO_PAD_TALL_DP]). 컬러면 홈 색면 안에서 표지 아래 여백은 이것 + 그림자 몫([fieldBottom]). */
        private const val HERO_PAD_TOP_DP = 8
        private const val HERO_PAD_TALL_DP = 14
        /** 책 자리 맨 아래(함께 읽는 책 줄 또는 맨 앞 책 아래 → 자주 쓰는 앱 구역) 여백. 1.7.10 까지는 22dp 에 표지 테두리·색면 아래 여백이 묻혀 있었다([mainRoom]). */
        private const val HERO_PAD_BOTTOM_DP = 12
        /** 기기 상단 바를 보일 때(홈 상단을 뺄 때) 상단 바 아래 빈 띠 */
        private const val STATUS_BAR_GAP_DP = 16
        /** 책 목록 가장 적은 칸 수(맨 앞 책과 함께 [BookShelf.HOME]) */
        private const val ALSO_COLS = BookShelf.HOME - 1
        /** 제목이 있는 책 목록(기본 ③·서재 ②) 칸 폭의 가장 작은 값: 16sp 제목이 글자 100% 에서 한국어 6~7자 보이는 폭(이슈 #28) */
        private const val ALSO_CELL_BIG_MIN_DP = 108

        /** 서재 모양: 표지 폭 상한, 줄 사이, 줄 수 상한 */
        private const val LIB_COVER_MAX_DP = 156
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
        /** 서재 표지가 이보다 작아지면 글자 단계를 내린다 */
        private const val LIB_CELL_MIN_DP = 40
        /**
         * 책 목록: 선 아래 → 첫 줄 표지, 표지 → 제목(표지 그림자 [SHADOW_SMALL_DP]·흐림이 제목에 붙지 않게.
         * 그림자 전에는 6dp), 제목 → 진행률 줄(막대·읽는 화가 줄 칸 가운데라 줄 칸 위 여백이 있어 1dp. 4dp 에서는 막대가 제목에서 떨어져 보였다), 진행률 막대 높이
         */
        /** 통계 위젯([StatWidget])의 선 아래 내용 시작도 이 값(위젯마다 선 아래 간격을 같게) */
        const val SHELF_CELL_TOP_DP = 12
        private const val SHELF_TITLE_GAP_DP = 10
        private const val SHELF_STATUS_GAP_DP = 1
        private const val SHELF_BAR_DP = 5
        /**
         * 표지 모양: 진행률 막대만인 책 목록(①) 칸 폭의 가장 작은 값, 표지 폭 상한·하한(더 작아지면 글자 단계를 내린다),
         * 줄 사이, 표지 아래(막대와 그 위아래) 높이, 표지 → 막대, 세로에서 맨 앞 책 옆 글자 칸에 남기는 폭.
         */
        private const val COVER_WIDE_CELL_DP = 90
        private const val COVER_ALSO_MAX_DP = 116
        private const val COVER_ALSO_MIN_DP = 40
        private const val COVER_ROW_GAP_DP = 10
        private const val COVER_ROW_EXTRA_DP = 16
        /** 위젯 추가 창의 그림 칸: 한 줄 칸 수와 칸 사이(dp) */
        private const val ADD_COLUMNS = 4
        private const val ADD_GAP_DP = 16
        /** 흑백 테마 배경 색 단계에서 배경 없음(흰색 0% 과 따로) */
        private const val NO_FILL = -1
        /** 직접 모양의 옆 글자 칸에서 표지 아래 남기는 그림자 자리(dp) */
        private const val SIDE_SHADOW_DP = 8
        private const val COVER_BAR_GAP_DP = 8
        private const val COVER_INFO_MIN_DP = 200

        /** 세로 홈 자주 쓰는 앱 목록 줄 수(낮게면 한 줄 적게) */
        fun favListRows(short: Boolean) = if (short) FAV_ROWS - 1 else FAV_ROWS
        /** 세로 홈 자주 쓰는 앱 격자 줄 수(낮게면 한 줄, 줄 높이는 그대로) */
        fun favGridRows(short: Boolean) = if (short) GRID_ROWS - 1 else GRID_ROWS

        /** 자주 쓰는 앱 격자: 칸 수는 설정([HomePrefs.FAV_COLUMNS]), 가로 홈 오른쪽 칸이 좁으면 3칸. 2줄(목록과 같은 높이 안에), 아이콘 최대 크기 */
        private const val GRID_NARROW_COLUMNS = 3
        /** 자주 쓰는 앱 격자 칸 사이 간격 */
        private const val GAP_DP = 12
        private const val GRID_ROWS = 2
        private const val GRID_ICON_MAX_DP = 56
        /** 격자 아이콘의 가장 작은 크기(직접 모양에서 이름 없이 위젯을 낮췄을 때). 이름이 있으면 여기까지 줄어든 뒤 여백을 줄이고 [GRID_ICON_TINY_DP] 까지 */
        private const val GRID_ICON_MIN_DP = 32
        /** 이름이 있는 격자의 아이콘이 위젯이 낮을 때 줄어드는 끝(여백을 다 줄인 뒤) */
        private const val GRID_ICON_TINY_DP = 16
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
        /** 구역 제목 글자 아래와 선 사이([sectionTitle]·[pagedHeader] 의 아래 여백) */
        private const val TITLE_LINE_GAP_DP = 8
        /** 그때 함께 읽는 책 제목 위 여백([BIG] 28dp → 이것, [BIG_TIGHT] 와 같다) */
        /** 구역 제목 위 가장 작은 여백(키운 글자가 이보다 더 먹으면 함께 읽는 책 제목을 그리지 않는다, [titleTooTall]). 맨 앞 책 표지 그림자(4.5dp)를 넘어 띄운다 */
        private const val SECTION_GAP_MIN_DP = 12

    }
}

package com.woody.pebbledesk.readers

import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import com.woody.pebbledesk.BookLookup
import com.woody.pebbledesk.BookRecorder
import com.woody.pebbledesk.OpenSteps
import com.woody.pebbledesk.ReadingLog
import com.woody.pebbledesk.Seen
import com.woody.pebbledesk.ShelfBook
import com.woody.pebbledesk.Storage
import com.woody.pebbledesk.Target
import com.woody.pebbledesk.WatchCore
import com.woody.pebbledesk.WatchLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import java.io.ByteArrayOutputStream
import java.io.IOException

/** 네이버 웹툰(2.50.0)·WEBTOON(26.122.1). 글자·자리는 에뮬(1072×1456) 화면 덤프 그대로(2026-12-30) */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [KakaoPageTest.Nodes::class])
class WebtoonAppsTest {
    private val app: Context get() = RuntimeEnvironment.getApplication()
    private fun zw(s: String) = s.toList().joinToString("\u200B")

    private fun node(pkg: String, id: String?, text: String?, l: Int, t: Int, r: Int, b: Int, vararg kids: AccessibilityNodeInfo, desc: String? = null, cls: String? = null) =
        AccessibilityNodeInfo.obtain().apply {
            className = cls ?: if (text != null) "android.widget.TextView" else "android.view.ViewGroup"
            setBoundsInScreen(Rect(l, t, r, b))
            id?.let { viewIdResourceName = "$pkg:id/$it" }
            text?.let { this.text = it }
            desc?.let { contentDescription = it }
            isVisibleToUser = true
            kids.forEach { shadowOf(this).addChild(it) }
        }

    private fun AccessibilityNodeInfo.window(id: Int) = apply { ReflectionHelpers.setField(this, "mWindowId", id) }

    private fun AccessibilityNodeInfo.keyed(key: Long) = apply {
        AccessibilityNodeInfo::class.java.getDeclaredField("mSourceNodeId").apply { isAccessible = true }.setLong(this@keyed, key)
    }

    private fun seal(n: AccessibilityNodeInfo): AccessibilityNodeInfo {
        for (i in 0 until n.childCount) seal(n.getChild(i))
        AccessibilityNodeInfo::class.java.getMethod("setSealed", Boolean::class.javaPrimitiveType).invoke(n, true)
        return n
    }

    private val kr = NaverWebtoon.pkg
    private val gl = Webtoon.pkg
    private val krDetail = "com.naver.webtoon.title.TitleHomeActivity"
    private val krMy = "com.naver.webtoon.my.MyActivity"
    private val krViewer = "com.naver.webtoon.viewer.ViewerActivity"
    private val glDetail = "com.naver.linewebtoon.episode.list.OriginalTitleHomeActivity"
    private val glMain = "com.naver.linewebtoon.main.MainActivity"
    private val glViewer = "com.naver.linewebtoon.episode.viewer.WebtoonViewerActivity"
    private val glComment = "com.naver.linewebtoon.feature.comment.impl.viewer.CommentViewerActivity"

    private fun krPage(title: String, artist: String) = node(kr, null, null, 0, 0, 1072, 1456,
        node(kr, "artist", artist, 86, 23, 318, 72),
        node(kr, "text_episodelist_appbar_title", zw(title), 101, 64, 783, 110),
        // 관련 작품 칸도 title·thumbnail 이다
        node(kr, "title", "나 혼자만 레벨업", 86, 900, 400, 940),
    )

    private fun krRecent(title: String, window: Int = -1) = seal(node(kr, null, null, 0, 0, 1072, 1456,
        node(kr, "recycler_view", null, 0, 300, 1072, 1366,
            node(kr, "parent_layout", null, 0, 300, 1072, 437,
                node(kr, "thumbnail", null, 0, 300, 169, 437),
                node(kr, "recent_webtoon_title", title, 193, 330, 400, 370),
                node(kr, "recent_webtoon_continue", null, 900, 320, 1040, 420, node(kr, "recent_webtoon_continue_count", "1화", 910, 380, 1030, 410), desc = "이어보기, 1화").keyed(77L),
            ), cls = "androidx.recyclerview.widget.RecyclerView"),
    ).window(window))

    private fun glPage(title: String?, author: String = "SIU", window: Int = -1, posterBottom: Int = 656) = node(gl, null, null, 0, 0, 1072, 1456,
        *(if (title == null) emptyArray() else arrayOf(node(gl, "fragment_container", null, 0, 150, 1072, 1000,
            node(gl, "poster_thumbnail", null, 341, 150, 731, posterBottom),
            node(gl, "title_text", title, 86, 700, 986, 760),
            node(gl, "author_name", author, 86, 772, 986, 802),
        ))),
        node(gl, "title", "Episodes", 86, 150, 223, 218),
    ).window(window)

    private fun krBest(collapsed: Boolean) = node(kr, null, null, 0, 0, 1072, 1456,
        node(kr, "screen_container", null, 0, 45, 1072, 1366,
            node(kr, null, "48화. 천장에서 내리는 물방울", 193, 496, 555, 540),
            *(if (collapsed) arrayOf(
                node(kr, null, zw("인생 집을 만나다!"), 28, 140, 997, 180),
                node(kr, null, zw("우리는 북한산 밑에 집을 지었다"), 75, 64, 465, 109),
            ) else arrayOf(
                node(kr, null, zw("우리는 북한산 밑에 집을 지었다"), 266, 136, 666, 182),
                node(kr, null, null, 266, 175, 332, 217, desc = "노마리, 작가 홈 운영 중"),
                node(kr, null, "베스트도전", 354, 175, 463, 217),
                node(kr, null, zw("육아 휴직 중에"), 28, 325, 997, 397),
            )),
            node(kr, null, null, 29, 70, 46, 104, desc = "뒤로가기"),
            node(kr, null, null, 781, 45, 904, 128, desc = "관심, 해제됨"),
        ),
        node(kr, "view_gnb", null, 0, 1366, 1072, 1456, node(kr, null, null, 429, 1366, 643, 1456, desc = "베스트도전")),
    )

    @Test fun `네이버 웹툰 상세는 폭 없는 공백을 뺀 제목과 작가`() {
        val c = NaverWebtoon.detail(krPage("화산귀환", "LICO   / ARCHE / 비가"))!!
        assertEquals("화산귀환" to "LICO, ARCHE, 비가", c.title to c.author)
        assertNull(c.thumb)
        assertNull(NaverWebtoon.detail(krRecent("화산귀환")))
    }

    @Test fun `베스트도전 상세는 머리가 밀려도 제목`() {
        val full = NaverWebtoon.detail(krBest(collapsed = false))!!
        assertEquals("우리는 북한산 밑에 집을 지었다" to "노마리", full.title to full.author)
        val bar = NaverWebtoon.detail(krBest(collapsed = true))!!
        assertEquals("우리는 북한산 밑에 집을 지었다" to "", bar.title to bar.author)
    }

    @Test fun `메뉴의 화 이름만 읽는다`() {
        val a = node(kr, null, null, 0, 0, 1072, 1456, node(kr, "textview_title", "1화", 101, 64, 300, 110))
        val v = NaverWebtoon.readViewer(AppWindows(a, listOf(a)))
        assertEquals(null to "1화", v.title to v.chapter)
        val b = node(gl, null, null, 0, 0, 1072, 1456, node(gl, "toolbar_container", null, 0, 0, 1072, 221,
            node(gl, "toolbar", null, 0, 45, 1072, 150, node(gl, null, "[Season 1] Ep. 0", 105, 71, 348, 124)),
            node(gl, "toolbar_info_text", "Self-published on CANVAS.", 0, 150, 1072, 221)))
        val w = Webtoon.readViewer(AppWindows(b, listOf(b)))
        assertEquals(null to "[Season 1] Ep. 0", w.title to w.chapter)
    }

    @Test fun `WEBTOON 상세와 표지 자리`() {
        val c = Webtoon.detail(glPage("Tower of God"))!!
        assertEquals("Tower of God" to "SIU", c.title to c.author)
        assertEquals(Rect(341, 150, 731, 656), c.thumb)
        assertEquals("s0s2", Webtoon.detail(glPage("The Little Trashmaid", "s0s2 icon"))!!.author)
        // 위로 밀려 잘린 표지는 자르지 않는다
        assertNull(Webtoon.detail(glPage("Tower of God", posterBottom = 560))!!.thumb)
        assertTrue(Webtoon.wholePoster(Rect(388, 150, 684, 446), canvas = true))
        assertFalse(Webtoon.wholePoster(Rect(388, 150, 684, 400), canvas = true))
        assertFalse(Webtoon.wholePoster(Rect(388, 150, 684, 446), canvas = false))
        assertNull(Webtoon.detail(glPage(null)))
    }

    @Test fun `밀린 상세는 같은 창에서 본 작품`() {
        val pages = DetailPages(Webtoon::detail)
        assertEquals("Tower of God", pages.of(glPage("Tower of God", window = 3))!!.title)
        assertEquals("Noblesse", pages.of(glPage("Noblesse", window = 4))!!.title)
        val back = pages.of(glPage(null, window = 3))!!
        assertEquals("Tower of God", back.title)
        assertNull(back.thumb)
        assertNull(pages.of(glPage(null, window = 5)))
        // 창 번호를 모르는 화면(-1)끼리는 같은 창인지 알 수 없어 기억하지 않는다
        assertEquals("unOrdinary", pages.of(glPage("unOrdinary"))!!.title)
        assertNull(pages.of(glPage(null)))
    }

    private val search = """{"searchWebtoonResult":{"searchViewList":[
        {"titleId":769209,"titleName":"화산귀환","webtoonLevelCode":"WEBTOON","displayAuthor":"ARCHE, LICO / 비가","thumbnailUrl":"https://x/a.jpg"},
        {"titleId":1,"titleName":"화산귀환 외전","webtoonLevelCode":"WEBTOON","displayAuthor":"ARCHE","thumbnailUrl":"https://x/b.jpg"}]},
        "searchBestChallengeResult":{"searchViewList":[
        {"titleId":847897,"titleName":"우리는 북한산 밑에 집을 지었다","webtoonLevelCode":"BEST_CHALLENGE","displayAuthor":"노마****","thumbnailUrl":"https://x/c.jpg"},
        {"titleId":2,"titleName":"화산귀환","webtoonLevelCode":"BEST_CHALLENGE","displayAuthor":"다른****","thumbnailUrl":"https://x/d.jpg"}]}}"""

    @Test fun `검색에서 제목과 작가가 같은 작품`() {
        val a = NaverWebtoon.find(search, "화산귀환", "LICO, ARCHE, 비가")!!
        assertEquals(listOf("WEBTOON/769209", "https://x/a.jpg", "ARCHE, LICO, 비가"), listOf(a.saved, a.cover, a.author))
        // 같은 제목이 둘인데 작가를 모르면 정하지 않는다
        assertNull(NaverWebtoon.find(search, "화산귀환", ""))
        assertNull(NaverWebtoon.find(search, "화산귀환", "모르는 사람"))
        val b = NaverWebtoon.find(search, "우리는 북한산 밑에 집을 지었다", "노마리")!!
        assertEquals("BEST_CHALLENGE/847897" to "", b.saved to b.author)
    }

    @Test fun `홈에서 열기`() {
        val book = ShelfBook("b-1", "화산귀환", "", null, 0)
        fun link(a: ReaderApp) = (a.open(HomeContext(app, ComponentName(a.pkg, "x")), book) as OpenResult.Start).intent.data.toString()
        assertEquals("webtoonkr://my/recentWebtoon", link(NaverWebtoon))
        val prefs = Storage.of(app).getSharedPreferences(WatchCore.WATCH_PREFS, Context.MODE_PRIVATE)
        prefs.edit().putString(NaverWebtoon.titlePref("b-1"), "WEBTOON/769209").commit()
        assertEquals("webtoonkr://contentList?version=3&titleId=769209&league=WEBTOON", link(NaverWebtoon))
        prefs.edit().putString(NaverWebtoon.titlePref("b-1"), "").commit()
        assertEquals("webtoonkr://my/recentWebtoon", link(NaverWebtoon))
        assertEquals("linewebtoon://main/my", link(Webtoon))
    }

    @Test fun `댓글과 영상 화면은 읽는 화면이 아니다`() {
        assertTrue(ReadingLog.isReaderScreen(app, gl, glViewer))
        assertTrue(ReadingLog.isReaderScreen(app, kr, krViewer))
        assertFalse(ReadingLog.isReaderScreen(app, gl, glComment))
        assertFalse(ReadingLog.isReaderScreen(app, gl, "com.naver.linewebtoon.feature.videoviewer.impl.VideoViewerActivity"))
        // 다른 앱의 규칙은 그대로
        assertTrue(ReadingLog.isReaderScreen(app, "kr.co.aladin.ebook", "kr.co.aladin.ebook.ViewerActivity"))
    }

    private inner class Ctx(override val app: ReaderApp, first: String?) : AppContext {
        var t = 1_000_000L
        val lines = mutableListOf<String>()
        val authors = mutableListOf<String>()
        val covers = mutableListOf<String>()
        /** 뒤에서 도는 일(검색)의 끝. 시험이 결과를 준다 */
        val jobs = mutableListOf<(Result<Any?>) -> Unit>()
        /** 책 목록에 있는 그 책([BookLookup.get]) */
        var listed: ShelfBook? = null
        var hasCover = true
        var rootNow: AccessibilityNodeInfo? = null
        override val context: Context = RuntimeEnvironment.getApplication()
        override val recorder: BookRecorder = object : FakeRecorder(pendingTitles = true, openedTitle = { lines.lastOrNull() }) {
            override fun status(bookId: String, progress: Int, due: Long, author: String, chapter: String) { authors += author }
            override fun cover(bookId: String, jpeg: ByteArray) { covers += bookId }
            override val lookup: BookLookup = object : BookLookup by FakeRecorder().lookup {
                override fun get(id: String) = listed
                override fun hasCover(id: String) = this@Ctx.hasCover
            }
        }
        override fun opened(seen: Seen, at: Long?, target: Target, coverKey: String?, steps: OpenSteps?): ShelfBook {
            unknownOpenAt = null
            lines += seen.title
            return ShelfBook("id-${seen.title}", seen.title, seen.author, null, 0)
        }
        override fun unknown(at: Long) { lines += "" }
        override var unknownOpenAt: Long? = null
        override val now: Long get() = t
        override var screen: String? = first
        override var viewerOpenedAt: Long? = null
        override var lastTransition: Long = 0
        override val lastOpenedAt: Long? = null
        override val root: AccessibilityNodeInfo? get() = rootNow
        override fun windows() = AppWindows(rootNow, listOfNotNull(rootNow))
        override val prefs: SharedPreferences get() = context.getSharedPreferences("webtoon_test", Context.MODE_PRIVATE)
        override fun log(kind: WatchLog.Kind, arg: String, detail: String) {}
        override fun noWindow() {}
        override val canShoot = false
        override fun capture(spots: List<CoverSpot>, retry: Boolean) {}
        override fun viewerAgain(ms: Long) {}
        override fun viewerRetry() = false
        override fun <T> inBackground(work: () -> T, done: (Result<T>) -> Unit) {
            @Suppress("UNCHECKED_CAST")
            jobs += { done(it as Result<T>) }
        }

        val adapter = app.newAdapter()

        fun go(name: String, page: AccessibilityNodeInfo) {
            t += 1_000
            val from = screen
            screen = name
            lastTransition = t
            rootNow = page
            adapter.onScreen(this, name, from, again = from == name, byWindow = true)
            if (name in app.shelves) adapter.onShelfLive(this, force = true)
        }
    }

    private fun blank(pkg: String) = node(pkg, null, null, 0, 0, 1072, 1456)

    @Test fun `상세에서 연 작품이고 다음 화와 댓글에서 돌아온 것도 그 작품`() {
        val c = Ctx(Webtoon, glMain).apply { lines += "Noblesse" }
        c.go(glDetail, glPage("Tower of God", window = 3))
        c.go(glViewer, blank(gl))
        assertEquals(listOf("Noblesse", "Tower of God"), c.lines)
        c.go(glComment, blank(gl))
        c.t += 60_000
        c.go(glViewer, blank(gl))
        assertEquals(listOf("Noblesse", "Tower of God"), c.lines)
        // 밀린 채인 상세로 돌아와 다른 화를 열어도
        c.go(glDetail, glPage(null, window = 3))
        c.go(glViewer, blank(gl))
        assertEquals("Tower of God", c.lines.last())
    }

    @Test fun `제목을 못 읽은 다른 상세에서 열면 앞 상세의 작품이 아니라 책 모름`() {
        val bar = { node(gl, null, null, 0, 0, 1072, 1456, node(gl, "toolbar", null, 0, 45, 1072, 150)).window(4) }
        val c = Ctx(Webtoon, glMain)
        c.go(glDetail, glPage("Tower of God", window = 3))
        repeat(5) { c.go(glDetail, bar()) }
        c.go(glViewer, blank(gl))
        assertEquals("", c.lines.last())
        // 위에 안내 창이 오래 떠 있던 것이면 그 상세의 작품
        c.go(glDetail, glPage("Tower of God", window = 3))
        repeat(5) { c.go(glDetail, blank(gl)) }
        c.go(glViewer, blank(gl))
        assertEquals("Tower of God", c.lines.last())
    }

    @Test fun `상세도 누른 칸도 없이 열리면 책 모름`() {
        for ((a, shelf, viewer) in listOf(Triple(Webtoon, glMain, glViewer), Triple(NaverWebtoon, krMy, krViewer), Triple(Webtoon, null, glViewer),
            Triple(Webtoon, "com.naver.linewebtoon.splash.SplashActivity", glViewer), Triple(NaverWebtoon, "com.naver.webtoon.SchemeActivity", krViewer))) {
            val c = Ctx(a, shelf).apply { lines += "앞서 읽던 작품" }
            c.go(viewer, blank(a.pkg))
            assertEquals("", c.lines.last())
        }
    }

    @Test fun `최근 본의 이어보기는 누른 칸의 작품`() {
        val c = Ctx(NaverWebtoon, "com.naver.webtoon.main.MainActivity")
        val page = krRecent("화산귀환")
        c.go(krMy, page)
        // 누르자마자 창이 넘어가 창에서도 부모로도 칸을 찾지 못한다(단추 자리만 남는다)
        val button = seal(node(kr, "recent_webtoon_continue", null, 900, 320, 1040, 420, desc = "이어보기, 1화"))
        // 멈춘 서재에서 읽어 둔 칸에서 그 자리로
        c.adapter.onShelf(c)
        c.rootNow = null
        c.adapter.onClick(c, Click(button, listOf("이어보기, 1화")))
        c.go(krViewer, blank(kr))
        assertEquals("화산귀환", c.lines.last())
        // 서재가 멈추기 전이면 요소 번호로
        val early = Ctx(NaverWebtoon, "com.naver.webtoon.main.MainActivity")
        early.go(krMy, page)
        early.rootNow = null
        early.adapter.onClick(early, Click(button, listOf("이어보기, 1화"), key = 77L))
        early.go(krViewer, blank(kr))
        assertEquals("화산귀환", early.lines.last())
    }

    @Test fun `누른 요소를 못 얻어도 요소 번호로 그 칸의 작품`() {
        val c = Ctx(NaverWebtoon, "com.naver.webtoon.main.MainActivity")
        val page = krRecent("화산귀환")
        c.go(krMy, page)
        c.adapter.onClick(c, Click(null, listOf("이어보기, 1화"), key = 77L))
        c.go(krViewer, blank(kr))
        assertEquals("화산귀환", c.lines.last())
        // 모르는 번호면 책 모름
        c.go(krMy, page)
        c.adapter.onClick(c, Click(null, listOf("이어보기, 1화"), key = 78L))
        c.go(krViewer, blank(kr))
        assertEquals("", c.lines.last())
    }

    @Test fun `누른 요소를 알면 번호가 겹쳐도 그 번호의 칸으로 보지 않는다`() {
        val c = Ctx(NaverWebtoon, "com.naver.webtoon.main.MainActivity")
        c.go(krMy, krRecent("화산귀환"))
        val other = seal(node(kr, "recent_webtoon_ad", null, 0, 1000, 1072, 1100, desc = "광고"))
        c.adapter.onClick(c, Click(other, listOf("광고"), key = 77L))
        c.go(krViewer, blank(kr))
        assertEquals("", c.lines.last())
    }

    @Test fun `최근 본 칸 묶음만 칸으로 읽는다`() {
        fun cells(id: String) = NaverWebtoon.shelfCells(seal(node(kr, null, null, 0, 0, 1072, 1456, node(kr, null, null, 0, 300, 1072, 1366, node(kr, id, null, 0, 300, 1072, 437,
            node(kr, "thumbnail", null, 0, 300, 169, 437), node(kr, "recent_webtoon_title", "화산귀환", 193, 330, 400, 370)), cls = "androidx.recyclerview.widget.RecyclerView"))))
        assertEquals(listOf("화산귀환"), cells("parent_layout").map { it.title })
        assertEquals(emptyList<Cell>(), cells("recent_root"))
    }

    @Test fun `BOOX 가 얼린 앱은 링크 대신 앱을 연다`() {
        fun install(name: String) = PackageInfo().apply { packageName = name; applicationInfo = ApplicationInfo().apply { packageName = name } }
            .let { shadowOf(app.packageManager).installPackage(it) }
        val book = ShelfBook("b-2", "화산귀환", "", null, 0)
        fun open() = NaverWebtoon.open(HomeContext(app, ComponentName(kr, "x")), book)
        install("com.onyx")
        install(kr)
        assertTrue(open() is OpenResult.Start)
        app.packageManager.setApplicationEnabledSetting(kr, PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER, 0)
        assertEquals(OpenResult.Launch, open())
    }

    private val book = ShelfBook("b-3", "화산귀환", "", null, 0)
    private val pref = NaverWebtoon.titlePref("b-3")
    private val found get() = NaverWebtoon.find(search, "화산귀환", "LICO")
    private fun naver() = Ctx(NaverWebtoon, krViewer)
    private fun Ctx.saved() = prefs.getString(pref, null)

    @Test fun `작가를 모른 채 못 찾으면 작가를 안 뒤 다시 찾는다`() {
        val c = naver()
        c.adapter.afterOpened(c, book)
        c.jobs.single()(Result.success(null to null))
        assertNull(c.saved())
        // 작가를 모르는 동안은 다시 찾지 않는다
        c.adapter.afterOpened(c, book)
        assertEquals(1, c.jobs.size)
        // 상세에서 열면 작가는 책 목록에만 들어가 있다(넘겨받은 책은 채우기 전의 것)
        c.listed = book.copy(author = "LICO")
        c.adapter.afterOpened(c, book)
        assertEquals(2, c.jobs.size)
        c.jobs.last()(Result.success(found to null))
        assertEquals("WEBTOON/769209", c.saved())
        assertEquals(emptyList<String>(), c.authors)
        c.adapter.afterOpened(c, book)
        assertEquals(2, c.jobs.size)
    }

    @Test fun `작가를 아는데 검색에 없으면 다시 찾지 않는다`() {
        val c = naver().apply { listed = book.copy(author = "LICO") }
        c.adapter.afterOpened(c, book)
        c.jobs.single()(Result.success(null to null))
        assertEquals("", c.saved())
    }

    @Test fun `인터넷이 안 되면 다음에 열 때 다시 찾는다`() {
        val c = naver()
        c.adapter.afterOpened(c, book)
        c.jobs.single()(Result.failure(IOException()))
        assertNull(c.saved())
        c.adapter.afterOpened(c, book)
        assertEquals(2, c.jobs.size)
    }

    @Test fun `검색의 표지와 작가는 없을 때만 붙인다`() {
        for (had in listOf(true, false)) {
            val c = naver().apply { hasCover = had }
            c.prefs.edit().clear().commit()
            c.adapter.afterOpened(c, book)
            c.jobs.single()(Result.success(found to byteArrayOf(1)))
            assertEquals(if (had) emptyList() else listOf("b-3"), c.covers)
            assertEquals(listOf("ARCHE, LICO, 비가"), c.authors)
        }
    }

    @Test fun `세로로 긴 그림만 표지`() {
        fun png(w: Int, h: Int) = ByteArrayOutputStream().also { Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        assertTrue(NaverWebtoon.isCover(png(48, 62)))
        assertFalse(NaverWebtoon.isCover(png(62, 48)))
        assertFalse(NaverWebtoon.isCover("<html>".toByteArray()))
    }

    private val glCanvas = "com.naver.linewebtoon.episode.list.CanvasTitleHomeActivity"

    /** CANVAS 상세: 정사각 표지, 화면 묶음 이름이 다르다 */
    private fun canvasPage(title: String = "The Little Trashmaid", window: Int = -1) =
        node(gl, "activity_challenge_episode_list", null, 0, 0, 1072, 1456, node(gl, "fragment_container", null, 0, 150, 1072, 1000,
            node(gl, "poster_thumbnail", null, 388, 150, 684, 446),
            node(gl, "title_text", title, 86, 700, 986, 760),
            node(gl, "author_name", "s0s2 icon", 86, 772, 986, 802),
        )).window(window)

    private fun glRecent(title: String, window: Int = -1) = seal(node(gl, null, null, 0, 0, 1072, 1456,
        node(gl, "recycler_view", null, 0, 300, 1072, 1366,
            node(gl, null, null, 0, 300, 1072, 437,
                node(gl, "my_item_thumb", null, 0, 300, 137, 437),
                node(gl, "item_title", title, 193, 330, 400, 370),
                node(gl, "btn_continue", null, 900, 320, 1040, 420).keyed(88L),
            ), cls = "androidx.recyclerview.widget.RecyclerView"),
    ).window(window))

    @Test fun `CANVAS 상세는 정사각 표지까지`() {
        assertEquals(Rect(388, 150, 684, 446), Webtoon.detail(canvasPage())!!.thumb)
        assertTrue(Webtoon.usableCover(Rect(388, 150, 684, 446)))
        assertFalse(Webtoon.usableCover(Rect(388, 150, 684, 400)))
        // 작가가 없는 머리(추천 작품 칸)는 상세가 아니다
        assertNull(Webtoon.detail(node(gl, null, null, 0, 0, 1072, 1456, node(gl, "fragment_container", null, 0, 150, 1072, 1000,
            node(gl, "title_text", "Noblesse", 86, 700, 986, 760)))))
    }

    @Test fun `Recent 의 작은 그림은 표지가 아니고 Continue 는 누른 칸`() {
        val c = Ctx(Webtoon, glMain)
        val page = glRecent("Tower of God")
        assertEquals(listOf("Tower of God" to null), Webtoon.shelfCells(page).map { it.title to it.thumb })
        c.go(glMain, page)
        c.adapter.onClick(c, Click(null, emptyList(), key = 88L))
        c.go(glViewer, blank(gl))
        assertEquals("Tower of God", c.lines.last())
    }

    @Test fun `상세마다 안내 창이 오래 떠 있다 열려도 그 작품`() {
        val saved = "com.naver.webtoon.my.tempsave.episode.TempSaveEpisodeListActivity"
        val best = "com.naver.webtoon.bestchallengetitle.BestChallengeEpisodeActivity"
        val savedPage = node(kr, null, null, 0, 0, 1072, 1456, node(kr, "textview_tempsaveepisodelist_toolbartitle", zw("화산귀환"), 101, 64, 783, 110))
        val glCanvasViewer = "com.naver.linewebtoon.episode.viewer.CanvasViewerActivity"
        fun check(a: ReaderApp, detail: String, viewer: String, page: AccessibilityNodeInfo, title: String) {
            assertTrue(a.isViewer(app, viewer))
            val c = Ctx(a, null).apply { lines += "앞서 읽던 작품" }
            c.go(detail, page)
            repeat(5) { c.go(detail, blank(a.pkg)) }
            c.go(viewer, blank(a.pkg))
            assertEquals(title, c.lines.last())
        }
        check(Webtoon, glCanvas, glCanvasViewer, canvasPage(window = 3), "The Little Trashmaid")
        check(NaverWebtoon, krDetail, krViewer, krPage("화산귀환", "LICO").window(3), "화산귀환")
        check(NaverWebtoon, saved, krViewer, savedPage.window(3), "화산귀환")
        check(NaverWebtoon, best, krViewer, krBest(collapsed = false).window(3), "우리는 북한산 밑에 집을 지었다")
    }

    @Test fun `도전만화 상세도 제목과 작가`() {
        val c = NaverWebtoon.detail(node(kr, null, null, 0, 0, 1072, 1456, node(kr, "screen_container", null, 0, 45, 1072, 1366,
            node(kr, null, zw("첫 만화"), 266, 136, 666, 182), node(kr, null, "새내기", 266, 175, 332, 217), node(kr, null, "도전만화", 354, 175, 463, 217))))!!
        assertEquals("첫 만화" to "새내기", c.title to c.author)
    }

    @Test fun `가려진 메뉴의 화 이름은 읽지 않는다`() {
        val a = node(kr, "textview_title", "1화", 101, 64, 300, 110).apply { isVisibleToUser = false }
        assertEquals("", NaverWebtoon.readViewer(AppWindows(a, listOf(a))).chapter)
        val b = node(gl, "toolbar", null, 0, 45, 1072, 150, node(gl, null, "Ep. 1", 105, 71, 348, 124)).apply { isVisibleToUser = false }
        assertEquals("", Webtoon.readViewer(AppWindows(b, listOf(b))).chapter)
    }

    @Test fun `이어보기 뒤에 서재의 다른 것을 누르면 앞 칸을 잊는다`() {
        fun check(a: ReaderApp, shelf: String, viewer: String, page: AccessibilityNodeInfo, key: Long) {
            val c = Ctx(a, shelf)
            c.go(shelf, page)
            c.adapter.onShelf(c)
            c.adapter.onClick(c, Click(null, emptyList(), key = key))
            c.adapter.onClick(c, Click(seal(node(a.pkg, "tab", null, 0, 1366, 200, 1456).window(5)), emptyList()))
            c.go(viewer, blank(a.pkg))
            assertEquals("", c.lines.last())
        }
        check(Webtoon, glMain, glViewer, glRecent("Tower of God", window = 5), 88L)
        check(NaverWebtoon, krMy, krViewer, krRecent("화산귀환", window = 5), 77L)
    }

    @Test fun `이어보기 단추는 서재가 멈출 때 다시 읽고 안 보여도 기억한다`() {
        val c = Ctx(NaverWebtoon, krMy)
        c.go(krMy, krRecent("나 혼자만 레벨업"))
        // 1초 안에 목록이 바뀌고 멈췄다
        c.rootNow = krRecent("화산귀환")
        c.adapter.onShelfLive(c, force = false)
        c.adapter.onShelf(c)
        // 누르자 창이 먼저 바뀌어 단추가 없다
        c.rootNow = blank(kr)
        c.adapter.onShelf(c)
        c.adapter.onClick(c, Click(null, emptyList(), key = 77L))
        c.go(krViewer, blank(kr))
        assertEquals("화산귀환", c.lines.last())
    }

    @Test fun `검색에서 도전만화도 보고 이상한 값은 버린다`() {
        fun one(id: Int = 5, name: String = "My Comic", league: String = "CHALLENGE", cover: String = "https://x/e.jpg") = NaverWebtoon.find(
            """{"searchChallengeResult":{"searchViewList":[{"titleId":$id,"titleName":"$name","webtoonLevelCode":"$league","displayAuthor":"새내기","thumbnailUrl":"$cover"}]}}""",
            "mycomic", "새내기")
        assertEquals("CHALLENGE/5" to "https://x/e.jpg", one()?.let { it.saved to it.cover })
        assertEquals("", one(cover = "http://x/e.jpg")?.cover)
        assertNull(one(id = 0))
        assertNull(one(league = "a&b=c"))
        assertNull(one(league = ""))
    }
}

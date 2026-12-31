package com.woody.pebbledesk.readers

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import com.woody.pebbledesk.BookRecorder
import com.woody.pebbledesk.OpenSteps
import com.woody.pebbledesk.Seen
import com.woody.pebbledesk.ShelfBook
import com.woody.pebbledesk.Target
import com.woody.pebbledesk.WatchLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAccessibilityNodeInfo
import org.robolectric.annotation.RealObject
import org.robolectric.annotation.Implements
import org.robolectric.annotation.Implementation
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Hoopla 5.1.1(2026-12-29 에뮬의 요소 이름·자리): 빌린 책 줄·홈 칸·상세·쪽 읽기와, 무엇으로 편 책을 정하는지([HooplaReader]) */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [HooplaTest.Nodes::class])
class HooplaTest {
    /** Robolectric 에는 요소 이름으로 찾기가 없어 안드로이드처럼 나무를 훑어 찾는다 */
    @Implements(AccessibilityNodeInfo::class)
    class Nodes : ShadowAccessibilityNodeInfo() {
        @RealObject lateinit var node: AccessibilityNodeInfo
        @Implementation
        protected fun findAccessibilityNodeInfosByViewId(id: String): List<AccessibilityNodeInfo> = ArrayList<AccessibilityNodeInfo>().apply {
            fun walk(n: AccessibilityNodeInfo) {
                if (n.viewIdResourceName == id) add(n)
                for (i in 0 until n.childCount) n.getChild(i)?.let(::walk)
            }
            walk(node)
        }
    }

    private val shelf = Hoopla.shelves.single()
    private val viewer = Hoopla.viewers.single()

    private fun node(id: String?, text: String? = null, desc: String? = null, cls: String = "android.view.View", at: Rect = Rect(0, 0, 1072, 1456), vararg kids: AccessibilityNodeInfo) =
        AccessibilityNodeInfo.obtain().apply {
            className = cls
            setBoundsInScreen(at)
            id?.let { viewIdResourceName = it }
            text?.let { this.text = it }
            desc?.let { contentDescription = it }
            kids.forEach { shadowOf(this).addChild(it) }
        }

    private fun row(i: Int, title: String, author: String, due: String, button: String? = "Read") = node("myhoopla_borrowed_row_$i", kids = arrayOf(
        node(null, desc = "$due, $title, $author"),
        node("cover_art", at = Rect(45, 484, 240, 777), kids = listOfNotNull(button?.let { node("progress_bar", desc = it) }).toTypedArray()),
        node("action_text", due), node("title", title), node("subtitle", author)))

    private fun returned(title: String) = node("myhoopla_returned_row_0", kids = arrayOf(node("cover_art"), node("action_text", "Returned Dec 24"), node("title", title), node("subtitle", "A")))

    private fun card(title: String, reads: Boolean) = node("thumbnail", kids = arrayOf(
        node(if (reads) "card_play_button_12426099" else "cover", kids = if (reads) arrayOf(node(null, desc = "Read")) else emptyArray()), node("kind_label", "eBook"), node("title", title)))

    private fun screen(vararg kids: AccessibilityNodeInfo) = node(null, kids = kids)

    private fun detail(title: String, vararg lending: String, kind: String = "eBook") = screen(node(null, kind), node(null, desc = title, cls = "android.widget.ImageView", at = Rect(338, 234, 735, 819)),
        node("title_detail_title", title), node(null, "Transportation, Culture, & Resistance"), node("artist_link_button", "Adonia E. Lugo, PhD"),
        node("lending_message", kids = lending.map { node(null, it) }.toTypedArray()), node("action_button"))

    private inner class Ctx(var t: Long = 1_000_000L) : AppContext {
        val lines = mutableListOf<Pair<Long, String>>()
        val seen = mutableListOf<Seen>()
        var rootNow: AccessibilityNodeInfo? = null
        override val context: Context = RuntimeEnvironment.getApplication()
        override val app: ReaderApp get() = Hoopla
        override val recorder: BookRecorder = FakeRecorder(pendingTitles = true, covers = true, openedTitle = { lines.lastOrNull()?.second })
        override fun opened(seen: Seen, at: Long?, target: Target, coverKey: String?, steps: OpenSteps?): ShelfBook {
            lines += (at ?: t) to seen.title
            this.seen += seen
            return ShelfBook("id-${seen.title}", seen.title, "", null, 0)
        }
        override fun unknown(at: Long) { lines += at to "" }
        override var unknownOpenAt: Long? = null
        override val now: Long get() = t
        override var screen: String? = shelf
        override var viewerOpenedAt: Long? = null
        override var lastTransition: Long = 0
        override val lastOpenedAt: Long? = null
        override val root: AccessibilityNodeInfo? get() = rootNow
        override fun windows() = AppWindows(rootNow, listOfNotNull(rootNow))
        override val prefs: SharedPreferences get() = context.getSharedPreferences("hoopla_test", Context.MODE_PRIVATE)
        override fun log(kind: WatchLog.Kind, arg: String, detail: String) {}
        override fun noWindow() {}
        override val canShoot = false
        override fun capture(spots: List<CoverSpot>, retry: Boolean) {}
        override fun viewerAgain(ms: Long) {}
        override fun viewerRetry() = false
        override fun <T> inBackground(work: () -> T, done: (Result<T>) -> Unit) = done(runCatching(work))
    }

    private fun Ctx.show(a: ReaderAdapter, root: AccessibilityNodeInfo) { t += 2_000; rootNow = root; a.onShelfLive(this, force = false) }
    private fun Ctx.open(a: ReaderAdapter) { t += 500; screen = viewer; a.onScreen(this, viewer, shelf, again = false, byWindow = true) }

    @Test fun `빌린 책 줄은 읽기 단추가 있는 것만, 반납일까지`() {
        val cells = Hoopla.shelfCells(screen(row(0, "Bicycle/Race", "Adonia E. Lugo, PhD", "Returns in 4 days"), row(1, "A Movie", "B", "Returns in 2 days", "Play"), returned("Old")))
        assertEquals(listOf("Bicycle/Race"), cells.map { it.title })
        // 저자 자리는 권호일 수 있어 쓰지 않는다. 저자는 홈의 칸으로
        assertEquals("", cells[0].author)
        assertEquals(listOf("Dog Man" to "Dav Pilkey"), Hoopla.shelfCells(screen(comic("1", "Dog Man", "Dav Pilkey"), card("Christmas in Chicago", false))).map { it.title to it.author })
        assertEquals(LocalDate.now().toEpochDay() + 4, cells[0].due)
        assertNull(cells[0].thumb)
    }

    @Test fun `상세의 제목·저자·표지`() {
        val d = Hoopla.detail(detail("Bicycle/Race"))!!
        assertEquals("Bicycle/Race" to "Adonia E. Lugo, PhD", d.title to d.author)
        assertEquals(Rect(338, 234, 735, 819), d.thumb)
        assertNull(Hoopla.detail(screen(card("Bicycle/Race", true))))
    }

    @Test fun `상세의 반납일은 연도 없는 날짜를 기기 언어로`() {
        val today = LocalDate.of(2026, 12, 31)
        fun due(text: String, vararg tags: String = arrayOf("en-US")) = Hoopla.detailDueOf(text, today, tags.map(Locale::forLanguageTag)).let { if (it < 0) null else LocalDate.ofEpochDay(it).toString() }
        assertEquals("2027-01-02", due("Returns Jan 2"))
        assertEquals("2026-12-31", due("Returns Dec 31"))
        assertEquals("2027-01-21", due("Returns Jan 21"))
        for ((tag, form) in mapOf("es" to "Devoluciones %s", "fr" to "Retour le %s", "ms" to "Pemulangan %s", "ta" to "%s அன்று திருப்பித் தரப்படுகிறது", "zh-CN" to "归还时间：%s", "ko-KR" to "Returns %s", "ar" to "Returns %s")) {
            val shown = SimpleDateFormat("MMM d", Locale.forLanguageTag(tag)).format(SimpleDateFormat("yyyy-MM-dd", Locale.US).parse("2027-01-12")!!)
            assertEquals(tag, "2027-01-12", due(form.format(shown), tag))
        }
        // 첫 언어를 Hoopla 가 쓰지 않아 다음 언어로 적었다
        assertEquals("2027-01-02", due("Returns Jan 2", "ko-KR", "en-US"))
        for (t in listOf("Returns in 5 hours.", "Returns in 1 minute.", "Devolución en 5 horas.", "Retour dans 3 minutes.", "Pemulangan dalam 3 jam.", "3 மணிகளில் திருப்பித் தருகிறது.", "3 小时后归还.")) assertEquals(t, "2026-12-31", due(t))
        // 반납이 아닌 날짜, 지난 날
        for (t in listOf("Expected Jan 5", "Last borrowed Jan 5", "Borrowed", "Returning", "Returns Dec 30", "Returns")) assertNull(t, due(t))
    }

    @Test fun `상세를 보거나 거기서 열면 그 책의 반납일`() {
        val day = LocalDate.now().plusDays(2)
        val text = "Returns " + day.format(DateTimeFormatter.ofPattern("MMM d", Locale.US))
        val shown = detail("Bicycle/Race", "Borrowed", "•", text)
        assertEquals(day.toEpochDay(), Hoopla.detail(shown)!!.due)
        val cell = Hoopla.shelfCells(shown).single()
        assertEquals(Triple("Bicycle/Race", day.toEpochDay(), null), Triple(cell.title, cell.due, cell.thumb))
        val ctx = Ctx(); val a = Hoopla.newAdapter()
        ctx.show(a, shown); ctx.open(a)
        assertEquals(day.toEpochDay(), ctx.seen.single().due)
        // 빌리지 않은 책의 상세
        assertEquals(-1L, Hoopla.detail(detail("Bicycle/Race"))!!.due)
        assertEquals(emptyList<Cell>(), Hoopla.shelfCells(detail("Bicycle/Race", "Expected Jan 5")))
        // 같은 제목의 오디오북 상세는 반납일도 표지도 읽지 않는다
        val audio = detail("Bicycle/Race", "Borrowed", "•", text, kind = "Audiobook")
        assertEquals(-1L to null, Hoopla.detail(audio)!!.let { it.due to it.thumb })
        assertEquals(emptyList<Cell>(), Hoopla.shelfCells(audio))
    }

    @Test fun `쪽을 진행률로`() {
        assertEquals(0, Hoopla.pagesOf("Page 1 of 197"))
        assertEquals(31, Hoopla.pagesOf("13 of 41"))
        assertEquals(100, Hoopla.pagesOf("Page 197 of 197"))
        assertNull(Hoopla.pagesOf("Last page in chapter"))
        assertNull(Hoopla.pagesOf("3 pages left in chapter"))
    }

    @Test fun `상세에서 연 책은 그 상세의 책`() {
        val ctx = Ctx(); val a = Hoopla.newAdapter()
        ctx.show(a, detail("Bicycle/Race"))
        ctx.open(a)
        assertEquals(listOf("Bicycle/Race"), ctx.lines.map { it.second })
        assertEquals("Adonia E. Lugo, PhD", ctx.seen.single().author)
    }

    /** 받아 두지 않은 책을 여는 동안의 화면: 표지와 닫기 단추뿐 */
    private fun loadingScreen() = screen(node(null, desc = "Close", cls = "android.widget.Button", at = Rect(30, 45, 135, 150)), node(null, at = Rect(0, 192, 1072, 1264)))

    /** 칸의 단추를 누름: 불러오는 화면이 덮이고 누른 칸이 내용 바뀜 알림을 보낸다 */
    private fun Ctx.tap(a: ReaderAdapter, vararg cells: AccessibilityNodeInfo) {
        t += 100
        a.onContent(this, { null }) { node(null, desc = "Close", cls = "android.widget.Button") }
        // 이때 창 뿌리는 아직 앞 화면이고, 느린 기기는 칸의 알림이 몇 초 늦다
        for (c in cells) { t += 3_000; a.onShelfLive(this, force = true); a.onContent(this, { null }) { c } }
        t += 1_000; rootNow = loadingScreen(); a.onShelfLive(this, force = false)
    }

    private val two get() = arrayOf(row(0, "Bicycle/Race", "L", "Returns in 4 days"), row(1, "Secret Wars", "1-9", "Returns in 21 days"))

    private fun opened(act: Ctx.(ReaderAdapter) -> Unit): List<String> = Ctx().also { val a = Hoopla.newAdapter(); it.act(a); it.open(a) }.lines.map { it.second }

    @Test fun `단추가 여럿이어도 알림을 보낸 칸의 책`() {
        val ctx = Ctx(); val a = Hoopla.newAdapter()
        ctx.show(a, screen(*two)); ctx.tap(a, two[1], two[1]); ctx.open(a)
        assertEquals("Secret Wars: 1-9", ctx.seen.single().title)
        assertTrue(ctx.seen.single().due > 0)
        assertEquals(listOf("Bicycle/Race"), opened { show(it, screen(*two)); tap(it, two[0]); repeat(20) { _ -> show(it, loadingScreen()) } })
        assertEquals(listOf("Dog Man"), opened { show(it, screen(card("Bicycle/Race", true))); tap(it, comic("1", "Dog Man", "Dav Pilkey")) })
        // 방금 닫은 다른 책의 상세보다 누른 칸이 먼저다
        assertEquals(listOf("Bicycle/Race"), opened { show(it, detail("Other")); show(it, screen(*two)); tap(it, two[0]) })
    }

    @Test fun `알림이 없으면 단추가 하나뿐이어도 짐작하지 않는다`() {
        assertEquals(listOf(""), opened { show(it, screen(two[0])); show(it, loadingScreen()) })
        // 목록을 미는 동안의 알림은 누른 것이 아니다
        assertEquals(listOf(""), opened { show(it, screen(*two)); it.onContent(this, { null }) { two[0] }; show(it, loadingScreen()) })
        // 불러오는 화면을 닫았으면 잊는다
        assertEquals(listOf(""), opened { show(it, screen(*two)); tap(it, two[0]); show(it, screen(*two)); tap(it) })
        assertEquals(listOf("Secret Wars: 1-9"), opened { show(it, screen(*two)); tap(it, two[0]); show(it, screen(*two)); tap(it, two[1]) })
        assertEquals(listOf("Other"), opened { show(it, screen(*two)); tap(it, two[0]); show(it, detail("Other")); tap(it) })
        // 알림의 요소를 못 읽었으면(기기가 멈칫함) 열다 그만둔 앞 책도, 방금 닫은 상세의 책도 아니다
        assertEquals(listOf(""), opened { show(it, screen(*two)); tap(it, two[0]); show(it, screen(*two)); it.onContent(this, { null }) { null }; show(it, loadingScreen()) })
        assertEquals(listOf(""), opened { show(it, detail("Other")); show(it, screen(*two)); it.onContent(this, { null }) { null }; show(it, loadingScreen()) })
        // 서로 다른 칸이 알림을 보냈거나 칸의 제목을 모르면 책 모름(앞서 본 상세의 책도 아니다)
        assertEquals(listOf(""), opened { show(it, screen(*two)); tap(it, two[0], two[1]) })
        assertEquals(listOf(""), opened { show(it, detail("Other")); show(it, screen(*two)); tap(it, comic("1", "Secret Wars")) })
    }

    @Test fun `읽는 화면이 뜨기 직전에 뒤의 목록이 잠깐 보여도 누른 칸의 책`() {
        // 느린 기기: 불러오는 화면이 걷히고 0.5초 뒤에 읽는 화면이 열린다
        assertEquals(listOf("Bicycle/Race"), opened { show(it, screen(*two)); tap(it, two[0]); show(it, screen(*two)) })
        // 누른 칸의 알림이 없었으면, 목록이 다시 보인 뒤에 온 칸의 알림을 누른 것으로 보지 않는다
        assertEquals(listOf(""), opened { show(it, screen(*two)); tap(it); show(it, screen(*two)); it.onContent(this, { null }) { two[1] } })
        // 그만두고 2초 넘게 지났으면 잊는다
        assertEquals(listOf(""), opened { show(it, screen(*two)); tap(it, two[0]); show(it, screen(*two)); t += 2_000 })
        assertEquals(listOf(""), opened { show(it, screen(*two)); tap(it, two[0]); show(it, screen(*two)); show(it, screen(*two)) })
        // 돌아온 뒤 알림을 못 읽은 채 다른 책을 여는 중이거나, 다른 칸의 알림이 왔거나, 상세로 들어갔으면 그 책이 아니다
        assertEquals(listOf(""), opened { show(it, screen(*two)); tap(it, two[0]); show(it, screen(*two)); t -= 800; show(it, loadingScreen()) })
        assertEquals(listOf(""), opened { show(it, screen(*two)); tap(it, two[0]); show(it, screen(*two)); it.onContent(this, { null }) { two[1] } })
        assertEquals(listOf("Other"), opened { show(it, screen(*two)); tap(it, two[0]); show(it, screen(*two)); show(it, detail("Other")) })
    }

    @Test fun `열다 그만두고 다른 책의 상세에서 열면 그 상세의 책`() {
        // 불러오는 화면을 읽지 못할 만큼 빨리 그만두었다. 상세로 넘어갈 때는 그 책의 칸도 알림을 보낸다
        fun Ctx.quick(a: ReaderAdapter) { show(a, screen(*two)); close(a); a.onContent(this, { null }) { two[0] } }
        assertEquals(listOf("Other"), opened { quick(it); show(it, detail("Other")) })
        assertEquals(listOf("Other"), opened { quick(it); it.onContent(this, { null }) { two[1] }; show(it, detail("Other")); close(it) })
        // 상세 아래의 빌린 책 칸을 누른 것은 그대로 그 칸의 책
        assertEquals(listOf("Bicycle/Race"), opened { show(it, detail("Other")); close(it); it.onContent(this, { null }) { card("Bicycle/Race", true) }; show(it, detail("Other")) })
    }

    /** 인터넷이 없을 때의 받은 책 목록(`Downloads`): 줄에 이름이 없고, 눌러도 줄이 알림을 보내지 않는다 */
    private fun downloads() = screen(node("offline_container", kids = arrayOf(node(null, kids = arrayOf(
        node("cover_art", kids = arrayOf(node("progress_bar", desc = "Read", cls = "android.widget.Button"))), node("action_text", "Returns in 21 days"), node("title", "Secret Wars"), node("subtitle", "Jonathan Hickman"))))))

    @Test fun `인터넷이 없을 때의 목록에서 연 책은 앞서 보거나 누른 책이 아니다`() {
        assertEquals(listOf(""), opened { show(it, downloads()) })
        assertEquals(listOf(""), opened { show(it, detail("Other")); show(it, downloads()); show(it, loadingScreen()) })
        assertEquals(listOf(""), opened { show(it, screen(*two)); tap(it, two[0]); show(it, downloads()) })
        assertEquals(listOf(""), opened { show(it, screen(*two)); close(it); it.onContent(this, { null }) { two[0] }; show(it, downloads()) })
    }

    @Test fun `권호 줄이 잘린 만화 칸도 번호를 본 적이 있으면 그 책`() {
        val ctx = Ctx(); val a = Hoopla.newAdapter()
        ctx.prefs.edit().clear().commit()
        ctx.show(a, screen(comic("12020846", "Secret Wars", "Issues 1-9")))
        ctx.show(a, screen(comic("12020846", "Secret Wars"), comic("7", "Secret Wars")))
        ctx.tap(a, comic("12020846", "Secret Wars")); ctx.open(a)
        assertEquals("Secret Wars: 1-9", ctx.seen.single().title)
        // 처음 보는 번호는 모른다
        assertEquals(listOf(""), opened { tap(it, comic("7", "Secret Wars")) })
    }

    @Test fun `언어마다의 글자`() {
        val day = LocalDate.now().toEpochDay()
        for (t in listOf("Returns in 4 days", "Devolución en 4 días", "Retour dans 4 jours", "Pemulangan dalam 4 hari", "4 நாள்களில் திருப்பித் தருகிறது", "4 天后归还")) assertEquals(t, day + 4, Hoopla.dueOf(t))
        for (t in listOf("Returns in 1 hour", "Devolución en 5 minutos", "Retour dans 3 heures", "Pemulangan dalam 3 jam", "3 小时后归还", "3 மணிநேரங்களில்")) assertEquals(t, day, Hoopla.dueOf(t))
        assertEquals(-1L, Hoopla.dueOf("Returned"))
        for (t in listOf("Issues 1-9", "Publicaciones 1-9", "Numéros 1-9", "Isu 1-9", "வெளியீடுகள் 1-9", "期次 1-9")) assertEquals(t, "1-9", Hoopla.issueOf(t))
        for (t in listOf("Page 143 of 285", "Página 143 de 285", "Page 143 sur 285", "Halaman 143 daripada 285", "第 143 页，共 285 页", "143 / 285")) assertEquals(t, 50, Hoopla.pagesOf(t))
        assertEquals(listOf("Bicycle/Race"), Hoopla.shelfCells(screen(row(0, "Bicycle/Race", "L", "Devolución en 4 días", "Leer"))).map { it.title })
    }

    @Test fun `받는 동안 불러오는 화면이 오래 떠 있어도 상세에서 연 책`() {
        val fromDetail = Ctx(); val b = Hoopla.newAdapter()
        fromDetail.show(b, detail("Bicycle/Race"))
        // 빈 화면을 한 번 읽은 뒤 한참 알림이 없다
        fromDetail.show(b, screen()); fromDetail.t += 10_000
        repeat(5) { fromDetail.show(b, loadingScreen()) }
        // 다 받고도 읽는 화면이 뜨기까지 빈 화면이 이어진다
        repeat(5) { fromDetail.show(b, screen()) }
        fromDetail.open(b)
        assertEquals(listOf("Bicycle/Race"), fromDetail.lines.map { it.second })

        // 상세를 닫고 읽기 단추가 둘인 목록에서 열었으면 상세의 책이 아니다
        val two = Ctx(); val c = Hoopla.newAdapter()
        two.show(c, detail("Not Borrowed"))
        two.show(c, screen(row(0, "Bicycle/Race", "L", "Returns in 4 days"), row(1, "Other", "M", "Returns in 5 days")))
        repeat(5) { two.show(c, loadingScreen()) }
        two.open(c)
        assertEquals(listOf(""), two.lines.map { it.second })
    }

    @Test fun `빌리기·지우기 창은 여는 중인 화면이 아니다`() {
        assertTrue(Hoopla.blank(loadingScreen()))
        assertEquals(false, Hoopla.blank(screen(node("modal_scrim", desc = "Close", cls = "android.widget.Button"), node(null, "Delete Download?"))))
        assertEquals(false, Hoopla.blank(detail("Bicycle/Race")))
    }

    @Test fun `불러오는 화면을 닫고 상세도 닫은 뒤 단추가 둘인 목록에서 열면 책 모름`() {
        val ctx = Ctx(); val a = Hoopla.newAdapter()
        ctx.show(a, detail("Bicycle/Race"))
        repeat(3) { ctx.show(a, loadingScreen()) }
        ctx.show(a, detail("Bicycle/Race"))
        repeat(3) { ctx.show(a, screen(row(0, "Bicycle/Race", "L", "Returns in 4 days"), row(1, "Other", "M", "Returns in 5 days"))) }
        ctx.open(a)
        assertEquals(listOf(""), ctx.lines.map { it.second })
    }

    @Test fun `그림책의 정사각 표지도 자른다, 위로 밀려 잘린 것은 빼고`() {
        fun cover(at: Rect) = Hoopla.detail(screen(node(null, "eBook"), node(null, desc = "Summer Games", cls = "android.widget.ImageView", at = at), node("title_detail_title", "Summer Games")))!!.thumb
        assertEquals(Rect(289, 234, 784, 729), cover(Rect(289, 234, 784, 729)))
        assertNull(cover(Rect(289, 0, 784, 450)))
    }

    private fun prefs() = com.woody.pebbledesk.Storage.of(RuntimeEnvironment.getApplication())
        .getSharedPreferences(com.woody.pebbledesk.WatchCore.WATCH_PREFS, Context.MODE_PRIVATE).also { it.edit().clear().commit() }

    private fun open(title: String, id: String = "b1", seen: String = "") = Hoopla.open(
        HomeContext(RuntimeEnvironment.getApplication(), android.content.ComponentName(Hoopla.pkg, shelf)), ShelfBook(id, title, "", null, 0, seenTitle = seen))

    private fun link(r: OpenResult) = (r as? OpenResult.Start)?.intent?.dataString

    @Test fun `홈의 빌린 책 칸에서 번호를 알아 두고 그 책의 상세를 연다`() {
        val prefs = prefs()
        assertEquals(OpenResult.Launch, open("Bicycle/Race"))
        val comic = node("thumbnail", kids = arrayOf(node("card_play_button_12020846", kids = arrayOf(node(null, desc = "Read"))), node("kind_label", "Comic"), node("title", "Secret Wars"), node(null, "Issues 1-9")))
        Hoopla.rememberNumbers(prefs, Hoopla.cells(screen(card("Bicycle/Race", true), comic, card("Christmas in Chicago", false), row(0, "Other", "L", "Returns in 4 days"))))
        assertEquals("https://www.hoopladigital.com/title/12426099", link(open("Bicycle/Race")))
        assertEquals("https://www.hoopladigital.com/title/12020846", link(open("Secret Wars: 1-9")))
        // 이름을 고친 책은 Hoopla 가 보여 준 제목으로, 다른 권·번호를 모르는 책은 앱만
        assertEquals("https://www.hoopladigital.com/title/12426099", link(open("자전거", seen = "Bicycle/Race")))
        for (t in listOf("Secret Wars: 10-12", "Secret Wars", "Christmas in Chicago", "Other")) assertEquals(t, OpenResult.Launch, open(t))
    }

    private fun comic(number: String, title: String, vararg under: String) = node("thumbnail", kids = arrayOf(
        node("card_play_button_$number", kids = arrayOf(node(null, desc = "Read"))), node("kind_label", "Comic"), node("title", title), *under.map { node(null, it) }.toTypedArray()))

    @Test fun `권호 없는 만화는 저자가 있고, 잘린 제목은 쓰지 않는다`() {
        val seen = readable(screen(comic("1", "Dog Man: A Sprinkle in Time", "Dav Pilkey"), comic("2", "Attack on Titan Vol. 1", "Hajime Isayama"),
            comic("3", "Reincarnated in a Mafia Dating Sim Vol. 1: A Yakuza Heiress Becomes the Top-Ranked Villain's Romant…", "Sora Goto")))
        assertEquals(listOf("Dog Man: A Sprinkle in Time" to "Dav Pilkey", "Attack on Titan Vol. 1" to "Hajime Isayama", "" to "Sora Goto"), seen.map { it.title to it.author })
        val d = Hoopla.detail(node("root", kids = arrayOf(node(null, "Comic"), node("title_detail_title", "Dog Man: A Sprinkle in Time"), node("artist_link_button", "Dav Pilkey"), node(null, "•"))))!!
        assertEquals("Dog Man: A Sprinkle in Time" to "Dav Pilkey", d.title to d.author)
    }

    @Test fun `제목이 같은 다른 책을 보면 번호를 쓰지 않는다`() {
        val prefs = prefs()
        fun see(number: String) = Hoopla.rememberNumbers(prefs, Hoopla.cells(screen(comic(number, "Okinawa", "Susumu Higa"))))
        see("1"); see("1")
        assertEquals("https://www.hoopladigital.com/title/1", link(open("Okinawa")))
        see("2"); see("1")
        assertEquals(OpenResult.Launch, open("Okinawa"))
    }

    @Test fun `종류나 아래 줄이 가려져 만화인지 모르는 칸은 제목을 쓰지 않는다`() {
        val covered = node("thumbnail", kids = arrayOf(node("card_play_button_12020846", kids = arrayOf(node(null, desc = "Read"))), node("title", "Secret Wars")))
        val line = node("myhoopla_borrowed_row_0", kids = arrayOf(node("progress_bar", desc = "Read"), node("action_text", "Returns in 21 days"), node("title", "Secret Wars")))
        assertEquals(listOf("", ""), readable(screen(covered, line)).map { it.title })
        val prefs = prefs()
        Hoopla.rememberNumbers(prefs, Hoopla.cells(screen(covered)))
        assertTrue(prefs.all.isEmpty())
    }

    @Test fun `고정 쪽 전자책 메뉴의 제목`() {
        assertEquals("Summer Games", Hoopla.fixedTitle(node("com.hoopladigital.android:id/secondary_title", "Summer Games", cls = "android.widget.TextView")))
        val restart = node("com.hoopladigital.android:id/restart", "RESTART", cls = "android.widget.Button")
        val back = node(null, desc = "Navigate up", cls = "android.widget.ImageButton")
        fun bar(vararg kids: AccessibilityNodeInfo) = node("com.hoopladigital.android:id/compat_toolbar", kids = arrayOf(node("com.hoopladigital.android:id/toolbar", kids = kids)))
        assertEquals("Summer Games", Hoopla.fixedTitle(bar(back, node(null, "Summer Games", cls = "android.widget.TextView"), restart)))
        // 세로 화면은 위 막대에 제목이 없다(아래 따로 있다)
        assertNull(Hoopla.fixedTitle(bar(back, restart)))
    }

    @Test fun `만화는 권호를 제목에 붙이고 저자로 읽지 않는다`() {
        val row = Hoopla.shelfCells(screen(row(1, "Secret Wars", "1-9", "Returns in 21 days"))).single()
        assertEquals("Secret Wars: 1-9" to "", row.title to row.author)
        val d = Hoopla.detail(screen(node(null, "Comic"), node(null, desc = "Secret Wars", cls = "android.widget.ImageView", at = Rect(346, 234, 726, 819)),
            node("title_detail_title", "Secret Wars"), node(null, "Issues 1-9"), node(null, "•"), node("action_button")))!!
        assertEquals("Secret Wars: 1-9" to "", d.title to d.author)
        assertEquals(Rect(346, 234, 726, 819), d.thumb)
        assertEquals("1", Hoopla.issueOf("Issue 1"))
        assertEquals("21-26", Hoopla.issueOf("Issues 21-26"))
        // 숫자만인 것은 My Hoopla 의 줄에서만 권호다(전자책의 부제 `1984` 는 아니다)
        assertEquals("1-9", Hoopla.issueOf("1-9", row = true))
        assertNull(Hoopla.issueOf("1984"))
        assertNull(Hoopla.issueOf("Dav Pilkey", row = true))
        assertNull(Hoopla.issueOf("Adonia E. Lugo, PhD"))
        assertNull(Hoopla.issueOf("4.4"))
        // 전자책의 부제가 `Issues …` 여도 권호로 붙이지 않는다
        val e = Hoopla.detail(screen(node(null, "eBook"), node("title_detail_title", "Ethics"), node(null, "Issues and Debates"), node("artist_link_button", "A. Author")))!!
        assertEquals("Ethics" to "A. Author", e.title to e.author)
    }

    @Test fun `만화의 쪽`() {
        assertEquals(50, Hoopla.pagesOf("143/285"))
        assertEquals(0, Hoopla.pagesOf("Comic page 1 of 285. Double tap to show or hide controls"))
    }

    private fun readable(root: AccessibilityNodeInfo) = Hoopla.cells(root).filter { it.reads }.map { it.cell }

    /** 요소 번호를 붙인다(실제로는 그 앱이 정한다) */
    private fun AccessibilityNodeInfo.keyed(key: Long) = apply {
        AccessibilityNodeInfo::class.java.getDeclaredField("mSourceNodeId").apply { isAccessible = true }.setLong(this@keyed, key)
    }

    private fun Ctx.close(a: ReaderAdapter) = a.onContent(this, { 99L }) { node(null, desc = "Close", cls = "android.widget.Button") }

    @Test fun `요소 번호는 정해진 것만`() {
        assertNull(nodeKey(node("thumbnail")))
        assertEquals(7L, nodeKey(node("thumbnail").keyed(7)))
    }

    @Test fun `알림의 요소를 못 얻어도 요소 번호로 앞서 본 칸을 찾는다`() {
        val a7 = two[0].keyed(7); val b8 = two[1].keyed(8)
        assertEquals(listOf("Secret Wars: 1-9"), opened { show(it, screen(a7, b8)); close(it); it.onContent(this, { 8L }) { null } })
        // 본 적 없는 번호는 모른다
        assertEquals(listOf(""), opened { show(it, screen(a7, b8)); close(it); it.onContent(this, { 9L }) { null } })
        // 불러오는 화면이 덮이기 전의 알림은 누른 것이 아니다
        assertEquals(listOf(""), opened { show(it, screen(a7, b8)); it.onContent(this, { 8L }) { null }; close(it) })
        // 번호가 가리키는 칸과 알림의 칸이 다르면, 요소를 못 얻은 칸과 얻은 칸이 다르면 책 모름
        assertEquals(listOf(""), opened { show(it, screen(a7, b8)); close(it); it.onContent(this, { 8L }) { a7 } })
        assertEquals(listOf(""), opened { show(it, screen(a7, b8)); close(it); it.onContent(this, { 8L }) { null }; it.onContent(this, { 7L }) { a7 } })
        // 읽고 돌아오면 앞의 번호를 쓰지 않는다(같은 줄에 다른 책이 올 수 있다)
        val ctx = Ctx(); val a = Hoopla.newAdapter()
        ctx.show(a, screen(a7, b8)); ctx.close(a); a.onContent(ctx, { 8L }) { null }; ctx.open(a)
        ctx.screen = shelf; ctx.close(a); a.onContent(ctx, { 8L }) { null }; ctx.open(a)
        assertEquals(listOf("Secret Wars: 1-9", ""), ctx.lines.map { it.second })
    }

    private fun shown(id: String, text: String? = null, desc: String? = null) = screen(node("${Hoopla.pkg}:id/$id", text, desc))

    private fun Ctx.read(a: ReaderAdapter, root: AccessibilityNodeInfo) { t += 700; rootNow = root; a.onViewer(this) }

    @Test fun `누른 책의 종류와 열린 읽는 화면이 다르면 연 때부터 책 모름`() {
        val comicPage = shown("comic_image", desc = "Comic page 1 of 285"); val bookPage = shown("reader_book_location", "Page 1 of 197")
        fun run(cell: AccessibilityNodeInfo, vararg pages: AccessibilityNodeInfo) = Ctx().also { val a = Hoopla.newAdapter(); it.prefs.edit().clear().commit()
            it.show(a, screen(cell)); it.tap(a, cell); it.open(a); val at = it.t; for (p in pages) it.read(a, p); assertTrue(it.lines.all { l -> l.first == at }) }.lines.map { it.second }
        assertEquals(listOf("Secret Wars: 1-9", ""), run(two[1], bookPage))
        assertEquals(listOf("Bicycle/Race", ""), run(card("Bicycle/Race", true), comicPage))
        assertEquals(listOf("Secret Wars: 1-9"), run(two[1], screen(), comicPage, bookPage))
        assertEquals(listOf("Bicycle/Race"), run(card("Bicycle/Race", true), bookPage))
        // 종류를 모르는 줄은 건너뛴다
        assertEquals(listOf("Bicycle/Race"), run(two[0], comicPage))
    }

    @Test fun `고정 쪽 전자책은 메뉴 제목의 책으로 연 때부터 바로잡는다`() {
        val menu = shown("secondary_title", "Summer Games")
        val ctx = Ctx(); val a = Hoopla.newAdapter()
        ctx.show(a, screen(*two)); ctx.tap(a, two[0]); ctx.open(a); val at = ctx.t
        ctx.read(a, menu); ctx.read(a, menu)
        assertEquals(listOf(at to "Bicycle/Race", at to "Summer Games"), ctx.lines)
        val right = Ctx(); val b = Hoopla.newAdapter(); val row = row(0, "Summer Games", "L", "Returns in 4 days")
        right.show(b, screen(row)); right.tap(b, row); right.open(b); right.read(b, menu)
        assertEquals(listOf("Summer Games"), right.lines.map { it.second })
    }

    @Test fun `My Hoopla 의 줄은 홈이나 상세에서 본 것만 저자·권호로`() {
        fun press(under: String, vararg before: AccessibilityNodeInfo): Pair<String, String> {
            val ctx = Ctx(); val a = Hoopla.newAdapter(); ctx.prefs.edit().clear().commit()
            for (b in before) ctx.show(a, b)
            val row = row(0, "Annuals", under, "Returns in 4 days")
            ctx.show(a, screen(row)); ctx.tap(a, row); ctx.open(a)
            return ctx.seen.single().let { it.title to it.author }
        }
        assertEquals("Annuals" to "", press("Annual 1"))
        assertEquals("Annuals: Annual 1" to "", press("Annual 1", screen(comic("5", "Annuals", "Issue Annual 1"))))
        assertEquals("Annuals" to "Dav Pilkey", press("Dav Pilkey", screen(comic("5", "Annuals", "Dav Pilkey"))))
        assertEquals("Annuals" to "Adonia E. Lugo, PhD", press("Adonia E. Lugo, PhD", detail("Annuals")))
        // 다른 책의 줄은 쓰지 않는다
        assertEquals("Annuals" to "", press("Annual 2", screen(comic("5", "Annuals", "Issue Annual 1"))))
    }

    @Test fun `닫기 단추의 알림도 못 읽었으면 더 엄하게`() {
        val a7 = two[0].keyed(7); val b8 = two[1].keyed(8)
        fun Ctx.lost(a: ReaderAdapter, key: Long) = a.onContent(this, { key }) { null }
        assertEquals(listOf("Secret Wars: 1-9"), opened { show(it, screen(a7, b8)); lost(it, 99); lost(it, 8); lost(it, 8) })
        assertEquals(listOf("Secret Wars: 1-9"), opened { show(it, screen(a7, b8)); lost(it, 99); it.onContent(this, { 8L }) { b8 } })
        // 목록을 미는 동안 다른 칸의 알림이 섞였다
        assertEquals(listOf(""), opened { show(it, screen(a7, b8)); lost(it, 99); lost(it, 7); lost(it, 98); lost(it, 8) })
        // 그 뒤 닫기 단추를 읽었으면 거기서 새로
        assertEquals(listOf("Secret Wars: 1-9"), opened { show(it, screen(a7, b8)); lost(it, 99); lost(it, 7); close(it); lost(it, 8) })
        // 처음 보는 요소의 알림이 없었거나, 오래됐거나, 읽기 단추가 없는 칸이면 모른다
        assertEquals(listOf(""), opened { show(it, screen(a7, b8)); lost(it, 8) })
        assertEquals(listOf(""), opened { show(it, screen(a7, b8)); lost(it, 99); lost(it, 8); t += 20_000 })
        assertEquals(listOf(""), opened { val c = card("Bicycle/Race", false).keyed(5); show(it, screen(c, a7)); lost(it, 99); lost(it, 5) })
        // 상세에서 연 책은 앞서 목록에서 온 알림이나 상세 아래 추천 칸의 알림으로 바뀌지 않는다
        assertEquals(listOf("Other"), opened { show(it, screen(a7, b8)); lost(it, 99); lost(it, 7); show(it, detail("Other")) })
        assertEquals(listOf("Other"), opened { show(it, screen(a7, b8)); show(it, detail("Other")); lost(it, 99); lost(it, 7) })
    }
}

package com.woody.pebbledesk.readers

import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.net.Uri
import android.view.accessibility.AccessibilityNodeInfo
import com.woody.pebbledesk.BookSearch
import com.woody.pebbledesk.ShelfBook
import java.net.URLEncoder

/**
 * 네이버 시리즈(`com.nhn.android.nbooks`, 웹소설 NOVEL·만화 COMIX. 로그인해야 쓸 수 있다. 26.112.0, 2026-12-01 갤럭시 A23 에서 확인).
 * 작품 하나를 책 한 권으로 보고 읽는 화(`1화`·단행본 `1권`)를 진행률 대신 둔다(Mihon·Wattpad 와 같다. 화의 %·쪽은 작품 진행률이 아니라 쓰지 않는다).
 * - 보관함 › 최근 본(`feature.main.MainActivity` 안, Compose 라 요소 이름이 없다): 칸 하나가 단추 둘이다. 왼쪽(표지·제목·작가, 누르면 작품 상세) 설명은
 *   `제목, 새 회차 업데이트, 매일10시무료 적용, 작가 차세나, 방금 본, 새 이야기 99+`, 오른쪽(누르면 바로 읽는 화면) 설명은 `이어보기 1화, 제목`([recentCells]).
 *   표지는 칸 왼쪽(칸 높이에 0.69 배 폭)이고 `매일10시무료` 시계 딱지가 겹치기도 한다. Compose 단추는 눌러도 누름 알림이 오지 않아(최근 본·상세 모두)
 *   누른 칸으로는 모르고, 상세는 1초마다 기억해 두고([DetailReader]) `이어보기` 로 바로 연 작품은 열 때 뜨는 메뉴의 제목으로 안다([NaverSeriesReader]).
 * - 보관함 › 다운로드(같은 화면, 옛 뷰): 작품 칸 제목 `textview_title`·표지 `imageview_home_list_item_thumbnail`. 누르면 그 작품의 받은 화 목록
 *   (`locker.storage.volume.ContentFileStorageActivity`, 위 막대 `toolbar_title` 이 작품 제목, 화 칸 `volume_title`)이라 그 화면 전체를 그 작품의 칸 하나로 본다.
 * - 작품 상세(`feature.contents.home.ContentsHomeActivity`, Compose): 머리 단추 설명이 `제목 노블 현판 차세나`·`나츠메 우인장 [단행본] 코믹스 드라마 YUKI MIDORIKAWA`
 *   (제목 · 종류 · 장르 한 낱말 · 작가) 이고 바로 뒤에 `총 182화` 글자([detail]). 화 칸·`이어보기`·`무료로 첫권보기` 로 읽는 화면을 연다.
 * - 읽는 화면: 웹소설 `feature.viewer.novel.activity.NovelViewerActivity`, 만화 `feature.viewer.comic.ui.viewer.ComicViewerActivity`. 둘 다 화면 캡처를 막고,
 *   가운데를 눌러 띄우는 메뉴 위 막대에 작품 제목 `viewer_title`·화 `viewer_display_volume`(`1화`·`1권`). 아래의 % (`text_seekbar_percent`)·쪽(`viewer_seekbar_percent`)은 그 화 안이다.
 *   매니페스트에 남은 옛 EPUB 뷰어(`old.com.nhn.android.nbooks.viewer.activities.PocketViewer…`)는 지금 앱에서 열리는 길을 찾지 못해 넣지 않았다.
 * 표지는 책이 들어오면 시리즈 공개 검색(`series.naver.com/search`, 로그인 없이 제목만 보낸다)에서 같은 종류(웹소설·만화)·같은 제목인 작품의 원본 표지를 받는다([NaverSeriesReader.afterOpened], [cover]).
 * 그 전·인터넷이 안 될 때는 최근 본·다운로드 칸에서 자른 것(딱지째)이다.
 * 원스토어 판(`시리즈 완전판`, [NaverSeriesOneStore])은 패키지만 다르다: 2026-12-05 원스토어 쪽에서 26.112.1 로 Play 판과 같은 판이라
 * 화면 이름(코드 이름공간 `com.naver.series`)은 같고 요소 이름의 앞만 그 패키지로 본다(Kotatsu Redo 와 같은 경우. 2026-12-05 갤럭시 A23 에서 작품 화면 → 이어보기로 확인).
 * 1.9.5 까지는 Play 판 패키지만 받아, 원스토어 판은 어느 길로 열어도 들어오지 않았다(iReader Neo 3 Ultra 사용자 제보).
 */
open class NaverSeriesApp(pkg: String) : ReaderApp(
    pkg = pkg, classPrefix = "com.naver.series",
    shelves = setOf(
        "com.naver.series.feature.main.MainActivity",
        "com.naver.series.feature.contents.home.ContentsHomeActivity",
        "com.naver.series.locker.storage.volume.ContentFileStorageActivity",
    ),
    viewers = setOf(NOVEL_VIEWER, COMIC_VIEWER),
    titles = listOf("textview_title"), thumbs = listOf("imageview_home_list_item_thumbnail"), authors = emptyList(), progress = null, due = null,
    viewerProgress = emptyList(), viewerTitle = "viewer_title", openOnViewer = true,
) {
    override fun newAdapter(): ReaderAdapter = NaverSeriesReader(this)

    /**
     * 홈에서 열기: 보관함 › 최근 본(`naverbooks://mylibrary/recent`, 26.112.0 매니페스트의 `naverbooks` 스킴). 읽던 작품을 한 번에 찾게.
     * BOOX 가 얼린 앱은 런처로 풀어야 해서 앱을 연다
     */
    override fun open(ctx: HomeContext, book: ShelfBook): OpenResult =
        if (ctx.frozen) OpenResult.Launch else OpenResult.Start(Intent(Intent.ACTION_VIEW, Uri.parse(RECENT_LINK)).setPackage(pkg))

    /** 서재 칸: 다운로드 탭(이름 있는 칸) + 받은 화 목록 화면(작품 하나) + 최근 본(Compose) */
    override fun shelfCells(root: AccessibilityNodeInfo): List<Cell> =
        super.shelfCells(root) + listOfNotNull(storageCell(root)) + recentCells(root)

    /** 최근 본 칸 오른쪽 단추의 설명 [desc] 에서 제목: `이어보기 1화, 제목` 이면 뒤, 아니면 null */
    internal fun recentTitle(desc: String): String? =
        CONTINUE.matchEntire(desc)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }

    /** 메뉴 위 막대의 작품 제목과 화(`1화`·`1권`). 화의 %·쪽은 작품 진행률이 아니라 -1 */
    override fun readViewer(windows: AppWindows): ViewerInfo {
        fun texts(id: String) = windows.all.flatMap { it.byId(pkg, id) }.mapNotNull { it.text?.let(::plain) }.filter { it.isNotEmpty() }.distinct()
        val title = texts(VIEWER_TITLE).singleOrNull()
        val chapter = texts(VIEWER_VOLUME).singleOrNull().orEmpty()
        return ViewerInfo(title, "", -1, chapter = chapter)
    }

    /** 받은 화 목록 화면: 위 막대의 작품 제목, 화 목록 전체가 그 칸(표지는 없다). 다른 화면이면 null */
    private fun storageCell(root: AccessibilityNodeInfo): Cell? {
        val list = root.byId(pkg, STORAGE_LIST).firstOrNull() ?: return null
        if (root.byId(pkg, STORAGE_VOLUME).isEmpty()) return null
        val title = root.byId(pkg, STORAGE_TITLE).firstNotNullOfOrNull { it.text?.let(::plain)?.takeIf { t -> t.isNotEmpty() } } ?: return null
        return Cell(title, "", -1, -1, null, list.bounds())
    }

    /** 보관함 최근 본 칸들: `이어보기` 단추마다 같은 줄에서 설명이 `제목, ` 으로 시작하는 단추가 칸의 왼쪽(표지·제목·작가) */
    internal fun recentCells(root: AccessibilityNodeInfo): List<Cell> {
        val described = ArrayList<Pair<String, Rect>>()
        fun walk(n: AccessibilityNodeInfo, depth: Int) {
            n.contentDescription?.let(::plain)?.takeIf { it.isNotEmpty() }?.let { described += it to n.bounds() }
            if (depth < DEEP_WALK_DEPTH) for (i in 0 until n.childCount) n.getChild(i)?.let { walk(it, depth + 1) }
        }
        walk(root, 0)
        return recentCells(described)
    }

    /** 설명과 자리들 [described] 에서 최근 본 칸들(화면 없이 시험) */
    internal fun recentCells(described: List<Pair<String, Rect>>): List<Cell> = described.mapNotNull { (desc, cont) ->
        val title = recentTitle(desc) ?: return@mapNotNull null
        val (main, at) = described.firstOrNull { (d, r) -> d.startsWith("$title, ") && r.top == cont.top } ?: return@mapNotNull null
        val author = main.split(", ").firstOrNull { it.startsWith(AUTHOR) }?.removePrefix(AUTHOR)?.trim().orEmpty()
        val thumb = Rect(at.left, at.top, at.left + (at.height() * COVER_RATIO).toInt(), at.bottom)
        Cell(title, author, -1, -1, thumb, Rect(at).apply { union(cont) })
    }

    /**
     * 작품 상세의 머리: 설명이 `제목 종류 장르 작가` 이고 바로 뒤가 `총 182화` 글자인 요소. 표지 요소는 없어 자르지 않는다(검색 표지). 없으면 null
     */
    fun detail(root: AccessibilityNodeInfo): Cell? {
        fun walk(n: AccessibilityNodeInfo, depth: Int): Cell? {
            val kids = (0 until n.childCount).mapNotNull { n.getChild(it) }
            for ((i, k) in kids.withIndex()) {
                val desc = k.contentDescription?.let(::plain) ?: continue
                val next = kids.getOrNull(i + 1)?.text?.let(::plain) ?: continue
                if (!TOTAL.matches(next)) continue
                splitDetail(desc)?.let { (title, author) -> return Cell(title, author, -1, -1, null, k.bounds()) }
            }
            return if (depth < DEEP_WALK_DEPTH) kids.firstNotNullOfOrNull { walk(it, depth + 1) } else null
        }
        return walk(root, 0)
    }

    /** 상세 머리 설명 `제목 노블 현판 차세나` → 제목·작가. 종류(노블·코믹스)가 없으면 null */
    internal fun splitDetail(desc: String): Pair<String, String>? =
        DETAIL.matchEntire(desc.trim())?.let { m -> m.groupValues[1].trim() to m.groupValues[2].trim() }

    /** 공개 검색 주소(로그인 없음, 제목만 보낸다) */
    internal fun searchUrl(title: String): String = "$SEARCH${URLEncoder.encode(title, "UTF-8")}"

    /** 읽는 화면 [screen] 의 작품 종류(검색 결과 주소의 `/novel/`·`/comic/`), 모르면 null */
    internal fun kindOf(screen: String?): String? = when (screen) {
        NOVEL_VIEWER -> "novel"
        COMIC_VIEWER -> "comic"
        else -> null
    }

    /**
     * 검색 결과 HTML 에서 [title] 과 제목이 같은 작품의 원본 표지 주소와 작가(`class="author"` 첫 글자, 없으면 "").
     * [kind](`novel`·`comic`)를 알면 그 종류만, [author] 를 알면 그 작가가 든 결과만. 제목은 글자 그대로 같은 것을 먼저, 없으면 공백을 무시해
     * (같은 작품의 웹소설 `화산귀환 [독점]` 과 만화 `화산귀환[독점]` 은 종류로만 가를 수 있다). 같은 것이 여럿이면 앞의 것(시리즈가 맞춘 순서), 없으면 null
     */
    internal fun cover(html: String, title: String, author: String, kind: String?): Pair<String, String>? {
        val who = author.filterNot(Char::isWhitespace)
        val results = html.split("<li").drop(1).mapNotNull { item ->
            val (url, alt) = RESULT_COVER.find(item)?.destructured ?: return@mapNotNull null
            if (kind != null && RESULT_KIND.find(item)?.groupValues?.get(1) != kind) return@mapNotNull null
            val names = RESULT_AUTHOR.findAll(item).map { unescape(it.groupValues[1]) }.toList()
            if (who.isNotEmpty() && names.none { who in it.filterNot(Char::isWhitespace) }) return@mapNotNull null
            Triple(unescape(alt), url.replace(SMALL_SIZE, "?type=$COVER_SIZE"), names.firstOrNull().orEmpty())
        }
        fun bare(s: String) = s.filterNot(Char::isWhitespace)
        val found = results.firstOrNull { it.first == title.trim() } ?: results.firstOrNull { bare(it.first) == bare(title) }
        return found?.let { it.second to it.third }
    }

    private fun unescape(s: String) =
        s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'").replace("&amp;", "&").trim()

    /** 보관함 › 최근 본 */
    private val RECENT_LINK = "naverbooks://mylibrary/recent"
    private val VIEWER_TITLE = "viewer_title"
    private val VIEWER_VOLUME = "viewer_display_volume"
    private val STORAGE_LIST = "recyclerview"
    private val STORAGE_VOLUME = "volume_title"
    private val STORAGE_TITLE = "toolbar_title"
    private val AUTHOR = "작가 "
    /** 최근 본 칸의 표지 폭 ÷ 칸 높이(갤럭시 A23 에서 174 ÷ 253) */
    private val COVER_RATIO = 0.69
    private val CONTINUE = Regex("""이어보기\s+\S+,\s+(.+)""")
    private val TOTAL = Regex("""총\s*[\d,]+\s*(화|권)""")
    /** 종류는 앱 홈의 두 갈래(웹소설 노블·만화 코믹스), 장르는 한 낱말(`현판`·`드라마`) */
    private val DETAIL = Regex("""(.+)\s+(?:노블|코믹스)\s+\S+\s+(.+)""")

    private val SEARCH = "https://series.naver.com/search/search.series?t=all&fs=default&q="
    /** 결과 칸의 표지 그림(`…/001.jpg?type=m79`, 여러 줄에 걸친다)과 대체 글(제목 그대로) */
    private val RESULT_COVER = Regex("""<img\s+src="(https://[^"]+\.pstatic\.net/[^"]+)"[^>]*?\salt="([^"]*)"""")
    /** 결과 칸의 작품 주소 `/novel/detail.series?productNo=…`·`/comic/…` */
    private val RESULT_KIND = Regex("""href="/(\w+)/detail\.series""")
    private val RESULT_AUTHOR = Regex("""class="author">([^<]+)<""")
    private val SMALL_SIZE = Regex("""\?type=m\d+$""")
    /** 받을 표지 크기(검색 결과의 79px 대신 폭 약 440px. m260 은 173px 로 작고, 그 사이·위 크기는 없으며 크기를 빼면 원본 1500px·2.6MB) */
    private val COVER_SIZE = "m480"
}

/** 네이버 시리즈 Play 판 */
object NaverSeries : NaverSeriesApp("com.nhn.android.nbooks")

/** 네이버 시리즈 원스토어 판(`시리즈 완전판`, 패키지만 다르다) */
object NaverSeriesOneStore : NaverSeriesApp("com.nhn.android.nbooks.full")

/**
 * 네이버 시리즈의 판단: 작품 상세에서 읽는 화면을 열면 그 상세의 작품([DetailReader]), 최근 본·다운로드 칸은 누른 칸. 둘 다 모른 채 서재 화면에서 넘어오면
 * 책 모름으로 두고 메뉴 제목을 읽으면 열린 때부터 그 작품으로 한다(앞서 편 작품에 시간이 붙지 않게).
 * 읽는 화면은 열 때마다 메뉴를 띄웠다가 본문을 다 불러오고 2초 뒤 닫으며 접근성에서도 지운다(26.112.1 `NovelViewerActivity`·`dismissSettingAfterFewSeconds`,
 * 닫을 때 `importantForAccessibility` 4). 본문을 불러오는 동안은 내용 바뀜이 이어져 바탕의 잠잠한 뒤 읽기가 메뉴가 닫힌 뒤에야 돌기도 해서
 * (최근 본 `이어보기` 로 연 작품이 들어오지 않았다), 들어온 때와 그 뒤 [EARLY_MS] 동안의 내용 바뀜마다 메뉴 제목을 바로 읽는다([readEarly]).
 * 책이 처음 들어오면 공개 검색에서 원본 표지를 받고, 작가를 모르면(다운로드 탭·메뉴 제목으로 들어온 작품) 검색의 작가를 붙인다.
 */
private class NaverSeriesReader(private val series: NaverSeriesApp) : DetailReader(series, clickOnly = false, series::detail) {
    /** 이번 읽는 화면 진입에서 바탕 흐름이 상세·누른 칸의 책을 폈는가 */
    private var openedOnEnter = false

    override fun openCell(ctx: AppContext, cell: Cell, at: Long?) {
        openedOnEnter = true
        super.openCell(ctx, cell, at)
    }

    override fun onEnterViewer(ctx: AppContext, from: String?, again: Boolean) {
        openedOnEnter = false
        super.onEnterViewer(ctx, from, again)
        // 상세도 누른 칸도 없이(오래된 기억은 바탕이 버린다) 서재 화면에서 열렸다: 책 모름(메뉴 제목을 읽으면 이때부터 그 작품). 제목 없는 것을 눌러 바탕 흐름이 이미 적었으면 다시 적지 않는다
        if (!again && !openedOnEnter && from in app.shelves && ctx.unknownOpenAt == null) {
            ctx.unknownOpenAt = ctx.now
            ctx.unknown(ctx.now)
        }
        // 새로 들어오면 처음부터, 같은 읽는 화면에 다시 들어오면(위에 뜬 창이 닫혔다) 아직 제목을 못 읽었을 때만 다시 서두른다:
        // 다른 기기·앱에서 더 읽은 작품을 열면 그 위치로 갈지 묻는 창이 먼저 떠 그동안은 메뉴가 없고, 답하는 사이 마감이 지났다
        if (!again) titleSeen = false
        if (!titleSeen) {
            earlyUntil = ctx.now + EARLY_MS
            readEarly(ctx)
        }
    }

    /** 열 때 뜬 메뉴를 서둘러 읽는 마감(이 때까지 제목을 못 읽었으면 바탕의 잠잠한 뒤 읽기·사용자가 띄운 메뉴로) */
    private var earlyUntil = 0L
    private var lastEarly = 0L
    /** 이번 읽는 화면에서 메뉴 제목을 서둘러 읽었다 */
    private var titleSeen = false

    /** 읽는 화면이 막 열린 동안 내용이 바뀌면(본문을 불러오는 중) 메뉴 제목을 [EARLY_STEP_MS] 에 한 번 읽어 본다 */
    override fun onContent(ctx: AppContext, source: () -> AccessibilityNodeInfo?) {
        val now = ctx.now
        if (now > earlyUntil || now - lastEarly < EARLY_STEP_MS) return
        if (ctx.screen?.let { app.isViewer(ctx.context, it) } != true) return
        readEarly(ctx)
    }

    /** 메뉴 제목이 보이면 바탕 규칙대로 적고(책 모름이면 열린 때부터 그 작품) 서두르기를 멈춘다 */
    private fun readEarly(ctx: AppContext) {
        lastEarly = ctx.now
        val shown = readShown(ctx) ?: return
        if (shown.title == null) return
        earlyUntil = 0L
        titleSeen = true
        logShown(ctx, shown)
        recordShown(ctx, shown)
    }

    /** 이번 연결에서 표지를 찾았거나 찾는 중인 책(같은 책을 겹쳐 찾지 않게. 실패하면 빼서 다음에 열 때 다시) */
    private val searched = HashSet<String>()

    /**
     * 책이 처음 들어오면 뒤에서 한 번 공개 검색으로 딱지 없는 원본 표지를 받아 서재에서 잘라 둔 표지와 바꾸고, 작가를 모르면 검색의 작가를 붙인다.
     * 받았거나 검색에 없으면 다시 찾지 않는다(사용자가 고른 표지를 덮지 않게). 인터넷이 안 되면 다음에 열 때 다시
     */
    override fun afterOpened(ctx: AppContext, book: ShelfBook) {
        val pref = COVER_PREF + book.id
        // 사용자가 고른 표지면 모르는 작가만 찾는다
        val needCover = ctx.recorder.lookup.canAutoCover(book.id)
        val author = book.author
        if (!needCover && author.isNotBlank()) return
        if (ctx.prefs.contains(pref) || !searched.add(book.id)) return
        val title = book.seenTitle.ifBlank { book.title }
        // 책은 읽는 화면에서 들어오므로 지금 화면이 작품 종류(같은 제목의 웹소설·만화를 가른다)
        val kind = series.kindOf(ctx.screen)
        ctx.inBackground({
            val found = series.cover(String(BookSearch.download(series.searchUrl(title))), title, author, kind)
            // 그림이 아닌 응답(오류 쪽 등)으로 표지를 덮지 않게 크기를 읽을 수 있는 것만
            found?.let { (url, who) -> (if (needCover) BookSearch.download(url).takeIf(::isImage) else null) to who }
        }) { result ->
            if (result.isFailure) { searched.remove(book.id); return@inBackground }
            result.getOrNull()?.let { (bytes, who) ->
                bytes?.let { ctx.recorder.replaceCover(book.id, it) }
                if (author.isBlank() && who.isNotEmpty()) ctx.recorder.status(book.id, -1, author = who)
            }
            ctx.prefs.edit().putBoolean(pref, true).apply()
        }
    }

    private fun isImage(bytes: ByteArray): Boolean {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        return o.outWidth > 0 && o.outHeight > 0
    }

    companion object {
        /** 표지 원본을 찾아 본 책(prefs, 뒤에 책 id) */
        private const val COVER_PREF = "naverseries_cover_"
        /** 읽는 화면이 열린 뒤 메뉴 제목을 서둘러 읽는 동안(본문 불러오기 + 메뉴가 닫히기까지 2초를 넉넉히) */
        private const val EARLY_MS = 8_000L
        /** 그동안 내용 바뀜마다 읽는 간격 */
        private const val EARLY_STEP_MS = 300L
    }
}

/** 읽는 화면(웹소설·만화) */
private const val NOVEL_VIEWER = "com.naver.series.feature.viewer.novel.activity.NovelViewerActivity"
private const val COMIC_VIEWER = "com.naver.series.feature.viewer.comic.ui.viewer.ComicViewerActivity"

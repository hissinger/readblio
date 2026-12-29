package com.woody.pebbledesk.readers

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.net.Uri
import android.view.accessibility.AccessibilityNodeInfo
import com.woody.pebbledesk.BookSearch
import com.woody.pebbledesk.ShelfBook
import com.woody.pebbledesk.Storage
import com.woody.pebbledesk.WatchCore
import org.json.JSONObject
import java.net.URLEncoder

/**
 * 네이버 웹툰(`com.nhn.android.webtoon`, 코드 이름공간은 `com.naver.webtoon`. 2.50.0, 2026-12-30 에뮬에서 로그인 없이 확인).
 * 작품 하나를 책 한 권으로 보고 읽는 화(`1화`)를 진행률 대신 둔다(네이버 시리즈·카카오페이지와 같다). 판단은 [WebtoonReader].
 * - MY › 최근 본(`my.MyActivity`): 칸(`parent_layout`)에 제목 `recent_webtoon_title`·`이어보기` `recent_webtoon_continue`. 칸을 누르면 상세, `이어보기` 는 바로 읽는 화면.
 *   그림(`thumbnail`)은 가로로 잘라 만든 작은 것이라 표지로 쓰지 않는다.
 * - 작품 상세(`title.TitleHomeActivity`): 위 막대 제목 `text_episodelist_appbar_title` 은 아래로 밀어도 남는다. 작가 `artist`(`LICO   / ARCHE / 비가`).
 *   추천·회차 칸도 `title`·`thumbnail` 을 써서 그 이름은 보지 않는다. 임시저장 회차 목록(`my.tempsave.episode…`)은 위 막대 `textview_tempsaveepisodelist_toolbartitle`.
 *   제목은 글자 사이마다 폭 없는 공백(U+200B)이 들어 있어 뺀다([clean]).
 * - 베스트도전·도전만화 상세(`bestchallengetitle.BestChallengeEpisodeActivity`): Compose 라 요소 이름이 없다. `제목`(U+200B 가 든 글자) → 작가 → `베스트도전` 순서로 찾는다.
 * - 읽는 화면(`viewer.ViewerActivity`, 화면 캡처를 막는다): 메뉴 위 막대 `textview_title` 은 화 이름뿐이다. 상세의 `살짝 보기` 는 상세 안에서 보여 주어 읽는 화면이 아니다.
 * 책이 처음 들어오면 네이버 웹툰의 공개 검색에서 작품 번호·표지·작가를 받는다([find]). 번호를 알면 홈에서 그 작품 상세를 바로 연다.
 */
object NaverWebtoon : ReaderApp(
    pkg = "com.nhn.android.webtoon", classPrefix = "com.naver.webtoon",
    shelves = setOf(
        "com.naver.webtoon.main.MainActivity",
        "com.naver.webtoon.WebtoonComposeActivity",
        "com.naver.webtoon.my.MyActivity",
        "com.naver.webtoon.search.SearchActivity",
        TITLE_HOME, BEST_HOME, SAVED_EPISODES,
    ),
    viewers = setOf("com.naver.webtoon.viewer.ViewerActivity"),
    titles = listOf("recent_webtoon_title"), thumbs = listOf("thumbnail"), authors = emptyList(), progress = null, due = null,
    viewerProgress = emptyList(), openOnViewer = true,
) {
    override fun newAdapter(): ReaderAdapter = NaverWebtoonReader(this)

    override val forgetsClickOnOtherTap: Boolean get() = true

    /** 홈에서 열기: 번호를 찾아 둔 작품은 그 상세, 아니면 MY › 최근 본. BOOX 가 얼린 앱은 런처로 풀어야 해서 앱을 연다 */
    override fun open(ctx: HomeContext, book: ShelfBook): OpenResult {
        if (ctx.frozen) return OpenResult.Launch
        val saved = Storage.of(ctx.context).getSharedPreferences(WatchCore.WATCH_PREFS, Context.MODE_PRIVATE).getString(titlePref(book.id), null)
        val link = saved?.takeIf { it.isNotEmpty() }?.let(::titleLink) ?: RECENT_LINK
        return OpenResult.Start(Intent(Intent.ACTION_VIEW, Uri.parse(link)).setPackage(pkg))
    }

    /** 찾아 둔 작품 `<종류>/<번호>`(검색에 없으면 "") */
    internal fun titlePref(bookId: String) = "naverwebtoon_title_$bookId"

    private fun titleLink(saved: String): String =
        "webtoonkr://contentList?version=3&titleId=${saved.substringAfter('/')}&league=${saved.substringBefore('/')}"

    override fun clickedCell(source: AccessibilityNodeInfo?, text: List<CharSequence>, windows: AppWindows, last: List<Cell>?): Cell? =
        super.clickedCell(source, text, windows, last) ?: cellOfButton(source, CONTINUE, last)

    /** 최근 본 칸 묶음만(작품이 하나뿐일 때 화면 전체를 칸으로 보지 않게) */
    override fun readCell(cell: AccessibilityNodeInfo): Cell? {
        if (cell.viewIdResourceName != "$pkg:id/parent_layout") return null
        return super.readCell(cell)?.let { it.copy(title = clean(it.title), thumb = null) }
    }

    /** 메뉴 위 막대의 화 이름. 작품 제목은 없다 */
    override fun readViewer(windows: AppWindows): ViewerInfo =
        ViewerInfo(null, "", -1, chapter = windows.all.flatMap { it.byId(pkg, "textview_title") }.filter { it.isVisibleToUser }
            .firstNotNullOfOrNull { n -> n.text?.let(::clean)?.takeIf { it.isNotEmpty() } }.orEmpty())

    /** 작품 상세·임시저장 회차 목록·베스트도전 상세의 작품. 없으면 null(표지 자리는 늘 없다) */
    fun detail(root: AccessibilityNodeInfo): Cell? {
        fun text(id: String) = root.byId(pkg, id).firstNotNullOfOrNull { n -> n.text?.let(::clean)?.takeIf { it.isNotEmpty() } }
        (text("text_episodelist_appbar_title") ?: text("textview_tempsaveepisodelist_toolbartitle"))
            ?.let { return page(it, authors(text("artist").orEmpty())) }
        return if (root.byId(pkg, "screen_container").isEmpty()) null else bestDetail(root)
    }

    /**
     * 베스트도전 상세(Compose): `베스트도전`·`도전만화` 글자 앞에서 가장 가까운, 폭 없는 공백이 든 글자가 제목, 그 사이 첫 글자·설명이 작가.
     * 아래로 밀어 머리가 없으면 `뒤로가기` 와 같은 줄에 있는, 폭 없는 공백이 든 글자(위 막대)가 제목(소개 글에도 그 공백이 있다)
     */
    private fun bestDetail(root: AccessibilityNodeInfo): Cell? {
        var title: String? = null
        var author = ""
        var found: Cell? = null
        var back: Rect? = null
        val spaced = ArrayList<Pair<String, Rect>>()
        fun walk(n: AccessibilityNodeInfo, depth: Int) {
            if (found != null) return
            val raw = n.text?.toString().orEmpty()
            val text = clean(raw)
            val label = text.ifEmpty { n.contentDescription?.let(::clean).orEmpty() }
            when {
                label.isEmpty() -> {}
                text in LEAGUES -> title?.let { found = page(it, authors(author)); return }
                ZERO_WIDTH in raw -> { title = text; author = ""; spaced += text to n.bounds() }
                label == "뒤로가기" -> back = n.bounds()
                title != null && author.isEmpty() -> author = label
            }
            if (depth < DEEP_WALK_DEPTH) for (i in 0 until n.childCount) n.getChild(i)?.let { walk(it, depth + 1) }
        }
        walk(root, 0)
        found?.let { return it }
        val line = back ?: return null
        return spaced.firstOrNull { it.second.top < line.bottom && it.second.bottom > line.top }?.let { page(it.first, "") }
    }

    private fun page(title: String, author: String) = Cell(title, author, -1, -1, null, Rect())

    /** 폭 없는 공백을 뺀 글자 */
    internal fun clean(text: CharSequence): String = plain(text.toString().replace(ZERO_WIDTH, ""))

    /** `LICO   / ARCHE / 비가`·`노마리, 작가 홈 운영 중` → `LICO, ARCHE, 비가`·`노마리` */
    internal fun authors(text: String): String =
        text.split('/', ',').map { it.trim() }.filter { it.isNotEmpty() && it != "작가 홈 운영 중" }.distinct().joinToString(", ")

    internal fun searchUrl(title: String): String = "https://comic.naver.com/api/search/all?keyword=${URLEncoder.encode(title, "UTF-8")}"

    /** 검색에서 찾은 작품: [saved] 는 `<종류>/<번호>` */
    internal class Found(val saved: String, val cover: String, val author: String)

    /**
     * 검색 결과 [json] 에서 [title] 과 제목이 같은(공백 무시) 작품. 정식 연재 → 베스트도전 → 도전만화 순서로 보고, [author] 를 알면 작가가 하나라도 같은 것만.
     * 작가를 모르는데 같은 제목이 여럿이거나 맞는 것이 없으면 null. 베스트도전의 작가는 `노마****` 처럼 가려져 있어 앞 글자만 맞춰 보고 쓰지 않는다
     */
    internal fun find(json: String, title: String, author: String): Found? {
        val all = JSONObject(json)
        val want = squash(title)
        val mine = authors(author).split(", ").filter { it.isNotEmpty() }
        val same = RESULTS.flatMap { key ->
            val list = all.optJSONObject(key)?.optJSONArray("searchViewList") ?: return@flatMap emptyList()
            (0 until list.length()).mapNotNull { list.optJSONObject(it) }.filter { squash(it.optString("titleName")) == want }
        }
        val hit = if (mine.isEmpty()) same.singleOrNull() else same.firstOrNull { o ->
            authors(o.optString("displayAuthor")).split(", ").any { a -> mine.any { sameAuthor(a, it) } }
        }
        val id = hit?.optLong("titleId")?.takeIf { it > 0 } ?: return null
        val league = hit.optString("webtoonLevelCode").takeIf { c -> c.isNotEmpty() && c.all { it == '_' || it in 'A'..'Z' } } ?: return null
        val who = authors(hit.optString("displayAuthor")).takeUnless { '*' in it }.orEmpty()
        return Found("$league/$id", hit.optString("thumbnailUrl").takeIf { it.startsWith("https://") }.orEmpty(), who)
    }

    /** 세로로 긴 그림인가(베스트도전의 그림은 가로로 긴 작은 것이라 표지로 쓰지 않는다) */
    internal fun isCover(bytes: ByteArray): Boolean {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        return o.outWidth > 0 && o.outHeight > o.outWidth
    }

    private fun squash(s: String) = clean(s).filterNot { it.isWhitespace() }.lowercase()

    private fun sameAuthor(found: String, mine: String): Boolean {
        if ('*' !in found) return found.equals(mine, ignoreCase = true)
        val head = found.substringBefore('*')
        return head.isNotEmpty() && mine.startsWith(head, ignoreCase = true)
    }

    private const val ZERO_WIDTH = "\u200B"
    private const val RECENT_LINK = "webtoonkr://my/recentWebtoon"
    private val LEAGUES = setOf("베스트도전", "도전만화")
    private val RESULTS = listOf("searchWebtoonResult", "searchBestChallengeResult", "searchChallengeResult")
}

private class NaverWebtoonReader(private val webtoon: NaverWebtoon) :
    WebtoonReader(webtoon, webtoon::detail, setOf(TITLE_HOME, BEST_HOME, SAVED_EPISODES), DOORS, CONTINUE, page = "screen_container") {
    /** 이번 연결에서 찾았거나 찾는 중인 책과 그때 안 작가(같은 책을 겹쳐 찾지 않게. 실패하면 빼서 다음에 열 때 다시) */
    private val searched = HashSet<String>()

    /** 책이 처음 들어오면 뒤에서 한 번 검색해 작품 번호를 적고, 표지가 없으면 표지, 작가를 모르면 작가를 붙인다. 인터넷이 안 되면 다음에 열 때 다시.
     * 작가를 모르면(최근 본에서 연 작품) 같은 제목이 여럿일 때 못 정하므로 못 찾은 것으로 적지 않고, 작가를 안 뒤(상세에서 열면) 다시 찾는다 */
    override fun afterOpened(ctx: AppContext, book: ShelfBook) {
        val pref = webtoon.titlePref(book.id)
        // [book] 은 이번에 상세에서 안 작가를 채우기 전의 것일 수 있어 목록에서 다시 얻는다
        val author = ctx.recorder.lookup.get(book.id)?.author ?: book.author
        val key = "${book.id}/$author"
        if (ctx.prefs.contains(pref) || !searched.add(key)) return
        val title = book.seenTitle.ifBlank { book.title }
        ctx.inBackground({
            val found = webtoon.find(String(BookSearch.download(webtoon.searchUrl(title))), title, author)
            found to found?.cover?.takeIf { it.isNotEmpty() }?.let { BookSearch.download(it) }?.takeIf(webtoon::isCover)
        }) { result ->
            val (found, cover) = result.getOrNull() ?: run { searched.remove(key); return@inBackground }
            if (found == null && author.isBlank()) return@inBackground
            if (cover != null && !ctx.recorder.lookup.hasCover(book.id)) ctx.recorder.replaceCover(book.id, cover)
            if (author.isBlank() && !found?.author.isNullOrEmpty()) ctx.recorder.status(book.id, -1, author = found!!.author)
            ctx.prefs.edit().putString(pref, found?.saved.orEmpty()).apply()
        }
    }
}

/** 최근 본 칸의 이어보기 단추 */
private const val CONTINUE = "recent_webtoon_continue"
private const val TITLE_HOME = "com.naver.webtoon.title.TitleHomeActivity"
private const val BEST_HOME = "com.naver.webtoon.bestchallengetitle.BestChallengeEpisodeActivity"
private const val SAVED_EPISODES = "com.naver.webtoon.my.tempsave.episode.TempSaveEpisodeListActivity"
private val DOORS = setOf("com.naver.webtoon.splash.SplashActivity", "com.naver.webtoon.SchemeActivity")

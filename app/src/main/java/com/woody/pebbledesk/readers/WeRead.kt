package com.woody.pebbledesk.readers

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.view.accessibility.AccessibilityNodeInfo
import com.woody.pebbledesk.BookSearch
import com.woody.pebbledesk.HomeSignals
import com.woody.pebbledesk.ShelfBook
import com.woody.pebbledesk.Storage
import com.woody.pebbledesk.WatchCore
import com.woody.pebbledesk.hasTitle
import org.json.JSONObject
import java.net.URLEncoder
import kotlin.math.abs

/**
 * WeRead(微信读书) e-ink 판(1.9.3, 이슈 #39). 위챗 계정으로 로그인해야 쓸 수 있다. 화면 글자는 중국어뿐이다.
 * - 첫 화면(发现)·책장(书架)·书城·我, 서평·검색이 모두 `WeReadFragmentActivity` 하나다. 책장 칸에는 표지 `book_cover` 와 제목 `book_grid_item_name` 만 있다
 *   (저자·진행률 없음). 내려받은 책은 제목 앞에 그림이 붙어 글자로는 `[icon]` 이 온다([cleanTitle]). `文章收藏`(모아 둔 글) 칸은 책이 아니다.
 *   묶음 칸은 표지 요소 이름이 달라(`archive_book_cover`) 칸으로 읽히지 않는다. 편집 중에는 칸을 눌러도 고르기라 읽는 화면이 열려야 편 것으로 본다.
 * - 첫 화면의 책은 표지 그림뿐이라 눌러도 제목을 모른다: 책 모름으로 두고, 읽는 화면에서 제목을 보면 연 때부터 그 책으로 한다([tellsTitle]).
 * - 읽는 화면(`ReaderFragmentActivity`): 메뉴에 책 제목이 없다. 제목은 목차(目录) 서랍의 맨 위([catalogTitle])와, 처음 여는 책의 맨 앞 책 정보 쪽
 *   ([infoPage], 저자도)에만 보인다. 진행률은 메뉴의 `进度` 를 눌렀을 때 `进度1%`(정수).
 * 저자·원본 표지·책 번호는 공개 검색에서 받고([WeReadReader.findBook]), 홈에서는 그 번호의 `weread://reading?bId=` 로 읽던 자리를 연다([open]).
 */
object WeRead : ReaderApp(
    pkg = "com.tencent.weread.eink", classPrefix = "com.tencent.weread",
    shelves = setOf("com.tencent.weread.WeReadFragmentActivity"),
    viewers = setOf("com.tencent.weread.ReaderFragmentActivity"),
    titles = listOf("book_grid_item_name"), thumbs = listOf("book_cover"), authors = emptyList(), progress = null, due = null,
    // 표지 위의 딱지(몰래 읽기·새 글·체험판·다 읽음·안 읽음 점·막): 이런 칸은 자르지 않고 공개 검색의 표지를 쓴다
    coverOverlays = listOf(
        "book_cover_privacy_icon", "book_cover_prompt_new", "book_cover_trial", "book_cover_finished", "book_cover_unread_dot", "book_cover_mask",
    ),
    viewerProgress = listOf("reader_progress_info_progress"),
    openOnViewer = true, shelfEditing = "book_grid_item_checkbox",
) {
    override fun newAdapter(): ReaderAdapter = WeReadReader(this)

    override val tellsTitle get() = true

    /** 편집 화면에서 고르기만 한 칸이 그 뒤 첫 화면에서 연(제목을 모르는) 책 대신 들어가지 않게 */
    override val forgetsClickOnOtherTap get() = true

    public override fun readCell(cell: AccessibilityNodeInfo): Cell? =
        super.readCell(cell)?.let { it.copy(title = cleanTitle(it.title)) }?.takeIf { it.title.isNotEmpty() && it.title != ARTICLES }

    override fun clickedCell(source: AccessibilityNodeInfo?, text: List<CharSequence>, windows: AppWindows, last: List<Cell>?): Cell? =
        super.clickedCell(source, text.map(::cleanTitle), windows, last)

    /** 책장 제목에서 내려받기 상태 그림 자리의 글자를 뗀다 */
    internal fun cleanTitle(text: CharSequence): String = plain(text).removePrefix(ICON).trim()

    /** 읽는 화면: 진행률은 바탕 규칙(메뉴의 进度), 제목은 목차 서랍, 없으면 책 정보 쪽(저자도) */
    override fun readViewer(windows: AppWindows): ViewerInfo {
        val progress = super.readViewer(windows).progress
        windows.all.firstNotNullOfOrNull(::catalogTitle)?.let { return ViewerInfo(it, "", progress) }
        val (title, author) = windows.all.flatMap { it.byId(pkg, PAGE) }.firstNotNullOfOrNull(::infoPage) ?: return ViewerInfo(null, "", progress)
        return ViewerInfo(title, author, progress)
    }

    /**
     * 목차 서랍 머리의 책 제목: 한 묶음의 첫 아이가 글자이고 다른 아이 안에 `去底部`(맨 아래로)·`去顶部`·`搜索全书内容`(책 안 찾기) 이 있으면 그 글자.
     * 머리는 목록을 넘겨도, 책 중간에서 열어도 그대로 있다. 필기(笔记) 서랍의 머리에는 그 글자가 없다. 목차가 아니면 null
     */
    internal fun catalogTitle(root: AccessibilityNodeInfo): String? {
        fun walk(n: AccessibilityNodeInfo, depth: Int): String? {
            if (n.isList()) return null
            val kids = children(n)
            val title = kids.firstOrNull()?.let(::textView)
            if (title != null && kids.drop(1).any { k -> hasText(k, CATALOG_MARKS, 0) }) return title
            return if (depth < DEEP_WALK_DEPTH) kids.firstNotNullOfOrNull { walk(it, depth + 1) } else null
        }
        return walk(root, 0)
    }

    /**
     * 책 맨 앞의 책 정보 쪽이면 제목과 저자: 읽는 화면 [page] 에 보이는 책 표지가 하나뿐이고 가로 가운데에 있으며, 그 표지 묶음 바로 뒤에 제목·저자 글자가 이어진다.
     * 책 끝의 추천 책(표지 여럿이거나 가운데가 아님)은 다른 책이라 보지 않는다. 아니면 null
     */
    internal fun infoPage(page: AccessibilityNodeInfo): Pair<String, String>? {
        val area = page.bounds()
        val covers = ArrayList<AccessibilityNodeInfo>()
        var found: Pair<String, String>? = null
        fun walk(n: AccessibilityNodeInfo, depth: Int) {
            if (n.isVisibleToUser && n.viewIdResourceName?.endsWith(":id/$COVER_IMAGE") == true) covers += n
            if (depth >= DEEP_WALK_DEPTH) return
            val kids = children(n)
            for ((i, k) in kids.withIndex()) {
                val before = covers.size
                walk(k, depth + 1)
                if (found != null || covers.size != before + 1) continue
                val title = kids.getOrNull(i + 1)?.let(::textView) ?: continue
                found = title to kids.getOrNull(i + 2)?.let(::textView).orEmpty()
            }
        }
        walk(page, 0)
        val cover = covers.singleOrNull()?.bounds() ?: return null
        return found?.takeIf { abs(cover.centerX() - area.centerX()) <= area.width() / CENTER_PART }
            ?.let { (title, author) -> title to authorName(author) }
    }

    private fun children(n: AccessibilityNodeInfo) = (0 until n.childCount).mapNotNull { n.getChild(it) }

    /** 보이는 글자 요소의 글자(비었으면 null) */
    private fun textView(n: AccessibilityNodeInfo): String? =
        n.takeIf { it.isVisibleToUser && it.className?.endsWith("TextView") == true }?.text?.let(::plain)?.takeIf { it.isNotEmpty() }

    private fun hasText(n: AccessibilityNodeInfo, marks: Set<String>, depth: Int): Boolean =
        textView(n) in marks || (depth < MARK_DEPTH && !n.isList() && children(n).any { hasText(it, marks, depth + 1) })

    /**
     * 홈에서: 책 번호를 알면 그 책을 읽던 자리에서 연다(제목이 보이지 않는 읽는 화면이 열려, 연 책을 자동 추가에 알린다). 모르거나 BOOX 가 얼린 앱이면 앱을 연다.
     * WeRead 는 링크로 열 때마다 읽는 화면을 앞의 것 위에 쌓아, 뒤로 가면 전에 연 다른 책이 제목 없이 나온다(그 책의 진행률이 새 책에 붙었다). 그래서 앞 화면을 비우고 연다
     */
    override fun open(ctx: HomeContext, book: ShelfBook): OpenResult {
        val id = Storage.of(ctx.context).getSharedPreferences(WatchCore.WATCH_PREFS, Context.MODE_PRIVATE).getString(bookPref(book.id), null)
            ?.takeIf { !ctx.frozen } ?: return OpenResult.Launch
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("weread://reading?bId=$id")).setPackage(pkg)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        return OpenResult.Start(intent, started = { HomeSignals.bookOpened(pkg, book) })
    }

    /** 찾아 둔 WeRead 책 번호의 자리(`reader_watch`) */
    internal fun bookPref(bookId: String) = "weread_book_$bookId"

    internal fun searchUrl(title: String): String =
        "https://weread.qq.com/web/search/global?keyword=" + URLEncoder.encode(title, "UTF-8")

    /** 공개 검색에서 찾은 책: 번호·저자·원본 표지 주소(없으면 null) */
    internal data class Found(val id: String, val author: String, val cover: String?)

    /**
     * 검색 결과 [json] 에서 제목이 글자 그대로 [title] 인 책. [author] 를 알면 저자도 같아야 하고, 그러고도 여럿이면(판마다 같은 제목이 많다, 『红楼梦』) 고르지 않는다(null).
     * 결과가 아닌 응답(와이파이 로그인 쪽·오류)이면 예외를 던진다: 없는 책으로 여기지 않고 다음에 열 때 다시 찾게(없는 책이면 `books` 가 비어 온다).
     * 결과의 표지는 폭 70px(`s_`)라 가장 큰 `t9_`(폭 428px)로 바꾼다
     */
    internal fun matchBook(json: String, title: String, author: String): Found? {
        val books = JSONObject(json).getJSONArray("books")
        val who = authorKey(author)
        return (0 until books.length()).mapNotNull { books.optJSONObject(it)?.optJSONObject("bookInfo") }
            .filter { plain(it.string("title")).equals(plain(title), ignoreCase = true) }
            .filter { who.isEmpty() || authorKey(it.string("author")) == who }
            .distinctBy { it.string("bookId") }.singleOrNull()
            ?.let { b ->
                val id = b.string("bookId").takeIf { ID.matches(it) } ?: return null
                Found(id, authorName(b.string("author")), largeCover(b.string("cover")))
            }
    }

    /** 글자 값(없거나 JSON null 이면 "". optString 은 null 을 글자 `null` 로 준다) */
    private fun JSONObject.string(key: String): String = if (isNull(key)) "" else optString(key)

    private fun authorKey(author: String) = authorName(author).filter { it.isLetterOrDigit() }.lowercase()

    private fun largeCover(url: String): String? {
        val name = url.substringAfterLast('/')
        if (!url.startsWith("https://") || name.isEmpty()) return null
        return if (name.startsWith("s_")) url.dropLast(name.length) + "t9_" + name.drop(2) else url
    }

    private val ID = Regex("[A-Za-z0-9_]+")
    private val CATALOG_MARKS = setOf("去底部", "去顶部", "搜索全书内容")
    private const val ICON = "[icon]"
    private const val ARTICLES = "文章收藏"
    private const val PAGE = "book_page"
    private const val COVER_IMAGE = "book_cover_imageview"
    /** 목차 머리의 아이에서 표시 글자까지 내려가는 단계 */
    private const val MARK_DEPTH = 3
    /** 표지 가운데가 쪽 가운데에서 폭의 이 몫 안이면 가운데로 본다 */
    private const val CENTER_PART = 20
}

/**
 * WeRead 의 판단: 책장에서 누른 칸·홈에서 링크로 연 책은 바로 알고, 제목 없는 표지로 연 책은 목차나 책 정보 쪽을 볼 때까지 책 모름(바탕 규칙).
 * 서평·검색 화면도 책장과 같은 액티비티라, 거기서 `返回`(돌아가기)로 읽던 책에 돌아온 것은 새로 연 것으로 보지 않는다.
 */
class WeReadReader(private val weread: WeRead) : ScreenReader(weread) {
    /**
     * 이 서비스에서 공개 검색을 했거나 하는 중인 책과 그때 안 저자(겹쳐 찾지 않게. 인터넷이 안 되는 등 실패하면 빼서 다음에 열 때 다시).
     * 저자를 몰라 같은 제목 여럿 가운데 고르지 못한 책은 저자를 알게 되면 한 번 더 찾는다
     */
    private val searched = HashSet<Pair<String, String>>()

    override fun onClick(ctx: AppContext, click: Click) {
        // 책장·첫 화면에서 무엇을 눌렀으면 그 뒤 열리는 책은 홈에서 연 책이 아니다(홈에서 연 책이 로그인 창 등으로 열리지 않았을 때). 책이 뜨기 전 시작 화면의 단추는 아니다
        if (ctx.screen in weread.shelves) HomeSignals.take(ctx.pkg)
        // 앞서 그 화면에서 누른 것도 잊는다: 돌아간 읽는 화면은 떠나기 전의 그 책이다
        if (click.text.any { plain(it) == BACK }) return beforeOpened(ctx)
        super.onClick(ctx, click)
    }

    override fun onEnterViewer(ctx: AppContext, from: String?, again: Boolean) {
        val home = HomeSignals.take(ctx.pkg)?.takeIf { ctx.now - it.second < HOME_OPEN_MS }?.first
        if (home != null) openCell(ctx, home) else super.onEnterViewer(ctx, from, again)
    }

    /** 바탕 규칙에 더해, 책 정보 쪽에 저자가 보이면 저자를 모르는 그 책에 채운다(인터넷 없이도) */
    override fun onViewer(ctx: AppContext) {
        val shown = readShown(ctx) ?: return
        logShown(ctx, shown)
        retryProgress(ctx, shown.progress)
        recordShown(ctx, shown)
        val title = shown.title ?: return
        val book = ctx.recorder.recordedBook(ctx.pkg) ?: return
        if (shown.author.isEmpty() || !book.hasTitle(title)) return
        if (book.author.isBlank()) ctx.recorder.status(book.id, -1, author = shown.author)
        findBook(ctx, book.copy(author = book.author.ifBlank { shown.author }))
    }

    override fun afterOpened(ctx: AppContext, book: ShelfBook) = findBook(ctx, book)

    /**
     * 공개 검색에서 이 책을 찾으면([WeRead.matchBook]) 번호를 적어 두고 원본 표지로 바꾸며(사용자가 고른 표지는 그대로), 모르던 저자를 채운다. 찾은 책은 다시 찾지 않는다.
     * 표지만 없으면(404) 번호·저자만 쓴다
     */
    private fun findBook(ctx: AppContext, book: ShelfBook) {
        val pref = weread.bookPref(book.id)
        val search = book.id to book.author
        if (ctx.prefs.contains(pref) || !searched.add(search)) return
        val title = book.seenTitle.ifBlank { book.title }
        // 사용자가 고른 표지면 번호·저자만 찾고 그림은 받지 않는다
        val needCover = ctx.recorder.lookup.canAutoCover(book.id)
        ctx.inBackground({
            weread.matchBook(String(BookSearch.download(weread.searchUrl(title))), title, book.author)?.let { found ->
                val cover = try { found.cover?.takeIf { needCover }?.let(BookSearch::download) } catch (e: BookSearch.NotFound) { null }
                found to cover?.takeIf(::isImage)
            }
        }) { result ->
            if (result.isFailure) { searched.remove(search); return@inBackground }
            val (found, cover) = result.getOrNull() ?: return@inBackground
            cover?.let { ctx.recorder.replaceCover(book.id, it) }
            // 저자는 비어 있을 때만 채워진다
            ctx.recorder.status(book.id, -1, author = found.author)
            ctx.prefs.edit().putString(pref, found.id).apply()
        }
    }

    private fun isImage(bytes: ByteArray): Boolean {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        return o.outWidth > 0 && o.outHeight > 0
    }

    private companion object {
        /** 서평·검색 화면 아래 줄의 돌아가기 단추 */
        const val BACK = "返回"
        /** 홈에서 링크로 연 뒤 이 안에 읽는 화면이 열리면 그 책으로 본다 */
        const val HOME_OPEN_MS = 30_000L
    }
}

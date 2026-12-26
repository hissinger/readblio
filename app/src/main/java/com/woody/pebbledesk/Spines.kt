package com.woody.pebbledesk

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.text.Html
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import org.json.JSONObject

/**
 * 책장 위젯([BookcaseWidget])의 실제 책등 그림: 알라딘 종이책 검색 결과에서 찾아 `files/spines/<제목·저자 해시>.jpg` 에 둔다.
 * 사용자가 켰을 때만([HomePrefs.spinesOnline]) 완독한 책의 제목·저자를 보내 찾고, 받은 그림은 다시 받지 않는다. 찾지 못한 책은 `<해시>.none` 을 남겨
 * [MISS_DAYS] 일 뒤에 다시 찾는다(연결 문제는 남기지 않고 다음 연결 때 다시). 그림이 없으면 위젯이 책등을 그린다.
 * 책의 실제 높이와 쪽수(그린 책등의 두께)는 `<해시>.mm` 에 `209 484` 로: 알라딘 상품 정보, 제목에 한글이 없는 외국 책은 Open Library(책등 그림은 주지 않는다).
 */
object Spines {
    private const val MISS_DAYS = 30L
    /** 검색 사이(검색처에 몰아 묻지 않게) */
    private const val PACE_MS = 700L
    /** 연결은 되는데 검색처가 거절했을 때 쉬는 시간 */
    private const val BACKOFF_MS = 10 * 60_000L

    private val pool = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    /** 홈이 보이는 동안만 받는다([stop]) */
    @Volatile private var active = false
    @Volatile private var retryAt = 0L
    private var running = false
    /** 받은 것을 다시 그릴 지금 홈(받는 사이 홈이 새로 만들어지면 새 홈), 받는 중에 온 마지막 요청(끝나면 이어서). 화면 스레드에서만 */
    private var redraw: (() -> Unit)? = null
    private var waiting: (() -> Unit)? = null
    /** 책 하나 받기(시험에서 바꾼다) */
    internal var fetchBook: (Context, ShelfBook, Boolean) -> Boolean = ::fetchOne

    /** 저장한 책등: 그림의 가로·세로(px, 그림이 없으면 0)와 책의 실제 높이([mm]) · 쪽수([pages], 찾지 못했거나 아직 읽지 못했으면 0) */
    data class Size(val w: Int, val h: Int, val mm: Int, val pages: Int = 0) {
        val hasImage get() = w > 0
    }

    /** 저장한 책등의 크기(그림도 높이도 없으면 [NONE]) */
    private val sizes = ConcurrentHashMap<String, Size>()
    private val NONE = Size(0, 0, 0)

    private fun dir(context: Context) = File(Storage.of(context).filesDir, "spines").apply { mkdirs() }

    /** 책등 파일 이름: 제목·저자가 같으면 같은 책등 */
    internal fun key(title: String, author: String): String =
        MessageDigest.getInstance("SHA-1").digest("${title.trim()}|${author.trim()}".toByteArray()).take(8).joinToString("") { "%02x".format(it) }

    fun key(book: ShelfBook) = key(book.title, book.author)

    private fun file(context: Context, key: String) = File(dir(context), "$key.jpg")
    /** 책등을 찾지 못한 표시(쓴 때부터 [MISS_DAYS] 일) */
    private fun noneFile(context: Context, key: String) = File(dir(context), "$key.none")
    /** 책의 실제 높이(mm)와 쪽수. 찾지 못한 값은 `0` 을 적어 다시 읽지 않는다 */
    private fun heightFile(context: Context, key: String) = File(dir(context), "$key.mm")

    /** 저장한 책등의 크기(그림도 높이도 없으면 null) */
    fun size(context: Context, key: String): Size? {
        val s = sizes.computeIfAbsent(key) {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            val f = file(context, key)
            if (f.isFile) BitmapFactory.decodeFile(f.path, o)
            // 그림이 없으면 -1 이 온다
            val info = runCatching { heightFile(context, key).readText().trim().split(' ').map { it.toInt() } }.getOrDefault(emptyList())
            Size(maxOf(0, o.outWidth), maxOf(0, o.outHeight), info.getOrElse(0) { 0 }, info.getOrElse(1) { 0 })
        }
        return s.takeIf { it != NONE }
    }

    fun load(context: Context, key: String): Bitmap? = file(context, key).takeIf { it.isFile }?.let { BitmapFactory.decodeFile(it.path) }

    /** 알라딘에서 찾을 만한 책: 한국어 책(앱 언어가 한국어이거나 제목에 한글) */
    internal fun atAladin(book: ShelfBook, korean: Boolean) = korean || BookSearch.hasHangul(book.title)

    /** 홈이 가려지면 멈춘다(받던 것까지만) */
    fun stop() {
        active = false
        redraw = null
        waiting = null
    }

    /**
     * 없는 책등과 책 높이를 뒤에서 차례로 받는다: 지금 보이는 책([first])을 먼저, 그다음 나머지([rest]). 새로 받은 것이 있으면 [first] 를 마친 때와 다 마친 때만
     * [onNew] 를 부른다(전자잉크가 책마다 깜빡이지 않게). 이미 받는 중이면 끝난 뒤 이어서 받는다. 화면 스레드에서 부른다.
     */
    fun fetch(context: Context, korean: Boolean, first: List<ShelfBook>, rest: List<ShelfBook>, onNew: () -> Unit) {
        active = true
        redraw = onNew
        if (running) { waiting = { fetch(context, korean, first, rest, onNew) }; return }
        if (System.currentTimeMillis() < retryAt) return
        val app = context.applicationContext
        running = true
        pool.execute {
            try {
                for (part in listOf(first, rest)) {
                    var got = false
                    val ok = runCatching { part.distinctBy(::key).forEach { if (active && fetchBook(app, it, korean)) got = true } }.onFailure {
                        if (!BookSearch.isConnectionError(it)) retryAt = System.currentTimeMillis() + BACKOFF_MS
                    }.isSuccess
                    if (got) main.post { redraw?.invoke() }
                    if (!ok || !active) break
                }
            } finally {
                main.post {
                    running = false
                    waiting?.let { waiting = null; it() }
                }
            }
        }
    }

    /** 책 하나의 책등과 실제 높이·쪽수를 받는다. 새로 받은 것이 있으면 true, 이미 있거나 찾지 못했으면 false. 연결·검색처 문제면 예외(받은 데까지는 남는다) */
    private fun fetchOne(context: Context, book: ShelfBook, korean: Boolean): Boolean {
        var got = atAladin(book, korean) && fromAladin(context, book)
        val height = heightFile(context, key(book))
        // 외국 책: 알라딘(한국어 앱에서만 물어본다)에서 크기·쪽수를 찾지 못했으면 Open Library 에서 높이·쪽수만
        if (active && !BookSearch.hasHangul(book.title) && !height.isFile) {
            Thread.sleep(PACE_MS)
            val info = openLibraryInfo(book)
            height.writeText("$info")
            sizes.remove(key(book))
            got = got || info.known
        }
        return got
    }

    private fun fromAladin(context: Context, book: ShelfBook): Boolean {
        val key = key(book)
        val out = file(context, key)
        val none = noneFile(context, key)
        val height = heightFile(context, key)
        if (out.isFile && height.isFile || none.isFile && System.currentTimeMillis() - none.lastModified() in 0 until MISS_DAYS * 86_400_000L) return false
        Thread.sleep(PACE_MS)
        val results = search(query(book.title, book.author))
        val found = find(results, book.title, book.author)
        // 책등 그림이 없는 책도 높이·쪽수는 쓴다(그린 책등의 크기). 그림보다 먼저 적는다: 그림이 없으면 30일 동안 다시 오지 않는다
        val item = (found ?: matches(results, book.title, book.author).minByOrNull(::special))?.item
        var got = false
        if (!height.isFile && item != null) {
            Thread.sleep(PACE_MS)
            val info = pageInfo(item)
            got = info.known
            // 모르는 외국 책은 적지 않고 Open Library 에 묻는다
            if (info.known || found != null || BookSearch.hasHangul(book.title)) height.writeText("$info")
            sizes.remove(key)
        }
        return !out.isFile && saveSpine(context, key, found?.spine) || got
    }

    /** 책등 그림 [url] 을 받아 둔다. 그림이 없거나 책등이 아니면 찾지 못한 것으로 적고 false */
    private fun saveSpine(context: Context, key: String, url: String?): Boolean {
        val none = noneFile(context, key)
        val bytes = url?.let(::image)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        if (bytes != null) BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        // 책등은 세로로 길다(아니면 `그림 없음` 같은 다른 그림)
        if (bytes == null || bounds.outWidth <= 0 || bounds.outHeight < 2 * bounds.outWidth) {
            none.writeBytes(ByteArray(0))
            none.setLastModified(System.currentTimeMillis())
            return false
        }
        val tmp = File(dir(context), "$key.tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(file(context, key))) throw IOException("rename")
        none.delete()
        sizes.remove(key)
        return true
    }

    private val INFO = Regex("""class="conts_info_list1">(.*?)</ul>""", RegexOption.DOT_MATCHES_ALL)
    private val FORMAT = Regex("""(\d{2,3})\s*[*xX×]\s*(\d{2,3})[^<]{0,12}?mm""")

    /** 상품 페이지 `상품 정보` 의 판형(`135*209mm`, 가로*세로)에서 읽은 책 높이(mm). 없거나 책 같지 않은 값이면 0 */
    internal fun parseHeight(html: String): Int =
        INFO.find(html)?.groupValues?.get(1)?.let(FORMAT::find)?.groupValues?.get(2)?.toInt()?.takeIf { it in 80..400 } ?: 0

    /** 상품 정보의 쪽수(`484쪽`). 없으면 0 */
    internal fun parsePages(html: String): Int = INFO.find(html)?.groupValues?.get(1)?.let(PAGES::find)?.groupValues?.get(1)?.toInt() ?: 0
    private val PAGES = Regex("""(\d{1,4})쪽""")

    /** 책의 높이(mm)와 쪽수, 모르는 값은 0. 파일에는 [toString] 대로 적는다 */
    private class Info(val mm: Int, val pages: Int) {
        val known get() = mm > 0 || pages > 0
        override fun toString() = "$mm $pages"
    }

    /** 상품 [item] 의 책 높이와 쪽수. 상품 페이지는 권당 수백 KB 라 `상품 정보` 가 나올 때까지만 받는다 */
    private fun pageInfo(item: String): Info = try {
        val html = String(BookSearch.downloadUntil("https://www.aladin.co.kr/shop/wproduct.aspx?ItemId=$item") { INFO.containsMatchIn(String(it, Charsets.ISO_8859_1)) }, Charsets.UTF_8)
        Info(parseHeight(html), parsePages(html))
    } catch (_: BookSearch.NotFound) { Info(0, 0) }

    /** 외국 책 [book] 의 높이와 쪽수: 같은 책의 판본들에 적힌 값의 가운데 값(어느 판을 읽었는지는 모른다) */
    @Throws(IOException::class)
    private fun openLibraryInfo(book: ShelfBook): Info {
        fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
        val author = firstAuthor(book.author)
        val url = "https://openlibrary.org/search.json?fields=key,title,author_name&limit=10&title=" + enc(searchTitle(book.title)) +
            if (author.isEmpty()) "" else "&author=" + enc(author)
        val work = matches(parseWorks(String(BookSearch.download(url), Charsets.UTF_8)), book.title, book.author).firstOrNull()?.item ?: return Info(0, 0)
        val editions = String(BookSearch.download("https://openlibrary.org$work/editions.json?limit=100"), Charsets.UTF_8)
        return Info(editionHeight(editions), editionPages(editions))
    }

    internal fun parseWorks(json: String): List<Found> {
        val docs = parseJson(json).optJSONArray("docs") ?: return emptyList()
        return (0 until docs.length()).map { docs.getJSONObject(it) }.filter { it.optString("key").startsWith("/works/") }.map { d ->
            val authors = d.optJSONArray("author_name")
            Found(d.optString("title"), (0 until (authors?.length() ?: 0)).map { authors!!.getString(it) }, null, d.getString("key"))
        }
    }

    internal fun editionHeight(json: String): Int = middle(json) { parseDimensions(it.optString("physical_dimensions")) }
    internal fun editionPages(json: String): Int = middle(json) { it.optInt("number_of_pages") }

    /** 판본들의 [value] 가운데 값(0 은 모르는 것) */
    private fun middle(json: String, value: (JSONObject) -> Int): Int {
        val entries = parseJson(json).optJSONArray("entries") ?: return 0
        val all = (0 until entries.length()).map { value(entries.getJSONObject(it)) }.filter { it > 0 }.sorted()
        return if (all.isEmpty()) 0 else all[all.size / 2]
    }

    /** `23 x 16 x 4 centimeters` · `7.99 x 5.2 x 1.04 inches` → 높이(mm). 적는 순서가 제각각이라 가장 긴 변. 읽지 못하면 0 */
    internal fun parseDimensions(text: String): Int {
        val unit = when {
            "inch" in text -> 25.4
            "centimeter" in text -> 10.0
            "millimeter" in text -> 1.0
            else -> return 0
        }
        val sides = NUMBER.findAll(text).map { it.value.toDouble() }.toList()
        return if (sides.size < 2) 0 else Math.round(sides.max() * unit).toInt().takeIf { it in 80..400 } ?: 0
    }

    private val NUMBER = Regex("""\d+(\.\d+)?""")

    /** 와이파이 로그인 화면 등 JSON 이 아닌 것이 오면 연결 문제로 */
    private fun parseJson(json: String) = try { JSONObject(json) } catch (e: org.json.JSONException) { throw IOException(e) }

    /** 책등 그림. 검색 결과에는 있는데 그림이 없으면(404) null 로 찾지 못한 것으로 본다(그 책에서 매번 멈추지 않게) */
    private fun image(url: String): ByteArray? = try { BookSearch.download(url) } catch (_: BookSearch.NotFound) { null }

    /** 검색 결과 한 권 */
    internal class Found(val title: String, val authors: List<String>, val spine: String?, val item: String?)

    private val TITLE = Regex("""<a\b[^>]*\bclass="bo3"[^>]*>(.*?)</a>""", RegexOption.DOT_MATCHES_ALL)
    private val AUTHOR = Regex("""<a\b[^>]*AuthorSearch=[^>]*>(.*?)</a>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val SPINE = Regex("""https?://image\.aladin\.co\.kr/[^"']*/SpineShelf/[^"']+""")
    private val ITEM = Regex("""wproduct\.aspx\?ItemId=(\d+)""", RegexOption.IGNORE_CASE)
    private val BRACKETS = Regex("""\([^)]*\)|\[[^\]]*]""")
    /** 저자 뒤에 붙는 말(`한강 지음` · `헤르만 헤세 저`) */
    private val ROLE = Regex("""\s+(지음|지은이|저|글|원작|저자)$""")

    @Throws(IOException::class)
    private fun search(query: String): List<Found> {
        val url = "https://www.aladin.co.kr/search/wsearchresult.aspx?SearchTarget=Book&SearchWord=" + URLEncoder.encode(query, "UTF-8")
        val html = String(BookSearch.download(url), Charsets.UTF_8)
        // 와이파이 로그인 화면 등 검색 결과가 아닌 쪽을 `없는 책` 으로 적지 않게
        if (!html.contains("AuthorSearch", ignoreCase = true) && !html.contains("검색결과")) throw IOException("not a result page")
        return parse(html)
    }

    internal fun parse(html: String): List<Found> = html.split("class=\"ss_book_box\"").drop(1).mapNotNull { box ->
        val title = TITLE.find(box)?.groupValues?.get(1)?.let(::plain) ?: return@mapNotNull null
        Found(title, AUTHOR.findAll(box).map { plain(it.groupValues[1]) }.toList(), SPINE.find(box)?.value?.replace("http://", "https://"), ITEM.find(box)?.groupValues?.get(1))
    }

    private fun plain(html: String) = Html.fromHtml(html, Html.FROM_HTML_MODE_LEGACY).toString().trim()

    private fun core(title: String) = title.replace(BRACKETS, " ").trim().ifEmpty { title.trim() }

    /** 검색어: 괄호를 뺀 제목과 첫 저자(`칼 세이건 지음, 홍승수 옮김` → `칼 세이건`) */
    internal fun query(title: String, author: String): String =
        (searchTitle(title) + " " + firstAuthor(author)).trim()

    private fun searchTitle(title: String) = core(title).substringBefore(':').ifBlank { core(title) }.trim()
    private fun firstAuthor(author: String) = author.split(',', '/', '·', '|', ';', '(').first().trim().replace(ROLE, "")

    private fun letters(s: String) = s.filter { it.isLetterOrDigit() }.lowercase()

    /**
     * 같은 책의 책등이 있는 결과. 제목이 같고([sameTitle], 괄호 속 판 이름은 빼고) 저자가 맞는 결과 가운데 책등이 있는 것, 특별판·큰글자판 같은 괄호가 없는 보통 판 먼저.
     * 여러 권 묶음(`[세트]`)은 뺀다. 저자를 모르는 책은 같은 제목의 결과가 모두 한 저자일 때만(다른 책의 책등을 붙이지 않게).
     */
    internal fun find(results: List<Found>, title: String, author: String): Found? =
        matches(results, title, author).filter { it.spine != null }.minByOrNull(::special)

    /** 특별판·큰글자판 같은 괄호가 붙은 판은 뒤로 */
    private fun special(r: Found) = if (BRACKETS.containsMatchIn(r.title)) 1 else 0

    private fun matches(results: List<Found>, title: String, author: String): List<Found> {
        val same = results.filter { "[세트]" !in it.title && sameTitle(core(it.title), core(title)) }
        val mine = letters(author)
        return if (mine.isEmpty()) same.takeIf { l -> l.map { letters(it.authors.firstOrNull().orEmpty()) }.distinct().size == 1 }.orEmpty()
        else same.filter { r -> r.authors.any { a -> letters(a).let { it.length >= 2 && (it in mine || mine in it) } } }
    }
}

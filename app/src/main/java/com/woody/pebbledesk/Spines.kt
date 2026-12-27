package com.woody.pebbledesk

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import java.io.File
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import org.json.JSONObject

/**
 * 책장 · 책 탑 위젯([BookcaseWidget])의 실제 책등 그림: YES24 종이책 검색([BookSearch.yes24])에서 찾아 `files/spines/<제목·저자 해시>.jpg` 에 둔다.
 * 그 위젯에 보이는 책의 제목·저자를 보내 찾고(묻지 않는다. 위젯의 `책등` 이 `제목` 이면 찾지 않는다, 2026-12-27 사용자 결정), 받은 그림은 다시 받지 않는다. 찾지 못한 책은 `<해시>.none` 을 남겨
 * [MISS_DAYS] 일 뒤에 다시 찾는다(연결 문제는 남기지 않고 다음 연결 때 다시). 그림이 없으면 위젯이 책등을 그린다.
 * 책의 실제 높이·쪽수·두께(뒤의 둘은 그린 책등의 두께)는 `<해시>.mm` 에 `209 484 30` 으로: YES24 상품 정보, 제목에 한글이 없는 외국 책은 Open Library(높이·쪽수만.
 * 외국 책의 책등 그림은 두 곳 다 없다).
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
    /** 마지막 요청에 든 책([key]): 받는 사이 위젯을 빼거나 `제목` 으로 바꾸면 빠진 책은 묻지 않는다 */
    @Volatile private var wanted = emptySet<String>()
    /** 받는 중(화면 스레드에서만) */
    internal var running = false
        private set
    /** 받은 것을 다시 그릴 지금 홈(받는 사이 홈이 새로 만들어지면 새 홈), 받는 중에 온 마지막 요청(끝나면 이어서). 화면 스레드에서만 */
    private var redraw: (() -> Unit)? = null
    private var waiting: (() -> Unit)? = null
    /** 책 하나 받기(시험에서 바꾼다) */
    internal var fetchBook: (Context, ShelfBook, Boolean) -> Boolean = ::fetchOne

    /** 저장한 책등: 그림의 가로·세로(px, 그림이 없으면 0)와 책의 실제 높이([mm]) · 쪽수([pages]) · 두께([thick] mm, 찾지 못했거나 아직 읽지 못했으면 0) */
    data class Size(val w: Int, val h: Int, val mm: Int, val pages: Int = 0, val thick: Int = 0) {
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
    /** 책의 실제 높이(mm)·쪽수·두께(mm). 모르는 값은 `0`. 있으면 다시 읽지 않는다 */
    private fun heightFile(context: Context, key: String) = File(dir(context), "$key.mm")

    /** 저장한 책등의 크기(그림도 높이도 없으면 null) */
    fun size(context: Context, key: String): Size? {
        val s = sizes.computeIfAbsent(key) {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            val f = file(context, key)
            if (f.isFile) BitmapFactory.decodeFile(f.path, o)
            // 그림이 없으면 -1 이 온다
            val info = runCatching { heightFile(context, key).readText().trim().split(' ').map { it.toInt() } }.getOrDefault(emptyList())
            Size(maxOf(0, o.outWidth), maxOf(0, o.outHeight), info.getOrElse(0) { 0 }, info.getOrElse(1) { 0 }, info.getOrElse(2) { 0 })
        }
        return s.takeIf { it != NONE }
    }

    /** 높이 [h] px 로 그릴 책등 그림([size] 는 원본 크기. 원본은 1200px 라 [h] 의 두 배가 안 되게 줄여 읽는다: 한 번에 크게 줄이면 글자가 깨진다) */
    fun load(context: Context, key: String, size: Size, h: Int): Bitmap? =
        BitmapFactory.decodeFile(file(context, key).path, BitmapFactory.Options().apply { inSampleSize = sample(size.h, h) })

    internal fun sample(from: Int, to: Int): Int {
        var s = 1
        while (from / (s * 2) >= maxOf(1, to)) s *= 2
        return s
    }

    /** YES24 에서 찾을 만한 책: 한국어 책(앱 언어가 한국어이거나 제목에 한글) */
    internal fun atYes24(book: ShelfBook, korean: Boolean) = korean || BookSearch.hasHangul(book.title)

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
        wanted = (first + rest).mapTo(HashSet(), ::key)
        redraw = onNew
        if (running) { waiting = { fetch(context, korean, first, rest, onNew) }; return }
        if (System.currentTimeMillis() < retryAt) return
        val app = context.applicationContext
        running = true
        pool.execute {
            try {
                for (part in listOf(first, rest)) {
                    var got = false
                    val ok = runCatching { part.distinctBy(::key).forEach { if (active && key(it) in wanted && fetchAgain(app, it, korean)) got = true } }.onFailure {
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

    /** 응답이 오지 않으면(시간 초과) 한 번만 다시: 한 번 끊겼다고 나머지 책을 다음에 홈으로 올 때까지 미루지 않게 */
    private fun fetchAgain(context: Context, book: ShelfBook, korean: Boolean): Boolean =
        try { fetchBook(context, book, korean) } catch (e: SocketTimeoutException) { if (active) fetchBook(context, book, korean) else throw e }

    /** 책 하나의 책등과 실제 높이·쪽수를 받는다. 새로 받은 것이 있으면 true, 이미 있거나 찾지 못했으면 false. 연결·검색처 문제면 예외(받은 데까지는 남는다) */
    private fun fetchOne(context: Context, book: ShelfBook, korean: Boolean): Boolean {
        var got = atYes24(book, korean) && fromYes24(context, book)
        val height = heightFile(context, key(book))
        // 외국 책: YES24(한국어 앱에서만 물어본다)에서 크기·쪽수를 찾지 못했으면 Open Library 에서 높이·쪽수만
        if (active && !BookSearch.hasHangul(book.title) && !height.isFile) {
            Thread.sleep(PACE_MS)
            val info = openLibraryInfo(book)
            height.writeText("$info")
            sizes.remove(key(book))
            got = got || info.known
        }
        return got
    }

    private fun fromYes24(context: Context, book: ShelfBook): Boolean {
        val key = key(book)
        val out = file(context, key)
        val none = noneFile(context, key)
        val height = heightFile(context, key)
        if (out.isFile || none.isFile && System.currentTimeMillis() - none.lastModified() in 0 until MISS_DAYS * 86_400_000L) return false
        Thread.sleep(PACE_MS)
        val results = BookSearch.yes24(query(book.title, book.author), "BOOK").map { Found(it.title, it.author.split(", "), it.id) }
        val same = matches(results, book.title, book.author)
        // 책등이 있는 판을 앞에서부터. 없으면 첫 판의 높이·쪽수만 쓴다(그린 책등의 크기)
        var item = same.firstOrNull()?.item
        var spine: ByteArray? = null
        for (r in same.take(TRIES)) {
            Thread.sleep(PACE_MS)
            spine = image(r.item) ?: continue
            item = r.item
            break
        }
        var got = false
        // 그림보다 먼저 적는다: 그림을 적으면 다시 오지 않는다
        if (!height.isFile && item != null) {
            Thread.sleep(PACE_MS)
            val info = pageInfo(item)
            got = info.known
            // 책등도 크기도 없으면 적지 않는다: 외국 책은 Open Library 에 묻고, 한국어 책(`크기확인중`)은 책등과 함께 30일 뒤 다시
            if (info.known || spine != null) height.writeText("$info")
            sizes.remove(key)
        }
        return saveSpine(context, key, spine) || got
    }

    /** 책등 그림 [bytes] 를 둔다. 없으면(null) 찾지 못한 것으로 적고 false */
    private fun saveSpine(context: Context, key: String, bytes: ByteArray?): Boolean {
        val none = noneFile(context, key)
        if (bytes == null) {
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

    /** 상품 정보 `쪽수, 무게, 크기` 줄의 값(`484쪽 | 686g | 135*209*30mm`, 가로*세로*두께. 두께는 없기도 하다) */
    private val INFO = Regex("""쪽수, 무게, 크기</th>\s*<td[^>]*>(.*?)</td>""", RegexOption.DOT_MATCHES_ALL)
    private val FORMAT = Regex("""\d{2,3}\s*[*xX×]\s*(\d{2,3})(?:\s*[*xX×]\s*(\d{1,3}))?\s*mm""")
    private val PAGES = Regex("""(\d[\d,]{0,5})\s*쪽""")

    /** 책의 높이(mm)·쪽수·두께(mm), 모르는 값은 0. 파일에는 [toString] 대로 적는다 */
    internal class Info(val mm: Int, val pages: Int, val thick: Int = 0) {
        val known get() = mm > 0 || pages > 0
        override fun toString() = "$mm $pages $thick"
    }

    /** 상품 페이지에서 읽은 크기·쪽수. 없거나 책 같지 않은 값은 0 */
    internal fun parseInfo(html: String): Info {
        val line = INFO.find(html)?.groupValues?.get(1) ?: return Info(0, 0)
        val format = FORMAT.find(line)?.groupValues
        return Info(
            format?.get(1)?.toInt()?.takeIf { it in 80..400 } ?: 0, PAGES.find(line)?.groupValues?.get(1)?.replace(",", "")?.toInt() ?: 0,
            format?.get(2)?.toIntOrNull()?.takeIf { it in 3..100 } ?: 0,
        )
    }

    /** 상품 [item] 의 크기와 쪽수. 상품 페이지는 권당 수백 KB 라 그 줄이 나올 때까지만 받는다 */
    private fun pageInfo(item: String): Info = try {
        parseInfo(String(BookSearch.downloadUntil("https://www.yes24.com/Product/Goods/$item") { INFO.containsMatchIn(String(it, Charsets.UTF_8)) }, Charsets.UTF_8))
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
            Found(d.optString("title"), (0 until (authors?.length() ?: 0)).map { authors!!.getString(it) }, d.getString("key"))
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

    /** 상품 [item] 의 책등 그림. 책등이 없는 책은 세로로 길지 않은 다른 그림(`준비 중`, 420×600)이 온다 → null */
    private fun image(item: String): ByteArray? {
        val bytes = try { BookSearch.download("https://image.yes24.com/goods/$item/SIDE/XL") } catch (_: BookSearch.NotFound) { return null }
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        return bytes.takeIf { isSpine(o.outWidth, o.outHeight) }
    }

    internal fun isSpine(w: Int, h: Int) = w > 0 && h >= 2 * w

    /** 검색 결과 한 권 */
    internal class Found(val title: String, val authors: List<String>, val item: String)

    /** 책등을 찾아볼 판의 수 */
    private const val TRIES = 3
    private val BRACKETS = Regex("""\([^)]*\)|\[[^\]]*]""")
    /** 여러 권을 묶은 상품 */
    private val BUNDLE = Regex("합본|세트")
    /** 저자 뒤에 붙는 말(`한강 지음` · `헤르만 헤세 저`) */
    private val ROLE = Regex("""\s+(지음|지은이|저|글|원작|저자)$""")

    private fun core(title: String) = title.replace(BRACKETS, " ").trim().ifEmpty { title.trim() }

    /** 검색어: 괄호를 뺀 제목과 첫 저자(`칼 세이건 지음, 홍승수 옮김` → `칼 세이건`) */
    internal fun query(title: String, author: String): String =
        (searchTitle(title) + " " + firstAuthor(author)).trim()

    private fun searchTitle(title: String) = core(title).substringBefore(':').ifBlank { core(title) }.trim()
    private fun firstAuthor(author: String) = author.split(',', '/', '·', '|', ';', '(').first().trim().replace(ROLE, "")

    private fun letters(s: String) = s.filter { it.isLetterOrDigit() }.lowercase()

    /**
     * 같은 책인 결과. 제목이 같고([sameTitle], 괄호 속 판 이름은 빼고) 저자가 맞는 것, 특별판·큰글자판 같은 괄호가 없는 보통 판 먼저.
     * 합본·세트는 뺀다. 이북은 권 번호 없이 파는 첫 권(『달러구트 꿈 백화점』, 종이책은 `… 1`)이 있어, 보통 판이 없으면 `제목 1` 을 특별판보다 먼저 본다.
     * 저자를 모르는 책은 같은 제목의 결과가 모두 한 저자일 때만(다른 책의 책등을 붙이지 않게).
     */
    internal fun matches(results: List<Found>, title: String, author: String): List<Found> {
        val firstVolume = searchTitle(title).takeIf { !it.last().isDigit() }?.let { "$it 1" }
        fun rank(found: String) = when {
            BUNDLE.containsMatchIn(found) && !BUNDLE.containsMatchIn(title) -> null
            sameTitle(core(found), core(title)) -> if (BRACKETS.containsMatchIn(found)) 2 else 0
            firstVolume != null && sameTitle(found, firstVolume) -> 1
            else -> null
        }
        val mine = letters(author)
        val same = results.filter { r ->
            rank(r.title) != null && (mine.isEmpty() || r.authors.any { a -> letters(a).let { it.length >= 2 && (it in mine || mine in it) } })
        }.sortedBy { rank(it.title) }
        val found = if (same.any { rank(it.title) == 0 }) same.filter { rank(it.title) != 1 } else same
        return if (mine.isEmpty() && found.map { letters(it.authors.firstOrNull().orEmpty()) }.distinct().size != 1) emptyList() else found
    }
}

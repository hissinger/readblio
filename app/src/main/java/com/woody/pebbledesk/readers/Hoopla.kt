package com.woody.pebbledesk.readers

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.Resources
import android.graphics.Rect
import android.net.Uri
import android.view.accessibility.AccessibilityNodeInfo
import com.woody.pebbledesk.Seen
import com.woody.pebbledesk.ShelfBook
import com.woody.pebbledesk.Storage
import com.woody.pebbledesk.WatchCore
import com.woody.pebbledesk.hasTitle
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.Locale

/**
 * Hoopla(`com.hoopladigital.android`, 미국·캐나다 공공도서관 대출. 5.1.1, 2026-12-29 에뮬에서 확인): 서재·홈·책 상세는 `MainActivity` 안의 Compose 라
 * 요소 이름이 패키지 없는 태그(`title_detail_title`)이고 눌러도 알림이 없다. 읽는 화면만 따로 `book.BookReaderActivity`(화면 캡처를 막는다).
 * 읽는 화면에는 책 제목이 없다(메뉴는 단추와 장 이름뿐, 목차에도 없다). 그래서 책은 열기 전 화면으로 안다([HooplaReader]). 고정 쪽 전자책만 메뉴에 제목이 있다.
 * - My Hoopla·홈의 읽기 단추로 열면 불러오는 화면이 덮이는 동안 **누른 칸만** 내용 바뀜 알림을 보낸다(그 표지가 불러오는 화면으로 커지는 전환). 그 알림의 요소가 누른 책이다.
 * - 글자는 기기 언어를 따른다(영어·스페인어·프랑스어·말레이어·타밀어·중국어, 5.1.1 의 앱 자원에서 꺼냄. 그 밖의 언어는 영어). 영어·스페인어·프랑스어 말고는 화면으로 확인하지 못했다.
 * - 받아 두지 않은 책을 열면 `MainActivity` 위에 불러오는 화면(표지와 닫기 단추뿐)이 받는 동안 떠 있다가 읽는 화면으로 넘어간다. [blank]
 * - My Hoopla › Borrows 의 빌린 책 줄 `myhoopla_borrowed_row_<순서>`: 제목 `title`·저자 `subtitle`·반납 `action_text`(`Returns in 4 days`)·표지 위 읽기 단추(설명 `Read`).
 *   줄을 누르면 책 상세, 단추를 누르면 바로 읽는 화면. 표지는 단추가 겹쳐 있어 자르지 않는다. 돌려준 책 줄(`myhoopla_returned_row_`)은 읽지 않는다.
 * - 홈 `Recently Borrowed` 등의 칸 `thumbnail`: 빌린 책이면 표지가 읽기 단추(`card_play_button_<번호>`, 안의 설명 `Read`)다. 제목 `title`, 그 아래 이름 없는 글자가 저자(만화는 `Issues 1-9`. 화면 아래에 걸리면 안 보인다).
 * - 책 상세: 제목 `title_detail_title`·저자 `artist_link_button`·표지(설명이 제목과 같은 그림)·대출 안내 `lending_message`(빌린 책이면 `Borrowed • Returns Jan 2`, [detailDueOf])·`Read` 단추 `action_button`. [detail]
 * - 진행률: 흐르는 글의 읽는 화면은 메뉴가 없어도 아래 왼쪽에 `Page 1 of 197`(`reader_book_location`), 메뉴에는 `book_location`.
 *   만화는 그림의 설명 `Comic page 1 of 285`(`comic_image`)와 메뉴의 `1/285`(`pagination`).
 * - 고정 쪽 전자책(그림책, 2026-12-29 한 권으로 확인): 열면 메뉴가 떠 있고 제목(`secondary_title`, 넓은 화면은 `compat_toolbar` 안 글자)과 `1 of 34`(`pagination`, 가로는 두 쪽씩 `1 of 18`)가
 *   보인다. 메뉴를 닫으면 웹 화면뿐이라 제목도 쪽도 없다.
 * - 만화(2026-12-29 한 권으로 확인): 권호가 있으면 저자가 없고, 상세의 부제는 `Issues 1-9`, My Hoopla 줄의 저자 자리는 `1-9`([issueOf]). 제목은 `Secret Wars: 1-9` 로.
 */
object Hoopla : ReaderApp(
    pkg = "com.hoopladigital.android", classPrefix = "com.hoopladigital.android",
    shelves = setOf("com.hoopladigital.android.MainActivity"),
    viewers = setOf("com.hoopladigital.android.book.BookReaderActivity"),
    titles = emptyList(), thumbs = emptyList(), authors = emptyList(), progress = null, due = null,
    viewerProgress = listOf("reader_book_location", "book_location", "pagination"), openOnViewer = true, needsInternet = true,
) {
    override fun newAdapter(): ReaderAdapter = HooplaReader(this)

    /**
     * 홈에서: 그 책의 번호를 알면 책 상세를 연다(`Read` 만 누르면 되고, 상세를 거치므로 빌린 책이 여럿이어도 어떤 책인지 안다).
     * 모르거나 BOOX 가 얼린 앱이면 앱을 연다. 읽는 화면을 두고 왔어도 같다: Hoopla 는 앱만 열어도 읽는 화면이 닫힌다(`singleTask`, 2026-12-29 에뮬)
     */
    override fun open(ctx: HomeContext, book: ShelfBook): OpenResult {
        val prefs = Storage.of(ctx.context).getSharedPreferences(WatchCore.WATCH_PREFS, Context.MODE_PRIVATE)
        val number = numberOf(prefs, book)?.takeIf { !ctx.frozen } ?: return OpenResult.Launch
        return OpenResult.Start(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.hoopladigital.com/title/$number")).setPackage(pkg))
    }

    /** 책의 번호: Hoopla 가 보여 준 제목으로 먼저, 없으면 지금 제목으로 */
    private fun numberOf(prefs: SharedPreferences, book: ShelfBook): String? =
        listOf(book.seenTitle, book.title).filter { it.isNotEmpty() }.firstNotNullOfOrNull { prefs.getString(numberPref(it), null) }?.takeIf { it.isNotEmpty() }

    /**
     * 홈의 빌린 책 칸들의 번호를 제목으로 기억한다(책을 처음 펴기 전에 보일 때가 많아 책 id 로 두지 않는다). 같으면 쓰지 않는다.
     * 제목이 같은데 번호가 다른 책을 보면 어느 책인지 가를 수 없어 비워 둔다(엉뚱한 책의 상세를 열지 않게, 앱만 연다)
     */
    internal fun rememberNumbers(prefs: SharedPreferences, slots: List<Slot>) {
        for (s in slots) {
            if (s.reads) rememberLine(prefs, s)
            val number = s.number?.takeIf { s.cell.title.isNotEmpty() } ?: continue
            val book = "${s.cell.title}\n${s.cell.author}"
            val before = prefs.getString(bookPref(number), null)
            // 저자 줄이 화면 아래로 잘린 칸이 아는 저자를 지우지 않게
            if (before != book && (before == null || s.cell.author.isNotEmpty())) prefs.edit().putString(bookPref(number), book).apply()
            val pref = numberPref(s.cell.title)
            when (prefs.getString(pref, null)) {
                null -> prefs.edit().putString(pref, number).apply()
                number, "" -> {}
                else -> prefs.edit().putString(pref, "").apply()
            }
        }
    }

    /**
     * 제목과 그 아래 줄마다 그 줄이 권호인지 저자인지와 만화인지를 기억한다. 홈의 칸·상세([Slot.told])는 권호를 `Issues` 로 알려 주지만 My Hoopla 의 줄은
     * 권호와 저자를 같은 자리에 표시 없이 보여 주기 때문이다
     */
    internal fun rememberLine(prefs: SharedPreferences, s: Slot) {
        if (!s.told || s.cell.title.isEmpty() || s.under.isEmpty()) return
        val value = "${s.cell.title}\n${s.cell.author}\n${when (s.comic) { true -> COMIC_MARK; false -> EBOOK_MARK; null -> "" }}"
        val pref = linePref(s)
        val before = prefs.getString(pref, null)
        // 종류가 가려진 칸이 아는 종류를 지우지 않게
        if (before != value && (before == null || s.comic != null)) prefs.edit().putString(pref, value).apply()
    }

    /**
     * 누른 칸의 책. 제목을 모르는 칸(권호 줄이 화면 아래로 잘린 만화)이라도 번호를 전에 본 책이면 그때의 제목·저자.
     * My Hoopla 의 줄은 제목 아래 줄이 홈·상세에서 본 것이면 그대로(숫자가 아닌 권호·저자·종류), 본 적이 없으면 저자를 비워 둔다(권호일 수 있다)
     */
    internal fun known(prefs: SharedPreferences, slot: Slot): Slot {
        if (slot.cell.title.isEmpty()) {
            val (title, author) = slot.number?.let { prefs.getString(bookPref(it), null) }?.split('\n', limit = 2) ?: return slot
            return slot.copy(cell = slot.cell.copy(title = title, author = author))
        }
        if (slot.told || slot.comic == true) return slot
        val (title, author, kind) = prefs.getString(linePref(slot), null)?.split('\n')?.takeIf { it.size == 3 } ?: return slot.copy(cell = slot.cell.copy(author = ""))
        return slot.copy(cell = slot.cell.copy(title = title, author = author), comic = when (kind) { COMIC_MARK -> true; EBOOK_MARK -> false; else -> null })
    }

    private fun linePref(s: Slot) = "hoopla_line_${s.name.lowercase()}\n${s.under}"

    private fun bookPref(number: String) = "hoopla_book_$number"

    /** 권호까지 글자 그대로(같은 만화의 다른 권은 번호가 다르다) */
    private fun numberPref(title: String) = "hoopla_title_${title.trim().lowercase()}"

    /** 상세의 표지는 넘기는 화면 안에 있어, 찍은 뒤에도 같은 자리에 있을 때만 자른다 */
    override val recheckCovers get() = true

    /** 빌린 책 가운데 글로 읽는 것(읽기 단추가 있는 칸): My Hoopla 의 줄은 반납일(저자 자리는 권호일 수 있어 쓰지 않는다), 홈의 칸은 저자. 표지는 없다. 책 상세를 보고 있으면 그 책의 반납일(표지는 [DetailReader] 가 자른다) */
    override fun shelfCells(root: AccessibilityNodeInfo): List<Cell> = cells(root).filter { it.reads && it.cell.title.isNotEmpty() && (it.told || it.cell.due >= 0) }
        .map { if (it.told) it.cell else it.cell.copy(author = "") } + listOfNotNull(detail(root)?.takeIf { it.due >= 0 }?.copy(thumb = null))

    /** 내용 바뀜 알림의 요소 [source] 가 읽는 책의 칸(My Hoopla 의 빌린 책 줄·홈의 칸)이면 그 칸 */
    internal fun slotOf(source: AccessibilityNodeInfo): Slot? =
        source.takeIf { n -> n.viewIdResourceName.let { it != null && (it == CARD || it.startsWith(BORROWED_ROW)) } }?.let(::cellOf)

    /** 내용 바뀜 알림의 요소 [n] 이 불러오는 화면의 닫기 단추인가(이름 없는 단추. 창의 닫기·상세의 뒤로는 이름이 있다) */
    internal fun loadingClose(n: AccessibilityNodeInfo): Boolean = n.viewIdResourceName == null && n.text.isNullOrEmpty() &&
        n.className?.endsWith("Button") == true && n.contentDescription?.let(::plain) in CLOSE

    /** 반납 `Returns in 4 days`·`Retour dans 4 jours` → 그날, 시간·분이 남았으면 오늘. 모르면 -1 */
    internal fun dueOf(text: String): Long {
        val today = LocalDate.now().toEpochDay()
        DAYS.find(text)?.let { return today + it.groupValues[1].toLong() }
        return if (HOURS.containsMatchIn(text)) today else dueDate(text)
    }

    /**
     * 책 상세의 반납 `Returns Jan 2` → 그날, 하루가 안 남았으면 `Returns in 5 hours.` → 오늘. 반납이 아니면 -1. 같은 자리에 예약한 책의 `Expected Jan 5` 도 나오므로
     * 반납 문구와 통째로 같을 때만 읽는다. 날짜는 Hoopla 가 기기 언어의 `MMM d`(연도 없음)로 적으므로(5.1.1 앱 코드), 오늘부터의 날을 같은 꼴로 만들어 맞춰 본다
     */
    internal fun detailDueOf(text: String, today: LocalDate = LocalDate.now(), locales: List<Locale> = deviceLocales()): Long {
        if (RETURNS_SOON.matches(text)) return today.toEpochDay()
        val shown = RETURNS_ON.firstNotNullOfOrNull { it.matchEntire(text)?.groupValues?.get(1) } ?: return -1
        val zone = ZoneId.systemDefault()
        for (locale in locales) {
            val format = SimpleDateFormat("MMM d", locale)
            for (i in 0..MAX_LOAN_DAYS) {
                val day = today.plusDays(i)
                // 자정이 없는 날(서머타임)에도 그날이게 낮으로
                if (plain(format.format(Date.from(day.atTime(12, 0).atZone(zone).toInstant()))) == shown) return day.toEpochDay()
            }
        }
        return -1
    }

    private fun deviceLocales(): List<Locale> = Resources.getSystem().configuration.locales.let { l -> List(l.size()) { l[it] } }

    /**
     * 칸 하나: 읽기 단추가 있는가와 책 번호(홈의 칸의 단추 이름 `card_play_button_<번호>` 에만 있다. My Hoopla 의 줄은 null).
     * [name]·[under] 는 화면의 제목과 그 아래 줄(권호는 숫자만), [told] 는 그 줄이 권호인지 저자인지 알려 주는 칸인가(홈의 칸·상세),
     * [comic] 은 만화인가(모르면 null), [key] 는 요소 번호([nodeKey])
     */
    internal data class Slot(
        val cell: Cell, val reads: Boolean, val number: String?,
        val name: String = "", val under: String = "", val told: Boolean = false, val comic: Boolean? = null, val key: Long? = null,
    )

    /**
     * 빌린 책 줄·홈의 칸 모두와, 그 칸에 읽기 단추가 있는가. 어떤 책인지 모르는 칸은 제목이 비어 있다: 화면 끝에 걸려 글자가 안 보이는 칸
     * (단추는 눌린다), 몇 권인지 모르는 만화 칸, 제목이 `…` 로 잘린 칸
     */
    internal fun cells(root: AccessibilityNodeInfo): List<Slot> {
        val found = mutableListOf<Slot>()
        fun walk(n: AccessibilityNodeInfo, depth: Int) {
            if (n.isWebView()) return
            val id = n.viewIdResourceName
            if (id != null && (id == CARD || id.startsWith(BORROWED_ROW))) {
                found += cellOf(n)
                return
            }
            if (depth < DEEP_WALK_DEPTH) for (i in 0 until n.childCount) n.getChild(i)?.let { walk(it, depth + 1) }
        }
        walk(root, 0)
        return found
    }

    /**
     * 인터넷이 없을 때의 받은 책 목록(`Downloads`, 2026-12-29 에뮬)인가. 줄을 눌러도 상세가 없고, ▶ 를 눌러도 그 줄이 알림을 보내지 않아 여기서 연 책은 모른다
     * (고정 쪽 전자책만 메뉴의 제목으로 안다). 만화도 권호 없이 저자만 보인다
     */
    internal fun offline(root: AccessibilityNodeInfo): Boolean = hasId(root, "offline_container", DEEP_WALK_DEPTH)

    /** [n] 이나 그 아래 [depth] 단계 안에 요소 이름 [id] 가 있는가 */
    private fun hasId(n: AccessibilityNodeInfo, id: String, depth: Int): Boolean =
        n.viewIdResourceName == id || (depth > 0 && (0 until n.childCount).any { i -> n.getChild(i)?.let { hasId(it, id, depth - 1) } == true })

    private fun cellOf(cell: AccessibilityNodeInfo): Slot {
        val texts = mutableMapOf<String, String>()
        var reads = false
        var number: String? = null
        fun walk(n: AccessibilityNodeInfo, depth: Int) {
            if (n.contentDescription?.let(::plain) in READ) reads = true
            val id = n.viewIdResourceName
            if (id != null && id.startsWith(PLAY_BUTTON)) number = id.removePrefix(PLAY_BUTTON).takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
            val text = n.text?.let(::plain)
            // 홈의 칸은 제목 다음의 저자·권호에 이름이 없다
            if (!text.isNullOrEmpty()) (id ?: "subtitle".takeIf { "title" in texts })?.let { texts.putIfAbsent(it, text) }
            if (depth < WALK_DEPTH) for (i in 0 until n.childCount) n.getChild(i)?.let { walk(it, depth + 1) }
        }
        walk(cell, 0)
        val under = texts["subtitle"].orEmpty()
        val row = cell.viewIdResourceName != CARD
        val kind = texts["kind_label"]?.let(::comicKind)
        // 전자책이면 아래 줄이 `Issues …` 여도 권호가 아니다
        val issue = if (kind == false) null else issueOf(under, row)
        // 만화는 제목 아래 줄이 권호나 저자다. 그 줄이 안 보이면(화면 끝·아래 메뉴에 가림) 권호를 빠뜨린 제목일 수 있다. 긴 제목은 `…` 로 잘려 있다
        val known = under.isNotEmpty() || (!row && kind == false)
        val title = texts["title"]?.takeIf { known && !it.endsWith("…") }?.let { withIssue(it, issue) }.orEmpty()
        val found = Cell(title, if (issue == null) under else "", -1, dueOf(texts["action_text"].orEmpty()), null, cell.bounds())
        return Slot(found, reads, number.takeIf { reads }, texts["title"].orEmpty(), issue ?: under, told = !row,
            comic = if (issue != null) true else kind, key = nodeKey(cell))
    }

    /** 종류 글자(`Comic`·`eBook`)가 만화인가. 다른 종류나 모르는 글자면 null */
    private fun comicKind(text: String): Boolean? = when (text.lowercase()) { in COMIC -> true; in EBOOK -> false; else -> null }

    /** 열린 읽는 화면이 만화인가(그림의 쪽), 흐르는 글의 전자책이면 false. 불러오는 중이거나 고정 쪽 전자책이면 null */
    internal fun comicShown(windows: AppWindows): Boolean? {
        fun shown(id: String) = windows.all.any { it.byId(pkg, id).isNotEmpty() }
        return if (shown("comic_image")) true else if (shown("reader_book_location")) false else null
    }

    /**
     * 만화의 권호: 상세의 제목 아래와 홈의 칸은 `Issues 1-9`·`Issue 1`, My Hoopla 의 줄([row])은 숫자만 `1-9`. 권호가 아니면(저자·전자책의 부제) null.
     * 권호 없이 저자만 있는 만화도 있다(`Dog Man`·일본 만화. 권수는 제목 안에 `Vol. 1`. 줄·칸 모두 권호가 비어 있을 때만 저자를 보여 준다: 만화 목록과 앱 코드에서 확인, 2026-12-29).
     * 제목이 같은 다른 권이 한 책이 되지 않게 제목 뒤에 `: 1-9` 로 붙인다([withIssue], 부제가 다르면 다른 책)
     */
    internal fun issueOf(text: String, row: Boolean = false): String? = (if (row) ROW_ISSUE else ISSUE).matchEntire(text)?.groupValues?.get(1)

    private fun withIssue(title: String, issue: String?) = if (issue == null) title else "$title: $issue"

    /** 책 상세. 표지·반납일은 전자책·만화만. 표지는 설명이 제목과 같은 그림, 제목 바로 다음 글자가 부제(만화는 권호) */
    fun detail(root: AccessibilityNodeInfo): Cell? = detailSlot(root)?.cell

    internal fun detailSlot(root: AccessibilityNodeInfo): Slot? {
        var comic: Boolean? = null
        var title: String? = null
        var author: String? = null
        var under: String? = null
        var due = -1L
        val images = mutableListOf<Pair<String, Rect>>()
        fun walk(n: AccessibilityNodeInfo, depth: Int, lending: Boolean) {
            if (n.isWebView()) return
            // 종류는 제목 앞에 이름 없는 글자로 있다
            if (title == null && comic == null) comic = n.text?.let(::plain)?.let(::comicKind)
            if (title != null && under == null) under = n.text?.let(::plain)?.takeIf(String::isNotEmpty)
            when (n.viewIdResourceName) {
                "title_detail_title" -> if (title == null) title = n.text?.let(::plain)?.takeIf(String::isNotEmpty)
                "artist_link_button" -> if (author == null) author = n.text?.let(::plain)
            }
            if (n.className?.endsWith("ImageView") == true) n.contentDescription?.let { images += plain(it) to n.bounds() }
            val inLending = lending || n.viewIdResourceName == "lending_message"
            if (inLending && due < 0) n.text?.let { due = detailDueOf(plain(it)) }
            if (depth < DEEP_WALK_DEPTH) for (i in 0 until n.childCount) n.getChild(i)?.let { walk(it, depth + 1, inLending) }
        }
        walk(root, 0, lending = false)
        val name = title ?: return null
        // 같은 제목의 오디오북·영화의 표지·반납일이 읽는 책에 붙지 않게, 전자책·만화의 상세만
        val readable = comic != null
        val cover = images.firstOrNull { it.first == name }?.second?.takeIf { readable && usableCover(it) }
        // 전자책의 부제는 `Issues and Debates` 처럼 시작해도 권호가 아니다
        val issue = if (comic == false) null else under?.let(::issueOf)
        val cell = Cell(withIssue(name, issue), author.orEmpty(), -1, if (readable) due else -1, cover, Rect())
        return Slot(cell, reads = false, number = null, name, issue ?: author.orEmpty(), told = true, comic = if (issue != null) true else comic)
    }

    /**
     * 읽는 화면의 쪽을 진행률로: 흐르는 글 `Page 1 of 197`, 만화는 메뉴의 `1/285` 나 보이는 그림의 설명 `Comic page 1 of 285. Double tap …`(메뉴 없이도).
     * 책을 불러오는 동안은 비어 있다. 제목은 고정 쪽 전자책의 메뉴에만 있다([fixedTitle])
     */
    override fun readViewer(windows: AppWindows): ViewerInfo {
        fun nodes(id: String) = windows.all.flatMap { it.byId(pkg, id) }
        val progress = viewerProgress.firstNotNullOfOrNull { id -> nodes(id).firstNotNullOfOrNull { n -> n.text?.let(::pagesOf) } }
            // 넘기는 묶음은 옆 쪽의 그림도 미리 만들어 둔다: 화면에 보이는 것만
            ?: nodes("comic_image").firstNotNullOfOrNull { n -> n.takeIf { it.isVisibleToUser }?.contentDescription?.let(::pagesOf) }
        val title = (nodes("secondary_title") + nodes("compat_toolbar")).firstNotNullOfOrNull(::fixedTitle)
        return ViewerInfo(title, "", progress ?: -1)
    }

    /** 고정 쪽 전자책 메뉴의 제목: 제목 글자 자체거나, 위 막대 안의 글자(단추 `RESTART` 는 빼고) */
    internal fun fixedTitle(bar: AccessibilityNodeInfo): String? {
        fun walk(n: AccessibilityNodeInfo, depth: Int): String? {
            if (n.className?.endsWith("Button") == true) return null
            n.text?.let(::plain)?.takeIf(String::isNotEmpty)?.let { return it }
            return if (depth == 0) null else (0 until n.childCount).firstNotNullOfOrNull { i -> n.getChild(i)?.let { walk(it, depth - 1) } }
        }
        return walk(bar, TOOLBAR_DEPTH)
    }

    /** 글자가 하나도 없는 화면인가: 화면이 넘어가는 중이거나 책을 받아 여는 화면(표지와 닫기 단추뿐. 빌리기·지우기 창은 글자가 있다) */
    internal fun blank(n: AccessibilityNodeInfo, depth: Int = 0): Boolean =
        n.text.isNullOrBlank() && (depth >= DEEP_WALK_DEPTH || (0 until n.childCount).all { i -> n.getChild(i)?.let { blank(it, depth + 1) } != false })

    /** 자를 만한 상세 표지: 그림책은 정사각이거나 옆으로 길어 공통 규칙([usableThumb], 세로로 긴 것만) 대신, 위가 화면 끝에 걸리지 않고 너무 작거나 납작하지 않은 것 */
    override fun usableCover(r: Rect) = r.top > 0 && r.width() >= MIN_COVER_PX && r.height() >= MIN_COVER_PX && r.height() >= r.width() * MIN_RATIO

    /** `Page 13 of 41`·`13 of 41`·`13/41` → 31(버림). 쪽이 아니면(`Last page in chapter`) null */
    internal fun pagesOf(text: CharSequence): Int? =
        (PAGE_OF.find(text) ?: PAGE_ZH.find(text))?.let { pagePercent(it.groupValues[1], it.groupValues[2], roundUp = false) }?.takeIf { it >= 0 }

    /** [root] 가 읽는 화면의 창인가(화면 이름이 바뀌기 전에 먼저 맨 앞에 온다). `MainActivity` 는 Compose 뿐이라 이 요소가 없다 */
    internal fun readerWindow(root: AccessibilityNodeInfo): Boolean = hasId(root, "$pkg:id/action_bar_root", WINDOW_DEPTH)

    /** 창 뿌리에서 `action_bar_root` 까지의 깊이(실제는 1) */
    private const val WINDOW_DEPTH = 2

    private const val BORROWED_ROW = "myhoopla_borrowed_row_"
    private const val CARD = "thumbnail"
    private const val PLAY_BUTTON = "card_play_button_"
    /** 읽기 단추의 설명(언어마다. 프랑스어는 듣기·보기 단추도 `Lire`) */
    private val READ = setOf("Read", "Leer", "Lire", "Baca", "படிக்கவும்", "阅读")
    /** 상세의 표지는 짧은 변도 이보다 크다(300dpi 에서 380px 남짓) */
    private const val MIN_COVER_PX = 200
    private const val MIN_RATIO = 0.6f
    /** `compat_toolbar` 에서 제목 글자까지의 깊이(실제는 2) */
    private const val TOOLBAR_DEPTH = 3
    private val CLOSE = setOf("Close", "Cerrar", "Fermer", "Tutup", "மூடவும்", "关闭")
    private val PAGE_OF = Regex("""(\d+)\s*(?:of|de|sur|daripada|/)\s*(\d+)""", RegexOption.IGNORE_CASE)
    private val PAGE_ZH = Regex("""第\s*(\d+)\s*页，共\s*(\d+)\s*页""")
    private val DAYS = Regex("""(\d+)\s*(?:days?|días?|jours?|hari|நாள|天)""", RegexOption.IGNORE_CASE)
    private val HOURS = Regex("""\d+\s*(?:hours?|minutes?|horas?|minutos?|heures?|jam|minit|மணி|நிமிட|小时|分钟)""", RegexOption.IGNORE_CASE)
    /** 상세의 반납 문구(언어마다, `title_details_status_returns_on`) */
    private val RETURNS_ON = listOf("Returns (.+)", "Devoluciones (.+)", "Retour le (.+)", "Pemulangan (.+)", "(.+) அன்று திருப்பித் தரப்படுகிறது", "归还时间：(.+)").map(::Regex)
    /** 상세의 하루가 안 남은 반납(`title_details_status_returns_in_hours`·`_minutes`) */
    private val RETURNS_SOON = Regex("""(?:(?:Returns in|Devolución en|Retour dans|Pemulangan dalam) \d+ (?:hours?|minutes?|horas?|minutos?|heures?|jam|minit)|\d+ (?:மணி|நிமிட)\S* திருப்பித் தருகிறது|\d+ (?:小时|分钟)后归还)\.?""")
    /** 상세의 반납일을 찾아보는 날수(대출은 길어야 몇 주) */
    private const val MAX_LOAN_DAYS = 90L
    private val EBOOK = setOf("ebook", "libro electrónico", "livre électronique", "e-buku", "மின்னூல்", "电子书")
    private val COMIC = setOf("comic", "cómic", "bande dessinée", "komik", "படக்கதை", "漫画")
    private const val COMIC_MARK = "c"
    private const val EBOOK_MARK = "e"
    private val ISSUE = Regex("""(?:Issues?|Publicaci(?:ón|ones)|Numéros?|Isu|வெளியீடு(?:கள்)?|期次)\s+(.+)""")
    private val ROW_ISSUE = Regex("""(\d[\d\s,&–—-]*)""")
}

/**
 * Hoopla 의 판단: 상세의 `Read` 로 연 책은 그 상세의 책([DetailReader]). My Hoopla·홈의 읽기 단추는 누름 알림이 없지만, 불러오는 화면이
 * 덮이는 동안 누른 칸만 내용 바뀜 알림을 보내므로(Hoopla 가 누른 책의 번호와 같은 칸에만 표지가 커지는 전환을 건다, 앱 코드) 그 칸의 책이다([tapped]).
 * 기기가 느려 알림의 요소를 못 얻으면 알림에 든 요소 번호로 앞서 화면에서 본 칸을 찾는다([slots]). 그 알림이 없거나 칸의 제목을 모르면 책 모름으로 둔다(짐작하지 않는다).
 * 확인: 번호로 찾은 칸과 알림의 칸이 다르거나, 누른 책의 종류와 열린 읽는 화면(만화·전자책)이 다르면 책 모름. 고정 쪽 전자책은 메뉴 제목의 책으로 연 때부터 바로잡는다([onViewer]).
 */
class HooplaReader(app: ReaderApp) : DetailReader(app, clickOnly = true, Hoopla::detail) {
    /** 불러오는 화면이 덮인 동안 알림을 보낸 칸 */
    private var tapped: Hoopla.Slot? = null
    /** 지금 서재 화면에서 본 칸들(요소 번호 → 칸). 읽는 화면에 들어가면 비운다: 돌아오면 같은 줄에 다른 책이 올 수 있다 */
    private val slots = HashMap<Long, Hoopla.Slot>()
    /** 읽는 화면이 열린 뒤 아직 확인하지 않은 것: 책을 편 것으로 적은 때와, 누른 칸의 책이 만화인가 */
    private var openedAt: Long? = null
    private var pressedComic: Boolean? = null
    /** 불러오는 화면의 닫기 단추가 알림을 보냈다: 그 뒤 칸의 알림은 누른 칸이다 */
    private var loading = false
    /**
     * [loading] 이 닫기 단추를 본 것이 아니라 칸의 화면에서 처음 보는 요소의 알림을 못 읽은 것이다(기기가 느리면 닫기 단추도 못 읽는다). 목록을 미는 중일 수도
     * 있어 더 엄하게 본다: 읽기 단추가 있는 칸만, 칸의 화면에서 바로 열렸고 알림 뒤 [UNSURE_MS] 안일 때만. 누른 칸의 알림은 늘 오므로 그 전에 다른 칸의 알림이 섞였으면 [unclear] 다
     */
    private var unsure = false
    private var tappedAt = 0L
    /** 서로 다른 칸이 알림을 보냈다: 어느 것을 눌렀는지 모른다 */
    private var unclear = false
    /** 지금 글자 없는 화면([Hoopla.blank])인가: 책을 여는 중이다(받아 두지 않은 책은 느린 네트워크에서 수십 초) */
    private var blank = false
    /**
     * 불러오는 화면을 봤는데 칸이 있는 화면으로 돌아온 때. 열기를 그만둔 것일 수도, 불러오는 화면이 걷히고 읽는 화면이 뜨기 직전에 뒤의 화면이 잠깐
     * 보인 것일 수도 있다(느린 에뮬에서 0.03~0.5초). 그래서 [RETURN_MS] 안에 읽는 화면이 열리면 누른 칸을 그대로 쓰고, 지나면 그만둔 것이라 잊는다
     */
    private var returnedAt: Long? = null
    /** 상세·칸이 있는 화면 가운데 마지막으로 본 것이 책 상세인가(여는 중인 책이 그 상세의 책인가) */
    private var fromDetail = false
    /** 마지막으로 본 것이 칸이 있는 화면인가: 상세를 닫고 왔으니 그 상세의 책이 아니다 */
    private var fromCells = false
    private var lastNote = 0L

    /**
     * 불러오는 화면의 닫기 단추가 먼저, 바로 뒤에 누른 칸이 알림을 보낸다. 그때 창 뿌리를 읽으면 아직 앞 화면이라(2026-12-29 에뮬) 화면이 아니라
     * 알림의 순서로 가른다: 닫기 단추 앞의 칸 알림은 목록을 밀거나 표지를 받은 것이다. 닫기 단추의 알림은 열 때마다 한 번이라 그때마다 새로 시작한다
     * (열다 그만둔 책은 다음에 열 때 잊는다. 기기가 느리면 몇 초씩 늦으므로 시간으로는 가르지 않는다)
     */
    override fun onContent(ctx: AppContext, key: () -> Long?, source: () -> AccessibilityNodeInfo?) {
        if (ctx.screen !in app.shelves) return
        val n = source()
        if (n != null && Hoopla.loadingClose(n)) { forgetOpening(); loading = true; return }
        if (!loading) {
            if (n == null && fromCells && key()?.let { it !in slots } == true) { loading = true; unsure = true }
            return
        }
        // 누른 칸을 모른 채 목록이 다시 보인 뒤의 알림은 목록이 바뀐 것일 수 있다(방금 연 책이 맨 앞으로 옮겨진다)
        if (tapped == null && returnedAt != null) return
        val read = n?.let(Hoopla::slotOf)?.let { Hoopla.known(ctx.prefs, it) }
        val seen = key()?.let(slots::get)?.let { Hoopla.known(ctx.prefs, it) }
        val slot = read?.takeIf { it.cell.title.isNotEmpty() } ?: seen ?: read ?: return
        if (unsure && !slot.reads) return
        if (listOfNotNull(tapped, seen).any { differs(it.cell, slot.cell) }) unclear = true
        tapped = slot
        tappedAt = ctx.now
    }

    private fun differs(a: Cell, b: Cell) = a.title != b.title || (a.author != b.author && a.author.isNotEmpty() && b.author.isNotEmpty())

    /** 지금 화면이 여는 중인지·상세인지와 홈의 책 번호를 적어 둔다 */
    private fun note(ctx: AppContext) {
        val root = ctx.root ?: return
        if (Hoopla.readerWindow(root)) return
        val opening = blank
        blank = Hoopla.blank(root)
        // 돌아온 뒤 닫기 단추의 알림 없이 또 불러오는 화면이다: 다른 책을 여는 것일 수 있다
        if (blank) { if (returnedAt != null) forgetOpening(); return }
        val cells = Hoopla.cells(root)
        Hoopla.rememberNumbers(ctx.prefs, cells)
        // 읽지 않고 오래 둘러보면 지나간 칸이 쌓인다
        if (slots.size > MAX_SLOTS) slots.clear()
        for (s in cells) s.key?.let { slots[it] = s }
        val shown = Hoopla.detailSlot(root)?.also { Hoopla.rememberLine(ctx.prefs, it) }
        val detail = shown != null
        // 그 목록에는 칸도 상세도 없으므로 다른 화면에서는 훑지 않는다
        val offline = !detail && cells.isEmpty() && Hoopla.offline(root)
        // 칸이 있는 화면에서 상세로 들어갔다: 앞서 누른 칸은 열다 그만둔 것이다(불러오는 화면을 못 읽을 만큼 빨리)
        val entered = detail && fromCells
        if (detail || offline || cells.isNotEmpty()) { fromDetail = detail; fromCells = !detail }
        if (entered || offline) forgetOpening()
        else if (opening) { if (fromCells) returnedAt = ctx.now else forgetOpening() }
        else if (gaveUp(ctx)) forgetOpening()
    }

    private fun gaveUp(ctx: AppContext) = returnedAt?.let { ctx.now - it >= RETURN_MS } == true

    private fun forgetOpening() { tapped = null; unclear = false; loading = false; unsure = false; returnedAt = null }

    /** 상세의 `Read` 로 연 책을 여는 동안은 그 상세를 잊지 않는다 */
    override fun keepsHidden(ctx: AppContext, gone: Long): Boolean = fromDetail && blank

    override fun onShelfLive(ctx: AppContext, force: Boolean) {
        // 바탕보다 먼저: 여는 중인지([blank]) 알아야 바탕이 상세를 잊지 않는다
        val now = ctx.now
        if (force || now - lastNote >= THROTTLE_MS) {
            lastNote = now
            note(ctx)
        }
        super.onShelfLive(ctx, force)
    }

    override fun onShelf(ctx: AppContext) {
        note(ctx)
        super.onShelf(ctx)
    }

    override fun onEnterViewer(ctx: AppContext, from: String?, again: Boolean) {
        if (gaveUp(ctx)) forgetOpening()
        val slot = tapped?.takeIf { !unsure || (fromCells && ctx.now - tappedAt < UNSURE_MS) }
        val cell = slot?.cell
        var pressed: Boolean? = null
        if (from in app.shelves) {
            // 누른 칸은 방금 닫은 다른 책의 상세보다 먼저다. 어느 칸인지 모르면(기기가 멈칫해 알림의 요소를 못 읽음) 그 상세의 책도 아니다
            if (cell != null && !unclear && cell.title.isNotEmpty()) { clicked = cell to ctx.now; pressed = slot.comic }
            else if (cell != null || fromCells) beforeOpened(ctx)
        }
        forgetOpening()
        slots.clear()
        super.onEnterViewer(ctx, from, again)
        // 편 책을 적은 뒤의 때: 바로잡을 때 앞의 기록보다 이르지 않게
        if (from in app.shelves) { openedAt = ctx.now; pressedComic = pressed } else if (!again) { openedAt = null; pressedComic = null }
        blank = false
        fromDetail = false
        fromCells = false
    }

    /** 연 책을 읽는 화면으로 한 번 확인한 뒤 바탕대로(진행률) */
    override fun onViewer(ctx: AppContext) {
        openedAt?.let { check(ctx, it) }
        super.onViewer(ctx)
    }

    private fun check(ctx: AppContext, at: Long) {
        val windows = ctx.windows()
        val title = app.readViewer(windows).title
        if (title != null) {
            openedAt = null
            if (ctx.recorder.recordedBook(ctx.pkg)?.hasTitle(title) != true) ctx.opened(Seen(title, ""), at)
            return
        }
        val comic = Hoopla.comicShown(windows) ?: return
        openedAt = null
        if (pressedComic != null && pressedComic != comic) ctx.unknown(at)
    }

    private companion object {
        /** 닫기 단추를 못 읽었을 때, 칸의 알림 뒤 이보다 늦게 열린 읽는 화면은 그 칸의 책으로 보지 않는다 */
        const val UNSURE_MS = 15_000L
        /** [returnedAt] 뒤 이 안에 읽는 화면이 열려야 그 책을 연 것이다(그사이 다른 책을 눌러 열 수는 없을 만큼 짧게) */
        const val RETURN_MS = 2_000L
        /** 기억하는 칸이 이보다 많으면 비우고 지금 화면의 칸부터 다시(한 화면은 십여 칸) */
        const val MAX_SLOTS = 300
    }
}

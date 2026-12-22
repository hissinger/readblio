package com.woody.pebbledesk.readers

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import com.woody.pebbledesk.Seen
import com.woody.pebbledesk.WatchLog
import com.woody.pebbledesk.hasTitle
import com.woody.pebbledesk.normTitle

/**
 * ComicDrive(만화 리더, 3.38. Play 라이선스 확인이 있어 Play 에서 받은 것만 뜬다): 책 한 권은 ComicDrive 가 묶은 시리즈 하나다(권마다 따로 책을 만들지 않는다.
 * Mihon·Kotatsu 의 작품과 같게, 2026-12-21 사용자 결정). 시리즈가 없는 만화는 파일 하나가 한 권이다. ComicDrive 는 ComicInfo 의 Series 나
 * 파일 이름(`Moon Knight 01`)으로 시리즈를 묶는다(`원피스 01권` 은 묶지 않는다, 2026-12-21 에뮬레이터).
 * 액티비티가 `MainActivity` 하나이고 모든 화면이 Compose 라 요소 이름이 없고 눌러도 알림이 없다. 읽는 화면은 테스트 태그 `reader` 가 붙은 요소가 있는 동안이다([showsViewer]).
 * 글자는 앱 언어마다 달라 ComicDrive 의 문자열 자원으로 가른다([Texts]).
 * - 만화 상세(라이브러리·최근 추가됨·계속 읽기의 작은 칸을 누르면 뜬다): 표지(설명 `표지 보기`) 뒤에 만화 이름, 시리즈 이름, `이슈 2`, 작가가 이어지고
 *   아래 시리즈 칸에 시리즈 이름과 `전체 2권 중 1권`. `읽기` 를 누르면 읽는 화면이 열린다.
 * - 시리즈 화면: 표지 뒤에 시리즈 이름, `2개 이슈`, `2권 중 1권 읽음`, 그 아래 이슈 줄마다 `이슈 1`·만화 이름.
 * - 시작 화면의 계속 읽기 큰 칸: 표지, 시리즈 이름, 만화 이름, `8페이지 중 1페이지`, `계속 읽기` 단추(상세 없이 바로 읽는 화면).
 * 이 셋을 책 상세로 보고([DetailReader]) 보이는 만화 이름 → 시리즈 이름을 기억해 둔다([ComicDriveReader]: 서비스가 남기는 값에).
 * 상세 없이 열린 읽는 화면(다른 앱에서 파일로 연 만화. 처음 조사 때는 폴더 화면의 칸도 그랬고, 2026-12-21 다시 볼 때는 상세를 거쳤다)은 책 모름이었다가, 읽는 화면 가운데를 눌러 메뉴를 띄우면 위 막대의 만화 이름(시리즈 이름은 없다)을 기억한
 * 시리즈로 바꿔 연 때부터 그 책에 붙인다. 읽는 화면 아래에는 늘 `8페이지 중 1페이지` 가 있어(메뉴가 없으면 설명으로) 시리즈가 없는 만화는 쪽으로 진행률을,
 * 시리즈는 % 대신 읽는 만화 이름을 읽는 화로 적는다(Mihon 의 화 이름처럼).
 */
object ComicDrive : ReaderApp(
    pkg = "com.zuarinware.comicdrive", classPrefix = "com.zuarinware.comicdrive",
    shelves = setOf(MAIN),
    viewers = setOf("$MAIN#$VIEWER"),
    titles = emptyList(), thumbs = emptyList(), authors = emptyList(), progress = null, due = null,
    viewerProgress = emptyList(), viewerHolder = VIEWER,
) {
    override fun newAdapter(): ReaderAdapter = ComicDriveReader(this)

    /** 메뉴를 띄우면 위 막대에 만화 이름이 보인다 */
    override val tellsTitle get() = true

    /** 앱 화면 창인가(따로 뜬 창이 아니다): 액티비티 화면에만 있는 `action_bar_root` 가 있다 */
    fun isScreenWindow(root: AccessibilityNodeInfo): Boolean = root.count(pkg, listOf(SCREEN_ROOT), stopAt = 0) > 0

    /** 창 하나에 읽는 화면(테스트 태그 `reader` 요소)이 있는가 */
    override fun showsViewer(root: AccessibilityNodeInfo): Boolean = reader(root) != null

    /** 읽는 화면 요소(테스트 태그가 요소 이름으로 그대로 온다. 패키지 이름이 붙지 않아 이름으로 찾기가 안 된다) */
    private fun reader(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        fun walk(n: AccessibilityNodeInfo, depth: Int): AccessibilityNodeInfo? {
            if (n.viewIdResourceName == VIEWER) return n
            return if (depth < VIEWER_DEPTH) n.kids().firstNotNullOfOrNull { walk(it, depth + 1) } else null
        }
        return walk(root, 0)
    }

    /**
     * 읽는 화면에서 읽은 것: 메뉴 위 막대의 만화 이름(메뉴가 없으면 null), 쪽으로 셈한 진행률(모르면 -1),
     * 시리즈의 만화인가(메뉴에 `이 시리즈의 이슈` 단추가 있다. 시리즈가 없는 만화의 메뉴에는 없다, 메뉴가 없으면 false)
     */
    class Shown(val name: String?, val progress: Int, val inSeries: Boolean)

    /**
     * 읽는 화면: 위 [TOP_PART] 안의 첫 글자가 만화 이름(메뉴의 위 막대, 뒤로 단추 다음), 쪽은 `8페이지 중 1페이지`(메뉴가 있으면 글자, 없으면 설명).
     * 읽는 화면이 아니면 null
     */
    fun shown(windows: AppWindows, texts: Texts): Shown? {
        val viewer = windows.all.firstNotNullOfOrNull(::reader) ?: return null
        val area = viewer.bounds()
        val top = area.top + area.height() / TOP_PART
        var name: String? = null
        var progress = -1
        var inSeries = false
        fun walk(n: AccessibilityNodeInfo, depth: Int) {
            val t = n.label()
            val desc = n.contentDescription?.let(::plain)
            if (t != null && name == null && n.isText() && n.bounds().bottom <= top && texts.pages(t) < 0) name = t
            if (progress < 0) (t ?: desc)?.let { progress = texts.pages(it) }
            if (desc != null && texts.seriesIssues(desc)) inSeries = true
            if (depth < DEEP_WALK_DEPTH) for (k in n.kids()) walk(k, depth + 1)
        }
        walk(viewer, 0)
        return Shown(name, progress, inSeries)
    }

    /** 시리즈 [series] 의 한 권을 다 읽어 뜬 `이슈 완료` 창인가(창에 그 시리즈 이름이 나온다. Play 리뷰 창·다른 시리즈의 창은 아니다) */
    fun isComplete(root: AccessibilityNodeInfo, texts: Texts, series: String): Boolean =
        find(root) { n -> n.label()?.let { texts.finished(it, series) } == true } != null

    /**
     * 책 상세로 보는 화면 하나: 책 [cell](제목은 시리즈가 있으면 시리즈 이름, 표지 자리), 지금 만화 이름 [issue](시리즈가 있을 때만),
     * 화면에 보이는 만화 이름 → 시리즈 이름 [series](시리즈 화면은 이슈 줄 모두)
     */
    class Page(val cell: Cell, val issue: String?, val series: Map<String, String>)

    /** 지금 보이는 만화 상세·시리즈 화면·계속 읽기 큰 칸. 읽는 화면이면 null(메뉴의 이슈 목록을 상세로 보지 않게) */
    fun page(root: AccessibilityNodeInfo, texts: Texts): Page? {
        if (reader(root) != null) return null
        return header(root, texts) ?: continueCard(root, texts)
    }

    /**
     * 만화 상세·시리즈 화면의 머리: 표지 묶음(설명 [Texts.cover] 를 품은 눌리는 요소) 뒤에 이어지는 글자들. 표지가 넘기는 칸 [holder] 밖으로 나갔으면
     * (위 막대 밑) 표지 자리는 두지 않는다
     */
    private fun header(root: AccessibilityNodeInfo, texts: Texts): Page? {
        val holder = find(root) { n -> n.kids().any { coverOf(it, texts) != null } } ?: return null
        val kids = holder.kids()
        val at = kids.indexOfFirst { coverOf(it, texts) != null }
        val cover = coverOf(kids[at], texts)!!.bounds().takeIf { usableThumb(it) && holder.bounds().contains(it) }
        // 표지 뒤 첫 글자부터 글자가 아닌 것(읽음 표시 그림·진행 막대)까지
        val after = kids.drop(at + 1).dropWhile { !it.isText() }
        val lines = after.takeWhile { it.isText() }.mapNotNull { it.label() }
        val title = lines.firstOrNull() ?: return null
        // 읽음 상태(`읽음`·`읽지 않음`, 앞에 그림이 없을 때도 있다)·쪽 글자는 빼고
        val rest = lines.drop(1).filterNot { texts.status(it) || texts.pages(it) >= 0 }
        if (rest.any { texts.issueCount(it) || texts.readCount(it) }) {
            // 시리즈 화면: 이슈 줄마다 만화 이름 → 이 시리즈
            val issues = pairs(holder) { a, b -> if (texts.issueNumber(a)) b else null }.associateWith { title }
            return Page(Cell(title, "", -1, -1, cover, Rect()), null, issues)
        }
        // 만화 상세: 시리즈는 `이슈 2` 줄 바로 앞, 없으면 아래 시리즈 칸(`전체 2권 중 1권` 바로 앞 글자)
        val number = rest.indexOfFirst(texts::issueNumber)
        val series = rest.getOrNull(number - 1)?.takeIf { number > 0 }
            ?: pairs(holder) { a, b -> if (texts.position(b)) a else null }.firstOrNull()
        val author = rest.filterIndexed { i, t -> i != number && t != series }.lastOrNull()
            // 시리즈를 모르면 남은 한 줄이 시리즈인지 작가인지 가를 수 없다
            ?.takeIf { series != null || rest.size == 1 && number < 0 && !hasSeriesSection(holder, texts) }
        val cell = Cell(series ?: title, author.orEmpty(), -1, -1, cover, Rect())
        // 시리즈 칸의 `이전 이슈`·`다음 이슈` 만화도 이 시리즈
        val neighbors = if (series == null) emptyList() else pairs(holder) { a, b -> if (texts.neighbor(a)) b else null }
        return Page(cell, title.takeIf { series != null }, series?.let { s -> (neighbors + title).associateWith { s } }.orEmpty())
    }

    /** 만화 상세에 시리즈 칸이 있는가(`전체 2권 중 1권`) */
    private fun hasSeriesSection(holder: AccessibilityNodeInfo, texts: Texts) = find(holder) { n -> n.label()?.let(texts::position) == true } != null

    /**
     * 시작 화면의 계속 읽기 큰 칸: 눌리는 묶음 안에 글자 없는 눌리는 표지, 글자들, `계속 읽기` 단추. 쪽 글자(`8페이지 중 1페이지`) 앞 글자가 둘이면 시리즈 이름·만화 이름,
     * 하나면 시리즈가 없는 만화 이름(진행률은 그 쪽)
     */
    private fun continueCard(root: AccessibilityNodeInfo, texts: Texts): Page? {
        val card = find(root) { n ->
            val kids = n.kids()
            n.isClickable && kids.size >= 3 && kids[0].isClickable && kids[0].label() == null && !kids[0].isText() &&
                kids.last().isClickable && kids.last().kids().any { it.label()?.let(texts::continueReading) == true }
        } ?: return null
        val kids = card.kids()
        val lines = kids.filter { it.isText() }.mapNotNull { it.label() }
        val pageAt = lines.indexOfFirst { texts.pages(it) >= 0 }.takeIf { it in 1..2 } ?: return null
        val cover = kids[0].bounds().takeIf(::usableThumb)
        return if (pageAt == 2) Page(Cell(lines[0], "", -1, -1, cover, Rect()), lines[1], mapOf(lines[1] to lines[0]))
            else Page(Cell(lines[0], "", texts.pages(lines[1]), -1, cover, Rect()), null, emptyMap())
    }

    /** [n] 이 표지 묶음(설명이 [Texts.cover] 인 요소를 품거나 그것인 눌리는 요소)이면 그 눌리는 요소 */
    private fun coverOf(n: AccessibilityNodeInfo, texts: Texts): AccessibilityNodeInfo? {
        fun isCover(c: AccessibilityNodeInfo) = c.contentDescription?.let { texts.cover(plain(it)) } == true
        val click = if (n.isClickable) n else n.kids().singleOrNull()?.takeIf { it.isClickable } ?: return null
        return click.takeIf { c -> isCover(c) || c.kids().any(::isCover) }
    }

    /** [root] 아래에서 형제 글자 둘(앞·뒤)마다 [pick] 이 고른 것 */
    private fun pairs(root: AccessibilityNodeInfo, pick: (String, String) -> String?): List<String> {
        val out = mutableListOf<String>()
        fun walk(n: AccessibilityNodeInfo, depth: Int) {
            val kids = n.kids()
            for (i in 0 until kids.size - 1) {
                if (!kids[i].isText() || !kids[i + 1].isText()) continue
                val a = kids[i].label() ?: continue
                val b = kids[i + 1].label() ?: continue
                pick(a, b)?.let(out::add)
            }
            if (depth < DEEP_WALK_DEPTH) for (k in kids) walk(k, depth + 1)
        }
        walk(root, 0)
        return out
    }

    /** [root] 아래(자신 포함, 앞 순회)에서 [match] 인 첫 요소 */
    private fun find(root: AccessibilityNodeInfo, match: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        fun walk(n: AccessibilityNodeInfo, depth: Int): AccessibilityNodeInfo? {
            if (match(n)) return n
            return if (depth < DEEP_WALK_DEPTH) n.kids().firstNotNullOfOrNull { walk(it, depth + 1) } else null
        }
        return walk(root, 0)
    }

    /** 기억한 만화 이름 [issue] 의 시리즈 이름(모르면 null) */
    internal fun seriesOf(prefs: SharedPreferences, issue: String): String? = prefs.getString(seriesKey(issue), null)

    /** [title] 이 시리즈 이름으로 넣은 책인가 */
    internal fun isSeries(prefs: SharedPreferences, title: String): Boolean = prefs.getBoolean(isSeriesKey(title), false)

    /** 만화 이름 → 시리즈 이름을 기억한다(같으면 쓰지 않는다) */
    internal fun remember(prefs: SharedPreferences, series: Map<String, String>) {
        val changed = series.filter { (issue, name) -> seriesOf(prefs, issue) != name || !isSeries(prefs, name) }
        if (changed.isEmpty()) return
        prefs.edit().apply {
            for ((issue, name) in changed) { putString(seriesKey(issue), name); putBoolean(isSeriesKey(name), true) }
        }.apply()
    }

    private fun seriesKey(issue: String) = "series_${pkg}_${normTitle(issue)}"
    private fun isSeriesKey(title: String) = "is_series_${pkg}_${normTitle(title)}"

    /**
     * ComicDrive 가 화면에 쓰는 글자(앱 언어의 것, [load] 로 그 앱 자원에서 읽는다. 읽기 전·못 읽으면 영어·한국어).
     * 서식(`%2$d페이지 중 %1$d페이지`)을 그대로 맞춰 보는 [Format] 으로 둔다
     */
    class Texts(
        private val covers: Set<String>,
        private val pageInfo: List<Format>,
        private val issuePos: List<Format>,
        private val detailPos: List<Format>,
        private val issueCounts: List<Format>,
        private val readCounts: List<Format>,
        private val continues: Set<String>,
        private val seriesButtons: Set<String>,
        private val statuses: Set<String>,
        private val neighbors: Set<String>,
        private val finishes: List<String>,
    ) {
        fun cover(desc: String) = desc in covers
        /** `8페이지 중 1페이지` → 지금 쪽 ÷ 전체 쪽(버림). 아니면 -1 */
        fun pages(text: String): Int = pageInfo.firstNotNullOfOrNull { it.find(text) }?.let { pagePercent(it[1], it[2], roundUp = false) } ?: -1
        /** `이슈 2`(상세 머리·시리즈 화면 이슈 줄) */
        fun issueNumber(text: String) = issuePos.any { it.matches(text) }
        /** `전체 2권 중 1권`(상세의 시리즈 칸) */
        fun position(text: String) = detailPos.any { it.matches(text) }
        /** `2개 이슈`(시리즈 화면) */
        fun issueCount(text: String) = issueCounts.any { it.matches(text) }
        /** `2권 중 1권 읽음`(시리즈 화면) */
        fun readCount(text: String) = readCounts.any { it.matches(text) }
        fun continueReading(text: String) = text in continues
        /** 읽는 화면 메뉴의 `이 시리즈의 이슈` 단추 설명 */
        fun seriesIssues(desc: String) = desc in seriesButtons
        /** 만화 상세 머리의 읽음 상태 `읽음`·`읽지 않음` */
        fun status(text: String) = text in statuses
        /** 만화 상세 시리즈 칸의 `이전 이슈`·`다음 이슈`(바로 뒤 글자가 그 만화 이름) */
        fun neighbor(text: String) = text in neighbors
        /** 시리즈의 한 권을 다 읽으면 따로 뜨는 창(`이슈 완료`)의 글 `Alpha을(를) 모두 읽었습니다.`([series] 는 시리즈 이름) */
        fun finished(text: String, series: String) = finishes.any { plain(it.replace("%1\$s", series)) == text }

        companion object {
            /** 영어·한국어(ComicDrive 3.38) */
            val DEFAULT = of(
                listOf("Show cover", "표지 보기"),
                listOf("Page %1\$d of %2\$d", "%2\$d페이지 중 %1\$d페이지"),
                listOf("Issue %1\$d", "이슈 %1\$d"),
                listOf("%1\$d of %2\$d issues", "전체 %2\$d권 중 %1\$d권"),
                listOf("%1\$d issue", "%1\$d issues", "%1\$d개 이슈"),
                listOf("%1\$d of %2\$d read", "%2\$d권 중 %1\$d권 읽음"),
                listOf("Continue Reading", "Continue reading", "계속 읽기"),
                listOf("Issues in this series", "이 시리즈의 이슈"),
                listOf("Read", "Unread", "읽음", "읽지 않음"),
                listOf("Previous issue", "Next issue", "이전 이슈", "다음 이슈"),
                listOf("You finished %1\$s.", "%1\$s을(를) 모두 읽었습니다."),
            )

            private fun of(
                covers: List<String>, pages: List<String>, issuePos: List<String>, detailPos: List<String>,
                issueCounts: List<String>, readCounts: List<String>, continues: List<String>, seriesButtons: List<String>,
                statuses: List<String>, neighbors: List<String>, finishes: List<String>,
            ) = Texts(
                covers.toSet(), pages.map(::Format), issuePos.map(::Format), detailPos.map(::Format),
                issueCounts.map(::Format), readCounts.map(::Format), continues.toSet(), seriesButtons.toSet(),
                statuses.toSet(), neighbors.toSet(), finishes,
            )

            /** ComicDrive 의 앱 언어 글자를 더한 것(못 읽으면 [DEFAULT]) */
            fun load(context: Context): Texts = runCatching {
                val res = context.packageManager.getResourcesForApplication(ComicDrive.pkg)
                fun str(name: String) = res.getIdentifier(name, "string", ComicDrive.pkg).takeIf { it != 0 }?.let { res.getString(it) }
                fun plural(name: String) = res.getIdentifier(name, "plurals", ComicDrive.pkg).takeIf { it != 0 }
                    ?.let { id -> listOf(1, 2, 5).map { res.getQuantityText(id, it).toString() } }.orEmpty()
                val d = DEFAULT
                of(
                    listOfNotNull(str("cover_viewer_open")) + d.covers,
                    listOfNotNull(str("page_info")) + d.pageInfo.map { it.format },
                    listOfNotNull(str("series_issue_position")) + d.issuePos.map { it.format },
                    listOfNotNull(str("comic_detail_issue_position")) + d.detailPos.map { it.format },
                    plural("series_issue_count") + d.issueCounts.map { it.format },
                    listOfNotNull(str("series_read_count")) + d.readCounts.map { it.format },
                    listOfNotNull(str("continue_reading"), str("comic_detail_continue_reading")) + d.continues,
                    listOfNotNull(str("reader_action_issues")) + d.seriesButtons,
                    listOfNotNull(str("reading_status_read"), str("reading_status_unread")) + d.statuses,
                    listOfNotNull(str("comic_detail_previous_issue"), str("comic_detail_next_issue")) + d.neighbors,
                    listOfNotNull(str("reader_series_complete_body")) + d.finishes,
                )
            }.getOrDefault(DEFAULT)
        }
    }

    /** 안드로이드 서식 글자(`%2$d페이지 중 %1$d페이지`, `%d`·`%,d`·`%s`)를 글자에 맞춰 인자 번호마다 값을 꺼낸다 */
    class Format(val format: String) {
        private val order = mutableListOf<Int>()
        private val regex: Regex = run {
            val out = StringBuilder()
            var last = 0
            var next = 1
            for (m in ARG.findAll(format)) {
                out.append(Regex.escape(format.substring(last, m.range.first)))
                order += m.groupValues[1].toIntOrNull() ?: next++
                out.append(if (m.groupValues[2] == "s") "(.+?)" else """(\d[\d,.]*)""")
                last = m.range.last + 1
            }
            out.append(Regex.escape(format.substring(last)))
            Regex(out.toString())
        }

        /** 글자 전체가 이 서식인가 */
        fun matches(text: String) = regex.matches(text.trim())

        /** 글자 안의 이 서식(앞뒤에 `· 45%` 등이 붙어도)의 인자 번호 → 값. 없으면 null */
        fun find(text: String): Map<Int, String>? {
            val m = regex.find(text) ?: return null
            return order.withIndex().associate { (i, n) -> n to m.groupValues[i + 1].filter(Char::isDigit) }
        }

        private companion object {
            val ARG = Regex("""%(?:(\d+)\$)?,?([ds])""")
        }
    }

    private fun AccessibilityNodeInfo.kids(): List<AccessibilityNodeInfo> = (0 until childCount).mapNotNull { getChild(it) }
    private fun AccessibilityNodeInfo.isText() = className?.endsWith("TextView") == true
    private fun AccessibilityNodeInfo.label(): String? = text?.let(::plain)?.takeIf { it.isNotEmpty() }
}

/**
 * ComicDrive 의 판단: 책 상세로 보는 화면([ComicDrive.page])을 바탕([DetailReader])대로 기억해 읽는 화면이 열리면 그 책으로, 화면에 보이는 만화 이름 → 시리즈 이름은
 * 서비스가 남기는 값에 적어 둔다. 상세 없이 열린 읽는 화면은 책 모름으로 두고 그 때를 [AppContext.unknownOpenAt] 에 두어, 메뉴로 만화 이름을 알면 연 때부터 그 책에 붙인다
 * (읽는 화면은 한 만화나 한 시리즈의 다음 이슈만 이어 보여 준다. Mihon 과 같다). 상세가 사라졌는데 읽는 화면도 아니면 바로 잊는다
 * (시작 화면의 계속 읽기 칸을 본 뒤 폴더에서 바로 연 만화가 그 칸의 책에 붙지 않게).
 */
class ComicDriveReader private constructor(private val cd: ComicDrive, private val pages: Pages) :
    DetailReader(cd, clickOnly = true, pages::cell) {
    constructor(cd: ComicDrive) : this(cd, Pages(cd))

    private var lastLeaveCheck = 0L
    /** 이번에 연 읽는 화면의 시리즈(읽는 화면 안에서 앞뒤 이슈로 넘어가도 그 시리즈다). 모르면 null */
    private var viewerSeries: String? = null
    /** 메뉴에 보여야 할 만화 이름(정리한 것): 상세·카드에서 연 만화, 그 뒤로는 마지막으로 본 만화. 모르면 null */
    private var expected: String? = null
    /** 메뉴에서 [expected] 를 보아 이 읽는 화면이 [viewerSeries] 인 것을 확인했다(그 뒤 이름이 바뀌면 그 시리즈의 다른 권) */
    private var confirmed = false
    /** 읽는 화면 위에 뜬 [viewerSeries] 의 `이슈 완료` 창을 보았다([screenName]): 닫히며 오는 화면 알림은 다시 들어온 것이 아니고, 다음 이름은 이어 연 권이다 */
    private var completed = false
    /** 지금 만화를 연 때로 볼 때: 읽는 화면이 열린 때, 메뉴로 확인한 뒤 앱이 다시 앞에 왔으면 그때 */
    private var enteredAt = 0L

    /**
     * 읽는 화면이 떠 있는지는 그 앱의 화면 창(따로 뜬 창이 아닌 것)으로 정한다. 이슈를 다 읽으면 뜨는 `이슈 완료` 창은 따로 뜬 창이고 그동안은 그 창만 보여
     * (아래 화면 창이 창 목록에 없다) 그 아래 화면을 알 수 없다: 지금 화면 그대로 둔다. 1.9.9 시험판은 읽는 화면이 닫혔다가 다음 이슈에서 다시 열린 것(책 모름)으로 보았다(2026-12-21 에뮬레이터)
     */
    override fun screenName(ctx: AppContext, activity: String?): String? {
        val act = activity ?: MAIN
        if (act != MAIN) return act
        // 맨 앞 창이 그 앱이 아니면(알림 창 등) 알 수 없다
        if (ctx.root == null) return null
        val windows = ctx.windows().all
        val main = windows.filter { cd.isScreenWindow(it) }
        if (main.isEmpty()) {
            pages.load(ctx.context)
            val series = viewerSeries
            if (series != null && ctx.screen == "$MAIN#$VIEWER" && windows.any { cd.isComplete(it, pages.texts, series) }) completed = true
            return null
        }
        return if (main.any(cd::showsViewer)) "$MAIN#$VIEWER" else MAIN
    }

    override fun onShelfLive(ctx: AppContext, force: Boolean) {
        pages.load(ctx.context)
        super.onShelfLive(ctx, force)
        forgetLeftPage(ctx, force)
        pages.flush(ctx.prefs)
    }

    /** 기억한 상세가 사라졌는데 읽는 화면도 아니면 잊는다([LEAVE_CHECK_MS] 에 한 번) */
    private fun forgetLeftPage(ctx: AppContext, force: Boolean) {
        val now = ctx.now
        if (!remembers || (!force && now - lastLeaveCheck < LEAVE_CHECK_MS)) return
        lastLeaveCheck = now
        // 따로 뜬 창(Play 리뷰 창 등)만 보이면 그 아래 화면을 모른다
        val root = ctx.root?.takeIf { cd.isScreenWindow(it) } ?: return
        if (!cd.showsViewer(root) && pages.cell(root) == null) beforeOpened(ctx)
    }

    override fun onShelf(ctx: AppContext) {
        pages.load(ctx.context)
        super.onShelf(ctx)
        fillAuthor(ctx)
        pages.flush(ctx.prefs)
    }

    /** 상세가 보이면 ComicDrive 에서 넣은 그 책의 빈 작가를 채운다(메뉴로 먼저 들어온 책. 다른 앱에서 넣은 같은 제목의 책은 두지 않는다) */
    private fun fillAuthor(ctx: AppContext) {
        val page = ctx.root?.let { pages.page(it) } ?: return
        if (page.cell.author.isEmpty()) return
        val book = ctx.recorder.lookup.byTitle(page.cell.title)?.takeIf { it.app == ctx.pkg } ?: return
        if (book.author.isBlank()) ctx.recorder.status(book.id, -1, author = page.cell.author)
    }

    override fun onEnterViewer(ctx: AppContext, from: String?, again: Boolean) {
        super.onEnterViewer(ctx, from, again)
        val book = ctx.recorder.recordedBook(ctx.pkg)
        if (from in cd.shelves && book == null) ctx.unknownOpenAt = ctx.now
        if (!again) {
            viewerSeries = book?.title?.takeIf { cd.isSeries(ctx.prefs, it) }
            expected = viewerSeries?.let(pages::issueOf)?.let(::normTitle)
            completed = false
        }
        // 앱이 다시 앞에 왔으면 다른 앱에서 연 다른 만화일 수 있다: 메뉴의 이름을 다시 확인할 때까지 믿지 않는다
        // (확인한 적이 없으면 앞선 시간도 어느 만화인지 모르니 연 때를 그대로 둔다)
        if (!completed) {
            if (!again || confirmed) enteredAt = ctx.now
            confirmed = false
        }
    }

    /**
     * 메뉴에서 본 시리즈 만화 [name] 의 시리즈(모르면 null). 연 만화이거나 읽는 화면 안에서 이어 연 권이면 [viewerSeries] 가 먼저다: 만화 이름은 파일 이름이라
     * (`01`·`02`) 시리즈마다 같을 수 있어 기억([ComicDrive.seriesOf])은 마지막에 본 다른 시리즈일 수 있다. 연 만화와 다르면(다른 앱에서 파일로 열면 새 화면에
     * 시작 화면의 계속 읽기 칸이 잠깐 보여 그 칸을 연 것으로 적힌다) 기억으로만 안다(2026-12-22 에뮬레이터)
     */
    private fun seriesShown(prefs: SharedPreferences, name: String): String? {
        val n = normTitle(name)
        val same = viewerSeries?.takeIf { confirmed || completed || n == expected }
        val series = same ?: cd.seriesOf(prefs, name)
        if (same != null) cd.remember(prefs, mapOf(name to same))
        confirmed = series != null
        completed = false
        expected = n
        return series
    }

    /** 상세의 책을 폈다: 시리즈면 그 화면의 만화 이름을 읽는 화로 */
    override fun openCell(ctx: AppContext, cell: Cell, at: Long?) {
        val issue = pages.issueOf(cell.title)
        ctx.opened(Seen(cell.title, cell.author, cell.progress, cell.due, chapter = issue.orEmpty()), at)
    }

    /**
     * 읽는 화면: 메뉴의 만화 이름을 기억한 시리즈로 바꾼다(시리즈면 진행률 없이 만화 이름을 읽는 화로, 아니면 만화 이름과 쪽 진행률).
     * 어느 시리즈인지는 [seriesShown]. 시리즈를 모르는 권(상세·시리즈 화면 목록·카드에서 본 적 없는 권을 폴더·다른 앱에서 바로 연 것)은 책 모름으로 둔다
     * (권마다 책을 만들지 않게. 다른 책을 연 것으로 적었으면 이 읽는 화면이 앞에 온 때부터 책 모름으로 되돌린다).
     * 메뉴가 없으면 쪽 진행률만, 편 책이 시리즈면 적지 않는다(그 쪽은 시리즈의 진행률이 아니다)
     */
    override fun onViewer(ctx: AppContext) {
        val windows = ctx.windows().takeIf { it.all.isNotEmpty() } ?: return ctx.noWindow()
        pages.load(ctx.context)
        val shown = cd.shown(windows, pages.texts) ?: return
        val prefs = ctx.prefs
        val name = shown.name
        val series = name?.let { if (shown.inSeries) seriesShown(prefs, it) else cd.seriesOf(prefs, it) }
        if (name != null) viewerSeries = series
        val book = ctx.recorder.recordedBook(ctx.pkg)
        if (name != null && series == null && shown.inSeries) {
            ctx.log(WatchLog.Kind.NOTE, "series unknown")
            if (book != null) {
                ctx.unknownOpenAt = enteredAt
                ctx.unknown(enteredAt)
            }
            return
        }
        val info = when {
            name == null -> ViewerInfo(null, "", if (book != null && cd.isSeries(prefs, book.title)) -1 else shown.progress)
            series != null -> ViewerInfo(series, "", -1, chapter = name)
            else -> ViewerInfo(name, "", shown.progress)
        }
        logShown(ctx, info)
        if (series == null) retryProgress(ctx, info.progress)
        // 같은 책을 읽는 중이면 진행률·읽는 화만(바탕 규칙), 다른 책이면 연 것으로
        if (info.title != null && book?.hasTitle(info.title) == true) {
            if (info.progress >= 0 || info.chapter.isNotEmpty()) ctx.recorder.status(book.id, info.progress, chapter = info.chapter)
            return
        }
        if (info.title != null) ctx.log(WatchLog.Kind.NOTE, if (series != null) "series" else "single")
        // 이 읽는 화면을 다른 책으로 적어 두었다: 앞에 온 때부터 이 책으로
        if (info.title != null && book != null && ctx.unknownOpenAt == null) ctx.unknownOpenAt = enteredAt
        recordShown(ctx, info)
    }

    /** 화면에서 읽은 책 상세와 기억할 만화 이름 → 시리즈 이름(서비스가 남기는 값에 쓰는 것은 [flush] 때) */
    internal class Pages(private val cd: ComicDrive) {
        var texts: ComicDrive.Texts = ComicDrive.Texts.DEFAULT
            private set
        private var loaded = false
        private val pending = mutableMapOf<String, String>()
        /** 시리즈 이름 → 마지막으로 본 그 시리즈의 만화 이름 */
        private val issues = mutableMapOf<String, String>()

        fun load(context: Context) {
            if (loaded) return
            loaded = true
            texts = ComicDrive.Texts.load(context)
        }

        fun page(root: AccessibilityNodeInfo): ComicDrive.Page? = cd.page(root, texts)?.also { p ->
            pending += p.series
            p.issue?.let { issues[normTitle(p.cell.title)] = it }
        }

        fun cell(root: AccessibilityNodeInfo): Cell? = page(root)?.cell

        fun issueOf(series: String): String? = issues[normTitle(series)]

        fun flush(prefs: SharedPreferences) {
            if (pending.isEmpty()) return
            cd.remember(prefs, pending)
            pending.clear()
        }
    }
}

private const val MAIN = "com.zuarinware.comicdrive.MainActivity"
/** 액티비티 화면 창의 뿌리 묶음(따로 뜬 창에는 없다) */
private const val SCREEN_ROOT = "action_bar_root"
/** 읽는 화면의 테스트 태그(요소 이름으로 온다) */
private const val VIEWER = "reader"
/** 읽는 화면 요소를 찾는 깊이(창 뿌리에서 10단계쯤 아래) */
private const val VIEWER_DEPTH = 20
/** 읽는 화면 메뉴의 위 막대로 보는 범위(읽는 화면 높이의 1/n) */
private const val TOP_PART = 5
/** 뒤로 나간 상세를 잊으려고 앞 화면을 다시 보는 최소 간격 */
private const val LEAVE_CHECK_MS = 200L

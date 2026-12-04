package com.woody.pebbledesk.readers

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.woody.pebbledesk.OpenSteps
import com.woody.pebbledesk.Seen
import com.woody.pebbledesk.ShelfBook
import com.woody.pebbledesk.Target
import com.woody.pebbledesk.hasTitle
import java.io.File

/**
 * Perfect Viewer(Rookie001, 내 파일(만화 압축 파일·PDF·EPUB·그림 폴더)을 여는 만화 뷰어. 5.0.4.5 에뮬에서 확인).
 * 앱을 열면 서재가 아니라 읽는 화면(`viewer.TViewerMain`)이 바로 뜨고 마지막 책을 이어 연다. 본문은 직접 그려 글자가 없고, 책 이름·쪽은
 * 아래 가운데를 눌러야 뜨는 탐색 바에만 있으며, 파일 탐색기·책장 칸에도 책 파일을 가를 것이 없다(확장자를 숨긴 이름·그림뿐).
 * 그래서 화면은 읽지 않고 Perfect Viewer 가 저장소에 두는 DB(`PerfectViewer/perfectviewer.db`, 저장소 쓰기 권한이 있을 때. 없으면 앱 전용 폴더라 못 읽는다)의
 * 읽은 기록 `bookhistory2` 로 안다([PerfectViewerData]): 책을 열 때·쪽을 넘길 때마다·닫을 때 그 책 줄의 때 `last_date`·쪽 `read_page`/`total_page` 를 다시 쓴다
 * (마지막 책을 이어 열 때는 쪽을 넘길 때까지 쓰지 않는다: 맨 위 줄이 곧 그 책). 책 파일 읽기(모든 파일 액세스)가 꺼져 있으면 아무것도 모른다.
 * 읽는 화면이 앞에 올 때와 홈으로 돌아올 때만 맞춘다([PerfectViewerReader]).
 */
object PerfectViewer : ReaderApp(
    pkg = "com.rookiestudio.perfectviewer", classPrefix = "com.rookiestudio",
    shelves = emptySet(),
    viewers = setOf("com.rookiestudio.perfectviewer.viewer.TViewerMain", "com.rookiestudio.perfectviewer.viewer.TViewerMain1"),
    titles = emptyList(), thumbs = emptyList(), authors = emptyList(), progress = null, due = null,
    viewerProgress = emptyList(),
    needsBookFiles = true,
) {
    override fun newAdapter(): ReaderAdapter = PerfectViewerReader(this)

    /** 화면에 책을 드러내지 않아 내용 바뀜 알림으로는 읽지 않는다(앞에 올 때만 DB 로 맞춘다) */
    override val readsContent get() = false

    /** 켜야 책이 들어오는 앱이라 시작하기에서 먼저 */
    override val fileOrder get() = 0

    /** 만화 압축 파일은 첫 그림, PDF 는 첫 쪽, EPUB 은 책의 표지 */
    override val fileCovers get() = COVERS

    /** 홈에서 그 책의 파일을 바로 연다(실행 화면 `TStartup` 이 `file://` 보기를 받는다). 모르거나 지워졌으면 앱을 연다(마지막 책을 이어 연다) */
    override fun open(ctx: HomeContext, book: ShelfBook): OpenResult =
        ctx.bookFile(book)?.let { OpenResult.File(ctx.component, it) } ?: OpenResult.Launch

    /** Perfect Viewer 의 읽은 기록, 최근 것부터. 책 파일 읽기가 꺼져 있거나 DB 가 없거나 지금 쓰는 중이면 null */
    internal fun history(context: Context): List<PvRow>? {
        if (!BookFiles.canRead(context)) return null
        // 저장소 뿌리(내장·SD 카드)는 SD 카드를 꽂고 뺄 수 있어 고정하지 않고, DB 를 다시 읽을 때만 찾는다
        return PerfectViewerData.history(File(BookFiles.storageRoot, PerfectViewerData.DIR), File(context.cacheDir, COPY)) {
            (listOf(BookFiles.storageRoot) + context.getExternalFilesDirs(null).filterNotNull()
                .mapNotNull { f -> f.path.substringBefore("/Android/", "").ifEmpty { null }?.let(::File) }).distinct()
        }
    }

    private val COVERS = BookFiles.withPdf(BookFiles.WITH_COMICS)
    /** DB 를 복사해 읽는 자리(Readblio 캐시) */
    private const val COPY = "perfectviewer-history.db"
}

/**
 * Perfect Viewer 읽은 기록의 한 줄. [path] 는 책 파일의 실제 경로(그림 폴더는 지금 그림 파일, 모르면 null), [title] 은 파일 이름에서 확장자를 뗀 것
 * (그림 폴더는 폴더 이름), [at] 은 그 줄을 마지막으로 쓴 때(ms), [progress] 는 읽은 쪽 ÷ 전체 쪽(%, 모르면 -1)
 */
internal class PvRow(val path: String?, val title: String, val at: Long, val progress: Int) {
    /** 같은 책인지 가르는 열쇠(그림 폴더는 그림이 바뀌어도 같은 책) */
    val key: String get() = path?.let { if (isImageFile(it)) File(it).parent.orEmpty() else it } ?: "title:$title"
}

/**
 * Perfect Viewer 의 판단과 기억: 화면을 읽지 않고 읽는 화면이 앞에 와 잠잠해질 때와 홈으로 돌아올 때 그 앱의 DB 로 맞춘다.
 * 지난번에 본 맨 위 줄 뒤에 쓴 줄들은 그 사이 읽은 책들이고(앱 안에서 다음 파일로 넘김·파일 탐색기에서 다른 책), 앞 책을 닫으며 쓴 때가 다음 책을 연 때다([plan]).
 * 읽는 화면에 들어왔는데 맨 위 줄이 편 책 기록과 다르면 그 책을 읽는 화면이 열린 때부터(마지막 책 이어 열기·홈에서 연 파일).
 */
class PerfectViewerReader(private val pv: PerfectViewer) : ScreenReader(pv) {
    /** 읽는 화면에 들어온 뒤 다시 맞춰 볼 남은 횟수(새로 연 책의 줄은 읽는 화면이 잠잠해진 뒤에 적히기도 하고, 그때 DB 를 쓰는 중이면 읽지 못한다) */
    private var rechecks = 0

    override fun onEnterViewer(ctx: AppContext, from: String?, again: Boolean) {
        super.onEnterViewer(ctx, from, again)
        if (!again) rechecks = RECHECKS
    }

    override fun onViewer(ctx: AppContext) {
        sync(ctx, inViewer = true)
        if (rechecks > 0) {
            rechecks--
            ctx.viewerAgain(RECHECK_MS)
        }
    }

    override fun onHome(ctx: AppContext) {
        if (runCatching { ctx.context.packageManager.getApplicationInfo(ctx.pkg, 0) }.isSuccess) sync(ctx, inViewer = false)
    }

    private fun sync(ctx: AppContext, inViewer: Boolean) {
        val rows = pv.history(ctx.context) ?: return
        val now = System.currentTimeMillis()
        val key = "sync_${ctx.pkg}"
        val since = ctx.prefs.getLong(key, 0L)
        // 다음에는 이번에 본 맨 위 줄 뒤에 쓴 줄부터(지금 시각으로 적으면 복사한 뒤에 쓴 줄을 놓친다)
        ctx.prefs.edit().putLong(key, rows.firstOrNull()?.at ?: now).apply()
        val recorder = ctx.recorder
        val lookup = recorder.lookup
        val recorded = recorder.recordedBook(ctx.pkg)
        val opens = plan(rows, since, inViewer, ctx.viewerOpenedAt, now) { r -> recorded != null && isBook(ctx, r, recorded) }
        for ((r, at) in opens) open(ctx, r, at)
        val current = rows.firstOrNull() ?: return
        val book = recorder.recordedBook(ctx.pkg)?.takeIf { isBook(ctx, current, it) } ?: return
        current.path?.let { if (lookup.filePath(book.id) == null) recorder.setFile(book.id, it) }
        if (current.progress >= 0) recorder.status(book.id, current.progress)
    }

    /** 줄 [r] 이 책 [book] 인가: 그 파일로 넣은 책이면 그 책인지, 아니면 제목으로 */
    private fun isBook(ctx: AppContext, r: PvRow, book: ShelfBook): Boolean =
        r.path?.let { ctx.recorder.lookup.byPath(it) }?.let { it == book.id } ?: book.hasTitle(r.title)

    /** 줄 [r] 의 책을 [at] 에 편 것으로: 파일을 알면 그 파일로 넣은 책 → 파일 없이 같은 제목으로 넣은 책 → 새 책, 찾은 책에 그 파일을 적는다 */
    private fun open(ctx: AppContext, r: PvRow, at: Long) {
        val path = r.path ?: return run { ctx.opened(Seen(r.title, "", r.progress), at) }
        val lookup = ctx.recorder.lookup
        val title = lookup.knownTitle(path, r.title)
        val id = lookup.byPath(path) ?: lookup.withoutFile(title)
        ctx.opened(Seen(title, "", r.progress), at, Target.Exact(id), steps = object : OpenSteps {
            override fun found(book: ShelfBook) {
                if (lookup.filePath(book.id) == null) ctx.recorder.setFile(book.id, path)
            }
        })
    }

    companion object {
        private const val RECHECKS = 2
        private const val RECHECK_MS = 1_500L

        /**
         * 편 것으로 적을 책과 때, 오래된 것부터. [rows] 는 읽은 기록(최근 것부터), [since] 는 지난번에 맞출 때 본 맨 위 줄의 때(처음이면 0: 지난 기록은 보지 않는다),
         * [isRecorded] 는 그 줄이 지금 편 책 기록의 책인가.
         * - 그 뒤에 쓴 줄들(그 사이 읽은 책들): 오래된 것부터, 편 책이 아니면 앞 줄을 쓴 때(앞 책을 닫은 때)에 편 것으로.
         *   첫 줄은 읽는 화면이 열린 때(그 줄보다 뒤면 그 줄의 때).
         * - 읽는 화면에 있고([inViewer]) 맨 위 줄이 편 책이 아니면 읽는 화면이 열린 때에(마지막 책 이어 열기는 쪽을 넘길 때까지 줄을 쓰지 않는다).
         */
        internal fun plan(rows: List<PvRow>, since: Long, inViewer: Boolean, viewerOpenedAt: Long?, now: Long, isRecorded: (PvRow) -> Boolean): List<Pair<PvRow, Long>> {
            val current = rows.firstOrNull() ?: return emptyList()
            val opens = ArrayList<Pair<PvRow, Long>>()
            var last: PvRow? = null
            fun same(r: PvRow) = last?.let { it.key == r.key } ?: isRecorded(r)
            if (since > 0) {
                var prevAt: Long? = null
                for (r in rows.filter { it.at > since }.asReversed()) {
                    if (!same(r)) {
                        opens += r to (prevAt ?: viewerOpenedAt?.takeIf { it <= r.at } ?: r.at)
                        last = r
                    }
                    prevAt = r.at
                }
            }
            if (inViewer && !same(current)) opens += current to (viewerOpenedAt ?: now)
            return opens
        }
    }
}

/**
 * Perfect Viewer DB(`PerfectViewer/perfectviewer.db`)의 읽은 기록. Perfect Viewer 가 쓰는 동안 잠그지 않게 DB 를 직접 열지 않고 복사해서 읽고,
 * 쓰는 중이었으면(복사 전후에 `-journal` 이 비어 있지 않거나 DB 가 바뀜) 버린다. Perfect Viewer 의 파일은 고치지 않는다.
 */
internal object PerfectViewerData {
    const val DIR = "PerfectViewer"
    private const val DB = "perfectviewer.db"
    /** 한 번에 맞추는 책 수 */
    private const val MAX_ROWS = 20

    @Volatile private var cache: Pair<String, List<PvRow>>? = null

    /**
     * [dir] 의 DB 를 [copy] 로 복사해 읽은 기록(최근 것부터). 경로는 [roots](저장소 뿌리들, DB 가 바뀌어 다시 읽을 때만 부른다)와 책장 책으로 되찾는다.
     * 없거나 쓰는 중이거나 못 읽으면 null
     */
    fun history(dir: File, copy: File, roots: () -> List<File>): List<PvRow>? {
        val db = File(dir, DB)
        val journal = File(dir, "$DB-journal")
        fun stamp() = "${db.path}@${db.lastModified()}@${db.length()}@${journal.length()}"
        if (!db.isFile || journal.length() > 0) return null
        val before = stamp()
        cache?.takeIf { it.first == before }?.let { return it.second }
        if (runCatching { db.copyTo(copy, overwrite = true) }.isFailure || stamp() != before) return null
        val rows = runCatching { read(copy, roots()) }.getOrNull() ?: return null
        cache = before to rows
        return rows
    }

    private fun read(file: File, roots: List<File>): List<PvRow> =
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS).use { db ->
            val books = db.rawQuery("SELECT book_path FROM bookfolder", null).use { c -> ArrayList<String>().apply { while (c.moveToNext()) c.getString(0)?.let(::add) } }
            db.rawQuery("SELECT relative_path, file_name, last_date, read_page, total_page FROM bookhistory2 ORDER BY last_date DESC LIMIT $MAX_ROWS", null).use { c ->
                ArrayList<PvRow>().apply {
                    while (c.moveToNext()) {
                        val rel = c.getString(0) ?: continue
                        add(row(rel, c.getString(1).orEmpty(), c.getLong(2), c.getInt(3), c.getInt(4), books, roots))
                    }
                }
            }
        }

    /**
     * 줄 하나. Perfect Viewer 는 경로를 책장 폴더(설정에 있어 못 읽는다) 또는 저장소 뿌리 뒤만 적어서(`/원피스 01권.cbz`, `/ComicA/01.zip`),
     * 책장 책의 전체 경로([books]) 가운데 끝이 같은 것과 저장소 뿌리 + 그 경로 가운데 실제로 있는 것 하나로 되찾는다(둘 이상이면 파일 없이 제목으로만).
     * 그림 폴더는 줄이 폴더이고 [name] 이 지금 그림이다.
     */
    fun row(rel: String, name: String, at: Long, page: Int, total: Int, books: List<String>, roots: List<File>): PvRow {
        val found = (books.filter { it.endsWith(rel) } + roots.map { it.path.trimEnd('/') + rel }).distinct().filter { File(it).exists() }.singleOrNull()
        val folder = found?.let { File(it).isDirectory } ?: !isBookFile(rel)
        val path = if (found != null && folder) name.takeIf { it.isNotEmpty() }?.let { "$found/$it" }?.takeIf { File(it).isFile } else found
        val base = rel.trimEnd('/').substringAfterLast('/')
        val title = (if (folder) base else withoutBookFile(base)).trim().ifEmpty { base }
        return PvRow(path, title, at, pagePercent(page.toString(), total.toString(), false))
    }
}

package com.woody.pebbledesk

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.net.Uri
import android.os.Bundle
import android.text.TextUtils
import android.util.LruCache
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.woody.pebbledesk.readers.BookFiles
import com.woody.pebbledesk.readers.isImageFile
import java.io.File
import kotlin.math.max

/**
 * 사진 고르기(위젯 사진·위젯 배경·배경 사진·표지·투명배경이미지): 저장소의 폴더를 하나씩 들어가며 폴더와 사진을 4열 격자로 쪽마다 보여 준다. 위로는 격자 첫 칸(위 폴더)·경로의 폴더 이름·뒤로 가기
 * (KOReader 의 파일 고르기처럼 지금 연 폴더만 읽는다. 저장소를 훑지 않는다). 안드로이드 고르기 창에 사진을 줄 앱이 나오지 않는 기기(BOOX Leaf3C: Quick Share 하나만)에서도 고를 수 있게.
 * 책 파일 읽기와 같은 권한([BookFiles.canRead])이 있어야 하고, 없으면 시스템 허용 화면을 바로 띄운다(허용하지 않고 돌아오면 닫는다). 안드로이드 고르기 창은 쓰지 않는다(2026-12-27 사용자 결정).
 * 고른 사진은 파일 주소로 돌려준다. 처음 여는 곳은 마지막으로 사진을 고른 폴더([HomePrefs.photoFolder]).
 */
class PhotoPickActivity : EinkActivity() {
    private lateinit var roots: List<File>
    /** 지금 연 폴더. null 이면 저장소 목록(SD 카드가 있을 때만) */
    private var dir: File? = null
    private lateinit var fit: CoverGrid
    /** 저장소를 읽을 수 있어 격자를 보이고 있나 */
    private var granted = false
    /** 시스템 허용 화면을 띄웠나. 띄운 뒤 허용하지 않고 돌아오면 닫는다. */
    private var asked = false
    /** 재개돼 앞에 있나 */
    private var front = false
    private lateinit var rows: PagedRows
    private lateinit var pathRow: LinearLayout
    private lateinit var status: TextView
    private lateinit var pageText: TextView
    /** 늦게 끝난 옛 폴더 읽기가 새 폴더를 덮지 않도록 읽을 때마다 번호를 붙인다. */
    private var loadId = 0
    /** 늦게 끝난 옛 쪽의 사진 읽기는 버린다. */
    private var thumbId = 0
    /** 지금 쪽에서 사진을 읽어 넣을 칸 */
    private var waiting = ArrayList<Pair<PictureView, File>>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        fit = coverGrid(COLUMNS, GAP_DP)
        roots = PhotoFolders.roots(this)
        asked = savedInstanceState?.getBoolean(STATE_ASKED) ?: false
        val saved = savedInstanceState?.getString(STATE_DIR) ?: if (savedInstanceState == null) prefs.photoFolder else null
        dir = saved?.let(::File)?.takeIf { PhotoFolders.rootOf(it, roots) != null } ?: roots.singleOrNull()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_DIR, dir?.path)
        outState.putBoolean(STATE_ASKED, asked)
    }

    override fun onResume() {
        super.onResume()
        front = true
        if (recreating) return
        if (BookFiles.canRead(this)) {
            if (!granted) { granted = true; showGrid() }
        } else if (asked) {
            // 권한 창(안드로이드 10 까지)이 떠 있는 동안 돌리면 새로 만든 이 화면이 창에 가린 채 재개됐다가 바로 멈춘다: 한 박자 뒤에도 앞에 있을 때만 닫는다
            window.decorView.post { if (front && !BookFiles.canRead(this)) finish() }
        } else { asked = true; showAccess(); BookFiles.request(this) }
    }

    override fun onPause() {
        super.onPause()
        front = false
    }

    @Deprecated("한 폴더 위로")
    override fun onBackPressed() {
        if (granted && canGoUp()) goUp() else @Suppress("DEPRECATION") super.onBackPressed()
    }

    override fun onSwipe(toLeft: Boolean): Boolean {
        if (!granted || rows.pageCount <= 1) return false
        if (toLeft) rows.next() else rows.prev()
        return true
    }

    private fun title() = titleRow(intent.getStringExtra(EXTRA_TITLE).orEmpty()) { finish() }

    /** 시스템 허용 화면 뒤에 깔리는 화면: 왜 필요한지(안드로이드 10 까지는 권한 창 뒤로 보인다) */
    private fun showAccess() {
        val root = vbox()
        root.addView(title())
        root.addView(hline(2))
        root.addView(text(keepWords(getString(R.string.photo_access_desc)), 19f, color = Ui.GRAY, lines = 8).apply {
            setPadding(dp(Ui.MARGIN), dp(18), dp(Ui.MARGIN), dp(18))
        })
        setContentView(root)
    }

    private fun showGrid() {
        val root = vbox()
        root.addView(title())
        root.addView(hline(2))
        pathRow = hbox().apply { setPadding(dp(Ui.MARGIN), 0, dp(Ui.MARGIN), 0) }
        root.addView(pathRow, lp(MATCH, rowDp(PATH_DP)))
        root.addView(hline(1, Ui.DIVIDER))
        status = text("", 19f, color = Ui.GRAY, lines = 3).apply { setPadding(dp(Ui.MARGIN), dp(18), dp(Ui.MARGIN), 0) }
        root.addView(status)
        val labelH = text("가", LABEL_SP).run { measure(0, 0); measuredHeight }
        rows = PagedRows(this, fit.cellW + dp(TOP_DP + LABEL_GAP_DP) + labelH, dividers = false)
        root.addView(rows, lp(MATCH, 0, 1f))
        root.addView(hline(1, inset = false))
        val footer = FrameLayout(this)
        pageText = text("", 21f).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(24), 0, dp(Ui.MARGIN), 0)
            pagesClick(rows)
        }
        footer.addView(pageText, FrameLayout.LayoutParams(WRAP, MATCH, Gravity.END))
        root.addView(footer, lp(MATCH, dp(Ui.FOOTER_DP)))
        rows.onPageChanged = { pageText.text = pageLabel(rows); loadThumbs() }
        setContentView(root)
        load()
    }

    /** 위 폴더가 있나: 저장소 맨 위에서는 저장소가 둘 이상일 때만(저장소 목록으로) */
    private fun canGoUp(): Boolean = dir?.let { it !in roots || roots.size > 1 } ?: false

    /** 위 폴더로. 들어왔던 폴더가 있는 쪽을 보여 준다. */
    private fun goUp() {
        if (!canGoUp()) return
        val from = dir
        dir = if (from in roots) null else from?.parentFile
        load(from)
    }

    /** 지금 폴더를 뒤에서 읽어 격자로. [from] 이 있으면 그 폴더가 있는 쪽부터 */
    private fun load(from: File? = null) {
        val id = ++loadId
        val d = dir
        Bg.run({ if (d == null) roots.map { PhotoFolders.folder(it) } else PhotoFolders.list(d) }) { result ->
            if (id != loadId || isFinishing || isDestroyed) return@run
            // 고른 뒤 지워졌거나 뽑은 SD 카드의 폴더면 맨 위부터
            if (d != null && d !in roots && !d.isDirectory) { dir = roots.singleOrNull(); load(); return@run }
            // 경로는 격자와 함께 바꾼다(따로 바꾸면 전자잉크가 두 번 깜빡인다)
            showPath()
            val items = result.getOrDefault(emptyList())
            status.text = getString(R.string.photo_none)
            status.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
            // 첫 쪽부터: 옛 줄이 남은 채 쪽을 옮기면 옛 폴더의 사진을 다시 읽는다
            rows.setRows(emptyList())
            // 맨 앞 칸은 위 폴더로(null)
            val cells = if (canGoUp()) listOf(null) + items else items
            rows.setRows(cells.chunked(fit.columns).map { line -> { gridRow(line) } })
            val at = if (from == null) -1 else cells.indexOfFirst { it?.file == from }
            if (at >= 0) rows.reveal(at / fit.columns)
        }
    }

    private fun rootName(root: File) =
        if (root == roots.first()) getString(R.string.photo_internal) else getString(R.string.photo_sd)

    /**
     * 지금 폴더까지의 경로: 위 폴더마다 이름을 누르면 거기로 간다(누를 수 있는 것은 밑줄, 지금 폴더는 굵게). 줄에 다 들지 않으면 앞을 `…` 로 줄이고,
     * `…` 를 누르면 보이는 첫 폴더의 위로 간다.
     */
    private fun showPath() {
        val steps = ArrayList<Pair<String, File?>>()
        if (roots.size > 1 || dir == null) steps.add(getString(R.string.photo_storages) to null)
        dir?.let { d -> PhotoFolders.steps(d, roots).forEach { steps.add((if (it in roots) rootName(it) else it.name) to it) } }
        val slash = " / "
        fun label(i: Int) = text(steps[i].first, PATH_SP, if (i == steps.lastIndex) Ui.bold else Ui.regular)
        val paint = label(0).paint
        val bold = label(steps.lastIndex).paint
        fun width(first: Int) = (first..steps.lastIndex).sumOf { (if (it == steps.lastIndex) bold else paint).measureText(steps[it].first).toDouble() } +
            (steps.lastIndex - first) * paint.measureText(slash) + if (first > 0) paint.measureText("…$slash") else 0f
        val room = resources.displayMetrics.widthPixels - dp(Ui.MARGIN) * 2
        var first = 0
        while (first < steps.lastIndex && width(first) > room) first++
        pathRow.removeAllViews()
        fun step(i: Int, name: String) {
            pathRow.addView(text(name, PATH_SP).apply {
                gravity = Gravity.CENTER_VERTICAL
                paintFlags = paintFlags or Paint.UNDERLINE_TEXT_FLAG
                setOnClickListener { dir = steps[i].second; load(steps[i + 1].second) }
            }, lp(WRAP, MATCH))
            pathRow.addView(text(slash, PATH_SP, color = Ui.GRAY))
        }
        if (first > 0) step(first - 1, "…")
        for (i in first until steps.lastIndex) step(i, steps[i].first)
        pathRow.addView(label(steps.lastIndex), lp(0, WRAP, 1f))
    }

    private fun gridRow(items: List<PhotoFolders.Item?>): View = hbox().apply {
        gravity = Gravity.TOP
        setPadding(dp(Ui.MARGIN), dp(TOP_DP), dp(Ui.MARGIN), 0)
        items.forEachIndexed { i, item ->
            addView(vbox().apply {
                addView(if (item == null) FolderView(context, 0, up = true) else if (item.folder) FolderView(context, item.photos) else photoCell(item.file), lp(fit.cellW, fit.cellW))
                val folder = item == null || item.folder
                val name = if (item == null) getString(R.string.photo_up) else if (item.file in roots) rootName(item.file) else item.file.name
                addView(text(name, LABEL_SP, if (folder) Ui.bold else Ui.regular, if (folder) Ui.BLACK else Ui.GRAY).apply {
                    gravity = Gravity.CENTER
                    // 사진 이름은 끝(번호)이 서로 다르다
                    if (!folder) ellipsize = TextUtils.TruncateAt.MIDDLE
                    isSingleLine = true
                }, lp(MATCH, WRAP).apply { topMargin = dp(LABEL_GAP_DP) })
                setOnClickListener { if (item == null) goUp() else if (item.folder) { dir = item.file; load() } else picked(item.file) }
            }, lp(fit.cellW, MATCH).apply { if (i > 0) marginStart = fit.gap })
        }
    }

    private fun photoCell(file: File): View = PictureView(this, crop = true).apply {
        setBackgroundColor(Ui.LIGHT_GRAY)
        setPadding(dp(1), dp(1), dp(1), dp(1))
        val made = thumbs.get(thumbKey(file))
        if (made != null) bitmap = made else waiting.add(this to file)
    }

    private fun thumbKey(f: File) = "${f.path}@${f.lastModified()}@${fit.cellW}@${Palette.current.color}"

    /** 지금 쪽의 사진을 뒤에서 읽어 모두 읽으면 한꺼번에 넣는다(한 장씩 넣으면 전자잉크가 그때마다 깜빡인다). */
    private fun loadThumbs() {
        val id = ++thumbId
        val jobs = waiting
        waiting = ArrayList()
        if (jobs.isEmpty()) return
        val color = Palette.current.color
        val px = fit.cellW
        val tone = Crema.contrastTone(this)
        val app = applicationContext
        var left = jobs.size
        val done = ArrayList<Pair<PictureView, Bitmap>>()
        jobs.forEach { (view, file) ->
            val key = thumbKey(file)
            Bg.run({ if (id == thumbId) PhotoFolders.thumb(app, file, px, color, tone) else null }) { result ->
                result.getOrNull()?.let { thumbs.put(key, it); done.add(view to it) }
                if (--left == 0 && id == thumbId) done.forEach { (v, bmp) -> v.bitmap = bmp }
            }
        }
    }

    private fun picked(file: File) {
        prefs.photoFolder = file.parent
        setResult(RESULT_OK, Intent().setData(Uri.fromFile(file)))
        finish()
    }

    /** 폴더 칸: 얇은 테두리 안에 폴더 선 그림, 그 안의 사진 수([PhotoFolders.Item.photos], 없으면 비운다). [up] 이면 위 폴더로 가는 칸(위 화살표) */
    private class FolderView(context: Context, private val photos: Int, private val up: Boolean = false) : View(context) {
        private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = context.dpf(2); strokeJoin = Paint.Join.ROUND; color = Ui.BLACK }
        private val border = Paint().apply { style = Paint.Style.STROKE; strokeWidth = context.dpf(1); color = Ui.LIGHT_GRAY }
        private val number = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Ui.bold; color = Ui.BLACK }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            val half = border.strokeWidth / 2
            canvas.drawRect(half, half, w - half, h - half, border)
            val (l, t, r, b) = listOf(w * 0.22f, h * 0.28f, w * 0.78f, h * 0.72f)
            val tab = h * 0.07f
            canvas.drawPath(Path().apply {
                moveTo(l, b); lineTo(l, t); lineTo(l + (r - l) * 0.36f, t); lineTo(l + (r - l) * 0.46f, t + tab)
                lineTo(r, t + tab); lineTo(r, b); close()
            }, line)
            if (up) {
                val top = t + tab * 2.4f
                val bottom = b - tab * 1.4f
                val wing = (bottom - top) * 0.42f
                canvas.drawPath(Path().apply {
                    moveTo(w / 2, bottom); lineTo(w / 2, top)
                    moveTo(w / 2 - wing, top + wing); lineTo(w / 2, top); lineTo(w / 2 + wing, top + wing)
                }, line)
            }
            if (photos <= 0) return
            number.textSize = h * 0.17f
            canvas.drawText("$photos", w / 2, (t + tab + b) / 2 - (number.ascent() + number.descent()) / 2, number)
        }
    }

    companion object {
        private const val COLUMNS = 4
        private const val GAP_DP = 14
        private const val TOP_DP = 8
        private const val LABEL_GAP_DP = 4
        private const val LABEL_SP = 14f
        private const val PATH_DP = 46
        private const val PATH_SP = 19f
        private const val EXTRA_TITLE = "title"
        private const val STATE_DIR = "dir"
        private const val STATE_ASKED = "asked"

        private val thumbs = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
            override fun sizeOf(key: String, value: Bitmap) = value.byteCount
        }

        fun intent(context: Context, title: String) = Intent(context, PhotoPickActivity::class.java).putExtra(EXTRA_TITLE, title)
    }
}

/** 사진 고르기의 폴더 읽기([PhotoPickActivity]) */
internal object PhotoFolders {
    /** 격자 한 칸. 폴더면 [photos] 는 그 폴더와 바로 아래 폴더에 든 사진 수(DCIM 은 사진이 Camera 안에 있다) */
    class Item(val file: File, val folder: Boolean, val photos: Int = 0)

    /** 내부 저장소와 꽂혀 있는 SD 카드의 맨 위 폴더 */
    fun roots(context: Context): List<File> =
        (listOf(BookFiles.storageRoot) + context.getExternalFilesDirs(null).drop(1).filterNotNull().mapNotNull { f ->
            f.path.substringBefore("/Android/data/", "").takeIf { it.isNotEmpty() }?.let(::File)
        }).distinct()

    /** [f] 가 든 저장소의 맨 위 폴더(없으면 null) */
    fun rootOf(f: File, roots: List<File>): File? = roots.firstOrNull { f == it || f.path.startsWith(it.path + "/") }

    /** [d] 가 든 저장소의 맨 위 폴더부터 [d] 까지 차례로 */
    fun steps(d: File, roots: List<File>): List<File> {
        val root = rootOf(d, roots)
        return generateSequence(d) { if (it == root) null else it.parentFile }.toList().reversed()
    }

    /** 폴더 칸. 사진 수는 이름으로만 센다(사진이 수천 장인 폴더에서 하나하나 파일인지 묻지 않게) */
    fun folder(dir: File): Item {
        val (photos, others) = visible(dir).partition { isImageFile(it.name) }
        return Item(dir, true, photos.size + others.filter { it.isDirectory }.sumOf { sub -> visible(sub).count { isImageFile(it.name) } })
    }

    /** [dir] 바로 안의 것(숨긴 것 — `.` 으로 시작 — 은 빼고). 읽지 못하면 빈 목록 */
    private fun visible(dir: File): List<File> = dir.listFiles()?.filter { !it.name.startsWith(".") } ?: emptyList()

    /** [dir] 바로 안의 폴더(이름 순)와 사진(새것부터) */
    fun list(dir: File): List<Item> {
        val (dirs, files) = visible(dir).partition { it.isDirectory }
        val folders = dirs.sortedWith(compareBy(BookFiles.NATURAL) { it.name })
        // 정렬하는 동안 시각이 바뀌지 않게 한 번만 읽는다
        val photos = files.filter { isImageFile(it.name) }.map { it to it.lastModified() }.sortedWith(compareByDescending<Pair<File, Long>> { it.second }.thenBy { it.first.name })
        return folders.map(::folder) + photos.map { Item(it.first, false) }
    }

    /** [file] 의 가운데를 자른 [px]×[px] 그림(투명한 곳은 흰색, [color] 가 아니면 회색, 크레마 대비 [tone] 되돌리기). 읽지 못하면 예외. 뒤에서 부른다. */
    fun thumb(context: Context, file: File, px: Int, color: Boolean, tone: Float): Bitmap {
        val src = PickImage.decode(context, Uri.fromFile(file)) { w, h -> max(px.toFloat() / w, px.toFloat() / h) }
        val out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { if (!color) colorFilter = ColorMatrixColorFilter(Wallpaper.wash(100, false)) }
        Canvas(out).drawBitmap(src, Wallpaper.crop(src.width, src.height, px, px), Rect(0, 0, px, px), paint)
        src.recycle()
        Crema.undoContrast(out, tone)
        return out
    }
}

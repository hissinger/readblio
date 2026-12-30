package com.woody.pebbledesk

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.provider.DocumentsContract
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest

/**
 * 사용자가 넣은 글꼴(설정 › 화면 › 글자 · 간격 › 글꼴, 시계 · 문구 위젯의 글꼴). DESIGN.md `글꼴`.
 *
 * 고른 TTF · OTF · TTC 파일을 기기 보호 저장소 `files/fonts/<내용 SHA-1 16자>.<ttf|otf|ttc>` 에 복사해 둔다: 홈은 잠금을 풀기 전에도 뜨는데 그때는
 * 고른 파일 주소를 읽을 수 없고, 원본을 옮기거나 SD 카드를 빼도 깨지지 않게. 저장소를 훑어 글꼴을 찾지 않는다(사용자가 고른 파일 · 폴더만).
 * 글꼴 하나의 id 는 `<파일 이름>#<TTC 안 순번>`, 기기 글꼴은 [DEVICE]. 이름은 글꼴 안 `name` 표의 이름(앱 언어 먼저).
 */
object Fonts {
    /** 기기 글꼴(안드로이드 기본) */
    const val DEVICE = "device"
    /** 넣을 수 있는 가장 큰 파일(한글 글꼴 한 벌은 2~15MB, 한중일 통합 TTC 는 수십 MB) */
    private const val MAX_BYTES = 64L * 1024 * 1024
    private val EXTS = setOf("ttf", "otf", "ttc")

    /** 넣은 글꼴 하나(TTC 는 안의 글꼴마다 하나) */
    data class Entry(val id: String, val name: String, val file: File) {
        val bytes: Long get() = file.length()
    }

    /** 넣기 결과: 넣은 글꼴 수 · 이미 있던 파일 수 · 넣지 못한 파일 이름 */
    data class Added(val added: Int, val duplicate: Int, val failed: List<String>)

    @Volatile private var cache: Pair<String, List<Entry>>? = null
    private val faces = HashMap<String, Typeface>()

    private fun dir(context: Context) = File(Storage.of(context).filesDir, "fonts")

    /** 넣은 글꼴 목록(넣은 차례). 파일 목록이 같으면 읽어 둔 것을 쓴다 */
    fun list(context: Context): List<Entry> {
        val files = dir(context).listFiles { f -> f.isFile && f.extension in EXTS }.orEmpty().sortedBy { it.lastModified() }
        // 앱 언어도 열쇠에(언어를 바꾸면 그 언어의 이름으로)
        val language = HomePrefs.appLanguage(context)
        val key = files.joinToString("|", prefix = "$language|") { it.name + "@" + it.lastModified() }
        cache?.takeIf { it.first == key }?.let { return it.second }
        val entries = files.flatMap { f ->
            runCatching { FontNames.read(f, language) }.getOrDefault(emptyList()).mapIndexed { i, n ->
                Entry("${f.name}#$i", n.ifBlank { f.nameWithoutExtension }, f)
            }
        }
        cache = key to entries
        return entries
    }

    /** [id] 의 글꼴. [DEVICE] 면 기기 글꼴, null · 없는 글꼴(뺐거나 읽지 못함)이면 null */
    fun typeface(context: Context, id: String?): Typeface? {
        if (id.isNullOrEmpty()) return null
        if (id == DEVICE) return Typeface.DEFAULT
        synchronized(faces) { faces[id]?.let { return it } }
        val file = File(dir(context), id.substringBefore('#'))
        if (!file.isFile) return null
        val index = id.substringAfter('#', "0").toIntOrNull() ?: 0
        val face = runCatching { Typeface.Builder(file).setTtcIndex(index).build() }.getOrNull() ?: return null
        synchronized(faces) { faces[id] = face }
        return face
    }

    /** [id] 의 이름(목록에 없으면 null) */
    fun name(context: Context, id: String?): String? = list(context).firstOrNull { it.id == id }?.name

    /** 크기 글자 `4.1MB` */
    fun size(bytes: Long): String = if (bytes >= 1024 * 1024) "%.1fMB".format(bytes / 1048576.0) else "${(bytes + 1023) / 1024}KB"

    /** 고른 파일 하나를 넣는다(뒤에서 부른다). [name] 은 실패를 알릴 때의 이름 */
    private fun add(context: Context, uri: Uri, name: String): Added {
        val dir = dir(context).apply { mkdirs() }
        // 넣는 동안의 파일(넣기가 겹쳐도 서로 덮지 않게 저마다. `.tmp` 라 목록에는 들지 않는다)
        val tmp = File.createTempFile("adding", null, dir)
        try {
            val sha = MessageDigest.getInstance("SHA-1")
            var total = 0L
            val input = context.contentResolver.openInputStream(uri) ?: return Added(0, 0, listOf(name))
            input.use { inp ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = inp.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > MAX_BYTES) return Added(0, 0, listOf(name))
                        sha.update(buf, 0, n)
                        out.write(buf, 0, n)
                    }
                }
            }
            val ext = FontNames.kind(tmp) ?: return Added(0, 0, listOf(name))
            val names = runCatching { FontNames.read(tmp, AppLanguage.KOREAN) }.getOrNull()
            if (names.isNullOrEmpty()) return Added(0, 0, listOf(name))
            // 안드로이드가 실제로 그릴 수 있는지(첫 글꼴로 본다)
            if (runCatching { Typeface.Builder(tmp).setTtcIndex(0).build() }.getOrNull() == null) return Added(0, 0, listOf(name))
            val hex = sha.digest().joinToString("") { "%02x".format(it) }.take(16)
            val dst = File(dir, "$hex.$ext")
            if (dst.exists()) return Added(0, 1, emptyList())
            if (!tmp.renameTo(dst)) return Added(0, 0, listOf(name))
            return Added(names.size, 0, emptyList())
        } catch (e: Exception) {
            return Added(0, 0, listOf(name))
        } finally {
            tmp.delete()
        }
    }

    /** 고른 폴더 바로 안의 TTF · OTF · TTC 를 모두 넣는다(아래 폴더는 보지 않는다, 뒤에서 부른다) */
    fun addFolder(context: Context, tree: Uri): Added {
        val parent = DocumentsContract.getTreeDocumentId(tree)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent)
        val found = ArrayList<Pair<Uri, String>>()
        context.contentResolver.query(children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val name = c.getString(1) ?: continue
                if (name.substringAfterLast('.', "").lowercase() in EXTS) found += DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0)) to name
            }
        }
        return addAll(context, found)
    }

    /** 고른 파일들(파일 고르기의 여러 개 고르기)을 넣는다 */
    fun addAll(context: Context, uris: List<Pair<Uri, String>>): Added =
        uris.map { (u, n) -> add(context, u, n) }.fold(Added(0, 0, emptyList())) { a, b -> Added(a.added + b.added, a.duplicate + b.duplicate, a.failed + b.failed) }

    /** 파일 하나를 뺀다(TTC 면 그 안의 글꼴 모두). 그 글꼴을 쓰던 설정은 그대로 두고 그릴 때 앱 글꼴로 돌아간다([typeface] 가 null) */
    fun remove(context: Context, file: File) {
        file.delete()
        synchronized(faces) { faces.keys.removeAll { it.substringBefore('#') == file.name } }
        cache = null
    }

    /** 파일 고르기(여러 개). 결과는 [picked] 로 */
    fun pickFiles(activity: Activity, request: Int): Boolean = runCatching {
        activity.startActivityForResult(
            Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true), request,
        )
    }.isSuccess

    /** 폴더 고르기. 결과의 주소를 [addFolder] 로 */
    fun pickFolder(activity: Activity, request: Int): Boolean =
        runCatching { activity.startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), request) }.isSuccess

    /** 파일 고르기가 돌려준 주소들과 이름 */
    fun picked(context: Context, data: Intent?): List<Pair<Uri, String>> {
        val uris = ArrayList<Uri>()
        data?.clipData?.let { clip -> for (i in 0 until clip.itemCount) clip.getItemAt(i).uri?.let(uris::add) }
        if (uris.isEmpty()) data?.data?.let(uris::add)
        return uris.map { u ->
            val name = runCatching {
                context.contentResolver.query(u, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            }.getOrNull() ?: u.lastPathSegment.orEmpty().substringAfterLast('/')
            u to name
        }
    }
}

/**
 * 글꼴 파일의 종류와 이름(안드로이드 9 에는 파일에서 글꼴 이름을 읽는 API 가 없어 `name` 표를 직접 읽는다).
 * TTC 는 안의 글꼴마다 이름 하나. 이름은 패밀리(16, 없으면 1)에 굵기 이름(17, 없으면 2)이 Regular 가 아니면 붙인다.
 */
object FontNames {
    /** `ttf` · `otf` · `ttc`, 글꼴 파일이 아니면 null */
    fun kind(file: File): String? = RandomAccessFile(file, "r").use { f ->
        if (f.length() < 12) return null
        when (f.readInt()) {
            0x00010000, 0x74727565 -> "ttf" // 1.0 · 'true'
            0x4F54544F -> "otf"              // 'OTTO'
            0x74746366 -> "ttc"              // 'ttcf'
            else -> null
        }
    }

    /** 앱 언어의 윈도 언어 번호(`name` 표): 중국어는 간체(중국·싱가포르)와 번체(대만·홍콩·마카오)가 다르다 */
    private val WINDOWS_LANGUAGES = mapOf(
        AppLanguage.KOREAN to setOf(0x0412),
        AppLanguage.CHINESE_SIMPLIFIED to setOf(0x0804, 0x1004),
        AppLanguage.CHINESE_TRADITIONAL to setOf(0x0404, 0x0C04, 0x1404),
    )
    /** 이름 뒤에 붙이지 않는 보통 굵기의 이름(영어 Regular·Normal 은 따로) */
    private val REGULAR_NAMES = setOf("보통", "일반체", "常规", "標準", "标准")

    /** 글꼴마다 이름. 앱 언어([language])의 이름을 먼저, 없으면 영어, 한국어 차례 */
    fun read(file: File, language: AppLanguage): List<String> = RandomAccessFile(file, "r").use { f ->
        val offsets = when (kind(file)) {
            null -> return emptyList()
            "ttc" -> {
                f.seek(8)
                val n = f.readInt().coerceIn(0, 64)
                List(n) { f.readInt().toLong() and 0xFFFFFFFFL }
            }
            else -> listOf(0L)
        }
        offsets.map { name(f, it, language) }
    }

    private fun name(f: RandomAccessFile, base: Long, language: AppLanguage): String {
        f.seek(base + 4)
        val tables = f.readUnsignedShort()
        var nameAt = -1L
        for (i in 0 until tables) {
            f.seek(base + 12 + i * 16L)
            val tag = f.readInt()
            f.readInt()
            val off = f.readInt().toLong() and 0xFFFFFFFFL
            if (tag == 0x6E616D65) { nameAt = off; break } // 'name'
        }
        if (nameAt < 0) return ""
        f.seek(nameAt)
        f.readUnsignedShort()
        val count = f.readUnsignedShort()
        val strings = nameAt + f.readUnsignedShort()
        // 이름 번호 → (점수, 글자). 윈도 유니코드(3,1 · 3,10)·유니코드(0,x)와, 윈도 이름이 없는 예전 글꼴을 위해 맥 로마(1,0)·맥 한국어(1,3, EUC-KR. 궁서체 등)도.
        // 앱 언어의 이름이 먼저, 같은 언어면 윈도 이름이 먼저
        val best = HashMap<Int, Pair<Int, String>>()
        for (i in 0 until count) {
            f.seek(nameAt + 6 + i * 12L)
            val platform = f.readUnsignedShort()
            val encoding = f.readUnsignedShort()
            val lang = f.readUnsignedShort()
            val id = f.readUnsignedShort()
            val len = f.readUnsignedShort()
            val off = f.readUnsignedShort()
            if (id !in setOf(1, 2, 16, 17) || len == 0 || len > 512) continue
            val charset = when {
                platform == 3 && (encoding == 1 || encoding == 10) || platform == 0 -> Charsets.UTF_16BE
                platform == 1 && encoding == 0 -> Charsets.ISO_8859_1
                platform == 1 && encoding == 3 -> runCatching { charset("EUC-KR") }.getOrNull() ?: continue
                else -> continue
            }
            val ko = platform == 3 && lang == 0x0412 || platform == 1 && lang == 23
            val en = platform == 3 && lang == 0x0409 || platform == 1 && lang == 0
            val win = if (platform == 1) 0 else 1
            val score = when {
                platform == 3 && lang in WINDOWS_LANGUAGES[language].orEmpty() || ko && language == AppLanguage.KOREAN -> 5 + win
                en -> 3 + win
                ko -> 1 + win
                else -> 0
            }
            if ((best[id]?.first ?: -1) >= score) continue
            f.seek(strings + off)
            val bytes = ByteArray(len).also { f.readFully(it) }
            best[id] = score to String(bytes, charset).trim()
        }
        val family = best[16]?.second ?: best[1]?.second ?: return ""
        val sub = best[17]?.second ?: best[2]?.second
        return if (sub == null || sub.equals("Regular", true) || sub.equals("Normal", true) || sub in REGULAR_NAMES) family else "$family $sub"
    }
}

/**
 * 글꼴 목록 메뉴(설정의 앱 글꼴과 시계 · 문구 위젯의 글꼴이 같은 모양): 맨 위 `앱 글꼴`(위젯에서만) · `기기 글꼴` · 넣은 글꼴(이름은 그 글꼴로, 오른쪽에 파일 크기),
 * 아래 `+ 글꼴 파일` · `+ 폴더째`. 글꼴 줄을 길게 누르면 빼기. 고르기 창에서 돌아오면 [onResult] 가 넣고 같은 메뉴를 다시 연다(결과는 머리 아래 한 줄).
 */
class FontMenu(private val activity: EinkActivity, private val reqFiles: Int, private val reqFolder: Int) {
    /** 고르기 창에서 돌아와 다시 열 메뉴(결과 한 줄을 받는다) */
    private var reopen: ((String?) -> Unit)? = null

    /**
     * [title] 메뉴를 연다. [current] 는 지금 고른 글꼴 id(null 이면 [follow] 가 있으면 `앱 글꼴`, 없으면 `기기 글꼴`),
     * [follow] 는 `앱 글꼴` 줄 오른쪽에 보일 지금 앱 글꼴 이름(null 이면 그 줄이 없다: 설정의 앱 글꼴). 고르면 [choose](null 은 앱 글꼴 · 설정에서는 기기 글꼴), 닫으면 [back]
     */
    fun show(title: String, current: String?, follow: String?, message: String? = null, back: () -> Unit, choose: (String?) -> Unit) {
        val a = activity
        val again: (String?) -> Unit = { m -> show(title, current, follow, m, back, choose) }
        val sheet = Sheet(a).header(title, message ?: a.getString(R.string.font_hint))
        val entries = Fonts.list(a)
        // 지금 고른 줄: 없는 글꼴(뺀 파일)이면 따라가는 줄로 본다
        val cur = current?.takeIf { it == Fonts.DEVICE || entries.any { e -> e.id == it } }
        fun mark(on: Boolean, extra: String? = null) = listOfNotNull(extra, "✓".takeIf { on }).joinToString("  ").ifEmpty { null }
        if (follow != null) sheet.item(a.getString(R.string.font_app), bold = cur == null, right = mark(cur == null, follow)) { choose(null) }
        val deviceOn = if (follow == null) cur == null || cur == Fonts.DEVICE else cur == Fonts.DEVICE
        sheet.item(a.getString(R.string.font_device), bold = deviceOn, right = mark(deviceOn), face = android.graphics.Typeface.DEFAULT) {
            choose(if (follow == null) null else Fonts.DEVICE)
        }
        entries.forEach { e ->
            val on = cur == e.id
            sheet.item(e.name, bold = on, right = mark(on, Fonts.size(e.bytes)), face = Fonts.typeface(a, e.id),
                longClick = { removeSheet(e) { again(null) } }) { choose(e.id) }
        }
        sheet.item(a.getString(R.string.font_add_files)) { reopen = again; if (!Fonts.pickFiles(a, reqFiles)) again(a.getString(R.string.font_pick_failed)) }
        sheet.item(a.getString(R.string.font_add_folder)) { reopen = again; if (!Fonts.pickFolder(a, reqFolder)) again(a.getString(R.string.font_pick_failed)) }
        sheet.footer(a.getString(R.string.cancel)) { back() }.onBack(back).show()
    }

    /** 글꼴 [e] 빼기(파일째, TTC 면 그 안의 글꼴 모두). 앱 글꼴이었으면 기기 글꼴로 하고 이 화면을 기기 글꼴로 다시 만든다(메뉴는 닫힌다) */
    private fun removeSheet(e: Fonts.Entry, back: () -> Unit) {
        val a = activity
        Sheet(a).header(e.name, "${e.file.name} · ${Fonts.size(e.bytes)}\n" + a.getString(R.string.font_remove_hint))
            .item(a.getString(R.string.font_remove)) {
                val prefs = HomePrefs(a)
                val wasApp = prefs.appFont?.substringBefore('#') == e.file.name
                if (wasApp) prefs.appFont = null
                Fonts.remove(a, e.file)
                if (wasApp) a.recreate() else back()
            }
            .footer(a.getString(R.string.cancel)) { back() }.onBack(back).show()
    }

    /** 고르기 창의 결과면 받아 넣고 true(그 밖의 요청이면 false) */
    fun onResult(requestCode: Int, resultCode: Int, data: Intent?): Boolean {
        if (requestCode != reqFiles && requestCode != reqFolder) return false
        // 고르는 동안 화면이 새로 만들어졌으면 다시 열 메뉴는 없다: 넣기만 한다
        val again = reopen
        reopen = null
        if (resultCode != Activity.RESULT_OK || data == null) { again?.invoke(null); return true }
        val a = activity
        val tree = data.data.takeIf { requestCode == reqFolder }
        val files = if (requestCode == reqFiles) Fonts.picked(a, data) else emptyList()
        Bg.run({ if (tree != null) Fonts.addFolder(a, tree) else Fonts.addAll(a, files) }) { r ->
            if (a.isFinishing || a.isDestroyed) return@run
            val added = r.getOrNull() ?: Fonts.Added(0, 0, files.map { it.second }.ifEmpty { listOf("?") })
            again?.invoke(message(added))
        }
        return true
    }

    private fun message(r: Fonts.Added): String {
        val a = activity
        return listOfNotNull(
            if (r.added > 0) a.getString(R.string.font_added, r.added) else a.getString(R.string.font_none_added),
            r.duplicate.takeIf { it > 0 }?.let { a.getString(R.string.font_duplicate, it) },
            r.failed.takeIf { it.isNotEmpty() }?.let { a.getString(R.string.font_failed, it.joinToString(", ")) },
        ).joinToString(" · ")
    }
}

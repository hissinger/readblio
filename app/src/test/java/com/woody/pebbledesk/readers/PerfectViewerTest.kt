package com.woody.pebbledesk.readers

import android.database.sqlite.SQLiteDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Perfect Viewer(5.0.4.5)의 DB `PerfectViewer/perfectviewer.db`. 표는 에뮬에서 받은 DB 그대로:
 * 읽은 기록 `bookhistory2`(경로는 책장 폴더나 저장소 뿌리 뒤만), 책장 책 `bookfolder`(전체 경로).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PerfectViewerTest {
    @get:Rule val tmp = TemporaryFolder()

    private val root by lazy { tmp.newFolder("storage") }
    private val pvDir by lazy { File(root, "PerfectViewer").apply { mkdirs() } }

    private fun file(rel: String) = File(root, rel).apply { parentFile!!.mkdirs(); writeText("x") }

    /** Perfect Viewer 처럼 DB 를 만든다: [history] 는 (경로, 파일 이름, 때, 쪽, 전체 쪽), [books] 는 책장 책의 전체 경로 */
    private fun db(history: List<Array<Any>>, books: List<String> = emptyList()) {
        SQLiteDatabase.openOrCreateDatabase(File(pvDir, "perfectviewer.db"), null).use { db ->
            db.execSQL("CREATE TABLE bookfolder (book_index INTEGER PRIMARY KEY AUTOINCREMENT,book_path TEXT NOT NULL UNIQUE,book_author TEXT,book_cate TEXT,isdirectory INTEGER,isfolder INTEGER,add_date INTEGER,file_date INTEGER,file_size INTEGER,total_files INTEGER,book_cover BLOB)")
            db.execSQL("CREATE TABLE bookhistory2 (book_index INTEGER PRIMARY KEY AUTOINCREMENT, relative_path TEXT NOT NULL UNIQUE,file_name TEXT,last_date INTEGER,read_page INTEGER,total_page INTEGER,scrollx INTEGER DEFAULT -1,scrolly INTEGER DEFAULT -1,scale FLOAT DEFAULT -1,book_direction INTEGER DEFAULT -1)")
            books.forEach { db.execSQL("INSERT INTO bookfolder (book_path, isdirectory, isfolder) VALUES (?, 0, 0)", arrayOf(it)) }
            history.forEach { db.execSQL("INSERT INTO bookhistory2 (relative_path, file_name, last_date, read_page, total_page) VALUES (?, ?, ?, ?, ?)", it) }
        }
        File(pvDir, "perfectviewer.db-journal").writeBytes(ByteArray(0))
    }

    private fun history() = PerfectViewerData.history(pvDir, File(tmp.root, "copy.db")) { listOf(root) }

    @Test fun `최근 것부터, 저장소 뿌리 뒤 경로와 책장 폴더 뒤 경로를 되찾는다`() {
        val comics = file("Comics/원피스 01권.cbz")
        val other = file("ComicA/01.zip")
        db(listOf(arrayOf("/원피스 01권.cbz", "2", 2000L, 3, 8), arrayOf("/ComicA/01.zip", "1", 1000L, 2, 3)), books = listOf(comics.path))
        val rows = history()!!
        assertEquals(listOf("원피스 01권", "01"), rows.map { it.title })
        assertEquals(listOf(comics.path, other.path), rows.map { it.path })
        assertEquals(listOf(37, 66), rows.map { it.progress })
    }

    @Test fun `그림 폴더는 폴더 이름이 제목, 경로는 지금 그림이고 같은 책 열쇠는 폴더`() {
        file("Manga/원피스 1권/p01.jpg")
        val p2 = file("Manga/원피스 1권/p02.jpg")
        db(listOf(arrayOf("/Manga/원피스 1권", "p02.jpg", 1000L, 2, 3)))
        val r = history()!!.single()
        assertEquals("원피스 1권", r.title)
        assertEquals(p2.path, r.path)
        assertEquals(p2.parent, r.key)
    }

    @Test fun `경로를 하나로 되찾지 못하면(둘이거나 없음) 파일 없이 제목으로만`() {
        val a = file("Comics/01.zip")
        file("01.zip")
        db(listOf(arrayOf("/01.zip", "0", 1000L, 1, 3), arrayOf("/원격/없는 책.cbz", "0", 900L, 1, 3)), books = listOf(a.path))
        val rows = history()!!
        assertNull(rows[0].path)
        assertEquals("01", rows[0].title)
        assertNull(rows[1].path)
        assertEquals("없는 책", rows[1].title)
    }

    @Test fun `쓰는 중(journal 이 비어 있지 않음)이거나 DB 가 없으면 읽지 않는다`() {
        assertNull(history())
        db(listOf(arrayOf("/a.cbz", "0", 1000L, 1, 3)))
        File(pvDir, "perfectviewer.db-journal").writeText("busy")
        assertNull(history())
    }

    private fun row(title: String, at: Long) = PvRow("/s/$title.cbz", title, at, 50)

    @Test fun `마지막 책 이어 열기는 줄이 그대로여도 읽는 화면이 열린 때부터 그 책`() {
        val rows = listOf(row("B", 500), row("A", 400))
        val opens = PerfectViewerReader.plan(rows, since = 1000, inViewer = true, viewerOpenedAt = 2000, now = 2100) { it.title == "A" }
        assertEquals(listOf("B" to 2000L), opens.map { it.first.title to it.second })
        // 이미 그 책이면 아무것도 적지 않는다
        assertEquals(emptyList<Any>(), PerfectViewerReader.plan(rows, 1000, true, 2000, 2100) { it.title == "B" })
    }

    @Test fun `그 사이 다음 파일로 넘긴 책들은 앞 책을 닫은 때에 편 것으로`() {
        // A 를 읽다(1500 에 닫음) B 로, B 를 읽다(1800 에 닫음) C 로 넘기고 홈으로
        val rows = listOf(row("C", 1900), row("B", 1800), row("A", 1500), row("Z", 100))
        val opens = PerfectViewerReader.plan(rows, since = 1000, inViewer = false, viewerOpenedAt = 1100, now = 2000) { it.title == "A" }
        assertEquals(listOf("B" to 1500L, "C" to 1800L), opens.map { it.first.title to it.second })
    }

    @Test fun `새로 연 첫 책은 읽는 화면이 열린 때, 처음 맞출 때는 지난 기록을 보지 않는다`() {
        val rows = listOf(row("B", 1200), row("A", 900))
        assertEquals(listOf("B" to 1100L),
            PerfectViewerReader.plan(rows, since = 1000, inViewer = false, viewerOpenedAt = 1100, now = 1300) { it.title == "A" }.map { it.first.title to it.second })
        assertEquals(emptyList<Any>(), PerfectViewerReader.plan(rows, since = 0, inViewer = false, viewerOpenedAt = 1100, now = 1300) { false })
    }
}

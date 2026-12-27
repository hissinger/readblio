package com.woody.pebbledesk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** 사진 고르기의 폴더 읽기([PhotoFolders]) */
class PhotoFoldersTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun file(path: String, time: Long = 1_000_000L) = File(tmp.root, path).apply {
        parentFile!!.mkdirs(); writeText("x"); setLastModified(time)
    }

    @Test fun foldersFirstByNameThenNewestPhotos() {
        file("old.jpg", 1_000_000L)
        file("new.PNG", 3_000_000L)
        file("mid.webp", 2_000_000L)
        file("book.epub")
        file(".hidden.jpg")
        file(".thumbs/a.jpg")
        file("폴더10/a.jpg"); file("폴더10/b.jpg"); file("폴더10/c.txt"); file("폴더10/.d.jpg"); file("폴더10/안/e.jpg"); file("폴더10/안/더/f.jpg")
        file("폴더2/note.txt")
        val got = PhotoFolders.list(tmp.root)
        assertEquals(listOf("폴더2", "폴더10", "new.PNG", "mid.webp", "old.jpg"), got.map { it.file.name })
        // 수는 그 폴더와 바로 아래 폴더의 사진(더 아래·숨긴 것·다른 파일은 빼고)
        assertEquals(listOf(0, 3), got.filter { it.folder }.map { it.photos })
    }

    @Test fun unreadableFolderIsEmpty() {
        assertTrue(PhotoFolders.list(File(tmp.root, "없음")).isEmpty())
        // 이름이 그림 같은 폴더는 사진이 아니라 폴더
        File(tmp.root, "a.jpg").mkdirs()
        assertTrue(PhotoFolders.list(tmp.root).single().folder)
    }

    @Test fun rootOfWholeFolderNames() {
        val roots = listOf(File("/storage/emulated/0"), File("/storage/12AB-34CD"))
        assertEquals(roots[0], PhotoFolders.rootOf(File("/storage/emulated/0/DCIM"), roots))
        assertEquals(roots[1], PhotoFolders.rootOf(File("/storage/12AB-34CD"), roots))
        assertEquals(listOf("/storage/emulated/0", "/storage/emulated/0/DCIM", "/storage/emulated/0/DCIM/Camera").map(::File),
            PhotoFolders.steps(File("/storage/emulated/0/DCIM/Camera"), roots))
        assertEquals(listOf(roots[1]), PhotoFolders.steps(roots[1], roots))
        assertNull(PhotoFolders.rootOf(File("/storage/emulated/01"), roots))
    }
}

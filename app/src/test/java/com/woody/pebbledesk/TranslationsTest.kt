package com.woody.pebbledesk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * 언어마다 문자열 파일이 기본(한국어)과 맞는가: 빠진 글(그 자리에 한국어가 나온다)·기본에 없는 글·`%1$s` 같은 자리의 짝.
 * 언어를 더하면 [FOLDERS] 에 폴더를 더한다.
 */
class TranslationsTest {
    /** 이름 → 글들(plurals 는 수마다 하나). 글마다 넣을 자리가 같아야 하므로 plurals 는 항목마다 본다 */
    private fun read(folder: String): Map<String, List<String>> {
        val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/res/$folder/strings.xml")).documentElement
        return (0 until root.childNodes.length).mapNotNull { root.childNodes.item(it) as? Element }
            .filter { it.getAttribute("translatable") != "false" }
            .associate { e ->
                val items = e.getElementsByTagName("item")
                e.getAttribute("name") to if (e.tagName == "plurals") (0 until items.length).map { items.item(it).textContent } else listOf(e.textContent)
            }
    }

    private fun slots(s: String) = SLOT.findAll(s).map { it.value }.filter { it != "%%" }.sorted().toList()

    @Test fun `모든 언어에 같은 글이 있고 넣을 자리가 같다`() {
        val base = read("values")
        for ((language, folder) in FOLDERS) {
            val texts = read(folder)
            assertEquals("$language 빠진 글", emptySet<String>(), base.keys - texts.keys)
            assertEquals("$language 기본에 없는 글", emptySet<String>(), texts.keys - base.keys)
            for ((name, items) in texts) for (t in items) {
                assertEquals("$language $name 의 자리", slots(base.getValue(name).first()), slots(t))
                // 한글은 한국어 화면에 뜨는 이북 앱 글자를 그대로 적은 안내(guide_)와 언어 이름에만
                if (!name.startsWith("guide_") && name != "language") assertTrue("$language $name 에 한글: $t", t.none { it in '가'..'힣' })
            }
        }
    }

    @Test fun `앱 언어마다 문자열 폴더가 있다`() {
        assertEquals((AppLanguage.entries - AppLanguage.SYSTEM - AppLanguage.KOREAN).toSet(), FOLDERS.keys)
    }

    private companion object {
        val FOLDERS = mapOf(
            AppLanguage.ENGLISH to "values-en",
            AppLanguage.CHINESE_SIMPLIFIED to "values-b+zh+Hans",
            AppLanguage.CHINESE_TRADITIONAL to "values-b+zh+Hant",
        )
        val SLOT = Regex("%(\\d+\\$)?[ds%]")
    }
}

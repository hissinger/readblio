package com.woody.pebbledesk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File

/** 글꼴 파일 이름 읽기([FontNames])와 위젯 글꼴 저장 글자([WidgetStyles]) */
class FontsTest {
    /** `name` 표 하나뿐인 글꼴 조각: (언어, 이름 번호, 글자) */
    private fun sfnt(names: List<Triple<Int, Int, String>>, version: Int = 0x00010000): ByteArray {
        val strings = ByteArrayOutputStream()
        val records = names.map { (lang, id, text) ->
            val b = text.toByteArray(Charsets.UTF_16BE)
            val off = strings.size()
            strings.write(b)
            intArrayOf(3, 1, lang, id, b.size, off)
        }
        val name = ByteArrayOutputStream().also { o ->
            DataOutputStream(o).apply {
                writeShort(0); writeShort(records.size); writeShort(6 + 12 * records.size)
                records.forEach { r -> r.forEach { writeShort(it) } }
                write(strings.toByteArray())
            }
        }.toByteArray()
        return ByteArrayOutputStream().also { o ->
            DataOutputStream(o).apply {
                writeInt(version); writeShort(1); writeShort(16); writeShort(0); writeShort(0)
                writeInt(0x6E616D65); writeInt(0); writeInt(12 + 16); writeInt(name.size)
                write(name)
            }
        }.toByteArray()
    }

    private fun file(bytes: ByteArray) = File.createTempFile("font", ".ttf").apply { writeBytes(bytes); deleteOnExit() }

    @Test fun `이름은 앱 언어의 이름을 먼저, 굵기 이름은 Regular 가 아니면 붙인다`() {
        val f = file(sfnt(listOf(
            Triple(0x0409, 1, "Nanum Myeongjo"), Triple(0x0412, 1, "나눔명조"),
            Triple(0x0409, 2, "Regular"),
        )))
        assertEquals("ttf", FontNames.kind(f))
        assertEquals(listOf("나눔명조"), FontNames.read(f, AppLanguage.KOREAN))
        assertEquals(listOf("Nanum Myeongjo"), FontNames.read(f, AppLanguage.ENGLISH))
        val bold = file(sfnt(listOf(Triple(0x0409, 16, "Pen"), Triple(0x0409, 1, "Pen Bold"), Triple(0x0409, 17, "Bold"))))
        assertEquals(listOf("Pen Bold"), FontNames.read(bold, AppLanguage.KOREAN))
    }

    @Test fun `윈도 이름이 없으면 맥 이름(한국어는 EUC-KR)`() {
        // 궁서체(macOS)처럼: 패밀리는 맥 로마 · 맥 한국어만, 굵기 이름은 윈도 한국어 `일반체`
        val out = ByteArrayOutputStream()
        val strings = ByteArrayOutputStream()
        val recs = listOf(
            intArrayOf(1, 0, 0, 1) to "GungSeo".toByteArray(Charsets.ISO_8859_1),
            intArrayOf(1, 3, 23, 1) to "궁서체".toByteArray(charset("EUC-KR")),
            intArrayOf(3, 1, 0x0412, 2) to "일반체".toByteArray(Charsets.UTF_16BE),
        ).map { (r, b) -> val o = strings.size(); strings.write(b); r + intArrayOf(b.size, o) }
        val name = ByteArrayOutputStream().also { o ->
            DataOutputStream(o).apply {
                writeShort(0); writeShort(recs.size); writeShort(6 + 12 * recs.size)
                recs.forEach { r -> r.forEach { writeShort(it) } }
                write(strings.toByteArray())
            }
        }.toByteArray()
        DataOutputStream(out).apply {
            writeInt(0x00010000); writeShort(1); writeShort(16); writeShort(0); writeShort(0)
            writeInt(0x6E616D65); writeInt(0); writeInt(28); writeInt(name.size); write(name)
        }
        val f = file(out.toByteArray())
        assertEquals(listOf("궁서체"), FontNames.read(f, AppLanguage.KOREAN))
        assertEquals(listOf("GungSeo"), FontNames.read(f, AppLanguage.ENGLISH))
    }

    @Test fun `OTF 는 otf, 글꼴이 아닌 파일은 null`() {
        assertEquals("otf", FontNames.kind(file(sfnt(listOf(Triple(0x0409, 1, "A")), version = 0x4F54544F))))
        assertNull(FontNames.kind(file("PK\u0003\u0004 not a font".toByteArray())))
        assertEquals(emptyList<String>(), FontNames.read(file("PK\u0003\u0004 not a font".toByteArray()), AppLanguage.KOREAN))
    }

    @Test fun `TTC 는 안의 글꼴마다 이름`() {
        val a = sfnt(listOf(Triple(0x0409, 1, "Serif")))
        val b = sfnt(listOf(Triple(0x0409, 1, "Serif"), Triple(0x0409, 2, "Bold")))
        // 머리(12 + 글꼴 2 × 4) 뒤에 두 글꼴. 표의 자리는 파일 처음부터라 글꼴마다 옮긴다
        val head = 20
        fun moved(font: ByteArray, at: Int) = font.copyOf().also { x ->
            val off = 12 + 16 // 표 자리(이름 표는 머리 바로 뒤)
            val v = off + at
            x[12 + 8] = (v ushr 24).toByte(); x[12 + 9] = (v ushr 16).toByte(); x[12 + 10] = (v ushr 8).toByte(); x[12 + 11] = v.toByte()
        }
        val out = ByteArrayOutputStream()
        DataOutputStream(out).apply {
            writeInt(0x74746366); writeInt(0x00010000); writeInt(2); writeInt(head); writeInt(head + a.size)
            write(moved(a, head)); write(moved(b, head + a.size))
        }
        val f = file(out.toByteArray())
        assertEquals("ttc", FontNames.kind(f))
        assertEquals(listOf("Serif", "Serif Bold"), FontNames.read(f, AppLanguage.KOREAN))
    }

    @Test fun `위젯 글꼴은 저장 글자로 읽고 쓴다, 없으면 앱 글꼴`() {
        val st = WidgetStyle(clockFont = "0123456789abcdef.ttf#0", textFont = Fonts.DEVICE, noteFont = "fedcba9876543210.ttc#2")
        val text = WidgetStyles.format(mapOf("quote" to st))
        assertEquals("quote:zf0123456789abcdef.ttf#0,zgdevice,zhfedcba9876543210.ttc#2", text)
        assertEquals(st, WidgetStyles.parse(text)["quote"])
        assertEquals(WidgetStyle(), WidgetStyles.parse("quote:zf,zg")["quote"])
        assertNull(WidgetStyles.parse("top:zc120")["top"]?.clockFont)
    }

    @Test fun `파일 크기 글자`() {
        assertEquals("4.1MB", Fonts.size(4_300_000))
        assertEquals("512KB", Fonts.size(512 * 1024))
    }
}

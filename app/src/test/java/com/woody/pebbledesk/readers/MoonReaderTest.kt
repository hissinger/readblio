package com.woody.pebbledesk.readers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 문리더의 판마다 다른 화면 이름 */
class MoonReaderTest {
    @Test fun `무료판과 유료판의 화면은 자기 패키지 아래에만 있다`() {
        for (app in listOf(MoonReader, MoonReaderPro)) {
            assertTrue(app.pkg.startsWith(app.classPrefix))
            assertEquals(setOf("${app.pkg}.ActivityMain"), app.shelves)
            assertEquals(setOf("${app.pkg}.ActivityTxt"), app.viewers)
        }
    }

    @Test fun `갤럭시 스토어판은 어느 이름공간의 화면이든 알아본다`() {
        for (ns in listOf("com.flyersoft.moonreaderpsum", "com.flyersoft.moonreader", "com.flyersoft.moonreaderp")) {
            assertTrue("$ns.ActivityMain" in MoonReaderGalaxy.shelves)
            assertTrue("$ns.ActivityTxt" in MoonReaderGalaxy.viewers)
        }
        assertTrue((MoonReaderGalaxy.shelves + MoonReaderGalaxy.viewers).all { it.startsWith(MoonReaderGalaxy.classPrefix) })
    }
}

package com.woody.pebbledesk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 만화 앱의 화 이름에서 화 번호 뽑기([chapterNumber]): 홈 맨 앞 책 오른쪽 칸 `112화` */
class ChapterNumberTest {
    @Test fun `여러 모양의 화 이름에서 번호를 뽑는다`() {
        assertEquals("112", chapterNumber("Ch. 112"))
        assertEquals("112", chapterNumber("Ch.112"))
        assertEquals("112", chapterNumber("Chapter 112"))
        assertEquals("112", chapterNumber("Vol.3 Ch.112"))
        assertEquals("112", chapterNumber("제112화"))
        assertEquals("112", chapterNumber("112화 - 다시 만난 날"))
        assertEquals("10.5", chapterNumber("Chapter 10.5"))
        assertEquals("7", chapterNumber("7"))
    }

    @Test fun `부제의 숫자보다 화 번호를 먼저`() {
        assertEquals("112", chapterNumber("Chapter 112: 2부 시작"))
    }

    @Test fun `번호를 알 수 없으면 null(화 이름 그대로 보인다)`() {
        assertNull(chapterNumber("Prologue"))
        assertNull(chapterNumber("Episode 5 - Night"))
    }
}

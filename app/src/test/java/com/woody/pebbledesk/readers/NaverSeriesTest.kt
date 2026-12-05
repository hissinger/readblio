package com.woody.pebbledesk.readers

import android.content.ComponentName
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import com.woody.pebbledesk.ShelfBook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * 네이버 시리즈(26.112.0). 설명·자리는 갤럭시 A23(1080×2408) 화면 덤프 그대로(2026-12-01).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NaverSeriesTest {
    private val novel = "1달러로 산 망한 나라가 1,000조를 벌어옴"

    @Test fun `홈에서 열면 보관함 최근 본 링크`() {
        val ctx = HomeContext(RuntimeEnvironment.getApplication(), ComponentName(NaverSeries.pkg, "com.naver.series.feature.splash.SplashActivity"))
        val r = NaverSeries.open(ctx, ShelfBook("b-1", novel, "차세나", null, 0)) as OpenResult.Start
        assertEquals("naverbooks://mylibrary/recent", r.intent.data.toString())
        assertEquals(NaverSeries.pkg, r.intent.`package`)
    }

    @Test fun `최근 본 칸은 이어보기 단추와 같은 줄의 칸 단추`() {
        val cells = NaverSeries.recentCells(listOf(
            "편집" to Rect(940, 440, 1075, 575),
            "$novel, 새 회차 업데이트, 매일10시무료 적용, 작가 차세나, 방금 본, 새 이야기 99+" to Rect(45, 563, 849, 816),
            "이어보기 1화, $novel" to Rect(849, 563, 1035, 816),
        ))
        val c = cells.single()
        assertEquals(novel, c.title)
        assertEquals("차세나", c.author)
        assertEquals(Rect(45, 563, 219, 816), c.thumb)
        assertEquals(Rect(45, 563, 1035, 816), c.cell)
    }

    @Test fun `칸 단추 없는 이어보기는 칸이 아니다`() {
        assertEquals(emptyList<Cell>(), NaverSeries.recentCells(listOf("이어보기 1화, $novel" to Rect(849, 563, 1035, 816))))
        assertNull(NaverSeries.recentTitle("$novel, 작가 차세나"))
        assertEquals("나츠메 우인장 [단행본]", NaverSeries.recentTitle("이어보기 1권, 나츠메 우인장 [단행본]"))
    }

    @Test fun `상세 머리 설명은 제목 종류 장르 작가`() {
        assertEquals(novel to "차세나", NaverSeries.splitDetail("$novel 노블 현판 차세나"))
        assertEquals("나츠메 우인장 [단행본]" to "YUKI MIDORIKAWA", NaverSeries.splitDetail("나츠메 우인장 [단행본] 코믹스 드라마 YUKI MIDORIKAWA"))
        assertNull(NaverSeries.splitDetail("공지 [26.10.28.] * 이용안내"))
    }

    @Test fun `상세 머리는 뒤에 총 몇 화 글자가 있는 요소`() {
        fun node(desc: String? = null, text: String? = null, vararg kids: AccessibilityNodeInfo) = AccessibilityNodeInfo.obtain().apply {
            className = "android.view.View"
            setBoundsInScreen(Rect(0, 0, 1080, 2408))
            desc?.let { contentDescription = it }
            text?.let { this.text = it }
            kids.forEach { shadowOf(this).addChild(it) }
        }
        val root = node(null, null, node(null, null,
            node("매일10시무료 적용"),
            node("$novel 노블 현판 차세나"),
            node(text = "총 182화"),
            node(text = " ･ 25화 무료"),
        ))
        val d = NaverSeries.detail(root)!!
        assertEquals(novel, d.title)
        assertEquals("차세나", d.author)
        assertNull(NaverSeries.detail(node(null, null, node("$novel 노블 현판 차세나"), node(text = "25화 무료"))))
    }

    @Test fun `검색 결과에서 제목이 똑같은 작품의 큰 표지와 작가`() {
        val html = """
            <ul><li>
              <a href="/comic/detail.series?productNo=4291446" class="pic N=a:com.img">
                <img src="https://comicthumb-phinf.pstatic.net/20261123_148/pocket_A_JPEG/001.jpg?type=m79" width="79" height="119" alt="나츠메 우인장"
                     onerror="this.src='https://ssl.pstatic.net/static/nstore/thumb/noimg_book_79x119.gif'">
              </a><span class="author">YUKI MIDORIKAWA</span>
            </li><li>
              <a href="/comic/detail.series?productNo=1628376" class="pic N=a:com.img"></a>
              <img src="https://comicthumb-phinf.pstatic.net/20261123_233/pocket_B_JPEG/001.jpg?type=m79" width="79" height="119" alt="나츠메 우인장 [단행본]"
                   onerror="x">
              <span class="author">YUKI MIDORIKAWA</span>
            </li></ul>
        """.trimIndent()
        assertEquals(
            "https://comicthumb-phinf.pstatic.net/20261123_233/pocket_B_JPEG/001.jpg?type=m480" to "YUKI MIDORIKAWA",
            NaverSeries.cover(html, "나츠메 우인장 [단행본]", "", null),
        )
        assertEquals("https://comicthumb-phinf.pstatic.net/20261123_148/pocket_A_JPEG/001.jpg?type=m480", NaverSeries.cover(html, "나츠메 우인장", "YUKI MIDORIKAWA", "comic")?.first)
        assertNull(NaverSeries.cover(html, "나츠메 우인장", "다른 작가", null))
        assertNull(NaverSeries.cover(html, "나츠메", "", null))
    }

    @Test fun `같은 제목의 웹소설과 만화는 읽는 화면 종류로 가른다`() {
        val html = """
            <li><a href="/novel/detail.series?productNo=1" class="pic"><img src="https://comicthumb-phinf.pstatic.net/n/001.jpg?type=m79" width="79" alt="화산귀환 [독점]"></a>
              <span class="author">비가</span></li>
            <li><a href="/comic/detail.series?productNo=2" class="pic"><img src="https://comicthumb-phinf.pstatic.net/c/001.jpg?type=m79" width="79" alt="화산귀환[독점]"></a>
              <span class="author">비가</span><span class="author">ARCHE, LICO</span></li>
        """.trimIndent()
        assertEquals("https://comicthumb-phinf.pstatic.net/c/001.jpg?type=m480", NaverSeries.cover(html, "화산귀환[독점]", "", "comic")?.first)
        assertEquals("https://comicthumb-phinf.pstatic.net/n/001.jpg?type=m480", NaverSeries.cover(html, "화산귀환 [독점]", "", "novel")?.first)
        // 종류를 몰라도 글자 그대로 같은 제목이 먼저
        assertEquals("https://comicthumb-phinf.pstatic.net/c/001.jpg?type=m480", NaverSeries.cover(html, "화산귀환[독점]", "", null)?.first)
        assertEquals("comic", NaverSeries.kindOf("com.naver.series.feature.viewer.comic.ui.viewer.ComicViewerActivity"))
        assertNull(NaverSeries.kindOf("com.naver.series.feature.main.MainActivity"))
    }

    @Test fun `원스토어 판은 패키지만 다르고 화면은 Play 판과 같다`() {
        val context = RuntimeEnvironment.getApplication()
        assertEquals(NaverSeriesOneStore, ReaderApps.forPackage(context, "com.nhn.android.nbooks.full"))
        assertEquals(NaverSeries, ReaderApps.forPackage(context, NaverSeries.pkg))
        assertEquals(NaverSeries.shelves, NaverSeriesOneStore.shelves)
        assertEquals(NaverSeries.viewers, NaverSeriesOneStore.viewers)
        assertEquals(NaverSeries.classPrefix, NaverSeriesOneStore.classPrefix)
        assertEquals(true, ReaderApps.isViewer(context, "com.nhn.android.nbooks.full", "com.naver.series.feature.viewer.novel.activity.NovelViewerActivity"))
    }
}

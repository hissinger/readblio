package com.woody.pebbledesk.readers

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import android.content.ComponentName
import com.woody.pebbledesk.ShelfBook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.RealObject
import org.robolectric.shadows.ShadowAccessibilityNodeInfo

/**
 * 카카오페이지(7.34.0). 글자·자리는 갤럭시 A23(1080×2408) 화면 덤프 그대로(2026-12-01).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [KakaoPageTest.Nodes::class])
class KakaoPageTest {
    /** Robolectric 에는 요소 이름으로 찾기가 없어 안드로이드처럼 나무를 훑어 찾는다 */
    @Implements(AccessibilityNodeInfo::class)
    class Nodes : ShadowAccessibilityNodeInfo() {
        @RealObject lateinit var node: AccessibilityNodeInfo
        @Implementation
        protected fun findAccessibilityNodeInfosByViewId(id: String): List<AccessibilityNodeInfo> = ArrayList<AccessibilityNodeInfo>().apply {
            fun walk(n: AccessibilityNodeInfo) {
                if (n.viewIdResourceName == id) add(n)
                for (i in 0 until n.childCount) n.getChild(i)?.let(::walk)
            }
            walk(node)
        }
    }

    private val pkg = KakaoPage.pkg

    private fun node(cls: String, l: Int, t: Int, r: Int, b: Int, id: String? = null, text: String? = null, desc: String? = null, vararg kids: AccessibilityNodeInfo) =
        AccessibilityNodeInfo.obtain().apply {
            className = cls
            setBoundsInScreen(Rect(l, t, r, b))
            id?.let { viewIdResourceName = "$pkg:id/$it" }
            text?.let { this.text = it }
            desc?.let { contentDescription = it }
            isVisibleToUser = true
            kids.forEach { shadowOf(this).addChild(it) }
        }

    private fun group(id: String?, l: Int, t: Int, r: Int, b: Int, vararg kids: AccessibilityNodeInfo) =
        node("android.view.ViewGroup", l, t, r, b, id, null, null, *kids)

    private fun text(id: String?, l: Int, t: Int, r: Int, b: Int, text: String, desc: String? = null) =
        node("android.widget.TextView", l, t, r, b, id, text, desc)

    /** 보관함 › 최근 본 칸 하나 */
    private fun storageCell(top: Int, title: String, subtitle: String) = group("layoutContents", 0, top, 1080, top + 349,
        node("android.widget.ImageView", 42, top + 14, 267, top + 335, "ivThumbnail"),
        text("tvTitle", 312, top + 47, 380, top + 93, title),
        text("tvSubtitle", 312, top + 110, 534, top + 150, subtitle),
        text("tvDescription", 312, top + 189, 591, top + 234, "23.10.03 열람   완결"),
        group("layoutEndItem", 839, top + 99, 1038, top + 251, text("ivIcon", 839, top + 99, 1038, top + 251, "이어보기", "이어보기")),
    )

    @Test fun `보관함 칸은 제목과 둘째 줄 셋째 칸의 작가`() {
        val root = node("android.widget.GridView", 0, 613, 1080, 2273, "list", null, null,
            storageCell(810, "무빙", "웹툰   액션   강풀"),
            storageCell(1159, "로열 셰프 영애님", "웹툰   로판   앤트스튜디오,리샤"),
        )
        val cells = KakaoPage.shelfCells(root)
        assertEquals(listOf("무빙" to "강풀", "로열 셰프 영애님" to "앤트스튜디오,리샤"), cells.map { it.title to it.author })
        assertEquals(Rect(42, 824, 267, 1145), cells[0].thumb)
    }

    @Test fun `칸을 못 찾은 누름은 방금 읽은 칸 가운데 누른 자리가 든 칸`() {
        val last = listOf(
            Cell("무빙", "강풀", -1, -1, Rect(42, 824, 267, 1145), Rect(0, 810, 1080, 1159)),
            Cell("로열 셰프 영애님", "앤트스튜디오,리샤", -1, -1, null, Rect(0, 1159, 1080, 1508)),
        )
        val cont = "$pkg:id/ivIcon"
        // 무빙 칸의 이어보기
        assertEquals("무빙", KakaoPage.cellAt(cont, Rect(839, 909, 1038, 1061), last)?.title)
        // 아래 탭은 칸 밖
        assertNull(KakaoPage.cellAt(cont, Rect(864, 2115, 1080, 2273), last))
        assertNull(KakaoPage.cellAt(cont, Rect(839, 909, 1038, 1061), null))
        // 같은 자리여도 이어보기가 아닌 요소(상세의 회차 받기 단추 등)는 맞추지 않는다
        assertNull(KakaoPage.cellAt("$pkg:id/lay_download", Rect(880, 908, 1049, 1100), last))
    }

    @Test fun `둘째 줄이 없는 홈 추천 칸은 작품 칸이 아니다`() {
        val root = group(null, 0, 0, 1080, 2273, group("layoutContents", 30, 1765, 362, 2273,
            node("android.widget.ImageView", 30, 1765, 362, 2273, "ivThumbnail"),
            text("tvTitle", 52, 2184, 340, 2273, "별에서 온 플레이어"),
        ))
        assertEquals(emptyList<Cell>(), KakaoPage.shelfCells(root))
        assertEquals("", KakaoPage.subtitleAuthor("웹툰   액션"))
        // 영어: 장르에 띄어쓰기가 있어도 칸 사이는 공백 셋
        assertEquals("고은채", KakaoPage.subtitleAuthor("Novel   Romance Fantasy   고은채"))
    }

    /** 작품 상세: 머리(표지·제목·작가)와 회차 칸·아래 `이어보기`(둘 다 `title` 은 있고 `author` 는 없다) */
    private fun detailPage(collapsed: Boolean = false) = group(null, 0, 0, 1080, 2408,
        *(if (collapsed) emptyArray() else arrayOf(group("lay_summary", 0, 223, 1080, 1136,
            node("android.widget.ImageView", 330, 223, 751, 855, "thumbnail", null, "작품 섬네일 크게보기"),
            group("lay_info", 0, 855, 1080, 1136,
                text("title", 489, 897, 591, 987, "무빙"),
                text("author", 511, 987, 569, 1032, "강풀", "작가 강풀"),
            ),
        ))),
        group("layoutContents", 31, 1908, 1049, 2167,
            node("android.widget.ImageView", 31, 1920, 189, 2156, "thumbnail", null, "섬네일 크게보기, 마지막화 졸업식"),
            group("lay_content", 189, 1987, 880, 2089, text("title", 228, 1987, 880, 2042, "마지막화 졸업식")),
        ),
        group("lay_continue", 0, 2076, 1080, 2273, group("lay_info", 0, 2076, 899, 2273,
            text("desc", 56, 2123, 899, 2179, "이어보기"),
            text("title", 56, 2179, 899, 2227, "3화 영웅"),
        )),
    )

    @Test fun `상세 머리는 제목과 작가가 함께 있는 묶음`() {
        val d = KakaoPage.detail(detailPage())!!
        assertEquals("무빙" to "강풀", d.title to d.author)
        assertEquals(Rect(330, 223, 751, 855), d.thumb)
        // 앱 언어가 영어여도(표지 설명 `Enlarge thubnail`) 머리 묶음의 표지
        val en = group(null, 0, 0, 1080, 2408, group("lay_summary", 0, 223, 1080, 1136,
            node("android.widget.ImageView", 330, 223, 751, 855, "thumbnail", null, "Enlarge thubnail"),
            group("lay_info", 0, 855, 1080, 1136, text("title", 489, 897, 591, 987, "무빙"), text("author", 511, 987, 569, 1032, "강풀", "Created by 강풀")),
        ))
        assertEquals(Rect(330, 223, 751, 855), KakaoPage.detail(en)!!.thumb)
        // 머리가 접히면 회차 칸·이어보기 단추를 작품으로 보지 않는다
        assertNull(KakaoPage.detail(detailPage(collapsed = true)))
    }

    @Test fun `웹툰 메뉴는 화 이름만`() {
        val root = group("comic_viewer_menu_layout", 0, 66, 1080, 2273,
            text("viewer_menu_title", 147, 114, 814, 177, "3화 영웅"),
        )
        val v = KakaoPage.viewerInfo(AppWindows(root, listOf(root)), "무빙")
        assertNull(v.title)
        assertEquals("3화 영웅", v.chapter)
        // 화 이름이 작품 제목으로 시작하면 뗀다
        assertEquals("01화", KakaoPage.comicChapter("로열 셰프 영애님 01화", "로열 셰프 영애님"))
        assertEquals("로열 셰프 영애님 01화", KakaoPage.comicChapter("로열 셰프 영애님 01화", null))
        assertEquals("무빙", KakaoPage.comicChapter("무빙", "무빙"))
    }

    /** 웹소설 메뉴(Compose): `뒤로가기` 단추 옆 글자. 본문 첫 쪽에도 작품 제목·화 글자가 있다 */
    private fun novelMenu(title: String) = group(null, 0, 0, 1080, 2408,
        node("androidx.compose.ui.platform.ComposeView", 0, 0, 1080, 2408, "viewerMenuLayout", null, null,
            node("android.widget.Button", 18, 78, 153, 213, desc = "뒤로가기"),
            text(null, 147, 114, 707, 176, title),
            node("android.widget.Button", 702, 78, 837, 213, desc = "책갈피"),
            text(null, 264, 1993, 400, 2050, "감상노트"),
        ),
        group("resourcePager", 0, 66, 1080, 2273,
            text(null, 50, 631, 1029, 724, "최강 패밀리가 왔다!"),
            text(null, 50, 786, 1029, 881, "1화"),
        ),
    )

    @Test fun `웹소설 메뉴는 작품 제목과 화`() {
        val root = novelMenu("최강 패밀리가 왔다! 1화")
        val known = KakaoPage.viewerInfo(AppWindows(root, listOf(root)), "최강 패밀리가 왔다!")
        assertEquals("최강 패밀리가 왔다!" to "1화", known.title to known.chapter)
        val unknown = KakaoPage.readViewer(AppWindows(root, listOf(root)))
        assertEquals("최강 패밀리가 왔다!" to "1화", unknown.title to unknown.chapter)
        // 메뉴가 닫혀 본문만 보이면 모른다
        val body = group(null, 0, 0, 1080, 2408, text(null, 50, 631, 1029, 724, "최강 패밀리가 왔다!"))
        assertNull(KakaoPage.readViewer(AppWindows(body, listOf(body))).title)
    }

    @Test fun `웹소설 메뉴 글자 나누기`() {
        // 아는 작품으로 시작하면(띄어쓰기가 달라도) 그 뒤가 화
        assertEquals("최강 패밀리가 왔다!" to "외전 2화", KakaoPage.splitNovel("최강 패밀리가왔다! 외전 2화", "최강 패밀리가 왔다!"))
        // 모르는 작품이면 끝의 화로만 나눈다
        assertEquals("화산귀환" to "123화", KakaoPage.splitNovel("화산귀환 123화", "무빙"))
        assertEquals("화산귀환" to "프롤로그", KakaoPage.splitNovel("화산귀환 프롤로그", null))
        assertNull(KakaoPage.splitNovel("화산귀환", null))
        // 제목 안의 숫자에서 나누지 않는다(가장 짧은 제목이 아니라 끝의 화)
        assertEquals("1달러로 산 나라" to "3화", KakaoPage.splitNovel("1달러로 산 나라 3화", null))
    }

    @Test fun `홈에서 열면 보관함 최근 본 링크`() {
        val ctx = HomeContext(RuntimeEnvironment.getApplication(), ComponentName(pkg, "com.kakao.page.activity.SplashActivity"))
        val r = KakaoPage.open(ctx, ShelfBook("b-1", "무빙", "강풀", null, 0)) as OpenResult.Start
        assertEquals("kakaopage://open/inven/recent", r.intent.data.toString())
        assertEquals(pkg, r.intent.`package`)
    }

    @Test fun `메뉴 줄 글자는 뒤로가기와 같은 줄`() {
        assertEquals("제목 1화", KakaoPage.novelMenuTitle(listOf(
            Triple(null, "뒤로가기", Rect(18, 78, 153, 213)),
            Triple("감상노트", null, Rect(264, 1993, 400, 2050)),
            Triple("제목 1화", null, Rect(147, 114, 707, 176)),
        )))
        assertNull(KakaoPage.novelMenuTitle(listOf(Triple("제목 1화", null, Rect(147, 114, 707, 176)))))
        // 앱 언어가 영어면 단추 설명이 `Go back`
        assertEquals("최강 패밀리가 왔다! 1화", KakaoPage.novelMenuTitle(listOf(
            Triple(null, null, Rect(0, 0, 1080, 2408)),
            Triple(null, "Go back", Rect(18, 78, 153, 213)),
            Triple("최강 패밀리가 왔다! 1화", null, Rect(147, 114, 707, 176)),
            Triple(null, "Bookmark", Rect(702, 78, 837, 213)),
            Triple("Reader's Log", null, Rect(214, 1993, 450, 2050)),
        )))
    }

    @Test fun `원스토어 판은 패키지만 다르고 화면은 Play 판과 같다`() {
        val context = RuntimeEnvironment.getApplication()
        assertEquals(KakaoPageOneStore, ReaderApps.forPackage(context, "com.kakao.page.onestore"))
        assertEquals(KakaoPage, ReaderApps.forPackage(context, KakaoPage.pkg))
        assertEquals(KakaoPage.shelves, KakaoPageOneStore.shelves)
        assertEquals(KakaoPage.viewers, KakaoPageOneStore.viewers)
        assertEquals(KakaoPage.classPrefix, KakaoPageOneStore.classPrefix)
        assertEquals(true, ReaderApps.isViewer(context, "com.kakao.page.onestore", "com.kakaoent.presentation.viewer.ViewerActivity"))
    }
}

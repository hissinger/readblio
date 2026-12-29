package com.woody.pebbledesk.readers

import android.content.Intent
import android.graphics.Rect
import android.net.Uri
import android.view.accessibility.AccessibilityNodeInfo
import com.woody.pebbledesk.ShelfBook

/**
 * WEBTOON(네이버 웹툰 글로벌판 `com.naver.linewebtoon`, 한국 Play 스토어에 없다. 26.122.1, 2026-12-30 에뮬에서 로그인 없이 확인).
 * 작품 하나를 책 한 권으로 보고 읽는 화(`[Season 1] Ep. 0`)를 진행률 대신 둔다. 판단은 [WebtoonReader].
 * - My › Recent(`main.MainActivity` 안): 칸에 제목 `item_title`·정사각 그림 `my_item_thumb`·`Continue` 단추 `btn_continue`(바로 읽는 화면). 작가는 없다.
 * - 작품 상세(Originals `episode.list.OriginalTitleHomeActivity`, CANVAS `…CanvasTitleHomeActivity`): 머리 `fragment_container` 안에 제목 `title_text`·
 *   작가 `author_name`·표지 `poster_thumbnail`(CANVAS 는 정사각). 아래로 밀면 머리가 요소에서 사라진다([DetailPages]).
 * - 읽는 화면(화면 캡처를 막는다): 메뉴 위 막대 `toolbar` 안 이름 없는 글자가 화 이름이고 작품 제목은 없다. 상세의 Preview 탭은 읽는 화면이 아니다.
 * 표지는 상세에서 자른다. 작품 번호를 화면에서 알 수 없고 웹 검색은 robots.txt 가 막아, 홈에서는 My 를 연다.
 * 댓글·영상 화면은 이름이 `…ViewerActivity` 라 읽는 화면에서 뺀다([notViewers]).
 */
object Webtoon : ReaderApp(
    pkg = "com.naver.linewebtoon", classPrefix = "com.naver.linewebtoon",
    shelves = setOf("com.naver.linewebtoon.main.MainActivity", ORIGINAL_HOME, CANVAS_HOME, "com.naver.linewebtoon.my.download.DownloadEpisodeListActivity"),
    viewers = setOf(
        "com.naver.linewebtoon.episode.viewer.WebtoonViewerActivity",
        "com.naver.linewebtoon.episode.viewer.CanvasViewerActivity",
        "com.naver.linewebtoon.episode.viewer.brandedepisode.BrandedEpisodeViewerActivity",
    ),
    titles = listOf("item_title"), thumbs = listOf("my_item_thumb"), authors = emptyList(), progress = null, due = null,
    viewerProgress = emptyList(), openOnViewer = true,
) {
    override fun newAdapter(): ReaderAdapter = WebtoonReader(this, ::detail, setOf(ORIGINAL_HOME, CANVAS_HOME), DOORS, CONTINUE, page = "toolbar")

    override val forgetsClickOnOtherTap: Boolean get() = true

    override val notViewers: Set<String> = setOf(
        "com.naver.linewebtoon.feature.comment.impl.viewer.CommentViewerActivity",
        "com.naver.linewebtoon.feature.comment.impl.reply.CommentReplyViewerActivity",
        "com.naver.linewebtoon.feature.comment.impl.image.CommentImageViewerActivity",
        "com.naver.linewebtoon.feature.highlight.impl.viewer.HighlightViewerActivity",
        "com.naver.linewebtoon.feature.videoviewer.impl.VideoViewerActivity",
    )

    /** 홈에서 열기: My(처음 탭이 Recent). BOOX 가 얼린 앱은 런처로 풀어야 해서 앱을 연다 */
    override fun open(ctx: HomeContext, book: ShelfBook): OpenResult =
        if (ctx.frozen) OpenResult.Launch else OpenResult.Start(Intent(Intent.ACTION_VIEW, Uri.parse("linewebtoon://main/my")).setPackage(pkg))

    override fun clickedCell(source: AccessibilityNodeInfo?, text: List<CharSequence>, windows: AppWindows, last: List<Cell>?): Cell? =
        super.clickedCell(source, text, windows, last) ?: cellOfButton(source, CONTINUE, last)

    /** My 의 그림은 표지를 정사각으로 자른 작은 것이라 표지로 쓰지 않는다 */
    override fun readCell(cell: AccessibilityNodeInfo): Cell? = super.readCell(cell)?.copy(thumb = null)

    /** 상세의 표지는 다 보일 때만 자리를 내므로([detail]) CANVAS 의 정사각 표지도 자른다 */
    override fun usableCover(r: Rect): Boolean = r.width() >= MIN_POSTER_PX && r.height() >= r.width() * SQUARE_MIN

    /** 메뉴 위 막대의 화 이름. 작품 제목은 없다 */
    override fun readViewer(windows: AppWindows): ViewerInfo {
        val chapter = windows.all.flatMap { it.byId(pkg, "toolbar") }.filter { it.isVisibleToUser }.firstNotNullOfOrNull { bar ->
            (0 until bar.childCount).firstNotNullOfOrNull { i ->
                bar.getChild(i)?.takeIf { it.className?.endsWith("TextView") == true }?.text?.let(::plain)?.takeIf { it.isNotEmpty() }
            }
        }
        return ViewerInfo(null, "", -1, chapter = chapter.orEmpty())
    }

    /** 상세 머리의 작품. 제목·작가가 둘 다 보일 때만(추천 작품 칸이 아니다). 없으면 null */
    fun detail(root: AccessibilityNodeInfo): Cell? {
        val head = root.byId(pkg, "fragment_container").firstOrNull() ?: return null
        fun text(id: String) = head.byId(pkg, id).firstNotNullOfOrNull { n -> n.text?.let(::plain)?.takeIf { it.isNotEmpty() } }
        val title = text("title_text") ?: return null
        val author = text("author_name") ?: return null
        // 작가 이름 뒤에 작가 표시 그림을 나타내는 글자가 붙는다(`s0s2 icon`)
        val name = author.removeSuffix(" icon").trim()
        val canvas = root.byId(pkg, "activity_challenge_episode_list").isNotEmpty()
        val poster = head.byId(pkg, "poster_thumbnail").firstOrNull()?.bounds()?.takeIf { wholePoster(it, canvas) }
        return Cell(title, name, -1, -1, poster, head.bounds())
    }

    /** 표지가 위로 밀려 잘리지 않고 다 보이는가: Originals 는 세로로 긴 표지(390×506), CANVAS 는 정사각 */
    internal fun wholePoster(r: Rect, canvas: Boolean): Boolean =
        r.width() >= MIN_POSTER_PX && r.height() >= r.width() * (if (canvas) SQUARE_MIN else POSTER_MIN)

    private const val MIN_POSTER_PX = 40
    private const val SQUARE_MIN = 0.98f
    private const val POSTER_MIN = 1.27f
}

/** Recent 칸의 Continue 단추 */
private const val CONTINUE = "btn_continue"
private const val ORIGINAL_HOME = "com.naver.linewebtoon.episode.list.OriginalTitleHomeActivity"
private const val CANVAS_HOME = "com.naver.linewebtoon.episode.list.CanvasTitleHomeActivity"
private val DOORS = setOf(
    "com.naver.linewebtoon.splash.SplashActivity",
    "com.naver.linewebtoon.feature.deeplink.impl.DeeplinkProxyActivity",
    "com.naver.linewebtoon.feature.deeplink.impl.InternalDeeplinkProxyActivity",
)

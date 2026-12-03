package com.woody.pebbledesk

/**
 * 홈 위젯 구조의 높이 나누기(docs/home-widget-plan.md `높이 나누기`). 화면 없이 시험한다([HomeLayoutTest]). 길이는 모두 px, 표지는 폭 : 높이 = 2 : 3,
 * 표지 높이·폭에는 테두리(위아래·양옆 1px 씩, [BORDER])가 들지 않는다.
 *
 * 책 자리(상단 아래 ~ 자주 쓰는 앱 구역 제목 글자 위)를 맨 앞 책 위젯과 책 목록 위젯이 나눈다. 위젯 사이는 [Input.gap] 하나.
 * 위젯 높이는 글자 100% 로 잰 값으로만 정한다(글자 크기로 바뀌지 않는다). 책 수는 넣지 않는다.
 */
object HomeLayout {
    /** 표지 테두리(위아래 합) */
    const val BORDER = 2

    /**
     * 맨 앞 책 위젯: 표지 높이 최소 [needH](가장 긴 글자가 드는 높이), 표지 폭 상한 [capW]. 책 목록 줄을 늘릴 때는 맨 앞 책 표지가 [fullH] 이상
     * 남는 만큼만(맨 앞 책이 먼저 커진다).
     */
    data class Main(val needH: Int, val capW: Int, val fullH: Int = needH)

    /**
     * 책 목록 위젯. [texts] 는 표지 아래 글자 칸 높이를 큰 단계부터(③ 제목 + 앱 이름 + 진행률 → ② 제목 + 진행률 → ① 진행률 막대),
     * [startText] 는 그 모양이 처음 쓰는 단계의 자리. [headerH] 는 구역 제목 + 선 + 칸 위 여백, [rowGap] 은 줄 사이.
     * 열은 [cols], 칸이 [moreMinCellW] 이상이고 고른 표지가 그 칸에 들면 [moreCols](이슈 #28 의 4칸). 줄은 [maxRows] 까지 표지 넓이의 합이 가장 큰 것
     * (1 이면 한 줄). 표지 폭은 [capW]·칸 폭까지, [minW] 보다 작아지면 글자 단계를 내린다. 맨 앞 책이 있으면 표지 높이를 맨 앞 책의 [ratio] 배로 나눈다.
     */
    data class Shelf(
        val headerH: Int,
        val innerW: Int,
        val colGap: Int,
        val texts: List<Int>,
        val startText: Int = 0,
        val cols: Int,
        val moreCols: Int = cols,
        val moreMinCellW: Int = Int.MAX_VALUE,
        val rowGap: Int = 0,
        val maxRows: Int = 1,
        val capW: Int,
        val minW: Int,
        val ratio: Float = 0.5f,
    ) {
        fun cellW(cols: Int) = (innerW - (cols - 1) * colGap) / cols - BORDER
    }

    /** [roomH] 책 자리 높이(맨 앞 책 표지 위 여백을 뺀 것), [gap] 위젯 사이 */
    data class Input(val roomH: Int, val gap: Int, val main: Main?, val shelf: Shelf?)

    /**
     * 나눈 결과. [mainW] 맨 앞 책 표지 폭(없으면 0), [text] 책 목록 글자 단계 자리, [cols]·[rows]·[coverW] 책 목록(줄이 0 이면 그리지 않는다),
     * [gapAbove] 맨 앞 책 → 책 목록, [gapBelow] 책 목록(없으면 맨 앞 책) → 자주 쓰는 앱. 간격은 늘 같고(2026-12-03 사용자 결정: 빈 공간 없이 위젯으로 꽉 채운다)
     * 남는 높이는 줄 수를 늘려 채우고, 그래도 남으면 책 목록 위젯 안([spare]).
     */
    data class Plan(
        val mainW: Int, val text: Int, val cols: Int, val rows: Int, val coverW: Int, val gapAbove: Int, val gapBelow: Int,
        val mainBoxH: Int = mainW * 3 / 2,
        /** 표지가 상한이라 남는 높이: 책 목록 위젯 안에 둔다(줄마다 나눠 표지 아래로, 간격은 늘리지 않는다) */
        val spare: Int = 0,
    ) {
        val mainH get() = mainW * 3 / 2
    }

    /** 맨 앞 책 위젯 높이: 표지가 글자보다 낮으면(상한) 글자 칸이 표지 아래로 늘어난다 */
    private fun mainBox(main: Main, coverH: Int) = maxOf(coverH, main.needH)

    /** 책 목록 없이 맨 앞 책만: 남는 높이까지, 상한까지 */
    private fun mainOnly(main: Main?, roomH: Int, gap: Int, text: Int, cols: Int): Plan {
        if (main == null) return Plan(0, text, cols, 0, 0, 0, maxOf(0, roomH))
        val w = minOf(main.capW, maxOf(0, (roomH - gap - BORDER) * 2 / 3))
        // 위젯은 책 자리를 꽉 채운다(남는 높이는 위젯 안에, 간격은 [gap] 그대로. 글자보다 낮으면 들지 않는 글자는 그리지 않는다, `FitColumn`)
        return Plan(w, text, cols, 0, 0, 0, gap, maxOf(w * 3 / 2, roomH - gap - BORDER))
    }

    fun split(input: Input): Plan {
        val (roomH, gap, main, shelf) = input
        if (shelf == null) return mainOnly(main, roomH, gap, 0, 0)
        for (t in shelf.startText until shelf.texts.size) fit(input, shelf, t)?.let { return it }
        // 가장 작은 글자 단계에서도 표지가 하한보다 작으면 한 줄, 하한보다 작은 표지로(그것도 0 이면 책 목록 없이)
        return fit(input, shelf, shelf.texts.lastIndex, force = true) ?: mainOnly(main, roomH, gap, shelf.texts.lastIndex, shelf.cols)
    }

    private class Try(val rows: Int, val mainH: Int, val coverH: Int, val cols: Int) {
        var left = 0
    }

    private fun fit(input: Input, s: Shelf, t: Int, force: Boolean = false): Plan? {
        val (roomH, gap, main) = input
        val textH = s.texts[t]
        val gaps = if (main == null) gap else 2 * gap
        val best = (1..s.maxRows).mapNotNull { r ->
            // 두 위젯의 표지 높이가 나눌 높이
            val covers = roomH - gaps - s.headerH - r * (textH + BORDER) - (r - 1) * s.rowGap - (if (main == null) 0 else BORDER)
            if (covers <= 0) return@mapNotNull null
            var cols = s.cols
            var capH = minOf(s.capW, s.cellW(cols)) * 3 / 2
            if (main == null) return@mapNotNull Try(r, 0, minOf(covers / r, capH), cols)
            val mainCapH = main.capW * 3 / 2
            var coverH = (covers / (1 + r * s.ratio) * s.ratio).toInt()
            var mainH = covers - r * coverH
            if (mainH < main.needH) { mainH = main.needH; coverH = (covers - mainH) / r }
            if (mainH > mainCapH) { mainH = mainCapH; coverH = (covers - mainBox(main, mainH)) / r }
            // 4칸: 칸이 넓고 표지가 그 칸에 그대로 들면
            if (s.moreCols != cols && s.cellW(s.moreCols) >= s.moreMinCellW && minOf(coverH, capH) * 2 / 3 <= s.cellW(s.moreCols)) {
                cols = s.moreCols
                capH = minOf(s.capW, s.cellW(cols)) * 3 / 2
            }
            coverH = minOf(coverH, capH)
            if (coverH <= 0) null else Try(r, minOf(mainH, mainCapH), coverH, cols)
        }.filter { force || it.coverH * 2 / 3 >= s.minW }
            .onEach { it.left = roomH - gaps - used(main, s, textH, it.rows, it.coverH * 2 / 3, it.mainH * 2 / 3) }
            .sortedBy { it.rows }
            // 한 줄보다 많으면 맨 앞 책이 [Main.fullH] 이상일 때만
            .filter { main == null || it.rows == 1 || it.mainH >= main.fullH }
            // 줄 수는 적은 것부터, 표지가 상한에 막혀 한 줄 높이의 [EXTRA_ROW] 넘게 남고 한 줄 더 둬도 표지가 [KEEP_COVER] 이상일 때만 한 줄 더
            // (표지를 줄여 줄을 늘리면 칸 사이가 비어 보였다, 2026-12-03 사용자 결정: 표지를 크게. 남는 것은 위젯 안에)
            .let { tries ->
                // 표지는 가장 적은 줄의 표지와 비교한다(한 줄씩 늘며 조금씩 줄어 쌓이지 않게)
                val first = tries.firstOrNull()
                tries.fold(null as Try?) { best, t ->
                    if (best == null || best.left - t.left > EXTRA_ROW * (best.coverH + BORDER + textH) && t.coverH >= KEEP_COVER * first!!.coverH) t else best
                }
            }
            ?: return null
        val coverW = best.coverH * 2 / 3
        val mainW = if (main == null) 0 else best.mainH * 2 / 3
        // 간격은 늘 [Input.gap]. 그래도 남는 높이는 책 목록 위젯 안(줄마다 표지 아래)에 둔다
        return Plan(mainW, t, best.cols, best.rows, coverW, if (main == null) 0 else gap, gap, if (main == null) 0 else mainBox(main, mainW * 3 / 2), maxOf(0, best.left))
    }

    /** 남는 높이가 한 줄 높이의 이만큼을 넘으면 한 줄 더 */
    private const val EXTRA_ROW = 0.28f
    /** 한 줄 더 둘 때 표지가 이전 줄 수 표지의 이만큼 이상이어야 한다 */
    private const val KEEP_COVER = 0.9f

    /** 위젯들이 쓰는 높이(간격 빼고) */
    private fun used(main: Main?, s: Shelf, textH: Int, rows: Int, coverW: Int, mainW: Int) =
        (if (main == null) 0 else mainBox(main, mainW * 3 / 2) + BORDER) + s.headerH + rows * (coverW * 3 / 2 + BORDER + textH) + (rows - 1) * s.rowGap
}

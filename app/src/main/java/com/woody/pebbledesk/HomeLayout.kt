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

    /** 맨 앞 책 위젯: 표지 높이 최소 [needH](가장 긴 글자가 드는 높이), 표지 폭 상한 [capW] */
    data class Main(val needH: Int, val capW: Int)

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
     * [gapAbove] 맨 앞 책 → 책 목록, [gapBelow] 책 목록(없으면 맨 앞 책) → 자주 쓰는 앱. 남는 높이는 두 간격에 반씩.
     */
    data class Plan(val mainW: Int, val text: Int, val cols: Int, val rows: Int, val coverW: Int, val gapAbove: Int, val gapBelow: Int, val mainBoxH: Int = mainW * 3 / 2) {
        val mainH get() = mainW * 3 / 2
    }

    /** 맨 앞 책 위젯 높이: 표지가 글자보다 낮으면(상한) 글자 칸이 표지 아래로 늘어난다 */
    private fun mainBox(main: Main, coverH: Int) = maxOf(coverH, main.needH)

    /** 책 목록 없이 맨 앞 책만: 남는 높이까지, 상한까지 */
    private fun mainOnly(main: Main?, roomH: Int, gap: Int, text: Int, cols: Int): Plan {
        val w = if (main == null) 0 else minOf(main.capW, maxOf(0, (roomH - gap - BORDER) * 2 / 3))
        // 책 자리가 글자보다도 낮으면 위젯은 책 자리까지(들지 않는 글자는 그리지 않는다, `FitColumn`)
        val box = if (main == null) 0 else minOf(mainBox(main, w * 3 / 2) + BORDER, maxOf(roomH, BORDER + w * 3 / 2))
        return Plan(w, text, cols, 0, 0, 0, maxOf(0, roomH - box), if (main == null) 0 else box - BORDER)
    }

    fun split(input: Input): Plan {
        val (roomH, gap, main, shelf) = input
        if (shelf == null) return mainOnly(main, roomH, gap, 0, 0)
        for (t in shelf.startText until shelf.texts.size) fit(input, shelf, t)?.let { return it }
        // 가장 작은 글자 단계에서도 표지가 하한보다 작으면 한 줄, 하한보다 작은 표지로(그것도 0 이면 책 목록 없이)
        return fit(input, shelf, shelf.texts.lastIndex, force = true) ?: mainOnly(main, roomH, gap, shelf.texts.lastIndex, shelf.cols)
    }

    private class Try(val rows: Int, val mainH: Int, val coverH: Int, val cols: Int)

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
            // 줄 수는 표지 넓이의 합이 가장 큰 것(같으면 적은 줄)
            .maxWithOrNull(compareBy<Try> { it.rows.toLong() * it.coverH * it.coverH }.thenByDescending { it.rows })
            ?: return null
        val r = best.rows
        val coverW = best.coverH * 2 / 3
        val mainW = if (main == null) 0 else best.mainH * 2 / 3
        val box = if (main == null) 0 else mainBox(main, mainW * 3 / 2)
        val used = (if (main == null) 0 else box + BORDER) + s.headerH + r * (coverW * 3 / 2 + BORDER + textH) + (r - 1) * s.rowGap
        val left = roomH - used - gaps
        return if (main == null) Plan(0, t, best.cols, r, coverW, 0, gap + left)
        else Plan(mainW, t, best.cols, r, coverW, gap + left / 2, gap + left - left / 2, box)
    }
}

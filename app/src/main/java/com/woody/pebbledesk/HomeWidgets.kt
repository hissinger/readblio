package com.woody.pebbledesk

import android.text.TextPaint
import android.text.TextUtils
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Date
import java.util.Locale

/**
 * 홈 모양 `직접`([HomeStyle.CUSTOM], DESIGN.md `직접`)의 위젯. 하단 줄은 틀이라 여기에 없다(상단은 위젯 [TOP], 2026-12-17 사용자 결정).
 * 자리·크기는 위젯마다 사용자가 정한다([WidgetFrames]).
 */
enum class HomeWidget(val key: String, val label: Int) {
    MAIN("main", R.string.widget_main),
    ALSO("also", R.string.also_reading),
    FAV("fav", R.string.favorites),
    STREAK("streak", R.string.widget_streak),
    GRASS("grass", R.string.widget_grass),
    PHOTO("photo", R.string.widget_photo),
    /** 상단: 시계와 상태 줄(로고·날짜·배터리·와이파이 등), 기본 모양의 상단과 같은 그림([TopBarView]) */
    TOP("top", R.string.widget_top_name),
    /**
     * 시계 · 상태를 나눈 위젯(2026-12-20 사용자 결정, 시안 design-review/widget-split): 시간(시계만) · 날짜(날짜 글자 한 줄) ·
     * 일력(위 요일 · 월, 아래 큰 날) · 상태(상태 줄, 날짜 없이). 그림은 모두 [TopBarView]. 꾸미기 값은 시간 · 날짜 · 일력이 시계 자리
     * ([WidgetStyle.clockScale] · [WidgetStyle.clockFont]), 상태가 상태 줄 자리([WidgetStyle.statusScale]). 정렬은 모든 위젯이 기본 설정의 [WidgetStyle.align]
     */
    CLOCK("clock", R.string.widget_clock_name),
    DATE("date", R.string.widget_date_name),
    DAY("day", R.string.widget_day_name),
    STATUS("status", R.string.widget_status_name),
    /** 이달 달력(제목은 `12월`, 요일 줄과 날짜, 오늘은 검정 둥근 사각). 한 주 시작은 위젯마다([WidgetStyle.weekStart], 2026-12-17 사용자 결정) */
    CAL("cal", R.string.widget_calendar),
    /** 사용자가 적은 문구(여러 줄, 글자 크기·정렬은 위젯마다 [WidgetStyle.text], 2026-12-17 사용자 결정) */
    QUOTE("quote", R.string.widget_quote),
    /** 숫자로 보이는 통계(위젯마다 [NumberStat] 하나, 큰 숫자 아래 작은 이름. 2026-12-17 사용자 결정) */
    NUM("num", R.string.widget_number),
    /** 사진 위젯 둘째부터(사진 위젯은 여러 개, [PHOTOS]. 2026-12-17 사용자 결정). 사진은 위젯마다 따로([WidgetPhoto.fileOf]) */
    PHOTO2("photo2", R.string.widget_photo),
    PHOTO3("photo3", R.string.widget_photo),
    PHOTO4("photo4", R.string.widget_photo),
    PHOTO5("photo5", R.string.widget_photo),
    PHOTO6("photo6", R.string.widget_photo),
    /** 최근 7일 · 독서 달력 · 시계 · 상태의 둘째부터(같은 위젯을 여러 개, [COPIES]. 2026-12-17 사용자 결정). 꾸미기는 위젯마다 따로 */
    STREAK2("streak2", R.string.widget_streak),
    STREAK3("streak3", R.string.widget_streak),
    STREAK4("streak4", R.string.widget_streak),
    STREAK5("streak5", R.string.widget_streak),
    STREAK6("streak6", R.string.widget_streak),
    GRASS2("grass2", R.string.widget_grass),
    GRASS3("grass3", R.string.widget_grass),
    GRASS4("grass4", R.string.widget_grass),
    GRASS5("grass5", R.string.widget_grass),
    GRASS6("grass6", R.string.widget_grass),
    TOP2("top2", R.string.widget_top_name),
    TOP3("top3", R.string.widget_top_name),
    TOP4("top4", R.string.widget_top_name),
    TOP5("top5", R.string.widget_top_name),
    TOP6("top6", R.string.widget_top_name),
    CAL2("cal2", R.string.widget_calendar),
    CAL3("cal3", R.string.widget_calendar),
    CAL4("cal4", R.string.widget_calendar),
    CAL5("cal5", R.string.widget_calendar),
    CAL6("cal6", R.string.widget_calendar),
    QUOTE2("quote2", R.string.widget_quote),
    QUOTE3("quote3", R.string.widget_quote),
    QUOTE4("quote4", R.string.widget_quote),
    QUOTE5("quote5", R.string.widget_quote),
    QUOTE6("quote6", R.string.widget_quote),
    NUM2("num2", R.string.widget_number),
    NUM3("num3", R.string.widget_number),
    NUM4("num4", R.string.widget_number),
    NUM5("num5", R.string.widget_number),
    NUM6("num6", R.string.widget_number),
    CLOCK2("clock2", R.string.widget_clock_name),
    CLOCK3("clock3", R.string.widget_clock_name),
    CLOCK4("clock4", R.string.widget_clock_name),
    CLOCK5("clock5", R.string.widget_clock_name),
    CLOCK6("clock6", R.string.widget_clock_name),
    DATE2("date2", R.string.widget_date_name),
    DATE3("date3", R.string.widget_date_name),
    DATE4("date4", R.string.widget_date_name),
    DATE5("date5", R.string.widget_date_name),
    DATE6("date6", R.string.widget_date_name),
    DAY2("day2", R.string.widget_day_name),
    DAY3("day3", R.string.widget_day_name),
    DAY4("day4", R.string.widget_day_name),
    DAY5("day5", R.string.widget_day_name),
    DAY6("day6", R.string.widget_day_name),
    STATUS2("status2", R.string.widget_status_name),
    STATUS3("status3", R.string.widget_status_name),
    STATUS4("status4", R.string.widget_status_name),
    STATUS5("status5", R.string.widget_status_name),
    STATUS6("status6", R.string.widget_status_name),
    /** 읽은 책을 꽂은 책장([BookcaseWidget], 기간·카테고리는 위젯마다 [WidgetStyle.caseYear]·[WidgetStyle.caseCats]. 2026-12-27 사용자 결정) */
    BOOKCASE("bookcase", R.string.widget_bookcase),
    BOOKCASE2("bookcase2", R.string.widget_bookcase),
    BOOKCASE3("bookcase3", R.string.widget_bookcase),
    BOOKCASE4("bookcase4", R.string.widget_bookcase),
    BOOKCASE5("bookcase5", R.string.widget_bookcase),
    BOOKCASE6("bookcase6", R.string.widget_bookcase),
    /** 읽은 책을 눕혀 쌓은 책 탑([BookcaseWidget] 이 책장과 함께 그린다, 2026-12-27 사용자 결정) */
    STACK("stack", R.string.widget_stack),
    STACK2("stack2", R.string.widget_stack),
    STACK3("stack3", R.string.widget_stack),
    STACK4("stack4", R.string.widget_stack),
    STACK5("stack5", R.string.widget_stack),
    STACK6("stack6", R.string.widget_stack);

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key }

        /** 사진 위젯 자리들(홈에 넣을 수 있는 사진 위젯 수만큼) */
        val PHOTOS = listOf(PHOTO, PHOTO2, PHOTO3, PHOTO4, PHOTO5, PHOTO6)

        /**
         * 여러 개 넣을 수 있는 위젯의 자리들(첫째 → 여섯 자리). 여기 없는 위젯(맨 앞 책 · 함께 읽는 책 · 자주 쓰는 앱)은 하나만:
         * 홈의 책 · 앱 목록 하나를 담고(쪽 넘기기도 하나) 둘이면 같은 것이 두 번 보일 뿐이다.
         */
        val COPIES: Map<HomeWidget, List<HomeWidget>> = mapOf(
            PHOTO to PHOTOS,
            STREAK to listOf(STREAK, STREAK2, STREAK3, STREAK4, STREAK5, STREAK6),
            GRASS to listOf(GRASS, GRASS2, GRASS3, GRASS4, GRASS5, GRASS6),
            TOP to listOf(TOP, TOP2, TOP3, TOP4, TOP5, TOP6),
            CLOCK to listOf(CLOCK, CLOCK2, CLOCK3, CLOCK4, CLOCK5, CLOCK6),
            DATE to listOf(DATE, DATE2, DATE3, DATE4, DATE5, DATE6),
            DAY to listOf(DAY, DAY2, DAY3, DAY4, DAY5, DAY6),
            STATUS to listOf(STATUS, STATUS2, STATUS3, STATUS4, STATUS5, STATUS6),
            CAL to listOf(CAL, CAL2, CAL3, CAL4, CAL5, CAL6),
            QUOTE to listOf(QUOTE, QUOTE2, QUOTE3, QUOTE4, QUOTE5, QUOTE6),
            NUM to listOf(NUM, NUM2, NUM3, NUM4, NUM5, NUM6),
            BOOKCASE to listOf(BOOKCASE, BOOKCASE2, BOOKCASE3, BOOKCASE4, BOOKCASE5, BOOKCASE6),
            STACK to listOf(STACK, STACK2, STACK3, STACK4, STACK5, STACK6),
        )
        private val BASE: Map<HomeWidget, HomeWidget> = COPIES.flatMap { (k, l) -> l.map { it to k } }.toMap()
    }

    /** 위젯 종류(같은 위젯의 둘째부터도 첫째): 그리기·크기·메뉴는 이것으로 가른다 */
    val base: HomeWidget get() = BASE[this] ?: this

    /** 사진 위젯인지([PHOTOS] 중 하나) */
    val isPhoto: Boolean get() = base == PHOTO

    /** 읽은 책의 책등을 보이는 위젯(책장 · 책 탑, [BookcaseWidget] 으로 그린다) */
    val showsSpines: Boolean get() = base == BOOKCASE || base == STACK

    /** 시계 · 상태와 그것을 나눈 위젯([TopBarView] 로 그린다) */
    val isTopBar: Boolean get() = topBarParts != null

    /** [TopBarView.asWidget] 에 줄 그릴 것(시계 · 상태 무리가 아니면 null) */
    val topBarParts: Int? get() = when (base) {
        TOP -> TopBarView.PARTS_BOTH
        CLOCK -> TopBarView.PARTS_CLOCK
        DATE -> TopBarView.PARTS_DATE
        DAY -> TopBarView.PARTS_DAY
        STATUS -> TopBarView.PARTS_STATUS
        else -> null
    }

    /** 제목(위젯 이름)이 있는 위젯: 기본 설정에서 제목 · 제목 아래 구분선을 켜고 끈다 */
    val hasTitle: Boolean get() = base.let { it == ALSO || it == FAV || it == STREAK || it == GRASS || it == CAL } || showsSpines

    /** 처음에 제목 아래 구분선이 있는 위젯: 제목이 있는 위젯 모두(기본 설정은 모든 위젯이 같게, 2026-12-18 사용자 결정). 책장 · 책 탑은 선반이 선이라 빼고(2026-12-27 시안) */
    val lineByDefault: Boolean get() = hasTitle && !showsSpines

    /** 처음에 제목을 보이는 위젯: 제목이 있는 위젯과 숫자 통계(그 `이름` 이 제목 값을 쓴다) */
    val titleByDefault: Boolean get() = hasTitle || base == NUM

    /**
     * 제목 줄이 원래 없던 위젯(숫자 통계는 `이름` 이 있어 빼고): 기본 설정 `제목` · `구분선` 을 켜면 위젯 상자가 맨 위에 이름 줄([WidgetBox])을 그린다.
     * 처음은 둘 다 꺼짐(2026-12-20 사용자 결정)
     */
    val boxTitle: Boolean get() = !hasTitle && base != NUM

    /**
     * 처음 정렬(기본 설정 `정렬` 을 고르지 않았을 때, [WidgetStyle.alignOf], 2026-12-20 사용자 결정): 시계 · 상태는 오른쪽(그 전 모양),
     * 시간 · 날짜 · 상태 · 일력 · 문구 · 숫자 통계 · 최근 7일 · 독서 달력은 가운데, 함께 읽는 책 · 자주 쓰는 앱은 왼쪽(폭을 채우는 맨 앞 책 · 달력 · 사진은 정렬이 보이지 않는다)
     */
    val defaultAlign: Int get() = when (base) {
        TOP -> WidgetStyle.ALIGN_RIGHT
        CLOCK, DATE, STATUS, DAY, QUOTE, NUM, STREAK, GRASS -> WidgetStyle.ALIGN_CENTER
        else -> WidgetStyle.ALIGN_LEFT
    }
}

/** 위젯 자리(dp): 위젯 칸(상단·하단 줄 사이) 왼쪽 위에서 [x]·[y], 크기 [w]·[h] */
data class WidgetFrame(val x: Int, val y: Int, val w: Int, val h: Int) {
    val right get() = x + w
    val bottom get() = y + h
    fun overlaps(o: WidgetFrame) = x < o.right && o.x < right && y < o.bottom && o.y < bottom
}

/**
 * 직접 배치의 위젯 자리(DESIGN.md `직접`): 위젯마다 자리·크기를 dp 로 저장하고(`main:20,0,532,160;fav:…`), [STEP] 씩 옮기고 키운다.
 * 빈 곳은 둬도 되고, 위젯끼리 겹치거나 칸 밖으로 나가는 쪽으로는 가지 않는다(이웃 위젯·칸 끝에 딱 붙는 데까지). 화면 없이 시험한다(`HomeArrangementTest`).
 */
object WidgetFrames {
    const val STEP = 10

    /** 저장 글자 → 자리들. null 이면 null(처음, 기본 배치를 쓴다). 모르는 위젯·틀린 값은 버린다. */
    fun parse(s: String?): Map<HomeWidget, WidgetFrame>? = s?.split(';')?.mapNotNull { part ->
        val (k, v) = part.split(':', limit = 2).takeIf { it.size == 2 } ?: return@mapNotNull null
        val w = HomeWidget.of(k.trim()) ?: return@mapNotNull null
        val n = v.split(',').mapNotNull { it.trim().toIntOrNull() }.takeIf { it.size == 4 && it[2] > 0 && it[3] > 0 } ?: return@mapNotNull null
        w to WidgetFrame(n[0], n[1], n[2], n[3])
    }?.toMap()

    fun format(m: Map<HomeWidget, WidgetFrame>): String =
        m.entries.joinToString(";") { (w, f) -> "${w.key}:${f.x},${f.y},${f.w},${f.h}" }

    /** 칸([bw]×[bh]) 안으로 밀어 넣는다(칸보다 크면 칸 크기로) */
    fun fit(f: WidgetFrame, bw: Int, bh: Int): WidgetFrame {
        val w = minOf(f.w, bw)
        val h = minOf(f.h, bh)
        return WidgetFrame(f.x.coerceIn(0, bw - w), f.y.coerceIn(0, bh - h), w, h)
    }

    /**
     * 칸 높이 [bh] 에 모두 들게 줄인다(겹치지 않게, 2026-12-17 사용자 결정): 칸이 저장할 때보다 낮아졌으면(기기 상단 바·BOOX 앱별 DPI 등)
     * 아래로 넘친 만큼 위에서 아래로 이어진 위젯 줄에서 먼저 [STEP] 넘는 빈 곳을, 그다음 위젯 높이를 각자 최소([minH])까지, 그래도 넘치면 남은 빈 곳을 1dp 씩 줄인다.
     * 그래도 들지 않으면 넘친 위젯만 칸 안으로 밀어 넣는다([fit]). 폭은 [fit] 그대로.
     */
    fun fitBoard(frames: Map<HomeWidget, WidgetFrame>, bw: Int, bh: Int, minH: (HomeWidget) -> Int): Map<HomeWidget, WidgetFrame> {
        val fr = frames.mapValues { (_, f) -> fit(f.copy(y = 0), bw, Int.MAX_VALUE).copy(y = f.y) }
        if (fr.values.all { it.bottom <= bh }) return fr
        val ws = fr.keys.toList()
        // 위 이웃: 위에 있고 폭이 겹치는 위젯, 그 사이 빈 곳(위 이웃이 없으면 칸 위 끝에서)
        val above = ws.associateWith { b -> ws.filter { a -> a != b && fr.getValue(a).bottom <= fr.getValue(b).y && fr.getValue(a).x < fr.getValue(b).right && fr.getValue(b).x < fr.getValue(a).right } }
        val gap = HashMap<Pair<HomeWidget?, HomeWidget>, Int>()
        for (b in ws) {
            val fb = fr.getValue(b)
            if (above.getValue(b).isEmpty()) gap[null to b] = fb.y
            for (a in above.getValue(b)) gap[a to b] = fb.y - fr.getValue(a).bottom
        }
        val h = fr.mapValuesTo(HashMap()) { (_, f) -> f.h }
        val floorH = fr.mapValues { (w, f) -> minOf(f.h, maxOf(STEP, minH(w))) }
        val y = HashMap<HomeWidget, Int>()
        fun top(b: HomeWidget): Int = y.getOrPut(b) {
            val up = above.getValue(b)
            if (up.isEmpty()) gap.getValue(null to b) else up.maxOf { a -> top(a) + h.getValue(a) + gap.getValue(a to b) }
        }
        var guard = 0
        while (guard++ < 10_000) {
            y.clear()
            val low = ws.maxByOrNull { top(it) + h.getValue(it) } ?: break
            if (top(low) + h.getValue(low) <= bh) break
            // 넘친 위젯까지 이어진 줄(위로 그 자리를 정한 이웃을 따라)
            val chain = ArrayList<HomeWidget>()
            val gaps = ArrayList<Pair<HomeWidget?, HomeWidget>>()
            var c: HomeWidget? = low
            while (c != null) {
                chain += c
                val cc: HomeWidget = c
                val p = above.getValue(cc).maxByOrNull { a -> top(a) + h.getValue(a) + gap.getValue(a to cc) }
                gaps += p to cc
                c = p
            }
            val wideGap = gaps.filter { gap.getValue(it) > STEP }.maxByOrNull { gap.getValue(it) }
            val tall = chain.filter { h.getValue(it) > floorH.getValue(it) }.maxByOrNull { h.getValue(it) - floorH.getValue(it) }
            val anyGap = gaps.filter { gap.getValue(it) > 0 }.maxByOrNull { gap.getValue(it) }
            when {
                wideGap != null -> gap[wideGap] = gap.getValue(wideGap) - 1
                tall != null -> h[tall] = h.getValue(tall) - 1
                anyGap != null -> gap[anyGap] = gap.getValue(anyGap) - 1
                else -> break
            }
        }
        y.clear()
        return fr.mapValues { (w, f) -> fit(f.copy(y = top(w), h = h.getValue(w)), bw, bh) }
    }

    /** 서로 겹치는 위젯이 있는가(다 줄여도 칸에 들지 않아 [fitBoard] 가 밀어 넣은 자리는 저장하지 않는다) */
    fun overlapping(frames: Map<HomeWidget, WidgetFrame>): Boolean =
        frames.any { (a, fa) -> frames.any { (b, fb) -> a != b && fa.overlaps(fb) } }

    /** [w] 를 [f] 자리에 둘 수 있는가: 칸 안이고 다른 위젯과 겹치지 않는다 */
    fun free(frames: Map<HomeWidget, WidgetFrame>, w: HomeWidget, f: WidgetFrame, bw: Int, bh: Int): Boolean =
        f.x >= 0 && f.y >= 0 && f.right <= bw && f.bottom <= bh && frames.none { (o, of) -> o != w && of.overlaps(f) }

    /**
     * [f] 가 그 쪽으로 겹치지 않고 갈 수 있는 거리(dp): 칸 끝 또는 그 쪽에서 마주 보는 가장 가까운 위젯까지.
     * [dx]·[dy] 는 방향(하나만 −1·+1).
     */
    private fun room(frames: Map<HomeWidget, WidgetFrame>, w: HomeWidget, f: WidgetFrame, dx: Int, dy: Int, bw: Int, bh: Int): Int {
        var r = when {
            dx > 0 -> bw - f.right
            dx < 0 -> f.x
            dy > 0 -> bh - f.bottom
            else -> f.y
        }
        for ((o, of) in frames) {
            if (o == w) continue
            val facing = if (dx != 0) of.y < f.bottom && f.y < of.bottom else of.x < f.right && f.x < of.right
            if (!facing) continue
            val d = when {
                dx > 0 -> of.x - f.right
                dx < 0 -> f.x - of.right
                dy > 0 -> of.y - f.bottom
                else -> f.y - of.bottom
            }
            if (d >= 0) r = minOf(r, d)
        }
        return maxOf(0, r)
    }

    /**
     * 맞출 줄: [w] 말고 위젯들의 같은 방향 변(가로로 옮기면 왼쪽·오른쪽 변, 세로면 위·아래 변)과 그 변에서 [STEP] 바깥(위젯 사이 틈).
     * 위젯 자리는 10dp 칸에 있지 않을 수 있다(기본 배치·칸이 낮아져 줄인 자리·이웃에 딱 붙은 자리): 10dp 씩 더하기만 하면 옆 위젯과 끝이 맞을 수 없었다
     * (세로 최근 7일 아래 끝이 옆 위젯보다 5dp 위, 2026-12-18 사용자 지적)
     */
    private fun lines(frames: Map<HomeWidget, WidgetFrame>, w: HomeWidget, horizontal: Boolean): List<Int> =
        frames.filterKeys { it != w }.values.flatMap { o ->
            if (horizontal) listOf(o.x, o.right, o.x - STEP, o.right + STEP) else listOf(o.y, o.bottom, o.y - STEP, o.bottom + STEP)
        }

    /**
     * 변 [at] 을 [d] 만큼 옮길 때 실제로 옮길 만큼: 목표([at] + [d]) 에서 [STEP] 의 절반 안에 맞출 줄([lines])이 있으면 그 줄까지(가장 가까운 것, 같은 쪽으로 움직일 때만.
     * 절반까지만: 지금 자리 바로 옆 줄에 붙어 1dp 만 움직이지 않게).
     * 여러 변이 함께 움직이면([ats], 옮기기의 두 변) 줄에 가장 가까이 닿는 변으로.
     */
    private fun aligned(ats: List<Int>, d: Int, lines: List<Int>): Int {
        if (d == 0) return 0
        var best = d
        var gap = STEP / 2 + 1
        for (at in ats) for (l in lines) {
            val dd = l - at
            if (dd == 0 || (dd > 0) != (d > 0)) continue
            val off = Math.abs(dd - d)
            if (off < gap) { gap = off; best = dd }
        }
        return best
    }

    /** [d] 를 그 쪽 [room] 안으로(막히면 이웃 위젯·칸 끝에 딱 붙는다) */
    private fun clampTo(d: Int, back: Int, ahead: Int) = d.coerceIn(-back, ahead)

    /** [w] 를 [dx]·[dy](dp) 만큼 옮긴다. 겹치거나 칸 밖이면 이웃 위젯·칸 끝에 붙는 데까지(가로 먼저, 다음 세로). */
    fun move(frames: Map<HomeWidget, WidgetFrame>, w: HomeWidget, dx: Int, dy: Int, bw: Int, bh: Int): Map<HomeWidget, WidgetFrame> {
        var f = frames[w] ?: return frames
        if (dx != 0) f = f.copy(x = f.x + clampTo(aligned(listOf(f.x, f.right), dx, lines(frames, w, true)), room(frames, w, f, -1, 0, bw, bh), room(frames, w, f, 1, 0, bw, bh)))
        if (dy != 0) f = f.copy(y = f.y + clampTo(aligned(listOf(f.y, f.bottom), dy, lines(frames, w, false)), room(frames, w, f, 0, -1, bw, bh), room(frames, w, f, 0, 1, bw, bh)))
        return if (f == frames[w]) frames else frames + (w to f)
    }

    /**
     * 화살표 한 번: [move] 로 옮기고, 그쪽이 이웃 위젯에 막혀 못 가면 그 위젯 하나와 자리를 바꾼다([swap], 2026-12-17 사용자 결정).
     * 둘 이상에 막혔으면(아래에 반 폭 위젯 둘) 줄째만 바꾼다([bands]). 막은 위젯이 없으면(칸 끝) 그대로.
     */
    fun step(
        frames: Map<HomeWidget, WidgetFrame>, w: HomeWidget, dx: Int, dy: Int, bw: Int, bh: Int, min: (HomeWidget) -> Pair<Int, Int>,
    ): Map<HomeWidget, WidgetFrame> {
        val moved = move(frames, w, dx, dy, bw, bh)
        if (moved != frames) return moved
        val f = frames[w] ?: return frames
        val ahead = f.copy(x = f.x + 2 * dx, y = f.y + 2 * dy)
        val by = frames.filter { (o, of) -> o != w && of.overlaps(ahead) }.keys
        return when (by.size) {
            0 -> frames
            1 -> swap(frames, w, by.first(), bw, bh, min)
            else -> bands(frames, w, by.first(), bw, bh) ?: frames
        }
    }

    /** 크기를 바꾸는 변: 오른쪽 · 아래 · 왼쪽 · 위 */
    const val RIGHT = 0
    const val BOTTOM = 1
    const val LEFT = 2
    const val TOP = 3

    /**
     * 변 [edge] 를 옮길 수 있는 범위(dp, 오른쪽·아래로 +): 넓힐 때는 이웃 위젯·칸 끝에 붙는 데까지, 좁힐 때는 최소([minW]·[minH])까지
     * (이미 최소보다 작으면 더 좁히지 않는다). 맞은편 변은 그대로.
     */
    fun edgeRange(frames: Map<HomeWidget, WidgetFrame>, w: HomeWidget, edge: Int, minW: Int, minH: Int, bw: Int, bh: Int): IntRange {
        val f = frames[w] ?: return 0..0
        val shrinkW = maxOf(0, f.w - minW)
        val shrinkH = maxOf(0, f.h - minH)
        return when (edge) {
            RIGHT -> -shrinkW..room(frames, w, f, 1, 0, bw, bh)
            BOTTOM -> -shrinkH..room(frames, w, f, 0, 1, bw, bh)
            LEFT -> -room(frames, w, f, -1, 0, bw, bh)..shrinkW
            else -> -room(frames, w, f, 0, -1, bw, bh)..shrinkH
        }
    }

    /**
     * 변 [edge] 를 [by](dp, 오른쪽·아래로 +) 만큼 옮긴다([edgeRange] 안에서. 끝은 이웃 위젯·칸 끝에 딱 붙는다).
     * [snap] 이면 옮긴 변을 다른 위젯의 변에 맞춘다([aligned]), 아니면 [by] 그대로(내용이 최소보다 작아져 그만큼만 키울 때)
     */
    fun resizeEdge(
        frames: Map<HomeWidget, WidgetFrame>, w: HomeWidget, edge: Int, by: Int, minW: Int, minH: Int, bw: Int, bh: Int, snap: Boolean = true,
    ): Map<HomeWidget, WidgetFrame> {
        val f = frames[w] ?: return frames
        val at = when (edge) { RIGHT -> f.right; BOTTOM -> f.bottom; LEFT -> f.x; else -> f.y }
        val d = (if (snap) aligned(listOf(at), by, lines(frames, w, edge == RIGHT || edge == LEFT)) else by).coerceIn(edgeRange(frames, w, edge, minW, minH, bw, bh))
        if (d == 0) return frames
        val t = when (edge) {
            RIGHT -> f.copy(w = f.w + d)
            BOTTOM -> f.copy(h = f.h + d)
            LEFT -> f.copy(x = f.x + d, w = f.w - d)
            else -> f.copy(y = f.y + d, h = f.h - d)
        }
        return frames + (w to t)
    }

    /** 너비·높이를 [dw]·[dh](dp) 만큼(왼쪽 위는 그대로, 오른쪽·아래 변을 옮긴다) */
    fun resize(frames: Map<HomeWidget, WidgetFrame>, w: HomeWidget, dw: Int, dh: Int, minW: Int, minH: Int, bw: Int, bh: Int): Map<HomeWidget, WidgetFrame> {
        var r = frames
        if (dw != 0) r = resizeEdge(r, w, RIGHT, dw, minW, minH, bw, bh)
        if (dh != 0) r = resizeEdge(r, w, BOTTOM, dh, minW, minH, bw, bh)
        return r
    }

    /**
     * 홈 편집에서 누른 빈 곳([px]·[py] dp)의 자리: 그 점이 든 가장 넓은 빈 네모(다른 위젯과 [STEP] 떨어지고, 왼쪽·오른쪽은 여백 [x0] 안, [STEP] 칸에 맞춤).
     * 그 빈 곳 크기 그대로 넣고 크기는 사용자가 고친다(2026-12-17 사용자 결정). 위젯 사이 틈을 눌렀거나 [MIN_DP] 보다 좁으면 null.
     */
    fun emptyAt(frames: Map<HomeWidget, WidgetFrame>, px: Int, py: Int, x0: Int, bw: Int, bh: Int): WidgetFrame? {
        val cols = (bw - 2 * x0) / STEP
        val rows = bh / STEP
        val pc = (px - x0) / STEP
        val pr = py / STEP
        if (px < x0 || pc !in 0 until cols || pr !in 0 until rows) return null
        val open = openCells(frames, x0, cols, rows)
        if (!open[pr][pc]) return null
        var best: WidgetFrame? = null
        // 위 줄 t(누른 줄부터 위로) × 아래 줄 b(누른 줄부터 아래로): 그 줄들이 모두 빈 열 가운데 누른 열이 든 이어진 열
        val all = BooleanArray(cols) { true }
        for (t in pr downTo 0) {
            for (c in 0 until cols) all[c] = all[c] && open[t][c]
            if (!all[pc]) break
            val cur = all.copyOf()
            for (b in pr until rows) {
                if (b > pr) for (c in 0 until cols) cur[c] = cur[c] && open[b][c]
                if (!cur[pc]) break
                var l = pc
                while (l > 0 && cur[l - 1]) l--
                var r = pc
                while (r < cols - 1 && cur[r + 1]) r++
                val f = WidgetFrame(x0 + l * STEP, t * STEP, (r - l + 1) * STEP, (b - t + 1) * STEP)
                if (best == null || f.w * f.h > best.w * best.h) best = f
            }
        }
        return best?.takeIf { it.w >= MIN_DP && it.h >= MIN_DP }
    }

    /** [STEP] 칸마다 비었는지([rows] × [cols], 왼쪽 [x0] 부터): 위젯을 사방 [STEP] 늘린 것과 겹치지 않는다 */
    private fun openCells(frames: Map<HomeWidget, WidgetFrame>, x0: Int, cols: Int, rows: Int): Array<BooleanArray> {
        val around = frames.values.map { WidgetFrame(it.x - STEP, it.y - STEP, it.w + 2 * STEP, it.h + 2 * STEP) }
        return Array(rows) { r -> BooleanArray(cols) { c -> around.none { it.overlaps(WidgetFrame(x0 + c * STEP, r * STEP, STEP, STEP)) } } }
    }

    /**
     * `+ 위젯` 으로 넣을 자리: 칸 전체에서 가장 넓은 빈 네모(다른 위젯과 [STEP] 떨어지고 왼쪽·오른쪽 여백 [x0] 안, 넓이가 같으면 위에 있는 것).
     * 빈 곳을 최대한 채우고 크기는 사용자가 고친다(2026-12-17 사용자 결정). [MIN_DP] 보다 좁으면 null.
     */
    fun largestEmpty(frames: Map<HomeWidget, WidgetFrame>, x0: Int, bw: Int, bh: Int): WidgetFrame? {
        val cols = (bw - 2 * x0) / STEP
        val rows = bh / STEP
        if (cols <= 0 || rows <= 0) return null
        val open = openCells(frames, x0, cols, rows)
        // 줄마다 위로 이어진 빈 칸 높이(막대그래프)에서 가장 넓은 네모(스택), [MIN_DP] 이상만
        val min = (MIN_DP + STEP - 1) / STEP
        val height = IntArray(cols)
        var best: WidgetFrame? = null
        for (r in 0 until rows) {
            for (c in 0 until cols) height[c] = if (open[r][c]) height[c] + 1 else 0
            val stack = java.util.ArrayDeque<Int>()
            for (c in 0..cols) {
                val hc = if (c == cols) 0 else height[c]
                while (stack.isNotEmpty() && height[stack.peek()] >= hc) {
                    val hh = height[stack.pop()]
                    val left = if (stack.isEmpty()) 0 else stack.peek() + 1
                    val ww = c - left
                    if (hh >= min && ww >= min && (best == null || ww * hh * STEP * STEP > best.w * best.h))
                        best = WidgetFrame(x0 + left * STEP, (r - hh + 1) * STEP, ww * STEP, hh * STEP)
                }
                stack.push(c)
            }
        }
        return best
    }

    /** 모든 위젯의 가장 작은 폭·높이이자 위젯을 넣을 빈 곳의 가장 작은 크기(dp, 2026-12-17 사용자 결정) */
    const val MIN_DP = 50

    /** 끌어 놓기: 그 자리가 비었으면 바로 그 자리로, 아니면 [move] 처럼 막히기 전까지 */
    fun moveTo(frames: Map<HomeWidget, WidgetFrame>, w: HomeWidget, dx: Int, dy: Int, bw: Int, bh: Int): Map<HomeWidget, WidgetFrame> {
        val f = frames[w] ?: return frames
        val t = f.copy(x = f.x + aligned(listOf(f.x, f.right), dx, lines(frames, w, true)), y = f.y + aligned(listOf(f.y, f.bottom), dy, lines(frames, w, false)))
        return if (free(frames, w, t, bw, bh)) frames + (w to t) else move(frames, w, dx, dy, bw, bh)
    }

    /** 위아래로(가로로 겹치면) 또는 옆으로(세로로 겹치면) 놓인 [fa]·[fb] 의 순서를 바꾼 새 자리(크기 그대로), 아니면 null */
    private fun stacked(fa: WidgetFrame, fb: WidgetFrame): Pair<WidgetFrame, WidgetFrame>? {
        val xs = fa.x < fb.right && fb.x < fa.right
        val ys = fa.y < fb.bottom && fb.y < fa.bottom
        return when {
            xs && !ys -> if (fa.y < fb.y) fa.copy(y = fb.bottom - fa.h) to fb.copy(y = fa.y)
                else fa.copy(y = fb.y) to fb.copy(y = fa.bottom - fb.h)
            ys && !xs -> if (fa.x < fb.x) fa.copy(x = fb.right - fa.w) to fb.copy(x = fa.x)
                else fa.copy(x = fb.x) to fb.copy(x = fa.right - fb.w)
            else -> null
        }
    }

    /**
     * 줄 바꾸기: 위아래로 떨어진 [a]·[b] 가 각각 옆 위젯과 한 줄(세로로 겹치는 위젯끼리 [band])이면 두 줄의 순서를 바꾼다(크기·가로 자리 그대로,
     * 사이 위젯은 그 사이에 남고 간격도 그대로). 옆으로 떨어졌으면 세로 줄(칸)로 같게. 한 줄이 상대 줄 위젯을 품거나 칸 밖이면 null.
     * (반 폭 사진 아래 한 줄 전체 위젯과는 왼쪽 위만 바꾸기도 위아래 바꾸기도 겹쳐 사진이 내려가지 않았다, 2026-12-17)
     */
    private fun bands(frames: Map<HomeWidget, WidgetFrame>, a: HomeWidget, b: HomeWidget, bw: Int, bh: Int): Map<HomeWidget, WidgetFrame>? {
        val fa = frames.getValue(a)
        val fb = frames.getValue(b)
        val vertical = !(fa.y < fb.bottom && fb.y < fa.bottom)
        if (!vertical && fa.x < fb.right && fb.x < fa.right) return null
        fun lo(f: WidgetFrame) = if (vertical) f.y else f.x
        fun hi(f: WidgetFrame) = if (vertical) f.bottom else f.right
        fun shift(f: WidgetFrame, d: Int) = if (vertical) f.copy(y = f.y + d) else f.copy(x = f.x + d)
        // 한 줄: [w] 와 그 줄 방향으로 겹치는 위젯들(이어서)
        fun band(w: HomeWidget): Pair<Set<HomeWidget>, IntRange> {
            val set = mutableSetOf(w)
            var start = lo(frames.getValue(w))
            var end = hi(frames.getValue(w))
            while (true) {
                val more = frames.filter { (o, f) -> o !in set && lo(f) < end && start < hi(f) }
                if (more.isEmpty()) break
                more.forEach { (o, f) -> set += o; start = minOf(start, lo(f)); end = maxOf(end, hi(f)) }
            }
            return set to (start until end)
        }
        val (sa, ra) = band(a)
        val (sb, rb) = band(b)
        if (sa.any { it in sb }) return null
        val (up, low) = if (ra.first < rb.first) (sa to ra) to (sb to rb) else (sb to rb) to (sa to ra)
        val (upSet, upR) = up
        val (lowSet, lowR) = low
        val upH = upR.last + 1 - upR.first
        val lowH = lowR.last + 1 - lowR.first
        val out = frames.mapValues { (w, f) ->
            when {
                w in lowSet -> shift(f, upR.first - lowR.first)
                w in upSet -> shift(f, lowR.last - upR.last)
                // 두 줄 사이 위젯은 줄 높이 차이만큼
                lo(f) >= upR.last + 1 && hi(f) <= lowR.first -> shift(f, lowH - upH)
                else -> f
            }
        }
        return out.takeIf { m -> m.all { (w, f) -> free(m, w, f, bw, bh) } }
    }

    /**
     * [a]·[b] 자리 바꾸기: 크기는 그대로 왼쪽 위만 바꿔 겹치지 않으면 그것, 위아래(옆)로 놓였으면 순서만, 그다음 두 위젯이 든 줄째([bands]),
     * 아니면 자리째(크기까지) 바꾼다(각자 최소 [min] 이상일 때).
     * 둘 다 안 되면 그대로.
     */
    fun swap(frames: Map<HomeWidget, WidgetFrame>, a: HomeWidget, b: HomeWidget, bw: Int, bh: Int, min: (HomeWidget) -> Pair<Int, Int>): Map<HomeWidget, WidgetFrame> {
        val fa = frames[a] ?: return frames
        val fb = frames[b] ?: return frames
        val na = fa.copy(x = fb.x, y = fb.y)
        val nb = fb.copy(x = fa.x, y = fa.y)
        val moved = frames + (a to na) + (b to nb)
        if (!na.overlaps(nb) && free(moved, a, na, bw, bh) && free(moved, b, nb, bw, bh)) return moved
        // 위아래(또는 옆)로 놓인 두 위젯은 크기 그대로 순서만 바꾼다: 먼저 놓인 자리 처음에 뒤 위젯, 뒤 위젯이 끝나던 자리에 앞 위젯의 끝을 맞춘다
        // (높이가 다르면 왼쪽 위만 바꿔서는 겹쳐 바뀌지 않았다, 2026-12-17)
        stacked(fa, fb)?.let { (na2, nb2) ->
            val m2 = frames + (a to na2) + (b to nb2)
            if (!na2.overlaps(nb2) && free(m2, a, na2, bw, bh) && free(m2, b, nb2, bw, bh)) return m2
        }
        bands(frames, a, b, bw, bh)?.let { return it }
        val (aw, ah) = min(a)
        val (bmw, bmh) = min(b)
        if (fb.w >= aw && fb.h >= ah && fa.w >= bmw && fa.h >= bmh) return frames + (a to fb) + (b to fa)
        return frames
    }
}

/**
 * 위젯 꾸미기(홈 편집 › 위젯의 `편집`): 테두리 켬/끔, 모서리 둥글기(dp), 내부 여백(dp, 위·오른쪽·아래·왼쪽 따로), 배경 색([fill]: 흑백 테마는 회색 진하기 %, 컬러 테마는 고른 색),
 * 배경 사진([image], 파일은 [WidgetPhoto.background]), 배경 사진 연하게([fade]%, 사진을 흰색과 섞는다. 배경 색은 진하기를 직접 고르니 쓰지 않는다). 표지 그림자([shadow]).
 * 처음은 모두 없음(지금 홈과 같다). 저장은 위젯 이름 → `b,r8,gE0E0E0,p10,i,w50`([WidgetStyles], 여백이 변마다 다르면 `pt10,pb20`, 그림자를 끄면 `s0`).
 */
data class WidgetStyle(
    val border: Boolean = false, val radius: Int = 0,
    /**
     * 배경 색(0xFFRRGGBB, null 이면 없음). 흑백 테마는 `없음 · 흰색 · 5% … 100%`(회색 진하기)로 고르고, 컬러 테마는 색 칸·`#RRGGBB` 로 고른다(2026-12-17 사용자 결정:
     * 테마 색면은 어느 색인지 알 수 없어 빼고 색 고르기만). 컬러 테마에서 고른 색은 흑백 테마에서 같은 밝기의 회색으로 그린다
     */
    val fill: Int? = null,
    /** 배경 색 진하기(%, 100 이면 불투명). 낮추면 뒤의 홈 배경 사진이 비친다(2026-12-17 사용자 요청) */
    val fillOpacity: Int = 100,
    val padTop: Int = 0, val padRight: Int = 0, val padBottom: Int = 0, val padLeft: Int = 0,
    val image: Boolean = false, val fade: Int = 0,
    /** 표지 그림자(표지가 든 위젯: 맨 앞 책 · 함께 읽는 책). 처음은 켬(다른 홈 모양과 같다) */
    val shadow: Boolean = true,
    /** 함께 읽는 책 표지 아래 글자: [SHELF_FULL] 제목 · 앱 · 진행률 글자 · [SHELF_TITLE_BAR] 제목 + 진행률 막대 · [SHELF_BAR] 진행률 막대만(2026-12-17 사용자 결정) */
    val shelfText: Int = SHELF_FULL,
    /** 제목(위젯 이름)을 보인다. null 이면 위젯의 처음 값([HomeWidget.titleByDefault]) */
    val title: Boolean? = null,
    /** 제목 아래 구분선. null 이면 위젯의 처음 값([HomeWidget.lineByDefault]) */
    val line: Boolean? = null,
    /** 자주 쓰는 앱 위젯의 아이콘 크기(dp, 0 이면 줄 높이·칸 폭에 맞춰 저절로. [ICON_SIZES]). 줄에 들지 않으면 잘린다 */
    val icon: Int = 0,
    /** 연속 읽기 위젯의 하루 표시: 불꽃([MARK_FLAME]) · 고양이 발바닥([MARK_PAW]) · 독서 기록의 원([MARK_RING]) */
    val mark: Int = MARK_FLAME,
    /** 상단 위젯의 시계 글자 크기(%, 기본 모양의 시계가 100) */
    val clockScale: Int = 100,
    /** 상단 위젯의 상태 줄 글자·아이콘 크기(%) */
    val statusScale: Int = 100,
    /**
     * 위젯 안 내용의 가로 정렬([ALIGN_LEFT]·[ALIGN_CENTER]·[ALIGN_RIGHT], null 이면 위젯의 처음 값 [HomeWidget.defaultAlign]). 기본 설정 `정렬`, 모든 위젯 같은 항목:
     * 글자는 그 정렬로, 칸 · 아이콘 묶음은 위젯보다 좁을 때 그 묶음을(2026-12-20 사용자 결정. 시계 · 상태는 시계와 상태 줄을 함께, 그 전의 상태 줄 정렬은 버린다)
     */
    val align: Int? = null,
    /** 달력 위젯의 한 주 시작(일요일 · 월요일). null 이면 설정 › 독서 › 한 주 시작 */
    val weekStart: DayOfWeek? = null,
    /**
     * 큰 글(문구 위젯의 글 · 숫자 통계 위젯의 숫자)과 작은 글(문구 위젯의 출처 · 숫자 통계 위젯의 이름)의 색(null 이면 큰 글 검정 · 작은 글 회색)과
     * 문구 위젯의 크기(%, 숫자 통계 위젯은 칸 크기로 저절로). [text]·[note] 는 문구 위젯의 글(여러 줄)·출처(비우면 없음)
     */
    val text: String = "", val textScale: Int = 100, val textColor: Int? = null,
    val note: String = "", val noteScale: Int = 100, val noteColor: Int? = null,
    /**
     * 글꼴(설정 › 화면 › 글자 · 간격 › 글꼴로 넣은 글꼴의 id, [Fonts.DEVICE] 는 기기 글꼴, null 이면 앱 글꼴): 상단 위젯의 시계 · 문구 위젯의 글 · 출처.
     * 뺀 글꼴이면 앱 글꼴로 그린다
     */
    val clockFont: String? = null, val textFont: String? = null, val noteFont: String? = null,
    /**
     * 내용 색(null 이면 자동): 위젯 안 글자 · 선 · 그림 · 독서 달력 칸을 이 색의 단계로 그린다(표지 · 사진 · 컬러 아이콘은 그대로).
     * 컬러 테마는 기본 설정 › 내용 › 색, 흑백 테마는 › 밝기(같은 밝기의 회색으로 그린다). 2026-12-18 사용자 결정, [inkOf]
     */
    val ink: Int? = null,
    /** 숫자 통계 위젯이 보이는 통계([NumberStat] 순번) */
    val stat: Int = 0,
    /** 사진(사진 위젯은 그 사진, 다른 위젯은 배경 사진)의 보일 자리: 사진에서 보일 곳 가운데(천분율, 처음은 가운데)와 확대(%, 100 이면 사진을 꽉 채우는 가장 큰 틀) */
    val focus: PhotoFocus = PhotoFocus(),
    /** 책장 · 책 탑 위젯의 책: 올해 읽은 책만([caseYear], 아니면 전체)과 고른 카테고리([caseCats], 비면 `전체` = 통계에서 뺀 카테고리만 빼고. [StatsFilter]) */
    val caseYear: Boolean = false, val caseCats: Set<Long> = emptySet(),
    /** 책장 · 책 탑 위젯의 입체 효과(둥근 명암·그림자). 끄면 바깥선만 있는 납작한 책 */
    val caseDepth: Boolean = true,
    /** 책장 위젯의 단 수(0 이면 `자동`: 위젯 높이로). 위젯이 낮아 다 들지 않으면 드는 만큼만 그리고 값은 그대로 둔다 */
    val caseShelves: Int = 0,
    /** 책장 · 책 탑 위젯의 책등: 실제 책등 사진 대신 제목·저자를 쓴 그린 책등으로(사진은 제목이 잘 안 읽히는 책이 있다, 2026-12-27 사용자 결정) */
    val caseDrawn: Boolean = false,
) {
    /** [kind] 위젯의 제목을 보이는지(정하지 않았으면 그 위젯의 처음 값) */
    fun titleOf(kind: HomeWidget) = title ?: kind.titleByDefault

    /** 제목 아래 구분선을 그리는지: 제목을 끄면 제목 줄이 통째로 빠져 늘 없고, 켜져 있으면 정한 값(없으면 위젯의 처음 값 [HomeWidget.lineByDefault]) */
    fun showLine(kind: HomeWidget) = titleOf(kind) && (line ?: kind.lineByDefault)

    /** [kind] 위젯의 정렬(고르지 않았으면 그 위젯의 처음 값) */
    fun alignOf(kind: HomeWidget) = align ?: kind.defaultAlign

    /** 네 변 여백이 같으면 그 값, 다르면 null */
    val padAll: Int? get() = padTop.takeIf { it == padRight && it == padBottom && it == padLeft }

    /** 네 변 모두 [p] */
    fun withPad(p: Int) = copy(padTop = p, padRight = p, padBottom = p, padLeft = p)

    /** 그릴 배경 색(없으면 null, 흑백 테마면 같은 밝기의 회색으로) */
    fun fillColor(): Int? = fill?.let(::shown)?.let { c -> (c and 0xFFFFFF) or (Math.round(255 * fillOpacity / 100f) shl 24) }

    /**
     * 문구 위젯의 글·출처(숫자 통계는 숫자·이름)를 그릴 색. 고른 색이 있으면 그 색(흑백 테마면 같은 밝기의 회색), 없으면 검정·회색.
     * 내용 색이 있으면 글은 내용 색, 출처는 흑백 테마는 내용 색 그대로 · 컬러 테마는 단계로([ContentWidget] 와 같은 규칙)
     */
    fun textInk(ink: WidgetInk?): Int = textColor?.let(::shown) ?: ink?.map(Ui.BLACK) ?: Ui.BLACK
    fun noteInk(ink: WidgetInk?): Int = noteColor?.let(::shown) ?: ink?.let { if (Palette.current.color) it.map(Ui.GRAY) else it.ink } ?: Ui.GRAY

    /**
     * 위젯 안을 그릴 내용 색(바꿀 것이 없으면 null: 자동인데 배경이 밝다). 배경은 [inkBg], 자동은 그 배경에서 검정과 흰색 중 대비가 큰 쪽(WCAG 대비비).
     * [under] 는 위젯 밑(홈 배경 사진의 그 자리 평균 색, 없으면 흰색), [photo] 는 위젯 배경 사진의 평균 색(없으면 null)
     */
    fun inkOf(under: Int = Color.WHITE, photo: Int? = null): WidgetInk? {
        val bg = inkBg(under, photo)
        val chosen = ink?.let(::shown)
        if (chosen == null && WidgetInk.auto(bg) == Ui.BLACK) return null
        return WidgetInk(bg, chosen ?: WidgetInk.auto(bg))
    }

    /**
     * 내용 색을 정할 때의 배경: 위젯 배경 사진이 있으면 그 평균 색(사진이 배경 색을 덮는다), 없으면 배경 색을 진하기만큼 [under] 위에 섞은 색.
     * 사진도 배경 색처럼 한 색으로 본다(2026-12-18 사용자 결정)
     */
    private fun inkBg(under: Int, photo: Int?): Int = photo
        ?: fillColor()?.let { c -> WidgetInk.mix(under, c or 0xFF000000.toInt(), (c ushr 24) / 255f) } ?: under

    companion object {
        /** [shelfText]: 홈 책 칸 글자 단계와 같은 번호(③ · ② · ①) */
        const val SHELF_FULL = 0
        const val SHELF_TITLE_BAR = 1
        const val SHELF_BAR = 2
        const val ALIGN_LEFT = 0
        const val ALIGN_CENTER = 1
        const val ALIGN_RIGHT = 2

        /** 폭 [w] 를 정렬 [align] 에 따라 [left]~[right] 안에 둘 때의 왼쪽 끝(상단 위젯 · 숫자 통계 · 최근 7일 · 독서 달력) */
        fun startX(align: Int, w: Float, left: Float, right: Float) = when (align) {
            ALIGN_LEFT -> left
            ALIGN_CENTER -> (left + right - w) / 2
            else -> right - w
        }
        /** 상단 위젯 글자 크기(%) 범위·한 번에 바꾸는 만큼 */
        const val SCALE_MIN = 50
        const val SCALE_MAX = 200
        const val SCALE_STEP = 10
        /** 흑백 테마의 회색 진하기(%) 한 번에 바꾸는 만큼 */
        const val GRAY_STEP = 5
        /**
         * 컬러 테마의 색 칸(4줄 × 6): 회색 · 옅은 색 · 중간 색 · 진한 색(빨강 · 주황 · 노랑 · 초록 · 파랑 · 보라). 컬러 전자잉크는 낼 수 있는 색이 적어
         * 끌어 고르는 색상환 대신 정해 둔 칸에서 누르고, 그 밖의 색은 `#RRGGBB` 로 넣는다
         */
        val SWATCHES = listOf(
            0xF2F2F2, 0xE0E0E0, 0xC8C8C8, 0xA0A0A0, 0x707070, 0x404040,
            0xFBE3E1, 0xFCEBD5, 0xFBF4CF, 0xE2F1DC, 0xDCEBF5, 0xE9E1F2,
            0xF2B8B0, 0xF5CF9F, 0xF0E08A, 0xB9DDA6, 0xA9CCE8, 0xC9B6E0,
            0xD9534F, 0xE08A2E, 0xD4B21F, 0x5A9E4B, 0x3E7CB8, 0x7E5AA8,
        ).map { it or 0xFF000000.toInt() }
        /** 둥근 모서리(dp, 각지게는 0) */
        const val ROUND = 12
        const val MARK_FLAME = 0
        const val MARK_PAW = 1
        const val MARK_RING = 2
        /** 누를 때마다 이 차례로 */
        val MARKS = listOf(MARK_FLAME, MARK_PAW, MARK_RING)
        /** 자주 쓰는 앱 아이콘 크기로 고를 수 있는 것(dp, 0 은 자동) */
        val ICON_SIZES = listOf(0, 24, 32, 40, 48, 56, 64, 72, 80)
        /** 내부 여백(dp)의 범위 */
        val PADS = listOf(0, 10, 20, 30)
        /** 배경 사진 연하게(%) 한 번에 바꾸는 만큼과 가장 연하게 */
        const val FADE_STEP = 10
        const val FADE_MAX = 70
        /** 배경 색 진하기(%) 한 번에 바꾸는 만큼과 가장 연하게 */
        const val OPACITY_STEP = 10
        const val OPACITY_MIN = 10
        /** 1.9.6 다음 시험판의 배경 색 `f1`·`f2`(옅은 회색·회색). 크레마는 연한 회색을 어둡게 그려 디자인 값보다 밝게 잡았다(CLAUDE.md 기기 특성) */
        const val LEGACY_LIGHT = 0xFFF2F2F2.toInt()
        const val LEGACY_GRAY = 0xFFE0E0E0.toInt()

        /** 색 [c] 의 회색 진하기(%, 밝기 가중 0.299·0.587·0.114, 흰색 0 · 검정 100) */
        fun grayPct(c: Int): Int {
            val l = (299 * (c shr 16 and 0xFF) + 587 * (c shr 8 and 0xFF) + 114 * (c and 0xFF)) / 1000
            return Math.round((255 - l) * 100f / 255)
        }

        /** 그릴 색: 컬러 테마는 그대로, 흑백 테마는 같은 밝기의 회색 */
        fun shown(c: Int): Int = if (Palette.current.color) c else gray(grayPct(c))

        /** 진하기 [pct]% 의 회색 */
        fun gray(pct: Int): Int {
            val v = 255 - Math.round(255 * pct.coerceIn(0, 100) / 100f)
            return 0xFF000000.toInt() or (v shl 16) or (v shl 8) or v
        }

        /** 저장 글자 `gE0E0E0` 의 색 */
        fun hex(c: Int) = "%06X".format(c and 0xFFFFFF)

        /** `#RRGGBB`·`RRGGBB` 를 색으로(틀리면 null) */
        fun parseHex(s: String): Int? = s.trim().removePrefix("#").takeIf { it.length == 6 }?.toIntOrNull(16)?.let { it or 0xFF000000.toInt() }
    }
}

/** 위젯마다 꾸미기 저장 글자 `main:b,r8,f1,p10,i,w50;also:f2` */
object WidgetStyles {
    fun parse(s: String?): Map<String, WidgetStyle> = s.orEmpty().split(';').mapNotNull { part ->
        val (k, v) = part.split(':', limit = 2).takeIf { it.size == 2 } ?: return@mapNotNull null
        var st = WidgetStyle()
        v.split(',').forEach { t ->
            when {
                t == "b" -> st = st.copy(border = true)
                // 정렬 za(모든 위젯). 2026-12-20 전에는 시계 · 상태의 시계 정렬이 za · 상태 줄 정렬이 zb, 문구의 정렬이 zr 였다:
                // za · zr 은 그대로 정렬로 읽고, zb 는 버린다(시계 · 상태는 시계와 상태 줄을 함께 정렬, 사용자 결정)
                t.startsWith("za") || t.startsWith("zr") -> t.drop(2).toIntOrNull()?.let { st = st.copy(align = it.coerceIn(WidgetStyle.ALIGN_LEFT, WidgetStyle.ALIGN_RIGHT)) }
                // 상단 위젯: zc 시계 크기 · zs 상태 줄 크기
                t.startsWith("zc") -> t.drop(2).toIntOrNull()?.let { st = st.copy(clockScale = it.coerceIn(WidgetStyle.SCALE_MIN, WidgetStyle.SCALE_MAX)) }
                t.startsWith("zs") -> t.drop(2).toIntOrNull()?.let { st = st.copy(statusScale = it.coerceIn(WidgetStyle.SCALE_MIN, WidgetStyle.SCALE_MAX)) }
                // 문구 위젯: zq 글자 크기 · q 글(UTF-8 을 URL 용 Base64 로: 저장 구분자 `;` `:` `,` 가 글에 있어도 깨지지 않게)
                t.startsWith("zq") -> t.drop(2).toIntOrNull()?.let { st = st.copy(textScale = it.coerceIn(WidgetStyle.SCALE_MIN, WidgetStyle.SCALE_MAX)) }
                t.startsWith("q") -> decode(t.drop(1))?.let { st = st.copy(text = it) }
                // 출처: u 글 · zu 크기, 색: zv 글 · zw 출처
                t.startsWith("u") -> decode(t.drop(1))?.let { st = st.copy(note = it) }
                t.startsWith("zu") -> t.drop(2).toIntOrNull()?.let { st = st.copy(noteScale = it.coerceIn(WidgetStyle.SCALE_MIN, WidgetStyle.SCALE_MAX)) }
                t.startsWith("zv") -> WidgetStyle.parseHex(t.drop(2))?.let { st = st.copy(textColor = it) }
                t.startsWith("zw") -> WidgetStyle.parseHex(t.drop(2))?.let { st = st.copy(noteColor = it) }
                // 글꼴: zf 시계 · zg 문구 글 · zh 출처(넣은 글꼴 id `<파일>#<순번>` 이나 `device`, 구분자가 없는 글자)
                t.startsWith("zf") -> t.drop(2).takeIf { it.isNotEmpty() }?.let { st = st.copy(clockFont = it) }
                t.startsWith("zg") -> t.drop(2).takeIf { it.isNotEmpty() }?.let { st = st.copy(textFont = it) }
                t.startsWith("zh") -> t.drop(2).takeIf { it.isNotEmpty() }?.let { st = st.copy(noteFont = it) }
                // 내용 색: zk RRGGBB
                t.startsWith("zk") -> WidgetStyle.parseHex(t.drop(2))?.let { st = st.copy(ink = it) }
                // 책장: zx 입체 효과 끔 · zy 올해 읽은 책만 · zn 단 수 · zd 책등 사진 대신 제목 · zm 카테고리 id 들(`.` 로 잇는다)
                t == "zx" -> st = st.copy(caseDepth = false)
                t == "zd" -> st = st.copy(caseDrawn = true)
                t == "zy" -> st = st.copy(caseYear = true)
                t.startsWith("zn") -> t.drop(2).toIntOrNull()?.let { st = st.copy(caseShelves = maxOf(0, it)) }
                t.startsWith("zm") -> st = st.copy(caseCats = t.drop(2).split('.').mapNotNull { it.toLongOrNull() }.toSet())
                // 숫자 통계: e 통계 순번
                t.startsWith("e") -> t.drop(1).toIntOrNull()?.takeIf { it in NumberStat.entries.indices }?.let { st = st.copy(stat = it) }
                t == "i" -> st = st.copy(image = true)
                t == "s0" -> st = st.copy(shadow = false)
                t.startsWith("zt") -> t.drop(2).toIntOrNull()?.let { st = st.copy(shelfText = it.coerceIn(WidgetStyle.SHELF_FULL, WidgetStyle.SHELF_BAR)) }
                t == "t0" -> st = st.copy(title = false)
                t == "t1" -> st = st.copy(title = true)
                t.startsWith("c") -> PhotoFocus.parse(t.drop(1))?.let { st = st.copy(focus = it) }
                t == "l0" -> st = st.copy(line = false)
                t == "l1" -> st = st.copy(line = true)
                t.startsWith("n") -> t.drop(1).toIntOrNull()?.let { st = st.copy(icon = it) }
                t.startsWith("k") -> t.drop(1).toIntOrNull()?.let { st = st.copy(mark = it) }
                t.startsWith("d") -> t.drop(1).toIntOrNull()?.takeIf { it in 1..7 }?.let { st = st.copy(weekStart = DayOfWeek.of(it)) }
                t.startsWith("r") -> t.drop(1).toIntOrNull()?.let { st = st.copy(radius = it) }
                t.startsWith("o") -> t.drop(1).toIntOrNull()?.let { st = st.copy(fillOpacity = it.coerceIn(WidgetStyle.OPACITY_MIN, 100)) }
                t.startsWith("g") -> WidgetStyle.parseHex(t.drop(1))?.let { st = st.copy(fill = it) }
                // 같은 날 시험판의 배경 색 번호(옅은 회색 · 회색 · 테마 색면). 테마 색면은 지금 테마의 그 색으로
                t.startsWith("f") -> when (t.drop(1).toIntOrNull()) {
                    1 -> st = st.copy(fill = WidgetStyle.LEGACY_LIGHT)
                    2 -> st = st.copy(fill = WidgetStyle.LEGACY_GRAY)
                    3 -> st = st.copy(fill = Palette.current.field ?: WidgetStyle.LEGACY_LIGHT)
                }
                t.startsWith("pt") -> t.drop(2).toIntOrNull()?.let { st = st.copy(padTop = it) }
                t.startsWith("pr") -> t.drop(2).toIntOrNull()?.let { st = st.copy(padRight = it) }
                t.startsWith("pb") -> t.drop(2).toIntOrNull()?.let { st = st.copy(padBottom = it) }
                t.startsWith("pl") -> t.drop(2).toIntOrNull()?.let { st = st.copy(padLeft = it) }
                t.startsWith("p") -> t.drop(1).toIntOrNull()?.let { st = st.withPad(it) }
                t.startsWith("w") -> t.drop(1).toIntOrNull()?.let { st = st.copy(fade = it) }
            }
        }
        k.trim() to st
    }.toMap()

    /** 여백 글자: 네 변이 같으면 `p10`, 다르면 0 이 아닌 변마다 `pt10` 처럼 */
    private fun pads(st: WidgetStyle): Array<String?> = st.padAll?.let { arrayOf("p$it".takeIf { it != "p0" }) }
        ?: arrayOf(
            "pt${st.padTop}".takeIf { st.padTop > 0 }, "pr${st.padRight}".takeIf { st.padRight > 0 },
            "pb${st.padBottom}".takeIf { st.padBottom > 0 }, "pl${st.padLeft}".takeIf { st.padLeft > 0 },
        )

    /** 문구 위젯의 글: UTF-8 을 URL 용 Base64 로(저장 구분자 `;` `:` `,` 가 글에 있어도 깨지지 않게) */
    private fun encode(t: String) = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(t.toByteArray(Charsets.UTF_8))
    private fun decode(t: String) = runCatching { String(java.util.Base64.getUrlDecoder().decode(t), Charsets.UTF_8) }.getOrNull()

    fun format(m: Map<String, WidgetStyle>): String = m.filterValues { it != WidgetStyle() }.entries.joinToString(";") { (k, st) ->
        k + ":" + listOfNotNull(
            "b".takeIf { st.border }, "r${st.radius}".takeIf { st.radius > 0 }, st.fill?.let { "g" + WidgetStyle.hex(it) }, "o${st.fillOpacity}".takeIf { st.fill != null && st.fillOpacity != 100 },
            *pads(st), "i".takeIf { st.image }, "w${st.fade}".takeIf { st.image && st.fade > 0 },
            "s0".takeIf { !st.shadow }, "zt${st.shelfText}".takeIf { st.shelfText != WidgetStyle.SHELF_FULL }, st.title?.let { if (it) "t1" else "t0" }, st.focus.takeIf { it != PhotoFocus() }?.let { "c$it" }, st.line?.let { if (it) "l1" else "l0" }, "n${st.icon}".takeIf { st.icon > 0 }, "k${st.mark}".takeIf { st.mark != WidgetStyle.MARK_FLAME }, st.weekStart?.let { "d${it.value}" },
            "zc${st.clockScale}".takeIf { st.clockScale != 100 }, st.align?.let { "za$it" },
            "zs${st.statusScale}".takeIf { st.statusScale != 100 },
            st.text.takeIf { it.isNotEmpty() }?.let { "q" + encode(it) },
            "zq${st.textScale}".takeIf { st.textScale != 100 },
            st.textColor?.let { "zv" + WidgetStyle.hex(it) },
            st.note.takeIf { it.isNotEmpty() }?.let { "u" + encode(it) },
            "zu${st.noteScale}".takeIf { st.noteScale != 100 }, st.noteColor?.let { "zw" + WidgetStyle.hex(it) },
            "e${st.stat}".takeIf { st.stat != 0 },
            st.clockFont?.let { "zf$it" }, st.textFont?.let { "zg$it" }, st.noteFont?.let { "zh$it" },
            st.ink?.let { "zk" + WidgetStyle.hex(it) },
            "zx".takeIf { !st.caseDepth }, "zy".takeIf { st.caseYear }, "zn${st.caseShelves}".takeIf { st.caseShelves > 0 }, "zd".takeIf { st.caseDrawn }, st.caseCats.takeIf { it.isNotEmpty() }?.let { "zm" + it.sorted().joinToString(".") },
        ).joinToString(",")
    }
}

/**
 * 모든 위젯의 바탕(위젯은 이것을 상속한다): 꾸미기([WidgetStyle])를 한 곳에서 그린다.
 * 차례는 배경(색 → 사진, 둘 다 연하게) → 내용 → 테두리. 내부 여백은 상자의 padding, 내용은 그 안([drawContent] 의 칸·담은 뷰).
 * 배경을 뷰 배경으로 두지 않는다(크레마가 배경 있는 뷰 묶음에 명암 필터를 다시 건다). 직접 그리는 위젯은 [drawContent] 를 덮고
 * ([StatWidget]·[PhotoWidget]), 홈 화면에서 만든 뷰를 담는 위젯은 [ContentWidget].
 */
abstract class WidgetBox(context: Context, val kind: HomeWidget, val style: WidgetStyle, private val land: Boolean) : FrameLayout(context) {
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    /** 내용 색(없으면 원래 색 그대로). 배경 사진은 크기 · 자리를 알아야 재므로 배치할 때 다시 정한다([updateInk]) */
    protected var ink: WidgetInk? = style.inkOf()
        private set
    /** 내용 색을 정한 배경: 위젯 밑(홈 배경 사진의 그 자리 평균 색, 없으면 흰색) · 위젯 배경 사진의 평균 색(없으면 null) */
    var inkUnder = Color.WHITE
        private set
    var inkPhoto: Int? = null
        private set
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.style = Paint.Style.STROKE; color = ink?.map(Ui.BLACK) ?: Ui.BLACK; strokeWidth = context.dpf(1.5f) }
    private val color = Palette.current.color
    private var bg: Bitmap? = null
    private var bgMade = ""

    // 제목 줄이 원래 없던 위젯([HomeWidget.boxTitle])의 제목 줄: 통계 위젯의 제목과 같은 모양(굵은 13sp 회색, 위 6dp, 구분선은 글자 아래 8dp 에 1dp,
    // 그 아래 내용은 선이 있으면 [HomeActivity.SHELF_CELL_TOP_DP] · 없으면 6dp). 내용 칸은 그만큼 내려간다(위 padding)
    private val headTitle = kind.boxTitle && style.titleOf(kind)
    private val headLine = kind.boxTitle && style.showLine(kind)
    private val headPaint = headPaint(context)
    private val headBase = headBase(headPaint, context)
    private val headLineY = headLineY(headPaint, context)
    private val headThick = headThick(context)
    private val headH = headHeight(context, kind, style)
    /** 줄여 둔 제목 글자와 그때의 폭(폭이 바뀔 때만 다시 줄인다) */
    private var headName = ""
    private var headNameW = -1

    init {
        setWillNotDraw(false)
        setPadding(context.dp(style.padLeft), context.dp(style.padTop) + headH, context.dp(style.padRight), context.dp(style.padBottom))
        contentDescription = context.getString(kind.label)
    }

    /** 직접 그리는 내용: 캔버스는 내용 칸 왼쪽 위가 (0, 0), 크기 [w]×[h], 상자 모양으로 잘린다 */
    protected open fun drawContent(canvas: Canvas, w: Int, h: Int) {}

    /** [drawContent] 를 내용 색으로 바꿔 그리는지(사진을 그리거나 글자 색을 스스로 정하는 위젯은 끈다) */
    protected open val inkLayer: Boolean get() = true

    /** 내용 색이 바뀌었을 때(글자 색을 스스로 정하는 위젯이 그 색을 다시 정한다) */
    protected open fun onInkChanged() {}

    /** 글자에 더할 외곽선 굵기(px, [WidgetInk.boldText]) */
    protected val boldPx: Float get() = if (ink?.light == true) context.dpf(WidgetInk.BOLD_DP) else 0f

    // 처음 배치하거나(크기가 0 에서 바뀌어 changed) 크기 · 자리가 바뀌면 배경 사진을 다시 재어 내용 색을 정한다(그리기 전이라 한 번만 그린다)
    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        if (changed) updateInk()
    }

    private fun updateInk() {
        inkPhoto = if (style.image) background()?.let { WidgetInk.average(it, Rect(0, 0, it.width, it.height), Crema.contrastTone(context)) } else null
        inkUnder = (if (inkPhoto == null) (context as? WallpaperUnder)?.wallpaperUnder(this) else null) ?: Color.WHITE
        val now = style.inkOf(inkUnder, inkPhoto)
        if (now == ink) return
        ink = now
        line.color = now?.map(Ui.BLACK) ?: Ui.BLACK
        onInkChanged()
        invalidate()
    }

    private val rad get() = context.dpf(style.radius)

    /** 상자(테두리 선 굵기 반만큼 안쪽) */
    private fun box(): RectF {
        val half = if (style.border) line.strokeWidth / 2 else 0f
        return RectF(half, half, width - half, height - half)
    }

    override fun onDraw(canvas: Canvas) {
        val r = box()
        canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(r, rad, rad, Path.Direction.CW) })
        style.fillColor()?.let { canvas.drawRect(r, fillPaint.apply { color = it }) }
        if (style.image) background()?.let { canvas.drawBitmap(it, 0f, 0f, null) }
        if (headTitle) drawHead(canvas)
        canvas.translate(paddingLeft.toFloat(), paddingTop.toFloat())
        val cw = width - paddingLeft - paddingRight
        val ch = height - paddingTop - paddingBottom
        val layer = ink?.takeIf { inkLayer }?.let { canvas.saveLayer(0f, 0f, cw.toFloat(), ch.toFloat(), it.paint) }
        drawContent(canvas, cw, ch)
        layer?.let(canvas::restoreToCount)
        canvas.restore()
    }

    /** 제목 줄([headTitle]): 내부 여백 안 왼쪽 8dp 에 위젯 이름, 켜져 있으면 그 아래 구분선. 내용 색이면 그 색 그대로(통계 위젯 제목과 같게) */
    private fun drawHead(canvas: Canvas) {
        val left = paddingLeft + context.dpf(HEAD_X_DP)
        val right = width - paddingRight - context.dpf(HEAD_X_DP)
        val top = context.dp(style.padTop)
        headPaint.color = ink?.ink ?: Ui.GRAY
        WidgetInk.boldText(headPaint, boldPx)
        if (headNameW != width) {
            headNameW = width
            headName = TextUtils.ellipsize(context.getString(kind.label), TextPaint(headPaint), maxOf(0f, right - left), TextUtils.TruncateAt.END).toString()
        }
        canvas.drawText(headName, left, (top + headBase).toFloat(), headPaint)
        if (headLine) canvas.drawRect(left, (top + headLineY).toFloat(), right, (top + headLineY + headThick).toFloat(), fillPaint.apply { color = ink?.ink ?: Ui.BLACK })
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        if (style.border) canvas.drawRoundRect(box(), rad, rad, line)
    }

    companion object {
        /** 제목 줄 글자의 왼쪽 여백(dp, 통계 위젯의 내용 여백과 같게) */
        private const val HEAD_X_DP = 8f

        private fun headPaint(context: Context) = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Ui.bold; textSize = context.spf(13f) }
        private fun headBase(p: Paint, context: Context) = Math.round(context.dpf(6) - p.ascent())
        private fun headThick(context: Context) = context.dp(1).coerceAtLeast(1)
        private fun headLineY(p: Paint, context: Context) = headBase(p, context) + p.fontMetricsInt.descent + context.dp(8)

        /**
         * 상자가 그리는 제목 줄([HomeWidget.boxTitle])의 높이(px, 꺼져 있으면 0): 내용 칸은 그만큼 내려가고 작아진다.
         * 홈이 내용 칸 크기(맨 앞 책 배치 · 사진 보일 자리 비율 · 최소 높이)를 셀 때도 쓴다
         */
        fun headHeight(context: Context, kind: HomeWidget, style: WidgetStyle): Int {
            if (!kind.boxTitle || !style.titleOf(kind)) return 0
            val p = headPaint(context)
            return if (style.showLine(kind)) headLineY(p, context) + headThick(context) + context.dp(HomeActivity.SHELF_CELL_TOP_DP)
            else headBase(p, context) + p.fontMetricsInt.descent + context.dp(6)
        }
    }

    /** 배경 사진(상자 크기, 연하게 섞은 것). 사진·크기가 같으면 만들어 둔 것 */
    private fun background(): Bitmap? {
        val name = WidgetPhoto.background(kind.key, land)
        val key = "${WidgetPhoto.stamp(context, name)}/$width/$height/${style.fade}/${style.focus}"
        if (key != bgMade) { bgMade = key; bg = WidgetPhoto.render(context, width, height, color, name, 100 - style.fade, style.focus) }
        return bg
    }
}

/**
 * 홈 화면에서 만든 뷰를 담는 위젯(맨 앞 책 · 함께 읽는 책 · 자주 쓰는 앱 · 시계 · 상태). 그 뷰는 홈 폭 기준으로 제 여백을 두므로
 * 내용 폭 [contentW] + 양쪽 [outer] 로 받아 왼쪽으로 당겨 둔다(제 여백 28dp 가 상자 안 8dp 가 된다).
 */
class ContentWidget(context: Context, kind: HomeWidget, style: WidgetStyle, land: Boolean, content: View, contentW: Int, outer: Int) : WidgetBox(context, kind, style, land) {
    init {
        // 위젯의 바탕은 꾸미기에서 고른 것뿐이다: 담은 뷰의 테마 색면(맨 앞 책)은 늘 지운다(고른 색 · 사진을 덮었고, 배경 색 `없음` 인데도 남아 있었다)
        content.background = null
        addView(content, LayoutParams(contentW + 2 * outer, LayoutParams.MATCH_PARENT).apply { leftMargin = -outer })
    }

    // 내용 색: 담은 뷰의 글자 · 선 · 그림마다 색을 바꾸는 층을 건다(표지 [KeepsInk] 와 컬러 테마의 앱 아이콘은 그대로).
    // 흑백 테마는 글자(TextView 와 글자만 그리는 뷰 [R.id.widget_text])를 단계 없이 내용 색 그대로([WidgetInk.solid]), 선 · 칸 · 막대 · 그림만 단계로:
    // 회색 보조 글자를 단계로 옮기면 크레마 화면 대비가 어두운 배경에서 거의 검게 눌렀다. 배경 사진 위 런처 글자처럼 한 색으로(2026-12-19 사용자 결정).
    // 컬러 테마는 우선 제목([R.id.widget_accent]: 맨 앞 책 제목 · 위젯 제목과 쪽 표시)만 내용 색 그대로, 보조 글자는 단계로(2026-12-19 사용자 결정)
    // 담은 뷰는 홈이 계속 쓰며 줄 · 쪽을 새로 만들기도 해서 배치할 때마다 새로 든 뷰에도 건다
    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        getChildAt(0)?.let(::paint)
    }

    private fun paint(v: View) {
        when {
            v is KeepsInk -> return
            v is ViewGroup -> for (i in 0 until v.childCount) paint(v.getChildAt(i))
            v is PictureView && Palette.current.color -> apply(v, null)
            else -> apply(v, ink, v.getTag(R.id.widget_accent) == true || !Palette.current.color && (v is TextView || v.getTag(R.id.widget_text) == true))
        }
    }

    private fun apply(v: View, ink: WidgetInk?, solid: Boolean = false) {
        val tag = ink?.let { it to solid }
        if (v.getTag(R.id.widget_ink) == tag) return
        v.setTag(R.id.widget_ink, tag)
        if (ink == null) v.setLayerType(LAYER_TYPE_NONE, null) else v.setLayerType(LAYER_TYPE_HARDWARE, if (solid) ink.solid else ink.paint)
        when (v) {
            is TextView -> { WidgetInk.boldText(v.paint, boldPx); v.invalidate() }
            is BoldText -> v.bold(boldPx)
        }
    }
}

/** 내용 색을 걸지 않는 뷰(표지: 그림 그대로) */
interface KeepsInk

/** 글자를 직접 그리는 뷰가 밝은 내용 색일 때 글자를 굵힌다([WidgetInk.boldText]) */
interface BoldText {
    fun bold(px: Float)
}

/** 홈 배경 사진 위에서 [v] 가 덮는 자리의 평균 색(배경 사진이 없으면 null). 홈 화면이 준다 */
interface WallpaperUnder {
    fun wallpaperUnder(v: View): Int?
}

/**
 * 위젯의 내용 색: 흰 바탕용으로 정한 무채색(검정 · 회색 · 옅은 회색 · 흰색)을 배경 [bg] 위 [ink] 의 단계로 옮긴다. 색의 진하기 a(검정 1 · 흰색 0)를
 * 배경에서 [ink] 쪽으로 a 만큼 섞는다. 들어 올리지 않는다: 어두운 배경에서 흐리면 사용자가 내용 색을 바꾼다(2026-12-18 사용자 결정). 색이 있는 것(독서 달력 초록)도 밝기로 옮긴다. 글자(컬러 테마는 제목만) · 목표 링은 단계 없이 내용 색 그대로([solid], 직접 그리는 것은 검정으로 그려 이 식에서 내용 색 100%). 이 식은 선 · 칸 · 막대 · 그림과 컬러 테마의 보조 글자에 쓴다. 뷰 층 · 그리기 층은 같은 식의 [paint] 를 쓴다.
 */
class WidgetInk(val bg: Int, val ink: Int) {

    /** [c] 를 내용 색으로(투명도는 그대로) */
    fun map(c: Int): Int {
        val l = (0.299f * (c shr 16 and 0xFF) + 0.587f * (c shr 8 and 0xFF) + 0.114f * (c and 0xFF)) / 255f
        val a = 1 - l
        return (c and 0xFF000000.toInt()) or (mix(bg, ink, a) and 0xFFFFFF)
    }

    /** 같은 식의 색 거르개: 채널마다 ink − (ink − bg)·밝기(층에 걸 때만 만든다) */
    val paint by lazy { Paint().apply {
        val m = FloatArray(20)
        for ((row, shift) in listOf(16, 8, 0).withIndex()) {
            val i = (ink shr shift and 0xFF).toFloat()
            val d = (i - (bg shr shift and 0xFF)) / 255f
            m[row * 5] = -d * 0.299f; m[row * 5 + 1] = -d * 0.587f; m[row * 5 + 2] = -d * 0.114f; m[row * 5 + 4] = i
        }
        m[18] = 1f
        colorFilter = ColorMatrixColorFilter(ColorMatrix(m))
    } }

    /** 단계 없이 [ink] 하나로 칠하는 거르개(글자 · 제목, 투명도 · 가장자리는 그대로) */
    val solid by lazy { Paint().apply { colorFilter = android.graphics.PorterDuffColorFilter(ink, android.graphics.PorterDuff.Mode.SRC_IN) } }

    /** 내용 색이 배경보다 밝은지(어두운 배경): 글자를 굵힌다([BOLD_DP]) */
    val light get() = lum(ink) > lum(bg)

    override fun equals(other: Any?) = other is WidgetInk && other.bg == bg && other.ink == ink
    override fun hashCode() = 31 * bg + ink

    companion object {
        /**
         * 밝은 내용 색(어두운 배경)일 때 글자에 더하는 외곽선 굵기(dp). 검정 바탕의 흰 글씨는 얇아 보이고(크레마는 화면 대비가 글자 가장자리의
         * 중간 회색을 검게 눌러 획이 더 깎인다, 2026-12-19 페블 사용자 지적) 흰 바탕의 검정 글씨는 그대로라 밝은 내용 색에만 더한다
         */
        const val BOLD_DP = 0.5f

        /** [p] 의 글자를 [px] 만큼 외곽선으로 굵힌다(0 이면 원래대로) */
        fun boldText(p: Paint, px: Float) {
            p.style = if (px > 0f) Paint.Style.FILL_AND_STROKE else Paint.Style.FILL
            p.strokeWidth = px
        }

        /** 상대 휘도(WCAG) */
        fun lum(c: Int): Double {
            fun ch(v: Int): Double { val x = v / 255.0; return if (x <= 0.04045) x / 12.92 else Math.pow((x + 0.055) / 1.055, 2.4) }
            return 0.2126 * ch(c shr 16 and 0xFF) + 0.7152 * ch(c shr 8 and 0xFF) + 0.0722 * ch(c and 0xFF)
        }

        /** 배경 [bg] 에서 대비가 큰 쪽: 검정 · 흰색 */
        fun auto(bg: Int): Int { val l = lum(bg); return if ((1.05) / (l + 0.05) > (l + 0.05) / 0.05) Color.WHITE else Ui.BLACK }

        /**
         * 그림 [bmp] 의 [r] 자리 평균 색(가로세로 [SAMPLES] 점씩 골라서). 크레마 화면 대비만큼 미리 밝힌 그림이면([tone] < 1) 되돌려 화면에 보일 색으로
         */
        fun average(bmp: Bitmap, r: Rect, tone: Float): Int? {
            val x0 = r.left.coerceIn(0, bmp.width); val x1 = r.right.coerceIn(0, bmp.width)
            val y0 = r.top.coerceIn(0, bmp.height); val y1 = r.bottom.coerceIn(0, bmp.height)
            if (x1 <= x0 || y1 <= y0) return null
            var rs = 0L; var gs = 0L; var bs = 0L; var n = 0
            for (i in 0 until SAMPLES) for (j in 0 until SAMPLES) {
                val p = bmp.getPixel(x0 + (x1 - x0) * (2 * i + 1) / (2 * SAMPLES), y0 + (y1 - y0) * (2 * j + 1) / (2 * SAMPLES))
                rs += p shr 16 and 0xFF; gs += p shr 8 and 0xFF; bs += p and 0xFF; n++
            }
            fun ch(sum: Long): Int { val v = sum / n / 255f; return Math.round(255 * if (tone < 1f) Math.pow(v.toDouble(), 1.0 / tone).toFloat() else v).coerceIn(0, 255) }
            return 0xFF000000.toInt() or (ch(rs) shl 16) or (ch(gs) shl 8) or ch(bs)
        }

        private const val SAMPLES = 24

        /** [a] 에서 [b] 쪽으로 [t] 만큼 섞은 불투명 색 */
        fun mix(a: Int, b: Int, t: Float): Int {
            fun c(s: Int) = Math.round((a shr s and 0xFF) * (1 - t) + (b shr s and 0xFF) * t).coerceIn(0, 255)
            return 0xFF000000.toInt() or (c(16) shl 16) or (c(8) shl 8) or c(0)
        }
    }
}

/**
 * 문구 위젯: 사용자가 적은 글과 그 아래 작은 출처 줄을 함께 내용 칸 가운데(위아래)에, 정한 정렬로. 글·출처마다 크기(글 20sp · 출처 14sp 가 100%)·색.
 * 칸에 들지 않으면 출처는 그대로 두고 글을 드는 줄까지만 그려 마지막 줄 끝을 `…` 로(크기를 저절로 줄이지 않는다). 글이 없으면 회색 `문구를 적어 주세요`.
 */
class QuoteWidget(context: Context, kind: HomeWidget, style: WidgetStyle, land: Boolean) : WidgetBox(context, kind, style, land) {
    // 글 · 출처 색은 스스로 정한다([WidgetStyle.textInk]: 고른 색이 없으면 내용 색)
    override val inkLayer get() = false
    private var textInk = style.textInk(ink)
    // 글 · 출처마다 고른 글꼴(없으면 · 뺀 글꼴이면 앱 글꼴)
    private val textPaint = android.text.TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = context.spf(TEXT_SP * style.textScale / 100f); typeface = Fonts.typeface(context, style.textFont) ?: Ui.regular
    }
    private val notePaint = android.text.TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = context.spf(NOTE_SP * style.noteScale / 100f); color = style.noteInk(ink); typeface = Fonts.typeface(context, style.noteFont) ?: Ui.regular
    }

    override fun onInkChanged() { textInk = style.textInk(ink); notePaint.color = style.noteInk(ink); bold() }
    private fun bold() { WidgetInk.boldText(textPaint, boldPx); WidgetInk.boldText(notePaint, boldPx) }
    init { bold() }

    override fun drawContent(canvas: Canvas, w: Int, h: Int) {
        val px = context.dp(PAD_DP)
        val tw = w - 2 * px
        if (tw <= 0 || h <= 0) return
        val empty = style.text.isBlank()
        textPaint.color = if (empty) ink?.map(Ui.LIGHT_GRAY) ?: Ui.LIGHT_GRAY else textInk
        val text = if (empty) context.getString(R.string.widget_quote_empty) else style.text
        val align = when (style.alignOf(kind)) {
            WidgetStyle.ALIGN_LEFT -> android.text.Layout.Alignment.ALIGN_NORMAL
            WidgetStyle.ALIGN_RIGHT -> android.text.Layout.Alignment.ALIGN_OPPOSITE
            else -> android.text.Layout.Alignment.ALIGN_CENTER
        }
        fun layout(t: String, paint: android.text.TextPaint, max: Int) = android.text.StaticLayout.Builder.obtain(t, 0, t.length, paint, tw)
            .setAlignment(align).setMaxLines(max).setEllipsize(android.text.TextUtils.TruncateAt.END).build()
        /** [l] 의 줄 가운데 [room] 높이에 드는 줄까지만(하나도 들지 않으면 null) */
        fun fit(l: android.text.StaticLayout, t: String, paint: android.text.TextPaint, room: Int): android.text.StaticLayout? =
            if (l.height <= room) l
            else (0 until l.lineCount).lastOrNull { l.getLineBottom(it) <= room }?.let { layout(t, paint, it + 1) }
        val note = style.note.takeIf { it.isNotBlank() }?.let { fit(layout(it, notePaint, 1), it, notePaint, h) }
        val gap = if (note != null) context.dp(NOTE_GAP_DP) else 0
        val body = fit(layout(text, textPaint, Int.MAX_VALUE), text, textPaint, h - (note?.height ?: 0) - gap)
        val total = (body?.height ?: 0) + gap + (note?.height ?: 0)
        canvas.save()
        canvas.translate(px.toFloat(), ((h - total) / 2).toFloat())
        body?.draw(canvas)
        if (note != null) {
            canvas.translate(0f, ((body?.height ?: 0) + gap).toFloat())
            note.draw(canvas)
        }
        canvas.restore()
    }

    companion object {
        /** 100% 일 때 글·출처 글자 크기(sp), 좌우 안쪽·글과 출처 사이(dp) */
        private const val TEXT_SP = 20f
        private const val NOTE_SP = 14f
        private const val PAD_DP = 8
        private const val NOTE_GAP_DP = 6
    }
}

/**
 * 숫자 통계 위젯: 고른 통계([WidgetStyle.stat]) 하나를 큰 숫자로, 그 아래 작은 이름(위젯 메뉴 `이름` 을 끄면 없음, [WidgetStyle.title]). 2026-12-17 사용자 결정.
 * 글자 크기는 칸 크기(위젯 크기 − 내부 여백)로 정한다(사용자 결정): 숫자는 칸 높이의 [NUM_OF_H], 칸 폭에 들도록 줄이고, 이름은 숫자의 [LABEL_RATIO]
 * (이름이 칸 높이에 들지 않으면 숫자만, 칸 폭보다 길면 끝을 `…`). 숫자는 값(숫자·`/`)과 단위(`분`·`일째`·`권`)를 나눠 단위를 값의 [UNIT_RATIO] 크기로,
 * 기준선을 맞춘다(사용자 결정). 색은 숫자·이름 따로([WidgetStyle.textInk]·[WidgetStyle.noteInk]).
 * 가로로 길면(폭이 높이의 2.5배 이상, 이름이 있을 때) 한 줄로 이름 왼쪽 · 숫자 오른쪽.
 */
class NumberWidget(context: Context, kind: HomeWidget, style: WidgetStyle, land: Boolean) : WidgetBox(context, kind, style, land) {
    override val inkLayer get() = false
    var values: NumberValues? = null
        set(v) { if (v != field) { field = v; invalidate() } }
    private val stat: NumberStat = NumberStat.entries.getOrElse(style.stat) { NumberStat.TODAY }
    private val numPaint = android.text.TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Ui.bold; color = style.textInk(ink) }
    private val unitPaint = android.text.TextPaint(numPaint)
    private val labelPaint = android.text.TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Ui.bold; color = style.noteInk(ink) }

    override fun onInkChanged() { numPaint.color = style.textInk(ink); unitPaint.color = numPaint.color; labelPaint.color = style.noteInk(ink); bold() }
    private fun bold() = listOf(numPaint, unitPaint, labelPaint).forEach { WidgetInk.boldText(it, boldPx) }
    init { bold() }

    /** 숫자 글자 크기를 [size] 로(단위·이름도 따라서) */
    private fun sizes(size: Float) {
        numPaint.textSize = size; unitPaint.textSize = size * UNIT_RATIO; labelPaint.textSize = size * LABEL_RATIO
    }

    /** 값과 단위로 나눈 조각들(`1시간 20분` → `1`·`시간 `·`20`·`분`) */
    private fun runs(s: String): List<Pair<String, android.text.TextPaint>> =
        NumberStats.parts(s).map { (t, value) -> t to if (value) numPaint else unitPaint }

    private fun width(s: String) = runs(s).sumOf { (t, p) -> p.measureText(t).toDouble() }.toFloat()

    /** 숫자 글을 [x](왼쪽)부터 기준선 [base] 에 */
    private fun drawNum(canvas: Canvas, s: String, x: Float, base: Float) {
        var at = x
        for ((t, p) in runs(s)) { canvas.drawText(t, at, base, p); at += p.measureText(t) }
    }

    private fun cut(s: String, room: Float) =
        android.text.TextUtils.ellipsize(s, labelPaint, maxOf(0f, room), android.text.TextUtils.TruncateAt.END).toString()

    /** 숫자 크기를 [want] 로 하되 [text] 가 [room] 폭에 들도록 줄인다 */
    private fun fit(want: Float, text: String, room: Float) {
        sizes(want)
        val wide = width(text)
        if (wide > room && wide > 0) sizes(want * room / wide)
    }

    override fun drawContent(canvas: Canvas, w: Int, h: Int) {
        val px = context.dpf(PAD_DP)
        val tw = w - 2 * px
        if (tw <= 0 || h <= 0) return
        val text = NumberStats.text(context, stat, values)
        val label = context.getString(stat.label)
        if (style.titleOf(kind) && w >= h * WIDE_RATIO) {
            // 가로로 길면 한 줄: 이름 왼쪽, 숫자 오른쪽(숫자는 높이에 맞추고 폭의 반을 넘지 않게)
            fit(h * WIDE_NUM_OF_H, text, tw / 2)
            val nw = width(text)
            drawNum(canvas, text, px + tw - nw, (h - numPaint.descent() - numPaint.ascent()) / 2)
            val room = tw - nw - px
            if (room > 0) canvas.drawText(cut(label, room), px, (h - labelPaint.descent() - labelPaint.ascent()) / 2, labelPaint)
            return
        }
        fit(h * NUM_OF_H, text, tw)
        val numH = numPaint.descent() - numPaint.ascent()
        val labelH = labelPaint.descent() - labelPaint.ascent()
        val gap = numH * GAP_RATIO
        val withLabel = style.titleOf(kind) && numH + gap + labelH <= h
        val top = (h - (numH + if (withLabel) gap + labelH else 0f)) / 2
        // 숫자 · 이름 줄마다 정렬대로(가로로 긴 한 줄은 이름 왼쪽 · 숫자 오른쪽 그대로)
        val align = style.alignOf(kind)
        fun x(w: Float) = WidgetStyle.startX(align, w, px, px + tw)
        drawNum(canvas, text, x(width(text)), top - numPaint.ascent())
        if (withLabel) {
            val l = cut(label, tw)
            canvas.drawText(l, x(labelPaint.measureText(l)), top + numH + gap - labelPaint.ascent(), labelPaint)
        }
    }

    companion object {
        /** 좌우 안쪽(dp), 한 줄로 놓는 폭 ÷ 높이 */
        private const val PAD_DP = 8f
        private const val WIDE_RATIO = 2.5f
        /** 숫자 글자 크기 ÷ 칸 높이: 위아래(숫자 위 · 이름 아래) 모양, 한 줄(이름 왼쪽 · 숫자 오른쪽) 모양 */
        private const val NUM_OF_H = 0.5f
        private const val WIDE_NUM_OF_H = 0.7f
        /** 단위 · 이름 글자 크기, 숫자와 이름 사이 ÷ 숫자 글자 크기 */
        private const val UNIT_RATIO = 0.5f
        private const val LABEL_RATIO = 0.28f
        private const val GAP_RATIO = 0.1f
    }
}

/** 고양이 발바닥 모양(가운데 [cx]·[cy], 높이·폭 [h]): 볼록살(동그라미 넷을 합침)과 발가락 넷. 상자 (0,0)~(1,1) 을 h × h 로 늘린다. 최근 7일 위젯과 그 그림 칸이 같이 쓴다 */
private fun pawShapes(cx: Float, cy: Float, h: Float): List<Path> {
    val x0 = cx - h / 2
    val y0 = cy - h / 2
    fun oval(x: Float, y: Float, rx: Float, ry: Float) = Path().apply {
        addOval(x0 + (x - rx) * h, y0 + (y - ry) * h, x0 + (x + rx) * h, y0 + (y + ry) * h, Path.Direction.CW)
    }
    val pad = oval(0.5f, 0.66f, 0.20f, 0.17f).apply {
        op(oval(0.34f, 0.77f, 0.15f, 0.14f), Path.Op.UNION)
        op(oval(0.66f, 0.77f, 0.15f, 0.14f), Path.Op.UNION)
        op(oval(0.5f, 0.80f, 0.17f, 0.13f), Path.Op.UNION)
    }
    return listOf(pad, oval(0.15f, 0.42f, 0.10f, 0.12f), oval(0.37f, 0.22f, 0.11f, 0.13f), oval(0.63f, 0.22f, 0.11f, 0.13f), oval(0.85f, 0.42f, 0.10f, 0.12f))
}

/**
 * 통계 위젯(최근 7일 · 독서 달력): 내용 칸에 직접 그린다(전자잉크, [PictureView] 처럼 명암 필터를 다시 걸지 않는다).
 * 값 글자는 없고(이름과 그림만), 내용은 제목(·구분선) 아래 칸의 가운데. 글자는 내용 칸 안 좌우 [PAD_X_DP] 안쪽.
 */
class StatWidget(context: Context, kind: HomeWidget, style: WidgetStyle, land: Boolean, private val firstDay: DayOfWeek) : WidgetBox(context, kind, style, land) {
    var summary: ReadingSummary? = null
        set(v) { if (v != field) { field = v; invalidate() } }
    /** 날마다 하루 목표(분, 0 이면 목표 없음). 독서 잔디의 진하기 */
    var goals: (LocalDate) -> Int = { 30 }

    /** 위젯 제목(달력은 달 이름) */
    private val label = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = titleColor(); typeface = Ui.bold; textSize = context.spf(13f) }
    /** 독서 달력의 달 이름 · 요일 */
    private val monthText = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = textColor(); typeface = Ui.regular; textSize = context.spf(11f) }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Ui.BLACK }
    private val flameRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Ui.GRAY; this.style = Paint.Style.STROKE; strokeWidth = context.dpf(1.5f); strokeJoin = Paint.Join.ROUND
    }
    private val faintFlame = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    /** 독서 기록의 링: 바탕(크레마는 연한 회색을 어둡게 그려 밝게 잡는다)과 둥근 끝 호 */
    private val ringTrack = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.style = Paint.Style.STROKE; color = 0xFFF2F2F2.toInt() }
    private val ringArc = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.style = Paint.Style.STROKE; color = goalColor(); strokeCap = Paint.Cap.ROUND }

    // 목표 링 · 제목은 내용 색이 있으면 검정으로 그려 내용 색 그대로([WidgetInk] 에서 검정은 내용 색 100%).
    // 회색 보조 글자(달 이름 · 요일)는 흑백 테마만 그렇게, 컬러 테마는 단계로([ContentWidget] 와 같은 규칙)
    private fun goalColor() = if (ink != null) Ui.BLACK else Palette.current.goal
    private fun titleColor() = if (ink != null) Ui.BLACK else Ui.GRAY
    private fun textColor() = if (ink != null && !Palette.current.color) Ui.BLACK else Ui.GRAY
    override fun onInkChanged() { ringArc.color = goalColor(); label.color = titleColor(); textColor().let { monthText.color = it; weekText.color = it }; bold() }
    /** 제목 아래 구분선(자주 쓰는 앱 제목 아래 선과 같은 검정) */
    private val titleLine = Paint().apply { color = Ui.BLACK }

    /** 내용 칸 크기(그리는 동안) */
    private var cw = 0
    private var ch = 0
    private val px = context.dpf(PAD_X_DP)

    /**
     * 연속 읽기의 하루 불꽃(가운데 [cx]·[cy], 높이 [h]): 끝이 위로 뾰족하고 아래가 둥근 불꽃. 목표를 채운 날([frac] 1)은 검정으로 채우고 안쪽 아래에 흰 작은 불꽃,
     * 못 채운 날은 회색 테두리 안을 아래부터 [frac] 만큼 검정([fillUpTo]), 안 읽은 날은 회색 테두리만. 상자 (0,0)~(1,1) 의 곡선을 폭 h × [FLAME_RATIO], 높이 h 로 늘린다.
     */
    private fun drawFlame(canvas: Canvas, cx: Float, cy: Float, h: Float, frac: Float) {
        fun flame(x0: Float, y0: Float, fw: Float, fh: Float) = Path().apply {
            fun pt(x: Float, y: Float) = floatArrayOf(x0 + x * fw, y0 + y * fh)
            fun cubic(a: Float, b: Float, c: Float, d: Float, e: Float, f: Float) {
                val (p1, p2, p3) = Triple(pt(a, b), pt(c, d), pt(e, f))
                cubicTo(p1[0], p1[1], p2[0], p2[1], p3[0], p3[1])
            }
            pt(0.52f, 0f).let { moveTo(it[0], it[1]) }
            cubic(0.62f, 0.22f, 1f, 0.38f, 1f, 0.66f)
            cubic(1f, 0.87f, 0.78f, 1f, 0.5f, 1f)
            cubic(0.22f, 1f, 0f, 0.87f, 0f, 0.66f)
            cubic(0f, 0.48f, 0.14f, 0.36f, 0.24f, 0.26f)
            cubic(0.26f, 0.38f, 0.32f, 0.44f, 0.38f, 0.46f)
            cubic(0.36f, 0.28f, 0.44f, 0.12f, 0.52f, 0f)
            close()
        }
        val fw = h * FLAME_RATIO
        val outer = flame(cx - fw / 2, cy - h / 2, fw, h)
        if (frac >= 1f) {
            canvas.drawPath(outer, fill)
            // 안쪽 아래 흰 작은 불꽃(폭 · 높이 반, 바닥에서 조금 띄워)
            val iw = fw * 0.46f
            val ih = h * 0.46f
            canvas.drawPath(flame(cx - iw / 2, cy + h / 2 - ih - h * 0.08f, iw, ih), faintFlame)
        } else fillUpTo(canvas, listOf(outer), cy - h / 2, h, frac)
    }

    /** 목표를 못 채운 날: 모양([shapes]) 회색 테두리, 그 안을 아래(상자 [top] + [h])부터 [frac] 만큼 검정 */
    private fun fillUpTo(canvas: Canvas, shapes: List<Path>, top: Float, h: Float, frac: Float) {
        if (frac > 0f) {
            canvas.save()
            canvas.clipRect(-1e5f, top + h * (1 - frac), 1e5f, 1e5f)
            shapes.forEach { canvas.drawPath(it, fill) }
            canvas.restore()
        }
        shapes.forEach { canvas.drawPath(it, flameRing) }
    }

    /** 그날 목표([goals])를 채운 몫(0 ~ 1 넘음). 목표가 없는 날은 5분 이상 읽었으면 1 */
    private fun goalFrac(ms: Long, day: LocalDate): Float {
        val goal = goals(day)
        return if (goal > 0) ms / (goal * 60_000f) else if (ms >= ReadingLog.MIN_DAY_MS) 1f else 0f
    }

    /**
     * 연속 읽기의 하루 고양이 발바닥(가운데 [cx]·[cy], 높이·폭 [h]): 통통한 구름 모양 볼록살(동그라미 넷을 합침)과 위로 동그란 발가락 넷.
     * 목표를 채운 날은 검정으로 채우고, 못 채운 날은 회색 테두리 안을 아래부터 [frac] 만큼, 안 읽은 날은 회색 테두리만(합친 모양의 바깥선). 상자 (0,0)~(1,1) 을 h × h 로 늘린다.
     */
    private fun drawPaw(canvas: Canvas, cx: Float, cy: Float, h: Float, frac: Float) {
        val shapes = pawShapes(cx, cy, h)
        if (frac >= 1f) shapes.forEach { canvas.drawPath(it, fill) } else fillUpTo(canvas, shapes, cy - h / 2, h, frac)
    }

    /**
     * 연속 읽기의 하루 원(독서 기록 달력의 링과 같은 모양, 가운데 [cx]·[cy], 지름 [d]): 옅은 바탕 링 위에 12시부터 그날 목표([goals])를 채운 만큼
     * 둥근 끝 호(검정, 컬러면 테마의 목표 색). 목표가 없는 날은 5분 이상 읽었으면 다 채운다.
     */
    private fun drawGoalRing(canvas: Canvas, cx: Float, cy: Float, d: Float, ms: Long, day: LocalDate) {
        val stroke = d * 0.2f
        val r = (d - stroke) / 2
        val oval = RectF(cx - r, cy - r, cx + r, cy + r)
        ringTrack.strokeWidth = stroke
        ringArc.strokeWidth = stroke
        canvas.drawOval(oval, ringTrack)
        val frac = goalFrac(ms, day)
        if (frac >= 1f) canvas.drawOval(oval, ringArc)
        else if (frac > 0f) canvas.drawArc(oval, -90f, 360f * frac, false, ringArc)
    }

    override fun drawContent(canvas: Canvas, w: Int, h: Int) {
        cw = w
        ch = h
        drawStat(canvas)
    }

    private fun drawStat(canvas: Canvas) {
        val w = cw - 2 * px
        val s = summary
        // 달력은 제목 자리에 이달 이름(`12월`). 켬·끔·구분선은 다른 위젯과 같다
        val full = if (kind.base == HomeWidget.CAL) monthName(LocalDate.now()) else context.getString(kind.label)
        // 폭을 넘으면 끝을 `…` 로(좁은 위젯에서 `Reading calendar` 가 끝에서 잘렸다, 2026-12-26)
        val name = TextUtils.ellipsize(full, label, maxOf(0f, w), TextUtils.TruncateAt.END).toString()
        // 낮으면 이름 한 줄만(통계 위젯에 값은 없다: 최근 7일은 이레만 보여 연속일을 넣지 않고 이번 주 위젯은 없앴다, 2026-12-17 사용자 결정)
        if (ch < context.dp(TWO_LINE_DP)) {
            if (style.titleOf(kind)) canvas.drawText(name, px, ch / 2f - (label.ascent() + label.descent()) / 2, label)
            return
        }
        val pad = context.dpf(6)
        // 기준선은 정수 픽셀에(홈 뷰의 구역 제목처럼)
        val top = Math.round(pad - label.ascent()).toFloat()
        // 제목을 끄면 제목 줄(이름·구분선)을 통째로 빼고 내용을 위로
        val titled = style.titleOf(kind)
        if (titled) canvas.drawText(name, px, top, label)
        // 제목 아래 구분선(기본 설정, 처음은 있음): 자주 쓰는 앱 제목의 선과 같게 글자 아래 8dp 에 검정 1dp.
        // 홈 뷰를 담는 위젯(함께 읽는 책 · 자주 쓰는 앱)처럼 선과 내용 시작을 정수 픽셀에 둔다(소수 자리면 선이 두 픽셀에 걸쳐 굵게 보였다, 2026-12-18)
        val line = style.showLine(kind)
        var head = if (titled) top + label.descent() else pad
        if (line) {
            // 홈 뷰의 구역 제목(TextView)처럼 글꼴의 descent 아래 8dp
            val y = if (titled) top.toInt() + label.fontMetricsInt.descent + context.dp(8) else Math.round(head)
            val thick = context.dp(1).coerceAtLeast(1)
            canvas.drawRect(px, y.toFloat(), cw - px, (y + thick).toFloat(), titleLine)
            head = (y + thick).toFloat()
        }
        // 내용 시작: 선 아래는 함께 읽는 책 표지와 같게 [HomeActivity.SHELF_CELL_TOP_DP], 선이 없으면 6dp
        val body = Math.round(head).toFloat() + context.dp(if (line) HomeActivity.SHELF_CELL_TOP_DP else 6)
        when (kind.base) {
            HomeWidget.STREAK -> {
                // 칸 가득 지난 7일 불꽃(오늘이 맨 오른쪽, 세로면 맨 아래. 연속일 값은 없다):
                // 5분 이상 읽은 날은 채운 불꽃, 아니면 회색 테두리 불꽃. 불꽃은 남은 높이·폭에 드는 만큼 크게([FLAME_DP] 까지)
                val areaTop = body
                val areaBottom = ch - context.dpf(6)
                // 남은 칸이 폭보다 높으면 세로: 위에서 아래로(오늘이 맨 아래), 고양이 발바닥은 걸어간 자국처럼 왼쪽·오른쪽 지그재그
                val vertical = areaBottom - areaTop > w
                val paw = style.mark == WidgetStyle.MARK_PAW
                // 모양의 폭 ÷ 높이(불꽃은 좁고, 발바닥·원은 정사각)
                val ratio = if (paw || style.mark == WidgetStyle.MARK_RING) 1f else FLAME_RATIO
                val slot = (if (vertical) areaBottom - areaTop else w) / 7
                val fh = if (vertical) minOf(context.dpf(FLAME_DP), slot * 0.86f, w * (if (paw) 0.5f else 0.9f) / ratio)
                else minOf(context.dpf(FLAME_DP), areaBottom - areaTop, slot * 0.62f / FLAME_RATIO)
                if (fh > 0) {
                    // 위에 붙인다(가로는 한 줄, 세로는 첫 아이콘이 맨 위 · 끝 아이콘이 맨 아래). 위젯마다 선 아래 간격을 같게, 2026-12-18 사용자 결정
                    val cy = areaTop + fh / 2
                    val step = if (vertical) (areaBottom - areaTop - fh) / 6 else 0f
                    // 지그재그로 가운데에서 비키는 만큼: 두 발바닥 사이가 발바닥 폭의 0.2 배, 폭이 모자라면 가운데로 붙인다
                    val zig = minOf(fh * 0.6f, (w - fh) / 2).coerceAtLeast(0f)
                    // 세로 줄의 가로 자리는 정렬대로(아이콘 묶음 폭: 지그재그 몫 + 아이콘 폭). 가로 한 줄은 칸을 채워 그대로
                    val half = (if (paw) zig else 0f) + fh * ratio / 2
                    val cx = WidgetStyle.startX(style.alignOf(kind), 2 * half, px, px + w) + half
                    val days = s?.last7 ?: emptyList()
                    for (i in 0 until 7) {
                        val ms = days.getOrNull(i) ?: 0
                        val day = LocalDate.now().minusDays((6 - i).toLong())
                        val x = if (!vertical) px + slot * (i + 0.5f) else if (paw) cx + if (i % 2 == 0) -zig else zig else cx
                        val y = cy + step * i
                        when (style.mark) {
                            WidgetStyle.MARK_PAW -> drawPaw(canvas, x, y, fh, goalFrac(ms, day))
                            WidgetStyle.MARK_RING -> drawGoalRing(canvas, x, y, fh, ms, day)
                            else -> drawFlame(canvas, x, y, fh, goalFrac(ms, day))
                        }
                    }
                }
            }
            HomeWidget.GRASS -> drawGrass(canvas, s, px, body, cw - px, ch - context.dpf(GRASS_BOTTOM_DP))
            HomeWidget.CAL -> drawMonth(canvas, px, body, cw - px, ch - context.dpf(6))
            else -> Unit
        }
    }

    /**
     * 독서 잔디: 한 칸이 하루, 위젯에 드는 만큼 오늘까지의 날을 채운다. 한 열이 한 주([firstDay] 부터 위에서 아래로 7칸,
     * 맨 오른쪽 열이 이번 주), 칸 왼쪽에 요일(월 · 수 · 금, 낮거나 좁은 위젯에서는 뺀다). 칸은 높이에 맞추고(가장 크게 [GRASS_CELL_MAX_DP]),
     * 열 수는 폭에 드는 만큼, 남는 폭은 정렬대로(처음은 양쪽에 나눈다). 앞으로 올 날과 기록이 시작되기 전 날은 테두리만.
     * 진하기는 그날 목표에 견준 읽은 시간(안 읽음 · 목표 절반 미만 · 목표 미만 · 목표 두 배 미만 · 그 이상, 목표가 없으면 30분 기준).
     */
    private fun drawGrass(canvas: Canvas, s: ReadingSummary?, gridLeft: Float, gridTop: Float, gridRight: Float, gridBottom: Float) {
        val today = LocalDate.now()
        val levels = if (Palette.current.color) GRASS_GREEN else GRASS_GRAY
        val h = gridBottom - gridTop
        val w = gridRight - gridLeft
        val minCell = context.dpf(GRASS_CELL_MIN_DP)
        // 맨 위 한 줄은 달 이름(그 달 1일이 든 열 위에 `12월`). 낮은 칸에서는 칸이 먼저: 칸이 너무 작아지면 달 이름 줄을 빼고,
        // 그래도 작으면 칸 사이를 칸의 1/4 로 줄인다(80dp 위젯이 빈칸으로 그려졌다, 2026-12-17)
        var gap = context.dpf(3)
        var monthRow = context.dpf(GRASS_MONTH_DP)
        fun fit() = minOf((h - monthRow - 6 * gap) / 7, context.dpf(GRASS_CELL_MAX_DP))
        var cell = fit()
        if (cell < minCell) { monthRow = 0f; cell = fit() }
        if (cell < minCell) { cell = h / (7 + 6 * GRASS_TIGHT_GAP); gap = cell * GRASS_TIGHT_GAP }
        if (cell < minCell) return
        // 칸 왼쪽에 요일(월 · 수 · 금, 2026-12-26 사용자 결정). 글자가 두 줄 높이에 들지 않거나(낮은 위젯) 폭을 [GRASS_WEEK_MAX_OF_W] 넘게 먹으면(좁은 위젯) 뺀다
        val weekNames = GRASS_WEEK_DAYS.map { it to it.getDisplayName(TextStyle.SHORT, locale) }
        val weekW = (weekNames.maxOf { monthText.measureText(it.second) } + context.dpf(GRASS_WEEK_GAP_DP))
            .takeIf { it <= w * GRASS_WEEK_MAX_OF_W && monthText.descent() - monthText.ascent() <= 2 * (cell + gap) } ?: 0f
        val cols = ((w - weekW + gap) / (cell + gap)).toInt()
        if (cols < 1) return
        // 요일과 칸 묶음이 남긴 폭은 정렬대로(처음은 양쪽에 나눈다)
        val weekLeft = WidgetStyle.startX(style.alignOf(kind), weekW + cols * cell + (cols - 1) * gap, gridLeft, gridLeft + w)
        val left = weekLeft + weekW
        // 맨 왼쪽 위 칸의 날
        val first = today.minusDays(((today.dayOfWeek.value - firstDay.value + 7) % 7).toLong()).minusWeeks((cols - 1).toLong())
        val history = s?.history ?: emptyList()
        val since = s?.since
        // 칸은 달 이름 줄 아래부터, 남는 높이는 아래로
        // 달 이름 줄과 칸 묶음은 위에 붙이고 남는 높이는 아래로(위젯마다 선 아래 간격이 같게, 2026-12-18 사용자 결정)
        val gridY = gridTop + monthRow
        val monthFmt = java.time.format.DateTimeFormatter.ofPattern("MMM", locale)
        var labelEnd = Float.NEGATIVE_INFINITY
        // 달 이름 글자의 잉크 윗변이 칸 위([gridTop])에 오게: 열두 달 이름 중 가장 높은 글자 기준(선 아래 간격을 위젯마다 같게)
        val monthInk = if (monthRow > 0f) inkTop(monthText, (1..12).map { today.withMonth(it).format(monthFmt) }) else 0f
        if (monthRow > 0f) for (c in 0 until cols) {
            // 그 달 1일이 든 열(첫 열은 1일이 없어도 그 달), 앞 이름과 겹치면 건너뛴다
            val top = first.plusDays(c * 7L)
            val start = (0..6).map { top.plusDays(it.toLong()) }.firstOrNull { it.dayOfMonth == 1 } ?: if (c == 0) top else continue
            val label = start.format(monthFmt)
            val x = left + c * (cell + gap)
            if (x < labelEnd) continue
            canvas.drawText(label, x, gridTop + monthInk, monthText)
            labelEnd = x + monthText.measureText(label) + context.dpf(6)
        }
        if (weekW > 0f) for ((d, name) in weekNames) {
            val mid = gridY + (d.value - firstDay.value + 7) % 7 * (cell + gap) + cell / 2
            canvas.drawText(name, weekLeft, mid - (monthText.ascent() + monthText.descent()) / 2, monthText)
        }
        for (c in 0 until cols) for (r in 0 until 7) {
            val day = first.plusDays(c * 7L + r)
            val x = left + c * (cell + gap)
            val y = gridY + r * (cell + gap)
            if (day.isAfter(today) || (since != null && day.isBefore(since))) {
                canvas.drawRect(x + 0.5f, y + 0.5f, x + cell - 0.5f, y + cell - 0.5f, grassLine)
                continue
            }
            val back = java.time.temporal.ChronoUnit.DAYS.between(day, today).toInt()
            val ms = history.getOrNull(history.lastIndex - back) ?: 0L
            val goal = goals(day).takeIf { it > 0 } ?: 30
            val min = ms / 60_000f
            grass.color = levels[when {
                ms <= 0L -> 0
                min < goal / 2f -> 1
                min < goal -> 2
                min < goal * 2f -> 3
                else -> 4
            }]
            canvas.drawRect(x, y, x + cell, y + cell, grass)
        }
    }

    private val locale: Locale get() = context.resources.configuration.locales[0]

    /** 달력 제목: 한국어 `12월`, 그 밖은 `December` */
    private fun monthName(d: LocalDate): String =
        if (locale.language == "ko") "${d.monthValue}월" else d.month.getDisplayName(TextStyle.FULL_STANDALONE, locale)

    /** 달력을 그린 날: 시간 바뀜(시계 맞추기에도 온다)에 날이 그대로면 다시 그리지 않는다(전자잉크는 바뀐 것만) */
    private var drawnDay: LocalDate? = null

    /** 날짜·시간을 바꾼 뒤: 달력이 그린 날이 오늘이 아니면 다시 그린다 */
    fun dayChanged() {
        if (kind.base == HomeWidget.CAL && drawnDay != null && drawnDay != LocalDate.now()) invalidate()
    }

    private val weekText = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = textColor(); typeface = Ui.bold; textAlign = Paint.Align.CENTER }
    private val dayText = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Ui.BLACK; typeface = Ui.regular; textAlign = Paint.Align.CENTER }
    private val todayText = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textAlign = Paint.Align.CENTER; typeface = Ui.bold }

    // 밝은 내용 색이면 글자를 굵힌다(오늘 날짜는 밝은 칸 위 어두운 글자라 그대로)
    private fun bold() = listOf(label, monthText, weekText, dayText).forEach { WidgetInk.boldText(it, boldPx) }
    init { bold() }

    /**
     * 이달 달력([l]..[r] × [t]..[b]): 맨 위 요일 줄(회색 굵은 글자), 그 아래 주마다 한 줄(1일이 든 주부터 말일이 든 주까지, 다른 달 날은 비움).
     * 칸은 남는 높이를 주 수로 나누고, 글자는 칸에 맞추되 [CAL_TEXT_MAX_SP] 까지. 오늘은 검정 둥근 사각에 흰 글자.
     */
    private fun drawMonth(canvas: Canvas, l: Float, t: Float, r: Float, b: Float) {
        val today = LocalDate.now()
        drawnDay = today
        val first = today.withDayOfMonth(1)
        val start = first.with(TemporalAdjusters.previousOrSame(style.weekStart ?: firstDay))
        val rows = ((today.withDayOfMonth(today.lengthOfMonth()).toEpochDay() - start.toEpochDay()) / 7 + 1).toInt()
        val colW = (r - l) / 7
        if (colW <= 0) return
        // 요일 이름: 한국어는 `일`, 그 밖은 `Mon`(칸에 들지 않으면 `M`)
        weekText.textSize = minOf(context.spf(11f), colW * 0.5f)
        val days = (0 until 7).map { start.plusDays(it.toLong()).dayOfWeek }
        val short = days.map { it.getDisplayName(TextStyle.SHORT, locale) }
        val names = if (short.all { weekText.measureText(it) <= colW * 0.9f }) short else days.map { it.getDisplayName(TextStyle.NARROW, locale) }
        // 요일 글자의 잉크 윗변이 내용 시작([t])에 오게(선 아래 간격을 위젯마다 같게)
        val weekInk = inkTop(weekText, names)
        val headH = weekInk + weekText.descent() + context.dpf(4)
        names.forEachIndexed { i, n -> canvas.drawText(n, l + colW * (i + 0.5f), t + weekInk, weekText) }
        val rowH = (b - t - headH) / rows
        if (rowH <= 0) return
        val size = minOf(context.spf(CAL_TEXT_MAX_SP), rowH * 0.6f, colW * 0.5f)
        dayText.textSize = size
        todayText.textSize = size
        val rad = minOf(rowH, colW) * 0.42f
        for (k in 0 until rows * 7) {
            val d = start.plusDays(k.toLong())
            if (d.month != today.month) continue
            val cx = l + colW * (k % 7 + 0.5f)
            val cy = t + headH + rowH * (k / 7 + 0.5f)
            val paint = if (d == today) todayText.also { canvas.drawRoundRect(cx - rad, cy - rad, cx + rad, cy + rad, rad * 0.4f, rad * 0.4f, fill) } else dayText
            canvas.drawText(d.dayOfMonth.toString(), cx, cy - (paint.ascent() + paint.descent()) / 2, paint)
        }
    }

    /** [texts] 를 [paint] 로 그릴 때 기준선에서 가장 높은 잉크 윗변까지(양수 px) */
    private fun inkTop(paint: Paint, texts: List<String>): Float =
        texts.maxOf { paint.getTextBounds(it, 0, it.length, inkBounds); -inkBounds.top }.toFloat()
    private val inkBounds = Rect()

    private val grassLine = Paint().apply { this.style = Paint.Style.STROKE; color = Ui.DIVIDER }
    private val grass = Paint()

    companion object {
        /** 독서 잔디: 오늘까지 받아 두는 날 수(가장 작은 칸으로 넓은 화면을 채워도 드는 만큼, 53주), 진하기(안 읽은 날 · 네 단계) */
        const val GRASS_DAYS = 371
        /** 독서 잔디 칸 가장 큰 크기(dp): 큰 위젯에서 칸이 지나치게 커지지 않게 */
        private const val GRASS_CELL_MAX_DP = 28f
        /** 연속 읽기 하루 불꽃의 가장 큰 높이(dp, 남은 칸에 맞춰 줄어든다)와 폭 ÷ 높이 */
        private const val FLAME_DP = 40f
        private const val FLAME_RATIO = 0.78f
        /** 독서 달력의 달 이름 줄 높이 */
        private const val GRASS_MONTH_DP = 16f
        /** 독서 달력 칸의 가장 작은 크기(dp)와 낮은 칸에서 줄인 칸 사이(칸에 견준 비율) */
        private const val GRASS_CELL_MIN_DP = 3f
        private const val GRASS_TIGHT_GAP = 0.25f
        private const val GRASS_BOTTOM_DP = 6f
        /** 독서 달력 칸 왼쪽의 요일(한 줄 걸러), 글자와 칸 사이(dp), 위젯 폭에서 요일이 차지할 수 있는 가장 큰 몫 */
        private val GRASS_WEEK_DAYS = listOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)
        private const val GRASS_WEEK_GAP_DP = 6f
        private const val GRASS_WEEK_MAX_OF_W = 0.2f
        /** 독서 달력 칸 색(안 읽음 · 목표 절반 미만 · 목표 미만 · 두 배 미만 · 그 이상): 흑백은 회색 단계, 컬러 테마는 GitHub 잔디 같은 초록(2026-12-17 사용자 결정) */
        private val GRASS_GRAY = intArrayOf(0xFFEDEDED.toInt(), 0xFFC4C4C4.toInt(), 0xFF8C8C8C.toInt(), 0xFF4A4A4A.toInt(), 0xFF000000.toInt())
        private val GRASS_GREEN = intArrayOf(0xFFEBEDF0.toInt(), 0xFF9BE9A8.toInt(), 0xFF40C463.toInt(), 0xFF30A14E.toInt(), 0xFF216E39.toInt())
        /** 달력 날짜 글자 가장 큰 크기(sp) */
        private const val CAL_TEXT_MAX_SP = 20f

        /** 이보다 낮으면 이름과 값을 한 줄에 */
        private const val TWO_LINE_DP = 64
        /** 글자 좌우 안쪽(dp, 꾸미기 내부 여백과 따로) */
        private const val PAD_X_DP = 8f

        /** 오늘까지 [n] 일의 읽은 시간(오래된 날부터, 독서 잔디) */
        fun lastDays(days: ReadingDays, today: LocalDate, n: Int): List<Long> = (n - 1 downTo 0).map { days.total(today.minusDays(it.toLong())) }

        /** 오늘까지 7일의 읽은 시간(오래된 날부터) */
        fun last7(days: ReadingDays, today: LocalDate): List<Long> = (6 downTo 0).map { days.total(today.minusDays(it.toLong())) }
    }
}

/**
 * 홈 편집 중 위젯 위에 덮는 층: 위젯 내용을 옅게 덮고, 위젯마다 안쪽에 점선 테두리.
 * 고른 위젯만 굵은 테두리, 왼쪽 위 이름표 · `편집`, 가운데 화살표(누를 때마다 [STEP_DP] 옮김), 네 변 가운데 크기 손잡이(끌거나 눌러 고른다).
 * 위젯을 끌면 놓을 자리를 굵은 테두리로 보이고(다른 위젯 가운데에 놓으면 자리 바꾸기), 놓으면 옮긴다. 모든 누르기를 받는다.
 * 전자잉크라 끄는 동안 위젯을 따라 그리지 않고, 놓일 자리·손잡이 선이 [STEP_DP] 씩 바뀔 때만 다시 그린다.
 */
class WidgetEditOverlay(context: Context) : View(context) {
    /**
     * 위젯 하나: [id] 는 위젯 번호, 고르면 보일 화살표([arrows]: 갈 수 있는 [UP]·[DOWN]·[LEFT]·[RIGHT]),
     * 크기 손잡이([EDGE_RIGHT]·[EDGE_BOTTOM]·[EDGE_LEFT]·[EDGE_TOP] 차례)마다 변을 옮길 수 있는 범위([edges], px, 오른쪽·아래로 +).
     */
    class Box(val id: Int, val rect: Rect, val arrows: List<Int>, val edges: List<IntRange>)

    var boxes: List<Box> = emptyList()
    var selected: Int? = null
    /** 고른 크기 손잡이(변): [EDGE_RIGHT]·[EDGE_BOTTOM]·[EDGE_LEFT]·[EDGE_TOP] */
    var picked: Int? = null
    /** 크기 단계: 고른 위젯에 네 변 크기 손잡이만, 아니면 옮기기 단추만 */
    var sizing = false

    var onTapBox: (Int) -> Unit = {}
    var onTapHandle: (Int) -> Unit = {}
    /** 위젯·단추 밖을 누름(누른 자리, px) */
    var onTapEmpty: (Float, Float) -> Unit = { _, _ -> }
    /** 화살표: 위젯, 방향 */
    var onArrow: (Int, Int) -> Unit = { _, _ -> }
    /** 끌어 옮겼다: 위젯, 옮긴 dp(x, y, [STEP_DP] 씩) */
    var onMove: (Int, Int, Int) -> Unit = { _, _, _ -> }
    /** 다른 위젯 가운데에 놓았다: 위젯, 그 위젯 */
    var onSwap: (Int, Int) -> Unit = { _, _ -> }
    /** 크기 손잡이를 끌었다: 변, 옮긴 dp(오른쪽·아래로 +, [STEP_DP] 씩. 끝은 딱 붙는 만큼) */
    var onResize: (Int, Int) -> Unit = { _, _ -> }

    private val wash = Paint().apply { color = 0x99FFFFFF.toInt() }
    private val dash = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; color = Ui.LIGHT_GRAY; strokeWidth = context.dpf(1.5f)
        pathEffect = DashPathEffect(floatArrayOf(context.dpf(6), context.dpf(5)), 0f)
    }
    private val thick = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Ui.BLACK; strokeWidth = context.dpf(3) }
    private val ghost = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; color = Ui.BLACK; strokeWidth = context.dpf(2)
        pathEffect = DashPathEffect(floatArrayOf(context.dpf(8), context.dpf(6)), 0f)
    }
    private val tagFill = Paint(Paint.ANTI_ALIAS_FLAG)
    /** 조작 단추: 이름표와 같은 검은 바탕, 둘레에 흰 테(어두운 내용 위에서도 떨어져 보이게), 흰 선 그림, 칸 사이 회색 선 */
    private val knob = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Ui.BLACK }
    private val knobRing = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.WHITE; strokeWidth = context.dpf(3) }
    private val knobSplit = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = KNOB_SPLIT; strokeWidth = context.dpf(1) }
    private val glyph = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; color = Color.WHITE; strokeWidth = context.dpf(2.5f)
        strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND
    }

    /** 그린 자리(누르기 판단): 화살표(위젯, 방향, 자리) */
    private val arrows = mutableListOf<Triple<Int, Int, RectF>>()
    /** 크기 손잡이의 줄이기·늘리기 꺾쇠: 변, 옮길 dp(오른쪽·아래로 +), 자리 */
    private val sizeArrows = mutableListOf<Triple<Int, Int, RectF>>()
    private val gripLine = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; strokeWidth = context.dpf(1.5f); strokeCap = Paint.Cap.ROUND }

    private var downHere = false
    private var downX = 0f
    private var downY = 0f
    private var dragging = false
    /** 끄는 위젯과 옮긴 dp, 놓으면 자리 바꿀 위젯 */
    private var dragBox: Int? = null
    private var moveX = 0
    private var moveY = 0
    private var swapWith: Int? = null
    /** 끄는 크기 손잡이와 바꾼 dp */
    private var dragHandle: Int? = null
    private var dragDp = 0

    private val sel get() = boxes.firstOrNull { it.id == selected }

    override fun onDraw(canvas: Canvas) {
        arrows.clear()
        sizeArrows.clear()
        for (b in boxes) {
            val r = RectF(b.rect)
            canvas.drawRect(r, wash)
            val on = b.id == selected
            val p = if (on) thick else dash
            val inset = p.strokeWidth / 2
            canvas.drawRect(r.left + inset, r.top + inset, r.right - inset, r.bottom - inset, p)
            if (!on) continue
            // 이름표는 두지 않는다(굵은 테두리로 고른 것이 보이고, 이름은 `편집` 메뉴 제목에). 옮기기 단추는 위젯 한가운데(위·아래 손잡이는 비켜)
            if (!sizing && dragBox == null && dragHandle == null && b.arrows.isNotEmpty()) {
                val handle = context.dpf(HANDLE_SHORT_DP / 2 + 6)
                drawArrows(canvas, b, RectF(r.left, r.top + handle, r.right, r.bottom - handle))
            }
        }
        // 끄는 위젯이 놓일 자리(점선 굵은 테두리) 또는 자리 바꿀 위젯(굵은 테두리)
        dragBox?.let { id ->
            val b = boxes.first { it.id == id }
            val sw = swapWith?.let { s -> boxes.firstOrNull { it.id == s } }
            if (sw != null) canvas.drawRect(RectF(sw.rect).apply { inset(context.dpf(3), context.dpf(3)) }, thick)
            else if (moveX != 0 || moveY != 0) canvas.drawRect(RectF(b.rect).apply { offset(context.dpf(moveX.toFloat()), context.dpf(moveY.toFloat())) }, ghost)
        }
        sel?.let { b -> if (sizing && dragBox == null) EDGES.forEach { drawHandle(canvas, b, it) } }
    }

    /** 크기 손잡이 자리: 네 변의 가운데 */
    private fun handlePos(b: Box, kind: Int): PointF = when (kind) {
        EDGE_RIGHT -> PointF(b.rect.right.toFloat(), b.rect.exactCenterY())
        EDGE_LEFT -> PointF(b.rect.left.toFloat(), b.rect.exactCenterY())
        EDGE_BOTTOM -> PointF(b.rect.exactCenterX(), b.rect.bottom.toFloat())
        else -> PointF(b.rect.exactCenterX(), b.rect.top.toFloat())
    }

    /** 왼쪽·오른쪽 변(좌우로 끈다) */
    private fun sideways(kind: Int) = kind == EDGE_RIGHT || kind == EDGE_LEFT

    private fun drawHandle(canvas: Canvas, b: Box, kind: Int) {
        val vertical = sideways(kind)
        val at = handlePos(b, kind)
        val shift = if (kind == dragHandle) context.dpf(dragDp.toFloat()) else 0f
        val p = (if (vertical) at.x else at.y) + shift
        val a = if (vertical) at.y else at.x
        if (kind == picked || kind == dragHandle) {
            tagFill.color = Ui.BLACK
            val half = (if (vertical) b.rect.height() else b.rect.width()) / 2f
            if (vertical) canvas.drawRect(p - context.dpf(1.5f), a - half, p + context.dpf(1.5f), a + half, tagFill)
            else canvas.drawRect(a - half, p - context.dpf(1.5f), a + half, p + context.dpf(1.5f), tagFill)
            return
        }
        // 손잡이: 변을 따라 놓인 검은 알약 [줄이기 꺾쇠 | 끄는 줄 | 늘리기 꺾쇠](왼쪽·오른쪽 변은 위가 줄이기)
        val r = handleRect(b, kind, p, a)
        val round = r.width().coerceAtMost(r.height()) / 2
        canvas.drawRoundRect(r, round, round, knobRing)
        canvas.drawRoundRect(r, round, round, knob)
        val cell = context.dpf(HANDLE_CELL_DP)
        val grow = growDir(kind)
        val shrink = when (grow) { UP -> DOWN; DOWN -> UP; LEFT -> RIGHT; else -> LEFT }
        val range = b.edges[kind]
        // 늘리기: 오른쪽·아래 변은 + 쪽, 왼쪽·위 변은 - 쪽으로 옮길 수 있을 때
        val outward = kind == EDGE_RIGHT || kind == EDGE_BOTTOM
        val canGrow = if (outward) range.last > 0 else range.first < 0
        val canShrink = if (outward) range.first < 0 else range.last > 0
        val first = if (vertical) RectF(r.left, r.top, r.right, r.top + cell) else RectF(r.left, r.top, r.left + cell, r.bottom)
        val last = if (vertical) RectF(r.left, r.bottom - cell, r.right, r.bottom) else RectF(r.right - cell, r.top, r.right, r.bottom)
        val s = context.dpf(5)
        chevron(canvas, first.centerX(), first.centerY(), s, shrink, canShrink)
        chevron(canvas, last.centerX(), last.centerY(), s, grow, canGrow)
        val step = STEP_DP * (if (outward) 1 else -1)
        if (canShrink) sizeArrows += Triple(kind, -step, first)
        if (canGrow) sizeArrows += Triple(kind, step, last)
        // 가운데 끄는 줄 둘(변 방향으로), 칸 사이 회색 선
        if (vertical) {
            canvas.drawLine(r.left + r.width() * 0.25f, first.bottom, r.right - r.width() * 0.25f, first.bottom, knobSplit)
            canvas.drawLine(r.left + r.width() * 0.25f, last.top, r.right - r.width() * 0.25f, last.top, knobSplit)
        } else {
            canvas.drawLine(first.right, r.top + r.height() * 0.25f, first.right, r.bottom - r.height() * 0.25f, knobSplit)
            canvas.drawLine(last.left, r.top + r.height() * 0.25f, last.left, r.bottom - r.height() * 0.25f, knobSplit)
        }
        val cx = r.centerX()
        val cy = r.centerY()
        val l = context.dpf(6)
        for (d in listOf(-2.5f, 2.5f)) {
            val o = context.dpf(d)
            if (vertical) canvas.drawLine(cx - l, cy + o, cx + l, cy + o, gripLine)
            else canvas.drawLine(cx + o, cy - l, cx + o, cy + l, gripLine)
        }
    }

    /** 변 [kind] 을 늘리는 쪽(화살표 방향) */
    private fun growDir(kind: Int) = when (kind) { EDGE_RIGHT -> RIGHT; EDGE_LEFT -> LEFT; EDGE_BOTTOM -> DOWN; else -> UP }

    /** 손잡이 알약 자리: 변([p]) 위 [a] 가운데, 화면 밖으로 나가지 않게 */
    private fun handleRect(b: Box, kind: Int, p: Float, a: Float): RectF {
        val long = context.dpf(HANDLE_LONG_DP)
        val short = context.dpf(HANDLE_SHORT_DP)
        val r = if (sideways(kind)) RectF(p - short / 2, a - long / 2, p + short / 2, a + long / 2) else RectF(a - long / 2, p - short / 2, a + long / 2, p + short / 2)
        r.offset(minOf(0f, width - r.right) + maxOf(0f, -r.left), minOf(0f, height - r.bottom) + maxOf(0f, -r.top))
        return r
    }

    /**
     * 고른 위젯 가운데 옮기기 단추. 들면 둥근 십자 단추(위·아래·왼쪽·오른쪽 자리에 꺾쇠, 가운데 점),
     * 위젯이 낮거나 좁으면 꺾쇠 넷을 가로로 붙인 알약. 갈 수 없는 쪽은 꺾쇠를 흐리게 두고 누르지 않는다.
     */
    private fun drawArrows(canvas: Canvas, b: Box, r: RectF) {
        if (b.arrows.isEmpty()) return
        val pd = minOf(context.dpf(PAD_DP), r.height(), r.width() - context.dpf(8))
        if (pd >= context.dpf(PAD_MIN_DP)) dpad(canvas, b, r.centerX(), r.centerY(), pd) else arrowRow(canvas, b, r)
    }

    private fun dpad(canvas: Canvas, b: Box, cx: Float, cy: Float, d: Float) {
        val rad = d / 2
        canvas.drawCircle(cx, cy, rad, knobRing)
        canvas.drawCircle(cx, cy, rad, knob)
        val far = rad * 0.62f
        val s = rad * 0.17f
        for (dir in listOf(UP, DOWN, LEFT, RIGHT)) {
            val (x, y) = when (dir) { UP -> cx to cy - far; DOWN -> cx to cy + far; LEFT -> cx - far to cy; else -> cx + far to cy }
            val on = dir in b.arrows
            chevron(canvas, x, y, s, dir, on)
            if (on) arrows += Triple(b.id, dir, RectF(x - rad * 0.38f, y - rad * 0.38f, x + rad * 0.38f, y + rad * 0.38f))
        }
        // 가운데: 옮기기라는 표시로 작은 고리
        glyph.color = KNOB_OFF
        canvas.drawCircle(cx, cy, rad * 0.1f, glyph)
        glyph.color = Color.WHITE
    }

    private fun arrowRow(canvas: Canvas, b: Box, r: RectF) {
        val h = minOf(context.dpf(ROW_DP), r.height() - context.dpf(4))
        if (h < context.dpf(18)) return
        val cell = minOf(h * 1.2f, r.width() / 4)
        if (cell < context.dpf(18)) return
        val all = RectF(r.centerX() - cell * 2, r.centerY() - h / 2, r.centerX() + cell * 2, r.centerY() + h / 2)
        canvas.drawRoundRect(all, h / 2, h / 2, knobRing)
        canvas.drawRoundRect(all, h / 2, h / 2, knob)
        listOf(LEFT, UP, DOWN, RIGHT).forEachIndexed { k, dir ->
            val o = RectF(all.left + k * cell, all.top, all.left + (k + 1) * cell, all.bottom)
            if (k > 0) canvas.drawLine(o.left, o.top + h * 0.25f, o.left, o.bottom - h * 0.25f, knobSplit)
            val on = dir in b.arrows
            chevron(canvas, o.centerX(), o.centerY(), h * 0.16f, dir, on)
            if (on) arrows += Triple(b.id, dir, RectF(o.left, o.top - context.dpf(6), o.right, o.bottom + context.dpf(6)))
        }
    }

    /** 꺾쇠(∧): [dir] 쪽을 가리킨다. [s] 는 반 폭, 갈 수 없으면 흐리게 */
    private fun chevron(canvas: Canvas, x: Float, y: Float, s: Float, dir: Int, on: Boolean) {
        glyph.color = if (on) Color.WHITE else KNOB_OFF
        val h = s * 0.55f
        val path = android.graphics.Path()
        when (dir) {
            UP -> { path.moveTo(x - s, y + h); path.lineTo(x, y - h); path.lineTo(x + s, y + h) }
            DOWN -> { path.moveTo(x - s, y - h); path.lineTo(x, y + h); path.lineTo(x + s, y - h) }
            LEFT -> { path.moveTo(x + h, y - s); path.lineTo(x - h, y); path.lineTo(x + h, y + s) }
            else -> { path.moveTo(x - h, y - s); path.lineTo(x + h, y); path.lineTo(x - h, y + s) }
        }
        canvas.drawPath(path, glyph)
        glyph.color = Color.WHITE
    }

    /** 이 자리의 고른 위젯 크기 손잡이(고른 손잡이는 변 어디서나) */
    private fun handleAt(x: Float, y: Float): Int? {
        if (!sizing) return null
        val b = sel ?: return null
        val reach = context.dpf(HANDLE_REACH_DP)
        val long = context.dpf(HANDLE_LONG_DP / 2)
        val edge = context.dpf(8)
        return EDGES.filter { k ->
            val at = handlePos(b, k)
            val vertical = sideways(k)
            val p = if (vertical) x - at.x.coerceIn(edge, width - edge) else y - at.y.coerceIn(edge, height - edge)
            val a = if (vertical) y - at.y else x - at.x
            kotlin.math.abs(p) <= reach && (k == picked || kotlin.math.abs(a) <= long)
        }.firstOrNull()
    }

    private fun clearDrag() {
        downHere = false; dragging = false; dragBox = null; moveX = 0; moveY = 0; swapWith = null; dragHandle = null; dragDp = 0
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y
        if (event.actionMasked != MotionEvent.ACTION_DOWN && !downHere) return true
        val step = context.dpf(STEP_DP)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downHere = true
                downX = x; downY = y; dragging = false
                val onButton = arrows.any { it.third.contains(x, y) } || sizeArrows.any { it.third.contains(x, y) }
                dragHandle = if (onButton) null else handleAt(x, y)
                dragBox = if (onButton || dragHandle != null) null else boxes.firstOrNull { it.rect.contains(x.toInt(), y.toInt()) }?.id
            }
            MotionEvent.ACTION_MOVE -> {
                if (!dragging && Math.hypot((x - downX).toDouble(), (y - downY).toDouble()) < context.dp(DRAG_SLOP_DP)) return true
                if (!dragging) { dragging = true; invalidate() }
                val hi = dragHandle
                val id = dragBox
                if (hi != null) {
                    // 크기: [STEP_DP] 씩 끊고 범위 안에서. 바뀔 때만 다시 그린다(전자잉크)
                    val b = sel ?: return true
                    val range = b.edges[hi]
                    val moved = if (sideways(hi)) x - downX else y - downY
                    // 끝(최소·이웃 위젯·칸 끝)은 10dp 단위가 아니어도 딱 그만큼
                    val one = context.dpf(1)
                    val dp = (Math.round(moved / step) * STEP_DP).coerceIn(minOf(0, Math.round(range.first / one)), maxOf(0, Math.round(range.last / one)))
                    if (dp != dragDp) { dragDp = dp; invalidate() }
                } else if (id != null) {
                    // 다른 위젯 가운데(폭·높이의 가운데 절반)에 있으면 자리 바꾸기, 아니면 옮길 자리
                    val sw = boxes.firstOrNull { b ->
                        b.id != id && RectF(b.rect).apply { inset(b.rect.width() / 4f, b.rect.height() / 4f) }.contains(x, y)
                    }?.id
                    val mx = Math.round((x - downX) / step) * STEP_DP
                    val my = Math.round((y - downY) / step) * STEP_DP
                    if (sw != swapWith || mx != moveX || my != moveY) { swapWith = sw; moveX = mx; moveY = my; invalidate() }
                }
            }
            MotionEvent.ACTION_UP -> {
                val hi = dragHandle
                val id = dragBox
                val sw = swapWith
                val mx = moveX
                val my = moveY
                val dd = dragDp
                val was = dragging
                clearDrag()
                when {
                    was && hi != null -> if (dd != 0) onResize(hi, dd) else invalidate()
                    was && id != null -> when {
                        sw != null -> onSwap(id, sw)
                        mx != 0 || my != 0 -> onMove(id, mx, my)
                        else -> invalidate()
                    }
                    was -> invalidate()
                    else -> sizeArrows.firstOrNull { it.third.contains(x, y) }?.let { onResize(it.first, it.second) }
                        ?: arrows.firstOrNull { it.third.contains(x, y) }?.let { onArrow(it.first, it.second) }
                        ?: handleAt(x, y)?.let(onTapHandle)
                        ?: boxes.firstOrNull { it.rect.contains(x.toInt(), y.toInt()) }?.let { onTapBox(it.id) }
                        ?: onTapEmpty(x, y)
                }
            }
            MotionEvent.ACTION_CANCEL -> { clearDrag(); invalidate() }
        }
        return true
    }

    companion object {
        /** 크기 손잡이를 누르는 자리: 변에서 이만큼(dp) */
        private const val HANDLE_REACH_DP = 16f
        /** 크기 손잡이 알약: 변을 따라 길이·두께, 양끝 꺾쇠 칸(dp) */
        private const val HANDLE_LONG_DP = 92f
        private const val HANDLE_SHORT_DP = 28f
        private const val HANDLE_CELL_DP = 30f
        /** 이만큼(dp) 움직여야 끌기로 본다 */
        private const val DRAG_SLOP_DP = 8
        /** 옮기고 크기를 바꾸는 단위(dp) */
        const val STEP_DP = WidgetFrames.STEP
        /** 가운데 십자 단추 지름(dp, 위젯이 작으면 줄인다) */
        private const val PAD_DP = 96
        /** 이보다 작게 들면 십자 단추 대신 가로 알약 */
        private const val PAD_MIN_DP = 76
        /** 가로 알약 높이(dp) */
        private const val ROW_DP = 36
        /** 칸 사이 선, 갈 수 없는 쪽 꺾쇠 */
        private const val KNOB_SPLIT = 0xFF5A5A5A.toInt()
        private const val KNOB_OFF = 0xFF6E6E6E.toInt()
        const val UP = 0
        const val DOWN = 1
        const val LEFT = 2
        const val RIGHT = 3
        /** 크기 손잡이(변): [WidgetFrames] 와 같은 값 */
        const val EDGE_RIGHT = WidgetFrames.RIGHT
        const val EDGE_BOTTOM = WidgetFrames.BOTTOM
        const val EDGE_LEFT = WidgetFrames.LEFT
        const val EDGE_TOP = WidgetFrames.TOP
        private val EDGES = listOf(EDGE_RIGHT, EDGE_BOTTOM, EDGE_LEFT, EDGE_TOP)
    }
}

/**
 * 위젯 추가 창의 그림 칸(60 : 42): 위젯마다 단순한 선 그림(2026-12-17 사용자 결정, 진짜 위젯 그림 대신).
 * 넣을 수 없는 위젯([enabled] 아님)은 흐리게.
 */
class WidgetThumb(context: Context, private val kind: HomeWidget, private val enabled: Boolean) : View(context) {
    private val ink = if (enabled) Ui.BLACK else Ui.DIVIDER
    private val soft = if (enabled) Ui.DIVIDER else 0xFFE6E6E6.toInt()
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = ink; strokeWidth = context.dpf(1.5f) }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink }
    private val pale = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = soft }
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Ui.DIVIDER; strokeWidth = context.dpf(1) }
    private val clock = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; textAlign = Paint.Align.RIGHT; typeface = Ui.regular }
    /** 일력의 회색 월 */
    private val monthGray = if (enabled) Ui.GRAY else Ui.DIVIDER
    private val english = context.resources.configuration.locales[0].language == Locale.ENGLISH.language
    private fun capOf(p: Paint) = Rect().also { p.getTextBounds("0", 0, 1, it) }.height()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        setMeasuredDimension(w, w * 42 / 60)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(Color.WHITE)
        val e = edge.strokeWidth / 2
        canvas.drawRect(e, e, width - e, height - e, edge)
        // 그림 자리: 가운데 폭 76%·높이 64%
        val w = width * 0.76f
        val h = height * 0.64f
        val l = (width - w) / 2
        val t = (height - h) / 2
        val r = context.dpf(2)
        fun bar(x: Float, y: Float, bw: Float, bh: Float, p: Paint = fill) = canvas.drawRoundRect(x, y, x + bw, y + bh, bh / 2, bh / 2, p)
        when (kind) {
            HomeWidget.MAIN -> {
                // 표지 · 제목 두 줄 · 저자 · 진행률 막대
                val cw = h * 0.68f
                canvas.drawRoundRect(l, t, l + cw, t + h, r, r, line)
                val x = l + cw + w * 0.08f
                val rw = l + w - x
                bar(x, t + h * 0.04f, rw * 0.9f, h * 0.12f)
                bar(x, t + h * 0.24f, rw * 0.6f, h * 0.12f)
                bar(x, t + h * 0.46f, rw * 0.45f, h * 0.07f, pale)
                bar(x, t + h * 0.88f, rw, h * 0.08f, pale)
                bar(x, t + h * 0.88f, rw * 0.55f, h * 0.08f)
            }
            HomeWidget.ALSO -> {
                // 작은 표지 셋과 그 아래 제목
                val gap = w * 0.08f
                val cw = (w - 2 * gap) / 3
                val ch = minOf(cw * 1.4f, h * 0.78f)
                val cw2 = ch / 1.4f
                for (n in 0 until 3) {
                    val x = l + n * (cw + gap) + (cw - cw2) / 2
                    canvas.drawRoundRect(x, t, x + cw2, t + ch, r, r, line)
                    bar(x, t + ch + h * 0.1f, cw2, h * 0.08f, pale)
                }
            }
            HomeWidget.FAV -> {
                // 앱 아이콘 4 × 2
                val cols = 4
                val gap = w * 0.08f
                val s = minOf((w - (cols - 1) * gap) / cols, (h - gap) / 2)
                val x0 = l + (w - cols * s - (cols - 1) * gap) / 2
                val y0 = t + (h - 2 * s - gap) / 2
                for (row in 0 until 2) for (c in 0 until cols) {
                    val x = x0 + c * (s + gap)
                    val y = y0 + row * (s + gap)
                    canvas.drawRoundRect(x, y, x + s, y + s, s * 0.25f, s * 0.25f, line)
                }
            }
            HomeWidget.STREAK -> {
                // 제목과 이레 고양이 발바닥(읽은 날은 칠함, 2026-12-17 사용자 결정)
                bar(l, t, w * 0.35f, h * 0.1f, pale)
                val n = 7
                // 발바닥 사이를 거의 붙여 크게, 안 읽은 날은 가는 테두리(굵은 선이면 작은 발바닥이 칠한 것처럼 보였다)
                val d = w / (n * 1.04f)
                val gap = (w - n * d) / (n - 1)
                val cy = t + h * 0.6f
                for (i in 0 until n) pawShapes(l + d / 2 + i * (d + gap), cy, d).forEach { canvas.drawPath(it, if (i < 5) fill else edge) }
            }
            HomeWidget.GRASS -> {
                // 날마다 한 칸(읽은 날은 칠함)
                val cols = 10
                val rows = 6
                val gap = context.dpf(1.5f)
                val s = minOf((w - (cols - 1) * gap) / cols, (h - (rows - 1) * gap) / rows)
                val x0 = l + (w - cols * s - (cols - 1) * gap) / 2
                val y0 = t + (h - rows * s - (rows - 1) * gap) / 2
                for (c in 0 until cols) for (rr in 0 until rows) {
                    val on = (c * 7 + rr * 3) % 5 < 2
                    val x = x0 + c * (s + gap)
                    val y = y0 + rr * (s + gap)
                    canvas.drawRect(x, y, x + s, y + s, if (on) fill else pale)
                }
            }
            HomeWidget.CAL -> {
                // 제목과 날짜 칸 5줄 × 7(오늘은 칠한 동그라미)
                bar(l, t, w * 0.25f, h * 0.1f, pale)
                val top = t + h * 0.22f
                val cw = w / 7
                val rh = (t + h - top) / 5
                val d = minOf(cw, rh) * 0.35f
                for (k in 2 until 33) {
                    val cx = l + cw * (k % 7 + 0.5f)
                    val cy = top + rh * (k / 7 + 0.5f)
                    if (k == 18) canvas.drawCircle(cx, cy, d * 1.3f, fill) else canvas.drawCircle(cx, cy, d / 2, pale)
                }
            }
            HomeWidget.NUM -> {
                // 큰 숫자와 그 아래 이름 막대
                clock.textSize = h * 0.5f
                canvas.drawText("42", l + w / 2 + clock.measureText("42") / 2, t + h * 0.6f, clock)
                bar(l + w * 0.3f, t + h * 0.78f, w * 0.4f, h * 0.1f, pale)
            }
            HomeWidget.BOOKCASE -> {
                // 선반 위 책등 다섯(하나는 회색, 맨 끝은 낮게)
                val bw = w * 0.13f
                val floor = t + h * 0.88f
                var x = l + w * 0.1f
                for ((i, tall) in floatArrayOf(0.86f, 0.74f, 0.8f, 0.86f, 0.62f).withIndex()) {
                    val b = RectF(x, floor - h * tall, x + bw, floor)
                    if (i == 1 || i == 3) canvas.drawRect(b, fill) else canvas.drawRect(b, line)
                    x += bw + w * 0.035f
                }
                canvas.drawRect(l, floor, l + w, floor + context.dpf(2.5f), fill)
            }
            HomeWidget.STACK -> {
                // 눕혀 쌓은 책 넷(하나 걸러 검정, 길이와 자리는 조금씩 다르게)
                val bh = h * 0.17f
                val floor = t + h * 0.88f
                var y = floor
                for ((i, b) in listOf(0.14f to 0.72f, 0.2f to 0.62f, 0.12f to 0.68f, 0.24f to 0.56f).withIndex()) {
                    val r = RectF(l + w * b.first, y - bh, l + w * (b.first + b.second), y)
                    if (i % 2 == 1) canvas.drawRect(r, fill) else canvas.drawRect(r, line)
                    y -= bh + h * 0.03f
                }
                canvas.drawRect(l, floor, l + w, floor + context.dpf(2.5f), fill)
            }
            HomeWidget.QUOTE -> {
                // 큰 따옴표와 가운데 맞춘 글 두 줄
                clock.textSize = h * 0.55f
                canvas.drawText("\u201C", l + w / 2 + clock.measureText("\u201C") / 2, t + h * 0.5f, clock)
                bar(l + w * 0.15f, t + h * 0.58f, w * 0.7f, h * 0.1f, pale)
                bar(l + w * 0.3f, t + h * 0.78f, w * 0.4f, h * 0.1f, pale)
            }
            HomeWidget.TOP -> {
                // 큰 시계와 그 아래 상태 줄(오른쪽 정렬)
                clock.textSize = h * 0.5f
                canvas.drawText("10:08", l + w, t + h * 0.55f, clock)
                bar(l + w * 0.4f, t + h * 0.78f, w * 0.6f, h * 0.1f, pale)
            }
            HomeWidget.CLOCK -> {
                // 큰 시계 하나(가운데)
                clock.textSize = h * 0.62f
                canvas.drawText("10:08", l + w / 2 + clock.measureText("10:08") / 2, t + h * 0.72f, clock)
            }
            HomeWidget.DATE -> {
                // 오늘 날짜 한 줄(그림 칸 폭에 맞춰)
                val s = HomeDate.formatter(DateStyle.APP, english).format(Date())
                clock.textSize = h * 0.3f
                clock.textSize = minOf(clock.textSize, clock.textSize * width * 0.86f / clock.measureText(s))
                canvas.drawText(s, width / 2f + clock.measureText(s) / 2, height / 2f + capOf(clock) / 2, clock)
            }
            HomeWidget.DAY -> {
                // 일력: 위 요일(굵게) · 월(회색), 아래 큰 날
                val (week, month, day) = TopBarView.dayText(english, Date())
                val bold = Paint(clock).apply { typeface = Typeface.create(Ui.regular, Typeface.BOLD) }
                bold.textSize = h * 0.2f
                val gray = Paint(bold).apply { color = monthGray }
                val big = Paint(bold).apply { textSize = h * 0.86f }
                val topCap = capOf(bold)
                val numCap = capOf(big)
                val gap = h * 0.18f
                val y0 = (height - (topCap + gap + numCap)) / 2
                val space = bold.textSize * 0.25f
                val tw = bold.measureText(week) + space + gray.measureText(month)
                var x = (width - tw) / 2 + bold.measureText(week)
                canvas.drawText(week, x, y0 + topCap, bold)
                x += space + gray.measureText(month)
                canvas.drawText(month, x, y0 + topCap, gray)
                canvas.drawText(day, width / 2f + big.measureText(day) / 2, y0 + topCap + gap + numCap, big)
            }
            HomeWidget.STATUS -> {
                // 상태 줄 그대로: 100% · 와이파이 · 블루투스 · 원문자(칸 폭에 맞춰 가운데)
                val p = Paint(clock).apply { textAlign = Paint.Align.LEFT; textSize = h * 0.26f }
                val icon = p.textSize * 1.2f
                val dot = p.textSize * 0.1f
                val sep = p.textSize * 0.32f
                val ring = Paint(line).apply { strokeWidth = p.textSize * 0.08f }
                val ringText = Paint(p).apply { textSize = p.textSize * 0.62f; textAlign = Paint.Align.CENTER; typeface = Typeface.create(Ui.regular, Typeface.BOLD) }
                val textW = p.measureText("100%")
                fun total() = textW + 3 * icon + 3 * (2 * sep + 2 * dot)
                val k = minOf(1f, width * 0.9f / total())
                p.textSize *= k; ringText.textSize *= k
                val ic = icon * k; val d = dot * k; val sp = sep * k
                var x = (width - total() * k) / 2
                val mid = height / 2f
                canvas.drawText("100%", x, mid + capOf(p) / 2, p)
                x += p.measureText("100%")
                for (i in 0 until 3) {
                    x += sp; canvas.drawCircle(x + d, mid, d, fill); x += 2 * d + sp
                    if (i < 2) {
                        context.getDrawable(if (i == 0) R.drawable.ic_wifi else R.drawable.ic_bluetooth)?.mutate()?.let { dr ->
                            dr.setTint(ink)
                            dr.setBounds(x.toInt(), (mid - ic / 2).toInt(), (x + ic).toInt(), (mid + ic / 2).toInt())
                            dr.draw(canvas)
                        }
                    } else {
                        val r = ic * 0.45f
                        canvas.drawCircle(x + ic / 2, mid, r, ring)
                        canvas.drawText("15", x + ic / 2, mid + capOf(ringText) / 2, ringText)
                    }
                    x += ic
                }
            }
            else -> {
                // 사진: 틀 안에 산과 해
                canvas.drawRoundRect(l, t, l + w, t + h, r, r, line)
                val path = Path().apply {
                    moveTo(l, t + h * 0.85f)
                    lineTo(l + w * 0.35f, t + h * 0.4f)
                    lineTo(l + w * 0.55f, t + h * 0.65f)
                    lineTo(l + w * 0.7f, t + h * 0.5f)
                    lineTo(l + w, t + h * 0.85f)
                }
                canvas.drawPath(path, line)
                canvas.drawCircle(l + w * 0.78f, t + h * 0.25f, h * 0.1f, line)
            }
        }
    }
}

/**
 * 위젯 배경 색 고르기의 색 칸([WidgetStyle.SWATCHES], 한 줄에 6칸). 고른 색은 굵은 검정 테두리, 누르면 [onPick].
 * 칸 사이 8dp, 칸은 폭에 맞추되 56dp 까지.
 */
class SwatchGrid(context: Context, private val selected: Int?, private val onPick: (Int) -> Unit) : View(context) {
    private val cols = 6
    private val rows = (WidgetStyle.SWATCHES.size + cols - 1) / cols
    private val gap = context.dpf(8)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Ui.LIGHT_GRAY; strokeWidth = context.dpf(1) }
    private val mark = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Ui.BLACK; strokeWidth = context.dpf(3) }
    private fun cell(w: Int) = minOf((w - gap * (cols - 1)) / cols, context.dpf(56))

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        setMeasuredDimension(w, Math.round(cell(w) * rows + gap * (rows + 1)))
    }

    private fun at(i: Int): RectF {
        val s = cell(width)
        val x0 = (width - (s * cols + gap * (cols - 1))) / 2
        val x = x0 + (i % cols) * (s + gap)
        val y = gap + (i / cols) * (s + gap)
        return RectF(x, y, x + s, y + s)
    }

    override fun onDraw(canvas: Canvas) {
        WidgetStyle.SWATCHES.forEachIndexed { i, c ->
            val r = at(i)
            val rad = context.dpf(6)
            canvas.drawRoundRect(r, rad, rad, fill.apply { color = c })
            canvas.drawRoundRect(r, rad, rad, if (c == selected) mark else edge)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (ev.action == MotionEvent.ACTION_UP) {
            WidgetStyle.SWATCHES.indices.firstOrNull { at(it).contains(ev.x, ev.y) }?.let { onPick(WidgetStyle.SWATCHES[it]) }
        }
        return true
    }
}

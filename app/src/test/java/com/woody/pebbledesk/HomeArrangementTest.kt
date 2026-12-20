package com.woody.pebbledesk

import com.woody.pebbledesk.HomeWidget.ALSO
import com.woody.pebbledesk.HomeWidget.FAV
import com.woody.pebbledesk.HomeWidget.MAIN
import com.woody.pebbledesk.HomeWidget.STREAK
import com.woody.pebbledesk.HomeWidget.GRASS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test
import java.time.LocalDate

/** `직접` 의 위젯 자리 저장·옮기기·크기·자리 바꾸기·넣기와 통계 위젯의 날 셈 */
class HomeArrangementTest {
    @Test fun `최근 7일은 오래된 날부터 오늘까지`() {
        val wed = LocalDate.of(2026, 12, 16)
        val days: ReadingDays = (0..10L).associate { wed.minusDays(it) to mapOf(ReadKey("p") to (it + 1) * 60_000) }
        assertEquals(listOf(7L, 6L, 5L, 4L, 3L, 2L, 1L).map { it * 60_000 }, StatWidget.last7(days, wed))
    }



    private val W = 500
    private val H = 700
    private val start = mapOf(
        MAIN to WidgetFrame(20, 0, 460, 200),
        STREAK to WidgetFrame(20, 210, 220, 100),
        GRASS to WidgetFrame(250, 210, 230, 100),
    )

    @Test fun `자리 저장 글자를 읽고 쓴다, 모르는 위젯·틀린 값은 버린다`() {
        assertEquals("main:20,0,460,200;streak:20,210,220,100;grass:250,210,230,100", WidgetFrames.format(start))
        assertEquals(start, WidgetFrames.parse(WidgetFrames.format(start)))
        assertEquals(null, WidgetFrames.parse(null))
        assertEquals(mapOf(FAV to WidgetFrame(0, 0, 10, 10)), WidgetFrames.parse("nope:1,2,3,4;main:1,2,0,4;fav:0,0,10,10;also:x"))
        // 없앤 이번 주 위젯(`week`, 1.9.6 개발 중)의 자리는 버린다
        assertEquals(mapOf(FAV to WidgetFrame(0, 0, 10, 10)), WidgetFrames.parse("week:1,2,30,40;fav:0,0,10,10"))
    }

    @Test fun `시계 · 상태를 나눈 위젯(시간 · 날짜 · 일력 · 상태)은 여섯 개까지, 일력은 가운데 정렬로 넣는다`() {
        for ((w, key) in listOf(HomeWidget.CLOCK to "clock", HomeWidget.DATE to "date", HomeWidget.DAY to "day", HomeWidget.STATUS to "status")) {
            assertEquals(w, HomeWidget.of(key))
            assertEquals(6, HomeWidget.COPIES[w]?.size)
            assertEquals(w, HomeWidget.of(key + "6")?.base)
            assertEquals(true, HomeWidget.of(key + "3")?.isTopBar)
        }
        assertEquals(mapOf(HomeWidget.DATE2 to WidgetFrame(0, 0, 10, 10)), WidgetFrames.parse("date2:0,0,10,10"))
        // 처음 정렬: 나눈 넷은 가운데, 시계 · 상태는 오른쪽, 자주 쓰는 앱은 왼쪽
        assertEquals(WidgetStyle.ALIGN_CENTER, WidgetStyle().alignOf(HomeWidget.DAY4))
        assertEquals(WidgetStyle.ALIGN_CENTER, WidgetStyle().alignOf(HomeWidget.CLOCK))
        assertEquals(WidgetStyle.ALIGN_RIGHT, WidgetStyle().alignOf(HomeWidget.TOP2))
        assertEquals(WidgetStyle.ALIGN_LEFT, WidgetStyle().alignOf(HomeWidget.FAV))
        // 제목 · 구분선: 제목 줄이 원래 없던 위젯은 처음 꺼짐, 켜면 `t1` 로 저장. 제목이 있던 위젯 · 숫자 통계 이름은 처음 켜짐
        assertEquals(false, WidgetStyle().titleOf(HomeWidget.DAY2))
        assertEquals(false, WidgetStyle(title = true).showLine(HomeWidget.DAY2))
        assertEquals(true, WidgetStyle().showLine(HomeWidget.FAV))
        assertEquals(true, WidgetStyle().titleOf(HomeWidget.NUM))
        assertEquals(true, HomeWidget.CLOCK.boxTitle && !HomeWidget.NUM.boxTitle && !HomeWidget.GRASS.boxTitle)
        assertEquals("day:t1,l1", WidgetStyles.format(mapOf("day" to WidgetStyle(title = true, line = true))))
        assertEquals(WidgetStyle(title = true, line = true), WidgetStyles.parse("day:t1,l1")["day"])
        assertEquals(TopBarView.PARTS_DAY, HomeWidget.DAY2.topBarParts)
        assertEquals(null, HomeWidget.MAIN.topBarParts)
    }

    @Test fun `10dp 씩 옮기고 빈 곳은 그대로 둔다`() {
        val m = WidgetFrames.move(start, MAIN, 0, 10, W, H)
        // 아래에 통계가 10dp 떨어져 있어 한 번은 가고
        assertEquals(WidgetFrame(20, 10, 460, 200), m[MAIN])
        // 두 번째는 겹쳐서 못 간다
        assertEquals(m, WidgetFrames.move(m, MAIN, 0, 10, W, H))
        assertEquals(WidgetFrame(10, 0, 460, 200), WidgetFrames.move(start, MAIN, -10, 0, W, H)[MAIN])
        // 칸 밖으로는 못 간다
        assertEquals(start, WidgetFrames.move(start, MAIN, 0, -10, W, H))
        assertEquals(WidgetFrame(20, 400, 220, 100), WidgetFrames.move(start, STREAK, 0, 190, W, H)[STREAK])
    }

    @Test fun `끌어 놓은 자리가 비었으면 다른 위젯을 건너뛰어도 간다, 겹치면 막히기 전까지`() {
        assertEquals(WidgetFrame(20, 400, 460, 200), WidgetFrames.moveTo(start, MAIN, 0, 400, W, H)[MAIN])
        assertEquals(WidgetFrame(20, 10, 460, 200), WidgetFrames.moveTo(start, MAIN, 0, 100, W, H)[MAIN])
    }

    @Test fun `크기는 최소 밑으로, 다른 위젯·칸 밖으로 가지 않는다`() {
        assertEquals(WidgetFrame(20, 0, 460, 210), WidgetFrames.resize(start, MAIN, 0, 30, 100, 100, W, H)[MAIN])
        assertEquals(WidgetFrame(20, 0, 480, 200), WidgetFrames.resize(start, MAIN, 50, 0, 100, 100, W, H)[MAIN])
        assertEquals(WidgetFrame(20, 0, 460, 150), WidgetFrames.resize(start, MAIN, 0, -100, 100, 150, W, H)[MAIN])
        assertEquals(WidgetFrame(20, 210, 230, 100), WidgetFrames.resize(start, STREAK, 30, 0, 100, 100, W, H)[STREAK])
    }

    @Test fun `자리 바꾸기 - 크기 그대로 되면 그것, 아니면 줄째, 그다음 자리째, 최소가 안 되면 그대로`() {
        val min = { _: HomeWidget -> 100 to 50 }
        val sw = WidgetFrames.swap(start, STREAK, GRASS, W, H, min)
        assertEquals(WidgetFrame(250, 210, 220, 100), sw[STREAK])
        assertEquals(WidgetFrame(20, 210, 230, 100), sw[GRASS])
        // 맨 앞 책 ↔ 최근 7일: 최근 7일 · 독서 달력 줄이 위로, 맨 앞 책이 아래로(크기 그대로)
        val rows = WidgetFrames.swap(start, MAIN, STREAK, W, H, min)
        assertEquals(WidgetFrame(20, 0, 220, 100), rows[STREAK])
        assertEquals(WidgetFrame(250, 0, 230, 100), rows[GRASS])
        assertEquals(WidgetFrame(20, 110, 460, 200), rows[MAIN])
        // 옆 위젯이 두 줄에 걸치면 줄째 바꿀 수 없고, 순서만 바꾸면 옆 위젯과 겹치면 자리째(크기까지)
        val tall = mapOf(
            MAIN to WidgetFrame(20, 0, 300, 200), STREAK to WidgetFrame(20, 210, 150, 100),
            ALSO to WidgetFrame(180, 210, 140, 100), GRASS to WidgetFrame(330, 0, 150, 310),
        )
        val big = WidgetFrames.swap(tall, MAIN, STREAK, W, H, min)
        assertEquals(tall[STREAK], big[MAIN])
        assertEquals(tall[MAIN], big[STREAK])
        assertEquals(tall, WidgetFrames.swap(tall, MAIN, STREAK, W, H) { w -> if (w == MAIN) 300 to 150 else 100 to 50 })
    }

    @Test fun `+ 위젯은 다른 위젯과 10dp 떨어진 가장 넓은 빈 곳을 채운다, 50dp 보다 좁으면 null`() {
        // 칸 571 × 717, 여백 20: 위에 전체 폭(0..200), 아래 왼쪽 반(300..717). 가장 넓은 빈 곳은 오른쪽 아래(왼쪽 위젯 옆 ~ 위 위젯 아래)
        val frames = mapOf(MAIN to WidgetFrame(20, 0, 531, 200), FAV to WidgetFrame(20, 300, 250, 417))
        assertEquals(WidgetFrame(280, 210, 270, 500), WidgetFrames.largestEmpty(frames, 20, 571, 717))
        assertEquals(null, WidgetFrames.largestEmpty(mapOf(MAIN to WidgetFrame(20, 0, 531, 677)), 20, 571, 717))
        assertEquals(WidgetFrame(20, 0, 530, 710), WidgetFrames.largestEmpty(emptyMap(), 20, 571, 717))
    }

    @Test fun `틈이 10dp 단위가 아니어도 마지막은 이웃 위젯·칸 끝에 딱 붙는다`() {
        val odd = start + (MAIN to WidgetFrame(20, 0, 460, 202)) + (FAV to WidgetFrame(20, 314, 460, 381))
        // 맨 앞 책 아래 틈 8dp: 높이 +10 은 +8 까지
        assertEquals(WidgetFrame(20, 0, 460, 210), WidgetFrames.resize(odd, MAIN, 0, 10, 100, 100, W, H)[MAIN])
        // 자주 쓰는 앱 위 틈 4dp, 아래 칸 끝까지 5dp
        assertEquals(WidgetFrame(20, 310, 460, 381), WidgetFrames.move(odd, FAV, 0, -10, W, H)[FAV])
        assertEquals(WidgetFrame(20, 319, 460, 381), WidgetFrames.move(odd, FAV, 0, 10, W, H)[FAV])
        assertEquals(WidgetFrame(20, 314, 460, 386), WidgetFrames.resize(odd, FAV, 0, 10, 100, 100, W, H)[FAV])
        // 붙은 뒤에는 더 가지 않는다
        val flush = WidgetFrames.resize(odd, MAIN, 0, 10, 100, 100, W, H)
        assertEquals(flush, WidgetFrames.resize(flush, MAIN, 0, 10, 100, 100, W, H))
    }

    @Test fun `10dp 씩 옮기다 옆 위젯의 끝이 5dp 안이면 거기에 맞춘다`() {
        // 2026-12-18 사용자 배치: 세로 최근 7일 아래 끝 600, 옆 함께 읽는 책 아래 끝 605
        val f = mapOf(
            HomeWidget.GRASS to WidgetFrame(20, 190, 530, 140), STREAK to WidgetFrame(20, 340, 60, 260),
            ALSO to WidgetFrame(90, 339, 461, 266), FAV to WidgetFrame(20, 615, 531, 105),
        )
        assertEquals(WidgetFrame(20, 340, 60, 265), WidgetFrames.resizeEdge(f, STREAK, WidgetFrames.BOTTOM, 10, 50, 50, 571, 720)[STREAK])
        assertEquals(WidgetFrame(90, 339, 461, 261), WidgetFrames.resizeEdge(f, ALSO, WidgetFrames.BOTTOM, -10, 50, 50, 571, 720)[ALSO])
        // 맞출 끝이 5dp 보다 멀면 10dp 그대로
        assertEquals(WidgetFrame(20, 340, 60, 250), WidgetFrames.resizeEdge(f, STREAK, WidgetFrames.BOTTOM, -10, 50, 50, 571, 720)[STREAK])
        // 옮기기는 막히면 맞출 줄보다 이웃에 붙는 것이 먼저: 최근 7일을 위로 10 이면 독서 달력에 딱 붙는다
        assertEquals(WidgetFrame(20, 330, 60, 260), WidgetFrames.move(f, STREAK, 0, -10, 571, 720)[STREAK])
        // 두 변 중 줄에 더 가까이 닿는 쪽으로: 함께 읽는 책을 위로 10 이면 위 끝이 독서 달력 아래 끝(330, 1dp 차이)에 맞는다(아래 끝 600 은 5dp 차이)
        assertEquals(WidgetFrame(90, 330, 461, 266), WidgetFrames.move(f, ALSO, 0, -10, 571, 720)[ALSO])
    }

    @Test fun `왼쪽·위 변을 옮기면 자리와 크기가 함께, 맞은편 변은 그대로`() {
        // 왼쪽으로 30 넓히려 해도 칸 끝까지 20 만
        assertEquals(WidgetFrame(0, 0, 480, 200), WidgetFrames.resizeEdge(start, MAIN, WidgetFrames.LEFT, -30, 100, 100, W, H)[MAIN])
        // 오른쪽으로 옮기면 좁아지고 최소에서 멈춘다
        assertEquals(WidgetFrame(380, 0, 100, 200), WidgetFrames.resizeEdge(start, MAIN, WidgetFrames.LEFT, 500, 100, 100, W, H)[MAIN])
        // 연속 읽기 위 변: 위로는 맨 앞 책까지 10, 아래로는 최소 50 까지
        assertEquals(WidgetFrame(20, 200, 220, 110), WidgetFrames.resizeEdge(start, STREAK, WidgetFrames.TOP, -20, 100, 50, W, H)[STREAK])
        assertEquals(WidgetFrame(20, 260, 220, 50), WidgetFrames.resizeEdge(start, STREAK, WidgetFrames.TOP, 90, 100, 50, W, H)[STREAK])
        assertEquals(-10..50, WidgetFrames.edgeRange(start, STREAK, WidgetFrames.TOP, 100, 50, W, H))
    }

    @Test fun `칸이 줄면 안으로 밀어 넣는다`() {
        assertEquals(WidgetFrame(20, 500, 460, 200), WidgetFrames.fit(WidgetFrame(20, 600, 460, 200), W, H))
        assertEquals(WidgetFrame(0, 0, 500, 700), WidgetFrames.fit(WidgetFrame(30, 30, 900, 900), W, H))
    }

    @Test fun `꾸미기 저장 글자 - 내부 여백·배경 사진·연하게·표지 그림자도 읽고 쓴다, 처음 값은 적지 않는다`() {
        val st = WidgetStyle(border = true, radius = 8, fill = 0xFF3E7CB8.toInt(), fillOpacity = 60, image = true, fade = 50, shadow = false).withPad(20)
        val text = WidgetStyles.format(mapOf("grass" to st, "main" to WidgetStyle()))
        assertEquals("grass:b,r8,g3E7CB8,o60,p20,i,w50,s0", text)
        assertEquals(mapOf("grass" to st), WidgetStyles.parse(text))
        // 여백이 변마다 다르면 변마다(0 인 변은 적지 않는다)
        val sides = WidgetStyle(padTop = 10, padBottom = 30)
        assertEquals("fav:pt10,pb30", WidgetStyles.format(mapOf("fav" to sides)))
        assertEquals(sides, WidgetStyles.parse("fav:pt10,pb30")["fav"])
        // 자주 쓰는 앱 위젯의 아이콘 크기(예전 줄 수 a2 는 버린다)
        val fav = WidgetStyle(icon = 48, mark = WidgetStyle.MARK_RING, title = false, line = true)
        assertEquals("fav:t0,l1,n48,k2", WidgetStyles.format(mapOf("fav" to fav)))
        assertEquals(fav, WidgetStyles.parse("fav:t0,l1,a2,n48,k2")["fav"])
        // 앞 시험판의 배경 색 번호(옅은 회색 · 회색)는 그 색으로 읽힌다
        assertEquals(WidgetStyle(radius = 16, fill = 0xFFF2F2F2.toInt()), WidgetStyles.parse("also:r16,f1")["also"])
        assertEquals(0xFFE0E0E0.toInt(), WidgetStyles.parse("also:f2")["also"]?.fill)
        // 틀린 색 글자는 버린다
        assertEquals(WidgetStyle(), WidgetStyles.parse("also:gXYZ123")["also"])
        // 달력의 한 주 시작: 정하지 않으면 저장하지 않고(설정 › 독서 › 한 주 시작), 1 ~ 7 밖은 버린다
        val sunday = WidgetStyle(weekStart = java.time.DayOfWeek.SUNDAY)
        assertEquals("cal:d7", WidgetStyles.format(mapOf("cal" to sunday)))
        assertEquals(sunday, WidgetStyles.parse("cal:d7")["cal"])
        assertEquals(WidgetStyle(), WidgetStyles.parse("cal:d9")["cal"])
        // 문구: 저장 구분자(; : ,)·줄 바꿈·이모지가 든 글도 그대로 돌아오고, 다른 위젯 값을 깨지 않는다
        val quote = WidgetStyle(text = "책; 읽기: 하루, 한 쪽\n— 나 📚", textScale = 120, align = WidgetStyle.ALIGN_LEFT, border = true,
            textColor = 0xFFFFFFFF.toInt(), note = "— 나에게, 2026", noteScale = 80, noteColor = 0xFFAAAAAA.toInt(), stat = 7)
        val both = WidgetStyles.parse(WidgetStyles.format(mapOf("quote" to quote, "cal" to sunday)))
        assertEquals(quote, both["quote"])
        assertEquals(sunday, both["cal"])
        // 망가진 글 값은 버린다
        assertEquals(WidgetStyle(), WidgetStyles.parse("quote:q%%%")["quote"])
    }

    @Test fun `배경 색 - 회색 진하기와 16진수`() {
        assertEquals(0xFFFFFFFF.toInt(), WidgetStyle.gray(0))
        assertEquals(0xFF000000.toInt(), WidgetStyle.gray(100))
        assertEquals(0xFFCCCCCC.toInt(), WidgetStyle.gray(20))
        for (p in 0..100 step WidgetStyle.GRAY_STEP) assertEquals(p, WidgetStyle.grayPct(WidgetStyle.gray(p)))
        assertEquals(5, WidgetStyle.grayPct(0xFFF2F2F2.toInt()))
        assertEquals(0xFF3E7CB8.toInt(), WidgetStyle.parseHex("#3e7cb8"))
        assertEquals(0xFF3E7CB8.toInt(), WidgetStyle.parseHex(" 3E7CB8 "))
        assertEquals(null, WidgetStyle.parseHex("#3E7CB"))
        assertEquals(null, WidgetStyle.parseHex("#GGGGGG"))
        assertEquals("3E7CB8", WidgetStyle.hex(0xFF3E7CB8.toInt()))
        assertEquals(24, WidgetStyle.SWATCHES.size)
    }

    @Test
    fun emptyAtFillsTheTappedHole() {
        // 칸 571 × 717, 여백 20: 위에 전체 폭 위젯(0..200), 아래 왼쪽 반 위젯(300..717). 오른쪽 아래가 빈 곳
        val frames = mapOf(
            HomeWidget.MAIN to WidgetFrame(20, 0, 531, 200),
            HomeWidget.FAV to WidgetFrame(20, 300, 250, 417),
        )
        // 오른쪽 아래를 누르면: 위 위젯 아래 10dp 부터 칸 끝까지, 왼쪽 위젯 오른쪽 10dp 부터 오른쪽 여백까지
        assertEquals(WidgetFrame(280, 210, 270, 500), WidgetFrames.emptyAt(frames, 400, 600, 20, 571, 717))
        // 위젯 사이 틈(위젯에서 10dp 안)이나 위젯 위·여백은 null
        assertEquals(null, WidgetFrames.emptyAt(frames, 400, 205, 20, 571, 717))
        assertEquals(null, WidgetFrames.emptyAt(frames, 100, 100, 20, 571, 717))
        assertEquals(null, WidgetFrames.emptyAt(frames, 5, 600, 20, 571, 717))
        // 가장 작은 크기보다 좁은 빈 곳(30dp)은 null
        val tight = mapOf(HomeWidget.MAIN to WidgetFrame(20, 0, 531, 677))
        assertEquals(null, WidgetFrames.emptyAt(tight, 300, 700, 20, 571, 717))
    }

    @Test
    fun swapStackedKeepsSizes() {
        // 위: 반 폭 낮은 위젯, 아래: 전체 폭 높은 위젯 → 크기 그대로 순서만 바뀐다
        val frames = mapOf(
            HomeWidget.STREAK to WidgetFrame(0, 100, 260, 100),
            HomeWidget.ALSO to WidgetFrame(0, 210, 530, 130),
        )
        val out = WidgetFrames.swap(frames, HomeWidget.STREAK, HomeWidget.ALSO, 530, 600) { 530 to 130 }
        assertEquals(WidgetFrame(0, 100, 530, 130), out[HomeWidget.ALSO])
        assertEquals(WidgetFrame(0, 240, 260, 100), out[HomeWidget.STREAK])
    }

    // 페블에서 쓰던 배치(1dp 함께 읽는 책을 뺀 것): 반 폭 사진 · 독서 달력 한 줄, 그 아래 최근 7일, 맨 아래 자주 쓰는 앱
    private val pebble = mapOf(
        HomeWidget.TOP to WidgetFrame(20, 0, 531, 90),
        HomeWidget.MAIN to WidgetFrame(20, 90, 531, 203),
        HomeWidget.PHOTO to WidgetFrame(20, 300, 271, 160),
        HomeWidget.GRASS to WidgetFrame(300, 300, 250, 160),
        HomeWidget.STREAK to WidgetFrame(20, 471, 531, 79),
        HomeWidget.FAV to WidgetFrame(20, 592, 531, 125),
    )

    @Test
    fun fitBoardShrinksWithoutOverlap() {
        val min = { _: HomeWidget -> 60 }
        // 칸이 그대로면 그대로
        assertEquals(pebble, WidgetFrames.fitBoard(pebble, 571, 717, min))
        // 24dp 낮아지면(기기 상단 바): 넓은 빈 곳(최근 7일 위 11dp → 10dp)부터, 그다음 큰 위젯 높이를 줄인다
        for (bh in listOf(693, 600, 520)) {
            val out = WidgetFrames.fitBoard(pebble, 571, bh, min)
            assertTrue(out.values.all { it.bottom <= bh })
            for ((a, fa) in out) for ((b, fb) in out) if (a != b) assertFalse("$a $b", fa.overlaps(fb))
            assertEquals(pebble.keys, out.keys)
            // 위아래 순서·폭은 그대로
            assertTrue(out.getValue(HomeWidget.MAIN).bottom <= out.getValue(HomeWidget.PHOTO).y)
            assertTrue(out.getValue(HomeWidget.STREAK).bottom <= out.getValue(HomeWidget.FAV).y)
            for (w in pebble.keys) assertEquals(pebble.getValue(w).w, out.getValue(w).w)
        }
        val b693 = WidgetFrames.fitBoard(pebble, 571, 693, min)
        assertEquals(693, b693.getValue(HomeWidget.FAV).bottom)
        // 최소 높이보다 줄이지 않는다
        val tight = WidgetFrames.fitBoard(pebble, 571, 520, min)
        assertTrue(tight.values.all { it.h >= 60 })
    }

    @Test
    fun fitBoardTooSmallOverlapsAndIsNotSaved() {
        val min = { _: HomeWidget -> 60 }
        assertFalse(WidgetFrames.overlapping(pebble))
        assertFalse(WidgetFrames.overlapping(WidgetFrames.fitBoard(pebble, 571, 600, min)))
        // 최소 높이(60 × 5줄 + 빈 곳)로도 들지 않는 칸: 칸 안에 밀어 넣어 겹친다 → 저장하지 않는 자리
        val out = WidgetFrames.fitBoard(pebble, 571, 250, min)
        assertTrue(out.values.all { it.bottom <= 250 && it.h >= 60 })
        assertTrue(WidgetFrames.overlapping(out))
        // 이미 겹쳐 저장된 자리(1.9.6 이후 시험판)는 그대로 겹친다
        val broken = pebble + (HomeWidget.FAV to WidgetFrame(20, 377, 531, 125))
        assertTrue(WidgetFrames.overlapping(WidgetFrames.fitBoard(broken, 571, 717, min)))
    }

    @Test
    fun arrowDownSwapsRows() {
        // 사진을 아래로: 사진 · 독서 달력 줄과 최근 7일 줄이 크기 그대로 순서만 바뀐다
        // 틈이 있으면 먼저 옮기고(11dp → 10 · 1), 붙으면 줄을 바꾼다
        var out = pebble
        repeat(3) { out = WidgetFrames.step(out, HomeWidget.PHOTO, 0, 10, 571, 717) { 100 to 60 } }
        assertEquals(WidgetFrame(20, 300, 531, 79), out[HomeWidget.STREAK])
        assertEquals(WidgetFrame(20, 390, 271, 160), out[HomeWidget.PHOTO])
        assertEquals(WidgetFrame(300, 379, 250, 160), out[HomeWidget.GRASS])
        assertEquals(pebble[HomeWidget.FAV], out[HomeWidget.FAV])
    }

    @Test
    fun arrowBlockedByTwoSwapsRows() {
        // 사진 아래에 반 폭 위젯 둘이 붙어 있으면 줄째 바꾼다
        val two = pebble - HomeWidget.STREAK + (HomeWidget.STREAK to WidgetFrame(20, 460, 260, 79)) + (HomeWidget.ALSO to WidgetFrame(290, 460, 261, 79))
        val out = WidgetFrames.step(two, HomeWidget.PHOTO, 0, 10, 571, 717) { 100 to 60 }
        assertEquals(WidgetFrame(20, 300, 260, 79), out[HomeWidget.STREAK])
        assertEquals(WidgetFrame(290, 300, 261, 79), out[HomeWidget.ALSO])
        assertEquals(WidgetFrame(20, 379, 271, 160), out[HomeWidget.PHOTO])
    }

    @Test
    fun swapRowsWithWidgetBetween() {
        // 자주 쓰는 앱 ↔ 사진(사이에 최근 7일): 줄째 바뀌고 되돌리면 처음과 같다
        val out = WidgetFrames.swap(pebble, HomeWidget.FAV, HomeWidget.PHOTO, 571, 717) { 400 to 60 }
        assertEquals(WidgetFrame(20, 300, 531, 125), out[HomeWidget.FAV])
        assertEquals(WidgetFrame(20, 436, 531, 79), out[HomeWidget.STREAK])
        assertEquals(WidgetFrame(20, 557, 271, 160), out[HomeWidget.PHOTO])
        assertEquals(WidgetFrame(300, 557, 250, 160), out[HomeWidget.GRASS])
        assertEquals(pebble, WidgetFrames.swap(out, HomeWidget.PHOTO, HomeWidget.FAV, 571, 717) { 400 to 60 })
    }

    @Test
    fun arrowIntoNeighbourSwaps() {
        val frames = mapOf(
            HomeWidget.STREAK to WidgetFrame(0, 100, 260, 100),
            HomeWidget.ALSO to WidgetFrame(0, 200, 530, 130),
        )
        // (붙을 때까지는 그냥 옮긴다) 아래가 막혀 있으면 아래 위젯과 바꾼다, 위가 칸 끝이 아닌 빈 곳이면 그냥 옮긴다
        val down = WidgetFrames.step(frames, HomeWidget.STREAK, 0, 10, 530, 600) { 0 to 0 }
        assertEquals(WidgetFrame(0, 230, 260, 100), down[HomeWidget.STREAK])
        assertEquals(WidgetFrame(0, 100, 530, 130), down[HomeWidget.ALSO])
        assertEquals(WidgetFrame(0, 90, 260, 100), WidgetFrames.step(frames, HomeWidget.STREAK, 0, -10, 530, 600) { 0 to 0 }[HomeWidget.STREAK])
    }

    @Test
    fun topWidgetToken() {
        val st = WidgetStyle(clockScale = 150, align = WidgetStyle.ALIGN_LEFT, statusScale = 80)
        assertEquals("top:zc150,za0,zs80", WidgetStyles.format(mapOf("top" to st)))
        assertEquals(st, WidgetStyles.parse("top:zc150,za0,zs80")["top"])
        // 기본(100%, 정렬 안 고름)은 적지 않고, 범위 밖은 줄인다
        assertEquals("", WidgetStyles.format(mapOf("top" to WidgetStyle())))
        assertEquals(WidgetStyle(clockScale = WidgetStyle.SCALE_MAX, align = WidgetStyle.ALIGN_RIGHT), WidgetStyles.parse("top:zc900,za7")["top"])
        // 2026-12-20 전 값: 상태 줄 정렬 zb 는 버리고(시계와 함께), 문구 정렬 zr 은 정렬로
        assertEquals(WidgetStyle(align = WidgetStyle.ALIGN_LEFT), WidgetStyles.parse("top:za0,zb1")["top"])
        assertEquals(WidgetStyle(), WidgetStyles.parse("top:zb0")["top"])
        assertEquals(WidgetStyle(align = WidgetStyle.ALIGN_RIGHT), WidgetStyles.parse("quote:zr2")["quote"])
    }

    @Test
    fun photoFocusToken() {
        val st = WidgetStyle(image = true, focus = PhotoFocus(250, 700, 150))
        assertEquals("grass:i,c250.700.150", WidgetStyles.format(mapOf("grass" to st)))
        assertEquals(st, WidgetStyles.parse("grass:i,c250.700.150")["grass"])
        // 가운데 그대로면 적지 않고, 범위를 넘는 값은 줄인다
        assertEquals("grass:i", WidgetStyles.format(mapOf("grass" to WidgetStyle(image = true))))
        assertEquals(PhotoFocus(1000, 0, PhotoFocus.ZOOM_MAX), PhotoFocus.parse("2000.-5.900"))
    }
}

/** 보일 자리 자르기([PhotoFocus.crop]): Rect 를 쓰므로 Robolectric */
@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class PhotoFocusTest {
    @Test
    fun photoFocusCrop() {
        // 틀이 폭을 꽉 채우는 비율(소수 오차로 범위가 뒤집히던 값): 터지지 않고 사진 안
        assertEquals(android.graphics.Rect(0, 0, 729, 220), PhotoFocus(500, 0).crop(729, 972, 531, 160))
        // 가운데·확대 200%: 가로로 긴 사진에서 정사각 틀은 높이의 절반, 오른쪽 끝으로 밀면 사진 끝에 붙는다
        assertEquals(android.graphics.Rect(150, 50, 250, 150), PhotoFocus().copy(zoom = 200).crop(400, 200, 10, 10))
        assertEquals(android.graphics.Rect(300, 50, 400, 150), PhotoFocus(1000, 500, 200).crop(400, 200, 10, 10))
    }

    @Test fun `같은 위젯 여러 개는 종류가 첫째이고 이름으로 되찾는다`() {
        for ((base, copies) in HomeWidget.COPIES) {
            assertEquals(6, copies.size)
            assertEquals(base, copies.first())
            for (c in copies) {
                assertEquals(base, c.base)
                assertEquals(c, HomeWidget.of(c.key))
                assertEquals(base.label, c.label)
            }
        }
        // 맨 앞 책 · 함께 읽는 책 · 자주 쓰는 앱은 하나뿐
        for (w in listOf(MAIN, ALSO, FAV)) { assertEquals(w, w.base); assertFalse(w in HomeWidget.COPIES) }
        assertEquals(HomeWidget.entries.size, HomeWidget.entries.map { it.key }.toSet().size)
        assertTrue(HomeWidget.STREAK3.hasTitle)
        assertTrue(HomeWidget.PHOTO4.isPhoto)
        // 저장 글자로 오가도 그대로
        val f = mapOf(STREAK to WidgetFrame(0, 0, 100, 100), HomeWidget.STREAK2 to WidgetFrame(0, 110, 100, 100))
        assertEquals(f, WidgetFrames.parse(WidgetFrames.format(f)))
    }
}

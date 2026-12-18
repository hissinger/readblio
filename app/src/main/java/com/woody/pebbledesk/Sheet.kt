package com.woody.pebbledesk

import android.app.Dialog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.GradientDrawable
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Space

/**
 * 아래에서 올라오는 메뉴. 위쪽 굵은 선, 머리(아이콘·이름·설명), 항목들, 맨 아래 오른쪽 `닫기`.
 * 별점·감상 칸([review])이 있으면 항목 대신 별·감상 입력과 맨 아래 `취소` / 할 일 한 줄.
 * 박스 없이 선으로만 나눈다.
 * 가로 화면에서 항목이 있는 메뉴는 두 칸으로 나눈다: 왼쪽에 머리·칸, 오른쪽에 항목과 맨 아래 `닫기`(세로로 쌓으면 화면 높이를 넘는다).
 */
class Sheet(private val context: Context) {
    companion object {
        /** 떠 있는 메뉴와 띄운 화면·그때의 기록 판 번호([Db.changes]) */
        private class Shown(val dialog: Dialog, val owner: Context, val changes: Long)

        private val open = mutableListOf<Shown>()

        /** 닫힌 메뉴와 끝난 화면의 메뉴를 버린다(화면이 끝나면 메뉴는 닫힘 알림 없이 사라지고 isShowing 도 그대로라, 끝난 화면을 붙들지 않게) */
        private fun prune() = open.removeAll { !it.dialog.isShowing || (it.owner as? android.app.Activity)?.isDestroyed == true }

        /**
         * 화면([owner])에 돌아왔을 때(onPostResume, 날이 바뀌어 저장한 뒤): 그 화면에 떠 있던 메뉴 중 띄운 뒤 DB 가 바뀐 것(다른 화면에서 고침·이북 앱에서 편 책 자동 추가 등)을 닫는다
         * (오래된 기록으로 저장하지 않게). 닫힘 동작이 있는 메뉴(전체 기록·회차 메뉴)는 지금 기록으로 다시 뜨고, 별점·감상·입력 메뉴는 닫히기만 한다.
         * 바뀐 것이 없으면(화면만 껐다 켬) 그대로 둔다.
         * 같은 화면 안에서는 기록이 바뀌는 것이 그 메뉴들의 동작뿐이라(자동 추가는 이북 앱이 앞에 있을 때) 돌아올 때만 보면 된다.
         */
        fun dismissStale(owner: Context) {
            prune()
            val mine = open.filter { it.owner === owner }
            if (mine.isEmpty()) return
            val now = Db.changes()
            mine.filter { it.changes != now && it.dialog.isShowing }.forEach { it.dialog.dismiss() }
        }
    }

    private class Item(
        val label: String, val bold: Boolean, val right: String?, val swatch: List<Int>?, val sub: String?, val rightFit: FitText.Fit?,
        val heading: String?, val stay: (() -> String?)?, val steps: Steps?, val action: () -> Unit,
        /** 이름 글꼴(글꼴 목록에서 그 글꼴로 보이기, null 이면 앱 글꼴)과 길게 누르기(누르면 메뉴를 닫고) */
        val face: android.graphics.Typeface? = null, val longClick: (() -> Unit)? = null,
    )

    /**
     * 칸 안 `−  값  +` 단추([stepper]): 지금 값 글자, 그쪽(−1 · +1)으로 갈 수 있는지, 가기.
     * [open] 이 있으면 이름을 누르면 메뉴를 닫고 [open](배경 사진 줄: 사진 고르기·빼기)
     */
    class Steps(val now: () -> String, val can: (Int) -> Boolean, val by: (Int) -> Unit, val open: (() -> Unit)? = null)

    /**
     * 체크 줄([check]): 누르면 [onClick] 하고 메뉴는 그대로(모든 체크 칸을 [on]·[mixed] 로, 오른쪽 글자를 [rightNow] 로 다시 본다).
     * [heading] 이 있으면 줄 위에 작은 회색 소제목(보기 메뉴의 `읽은 책` · `카테고리`), [radio] 면 동그라미(둘 중 하나 고르기).
     */
    private class Check(
        val label: String, val sub: String?, val tag: String?, val right: String?, val on: () -> Boolean, val onClick: () -> Unit,
        val heading: String?, val radio: Boolean, val mixed: () -> Boolean, val rightNow: (() -> String?)?,
    )
    private val checks = mutableListOf<Check>()

    /** 누르지 않는 안내 줄([info]): 체크 줄 아래, 항목 위. 앞에 [heading] 소제목을 둘 수 있다. */
    private class Info(val text: String, val sub: String?, val heading: String?)
    private val infos = mutableListOf<Info>()

    /** 맨 아래 줄 왼쪽 글자와 누르면 할 일(닫고 한다). 없으면 오른쪽 `닫기`만. */
    private var footLeft: Pair<String, () -> Unit>? = null
    /** 맨 아래 줄 오른쪽을 `닫기` 대신 이 글자로, 누르면 닫고 할 일 */
    private var done: Pair<String, () -> Unit>? = null

    private var app: AppEntry? = null
    /** 앱 아이콘 대신 보여 줄 그림(책 표지). 폭 [SHEET_COVER_DP], 2:3 으로 그린다. */
    private var image: Bitmap? = null
    private var title: String = ""
    private var subtitle: CharSequence? = null
    /** 부제의 최대 줄 수(넘으면 끝에 줄임표) */
    private var subtitleLines = 16
    private val items = mutableListOf<Item>()
    /**
     * 글자 입력 줄들(지금 값, 비었을 때 회색 빈칸 글)과 다 쓰면 부를 일(줄마다 다듬은 값). 있으면 머리 아래에 두고 [saveLabel](없으면 `저장`)을
     * 맨 위 항목으로 둔다. 첫 줄은 비우면 저장하지 않고, 나머지 줄은 비워도 된다.
     */
    private var fields: List<Pair<String, String?>> = emptyList()
    private var onFields: ((List<String>) -> Unit)? = null
    private var saveLabel: String? = null
    private val hasInput get() = onFields != null
    private var numeric = false
    /** 입력이 날짜인가(날짜 자판) */
    private var date = false
    /** [textInput]: 여러 줄, 빈 글도 저장 */
    private var multiline = false
    /** [input] 에서 비운 글도 저장(지우기) */
    private var allowEmpty = false
    /** 입력 줄 아래 회색 안내(없으면 두지 않는다) */
    private var inputHint: String? = null
    /** 저장 전에 확인한다: 틀렸으면 알릴 글(안내 자리에 굵게, 저장하지 않고 메뉴를 둔다), 맞으면 null */
    private var validate: ((String) -> String?)? = null
    /** 아래 `닫기` 줄을 두는가. 확인 창은 `취소`를 항목으로 두고 닫기를 뺀다. */
    private var closeRow = true

    fun noClose() = apply { closeRow = false }

    /**
     * 체크·항목 줄을 두 칸씩 나란히(위젯 메뉴). 항목은 이름 왼쪽, 지금 값([Item.right])은 같은 줄 오른쪽 끝에 회색으로.
     * 줄이 많아 머리·소제목·줄 높이를 모두 좁게 잡는다([COMPACT_ROW_DP], 위젯 기본 설정이 한 화면에 들게, 2026-12-18 사용자 결정)
     */
    private var twoColumns = false
    fun columns() = apply { twoColumns = true }

    /** 닫기 줄 없이, 뒤로 가기·바깥 누르기로도 닫히지 않는다(받는 중 창. 부르는 쪽이 [show] 가 돌려준 창을 닫는다). */
    private var locked = false
    /** 기록이 바뀌어도 닫지 않는다([dismissStale]. 기록을 저장하지 않는 안내 창) */
    private var keep = false

    fun keepOnChange() = apply { keep = true }

    fun locked() = apply { locked = true; closeRow = false }

    /** 아래에 붙이지 않고 화면 가운데에 띄운다(테두리를 두르고 좌우를 띄운다). 놓치면 안 되는 안내(자동 추가가 꺼짐). */
    private var centered = false

    fun centered() = apply { centered = true }

    /** 머리와 항목 사이에 두는 칸(책 상세의 회차별 기록·별점 칸). 칸마다 위에 옅은 선, 화면 폭으로(좌우 여백 안). [onClick] 이 있으면 칸 전체를 누를 수 있다. */
    private class Note(val view: View, val onClick: (() -> Unit)?)
    private val notes = mutableListOf<Note>()

    fun note(view: View, onClick: (() -> Unit)? = null) = apply { notes += Note(view, onClick) }

    /** 페이지 버튼([PageKeys])으로 넘길 메뉴 안의 목록(전체 기록). 없으면 메뉴가 떠 있는 동안 페이지 버튼은 아무것도 넘기지 않는다. */
    private var pages: Paged? = null

    fun pages(rows: Paged) = apply { pages = rows }

    /** 별점·감상 칸(지금 값, 아래 오른쪽 굵은 글자, 누르면 부를 일). 있으면 머리 아래에 두고 맨 아래 `취소` / 할 일 한 줄. */
    private var review: Triple<Review, String, (Review) -> Unit>? = null

    fun review(initial: Review, action: String, onDone: (Review) -> Unit) = apply {
        review = Triple(initial, action, onDone); closeRow = false
    }

    /** 머리 오른쪽 위에 완독 도장(위 끝은 메뉴 위 선에서 잘리고 아래는 기록 칸에 조금 걸친다) */
    private var stamped = false

    fun stamp() = apply { stamped = true }

    /** 머리와 칸들(책 상세의 정보)을 테마 색면([Palette.field]) 바탕에 둬 아래 메뉴(흰색)와 나눈다. 컬러에서만. */
    private var paper: Int? = null

    fun paper() = apply { paper = Palette.current.field }

    fun header(title: String, subtitle: CharSequence? = null, app: AppEntry? = null, image: Bitmap? = null, lines: Int = 16) = apply {
        this.title = title; this.subtitle = subtitle; this.app = app; this.image = image; subtitleLines = lines
    }

    /**
     * 항목 한 줄. [right] 가 있으면 오른쪽에 회색으로(지금 값 `소설 ›`), [rightFit] 이면 그 자리 글자를 남는 폭에 맞춰 정한다([FitText]),
     * [swatch] 가 있으면 글자 앞에 그 색 칸들(색 테마),
     * [sub] 가 있으면 이름 아래 작게 회색 설명(체크 줄의 설명과 같은 크기. 줄은 그대로이고 글자를 키워 넘치면 늘어난다. 책 상세의 숨기기·빼기·지우기 고르기).
     * [heading] 이 있으면 줄 위에 소제목, [stay] 가 있으면 누르면 닫지 않고 [action] 뒤 지금 값을 [stay] 로 다시 쓴다(켬·끔).
     */
    fun item(
        label: String, bold: Boolean = false, right: String? = null, swatch: List<Int>? = null, sub: String? = null,
        rightFit: FitText.Fit? = null, heading: String? = null, stay: (() -> String?)? = null,
        face: android.graphics.Typeface? = null, longClick: (() -> Unit)? = null, action: () -> Unit,
    ) = apply { items += Item(label, bold, right, swatch, sub, rightFit, heading, stay, null, action, face, longClick) }

    /** 두 칸 메뉴의 값 바꾸기 칸: 이름 오른쪽에 `−  값  +`, 누르면 닫지 않고 한 단계씩(끝이면 그쪽 단추를 흐리게) */
    fun stepper(label: String, steps: Steps, heading: String? = null) =
        apply { items += Item(label, false, null, null, null, null, heading, null, steps, {}) }

    /**
     * 체크 줄(왼쪽 체크 칸 · 이름([sub] 는 그 아래 작게, [tag] 는 뒤에 작게) · 오른쪽 회색 [right]). 누르면 [onClick] 하고 닫지 않는다.
     * 한 줄을 누르면 다른 줄의 칸도 바뀔 수 있어(`전체`) 모든 칸을 다시 본다. 맨 아래 [done] 으로 정한다.
     */
    fun check(
        label: String, sub: String? = null, tag: String? = null, right: String? = null, on: () -> Boolean,
        heading: String? = null, radio: Boolean = false, mixed: () -> Boolean = { false }, rightNow: (() -> String?)? = null,
        onClick: () -> Unit,
    ) = apply { checks += Check(label, sub, tag, right, on, onClick, heading, radio, mixed, rightNow) }

    /** 누르지 않는 안내 줄(카테고리가 없을 때 보기 메뉴의 `카테고리가 없습니다.`). 체크 줄 아래에 둔다. */
    fun info(text: String, sub: String? = null, heading: String? = null) = apply { infos += Info(text, sub, heading) }

    /** 맨 아래 줄 왼쪽 글자(`카테고리 관리 ›`): 누르면 닫고 [action] */
    fun footer(label: String, action: () -> Unit) = apply { footLeft = label to action }

    /** 맨 아래 줄 오른쪽을 `닫기` 대신 [label](굵게): 누르면 닫고 [action] */
    fun done(label: String, action: () -> Unit) = apply { done = label to action }

    /**
     * 한 줄 입력(박스 없이 아래 굵은 선). 빈 글자는 저장하지 않는다. [numeric] 이면 숫자 키보드.
     * [check] 가 있으면 저장 전에 본다(틀렸으면 입력 줄 아래에 그 글을 굵게 알리고 저장하지 않는다. 처음에는 빈 줄).
     */
    fun input(initial: String, numeric: Boolean = false, check: ((String) -> String?)? = null, allowEmpty: Boolean = false, onDone: (String) -> Unit) = apply {
        fields = listOf(initial to null); onFields = { onDone(it[0]) }; this.numeric = numeric; this.allowEmpty = allowEmpty
        if (check != null) { validate = check; inputHint = inputHint ?: "" }
    }

    /**
     * 여러 줄 입력([fields]: 줄마다 지금 값·빈칸 글). 첫 줄은 비우면 저장하지 않고 나머지는 비워도 된다. 자판의 다음 키로 아래 줄로,
     * 마지막 줄의 완료 키나 [save] 줄로 저장한다([onDone] 에 줄마다 다듬은 값).
     */
    fun inputs(fields: List<Pair<String, String>>, save: String, onDone: (List<String>) -> Unit) = apply {
        this.fields = fields; onFields = onDone; saveLabel = save
    }

    /** 여러 줄 글 입력(자판의 줄 바꿈 키는 줄 바꿈, 저장은 아래 `저장` 줄). 비워 저장하면 빈 글로 [onDone] */
    fun textInput(initial: String, onDone: (String) -> Unit) = apply {
        fields = listOf(initial to null); onFields = { onDone(it[0]) }; multiline = true
    }

    /** 날짜 한 줄 입력(날짜 자판): 아래에 [hint], 저장 전에 [check](틀렸으면 그 글을 굵게 알리고 저장하지 않는다). */
    fun dateInput(initial: String, hint: String, check: (String) -> String?, onDone: (String) -> Unit) = apply {
        fields = listOf(initial to null); onFields = { onDone(it[0]) }; date = true; inputHint = hint; validate = check
    }

    /** 가로 화면에서 두 칸으로 나누는가: 아래에 붙는 메뉴이고 항목이 있으며 별점·감상·입력 칸이 없을 때(키보드와 함께 쓰는 메뉴는 한 칸) */
    private val split get() = !centered && !headless && review == null && !hasInput && (items.isNotEmpty() || checks.isNotEmpty() || infos.isNotEmpty()) && context.landscape()

    /** 제목이 없는 메뉴(올해 읽은 책의 햄버거): 머리를 두지 않고 바로 항목부터, 가로 화면에서도 한 칸(왼쪽 칸이 비지 않게) */
    private val headless get() = title.isEmpty() && subtitle == null && app == null && image == null && notes.isEmpty()

    /** 두 칸 메뉴의 오른쪽(항목) 칸 폭 */
    private fun menuWidth() = maxOf(context.dp(SPLIT_MENU_DP), (context.resources.displayMetrics.widthPixels * SPLIT_MENU_RATIO).toInt())

    /** 가운데 창 폭: 화면 폭에서 좌우 여백을 뺀 만큼. 가로 화면은 [CENTERED_MAX_DP] 까지(낮은 화면에 글이 덜 접히게, 너무 넓지는 않게) */
    private fun centeredWidth(): Int =
        minOf(context.resources.displayMetrics.widthPixels - context.dp(Ui.MARGIN) * 2, context.dp(CENTERED_MAX_DP))

    /** 머리: 앱 아이콘 또는 표지, 제목·설명, 도장이 있으면 그 자리를 비운다. 두 칸이면 왼쪽 칸이 좁아 도장을 줄인다. */
    private fun head(): LinearLayout {
        val c = context
        val small = split
        val stampDp = if (small) SPLIT_STAMP_DP else STAMP_DP
        val stampEnd = if (small) SPLIT_STAMP_END_DP else STAMP_END_DP
        val head = (if (stamped) StampedRow(c, stampDp, stampEnd, if (small) SPLIT_STAMP_TOP_DP else STAMP_TOP_DP) else c.hbox())
            .apply { if (twoColumns) setPadding(c.dp(Ui.MARGIN), c.dp(16), c.dp(Ui.MARGIN), c.dp(12)) else setPadding(c.dp(Ui.MARGIN), c.dp(22), c.dp(Ui.MARGIN), c.dp(20)) }
        app?.let {
            head.addView(c.picture(AppIcons.icon(c, it, c.dp(45))),
                lp(c.dp(45), c.dp(45)).apply { marginEnd = c.dp(16) })
        }
        image?.let {
            // 표지는 제목 윗변에 맞춘다(글자 줄이 많아도 표지가 내려가지 않게).
            head.addView(c.coverImage(it), lp(c.dp(SHEET_COVER_DP), c.dp(SHEET_COVER_DP) * 3 / 2).apply {
                marginEnd = c.dp(16); gravity = Gravity.TOP; topMargin = c.dp(6)
            })
        }
        val names = c.vbox()
        // 가운데 안내 창은 제목이 곧 알림이라 세 줄까지(글자를 키워도 '…꺼져 있습니다'가, 긴 앱 이름이 든 책 파일 읽기 안내가 잘리지 않게). 아래 메뉴는 한 줄.
        names.addView(c.text(title, 29f, Ui.heavy, lines = if (centered) 3 else 1))
        subtitle?.let { names.addView(c.text(it, 18f, color = Ui.GRAY, lines = subtitleLines), lp(WRAP, WRAP).apply { topMargin = c.dp(7) }) }
        head.addView(names, lp(0, WRAP, 1f).apply {
            if (image != null) gravity = Gravity.TOP
            // 제목이 도장에 덮이지 않게 도장 왼쪽 끝까지 비운다.
            if (stamped) marginEnd = c.dp(stampEnd + stampDp / 2 - Ui.MARGIN)
        })
        return head
    }

    /**
     * 띄웠을 때의 높이(화면 폭에서 실제로 만들어 잰다). 칸을 화면에 들어가는 만큼만 담을 때 쓴다(상세의 감상 줄 수, 전체 기록의 쪽 나누기).
     * 잰 뒤에는 칸의 뷰를 떼어 둔다(띄울 때 다시 붙인다).
     */
    fun height(): Int {
        val screen = context.resources.displayMetrics.widthPixels
        val h = layout(Dialog(context, R.style.Sheet)).heightAt(if (centered) centeredWidth() else screen)
        notes.forEach { (it.view.parent as? ViewGroup)?.removeView(it.view) }
        return h
    }

    /** 줄(항목·체크 줄)이 많아 메뉴가 화면을 넘으면 한 쪽에 이만큼씩([fitRows]). null 이면 다 보인다. */
    private var perPage: Int? = null

    /**
     * 메뉴가 화면(이 화면의 내용 칸) 높이를 넘으면 넘는 만큼 줄을 덜어 쪽으로 나눈다(카테고리가 많은 보기·고르기 메뉴). 넘지 않으면 그대로.
     * 별점·입력이 있는 메뉴는 나누지 않는다. 칸([note])이 있는 메뉴(책 상세)는 부르는 쪽이 칸을 먼저 줄여 맞추고, 그래도 넘치면 줄을 나눈다.
     */
    private fun fitRows(root: View): Boolean {
        // 소제목도 한 줄로 쪽에 들어간다(layout 의 heading). 두 칸이면 소제목 사이 줄들을 두 개씩 한 줄로 센다([columns], layout 과 같은 묶기)
        val seq = ArrayList<Boolean>().apply {
            checks.forEach { if (it.heading != null) add(true); add(false) }
            infos.forEach { if (it.heading != null) add(true); add(false) }
            items.forEach { if (it.heading != null) add(true); add(false) }
        }
        var count = seq.size
        if (twoColumns) {
            count = 0
            var run = 0
            seq.forEach { h -> if (h) { count += (run + 1) / 2 + 1; run = 0 } else run++ }  // 줄 하나뿐인 묶음도 한 줄
            count += (run + 1) / 2
        }
        if (perPage != null || count < 2 || centered || review != null || hasInput) return false
        val avail = (context as? android.app.Activity)?.findViewById<View>(android.R.id.content)?.height?.takeIf { it > 0 }
            ?: context.resources.displayMetrics.heightPixels
        val over = root.heightAt(context.resources.displayMetrics.widthPixels) - avail
        if (over <= 0) return false
        val rowH = context.rowDp(rowDp()) + context.dp(1)
        perPage = (count - (over + rowH - 1) / rowH).coerceAtLeast(1)
        return true
    }

    /** 줄 높이(dp, 줄 간격을 곱하기 전): 두 칸 메뉴는 좁게 */
    private fun rowDp() = if (twoColumns) COMPACT_ROW_DP else Ui.ROW_DP

    /** 닫히면(닫기·뒤로 가기·바깥 누르기, 항목을 눌러 닫힐 때도) 부를 일 */
    private var onDismiss: (() -> Unit)? = null

    fun onDismiss(action: () -> Unit) = apply { onDismiss = action }

    /** 뒤로 가기·바깥 누르기로 닫힐 때만 부를 일(항목·`닫기` 로 닫힐 때는 부르지 않는다. 아래 메뉴에서 앞 메뉴로 돌아가기) */
    private var onBack: (() -> Unit)? = null

    fun onBack(action: () -> Unit) = apply { onBack = action }

    fun show(): Dialog {
        val dialog = Dialog(context, R.style.Sheet)
        // 띄울 내용을 그대로 재어 화면을 넘을 때만 쪽으로 나눠 다시 만든다(따로 한 벌 더 만들어 재면 메뉴마다 만들기가 두 번이었다)
        var root = layout(dialog)
        if (fitRows(root)) {
            notes.forEach { (it.view.parent as? ViewGroup)?.removeView(it.view) }
            root = layout(dialog)
        }
        val shown = Shown(dialog, context, Db.changes())
        prune()
        // 닫지 못하게 한 메뉴(받는 중 진행 막대)와 기록을 저장하지 않는 안내 창은 기록이 바뀌어도 닫지 않는다
        if (!locked && !keep) open += shown
        // 뒤로 가기·바깥 누르기면 닫힌 뒤에 [onBack](닫히는 중에 새 메뉴를 띄우면 함께 닫힌다)
        var cancelled = false
        dialog.setOnCancelListener { cancelled = true }
        dialog.setOnDismissListener { open -= shown; onDismiss?.invoke(); if (cancelled) onBack?.invoke() }
        val withKeyboard = hasInput || review != null
        dialog.setContentView(if (withKeyboard) liftAboveKeyboard(root) else root)
        // 키보드가 메뉴를 가리는 기기를 기록 사진으로 가르려고 입력 메뉴의 키보드·메뉴 자리를 남긴다
        if (withKeyboard) KeyboardLog.watch(root)
        dialog.window?.apply {
            setGravity(if (centered) Gravity.CENTER else Gravity.BOTTOM)
            val width = if (centered) centeredWidth() else ViewGroup.LayoutParams.MATCH_PARENT
            setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
            decorView.setPadding(0, 0, 0, 0)
            // 입력 줄이 있으면 키보드를 띄우고, 메뉴가 키보드 위로 올라오게 한다(시스템이 올리지 않는 기기는 [liftAboveKeyboard]).
            if (hasInput) setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            if (review != null) setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        // 감상을 쓰다 바깥을 잘못 눌러 글이 날아가지 않게(뒤로 가기·`취소`로 닫는다).
        if (review != null) dialog.setCanceledOnTouchOutside(false)
        if (locked) dialog.setCancelable(false)
        pages?.let { rows ->
            val keys = PageKeyHandler(context) { rows.turn(it) }
            dialog.setOnKeyListener { _, _, event -> keys.onKey(event) }
        }
        dialog.show()
        return dialog
    }

    /**
     * 키보드와 같이 쓰는 메뉴([root])를 한 겹 감싸, 키보드가 메뉴를 가리면 그만큼 감싼 칸의 아래를 비워 메뉴를 키보드 위로 올린다.
     * 키보드가 뜨면 안드로이드가 창을 올리거나(adjustResize) 줄이는데, 키보드 높이를 창의 보이는 영역에만 넣고 배치에는 넣지 않아
     * 창이 그 자리에 남는 기기가 있다(안드로이드 10 에뮬 Poke3_A10: 입력 칸만 보이게 화면을 조금 밀 뿐. 2026-11-26 Viwoods AiPaper Reader 도 화면이 어두워진 채
     * 키보드만 보였다). 그릴 때마다 보이는 영역의 아래 끝(키보드 위 끝)과 감싼 칸의 아래 끝을 견주어, 시스템이 이미 올린 기기에서는 0 이라 아무것도 하지 않는다.
     * 비운 만큼 창(메뉴 높이)이 위로 자라 메뉴가 올라간다(비운 곳은 키보드 뒤라 보이지 않는다).
     */
    private fun liftAboveKeyboard(root: View): View = FrameLayout(context).apply {
        addView(root, FrameLayout.LayoutParams(MATCH, WRAP))
        val visible = android.graphics.Rect()
        val at = IntArray(2)
        viewTreeObserver.addOnPreDrawListener {
            getWindowVisibleDisplayFrame(visible)
            getLocationOnScreen(at)
            // 화면을 민 만큼(입력 칸을 보이게 하려는 시스템 동작)은 자리에서 빠져 있어, 다음 그림에서 나머지를 더 비운다
            val lift = if (visible.bottom > 0) (at[1] + height - visible.bottom).coerceAtLeast(0) else 0
            if (lift == paddingBottom) true else {
                setPadding(0, 0, 0, lift)
                // 바뀐 자리로 다시 그린다(옛 자리를 한 번 그리지 않게)
                false
            }
        }
    }

    /** 메뉴의 내용(머리·칸·별점 감상·입력·항목·닫기). 누르면 [dialog] 를 닫는다. */
    private fun layout(dialog: Dialog): LinearLayout {
        val c = context
        // 닫고 할 일. 닫히기 전에 두 번 눌려도 한 번만(같은 책을 두 번 다시 읽기·적어 두기 하지 않게).
        fun dismissThen(action: () -> Unit) {
            if (!dialog.isShowing) return
            dialog.dismiss(); action()
        }
        val root = c.vbox()
        if (centered) {
            // 가운데에 뜨면 아래가 가려지지 않는다. 위에 굵은 선 대신 둘레에 테두리.
            root.background = GradientDrawable().apply { setColor(android.graphics.Color.WHITE); setStroke(c.dp(2), Ui.BLACK) }
        } else {
            Crema.reserveHiddenBottom(root)
            root.addView(c.hline(2, inset = false))
        }
        // 머리와 칸들을 한 묶음에 넣는다(정보 바탕을 칠할 때 도장이 넘친 자리까지 같은 바탕이게).
        val info = c.vbox()
        paper?.let { info.setBackgroundColor(it) }
        // 항목과 `닫기`를 넣을 곳: 두 칸이면 오른쪽 칸(옅은 세로 선 뒤), 아니면 머리 아래
        val split = split
        val menu: LinearLayout
        if (split) {
            // 아래 여백을 두고, 오른쪽 칸은 위에도 여백을 둔다(왼쪽은 머리의 위 여백이 있고, 위에 두면 도장이 메뉴 위 선을 덮는다)
            val columns = EqualHeightRow(c).apply { setPadding(0, 0, 0, c.dp(SPLIT_PAD_DP)) }
            root.addView(columns, lp(MATCH, WRAP))
            columns.addView(info, lp(0, WRAP, 1f))
            // 선은 높이 0 으로 재고([EqualHeightRow] 가 칸 높이로 늘린다. WRAP 이면 빈 뷰가 화면 높이를 다 차지한다)
            columns.addView(c.vline(16, heightPx = 0))
            menu = c.vbox().apply { setPadding(0, c.dp(SPLIT_PAD_DP), 0, 0) }
            columns.addView(menu, lp(menuWidth(), WRAP))
            if (stamped) columns.clipChildren = false
        } else {
            root.addView(info, lp(MATCH, WRAP))
            menu = root
        }
        // 도장은 머리 아래로 조금 넘쳐 기록 칸 위에 걸친다(뒤에 그리는 선·글자가 위에 온다).
        if (stamped) { root.clipChildren = false; info.clipChildren = false }

        val head = head()
        if (!headless) info.addView(head)
        notes.forEach { n ->
            info.addView(c.hline(1, Ui.DIVIDER))
            info.addView(FrameLayout(c).apply {
                setPadding(c.dp(Ui.MARGIN), c.dp(NOTE_PAD_TOP_DP), c.dp(Ui.MARGIN), c.dp(NOTE_PAD_BOTTOM_DP))
                addView(n.view)
                n.onClick?.let { action -> setOnClickListener { dismissThen(action) } }
            }, lp(MATCH, WRAP))
        }

        review?.let { (initial, action, onDone) ->
            root.addView(c.hline(1, Ui.DIVIDER))
            val hint = c.text(c.reviewHint(initial.halves), 15f, color = Ui.LIGHT_GRAY).apply { gravity = Gravity.CENTER_HORIZONTAL }
            val stars = StarBar(c, 54, 18).apply {
                halves = initial.halves
                editable = true
                onChange = { hint.text = c.reviewHint(it) }
            }
            root.addView(stars, lp(MATCH, WRAP).apply { topMargin = c.dp(18) })
            root.addView(hint, lp(MATCH, WRAP).apply { topMargin = c.dp(8); bottomMargin = c.dp(14) })
            root.addView(c.hline(1, Ui.DIVIDER))
            val field = EditText(c).apply {
                typeface = Ui.regular
                setText(initial.text)
                setSp(22f)
                setTextColor(Ui.BLACK)
                setHint(R.string.review_text_hint)
                setHintTextColor(Ui.LIGHT_GRAY)
                background = null
                gravity = Gravity.TOP or Gravity.START
                setPadding(0, c.dp(14), 0, c.dp(14))
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                // 가로 화면에서도 전체 화면 입력 창으로 바꾸지 않는다(별점이 가려진다)
                imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI
                minLines = 4
                maxLines = 4
                filters = arrayOf(InputFilter.LengthFilter(2000))
                // 키보드가 올라오면 메뉴가 다 들어가지 않아 머리(표지·제목)를 감춘다.
                setOnFocusChangeListener { _, focused -> if (focused) head.visibility = View.GONE }
            }
            root.addView(field, lp(MATCH, WRAP).apply { marginStart = c.dp(Ui.MARGIN); marginEnd = c.dp(Ui.MARGIN) })
            root.addView(c.hline(2))
            root.addView(c.hbox().apply {
                setPadding(c.dp(Ui.MARGIN), 0, c.dp(Ui.MARGIN), 0)
                addView(c.text(c.getString(R.string.cancel), 24f).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, 0, c.dp(24), 0)
                    setOnClickListener { dialog.dismiss() }
                }, lp(WRAP, MATCH))
                addView(View(c), lp(0, 0, 1f))
                addView(c.text(action, 24f, Ui.bold).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(c.dp(24), 0, 0, 0)
                    setOnClickListener { dismissThen { onDone(Review(stars.halves, field.text.toString())) } }
                }, lp(WRAP, MATCH))
            }, lp(MATCH, c.rowDp(Ui.ROW_DP)))
            // 처음에는 감상 칸에 초점을 주지 않는다(키보드가 바로 뜨지 않게. 별만 고르는 일이 많다).
            root.isFocusableInTouchMode = true
        }

        onFields?.let { onDone ->
            val edits = fields.mapIndexed { i, (initial, placeholder) ->
                EditText(c).apply {
                    typeface = Ui.regular
                    setText(initial)
                    setSelection(text.length)
                    setSp(24f)
                    setTextColor(Ui.BLACK)
                    placeholder?.let { hint = it; setHintTextColor(Ui.LIGHT_GRAY) }
                    background = null
                    setPadding(0, c.dp(8), 0, c.dp(8))
                    if (multiline) {
                        isSingleLine = false
                        minLines = 3
                        maxLines = 6
                        gravity = Gravity.TOP or Gravity.START
                    } else isSingleLine = true
                    inputType = if (multiline) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE else when {
                        date -> InputType.TYPE_CLASS_DATETIME or InputType.TYPE_DATETIME_VARIATION_DATE
                        numeric -> InputType.TYPE_CLASS_NUMBER
                        else -> InputType.TYPE_CLASS_TEXT
                    }
                    // 마지막 줄이 아니면 자판의 다음 키로 아래 줄로(안드로이드가 다음 입력 줄로 옮긴다)
                    imeOptions = (if (multiline) EditorInfo.IME_ACTION_NONE else if (i == fields.lastIndex) EditorInfo.IME_ACTION_DONE else EditorInfo.IME_ACTION_NEXT) or EditorInfo.IME_FLAG_NO_EXTRACT_UI
                }
            }
            val hint = inputHint?.let { c.text(it, 15f, color = Ui.LIGHT_GRAY, lines = 2) }
            val save = {
                val values = edits.map { it.text.toString().trim() }
                // 여러 줄 글·[allowEmpty] 는 비워도 저장한다(글 지우기)
                val error = validate?.invoke(values[0])
                if (error != null) hint?.apply { text = error; typeface = Ui.bold; setTextColor(Ui.BLACK) }
                else if (values[0].isNotEmpty() || multiline || allowEmpty) {
                    // 키보드를 내리고 닫는다(아래 메뉴 위에 떠서 열었을 때 키보드가 남아 그 메뉴의 아래 줄을 가리지 않게).
                    c.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(edits[0].windowToken, 0)
                    dismissThen { onDone(values) }
                }
            }
            edits.last().setOnEditorActionListener { _, action, _ -> if (action == EditorInfo.IME_ACTION_DONE) { save(); true } else false }
            edits.forEach { field ->
                root.addView(field, lp(MATCH, WRAP).apply { marginStart = c.dp(Ui.MARGIN); marginEnd = c.dp(Ui.MARGIN) })
                root.addView(c.hline(2))
            }
            hint?.let { root.addView(it, lp(MATCH, WRAP).apply { marginStart = c.dp(Ui.MARGIN); marginEnd = c.dp(Ui.MARGIN); topMargin = c.dp(8); bottomMargin = c.dp(10) }) }
            root.addView(c.hbox().apply {
                setPadding(c.dp(Ui.MARGIN), 0, c.dp(Ui.MARGIN), 0)
                addView(c.text(saveLabel ?: c.getString(R.string.save), 24f, Ui.bold), lp(MATCH, WRAP))
                setOnClickListener { save() }
            }, lp(MATCH, c.rowDp(Ui.ROW_DP)))
            edits[0].requestFocus()
        }

        // 항목·체크 줄(줄마다 위에 옅은 선). 두 칸이면 첫 줄 위 선은 두지 않는다(메뉴 위 굵은 선 바로 아래라)
        val rows = mutableListOf<View>()
        // [Item.stay] 줄마다 지금 값 다시 쓰기: 한 줄을 누르면 모든 줄을 맞춘다(제목을 끄면 구분선 값도 바뀐다)
        val restay = mutableListOf<() -> Unit>()
        // 줄 높이는 [rowDp] 이고, 이름 아래 설명이 있는 줄은 글자를 키워 넘치면 그만큼 늘어난다(설명이 잘리지 않게)
        fun row(i: Int, content: View) = c.vbox().apply {
            if ((!split && !headless) || i > 0) addView(c.hline(1, Ui.DIVIDER))
            content.minimumHeight = c.rowDp(rowDp())
            addView(content, lp(MATCH, WRAP))
        }.also { rows += it }
        fun ViewGroup.subPadding() = setPadding(0, c.dp(SUB_PAD_DP), 0, c.dp(SUB_PAD_DP))
        // 고르는 줄(체크)이 할 일(항목) 위에: 고른 뒤 아래 항목으로 정한다
        val marks = mutableListOf<Pair<CheckMark, Check>>()
        val rights = mutableListOf<Pair<android.widget.TextView, Check>>()
        // 소제목(보기 메뉴의 `읽은 책` · `카테고리`): 누르지 않는 작은 회색 줄. 쪽을 나눌 때는 한 줄로 센다.
        val headings = mutableSetOf<View>()
        /** 값 바꾸기 칸마다 지금 값·단추 색을 다시 쓰는 일([stepper]) */
        val stepViews = mutableListOf<() -> Unit>()
        /** 한 줄을 바꾸면 메뉴의 모든 값 줄을 맞춘다(켬·끔 줄과 값 바꾸기 칸이 서로의 값을 바꿀 수 있다) */
        fun refreshAll() { restay.forEach { it() }; stepViews.forEach { it() } }
        fun heading(text: String) = c.vbox().apply {
            if ((!split && !headless) || rows.isNotEmpty()) addView(c.hline(1, Ui.DIVIDER))
            addView(c.text(text, 15f, Ui.bold, Ui.GRAY).apply { setPadding(c.dp(Ui.MARGIN), c.dp(if (twoColumns) 9 else 14), c.dp(Ui.MARGIN), c.dp(if (twoColumns) 4 else 8)) })
        }.also { rows += it; headings += it }
        checks.forEach { check ->
            check.heading?.let { heading(it) }
            val mark = CheckMark(c).apply { radio = check.radio; on = check.on(); mixed = check.mixed() }
            marks += mark to check
            row(rows.size, c.hbox().apply {
                setPadding(c.dp(Ui.MARGIN), 0, c.dp(Ui.MARGIN), 0)
                addView(mark, lp(c.dp(CHECK_DP), c.dp(CHECK_DP)).apply { marginEnd = c.dp(16) })
                addView(c.vbox().apply {
                    gravity = Gravity.CENTER_VERTICAL
                    addView(c.hbox().apply {
                        gravity = Gravity.BOTTOM
                        addView(c.text(check.label, 24f))
                        check.tag?.let { addView(c.text(it, 15f, color = Ui.GRAY), lp(WRAP, WRAP).apply { marginStart = c.dp(10); bottomMargin = c.dp(3) }) }
                    })
                    check.sub?.let { addView(c.text(it, 15f, color = Ui.GRAY)); subPadding() }
                }, lp(0, WRAP, 1f))
                (check.rightNow?.invoke() ?: check.right).let { r ->
                    val view = c.text(r.orEmpty(), 21f, color = Ui.GRAY)
                    if (check.rightNow != null) rights += view to check
                    if (r != null || check.rightNow != null) addView(view, lp(WRAP, WRAP).apply { marginStart = c.dp(16) })
                }
                setOnClickListener {
                    check.onClick()
                    // 바뀐 칸·글자만 다시 그린다
                    marks.forEach { (m, ch) ->
                        ch.on().let { v -> if (m.on != v) m.on = v }
                        ch.mixed().let { v -> if (m.mixed != v) m.mixed = v }
                    }
                    rights.forEach { (v, ch) -> ch.rightNow?.invoke().orEmpty().let { t -> if (v.text.toString() != t) v.text = t } }
                }
            })
        }
        infos.forEach { info ->
            info.heading?.let { heading(it) }
            row(rows.size, c.vbox().apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(c.dp(Ui.MARGIN), c.dp(SUB_PAD_DP), c.dp(Ui.MARGIN), c.dp(SUB_PAD_DP))
                addView(c.text(info.text, 21f, color = Ui.GRAY, lines = 3))
                info.sub?.let { addView(c.text(it, 15f, color = Ui.GRAY, lines = 3), lp(WRAP, WRAP).apply { topMargin = c.dp(4) }) }
            })
        }
        items.forEach { item ->
            item.heading?.let { heading(it) }
            val steps = item.steps
            if (steps != null) {
                row(rows.size, c.hbox().apply {
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(c.dp(Ui.MARGIN), 0, c.dp(16), 0)
                    addView(c.text(item.label, 21f).apply { steps.open?.let { open -> setOnClickListener { dismissThen(open) } } }, lp(0, WRAP, 1f))
                    val value = c.text(steps.now(), 18f, color = Ui.GRAY).apply { gravity = Gravity.CENTER }
                    fun button(sign: Int) = c.text(if (sign < 0) "−" else "+", 26f, Ui.bold).apply {
                        gravity = Gravity.CENTER
                        setOnClickListener { if (steps.can(sign)) steps.by(sign); refreshAll() }
                    }
                    val minus = button(-1)
                    val plus = button(1)
                    stepViews += {
                        steps.now().let { if (value.text.toString() != it) value.text = it }
                        minus.setTextColor(if (steps.can(-1)) Ui.BLACK else Ui.LIGHT_GRAY)
                        plus.setTextColor(if (steps.can(1)) Ui.BLACK else Ui.LIGHT_GRAY)
                    }
                    addView(minus, lp(c.dp(STEP_BUTTON_W_DP), c.dp(STEP_BUTTON_DP)))
                    addView(value, lp(c.dp(STEP_VALUE_DP), WRAP))
                    addView(plus, lp(c.dp(STEP_BUTTON_W_DP), c.dp(STEP_BUTTON_DP)))
                })
                stepViews.last()()
                return@forEach
            }
            if (twoColumns) {
                // 이름 왼쪽, 지금 값은 같은 줄 오른쪽 끝(회색)
                row(rows.size, c.hbox().apply {
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(c.dp(Ui.MARGIN), c.dp(SUB_PAD_DP), c.dp(Ui.MARGIN), c.dp(SUB_PAD_DP))
                    addView(c.text(item.label, 21f, if (item.bold) Ui.bold else Ui.regular), lp(0, WRAP, 1f))
                    val value = item.right?.let { c.text(it, 18f, color = Ui.GRAY) }
                    value?.let { addView(it, lp(WRAP, WRAP).apply { marginStart = c.dp(8) }) }
                    // [Item.stay] 면 닫지 않고 할 일 뒤 지금 값 글자만 바꾼다(켬·끔 줄, 메뉴를 다시 열면 화면 전체가 다시 그려진다)
                    item.stay?.let { now -> restay += { now().orEmpty().let { t -> if (value != null && value.text.toString() != t) value.text = t } } }
                    setOnClickListener {
                        if (item.stay == null) dismissThen(item.action)
                        else { item.action(); refreshAll() }
                    }
                })
                return@forEach
            }
            row(rows.size, c.hbox().apply {
                setPadding(c.dp(Ui.MARGIN), 0, c.dp(Ui.MARGIN), 0)
                gravity = Gravity.CENTER_VERTICAL
                item.swatch?.let { colors ->
                    addView(Swatch(c, colors), lp(c.dp(SWATCH_DP) * colors.size, c.dp(SWATCH_DP)).apply { marginEnd = c.dp(18) })
                }
                val name = c.text(item.label, 24f, item.face?.let { f -> if (item.bold) android.graphics.Typeface.create(f, 700, false) else f }
                    ?: if (item.bold) Ui.bold else Ui.regular)
                val label = item.sub?.let { sub -> c.vbox().apply { addView(name); addView(c.text(sub, 15f, color = Ui.GRAY)); subPadding() } } ?: name
                addView(label, if (item.right == null && item.rightFit == null) lp(MATCH, WRAP) else lp(WRAP, WRAP))
                val right = item.rightFit?.let { FitText(c, it).style(21f, color = Ui.GRAY) } ?: item.right?.let { c.text(it, 21f, color = Ui.GRAY) }
                right?.let { addView(it.apply { gravity = Gravity.END }, lp(0, WRAP, 1f).apply { marginStart = c.dp(16) }) }
                // [Item.stay] 면 닫지 않고 오른쪽 글자만 바꾼다(두 칸과 같다)
                item.stay?.let { now -> restay += { now().orEmpty().let { t -> (right as? android.widget.TextView)?.takeIf { it.text.toString() != t }?.text = t } } }
                setOnClickListener {
                    if (item.stay == null) dismissThen(item.action)
                    else { item.action(); refreshAll() }
                }
                item.longClick?.let { long -> setOnLongClickListener { dismissThen(long); true } }
            })
        }
        // 두 칸: 소제목 사이의 줄을 둘씩 나란히(소제목은 한 줄 전체, 높이는 높은 칸에 맞춘다, 칸 사이 옅은 세로 선)
        if (twoColumns) {
            val groups = mutableListOf<MutableList<View>>()
            rows.forEach { v -> if (v in headings || groups.isEmpty() || groups.last().firstOrNull() in headings) groups += mutableListOf(v) else groups.last() += v }
            // 줄이 하나뿐인 묶음(위젯 메뉴의 `기본 설정 ›`)은 한 줄 전체를 쓴다
            val pairs = groups.flatMap { g -> if (g.first() in headings || g.size == 1) listOf(g) else g.chunked(2) }.map { pair ->
                if (pair.first() in headings || pair.size == 1 && groups.any { it.size == 1 && it[0] === pair[0] }) return@map pair.first()
                EqualHeightRow(c).apply {
                    addView(pair[0], lp(0, WRAP, 1f))
                    // 선·빈 칸은 높이 0 으로 두고 줄 높이에 맞춘다(높이를 모르는 빈 뷰는 화면 높이를 다 차지한다)
                    addView(View(c).apply { setBackgroundColor(Ui.DIVIDER) }, lp(c.dp(1), 0))
                    addView(pair.getOrNull(1) ?: Space(c), lp(0, if (pair.size > 1) WRAP else 0, 1f))
                }
            }
            rows.clear()
            rows += pairs
        }
        val per = perPage
        if (per == null || rows.size <= per) rows.forEach { menu.addView(it, lp(MATCH, WRAP)) }
        else {
            // 화면을 넘는 메뉴: 한 쪽에 [per] 줄씩, 머리 오른쪽에 쪽 표시(누르거나 페이지 버튼으로 넘긴다). 덜 찬 쪽도 높이는 같다.
            // 쪽 높이는 줄들을 재어 가장 높은 쪽에 맞춘다(소제목은 보통 줄보다 낮아 줄 수 × 줄 높이로 잡으면 메뉴가 화면을 넘는다)
            val spec = View.MeasureSpec.makeMeasureSpec(c.resources.displayMetrics.widthPixels, View.MeasureSpec.EXACTLY)
            val heights = rows.map { it.measure(spec, View.MeasureSpec.UNSPECIFIED); it.measuredHeight }
            val box = c.vbox().apply { minimumHeight = heights.chunked(per).maxOf { it.sum() } }
            menu.addView(box, lp(MATCH, WRAP))
            val label = c.text("", 18f, Ui.bold, Ui.GRAY).apply { setPadding(c.dp(16), c.dp(8), 0, c.dp(8)) }
            head.addView(label, lp(WRAP, WRAP).apply { gravity = Gravity.TOP })
            val pager = RowPager(box, rows, per) { label.text = pageLabel(it) }
            label.pagesClick(pager)
            if (pages == null) pages = pager
        }
        if (review == null) menu.addView(c.hline(1, Ui.DIVIDER))
        // 두 칸이면 `닫기`는 오른쪽 칸 맨 아래(왼쪽 칸이 더 높아도)
        // (빈 뷰는 높이를 모를 때 화면 높이를 다 차지한다. Space 는 0 이다가 [EqualHeightRow] 가 높이를 정하면 남는 만큼 늘어난다)
        if (split) menu.addView(Space(c), lp(MATCH, 0, 1f))
        if (closeRow) menu.addView(c.hbox().apply {
            // 왼쪽 글자(있으면) · 오른쪽 `닫기`(또는 [done] 의 글자)
            footLeft?.let { (label, action) ->
                addView(c.text(label, 21f).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(c.dp(Ui.MARGIN), 0, c.dp(24), 0)
                    setOnClickListener { dismissThen(action) }
                }, lp(WRAP, MATCH))
            }
            addView(View(c), lp(0, 0, 1f))
            addView(c.text(done?.first ?: c.getString(R.string.close), 21f, Ui.bold).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(c.dp(24), 0, c.dp(Ui.MARGIN), 0)
                setOnClickListener { done?.second?.let { dismissThen(it) } ?: dialog.dismiss() }
            }, lp(WRAP, MATCH))
        }, lp(MATCH, c.dp(if (twoColumns) COMPACT_ROW_DP else CLOSE_ROW_DP)))

        // 입력이 없는 메뉴는 초점을 받지 않는다(받을 수 있으면 기기 버튼을 눌렀을 때 누를 수 있는 글자에 회색 초점 표시가 남는다).
        if (!hasInput && review == null) root.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        return root
    }
}

/**
 * 칸들을 나란히 두고 모두 가장 높은 칸의 높이로 맞추는 줄(두 칸 메뉴: 오른쪽 칸의 `닫기`를 맨 아래에, 가운데 세로 선을 끝까지).
 * 높이가 WRAP 인 줄 안의 MATCH 칸은 다른 칸 높이를 따라가 더 높은 칸이 잘려서 직접 맞춘다.
 */
private class EqualHeightRow(context: Context) : LinearLayout(context) {
    init {
        orientation = HORIZONTAL
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        val h = measuredHeight - paddingTop - paddingBottom
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            val m = child.layoutParams as MarginLayoutParams
            val target = h - m.topMargin - m.bottomMargin
            if (child.measuredHeight != target) child.measure(
                MeasureSpec.makeMeasureSpec(child.measuredWidth, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(maxOf(0, target), MeasureSpec.EXACTLY),
            )
        }
    }
}

/** 화면을 넘는 메뉴의 줄을 쪽으로([Sheet.perPage]): [box] 에 지금 쪽의 줄들, 바뀌면 [onPage] */
private class RowPager(private val box: LinearLayout, private val rows: List<View>, private val per: Int, private val onPage: (Paged) -> Unit) : Paged {
    override var page = 0
        private set
    override val pageCount = (rows.size + per - 1) / per

    init { render() }

    override fun next() = show(page + 1)
    override fun prev() = show(page - 1)

    private fun show(p: Int) {
        val target = p.coerceIn(0, pageCount - 1)
        if (target == page) return
        page = target
        render()
    }

    private fun render() {
        box.removeAllViews()
        rows.drop(page * per).take(per).forEach { box.addView(it, lp(MATCH, WRAP)) }
        onPage(this)
    }
}

/**
 * 체크 칸([Sheet.check], 올해 읽은 책의 편집): 꺼지면 검은 테두리, 켜지면 검게 칠하고 흰 ✓, [mixed](고른 책 중 일부에만)면 테두리 안 굵은 −.
 * [radio] 면 동그라미(켜지면 가운데 검은 점). [ring] 이면 둘레에 흰 테두리(표지 위에 얹을 때).
 */
internal class CheckMark(context: Context) : View(context) {
    var on = false
        set(v) { field = v; invalidate() }
    var mixed = false
        set(v) { field = v; invalidate() }
    var radio = false
    var ring = 0
    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: android.graphics.Canvas) {
        if (ring > 0) {
            paint.style = android.graphics.Paint.Style.FILL
            paint.color = android.graphics.Color.WHITE
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
            canvas.translate(ring.toFloat(), ring.toFloat())
        }
        val s = minOf(width, height).toFloat() - 2 * ring
        val stroke = s * 0.09f
        paint.color = Ui.BLACK
        if (radio) {
            paint.style = android.graphics.Paint.Style.STROKE
            paint.strokeWidth = stroke
            canvas.drawCircle(s / 2, s / 2, s / 2 - stroke / 2, paint)
            if (on) {
                paint.style = android.graphics.Paint.Style.FILL
                canvas.drawCircle(s / 2, s / 2, s * 0.25f, paint)
            }
            return
        }
        if (on) {
            paint.style = android.graphics.Paint.Style.FILL
            canvas.drawRect(0f, 0f, s, s, paint)
            paint.color = android.graphics.Color.WHITE
            paint.style = android.graphics.Paint.Style.STROKE
            paint.strokeWidth = s * 0.13f
            paint.strokeCap = android.graphics.Paint.Cap.SQUARE
            val path = android.graphics.Path().apply { moveTo(s * 0.22f, s * 0.52f); lineTo(s * 0.42f, s * 0.72f); lineTo(s * 0.8f, s * 0.28f) }
            canvas.drawPath(path, paint)
        } else {
            paint.style = android.graphics.Paint.Style.STROKE
            paint.strokeWidth = stroke
            canvas.drawRect(stroke / 2, stroke / 2, s - stroke / 2, s - stroke / 2, paint)
            if (mixed) {
                paint.style = android.graphics.Paint.Style.FILL
                canvas.drawRect(s * 0.25f, s * 0.44f, s * 0.75f, s * 0.56f, paint)
            }
        }
    }
}

/** 색 칸([Swatch]) 하나의 한 변 */
private const val SWATCH_DP = 34

/** 색 칸들([Sheet.item] 의 swatch): 정사각형을 나란히, 둘레에 옅은 회색 선(흰색·옅은 색면도 칸이 보이게). 배경 대신 직접 그린다(크레마 명암 필터). */
private class Swatch(context: Context, private val colors: List<Int>) : View(context) {
    private val paint = android.graphics.Paint()

    override fun onDraw(canvas: android.graphics.Canvas) {
        val s = height.toFloat()
        paint.style = android.graphics.Paint.Style.FILL
        colors.forEachIndexed { i, color -> paint.color = color; canvas.drawRect(i * s, 0f, (i + 1) * s, s, paint) }
        paint.style = android.graphics.Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.color = Ui.LIGHT_GRAY
        canvas.drawRect(1f, 1f, colors.size * s - 1f, s - 1f, paint)
    }
}

/** 체크 칸 크기 */
private const val CHECK_DP = 24

/** 설명이 붙은 줄([Sheet.item]·[Sheet.check] 의 sub)이 늘어날 때 위아래 선과 띄우는 만큼 */
private const val SUB_PAD_DP = 8
/** 값 바꾸기 칸의 − · + 단추 높이(dp, 누르기 쉽게)와 폭, 가운데 값 칸 폭(기호와 숫자가 너무 떨어지지 않게 좁게) */
private const val STEP_BUTTON_DP = 44
private const val STEP_BUTTON_W_DP = 34
private const val STEP_VALUE_DP = 50

/** 머리의 표지 폭(책 상세. 띠 글자가 읽히게 크게) */
const val SHEET_COVER_DP = 76

/** 칸([Sheet.note])의 위·아래 여백, 맨 아래 `닫기` 줄 높이 */
private const val NOTE_PAD_TOP_DP = 10
private const val NOTE_PAD_BOTTOM_DP = 14
private const val CLOSE_ROW_DP = 62
/** 두 칸 메뉴(위젯 메뉴)의 줄·`닫기` 줄 높이 */
private const val COMPACT_ROW_DP = 58

/** 머리의 완독 도장: 지름, 가운데가 오른쪽 끝에서 안쪽으로, 위에서 아래로(지름의 절반보다 작아 위가 잘리고, 아래는 머리 밖으로 조금 넘친다) */
private const val STAMP_DP = 220
private const val STAMP_END_DP = 110
private const val STAMP_TOP_DP = 64

/** 가로 화면 두 칸 메뉴: 오른쪽 항목 칸 폭(최소 dp, 화면 폭에 대한 비율 중 큰 것), 왼쪽 칸이 좁아 줄인 도장(지름·오른쪽에서·위에서) */
private const val SPLIT_MENU_DP = 340
private const val SPLIT_MENU_RATIO = 0.36f
private const val SPLIT_STAMP_DP = 170
private const val SPLIT_STAMP_END_DP = 85
private const val SPLIT_STAMP_TOP_DP = 50
/** 두 칸 메뉴의 아래 여백과 오른쪽(항목) 칸 위 여백 */
private const val SPLIT_PAD_DP = 14
/** 가운데 창의 가장 넓은 폭(가로 화면) */
private const val CENTERED_MAX_DP = 720

/**
 * 되돌리기 어려운 일 확인: 머리 [title]·[subtitle], 아래에 두 줄 `[action]`(굵게, 누르면 [onConfirm]) / `취소`.
 * (`닫기`보다 할 일과 그만두기가 맞서 보여 고르기 쉽다)
 */
fun Context.confirm(title: String, subtitle: String?, action: String, onConfirm: () -> Unit) {
    Sheet(this).header(title, subtitle).item(action, bold = true) { onConfirm() }.item(getString(R.string.cancel)) {}.noClose().show()
}

/** 고르기 메뉴: 지금 값은 굵게 + ✓. [swatches] 가 있으면 줄마다 글자 앞에 그 색 칸들(색 테마). */
fun Context.choose(title: String, options: List<String>, selected: Int, swatches: List<List<Int>>? = null, onPick: (Int) -> Unit) {
    val sheet = Sheet(this).header(title)
    options.forEachIndexed { i, label ->
        sheet.item(if (i == selected) "$label  ✓" else label, bold = i == selected, swatch = swatches?.get(i)) { onPick(i) }
    }
    sheet.show()
}

// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.diag

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.text.TextPaint
import android.text.TextUtils
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

/**
 * AI 加速後端的「退回流程圖」：每個後端一個節點，照實際嘗試順序用線連起來。
 *
 * 資料（[AccelReport]）由挑後端的那一方產生（本 sample 是 app 的 Detector），這個元件只負責畫，
 * 所以客戶 app 自己挑 delegate 時也能直接拿去用：照順序填 [AccelStep]、呼叫 [AccelReports.publish]。
 *
 * 狀態不只靠顏色（色盲、黑白截圖也要看得懂）——每種狀態有自己的形狀、符號和文字：
 *  - 使用中 [AccelStep.State.USED]：實心圓＋✓，通往它的線是實線＋箭頭。
 *  - 不可用 [AccelStep.State.FAILED]：空心圓角方形＋✕，通往它的線是虛線，中間標 ✕；下面一行短原因。
 *  - 未嘗試 [AccelStep.State.NOT_TRIED]：灰色點線圓＋「–」，線是點線。
 *  - 較慢 [AccelStep.State.SLOWER]：能用、也實測過，但比選中的慢：灰色實線空心圓（無符號），線是灰色細實線；下面一行是量到的毫秒。
 *  - 快不到 10% [AccelStep.State.CLOSE]：比選中的加速器快，但差距在容差內（偏好加速器省 CPU）：畫法同「較慢」，文字不同。
 * 點一下展開完整原因與 logcat 摘要（給開發者除錯）。
 */
class AccelStep(
    /** 節點上的短名（例：GPU、CPU） */
    val title: String,
    /** 完整名稱（例：CPU (XNNPACK)），顯示在詳細內容 */
    val label: String,
    val state: State,
    /** 節點下的一行短原因（不可用時必填；使用中可放延遲） */
    reason: String = "",
    /** 詳細原因（點開才看得到） */
    detail: String = "",
    /** 暖機（第一次推論）毫秒；只有實際建起來跑過的才有 */
    val warmupMs: Double? = null,
    /** 暖機後實測的中位數毫秒（自動模式量測過才有） */
    val medianMs: Double? = null,
    /** [medianMs] 是幾次的中位數 */
    val samples: Int = 0,
    /**
     * 給了就用它產生 [reason]／[detail]（每次讀都依當下語言重新產生）：結果留在記憶體裡，app 換語言後再打開診斷頁，
     * 原因也跟著換，不必重新量測。只有固定字串時用上面的 reason／detail 就好。
     */
    private val reasonOf: (() -> String)? = null,
    private val detailOf: (() -> String)? = null,
) {
    private val reasonText = reason
    private val detailText = detail
    val reason: String get() = reasonOf?.invoke() ?: reasonText
    val detail: String get() = detailOf?.invoke() ?: detailText

    enum class State { USED, FAILED, NOT_TRIED, SLOWER, CLOSE }
}

/** 一次挑後端的結果。[lastMs] 由推論迴圈更新（最近一幀的毫秒）。 */
class AccelReport(
    val steps: List<AccelStep>,
    /** 模型名稱（詳細內容用） */
    val model: String = "",
    /** 同一件事寫進 logcat 的那幾行（詳細內容附上，方便對照） */
    val logLines: List<String> = emptyList(),
    /** logcat tag（詳細內容提示怎麼抓） */
    val logTag: String = "",
    val atMs: Long = System.currentTimeMillis(),
    /** 怎麼選的（例：「GPU 25.2 ms、CPU 15.7 ms → 選 CPU」）；手動指定／純退回時是空字串 */
    decision: String = "",
    /** 給了就用它產生 [decision]（每次讀都依當下語言；同 [AccelStep] 的 reasonOf） */
    private val decisionOf: (() -> String)? = null,
) {
    private val decisionText = decision
    val decision: String get() = decisionOf?.invoke() ?: decisionText
    @Volatile var lastMs: Double? = null
    val used: AccelStep? get() = steps.firstOrNull { it.state == AccelStep.State.USED }
}

/** 最近一次的結果，給診斷頁讀（同一個程序內）。 */
object AccelReports {
    @Volatile var latest: AccelReport? = null
        private set

    fun publish(r: AccelReport) { latest = r }
}

/** 顏色：Material 3 語意色（成功用 M3 延伸色盤的綠、失敗用 M3 error），依底色深淺挑一組。 */
class AccelPalette private constructor(
    val ok: Int, val onOk: Int, val bad: Int, val idle: Int, val text: Int, val dim: Int,
) {
    companion object {
        /** 深色底（本 sample 的卡片）。 */
        val DARK = AccelPalette(ok = 0xFF6DD58C.toInt(), onOk = 0xFF00391A.toInt(), bad = 0xFFF2B8B5.toInt(),
            idle = 0xFF938F99.toInt(), text = 0xFFE6E1E5.toInt(), dim = 0xFFCAC4D0.toInt())
        /** 淺色底（嵌進淺色主題的客戶 app）。 */
        val LIGHT = AccelPalette(ok = 0xFF146C2E.toInt(), onOk = 0xFFFFFFFF.toInt(), bad = 0xFFB3261E.toInt(),
            idle = 0xFF79747E.toInt(), text = 0xFF1C1B1F.toInt(), dim = 0xFF49454F.toInt())

        /** 依實際底色挑：亮度 < 0.5 用深色組。 */
        fun forBackground(bg: Int): AccelPalette {
            val l = (0.2126 * Color.red(bg) + 0.7152 * Color.green(bg) + 0.0722 * Color.blue(bg)) / 255
            return if (l < 0.5) DARK else LIGHT
        }
    }
}

/**
 * 流程圖＋可展開的詳細內容。[compact]＝一列小節點（相機格）；否則是完整版（診斷頁：多一行短原因與延遲）。
 * [background]＝放它的那塊底色，用來挑深／淺色組。
 */
class AccelFlowView(c: Context, private val compact: Boolean, private val bg: Int = Ui.CARD) : LinearLayout(c) {
    private val pal = AccelPalette.forBackground(bg)
    private val canvasView = FlowCanvas(c)
    private val hint = Ui.text(c, tr(R.string.celdiag_accel_tap_for_details), 11f, pal.dim)
    private val details = Ui.text(c, "", 12f, pal.text, mono = true).selectable().apply { visibility = View.GONE }
    private var report: AccelReport? = null

    init {
        orientation = VERTICAL
        addView(canvasView, LayoutParams(-1, Ui.dp(c, if (compact) 70 else 90)))
        addView(hint)
        addView(details, LayoutParams(-1, -2).apply { topMargin = Ui.dp(c, 6) })
        val toggle = OnClickListener { toggle() }
        canvasView.setOnClickListener(toggle); hint.setOnClickListener(toggle)
        visibility = View.GONE
    }

    fun show(r: AccelReport?) {
        report = r
        visibility = if (r == null || r.steps.isEmpty()) View.GONE else View.VISIBLE
        if (r == null) return
        canvasView.contentDescription = r.steps.joinToString("; ") { "${it.title}: ${stateLabel(it.state)} ${it.reason}".trim() } +
            (if (r.decision.isNotEmpty()) ". " + r.decision else "")
        canvasView.invalidate()
        if (details.visibility == View.VISIBLE) details.text = describe(r)
    }

    /** 推論延遲更新後重畫（只有完整版會畫延遲，精簡版不必）。 */
    fun refreshLatency() { if (!compact) canvasView.invalidate(); report?.let { if (details.visibility == View.VISIBLE) details.text = describe(it) } }

    private fun toggle() {
        val r = report ?: return
        val open = details.visibility != View.VISIBLE
        details.visibility = if (open) View.VISIBLE else View.GONE
        if (open) details.text = describe(r)
        hint.text = tr(if (open) R.string.celdiag_accel_tap_to_collapse else R.string.celdiag_accel_tap_for_details)
    }

    private fun stateLabel(s: AccelStep.State) = tr(when (s) {
        AccelStep.State.USED -> R.string.celdiag_accel_state_used
        AccelStep.State.FAILED -> R.string.celdiag_accel_state_failed
        AccelStep.State.NOT_TRIED -> R.string.celdiag_accel_state_not_tried
        AccelStep.State.SLOWER -> R.string.celdiag_accel_state_slower
        AccelStep.State.CLOSE -> R.string.celdiag_accel_state_close
    })

    private fun mark(s: AccelStep.State) = when (s) { AccelStep.State.USED -> "✓"; AccelStep.State.FAILED -> "✕"; AccelStep.State.NOT_TRIED -> "–"; AccelStep.State.SLOWER, AccelStep.State.CLOSE -> "○" }

    private fun describe(r: AccelReport): String = buildString {
        // 自動量測（有 decision）＝量測順序；手動指定／純退回（沒有 decision、沒有量測）＝嘗試順序
        appendLine(tr(if (r.decision.isNotEmpty()) R.string.celdiag_accel_order else R.string.celdiag_accel_order_fallback,
            r.steps.joinToString(" → ") { it.label }))
        if (r.decision.isNotEmpty()) appendLine(tr(R.string.celdiag_accel_decision, r.decision))
        for (s in r.steps) {
            val head = "${mark(s.state)} ${s.label} — ${stateLabel(s.state)}"
            val why = s.detail.ifEmpty { s.reason }
            // "In use: fastest" / 「使用中：最快」: the colon follows the language
            appendLine(if (why.isNotEmpty()) tr(R.string.celdiag_accel_step_why, head, why) else head)
            if (s.warmupMs != null) appendLine("    " + tr(R.string.celdiag_accel_warmup_ms, s.warmupMs))
            if (s.medianMs != null) appendLine("    " + tr(R.string.celdiag_accel_median_ms, s.samples, s.medianMs))
            if (s.state == AccelStep.State.USED) r.lastMs?.let { appendLine("    " + tr(R.string.celdiag_accel_last_frame_ms, it)) }
        }
        if (r.model.isNotEmpty()) appendLine(tr(R.string.celdiag_accel_model, r.model))
        if (r.logLines.isNotEmpty()) {
            appendLine()
            appendLine(tr(R.string.celdiag_accel_logcat, "adb logcat -s ${r.logTag}"))
            r.logLines.forEach { appendLine(it) }
        }
    }.trimEnd()

    /** 節點與連線本體。 */
    private inner class FlowCanvas(c: Context) : View(c) {
        private val d = c.resources.displayMetrics.density
        private val r = (if (compact) 9f else 13f) * d
        private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2f * d; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val title = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = (if (compact) 12f else 14f) * d; isFakeBoldText = true; textAlign = Paint.Align.CENTER }
        private val small = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = (if (compact) 10f else 12f) * d; textAlign = Paint.Align.CENTER }
        private val dashed = DashPathEffect(floatArrayOf(5f * d, 4f * d), 0f)
        private val dotted = DashPathEffect(floatArrayOf(1.5f * d, 4f * d), 0f)
        private val entry = 14f * d   // 左邊「開始」小點到第一個節點的空間

        override fun onDraw(cv: Canvas) {
            val rep = report ?: return
            val n = rep.steps.size
            if (n == 0) return
            val colW = (width - entry) / n
            val cy = r + 3f * d
            val xs = List(n) { entry + colW * it + colW / 2 }
            // 開始點
            fill.color = pal.dim; cv.drawCircle(3f * d, cy, 2.5f * d, fill)
            for (i in 0 until n) {
                val s = rep.steps[i]
                val fromX = if (i == 0) 6f * d else xs[i - 1] + r + 3f * d
                connector(cv, fromX, xs[i] - r - 3f * d, cy, s.state)
                node(cv, xs[i], cy, s.state)
                val maxW = colW - 4f * d
                var y = cy + r + title.textSize + 4f * d
                title.color = colorOf(s.state, text = true)
                cv.drawText(ellipsize(s.title, title, maxW), xs[i], y, title)
                y += small.textSize + 3f * d
                small.color = colorOf(s.state, text = true)
                cv.drawText(ellipsize(stateLabel(s.state), small, maxW), xs[i], y, small)
                val line = when {
                    s.state == AccelStep.State.USED && !compact -> (rep.lastMs ?: s.warmupMs)?.let { "%.1f ms".format(it) } ?: ""
                    else -> s.reason
                }
                if (line.isNotEmpty() && (s.state != AccelStep.State.NOT_TRIED)) {
                    y += small.textSize + 3f * d
                    small.color = pal.dim
                    cv.drawText(ellipsize(line, small, maxW), xs[i], y, small)
                }
            }
        }

        private fun ellipsize(s: String, p: TextPaint, w: Float) = TextUtils.ellipsize(s, p, w, TextUtils.TruncateAt.END).toString()

        private fun colorOf(s: AccelStep.State, text: Boolean = false) = when (s) {
            AccelStep.State.USED -> pal.ok
            AccelStep.State.FAILED -> pal.bad
            AccelStep.State.NOT_TRIED, AccelStep.State.SLOWER, AccelStep.State.CLOSE -> if (text) pal.dim else pal.idle
        }

        /** 通往節點的線：使用中＝實線＋箭頭；不可用＝虛線＋中間 ✕；未嘗試＝點線。 */
        private fun connector(cv: Canvas, x0: Float, x1: Float, y: Float, s: AccelStep.State) {
            if (x1 <= x0) return
            stroke.color = colorOf(s)
            stroke.pathEffect = when (s) { AccelStep.State.USED, AccelStep.State.SLOWER, AccelStep.State.CLOSE -> null; AccelStep.State.FAILED -> dashed; AccelStep.State.NOT_TRIED -> dotted }
            stroke.strokeWidth = (if (s == AccelStep.State.NOT_TRIED || s == AccelStep.State.SLOWER || s == AccelStep.State.CLOSE) 1.5f else 2f) * d
            cv.drawLine(x0, y, x1, y, stroke)
            stroke.pathEffect = null
            when (s) {
                AccelStep.State.USED -> {   // 箭頭
                    val a = 5f * d
                    cv.drawLine(x1, y, x1 - a, y - a * 0.7f, stroke); cv.drawLine(x1, y, x1 - a, y + a * 0.7f, stroke)
                }
                AccelStep.State.FAILED -> {   // 中間的 ✕（線斷在這裡）
                    val m = (x0 + x1) / 2; val a = 3.5f * d
                    fill.color = bg   // 先用底色蓋掉一小段線，✕ 看起來是「斷在這裡」
                    cv.drawCircle(m, y, a + 2f * d, fill)
                    cv.drawLine(m - a, y - a, m + a, y + a, stroke); cv.drawLine(m - a, y + a, m + a, y - a, stroke)
                }
                AccelStep.State.NOT_TRIED, AccelStep.State.SLOWER, AccelStep.State.CLOSE -> {}
            }
            stroke.strokeWidth = 2f * d
        }

        private fun node(cv: Canvas, x: Float, y: Float, s: AccelStep.State) {
            val c = colorOf(s)
            when (s) {
                AccelStep.State.USED -> {   // 實心圓＋✓
                    fill.color = c; cv.drawCircle(x, y, r, fill)
                    stroke.color = pal.onOk
                    val p = Path().apply { moveTo(x - r * 0.45f, y); lineTo(x - r * 0.1f, y + r * 0.38f); lineTo(x + r * 0.5f, y - r * 0.35f) }
                    cv.drawPath(p, stroke)
                }
                AccelStep.State.FAILED -> {   // 空心圓角方形＋✕
                    stroke.color = c
                    val k = r * 0.9f
                    cv.drawRoundRect(RectF(x - k, y - k, x + k, y + k), r * 0.3f, r * 0.3f, stroke)
                    val a = r * 0.4f
                    cv.drawLine(x - a, y - a, x + a, y + a, stroke); cv.drawLine(x - a, y + a, x + a, y - a, stroke)
                }
                AccelStep.State.SLOWER, AccelStep.State.CLOSE -> {   // 實線空心圓、不加符號：試過、能用、只是比較慢
                    stroke.color = c
                    cv.drawCircle(x, y, r * 0.9f, stroke)
                }
                AccelStep.State.NOT_TRIED -> {   // 點線圓＋「–」
                    stroke.color = c; stroke.pathEffect = dotted
                    cv.drawCircle(x, y, r * 0.9f, stroke)
                    stroke.pathEffect = null
                    cv.drawLine(x - r * 0.35f, y, x + r * 0.35f, y, stroke)
                }
            }
        }
    }
}

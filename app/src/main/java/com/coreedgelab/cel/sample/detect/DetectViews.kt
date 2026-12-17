// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.sample.detect

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.coreedgelab.cel.sample.FrameTiming
import android.text.format.DateUtils
import java.text.DateFormat
import com.coreedgelab.cel.diag.AccelReport
import com.coreedgelab.cel.diag.AccelStep
import com.coreedgelab.cel.diag.Ui
import com.coreedgelab.cel.sample.Detector
import com.coreedgelab.cel.sample.R
import com.coreedgelab.cel.sample.topic.V2

/**
 * 偵測結果的畫面元件（預覽＋框、各類別數量、後端條圖、沒有相機）。主題頁用。
 */
object Labels {
    /** COCO 80 類的繁中名稱（中文介面只顯示中文；英文介面顯示 COCO 原名）。 */
    private val zh = mapOf("person" to "人", "bicycle" to "腳踏車", "car" to "汽車", "motorcycle" to "機車", "airplane" to "飛機",
        "bus" to "公車", "train" to "火車", "truck" to "卡車", "boat" to "船", "traffic light" to "紅綠燈", "fire hydrant" to "消防栓",
        "stop sign" to "停車標誌", "parking meter" to "停車計時器", "bench" to "長椅", "bird" to "鳥", "cat" to "貓", "dog" to "狗",
        "horse" to "馬", "sheep" to "羊", "cow" to "牛", "elephant" to "大象", "bear" to "熊", "zebra" to "斑馬", "giraffe" to "長頸鹿",
        "backpack" to "背包", "umbrella" to "雨傘", "handbag" to "手提包", "tie" to "領帶", "suitcase" to "行李箱", "frisbee" to "飛盤",
        "skis" to "滑雪板", "snowboard" to "單板滑雪板", "sports ball" to "球", "kite" to "風箏", "baseball bat" to "球棒",
        "baseball glove" to "棒球手套", "skateboard" to "滑板", "surfboard" to "衝浪板", "tennis racket" to "網球拍", "bottle" to "瓶子",
        "wine glass" to "酒杯", "cup" to "杯子", "fork" to "叉子", "knife" to "刀子", "spoon" to "湯匙", "bowl" to "碗", "banana" to "香蕉",
        "apple" to "蘋果", "sandwich" to "三明治", "orange" to "柳橙", "broccoli" to "花椰菜", "carrot" to "紅蘿蔔", "hot dog" to "熱狗",
        "pizza" to "披薩", "donut" to "甜甜圈", "cake" to "蛋糕", "chair" to "椅子", "couch" to "沙發", "potted plant" to "盆栽",
        "bed" to "床", "dining table" to "桌子", "toilet" to "馬桶", "tv" to "螢幕", "laptop" to "筆電", "mouse" to "滑鼠",
        "remote" to "遙控器", "keyboard" to "鍵盤", "cell phone" to "手機", "microwave" to "微波爐", "oven" to "烤箱", "toaster" to "烤麵包機",
        "sink" to "水槽", "refrigerator" to "冰箱", "book" to "書", "clock" to "時鐘", "vase" to "花瓶", "scissors" to "剪刀",
        "teddy bear" to "泰迪熊", "hair drier" to "吹風機", "toothbrush" to "牙刷")
    private val fixed = mapOf("cup" to 0xFF56D4C2.toInt(), "bottle" to 0xFFE3B341.toInt(), "keyboard" to 0xFFB392F0.toInt(), "person" to 0xFF79C0FF.toInt())
    private val palette = intArrayOf(0xFF56D4C2.toInt(), 0xFFE3B341.toInt(), 0xFFB392F0.toInt(), 0xFF79C0FF.toInt(), 0xFFFF9BCE.toInt(), 0xFF7EE787.toInt())
    fun color(label: String) = fixed[label] ?: palette[(label.hashCode() and 0x7fffffff) % palette.size]
    /** 中文介面：「杯子」；英文介面：「cup」。 */
    fun show(c: Context, label: String): String = if (V2.isZh(c)) zh[label] ?: label else label
}

/** 預覽＋框＋左上角來源（實機／模擬）＋右上角 FPS，FPS 下面是每張的推論時間（[infer]，跟後端條圖同一個數字）。 */
class DetectionView(c: Context) : View(c) {
    private var frame: Bitmap? = null
    private var dets: List<Detector.Det> = emptyList()
    var source = ""; var real = true; var fps = ""; var infer = ""
    var message: String? = null
        set(v) { field = v; invalidate() }
    private val d = Ui.dp(c, 1).toFloat()
    private val box = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.5f * d }
    private val tag = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tagTxt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0F1419.toInt(); textSize = 12 * d; typeface = Typeface.DEFAULT_BOLD }
    private val chip = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xE60F1419.toInt() }
    private val chipEdge = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = V2.LINE; style = Paint.Style.STROKE; strokeWidth = d }
    private val chipTxt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Ui.TEXT; textSize = 13 * d }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG)
    private val msgTxt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Ui.DIM; textSize = 14 * d; textAlign = Paint.Align.CENTER }

    init { background = Ui.rounded(0xFF141A21.toInt(), 10 * d, 1, V2.LINE) }

    fun show(b: Bitmap, ds: List<Detector.Det>) { frame?.recycle(); frame = b; dets = ds; message = null }
    fun clear() { frame?.recycle(); frame = null; dets = emptyList(); invalidate() }

    override fun onDraw(cv: Canvas) {
        val f = frame
        if (f != null && message == null) {
            val s = minOf(width.toFloat() / f.width, height.toFloat() / f.height)
            val dw = f.width * s; val dh = f.height * s
            val dst = RectF((width - dw) / 2, (height - dh) / 2, (width + dw) / 2, (height + dh) / 2)
            cv.drawBitmap(f, null, dst, null)
            for (x in dets) {
                val col = Labels.color(x.label)
                box.color = col; tag.color = col
                val r = RectF(dst.left + x.box.left * dw, dst.top + x.box.top * dh, dst.left + x.box.right * dw, dst.top + x.box.bottom * dh)
                cv.drawRoundRect(r, 4 * d, 4 * d, box)
                val label = "${Labels.show(context, x.label)} ${"%.2f".format(x.score)}"
                val tw = tagTxt.measureText(label) + 10 * d; val th = tagTxt.textSize + 8 * d
                val top = if (r.top - th < dst.top) r.top else r.top - th
                cv.drawRoundRect(r.left, top, r.left + tw, top + th, 3 * d, 3 * d, tag)
                cv.drawText(label, r.left + 5 * d, top + th - 5 * d - tagTxt.descent() / 2, tagTxt)
            }
        } else {
            val lines = (message ?: "").split('\n')
            var y = height / 2f - (lines.size - 1) * msgTxt.textSize * 0.7f
            lines.forEach { cv.drawText(it, width / 2f, y, msgTxt); y += msgTxt.textSize * 1.4f }
        }
        if (source.isNotEmpty()) {   // 左上：● 實機・USB 相機 ／ ○ 模擬畫面
            val p = 12 * d; val h = 30 * d; val tw = chipTxt.measureText(source)
            val r = RectF(p, p, p + tw + 40 * d, p + h)
            cv.drawRoundRect(r, h / 2, h / 2, chip); cv.drawRoundRect(r, h / 2, h / 2, chipEdge)
            if (real) { dot.style = Paint.Style.FILL; dot.color = V2.REAL } else { dot.style = Paint.Style.STROKE; dot.strokeWidth = 2 * d; dot.color = V2.SIM }
            cv.drawCircle(r.left + 16 * d, r.centerY(), 5 * d, dot)
            cv.drawText(source, r.left + 28 * d, r.centerY() - (chipTxt.ascent() + chipTxt.descent()) / 2, chipTxt)
        }
        var top = 12 * d
        for (t in listOf(fps, infer)) {   // 右上：31 FPS／推論 23.1 ms（兩個各一塊，上下排）
            if (t.isEmpty()) continue
            val p = 12 * d; val h = 30 * d; val tw = chipTxt.measureText(t)
            val r = RectF(width - p - tw - 28 * d, top, width - p, top + h)
            cv.drawRoundRect(r, 8 * d, 8 * d, chip); cv.drawRoundRect(r, 8 * d, 8 * d, chipEdge)
            cv.drawText(t, r.left + 14 * d, r.centerY() - (chipTxt.ascent() + chipTxt.descent()) / 2, chipTxt)
            top += h + 6 * d
        }
    }
}

/** 各類別數量卡（最多 4 張，依數量排序；左側色條＝框的顏色）。 */
class CountsView(c: Context) : LinearLayout(c) {
    private val empty = Ui.text(c, c.getString(R.string.sample_detect_none), 13f, Ui.DIM)
    private var last = ""
    init { orientation = HORIZONTAL; addView(empty) }

    fun update(counts: Map<String, Int>) {
        val top = counts.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).take(4)
        val key = top.joinToString { "${it.key}=${it.value}" }
        if (key == last) return
        last = key; removeAllViews()
        if (top.isEmpty()) { addView(empty); return }
        top.forEachIndexed { i, e ->
            val card = LinearLayout(context).apply {
                orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                background = V2.barCard(context, Labels.color(e.key))
                setPadding(Ui.dp(context, 16), 0, Ui.dp(context, 14), 0)
                addView(Ui.text(context, Labels.show(context, e.key), 14f, Ui.TEXT).apply { maxLines = 1 }, LayoutParams(0, -2, 1f))
                addView(Ui.text(context, "${e.value}", 20f, Ui.TEXT, bold = true))
            }
            addView(card, LayoutParams(0, Ui.dp(context, 46), 1f).apply { if (i > 0) leftMargin = Ui.dp(context, 10) })
        }
    }
}

/**
 * 後端條圖：每個候選一列（名稱、中位數條、毫秒、使用中／不可用原因），右下角「→ 選 CPU ・ 已快取（12/16 14:05 量的）」。
 * 使用中那一列（和收合時的一行摘要）是**每張畫面實際的推論時間**：暖機丟 3 張後，最近 30 張的中位數（[live]，[FrameTiming]），
 * 不是開頁選後端時用空白畫面量的那個（那個只用來選後端，其他候選的列照舊顯示它）。還沒收滿 30 張時寫「量測中」。
 * 這個版本沒有的加速器（例：社群版沒有 NPU）列一行「– 這台沒有」。
 */
class BackendBars(c: Context) : LinearLayout(c) {
    private val rows = LinearLayout(c).apply { orientation = VERTICAL }
    private val title = Ui.text(c, c.getString(R.string.sample_detect_backend_title, FrameTiming.WINDOW), 13f, Ui.DIM).apply { maxLines = 1 }
    /** 收合時的一行摘要：「CPU 23.1 ms」。 */
    private val summary = Ui.text(c, "", 13f, Ui.TEXT, bold = true).apply { maxLines = 1 }
    private val chevron = Ui.text(c, "⌄", 15f, Ui.DIM)
    private val pick = Ui.text(c, "", 13f, Ui.TEXT).apply {
        background = Ui.rounded(0xFF141A21.toInt(), Ui.dp(c, 16).toFloat(), 1, V2.LINE)
        setPadding(Ui.dp(c, 12), Ui.dp(c, 4), Ui.dp(c, 12), Ui.dp(c, 4))
    }
    /** 預設收合（只顯示一行摘要，相機預覽比較大）；點標題列展開／收合。 */
    var expanded = false
        set(v) { field = v; apply() }
    private var hasReport = false
    private var report: AccelReport? = null
    /** 使用中後端每張畫面的推論中位數（ms）；null＝還沒收滿（量測中）。 */
    private var liveMs: Double? = null

    init {
        orientation = VERTICAL
        background = Ui.rounded(0xFF141A21.toInt(), Ui.dp(c, 10).toFloat(), 1, V2.LINE)
        setPadding(Ui.dp(c, 16), Ui.dp(c, 8), Ui.dp(c, 16), Ui.dp(c, 8))
        val head = Ui.row(c, title, summary, Ui.spacer(c), pick, chevron).apply {
            minimumHeight = Ui.dp(c, 32); isClickable = true
            contentDescription = c.getString(R.string.sample_detect_backend_toggle)
            setOnClickListener { expanded = !expanded }
        }
        addView(head, LayoutParams(-1, -2))
        addView(rows, LayoutParams(-1, -2).apply { topMargin = Ui.dp(c, 4) })
        showMessage(c.getString(R.string.sample_detect_measuring))
    }

    private fun apply() {
        rows.visibility = if (expanded || !hasReport) VISIBLE else GONE
        summary.visibility = if (expanded) GONE else VISIBLE
        pick.visibility = if (expanded && hasReport) VISIBLE else GONE
        chevron.text = if (expanded) "⌃" else "⌄"
    }

    fun showMessage(s: String) {
        hasReport = false; report = null; liveMs = null
        rows.removeAllViews(); rows.addView(Ui.text(context, s, 13f, Ui.DIM)); summary.text = ""; apply()
    }

    /**
     * 選好後端時呼叫。[cachedAtMs]＞0＝這次是用快取的選擇（沒有重新量），右下角寫「已快取（那次量的時間）」。
     * 使用中那一列先寫「量測中」，等 [live] 給每張畫面的中位數。
     */
    fun show(r: AccelReport, cachedAtMs: Long) {
        report = r; liveMs = null
        val used = r.used
        pick.text = if (used == null) "" else "→ " + if (cachedAtMs > 0)
            context.getString(R.string.sample_detect_pick_cached, used.title,
                // 今天量的只寫時間、更早的只寫日期（膠囊放不下完整的日期＋時間，會被截掉）
                DateUtils.formatSameDayTime(cachedAtMs, System.currentTimeMillis(), DateFormat.SHORT, DateFormat.SHORT))
            else context.getString(R.string.sample_detect_pick_measured, used.title)
        hasReport = used != null
        render()
        apply()
    }

    /** 使用中後端每張畫面的推論中位數（[FrameTiming.median]）；null＝還不到 30 張。數字沒變（到 0.1 ms）就不重畫。 */
    fun live(ms: Double?) {
        if (report == null) return
        val old = liveMs
        if (ms == old || (ms != null && old != null && "%.1f".format(ms) == "%.1f".format(old))) return
        liveMs = ms
        render()
    }

    private fun render() {
        val r = report ?: return
        rows.removeAllViews()
        val usedMs = liveMs
        val max = (r.steps.filter { it.state != AccelStep.State.USED }.mapNotNull { it.medianMs } + listOfNotNull(usedMs)).maxOrNull() ?: 1.0
        val shown = r.steps.map { it.title }.toSet()
        val waiting = context.getString(R.string.sample_detect_live_waiting, FrameTiming.WINDOW)
        for (s in r.steps) {
            val inUse = s.state == AccelStep.State.USED
            // 使用中＝每張畫面的實際推論時間（還沒收滿就寫量測中）；其他＝選後端時量的中位數或原因
            val ms = if (inUse) usedMs else s.medianMs
            rows.addView(row(s.title, ms?.let { it / max }, when {
                ms != null -> "%.1f ms".format(ms)
                inUse -> waiting
                else -> "– ${s.reason}"
            }, inUse))
        }
        if ("NPU" !in shown) rows.addView(row("NPU", null, "– " + context.getString(R.string.sample_detect_not_here), false))
        val used = r.used
        summary.text = if (used == null) "" else "  " + context.getString(R.string.sample_detect_summary, used.title,
            usedMs?.let { "%.1f ms".format(it) } ?: waiting)
    }

    private fun row(name: String, frac: Double?, value: String, used: Boolean): View {
        val c = context
        val bar = object : View(c) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            override fun onDraw(cv: Canvas) {
                val f = frac ?: return
                p.color = if (used) V2.REAL else 0xFF3A4654.toInt()
                cv.drawRoundRect(0f, height * 0.25f, (width * f.coerceIn(0.04, 1.0)).toFloat(), height * 0.75f, 3f, 3f, p)
            }
        }
        val v = Ui.text(c, value, 13f, if (frac == null) Ui.DIM else Ui.TEXT, mono = frac != null).apply { maxLines = 2 }
        val mark = Ui.text(c, if (used) "✓ " + c.getString(R.string.sample_detect_in_use) else "", 13f, V2.REAL, bold = true)
        return LinearLayout(c).apply {
            orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; minimumHeight = Ui.dp(c, 26)
            addView(Ui.text(c, name, 13f, Ui.TEXT, bold = true), LayoutParams(Ui.dp(c, 48), -2))
            if (frac != null) {
                addView(bar, LayoutParams(0, Ui.dp(c, 20), 1f))
                addView(v, LayoutParams(Ui.dp(c, 84), -2).apply { leftMargin = Ui.dp(c, 8) })
            } else addView(v, LayoutParams(0, -2, 1f))
            addView(mark, LayoutParams(Ui.dp(c, 96), -2).apply { leftMargin = Ui.dp(c, 4) })
        }
    }
}

/** 沒有相機：圖示＋「沒有相機」＋「改用模擬」＋「重新偵測」。Sample 不自動切模擬（開發者要看清真實狀態）。 */
class NoCameraView(c: Context, onSim: () -> Unit, onRetry: () -> Unit) : LinearLayout(c) {
    val title: TextView
    /** The line under the buttons: "plug in a camera, then Detect again", or what to do when the camera is turned off. */
    val hint: TextView
    init {
        gravity = Gravity.CENTER
        background = V2.dashed(c)
        val icon = object : View(c) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = Ui.dp(c, 3).toFloat(); color = 0xFF8B98A5.toInt(); strokeCap = Paint.Cap.ROUND }
            override fun onDraw(cv: Canvas) {
                val w = width.toFloat(); val h = height.toFloat()
                cv.drawRoundRect(w * 0.12f, h * 0.28f, w * 0.88f, h * 0.82f, 8f, 8f, p)
                cv.drawCircle(w / 2, h * 0.55f, h * 0.15f, p)
                cv.drawLine(w * 0.36f, h * 0.28f, w * 0.44f, h * 0.16f, p); cv.drawLine(w * 0.44f, h * 0.16f, w * 0.60f, h * 0.16f, p)
                cv.drawLine(w * 0.05f, h * 0.95f, w * 0.95f, h * 0.05f, p)
            }
        }
        // 橫排（圖示｜文字＋按鈕），矮的結果區也放得下
        orientation = HORIZONTAL
        addView(icon, LayoutParams(Ui.dp(c, 64), Ui.dp(c, 56)))
        title = Ui.text(c, c.getString(R.string.sample_detect_no_camera), 20f, Ui.TEXT, bold = true)
        hint = Ui.text(c, c.getString(R.string.sample_detect_retry_hint), 12f, Ui.DIM)
        val col = LinearLayout(c).apply {
            orientation = VERTICAL
            addView(title)
            addView(Ui.row(c, V2.outlineButton(c, c.getString(R.string.sample_detect_use_sim), V2.SIM) { onSim() }.apply { minHeight = Ui.dp(c, 44) },
                V2.textButton(c, "↻ " + c.getString(R.string.sample_detect_retry)) { onRetry() }.apply { minHeight = Ui.dp(c, 44) }),
                LayoutParams(-2, -2).apply { topMargin = Ui.dp(c, 10) })
            addView(hint, LayoutParams(-2, -2).apply { topMargin = Ui.dp(c, 6) })
        }
        addView(col, LayoutParams(-2, -2).apply { leftMargin = Ui.dp(c, 20) })
    }
}


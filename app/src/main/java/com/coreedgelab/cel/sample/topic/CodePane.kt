// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.sample.topic

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.LineBackgroundSpan
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.coreedgelab.cel.diag.Ui
import com.coreedgelab.cel.sample.R
import org.json.JSONObject

/**
 * 程式區：檔名＋行號範圍、「複製」、「在 IDE 打開」（第一版隱藏、保留位置）、行號＋上色的片段。
 * 片段與顏色都是 build 時產生的（assets/code/<主題>_<子主題>.json，從 Activity 原始檔 [snippet:名稱] 切出、
 * gradle/TopicsGen.groovy 上色），所以畫面上的程式就是原始檔那幾行，不會跟程式分叉。
 */
class CodePane(c: Context) : LinearLayout(c) {
    private class Line(val n: Int, val marker: Boolean, val toks: List<Pair<Char, String>>) {
        val text get() = toks.joinToString("") { it.second }
    }
    private val fileName = Ui.text(c, "", 14f, Ui.TEXT, mono = true).apply { isSingleLine = true; ellipsize = android.text.TextUtils.TruncateAt.MIDDLE }   // 長檔名不在「/」折行（否則只剩目錄名）
    private val range = Ui.text(c, "", 12f, Ui.DIM).apply { maxLines = 1 }
    private val code = TextView(c).apply {
        typeface = Typeface.MONOSPACE; textSize = 14f; setTextColor(Ui.TEXT)
        setLineSpacing(Ui.dp(c, 5).toFloat(), 1f); setHorizontallyScrolling(true)
        setPadding(0, Ui.dp(c, 8), Ui.dp(c, 16), Ui.dp(c, 8))
    }
    private val hsv = HorizontalScrollView(c).apply { isHorizontalScrollBarEnabled = false; addView(code) }
    val scroll = ScrollView(c).apply { isFillViewport = true; addView(hsv) }
    private val expand = V2.textButton(c, c.getString(R.string.sample_code_expand)) { collapsed = !collapsed; render() }
    private var lines: List<Line> = emptyList()
    /** 直向／窄螢幕：預設只顯示核心行（片段內容、不含標記行），「展開全部」看整段。 */
    var compact = false; set(v) { field = v; collapsed = v; render() }
    private var collapsed = false

    private val copyBtn = TextView(c).apply {
        text = "⧉ " + c.getString(R.string.sample_code_copy); textSize = 13f; setTextColor(Ui.TEXT); gravity = Gravity.CENTER
        background = Ui.rounded(0xFF1E2833.toInt(), Ui.dp(c, 6).toFloat(), 1, V2.LINE)
        setPadding(Ui.dp(c, 16), 0, Ui.dp(c, 16), 0)
        setOnClickListener { copy() }
    }
    /** 「在 IDE 打開」：開發者 IDE（P1）上線前不顯示，但保留位置（INVISIBLE）。 */
    private val ide = TextView(c).apply {
        text = c.getString(R.string.sample_code_open_ide); textSize = 13f; setTextColor(Ui.DIM); gravity = Gravity.CENTER
        background = V2.dashed(c); setPadding(Ui.dp(c, 16), 0, Ui.dp(c, 16), 0)
        visibility = View.INVISIBLE; isEnabled = false
    }
    private val head: LinearLayout

    init {
        orientation = VERTICAL
        head = LinearLayout(c).apply {
            orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.dp(c, 20), Ui.dp(c, 10), Ui.dp(c, 16), Ui.dp(c, 10))
            addView(LinearLayout(c).apply { orientation = VERTICAL; addView(fileName); addView(range) }, LayoutParams(0, -2, 1f))
            addView(copyBtn, LayoutParams(-2, Ui.dp(c, 40)))
            addView(ide, LayoutParams(-2, Ui.dp(c, 40)).apply { leftMargin = Ui.dp(c, 8) })
        }
        addView(head)
        addView(scroll, LayoutParams(-1, 0, 1f))
        addView(expand, LayoutParams(-1, Ui.dp(c, 48)))
    }

    fun load(assetKey: String) {
        val o = JSONObject(context.assets.open("code/$assetKey.json").bufferedReader().use { it.readText() })
        val arr = o.getJSONArray("lines")
        lines = (0 until arr.length()).map { i ->
            val l = arr.getJSONObject(i); val t = l.getJSONArray("t")
            Line(l.getInt("n"), l.getInt("m") == 1, (0 until t.length()).map { k -> t.getJSONArray(k).let { it.getString(0)[0] to it.getString(1) } })
        }
        fileName.text = o.getString("file").substringAfter("/sample/")
        range.text = context.getString(R.string.sample_code_range, o.getInt("start"), o.getInt("end"))
        render()
        scroll.scrollTo(0, 0)
    }

    /** 複製的是片段本身（不含 [snippet] 標記行）。 */
    private fun copy() {
        val text = lines.filter { !it.marker }.joinToString("\n") { it.text }
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("snippet", text))
        Toast.makeText(context, R.string.sample_code_copied, Toast.LENGTH_SHORT).show()
    }

    private fun render() {
        val shown = if (collapsed) lines.filter { !it.marker }.take(CORE_LINES) else lines
        val more = collapsed && lines.count { !it.marker } > CORE_LINES
        // 「展開全部」只在直向／窄螢幕出現；收起狀態下片段本來就不超過核心行數時也不顯示
        expand.visibility = if (compact && (more || !collapsed)) View.VISIBLE else View.GONE
        expand.text = context.getString(if (collapsed) R.string.sample_code_expand else R.string.sample_code_collapse) + if (collapsed) " ⌄" else " ⌃"
        ide.visibility = if (compact) View.GONE else View.INVISIBLE
        val w = (shown.maxOfOrNull { it.n } ?: 0).toString().length
        val sb = SpannableStringBuilder()
        for ((i, l) in shown.withIndex()) {
            val start = sb.length
            sb.append("  ").append(l.n.toString().padStart(w)).append("   ")   // 前面兩格：TextView 會裁掉 padding 區，左側色條要畫在字裡
            sb.setSpan(ForegroundColorSpan(0xFF56616E.toInt()), start, start + w + 2, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            for ((k, s) in l.toks) {
                val a = sb.length; sb.append(s)
                sb.setSpan(ForegroundColorSpan(if (l.marker) 0xFF6E7681.toInt() else color(k)), a, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            if (i < shown.size - 1) sb.append('\n')
            if (!l.marker) sb.setSpan(Highlight(Ui.dp(context, 3).toFloat()), start, sb.length, Spanned.SPAN_PARAGRAPH)
        }
        code.text = sb
        code.minWidth = 0
        post { code.minWidth = hsv.width }   // 高亮底色鋪滿整列
    }

    /** [snippet] 範圍的整列底色＋左側色條。 */
    private class Highlight(val bar: Float) : LineBackgroundSpan {
        override fun drawBackground(cv: Canvas, p: Paint, left: Int, right: Int, top: Int, baseline: Int, bottom: Int,
                                    text: CharSequence, start: Int, end: Int, lnum: Int) {
            val keep = p.color
            p.color = 0xFF132230.toInt(); cv.drawRect(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat(), p)
            p.color = V2.ACCENT; cv.drawRect(left.toFloat(), top.toFloat(), left + bar, bottom.toFloat(), p)
            p.color = keep
        }
    }

    companion object {
        const val CORE_LINES = 8
        /** 上色（GitHub 深色系）：k 關鍵字、s 字串、c 註解、n 數字、t 型別、f 呼叫、a 標註、p 其他。 */
        fun color(k: Char) = when (k) {
            'k' -> 0xFFFF7B72.toInt(); 's' -> 0xFFA5D6FF.toInt(); 'c' -> 0xFF8B949E.toInt(); 'n' -> 0xFF79C0FF.toInt()
            't' -> 0xFF79C0FF.toInt(); 'f' -> 0xFFD2A8FF.toInt(); 'a' -> 0xFFFFA657.toInt(); else -> Ui.TEXT
        }
    }
}

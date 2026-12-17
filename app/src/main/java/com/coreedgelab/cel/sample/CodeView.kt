// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.sample

import android.content.Context
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.coreedgelab.cel.diag.Ui
import com.coreedgelab.cel.diag.tr

/**
 * 「看程式碼」：同一件事在 C／Python／.NET／Kotlin 怎麼寫。
 * 片段在 build 時從範例原始碼抽出（[snippet:名稱] 標記，見 app/build.gradle），所以永遠跟範例一致。
 */
class CodeView(c: Context, private val topic: String, private val notes: Map<String, String> = emptyMap()) : LinearLayout(c) {
    private val langs = listOf("c" to "C", "python" to "Python", "dotnet" to ".NET", "kotlin" to "Kotlin")
    private val tabs = LinearLayout(c).apply { orientation = HORIZONTAL }
    private val code = Ui.text(c, "", 11f, Ui.TEXT, mono = true).apply { setTextIsSelectable(true) }
    private val src = Ui.text(c, "", 11f, Ui.DIM)
    // 長行兩種看法：自動換行（預設，窄螢幕也看得完）或不換行＋橫向捲動（保留原本縮排對齊）。
    private val box = android.widget.FrameLayout(c).apply {
        background = Ui.rounded(0xFF0B0F13.toInt(), Ui.dp(c, 8).toFloat())
        setPadding(Ui.dp(c, 10), Ui.dp(c, 8), Ui.dp(c, 10), Ui.dp(c, 8))
    }
    private val hsv = HorizontalScrollView(c).apply { isHorizontalScrollBarEnabled = true; isScrollbarFadingEnabled = false }
    private val wrapBtn = Ui.text(c, "", 12f, Ui.ACCENT, bold = true)
    private var wrap = true

    private fun setWrap(on: Boolean) {
        wrap = on
        (code.parent as? android.view.ViewGroup)?.removeView(code)
        box.removeAllViews(); hsv.removeAllViews()
        if (on) {
            code.setHorizontallyScrolling(false)
            box.addView(code, android.widget.FrameLayout.LayoutParams(-1, -2))
        } else {
            code.setHorizontallyScrolling(true)
            hsv.addView(code, android.widget.FrameLayout.LayoutParams(-2, -2))
            box.addView(hsv, android.widget.FrameLayout.LayoutParams(-1, -2))
        }
        // 可選取的 TextView 會吃掉橫向拖曳 → 不換行模式關掉選取，橫向捲動才拖得動
        code.setTextIsSelectable(on)
        wrapBtn.text = if (on) tr(R.string.sample_wrap) else tr(R.string.sample_scroll)
    }

    init {
        orientation = VERTICAL
        visibility = GONE
        langs.forEach { (k, label) ->
            tabs.addView(Ui.text(c, label, 12f, Ui.DIM, bold = true).apply {
                setPadding(Ui.dp(c, 10), Ui.dp(c, 6), Ui.dp(c, 10), Ui.dp(c, 6))
                tag = k
                setOnClickListener { show(k) }
            })
        }
        tabs.addView(Ui.spacer(c))
        tabs.addView(wrapBtn.apply {
            setPadding(Ui.dp(c, 10), Ui.dp(c, 6), Ui.dp(c, 10), Ui.dp(c, 6))
            setOnClickListener { setWrap(!wrap) }
        })
        addView(tabs, LayoutParams(-1, -2))
        addView(box, LayoutParams(-1, -2))
        setWrap(true)
        addView(src)
        show(if (load("kotlin") != null) "kotlin" else "c")
    }

    private fun load(lang: String): String? = try {
        context.assets.open("snippets/$topic/$lang.txt").bufferedReader().use { it.readText() }
    } catch (e: java.io.IOException) { null }

    private fun show(lang: String) {
        for (i in 0 until tabs.childCount) {
            val t = tabs.getChildAt(i) as? TextView ?: continue
            if (t.tag == null) continue          // 換行切換鈕不是語言分頁
            val on = t.tag == lang
            t.setTextColor(if (on) Ui.ACCENT else Ui.DIM)
            t.background = if (on) Ui.rounded(Ui.LINE, Ui.dp(context, 6).toFloat()) else null
        }
        val s = load(lang)
        code.text = s?.trimEnd() ?: (notes[lang] ?: tr(R.string.sample_no_sample_for_this_language))
        src.text = if (s != null) tr(R.string.sample_extracted_from_the_sample_sources_at) else ""
    }

    fun toggle() { visibility = if (visibility == GONE) VISIBLE else GONE }
}

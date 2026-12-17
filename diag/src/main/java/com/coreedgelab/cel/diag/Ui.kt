// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.diag

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale

/**
 * 介面字串：Android 字串資源，預設英文（res/values/），繁體中文在 res/values-zh-rTW/，跟著裝置語言走。
 * 嵌進客戶 app 時資源隨 :diag（AAR）自動合併；名稱一律 celdiag_ 前綴，不會撞到 app 自己的。Log 訊息不翻（給工程師看）：一律英文，用到字串資源的包在 [logText] 裡。
 * 要先呼叫過 [Cel.init]（[CelDiagView]／[CelDiag] 會自己呼叫）。
 */
internal object L10n {
    @Volatile var ctx: Context? = null
    @Volatile var en: Context? = null
    val english = ThreadLocal<Boolean>()
}

fun tr(id: Int, vararg args: Any?): String {
    val base = L10n.ctx ?: throw IllegalStateException("Cel.init(context) has not been called")
    val c = if (L10n.english.get() == true) englishContext(base) else base
    return if (args.isEmpty()) c.getString(id) else c.getString(id, *args)
}

private fun englishContext(base: Context): Context = L10n.en ?: base.createConfigurationContext(
    Configuration(base.resources.configuration).apply { setLocale(Locale.ENGLISH) }).also { L10n.en = it }

/**
 * Log messages are always English, whatever the device or app language (the screen follows the language; logcat does not).
 * Every [tr] inside [block] on this thread reads the English resources (res/values/).
 */
fun <T> logText(block: () -> T): T {
    val prev = L10n.english.get()
    L10n.english.set(true)
    try { return block() } finally { if (prev == null) L10n.english.remove() else L10n.english.set(prev) }
}

/** 程式化畫面的小工具（不依賴 AndroidX／Material，嵌進客戶 app 不會拉進額外相依）。 */
object Ui {
    const val BG = 0xFF0F1419.toInt()
    const val CARD = 0xFF1A2129.toInt()
    const val LINE = 0xFF2A3440.toInt()
    const val TEXT = 0xFFE6EDF3.toInt()
    const val DIM = 0xFF8B98A5.toInt()
    const val ACCENT = 0xFF4FB3BF.toInt()
    const val OK = 0xFF3FB950.toInt()
    const val WARN = 0xFFD29922.toInt()
    const val BAD = 0xFFF85149.toInt()
    const val SIM = 0xFFDB8B3A.toInt()

    fun dp(c: Context, v: Number) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), c.resources.displayMetrics).toInt()

    fun rounded(color: Int, radiusPx: Float, stroke: Int = 0, strokeColor: Int = 0) = GradientDrawable().apply {
        setColor(color); cornerRadius = radiusPx
        if (stroke > 0) setStroke(stroke, strokeColor)
    }

    fun text(c: Context, s: CharSequence = "", size: Float = 14f, color: Int = TEXT, bold: Boolean = false, mono: Boolean = false) =
        TextView(c).apply {
            text = s; textSize = size; setTextColor(color)
            typeface = when {
                mono -> Typeface.MONOSPACE
                bold -> Typeface.DEFAULT_BOLD
                else -> Typeface.DEFAULT
            }
        }

    /** 角落的小徽章：「實機」綠、「模擬」橘、「未授權」紅。 */
    fun badge(c: Context) = TextView(c).apply {
        textSize = 11f; setTextColor(Color.BLACK); typeface = Typeface.DEFAULT_BOLD
        setPadding(dp(c, 8), dp(c, 2), dp(c, 8), dp(c, 2))
    }

    fun setBadge(v: TextView, label: String, color: Int) {
        v.text = label; v.background = rounded(color, dp(v.context, 10).toFloat())
    }

    fun button(c: Context, label: String, onClick: (View) -> Unit) = Button(c).apply {
        text = label; isAllCaps = false; textSize = 13f; setTextColor(TEXT)
        background = rounded(LINE, dp(c, 8).toFloat())
        minHeight = dp(c, 36); minimumHeight = dp(c, 36)
        setPadding(dp(c, 12), 0, dp(c, 12), 0)
        setOnClickListener(onClick)
    }

    fun row(c: Context, vararg vs: View, gap: Int = 8) = LinearLayout(c).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        vs.forEachIndexed { i, v ->
            val lp = (v.layoutParams as? LinearLayout.LayoutParams)?.takeIf { it.weight > 0f }
                ?: LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            if (i > 0) lp.leftMargin = dp(c, gap)
            addView(v, lp)
        }
    }

    fun spacer(c: Context) = View(c).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) }

    /** 一張卡片：標題列（標題＋徽章）＋內容。回傳 (卡片, 內容容器, 徽章)。 */
    class Card(c: Context, title: String) {
        val root = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(CARD, dp(c, 14).toFloat(), 1, LINE)
            setPadding(dp(c, 14), dp(c, 12), dp(c, 14), dp(c, 14))
        }
        val badge = badge(c)
        val body = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        val status = text(c, "", 12f, DIM).apply {
            visibility = View.GONE   // 沒有說明文字時不佔空間
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, n: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, n: Int) {}
                override fun afterTextChanged(s: android.text.Editable?) { visibility = if (s.isNullOrEmpty()) View.GONE else View.VISIBLE }
            })
        }

        init {
            val head = LinearLayout(c).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                addView(text(c, title, 16f, TEXT, bold = true))
                addView(spacer(c))
                addView(badge)
            }
            root.addView(head)
            root.addView(status, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(c, 2) })
            root.addView(body, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(c, 8) })
        }

        fun source(s: Cel.Svc<*>) = source(s.source, s.why)
        fun source(src: Cel.Source, why: String) {
            setBadge(badge, src.label, if (src == Cel.Source.REAL) OK else SIM)
            status.text = why
        }
        fun denied(msg: String) { setBadge(badge, tr(R.string.celdiag_not_authorized_2), BAD); status.text = msg }
    }
}

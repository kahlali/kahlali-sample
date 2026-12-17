// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.sample.topic

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.os.LocaleList
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.coreedgelab.cel.diag.Cel
import com.coreedgelab.cel.diag.Ui
import com.coreedgelab.cel.sample.R
import java.util.Locale

/** v2 畫面的共同樣式：深色、燈號三態（●實機／○模擬／–不支援，形狀＋顏色雙編碼）、頂列。 */
object V2 {
    const val BG = 0xFF0F1419.toInt()
    const val PANEL = 0xFF0B1015.toInt()
    const val ROW = 0xFF161D25.toInt()
    const val LINE = 0xFF2A3440.toInt()
    const val REAL = 0xFF3FB950.toInt()
    const val SIM = 0xFFE3A23B.toInt()
    const val NA = 0xFF8B98A5.toInt()
    const val ACCENT = 0xFF56D4C2.toInt()

    enum class Lamp { REAL, SIM, NA }

    fun isZh(c: Context) = c.resources.configuration.locales[0].language == "zh"

    /** 版面：寬 ≥ 840 dp 且橫向＝左右排；其他（直向或窄）＝上下排。 */
    fun wide(c: Context): Boolean = c.resources.configuration.let { it.screenWidthDp >= 840 && it.orientation == Configuration.ORIENTATION_LANDSCAPE }

    /** 「中｜EN」：切 app 語言（Android 13 起的每個 app 語言設定；畫面會重建）。 */
    fun toggleLanguage(a: Activity) {
        a.getSystemService(LocaleManager::class.java).applicationLocales =
            LocaleList.forLanguageTags(if (isZh(a)) "en" else "zh-TW")
    }

    fun pill(c: Context, child: View) = LinearLayout(c).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        background = Ui.rounded(0xFF141A21.toInt(), Ui.dp(c, 20).toFloat(), 1, LINE)
        setPadding(Ui.dp(c, 14), 0, Ui.dp(c, 14), 0); minimumHeight = Ui.dp(c, 40)
        addView(child)
    }

    /** 燈號：●實心綠＝實機、○空心琥珀＝模擬、–灰＝不支援。 */
    class LampView(c: Context) : View(c) {
        var lamp = Lamp.NA; set(v) { field = v; invalidate() }
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(cv: Canvas) {
            val r = minOf(width, height) / 2f * 0.62f; val cx = width / 2f; val cy = height / 2f
            when (lamp) {
                Lamp.REAL -> { p.style = Paint.Style.FILL; p.color = REAL; cv.drawCircle(cx, cy, r, p) }
                Lamp.SIM -> { p.style = Paint.Style.STROKE; p.strokeWidth = r * 0.45f; p.color = SIM; cv.drawCircle(cx, cy, r * 0.8f, p) }
                Lamp.NA -> { p.style = Paint.Style.FILL; p.color = NA; cv.drawRoundRect(cx - r, cy - r * 0.22f, cx + r, cy + r * 0.22f, 2f, 2f, p) }
            }
        }
    }

    fun lampLabel(c: Context, l: Lamp) = c.getString(when (l) { Lamp.REAL -> R.string.sample_lamp_real; Lamp.SIM -> R.string.sample_lamp_sim; Lamp.NA -> R.string.sample_lamp_na })

    /** 一盞燈＋文字。 */
    fun lampRow(c: Context, lamp: Lamp, text: String, size: Float = 13f): LinearLayout = LinearLayout(c).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        addView(LampView(c).also { it.lamp = lamp }, LinearLayout.LayoutParams(Ui.dp(c, 16), Ui.dp(c, 16)))
        addView(Ui.text(c, text, size, Ui.TEXT), LinearLayout.LayoutParams(-2, -2).apply { leftMargin = Ui.dp(c, 6) })
    }

    fun outlineButton(c: Context, label: String, color: Int, onClick: () -> Unit) = TextView(c).apply {
        text = label; textSize = 15f; setTextColor(color); gravity = Gravity.CENTER
        background = Ui.rounded(0x00000000, Ui.dp(c, 24).toFloat(), Ui.dp(c, 2), color)
        setPadding(Ui.dp(c, 22), 0, Ui.dp(c, 22), 0); isClickable = true; setOnClickListener { onClick() }
    }

    fun textButton(c: Context, label: String, onClick: () -> Unit) = TextView(c).apply {
        text = label; textSize = 14f; setTextColor(ACCENT); gravity = Gravity.CENTER
        setPadding(Ui.dp(c, 16), 0, Ui.dp(c, 16), 0); isClickable = true; setOnClickListener { onClick() }
    }

    /** 左側色條卡（各類別數量）。 */
    fun barCard(c: Context, color: Int): Drawable = object : Drawable() {
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = 0xFF141A21.toInt() }
        val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = LINE; style = Paint.Style.STROKE; strokeWidth = Ui.dp(c, 1).toFloat() }
        val bar = Paint().apply { this.color = color }
        override fun draw(cv: Canvas) {
            val r = RectF(bounds); val rad = Ui.dp(c, 6).toFloat()
            cv.drawRoundRect(r, rad, rad, bg); cv.drawRoundRect(r, rad, rad, edge)
            cv.drawRect(r.left, r.top, r.left + Ui.dp(c, 3), r.bottom, bar)
        }
        override fun setAlpha(a: Int) {}
        override fun setColorFilter(f: ColorFilter?) {}
        @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
    }

    /** 虛線框（沒有相機、社群版的鎖頭列）。 */
    fun dashed(c: Context): Drawable = object : Drawable() {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF3A4654.toInt(); style = Paint.Style.STROKE; strokeWidth = Ui.dp(c, 1.5f).toFloat()
            pathEffect = DashPathEffect(floatArrayOf(Ui.dp(c, 6).toFloat(), Ui.dp(c, 5).toFloat()), 0f)
        }
        override fun draw(cv: Canvas) {
            val r = RectF(bounds).apply { inset(p.strokeWidth, p.strokeWidth) }
            cv.drawRoundRect(r, Ui.dp(c, 10).toFloat(), Ui.dp(c, 10).toFloat(), p)
        }
        override fun setAlpha(a: Int) {}
        override fun setColorFilter(f: ColorFilter?) {}
        @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
    }

    /**
     * 頂列：‹（有 onBack 才有）、標題、副標、右側「Kahlali 平台」燈與「中｜EN」。平台燈在背景執行緒查（[Cel.platformPresent]）。
     */
    fun topBar(a: Activity, title: String, sub: String, onBack: (() -> Unit)?): LinearLayout {
        val c: Context = a
        val bar = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.dp(c, if (onBack != null) 8 else 24), 0, Ui.dp(c, 16), 0); minimumHeight = Ui.dp(c, 64)
        }
        if (onBack != null) bar.addView(TextView(c).apply {
            text = "‹"; textSize = 28f; setTextColor(Ui.TEXT); gravity = Gravity.CENTER
            contentDescription = c.getString(R.string.sample_nav_back); setOnClickListener { onBack() }
        }, LinearLayout.LayoutParams(Ui.dp(c, 48), Ui.dp(c, 48)))
        bar.addView(Ui.text(c, title, 20f, Ui.TEXT, bold = true).apply { maxLines = 1 })
        val subView = Ui.text(c, sub, 13f, Ui.DIM).apply { maxLines = 1 }
        bar.addView(subView, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = Ui.dp(c, 20) })
        val lamp = LampView(c)
        val lampText = Ui.text(c, c.getString(R.string.sample_platform_checking), 13f, Ui.TEXT).apply { maxLines = 1 }
        val lampPill = pill(c, LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(lamp, LinearLayout.LayoutParams(Ui.dp(c, 16), Ui.dp(c, 16)))
            addView(lampText, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = Ui.dp(c, 6) })
        })
        bar.addView(lampPill)
        val lang = pill(c, Ui.text(c, if (isZh(c)) "中 ｜ EN" else "EN ｜ 中", 13f, Ui.DIM)).apply {
            isClickable = true; contentDescription = c.getString(R.string.sample_switch_language)
            setOnClickListener { toggleLanguage(a) }
        }
        bar.addView(lang, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = Ui.dp(c, 10) })
        if (!wide(c)) subView.visibility = View.INVISIBLE   // 窄螢幕不顯示副標，但保留它的伸縮空間（右側燈號靠右）
        Thread {
            val present = Cel.platformPresent()
            a.runOnUiThread {
                lamp.lamp = if (present) Lamp.REAL else Lamp.SIM
                lampText.text = c.getString(if (present) R.string.sample_platform_connected else R.string.sample_platform_sim)
            }
        }.start()
        return bar
    }

    fun divider(c: Context) = View(c).apply { setBackgroundColor(LINE) }

    // ── 分類小標（topics.json 的 kind）：standard＝「標準 Android」、lali＝「Kahlali 加值」、mixed＝兩個都顯示 ──

    /** 這個 kind 要顯示哪些小標（"standard"／"lali"）。 */
    fun kindTags(kind: String): List<String> = when (kind) { "standard" -> listOf("standard"); "lali" -> listOf("lali"); else -> listOf("standard", "lali") }

    fun kindLabel(c: Context, tag: String) = c.getString(if (tag == "standard") R.string.sample_kind_standard else R.string.sample_kind_extras)

    /** 一個小標（細框、11 sp、淡字）。 */
    fun kindTag(c: Context, tag: String): TextView = Ui.text(c, kindLabel(c, tag), 11f, Ui.DIM).apply {
        background = Ui.rounded(0x00000000, Ui.dp(c, 10).toFloat(), 1, LINE)
        setPadding(Ui.dp(c, 8), Ui.dp(c, 2), Ui.dp(c, 8), Ui.dp(c, 2)); maxLines = 1
    }

    /** 首頁列的小標組：vertical＝上下疊（寬螢幕右側一欄，靠右對齊）、否則一排。 */
    fun kindTags(c: Context, kind: String, vertical: Boolean): LinearLayout = LinearLayout(c).apply {
        orientation = if (vertical) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        gravity = if (vertical) Gravity.END or Gravity.CENTER_VERTICAL else Gravity.CENTER_VERTICAL
        contentDescription = kindTags(kind).joinToString(" + ") { kindLabel(c, it) }
        kindTags(kind).forEachIndexed { i, t ->
            addView(kindTag(c, t), LinearLayout.LayoutParams(-2, -2).apply {
                if (i > 0) { if (vertical) topMargin = Ui.dp(c, 4) else leftMargin = Ui.dp(c, 6) }
                if (vertical) gravity = Gravity.END
            })
        }
    }

    /**
     * 主題頁頂端說明：每段一列「小標＋說明」（標準 Android 做得到什麼／Kahlali 多做了什麼），文字是 topics.json 的 basis_standard／basis_lali。
     */
    fun basisStrip(c: Context, standard: String?, lali: String?): LinearLayout = LinearLayout(c).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(Ui.dp(c, 24), Ui.dp(c, 6), Ui.dp(c, 24), Ui.dp(c, 6))
        listOf("standard" to standard, "lali" to lali).filter { it.second != null }.forEachIndexed { i, (tag, text) ->
            addView(LinearLayout(c).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.TOP
                addView(android.widget.FrameLayout(c).apply { addView(kindTag(c, tag), android.widget.FrameLayout.LayoutParams(-2, -2)) }, LinearLayout.LayoutParams(Ui.dp(c, 124), -2))   // 固定欄寬，說明文字對齊
                addView(Ui.text(c, text!!, 13f, 0xFFB5C0CB.toInt()), LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = Ui.dp(c, 10) })
            }, LinearLayout.LayoutParams(-1, -2).apply { if (i > 0) topMargin = Ui.dp(c, 4) })
        }
    }
}

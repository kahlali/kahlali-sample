// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.sample.topic

import android.app.Activity
import android.app.AlertDialog
import android.app.Presentation
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.coreedgelab.cel.diag.Ui
import com.coreedgelab.cel.sample.R

/**
 * 主題頁外殼（左程式、右結果）：頂列 → 子主題膠囊 → 程式區（[CodePane]）｜結果區（呼叫端放進 [result]）。
 * 橫向且寬 ≥ 840 dp：左右排；直向／窄：上下排（結果在上約 55%、程式在下可捲、只顯示核心行）。
 * 旋轉時 Activity 不重建（manifest configChanges），呼叫端在 onConfigurationChanged 呼叫 [layout]：
 * 同一組 View 換位置，子主題、捲動位置、相機與偵測器都不用重來。
 *
 * - 分隔線可拖曳（左右排拖寬度、上下排拖高度），比例記在 SharedPreferences（兩種排法各記一份）。
 * - 「全螢幕結果」：收起程式區，結果佔滿；再按還原。
 * - 第二螢幕：DisplayManager 偵測到另一個 display（HDMI、overlay display、scrcpy --new-display 的虛擬螢幕）時，
 *   結果區右上多「移到另一個螢幕」：用 [Presentation] 把結果 View 搬過去，主螢幕留程式＋子主題；
 *   那個螢幕消失（或 Presentation 被系統關掉）就自動搬回來。沒有第二螢幕時按鈕不顯示。
 * - 不做系統分割畫面／自由視窗：鎖定模式（LockTask）只放行受管 app 單一工作，系統多視窗在鎖定時被擋，
 *   所以分欄、全螢幕、第二螢幕都在 app 自己的視窗裡做，鎖定與容器都一樣能用。
 * 呼叫端在 onResume／onPause 呼叫 [start]／[stop]。
 */
class TopicShell(private val a: Activity, val topic: Topic, private val onSub: (Topic.Sub) -> Unit) {
    val result = FrameLayout(a)
    val code = CodePane(a)
    /** 「?」的內容：這頁用了哪個 API、最低 SDK 版、回傳原文（呼叫端提供）。 */
    var help: () -> String = { "" }
    var sub: Topic.Sub = topic.subtopics.first(); private set
    private val chips = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    private val chipScroll = HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled = false; addView(chips) }
    private val resultBox = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
    /** 結果 View 平常住在這裡；搬到第二螢幕時這裡換成 [awayCard]。 */
    private val holder = FrameLayout(a)
    private val prefs = a.getSharedPreferences("topic_shell", Context.MODE_PRIVATE)
    private var codeHidden = false
    private val fullBtn = V2.textButton(a, "") { codeHidden = !codeHidden; layout() }.apply { minHeight = Ui.dp(a, 40) }
    private val moveBtn = V2.textButton(a, "⇱ " + a.getString(R.string.sample_move_to_display)) { moveToSecondDisplay() }.apply {
        minHeight = Ui.dp(a, 40); visibility = View.GONE
    }
    private val dm = a.getSystemService(DisplayManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private var pres: Presentation? = null
    private val awayText = Ui.text(a, "", 15f, Ui.TEXT).apply { gravity = Gravity.CENTER }
    private val awayCard = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; background = V2.dashed(a)
        addView(awayText)
        addView(V2.outlineButton(a, a.getString(R.string.sample_bring_back), V2.ACCENT) { bringBack() },
            LinearLayout.LayoutParams(-2, Ui.dp(a, 48)).apply { topMargin = Ui.dp(a, 16) })
    }

    init {
        val head = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(Ui.text(a, a.getString(R.string.sample_result), 14f, Ui.TEXT))
            addView(Ui.spacer(a))
            addView(moveBtn); addView(fullBtn)
            addView(TextView(a).apply {
                text = "?"; textSize = 15f; setTextColor(Ui.TEXT); gravity = Gravity.CENTER; typeface = android.graphics.Typeface.DEFAULT_BOLD
                background = Ui.rounded(0xFF1E2833.toInt(), Ui.dp(a, 20).toFloat(), 1, V2.LINE)
                contentDescription = a.getString(R.string.sample_help); setOnClickListener { showHelp() }
            }, LinearLayout.LayoutParams(Ui.dp(a, 40), Ui.dp(a, 40)))
        }
        resultBox.addView(head, LinearLayout.LayoutParams(-1, Ui.dp(a, 44)))
        holder.addView(result)
        resultBox.addView(holder, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = Ui.dp(a, 4) })
        renderChips()
    }

    private fun renderChips() {
        chips.removeAllViews()
        topic.subtopics.forEachIndexed { i, s ->
            val on = s.id == sub.id
            chips.addView(TextView(a).apply {
                text = chipText(s); textSize = 14f; gravity = Gravity.CENTER
                setTextColor(if (on) Ui.TEXT else Ui.DIM); typeface = if (on) android.graphics.Typeface.DEFAULT_BOLD else android.graphics.Typeface.DEFAULT
                background = Ui.rounded(if (on) 0xFF1B2B33.toInt() else 0x00000000, Ui.dp(a, 20).toFloat(), Ui.dp(a, if (on) 2 else 1), if (on) V2.ACCENT else V2.LINE)
                setPadding(Ui.dp(a, 16), 0, Ui.dp(a, 16), 0)
                setOnClickListener { select(s) }
            }, LinearLayout.LayoutParams(-2, Ui.dp(a, 40)).apply { if (i > 0) leftMargin = Ui.dp(a, 8) })
        }
    }

    /** 子主題名；分類跟主題不同（mixed 主題底下只有一部分是標準／Kahlali）時，後面加小字分類。 */
    private fun chipText(s: Topic.Sub): CharSequence {
        val name = topic.subTitle(a, s.id)
        if (s.kind == topic.kind) return name
        val tag = V2.kindTags(s.kind).joinToString("＋") { V2.kindLabel(a, it) }
        return android.text.SpannableString("$name · $tag").apply {
            val st = name.length
            setSpan(android.text.style.RelativeSizeSpan(0.78f), st, length, 0)
            setSpan(android.text.style.ForegroundColorSpan(Ui.DIM), st, length, 0)
        }
    }

    fun select(s: Topic.Sub) {
        sub = s; renderChips()
        code.load("${topic.id}_${s.id}")
        onSub(s)
    }

    fun selectById(id: String?) { select(topic.subtopics.firstOrNull { it.id == id } ?: topic.subtopics.first()) }

    private fun showHelp() {
        AlertDialog.Builder(a, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(topic.title(a) + " · " + topic.subTitle(a, sub.id))
            .setMessage(a.getString(R.string.sample_help_body, topic.subApi(a, sub.id), sub.minSdk, sub.file) + help().let { if (it.isEmpty()) "" else "\n\n$it" })
            .setPositiveButton(android.R.string.ok, null).show()
    }

    private fun detach(v: View) { (v.parent as? ViewGroup)?.removeView(v) }

    /** 依目前方向／寬度擺放（第一次、每次 onConfigurationChanged、切換全螢幕結果時呼叫）。 */
    fun layout() {
        listOf<View>(chipScroll, code, resultBox).forEach(::detach)
        val wide = V2.wide(a)
        code.compact = !wide
        fullBtn.text = if (codeHidden) "⤡ " + a.getString(R.string.sample_topic_show_code) else "⤢ " + a.getString(R.string.sample_full_result)
        val root = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(V2.BG); fitsSystemWindows = true }
        root.addView(V2.topBar(a, topic.title(a), "", onBack = { a.finish() }))
        root.addView(V2.divider(a), LinearLayout.LayoutParams(-1, 1))
        root.addView(V2.basisStrip(a, topic.basisStandard(a), topic.basisLali(a)))   // 標準 Android 做得到什麼／Kahlali 多做了什麼
        root.addView(V2.divider(a), LinearLayout.LayoutParams(-1, 1))
        val chipRow = FrameLayout(a).apply {
            setPadding(Ui.dp(a, 20), Ui.dp(a, 12), Ui.dp(a, 16), Ui.dp(a, 8)); addView(chipScroll, FrameLayout.LayoutParams(-2, -2))
        }
        if (codeHidden) {
            // 全螢幕結果：子主題膠囊移到結果上方，程式區與分隔線不顯示
            root.addView(LinearLayout(a).apply {
                orientation = LinearLayout.VERTICAL; setPadding(Ui.dp(a, 12), 0, Ui.dp(a, 12), Ui.dp(a, 8))
                addView(chipRow); addView(resultBox, LinearLayout.LayoutParams(-1, 0, 1f))
            }, LinearLayout.LayoutParams(-1, 0, 1f))
        } else if (wide) {
            val left = LinearLayout(a).apply {
                orientation = LinearLayout.VERTICAL; setBackgroundColor(V2.PANEL)
                addView(chipRow); addView(V2.divider(a), LinearLayout.LayoutParams(-1, 1))
                addView(code, LinearLayout.LayoutParams(-1, 0, 1f))
            }
            val right = FrameLayout(a).apply {
                setPadding(Ui.dp(a, 24), Ui.dp(a, 8), Ui.dp(a, 24), Ui.dp(a, 16)); addView(resultBox, fill())   // 重新給 LayoutParams：從上下排／全螢幕搬過來的是 (match, 0, weight)
            }
            val f = prefs.getFloat(KEY_WIDE, 600f / 1280f)
            val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(left, LinearLayout.LayoutParams(0, -1, f))
            row.addView(Splitter(a, row, left, right, vertical = false, key = KEY_WIDE), LinearLayout.LayoutParams(Ui.dp(a, 12), -1))
            row.addView(right, LinearLayout.LayoutParams(0, -1, 1f - f))
            root.addView(row, LinearLayout.LayoutParams(-1, 0, 1f))
        } else {
            val top = LinearLayout(a).apply {
                orientation = LinearLayout.VERTICAL; setPadding(Ui.dp(a, 12), 0, Ui.dp(a, 12), Ui.dp(a, 8))
                addView(chipRow); addView(resultBox, LinearLayout.LayoutParams(-1, 0, 1f))
            }
            code.setBackgroundColor(V2.PANEL)
            val f = prefs.getFloat(KEY_TALL, 0.55f)
            val col = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
            col.addView(top, LinearLayout.LayoutParams(-1, 0, f))
            col.addView(Splitter(a, col, top, code, vertical = true, key = KEY_TALL), LinearLayout.LayoutParams(-1, Ui.dp(a, 12)))
            col.addView(code, LinearLayout.LayoutParams(-1, 0, 1f - f))
            root.addView(col, LinearLayout.LayoutParams(-1, 0, 1f))
        }
        a.setContentView(root)
    }

    /**
     * 可拖曳的分隔線：拖動時直接改兩邊的 weight（first＝左／上），放開時把比例記起來。比例限制在 0.2–0.8，
     * 兩邊都不會被拖到看不見。觸控區 12 dp，畫面上只有 1 px 線＋中間三點把手。
     */
    private inner class Splitter(c: Context, val parentRow: LinearLayout, val first: View, val second: View,
                                 val vertical: Boolean, val key: String) : View(c) {
        private val line = Paint().apply { color = V2.LINE }
        private val grip = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF5B6B7D.toInt() }
        private var frac = prefs.getFloat(key, if (vertical) 0.55f else 600f / 1280f)
        init { contentDescription = c.getString(R.string.sample_drag_divider) }

        override fun onDraw(cv: Canvas) {
            val d = Ui.dp(context, 1).toFloat()
            if (vertical) {
                cv.drawRect(0f, height / 2f - d / 2, width.toFloat(), height / 2f + d / 2, line)
                for (k in -1..1) cv.drawCircle(width / 2f + k * 8 * d, height / 2f, 2 * d, grip)
            } else {
                cv.drawRect(width / 2f - d / 2, 0f, width / 2f + d / 2, height.toFloat(), line)
                for (k in -1..1) cv.drawCircle(width / 2f, height / 2f + k * 8 * d, 2 * d, grip)
            }
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { parent.requestDisallowInterceptTouchEvent(true); return true }
                MotionEvent.ACTION_MOVE -> {
                    val loc = IntArray(2); parentRow.getLocationOnScreen(loc)
                    val total = (if (vertical) parentRow.height else parentRow.width) - (if (vertical) height else width)
                    if (total <= 0) return true
                    val pos = if (vertical) e.rawY - loc[1] - height / 2f else e.rawX - loc[0] - width / 2f
                    frac = (pos / total).coerceIn(0.2f, 0.8f)
                    (first.layoutParams as LinearLayout.LayoutParams).weight = frac
                    (second.layoutParams as LinearLayout.LayoutParams).weight = 1f - frac
                    parentRow.requestLayout(); return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { prefs.edit().putFloat(key, frac).apply(); return true }
            }
            return super.onTouchEvent(e)
        }
    }

    // ── 第二螢幕 ──────────────────────────────────────────────────────────────────────────────────

    /** onResume：開始監看 display 增減。 */
    fun start() { dm.registerDisplayListener(displays, main); refreshMove() }

    /** onPause：停止監看；結果在第二螢幕的話先收回來（相機也會在 onPause 停）。 */
    fun stop() { dm.unregisterDisplayListener(displays); bringBack() }

    private val displays = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(id: Int) = refreshMove()
        override fun onDisplayChanged(id: Int) = refreshMove()
        override fun onDisplayRemoved(id: Int) { if (pres?.display?.displayId == id) bringBack(); refreshMove() }
    }

    /** 主螢幕以外、亮著的 display（HDMI、overlay、scrcpy --new-display 等）；第一個就用它。 */
    private fun secondDisplay(): Display? =
        dm.displays.firstOrNull { it.displayId != Display.DEFAULT_DISPLAY && it.state != Display.STATE_OFF }

    private fun refreshMove() { moveBtn.visibility = if (pres == null && secondDisplay() != null) View.VISIBLE else View.GONE }

    private fun moveToSecondDisplay() {
        val d = secondDisplay() ?: return refreshMove()
        val p = ResultPresentation(d)
        detach(result)
        try { p.show() } catch (e: WindowManager.InvalidDisplayException) {
            detach(result); holder.addView(result, fill())
            android.widget.Toast.makeText(a, a.getString(R.string.sample_move_failed, e.message), android.widget.Toast.LENGTH_LONG).show()
            return
        }
        pres = p
        awayText.text = a.getString(R.string.sample_result_away, d.name, d.displayId)
        holder.addView(awayCard, fill())
        refreshMove()
    }

    /** 從第二螢幕收回（按「收回」、那個螢幕消失、Presentation 被系統關掉、或 onPause）。 */
    fun bringBack() {
        val p = pres ?: return
        pres = null
        p.setOnDismissListener(null)
        detach(result); detach(awayCard)
        try { p.dismiss() } catch (_: Exception) {}
        holder.addView(result, fill())   // 一定要給新的 LayoutParams：沿用第二螢幕那邊的 (match, 0, weight) 會變成高度 0
        refreshMove()
    }

    /** 第二螢幕上的內容：主題名＋結果（同一組 View，搬過去而不是複製，相機與偵測不中斷）。 */
    private inner class ResultPresentation(d: Display) : Presentation(a, d) {
        override fun onCreate(b: Bundle?) {
            super.onCreate(b)
            setContentView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL; setBackgroundColor(V2.BG)
                setPadding(Ui.dp(a, 24), Ui.dp(a, 16), Ui.dp(a, 24), Ui.dp(a, 16))
                addView(Ui.text(a, topic.title(a) + " · " + a.getString(R.string.sample_result), 18f, Ui.TEXT, bold = true))
                addView(result, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = Ui.dp(a, 12) })
            })
            setOnDismissListener { main.post { bringBack() } }   // 系統關掉（例：螢幕被移除）也收回
        }
    }

    private fun fill() = FrameLayout.LayoutParams(-1, -1)

    companion object {
        private const val KEY_WIDE = "split_wide"
        private const val KEY_TALL = "split_tall"
    }
}

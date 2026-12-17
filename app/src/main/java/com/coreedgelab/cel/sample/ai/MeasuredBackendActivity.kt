// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.sample.ai

import android.app.Activity
import android.content.res.Configuration
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.coreedgelab.cel.diag.AccelReport
import com.coreedgelab.cel.diag.AccelStep
import com.coreedgelab.cel.diag.Cel
import com.coreedgelab.cel.diag.GpuInfo
import com.coreedgelab.cel.diag.Ui
import com.coreedgelab.cel.sample.AiLane
import com.coreedgelab.cel.sample.ChoiceCache
import com.coreedgelab.cel.sample.Detector
import com.coreedgelab.cel.sample.R
import com.coreedgelab.cel.sample.topic.TopicShell
import com.coreedgelab.cel.sample.topic.Topics
import com.coreedgelab.cel.sample.topic.V2

/**
 * 主題「AI 加速器選擇」：每個加速器（NPU／GPU／CPU）都實際建起來、暖機、量中位數，再選；結果存快取，下次直接用。
 * 量測核心在 [Detector.create]（判斷規則 BackendPick、快取 ChoiceCache），這個 Activity 只負責「呼叫＋把結果畫成表」，
 * 所以可以整個檔抄走：把 Detector 換成你自己的模型類別，表格照樣讀 [AccelReport.steps]。
 * 左邊程式區是 [snippet:measure]／[snippet:cache] 兩段（build 時切出）。
 */
class MeasuredBackendActivity : Activity() {
    private lateinit var shell: TopicShell
    private val status by lazy { Ui.text(this, "", 15f, Ui.TEXT, bold = true) }
    private val env by lazy { Ui.text(this, "", 12f, Ui.DIM) }
    private val table by lazy { LinearLayout(this).apply { orientation = LinearLayout.VERTICAL } }
    private val decision by lazy { Ui.text(this, "", 13f, Ui.TEXT) }
    private val cacheLine by lazy { Ui.text(this, "", 13f, Ui.DIM) }
    /**
     * Measuring, building and closing the Detector all go on this one queue ([AiLane], one thread for the whole page).
     * Before, onResume started a new thread and onPause queued "close" on the old one: a quick pause → resume let both
     * threads close the same Detector (XNNPACK delegate deleted twice, native abort; same bug as the dashboard, SMP-086).
     */
    private val ai = AiLane("accel")
    /** Between onResume and onPause: only then is new work queued. */
    @Volatile private var aiOpen = false
    @Volatile private var det: Detector? = null

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Cel.init(this)
        window.statusBarColor = V2.BG; window.navigationBarColor = V2.BG
        shell = TopicShell(this, Topics.get(this, "accel")) { s -> if (aiOpen) run(remeasure = s.id == "measure") }
        shell.help = { det?.report?.logLines?.takeLast(8)?.joinToString("\n") ?: "" }
        val c = this
        shell.result.addView(ScrollView(this).apply {
            addView(LinearLayout(c).apply {
                orientation = LinearLayout.VERTICAL
                addView(status); addView(env, LinearLayout.LayoutParams(-1, -2).apply { topMargin = Ui.dp(c, 4) })
                addView(table, LinearLayout.LayoutParams(-1, -2).apply { topMargin = Ui.dp(c, 12) })
                addView(decision, LinearLayout.LayoutParams(-1, -2).apply { topMargin = Ui.dp(c, 12) })
                addView(cacheLine, LinearLayout.LayoutParams(-1, -2).apply { topMargin = Ui.dp(c, 6) })
                addView(Ui.row(c,
                    V2.outlineButton(c, "↻ " + getString(R.string.sample_accel_remeasure), V2.ACCENT) { shell.selectById("measure") },
                    V2.outlineButton(c, getString(R.string.sample_accel_use_cache), V2.ACCENT) { shell.selectById("cache") },
                    V2.textButton(c, getString(R.string.sample_accel_clear_cache)) { ChoiceCache.clear(c); cacheLine.text = getString(R.string.sample_accel_cache_cleared) },
                ).apply { minimumHeight = Ui.dp(c, 48) }, LinearLayout.LayoutParams(-1, Ui.dp(c, 48)).apply { topMargin = Ui.dp(c, 16) })
            })
        })
        shell.layout()
        shell.selectById(b?.getString("sub") ?: "measure")
    }

    override fun onSaveInstanceState(out: Bundle) { super.onSaveInstanceState(out); out.putString("sub", shell.sub.id) }

    override fun onConfigurationChanged(c: Configuration) { super.onConfigurationChanged(c); shell.layout() }

    override fun onResume() {
        super.onResume()
        aiOpen = true
        run(remeasure = shell.sub.id == "measure")
        shell.start()
    }

    override fun onPause() {
        shell.stop()
        aiOpen = false
        ai.post { det?.close(); det = null }   // same queue: after a measurement in progress, before the next onResume's build
        super.onPause()
    }

    override fun onDestroy() { ai.shutdown(); super.onDestroy() }   // the close queued by onPause still runs, then the thread ends

    /** 在 ai 執行緒建偵測器（量或讀快取），畫面只在 UI 執行緒更新。 */
    private fun run(remeasure: Boolean) {
        if (!aiOpen) return
        status.text = getString(R.string.sample_detect_measuring); table.removeAllViews(); decision.text = ""; cacheLine.text = ""
        ai.post {
            det?.close(); det = null
            try {
                val t0 = SystemClock.elapsedRealtime()
                val d = if (remeasure) {
                    // [snippet:measure]
                    // Every candidate really runs: build the delegate → warm up → median of 3–10 runs; a GPU that is far too slow is dropped early (start-up isn't held up)
                    // Keep the fastest median; an accelerator less than 10% slower than the CPU still wins (inference stays off the CPU)
                    val d = Detector.create(this, pref = null, remeasure = true)   // remeasure: ignore the cache, measure everything again
                    for (s in d.report.steps)                                       // one row per candidate: its median or why it can't be used
                        Log.i(Cel.TAG, "${s.title}: ${s.state}, median ${s.medianMs ?: "-"} ms (${s.samples}×)")
                    // [/snippet]
                    d
                } else {
                    // [snippet:cache]
                    // From the second start: same model, system build, GPU driver and app version → reuse the last measurement, no timing again
                    val d = Detector.create(this, pref = null, remeasure = false)
                    val cached = d.fromCache                 // true = read from the cache (only the chosen backend is built, fast start)
                    // Any change (new model, system update, new GPU driver, app reinstalled) invalidates the cache; to measure again by hand: ChoiceCache.clear(context)
                    // [/snippet]
                    Log.i(Cel.TAG, "accelerator cache: ${if (cached) "hit" else "none, measured again"}")
                    d
                }
                val ms = SystemClock.elapsedRealtime() - t0
                det = d
                runOnUiThread { show(d, ms) }
            } catch (t: Throwable) {
                Log.e(Cel.TAG, "choosing the accelerator failed", t)
                runOnUiThread { status.text = getString(R.string.sample_ai_unavailable, t.message) }
            }
        }
    }

    private fun show(d: Detector, ms: Long) {
        val r = d.report
        status.text = getString(if (d.fromCache) R.string.sample_accel_status_cached else R.string.sample_accel_status_measured, d.backend.short, ms)
        env.text = getString(R.string.sample_accel_env, GpuInfo.glRendererShort().ifEmpty { "–" }, Runtime.getRuntime().availableProcessors())
        table.removeAllViews()
        table.addView(row(getString(R.string.sample_accel_col_backend), getString(R.string.sample_accel_col_result),
            getString(R.string.sample_accel_col_median), getString(R.string.sample_accel_col_note), head = true))
        for (s in r.steps) table.addView(row(s.title, stateText(s.state), s.medianMs?.let { "%.1f ms".format(it) + " ×${s.samples}" } ?: "–",
            if (s.medianMs != null) "" else s.reason, used = s.state == AccelStep.State.USED))
        if (r.steps.none { it.title == "NPU" }) table.addView(row("NPU", getString(R.string.sample_accel_state_absent), "–", getString(R.string.sample_detect_not_here)))
        decision.text = r.decision.ifEmpty { d.backend.label }
        cacheLine.text = getString(R.string.sample_accel_chosen_detail, d.backend.label, d.initMs, d.warmupMs)
    }

    private fun stateText(s: AccelStep.State) = getString(when (s) {
        AccelStep.State.USED -> R.string.sample_accel_state_used
        AccelStep.State.SLOWER -> R.string.sample_accel_state_slower
        AccelStep.State.CLOSE -> R.string.sample_accel_state_close
        AccelStep.State.FAILED -> R.string.sample_accel_state_failed
        AccelStep.State.NOT_TRIED -> R.string.sample_accel_state_not_tried
    })

    /** 表格一列：後端｜結果｜中位數（次數）｜說明。選中的那列加框。 */
    private fun row(a: String, b: String, m: String, note: String, head: Boolean = false, used: Boolean = false) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        setPadding(Ui.dp(context, 12), Ui.dp(context, 8), Ui.dp(context, 12), Ui.dp(context, 8)); minimumHeight = Ui.dp(context, 40)
        background = when { used -> Ui.rounded(0xFF1B2B33.toInt(), Ui.dp(context, 8).toFloat(), Ui.dp(context, 2), V2.ACCENT)
            head -> null; else -> Ui.rounded(V2.ROW, Ui.dp(context, 8).toFloat(), 1, V2.LINE) }
        val col = if (head) Ui.DIM else Ui.TEXT
        fun cell(s: String, w: Float, mono: Boolean = false): TextView = Ui.text(context, s, 13f, col, bold = used && !mono, mono = mono).also {
            addView(it, LinearLayout.LayoutParams(0, -2, w))
        }
        cell((if (used) "✓ " else "") + a, 1.1f); cell(b, 1.3f); cell(m, 1.4f, mono = !head); cell(note, 2.2f)
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(context, 4) }
    }
}

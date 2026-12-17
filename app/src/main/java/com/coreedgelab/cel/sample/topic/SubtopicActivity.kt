// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.sample.topic

import android.app.Activity
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.coreedgelab.cel.diag.Cel
import com.coreedgelab.cel.diag.Ui
import com.coreedgelab.cel.sample.R
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService

/**
 * 「一個 API 一個 Activity 檔」的主題頁底座：每個子主題是自己的 Activity（network/StatusActivity.kt …），
 * 這裡只放外殼（[TopicShell]：左程式、右結果）、背景執行緒、幾個結果區小元件。
 *
 * - 子主題膠囊切到別的子主題＝開那個子主題的 Activity、關掉自己（不留在返回堆疊，‹ 直接回首頁）。
 *   要開哪個類別由 topics.json 子主題的 `file` 推出來（app/src/main/java/<套件路徑>/<類別>.kt），不另外登記。
 * - ⛔ 綁定與 binder 呼叫一律在 [bg]（[Cel.network] 會等綁定，主執行緒呼叫會卡畫面）。
 * - 子類別：[topicId]／[subId]、[buildResult] 放結果 View、[onShow]／[onHide] 開始／停止（onResume／onPause）。
 */
abstract class SubtopicActivity : Activity() {
    abstract val topicId: String
    abstract val subId: String
    protected lateinit var shell: TopicShell
    protected lateinit var bg: ScheduledExecutorService

    /** 結果區內容（直排；放不下時可捲）。 */
    protected lateinit var body: LinearLayout

    abstract fun buildResult()
    open fun onShow() {}
    open fun onHide() {}

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Cel.init(this)
        window.statusBarColor = V2.BG; window.navigationBarColor = V2.BG
        bg = Executors.newSingleThreadScheduledExecutor()
        val t = Topics.get(this, topicId)
        shell = TopicShell(this, t) { s -> if (s.id != subId) { open(this, t, s.id); finish(); noAnim() } }
        body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        shell.result.addView(ScrollView(this).apply { isFillViewport = true; addView(body) })
        buildResult()
        shell.layout()
        shell.selectById(subId)
    }

    override fun onConfigurationChanged(c: Configuration) { super.onConfigurationChanged(c); shell.layout() }
    override fun onResume() { super.onResume(); shell.start(); onShow() }
    override fun onPause() { onHide(); shell.stop(); super.onPause() }
    override fun onDestroy() { bg.shutdownNow(); super.onDestroy() }

    @Suppress("DEPRECATION")
    private fun noAnim() = overridePendingTransition(0, 0)

    // ── 結果區小元件（深色卡、燈號列、一行說明）────────────────────────────────────────────────

    /** 卡片：標題＋內容（直排）。回傳內容容器。 */
    protected fun card(title: String, into: LinearLayout = body): LinearLayout {
        val inner = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        into.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.rounded(V2.ROW, Ui.dp(this@SubtopicActivity, 10).toFloat(), 1, V2.LINE)
            setPadding(Ui.dp(this@SubtopicActivity, 16), Ui.dp(this@SubtopicActivity, 12), Ui.dp(this@SubtopicActivity, 16), Ui.dp(this@SubtopicActivity, 12))
            addView(Ui.text(this@SubtopicActivity, title, 13f, Ui.DIM))
            addView(inner, LinearLayout.LayoutParams(-1, -2).apply { topMargin = Ui.dp(this@SubtopicActivity, 6) })
        }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(this@SubtopicActivity, 10) })
        return inner
    }

    /** 燈號列：燈＋主文字＋（選填）右側淡字。 */
    protected fun lampLine(lamp: V2.Lamp, text: String, right: String = "", size: Float = 14f): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            minimumHeight = Ui.dp(this@SubtopicActivity, 30)
            addView(V2.LampView(this@SubtopicActivity).also { it.lamp = lamp }, LinearLayout.LayoutParams(Ui.dp(this@SubtopicActivity, 16), Ui.dp(this@SubtopicActivity, 16)))
            addView(Ui.text(this@SubtopicActivity, text, size, Ui.TEXT), LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = Ui.dp(this@SubtopicActivity, 8) })
            if (right.isNotEmpty()) addView(Ui.text(this@SubtopicActivity, right, 12f, Ui.DIM, mono = true))
        }

    /** 結果來源（實機／模擬＋為什麼）：每頁最上面一行，開發者一眼看出這是不是平台的真實回答。 */
    protected fun sourceLine(): TextView = Ui.text(this, getString(R.string.sample_platform_checking), 13f, Ui.DIM)

    protected fun showSource(v: TextView, s: Cel.Svc<*>) {
        v.text = if (s.isReal) getString(R.string.pf_source_real) else getString(R.string.pf_source_sim, s.why)
        v.setTextColor(if (s.isReal) V2.REAL else V2.SIM)
    }

    /** 未授權（讀取類丟 SecurityException、寫入類回 STATUS_DENIED）：同一種顯示＋照抄就能過的下一步。 */
    protected fun deniedView(into: LinearLayout) {
        into.removeAllViews()
        into.addView(lampLine(V2.Lamp.NA, getString(R.string.pf_denied_title)))
        into.addView(Ui.text(this, Cel.allowlistHint(), 13f, Ui.DIM))
    }

    protected fun hint(text: String): TextView = Ui.text(this, text, 12f, Ui.DIM).apply {
        setPadding(0, Ui.dp(this@SubtopicActivity, 4), 0, Ui.dp(this@SubtopicActivity, 8))
    }

    protected fun action(label: String, onClick: () -> Unit): View =
        V2.outlineButton(this, label, V2.ACCENT, onClick).apply { minHeight = Ui.dp(this@SubtopicActivity, 44) }

    protected fun ui(block: () -> Unit) { if (!isFinishing && !isDestroyed) runOnUiThread { if (!isFinishing && !isDestroyed) block() } }

    companion object {
        /** 開主題的某個子主題（null＝第一個）。類別名由子主題 `file` 推出。 */
        fun open(a: Activity, t: Topic, subId: String?) {
            val s = t.subtopics.firstOrNull { it.id == subId } ?: t.subtopics.first()
            val cls = s.file.substringAfter("src/main/java/").removeSuffix(".kt").replace('/', '.')
            a.startActivity(Intent().setClassName(a, cls).addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION))
        }
    }
}

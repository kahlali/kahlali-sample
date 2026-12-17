// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.sample.diag

import android.app.Activity
import android.content.res.Configuration
import android.os.Bundle
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.coreedgelab.cel.diag.Cel
import com.coreedgelab.cel.diag.CelDiag
import com.coreedgelab.cel.diag.CelDiagView
import com.coreedgelab.cel.diag.Ui
import com.coreedgelab.cel.sample.R
import com.coreedgelab.cel.sample.topic.TopicShell
import com.coreedgelab.cel.sample.topic.Topics
import com.coreedgelab.cel.sample.topic.V2

/**
 * 主題「診斷頁」：一行把平台診斷頁（`:diag` 模組，只讀狀態、不改設定）放進自己的 app。兩種寫法：
 *  - 嵌入（[snippet:embed]）：[CelDiagView] 是一個 View，放進自己畫面的任何容器。
 *  - 開新畫面（[snippet:open]）：[CelDiag.open]，例如掛在自己的設定選單。
 * 右邊結果就是真的診斷頁（不是截圖）。AI 加速那段讀同一程序最近一次選後端的結果，先到「AI 加速器選擇」量一次就看得到流程圖。
 */
class EmbedActivity : Activity() {
    private lateinit var shell: TopicShell
    private val box by lazy { FrameLayout(this) }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Cel.init(this)
        window.statusBarColor = V2.BG; window.navigationBarColor = V2.BG
        shell = TopicShell(this, Topics.get(this, "diag")) { s -> show(s.id) }
        shell.result.addView(box)
        shell.layout()
        shell.selectById(b?.getString("sub"))
    }

    override fun onSaveInstanceState(out: Bundle) { super.onSaveInstanceState(out); out.putString("sub", shell.sub.id) }
    override fun onConfigurationChanged(c: Configuration) { super.onConfigurationChanged(c); shell.layout() }
    override fun onResume() { super.onResume(); shell.start() }
    override fun onPause() { shell.stop(); super.onPause() }

    private fun show(sub: String) {
        box.removeAllViews()
        if (sub == "embed") {
            // [snippet:embed]
            // One line: the diagnostics page is a plain View; put it in any container on your screen (checks once in the background when created; read-only, changes no settings)
            box.addView(CelDiagView(this).apply { fitsSystemWindows = false })
            // [/snippet]
        } else {
            box.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; background = V2.dashed(context)
                setPadding(Ui.dp(context, 24), 0, Ui.dp(context, 24), 0)
                addView(Ui.text(context, getString(R.string.sample_diag_open_body), 14f, Ui.DIM).apply { gravity = Gravity.CENTER })
                addView(V2.outlineButton(context, getString(R.string.sample_diag_open_button), V2.ACCENT) {
                    // [snippet:open]
                    // One line: open the full diagnostics page as its own screen, e.g. from your app's settings menu
                    CelDiag.open(this@EmbedActivity)
                    // [/snippet]
                }, LinearLayout.LayoutParams(-2, Ui.dp(context, 48)).apply { topMargin = Ui.dp(context, 16) })
            })
        }
    }
}

// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.sample.app

import android.app.Activity
import android.content.res.Configuration
import android.os.Bundle
import android.widget.ScrollView
import com.coreedgelab.cel.diag.Cel
import com.coreedgelab.cel.sample.SelfHealCard
import com.coreedgelab.cel.sample.topic.TopicShell
import com.coreedgelab.cel.sample.topic.Topics
import com.coreedgelab.cel.sample.topic.V2
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService

/**
 * 主題「Self-healing／自我修復」：首頁一列就到，不必用 `am start … --ez demo true` 開展示儀表板。
 * 右邊結果就是儀表板上那張 [SelfHealCard]（同一個元件、同一份字串）：「Crash now」「Hang (ANR)」都先確認「Run」、最近結束紀錄、
 * 平台會拉回的說明句。左邊程式是 SelfHealCard.kt 的 [snippet:crash]／[snippet:anr]；子主題只換程式片段。
 * 結束紀錄是標準 API（不是 Kahlali 加值），所以不當成這個 Kahlali 加值主題的子主題，只在結果區顯示（主題頂端說明寫明）。
 */
class SelfHealActivity : Activity() {
    private lateinit var shell: TopicShell
    private lateinit var bg: ScheduledExecutorService
    private lateinit var card: SelfHealCard

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Cel.init(this)
        window.statusBarColor = V2.BG; window.navigationBarColor = V2.BG
        bg = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "self-heal").apply { isDaemon = true } }
        card = SelfHealCard(this, bg)
        shell = TopicShell(this, Topics.get(this, "self_heal")) { }
        shell.result.addView(ScrollView(this).apply { addView(card.view) })
        shell.layout()
        shell.selectById(b?.getString("sub"))
    }

    override fun onSaveInstanceState(out: Bundle) { super.onSaveInstanceState(out); out.putString("sub", shell.sub.id) }
    override fun onConfigurationChanged(c: Configuration) { super.onConfigurationChanged(c); shell.layout() }
    override fun onResume() { super.onResume(); shell.start(); card.start() }
    override fun onPause() { card.stop(); shell.stop(); super.onPause() }
    override fun onDestroy() { bg.shutdownNow(); super.onDestroy() }
}

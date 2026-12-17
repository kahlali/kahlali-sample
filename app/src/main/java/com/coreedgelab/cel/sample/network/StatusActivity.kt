// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.sample.network

import android.widget.LinearLayout
import com.coreedgelab.cel.diag.Cel
import com.coreedgelab.cel.diag.Describe
import com.coreedgelab.cel.net.NetStatus
import com.coreedgelab.cel.net.RecoveryStatus
import com.coreedgelab.cel.sample.R
import com.coreedgelab.cel.sample.topic.SubtopicActivity
import com.coreedgelab.cel.sample.topic.V2
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * 網路 › 狀態：ICelNetwork.getStatus()（整機快照：預設路由＋每條連線）＋getRecoveryStatus()（平台自癒狀態）。
 * 快照輕量，可以輪詢（這頁每 5 秒）；要「變了就通知」請看「事件」子主題（registerCallback）。
 */
class StatusActivity : SubtopicActivity() {
    override val topicId = "network"
    override val subId = "status"
    private val src by lazy { sourceLine() }
    private lateinit var links: LinearLayout
    private lateinit var recovery: LinearLayout
    private var poll: ScheduledFuture<*>? = null

    override fun buildResult() {
        body.addView(src)
        links = card(getString(R.string.pf_net_links))
        recovery = card(getString(R.string.pf_net_recovery))
        body.addView(hint(getString(R.string.pf_net_status_hint)))
    }

    override fun onShow() { poll = bg.scheduleWithFixedDelay({ refresh() }, 0, 5, TimeUnit.SECONDS) }
    override fun onHide() { poll?.cancel(false) }

    private fun refresh() {
        val s = Cel.network()   // 綁定 Kahlali 服務；不是 Kahlali 就是同介面的模擬（s.source 說明是哪一種）
        try {
            // [snippet:status]
            // Read calls: run them on a background thread; an app not on the API allowlist gets SecurityException
            val st: NetStatus = s.api.status              // default route + every link (lightweight, fine to poll)
            val rec: RecoveryStatus = s.api.recoveryStatus  // healthy=false: the platform is self-healing; pause your app's own retries
            ui { showSource(src, s); show(st, rec) }
            // [/snippet]
        } catch (t: Throwable) {
            if (Cel.denied(t)) ui { showSource(src, s); deniedView(links); recovery.removeAllViews() }
            else ui { links.removeAllViews(); links.addView(hint(getString(R.string.pf_read_failed, t.message))) }
        }
    }

    private fun show(st: NetStatus, rec: RecoveryStatus) {
        links.removeAllViews()
        links.addView(lampLine(V2.Lamp.REAL, getString(R.string.pf_net_default_route, Describe.linkType(st.defaultLink))))
        st.links.orEmpty().forEach { l ->
            val lamp = if (l.validated) V2.Lamp.REAL else if (l.connected || l.up) V2.Lamp.SIM else V2.Lamp.NA
            links.addView(lampLine(lamp, Describe.link(l).trim(), l.physicalName.orEmpty(), 13f))
        }
        recovery.removeAllViews()
        recovery.addView(lampLine(if (rec.healthy) V2.Lamp.REAL else V2.Lamp.SIM, Describe.recovery(rec),
            getString(R.string.pf_net_reboots, rec.rebootsUsed, rec.rebootsMax)))
    }
}

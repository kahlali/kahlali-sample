// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.sample.compat

import android.widget.LinearLayout
import com.coreedgelab.cel.diag.Cel
import com.coreedgelab.cel.diag.Ui
import com.coreedgelab.cel.location.ICelLocation
import com.coreedgelab.cel.net.ICelNetwork
import com.coreedgelab.cel.sample.R
import com.coreedgelab.cel.sample.network.WifiScanActivity
import com.coreedgelab.cel.sample.topic.SubtopicActivity
import com.coreedgelab.cel.sample.topic.V2

/**
 * 版本與能力檢查（跨版本三層）：
 *  1) 平台介面版本 getInterfaceVersion()：比自己編譯時的 VERSION 小，就別呼叫較新的方法（介面只加不刪）。
 *  2) 能力 getCapabilities()：沒有的功能直接不顯示，不用機型猜。
 *  3) 寫入類回傳值：平台做不到回 STATUS_UNSUPPORTED＋原因（detail 開頭的原因碼，例 managed_by_host），不丟例外。
 */
class VersionActivity : SubtopicActivity() {
    override val topicId = "version"
    override val subId = "check"
    private val src by lazy { sourceLine() }
    private lateinit var step1: LinearLayout
    private lateinit var step2: LinearLayout
    private lateinit var step3: LinearLayout

    override fun buildResult() {
        body.addView(src)
        step1 = card("① " + getString(R.string.pf_ver_step1))
        step2 = card("② " + getString(R.string.pf_ver_step2))
        step3 = card("③ " + getString(R.string.pf_ver_step3))
        body.addView(action("↻ " + getString(R.string.pf_ver_run)) { bg.execute { check() } }, LinearLayout.LayoutParams(-2, -2))
    }

    override fun onShow() = bg.execute { check() }

    private fun check() {
        val s = Cel.network(); val loc = Cel.location()
        ui { showSource(src, s); listOf(step1, step2, step3).forEach { it.removeAllViews() } }
        try {
            // [snippet:check]
            val net = s.api
            // 1) Platform interface version: call newer methods only when the platform is new enough
            val v = net.interfaceVersion                    // version the platform implements
            val newer = v >= ICelNetwork.VERSION            // ICelNetwork.VERSION = the version this app was compiled against
            // 2) Capabilities: ask first, don't show features that aren't there
            val caps = net.capabilities
            // 3) Write calls: UNSUPPORTED is not an error; the reason code starts the detail (e.g. managed_by_host)
            val r = net.startWifiScan()
            val reason = r.detail.orEmpty().substringBefore(':').trim()
            // [/snippet]
            val lv = try { loc.api.interfaceVersion } catch (_: Throwable) { -1 }   // 定位介面同一招
            ui {
                step1.addView(lampLine(if (newer) V2.Lamp.REAL else V2.Lamp.SIM, "ICelNetwork", getString(R.string.pf_ver_pair, v, ICelNetwork.VERSION)))
                step1.addView(lampLine(if (lv >= ICelLocation.VERSION) V2.Lamp.REAL else V2.Lamp.SIM, "ICelLocation", getString(R.string.pf_ver_pair, lv, ICelLocation.VERSION)))
                step1.addView(hint(getString(if (newer) R.string.pf_ver_ok else R.string.pf_ver_older, v)))
                listOf(getString(R.string.pf_ver_eth) to caps.hasEthernet, "Wi-Fi" to caps.hasWifiStation, getString(R.string.pf_ver_cell) to caps.hasCellular,
                    getString(R.string.pf_ver_ap) to caps.hasSoftAp, getString(R.string.pf_ver_tether) to caps.hasTethering).forEach { (n, has) ->
                    step2.addView(lampLine(if (has) V2.Lamp.REAL else V2.Lamp.NA, n, getString(if (has) R.string.pf_ver_show else R.string.pf_ver_hide)))
                }
                val lamp = when (r.status) { ICelNetwork.STATUS_APPLIED, ICelNetwork.STATUS_PENDING -> V2.Lamp.REAL; ICelNetwork.STATUS_UNSUPPORTED -> V2.Lamp.NA; else -> V2.Lamp.SIM }
                step3.addView(lampLine(lamp, "startWifiScan()", "status=${r.status} (${WifiScanActivity.statusName(r.status)})"))
                if (r.status == ICelNetwork.STATUS_UNSUPPORTED) {
                    step3.addView(Ui.text(this, getString(R.string.pf_ver_reason, reason.ifEmpty { "—" }), 13f, Ui.TEXT, mono = true))
                    step3.addView(hint(getString(if (reason == "managed_by_host") R.string.pf_wifi_host else R.string.pf_ver_unsupported_ok)))
                } else if (!r.detail.isNullOrEmpty()) step3.addView(Ui.text(this, "detail: " + r.detail, 12f, Ui.DIM, mono = true))
            }
        } catch (t: Throwable) {
            if (Cel.denied(t)) ui { deniedView(step1) } else ui { step1.addView(hint(getString(R.string.pf_read_failed, t.message))) }
        }
    }
}

// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.sample.network

import android.widget.LinearLayout
import com.coreedgelab.cel.diag.Cel
import com.coreedgelab.cel.diag.Ui
import com.coreedgelab.cel.net.ApplyResult
import com.coreedgelab.cel.net.ICelNetwork
import com.coreedgelab.cel.net.ICelNetworkCallback
import com.coreedgelab.cel.net.LinkStatus
import com.coreedgelab.cel.net.NetStatus
import com.coreedgelab.cel.net.RecoveryStatus
import com.coreedgelab.cel.net.WifiScanEntry
import com.coreedgelab.cel.net.WifiState
import com.coreedgelab.cel.sample.R
import com.coreedgelab.cel.sample.topic.SubtopicActivity
import com.coreedgelab.cel.sample.topic.V2

/**
 * 網路 › Wi-Fi 掃描：寫入類呼叫怎麼讀 ApplyResult。startWifiScan() 只是「請求」，結果幾秒後走 onWifiScanResults。
 * Android 容器（主機管網路）：回 STATUS_UNSUPPORTED、detail 以 managed_by_host 開頭——這不是錯誤，照原因顯示。
 */
class WifiScanActivity : SubtopicActivity() {
    override val topicId = "network"
    override val subId = "wifiscan"
    private val src by lazy { sourceLine() }
    private lateinit var res: LinearLayout
    private lateinit var list: LinearLayout
    @Volatile private var svc: ICelNetwork? = null

    private val cb = object : ICelNetworkCallback.Stub() {
        override fun getInterfaceVersion() = ICelNetworkCallback.VERSION
        override fun getInterfaceHash(): String = ICelNetworkCallback.HASH
        override fun onWifiScanResults(r: Array<WifiScanEntry>?, ts: Long) = ui { showList(r ?: emptyArray()) }
        override fun onStatus(s: NetStatus?) {}
        override fun onDefaultLinkChanged(p: Int, c: Int) {}
        override fun onLinkChanged(l: LinkStatus?) {}
        override fun onConfigSettled(k: String?, ok: Boolean, d: String?) {}
        override fun onWifiStateChanged(w: WifiState?) {}
        override fun onRecoveryStateChanged(r: RecoveryStatus?) {}
    }

    override fun buildResult() {
        body.addView(src)
        body.addView(action(getString(R.string.pf_wifi_scan)) { bg.execute { scan() } },
            LinearLayout.LayoutParams(-2, -2).apply { bottomMargin = Ui.dp(this@WifiScanActivity, 12) })
        res = card(getString(R.string.pf_apply_result))
        res.addView(hint(getString(R.string.pf_wifi_not_yet)))
        list = card(getString(R.string.pf_wifi_results))
        list.addView(hint(getString(R.string.pf_wifi_results_wait)))
    }

    override fun onShow() = bg.execute {
        val s = Cel.network(); svc = s.api; ui { showSource(src, s) }
        try { s.api.registerCallback(cb) } catch (_: Throwable) {}
    }
    override fun onHide() = bg.execute { try { svc?.unregisterCallback(cb) } catch (_: Throwable) {} }

    private fun scan() {
        val api = svc ?: return
        try {
            // [snippet:wifiscan]
            // Write calls: the result is in ApplyResult.status; UNSUPPORTED / DENIED are normal answers, not exceptions
            val r: ApplyResult = api.startWifiScan()
            val reason = r.detail.orEmpty()
            when (r.status) {
                ICelNetwork.STATUS_APPLIED, ICelNetwork.STATUS_PENDING -> showResult(V2.Lamp.REAL, R.string.pf_wifi_pending, r)
                ICelNetwork.STATUS_UNSUPPORTED ->                                    // container: reason starts with managed_by_host
                    showResult(V2.Lamp.NA, if (reason.startsWith("managed_by_host")) R.string.pf_wifi_host else R.string.pf_unsupported, r)
                ICelNetwork.STATUS_DENIED -> ui { deniedView(res) }                  // not on the API allowlist
                else -> showResult(V2.Lamp.SIM, R.string.pf_failed, r)               // INVALID / ERROR: detail says why
            }
            // [/snippet]
        } catch (t: Throwable) {
            if (Cel.denied(t)) ui { deniedView(res) } else ui { res.removeAllViews(); res.addView(hint(getString(R.string.pf_read_failed, t.message))) }
        }
    }

    private fun showResult(lamp: V2.Lamp, what: Int, r: ApplyResult) = ui {
        res.removeAllViews()
        res.addView(lampLine(lamp, getString(what), "status=${r.status} (${statusName(r.status)})"))
        if (!r.detail.isNullOrEmpty()) res.addView(Ui.text(this, "detail: " + r.detail, 12f, Ui.DIM, mono = true))
        if (lamp != V2.Lamp.REAL) { list.removeAllViews(); list.addView(hint(getString(R.string.pf_wifi_no_callback))) }
    }

    private fun showList(r: Array<out WifiScanEntry>) {
        list.removeAllViews()
        if (r.isEmpty()) list.addView(hint(getString(R.string.pf_wifi_none)))
        r.sortedByDescending { it.rssi }.take(12).forEach { e ->
            list.addView(lampLine(if (e.connected) V2.Lamp.REAL else V2.Lamp.SIM, e.ssid.orEmpty().ifEmpty { "—" },
                "${e.band.orEmpty()} ${e.rssi} dBm", 13f))
        }
    }

    companion object {
        fun statusName(s: Int) = when (s) {
            ICelNetwork.STATUS_APPLIED -> "APPLIED"; ICelNetwork.STATUS_PENDING -> "PENDING"; ICelNetwork.STATUS_DENIED -> "DENIED"
            ICelNetwork.STATUS_UNSUPPORTED -> "UNSUPPORTED"; ICelNetwork.STATUS_INVALID -> "INVALID"; ICelNetwork.STATUS_ERROR -> "ERROR"
            else -> "?"
        }
    }
}

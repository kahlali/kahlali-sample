// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.sample

import android.app.Activity
import android.view.View
import android.widget.TextView
import com.coreedgelab.cel.diag.Describe
import com.coreedgelab.cel.diag.Cel
import com.coreedgelab.cel.diag.Ui
import com.coreedgelab.cel.diag.tr
import com.coreedgelab.cel.location.ICelLocation
import com.coreedgelab.cel.net.ICelNetwork
import com.coreedgelab.cel.net.ICelNetworkCallback
import com.coreedgelab.cel.net.LinkStatus
import com.coreedgelab.cel.net.NetStatus
import com.coreedgelab.cel.net.RecoveryStatus
import com.coreedgelab.cel.net.WifiScanEntry
import com.coreedgelab.cel.net.WifiState
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * 網路狀態（ICelNetwork 讀取類）＋一個無害的寫入示範（請求 Wi-Fi 掃描）。
 * Android 容器（guest 模式）裡網路歸主機管：寫入會回 STATUS_UNSUPPORTED、detail 以 managed_by_host 開頭 —— 照樣顯示給使用者看。
 */
class NetCard(private val act: Activity, private val bg: ScheduledExecutorService) : DashCard {
    private val card = Ui.Card(act, tr(R.string.sample_network))
    override val view: View get() = card.root
    private val body = Ui.text(act, tr(R.string.sample_loading), 13f, Ui.TEXT)
    private val result = Ui.text(act, "", 12f, Ui.DIM)
    private val code = CodeView(act, "net", mapOf("c" to tr(R.string.sample_icelnetwork_is_a_binder_service_call)))
    private var poll: ScheduledFuture<*>? = null
    @Volatile private var svc: Cel.Svc<ICelNetwork>? = null

    private val cb = object : ICelNetworkCallback.Stub() {
        override fun getInterfaceVersion() = ICelNetworkCallback.VERSION
        override fun getInterfaceHash(): String = ICelNetworkCallback.HASH
        override fun onDefaultLinkChanged(previous: Int, current: Int) = refreshSoon()
        override fun onLinkChanged(link: LinkStatus?) = refreshSoon()
        override fun onConfigSettled(kind: String?, success: Boolean, detail: String?) {}
        override fun onStatus(status: NetStatus?) {}
        override fun onWifiScanResults(results: Array<WifiScanEntry>?, timestampMs: Long) {
            // 回呼在 binder 執行緒：碰 View 前要切回主執行緒
            val s = results.orEmpty().joinToString(tr(R.string.sample_sym_3)) { tr(R.string.sample_4, it.ssid, it.signalLevel) }
            act.runOnUiThread { result.text = tr(R.string.sample_scan_results) + s.ifEmpty { tr(R.string.sample_none) } }
        }
        override fun onWifiStateChanged(state: WifiState?) {}
        override fun onRecoveryStateChanged(status: RecoveryStatus?) = refreshSoon()
    }

    init {
        card.body.addView(body)
        card.body.addView(result)
        card.body.addView(Ui.row(act,
            Ui.button(act, tr(R.string.sample_scan_wi_fi)) { bg.execute { scan() } },
            Ui.button(act, tr(R.string.sample_show_code)) { code.toggle() }))
        card.body.addView(code)
    }

    override fun start() {
        bg.execute {
            val s = Cel.network(); svc = s
            try { s.api.registerCallback(cb) } catch (_: Throwable) {}
        }
        poll = bg.scheduleWithFixedDelay({ refresh() }, 200, 5000, TimeUnit.MILLISECONDS)
    }

    override fun stop() {
        poll?.cancel(false)
        bg.execute { try { svc?.api?.unregisterCallback(cb) } catch (_: Throwable) {} }
    }

    override fun demo() { bg.execute { scan() } }

    private fun refreshSoon() { bg.schedule({ refresh() }, 300, TimeUnit.MILLISECONDS) }

    private fun refresh() {
        val s = svc ?: Cel.network().also { svc = it }
        val text = try {
            // [snippet:net]
            // Read calls throw SecurityException when this app is not on the allowlist. Whether a feature appears in your UI:
            // ask getCapabilities(), do not guess from the model name.
            val caps = s.api.capabilities
            val st = s.api.status                       // device snapshot (cheap, fine to poll; for events use registerCallback)
            val rec = s.api.recoveryStatus              // healthy=false: the platform is recovering the link; pause your own retries
            Describe.status(st) + "\n" + Describe.recovery(rec) +
                    tr(R.string.sample_ncapabilities) + listOfNotNull(
                        tr(R.string.sample_ethernet).takeIf { caps.hasEthernet }, "Wi-Fi".takeIf { caps.hasWifiStation },
                        tr(R.string.sample_cellular).takeIf { caps.hasCellular }, tr(R.string.sample_hotspot).takeIf { caps.hasSoftAp }).joinToString(tr(R.string.sample_sym_4)) +
                    tr(R.string.sample_interface_v) + s.api.interfaceVersion
            // [/snippet]
        } catch (t: Throwable) {
            if (Cel.denied(t)) { card.showDenied(act, body); return }
            tr(R.string.sample_read_failed, t.message)
        }
        act.runOnUiThread { card.source(s); body.text = text }
    }

    private fun scan() {
        val s = svc ?: return
        val msg = try {
            val r = s.api.startWifiScan()                // 非同步：結果走 onWifiScanResults
            tr(R.string.sample_scan) + Describe.apply(r)
        } catch (t: Throwable) { if (Cel.denied(t)) Cel.allowlistHint() else tr(R.string.sample_scan_failed, t.message) }
        act.runOnUiThread { result.text = msg }
    }
}

/** 定位狀態（ICelLocation）：能力、總開關、衛星數。座標刻意不經這支介面（走標準 LocationManager，權限由系統把關）。 */
class LocationCard(private val act: Activity, private val bg: ScheduledExecutorService) : DashCard {
    private val card = Ui.Card(act, tr(R.string.sample_location))
    override val view: View get() = card.root
    private val body = Ui.text(act, tr(R.string.sample_loading), 13f, Ui.TEXT)
    private val result = Ui.text(act, "", 12f, Ui.DIM)
    private var poll: ScheduledFuture<*>? = null

    init {
        card.body.addView(body)
        card.body.addView(result)
        card.body.addView(Ui.row(act, Ui.button(act, tr(R.string.sample_request_a_fix_requestfix)) { bg.execute { fix() } }))
    }

    override fun start() { poll = bg.scheduleWithFixedDelay({ refresh() }, 300, 3000, TimeUnit.MILLISECONDS) }
    override fun stop() { poll?.cancel(false) }

    private fun refresh() {
        val s = Cel.location()
        val text = try { Describe.location(s.api.capabilities, s.api.state) } catch (t: Throwable) {
            if (Cel.denied(t)) { card.showDenied(act, body); return }
            tr(R.string.sample_read_failed, t.message)
        }
        act.runOnUiThread { card.source(s); body.text = text }
    }

    private fun fix() {
        val s = Cel.location()
        val msg = try {
            when (val r = s.api.requestFix()) {
                ICelLocation.STATUS_PENDING -> tr(R.string.sample_submitted_the_state_updates_once_a)
                ICelLocation.STATUS_APPLIED -> tr(R.string.sample_done)
                ICelLocation.STATUS_DENIED -> tr(R.string.sample_not_authorized)
                ICelLocation.STATUS_UNSUPPORTED -> tr(R.string.sample_not_supported_on_this_device)
                else -> "status=$r"
            }
        } catch (t: Throwable) { if (Cel.denied(t)) Cel.allowlistHint() else tr(R.string.sample_failed_2, t.message) }
        act.runOnUiThread { result.text = msg }
    }
}

/**
 * 讀取類呼叫被擋（有 Kahlali、但本 app 不在 API allowlist）：徽章「未授權」＋原因，內容直接寫補救方式，
 * 不停在「讀取中…」。輪詢照跑：加進 allowlist 後下一次讀取成功，徽章與內容自動換回「實機」。
 */
internal fun Ui.Card.showDenied(act: Activity, body: TextView) = act.runOnUiThread {
    denied(tr(R.string.sample_denied_status))
    body.text = tr(R.string.sample_denied_body, act.packageName)
}

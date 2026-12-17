// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.sample.network

import android.os.SystemClock
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.coreedgelab.cel.diag.Cel
import com.coreedgelab.cel.diag.Describe
import com.coreedgelab.cel.diag.Ui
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 網路 › 事件：registerCallback 收連線變化（onStatus、onLinkChanged、onDefaultLinkChanged、onRecoveryStateChanged…）。
 * 一定要配對 unregister：這頁在 onResume 註冊、onPause 取消；畫面上的按鈕可以手動取消／重新註冊看差別。
 */
class EventsActivity : SubtopicActivity() {
    override val topicId = "network"
    override val subId = "events"
    private val src by lazy { sourceLine() }
    private lateinit var state: LinearLayout
    private lateinit var log: LinearLayout
    private lateinit var toggle: TextView
    @Volatile private var svc: ICelNetwork? = null
    @Volatile private var registered = false
    private val fmt = SimpleDateFormat("HH:mm:ss", Locale.ROOT)

    // [snippet:events]
    // Callbacks run on a binder thread (oneway): switch to the main thread before touching Views
    private val cb = object : ICelNetworkCallback.Stub() {
        override fun getInterfaceVersion() = ICelNetworkCallback.VERSION
        override fun getInterfaceHash(): String = ICelNetworkCallback.HASH
        override fun onStatus(s: NetStatus) = event("onStatus", Describe.linkType(s.defaultLink))
        override fun onDefaultLinkChanged(prev: Int, cur: Int) =
            event("onDefaultLinkChanged", Describe.linkType(prev) + " → " + Describe.linkType(cur))
        override fun onLinkChanged(l: LinkStatus) = event("onLinkChanged", Describe.link(l).trim())
        override fun onRecoveryStateChanged(r: RecoveryStatus) = event("onRecoveryStateChanged", Describe.recovery(r))
        override fun onConfigSettled(kind: String?, ok: Boolean, d: String?) = event("onConfigSettled", "$kind ok=$ok")
        override fun onWifiScanResults(r: Array<WifiScanEntry>?, ts: Long) = event("onWifiScanResults", "n=${r?.size ?: 0}")
        override fun onWifiStateChanged(w: WifiState?) = event("onWifiStateChanged", "phase=${w?.phase}")
    }

    override fun onShow() = bg.execute {
        val s = Cel.network(); svc = s.api; ui { showSource(src, s) }
        try { s.api.registerCallback(cb); registered = true } // after registering, the platform first sends one onStatus (the current state)
        catch (t: Throwable) { if (Cel.denied(t)) ui { deniedView(state) } }
        ui { showState() }
    }

    override fun onHide() = bg.execute {
        try { svc?.unregisterCallback(cb) } catch (_: Throwable) {}   // ⚠️ without unregistering, the platform keeps pushing after the Activity closes: a leak
        registered = false
    }
    // [/snippet]

    override fun buildResult() {
        body.addView(src)
        state = card(getString(R.string.pf_net_events_callback))
        toggle = action("") { if (registered) onHide() else onShow(); bg.execute { ui { showState() } } } as TextView
        body.addView(toggle, LinearLayout.LayoutParams(-2, -2).apply { bottomMargin = Ui.dp(this@EventsActivity, 12) })
        log = card(getString(R.string.pf_net_events_log))
        log.addView(hint(getString(R.string.pf_net_events_empty)))
        body.addView(hint(getString(R.string.pf_net_events_hint)))
    }

    private fun showState() {
        state.removeAllViews()
        state.addView(lampLine(if (registered) V2.Lamp.REAL else V2.Lamp.NA,
            getString(if (registered) R.string.pf_net_events_registered else R.string.pf_net_events_unregistered)))
        toggle.text = getString(if (registered) R.string.pf_net_events_unregister else R.string.pf_net_events_register)
    }

    private fun event(name: String, detail: String) {
        val at = fmt.format(Date())
        ui {
            if (log.childCount == 1 && log.getChildAt(0).tag == null) log.removeAllViews()
            log.addView(lampLine(V2.Lamp.REAL, "$name  $detail", at, 13f).apply { tag = SystemClock.elapsedRealtime() }, 0)
            while (log.childCount > 30) log.removeViewAt(log.childCount - 1)
            log.visibility = View.VISIBLE
        }
    }
}

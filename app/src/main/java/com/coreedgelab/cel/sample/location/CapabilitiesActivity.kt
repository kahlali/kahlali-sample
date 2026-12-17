// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.sample.location

import android.widget.LinearLayout
import com.coreedgelab.cel.diag.Cel
import com.coreedgelab.cel.location.LocationCapabilities
import com.coreedgelab.cel.location.LocationState
import com.coreedgelab.cel.sample.R
import com.coreedgelab.cel.sample.topic.SubtopicActivity
import com.coreedgelab.cel.sample.topic.V2
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * 定位 › 能力：先問 getCapabilities()，沒有的功能就不顯示（例：這台有沒有網路定位〔Wi-Fi／基地台推算〕；正式版沒有，依賴它的 UI 收起來），別用機型猜。
 * ICelLocation 刻意不給座標：座標走標準 LocationManager（權限由系統把關）。
 */
class CapabilitiesActivity : SubtopicActivity() {
    override val topicId = "location"
    override val subId = "caps"
    private val src by lazy { sourceLine() }
    private lateinit var caps: LinearLayout
    private lateinit var state: LinearLayout
    private var poll: ScheduledFuture<*>? = null

    override fun buildResult() {
        body.addView(src)
        caps = card(getString(R.string.pf_loc_caps))
        state = card(getString(R.string.pf_loc_state))
        body.addView(hint(getString(R.string.pf_loc_no_coords)))
    }

    override fun onShow() { poll = bg.scheduleWithFixedDelay({ refresh() }, 0, 3, TimeUnit.SECONDS) }
    override fun onHide() { poll?.cancel(false) }

    private fun refresh() {
        val s = Cel.location()
        try {
            // [snippet:caps]
            // Capabilities drive the UI: hasNetworkProvider=false (no network location in the release build) → features that need it are not shown
            val c: LocationCapabilities = s.api.capabilities
            val st: LocationState = s.api.state        // master switch, satellites in use, how long ago the last fix was
            val hasNlp = c.hasNetworkProvider          // source c.networkProviderSource: "gms" | "none"
            ui { showSource(src, s); show(c, st, hasNlp) }
            // [/snippet]
        } catch (t: Throwable) {
            if (Cel.denied(t)) ui { showSource(src, s); deniedView(caps); state.removeAllViews() }
            else ui { caps.removeAllViews(); caps.addView(hint(getString(R.string.pf_read_failed, t.message))) }
        }
    }

    private fun lamp(b: Boolean) = if (b) V2.Lamp.REAL else V2.Lamp.NA

    private fun show(c: LocationCapabilities, st: LocationState, hasNlp: Boolean) {
        caps.removeAllViews()
        caps.addView(lampLine(lamp(c.hasGnss), "GNSS", "GPS_PROVIDER"))
        caps.addView(lampLine(lamp(c.hasFused), getString(R.string.pf_loc_fused), "FUSED_PROVIDER"))
        caps.addView(lampLine(lamp(hasNlp), getString(R.string.pf_loc_network), getString(R.string.pf_loc_source, c.networkProviderSource ?: "none")))
        caps.addView(lampLine(lamp(c.canControlMasterSwitch), getString(R.string.pf_loc_master_ctl)))
        if (!hasNlp) caps.addView(hint(getString(R.string.pf_loc_indoor_hidden)))
        state.removeAllViews()
        state.addView(lampLine(lamp(st.masterSwitchOn), getString(R.string.pf_loc_master)))
        state.addView(lampLine(if (st.satellitesUsed > 0) V2.Lamp.REAL else V2.Lamp.NA, getString(R.string.pf_loc_sats),
            if (st.satellitesVisible < 0) "—" else "${st.satellitesUsed} / ${st.satellitesVisible}"))
        state.addView(lampLine(if (st.lastFixAgeMs >= 0) V2.Lamp.REAL else V2.Lamp.NA, getString(R.string.pf_loc_last_fix),
            if (st.lastFixAgeMs < 0) getString(R.string.pf_loc_never) else getString(R.string.pf_loc_ago, st.lastFixAgeMs / 1000, st.lastFixSource.orEmpty())))
    }
}

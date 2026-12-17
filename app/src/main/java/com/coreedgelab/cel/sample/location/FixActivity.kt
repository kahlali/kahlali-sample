// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.sample.location

import android.widget.LinearLayout
import com.coreedgelab.cel.diag.Cel
import com.coreedgelab.cel.diag.Ui
import com.coreedgelab.cel.location.ICelLocation
import com.coreedgelab.cel.location.ICelLocationCallback
import com.coreedgelab.cel.location.LocationState
import com.coreedgelab.cel.sample.R
import com.coreedgelab.cel.sample.topic.SubtopicActivity
import com.coreedgelab.cel.sample.topic.V2
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 定位 › 取一次定位：requestFix() 是非同步的——回 STATUS_PENDING，取得（或逾時）後走 onLocationStateChanged。
 * 回傳值是 int 狀態碼：DENIED＝不在 API 允許清單、UNSUPPORTED＝這台沒有這個能力；兩者都不是例外。
 * 這頁不顯示座標：拿到 fix 後，座標用標準 LocationManager.getLastKnownLocation 讀（app 自己要有定位權限）。
 */
class FixActivity : SubtopicActivity() {
    override val topicId = "location"
    override val subId = "fix"
    private val src by lazy { sourceLine() }
    private lateinit var res: LinearLayout
    private lateinit var log: LinearLayout
    @Volatile private var svc: ICelLocation? = null
    private val fmt = SimpleDateFormat("HH:mm:ss", Locale.ROOT)

    private val cb = object : ICelLocationCallback.Stub() {
        override fun getInterfaceVersion() = ICelLocationCallback.VERSION
        override fun getInterfaceHash(): String = ICelLocationCallback.HASH
        override fun onLocationStateChanged(st: LocationState) = ui { addState(st) }   // binder 執行緒 → 主執行緒
    }

    override fun buildResult() {
        body.addView(src)
        body.addView(action(getString(R.string.pf_loc_request_fix)) { bg.execute { fix() } },
            LinearLayout.LayoutParams(-2, -2).apply { bottomMargin = Ui.dp(this@FixActivity, 12) })
        res = card(getString(R.string.pf_loc_fix_status))
        res.addView(hint(getString(R.string.pf_loc_fix_not_yet)))
        log = card(getString(R.string.pf_loc_fix_log))
        body.addView(hint(getString(R.string.pf_loc_no_coords)))
    }

    override fun onShow() = bg.execute {
        val s = Cel.location(); svc = s.api; ui { showSource(src, s) }
        try { s.api.registerCallback(cb) } catch (t: Throwable) { if (Cel.denied(t)) ui { deniedView(res) } }
    }
    override fun onHide() = bg.execute { try { svc?.unregisterCallback(cb) } catch (_: Throwable) {} }

    private fun fix() {
        val api = svc ?: return
        try {
            // [snippet:fix]
            // Asynchronous: PENDING = request sent; the result arrives via onLocationStateChanged (lastFixAgeMs near zero = fresh fix)
            when (val r = api.requestFix()) {
                ICelLocation.STATUS_PENDING -> show(V2.Lamp.REAL, R.string.pf_loc_fix_pending, r)
                ICelLocation.STATUS_APPLIED -> show(V2.Lamp.REAL, R.string.pf_loc_fix_applied, r)
                ICelLocation.STATUS_DENIED -> ui { deniedView(res) }        // not on the API allowlist: show how to fix it
                ICelLocation.STATUS_UNSUPPORTED -> show(V2.Lamp.NA, R.string.pf_unsupported, r)   // this device has no GNSS, etc.
                else -> show(V2.Lamp.SIM, R.string.pf_failed, r)
            }
            // [/snippet]
        } catch (t: Throwable) {
            if (Cel.denied(t)) ui { deniedView(res) } else ui { res.removeAllViews(); res.addView(hint(getString(R.string.pf_read_failed, t.message))) }
        }
    }

    private fun show(lamp: V2.Lamp, what: Int, r: Int) = ui {
        res.removeAllViews()
        res.addView(lampLine(lamp, getString(what), "status=$r"))
    }

    private fun addState(st: LocationState) {
        val age = if (st.lastFixAgeMs < 0) getString(R.string.pf_loc_never) else getString(R.string.pf_loc_ago, st.lastFixAgeMs / 1000, st.lastFixSource.orEmpty())
        val sats = if (st.satellitesVisible < 0) "—" else "${st.satellitesUsed}/${st.satellitesVisible}"
        log.addView(lampLine(if (st.lastFixAgeMs in 0..10_000) V2.Lamp.REAL else V2.Lamp.SIM,
            getString(R.string.pf_loc_fix_line, age, sats), fmt.format(Date()), 13f), 0)
        while (log.childCount > 20) log.removeViewAt(log.childCount - 1)
    }
}

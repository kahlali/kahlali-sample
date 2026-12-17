// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.diag

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.concurrent.thread

/**
 * 可嵌入的「Kahlali 診斷頁」。客戶 app 在自己的設定選單加一項，呼叫 [CelDiag.open]。
 *
 * 只**讀**狀態，不改網路。版本專屬的區塊由 [DiagEdition]（src/<edition>/java）提供。
 * 要嵌進自己的畫面（不開新 Activity）：直接 new [CelDiagView]。
 */
object CelDiag {
    fun open(ctx: Context) {
        ctx.startActivity(Intent(ctx, CelDiagActivity::class.java).apply {
            if (ctx !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }
}

class CelDiagActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Cel.init(this)
        title = tr(R.string.celdiag_diagnostics)
        setContentView(CelDiagView(this))
    }
}

/** 診斷頁的一段：(標題, 內容, 正常／注意／資訊)。 */
internal typealias DiagRow = Triple<String, String, Boolean?>

/** 診斷頁本體（一個 View）。建立時就在背景跑一次檢查。 */
class CelDiagView(c: Context) : ScrollView(c) {
    private val main = Handler(Looper.getMainLooper())
    private val list = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }

    init {
        Cel.init(c)
        setBackgroundColor(Ui.BG)
        fitsSystemWindows = true
        val pad = Ui.dp(c, 16)
        list.setPadding(pad, pad, pad, pad)
        addView(list, ViewGroup.LayoutParams(-1, -2))
        refresh()
    }

    private fun section(title: String, body: String, ok: Boolean?) {
        val card = Ui.Card(context, title)
        when (ok) {
            true -> Ui.setBadge(card.badge, tr(R.string.celdiag_ok), Ui.OK)
            false -> Ui.setBadge(card.badge, tr(R.string.celdiag_check), Ui.WARN)
            null -> Ui.setBadge(card.badge, tr(R.string.celdiag_info), Ui.LINE)
        }
        card.body.addView(Ui.text(context, body, 13f, Ui.TEXT).selectable())
        list.addView(card.root, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(context, 10) })
    }

    /** AI 加速：app 最近一次挑後端的退回流程圖（完整版；點開有完整原因與 logcat 摘要）。 */
    private fun accelSection() {
        val card = Ui.Card(context, tr(R.string.celdiag_accel_title))
        val r = AccelReports.latest
        if (r == null) {
            Ui.setBadge(card.badge, tr(R.string.celdiag_info), Ui.LINE)
            card.body.addView(Ui.text(context, tr(R.string.celdiag_accel_none), 13f, Ui.DIM))
        } else {
            val used = r.used
            Ui.setBadge(card.badge, used?.let { "✓ " + it.title } ?: "✕", if (used != null) Ui.OK else Ui.BAD)
            card.body.addView(AccelFlowView(context, compact = false).apply { show(r) })
        }
        list.addView(card.root, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(context, 10) })
    }

    fun refresh() {
        list.removeAllViews()
        list.addView(Ui.row(context,
            Ui.text(context, tr(R.string.celdiag_diagnostics), 20f, Ui.TEXT, bold = true), Ui.spacer(context),
            Ui.button(context, tr(R.string.celdiag_refresh)) { refresh() },
            *DiagEdition.buttons(this).toTypedArray()))
        val wait = Ui.text(context, tr(R.string.celdiag_checking), 13f, Ui.DIM)
        list.addView(wait)
        thread(name = "kahlali-diag") {
            val rows = collect()
            main.post {
                list.removeView(wait)
                rows.forEach { (t, b, ok) -> section(t, b, ok) }
                accelSection()
            }
        }
    }

    internal fun <T> safe(what: String, f: () -> T): Result<T> = try { Result.success(f()) } catch (t: Throwable) {
        Log.w(Cel.TAG, "diag $what: $t"); Result.failure(t)
    }

    internal fun err(t: Throwable?) = if (t != null && Cel.denied(t)) Cel.allowlistHint() else tr(R.string.celdiag_read_failed, t?.message)

    /** 在標題列下面插一行結果（任何執行緒都可呼叫）。 */
    internal fun showResult(msg: String) { main.post { list.addView(Ui.text(context, msg, 13f, Ui.ACCENT), 1) } }

    /** 背景執行緒：收集所有資訊。只用真的服務（診斷頁不顯示模擬資料）。 */
    private fun collect(): List<DiagRow> {
        val out = mutableListOf<DiagRow>()
        val present = Cel.platformPresent()
        out += Triple(tr(R.string.celdiag_platform),
            if (present) tr(R.string.celdiag_services_present_this_app, Cel.platformVersion(), context.packageName)
            else tr(R.string.celdiag_services_not_found_detail), present)
        if (!present) { out += nnapiRow(); return out }

        val bindFailed = tr(R.string.celdiag_bind_failed)
        val netTitle = tr(R.string.celdiag_network_icelnetwork)
        Cel.realNetwork().let { n ->
            if (n == null) out += Triple(netTitle, bindFailed, false)
            else safe("net") { tr(R.string.celdiag_interface_v) + "${n.interfaceVersion}\n" + Describe.status(n.status) + "\n" + Describe.recovery(n.recoveryStatus) }
                .fold({ out += Triple(netTitle, it, true) }, { out += Triple(netTitle, err(it), false) })
        }
        val locTitle = tr(R.string.celdiag_location_icellocation)
        Cel.realLocation().let { l ->
            if (l == null) out += Triple(locTitle, bindFailed, false)
            else safe("loc") { tr(R.string.celdiag_interface_v) + "${l.interfaceVersion}\n" + Describe.location(l.capabilities, l.state) }
                .fold({ out += Triple(locTitle, it, true) }, { out += Triple(locTitle, err(it), false) })
        }
        out += DiagEdition.rows(this)
        out += nnapiRow()
        return out
    }

    private fun nnapiRow(): DiagRow {
        val nn = safe("nnapi") { NnapiNative.nnapiDevices() }.getOrDefault(emptyArray())
        return Triple(tr(R.string.celdiag_ai_acceleration_nnapi_devices),
            if (nn.isEmpty()) tr(R.string.celdiag_no_nnapi_devices) else nn.joinToString("\n") {
                val (n, t) = it.split('|').let { s -> s[0] to (s.getOrNull(1)?.toIntOrNull() ?: 0) }
                tr(R.string.celdiag_sym, n, Describe.nnapiType(t))
            } + tr(R.string.celdiag_n_nnapi_is_deprecated_since_android),
            null)
    }
}

/** 讓 TextView 長字串可選取（診斷結果常要複製給維運）。 */
internal fun TextView.selectable() = apply { setTextIsSelectable(true) }

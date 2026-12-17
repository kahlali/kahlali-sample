// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.diag

import com.coreedgelab.cel.location.LocationCapabilities
import com.coreedgelab.cel.location.LocationState
import com.coreedgelab.cel.net.ApplyResult
import com.coreedgelab.cel.net.ICelNetwork
import com.coreedgelab.cel.net.LinkStatus
import com.coreedgelab.cel.net.LinkType
import com.coreedgelab.cel.net.NetStatus
import com.coreedgelab.cel.net.RecoveryRung
import com.coreedgelab.cel.net.RecoveryStatus

/** 把 AIDL 回傳值變成人看得懂的字。 */
object Describe {
    fun linkType(t: Int) = when (t) {
        LinkType.ETHERNET -> tr(R.string.celdiag_ethernet); LinkType.WIFI -> "Wi-Fi"; LinkType.CELLULAR -> tr(R.string.celdiag_cellular)
        LinkType.SOFTAP -> tr(R.string.celdiag_hotspot); LinkType.TUNNEL -> tr(R.string.celdiag_tunnel); else -> tr(R.string.celdiag_none)
    }

    fun link(l: LinkStatus): String {
        val state = when {
            l.validated -> tr(R.string.celdiag_online); l.connected -> tr(R.string.celdiag_has_ip_not_validated)
            l.up -> tr(R.string.celdiag_link_up); else -> tr(R.string.celdiag_offline)
        }
        val extra = listOfNotNull(
            l.ipv4, l.ssid?.takeIf { it.isNotEmpty() }, l.radioTech?.takeIf { it.isNotEmpty() },
            if (l.signalLevel >= 0) tr(R.string.celdiag_signal_4, l.signalLevel) else null,
        ).joinToString(" · ")
        return "${if (l.isDefault) "★ " else "　"}${linkType(l.type)}${tr(R.string.celdiag_sym_2)}$state" +
                if (extra.isNotEmpty()) tr(R.string.celdiag_sym_3, extra) else ""
    }

    fun status(s: NetStatus) = buildString {
        append(tr(R.string.celdiag_default_route)).append(linkType(s.defaultLink))
        s.links?.forEach { append('\n').append(link(it)) }
    }

    fun rung(r: Int) = when (r) {
        RecoveryRung.NONE -> tr(R.string.celdiag_none_2); RecoveryRung.TUNNEL_REASSERT -> tr(R.string.celdiag_tunnel_re_assert)
        RecoveryRung.TUNNEL_RESTART -> tr(R.string.celdiag_tunnel_restart); RecoveryRung.NET_REASSERT -> tr(R.string.celdiag_network_re_assert)
        RecoveryRung.RADIO_CYCLE -> tr(R.string.celdiag_radio_power_cycle); RecoveryRung.SIM_CYCLE -> tr(R.string.celdiag_sim_power_cycle)
        RecoveryRung.MODEM_REBOOT -> tr(R.string.celdiag_modem_reboot); RecoveryRung.DEVICE_REBOOT -> tr(R.string.celdiag_device_reboot)
        RecoveryRung.STUCK -> tr(R.string.celdiag_on_site_visit_needed)
        else -> "rung=$r"
    }

    fun recovery(r: RecoveryStatus) = when {
        r.stuck -> tr(R.string.celdiag_link_recovery_stuck_on_site_visit)
        r.healthy -> tr(R.string.celdiag_link_recovery_healthy)
        else -> tr(R.string.celdiag_link_recovery_in_progress_down_for, rung(r.rung), r.outageMs / 1000)
    }

    /** ICelNetwork 設定類的結果；guest 模式（Android 容器）會回 UNSUPPORTED＋managed_by_host。 */
    fun apply(r: ApplyResult): String {
        val d = r.detail.orEmpty()
        if (r.status == ICelNetwork.STATUS_UNSUPPORTED && d.startsWith("managed_by_host"))
            return tr(R.string.celdiag_managed_by_the_host_container_guest)
        val s = when (r.status) {
            ICelNetwork.STATUS_APPLIED -> tr(R.string.celdiag_applied); ICelNetwork.STATUS_PENDING -> tr(R.string.celdiag_submitted_waiting_for_callback)
            ICelNetwork.STATUS_DENIED -> tr(R.string.celdiag_not_authorized); ICelNetwork.STATUS_UNSUPPORTED -> tr(R.string.celdiag_not_supported_on_this_device)
            ICelNetwork.STATUS_INVALID -> tr(R.string.celdiag_invalid_parameters); ICelNetwork.STATUS_ERROR -> tr(R.string.celdiag_platform_error)
            else -> "status=${r.status}"
        }
        return if (d.isEmpty()) s else tr(R.string.celdiag_sym, s, d)
    }

    fun location(c: LocationCapabilities, s: LocationState) = buildString {
        val yes = tr(R.string.celdiag_yes); val no = tr(R.string.celdiag_no)
        append("GNSS").append(tr(R.string.celdiag_sym_2)).append(if (c.hasGnss) yes else no)
        append(tr(R.string.celdiag_network_location)).append(
            if (c.hasNetworkProvider) tr(R.string.celdiag_yes_2, c.networkProviderSource)
            else tr(R.string.celdiag_no_source, c.networkProviderSource ?: tr(R.string.celdiag_not_provided)))
        append(tr(R.string.celdiag_nlocation_master_switch)).append(if (s.masterSwitchOn) tr(R.string.celdiag_on) else tr(R.string.celdiag_off))
        append(tr(R.string.celdiag_satellites)).append(
            if (s.satellitesVisible < 0) "—" else tr(R.string.celdiag_used_visible, s.satellitesUsed, s.satellitesVisible))
        append(tr(R.string.celdiag_nlast_fix)).append(
            if (s.lastFixAgeMs < 0) tr(R.string.celdiag_never)
            else tr(R.string.celdiag_s_ago, s.lastFixAgeMs / 1000, s.lastFixSource))
        append(tr(R.string.celdiag_nget_coordinates_from_the_standard_locat))
    }

    fun nnapiType(t: Int) = when (t) { 2 -> "CPU"; 3 -> "GPU"; 4 -> tr(R.string.celdiag_accelerator); 1 -> tr(R.string.celdiag_other); else -> tr(R.string.celdiag_unknown) }
}

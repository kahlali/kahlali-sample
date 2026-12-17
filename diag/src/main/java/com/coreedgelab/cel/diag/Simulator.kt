// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.diag

import android.os.SystemClock
import com.coreedgelab.cel.location.ICelLocation
import com.coreedgelab.cel.location.ICelLocationCallback
import com.coreedgelab.cel.location.LocationCapabilities
import com.coreedgelab.cel.location.LocationState
import com.coreedgelab.cel.net.EthernetConfig
import com.coreedgelab.cel.net.ICelNetwork
import com.coreedgelab.cel.net.ICelNetworkCallback
import com.coreedgelab.cel.net.LinkStatus
import com.coreedgelab.cel.net.LinkType
import com.coreedgelab.cel.net.MobileConfig
import com.coreedgelab.cel.net.MobileDiagnosis
import com.coreedgelab.cel.net.NetCapabilities
import com.coreedgelab.cel.net.NetStatus
import com.coreedgelab.cel.net.RecoveryRung
import com.coreedgelab.cel.net.RecoveryStatus
import com.coreedgelab.cel.net.SimState
import com.coreedgelab.cel.net.SoftApConfig
import com.coreedgelab.cel.net.WifiConnectPhase
import com.coreedgelab.cel.net.WifiFailure
import com.coreedgelab.cel.net.WifiScanEntry
import com.coreedgelab.cel.net.WifiState
import com.coreedgelab.cel.net.WifiStationConfig
import com.coreedgelab.cel.net.ApplyResult as NetResult

/**
 * 模擬平台：實作**跟 Kahlali 一樣的 AIDL 介面**（ICelXxx.Stub），所以畫面程式不必分兩套。
 *
 * 用在：一般手機／模擬器（沒有 Kahlali）展示用。畫面上一律標「模擬」。
 * 數值都是假的，只為了讓流程看得到；⛔ 別拿來驗平台行為。
 *
 * 網路／定位在這裡；版本專屬的成員由 [SimulatorEdition]（src/<edition>/java）委派進來。
 */
class Simulator(crossProcess: Boolean = false) : SimulatorEdition by simulatorEdition(crossProcess) {
    val network = SimNetwork()
    val location = SimLocation()

    // ── 網路 ───────────────────────────────────────────────────────────────
    class SimNetwork : ICelNetwork.Stub() {
        private val cbs = mutableSetOf<ICelNetworkCallback>()
        override fun getInterfaceVersion() = ICelNetwork.VERSION
        override fun getInterfaceHash(): String = ICelNetwork.HASH

        override fun getCapabilities() = NetCapabilities().apply {
            apiVersion = ICelNetwork.VERSION
            hasEthernet = true; hasWifiStation = true; hasSoftAp = true; hasCellular = true; hasTethering = true
            supportedMobilePrefs = arrayOf("lte", "lte_nr")
            supportedApSecurity = arrayOf("wpa2", "wpa3")
        }

        private fun link(t: Int, name: String, conn: Boolean, def: Boolean) = LinkStatus().apply {
            type = t; physicalName = name; present = true; up = conn; connected = conn; validated = conn
            isDefault = def; metered = t == LinkType.CELLULAR; mtu = 1500; signalLevel = -1; dns = arrayOf()
            when (t) {
                LinkType.ETHERNET -> { ipv4 = "192.0.2.20/24"; gateway = "192.0.2.1"; dns = arrayOf("192.0.2.1") }
                LinkType.WIFI -> { ipv4 = "198.51.100.37/24"; gateway = "198.51.100.1"; ssid = "Kahlali-Demo"; signalLevel = 3 }
                LinkType.CELLULAR -> { ipv4 = "203.0.113.9/30"; radioTech = "LTE"; signalLevel = 2; mtu = 1430 }
            }
        }

        override fun getStatus() = NetStatus().apply {
            defaultLink = LinkType.ETHERNET
            links = arrayOf(
                link(LinkType.ETHERNET, "eth0", true, true),
                link(LinkType.WIFI, "wlan0", true, false),
                link(LinkType.CELLULAR, "rmnet0", true, false),
            )
            timestampMs = SystemClock.elapsedRealtime()
        }

        override fun getEthernet() = EthernetConfig().apply { role = "dhcp"; dns = arrayOf() }
        override fun getSoftAp() = SoftApConfig().apply { ssid = "Kahlali-AP"; security = "wpa2" }
        override fun getMobile() = MobileConfig().apply { dataEnabled = true; preference = "lte"; apn = "" }
        override fun isTetheringEnabled() = false
        override fun registerCallback(cb: ICelNetworkCallback) { synchronized(cbs) { cbs += cb }; cb.onStatus(getStatus()) }
        override fun unregisterCallback(cb: ICelNetworkCallback) { synchronized(cbs) { cbs -= cb } }

        private fun applied() = NetResult().apply { status = ICelNetwork.STATUS_APPLIED; detail = tr(R.string.celdiag_simulated_nothing_changed) }
        override fun setEthernet(cfg: EthernetConfig) = applied()
        override fun setSoftAp(cfg: SoftApConfig) = applied()
        override fun setMobile(cfg: MobileConfig) = applied()
        override fun setTethering(enabled: Boolean) = applied()
        override fun setWifiEnabled(enabled: Boolean) = applied()

        private var lastScan = arrayOf<WifiScanEntry>()
        override fun startWifiScan(): NetResult {
            Thread {
                SystemClock.sleep(1500)
                lastScan = arrayOf("Kahlali-Demo", "Factory-Floor", "Warehouse-2G").mapIndexed { i, s ->
                    WifiScanEntry().apply {
                        ssid = s; bssid = ""; security = intArrayOf(); rssi = -45 - i * 12; signalLevel = 4 - i
                        frequencyMhz = if (i == 2) 2437 else 5180; band = if (i == 2) "2.4GHz" else "5GHz"
                        connected = i == 0; saved = i == 0
                    }
                }.toTypedArray()
                synchronized(cbs) { cbs.toList() }.forEach {
                    try { it.onWifiScanResults(lastScan, SystemClock.elapsedRealtime()) } catch (_: Exception) {}
                }
            }.start()
            return NetResult().apply { status = ICelNetwork.STATUS_PENDING; detail = tr(R.string.celdiag_simulated_callback_in_1_5_s) }
        }
        override fun getLastScanResults() = lastScan
        override fun connectWifi(cfg: WifiStationConfig) = applied()
        override fun forgetWifi(ssid: String) = applied()
        override fun getSavedWifiNetworks() = arrayOf("Kahlali-Demo")
        override fun getWifiState() = WifiState().apply {
            enabled = true; phase = WifiConnectPhase.CONNECTED; failure = WifiFailure.NONE
            ssid = "Kahlali-Demo"; rssi = -52; signalLevel = 3; linkMbps = 433; ipv4 = "198.51.100.37"
        }
        override fun getMobileDiagnosis() = MobileDiagnosis().apply {
            dataConnected = true; ratLive = "LTE"; ratPolicy = "lte"; ratPolicyEnforced = true
            defaultDataSubAssigned = true; radioPowerOn = true; simState = SimState.READY
            operatorName = "Demo Mobile"; operatorNumeric = "00101"; signalLevel = 2; reason = ""; lastRecoveryAgeMs = -1
        }
        override fun getRecoveryStatus() = RecoveryStatus().apply {
            healthy = true; rung = RecoveryRung.NONE; outageMs = 0; lastAction = RecoveryRung.NONE
            lastActionAgeMs = -1; stuck = false; rebootsUsed = 0; rebootsMax = 3
        }
    }

    // ── 定位 ───────────────────────────────────────────────────────────────
    class SimLocation : ICelLocation.Stub() {
        private val bootFix = SystemClock.elapsedRealtime()
        private var fixAt = bootFix
        override fun getInterfaceVersion() = ICelLocation.VERSION
        override fun getInterfaceHash(): String = ICelLocation.HASH
        override fun getCapabilities() = LocationCapabilities().apply {
            hasGnss = true; hasFused = true; hasNetworkProvider = false
            networkProviderSource = "none"; canControlMasterSwitch = true
        }
        override fun getState() = LocationState().apply {
            masterSwitchOn = true; gnssEnabled = true; networkEnabled = false; gmsAccuracySwitchOn = false
            satellitesVisible = 11; satellitesUsed = 8
            lastFixAgeMs = SystemClock.elapsedRealtime() - fixAt; lastFixSource = "gps"
        }
        override fun setLocationEnabled(enabled: Boolean) = ICelLocation.STATUS_APPLIED
        override fun requestFix(): Int { fixAt = SystemClock.elapsedRealtime(); return ICelLocation.STATUS_PENDING }
        override fun registerCallback(cb: ICelLocationCallback) { cb.onLocationStateChanged(getState()) }
        override fun unregisterCallback(cb: ICelLocationCallback) {}
    }
}

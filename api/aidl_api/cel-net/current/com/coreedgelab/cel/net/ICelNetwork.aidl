// Lali 客戶 API — 網路管理（草案 v1，2026-09-03）
//
// 目的：客戶只 maintain 一個 app。平台差異（哪塊板、哪個 Android 版本、
//       介面叫什麼名字、要哪個 signature 權限）盡量收在本介面背後；
//       不支援的能力回 UNSUPPORTED＋原因碼。
//
// 取得方式（客戶 app 端）：
//   Intent i = new Intent("com.coreedgelab.cel.net.ICelNetwork");
//   i.setPackage("com.coreedgelab.celshell");
//   bindService(i, conn, BIND_AUTO_CREATE);
//
// 授權：以 **caller UID** 為準（平台端 allowlist：package + 簽章）。
//       客戶 app 不需要、也不應該持有任何密碼或 token。
//       讀取類方法對所有 allowlist 內的 caller 開放；設定類方法依 allowlist 的 scope。
//
// 版本相容：欄位與方法只加不刪。客戶先呼叫 getInterfaceVersion()，
//           小於自己編譯時的 VERSION 就降級使用（別假設新方法一定在）。
///////////////////////////////////////////////////////////////////////////////
// THIS FILE IS IMMUTABLE. DO NOT EDIT IN ANY CASE.                          //
///////////////////////////////////////////////////////////////////////////////

// This file is a snapshot of an AIDL file. Do not edit it manually. There are
// two cases:
// 1). this is a frozen version file - do not edit this in any case.
// 2). this is a 'current' file. If you make a backwards compatible change to
//     the interface (from the latest frozen version), the build system will
//     prompt you to update this file with `m <name>-update-api`.
//
// You must not make a backward incompatible change to any AIDL file built
// with the aidl_interface module type with versions property set. The module
// type is used to build AIDL files in a way that they can be used across
// independently updatable components of the system. If a device is shipped
// with such a backward incompatible change, it has a high risk of breaking
// later when a module using the interface is updated, e.g., Mainline modules.

package com.coreedgelab.cel.net;
interface ICelNetwork {
  com.coreedgelab.cel.net.NetCapabilities getCapabilities();
  com.coreedgelab.cel.net.NetStatus getStatus();
  com.coreedgelab.cel.net.EthernetConfig getEthernet();
  com.coreedgelab.cel.net.SoftApConfig getSoftAp();
  com.coreedgelab.cel.net.MobileConfig getMobile();
  boolean isTetheringEnabled();
  void registerCallback(com.coreedgelab.cel.net.ICelNetworkCallback cb);
  void unregisterCallback(com.coreedgelab.cel.net.ICelNetworkCallback cb);
  com.coreedgelab.cel.net.ApplyResult setEthernet(in com.coreedgelab.cel.net.EthernetConfig cfg);
  com.coreedgelab.cel.net.ApplyResult setSoftAp(in com.coreedgelab.cel.net.SoftApConfig cfg);
  com.coreedgelab.cel.net.ApplyResult setMobile(in com.coreedgelab.cel.net.MobileConfig cfg);
  com.coreedgelab.cel.net.ApplyResult setTethering(boolean enabled);
  com.coreedgelab.cel.net.ApplyResult setWifiEnabled(boolean enabled);
  com.coreedgelab.cel.net.ApplyResult startWifiScan();
  com.coreedgelab.cel.net.WifiScanEntry[] getLastScanResults();
  com.coreedgelab.cel.net.ApplyResult connectWifi(in com.coreedgelab.cel.net.WifiStationConfig cfg);
  com.coreedgelab.cel.net.ApplyResult forgetWifi(String ssid);
  String[] getSavedWifiNetworks();
  com.coreedgelab.cel.net.WifiState getWifiState();
  com.coreedgelab.cel.net.MobileDiagnosis getMobileDiagnosis();
  com.coreedgelab.cel.net.RecoveryStatus getRecoveryStatus();
  const int STATUS_APPLIED = 0;
  const int STATUS_PENDING = 1;
  const int STATUS_DENIED = 2;
  const int STATUS_UNSUPPORTED = 3;
  const int STATUS_INVALID = 4;
  const int STATUS_ERROR = 5;
}

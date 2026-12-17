// Lali 客戶 API — 網路事件回呼（草案 v1）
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
interface ICelNetworkCallback {
  oneway void onDefaultLinkChanged(com.coreedgelab.cel.net.LinkType previous, com.coreedgelab.cel.net.LinkType current);
  oneway void onLinkChanged(in com.coreedgelab.cel.net.LinkStatus link);
  oneway void onConfigSettled(String kind, boolean success, @nullable String detail);
  oneway void onStatus(in com.coreedgelab.cel.net.NetStatus status);
  oneway void onWifiScanResults(in com.coreedgelab.cel.net.WifiScanEntry[] results, long timestampMs);
  oneway void onWifiStateChanged(in com.coreedgelab.cel.net.WifiState state);
  oneway void onRecoveryStateChanged(in com.coreedgelab.cel.net.RecoveryStatus status);
}

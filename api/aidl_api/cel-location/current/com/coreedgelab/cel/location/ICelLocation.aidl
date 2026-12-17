// Lali 客戶 API — 定位（草案 v1，2026-09-03）
//
// ★★ 這個介面刻意**不提供座標**。
//
//   客戶 app 要位置就用標準 `LocationManager` / Fused —— 那條路本來就會動，
//   包一層只會多一次 IPC、多一個版本相容面，還會製造隱私問題（見下）。
//
//   ⚠️ 隱私紅線（與 Wi-Fi 掃描的 BSSID 同一條）：
//   平台持有 ACCESS_FINE_LOCATION，若代為取座標再轉發給**沒有定位權限**的呼叫端，
//   等於幫它繞過系統的權限閘門。所以座標一律走標準 API，由系統自己檢查呼叫端。
//
//   無人值守裝置的配套是**平台服務，不是 API 方法**：CelShell 身為 Device Owner
//   以 setPermissionPolicy(AUTO_GRANT) 靜默授予客戶 app 定位權限——
//   否則現場沒有人會去按權限對話框。
//
// 那這個介面存在的理由是什麼？補上標準 API 沒有的部分：
//   ① **沒有網路定位的原因**：provider 存不存在、開沒開，標準 `LocationManager.hasProvider()`／
//      `isProviderEnabled()` 就查得到；這裡多回「為什麼沒有」（例如這版不含 GMS）。
//   ② **代切定位總開關**：一般 app 不能切（查可以，`isLocationEnabled()`）；
//      平台與 Device Owner（`DevicePolicyManager.setLocationEnabled`）可以。
//      含 GMS 的版本另有 GMS 私有的 location_accuracy_switch，平台代為維持。
//   ③ **開機時平台自動取一次 fix**：無人值守時沒有人會開地圖 app 觸發定位
//      （app 也可以自己用 `LocationManager.getCurrentLocation()`）。
//
// 取得方式：
//   Intent i = new Intent("com.coreedgelab.cel.location.ICelLocation");
//   i.setPackage("com.coreedgelab.celshell");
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

package com.coreedgelab.cel.location;
interface ICelLocation {
  com.coreedgelab.cel.location.LocationCapabilities getCapabilities();
  com.coreedgelab.cel.location.LocationState getState();
  int setLocationEnabled(boolean enabled);
  int requestFix();
  void registerCallback(com.coreedgelab.cel.location.ICelLocationCallback cb);
  void unregisterCallback(com.coreedgelab.cel.location.ICelLocationCallback cb);
  const int STATUS_APPLIED = 0;
  const int STATUS_PENDING = 1;
  const int STATUS_DENIED = 2;
  const int STATUS_UNSUPPORTED = 3;
  const int STATUS_INVALID = 4;
  const int STATUS_ERROR = 5;
}

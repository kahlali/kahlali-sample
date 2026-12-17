// Lali 客戶 API — 行動網路診斷聚合（草案 v1，2026-09-04）
//
// ★ 這支存在的理由要說清楚，否則它會變成「重新包裝標準 API」的壞例子：
//
//   SIM 清單、SIM 狀態、鄰近基地台、訊號強度——**客戶 app 自己就拿得到**
//   （`getActiveSubscriptionInfoList()` 只要 READ_PHONE_STATE、
//     `getSimState()` 免權限、`getAllCellInfo()` 只要 ACCESS_FINE_LOCATION）。
//   那些**不該**由我們代讀。
//
//   這裡只放兩類客戶拿不到的東西：
//     ① **平台政策的期望值 vs 實際值** —— RAT 政策是我方 CelShell 在執行期冪等強制的，
//        期望值只存在平台這一側；客戶看得到 live RAT，卻無從得知「這是不是我們要的」。
//     ② **只有特權才讀得到、或需要跨多個 service 才拼得出來的判斷** ——
//        例如 default data sub 有沒有被指派（GSI 上不會自動指派，沒指派就永遠沒有行動網路，
//        但表面症狀是「SIM 正常、註冊成功、就是不通」）。
//
//   ⛔ 這支不回傳 ICCID / IMSI / IMEI。那些是識別碼、鎖在 READ_PRIVILEGED_PHONE_STATE 後面，
//      平台代讀再轉發＝幫呼叫端繞過閘門（與 Wi-Fi BSSID、定位座標同一條紅線）。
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
parcelable MobileDiagnosis {
  boolean dataConnected;
  String ratLive;
  String ratPolicy;
  boolean ratPolicyEnforced;
  boolean defaultDataSubAssigned;
  boolean radioPowerOn;
  com.coreedgelab.cel.net.SimState simState;
  String operatorName;
  String operatorNumeric;
  int signalLevel;
  String reason;
  long lastRecoveryAgeMs;
}

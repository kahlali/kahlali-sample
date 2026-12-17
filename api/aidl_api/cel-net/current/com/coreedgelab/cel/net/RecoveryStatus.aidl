// Lali 客戶 API — 連線自癒狀態（草案 v1，2026-09-04）
//
// ★ 為什麼這個要給客戶看：
//   客戶 app 連不到自己的伺服器時，可以先問平台：是 app 的問題還是網路的問題。
//   平台其實**已經知道**答案（它正在跑自癒階梯），但那個知識完全鎖在平台側，
//   客戶只能看到一個沒有解釋的 timeout。把它露出來，現場的判斷成本會差很多：
//     rung=NONE            → 網路好好的，problem is yours
//     rung=RADIO_CYCLE     → 平台正在重置 modem，等它跑完（會斷數十秒，這是預期行為）
//     rung=STUCK           → 自癒用盡，需要人到現場
//
// ⛔ 這是**唯讀**的。客戶 app 不能觸發任何一級 —— 那些動作會讓連線中斷數十秒
//    （含我方維運隧道），屬平台自癒與維運介面的職權。理由見主文件 §9.10。
//
// ⛔ 不揭露 hub 位址、隧道端點或任何我方管理平面的細節，只講「對外連線」這件事。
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
parcelable RecoveryStatus {
  boolean healthy;
  com.coreedgelab.cel.net.RecoveryRung rung;
  long outageMs;
  com.coreedgelab.cel.net.RecoveryRung lastAction;
  long lastActionAgeMs;
  boolean stuck;
  int rebootsUsed;
  int rebootsMax;
}

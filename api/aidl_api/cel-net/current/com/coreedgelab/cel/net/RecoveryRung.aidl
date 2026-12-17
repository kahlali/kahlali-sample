// Lali 客戶 API — 自癒階梯級別（草案 v1，2026-09-04）
//
// ★ 邏輯命名：對外是「做到哪一級」，不是平台內部的 rung 編號或 prop 名稱。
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
@Backing(type="int")
enum RecoveryRung {
  NONE = 0,
  TUNNEL_REASSERT = 1,
  TUNNEL_RESTART = 2,
  NET_REASSERT = 3,
  RADIO_CYCLE = 4,
  SIM_CYCLE = 5,
  MODEM_REBOOT = 6,
  DEVICE_REBOOT = 7,
  STUCK = 8,
}

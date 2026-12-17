// Kahlali 客戶 API — 裝置管理（v1，2026-12-11）
//
// 這裡的功能都是標準 Android 給 Device Owner 的功能（DevicePolicyManager），Kahlali 已經接好：
// 客戶的受管 app 不必自己當 Device Owner，也不必拿平台權限。
//
// 誰能用：只有 CelShell 的受管 app（managed app），而且簽章要對得上（Binder uid → 套件 → 憑證）。
//   API 允許清單裡、但不是受管 app 的程式不能用這個介面（ICelNetwork 等其他介面不同，那些兩種都行）。
//   改時間、時區、自動校時再多一關：套件要在 API 允許清單裡，而且那一筆有寫憑證指紋（pkg:SHA256）。
//
// 契約（與其他介面一致）：所有方法都不丟例外；做不到回 STATUS_UNSUPPORTED＋原因碼；只增不刪。
//   不要自己宣告 VERSION／getInterfaceVersion：stable AIDL 會自動產生，自己寫會編譯失敗。
//
// 取得方式：
//   Intent i = new Intent("com.coreedgelab.cel.device.ICelDevice");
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

package com.coreedgelab.cel.device;
interface ICelDevice {
  com.coreedgelab.cel.device.DeviceCapabilities getCapabilities();
  com.coreedgelab.cel.device.SelfState getSelfState();
  com.coreedgelab.cel.device.ApplyResult reboot();
  com.coreedgelab.cel.device.IdResult getSerial();
  com.coreedgelab.cel.device.IdResult getImei(int slot);
  com.coreedgelab.cel.device.IdResult getWifiMac();
  com.coreedgelab.cel.device.ApplyResult setTime(long epochMs);
  com.coreedgelab.cel.device.ApplyResult setTimeZone(String zoneId);
  com.coreedgelab.cel.device.ApplyResult setAutoTime(boolean enabled);
  const int STATUS_APPLIED = 0;
  const int STATUS_PENDING = 1;
  const int STATUS_DENIED = 2;
  const int STATUS_UNSUPPORTED = 3;
  const int STATUS_INVALID = 4;
  const int STATUS_ERROR = 5;
  const String REASON_NOT_MANAGED = "not_managed";
  const String REASON_SIGNATURE_MISMATCH = "signature_mismatch";
  const String REASON_NOT_IN_ALLOWLIST = "not_in_allowlist";
  const String REASON_NOT_PINNED = "not_pinned";
  const String REASON_PERMISSION_MISSING = "permission_missing";
  const String REASON_REBOOT_TOO_SOON = "reboot_too_soon";
  const String REASON_RECENTLY_BOOTED = "recently_booted";
  const String REASON_UPDATE_IN_PROGRESS = "update_in_progress";
  const String REASON_REBOOT_PENDING = "reboot_pending";
  const String REASON_CALL_IN_PROGRESS = "call_in_progress";
  const String REASON_AUTO_TIME_ON = "auto_time_on";
  const String REASON_AUTO_TIME_ZONE_ON = "auto_time_zone_on";
  const String REASON_TIME_OUT_OF_RANGE = "time_out_of_range";
  const String REASON_BAD_TIME_ZONE = "bad_time_zone";
  const String REASON_BAD_SLOT = "bad_slot";
  const String REASON_NOT_DEVICE_OWNER = "not_device_owner";
  const String REASON_MANAGED_BY_HOST = "managed_by_host";
  const String REASON_NO_MODEM = "no_modem";
  const String REASON_NO_WIFI = "no_wifi";
  const String REASON_NOT_READABLE = "not_readable";
  const String REASON_RECORD_FAILED = "record_failed";
  const String REASON_NOT_APPLIED = "not_applied";
  const String REASON_INTERNAL = "internal";
}

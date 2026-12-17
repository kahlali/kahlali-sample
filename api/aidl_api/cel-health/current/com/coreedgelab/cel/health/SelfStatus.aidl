// Kahlali 客戶 API — 呼叫端自己的狀態（stable AIDL：一個檔一個型別）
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

package com.coreedgelab.cel.health;
parcelable SelfStatus {
  int status;
  @nullable String reason;
  String packageName = "";
  boolean managed;
  String role = "";
  boolean locked;
  boolean lockTaskActive;
  boolean supervised;
  boolean stopped;
  boolean coolingDown;
  boolean gaveUp;
  int relaunchCount;
  String request = "none";
  @nullable String requestId;
  String requestRole = "";
  long requestUpdatedAtMs;
  @nullable String requestReason;
  long retryAfterMs;
}

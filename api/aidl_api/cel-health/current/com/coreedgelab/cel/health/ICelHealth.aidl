// Kahlali 客戶 API — 應用程式自己的狀態（v1，2026-12-14；ICelHealth 第一步）
//
// 誰能用：任何應用程式。身分由系統認定（Binder 呼叫端 uid → 套件），不收套件名參數，所以只能問自己、讀不到別人的。
//   非受管的應用程式也能用：問「我受管了嗎」「我的申請到哪了」，或申請成為受管應用程式。
//
// 申請成為受管（requestManaged）只建立「申請」：
//   在 API 允許清單裡、那一筆寫成「套件:SHA-256」而且簽章相符 → 自動核准；
//   否則等管理者在主控台核准或拒絕，24 小時沒處理就逾時。鎖定與解除鎖定不在這個介面裡，申請也不會改鎖定狀態。
//
// 契約（與其他介面一致）：所有方法都不丟例外；做不到回 STATUS_UNSUPPORTED＋原因碼；只增不刪。
//   不要自己宣告 VERSION／getInterfaceVersion：stable AIDL 會自動產生，自己寫會編譯失敗。
//
// 取得方式：
//   Intent i = new Intent("com.coreedgelab.cel.health.ICelHealth");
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

package com.coreedgelab.cel.health;
interface ICelHealth {
  com.coreedgelab.cel.health.HealthCapabilities getCapabilities();
  com.coreedgelab.cel.health.SelfStatus getSelfStatus();
  com.coreedgelab.cel.health.RequestResult requestManaged(in com.coreedgelab.cel.health.ManagedRequest req);
  const int STATUS_APPLIED = 0;
  const int STATUS_PENDING = 1;
  const int STATUS_DENIED = 2;
  const int STATUS_UNSUPPORTED = 3;
  const int STATUS_INVALID = 4;
  const int STATUS_ERROR = 5;
  const String ROLE_FOREGROUND = "fg";
  const String ROLE_BACKGROUND = "bg";
  const String REQ_NONE = "none";
  const String REQ_PENDING = "pending";
  const String REQ_APPROVED = "approved";
  const String REQ_DENIED = "denied";
  const String REQ_EXPIRED = "expired";
  const String REQ_FAILED = "failed";
  const String REASON_UNKNOWN_CALLER = "unknown_caller";
  const String REASON_SHARED_UID = "shared_uid";
  const String REASON_SYSTEM_CALLER = "system_caller";
  const String REASON_ALREADY_MANAGED = "already_managed";
  const String REASON_AUTO_APPROVED = "auto_approved";
  const String REASON_PENDING_APPROVAL = "pending_approval";
  const String REASON_RECENTLY_DENIED = "recently_denied";
  const String REASON_RATE_LIMITED = "rate_limited";
  const String REASON_QUEUE_FULL = "queue_full";
  const String REASON_REQUESTS_OFF = "requests_off";
  const String REASON_BAD_ROLE = "bad_role";
  const String REASON_NOTE_TOO_LONG = "note_too_long";
  const String REASON_LIST_FULL = "list_full";
  const String REASON_SIGNATURE_CHANGED = "signature_changed";
  const String REASON_NOT_INSTALLED = "not_installed";
  const String REASON_RECORD_FAILED = "record_failed";
  const String REASON_INTERNAL = "internal";
}

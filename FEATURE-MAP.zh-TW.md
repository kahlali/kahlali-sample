# 功能與檔案對照表

[English](FEATURE-MAP.md) · [README](README.zh-TW.md)

用這張表找畫面上每個功能背後的程式。路徑相對於本 repo。[Kahlali SDK 範例](https://github.com/kahlali/kahlali-sdk/tree/main/examples)裡有 API 呼叫的單檔精簡版。API 本身的說明在 [Kahlali SDK 手冊](https://github.com/kahlali/kahlali-sdk/blob/main/docs/README.md#繁體中文)。

## 平台 API

| 功能 | API | 位置 |
|---|---|---|
| 綁定平台。沒有平台時退回模擬。分辨「未授權」的回應 | `bindService`、`ICelNetwork.Stub.asInterface`、`SecurityException` | [`diag/src/main/java/com/coreedgelab/cel/diag/Cel.kt`](diag/src/main/java/com/coreedgelab/cel/diag/Cel.kt)（`Cel.network()`、`Cel.location()`、`Cel.denied()`、`Conn`） |
| 平台套件的 `<queries>` | manifest | [`diag/src/main/AndroidManifest.xml`](diag/src/main/AndroidManifest.xml)（合併進應用程式） |
| 網路主題：狀態、自癒狀態、事件（註冊／取消註冊）、Wi-Fi 掃描的寫入結果（`ApplyResult`；容器版 `UNSUPPORTED`＋`managed_by_host`） | `getStatus`、`getRecoveryStatus`、`registerCallback`、`unregisterCallback`、`startWifiScan` | [`network/StatusActivity.kt`](app/src/main/java/com/coreedgelab/cel/sample/network/StatusActivity.kt)、[`network/EventsActivity.kt`](app/src/main/java/com/coreedgelab/cel/sample/network/EventsActivity.kt)、[`network/WifiScanActivity.kt`](app/src/main/java/com/coreedgelab/cel/sample/network/WifiScanActivity.kt) |
| **掃描 Wi-Fi**（寫入呼叫與結果） | `startWifiScan`、`onWifiScanResults`、`ApplyResult` | 同檔 `NetCard.scan()`；文字在 [`Describe.kt`](diag/src/main/java/com/coreedgelab/cel/diag/Describe.kt)（`Describe.apply`） |
| 定位主題：能力、總開關、衛星數、**取一次定位**（處理 `STATUS_DENIED`） | `ICelLocation.getCapabilities`、`getState`、`requestFix` | [`location/CapabilitiesActivity.kt`](app/src/main/java/com/coreedgelab/cel/sample/location/CapabilitiesActivity.kt)、[`location/FixActivity.kt`](app/src/main/java/com/coreedgelab/cel/sample/location/FixActivity.kt) |
| 版本與能力檢查：介面版本 → 能力 → `UNSUPPORTED`＋原因 | `getInterfaceVersion`、`getCapabilities`、`ApplyResult` | [`compat/VersionActivity.kt`](app/src/main/java/com/coreedgelab/cel/sample/compat/VersionActivity.kt) |
| 把鏈路、自癒階段、狀態碼轉成看得懂的文字 | — | [`diag/src/main/java/com/coreedgelab/cel/diag/Describe.kt`](diag/src/main/java/com/coreedgelab/cel/diag/Describe.kt) |
| 模擬模式（同一組 AIDL 介面、假資料） | `ICelNetwork.Stub`、`ICelLocation.Stub` | [`diag/src/main/java/com/coreedgelab/cel/diag/Simulator.kt`](diag/src/main/java/com/coreedgelab/cel/diag/Simulator.kt) |
| 從凍結 AIDL 產生 API stub | `aidl`（Build-Tools） | [`gradle/cel-api.gradle`](gradle/cel-api.gradle)、[`api/aidl_api/`](api/aidl_api/) |
| **看程式碼**：同一個呼叫的 C、Python、.NET、Kotlin 寫法（Python 與 .NET 片段摘自較大的應用程式，單獨拿出來不能 build） | — | [`app/src/main/java/com/coreedgelab/cel/sample/CodeView.kt`](app/src/main/java/com/coreedgelab/cel/sample/CodeView.kt)；片段由 [`app/build.gradle`](app/build.gradle) 在 build 時從 `NetCard.kt`、[`snippets/python/main.py`](snippets/python/main.py)、[`snippets/dotnet/CelNet.cs`](snippets/dotnet/CelNet.cs) 的 `[snippet:net]` 標記切出 |

## 自我修復

| 功能 | API | 位置 |
|---|---|---|
| 首頁「自我修復」主題：自我修復卡（**故意崩潰**、**故意卡住（ANR）**，都先按**執行**確認；最近的結束紀錄） | — | [`app/src/main/java/com/coreedgelab/cel/sample/app/SelfHealActivity.kt`](app/src/main/java/com/coreedgelab/cel/sample/app/SelfHealActivity.kt)（頁面）、[`app/src/main/java/com/coreedgelab/cel/sample/SelfHealCard.kt`](app/src/main/java/com/coreedgelab/cel/sample/SelfHealCard.kt)（卡片：`confirmCrash()`、`hang()`） |
| 「應用程式結束原因」主題的**故意崩潰**（跟自我修復頁同一份程式）、**結束程序**、**開始工作**／**暫停**（回來後接續） | `ActivityManager.getHistoricalProcessExitReasons` | [`app/src/main/java/com/coreedgelab/cel/sample/app/ExitReasonsActivity.kt`](app/src/main/java/com/coreedgelab/cel/sample/app/ExitReasonsActivity.kt) |
| 展示模式儀表板（`--ez demo true`）上同一張自我修復卡 | — | [`app/src/main/java/com/coreedgelab/cel/sample/SelfHealCard.kt`](app/src/main/java/com/coreedgelab/cel/sample/SelfHealCard.kt) |
| 應用程式的結束紀錄 | `ActivityManager.getHistoricalProcessExitReasons` | 同檔 `SelfHealCard.exitHistory()` |

## 相機與裝置端 AI

| 功能 | API | 位置 |
|---|---|---|
| Camera2 預覽與偵測迴圈 | Camera2 | [`app/src/main/java/com/coreedgelab/cel/sample/CameraCard.kt`](app/src/main/java/com/coreedgelab/cel/sample/CameraCard.kt) |
| 偵測器、後端選擇與退回（GPU → CPU）。每個後端要先實際跑一次才算數。自動模式暖機後實測、選最快的，但 GPU／NPU 比 CPU 慢不到 10% 時仍選加速器。CPU 先量。GPU 初始化超過 1 秒、或第一次推論超過 min(1 秒, 最快者 10 倍)，就提早放棄。規則在 `BackendPick.kt`；選擇結果快取在 `ChoiceCache.kt` | LiteRT | [`app/src/main/java/com/coreedgelab/cel/sample/Detector.kt`](app/src/main/java/com/coreedgelab/cel/sample/Detector.kt) |
| 退回流程圖（✓／○／✕／–） | — | [`diag/src/main/java/com/coreedgelab/cel/diag/AccelFlow.kt`](diag/src/main/java/com/coreedgelab/cel/diag/AccelFlow.kt)（`AccelFlowView`） |
| 偵測是不是軟體繪圖；是的話就跳過 GPU | OpenGL ES | [`diag/src/main/java/com/coreedgelab/cel/diag/GpuInfo.kt`](diag/src/main/java/com/coreedgelab/cel/diag/GpuInfo.kt) |
| 手電筒開關、偵測到時震動 | `CameraManager.setTorchMode`、`VibratorManager` | 手電筒：[`CameraCard.kt`](app/src/main/java/com/coreedgelab/cel/sample/CameraCard.kt)；震動：[`CameraExtras.kt`](app/src/main/java/com/coreedgelab/cel/sample/CameraExtras.kt)（`DetectBuzz`） |
| build 時下載模型並驗 SHA-256 | — | [`models/models.json`](models/models.json)、[`app/build.gradle`](app/build.gradle) 的 `fetchModels` |
| NNAPI 裝置清單（診斷頁） | NDK NNAPI | [`diag/src/main/cpp/nnapi_jni.c`](diag/src/main/cpp/nnapi_jni.c)、[`NnapiNative.kt`](diag/src/community/java/com/coreedgelab/cel/diag/NnapiNative.kt) |

## 儀表板與診斷頁

| 功能 | 位置 |
|---|---|
| 首頁：主題清單（由 [`topics.json`](topics.json) 產生；完整清單見 [`SAMPLES.md`](SAMPLES.md)） | [`app/src/main/java/com/coreedgelab/cel/sample/MainActivity.kt`](app/src/main/java/com/coreedgelab/cel/sample/MainActivity.kt) |
| 主題頁外殼（左邊程式、右邊結果；直向時結果在上）與程式區（片段在 build 時從原始檔切出並上色） | [`topic/TopicShell.kt`](app/src/main/java/com/coreedgelab/cel/sample/topic/TopicShell.kt)、[`topic/CodePane.kt`](app/src/main/java/com/coreedgelab/cel/sample/topic/CodePane.kt)、[`gradle/TopicsGen.groovy`](gradle/TopicsGen.groovy) |
| 主題「相機＋AI 偵測」（預覽、框、各類別數量、FPS、實測選後端；「沒有相機」＋「改用模擬」） | [`ai/DetectActivity.kt`](app/src/main/java/com/coreedgelab/cel/sample/ai/DetectActivity.kt)、[`detect/`](app/src/main/java/com/coreedgelab/cel/sample/detect/) |
| 儀表板（每格一個平台能力）、展示模式（`--ez demo true`） | [`app/src/main/java/com/coreedgelab/cel/sample/DashboardActivity.kt`](app/src/main/java/com/coreedgelab/cel/sample/DashboardActivity.kt) |
| **Kahlali 診斷**頁（`CelDiag.open`、`CelDiagView`） | [`diag/src/main/java/com/coreedgelab/cel/diag/CelDiag.kt`](diag/src/main/java/com/coreedgelab/cel/diag/CelDiag.kt) |
| 版本專屬部分（社群版） | [`app/src/community/`](app/src/community/)、[`diag/src/community/`](diag/src/community/) |
| 字串（英文、繁中） | `app/src/main/res/values*/`、`diag/src/main/res/values*/` |
| 共用 UI 工具（不用 AndroidX） | [`diag/src/main/java/com/coreedgelab/cel/diag/Ui.kt`](diag/src/main/java/com/coreedgelab/cel/diag/Ui.kt) |

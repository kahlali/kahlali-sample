<!-- Generated from topics.json by ./gradlew :app:updateSamplesMd — do not edit by hand. 由 topics.json 產生，不要手改。 -->
# Kahlali SDK Samples — topics ／ 主題（SDK v1）

One row per topic on the home screen; each topic page shows the code (left) and the live result (right).
首頁一列＝一個主題；主題頁左邊是程式、右邊是本機實跑結果。

| # | Topic ／ 主題 | Status ／ 狀態 | Sub-topic ／ 子主題 | Basis ／ 分類 | File ／ 檔案 | Snippet | API | Min SDK |
|---|---|---|---|---|---|---|---|---|
| 1 | Self-healing ／ 自我修復 | ready ／ 完成 | Crash ／ 崩潰 | Kahlali extras ／ Kahlali 加值 | `app/src/main/java/com/coreedgelab/cel/sample/SelfHealCard.kt` | `crash` | Uncaught exception: the process ends (exit reason CRASH) and Kahlali launches the managed app again ／ 未處理的例外：程序結束（結束原因 CRASH），Kahlali 把受管應用程式重新開起來 | - |
|  |  |  | Hang (ANR) ／ 卡住（ANR） | Kahlali extras ／ Kahlali 加值 | `app/src/main/java/com/coreedgelab/cel/sample/SelfHealCard.kt` | `anr` | Main thread blocked for 20 s: a tap that gets no answer makes Android report an ANR, and Kahlali launches the managed app again ／ 主執行緒卡 20 秒：點畫面沒有回應，Android 才判定 ANR，Kahlali 把受管應用程式重新開起來 | - |
| 2 | Camera + AI detection ／ 相機＋AI 偵測 | ready ／ 完成 | Preview + detection ／ 預覽＋偵測 | Standard Android ／ 標準 Android | `app/src/main/java/com/coreedgelab/cel/sample/ai/DetectActivity.kt` | `detect` | Camera2 (CameraManager) + LiteRT Interpreter ／ Camera2（CameraManager）＋LiteRT Interpreter | - |
|  |  |  | Backend ／ 選後端 | Standard Android ／ 標準 Android | `app/src/main/java/com/coreedgelab/cel/sample/ai/DetectActivity.kt` | `backend` | LiteRT GPU delegate / XNNPACK, measured pick + cache ／ LiteRT GPU delegate／XNNPACK：實測選後端＋快取 | - |
| 3 | Choosing an accelerator ／ AI 加速器選擇 | ready ／ 完成 | Measure every backend ／ 每個都量 | Standard Android ／ 標準 Android | `app/src/main/java/com/coreedgelab/cel/sample/ai/MeasuredBackendActivity.kt` | `measure` | LiteRT GPU delegate / XNNPACK: build, warm up, median of 3–10 runs, pick ／ LiteRT GPU delegate／XNNPACK：建起來、暖機、量 3–10 次取中位數再選 | - |
|  |  |  | Cached choice ／ 用快取 | Standard Android ／ 標準 Android | `app/src/main/java/com/coreedgelab/cel/sample/ai/MeasuredBackendActivity.kt` | `cache` | Cached pick keyed on model, system build, GPU driver and app version ／ 快取：模型、系統版本、GPU 驅動、應用程式版本都沒變才沿用 | - |
| 4 | Network status & events ／ 網路狀態與事件 | ready ／ 完成 | Status ／ 狀態 | Standard Android + Kahlali extras ／ 標準 Android＋Kahlali 加值 | `app/src/main/java/com/coreedgelab/cel/sample/network/StatusActivity.kt` | `status` | ICelNetwork.getStatus() + getRecoveryStatus() ／ ICelNetwork.getStatus()（目前連線）＋getRecoveryStatus()（自癒狀態） | 1 |
|  |  |  | Events ／ 事件 | Standard Android + Kahlali extras ／ 標準 Android＋Kahlali 加值 | `app/src/main/java/com/coreedgelab/cel/sample/network/EventsActivity.kt` | `events` | ICelNetwork.registerCallback() / unregisterCallback() ／ ICelNetwork.registerCallback()／unregisterCallback()（記得取消註冊） | 1 |
|  |  |  | Wi-Fi scan ／ Wi-Fi 掃描 | Standard Android + Kahlali extras ／ 標準 Android＋Kahlali 加值 | `app/src/main/java/com/coreedgelab/cel/sample/network/WifiScanActivity.kt` | `wifiscan` | ICelNetwork.startWifiScan() → ApplyResult; container: UNSUPPORTED + managed_by_host ／ ICelNetwork.startWifiScan() → ApplyResult；容器版回 UNSUPPORTED＋managed_by_host | 1 |
| 5 | Location ／ 定位 | ready ／ 完成 | Capabilities ／ 能力 | Standard Android + Kahlali extras ／ 標準 Android＋Kahlali 加值 | `app/src/main/java/com/coreedgelab/cel/sample/location/CapabilitiesActivity.kt` | `caps` | ICelLocation.getCapabilities() + getState() ／ ICelLocation.getCapabilities()（有哪些定位）＋getState()（目前狀態） | 1 |
|  |  |  | One fix ／ 取一次定位 | Standard Android + Kahlali extras ／ 標準 Android＋Kahlali 加值 | `app/src/main/java/com/coreedgelab/cel/sample/location/FixActivity.kt` | `fix` | ICelLocation.requestFix() → STATUS_*; result in onLocationStateChanged ／ ICelLocation.requestFix() → STATUS_*；結果走 onLocationStateChanged | 1 |
| 6 | App exit reasons ／ 應用程式結束原因 | ready ／ 完成 | Exit reasons ／ 結束原因 | Standard Android ／ 標準 Android | `app/src/main/java/com/coreedgelab/cel/sample/app/ExitReasonsActivity.kt` | `reasons` | ActivityManager.getHistoricalProcessExitReasons() ／ ActivityManager.getHistoricalProcessExitReasons()（讀自己上次為什麼結束） | - |
|  |  |  | Resume work ／ 接續工作 | Standard Android ／ 標準 Android | `app/src/main/java/com/coreedgelab/cel/sample/app/ExitReasonsActivity.kt` | `resume` | SharedPreferences commit per step on a background thread, restore on start ／ 每一步在背景執行緒用 SharedPreferences commit 存檔，啟動時還原 | - |
|  |  |  | Relaunch extra ／ 重新啟動標記 | Kahlali extras ／ Kahlali 加值 | `app/src/main/java/com/coreedgelab/cel/sample/app/ExitReasonsActivity.kt` | `relaunch` | Intent extras cel.restart_reason / cel.restart_count (added by the platform for managed apps) ／ Intent extra cel.restart_reason／cel.restart_count（平台重新啟動受管應用程式時帶上） | - |
| 7 | Version & capability check ／ 版本與能力檢查 | ready ／ 完成 | Three checks ／ 三層檢查 | Kahlali extras ／ Kahlali 加值 | `app/src/main/java/com/coreedgelab/cel/sample/compat/VersionActivity.kt` | `check` | getInterfaceVersion() → getCapabilities() → ApplyResult UNSUPPORTED + reason ／ getInterfaceVersion() → getCapabilities() → ApplyResult UNSUPPORTED＋原因 | 1 |
| 8 | Diagnostics page ／ 診斷頁 | ready ／ 完成 | Embed as a view ／ 嵌成 View | Kahlali extras ／ Kahlali 加值 | `app/src/main/java/com/coreedgelab/cel/sample/diag/EmbedActivity.kt` | `embed` | CelDiagView (diag module; read-only) ／ CelDiagView（diag 模組；只讀） | 1 |
|  |  |  | Open as a screen ／ 開新畫面 | Kahlali extras ／ Kahlali 加值 | `app/src/main/java/com/coreedgelab/cel/sample/diag/EmbedActivity.kt` | `open` | CelDiag.open(context) ／ CelDiag.open(context)（開完整診斷頁） | 1 |
| 9 | I/O & peripherals ／ IO／周邊 | integrated version ／ 整合版 | – | Kahlali extras ／ Kahlali 加值 | – | – | – | – |

Min SDK `-` = standard Android API only (no Kahlali SDK needed). 最低 SDK 為 `-`＝只用標準 Android API。

## Standard Android vs Kahlali ／ 標準 Android 與 Kahlali

Basis: **Standard Android** = standard Android APIs are enough, the page only shows one way to write it; **Kahlali extras** = needs the Kahlali platform; both = standard API plus what Kahlali adds. The same text is shown at the top of each topic page.
分類：**標準 Android**＝標準 Android API 就做得到，這頁只示範寫法；**Kahlali 加值**＝要 Kahlali 平台才有；兩個都有＝標準 API＋Kahlali 多做的部分。主題頁頂端顯示同一段說明。

### 1. Self-healing ／ 自我修復 — Kahlali extras ／ Kahlali 加值

- Needs Kahlali: when the managed app crashes or hangs (ANR), the platform launches it again, with no crash or ANR dialog (in lock mode whenever it ends unexpectedly). On standard Android an ordinary app (not set as Home) stays closed after a crash, and an ANR shows the system dialog. The exit records on this page come from a standard API (getHistoricalProcessExitReasons) that works on any Android 11 or later.
- 這頁需要 Kahlali：受管應用程式崩潰或卡住（ANR）時，平台把它重新開起來，不跳崩潰或 ANR 對話框（鎖定時，只要不是刻意停止都算）。標準 Android 上，普通的應用程式（沒有設成主畫面）崩潰後會維持關著，ANR 會跳系統對話框。這頁的結束紀錄來自標準 API（getHistoricalProcessExitReasons），Android 11 起都讀得到。

### 2. Camera + AI detection ／ 相機＋AI 偵測 — Standard Android ／ 標準 Android

- Standard Android does all of this: Camera2 frames plus LiteRT inference also run on an ordinary phone. Kahlali adds no API here; this page only shows one way to write it.
- 這部分標準 Android 就做得到：Camera2 取畫面＋LiteRT 推論，一般手機也能跑。Kahlali 這裡沒有另外加 API，這頁只示範寫法。

### 3. Choosing an accelerator ／ AI 加速器選擇 — Standard Android ／ 標準 Android

- Standard Android does all of this: measuring each backend and caching the pick is app-side LiteRT logic (GPU delegate / XNNPACK). Kahlali adds no API here; this page only shows one way to write it.
- 這部分標準 Android 就做得到：每個後端實測再選、結果快取，都是應用程式自己用 LiteRT（GPU delegate／XNNPACK）寫的邏輯。Kahlali 這裡沒有另外加 API，這頁只示範寫法。

### 4. Network status & events ／ 網路狀態與事件 — Standard Android + Kahlali extras ／ 標準 Android＋Kahlali 加值

- Standard Android: ConnectivityManager reads the current links, NetworkCallback reports changes, WifiManager.startScan() scans (needs location permission; throttled).
- 標準 Android 就做得到：ConnectivityManager 讀目前連線、NetworkCallback 收變化、WifiManager.startScan() 掃 Wi-Fi（要定位權限、有次數限制）。
- Kahlali adds: the platform's own connection self-heal state (getRecoveryStatus / onRecoveryStateChanged), write calls (hotspot, mobile network) without a user prompt for allowlisted apps, and who manages the settings (container: the host, UNSUPPORTED + managed_by_host).
- Kahlali 多做了：平台的連線自癒狀態（getRecoveryStatus／onRecoveryStateChanged）、允許清單內的應用程式不跳確認就能寫入（熱點、行動網路），以及設定由誰管（容器版由主機管，回 UNSUPPORTED＋managed_by_host）。

### 5. Location ／ 定位 — Standard Android + Kahlali extras ／ 標準 Android＋Kahlali 加值

- Standard Android: LocationManager gets a fix and hasProvider() tells which providers exist (the app needs location permission).
- 標準 Android 就做得到：LocationManager 取定位、hasProvider() 問有哪些定位來源（應用程式要有定位權限）。
- Kahlali adds: the platform collects this state for you (master switch, satellites in use, age of the last fix), so the app does not read each one itself. Release images carry no Google services and AOSP has no network location, so hasNetworkProvider is false: where GNSS cannot be received (for example indoors) there is no position, so hide features that depend on network location.
- Kahlali 多做了：平台先把這些狀態整理好（定位總開關、使用中衛星數、最近一次定位多久前），應用程式不用自己一項項讀。正式版不帶 Google 服務，AOSP 本身沒有網路定位，所以 hasNetworkProvider 是 false：收不到 GNSS 的地方（例如室內）無法定位，請把依賴網路定位的功能收起來。

### 6. App exit reasons ／ 應用程式結束原因 — Standard Android + Kahlali extras ／ 標準 Android＋Kahlali 加值

- Standard Android: getHistoricalProcessExitReasons() (Android 11+, your own app, no permission) and saving progress to resume also work on an ordinary phone.
- 標準 Android 就做得到：getHistoricalProcessExitReasons()（Android 11 起，讀自己的、不需權限）和存檔接續，一般手機也能跑。
- Kahlali adds: when a managed app crashes or hangs (in lock mode whenever it ends unexpectedly) the platform launches it again, with cel.restart_reason / cel.restart_count in the intent. Standard Android has no such extras, and an ordinary app (not set as Home) stays closed.
- Kahlali 多做了：受管應用程式崩潰或卡住時（鎖定時，只要不是刻意停止都算），平台會自動重新啟動它，啟動 intent 帶 cel.restart_reason／cel.restart_count；標準 Android 沒有這兩個 extra，普通的應用程式（沒有設成主畫面）會維持關著。

### 7. Version & capability check ／ 版本與能力檢查 — Kahlali extras ／ Kahlali 加值

- Needs Kahlali: it checks the version, capabilities and reason codes of the Kahlali interfaces. The pattern is the usual Android one (check the version before calling, no exception when a feature is missing), but only the Kahlali platform returns these values.
- 這頁需要 Kahlali：查的是 Kahlali 介面的版本、能力與原因碼。檢查方式跟一般 Android 寫法一樣（先看版本再呼叫、做不到不丟例外），但這些值只有 Kahlali 平台回得出來。

### 8. Diagnostics page ／ 診斷頁 — Kahlali extras ／ Kahlali 加值

- Needs Kahlali: the diagnostics page shows Kahlali platform state (network, location, recovery and more). Embedding it is an ordinary View; on a plain phone it shows simulated data.
- 這頁需要 Kahlali：診斷頁顯示的是 Kahlali 平台的狀態（網路、定位、自癒等）。嵌進應用程式只是一般 View；在一般手機上顯示模擬資料。

### 9. I/O & peripherals ／ IO／周邊 — Kahlali extras ／ Kahlali 加值

- Needs the Kahlali integrated version: GPIO / UART / I2C by logical name with per-app grants. The Android SDK has no public API for apps to reach board GPIO / UART / I2C.
- 需要 Kahlali 整合版：GPIO／UART／I2C 用邏輯名稱存取、逐個應用程式授權。標準 Android SDK 沒有讓應用程式存取板上 GPIO／UART／I2C 的公開 API。


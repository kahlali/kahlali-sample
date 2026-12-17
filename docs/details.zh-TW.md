# Kahlali SDK 範例程式：詳細說明

[English](details.md)

這一頁是 [README](../README.zh-TW.md) 沒寫進去的細節。請先看 README。

## 首頁的主題

### 自我修復

- 有兩個按鈕：「故意崩潰」和「故意卡住（ANR）」。ANR 是 Android 發現應用程式沒有回應時的狀態。兩個按鈕都要再按一次「執行」確認。
- 這一頁顯示這支應用程式最近的結束紀錄。也會告訴你在主控台哪裡看整台設備的殺程序紀錄。
- 結束紀錄來自標準的 `ActivityManager.getHistoricalProcessExitReasons`。把應用程式重新啟動的是 Kahlali，不是應用程式自己。

### 相機＋AI 偵測、AI 加速器選擇

- 畫面是 Camera2 的即時預覽，加上物件偵測框。Camera2 是 Android 標準的相機 API。
- 這一頁顯示實際用的是哪個後端、每張畫面花多少時間。後端是裝置上負責跑 AI 模型的部分，例如 CPU 或 GPU。GPU 不能用時，應用程式會自動改用 CPU。也可以把每個後端都量一次。
- 用到的 API：Camera2、LiteRT。LiteRT 是 Google 提供、在裝置上跑 AI 模型的程式庫。

### 網路狀態與事件

- 這一頁顯示鏈路、預設出口、連線自癒狀態和事件。連線自癒是指斷線後自動恢復連線。
- 「掃描 Wi-Fi」按鈕示範寫入呼叫會回傳什麼。
- 用到的 API：`ICelNetwork`（讀取類呼叫，加上 `startWifiScan`）。

### 定位

- 這一頁顯示 GNSS 和融合定位的能力、總開關，以及有沒有網路定位。GNSS 是衛星定位，例如 GPS。融合定位會綜合好幾種定位來源。
- 正式版沒有網路定位，因為它不帶 Google 服務，而 AOSP 本身沒有網路定位。
- 可以要求取一次定位。結果只回狀態：等待中、已取得，或逾時。
- 用到的 API：`ICelLocation`。它刻意不給座標。取得定位後，應用程式要自己用標準的 `LocationManager` 讀座標。應用程式要有定位權限才能讀。

### 應用程式結束原因

- 按鈕有「故意崩潰」「結束程序」「開始工作／暫停」。範例程式每做一步都自己存檔。被殺掉或被重新啟動後，會從存檔的地方接著做。
- 這一頁顯示應用程式的結束紀錄。
- Kahlali 自動重新啟動應用程式時，會在啟動 intent 裡帶上原因和次數。intent 是 Android 用來啟動應用程式的訊息。這兩個值放在 extra `cel.restart_reason`／`cel.restart_count`，這一頁會把它們顯示出來。
- 用到的 API：標準的 `ActivityManager.getHistoricalProcessExitReasons`。

### 版本與能力檢查、診斷頁

- 這一頁先檢查介面版本，再檢查能力。缺了什麼時，會顯示 `UNSUPPORTED` 和原因。
- 另外有一頁診斷頁，可以嵌進你自己的應用程式。
- 用到的 API：`ICelNetwork`、`:diag`。

### 哪些是標準 Android，哪些是 Kahlali 加值

首頁每一列和每個主題頁的頂端都有一個小標籤。

- 「標準 Android」表示用標準 Android API 就做得到。這一頁只是示範一種寫法。
- 「Kahlali 加值」表示要有 Kahlali 平台才有。
- 兩個標籤都有，表示是標準 API 再加上 Kahlali 多做的部分。

每個主題裡標準 Android 做得到什麼、Kahlali 多做了什麼，列在 [`SAMPLES.md`](../SAMPLES.md) 的〈標準 Android 與 Kahlali〉。

### 看程式碼

網路狀態頁有「看程式碼」按鈕。它用三種寫法示範同一個呼叫，都是在 Android 應用程式裡：Kotlin、Python、.NET。

- Python 透過 Chaquopy 執行。Chaquopy 是讓 Android 應用程式能跑 Python 的工具。
- .NET 透過 .NET for Android 的 C# binding。
- 另外有一個 C 分頁，說明 C 程式要經過 Java／Kotlin 層才能呼叫。

這些程式片段不是另外手寫的。它們是 build 時從範例原始碼抽出來的。抽取的依據是 `snippets/` 和應用程式本身裡的 `[snippet:名稱]` 標記。Python 和 .NET 的片段摘自較大的應用程式，所以單獨拿出來不能 build。

### 展示模式儀表板

這個指令會打開一頁式的儀表板，取代主題列表：`adb shell am start -n com.coreedgelab.cel.sample/.MainActivity --ez demo true`。

- 儀表板上有四張卡：相機＋AI、網路、定位、自我修復。自我修復卡跟首頁「自我修復」主題是同一張。
- 右上角有「Kahlali 診斷」。這是 `:diag` 模組提供的可嵌入頁面，見下面的[嵌進你自己的應用程式](#嵌進你自己的應用程式diag)。
- 另外還有一個強制模擬模式的開關。

### 找程式碼與 API 說明

每個功能在哪個檔案，見[功能與檔案對照表](../FEATURE-MAP.zh-TW.md)。API 本身的概念、錯誤碼和參考，見 [Kahlali SDK 手冊](https://github.com/kahlali/kahlali-sdk/blob/main/docs/README.md#繁體中文)。

## 開發機

建置這個範例只要一台一般的開發電腦。不需要 AOSP 原始碼樹，不需要 Kahlali 裝置，也不需要容器。

- 作業系統：macOS 或 Linux（x86_64）。我們在 macOS（Apple silicon）上建置過。Linux x86_64 用的是同一套標準 Android 工具鏈，但我們還沒在上面建置過這個範例。Windows 沒有測過。
- JDK：17 以上。專案以 Java 17 編譯。我們用 JDK 25 建置，也就是 Android Studio 內附的那一版。
- Android SDK：Platform 36、NDK 28.2.13676358、CMake 3.22.1，以及 build-tools。build-tools 的版本由 Android Gradle Plugin 挑選。在我們機器上的安裝大小是：NDK 2.8 GB、platform 134 MB、build-tools 188 MB、CMake 94 MB，合計約 3.2 GB。最大的是 NDK。
- SDK 的位置：Gradle 讀 `ANDROID_HOME`，或 `local.properties` 裡的 `sdk.dir`。兩個都沒有，建置會停在 `SDK location not found`。指令見[需要準備](../README.zh-TW.md#需要準備)。
- git，用來取得原始碼：`git clone https://github.com/kahlali/kahlali-sample.git`。
- Gradle：由 `./gradlew` 下載（Gradle 9.4.1），不用另外安裝。第一次 build 之後，Gradle home（`~/.gradle`）約 0.7 GB，其中發行版 148 MB、依賴快取 547 MB。這是用全新的 Gradle home *實測*的。
- 記憶體：4 GB 可用*（建議值）*，總量 8 GB 以上。`gradle.properties` 給 Gradle daemon 3 GB heap（`-Xmx3072m`），其餘留給 Kotlin 編譯器和你的 IDE。我們沒有記錄記憶體用量的峰值。
- 磁碟：10 GB 可用*（建議值）*。實際用掉約 4 GB：SDK 3.2 GB、Gradle home 0.7 GB、專案和建置輸出 0.2 GB。剩下的空間留給更新和你自己的工作。
- 網路：第一次 build 需要。會下載 Gradle、Google Maven／Maven Central 上的套件（AGP、LiteRT），以及偵測模型。模型約 4.4 MB，build 時會檢查它的 SHA-256。
- 時間：第一次 build 43 秒（*實測*），之後是增量建置。這是在 10 核的 Apple silicon 筆電上量的。當時 SDK 已經裝好、Gradle home 是全新的、網路很快。安裝 SDK 和 NDK 的時間另外算，要看你的網路。debug APK 是 22 MB。
- 執行用的裝置：Android 13（API 33）以上，或 Android 模擬器。APK 含 arm64-v8a 和 x86_64 的程式碼。Kahlali 容器是 Android 16。

## 建置與安裝

需要的環境見上面的[開發機](#開發機)。建置與安裝的指令在 [README](../README.zh-TW.md#建置與安裝)。

`adb logcat -s CelSample` 只會顯示範例程式用自己的標籤寫的 log。logcat 是 Android 的系統 log。會寫 log 的是 AI 與相機頁（選了哪個後端、推論花多少時間），以及故意崩潰、故意卡住的按鈕。啟動應用程式或打開其他主題頁都不會寫。所以一開始是空的很正常。

主機端的單元測試不需要裝置，也不會下載任何東西：`bash hosttest/run.sh`。跑之前要先跑過一次 Gradle 建置。這支腳本要用到 `java`（從 `JAVA_HOME` 或 `PATH` 找）。設了 `ANDROID_HOME` 或 `ANDROID_SDK_ROOT` 的話，有一項測試會再拿 SDK 的 `android.jar` 核對數值；沒設就略過這項核對。

要離線 build，加上 `--offline`，這樣就不會下載。不過第一次 build 需要網路來取得模型。如果要第一次就離線 build，先把模型檔放進 `models/cache/`，檔名和 SHA-256 見 [`models/models.json`](../models/models.json)。檔案不在、或 SHA-256 不符時，build 會停下來。訊息會告訴你檔案要放哪裡。要改用別的快取目錄，加 `-PmodelCacheDir=<目錄>`。

你 build 出來的 APK，套件名是 `com.coreedgelab.cel.sample.dev`。Kahlali 映像裡已經內建同一個範例，套件名是 `com.coreedgelab.cel.sample`。它在主控台的 **應用 › 受管應用程式 › 範例程式**。兩個是不同的應用程式，可以同時安裝，不用先移除內建的那一個。要用別的套件名，例如你自己的：`./gradlew :app:assembleDebug -PcelApplicationId=<你的套件名>`。

APK 含 arm64-v8a 和 x86_64 的程式碼，x86_64 是給 Android 模擬器用的。展示模式會自己動，沒有人操作也看得到效果：

```sh
adb shell am start -S -n com.coreedgelab.cel.sample.dev/com.coreedgelab.cel.sample.MainActivity --ez demo true
```

### 介面語言

畫面上的文字是 Android 字串資源。預設是英文（`res/values/`），繁體中文在 `res/values-zh-rTW/`，會跟著裝置的語言切換。logcat 訊息（`adb logcat -s CelSample`）不翻譯，一律是英文。

### API stub

API stub 是你的程式要呼叫的 Java 類別。它們由 AIDL 檔產生；AIDL 檔是平台服務的介面定義。

如果有 `diag/libs/cel-api-stubs.jar`，build 就用它。這個檔案是 [Kahlali SDK](https://github.com/kahlali/kahlali-sdk) release 附的那一份。沒有的話，會從 `api/aidl_api/` 的凍結 AIDL 產生同一份（[`gradle/cel-api.gradle`](../gradle/cel-api.gradle)）。如果要一份獨立的 jar，例如給 .NET binding 用：`./gradlew :diag:celApiStubsJar` → `diag/build/cel-api/cel-api-stubs.jar`。

## 在 Kahlali 上：允許應用程式呼叫 API

Kahlali 依**呼叫端的身分**決定要不要放行。它依序看 UID、套件名、簽章。UID 是 Android 給每個應用程式的使用者 ID。應用程式不需要、也不應該持有任何密碼或 token。沒有授權時，那一格會顯示「未授權」和補救方法，見[降級怎麼寫](#降級怎麼寫)。

依情況這樣設定：

- 這支就是你交給 Kahlali 管理的應用程式。主控台把它叫做受管應用程式。你不用設定，因為受管應用程式一律放行。
- 試用：在主控台「應用 › 應用程式權限 › API 允許清單」（要 admin）加上 `com.coreedgelab.cel.sample.dev`，也就是你 build 的套件名。加了馬上生效。
- 正式上線：在部署設定裡寫 `套件名:簽章 SHA-256`。如果沒有固定簽章，平台會在 log 印出它量到的 SHA-256，照抄就好。

## 模擬模式

找不到 Kahlali 服務時，整頁會切到模擬模式。在真的裝置上，你也可以打開「強制模擬」。

模擬層實作的是**跟平台一模一樣的 AIDL 介面**（`ICelXxx.Stub`）。所以畫面的程式只有一份。網路和定位資料是假的，IP 一律用保留給說明文件用的網段。這些值是假的，不要拿來判斷平台的行為。

## 在一般 Android 手機上開發

你可以先在 Android 13 以上的手機或 Android 模擬器上開發、試用。之後再把**同一支 APK** 裝到 Kahlali 裝置上。畫面程式一行都不用改，變的只有資料從哪裡來。

### 在手機上會看到什麼

沒有 Kahlali 時，應用程式會自動切到模擬模式。它不會停下來，也不會顯示「不支援」。

- 最上面的頁首顯示 **Kahlali 平台：模擬**（Kahlali platform: simulated）。
- 首頁上需要平台的幾列（網路、定位、版本）顯示**模擬**。點進去，有一行標著**模擬**，寫出原因，例如偵測不到 Kahlali 服務。資料來自同一支介面。
- 自我修復那一列，和點進去的卡片，都顯示**一般 Android**（Stock Android）。崩潰和 ANR 的表現跟任何手機一樣，見下面。
- 相機＋AI 在手機上也是真的。Camera2 和 LiteRT 都是標準 Android，只是挑到的後端可能不同（GPU 或 CPU）。
- 相機格的**手電筒**開關和**偵測到時震動**設定，在手機上也能用。裝置沒有閃光燈或震動器時，這兩項會自動隱藏。

### 程式怎麼分辨真實還是模擬

有三層判斷，由粗到細：

| 判斷 | 回答什麼 | 在哪裡用 |
|---|---|---|
| `Cel.platformPresent()` | 這台有沒有 Kahlali 平台套件（而且本應用程式看得到） | 很快，任何執行緒都可以 |
| `Cel.network()`／`Cel.location()` → `Svc.source` | `REAL`（接到平台）或 `SIM`。`Svc.why` 說明為什麼是模擬 | 背景執行緒（綁定最多等 3 秒） |
| 畫面上的徽章 | 同一個答案，顯示給人看 | `card.source(svc)` |

`Svc.why` 的原因有三種：找不到服務、綁定逾時、被強制模擬。

畫面要顯示什麼，請依這幾個判斷決定，不要用機型去猜。

### 降級怎麼寫

做法是：取得服務一次、呼叫它、標出答案從哪裡來。「拿不到」有兩種情況，意思不一樣。

- **模擬。** 這台沒有 Kahlali，例如手機或模擬器；或是你強制模擬。開發期間這是正常的。功能照樣用模擬資料執行，標清楚就好。
- **未授權。** 這台**有** Kahlali，也綁定成功了，但你的應用程式不在 API 允許清單裡。讀取類呼叫會丟出 `SecurityException`，設定類呼叫會回 `STATUS_DENIED`。這時要顯示「未授權」和提示，因為得有人去改允許清單。手機上不會發生這種情況。

```kotlin
// 在背景執行緒：Cel.network() 可能要等綁定
val s = Cel.network()                         // Svc<ICelNetwork>：真的或模擬的，同一支介面
val text = try {
    Describe.status(s.api.status)             // 手機上和 Kahlali 上是同一個呼叫
} catch (t: Throwable) {
    if (Cel.denied(t)) {                      // 有 Kahlali、但沒授權：直說
        runOnUiThread { card.denied(Cel.allowlistHint()) }
        return
    }
    "讀取失敗：${t.message}"
}
runOnUiThread { card.source(s); body.text = text }   // 徽章「實機」或「模擬」＋原因

// 設定類呼叫不丟例外，用回傳值表示被拒：
if (Cel.location().api.requestFix() == ICelLocation.STATUS_DENIED) showNotAuthorized()
```

這個範例的網路、定位兩格（`app/src/main/java/.../NetCard.kt`）就是這種寫法的完整範例。

### manifest 的 `<queries>`

從 Android 11 開始，應用程式看不到沒有宣告的其他套件。所以要宣告平台套件。

在 Kahlali 上，平台套件以系統使用者 ID 執行，所以少了這段也看得到。這是在 Android 16 上實測的。不過還是請留著，因為這是宣告依賴的標準做法。

```xml
<manifest ...>
    <queries>
        <package android:name="com.coreedgelab.celshell" />
    </queries>
    ...
</manifest>
```

如果你用 `:diag` library，這段會自動合併進來。如果你自己綁定服務，就要加進你自己的 manifest。

### 一般手機和 Kahlali 的差別

- **自我修復。** 在一般手機上，普通的應用程式（沒有設成主畫面應用程式）崩潰後就會一直關著。只有你自己寫的程式、或管理應用程式能把它重新打開。ANR 時會跳出系統對話框。自癒格的結束紀錄在手機上照樣看得到，因為那是標準 Android API。在 Kahlali 上，交給 Kahlali 管理的應用程式崩潰或 ANR 後，平台會把它重新啟動，不會跳對話框。在鎖定模式下，只要不是刻意停止，應用程式一結束就會被重新啟動。你的應用程式不必為此自己寫看門狗。
- **模擬的數值是假的。** 在模擬模式下，設定類呼叫什麼都不會改，回傳結果會寫明這一點。不要拿模擬的數字判斷平台的行為。
- **工業 IO 不在社群版裡。** 社群版在任何裝置上都不提供 GPIO、UART、I2C，Kahlali 裝置也一樣，所以這部分也沒有東西可以模擬。

### 搬到現場設備

把同一支 APK 裝到 Kahlali 上，再允許它呼叫 API，見[在 Kahlali 上](#在-kahlali-上允許應用程式呼叫-api)。頁首會變成 **Kahlali 平台：已連上**，各列從**模擬**變成**實機**，同一份程式碼改成接到平台。不必重新編譯，也沒有第二套程式。

## AI 後端

後端是自動挑選的。每一個候選都要「建好，並實際跑一次」才算數。失敗的話，應用程式會關掉它、記下原因、換下一個。應用程式不會崩潰。

在自動模式下，能跑的候選接著會**實測**速度：

- 先跑幾次暖機，再計時最多 10 次。每個後端最多花大約 1 秒。
- 中位數最快的勝出。只有一個例外：GPU／NPU 只比 CPU 慢不到 10% 時，還是選加速器，因為延遲差不多，推論又不佔用 CPU。這時流程圖上的 CPU 會標「快不到 10%」。
- CPU 先量，當作基準。GPU 在兩種情況下會提早放棄、不再量測：初始化超過 1 秒，或第一次推論超過「1 秒」與「目前最快者的 10 倍」兩者中較小的那個。流程圖會標「較慢」並寫出原因，例如「首次推論 1.0 s，略過」。這樣一個明顯贏不了的後端，不會拖慢第一次啟動。
- 判斷規則在 `BackendPick.kt`，都是純函式。`bash hosttest/run.sh` 會在主機上跑它的測試。

有 GPU，不代表在這台上 GPU 推論就比 CPU 快。例如在某台 AMD Radeon 780M 的 x86 容器上，GPU delegate 量到 25 ms，XNNPACK 是 16 ms，所以會用 CPU。GPU delegate 是 LiteRT 用 GPU 跑模型的外掛。XNNPACK 是 LiteRT 在 CPU 上用的程式庫。結果畫在流程圖上（例如「GPU 25.2 ms、CPU 15.7 ms → 選 CPU」），也會寫進 logcat（`adb logcat -s CelSample`，英文）。

選擇的結果存在應用程式的私有資料裡，下次啟動直接沿用。只要模型、系統版本、GPU 驅動、應用程式安裝、CPU 數量其中一項變了，就會重新量測。在畫面上點回「自動」也會重新量測。手動指定的後端不量測，也不快取。

| 平台 | 會試的後端 |
|---|---|
| 有硬體 GPU | **GPU**（LiteRT GPU delegate）→ CPU |
| 沒有 | **CPU**（XNNPACK），一定可用 |
| 軟體 GPU（SwiftShader／llvmpipe，例如容器） | **CPU**，GPU 直接跳過 |

軟體 GPU，例如 SwiftShader 或 llvmpipe，是用 CPU 來畫圖。它會被跳過有兩個原因：在 CPU 上模擬 GPU 只會更慢，而且會跟畫面搶同一個軟體算圖器。

點畫面可以指定偏好的後端。指定的後端失敗時，一樣會往下退。長按可以切換信心門檻。

退回的過程畫成預覽下方的一列流程圖。每個後端一個節點，照嘗試的順序連起來。節點有四種狀態：

- **✓ 使用中**
- **○ 較慢**（能用，附上量到的毫秒數）
- **✕ 不可用**（附一行原因）
- **– 未嘗試**

四種的形狀和文字都不同，不靠顏色也看得懂。點一下可以展開完整原因和對應的 logcat。診斷頁有含延遲的完整版。這個元件是 `:diag` 的 `AccelFlowView`，可以直接用在你自己的應用程式。

**NNAPI** 是 Android 舊的 AI 加速器介面。它從 Android 15 起已經棄用，所以**不在**自動順序裡，只留作舊裝置的手動選項。

模型是 EfficientDet-Lite0（COCO，uint8 輸入 320×320），授權 Apache-2.0。來源和 sha256 見 [`models/models.json`](../models/models.json)。要換模型，就在那裡新增一筆，檔名帶新的版本號。不要覆蓋舊檔。

## 嵌進你自己的應用程式（`:diag`）

`:diag` 是一個 Android library，包含三樣東西：

- 連線層：綁定平台服務，拿不到時改用模擬。
- 模擬層。
- 一頁「Kahlali 診斷」。

它不依賴 AndroidX 或 Material，所以嵌進你的應用程式不會多拉進其他依賴。

```kotlin
// settings.gradle：include ':diag'（或用 ./gradlew :diag:assembleRelease 產生的 AAR）
// app/build.gradle：implementation project(':diag')
CelDiag.open(context)                   // 在你的設定選單加一項，開一頁診斷
val v = CelDiagView(context)            // 或嵌進你自己的畫面
```

診斷頁只**讀取**資料：平台與各 API 的狀態、介面版本、NNAPI 裝置。字串資源一律以 `celdiag_` 開頭，不會跟你的撞名。manifest 的 `<queries>` 會自動合併。

## 你的應用程式自己有畫面時

Kahlali 不碰你的畫面。你的應用程式就是在前景的那一支，也就是交給 Kahlali 管理的應用程式；它在前景正常執行時，平台不會在上面疊加任何東西。鎖定時會出現 Kahlali 自己的畫面：按返回會短暫出現鎖定畫面，按 Home 會打開唯讀主控台，應用程式被結束後會顯示「正在重新啟動」（見[鎖定之後的畫面](https://github.com/kahlali/kahlali-container/blob/main/README.zh-TW.md#鎖定之後的畫面)）。平台的能力全部透過這裡示範的 API 取得。沒有一個需要畫面，也不需要使用者按確認。診斷頁是選配的。可以放在你自己的設定或隱藏選單後面，不想要就不放。

## 授權

你可以任選一種授權：Apache License 2.0（[`LICENSE-APACHE`](../LICENSE-APACHE)）或 MIT（[`LICENSE-MIT`](../LICENSE-MIT)），`SPDX-License-Identifier: Apache-2.0 OR MIT`。第三方元件見 [`NOTICE`](../NOTICE)。這些授權不包含 Kahlali 名稱與標誌。

Android 是 Google LLC 的商標。Kahlali 以 Android 開放原始碼專案（AOSP）為基礎。其他名稱屬於各自的擁有者，只用來指明 Kahlali 搭配的軟硬體。見 [TRADEMARK.zh-TW.md](https://github.com/kahlali/kahlali-container/blob/main/TRADEMARK.zh-TW.md)。

<p align="center"><img src="docs/assets/kahlali-logo.svg" width="120" alt="Kahlali"></p>

# Kahlali SDK 範例程式：平台能力一頁看完

[English](README.md)

這是一支 Android 範例應用程式，給想在 Kahlali 上開發應用程式的人看。它把 Kahlali 平台的能力集中在一支應用程式裡，也示範你的程式要怎麼呼叫這些能力。

首頁一列是一個主題。主題頁的左邊是程式碼，右邊是在這台裝置上實際執行的結果。

裝在 Kahlali 裝置上時，它用的是真的平台服務。裝在一般手機或 Android 模擬器上時，它會自動切到**模擬模式**，畫面上會清楚標出「模擬」。所以你可以先在手機上試完整個流程，之後再把同一支 APK 裝到 Kahlali 裝置上。

## 它示範什麼

- **自我修復**：故意讓應用程式崩潰或卡住，看 Kahlali 把它重新啟動。
- **相機＋AI 偵測**：相機即時畫面加上物件偵測，以及實際用的是哪個加速器（GPU 或 CPU）。
- **網路狀態與事件**，包括連線自癒狀態。
- **定位**：這台裝置有哪些定位能力。
- **應用程式結束原因**：應用程式為什麼結束，以及 Kahlali 重新啟動它時會帶給它什麼資訊。
- **版本與能力檢查**，以及可以嵌進你自己應用程式的診斷頁。

每個主題的說明見[詳細說明](docs/details.zh-TW.md#首頁的主題)和 [`SAMPLES.md`](SAMPLES.md)。每個功能在哪個檔案，見[功能與檔案對照表](FEATURE-MAP.zh-TW.md)。

## 需要準備

每一項都附安裝指令。已經裝好的工具，可以跳過那一行。「版本」欄寫「實測」的，是我們用的版本，不是最低要求。不需要 AOSP 原始碼樹，不需要 Kahlali 裝置，也不需要容器。

| 軟體（在你的開發電腦上） | 怎麼裝 | 版本 |
|---|---|---|
| git | Ubuntu：`sudo apt install git`。macOS：`xcode-select --install` | — |
| JDK | Android Studio 內附一份。沒裝 Android Studio 的話：Ubuntu `sudo apt install openjdk-17-jdk`，macOS `brew install openjdk@17` | 17 以上。我們用 JDK 25 建置 |
| Android SDK 元件 | Android Studio 的 SDK Manager，或 `sdkmanager` 指令（在下面） | Platform 36、NDK 28.2.13676358（建置指定要這一版）、CMake 3.22.1（我們用這一版建置）、build-tools、Platform-Tools。裝好約 3.4 GB |
| 告訴 Gradle SDK 在哪 | macOS 用 `export ANDROID_HOME=$HOME/Library/Android/sdk`，Linux 用 `export ANDROID_HOME=$HOME/Android/Sdk`（Android Studio 預設的資料夾）；或在 `local.properties` 寫 `sdk.dir=…` | — |
| adb | 在上面的 Platform-Tools 裡。確認：`adb version` | 實測：37.0.0 |

不用 Android Studio 的話，到 [Android Studio 下載頁](https://developer.android.com/studio#command-line-tools-only)下載你系統的「Command line tools only」，放到 SDK 要放的地方，再裝這些元件：

```sh
export ANDROID_HOME=$HOME/Library/Android/sdk    # Linux: $HOME/Android/Sdk
mkdir -p "$ANDROID_HOME/cmdline-tools"
unzip commandlinetools-*.zip -d "$ANDROID_HOME/cmdline-tools"
mv "$ANDROID_HOME/cmdline-tools/cmdline-tools" "$ANDROID_HOME/cmdline-tools/latest"
"$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" --sdk_root="$ANDROID_HOME" \
  "platforms;android-36" "build-tools;36.0.0" "ndk;28.2.13676358" "cmake;3.22.1" "platform-tools"
```

執行前，請先讀 [Android SDK 條款](https://developer.android.com/studio/terms)。現行的命令列工具（2026 年 12 月確認，24.0 版）裡，`sdkmanager` 會把工作交給較新的 [Android CLI](https://d.android.com/tools/agents/android-cli)。它會印出條款的連結，然後直接安裝，不會要你按同意，所以不用再跑 `sdkmanager --licenses`。它也會在 `~/.android` 底下多放約 260 MB，而且預設會收集使用資料。要關掉的話，執行前在 `~/.androidrc` 放一行 `--no-metrics`（我們用 24.0 版確認過；細節見 Android CLI 的頁面）：`echo --no-metrics >> ~/.androidrc`

執行應用程式：Android 13（API 33）以上的裝置，或 Android 模擬器。實體手機要在開發人員選項裡打開 USB 偵錯（[做法](https://developer.android.com/studio/debug/dev-options)）。

我們在 macOS（Apple silicon）上建置過；還沒在 Linux（x86_64）上建置過；Windows 沒有測過。

## 建置與安裝

```sh
git clone https://github.com/kahlali/kahlali-sample.git
cd kahlali-sample
./gradlew :app:assembleDebug            # 第一次會下載模型（約 4.4 MB），驗 sha256
adb install -r --no-incremental app/build/outputs/apk/debug/app-debug.apk
adb logcat -s CelSample
```

在 10 核、已經裝好 SDK 的 Apple silicon 筆電上，第一次 build 花了 43 秒。你 build 出來的 APK 套件名是 `com.coreedgelab.cel.sample.dev`，可以跟 Kahlali 映像裡內建的範例同時安裝。

SDK 的確切版本、磁碟與記憶體需求、離線 build 和展示模式，見[詳細說明](docs/details.zh-TW.md#開發機)。

## 主要限制

- **在 Kahlali 上要先允許。** 在 Kahlali 裝置上，只有交給 Kahlali 管理的應用程式，或在 API 允許清單裡的應用程式（主控台設定，正式上線時寫在部署設定），才能呼叫平台。見[在 Kahlali 上](docs/details.zh-TW.md#在-kahlali-上允許應用程式呼叫-api)。
- **模擬的數值是假的。** 不要拿來判斷平台的行為。見[模擬模式](docs/details.zh-TW.md#模擬模式)。
- **正式版沒有網路定位**，因為它不帶 Google 服務，而 AOSP 本身沒有網路定位。
- **工業 IO**（GPIO、UART、I2C）不在社群版裡。
- **NNAPI** 從 Android 15 起已經棄用，不在自動選擇加速器的順序裡。

## 看更多

- [詳細說明](docs/details.zh-TW.md)：這一頁沒寫的內容都在這裡。
- [在一般 Android 手機上開發](docs/details.zh-TW.md#在一般-android-手機上開發)：程式怎麼分辨真實還是模擬、降級怎麼寫。
- [AI 後端](docs/details.zh-TW.md#ai-後端)：加速器怎麼挑、怎麼量。
- [嵌進你自己的應用程式](docs/details.zh-TW.md#嵌進你自己的應用程式diag)（`:diag`）
- [你的應用程式自己有畫面時](docs/details.zh-TW.md#你的應用程式自己有畫面時)
- [Kahlali SDK 手冊](https://github.com/kahlali/kahlali-sdk/blob/main/docs/README.md#繁體中文)：概念、錯誤碼和 API 參考。

## 授權

雙授權擇一：Apache License 2.0（[`LICENSE-APACHE`](LICENSE-APACHE)）或 MIT（[`LICENSE-MIT`](LICENSE-MIT)）。第三方元件見 [`NOTICE`](NOTICE)。這些授權不包含 Kahlali 名稱與標誌，見[授權](docs/details.zh-TW.md#授權)。
Android 是 Google LLC 的商標。見 [TRADEMARK.zh-TW.md](https://github.com/kahlali/kahlali-container/blob/main/TRADEMARK.zh-TW.md)。

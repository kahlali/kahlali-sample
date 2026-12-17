# Kahlali SDK Samples: details

[繁體中文](details.zh-TW.md)

This page has the details that the [README](../README.md) leaves out. Read the README first.

## Topics on the home screen

### Self-healing

- There are two buttons: **Crash now** and **Hang (ANR)**. An ANR is what Android calls an app that has stopped responding. Each button asks you to confirm with **Run**.
- The page shows the app's recent exit records. It also tells you where the console keeps the device-wide kill log.
- The exit records come from the standard `ActivityManager.getHistoricalProcessExitReasons`. Bringing the app back is done by Kahlali, not by the app.

### Camera + AI detection, Choosing an accelerator

- You see a live Camera2 preview with object-detection boxes. Camera2 is the standard Android camera API.
- The page shows which backend is actually used and the time per frame. A backend is the part of the device that runs the AI model, such as the CPU or the GPU. If the GPU cannot be used, the app falls back to the CPU. You can also measure every backend.
- APIs used: Camera2 and LiteRT. LiteRT is Google's library for running AI models on the device.

### Network status & events

- The page shows links, the default route, the connection self-heal state and events. Connection self-heal means the connection comes back by itself after it drops.
- The **Scan Wi-Fi** button shows what a write call returns.
- API used: `ICelNetwork` (read calls, plus `startWifiScan`).

### Location

- The page shows the GNSS and fused location capability, the master switch, and whether network location exists. GNSS is satellite positioning, such as GPS. Fused location combines several location sources.
- Release images have no network location. They have no Google services, and AOSP has no network location of its own.
- You can request one fix. It returns only a status: pending, got a fix, or timed out.
- API used: `ICelLocation`. It deliberately gives no coordinates. Once there is a fix, the app reads them itself with the standard `LocationManager`. The app needs location permission for that.

### App exit reasons

- The buttons are **Crash now**, **Kill process**, and **Start work** / **Pause**. The sample saves every step itself. After it is killed or restarted, it continues from the saved step.
- The page shows the app's exit records.
- When Kahlali restarts the app automatically, it passes the reason and the count in the launch intent. The intent is the message Android uses to start the app. The values are in the extras `cel.restart_reason` / `cel.restart_count`, and this page shows them.
- API used: the standard `ActivityManager.getHistoricalProcessExitReasons`.

### Version & capability check, Diagnostics page

- The page checks the interface version first, then the capabilities. When something is missing, it shows `UNSUPPORTED` with the reason.
- There is also a diagnostics page that you can embed in your own app.
- APIs used: `ICelNetwork` and `:diag`.

### Standard Android or Kahlali extras

Every home row and the top of every topic page carry a small tag.

- **Standard Android** means standard Android APIs are enough. The page only shows one way to write it.
- **Kahlali extras** means it needs the Kahlali platform.
- Both tags mean a standard API plus what Kahlali adds.

For each topic, [`SAMPLES.md`](../SAMPLES.md) lists what standard Android already does and what Kahlali adds ("Standard Android vs Kahlali").

### Show code

The network status page has a **Show code** button. It shows the same call written three ways, each inside an Android app: Kotlin, Python and .NET.

- Python runs through Chaquopy, a tool that lets an Android app run Python.
- .NET goes through a C# binding for .NET for Android.
- A fourth tab, C, explains that C code calls it through the Java/Kotlin layer.

The snippets are not written separately. They are extracted from the sample sources at build time. The extraction follows `[snippet:name]` markers under `snippets/` and in the app itself. The Python and .NET snippets are excerpts from a larger app, so they do not build on their own.

### Demo dashboard

This command opens a one-page dashboard instead of the topic list: `adb shell am start -n com.coreedgelab.cel.sample/.MainActivity --ez demo true`.

- It has four cards: Camera + AI, Network, Location and Self-healing. The Self-healing card is the same as the **Self-healing** topic on the home screen.
- At the top right is **Kahlali Diagnostics**. This is the embeddable page from the `:diag` module (see [Embed it in your own app](#embed-it-in-your-own-app-diag)).
- There is also a switch to force simulated mode.

### Finding the code and the API docs

To find where each feature is in the code, see the [feature map](../FEATURE-MAP.md). For the API itself (concepts, error codes, reference), see the [Kahlali SDK guide](https://github.com/kahlali/kahlali-sdk/blob/main/docs/README.md).

## Development machine

To build the sample you need an ordinary development computer. You do not need an AOSP tree, a Kahlali device or a container.

- OS: macOS or Linux (x86_64). We built it on macOS (Apple silicon). Linux x86_64 uses the same standard Android toolchain, but we have not built this sample there yet. Windows is not tested.
- JDK: 17 or later. The project compiles for Java 17. We built it with JDK 25, the runtime bundled with Android Studio.
- Android SDK: Platform 36, NDK 28.2.13676358, CMake 3.22.1 and build-tools. The Android Gradle Plugin picks the build-tools version. Installed size on our machine: NDK 2.8 GB, platform 134 MB, build-tools 188 MB, CMake 94 MB, about 3.2 GB in all. The NDK is the big one.
- Where the SDK is: Gradle reads `ANDROID_HOME`, or `sdk.dir` in `local.properties`. Without either, the build stops with `SDK location not found`. The commands are in [What you need](../README.md#what-you-need).
- git, to get the source: `git clone https://github.com/kahlali/kahlali-sample.git`.
- Gradle: `./gradlew` downloads it (Gradle 9.4.1), so there is nothing to install. After the first build the Gradle home (`~/.gradle`) held about 0.7 GB: the distribution 148 MB and cached dependencies 547 MB. We *measured* this with a fresh Gradle home.
- Memory: 4 GB free *(suggested)*, 8 GB or more in total. `gradle.properties` gives the Gradle daemon a 3 GB heap (`-Xmx3072m`). The rest is for the Kotlin compiler and your IDE. We did not record peak memory.
- Disk: 10 GB free *(suggested)*. About 4 GB is used: SDK pieces 3.2 GB, Gradle home 0.7 GB, project and build output 0.2 GB. The rest is room for updates and your own work.
- Network: needed on the first build. It downloads Gradle, packages from Google Maven / Maven Central (AGP, LiteRT) and the detection model. The model is about 4.4 MB, and the build checks it against a SHA-256.
- Time: the first build took 43 s (*measured*). Later builds are incremental. We measured on a 10-core Apple-silicon laptop. The SDK was already installed, the Gradle home was fresh and the connection was fast. Installing the SDK and the NDK takes extra time, which depends on your network. The debug APK is 22 MB.
- A device to run it: Android 13 (API 33) or later, or the Android emulator. The APK has arm64-v8a and x86_64 code. The Kahlali container is Android 16.

## Build and install

The requirements are in [Development machine](#development-machine) above. The build and install commands are in the [README](../README.md#build-and-install).

`adb logcat -s CelSample` shows only what the sample logs under its own tag. logcat is the Android system log. The sample logs from the AI and camera pages (which backend was chosen, inference times) and from the crash and hang buttons. Starting the app or opening the other topic pages writes nothing there. So an empty log at first is normal.

Host-side unit tests need no device and download nothing: `bash hosttest/run.sh`. Run a Gradle build once before that. The script needs `java`, from `JAVA_HOME` or your `PATH`. With `ANDROID_HOME` or `ANDROID_SDK_ROOT` set, one test also checks its numbers against the SDK's `android.jar`; without it, that check is left out.

For offline builds, add `--offline`; then nothing is downloaded. But the first build needs the network to fetch the model. To build offline from the start, first put the model file in `models/cache/`. Its name and SHA-256 are in [`models/models.json`](../models/models.json). If the file is missing or its SHA-256 differs, the build stops. The message says where to put the file. `-PmodelCacheDir=<dir>` uses another cache directory.

The APK you build is `com.coreedgelab.cel.sample.dev`. The Kahlali image already contains the same sample as `com.coreedgelab.cel.sample`. You find it in the console under **Apps › Managed app › Sample app**. The two are separate apps and can be installed side by side, so you do not need to remove the built-in one. To build under another package name, for example your own: `./gradlew :app:assembleDebug -PcelApplicationId=<your.package>`.

The APK contains arm64-v8a and x86_64 code; x86_64 is for the Android emulator. Demo mode moves on its own, so there is something to see without anyone touching it:

```sh
adb shell am start -S -n com.coreedgelab.cel.sample.dev/com.coreedgelab.cel.sample.MainActivity --ez demo true
```

### Language

The text on screen comes from Android string resources. English is the default (`res/values/`), and Traditional Chinese is in `res/values-zh-rTW/`. The app follows the device language. Log messages (`adb logcat -s CelSample`) are not translated. They are always in English.

### API stubs

API stubs are the Java classes your code calls. They are generated from the AIDL files, the interface definitions of the platform services.

If `diag/libs/cel-api-stubs.jar` exists, the build uses it. That file comes from the [Kahlali SDK](https://github.com/kahlali/kahlali-sdk) release. Otherwise the same Java stubs are generated from the frozen AIDL in `api/aidl_api/` ([`gradle/cel-api.gradle`](../gradle/cel-api.gradle)). To get a standalone jar, for example for a .NET binding: `./gradlew :diag:celApiStubsJar` → `diag/build/cel-api/cel-api-stubs.jar`.

## On Kahlali: allow the app to call the API

Kahlali decides whether to allow a call by the **caller's identity**. It checks the UID, then the package name, then the signing certificate. The UID is the user ID Android gives each app. The app does not need, and should not hold, any password or token. Without authorization, the card shows "Not authorized" and how to fix it (see [Writing the fallback](#writing-the-fallback)).

What to do depends on the case:

- This is the app you handed over to Kahlali. The console calls it the managed app. You have nothing to do, because the managed app is always allowed.
- Trying it out: in the console, open **Apps › App permissions › API allowlist** (admin). Add `com.coreedgelab.cel.sample.dev`, the package you built. It takes effect immediately.
- Going live: put `package:signing-cert-SHA-256` in your deployment settings. If no certificate is pinned, the platform logs the SHA-256 it measured, so you can copy it.

## Simulated mode

When no Kahlali service is found, the whole page switches to simulated mode. On a real device you can also turn on **Force simulated**.

The simulator implements **exactly the same AIDL interfaces** as the platform (`ICelXxx.Stub`). So the screen code exists only once. Network and location data are made up, and IP addresses come from the ranges reserved for documentation. The values are fake. Do not use them to judge how the platform behaves.

## Developing on an ordinary Android phone

You can build and try your app on an Android 13+ phone or the Android emulator first. Later you move the **same APK** to a Kahlali device. Nothing in the screen code changes. Only where the data comes from changes.

### What happens on a phone

Without Kahlali the app switches to simulated mode by itself. It does not stop, and it does not show "not supported".

- The header at the top reads **Kahlali platform: simulated**.
- On the home screen, the rows that need the platform (Network, Location, Version) read **Simulated**. On their pages, a line marked **Simulated** says why, for example that Kahlali services were not found. The data comes from the same interface.
- The Self-healing row and the card on its page both read **Stock Android**. Crashes and ANRs behave the way they do on any phone (see below).
- Camera + AI is real on a phone too, because Camera2 and LiteRT are standard Android. Only the chosen backend may differ (GPU or CPU).
- The camera card's **Torch** switch and **Vibrate on detection** setting work on a phone as well. On a device without a flash or a vibrator they are hidden automatically.

### How your code tells real from simulated

There are three levels, from coarse to fine:

| Check | Answers | Where |
|---|---|---|
| `Cel.platformPresent()` | Is the Kahlali platform package on this device (and visible to this app)? | quick, any thread |
| `Cel.network()` / `Cel.location()` → `Svc.source` | `REAL` (talking to the platform) or `SIM`. `Svc.why` says why it is simulated | background thread (binding waits up to 3 s) |
| The badges | the same answer, on screen | `card.source(svc)` |

`Svc.why` has three possible reasons: not found, binding timed out, or forced.

Decide what the UI shows from these checks. Never decide it from the device model.

### Writing the fallback

Get the service once, call it, and show where the answer came from. There are two different "no" cases, and they mean different things.

- **Simulated.** There is no Kahlali here (a phone, the emulator), or you forced simulated mode. This is normal during development. Keep the feature working on simulated data and label it.
- **Not authorized.** Kahlali *is* here and the binding worked, but your app is not on the API allowlist. Read calls throw `SecurityException`, and write calls return `STATUS_DENIED`. Show "Not authorized" with the hint, because someone has to fix the allowlist. This never happens on a phone.

```kotlin
// On a background thread: Cel.network() may wait for the binding.
val s = Cel.network()                         // Svc<ICelNetwork>: real or simulated, same interface
val text = try {
    Describe.status(s.api.status)             // the same call on a phone and on Kahlali
} catch (t: Throwable) {
    if (Cel.denied(t)) {                      // Kahlali present, app not allowed: say so
        runOnUiThread { card.denied(Cel.allowlistHint()) }
        return
    }
    "Read failed: ${t.message}"
}
runOnUiThread { card.source(s); body.text = text }   // badge "Device" or "Simulated" plus the reason

// Write calls report denial in the result instead of throwing:
if (Cel.location().api.requestFix() == ICelLocation.STATUS_DENIED) showNotAuthorized()
```

The Network and Location cards in this sample (`app/src/main/java/.../NetCard.kt`) are complete examples of this pattern.

### The manifest `<queries>` entry

Since Android 11, an app cannot see other packages unless it declares them. So declare the platform package.

On Kahlali the platform package runs with the system user ID, so it is visible even without the entry. We measured this on Android 16. Keep the entry anyway, because it is the standard way to declare the dependency.

```xml
<manifest ...>
    <queries>
        <package android:name="com.coreedgelab.celshell" />
    </queries>
    ...
</manifest>
```

If you use the `:diag` library, this entry is merged in for you. If you bind the services yourself, add it to your own manifest.

### How an ordinary phone differs from Kahlali

- **Self-healing.** On a stock phone, an ordinary app (not set as the Home app) stays closed after a crash. Only your own code or a management app can restart it. An ANR shows the system dialog. The exit records on the Self-healing card still work on a phone, because they use a standard Android API. On Kahlali, the platform restarts the managed app after a crash or ANR, without a dialog. In lock mode it restarts the app whenever it ends unexpectedly. Your app needs no watchdog code for that.
- **Simulated values are fake.** Write calls in simulated mode change nothing, and the result says so. Do not use simulated numbers to judge how the platform behaves.
- **Industrial IO is not part of the community edition.** The community edition does not provide GPIO, UART or I2C on any device, Kahlali devices included. So there is nothing to simulate there.

### Moving to the device

Install the same APK on Kahlali and allow it to call the API (see [On Kahlali](#on-kahlali-allow-the-app-to-call-the-api)). The header changes to **Kahlali platform: connected**, the rows from **Simulated** to **Real**, and the same code now talks to the platform. There is no rebuild and no second code path.

## AI backends

The backend is chosen automatically. Every candidate must be built **and actually run once** before it counts. If it fails, the app closes it, records the reason and tries the next one. The app does not crash.

In automatic mode, every candidate that runs is then **measured**:

- It gets a few warm-up runs, then up to 10 timed runs. Each backend takes about one second at most.
- The one with the lowest median wins. There is one exception: a GPU/NPU within 10% of the CPU is still preferred. The latency is similar, and inference stays off the CPU. The CPU node then reads "Faster by <10%".
- The CPU is measured first, as the baseline. A GPU is dropped early, without further measuring, in two cases: its init takes over 1 s, or its first inference takes over the smaller of 1 s and 10× the fastest so far. It is then shown as "Slower" with the reason (e.g. "1st run 1.0 s, skipped"). That way a backend that clearly cannot win does not slow down the first start.
- The rules live in `BackendPick.kt` as pure functions. `bash hosttest/run.sh` runs their tests on the host.

Having a GPU does not by itself mean GPU inference is faster than the CPU on that device. For example, on one x86 container with an AMD Radeon 780M, the GPU delegate measured 25 ms and XNNPACK 16 ms, so the CPU is used. The GPU delegate is the LiteRT plug-in that runs the model on the GPU. XNNPACK is the library LiteRT uses on the CPU. The result is shown in the flow and in logcat (`adb logcat -s CelSample`), e.g. `GPU 25.2 ms, CPU 15.7 ms → using CPU`.

The choice is saved in the app's private data and reused on the next start. It is measured again if any of these changes: the model, the system build, the GPU driver, the app install or the CPU count. Tapping the preview back to **Auto** also measures again. A backend you pick by hand is never measured or saved.

| Platform | Backends tried |
|---|---|
| With a hardware GPU | **GPU** (LiteRT GPU delegate) → CPU |
| Without one | **CPU** (XNNPACK), always available |
| Software GPU (SwiftShader / llvmpipe, e.g. containers) | **CPU**; the GPU is skipped |

A software GPU, such as SwiftShader or llvmpipe, draws on the CPU. It is skipped for two reasons: emulating a GPU on the CPU is slower, and it competes with the screen for the same software renderer.

Tap the screen to pick a preferred backend. If your choice fails, it still falls back. Long-press to change the confidence threshold.

The fallback is drawn as a small flow under the preview. There is one node per backend, in the order tried. Each node is in one of four states:

- **✓ in use**
- **○ slower** (works, with its measured time)
- **✕ unavailable** (with a one-line reason)
- **– not tried**

Each state has its own shape and label, so it reads without colour too. Tap it for the full reasons and the matching logcat lines. The diagnostics page shows the full version with latency. The component is `AccelFlowView` in `:diag`, and you can reuse it in your own app.

**NNAPI** is the older Android interface for AI accelerators. It is deprecated since Android 15, so it is **not** in the automatic order. It is kept as a manual option for older devices.

The model is EfficientDet-Lite0 (COCO, uint8 input 320×320), under Apache-2.0. Its source and sha256 are in [`models/models.json`](../models/models.json). To change models, add an entry there with a new versioned file name. Do not overwrite the old file.

## Embed it in your own app (`:diag`)

`:diag` is an Android library with three parts:

- the connection layer, which binds the platform services and falls back to the simulator;
- the simulator;
- a **Kahlali Diagnostics** page.

It does not depend on AndroidX or Material, so it adds no dependencies to your app.

```kotlin
// settings.gradle: include ':diag'   (or use the AAR from ./gradlew :diag:assembleRelease)
// app/build.gradle: implementation project(':diag')
CelDiag.open(context)                   // add an item to your settings menu that opens the page
val v = CelDiagView(context)            // or embed it in your own screen
```

The page only **reads**: platform and API status, interface versions, NNAPI devices. Its string resources start with `celdiag_`, so they do not clash with yours. The manifest `<queries>` entry is merged automatically.

## When your app has its own UI

Kahlali does not touch your UI. Your app is the one in the foreground (the managed app); while it runs normally there, the platform draws nothing on top of it. While the device is locked, Kahlali shows its own screens: its lock screen briefly when you press Back, the read-only console when you press Home, and a restarting screen after the app is ended (see [What you see when the device is locked](https://github.com/kahlali/kahlali-container#what-you-see-when-the-device-is-locked)). You reach every platform feature through the APIs shown here. None of them needs a UI or a user confirmation. The diagnostics page is optional. You can put it behind your own settings or a hidden menu, or leave it out.

## License

You can choose either license: Apache License 2.0 ([`LICENSE-APACHE`](../LICENSE-APACHE)) or MIT ([`LICENSE-MIT`](../LICENSE-MIT)); `SPDX-License-Identifier: Apache-2.0 OR MIT`. Third-party components are listed in [`NOTICE`](../NOTICE). These licenses do not cover the Kahlali name and logo.

Android is a trademark of Google LLC. Kahlali is based on the Android Open Source Project (AOSP). Other names belong to their owners and are used only to identify what Kahlali works with. See [TRADEMARK.md](https://github.com/kahlali/kahlali-container/blob/main/TRADEMARK.md).

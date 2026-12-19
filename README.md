<p align="center"><img src="docs/assets/kahlali-logo.svg" width="120" alt="Kahlali"></p>

# Kahlali SDK Samples — the platform on one page

[繁體中文](README.zh-TW.md)

This is a sample Android app for people who want to build apps for Kahlali. It puts the Kahlali platform's features in one app, and shows how your code calls them.

The home screen lists one topic per row. A topic page shows the code on the left and the live result on this device on the right.

On a Kahlali device the app talks to the real platform services. On an ordinary phone or the Android emulator it switches to **simulated mode** by itself, and the screen is clearly labelled "Simulated". So you can try the whole flow on a phone first, and move the same APK to a Kahlali device later.

## What it shows

- **Self-healing**: crash or hang the app on purpose, and see Kahlali restart it.
- **Camera + AI detection**: a live camera preview with object detection, and which accelerator (GPU or CPU) is used.
- **Network status & events**, including the connection self-heal state.
- **Location**: what location features the device has.
- **App exit reasons**: why the app ended, and what Kahlali passes to it when it restarts the app.
- **Version & capability check**, and a diagnostics page you can embed in your own app.

Each topic is described in [the details](docs/details.md#topics-on-the-home-screen) and in [`SAMPLES.md`](SAMPLES.md). The [feature map](FEATURE-MAP.md) shows where each feature is in the code.

## What you need

Each item comes with its install command. If a tool is already installed, you can skip its line. In the Version column, *tested* means the version we used. It is not a minimum. You do not need an AOSP tree, a Kahlali device or a container.

| Software (on your development computer) | How to install | Version |
|---|---|---|
| git | Ubuntu: `sudo apt install git`. macOS: `xcode-select --install` | — |
| JDK | Android Studio comes with one. Without Android Studio: `sudo apt install openjdk-17-jdk` on Ubuntu, `brew install openjdk@17` on macOS | 17 or later. We built with JDK 25 |
| Android SDK pieces | Android Studio's SDK Manager, or the `sdkmanager` command (below) | Platform 36, NDK 28.2.13676358 (the build asks for this exact version), CMake 3.22.1 (we built with it), build-tools, Platform-Tools. About 3.4 GB installed |
| Where the SDK is | Gradle has to find the SDK: `export ANDROID_HOME=$HOME/Library/Android/sdk` on macOS or `export ANDROID_HOME=$HOME/Android/Sdk` on Linux (the folders Android Studio uses), or a `local.properties` file with `sdk.dir=…` | — |
| adb | Part of Platform-Tools, above. Check: `adb version` | Tested: 37.0.0 |

Without Android Studio, download "Command line tools only" for your system from the [Android Studio download page](https://developer.android.com/studio#command-line-tools-only), put them where the SDK will live, and install the pieces:

```sh
export ANDROID_HOME=$HOME/Library/Android/sdk    # Linux: $HOME/Android/Sdk
mkdir -p "$ANDROID_HOME/cmdline-tools"
unzip commandlinetools-*.zip -d "$ANDROID_HOME/cmdline-tools"
mv "$ANDROID_HOME/cmdline-tools/cmdline-tools" "$ANDROID_HOME/cmdline-tools/latest"
"$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" --sdk_root="$ANDROID_HOME" \
  "platforms;android-36" "build-tools;36.0.0" "ndk;28.2.13676358" "cmake;3.22.1" "platform-tools"
```

Read the [Android SDK terms](https://developer.android.com/studio/terms) before you run it. With the current command-line tools (checked in December 2026, version 24.0), `sdkmanager` hands the work to the newer [Android CLI](https://d.android.com/tools/agents/android-cli). It prints a link to the terms and installs without asking you to accept them, so `sdkmanager --licenses` is no longer needed. It also adds about 260 MB under `~/.android` and collects usage data by default. To turn that off, put `--no-metrics` in `~/.androidrc` before you run it (we checked this with version 24.0; the Android CLI page has the details): `echo --no-metrics >> ~/.androidrc`

To run the app: a device with Android 13 (API 33) or later, or the Android emulator. On a physical phone, turn on USB debugging in the developer options ([how](https://developer.android.com/studio/debug/dev-options)).

We have built the sample on macOS (Apple silicon). We have not built it on Linux (x86_64) yet, and Windows is not tested.

## Build and install

```sh
git clone https://github.com/kahlali/kahlali-sample.git
cd kahlali-sample
./gradlew :app:assembleDebug            # the first build downloads the model (about 4.4 MB) and checks its sha256
adb install -r --no-incremental app/build/outputs/apk/debug/app-debug.apk
adb logcat -s CelSample
```

On a 10-core Apple silicon laptop with the SDK already installed, the first build took 43 s. The APK you build is `com.coreedgelab.cel.sample.dev`. It can sit next to the sample that is already built into the Kahlali image.

The exact SDK versions, disk and memory needs, offline builds and demo mode are in [the details](docs/details.md#development-machine).

## Main limits

- **Allow it first on Kahlali.** On a Kahlali device the app can call the platform only if it is the app you handed over to Kahlali, or if it is on the API allowlist (in the console, or in your deployment settings when you go live). See [On Kahlali](docs/details.md#on-kahlali-allow-the-app-to-call-the-api).
- **Simulated values are fake.** Do not use them to judge how the platform behaves. See [Simulated mode](docs/details.md#simulated-mode).
- **No network location** in release images: they have no Google services, and AOSP has no network location of its own.
- **Industrial IO** (GPIO, UART, I2C) is not part of the community edition.
- **NNAPI** is deprecated since Android 15 and is not in the automatic accelerator order.

## Learn more

- [Details](docs/details.md): everything this page leaves out, in one place.
- [Developing on an ordinary Android phone](docs/details.md#developing-on-an-ordinary-android-phone): how your code tells real from simulated, and how to write the fallback.
- [AI backends](docs/details.md#ai-backends): how the accelerator is chosen and measured.
- [Embed it in your own app](docs/details.md#embed-it-in-your-own-app-diag) (`:diag`)
- [When your app has its own UI](docs/details.md#when-your-app-has-its-own-ui)
- [Kahlali SDK guide](https://github.com/kahlali/kahlali-sdk/blob/main/docs/README.md): concepts, error codes and the API reference.

## License

Dual-licensed, your choice: Apache License 2.0 ([`LICENSE-APACHE`](LICENSE-APACHE)) or MIT ([`LICENSE-MIT`](LICENSE-MIT)). Third-party components are listed in [`NOTICE`](NOTICE). These licenses do not cover the Kahlali name and logo; see [License](docs/details.md#license).
Android is a trademark of Google LLC. See [TRADEMARK.md](https://github.com/kahlali/kahlali-container/blob/main/TRADEMARK.md).

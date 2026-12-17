# Feature map: where each feature is in the source

[繁體中文](FEATURE-MAP.zh-TW.md) · [README](README.md)

Use this table to find the code behind what you see on screen. Paths are relative to this repository. The [Kahlali SDK examples](https://github.com/kahlali/kahlali-sdk/tree/main/examples) have smaller, one-file versions of the API calls. The [Kahlali SDK guide](https://github.com/kahlali/kahlali-sdk/blob/main/docs/README.md) describes the API itself.

## Platform APIs

| Feature | API | Where |
|---|---|---|
| Bind to the platform. Fall back to the simulator when the platform is not there. Tell a "not authorised" answer apart | `bindService`, `ICelNetwork.Stub.asInterface`, `SecurityException` | [`diag/src/main/java/com/coreedgelab/cel/diag/Cel.kt`](diag/src/main/java/com/coreedgelab/cel/diag/Cel.kt) (`Cel.network()`, `Cel.location()`, `Cel.denied()`, `Conn`) |
| `<queries>` entry for the platform package | manifest | [`diag/src/main/AndroidManifest.xml`](diag/src/main/AndroidManifest.xml) (merged into the app) |
| Network topic: status, self-heal state, events (register / unregister), Wi-Fi scan result (`ApplyResult`, container: `UNSUPPORTED` + `managed_by_host`) | `getStatus`, `getRecoveryStatus`, `registerCallback`, `unregisterCallback`, `startWifiScan` | [`network/StatusActivity.kt`](app/src/main/java/com/coreedgelab/cel/sample/network/StatusActivity.kt), [`network/EventsActivity.kt`](app/src/main/java/com/coreedgelab/cel/sample/network/EventsActivity.kt), [`network/WifiScanActivity.kt`](app/src/main/java/com/coreedgelab/cel/sample/network/WifiScanActivity.kt) |
| **Scan Wi-Fi** (a write call and its result) | `startWifiScan`, `onWifiScanResults`, `ApplyResult` | `NetCard.scan()` in the same file; text in [`Describe.kt`](diag/src/main/java/com/coreedgelab/cel/diag/Describe.kt) (`Describe.apply`) |
| Location topic: capabilities, master switch, satellites, **one fix** (`STATUS_DENIED` handled) | `ICelLocation.getCapabilities`, `getState`, `requestFix` | [`location/CapabilitiesActivity.kt`](app/src/main/java/com/coreedgelab/cel/sample/location/CapabilitiesActivity.kt), [`location/FixActivity.kt`](app/src/main/java/com/coreedgelab/cel/sample/location/FixActivity.kt) |
| Version & capability check: interface version → capabilities → `UNSUPPORTED` + reason | `getInterfaceVersion`, `getCapabilities`, `ApplyResult` | [`compat/VersionActivity.kt`](app/src/main/java/com/coreedgelab/cel/sample/compat/VersionActivity.kt) |
| Human-readable text for links, self-heal steps, status codes | — | [`diag/src/main/java/com/coreedgelab/cel/diag/Describe.kt`](diag/src/main/java/com/coreedgelab/cel/diag/Describe.kt) |
| Simulated mode (same AIDL interfaces, fake data) | `ICelNetwork.Stub`, `ICelLocation.Stub` | [`diag/src/main/java/com/coreedgelab/cel/diag/Simulator.kt`](diag/src/main/java/com/coreedgelab/cel/diag/Simulator.kt) |
| API stubs generated from the frozen AIDL | `aidl` (Build-Tools) | [`gradle/cel-api.gradle`](gradle/cel-api.gradle), [`api/aidl_api/`](api/aidl_api/) |
| **Show code**: the same call in C, Python, .NET and Kotlin (the Python and .NET snippets are excerpts from a larger app and do not build on their own) | — | [`app/src/main/java/com/coreedgelab/cel/sample/CodeView.kt`](app/src/main/java/com/coreedgelab/cel/sample/CodeView.kt); snippets cut at build time from `[snippet:net]` markers in `NetCard.kt`, [`snippets/python/main.py`](snippets/python/main.py), [`snippets/dotnet/CelNet.cs`](snippets/dotnet/CelNet.cs) by [`app/build.gradle`](app/build.gradle) |

## Self-healing

| Feature | API | Where |
|---|---|---|
| The **Self-healing** topic on the home screen: the Self-healing card (**Crash now**, **Hang (ANR)**, each confirmed with **Run**; recent exit records) | — | [`app/src/main/java/com/coreedgelab/cel/sample/app/SelfHealActivity.kt`](app/src/main/java/com/coreedgelab/cel/sample/app/SelfHealActivity.kt) (the page) and [`app/src/main/java/com/coreedgelab/cel/sample/SelfHealCard.kt`](app/src/main/java/com/coreedgelab/cel/sample/SelfHealCard.kt) (the card: `confirmCrash()`, `hang()`) |
| **Crash now** (the same code as on the Self-healing page), **Kill process**, **Start work** / **Pause** (resume after coming back), in the App exit reasons topic | `ActivityManager.getHistoricalProcessExitReasons` | [`app/src/main/java/com/coreedgelab/cel/sample/app/ExitReasonsActivity.kt`](app/src/main/java/com/coreedgelab/cel/sample/app/ExitReasonsActivity.kt) |
| The same Self-healing card on the demo dashboard (`--ez demo true`) | — | [`app/src/main/java/com/coreedgelab/cel/sample/SelfHealCard.kt`](app/src/main/java/com/coreedgelab/cel/sample/SelfHealCard.kt) |
| The app's exit records | `ActivityManager.getHistoricalProcessExitReasons` | `SelfHealCard.exitHistory()` in the same file |

## Camera and on-device AI

| Feature | API | Where |
|---|---|---|
| Camera2 preview and the detection loop | Camera2 | [`app/src/main/java/com/coreedgelab/cel/sample/CameraCard.kt`](app/src/main/java/com/coreedgelab/cel/sample/CameraCard.kt) |
| Detector, backend choice and fallback (GPU → CPU). Each backend must run once before it counts. Automatic mode measures each one after warm-up and picks the fastest, but still prefers a GPU/NPU within 10% of the CPU. The CPU is measured first. A GPU is dropped early if its init takes over 1 s or its first inference over min(1 s, 10× the fastest). The rules are in `BackendPick.kt`; the choice is cached in `ChoiceCache.kt` | LiteRT | [`app/src/main/java/com/coreedgelab/cel/sample/Detector.kt`](app/src/main/java/com/coreedgelab/cel/sample/Detector.kt) |
| Fallback flow drawing (✓ / ○ / ✕ / –) | — | [`diag/src/main/java/com/coreedgelab/cel/diag/AccelFlow.kt`](diag/src/main/java/com/coreedgelab/cel/diag/AccelFlow.kt) (`AccelFlowView`) |
| Detect a software renderer, so the GPU is skipped | OpenGL ES | [`diag/src/main/java/com/coreedgelab/cel/diag/GpuInfo.kt`](diag/src/main/java/com/coreedgelab/cel/diag/GpuInfo.kt) |
| Torch switch, vibrate on detection | `CameraManager.setTorchMode`, `VibratorManager` | Torch: [`CameraCard.kt`](app/src/main/java/com/coreedgelab/cel/sample/CameraCard.kt); vibration: [`CameraExtras.kt`](app/src/main/java/com/coreedgelab/cel/sample/CameraExtras.kt) (`DetectBuzz`) |
| Model download and SHA-256 check at build time | — | [`models/models.json`](models/models.json), `fetchModels` in [`app/build.gradle`](app/build.gradle) |
| NNAPI device list (diagnostics page) | NDK NNAPI | [`diag/src/main/cpp/nnapi_jni.c`](diag/src/main/cpp/nnapi_jni.c), [`NnapiNative.kt`](diag/src/community/java/com/coreedgelab/cel/diag/NnapiNative.kt) |

## Dashboard and diagnostics page

| Feature | Where |
|---|---|
| Home: topic list (generated from [`topics.json`](topics.json); full list in [`SAMPLES.md`](SAMPLES.md)) | [`app/src/main/java/com/coreedgelab/cel/sample/MainActivity.kt`](app/src/main/java/com/coreedgelab/cel/sample/MainActivity.kt) |
| Topic page shell (code on the left, result on the right; in portrait the result is on top) and the code pane (snippets are cut from the source and coloured at build time) | [`topic/TopicShell.kt`](app/src/main/java/com/coreedgelab/cel/sample/topic/TopicShell.kt), [`topic/CodePane.kt`](app/src/main/java/com/coreedgelab/cel/sample/topic/CodePane.kt), [`gradle/TopicsGen.groovy`](gradle/TopicsGen.groovy) |
| Topic **Camera + AI detection** (preview, boxes, count per class, FPS, measured backend; "No camera" + "Use simulation") | [`ai/DetectActivity.kt`](app/src/main/java/com/coreedgelab/cel/sample/ai/DetectActivity.kt), [`detect/`](app/src/main/java/com/coreedgelab/cel/sample/detect/) |
| Dashboard (one card per platform capability), demo mode (`--ez demo true`) | [`app/src/main/java/com/coreedgelab/cel/sample/DashboardActivity.kt`](app/src/main/java/com/coreedgelab/cel/sample/DashboardActivity.kt) |
| **Kahlali Diagnostics** page (`CelDiag.open`, `CelDiagView`) | [`diag/src/main/java/com/coreedgelab/cel/diag/CelDiag.kt`](diag/src/main/java/com/coreedgelab/cel/diag/CelDiag.kt) |
| Edition-specific parts (community) | [`app/src/community/`](app/src/community/), [`diag/src/community/`](diag/src/community/) |
| Strings (English, Traditional Chinese) | `app/src/main/res/values*/`, `diag/src/main/res/values*/` |
| Shared UI helpers (no AndroidX) | [`diag/src/main/java/com/coreedgelab/cel/diag/Ui.kt`](diag/src/main/java/com/coreedgelab/cel/diag/Ui.kt) |

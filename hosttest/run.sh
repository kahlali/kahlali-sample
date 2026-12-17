#!/bin/bash
# SPDX-License-Identifier: Apache-2.0 OR MIT
# Copyright (C) 2026 Hsin-Hsien Lee
# Host unit tests: BackendPick (rules for picking the backend automatically, plain Kotlin) + FrameTiming (the camera page's
# per-frame inference median, plain Kotlin) + RendererName (shortened
# GPU names keep brackets balanced, plain Kotlin) + AiLane (camera card's and AI pages' Detector on one queue, plain Kotlin)
# + CameraTrouble (camera error codes to sentences, plain Kotlin) + TopicsGen (the topics.json
# generator, snippet extraction and highlighting, Groovy). Downloads nothing: uses the Kotlin compiler already in the
# Gradle cache and the Groovy bundled with the Gradle distribution (both exist after running ./gradlew once).
#   bash hosttest/run.sh
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
C=${GRADLE_USER_HOME:-$HOME/.gradle}/caches/modules-2/files-2.1
jar() { find "$C/$1" -name "$2-[0-9]*.jar" ! -name '*sources*' 2>/dev/null | sort -V | tail -1; }
KV=2.2.10
cp=""
for spec in "org.jetbrains.kotlin/kotlin-compiler-embeddable/$KV kotlin-compiler-embeddable" \
            "org.jetbrains.kotlin/kotlin-stdlib/$KV kotlin-stdlib" \
            "org.jetbrains.kotlin/kotlin-script-runtime/$KV kotlin-script-runtime" \
            "org.jetbrains.kotlin/kotlin-reflect/$KV kotlin-reflect" \
            "org.jetbrains.kotlin/kotlin-daemon-embeddable/$KV kotlin-daemon-embeddable" \
            "org.jetbrains.kotlinx/kotlinx-coroutines-core-jvm kotlinx-coroutines-core-jvm" \
            "org.jetbrains/annotations/13.0 annotations"; do
  set -- $spec; j=$(jar "$1" "$2")
  [ -n "$j" ] || { echo "$2 not found in the Gradle cache ($C); run ./gradlew :app:assembleDebug in this folder once first" >&2; exit 2; }
  cp="$cp:$j"
done
cp=${cp#:}
stdlib=$(jar org.jetbrains.kotlin/kotlin-stdlib/$KV kotlin-stdlib)
out=$(mktemp -d); trap 'rm -rf "$out"' EXIT
J=${JAVA_HOME:+$JAVA_HOME/bin/}java
"$J" -cp "$cp" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -cp "$stdlib" -nowarn -d "$out" \
  "$here/../app/src/main/java/com/coreedgelab/cel/sample/BackendPick.kt" "$here/BackendPickTest.kt"
"$J" -cp "$out:$stdlib" com.coreedgelab.cel.sample.BackendPickTestKt

# -- FrameTiming (plain Kotlin): the camera page's inference time = median of the last 30 frames after dropping 3 warm-up frames
#    (it showed the one cold run made when the page opened: 154 ms on Pi 5 vs ~23 ms per frame, PI5-INFER-REMEASURE) --
"$J" -cp "$cp" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -cp "$stdlib" -nowarn -d "$out" \
  "$here/../app/src/main/java/com/coreedgelab/cel/sample/FrameTiming.kt" "$here/FrameTimingTest.kt"
"$J" -cp "$out:$stdlib" com.coreedgelab.cel.sample.FrameTimingTestKt
#    ...and the camera page shows it: no number from the start-up measurement in the "in use" line of the backend bars.
dv="$here/../app/src/main/java/com/coreedgelab/cel/sample/detect/DetectViews.kt"
da="$here/../app/src/main/java/com/coreedgelab/cel/sample/ai/DetectActivity.kt"
if ! grep -q 'FrameTiming(' "$da" || ! grep -q 'fun live(' "$dv" || ! grep -q 'timing.add(d.lastMs)' "$da"; then
  echo "  FAIL DetectActivity must feed FrameTiming per frame and BackendBars must show it (live)"; echo "FrameTimingUse: 0 passed, 1 failed"; exit 1
fi
echo "FrameTimingUse: 1 passed, 0 failed"

# -- RendererName (plain Kotlin): shortened GPU names keep their brackets balanced (B149/B154) --
"$J" -cp "$cp" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -cp "$stdlib" -nowarn -d "$out" \
  "$here/../diag/src/main/java/com/coreedgelab/cel/diag/RendererName.kt" "$here/RendererNameTest.kt"
"$J" -cp "$out:$stdlib" com.coreedgelab.cel.diag.RendererNameTestKt

# -- AiLane (plain Kotlin): the camera card's Detector is built, used and closed on one queue; Force simulation
#    (stop() + start() back to back) must not close the same Detector twice (e2e SMP-086, XNNPACK delegate deleted twice) --
"$J" -cp "$cp" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -cp "$stdlib" -nowarn -d "$out" \
  "$here/../app/src/main/java/com/coreedgelab/cel/sample/AiLane.kt" "$here/AiLaneTest.kt"
"$J" -cp "$out:$stdlib" com.coreedgelab.cel.sample.AiLaneTestKt
#    ...and CameraCard really uses it: no per-start "ai" HandlerThread / "ai-once" thread of its own any more.
cc="$here/../app/src/main/java/com/coreedgelab/cel/sample/CameraCard.kt"
bad=$(grep -nE 'aiThread|HandlerThread\("ai"\)|"ai-once"' "$cc" || true)
if [ -n "$bad" ] || ! grep -q 'AiLane()' "$cc"; then
  echo "${bad:-  (no AiLane() in CameraCard.kt)}" | sed 's/^/  FAIL camera card AI work off the AiLane: /'
  echo "CameraCardLane: 0 passed, 1 failed"; exit 1
fi
echo "CameraCardLane: 1 passed, 0 failed"
#    ...and so do the two AI topic pages (same bug: onResume made a new thread, onPause queued the close on the old one).
lane_fail=0
for f in ai/DetectActivity.kt ai/MeasuredBackendActivity.kt; do
  p="$here/../app/src/main/java/com/coreedgelab/cel/sample/$f"
  bad=$(grep -nE 'HandlerThread\(' "$p" || true)
  if [ -n "$bad" ] || ! grep -q 'AiLane(' "$p" || ! grep -q 'ai.shutdown()' "$p"; then
    echo "${bad:-  (no AiLane(...) / ai.shutdown() in $f)}" | sed "s|^|  FAIL $f AI work off the AiLane: |"; lane_fail=$((lane_fail + 1))
  fi
done
echo "ActivityLane: $((2 - lane_fail)) passed, $lane_fail failed"; [ "$lane_fail" -eq 0 ] || exit 1
#    ...and the pages' lifecycle (quick pause -> resume, frames after onPause, onDestroy, sub-topic switches) on one AiLane:
#    a model of DetectActivity / MeasuredBackendActivity with a fake Detector whose close() is not idempotent.
"$J" -cp "$cp" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -cp "$stdlib" -nowarn -d "$out" \
  "$here/../app/src/main/java/com/coreedgelab/cel/sample/AiLane.kt" "$here/ActivityLaneTest.kt"
"$J" -cp "$out:$stdlib" com.coreedgelab.cel.sample.ai.ActivityLaneTestKt

# -- CameraTrouble (plain Kotlin): camera error codes -> a sentence people understand (camera turned off by the administrator
#    showed "Camera error 3" / "CAMERA_DISABLED (1): connectDeviceImpl:..."). android.jar, if the SDK is there, cross-checks the numbers. --
"$J" -cp "$cp" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -cp "$stdlib" -nowarn -d "$out" \
  "$here/../app/src/main/java/com/coreedgelab/cel/sample/detect/CameraTrouble.kt" "$here/CameraTroubleTest.kt"
ajar=$(ls -d "${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/nonexistent}}"/platforms/android-*/android.jar 2>/dev/null | sort -V | tail -1 || true)
"$J" -cp "$out:$stdlib${ajar:+:$ajar}" com.coreedgelab.cel.sample.detect.CameraTroubleTestKt
#    ...and the screens use it: no raw camera error text left in the sample's resources or camera code.
src_main="$here/../app/src/main"
bad=$(grep -rnE 'sample_camera_error|sample_cannot_open_camera|sample_detect_cam_lost|sample_failed_to_start_streaming' "$src_main" || true)
bad2=$(grep -nE 'onError\((e\.message|ctx\.getString\(R\.string\.sample_camera_error)' "$src_main/java/com/coreedgelab/cel/sample/detect/CameraFeed.kt" | sed 's|^|CameraFeed.kt:|' || true)
bad=$(printf '%s\n%s\n' "$bad" "$bad2" | sed '/^$/d')
if [ -n "$bad" ]; then
  echo "$bad" | sed 's/^/  FAIL raw camera error shown on screen: /'; echo "CameraTroubleUse: 0 passed, 1 failed"; exit 1
fi
echo "CameraTroubleUse: 1 passed, 0 failed"

# -- TopicsGen (Groovy): groovy / groovy-json bundled with the Gradle distribution (the wrapper's version first) --
GV=$(sed -n 's/.*gradle-\([0-9.]*\)-bin.zip/\1/p' "$here/../gradle/wrapper/gradle-wrapper.properties")
D=${GRADLE_USER_HOME:-$HOME/.gradle}/wrapper/dists
glib=$(find "$D/gradle-$GV-bin" -type d -name lib -path "*gradle-$GV/lib" 2>/dev/null | head -1)
[ -n "$glib" ] || glib=$(find "$D" -type d -path '*/gradle-*/lib' 2>/dev/null | sort -V | tail -1)
g=$(find "$glib" -maxdepth 1 -name 'groovy-[0-9]*.jar' | head -1); gj=$(find "$glib" -maxdepth 1 -name 'groovy-json-[0-9]*.jar' | head -1)
[ -n "$g" ] && [ -n "$gj" ] || { echo "Groovy bundled with Gradle not found ($D); run ./gradlew in this folder once first" >&2; exit 2; }
"$J" -cp "$g:$gj" groovy.ui.GroovyMain "$here/TopicsGenTest.groovy"

# -- MainThreadSave: no SharedPreferences commit() on the main thread. commit() waits for the disk (fsync); under heavy storage IO
#    one commit took 20 s and the sample got an ANR (e2e p24). Saves go through a background executor (`saver.execute { ... }`).
#    apply() is not the fix either (Android waits for pending apply() writes on the main thread when an Activity stops).
src="$here/../app/src/main/java"
bad=$(grep -rn --include='*.kt' --include='*.java' -E '\.commit\(\)' "$src" | grep -v 'saver\.execute' || true)
if [ -n "$bad" ]; then
  echo "$bad" | sed 's/^/  FAIL commit() outside the background saver: /'
  echo "MainThreadSave: 0 passed, $(echo "$bad" | wc -l | tr -d ' ') failed"; exit 1
fi
echo "MainThreadSave: 1 passed, 0 failed"

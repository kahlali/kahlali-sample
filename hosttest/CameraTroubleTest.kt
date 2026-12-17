// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.sample.detect

import com.coreedgelab.cel.sample.detect.CameraTrouble.Kind as K

// Host test (no JUnit): bash hosttest/run.sh. e2e: with the camera turned off by the administrator (camera restriction
// "always" = DevicePolicyManager.setCameraDisabled) the sample showed "Camera error 3" on the dashboard and
// "CAMERA_DISABLED (1): connectDeviceImpl:…" on the detection page. Both codes must map to DISABLED, so the screen says
// "turned off by the administrator" instead.
private var failed = 0
private var passed = 0
private fun check(name: String, ok: Boolean, got: Any? = null) {
    if (ok) passed++ else { failed++; println("FAIL $name${if (got != null) ": got $got" else ""}") }
}

/** The value of a public Android SDK constant, when android.jar is on the classpath (run.sh adds it if the SDK is there). */
private fun androidConst(cls: String, field: String): Int? =
    try { Class.forName(cls, false, CameraTrouble::class.java.classLoader).getField(field).getInt(null) } catch (_: Throwable) { null }

fun main() {
    // Both paths of "turned off by the administrator": openCamera throws CAMERA_DISABLED and the StateCallback gets ERROR_CAMERA_DISABLED
    check("CameraAccessException CAMERA_DISABLED (1) -> DISABLED", CameraTrouble.ofAccess(1) == K.DISABLED, CameraTrouble.ofAccess(1))
    check("StateCallback ERROR_CAMERA_DISABLED (3) -> DISABLED (was 'Camera error 3')", CameraTrouble.ofDevice(3) == K.DISABLED, CameraTrouble.ofDevice(3))
    // Busy: another program (or another container) holds the camera
    check("CAMERA_IN_USE (4) -> IN_USE", CameraTrouble.ofAccess(4) == K.IN_USE)
    check("MAX_CAMERAS_IN_USE (5) -> IN_USE", CameraTrouble.ofAccess(5) == K.IN_USE)
    check("ERROR_CAMERA_IN_USE (1) -> IN_USE", CameraTrouble.ofDevice(1) == K.IN_USE)
    check("ERROR_MAX_CAMERAS_IN_USE (2) -> IN_USE", CameraTrouble.ofDevice(2) == K.IN_USE)
    check("CAMERA_DISCONNECTED (2) -> UNPLUGGED", CameraTrouble.ofAccess(2) == K.UNPLUGGED)
    // Everything else: a plain "could not start" sentence (the raw code goes to logcat)
    check("CAMERA_ERROR (3, e.g. endConfigure) -> OTHER", CameraTrouble.ofAccess(3) == K.OTHER)
    check("ERROR_CAMERA_DEVICE (4) -> OTHER", CameraTrouble.ofDevice(4) == K.OTHER)
    check("ERROR_CAMERA_SERVICE (5) -> OTHER", CameraTrouble.ofDevice(5) == K.OTHER)
    check("unknown codes -> OTHER", listOf(0, 6, 1000, -1).all { CameraTrouble.ofAccess(it) == K.OTHER && CameraTrouble.ofDevice(it + 100) == K.OTHER })
    // The device and access codes are two different tables: 3 means "disabled" for one and "error" for the other
    check("same number, different table (3)", CameraTrouble.ofDevice(3) != CameraTrouble.ofAccess(3))

    // The numbers written in CameraTrouble are the Android SDK values: compared with android.jar when the SDK is available
    val access = mapOf("CAMERA_DISABLED" to 1, "CAMERA_DISCONNECTED" to 2, "CAMERA_ERROR" to 3, "CAMERA_IN_USE" to 4, "MAX_CAMERAS_IN_USE" to 5)
    val device = mapOf("ERROR_CAMERA_IN_USE" to 1, "ERROR_MAX_CAMERAS_IN_USE" to 2, "ERROR_CAMERA_DISABLED" to 3, "ERROR_CAMERA_DEVICE" to 4, "ERROR_CAMERA_SERVICE" to 5)
    if (androidConst("android.hardware.camera2.CameraAccessException", "CAMERA_DISABLED") == null) {
        println("note: android.jar not on the classpath; Android constant values not cross-checked")
    } else {
        for ((f, v) in access) androidConst("android.hardware.camera2.CameraAccessException", f).let { check("CameraAccessException.$f == $v", it == v, it) }
        for ((f, v) in device) androidConst("android.hardware.camera2.CameraDevice\$StateCallback", f).let { check("StateCallback.$f == $v", it == v, it) }
    }

    println("CameraTrouble: $passed passed, $failed failed")
    if (failed > 0) System.exit(1)
}

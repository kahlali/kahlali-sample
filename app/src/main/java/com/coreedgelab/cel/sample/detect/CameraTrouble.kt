// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.sample.detect

/**
 * Why the camera didn't open, sorted into a few kinds a person can act on; the screen shows a sentence for the kind,
 * never the raw Camera2 code (before: "Camera error 3", "CAMERA_DISABLED (1): connectDeviceImpl:…").
 * The raw code still goes to logcat.
 *
 * When the administrator turns the camera off (DevicePolicyManager.setCameraDisabled), the camera service refuses the
 * connection: openCamera throws CameraAccessException(CAMERA_DISABLED) and the StateCallback also gets
 * onError(ERROR_CAMERA_DISABLED). Both must read "turned off by the administrator".
 *
 * Plain Kotlin, no Android classes (the codes are the public Android SDK constants, written out): host test hosttest/CameraTroubleTest.kt.
 */
object CameraTrouble {
    enum class Kind { DISABLED, IN_USE, UNPLUGGED, OTHER }

    /** CameraAccessException.getReason(): CAMERA_DISABLED 1, CAMERA_DISCONNECTED 2, CAMERA_ERROR 3, CAMERA_IN_USE 4, MAX_CAMERAS_IN_USE 5. */
    fun ofAccess(reason: Int): Kind = when (reason) {
        1 -> Kind.DISABLED
        2 -> Kind.UNPLUGGED
        4, 5 -> Kind.IN_USE
        else -> Kind.OTHER
    }

    /** CameraDevice.StateCallback.onError: ERROR_CAMERA_IN_USE 1, ERROR_MAX_CAMERAS_IN_USE 2, ERROR_CAMERA_DISABLED 3, ERROR_CAMERA_DEVICE 4, ERROR_CAMERA_SERVICE 5. */
    fun ofDevice(error: Int): Kind = when (error) {
        3 -> Kind.DISABLED
        1, 2 -> Kind.IN_USE
        else -> Kind.OTHER
    }
}

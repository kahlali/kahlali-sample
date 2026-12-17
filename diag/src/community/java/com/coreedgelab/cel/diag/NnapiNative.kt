// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.diag

/** JNI（nnapi_jni.c）：NNAPI 裝置列舉。 */
object NnapiNative {
    init { System.loadLibrary("celdiag") }

    /** NNAPI 裝置清單："名稱|型別"（4＝ACCELERATOR、3＝GPU、2＝CPU）。 */
    @JvmStatic external fun nnapiDevices(): Array<String>
}

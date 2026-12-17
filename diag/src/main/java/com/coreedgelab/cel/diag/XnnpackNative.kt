// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.diag

/**
 * JNI（xnnpack_jni.c）：建一個帶執行緒數的 XNNPACK delegate（原生指標）。
 * LiteRT 1.4.2 預設的 XNNPACK delegate 不吃 Interpreter.Options.setNumThreads，永遠單核——原因見 xnnpack_jni.c 檔頭。
 * 本模組不相依 LiteRT：呼叫前要先載入 libtensorflowlite_jni.so（org.tensorflow.lite.TensorFlowLite.init()），
 * 回傳值包成 org.tensorflow.lite.Delegate 的事在 app 端做（Detector）。
 */
object XnnpackNative {
    init { System.loadLibrary("celdiag") }

    /** TfLiteDelegate*；0＝建不起來（LiteRT 沒載入或沒匯出 XNNPACK C API），呼叫端退回預設 XNNPACK。 */
    @JvmStatic external fun create(threads: Int): Long
    /** 關掉 [create] 建的 delegate（Interpreter 先關）。 */
    @JvmStatic external fun delete(handle: Long)
}

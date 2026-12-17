// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.diag

import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20
import android.util.Log

/**
 * 這台的 GPU 是不是軟體光柵（SwiftShader／llvmpipe：沒有實體 GPU，用 CPU 模擬）。
 *
 * 為什麼要知道：軟體 GPU 上跑 LiteRT GPU delegate 不但不會比 CPU 快，還會拖垮整個畫面——
 * delegate 的 compute shader 要經 ANGLE→SwiftShader 在 CPU 上編譯／執行，跟 UI 繪圖（hwui RenderThread）
 * 搶同一個軟體 GPU 佇列與 ANGLE 編譯執行緒；主執行緒在 performDraw → setStopped 等 RenderThread 超過 5 秒就 ANR。
 * 容器實測（2026-11-12）：4 條 ANGLE-Worker 各吃 ~5 秒 CPU、ai 執行緒卡在 glDispatchCompute、
 * RenderThread 卡在等 shader link／vkQueueWaitIdle → 每次啟動都 ANR、被殺、重拉、再 ANR。
 *
 * 不要在主執行緒呼叫第一次（要建一個 1×1 pbuffer context 查 GL_RENDERER；之後讀快取）。
 */
object GpuInfo {
    @Volatile private var renderer: String? = null

    /** GL_RENDERER 字串；查不到回 ""。 */
    fun glRenderer(): String {
        renderer?.let { return it }
        val r = try { query() } catch (t: Throwable) { Log.w(Cel.TAG, "reading GL_RENDERER failed", t); "" }
        renderer = r
        return r
    }

    /**
     * 給畫面用的短版 GL_RENDERER：不超過 [max] 字就原樣；太長就截斷、以「…」結尾，並補上被截掉的右括號，
     * 免得外面那句（例如「software GPU (…), skipped …」）的括號對不起來。
     * 例：`ANGLE (Google, Vulkan 1.3.0 (SwiftShader Device (LLVM 16.0.0) …` → `ANGLE (Google, Vulkan 1.3.0 (SwiftShader Device (LLVM 16.0.…)))`
     */
    fun glRendererShort(max: Int = 60): String = RendererName.shorten(glRenderer(), max)

    fun isSoftware(): Boolean {
        val r = glRenderer().lowercase()
        return listOf("swiftshader", "llvmpipe", "softpipe", "software rasterizer").any { r.contains(it) }
    }

    /**
     * 實體 GPU，但 LiteRT GPU delegate 在上面建不起來：Broadcom V3D（容器 `androidboot.cel.gpu=v3d`，
     * Mesa v3dv＋ANGLE；GL_RENDERER 形如 `ANGLE (Broadcom, V3D 7.1.7.0, …)`）。
     * 原因不是慢，是缺 API：容器裡沒有可用的 OpenCL（delegate 載入時找不到 `clEnqueueReleaseEGLObjectsKHR`），
     * 退回 OpenGL 要 GLES 3.1 compute，但 ANGLE→v3dv 只給 GLES 2.0（EGL config 全是 ES1／ES2、沒有 ES3），
     * delegate 卡在 `eglChooseConfig` 失敗（v3d 容器 2026-11-28 實測 5/5 失敗）。所以先跳過、不白試一次。
     * 它不是軟體 GPU（[isSoftware] 回 false，UI 照樣用它算圖），只是 AI 繼續用 CPU。
     * 函式名沿用舊名；之後 ANGLE／v3dv 若給到 GLES 3.1，要先量過再決定還要不要跳過。
     */
    fun isSlowForCompute(): Boolean {
        val r = glRenderer().lowercase()
        return listOf("v3d", "broadcom").any { r.contains(it) }
    }

    private fun query(): String {
        val d = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (d == EGL14.EGL_NO_DISPLAY) return ""
        val ver = IntArray(2)
        if (!EGL14.eglInitialize(d, ver, 0, ver, 1)) return ""
        // 不 eglTerminate：預設 display 跟 hwui 共用
        val cfgs = arrayOfNulls<EGLConfig>(1)
        val n = IntArray(1)
        val attrs = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT, EGL14.EGL_NONE)
        if (!EGL14.eglChooseConfig(d, attrs, 0, cfgs, 0, 1, n, 0) || n[0] == 0) return ""
        val ctx = EGL14.eglCreateContext(d, cfgs[0], EGL14.EGL_NO_CONTEXT,
            intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
        if (ctx == EGL14.EGL_NO_CONTEXT) return ""
        val surf = EGL14.eglCreatePbufferSurface(d, cfgs[0], intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0)
        try {
            if (surf == EGL14.EGL_NO_SURFACE || !EGL14.eglMakeCurrent(d, surf, surf, ctx)) return ""
            return GLES20.glGetString(GLES20.GL_RENDERER) ?: ""
        } finally {
            EGL14.eglMakeCurrent(d, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (surf != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(d, surf)
            EGL14.eglDestroyContext(d, ctx)
        }
    }
}

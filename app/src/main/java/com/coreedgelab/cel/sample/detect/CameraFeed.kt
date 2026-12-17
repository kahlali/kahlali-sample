// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.sample.detect

import android.annotation.SuppressLint
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.media.Image
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.Surface
import com.coreedgelab.cel.sample.R

/**
 * 影格來源：實機相機（[CameraFeed]）或模擬畫面（[SimFeed]）。各主題頁共用。
 * [start] 之後每一幀在來源自己的執行緒上呼叫 onFrame（Bitmap 歸呼叫端，用完自己 recycle）；
 * [wantFrame] 回 false 時這一幀直接丟掉、不轉換（AI 還在算上一幀）。
 */
interface FrameSource {
    /** 角標用：例「USB 相機」「後鏡頭」「模擬畫面」。 */
    val label: String
    val simulated: Boolean
    fun start(wantFrame: () -> Boolean, onFrame: (Bitmap) -> Unit, onError: (String) -> Unit)
    fun stop()
}

/**
 * Camera2 取幀（Kahlali 上 USB UVC 相機走外接相機 HAL，一樣出現在 Camera2）→ ARGB Bitmap（已轉正）。
 * 執行緒規則同 CameraCard.Pipeline：Image 的取得／轉換／close 與 ImageReader、CameraDevice 的關閉全在 cam 執行緒。
 */
class CameraFeed(private val ctx: Context, private val id: String, override val label: String) : FrameSource {
    override val simulated = false
    private val cm = ctx.getSystemService(CameraManager::class.java)
    private var thread: HandlerThread? = null
    private var camH: Handler? = null
    private var reader: ImageReader? = null
    @Volatile private var closed = false
    private var device: CameraDevice? = null
    private var session: CameraCaptureSession? = null
    private var rotation = 0
    private var mirror = false

    companion object {
        /** 外接（USB）優先、再後鏡頭、再任何一台；沒有回 null。label 由呼叫端依 [facingOf] 決定。 */
        fun pick(cm: CameraManager): String? {
            val ids = try { cm.cameraIdList.toList() } catch (e: Exception) { emptyList() }
            fun facing(id: String) = try { cm.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) } catch (e: Exception) { null }
            return ids.firstOrNull { facing(it) == CameraCharacteristics.LENS_FACING_EXTERNAL }
                ?: ids.firstOrNull { facing(it) == CameraCharacteristics.LENS_FACING_BACK } ?: ids.firstOrNull()
        }
        fun facingOf(cm: CameraManager, id: String): Int? =
            try { cm.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) } catch (e: Exception) { null }

        /** The administrator turned the camera off (DevicePolicyManager.setCameraDisabled): opening it would only fail. */
        fun disabledByAdmin(ctx: Context): Boolean =
            try { ctx.getSystemService(DevicePolicyManager::class.java)?.getCameraDisabled(null) == true } catch (e: Exception) { false }

        /** Why opening failed, as a [CameraTrouble.Kind]; only a CameraAccessException says why, anything else is OTHER. */
        fun troubleOf(t: Throwable): CameraTrouble.Kind =
            if (t is CameraAccessException) CameraTrouble.ofAccess(t.reason) else CameraTrouble.Kind.OTHER

        /** The sentence shown on screen for [k] ([s] resolves a string id: getString or tr). The raw error goes to logcat, not here. */
        fun troubleText(k: CameraTrouble.Kind, s: (Int) -> String): String = s(when (k) {
            CameraTrouble.Kind.DISABLED -> R.string.sample_camera_disabled_by_admin
            CameraTrouble.Kind.IN_USE -> R.string.sample_camera_in_use
            CameraTrouble.Kind.UNPLUGGED -> R.string.sample_camera_disconnected_unplugged
            CameraTrouble.Kind.OTHER -> R.string.sample_camera_cannot_start
        })
    }

    private fun fail(why: String, k: CameraTrouble.Kind, onError: (String) -> Unit) {
        Log.w("CelSample", "camera $id: $why")
        onError(troubleText(k) { ctx.getString(it) })
    }

    @SuppressLint("MissingPermission")
    override fun start(wantFrame: () -> Boolean, onFrame: (Bitmap) -> Unit, onError: (String) -> Unit) {
        closed = false
        val t = HandlerThread("cam").apply { start() }; thread = t
        val h = Handler(t.looper); camH = h
        val rd = ImageReader.newInstance(640, 480, ImageFormat.YUV_420_888, 3); reader = rd
        val ch = cm.getCameraCharacteristics(id)
        val facing = ch.get(CameraCharacteristics.LENS_FACING)
        val sensor = ch.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 0
        val disp = when (ctx.display?.rotation) { Surface.ROTATION_90 -> 90; Surface.ROTATION_180 -> 180; Surface.ROTATION_270 -> 270; else -> 0 }
        rotation = when (facing) {
            CameraCharacteristics.LENS_FACING_EXTERNAL -> 0
            CameraCharacteristics.LENS_FACING_FRONT -> (sensor + disp) % 360
            else -> (sensor - disp + 360) % 360
        }
        mirror = facing == CameraCharacteristics.LENS_FACING_FRONT
        rd.setOnImageAvailableListener({ r ->
            if (closed) return@setOnImageAvailableListener
            val img = r.acquireLatestImage() ?: return@setOnImageAvailableListener
            val bmp = try { if (wantFrame()) toBitmap(img) else null } finally { img.close() }
            if (bmp != null) onFrame(bmp)
        }, h)
        h.post {
            if (closed) return@post
            try {
                cm.openCamera(id, object : CameraDevice.StateCallback() {
                    override fun onOpened(d: CameraDevice) {
                        if (closed) { d.close(); return }
                        device = d
                        try {
                            d.createCaptureSession(listOf(rd.surface), object : CameraCaptureSession.StateCallback() {
                                override fun onConfigured(s: CameraCaptureSession) {
                                    if (closed) { s.close(); return }
                                    session = s
                                    val req = d.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply { addTarget(rd.surface) }
                                    try { s.setRepeatingRequest(req.build(), null, h) } catch (e: Exception) { if (!closed) fail("$e", troubleOf(e), onError) }
                                }
                                override fun onConfigureFailed(s: CameraCaptureSession) { if (!closed) fail("session configuration failed", CameraTrouble.Kind.OTHER, onError) }
                            }, h)
                        } catch (e: Exception) { if (!closed) fail("$e", troubleOf(e), onError) }
                    }
                    override fun onDisconnected(d: CameraDevice) { d.close(); if (device === d) device = null; if (!closed) fail("disconnected", CameraTrouble.Kind.UNPLUGGED, onError) }
                    override fun onError(d: CameraDevice, e: Int) { d.close(); if (device === d) device = null; if (!closed) fail("StateCallback.onError $e", CameraTrouble.ofDevice(e), onError) }
                }, h)
            } catch (e: Exception) { if (!closed) fail("$e", troubleOf(e), onError) }
        }
    }

    /** 主執行緒呼叫、不等待：關閉排進 cam 執行緒，一定在正在轉換的那一幀之後。 */
    override fun stop() {
        closed = true
        val h = camH ?: return
        val t = thread; val rd = reader
        h.post {
            rd?.setOnImageAvailableListener(null, null)
            try { session?.close() } catch (e: Exception) { Log.w("CelSample", "session.close", e) }
            try { device?.close() } catch (e: Exception) { Log.w("CelSample", "camera.close", e) }
            session = null; device = null
            rd?.close()
            h.postDelayed({ t?.quitSafely() }, 1500)   // 給 onClosed 等回呼時間送達
        }
        camH = null; thread = null; reader = null
    }

    /** YUV_420_888 → ARGB（整塊複製 plane 再換算，見 CameraCard.yuvToBitmap）；Image 已關閉時回 null。 */
    private fun toBitmap(img: Image): Bitmap? {
        val w = img.width; val h = img.height
        val ya: ByteArray; val ua: ByteArray; val va: ByteArray; val ys: Int; val uvs: Int; val uvp: Int
        try {
            val p = img.planes
            ys = p[0].rowStride; uvs = p[1].rowStride; uvp = p[1].pixelStride
            ya = copy(p[0].buffer); ua = copy(p[1].buffer); va = copy(p[2].buffer)
        } catch (e: IllegalStateException) { return null }
        val out = IntArray(w * h)
        for (j in 0 until h) {
            val yr = j * ys; val uvr = (j shr 1) * uvs
            for (i in 0 until w) {
                val c = 1192 * ((ya[yr + i].toInt() and 0xff) - 16).coerceAtLeast(0)
                val off = uvr + (i shr 1) * uvp
                val u = (ua[off].toInt() and 0xff) - 128; val v = (va[off].toInt() and 0xff) - 128
                val r = ((c + 1634 * v) shr 10).coerceIn(0, 255)
                val g = ((c - 833 * v - 400 * u) shr 10).coerceIn(0, 255)
                val b = ((c + 2066 * u) shr 10).coerceIn(0, 255)
                out[j * w + i] = (0xff shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        val bmp = Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
        if (rotation == 0 && !mirror) return bmp
        val m = Matrix().apply { postRotate(rotation.toFloat()); if (mirror) postScale(-1f, 1f) }
        return Bitmap.createBitmap(bmp, 0, 0, w, h, m, true).also { bmp.recycle() }
    }

    private fun copy(b: java.nio.ByteBuffer): ByteArray { val d = b.duplicate(); d.rewind(); return ByteArray(d.remaining()).also { d.get(it) } }
}

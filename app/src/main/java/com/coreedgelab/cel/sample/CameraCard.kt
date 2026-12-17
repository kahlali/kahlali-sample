// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.sample

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.Image
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import android.view.View
import android.widget.LinearLayout
import com.coreedgelab.cel.diag.AccelFlowView
import com.coreedgelab.cel.diag.AccelReports
import com.coreedgelab.cel.diag.Cel
import com.coreedgelab.cel.diag.Ui
import com.coreedgelab.cel.diag.tr
import com.coreedgelab.cel.sample.detect.CameraFeed
import com.coreedgelab.cel.sample.detect.CameraTrouble
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 相機＋AI：Camera2 取幀（Kahlali 上 USB UVC 相機走外接相機 HAL，一樣出現在 Camera2）→ 物件偵測 → 畫框。
 * 角落顯示實際用的後端與每幀毫秒；點一下切換後端偏好（自動／GPU／CPU／NNAPI（已棄用，手動才試））。
 */
class CameraCard(private val act: Activity) : DashCard {
    private val card = Ui.Card(act, tr(R.string.sample_camera_ai_object_detection))
    override val view: View get() = card.root
    private val preview = PreviewView(act)
    private val info = Ui.text(act, "", 12f, Ui.DIM)
    /** 後端退回流程圖（精簡版）；點一下展開完整原因與 logcat 摘要。完整版在診斷頁。 */
    private val flow = AccelFlowView(act, compact = true)
    private val prefs = listOf<Detector.Backend?>(null) + Detector.offered
    private var prefIdx = 0
    private val thresholds = floatArrayOf(0.4f, 0.3f, 0.2f, 0.15f, 0.5f)
    @Volatile private var thIdx = 0

    /** Detector 的建、推論、關全部排在這條序列上（[AiLane]）：restart 的 stop()＋start() 不會兩條執行緒同時碰同一個 Detector（SMP-086）。 */
    private val ai = AiLane()
    /** 相機管線開著才收影格（stop 後佇列裡剩下的影格不再排推論）。 */
    @Volatile private var aiOpen = false
    private var pipe: Pipeline? = null
    @Volatile private var detector: Detector? = null
    private val busy = AtomicBoolean(false)
    /** 推論延遲統計（只有 `adb shell setprop log.tag.CelSample DEBUG` 才收集、每 10 秒寫一行 logcat；ai 執行緒專用）。 */
    private val statMs = ArrayList<Double>()
    private var statT0 = 0L
    private var rotation = 0
    private var mirror = false

    // 手電筒：相機開著時走 CaptureRequest.FLASH_MODE_TORCH（跟預覽共存）；相機沒開（例：沒相機權限）時走
    // CameraManager.setTorchMode。沒有閃光燈的裝置整列隱藏。離開畫面（stop）一律關燈。
    @Volatile private var torchOn = false
    private var torchId: String? = null
    private var torchByManager = false
    private val torchSwitch = uiSwitch(act, tr(R.string.sample_torch))
    private val torchRow = helpRow(act, torchSwitch, tr(R.string.sample_torch), tr(R.string.sample_torch_help)).apply { visibility = View.GONE }
    private val buzz = DetectBuzz(act)

    init {
        card.body.addView(preview, LinearLayout.LayoutParams(-1, Ui.dp(act, 240)))
        card.body.addView(flow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = Ui.dp(act, 8) })
        card.body.addView(info)
        card.body.addView(torchRow)
        card.body.addView(buzz.view)
        torchSwitch.setOnCheckedChangeListener { _, on -> setTorch(on) }
        preview.setOnClickListener {
            prefIdx = (prefIdx + 1) % prefs.size
            rebuildDetector(remeasure = prefs[prefIdx] == null)   // 切回「自動」＝重新量測（不用快取）
        }
        preview.setOnLongClickListener {
            thIdx = (thIdx + 1) % thresholds.size
            info.text = tr(R.string.sample_confidence_threshold_long_press_to_chang, thresholds[thIdx])
            true
        }
        Ui.setBadge(card.badge, "Camera2", Ui.LINE)
    }

    override fun start() {
        val cm = act.getSystemService(CameraManager::class.java)
        val id = pickCamera(cm)
        torchId = id?.takeIf { hasFlash(cm, it) }
        torchRow.visibility = if (torchId != null) View.VISIBLE else View.GONE
        if (act.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            preview.message = tr(R.string.sample_camera_permission_required_allow_it_when); return
        }
        if (id == null) {
            preview.message = tr(R.string.sample_no_camera_nlali_board_connect_a)
            card.status.text = tr(R.string.sample_ai_backend_still_available_see_below)
            rebuildDetector(); return
        }
        if (CameraFeed.disabledByAdmin(act)) {   // turned off by the administrator: say so instead of trying and showing an error code
            preview.message = tr(R.string.sample_camera_disabled_by_admin)
            card.status.text = tr(R.string.sample_ai_backend_still_available_see_below)
            rebuildDetector(); return
        }
        busy.set(false)
        aiOpen = true
        rebuildDetector()
        pipe = Pipeline(cm, id).also { it.open() }
    }

    override fun demo() {   // 展示用：門檻調低，畫面上比較容易看到框
        thIdx = 3
        info.text = tr(R.string.sample_confidence_threshold_demo_mode_long_pres, thresholds[thIdx])
    }

    override fun stop() {
        // 離開畫面一定關燈：先把開關打回關（相機關掉時 FLASH_MODE_TORCH 本來就會熄；setTorchMode 開的要自己關）
        torchSwitch.isChecked = false
        setTorch(false)
        // 不在主執行緒關相機：關閉排到 cam 執行緒，排在正在轉換的那一幀之後（見 Pipeline.close）。
        pipe?.close(); pipe = null
        // 關 Detector 排在同一條序列上：在佇列裡的推論之後、下一次 start() 的重建之前（沒相機時也關，不留到下一輪）
        aiOpen = false
        ai.post { detector?.close(); detector = null }
    }

    override fun destroy() = ai.shutdown()   // stop() 排的關閉照樣做完，之後執行緒結束

    private fun hasFlash(cm: CameraManager, id: String) =
        try { cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true } catch (e: Exception) { false }

    private fun setTorch(on: Boolean) {
        val id = torchId ?: return
        torchOn = on
        val p = pipe
        if (p != null) {
            p.updateTorch()          // 相機開著：改重複請求的 FLASH_MODE
        } else if (on || torchByManager) {
            try {
                act.getSystemService(CameraManager::class.java).setTorchMode(id, on)
                torchByManager = on
            } catch (e: Exception) {
                Log.w(Cel.TAG, "setTorchMode($on) failed", e)
                if (on) torchSwitch.isChecked = false
            }
        }
    }

    private fun pickCamera(cm: CameraManager): String? {
        val ids = try { cm.cameraIdList.toList() } catch (e: Exception) { emptyList() }
        fun facing(id: String) = cm.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING)
        return ids.firstOrNull { facing(it) == CameraCharacteristics.LENS_FACING_EXTERNAL }
            ?: ids.firstOrNull { facing(it) == CameraCharacteristics.LENS_FACING_BACK }
            ?: ids.firstOrNull()
    }

    private fun rebuildDetector(remeasure: Boolean = false) {
        val pref = prefs[prefIdx]
        val prefLabel = pref?.label ?: tr(R.string.sample_auto)
        info.text = tr(R.string.sample_loading_model_preferred, prefLabel)
        val run = Runnable {
            detector?.close(); detector = null
            val d = try { Detector.create(act, pref, remeasure) } catch (t: Throwable) {
                Log.e(Cel.TAG, "could not create the detector", t)
                act.runOnUiThread { flow.show(AccelReports.latest); info.text = tr(R.string.sample_ai_unavailable, t.message) }; return@Runnable
            }
            detector = d
            act.runOnUiThread {
                preview.backend = d.backend.label
                flow.show(d.report)   // 退回紀錄改用流程圖呈現；完整文字點開流程圖就看得到
                info.text = tr(R.string.sample_preferred_backend_tap_to_change_confiden, prefLabel, thresholds[thIdx]) +
                        tr(R.string.sample_nmodel_efficientdet_lite0_coco_apache_2) +
                        (d.report.decision.takeIf { it.isNotEmpty() }?.let { "\n" + it } ?: "")
            }
        }
        ai.post(run)
    }

    /**
     * 一次 start() 的相機管線：自己的 cam 執行緒、ImageReader、CameraDevice、session。
     *
     * 執行緒規則：Image 的取得、轉換、close，以及 ImageReader／CameraDevice 的關閉，**全部在 cam 執行緒上**。
     * ImageReader.close() 會連帶關掉還拿在手上的 Image（之後讀 buffer 會丟 "buffer is inaccessible"），
     * 所以 close 不能從主執行緒直接呼叫，而是排進 cam 執行緒的佇列：它一定在正在轉換的那一幀做完之後才執行。
     * 這樣主執行緒（onPause）也不會被 CameraDevice.close() 卡住。
     */
    private inner class Pipeline(private val cm: CameraManager, private val id: String) {
        private val thread = HandlerThread("cam").apply { start() }
        private val camH = Handler(thread.looper)
        private val reader = ImageReader.newInstance(640, 480, ImageFormat.YUV_420_888, 3)
        @Volatile private var closed = false
        // 以下只在 cam 執行緒上讀寫
        private var device: CameraDevice? = null
        private var session: CameraCaptureSession? = null
        private var opening = false
        private var released = false
        private val unclosed = HashSet<CameraDevice>()   // 已 close() 但 onClosed 還沒回來的裝置

        @SuppressLint("MissingPermission")
        fun open() {
            val ch = cm.getCameraCharacteristics(id)
            val facing = ch.get(CameraCharacteristics.LENS_FACING)
            val sensor = ch.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 0
            val disp = when (act.display?.rotation) { Surface.ROTATION_90 -> 90; Surface.ROTATION_180 -> 180; Surface.ROTATION_270 -> 270; else -> 0 }
            rotation = when (facing) {
                CameraCharacteristics.LENS_FACING_EXTERNAL -> 0
                CameraCharacteristics.LENS_FACING_FRONT -> (sensor + disp) % 360
                else -> (sensor - disp + 360) % 360
            }
            mirror = facing == CameraCharacteristics.LENS_FACING_FRONT
            val kind = when (facing) {
                CameraCharacteristics.LENS_FACING_EXTERNAL -> tr(R.string.sample_external_uvc)
                CameraCharacteristics.LENS_FACING_FRONT -> tr(R.string.sample_front); else -> tr(R.string.sample_back)
            }
            card.status.text = tr(R.string.sample_camera_640_480, id, kind)
            reader.setOnImageAvailableListener({ onImage(it) }, camH)
            camH.post {
                if (closed) return@post
                opening = true
                try {
                    cm.openCamera(id, stateCb, camH)
                } catch (e: Exception) {
                    opening = false; fail("openCamera: $e", CameraFeed.troubleOf(e)); finishIfReleased()
                }
            }
        }

        /** 預覽的重複請求；手電筒用 FLASH_MODE_TORCH 跟預覽共存（cam 執行緒）。 */
        private fun repeat(s: CameraCaptureSession, d: CameraDevice) {
            val req = d.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                addTarget(reader.surface)
                set(CaptureRequest.FLASH_MODE, if (torchOn) CaptureRequest.FLASH_MODE_TORCH else CaptureRequest.FLASH_MODE_OFF)
            }
            s.setRepeatingRequest(req.build(), flashWatch, camH)
        }

        /** 相機回報的閃光燈狀態變了就寫一行 log（手電筒有沒有真的亮，不必靠人眼也查得到）。 */
        private var lastFlash: Int? = null
        private val flashWatch = object : CameraCaptureSession.CaptureCallback() {
            override fun onCaptureCompleted(s: CameraCaptureSession, r: CaptureRequest, res: android.hardware.camera2.TotalCaptureResult) {
                val f = res.get(android.hardware.camera2.CaptureResult.FLASH_STATE) ?: return
                if (f != lastFlash) { lastFlash = f; Log.i(Cel.TAG, "FLASH_STATE=$f (3 = FIRED: torch on) torch=$torchOn") }
            }
        }

        /** 主執行緒呼叫：手電筒開關變了，重送重複請求（session 還沒好的話 onConfigured 會讀 torchOn）。 */
        fun updateTorch() {
            camH.post {
                val s = session ?: return@post; val d = device ?: return@post
                if (closed) return@post
                try { repeat(s, d) } catch (e: Exception) { Log.w(Cel.TAG, "torch request", e) }
            }
        }

        /** 主執行緒呼叫，不等待：先擋掉新影格，真正的關閉排到 cam 執行緒。 */
        fun close() {
            closed = true
            camH.post { release() }
        }

        private fun onImage(rd: ImageReader) {
            if (closed) return                  // 已排定關閉：佇列裡剩下的回呼不再取幀
            val img = rd.acquireLatestImage() ?: return
            val bmp = try {
                if (!busy.compareAndSet(false, true)) return   // AI 還在算上一幀：丟掉這幀（finally 會 close）
                if (detector == null) { busy.set(false); return }
                yuvToBitmap(img)
            } finally { img.close() }
            if (bmp == null) { busy.set(false); return }
            if (!aiOpen || !ai.post { infer(bmp) }) { bmp.recycle(); busy.set(false) }
        }

        private val stateCb = object : CameraDevice.StateCallback() {
            override fun onOpened(d: CameraDevice) {
                opening = false
                unclosed += d
                if (closed) { d.close(); return }       // stop() 比 openCamera 回呼先到：關掉，等 onClosed 再結束執行緒
                device = d
                try {
                    d.createCaptureSession(listOf(reader.surface), object : CameraCaptureSession.StateCallback() {
                        override fun onConfigured(s: CameraCaptureSession) {
                            if (closed) { s.close(); return }
                            session = s
                            try { repeat(s, d) } catch (e: Exception) { if (!closed) fail("setRepeatingRequest: $e", CameraFeed.troubleOf(e)) }
                        }
                        override fun onConfigureFailed(s: CameraCaptureSession) { if (!closed) fail("session configuration failed", CameraTrouble.Kind.OTHER) }
                    }, camH)
                } catch (e: Exception) { if (!closed) fail("createCaptureSession: $e", CameraFeed.troubleOf(e)) }
            }
            override fun onDisconnected(d: CameraDevice) {
                opening = false; unclosed += d; d.close(); if (device === d) device = null
                if (!closed) fail("disconnected", CameraTrouble.Kind.UNPLUGGED)
            }
            override fun onError(d: CameraDevice, e: Int) {
                opening = false; unclosed += d; d.close(); if (device === d) device = null
                if (!closed) fail("StateCallback.onError $e", CameraTrouble.ofDevice(e))
            }
            override fun onClosed(d: CameraDevice) {
                unclosed -= d; if (device === d) device = null
                finishIfReleased()
            }
        }

        /** cam 執行緒：照順序停 session → 關相機 → 關 ImageReader。此時沒有任何一幀在轉換中。 */
        private fun release() {
            reader.setOnImageAvailableListener(null, null)
            try { session?.close() } catch (e: Exception) { Log.w(Cel.TAG, "session.close", e) }
            try { device?.close() } catch (e: Exception) { Log.w(Cel.TAG, "camera.close", e) }
            session = null; device = null
            reader.close()
            released = true
            // 保險：相機服務異常、onClosed 一直沒回來時，也不要留下一條空轉的執行緒（正常結束時 quitSafely 會丟掉這則）
            camH.postDelayed({ thread.quitSafely() }, 3000)
            finishIfReleased()
        }

        /**
         * 執行緒等相機回呼都收完才結束：相機開到一半（還沒收到 onOpened／onError）時要等回呼到了把裝置關掉，
         * 關掉的裝置要等 onClosed（非同步送回這個 Handler），否則相機被占住、或回呼送到已結束的執行緒。
         */
        private fun finishIfReleased() {
            if (released && !opening && unclosed.isEmpty()) thread.quitSafely()
        }
    }

    /** 每 10 秒一行：「推論 10 s：CPU n=… p50/p90/p99/max …」。給量測用，預設關。 */
    private fun logStats(d: Detector, ms: Double) {
        val now = SystemClock.elapsedRealtime()
        if (statT0 == 0L) statT0 = now
        statMs += ms
        if (now - statT0 < 10_000) return
        statMs.sort()
        fun q(p: Double) = statMs[((statMs.size - 1) * p).toInt()]
        Log.d(Cel.TAG, "inference over ${(now - statT0) / 1000} s: ${d.backend.short} n=${statMs.size} " +
            "p50=${"%.1f".format(q(0.5))} p90=${"%.1f".format(q(0.9))} p99=${"%.1f".format(q(0.99))} max=${"%.1f".format(statMs.last())} ms")
        statMs.clear(); statT0 = now
    }

    /** The camera didn't open or stopped: the screen gets a sentence for [k] (CameraTrouble), the raw error [why] goes to logcat. */
    private fun fail(why: String, k: CameraTrouble.Kind) {
        Log.w(Cel.TAG, "camera: $why")
        val msg = CameraFeed.troubleText(k) { tr(it) }
        act.runOnUiThread { preview.message = msg }
    }

    private fun infer(frame: Bitmap) {
        try {
            val d = detector ?: return
            val scaled = Bitmap.createScaledBitmap(frame, d.inputW, d.inputH, true)
            val dets = d.detect(scaled, thresholds[thIdx])
            if (scaled !== frame) scaled.recycle()
            val ms = d.lastMs
            d.report.lastMs = ms
            if (Log.isLoggable(Cel.TAG, Log.DEBUG)) logStats(d, ms)
            buzz.onDetections(dets.map { it.label })
            act.runOnUiThread { preview.show(frame, dets, "${d.backend.label} · ${"%.1f".format(ms)} ms") }
        } catch (t: Throwable) {
            Log.w(Cel.TAG, "inference failed", t)
            act.runOnUiThread { info.text = tr(R.string.sample_inference_failed_tap_to_switch_backend, t.message) }
        } finally { busy.set(false) }
    }

    /**
     * YUV_420_888 → ARGB，順便轉正。640×480 一張約幾毫秒，夠展示用。
     * 先把三個 plane 一次整塊複製到 heap（比逐像素讀 DirectByteBuffer 快很多），之後的換算不再碰 Image。
     * Image 已經被關掉（plane 不可存取）時回 null、丟掉這一幀；正常流程不會發生（見 [Pipeline]），這裡只是防護。
     */
    private fun yuvToBitmap(img: Image): Bitmap? {
        val w: Int; val h: Int
        val ya: ByteArray; val ua: ByteArray; val va: ByteArray
        val ys: Int; val uvs: Int; val uvp: Int
        try {
            w = img.width; h = img.height
            val y = img.planes[0]; val u = img.planes[1]; val v = img.planes[2]
            ys = y.rowStride; uvs = u.rowStride; uvp = u.pixelStride
            ya = copy(y.buffer); ua = copy(u.buffer); va = copy(v.buffer)
        } catch (e: IllegalStateException) {
            Log.w(Cel.TAG, "frame closed before conversion, dropping it: ${e.message}")
            return null
        }
        val out = IntArray(w * h)
        for (j in 0 until h) {
            val yr = j * ys; val uvr = (j shr 1) * uvs
            for (i in 0 until w) {
                val yy = (ya[yr + i].toInt() and 0xff) - 16
                val off = uvr + (i shr 1) * uvp
                val uu = (ua[off].toInt() and 0xff) - 128
                val vv = (va[off].toInt() and 0xff) - 128
                val c = 1192 * yy.coerceAtLeast(0)
                val r = ((c + 1634 * vv) shr 10).coerceIn(0, 255)
                val g = ((c - 833 * vv - 400 * uu) shr 10).coerceIn(0, 255)
                val b = ((c + 2066 * uu) shr 10).coerceIn(0, 255)
                out[j * w + i] = (0xff shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        val bmp = Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
        if (rotation == 0 && !mirror) return bmp
        val m = Matrix().apply { postRotate(rotation.toFloat()); if (mirror) postScale(-1f, 1f) }
        return Bitmap.createBitmap(bmp, 0, 0, w, h, m, true).also { bmp.recycle() }
    }

    /** plane 整塊複製（用 duplicate，不動原 buffer 的 position）。 */
    private fun copy(b: java.nio.ByteBuffer): ByteArray {
        val d = b.duplicate(); d.rewind()
        return ByteArray(d.remaining()).also { d.get(it) }
    }

    /** 畫面＋框＋角落的後端／毫秒。 */
    class PreviewView(c: Context) : View(c) {
        private var frame: Bitmap? = null
        private var dets: List<Detector.Det> = emptyList()
        private var corner = ""
        var backend = ""
        var message: String? = tr(R.string.sample_starting_camera)
            set(v) { field = v; invalidate() }
        private val box = Paint().apply { style = Paint.Style.STROKE; strokeWidth = Ui.dp(c, 2).toFloat(); color = Ui.ACCENT }
        private val tag = Paint().apply { color = Ui.ACCENT }
        private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = Ui.dp(c, 12).toFloat() }
        private val chip = Paint().apply { color = 0xCC000000.toInt() }
        private val chipTxt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = Ui.dp(c, 12).toFloat() }
        private val msgTxt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Ui.DIM; textSize = Ui.dp(c, 13).toFloat() }

        init { background = Ui.rounded(0xFF000000.toInt(), Ui.dp(c, 8).toFloat()) }

        fun show(b: Bitmap, d: List<Detector.Det>, cornerText: String) {
            frame?.recycle(); frame = b; dets = d; corner = cornerText; message = null
        }

        override fun onDraw(cv: Canvas) {
            val f = frame
            if (f == null || message != null) {
                var y = Ui.dp(context, 24).toFloat()
                (message ?: "").split('\n').forEach { cv.drawText(it, Ui.dp(context, 12).toFloat(), y, msgTxt); y += msgTxt.textSize * 1.4f }
                if (backend.isNotEmpty()) drawChip(cv, tr(R.string.sample_ai_backend, backend))
                return
            }
            val s = minOf(width.toFloat() / f.width, height.toFloat() / f.height)
            val dw = f.width * s; val dh = f.height * s
            val dst = RectF((width - dw) / 2, (height - dh) / 2, (width + dw) / 2, (height + dh) / 2)
            cv.drawBitmap(f, null, dst, null)
            for (d in dets) {
                val r = RectF(dst.left + d.box.left * dw, dst.top + d.box.top * dh, dst.left + d.box.right * dw, dst.top + d.box.bottom * dh)
                cv.drawRect(r, box)
                val label = "${com.coreedgelab.cel.sample.detect.Labels.show(context, d.label)} ${(d.score * 100).toInt()}%"
                val tw = txt.measureText(label) + Ui.dp(context, 6)
                cv.drawRect(r.left, r.top - txt.textSize - Ui.dp(context, 4), r.left + tw, r.top, tag)
                cv.drawText(label, r.left + Ui.dp(context, 3), r.top - Ui.dp(context, 4), txt)
            }
            drawChip(cv, corner)
        }

        private fun drawChip(cv: Canvas, s: String) {
            val p = Ui.dp(context, 6).toFloat()
            val w = chipTxt.measureText(s) + 2 * p
            val h = chipTxt.textSize + 2 * p
            cv.drawRect(width - w - p, height - h - p, width - p, height - p, chip)
            cv.drawText(s, width - w, height - 2 * p - chipTxt.descent() + p / 2, chipTxt)
        }
    }
}

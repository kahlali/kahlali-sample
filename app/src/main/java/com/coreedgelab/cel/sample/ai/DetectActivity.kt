// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.sample.ai

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.coreedgelab.cel.diag.Cel
import com.coreedgelab.cel.diag.Ui
import com.coreedgelab.cel.sample.AiLane
import com.coreedgelab.cel.sample.Detector
import com.coreedgelab.cel.sample.FrameTiming
import com.coreedgelab.cel.sample.R
import com.coreedgelab.cel.sample.detect.BackendBars
import com.coreedgelab.cel.sample.detect.CameraFeed
import com.coreedgelab.cel.sample.detect.CountsView
import com.coreedgelab.cel.sample.detect.DetectionView
import com.coreedgelab.cel.sample.detect.FrameSource
import com.coreedgelab.cel.sample.detect.NoCameraView
import com.coreedgelab.cel.sample.detect.SimFeed
import com.coreedgelab.cel.sample.topic.TopicShell
import com.coreedgelab.cel.sample.topic.Topics
import com.coreedgelab.cel.sample.topic.V2
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 主題「相機＋AI 偵測」：Camera2 取幀 → LiteRT 物件偵測（後端自動實測選）→ 畫框、各類別計數、FPS、後端條圖。
 * 左邊程式區顯示的就是這個檔案裡 [snippet:detect]／[snippet:backend] 兩段（build 時切出）。
 * 沒有相機時顯示「沒有相機」＋「改用模擬」——Sample 不自動切模擬，開發者要看得到真實狀態。
 */
class DetectActivity : Activity() {
    private lateinit var shell: TopicShell
    private lateinit var view: DetectionView
    private lateinit var noCam: NoCameraView
    private lateinit var counts: CountsView
    private lateinit var bars: BackendBars
    private lateinit var remeasureBtn: View
    private lateinit var stopSimBtn: View
    private var feed: FrameSource? = null
    /**
     * Building, running and closing the Detector all go on this one queue ([AiLane], one thread for the whole page).
     * Before, onResume started a new thread and onPause queued "close" on the old one: a quick pause → resume let both
     * threads close the same Detector (XNNPACK delegate deleted twice, native abort; same bug as the dashboard, SMP-086).
     */
    private val ai = AiLane()
    /** Between onResume and onPause: only then is new AI work queued (frames that arrive later are dropped). */
    @Volatile private var aiOpen = false
    @Volatile private var det: Detector? = null
    /** 每張畫面的推論時間（丟 3 張暖機、最近 30 張中位數）：後端條圖「使用中」那一列和角落都顯示它。換 Detector 就重來。 */
    private val timing = FrameTiming()
    private val busy = AtomicBoolean(false)
    private var useSim = false
    private var resumed = false
    private var frames = 0
    private var fpsT0 = 0L
    private val ui = Handler(Looper.getMainLooper())
    /** 偵測門檻（分數 ≥ 這個才畫框）：預設 0.3，畫面上的滑桿可調，記在 SharedPreferences。 */
    @Volatile private var threshold = DEFAULT_THRESHOLD
    private lateinit var thText: android.widget.TextView

    companion object {
        const val DEFAULT_THRESHOLD = 0.3f
        private const val PREFS = "detect"
        private const val KEY_THRESHOLD = "min_score"
        /** 滑桿：0.10–0.90，每格 0.05。 */
        private fun toProgress(t: Float) = Math.round((t - 0.10f) / 0.05f).coerceIn(0, 16)
        private fun fromProgress(p: Int) = 0.10f + p * 0.05f
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Cel.init(this)
        window.statusBarColor = V2.BG; window.navigationBarColor = V2.BG
        useSim = b?.getBoolean("sim") ?: false
        view = DetectionView(this)
        noCam = NoCameraView(this, onSim = { useSim = true; restartFeed() }, onRetry = { restartFeed() }).apply { visibility = View.GONE }
        counts = CountsView(this)
        bars = BackendBars(this)
        remeasureBtn = V2.textButton(this, "↻ " + getString(R.string.sample_detect_remeasure)) { buildDetector(remeasure = true) }.apply { minHeight = Ui.dp(this@DetectActivity, 36) }
        stopSimBtn = V2.textButton(this, getString(R.string.sample_detect_stop_sim)) { useSim = false; restartFeed() }.apply { minHeight = Ui.dp(this@DetectActivity, 36) }
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        threshold = prefs.getFloat(KEY_THRESHOLD, DEFAULT_THRESHOLD)
        thText = Ui.text(this, "", 13f, Ui.TEXT, mono = true)
        val thBar = android.widget.SeekBar(this).apply {
            max = 16; progress = toProgress(threshold)
            contentDescription = getString(R.string.sample_detect_threshold_desc)
            setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: android.widget.SeekBar, p: Int, fromUser: Boolean) {
                    threshold = fromProgress(p); showThreshold()
                    if (fromUser) prefs.edit().putFloat(KEY_THRESHOLD, threshold).apply()
                }
                override fun onStartTrackingTouch(sb: android.widget.SeekBar) {}
                override fun onStopTrackingTouch(sb: android.widget.SeekBar) {}
            })
        }
        showThreshold()

        // 「選後端」子主題：顯示「重新量一次」並展開條圖；「預覽＋偵測」：條圖收合成一行，預覽比較大
        shell = TopicShell(this, Topics.get(this, "camera_ai")) { s ->
            val backend = s.id == "backend"
            remeasureBtn.visibility = if (backend) View.VISIBLE else View.GONE
            bars.expanded = backend
        }
        shell.help = { det?.report?.let { r -> r.decision + "\n\n" + r.logLines.takeLast(6).joinToString("\n") } ?: "" }
        shell.result.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(FrameLayout(this@DetectActivity).apply { addView(view); addView(noCam) }, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(Ui.row(this@DetectActivity, Ui.text(this@DetectActivity, getString(R.string.sample_detect_counts), 13f, Ui.DIM),
                stopSimBtn, remeasureBtn, thText.apply { gravity = android.view.Gravity.END },
                // 滑桿吃掉剩下的寬度（不設固定寬：「改回相機」「重新量一次」出現時列會變擠，固定寬會被裁掉）
                thBar.apply { minimumHeight = Ui.dp(this@DetectActivity, 34); layoutParams = LinearLayout.LayoutParams(0, Ui.dp(this@DetectActivity, 34), 1f) }),
                LinearLayout.LayoutParams(-1, Ui.dp(this@DetectActivity, 40)))
            addView(counts, LinearLayout.LayoutParams(-1, Ui.dp(this@DetectActivity, 48)))
            addView(bars, LinearLayout.LayoutParams(-1, -2).apply { topMargin = Ui.dp(this@DetectActivity, 8) })
        })
        shell.layout()
        shell.selectById(b?.getString("sub"))
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.CAMERA), 1)
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out); out.putString("sub", shell.sub.id); out.putBoolean("sim", useSim)
    }

    override fun onConfigurationChanged(c: Configuration) { super.onConfigurationChanged(c); shell.layout() }

    override fun onRequestPermissionsResult(rc: Int, p: Array<out String>, r: IntArray) { if (resumed) restartFeed() }

    override fun onResume() {
        super.onResume(); resumed = true
        aiOpen = true
        buildDetector(remeasure = false)
        startFeed()
        getSystemService(CameraManager::class.java).registerAvailabilityCallback(camWatch, ui)
        shell.start()   // 監看第二螢幕
    }

    override fun onPause() {
        resumed = false
        shell.stop()    // 結果在第二螢幕就收回
        getSystemService(CameraManager::class.java).unregisterAvailabilityCallback(camWatch)
        feed?.stop(); feed = null
        aiOpen = false
        ai.post { det?.close(); det = null }   // same queue: after the frame being inferred, before the next onResume's build
        super.onPause()
    }

    override fun onDestroy() { ai.shutdown(); super.onDestroy() }   // the close queued by onPause still runs, then the thread ends

    /** 沒有相機時接上 USB 相機：自動回到實機（不會自動切到模擬）。 */
    private val camWatch = object : CameraManager.AvailabilityCallback() {
        override fun onCameraAvailable(id: String) { if (resumed && !useSim && feed == null) restartFeed() }
    }

    private fun buildDetector(remeasure: Boolean) {
        if (!aiOpen) return
        bars.showMessage(getString(R.string.sample_detect_measuring))
        view.infer = ""
        ai.post {
            det?.close(); det = null
            timing.reset()
            try {
                // [snippet:backend]
                // Auto-pick a backend: warm up and time each candidate (GPU, CPU, ...), keep the fastest median;
                // the pick is saved in app-private storage and reused on the same system and model (remeasure = ignore the cache, measure again)
                val d = Detector.create(this, pref = null, remeasure = remeasure)
                runOnUiThread { bars.show(d.report, cachedAtMs = if (d.fromCache) d.cachedAtMs else 0L) }   // d.report: milliseconds per backend, or why it can't be used
                // [/snippet]
                det = d
            } catch (t: Throwable) {
                Log.e(Cel.TAG, "could not create the detector", t)
                runOnUiThread { bars.showMessage(getString(R.string.sample_ai_unavailable, t.message)) }
            }
        }
    }

    private fun restartFeed() { feed?.stop(); feed = null; startFeed() }

    private fun startFeed() {
        view.clear(); view.fps = ""; frames = 0; fpsT0 = SystemClock.elapsedRealtime()
        stopSimBtn.visibility = if (useSim) View.VISIBLE else View.GONE
        val src: FrameSource = if (useSim) SimFeed(getString(R.string.sample_detect_src_sim)) else {
            if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                showCamera(true); view.source = ""; view.message = getString(R.string.sample_camera_permission_required_allow_it_when); return
            }
            val cm = getSystemService(CameraManager::class.java)
            val id = CameraFeed.pick(cm) ?: run { showCamera(false); return }
            if (CameraFeed.disabledByAdmin(this)) {   // turned off by the administrator: say so instead of trying and showing an error code
                showCamera(false); noCam.title.text = getString(R.string.sample_camera_disabled_by_admin)
                noCam.hint.text = getString(R.string.sample_camera_disabled_hint); return
            }
            CameraFeed(this, id, getString(when (CameraFeed.facingOf(cm, id)) {
                CameraCharacteristics.LENS_FACING_EXTERNAL -> R.string.sample_detect_src_usb
                CameraCharacteristics.LENS_FACING_FRONT -> R.string.sample_detect_src_front
                else -> R.string.sample_detect_src_back
            }))
        }
        showCamera(true)
        view.source = src.label; view.real = !src.simulated
        view.message = getString(R.string.sample_starting_camera)
        feed = src
        src.start(wantFrame = { det != null && busy.compareAndSet(false, true) },
            onFrame = { f -> if (!aiOpen || !ai.post { onFrame(src, f) }) { f.recycle(); busy.set(false) } },
            onError = { e -> runOnUiThread { if (feed === src) {
                feed?.stop(); feed = null; showCamera(false)
                noCam.title.text = e   // already a sentence for people (CameraTrouble), not an error code
                if (CameraFeed.disabledByAdmin(this)) noCam.hint.text = getString(R.string.sample_camera_disabled_hint)
            } } })
    }

    private fun showCamera(on: Boolean) {
        view.visibility = if (on) View.VISIBLE else View.GONE
        noCam.visibility = if (on) View.GONE else View.VISIBLE
        if (!on) { noCam.title.text = getString(R.string.sample_detect_no_camera); noCam.hint.text = getString(R.string.sample_detect_retry_hint); counts.update(emptyMap()) }
    }

    /** ai 執行緒：一幀。 */
    private fun onFrame(src: FrameSource, frame: Bitmap) {
        try {
            // [snippet:detect]
            // Every frame: scale to the model input size → inference → draw boxes, per-class counts, FPS
            val d = det ?: return frame.recycle()
            val input = Bitmap.createScaledBitmap(frame, d.inputW, d.inputH, true)
            val found = d.detect(input, minScore = threshold)   // threshold: set by the slider, default 0.3 (kept in SharedPreferences)
            if (input !== frame) input.recycle()
            if (det === d) timing.add(d.lastMs)   // inference only (d.lastMs); shown as the median of the last 30 frames after 3 warm-up frames
            // The simulated feed is line art with nothing to recognize: boxes come from where things are drawn (corner label "simulated"); inference and timings are still real
            val sim = (src as? SimFeed)?.boxes()?.filter { it.score >= threshold }   // simulated boxes go through the same threshold
            val shown = sim ?: found
            runOnUiThread {
                if (feed !== src) { frame.recycle(); return@runOnUiThread }   // source already stopped (camera unplugged, switched to simulation): drop this frame
                view.show(frame, shown)
                counts.update(shown.groupingBy { it.label }.eachCount())
                fpsTick()
            }
            // [/snippet]
        } catch (t: Throwable) {
            Log.w(Cel.TAG, "inference failed", t); frame.recycle()
        } finally { busy.set(false) }
    }

    private fun showThreshold() { thText.text = getString(R.string.sample_detect_threshold, threshold) }

    private fun fpsTick() {
        frames++
        val now = SystemClock.elapsedRealtime()
        if (now - fpsT0 >= 1000) {
            view.fps = "${(frames * 1000 / (now - fpsT0)).toInt()} FPS"; frames = 0; fpsT0 = now
            // once a second, same as FPS: the per-frame inference median (null until 30 frames after the warm-up)
            val m = timing.median()
            view.infer = m?.let { getString(R.string.sample_detect_infer_chip, "%.1f ms".format(it)) } ?: ""
            bars.live(m)
        }
    }
}

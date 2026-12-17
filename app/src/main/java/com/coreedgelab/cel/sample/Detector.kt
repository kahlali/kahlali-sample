// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.sample

import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import android.os.SystemClock
import android.util.Log
import com.coreedgelab.cel.diag.AccelReport
import com.coreedgelab.cel.diag.AccelReports
import com.coreedgelab.cel.diag.AccelStep
import com.coreedgelab.cel.diag.GpuInfo
import com.coreedgelab.cel.diag.Cel
import com.coreedgelab.cel.diag.NnapiNative
import com.coreedgelab.cel.diag.XnnpackNative
import com.coreedgelab.cel.diag.logText
import com.coreedgelab.cel.diag.tr
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Delegate
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.TensorFlowLite
import org.tensorflow.lite.gpu.CompatibilityList
import org.tensorflow.lite.gpu.GpuDelegate
import org.tensorflow.lite.nnapi.NnApiDelegate
import java.io.Closeable
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * 物件偵測（EfficientDet-Lite0，COCO）＋自動挑後端：GPU → CPU。
 *
 * NNAPI 不在自動鏈裡：Android 15 起已棄用。只留作「舊版相容」的手動選項（畫面標「已棄用」）。
 * 新的 NPU 路線是 LiteRT CompiledModel＋各家廠商外掛，本 demo 目前未接。
 *
 * GPU 在軟體光柵（SwiftShader／llvmpipe，例如容器）上直接跳過：只會更慢，還會讓畫面 ANR（GpuInfo）。
 *
 * 每一個候選都「建好＋實際跑一次」才算數：建得起來但第一次 invoke 就失敗的 delegate 很常見。
 * 任何一步失敗就關掉、記下原因、換下一個 —— 不 crash。[trail] 是一路退回的理由，畫面會顯示。
 *
 * 自動模式不是「第一個能跑的就用」：能跑的候選都暖機後實測幾次，選中位數最快的（加速器比 CPU 慢不到 10% 仍選加速器）。
 * CPU 先量當基準；GPU 初始化超過 1 s、或第一次推論超過 min(1 s, 目前最快 × 10) 就提早放棄（規則與理由見 [BackendPick]）。
 * 「有 GPU」不代表 GPU 推論比 CPU 快（例：Radeon 780M 容器上 GPU delegate 25 ms、XNNPACK 16 ms）。
 * 量測結果存在 app 私有資料（[ChoiceCache]），同一台、同一個模型、同一版系統／app／GPU 驅動下次直接用。
 */
class Detector private constructor(
    private val interp: Interpreter,
    private val delegate: Delegate?,
    val backend: Backend,
    val trail: List<String>,
    private val labels: List<String>,
) : Closeable {
    /** 這次挑後端的流程（給流程圖：相機格精簡版、診斷頁完整版）。create() 成功後才填。 */
    lateinit var report: AccelReport
        private set


    /** [short]＝流程圖節點上的短名。 */
    enum class Backend(private val res: Int, val short: String, val auto: Boolean = true) {
        GPU(R.string.sample_backend_gpu, "GPU"), CPU(R.string.sample_backend_cpu, "CPU"),
        NNAPI(R.string.sample_backend_nnapi, "NNAPI", auto = false),   // 舊版相容：只有使用者手動選才試，失敗照樣往 GPU → CPU 退
        ;
        val label: String get() = tr(res)
    }

    data class Det(val box: RectF, val label: String, val score: Float)   // box：0..1 正規化座標

    private val inShape = interp.getInputTensor(0).shape()                  // [1, h, w, 3]
    val inputH = inShape[1]
    val inputW = inShape[2]
    private val inType = interp.getInputTensor(0).dataType()
    private val input: ByteBuffer = ByteBuffer.allocateDirect(inputW * inputH * 3 * if (inType == DataType.FLOAT32) 4 else 1)
        .order(ByteOrder.nativeOrder())
    private val pixels = IntArray(inputW * inputH)
    @Volatile var lastMs = 0.0
        private set
    /** 建好後第一次推論的毫秒（[build] 填）。 */
    var warmupMs = 0.0
        private set
    /** 初始化（建 delegate＋Interpreter）的毫秒（[build] 填）。 */
    var initMs = 0.0
        private set
    /** 自動模式這次是直接用上次的量測結果（[ChoiceCache]），沒有重新量。 */
    var fromCache = false
        private set
    /** [fromCache] 時：那次量測的時間（epoch ms；畫面寫「已快取，MM/dd HH:mm 量的」）。 */
    var cachedAtMs = 0L
        private set

    /** bmp 必須已經是 inputW×inputH。回分數 ≥ minScore 的框。 */
    fun detect(bmp: Bitmap, minScore: Float = 0.4f): List<Det> {
        bmp.getPixels(pixels, 0, inputW, 0, 0, inputW, inputH)
        input.rewind()
        for (p in pixels) {
            val r = (p shr 16) and 0xff; val g = (p shr 8) and 0xff; val b = p and 0xff
            if (inType == DataType.FLOAT32) {
                input.putFloat((r - 127.5f) / 127.5f); input.putFloat((g - 127.5f) / 127.5f); input.putFloat((b - 127.5f) / 127.5f)
            } else { input.put(r.toByte()); input.put(g.toByte()); input.put(b.toByte()) }
        }
        input.rewind()
        val outs = Outputs(interp)
        val t0 = SystemClock.elapsedRealtimeNanos()
        interp.runForMultipleInputsOutputs(arrayOf(input), outs.map)
        lastMs = (SystemClock.elapsedRealtimeNanos() - t0) / 1e6
        return outs.parse(labels, minScore)
    }

    private val closed = AtomicBoolean(false)

    /** 關第二次（或兩條執行緒同時關）什麼都不做：XNNPACK delegate 刪兩次會 native abort（SMP-086）。 */
    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        try { interp.close() } catch (_: Exception) {}
        try { (delegate as? Closeable)?.close() } catch (_: Exception) {}
    }

    /** TFLite_Detection_PostProcess 的四個輸出：boxes[1,N,4]、classes[1,N]、scores[1,N]、count[1]。 */
    private class Outputs(interp: Interpreter) {
        val map = HashMap<Int, Any>()
        var boxes = 0; var classes = -1; var scores = -1; var count = -1
        init {
            val rank2 = mutableListOf<Int>()
            for (i in 0 until interp.outputTensorCount) {
                val s = interp.getOutputTensor(i).shape()
                when {
                    s.size == 3 && s[2] == 4 -> { boxes = i; map[i] = Array(1) { Array(s[1]) { FloatArray(4) } } }
                    s.size == 2 -> { rank2 += i; map[i] = Array(1) { FloatArray(s[1]) } }
                    else -> { count = i; map[i] = FloatArray(s.fold(1) { a, b -> a * b }.coerceAtLeast(1)) }
                }
            }
            classes = rank2.getOrElse(0) { -1 }; scores = rank2.getOrElse(1) { -1 }   // 標準順序：classes 在 scores 前
        }

        @Suppress("UNCHECKED_CAST")
        fun parse(labels: List<String>, minScore: Float): List<Det> {
            if (classes < 0 || scores < 0) return emptyList()
            var cls = (map[classes] as Array<FloatArray>)[0]
            var sc = (map[scores] as Array<FloatArray>)[0]
            // 保險：有些匯出版本順序相反——分數才會有非整數且 ≤1
            if (cls.any { it != it.toInt().toFloat() } && sc.all { it == it.toInt().toFloat() }) { val t = cls; cls = sc; sc = t }
            val bx = (map[boxes] as Array<Array<FloatArray>>)[0]
            val n = (if (count >= 0) (map[count] as FloatArray)[0].toInt() else sc.size).coerceIn(0, sc.size)
            if (Log.isLoggable(Cel.TAG, Log.DEBUG))
                Log.d(Cel.TAG, "det top: " + (0 until minOf(n, 3)).joinToString { "${labels.getOrNull(cls[it].toInt())}=${"%.2f".format(sc[it])}" })
            val out = ArrayList<Det>()
            for (i in 0 until n) {
                if (sc[i] < minScore) continue
                val b = bx[i]                                   // [ymin, xmin, ymax, xmax]
                val lbl = labels.getOrNull(cls[i].toInt())?.takeIf { it != "???" } ?: "#${cls[i].toInt()}"
                out += Det(RectF(b[1].coerceIn(0f, 1f), b[0].coerceIn(0f, 1f), b[3].coerceIn(0f, 1f), b[2].coerceIn(0f, 1f)), lbl, sc[i])
            }
            return out
        }
    }

    companion object {
        const val MODEL = "models/efficientdet_lite0-v1.tflite"
        private const val MODEL_LABEL = "EfficientDet-Lite0 (COCO) · efficientdet_lite0-v1.tflite"

        /** 這個版本提供的後端（版本差異在 src/<edition>/java 的 editionOffers）。畫面的偏好選單與自動順序都只用這份。 */
        val offered: List<Backend> get() = Backend.entries.filter { editionOffers(it) }

        /**
         * 不能用的理由：[short] 給流程圖節點（一行），[detail] 給詳細內容與文字紀錄。
         * 每次讀都依當下語言產生（結果留在記憶體，app 換語言後診斷頁要跟著換；在 [logText] 裡讀就是英文）。
         */
        private class Why(private val shortOf: () -> String, private val detailOf: () -> String) {
            val short: String get() = shortOf()
            val detail: String get() = detailOf()
        }

        /**
         * pref=null 表示自動：所有能建起來的候選各自暖機後實測（[measure]），選中位數最快的（見 [createMeasured]）。
         * pref≠null＝使用者手動指定：照舊「先試指定的、失敗再照順序往下退」，不量測、不讀寫快取。
         * 永遠回一個能用的 Detector（最差是 CPU）；連 CPU 都失敗才丟例外。
         * 不管成功失敗，都把每一步記成 [AccelStep] 並 [AccelReports.publish]（診斷頁讀這份）。
         * [remeasure]＝自動模式忽略快取、重新量測（使用者點畫面切回「自動」時）。
         */
        fun create(ctx: Context, pref: Backend?, remeasure: Boolean = false): Detector {
            val model = loadModel(ctx)
            val labels = ctx.assets.open("coco_labels.txt").bufferedReader().readLines()
            return if (pref == null) createMeasured(ctx, model, labels, remeasure) else createPreferred(ctx, model, labels, pref)
        }

        /** 手動指定：[pref] → 其餘照自動順序，第一個建得起來＋跑得動的就用（本分支前的行為，沒改）。 */
        private fun createPreferred(ctx: Context, model: ByteBuffer, labels: List<String>, pref: Backend): Detector {
            val trail = mutableListOf<String>()
            val trailLog = mutableListOf<String>()   // 同一份退回紀錄的英文版（logcat 一律英文）
            val steps = mutableListOf<AccelStep>()
            val logs = mutableListOf<String>()
            val chain = offered.filter { it.auto }
            val order = listOf(pref) + chain.filter { it != pref }
            fun report(): AccelReport {
                val tried = steps.map { it.label }.toSet()
                val rest = order.filter { it.label !in tried }.map { AccelStep(it.short, it.label, AccelStep.State.NOT_TRIED) }
                return AccelReport(steps + rest, MODEL_LABEL, logs.toList(), Cel.TAG)
            }
            for (b in order) {
                val why = unavailable(ctx, b)
                if (why != null) {
                    trail += tr(R.string.sample_sym_2, b.label, why.detail)
                    trailLog += logText { tr(R.string.sample_sym_2, b.label, unavailable(ctx, b)?.detail) }
                    steps += AccelStep(b.short, b.label, AccelStep.State.FAILED, reasonOf = { why.short }, detailOf = { why.detail })
                    continue
                }
                val det = try { build(ctx, model, labels, b, trail.toList()) } catch (t: Throwable) {
                    val msg = logText { tr(R.string.sample_log_failed_next, b.label, t) }
                    Log.w(Cel.TAG, msg); logs += "W ${Cel.TAG}: $msg"
                    val detail = { tr(R.string.sample_failed, b.label, t.javaClass.simpleName, t.message?.take(80)) }
                    trail += detail()
                    trailLog += logText(detail)
                    steps += AccelStep(b.short, b.label, AccelStep.State.FAILED, reasonOf = { tr(R.string.sample_accel_short_failed) }, detailOf = detail)
                    continue
                }
                val msg = logText { tr(R.string.sample_log_used_trail, b.label, "%.1f".format(det.lastMs), trailLog) }
                Log.i(Cel.TAG, msg); logs += "I ${Cel.TAG}: $msg"
                steps += AccelStep(b.short, b.label, AccelStep.State.USED, warmupMs = det.lastMs)
                det.report = report().also { r -> r.lastMs = det.lastMs; AccelReports.publish(r) }
                return det
            }
            AccelReports.publish(report())
            throw IllegalStateException(tr(R.string.sample_all_backends_failed, trail))
        }

        /**
         * 建 delegate＋Interpreter，實際跑一次（空白輸入）才算數；失敗丟例外（已把建到一半的關掉）。
         * [gate]≠null（自動量測）：初始化完（傳初始化毫秒, true）、第一次推論完（傳第一次推論毫秒, false）各問一次「要不要放棄」，
         * 回非 null 就關掉並丟 [EarlyStopped]。一次推論中途打斷不了，所以最壞是「初始化＋一次推論」。
         * CPU 是最後的退路：自己建的 XNNPACK（[xnnpackDelegate]）套不上或跑不動，就用 LiteRT 預設的 XNNPACK 再建一次（[ownXnnpack]＝false）。
         */
        private fun build(ctx: Context, model: ByteBuffer, labels: List<String>, b: Backend, trail: List<String>,
                          gate: ((Double, Boolean) -> BackendPick.Stop?)? = null, ownXnnpack: Boolean = true): Detector {
            var d: Delegate? = null
            var it: Interpreter? = null
            try {
                val t0 = SystemClock.elapsedRealtimeNanos()
                d = if (b == Backend.CPU && ownXnnpack) xnnpackDelegate() else makeDelegate(ctx, b)
                val o = Interpreter.Options().setNumThreads(cpuThreads)
                if (d is XnnpackThreads) o.setUseXNNPACK(false)   // 自己建的 XNNPACK 取代預設那個（預設的不吃 setNumThreads）
                if (d != null) o.addDelegate(d)
                it = Interpreter(model, o)
                val det = Detector(it, d, b, trail, labels)
                det.initMs = (SystemClock.elapsedRealtimeNanos() - t0) / 1e6
                gate?.invoke(det.initMs, true)?.let { throw EarlyStopped(it, det.initMs) }
                det.detect(Bitmap.createBitmap(det.inputW, det.inputH, Bitmap.Config.ARGB_8888))
                det.warmupMs = det.lastMs
                gate?.invoke(det.warmupMs, false)?.let { throw EarlyStopped(it, det.initMs) }
                return det
            } catch (t: Throwable) {
                try { it?.close() } catch (_: Exception) {}
                try { (d as? Closeable)?.close() } catch (_: Exception) {}
                if (d is XnnpackThreads && t !is EarlyStopped) {
                    Log.w(Cel.TAG, "own XNNPACK delegate failed, using the LiteRT default (single thread)", t)
                    return build(ctx, model, labels, b, trail, gate, ownXnnpack = false)
                }
                throw t
            }
        }

        // ── 自動：暖機後實測、選快的 ─────────────────────────────────────────────
        /** 正式量測前多跑幾次丟掉（第一次已在 [build] 跑過）：GPU delegate 前幾次通常還在編 shader／配記憶體。 */
        private const val EXTRA_WARMUP = 2
        /** 量測：最多 [MEASURE_MAX] 次；至少 [MEASURE_MIN] 次；超過 [MEASURE_BUDGET_MS] 就停（不讓啟動被慢後端拖住）。 */
        private const val MEASURE_MAX = 10
        private const val MEASURE_MIN = 3
        private const val MEASURE_BUDGET_MS = 1000.0
        /** 硬上限：單一後端量測（含多跑的暖機）超過這個就停，不管次數。 */
        private const val MEASURE_HARD_MS = 3000.0

        /**
         * 容差：加速器（GPU／NPU）比 CPU 慢不到 10%（加速器中位數 < CPU × 1.10）時仍選加速器——延遲差不多，
         * 但推論不佔 CPU（780M 實測：GPU 省約 6% 單核）。加速器之間、或兩邊都不是 CPU 時，照舊比中位數。
         * 2026-11-19 決策（M2-1 待決 2）。規則本體在 [BackendPick.beats]。
         */
        private fun beats(b: Backend, m: Double, cur: Backend?, curM: Double): Boolean =
            BackendPick.beats(kindOf(b), m, cur?.let { kindOf(it) }, curM)

        private fun kindOf(b: Backend): BackendPick.Kind = when (b) {
            Backend.CPU -> BackendPick.Kind.CPU
            Backend.GPU -> BackendPick.Kind.GPU
            else -> BackendPick.Kind.NPU   // QNN（full 版）、NNAPI（不在自動鏈）
        }

        /**
         * NPU 的 context cache 這次會不會命中（命中才對 NPU 套 1 s 早停，見 [BackendPick] 檔頭 4）。
         * 這個範例程式的 QNN delegate 沒設 cache dir，所以一律 false＝NPU 不早停；自己的 app 有設 cache 的話，在這裡回實際結果。
         */
        @Suppress("UNUSED_PARAMETER")
        private fun npuContextCacheHit(b: Backend): Boolean = false

        /** [build] 的 gate 判定放棄時丟這個（不是錯誤：建得起來、只是太慢）。 */
        private class EarlyStopped(val stop: BackendPick.Stop, val initMs: Double) : Exception("early stop")

        /** 一個候選的量測結果：[median]＝中位數（只算推論本身，跟畫面角落的每幀毫秒同一個量法）；[n]＝次數。 */
        private class Measured(val median: Double, val n: Int)

        /** 空白輸入重複跑：先丟 [EXTRA_WARMUP] 次，再量到次數或時間上限。 */
        private fun measure(det: Detector): Measured {
            val blank = Bitmap.createBitmap(det.inputW, det.inputH, Bitmap.Config.ARGB_8888)
            val t0 = SystemClock.elapsedRealtime()
            repeat(EXTRA_WARMUP) { det.detect(blank) }
            val xs = ArrayList<Double>(MEASURE_MAX)
            var spent = 0.0
            while (xs.size < MEASURE_MAX && (xs.size < MEASURE_MIN || spent < MEASURE_BUDGET_MS)
                && SystemClock.elapsedRealtime() - t0 < MEASURE_HARD_MS) {
                det.detect(blank); xs += det.lastMs; spent += det.lastMs
            }
            if (xs.isEmpty()) xs += det.lastMs   // 暖機就超過硬上限：用最後一次
            xs.sort()
            val m = if (xs.size % 2 == 1) xs[xs.size / 2] else (xs[xs.size / 2 - 1] + xs[xs.size / 2]) / 2
            return Measured(m, xs.size)
        }

        /**
         * 每個候選的結果，照量測順序排（CPU 先）。median=null＝沒有中位數：[stop]≠null 是提早放棄（能用、太慢），否則不可用（[why] 是原因）。
         * [fastest]＝提早放棄時拿來比的那個後端（FACTOR 才有）。
         */
        private class Cand(val b: Backend, val median: Double?, val n: Int, val shortWhyOf: () -> String = { "" }, val whyOf: () -> String = { "" },
                           val stop: BackendPick.Stop? = null, val fastest: Backend? = null) {
            /** 依當下語言（[shortWhyOf]／[whyOf] 每次讀都重新產生，見 [Why]） */
            val why: String get() = whyOf()
        }

        /** 「CPU 15.7 ms、GPU 首次推論 3.3 s（略過）」 */
        private fun summary(cs: List<Cand>): String =
            cs.filter { it.median != null || it.stop != null }.joinToString(tr(R.string.sample_list_sep)) {
                if (it.median != null) "${it.b.short} ${"%.1f".format(it.median)} ms"
                else tr(if (it.stop!!.afterInit) R.string.sample_summary_stopped_init else R.string.sample_summary_stopped,
                    it.b.short, BackendPick.fmtMs(it.stop.ms))
            }

        /** 提早放棄的完整原因（流程圖詳細內容、診斷頁）。 */
        private fun stopDetail(b: Backend, s: BackendPick.Stop, fastest: Backend?): String {
            val w = BackendPick.fmtMs(s.ms)
            return when (s.kind) {
                BackendPick.StopKind.LIMIT -> tr(if (s.afterInit) R.string.sample_early_stop_limit_init else R.string.sample_early_stop_limit,
                    b.short, w, BackendPick.fmtMs(s.thresholdMs))
                BackendPick.StopKind.FACTOR -> tr(R.string.sample_early_stop_factor,   // 只會發生在第一次推論後
                    b.short, w, fastest?.short ?: "?", BackendPick.fmtMs(s.fastestMs ?: 0.0))
            }
        }

        /** logcat 與診斷頁「logcat 摘要」用（一律英文）：「AI backend GPU: first inference 1.0 s (init 217 ms counted separately) over 10× the fastest so far (CPU 45.1 ms) → skipped」 */
        private fun stopLog(b: Backend, s: BackendPick.Stop, fastest: Backend?, initMs: Double): String = logText {
            val phase = if (s.afterInit) tr(R.string.sample_log_phase_init, BackendPick.fmtMs(s.ms))
                else tr(R.string.sample_log_phase_first, BackendPick.fmtMs(s.ms), BackendPick.fmtMs(initMs))
            val over = when (s.kind) {
                BackendPick.StopKind.LIMIT -> tr(R.string.sample_log_over_limit, BackendPick.fmtMs(s.thresholdMs))
                BackendPick.StopKind.FACTOR -> tr(R.string.sample_log_over_factor, fastest?.short, BackendPick.fmtMs(s.fastestMs ?: 0.0))
            }
            tr(R.string.sample_log_stopped, b.label, phase, over)
        }

        private fun stopCand(b: Backend, s: BackendPick.Stop, fastest: Backend?, cached: Boolean = false): Cand {
            return Cand(b, null, 0, { tr(if (s.afterInit) R.string.sample_accel_short_early_stop_init else R.string.sample_accel_short_early_stop,
                BackendPick.fmtMs(s.ms)) },
                { val d = stopDetail(b, s, fastest); if (cached) tr(R.string.sample_early_stop_cached, d) else d }, stop = s, fastest = fastest)
        }

        private fun createMeasured(ctx: Context, model: ByteBuffer, labels: List<String>, remeasure: Boolean): Detector {
            val t0 = SystemClock.elapsedRealtime()
            val chain = offered.filter { it.auto }
            // CPU 先量（當基準，後面的加速器才有「目前最快」可比），其餘照自動順序
            val order = BackendPick.measureOrder(chain) { kindOf(it) }
            val logs = mutableListOf<String>()
            val sig = ChoiceCache.signature(ctx, chain, model)
            if (!remeasure) ChoiceCache.load(ctx, sig)?.let { c ->
                val b = chain.firstOrNull { it.name == c.chosen }
                if (b != null && unavailable(ctx, b) == null) {
                    try {
                        val det = build(ctx, model, labels, b, emptyList())
                        det.fromCache = true
                        det.cachedAtMs = c.atMs
                        // 快取裡沒有數字的＝上次不可用或提早放棄；不必試就知道原因的（例：軟體 GPU）照實寫原因
                        val cands = order.map { x -> c.medians[x.name]?.let { Cand(x, it, c.counts[x.name] ?: 0) }
                            ?: c.stopped[x.name]?.let { (st, f) -> stopCand(x, st, chain.firstOrNull { it.name == f }, cached = true) }
                            ?: unavailable(ctx, x)?.let { w -> Cand(x, null, 0, { w.short }, { w.detail }) }
                            ?: Cand(x, null, 0, { tr(R.string.sample_accel_short_cached_failed) }, { tr(R.string.sample_accel_cached_failed_detail) }) }
                        val decision = { tr(R.string.sample_measure_cached, summary(cands), b.short, c.whenText) }
                        val msg = logText { tr(R.string.sample_log_cached, b.label, summary(cands), b.short, c.whenLog, "%.1f".format(det.warmupMs), SystemClock.elapsedRealtime() - t0) }
                        Log.i(Cel.TAG, msg); logs += "I ${Cel.TAG}: $msg"
                        det.report = measuredReport(cands, b, det, decision, logs).also { r -> r.lastMs = det.lastMs; AccelReports.publish(r) }
                        return det
                    } catch (t: Throwable) {
                        val msg = logText { tr(R.string.sample_log_cache_rebuild, b.label, t) }
                        Log.w(Cel.TAG, msg); logs += "W ${Cel.TAG}: $msg"
                    }
                }
                ChoiceCache.clear(ctx)
            }
            val whys = order.associateWith { unavailable(ctx, it) }
            // 只剩一個能試的（例：軟體 GPU／V3D 已跳過、只剩 CPU）：沒有可比的，不提早放棄；但照樣暖機後量中位數——
            // 以前只拿建好後的第一次推論（runs: 1）存進快取，Pi 5 容器開頁時常碰上相機啟動，量到 130–160 ms，
            // 而且之後一直顯示那個數字（PI5-INFER-REMEASURE 2026-12-16）。多量的成本約 0.3 s（CPU 10 次×~25 ms，上限 1 s）。
            val single = whys.values.count { it == null } == 1
            val cands = ArrayList<Cand>()
            var best: Detector? = null
            var bestMed = Double.MAX_VALUE
            // 目前量到最快的（提早放棄的基準）；跟 best 不一定同一個（容差會讓慢不到 10% 的加速器當選）
            var fastest: Backend? = null
            var fastestMed: Double? = null
            for (b in order) {
                val why = whys[b]
                if (why != null) { cands += Cand(b, null, 0, { why.short }, { why.detail }); continue }
                val gate: ((Double, Boolean) -> BackendPick.Stop?)? =
                    if (single) null else { ms, afterInit -> BackendPick.earlyStop(kindOf(b), ms, afterInit, fastestMed, npuContextCacheHit(b)) }
                val det = try { build(ctx, model, labels, b, emptyList(), gate) } catch (e: EarlyStopped) {
                    val msg = stopLog(b, e.stop, fastest, e.initMs)
                    Log.i(Cel.TAG, msg); logs += "I ${Cel.TAG}: $msg"
                    cands += stopCand(b, e.stop, fastest)
                    continue
                } catch (t: Throwable) {
                    val msg = logText { tr(R.string.sample_log_build_failed, b.label, t) }
                    Log.w(Cel.TAG, msg); logs += "W ${Cel.TAG}: $msg"
                    cands += Cand(b, null, 0, { tr(R.string.sample_accel_short_failed) }, { tr(R.string.sample_failed, b.label, t.javaClass.simpleName, t.message?.take(80)) })
                    continue
                }
                val m = try { measure(det) } catch (t: Throwable) {
                    val msg = logText { tr(R.string.sample_log_measure_failed, b.label, t) }
                    Log.w(Cel.TAG, msg); logs += "W ${Cel.TAG}: $msg"
                    det.close()
                    cands += Cand(b, null, 0, { tr(R.string.sample_accel_short_failed) }, { tr(R.string.sample_failed, b.label, t.javaClass.simpleName, t.message?.take(80)) })
                    continue
                }
                val msg = logText { tr(R.string.sample_log_measured, b.label, "%.1f".format(det.initMs), "%.1f".format(det.warmupMs), m.n, "%.1f".format(m.median)) }
                Log.i(Cel.TAG, msg); logs += "I ${Cel.TAG}: $msg"
                cands += Cand(b, m.median, m.n)
                val fm = fastestMed
                if (fm == null || m.median < fm) { fastest = b; fastestMed = m.median }
                // 一次只留一個 Interpreter：輸給目前最佳就馬上關（同分留順序前面的；加速器有 10% 容差）
                if (beats(b, m.median, best?.backend, bestMed)) { best?.close(); best = det; bestMed = m.median } else det.close()
            }
            val det = best
            if (det == null) {
                val steps = cands.map { AccelStep(it.b.short, it.b.label, AccelStep.State.FAILED, reasonOf = it.shortWhyOf, detailOf = it.whyOf) }
                AccelReports.publish(AccelReport(steps, MODEL_LABEL, logs.toList(), Cel.TAG))
                throw IllegalStateException(tr(R.string.sample_all_backends_failed, cands.map { it.why }))
            }
            // 容差生效＝有能用的候選比選中的快（只會是 CPU 輸給慢不到 10% 的加速器）
            val faster = cands.filter { it.median != null && it.median < bestMed }.minByOrNull { it.median!! }
            val decision = { if (faster == null) tr(R.string.sample_measure_decision, summary(cands), det.backend.short)
                else tr(R.string.sample_measure_decision_tolerance, summary(cands), det.backend.short, faster.b.short) }
            val msg = logText {
                val tol = if (faster == null) "" else tr(R.string.sample_log_tolerance, faster.b.short)
                tr(R.string.sample_log_chosen, det.backend.label, summary(cands), det.backend.short, tol, SystemClock.elapsedRealtime() - t0)
            }
            Log.i(Cel.TAG, msg); logs += "I ${Cel.TAG}: $msg"
            ChoiceCache.save(ctx, sig, det.backend, cands.mapNotNull { c -> c.median?.let { c.b.name to (it to c.n) } }.toMap(),
                cands.mapNotNull { c -> c.stop?.let { c.b.name to (it to c.fastest?.name) } }.toMap())
            det.report = measuredReport(cands, det.backend, det, decision, logs).also { r -> r.lastMs = det.lastMs; AccelReports.publish(r) }
            return det
        }

        /** 原因與 [decision] 都是依當下語言產生的函式：量測結果留在記憶體，app 換語言後診斷頁重新顯示就是新語言，不必重新量測。 */
        private fun measuredReport(cands: List<Cand>, chosen: Backend, det: Detector, decision: () -> String, logs: List<String>): AccelReport {
            val win = cands.first { it.b == chosen }
            val winM = win.median
            val fastest = cands.filter { it.median != null }.minByOrNull { it.median!! }
            val steps = cands.map { c ->
                when {
                    c.b == chosen -> AccelStep(c.b.short, c.b.label, AccelStep.State.USED, "%.1f ms".format(c.median),
                        warmupMs = det.warmupMs, medianMs = c.median, samples = c.n, detailOf = {
                            if (fastest != null && winM != null && fastest.median!! < winM)
                                tr(R.string.sample_measure_used_tolerance_detail, c.median, fastest.b.short, fastest.median)
                            else tr(R.string.sample_measure_used_detail, c.median) })
                    c.median != null && winM != null && c.median < winM -> AccelStep(c.b.short, c.b.label, AccelStep.State.CLOSE, "%.1f ms".format(c.median),
                        medianMs = c.median, samples = c.n, detailOf = { tr(R.string.sample_measure_close_detail, c.median, chosen.short, winM) })
                    c.median != null -> AccelStep(c.b.short, c.b.label, AccelStep.State.SLOWER, "%.1f ms".format(c.median),
                        medianMs = c.median, samples = c.n, detailOf = { tr(R.string.sample_measure_slower_detail, c.median, chosen.short, win.median) })
                    // 提早放棄：能用、只是暖機就太慢——畫成「較慢」，不是「不可用」
                    c.stop != null -> AccelStep(c.b.short, c.b.label, AccelStep.State.SLOWER, reasonOf = c.shortWhyOf, detailOf = c.whyOf)
                    else -> AccelStep(c.b.short, c.b.label, AccelStep.State.FAILED, reasonOf = c.shortWhyOf, detailOf = c.whyOf)
                }
            }
            return AccelReport(steps, MODEL_LABEL, logs.toList(), Cel.TAG, decisionOf = decision)
        }

        /** 不必試就知道不行的情況（回理由）；可以試回 null。 */
        private fun unavailable(ctx: Context, b: Backend): Why? = when (b) {
            Backend.NNAPI -> {
                val devs = try { NnapiNative.nnapiDevices().toList() } catch (t: Throwable) { emptyList() }
                // 只有 nnapi-reference（CPU 參考實作）＝沒有加速器，走 NNAPI 只會更慢
                if (devs.none { val p = it.split('|'); p[0] != "nnapi-reference" && (p.getOrNull(1) == "3" || p.getOrNull(1) == "4") })
                    Why({ tr(R.string.sample_accel_short_no_nnapi) },
                        { tr(R.string.sample_no_nnapi_accelerator, if (devs.isEmpty()) tr(R.string.sample_no_devices) else devs.joinToString { it.substringBefore('|') }) })
                else null
            }
            // 軟體 GPU（容器裡的 SwiftShader 等）：GPU delegate 在 CPU 上模擬，比 XNNPACK 慢，而且跟畫面搶同一個軟體 GPU
            // → 主執行緒等 RenderThread 卡住 ANR（GpuInfo 檔頭）。手動選也不試，直接退到 CPU。
            // 實體但 GPU delegate 建不起來的 GPU（Broadcom V3D：沒有 OpenCL、ANGLE 只給 GLES 2.0，見 GpuInfo）：
            // 一樣跳過，AI 用 CPU；畫面照樣用 GPU 算圖
            Backend.GPU -> if (GpuInfo.isSoftware()) GpuInfo.glRendererShort().let {
                Why({ tr(R.string.sample_accel_short_soft_gpu) }, { tr(R.string.sample_software_gpu_skipped_to_keep_the, it) }) }
                else if (GpuInfo.isSlowForCompute()) GpuInfo.glRendererShort().let {
                Why({ tr(R.string.sample_accel_short_slow_gpu) }, { tr(R.string.sample_slow_gpu_skipped_cpu_is_faster, it) }) } else null
            Backend.CPU -> null
        }

        private fun makeDelegate(ctx: Context, b: Backend): Delegate? = when (b) {
            Backend.NNAPI -> NnApiDelegate(NnApiDelegate.Options().apply {
                setUseNnapiCpu(false)                 // 不准退回 nnapi-reference
                setAllowFp16(true)
                setExecutionPreference(NnApiDelegate.Options.EXECUTION_PREFERENCE_SUSTAINED_SPEED)
            })
            Backend.GPU -> {
                val compat = CompatibilityList()
                // 相容表是打包時凍結的白名單：不在上面不代表不能跑，照樣試（失敗會被上面接住）
                if (compat.isDelegateSupportedOnThisDevice) GpuDelegate(compat.bestOptionsForThisDevice) else GpuDelegate()
            }
            Backend.CPU -> null   // LiteRT 預設的 XNNPACK（單核）；[build] 平常改用 [xnnpackDelegate]
        }

        /** CPU 推論執行緒數的上限（Interpreter 與 XNNPACK 共用，見 [cpuThreads]）。 */
        private const val CPU_THREADS_MAX = 4

        /**
         * CPU 推論執行緒數＝大核數，最多 [CPU_THREADS_MAX]。大核＝cpuinfo_max_freq 不是最低那一檔的核心
         * （big.LITTLE 上 XNNPACK 每層要等最慢的執行緒，排到小核會拖慢整批）；各核一樣快或讀不到 cpufreq
         * （部分容器）＝全部核心。例：4 核同頻 → 4、1+3+4 → 4、2 大 6 小 → 2。
         */
        private val cpuThreads: Int by lazy {
            val n = Runtime.getRuntime().availableProcessors()
            val f = (0 until n).mapNotNull { i ->
                runCatching { File("/sys/devices/system/cpu/cpu$i/cpufreq/cpuinfo_max_freq").readText().trim().toLong() }.getOrNull()
            }
            val big = if (f.size == n && f.toSet().size > 1) f.count { it > f.min() } else n
            big.coerceIn(1, CPU_THREADS_MAX)
        }

        /** [XnnpackNative] 建的 XNNPACK delegate；Interpreter 關掉後才 [close]。 */
        private class XnnpackThreads(handle: Long) : Delegate {
            private val handle = AtomicLong(handle)
            override fun getNativeHandle(): Long = handle.get()
            /** 只刪一次：先把 handle 換成 0 再刪，同時呼叫的另一條拿到 0 就不動。 */
            override fun close() { val h = handle.getAndSet(0L); if (h != 0L) XnnpackNative.delete(h) }
        }

        /**
         * CPU 後端：自己建 num_threads＝[cpuThreads] 的 XNNPACK delegate。LiteRT 1.4.2 預設套上的 XNNPACK
         * 不吃 Interpreter.Options.setNumThreads（永遠單核，1 和 4 執行緒一樣快），Java API 又沒有 XNNPACK
         * delegate 類別，所以經 diag 的 JNI（xnnpack_jni.c）用 LiteRT 自己匯出的 C API 建。
         * 建不起來回 null＝照舊用預設 XNNPACK（單核，但能跑）；選後端的流程不受影響。
         */
        private fun xnnpackDelegate(): Delegate? {
            val h = try { TensorFlowLite.init(); XnnpackNative.create(cpuThreads) } catch (t: Throwable) {
                Log.w(Cel.TAG, "XNNPACK delegate could not be created, using the LiteRT default (single thread)", t); return null
            }
            if (h == 0L) { Log.w(Cel.TAG, "XNNPACK delegate could not be created, using the LiteRT default (single thread)"); return null }
            Log.i(Cel.TAG, "XNNPACK delegate: $cpuThreads threads")
            return XnnpackThreads(h)
        }


        private fun loadModel(ctx: Context): ByteBuffer {
            val bytes = ctx.assets.open(MODEL).use { it.readBytes() }
            return ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).apply { put(bytes); rewind() }
        }
    }
}

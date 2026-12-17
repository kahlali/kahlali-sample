// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.sample

/**
 * 自動選後端的「判斷規則」——純函式、不碰 Android，方便在主機上測（hosttest/run.sh）。
 * 建 delegate、跑推論、畫流程圖都在 [Detector]；這裡只回答「先量誰」「要不要提早放棄」「誰勝」。
 *
 * 規則（2026-11-19 決策；同日修訂：×10 只比第一次推論）：
 *  1. 量測順序：CPU 先量（當基準），其餘照原本的自動順序（NPU → GPU）。[measureOrder]
 *  2. 提早放棄（GPU）：[earlyStop]，判兩次——
 *     · 初始化（建 delegate＋Interpreter）做完：只看絕對上限，初始化 > [LIMIT_MS]（1 s）就放棄，第一次推論不跑。
 *     · 第一次推論做完：只看第一次推論本身，> min([LIMIT_MS], 目前最快中位數 × [FACTOR]) 就放棄。
 *     放棄＝不再量、記成較慢。初始化不跟 ×10 比：初始化是一次性成本（radv 實測 ~150 ms），跟穩態中位數不同量級；
 *     拿它比「CPU × 10」會讓 CPU 很快的平台（CPU 15 ms → 150 ms）上的 GPU 幾乎必被略過，連 10% 容差都沒機會生效。
 *     依據：RUBIK（ANGLE→turnip）GPU 第一次推論 0.9–3.3 s、CPU 43 ms——穩態也贏不了。
 *  3. CPU 不提早放棄（最後的退路，也是基準）。
 *  4. NPU：預設不提早放棄。HTP 第一次要編譯圖／finalize，沒有 context cache 時每次冷量測都要編，常超過 1 s；
 *     在 RUBIK 上 HTP 才是正解，寧可多等也不誤殺。**有 context cache 且這次命中**（[earlyStop] 的 npuCacheHit）才套
 *     1 s 絕對上限（初始化、第一次推論各自判；不套 ×10）——命中時不用編譯，還超過 1 s 才代表真的有問題。
 *     本 sample 的 QNN delegate 目前沒設 cache dir，[Detector] 一律傳 npuCacheHit=false。量測本身仍受量測上限約束。
 *  5. 容差照舊：加速器比 CPU 慢不到 10% 仍選加速器（[beats]）。
 */
internal object BackendPick {
    enum class Kind { CPU, GPU, NPU }

    /** 初始化、第一次推論各自的絕對上限。 */
    const val LIMIT_MS = 1000.0
    /** 第一次推論超過「目前最快中位數 × 這個」就放棄（只比第一次推論，不含初始化）。 */
    const val FACTOR = 10.0
    /** 加速器對 CPU 的容差（見 [beats]）。 */
    const val ACCEL_TOLERANCE = 1.10

    /** 為什麼放棄：[LIMIT]＝超過絕對上限；[FACTOR]＝第一次推論超過目前最快 × 10。 */
    enum class StopKind { LIMIT, FACTOR }

    /**
     * [ms]＝被拿來判的那段時間：[afterInit]＝true 是初始化毫秒（第一次推論沒跑），false 是第一次推論毫秒。
     * [fastestMs]＝當時最快的中位數（FACTOR 才有意義）。
     */
    data class Stop(val kind: StopKind, val ms: Double, val afterInit: Boolean, val thresholdMs: Double, val fastestMs: Double?)

    /** CPU 先量，其餘照 [chain] 原本的順序。 */
    fun <T> measureOrder(chain: List<T>, kindOf: (T) -> Kind): List<T> =
        chain.filter { kindOf(it) == Kind.CPU } + chain.filter { kindOf(it) != Kind.CPU }

    /**
     * 要不要放棄；不放棄回 null。
     * [afterInit]＝true：[ms] 是初始化毫秒，只判 [LIMIT_MS]。
     * [afterInit]＝false：[ms] 是第一次推論毫秒，判 min([LIMIT_MS], [fastestMs] × [FACTOR])（還沒有最快就只看上限）。
     * [npuCacheHit]：NPU 的 context cache 這次有沒有命中（見檔頭 4）；沒命中（或沒有快取）NPU 不早停。
     */
    fun earlyStop(kind: Kind, ms: Double, afterInit: Boolean, fastestMs: Double?, npuCacheHit: Boolean = false): Stop? {
        when (kind) {
            Kind.CPU -> return null
            Kind.NPU -> return if (npuCacheHit && ms > LIMIT_MS) Stop(StopKind.LIMIT, ms, afterInit, LIMIT_MS, fastestMs) else null
            Kind.GPU -> {}
        }
        if (afterInit) return if (ms > LIMIT_MS) Stop(StopKind.LIMIT, ms, true, LIMIT_MS, fastestMs) else null
        val factorMs = fastestMs?.times(FACTOR)
        return when {
            factorMs != null && factorMs < LIMIT_MS && ms > factorMs -> Stop(StopKind.FACTOR, ms, false, factorMs, fastestMs)
            ms > LIMIT_MS -> Stop(StopKind.LIMIT, ms, false, LIMIT_MS, fastestMs)
            else -> null
        }
    }

    /** [k]（中位數 [m]）是否勝過目前最佳 [cur]（中位數 [curM]）；同分留現任（順序前面的）。 */
    fun beats(k: Kind, m: Double, cur: Kind?, curM: Double): Boolean = when {
        cur == null -> true
        k != Kind.CPU && cur == Kind.CPU -> m < curM * ACCEL_TOLERANCE
        k == Kind.CPU && cur != Kind.CPU -> m * ACCEL_TOLERANCE <= curM
        else -> m < curM
    }

    // ── 快取格式（[ChoiceCache] 的 "stopped" 欄位）────────────────────────────
    /** 格式：GPU=884.00/F/0/434.00/CPU/43.40（[Stop.ms]／kind L|F／afterInit 0|1／門檻 ms／比較對象[/其中位數]）。壞掉的項目略過。 */
    fun parseStopped(raw: String): Map<String, Pair<Stop, String?>> {
        val out = HashMap<String, Pair<Stop, String?>>()
        raw.split(',').filter { it.contains('=') }.forEach { kv ->
            val (k, v) = kv.split('=', limit = 2)
            val f = v.split('/')
            if (f.size < 5) return@forEach
            val w = f[0].toDoubleOrNull() ?: return@forEach
            val kind = when (f[1]) { "L" -> StopKind.LIMIT; "F" -> StopKind.FACTOR; else -> return@forEach }
            val th = f[3].toDoubleOrNull() ?: return@forEach
            val vs = f[4].takeIf { it != "-" }
            out[k] = Stop(kind, w, f[2] == "1", th, f.getOrNull(5)?.toDoubleOrNull()) to vs
        }
        return out
    }

    fun formatStopped(stopped: Map<String, Pair<Stop, String?>>): String =
        stopped.entries.joinToString(",") { (k, v) ->
            val (s, vs) = v
            val r = java.util.Locale.ROOT
            "$k=${"%.2f".format(r, s.ms)}/${if (s.kind == StopKind.LIMIT) "L" else "F"}/${if (s.afterInit) 1 else 0}/" +
                "${"%.2f".format(r, s.thresholdMs)}/${vs ?: "-"}" + (s.fastestMs?.let { "/" + "%.2f".format(r, it) } ?: "")
        }

    /** 「45.7 ms」「850 ms」「3.3 s」 */
    fun fmtMs(ms: Double): String = String.format(java.util.Locale.ROOT, when {
        ms < 100 -> "%.1f ms"; ms < 1000 -> "%.0f ms"; else -> "%.1f s" }, if (ms < 1000) ms else ms / 1000)
}

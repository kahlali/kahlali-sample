// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.sample

import android.content.Context
import android.os.Build
import com.coreedgelab.cel.diag.GpuInfo
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 自動選後端的量測結果快取（app 私有 SharedPreferences，只存「選了誰＋各候選的中位數＋誰提早放棄」，不存 GPU delegate 序列化）。
 *
 * 只要下面任何一項變了就重新量測（[signature]）：
 *  - 模型內容（sha256，不只看檔名）
 *  - 系統版本（Build.FINGERPRINT、Build.DISPLAY、Build.TIME：同一個 fingerprint 重建也會換 TIME）
 *  - GPU 驅動（GL_RENDERER：同一份映像換 GPU 模式，例如容器 radv／guest，字串不同）
 *  - app 本身（versionCode＋lastUpdateTime：重裝或更新 app 就重量，LiteRT 版本可能跟著變）
 *  - 可用 CPU 數（容器改 --cpus 會影響 XNNPACK）
 *  - 這個版本提供的候選清單
 * 想手動重量：點畫面把偏好切回「自動」，或清掉 app 資料（`adb shell pm clear <套件>`）。
 */
internal object ChoiceCache {
    private const val PREFS = "cel_sample_backend_choice"

    /** [stopped]＝提早放棄的候選 → (放棄時的判定, 當時拿來比的後端名)。 */
    class Entry(val chosen: String, val medians: Map<String, Double>, val counts: Map<String, Int>, val atMs: Long,
                val stopped: Map<String, Pair<BackendPick.Stop, String?>> = emptyMap()) {
        val whenText: String get() = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(atMs))
        /** logcat 用（一律英文、不跟語系）：2026-11-30 15:10 */
        val whenLog: String get() = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(atMs))
    }

    fun signature(ctx: Context, chain: List<Detector.Backend>, model: ByteBuffer): String {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(model.duplicate().apply { rewind() })
        val modelSha = md.digest().joinToString("") { "%02x".format(it) }
        val pi = try { ctx.packageManager.getPackageInfo(ctx.packageName, 0) } catch (_: Exception) { null }
        val parts = listOf(
            "v1", Detector.MODEL, modelSha,
            Build.FINGERPRINT, Build.DISPLAY, Build.TIME.toString(),
            GpuInfo.glRenderer(),
            pi?.longVersionCode?.toString() ?: "", pi?.lastUpdateTime?.toString() ?: "",
            Runtime.getRuntime().availableProcessors().toString(),
            chain.joinToString(",") { it.name },
        )
        val h = MessageDigest.getInstance("SHA-256").digest(parts.joinToString("\n").toByteArray())
        return h.joinToString("") { "%02x".format(it) }
    }

    fun load(ctx: Context, sig: String): Entry? = try {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (p.getString("sig", null) != sig) null else {
            val chosen = p.getString("chosen", null) ?: return null
            val med = HashMap<String, Double>(); val cnt = HashMap<String, Int>()
            // 格式：GPU=25.2/10,CPU=15.7/10
            p.getString("results", "")!!.split(',').filter { it.contains('=') }.forEach { kv ->
                val (k, v) = kv.split('=', limit = 2)
                val (m, n) = (v.split('/', limit = 2) + "0").take(2)
                m.toDoubleOrNull()?.let { med[k] = it; cnt[k] = n.toIntOrNull() ?: 0 }
            }
            if (chosen !in med) null else Entry(chosen, med, cnt, p.getLong("at", 0L), BackendPick.parseStopped(p.getString("stopped", "")!!))
        }
    } catch (_: Exception) { null }

    fun save(ctx: Context, sig: String, chosen: Detector.Backend, results: Map<String, Pair<Double, Int>>,
             stopped: Map<String, Pair<BackendPick.Stop, String?>> = emptyMap()) {
        try {
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("sig", sig)
                .putString("chosen", chosen.name)
                .putString("results", results.entries.joinToString(",") { (k, v) -> "$k=${"%.2f".format(java.util.Locale.ROOT, v.first)}/${v.second}" })
                .putString("stopped", BackendPick.formatStopped(stopped))
                .putLong("at", System.currentTimeMillis())
                .apply()
        } catch (_: Exception) {}
    }

    fun clear(ctx: Context) {
        try { ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply() } catch (_: Exception) {}
    }
}

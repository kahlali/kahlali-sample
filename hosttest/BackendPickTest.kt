// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.sample

import com.coreedgelab.cel.sample.BackendPick.Kind
import com.coreedgelab.cel.sample.BackendPick.StopKind

// 主機端測試（不需要 JUnit）：bash hosttest/run.sh。數字取自實測報告（RUBIK GPU 慢、780M radv）。
private var failed = 0
private var passed = 0
private fun check(name: String, ok: Boolean, got: Any? = null) {
    if (ok) passed++ else { failed++; println("FAIL $name${if (got != null) ": got $got" else ""}") }
}

fun main() {
    // ── 量測順序：CPU 先，其餘照原順序 ──
    check("community 順序", BackendPick.measureOrder(listOf(Kind.GPU, Kind.CPU)) { it } == listOf(Kind.CPU, Kind.GPU))
    check("full 順序", BackendPick.measureOrder(listOf(Kind.NPU, Kind.GPU, Kind.CPU)) { it } == listOf(Kind.CPU, Kind.NPU, Kind.GPU))
    check("只有 CPU", BackendPick.measureOrder(listOf(Kind.CPU)) { it } == listOf(Kind.CPU))

    // ── 初始化：只看 1 s 絕對上限，不跟 ×10 比 ──
    check("初始化 217 ms（CPU 45 ms）不放棄", BackendPick.earlyStop(Kind.GPU, 217.0, afterInit = true, fastestMs = 45.1) == null)
    check("radv 初始化 150 ms（CPU 15.9 ms，×10＝159）不放棄", BackendPick.earlyStop(Kind.GPU, 150.0, true, 15.9) == null)
    check("初始化 900 ms（CPU 42.8 ms）不放棄", BackendPick.earlyStop(Kind.GPU, 900.0, true, 42.8) == null)
    BackendPick.earlyStop(Kind.GPU, 1200.0, afterInit = true, fastestMs = 42.8).let {
        check("初始化 1.2 s 放棄（LIMIT、第一次推論不跑）", it != null && it.kind == StopKind.LIMIT && it.afterInit && it.thresholdMs == 1000.0 && it.ms == 1200.0, it)
    }
    check("初始化剛好 1 s 不放棄", BackendPick.earlyStop(Kind.GPU, 1000.0, true, null) == null)

    // ── 第一次推論：min(1 s, 最快 × 10) ──
    // RUBIK（ANGLE→turnip）：CPU 45.1 → 門檻 451 ms；第一次推論 1.0 s 放棄
    BackendPick.earlyStop(Kind.GPU, 1000.0, afterInit = false, fastestMs = 45.1).let {
        check("RUBIK 第一次推論 1.0 s 放棄（FACTOR）", it != null && it.kind == StopKind.FACTOR && !it.afterInit && it.thresholdMs == 451.0, it)
    }
    // radv：第一次推論 33 ms，CPU 15.9 ×10＝159 → 照常量測（之後中位數 25 對 15.9 選 CPU）
    check("radv 第一次推論 33 ms 不放棄", BackendPick.earlyStop(Kind.GPU, 33.3, false, 15.9) == null)
    check("第一次推論 200 ms（CPU 15.9）放棄", BackendPick.earlyStop(Kind.GPU, 200.0, false, 15.9)?.kind == StopKind.FACTOR)
    check("沒有基準：第一次推論 0.8 s 不放棄", BackendPick.earlyStop(Kind.GPU, 800.0, false, null) == null)
    check("沒有基準：第一次推論 1.2 s 放棄（LIMIT）", BackendPick.earlyStop(Kind.GPU, 1200.0, false, null)?.kind == StopKind.LIMIT)
    BackendPick.earlyStop(Kind.GPU, 1100.0, false, 150.0).let {
        check("慢基準（×10＝1.5 s）：1 s 上限先到", it?.kind == StopKind.LIMIT && it.thresholdMs == 1000.0, it)
    }

    // ── CPU 永不放棄 ──
    check("CPU 初始化 5 s 不放棄", BackendPick.earlyStop(Kind.CPU, 5000.0, true, 1.0) == null)
    check("CPU 第一次推論 5 s 不放棄", BackendPick.earlyStop(Kind.CPU, 5000.0, false, 1.0) == null)

    // ── NPU：沒有 context cache／沒命中＝不早停；命中才套 1 s（不套 ×10） ──
    check("NPU 無快取：初始化 8 s 不放棄", BackendPick.earlyStop(Kind.NPU, 8000.0, true, 42.8) == null)
    check("NPU 無快取：第一次推論 3 s 不放棄", BackendPick.earlyStop(Kind.NPU, 3000.0, false, 42.8, npuCacheHit = false) == null)
    check("NPU 快取命中：初始化 0.6 s 不放棄", BackendPick.earlyStop(Kind.NPU, 600.0, true, 42.8, npuCacheHit = true) == null)
    BackendPick.earlyStop(Kind.NPU, 1500.0, true, 42.8, npuCacheHit = true).let {
        check("NPU 快取命中：初始化 1.5 s 放棄（LIMIT）", it?.kind == StopKind.LIMIT && it.afterInit, it)
    }
    check("NPU 快取命中：第一次推論 500 ms 不套 ×10（CPU 42.8）", BackendPick.earlyStop(Kind.NPU, 500.0, false, 42.8, npuCacheHit = true) == null)
    check("NPU 快取命中：第一次推論 1.2 s 放棄", BackendPick.earlyStop(Kind.NPU, 1200.0, false, 42.8, npuCacheHit = true)?.kind == StopKind.LIMIT)
    check("GPU 不受 npuCacheHit 影響", BackendPick.earlyStop(Kind.GPU, 200.0, false, 15.9, npuCacheHit = true)?.kind == StopKind.FACTOR)

    // ── full 版在 RUBIK：CPU 42.8 → NPU（不早停，假設中位數 2 ms）→ GPU 第一次推論門檻 20 ms ──
    BackendPick.earlyStop(Kind.GPU, 900.0, false, 2.0).let {
        check("NPU 當基準後 GPU 第一次推論門檻 20 ms", it?.kind == StopKind.FACTOR && it.thresholdMs == 20.0, it)
    }
    check("NPU 當基準後 GPU 初始化 300 ms 仍只看 1 s", BackendPick.earlyStop(Kind.GPU, 300.0, true, 2.0) == null)

    // ── 容差照舊 ──
    check("GPU 16.5 對 CPU 15.4：選 GPU", BackendPick.beats(Kind.GPU, 16.5, Kind.CPU, 15.4))
    check("GPU 17.0 對 CPU 15.4：留 CPU", !BackendPick.beats(Kind.GPU, 17.0, Kind.CPU, 15.4))
    check("GPU 24.7 對 CPU 15.4：留 CPU", !BackendPick.beats(Kind.GPU, 24.7, Kind.CPU, 15.4))
    check("CPU 15 對 GPU 16.4：留 GPU", !BackendPick.beats(Kind.CPU, 15.0, Kind.GPU, 16.4))
    check("CPU 14 對 GPU 16.4：選 CPU", BackendPick.beats(Kind.CPU, 14.0, Kind.GPU, 16.4))
    check("NPU 2 對 CPU 42.8：選 NPU", BackendPick.beats(Kind.NPU, 2.0, Kind.CPU, 42.8))
    check("GPU 對 NPU 同分：留現任", !BackendPick.beats(Kind.GPU, 2.0, Kind.NPU, 2.0))
    check("第一個一定勝", BackendPick.beats(Kind.CPU, 99.0, null, Double.MAX_VALUE))

    // ── 快取格式往返 ──
    val st = mapOf(
        "GPU" to (BackendPick.Stop(StopKind.FACTOR, 912.5, false, 428.0, 42.8) to "CPU"),
        "QNN" to (BackendPick.Stop(StopKind.LIMIT, 1500.0, true, 1000.0, null) to null),
    )
    val raw = BackendPick.formatStopped(st)
    check("格式往返", BackendPick.parseStopped(raw) == st, raw)
    check("空字串", BackendPick.parseStopped("").isEmpty())
    check("壞掉的項目略過", BackendPick.parseStopped("GPU=abc/L/0/1000/-,X=1/Q/0/1/-,CPU=1/L").isEmpty())

    // ── 顯示格式 ──
    check("fmt 小於 100 ms 留一位", BackendPick.fmtMs(45.66) == "45.7 ms", BackendPick.fmtMs(45.66))
    check("fmt ms", BackendPick.fmtMs(850.4) == "850 ms", BackendPick.fmtMs(850.4))
    check("fmt s", BackendPick.fmtMs(3312.0) == "3.3 s", BackendPick.fmtMs(3312.0))

    println("BackendPick: $passed passed, $failed failed")
    if (failed > 0) kotlin.system.exitProcess(1)
}

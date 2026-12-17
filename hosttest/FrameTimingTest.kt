// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.sample

// 主機端測試（不需要 JUnit）：bash hosttest/run.sh。
// 情境取自 PI5-INFER-REMEASURE（2026-12-16）：開頁那一次 127–159 ms，之後每張推論中位數約 23 ms。
private var failed = 0
private var passed = 0
private fun check(name: String, ok: Boolean, got: Any? = null) {
    if (ok) passed++ else { failed++; println("FAIL $name${if (got != null) ": got $got" else ""}") }
}

fun main() {
    check("預設：丟 3 張、取 30 張", FrameTiming().skip == 3 && FrameTiming().window == 30)

    // 冷啟動那幾張不算
    val t = FrameTiming()
    listOf(154.3, 90.0, 41.0).forEach { t.add(it) }
    check("只有暖機的 3 張：沒有數字", t.median() == null && t.count() == 0, t.median())
    repeat(29) { t.add(23.0) }
    check("暖機後 29 張：還不到 30 張，沒有數字", t.median() == null && t.count() == 29, t.median())
    t.add(23.0)
    check("暖機後 30 張：中位數 23（開頁的 154 ms 不算進去）", t.median() == 23.0, t.median())

    // 偶數個：中間兩個平均
    val e = FrameTiming(skip = 0, window = 4)
    listOf(10.0, 40.0, 20.0, 30.0).forEach { e.add(it) }
    check("偶數個取中間兩個平均", e.median() == 25.0, e.median())
    val o = FrameTiming(skip = 0, window = 5)
    listOf(5.0, 1.0, 4.0, 2.0, 3.0).forEach { o.add(it) }
    check("奇數個取正中間", o.median() == 3.0, o.median())

    // 只看最近 30 張：舊的慢樣本會被擠掉
    val r = FrameTiming()
    repeat(3) { r.add(150.0) }
    repeat(30) { r.add(60.0) }
    check("一開始 60 ms", r.median() == 60.0, r.median())
    repeat(30) { r.add(23.1) }
    check("之後 30 張 23.1：只看最近的", r.median() == 23.1, r.median())
    repeat(14) { r.add(500.0) }
    check("最近 30 張裡 14 張很慢：中位數不被拉走", r.median() == 23.1, r.median())

    // 一兩張特別慢（GC、相機）不影響中位數
    val p = FrameTiming(skip = 0)
    repeat(28) { p.add(22.0 + (it % 5)) }   // 22..26
    p.add(300.0); p.add(400.0)
    check("偶發的慢張不影響中位數", p.median()!! in 22.0..26.0, p.median())

    // 壞值不收
    val b = FrameTiming(skip = 0, window = 3)
    b.add(Double.NaN); b.add(-1.0)
    check("NaN／負值不收", b.count() == 0)

    // 重來：暖機也重新丟
    r.reset()
    check("reset 後沒有數字", r.median() == null && r.count() == 0)
    repeat(3) { r.add(1000.0) }
    repeat(30) { r.add(24.0) }
    check("reset 後一樣先丟 3 張", r.median() == 24.0, r.median())

    println("FrameTiming: $passed passed, $failed failed")
    if (failed > 0) kotlin.system.exitProcess(1)
}

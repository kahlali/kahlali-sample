// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.sample

/**
 * 每張畫面的推論時間：先丟掉前 [skip] 張（暖機：相機剛啟動、第一次碰到記憶體上限時常常偏慢），
 * 之後取最近 [window] 張的中位數。純 Kotlin、不碰 Android（hosttest/FrameTimingTest.kt）。
 *
 * 為什麼不用開頁時量的那一次：只有一個候選（例：Raspberry Pi 5 容器只剩 CPU）時，那個數字是開頁時用空白畫面跑的，
 * 常碰上相機啟動，教學條件下量到 130–160 ms；實際每張的推論中位數約 23 ms（PI5-INFER-REMEASURE 2026-12-16）。
 * 「相機＋AI 偵測」頁的「使用的後端」和角落的推論時間都用這裡的數字，跟儀表板相機卡同一個量法（只算 Interpreter 那一段）。
 */
class FrameTiming(val skip: Int = SKIP, val window: Int = WINDOW) {
    private val buf = DoubleArray(window)
    private var seen = 0
    private var n = 0

    /** 一張畫面的推論毫秒（[Detector.lastMs]）。 */
    @Synchronized fun add(ms: Double) {
        seen++
        if (seen <= skip || ms.isNaN() || ms < 0) return
        buf[n % window] = ms
        n++
    }

    /** 換了 Detector（重新量、換後端、回到這頁）就重來，暖機也重新丟。 */
    @Synchronized fun reset() { seen = 0; n = 0 }

    /** 已經收了幾張（不含丟掉的暖機，最多 [window]）。 */
    @Synchronized fun count(): Int = minOf(n, window)

    /** 最近 [window] 張的中位數；還不到 [window] 張回 null（畫面寫「量測中」，不拿太少的樣本當數字）。 */
    @Synchronized fun median(): Double? {
        if (n < window) return null
        val s = buf.copyOf().apply { sort() }
        return if (window % 2 == 1) s[window / 2] else (s[window / 2 - 1] + s[window / 2]) / 2
    }

    companion object {
        const val SKIP = 3
        const val WINDOW = 30
    }
}

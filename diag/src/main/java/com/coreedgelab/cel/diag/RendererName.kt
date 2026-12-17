// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.diag

/**
 * GL_RENDERER 縮短規則（純 Kotlin、不碰 Android API，好在主機上測：hosttest/run.sh）。
 * 畫面上要顯示 GPU 名稱一律走 [GpuInfo.glRendererShort]，不要自己 `take(N)`——硬切會把
 * `ANGLE (Google, Vulkan 1.3.0 (SwiftShader Device (LLVM …)))` 的右括號切掉（B149／B154）。
 */
internal object RendererName {
    /** 不超過 [max] 字就原樣；太長就截斷、去掉尾端空白／逗號／左括號、以「…」結尾，再補上沒關的右括號。 */
    fun shorten(s: String, max: Int): String {
        if (s.length <= max) return s
        val cut = s.take(maxOf(1, max - 1)).trimEnd(' ', ',', '(')
        var open = 0
        for (c in cut) { if (c == '(') open++ else if (c == ')' && open > 0) open-- }
        return cut + "…" + ")".repeat(open)
    }
}

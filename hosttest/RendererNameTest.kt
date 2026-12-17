// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.diag

// 主機端測試（不需要 JUnit）：bash hosttest/run.sh。GPU 名稱縮短後括號要成對（B149／B154）。
private var failed = 0
private var passed = 0
private fun check(name: String, ok: Boolean, got: Any? = null) {
    if (ok) passed++ else { failed++; println("FAIL $name${if (got != null) ": got $got" else ""}") }
}

private fun balanced(s: String): Boolean {
    var depth = 0
    for (c in s) { if (c == '(') depth++ else if (c == ')') { depth--; if (depth < 0) return false } }
    return depth == 0
}

fun main() {
    // 容器實際的 GL_RENDERER（ANGLE→SwiftShader，96 字、三層括號）
    val swiftshader = "ANGLE (Google, Vulkan 1.3.0 (SwiftShader Device (LLVM 16.0.0) (0x0000C0DE)), SwiftShader driver-5.0.0)"
    RendererName.shorten(swiftshader, 60).let {
        check("SwiftShader 截到 60 字", it == "ANGLE (Google, Vulkan 1.3.0 (SwiftShader Device (LLVM 16.0.…)))", it)
        check("SwiftShader 括號成對", balanced(it), it)
    }
    check("短名稱原樣", RendererName.shorten("Adreno (TM) 643", 60) == "Adreno (TM) 643")
    check("空字串原樣", RendererName.shorten("", 60) == "")
    check("剛好 60 字原樣", RendererName.shorten("x".repeat(60), 60) == "x".repeat(60))
    // 切點落在逗號／空白／左括號後面：去掉尾巴再接「…」，不留「(…)」
    RendererName.shorten("ANGLE (Broadcom, V3D 7.1.7.0, OpenGL ES 2.0)", 17).let {
        check("切在逗號後", it == "ANGLE (Broadcom…)", it)
    }
    RendererName.shorten("ANGLE (Google, Vulkan 1.3.0 (SwiftShader", 30).let { check("切在左括號後", it == "ANGLE (Google, Vulkan 1.3.0…)", it) }
    // 各種長度與各種切點都要成對；去掉補上的右括號後不超過 max
    val names = listOf(swiftshader,
        "ANGLE (Broadcom, V3D 7.1.7.0 (Mesa 24.0.0), Vulkan 1.2.0 (V3D 7.1.7.0 (0x55701C33)), Mesa driver)",
        "llvmpipe (LLVM 15.0.7, 256 bits)", "ANGLE (AMD, Vulkan 1.3.274 (AMD Radeon 780M Graphics (RADV GFX1103_R1) (0x000015BF)), radv-Mesa 24.1)")
    var all = true
    for (n in names) for (max in 2..n.length + 2) {
        val r = RendererName.shorten(n, max)
        if (!balanced(r)) { all = false; println("FAIL 括號不成對 max=$max: $r") }
        if (r.trimEnd(')').length > max) { all = false; println("FAIL 超過上限 max=$max: $r") }
    }
    check("各切點括號都成對", all)

    println("RendererName: $passed passed, $failed failed")
    if (failed > 0) kotlin.system.exitProcess(1)
}

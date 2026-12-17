// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.sample.topic

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import com.coreedgelab.cel.diag.Ui

/** 首頁主題圖示（圓底＋線稿；topics.json 的 icon 欄位）。不放圖檔、不依賴圖示函式庫。 */
class TopicIcon(c: Context, private val icon: String, private val dim: Boolean = false) : View(c) {
    private val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1E2833.toInt() }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = V2.LINE; style = Paint.Style.STROKE; strokeWidth = Ui.dp(c, 1).toFloat() }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = Ui.dp(c, 2).toFloat(); strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        color = if (dim) 0xFF5B6B7D.toInt() else V2.ACCENT
    }

    override fun onDraw(cv: Canvas) {
        val s = minOf(width, height).toFloat(); val cx = width / 2f; val cy = height / 2f
        cv.drawCircle(cx, cy, s / 2 - 1, bg); cv.drawCircle(cx, cy, s / 2 - 1, ring)
        val u = s / 48f   // 以 48×48 的格子畫，中心 (24,24)
        fun x(v: Float) = cx + (v - 24) * u
        fun y(v: Float) = cy + (v - 24) * u
        fun rr(l: Float, t: Float, r: Float, b: Float, rad: Float) = cv.drawRoundRect(RectF(x(l), y(t), x(r), y(b)), rad * u, rad * u, p)
        fun line(a: Float, b: Float, c2: Float, d: Float) = cv.drawLine(x(a), y(b), x(c2), y(d), p)
        when (icon) {
            "camera" -> { rr(14f, 18f, 34f, 32f, 2f); cv.drawCircle(x(24f), y(25f), 4f * u, p); line(19f, 18f, 21f, 15f); line(21f, 15f, 27f, 15f); line(27f, 15f, 29f, 18f) }
            "chip" -> { rr(17f, 17f, 31f, 31f, 2f); rr(21f, 21f, 27f, 27f, 1f)
                for (k in listOf(20f, 24f, 28f)) { line(k, 13f, k, 17f); line(k, 31f, k, 35f); line(13f, k, 17f, k); line(31f, k, 35f, k) } }
            "wifi" -> { cv.drawArc(RectF(x(13f), y(17f), x(35f), y(39f)), 220f, 100f, false, p); cv.drawArc(RectF(x(17f), y(21f), x(31f), y(35f)), 220f, 100f, false, p)
                cv.drawCircle(x(24f), y(30f), 1.5f * u, p) }
            "pin" -> { val path = Path().apply { moveTo(x(24f), y(35f)); cubicTo(x(15f), y(26f), x(16f), y(14f), x(24f), y(14f)); cubicTo(x(32f), y(14f), x(33f), y(26f), x(24f), y(35f)) }
                cv.drawPath(path, p); cv.drawCircle(x(24f), y(22f), 3f * u, p) }
            "restart" -> { cv.drawArc(RectF(x(15f), y(15f), x(33f), y(33f)), -60f, 300f, false, p); line(31f, 13f, 31f, 18.5f); line(31f, 18.5f, 25.5f, 18.5f) }
            "check" -> { rr(15f, 15f, 33f, 33f, 3f); line(19f, 24f, 23f, 28f); line(23f, 28f, 29f, 20f) }
            "pulse" -> { line(13f, 25f, 19f, 25f); line(19f, 25f, 22f, 18f); line(22f, 18f, 26f, 31f); line(26f, 31f, 29f, 25f); line(29f, 25f, 35f, 25f) }
            "heal" -> { val path = Path().apply { moveTo(x(24f), y(13f)); lineTo(x(33f), y(16.5f)); lineTo(x(33f), y(24f))
                    cubicTo(x(33f), y(29.5f), x(29f), y(33f), x(24f), y(35f)); cubicTo(x(19f), y(33f), x(15f), y(29.5f), x(15f), y(24f)); lineTo(x(15f), y(16.5f)); close() }
                cv.drawPath(path, p); line(24f, 19.5f, 24f, 28.5f); line(19.5f, 24f, 28.5f, 24f) }
            "lock" -> { rr(16f, 23f, 32f, 34f, 2f); cv.drawArc(RectF(x(19f), y(14f), x(29f), y(30f)), 180f, 180f, false, p); line(19f, 22f, 19f, 23f); line(29f, 22f, 29f, 23f) }
        }
    }
}

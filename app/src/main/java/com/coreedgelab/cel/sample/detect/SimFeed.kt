// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.sample.detect

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.HandlerThread
import com.coreedgelab.cel.sample.Detector
import kotlin.math.sin

/**
 * 模擬畫面：自己畫的桌面（杯子、瓶子、鍵盤的線稿，緩慢晃動），約 15 fps。
 * 線稿不是照片，偵測器認不出來，所以框是照畫的位置給的（[boxes]）——畫面角標一律標「模擬」，框只是示意；
 * 偵測器仍然對每一幀實際推論，後端與毫秒數是真的。
 */
class SimFeed(override val label: String) : FrameSource {
    override val simulated = true
    private var thread: HandlerThread? = null
    @Volatile private var running = false
    private var t0 = 0L

    private data class Obj(val label: String, val x: Float, val y: Float, val w: Float, val h: Float, val score: Float, val phase: Float)
    private val objs = listOf(
        Obj("cup", 0.12f, 0.36f, 0.12f, 0.28f, 0.91f, 0f), Obj("bottle", 0.33f, 0.18f, 0.10f, 0.46f, 0.84f, 1.3f),
        Obj("cup", 0.73f, 0.30f, 0.11f, 0.26f, 0.79f, 2.1f), Obj("keyboard", 0.52f, 0.66f, 0.38f, 0.16f, 0.88f, 0.7f),
    )

    /** 目前這一幀的物件位置（0..1 正規化，跟 [Detector.Det] 同格式）。 */
    fun boxes(atMs: Long = System.currentTimeMillis() - t0): List<Detector.Det> = objs.map { o ->
        val dx = 0.015f * sin(atMs / 900.0 + o.phase).toFloat()
        Detector.Det(RectF(o.x + dx, o.y, o.x + o.w + dx, o.y + o.h), o.label, o.score)
    }

    override fun start(wantFrame: () -> Boolean, onFrame: (Bitmap) -> Unit, onError: (String) -> Unit) {
        t0 = System.currentTimeMillis(); running = true
        val t = HandlerThread("sim").apply { start() }; thread = t
        val h = Handler(t.looper)
        val tick = object : Runnable {
            override fun run() {
                if (!running) return
                if (wantFrame()) onFrame(draw(640, 480))
                h.postDelayed(this, 66)
            }
        }
        h.post(tick)
    }

    override fun stop() { running = false; thread?.quitSafely(); thread = null }

    private val bg = Paint().apply { color = 0xFF1E2630.toInt() }
    private val table = Paint().apply { color = 0xFF2C3642.toInt() }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF3A4654.toInt() }
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF5B6B7D.toInt(); style = Paint.Style.STROKE; strokeWidth = 3f }

    private fun draw(w: Int, h: Int): Bitmap {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)
        c.drawRect(0f, h * 0.62f, w.toFloat(), h.toFloat(), table)
        for (d in boxes()) {
            val r = RectF(d.box.left * w + 6, d.box.top * h + 6, d.box.right * w - 6, d.box.bottom * h - 6)
            c.drawRoundRect(r, 14f, 14f, fill); c.drawRoundRect(r, 14f, 14f, edge)
        }
        return b
    }
}

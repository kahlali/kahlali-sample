// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.sample.ai

import com.coreedgelab.cel.sample.AiLane
import java.io.Closeable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

// Host test (no JUnit): bash hosttest/run.sh. The two AI topic pages (ai/DetectActivity, ai/MeasuredBackendActivity) had
// the same bug as the dashboard's camera card (e2e SMP-086): onResume started a new thread, onPause queued "close the
// Detector" on the old one, so a quick pause -> resume (permission dialog, notification shade, screen off/on) let two
// threads close the same Detector (XNNPACK delegate deleted twice -> native abort). Both pages now put building, running
// and closing the Detector on one AiLane per page. These models copy the pages' lifecycle code line for line
// (onResume / onPause / onDestroy, frames gated by aiOpen, remeasure button, sub-topic switch) with a fake Detector.
private var failed = 0
private var passed = 0
private fun check(name: String, ok: Boolean, got: Any? = null) {
    if (ok) passed++ else { failed++; println("FAIL $name${if (got != null) ": got $got" else ""}") }
}

private class Probe {
    val made = AtomicInteger(); val closes = AtomicInteger(); val doubleClose = AtomicInteger()
    val closeWhileRunning = AtomicInteger(); val useAfterClose = AtomicInteger(); val overlap = AtomicInteger()
    val inferred = AtomicInteger()
    val busy = AtomicInteger()   // tasks touching any detector right now (the lane must keep this at <= 1)
    fun enter() { if (busy.incrementAndGet() > 1) overlap.incrementAndGet() }
    fun leave() { busy.decrementAndGet() }
    override fun toString() = "made=$made closes=$closes double=$doubleClose closeWhileRunning=$closeWhileRunning " +
        "useAfterClose=$useAfterClose overlap=$overlap inferred=$inferred"
}

/** Stands in for Detector: close() is NOT idempotent on purpose (like deleting a native delegate). */
private class FakeDet(private val p: Probe, private val closeMs: Long) : Closeable {
    private val closed = AtomicInteger(); private val running = AtomicInteger()
    init { p.made.incrementAndGet() }
    fun detect() {
        if (closed.get() > 0) p.useAfterClose.incrementAndGet()
        running.incrementAndGet(); Thread.sleep(1); running.decrementAndGet(); p.inferred.incrementAndGet()
    }
    override fun close() {
        if (closed.incrementAndGet() > 1) p.doubleClose.incrementAndGet()
        if (running.get() > 0) p.closeWhileRunning.incrementAndGet()
        p.closes.incrementAndGet()
        Thread.sleep(closeMs)   // a real close takes a while; long enough for another thread to read the same field
    }
}

/** DetectActivity as it is now (onResume / onPause / onDestroy, buildDetector, the feed's wantFrame / onFrame). */
private class DetectPage(private val p: Probe, private val closeMs: Long = 5) {
    private val ai = AiLane("ai-test")
    @Volatile var aiOpen = false
    @Volatile var det: FakeDet? = null
    private val busy = AtomicBoolean(false)
    val dropped = AtomicInteger()
    fun onResume() { aiOpen = true; buildDetector() }
    fun onPause() { aiOpen = false; ai.post { p.enter(); try { det?.close(); det = null } finally { p.leave() } } }
    fun onDestroy() = ai.shutdown()
    fun buildDetector() {   // also the "remeasure" button
        if (!aiOpen) return
        ai.post { p.enter(); try { det?.close(); det = null; Thread.sleep(2); det = FakeDet(p, closeMs) } finally { p.leave() } }
    }
    /** One camera frame: src.start(wantFrame = ..., onFrame = ...). */
    fun frame() {
        if (!(det != null && busy.compareAndSet(false, true))) return
        if (!aiOpen || !ai.post { p.enter(); try { det?.detect() } finally { p.leave(); busy.set(false) } }) { dropped.incrementAndGet(); busy.set(false) }
    }
    fun drain() { val l = CountDownLatch(1); if (ai.post { l.countDown() }) l.await(10, TimeUnit.SECONDS) }
}

/** MeasuredBackendActivity as it is now: run() on onResume and on every sub-topic switch while open. */
private class MeasurePage(private val p: Probe) {
    private val ai = AiLane("accel-test")
    @Volatile var aiOpen = false
    @Volatile var det: FakeDet? = null
    fun onResume() { aiOpen = true; run() }
    fun onPause() { aiOpen = false; ai.post { p.enter(); try { det?.close(); det = null } finally { p.leave() } } }
    fun onDestroy() = ai.shutdown()
    fun selectSub() { if (aiOpen) run() }   // TopicShell callback: "measure" / "cache"
    private fun run() {
        if (!aiOpen) return
        ai.post { p.enter(); try { det?.close(); det = null; Thread.sleep(3); det = FakeDet(p, 5) } finally { p.leave() } }
    }
    fun drain() { val l = CountDownLatch(1); if (ai.post { l.countDown() }) l.await(10, TimeUnit.SECONDS) }
}

/** Minimal HandlerThread: a queue, quitSafely() = finish what is queued, then end. */
private class OldLooper(name: String) {
    private val q = LinkedBlockingQueue<Runnable>()
    private val stop = Runnable {}
    val t = Thread({ while (true) { val r = q.take(); if (r === stop) break; r.run() } }, name).apply { isDaemon = true; start() }
    fun post(r: Runnable) { q.add(r) }
    fun quitSafely() { q.add(stop) }
}

/** The AI pages before the fix: a new HandlerThread per onResume; onPause queues the close on the old one. */
private class OldPage(private val p: Probe) {
    private var ai: OldLooper? = null
    @Volatile var det: FakeDet? = null
    fun onResume() { ai = OldLooper("ai-old"); ai?.post { det?.close(); det = null; Thread.sleep(3); det = FakeDet(p, 30) } }
    fun onPause() { ai?.let { h -> h.post { det?.close(); det = null }; h.quitSafely() }; ai = null }
    val thread: Thread? get() = ai?.t
}

fun main() {
    // ── DetectActivity: quick pause -> resume 200 times while the camera keeps delivering frames, remeasure now and then ──
    run {
        val p = Probe(); val pg = DetectPage(p)
        val stop = AtomicBoolean(false)
        val cam = Thread({ while (!stop.get()) { pg.frame(); Thread.sleep(0, 200_000) } }, "camera").apply { isDaemon = true; start() }
        pg.onResume(); pg.drain()
        repeat(200) { i ->
            pg.onPause(); pg.onResume()                   // permission dialog / notification shade
            if (i % 20 == 0) pg.buildDetector()           // "remeasure" button
            if (i % 50 == 0) { Thread.sleep(20); pg.drain() }
        }
        Thread.sleep(50)
        pg.onPause(); stop.set(true); cam.join(5000); pg.drain()
        check("detect: frames were inferred during the run", p.inferred.get() > 0, p)
        check("detect: no Detector closed twice", p.doubleClose.get() == 0, p)
        check("detect: no Detector closed while running", p.closeWhileRunning.get() == 0, p)
        check("detect: no Detector used after close", p.useAfterClose.get() == 0, p)
        check("detect: one task at a time", p.overlap.get() == 0, p)
        check("detect: every Detector closed exactly once", p.made.get() > 0 && p.made.get() == p.closes.get(), p)
        check("detect: nothing left open after the last onPause", pg.det == null)
        pg.onDestroy()
    }

    // ── DetectActivity: frames that arrive after onPause are dropped, not queued behind the close ──
    run {
        val p = Probe(); val pg = DetectPage(p)
        pg.onResume(); pg.drain()
        check("detect: Detector built on resume", pg.det != null)
        pg.aiOpen = false                                 // onPause's first step; det is still set until the queued close runs
        repeat(5) { pg.frame() }
        check("detect: frames after onPause are dropped", pg.dropped.get() == 5 && p.inferred.get() == 0, "dropped=${pg.dropped} $p")
        pg.onPause(); pg.drain()
        check("detect: the close queued by onPause ran", pg.det == null && p.closes.get() == p.made.get(), p)
        pg.buildDetector()                                // remeasure tapped after onPause: nothing is built
        pg.drain()
        check("detect: no build while paused", p.made.get() == 1, p)
        pg.onDestroy()
    }

    // ── Back pressed: onPause then onDestroy right away; the queued close still runs, later work is refused ──
    run {
        val p = Probe(); val pg = DetectPage(p, closeMs = 30)
        pg.onResume(); pg.drain()
        pg.onPause(); pg.onDestroy()                      // shutdown() right after the close was queued
        val t0 = System.currentTimeMillis()
        while (p.closes.get() < 1 && System.currentTimeMillis() - t0 < 5000) Thread.sleep(5)
        check("destroy: the close queued by onPause still runs after shutdown", p.closes.get() == 1 && p.made.get() == 1, p)
        pg.aiOpen = true; var threw = false
        try { pg.frame(); pg.buildDetector() } catch (_: Throwable) { threw = true }
        check("destroy: work after onDestroy is refused quietly", !threw && p.made.get() == 1, p)
    }

    // ── MeasuredBackendActivity: sub-topic switches ("measure" <-> "cache") mixed with quick pause -> resume ──
    run {
        val p = Probe(); val pg = MeasurePage(p)
        pg.onResume()
        repeat(100) { i ->
            pg.selectSub(); pg.selectSub()
            if (i % 3 == 0) { pg.onPause(); pg.selectSub(); pg.onResume() }   // a switch while paused builds nothing
            if (i % 25 == 0) pg.drain()
        }
        pg.onPause(); pg.drain()
        check("measure: no Detector closed twice", p.doubleClose.get() == 0, p)
        check("measure: one task at a time", p.overlap.get() == 0, p)
        check("measure: every Detector closed exactly once", p.made.get() > 0 && p.made.get() == p.closes.get(), p)
        check("measure: nothing left open after the last onPause", pg.det == null)
        // 1 initial + 100×2 switches + 34 resumes; the 34 switches made while paused build nothing
        check("measure: switches while paused build nothing", p.made.get() == 1 + 200 + 34, p)
        pg.onDestroy()
    }

    // ── The test can see the bug: the old per-onResume thread closes the same Detector twice ──
    run {
        val p = Probe(); val pg = OldPage(p)
        pg.onResume(); Thread.sleep(50)
        repeat(10) {
            val old = pg.thread
            pg.onPause(); pg.onResume()
            old?.join(5000); Thread.sleep(60)
        }
        val last = pg.thread; pg.onPause(); last?.join(5000)
        check("old page pattern reproduces the double close (so this test would catch a regression)", p.doubleClose.get() > 0, p)
    }

    println("ActivityLaneModel: $passed passed, $failed failed")
    if (failed > 0) System.exit(1)
}

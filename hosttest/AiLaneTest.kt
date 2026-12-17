// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.sample

import java.io.Closeable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

// Host test (no JUnit): bash hosttest/run.sh. e2e SMP-086: Force simulation = DashboardActivity.restart() = every card's
// stop() then start() back to back. The camera card's Detector must be closed exactly once, never while it is running,
// and never by two threads at once (a second close deleted the XNNPACK delegate twice -> native abort).
private var failed = 0
private var passed = 0
private fun check(name: String, ok: Boolean, got: Any? = null) {
    if (ok) passed++ else { failed++; println("FAIL $name${if (got != null) ": got $got" else ""}") }
}

/** What went wrong across all fake detectors. */
private class Probe {
    val made = AtomicInteger(); val closes = AtomicInteger(); val doubleClose = AtomicInteger()
    val closeWhileRunning = AtomicInteger(); val useAfterClose = AtomicInteger(); val overlap = AtomicInteger()
    val busy = AtomicInteger()   // tasks touching any detector right now (the lane must keep this at <= 1)
    fun enter() { if (busy.incrementAndGet() > 1) overlap.incrementAndGet() }
    fun leave() { busy.decrementAndGet() }
    override fun toString() = "made=$made closes=$closes double=$doubleClose closeWhileRunning=$closeWhileRunning useAfterClose=$useAfterClose overlap=$overlap"
}

/** Stands in for Detector: close() is NOT idempotent on purpose (like deleting a native delegate). */
private class FakeDetector(private val p: Probe, private val closeMs: Long) : Closeable {
    private val closed = AtomicInteger(); private val running = AtomicInteger()
    init { p.made.incrementAndGet() }
    fun detect() {
        if (closed.get() > 0) p.useAfterClose.incrementAndGet()
        running.incrementAndGet(); Thread.sleep(1); running.decrementAndGet()
    }
    override fun close() {
        if (closed.incrementAndGet() > 1) p.doubleClose.incrementAndGet()
        if (running.get() > 0) p.closeWhileRunning.incrementAndGet()
        p.closes.incrementAndGet()
        Thread.sleep(closeMs)   // a real close takes a while; long enough for another thread to read the same field
    }
}

/** The camera card's Detector lifecycle as CameraCard does it now: everything on one [AiLane]. */
private class LaneCard(private val p: Probe, private val closeMs: Long) {
    private val ai = AiLane("ai-test")
    @Volatile private var aiOpen = false
    @Volatile var detector: FakeDetector? = null
    fun start() { aiOpen = true; rebuild() }
    fun rebuild() = ai.post { p.enter(); try { detector?.close(); detector = null; Thread.sleep(3); detector = FakeDetector(p, closeMs) } finally { p.leave() } }
    fun frame() { if (aiOpen) ai.post { p.enter(); try { detector?.detect() } finally { p.leave() } } }
    fun stop() { aiOpen = false; ai.post { p.enter(); try { detector?.close(); detector = null } finally { p.leave() } } }
    fun drain() { val l = CountDownLatch(1); ai.post { l.countDown() }; l.await(10, TimeUnit.SECONDS) }
}

/** Minimal HandlerThread: a queue, quitSafely() = finish what is queued, then end. */
private class OldLooper(name: String) {
    private val q = LinkedBlockingQueue<Runnable>()
    private val stop = Runnable {}
    val t = Thread({ while (true) { val r = q.take(); if (r === stop) break; r.run() } }, name).apply { isDaemon = true; start() }
    fun post(r: Runnable) { q.add(r) }
    fun quitSafely() { q.add(stop) }
}

/** The camera card before the fix: a new thread per start(); stop() queues the close on the old one. */
private class OldCard(private val p: Probe, private val closeMs: Long) {
    private var aiThread: OldLooper? = null
    @Volatile var detector: FakeDetector? = null
    fun start() { aiThread = OldLooper("ai-old"); rebuild() }
    fun rebuild() { aiThread?.post { detector?.close(); detector = null; Thread.sleep(3); detector = FakeDetector(p, closeMs) } }
    fun frame() { aiThread?.post { detector?.detect() } }
    fun stop() { val t = aiThread; t?.let { it.post { detector?.close(); detector = null }; it.quitSafely() }; aiThread = null }
    fun joinAll(t: Thread?) { t?.join(5000) }
    val thread: Thread? get() = aiThread?.t
}

fun main() {
    // ── The fix: Force simulation toggled many times while frames keep coming ──
    run {
        val p = Probe(); val c = LaneCard(p, closeMs = 5)
        c.start(); c.drain()
        repeat(200) { i ->
            repeat(3) { c.frame() }
            c.stop(); c.start()                     // DashboardActivity.restart()
            if (i % 50 == 0) c.drain()
        }
        c.stop(); c.drain()
        check("lane: no Detector closed twice", p.doubleClose.get() == 0, p)
        check("lane: no Detector closed while running", p.closeWhileRunning.get() == 0, p)
        check("lane: no Detector used after close", p.useAfterClose.get() == 0, p)
        check("lane: one task at a time", p.overlap.get() == 0, p)
        check("lane: every Detector closed exactly once (201 made)", p.made.get() == 201 && p.closes.get() == 201, p)
        check("lane: nothing left open after the last stop", c.detector == null)
    }

    // ── Restart right after start, before the first build finished (camera in error state, no frames) ──
    run {
        val p = Probe(); val c = LaneCard(p, closeMs = 20)
        repeat(30) { c.start(); c.stop() }
        c.start(); c.drain()
        check("lane: quick start/stop leaves exactly one live Detector", p.made.get() - p.closes.get() == 1 && c.detector != null, p)
        check("lane: quick start/stop, no double close", p.doubleClose.get() == 0 && p.overlap.get() == 0, p)
        c.stop(); c.drain()
    }

    // ── One thread for every task (a GPU delegate only runs on the thread that made it), in order; shutdown drains ──
    run {
        val lane = AiLane("ai-one")
        val threads = java.util.Collections.synchronizedSet(HashSet<Thread>())
        val order = java.util.Collections.synchronizedList(ArrayList<Int>())
        var l = CountDownLatch(1)
        check("lane: post accepted", lane.post { threads += Thread.currentThread(); l.countDown() })
        l.await(5, TimeUnit.SECONDS)
        check("lane: thread named as given", threads.firstOrNull()?.name == "ai-one", threads.map { it.name })
        Thread.sleep(300)                                    // idle gap (camera stalled): the thread must stay the same
        l = CountDownLatch(1)
        for (i in 0 until 100) lane.post { threads += Thread.currentThread(); order += i; if (i == 99) l.countDown() }
        l.await(10, TimeUnit.SECONDS)
        check("lane: tasks run in the order posted", order == (0 until 100).toList(), order.take(10))
        check("lane: same thread before and after an idle gap", threads.size == 1, threads.map { it.name })
        val closed = CountDownLatch(1)
        lane.post { Thread.sleep(50); closed.countDown() }   // stop() queued the close just before onDestroy
        lane.shutdown()
        check("lane: shutdown still runs what was queued", closed.await(5, TimeUnit.SECONDS))
        check("lane: no new tasks after shutdown", !lane.post { })
    }

    // ── The test can see the bug: the old per-start thread pattern closes the same Detector twice ──
    run {
        val p = Probe(); val c = OldCard(p, closeMs = 30)
        c.start(); Thread.sleep(50)
        repeat(10) {
            val old = c.thread
            c.stop(); c.start()
            c.joinAll(old); Thread.sleep(60)
        }
        val last = c.thread; c.stop(); c.joinAll(last)
        check("old pattern reproduces SMP-086 (double close seen, so this test would catch a regression)", p.doubleClose.get() > 0, p)
    }

    println("AiLane: $passed passed, $failed failed")
    if (failed > 0) System.exit(1)
}

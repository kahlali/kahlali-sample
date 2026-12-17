// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.sample

import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * One queue for a card's AI work (build the Detector, run inference, close the Detector): one task at a time, in the
 * order posted, so a Detector is only ever touched by one thread.
 *
 * Before, every start() made a new HandlerThread and stop() queued "close the Detector" on the old one.
 * The dashboard's restart (Force simulation, camera permission granted) calls stop() and start() back to back, so the
 * old thread's close and the new thread's rebuild picked up the same Detector and both closed it: the XNNPACK delegate
 * was deleted twice and the app aborted natively (e2e SMP-086). It could also close a Detector while it was running.
 *
 * Every task runs on the same thread until [shutdown]: a GPU delegate only works on the thread that created it,
 * so the thread must not change between building the Detector and running it (it never times out when idle).
 * Plain Kotlin, no Android classes: host test hosttest/AiLaneTest.kt.
 */
class AiLane(name: String = "ai") {
    private val ex = ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS, LinkedBlockingQueue()) { r ->
        Thread(r, name).apply { isDaemon = true }
    }

    /** Queue [r] after everything posted before it. false = not queued (the caller cleans up, e.g. recycles the frame). */
    fun post(r: Runnable): Boolean = try { ex.execute(r); true } catch (_: RejectedExecutionException) { false }

    /** No new tasks; the ones already queued (e.g. closing the Detector) still run, then the thread ends. */
    fun shutdown() = ex.shutdown()
}

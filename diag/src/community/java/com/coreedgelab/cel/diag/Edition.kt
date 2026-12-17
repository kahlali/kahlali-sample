// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.diag

/*
 * community 版：Cel／Simulator／診斷頁沒有版本專屬成員，這裡都是空的。
 */

/** Kahlali 的版本專屬成員：community 版沒有。 */
interface PlatformEdition

internal object PlatformEditionImpl : PlatformEdition

/** Simulator 的版本專屬成員：community 版沒有。 */
interface SimulatorEdition

@Suppress("UNUSED_PARAMETER")
internal fun simulatorEdition(crossProcess: Boolean): SimulatorEdition = object : SimulatorEdition {}

/** 診斷頁的版本專屬區塊：community 版沒有。 */
internal object DiagEdition {
    @Suppress("UNUSED_PARAMETER")
    fun buttons(v: CelDiagView): List<android.view.View> = emptyList()
    @Suppress("UNUSED_PARAMETER")
    fun rows(v: CelDiagView): List<DiagRow> = emptyList()
}

// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.sample

import android.app.Activity
import java.util.concurrent.ScheduledExecutorService

/** community 版：沒有版本專屬的格子。 */
@Suppress("UNUSED_PARAMETER")
internal fun ioCards(act: Activity, bg: ScheduledExecutorService): List<DashCard> = emptyList()

/** community 版提供的 AI 後端：全部（GPU → CPU；手動 NNAPI）。 */
@Suppress("UNUSED_PARAMETER")
internal fun editionOffers(b: Detector.Backend): Boolean = true

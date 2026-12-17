// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.sample

import android.app.Activity
import android.app.ActivityManager
import android.app.AlertDialog
import android.app.ApplicationExitInfo
import android.os.SystemClock
import android.util.Log
import android.view.View
import com.coreedgelab.cel.diag.Cel
import com.coreedgelab.cel.diag.Ui
import com.coreedgelab.cel.diag.tr
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ScheduledExecutorService

/**
 * 自癒：故意崩潰／故意卡住（ANR），然後看 app 是怎麼死的、有沒有被拉回來。
 *
 * 在 Kahlali 上把這支設成受管 app：崩潰後 CelShell 自動拉回；ANR 不跳對話框，由 CelShell 代答並重啟。
 * 一般手機上：崩潰後除非 app 自己或管理 app 重開，否則就關著；ANR 會跳系統對話框。
 *
 * 死亡紀錄用的是標準 API（ActivityManager.getHistoricalProcessExitReasons，只看得到自己的）：
 * 任何 Android 上都有，不需要 Kahlali 權限。CelShell 自己的全機殺程序紀錄屬於維運資料，在主控台看（不開放給 app）。
 *
 * 同一張卡放在兩處：首頁「Self-healing／自我修復」主題頁（[com.coreedgelab.cel.sample.app.SelfHealActivity]，左邊程式是這裡的
 * [snippet:crash]／[snippet:anr]），以及展示模式儀表板（[DashboardActivity]）。
 * 「Crash now」的確認框與崩潰只有一份（[confirmCrash]）：「應用程式結束原因」頁的同名鈕也呼叫它（那頁用來示範工作做到一半崩潰、
 * 回來後接續；主控台體驗導覽也指向那顆鈕），不另寫一份。
 */
class SelfHealCard(private val act: Activity, private val bg: ScheduledExecutorService) : DashCard {
    companion object {
        /** 「Crash now」：先問「Run」，按了就崩潰。自我修復頁、儀表板這張卡與「應用程式結束原因」頁共用。 */
        fun confirmCrash(act: Activity, from: String) = confirm(act, tr(R.string.sample_the_app_will_crash_immediately)) { crash(from) }

        internal fun confirm(act: Activity, msg: String, then: () -> Unit) {
            AlertDialog.Builder(act, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle(tr(R.string.sample_are_you_sure)).setMessage(msg)
                .setPositiveButton(tr(R.string.sample_run)) { _, _ -> then() }.setNegativeButton(tr(R.string.sample_cancel), null).show()
        }

        private fun crash(from: String) {
            Log.w(Cel.TAG, "user tapped \"Crash now\" ($from)")
            // [snippet:crash]
            // An uncaught exception ends the process (exit reason CRASH). On Kahlali the platform launches the managed app again, with no crash dialog
            throw IllegalStateException(tr(R.string.sample_intentional_crash_self_healing_demo))
            // [/snippet]
        }
    }

    private val card = Ui.Card(act, tr(R.string.sample_self_healing))
    override val view: View get() = card.root
    private val log = Ui.text(act, "", 12f, Ui.TEXT, mono = true)
    private val hint = Ui.text(act, "", 12f, Ui.DIM)
    private val startedAt = System.currentTimeMillis()

    init {
        card.body.addView(Ui.row(act,
            Ui.button(act, tr(R.string.sample_crash_now)) { confirmCrash(act, "self-healing") },
            Ui.button(act, tr(R.string.sample_hang_anr)) {
                confirm(act, tr(R.string.sample_the_main_thread_will_block_for)) { hang() }
            }))
        card.body.addView(Ui.text(act, tr(R.string.sample_recent_exit_records_this_app_standard), 12f, Ui.DIM, bold = true))
        card.body.addView(log)
        card.body.addView(hint)
    }

    override fun start() {
        bg.execute {
            val present = Cel.platformPresent()
            val rows = exitHistory()
            act.runOnUiThread {
                Ui.setBadge(card.badge, if (present) "Kahlali" else tr(R.string.sample_stock_android), if (present) Ui.OK else Ui.SIM)
                card.status.text = if (present) tr(R.string.sample_celshell_restarts_the_managed_app_after)
                                   else tr(R.string.sample_no_platform_on_this_device)
                log.text = rows.ifEmpty { tr(R.string.sample_no_records_yet) }
                // elapsedRealtime＝核心開機至今；容器共用主機核心，所以容器版顯示的是主機開機時間（字串照實這樣寫）
                val boot = SimpleDateFormat("MM-dd HH:mm:ss", Locale.ROOT).format(Date(System.currentTimeMillis() - SystemClock.elapsedRealtime()))
                val since = SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(Date(startedAt))
                hint.text = tr(R.string.sample_booted_at_app_started_at, boot, since)
            }
        }
    }

    override fun stop() {}

    private fun exitHistory(): String {
        // Why this app ended recently: standard API, newest first, only this app's own records, no permission needed
        val am = act.getSystemService(ActivityManager::class.java)
        val list = try { am.getHistoricalProcessExitReasons(act.packageName, 0, 6) } catch (t: Throwable) { emptyList() }
        val fmt = SimpleDateFormat("MM-dd HH:mm:ss", Locale.ROOT)
        return list.joinToString("\n") { e ->
            "${fmt.format(Date(e.timestamp))}  ${reason(e.reason)}"
        }
    }

    private fun reason(r: Int) = when (r) {
        ApplicationExitInfo.REASON_CRASH -> tr(R.string.sample_crash)
        ApplicationExitInfo.REASON_CRASH_NATIVE -> tr(R.string.sample_native_crash)
        ApplicationExitInfo.REASON_ANR -> "ANR"
        ApplicationExitInfo.REASON_SIGNALED -> tr(R.string.sample_killed_by_signal)
        ApplicationExitInfo.REASON_LOW_MEMORY -> tr(R.string.sample_low_memory)
        ApplicationExitInfo.REASON_USER_REQUESTED -> tr(R.string.sample_stopped_by_user_system)
        ApplicationExitInfo.REASON_EXIT_SELF -> tr(R.string.sample_exited_itself)
        ApplicationExitInfo.REASON_PACKAGE_UPDATED -> tr(R.string.sample_app_updated)
        ApplicationExitInfo.REASON_PERMISSION_CHANGE -> tr(R.string.sample_permission_changed)
        ApplicationExitInfo.REASON_OTHER -> tr(R.string.sample_other)
        else -> "reason=$r"
    }

    private fun hang() {
        Log.w(Cel.TAG, "user tapped \"Hang (ANR)\": main thread sleeps 20 s")
        // [snippet:anr]
        // Block the main thread for 20 s. Android reports an ANR only when input gets no answer, so tap the screen meanwhile;
        // on Kahlali the platform launches the managed app again, with no ANR dialog
        act.window.decorView.post { Thread.sleep(20_000) }
        // [/snippet]
    }
}

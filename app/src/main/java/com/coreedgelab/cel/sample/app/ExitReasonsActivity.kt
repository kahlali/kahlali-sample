// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.sample.app

import android.app.Activity
import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.Configuration
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import com.coreedgelab.cel.diag.Cel
import com.coreedgelab.cel.diag.Ui
import com.coreedgelab.cel.sample.R
import com.coreedgelab.cel.sample.SelfHealCard
import com.coreedgelab.cel.sample.topic.TopicShell
import com.coreedgelab.cel.sample.topic.Topics
import com.coreedgelab.cel.sample.topic.V2
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * 主題「app 結束原因」：讀自己上次為什麼結束（標準 API，任何 Android 都有、不需權限），被殺／當掉後回來從存檔接著做。
 * 平台拉回受管 app 時會在啟動 intent 帶 cel.restart_reason／cel.restart_count；一般 Android 沒有這兩個 extra（照實顯示「沒有」）。
 * 拉回時開的是 app 的啟動 Activity（本 sample 是首頁），首頁 onCreate 呼叫 [onAppLaunch]：記下 extra，工作做到一半就直接回到這頁接續。
 * 左邊程式區是 [snippet:reasons]／[snippet:resume]／[snippet:relaunch] 三段。
 * 「Crash now」跟「Self-healing／自我修復」頁是同一份（[SelfHealCard.confirmCrash]）：這頁留著是為了示範工作做到一半崩潰、回來後接續，
 * 主控台的體驗導覽也指向這顆鈕。ANR 只在自我修復頁。
 */
class ExitReasonsActivity : Activity() {
    companion object {
        private const val PREFS = "exit_reasons_work"
        const val TOTAL = 100

        // Saves go to one background thread, in order. commit() waits for the disk (fsync): under heavy storage IO one save can
        // take 20 s, and on the main thread that is an ANR. apply() does not avoid it either: Android waits on the main thread
        // for pending apply() writes when an Activity stops. Values the app needs right away are kept in memory.
        private val saver = Executors.newSingleThreadExecutor { r -> Thread(r, "exit-reasons-save").apply { isDaemon = true } }
        internal fun save(p: SharedPreferences, block: SharedPreferences.Editor.() -> Unit) {
            saver.execute { val e = p.edit(); e.block(); e.commit() }
        }

        /** 這個行程最近一次啟動帶的 extra（記憶體，立刻可讀；磁碟那份在背景存）。 */
        private class Launch(val reason: String?, val count: Int, val at: Long)
        @Volatile private var lastLaunch: Launch? = null

        /** 首頁（啟動 Activity）onCreate 呼叫：記下平台帶的 extra；工作做到一半（上次沒正常停）就回到這頁接續。回 true＝已轉過來。 */
        fun onAppLaunch(a: Activity, i: Intent): Boolean {
            val p = a.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val l = Launch(i.getStringExtra("cel.restart_reason"), i.getIntExtra("cel.restart_count", -1), System.currentTimeMillis())
            lastLaunch = l
            save(p) { putString("launch_reason", l.reason).putInt("launch_count", l.count).putLong("launch_at", l.at) }
            if (!p.getBoolean("running", false)) return false
            a.startActivity(Intent(a, ExitReasonsActivity::class.java).putExtras(i))
            return true
        }
    }

    private lateinit var shell: TopicShell
    private val prefs by lazy { getSharedPreferences(PREFS, MODE_PRIVATE) }
    private val exits by lazy { Ui.text(this, "", 13f, Ui.TEXT, mono = true) }
    private val launch by lazy { Ui.text(this, "", 13f, Ui.TEXT) }
    private val work by lazy { Ui.text(this, "", 15f, Ui.TEXT, bold = true) }
    private val workNote by lazy { Ui.text(this, "", 13f, Ui.DIM) }
    private val bar by lazy { ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = TOTAL } }
    private val toggle by lazy { V2.outlineButton(this, "", V2.ACCENT) { setRunning(!running) } }
    private val main = Handler(Looper.getMainLooper())
    private var step = 0
    private var running = false
    private var resumed = false

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Cel.init(this)
        window.statusBarColor = V2.BG; window.navigationBarColor = V2.BG
        shell = TopicShell(this, Topics.get(this, "exit_reasons")) { }
        val c = this
        fun title(id: Int) = Ui.text(c, getString(id), 13f, Ui.DIM, bold = true)
        shell.result.addView(ScrollView(this).apply { addView(LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            addView(title(R.string.sample_exit_work_title))
            addView(work); addView(bar, LinearLayout.LayoutParams(-1, Ui.dp(c, 16))); addView(workNote)
            addView(Ui.row(c, toggle,
                V2.outlineButton(c, getString(R.string.sample_crash_now), Ui.BAD) { SelfHealCard.confirmCrash(this@ExitReasonsActivity, "exit reasons topic") },
                V2.outlineButton(c, getString(R.string.sample_exit_kill), Ui.WARN) { SelfHealCard.confirm(this@ExitReasonsActivity, getString(R.string.sample_exit_kill_confirm)) { Process.killProcess(Process.myPid()) } },
            ), LinearLayout.LayoutParams(-1, Ui.dp(c, 48)).apply { topMargin = Ui.dp(c, 12) })
            addView(title(R.string.sample_exit_history_title), LinearLayout.LayoutParams(-1, -2).apply { topMargin = Ui.dp(c, 20) })
            addView(exits)
            addView(title(R.string.sample_exit_launch_title), LinearLayout.LayoutParams(-1, -2).apply { topMargin = Ui.dp(c, 20) })
            addView(launch)
        }) })
        shell.layout()
        shell.selectById(b?.getString("sub"))
        restore()
        showHistory()
        showLaunch()
    }

    override fun onSaveInstanceState(out: Bundle) { super.onSaveInstanceState(out); out.putString("sub", shell.sub.id) }
    override fun onConfigurationChanged(c: Configuration) { super.onConfigurationChanged(c); shell.layout() }
    override fun onResume() { super.onResume(); resumed = true; shell.start(); main.removeCallbacks(tick); if (running) main.postDelayed(tick, 1000) }
    override fun onPause() {
        resumed = false; shell.stop(); main.removeCallbacks(tick)
        if (isFinishing) save(prefs) { putBoolean("running", false) }   // 自己按返回離開＝正常停，下次不自動接續
        super.onPause()
    }

    private fun showHistory() {
        // [snippet:reasons]
        // Why this app ended last time (and earlier): newest first, only its own records; no permission needed
        val am = getSystemService(ActivityManager::class.java)
        val list = am.getHistoricalProcessExitReasons(packageName, 0, 5)
        val fmt = SimpleDateFormat("MM-dd HH:mm:ss", Locale.ROOT)
        exits.text = list.joinToString("\n") { e ->
            "${fmt.format(Date(e.timestamp))}  ${reason(e.reason)}  status=${e.status}" + (e.description?.let { "  $it" } ?: "")
        }.ifEmpty { getString(R.string.sample_no_records_yet) }
        // [/snippet]
    }

    private fun restore() {
        // [snippet:resume]
        // Save after every step (commit on a background thread, never on the main thread); after a kill, a crash or a relaunch, continue from the saved step
        step = prefs.getInt("step", 0)
        val wasRunning = prefs.getBoolean("running", false)   // true = the last run stopped halfway, not normally
        if (wasRunning) setRunning(true)                      // resume instead of starting over
        // [/snippet]
        val at = prefs.getLong("saved_at", 0L)
        workNote.text = when {
            wasRunning -> getString(R.string.sample_exit_resumed, step, time(at))
            at > 0 -> getString(R.string.sample_exit_saved, step, time(at))
            else -> getString(R.string.sample_exit_work_hint)
        }
        render()
    }

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            step = if (step >= TOTAL) 0 else step + 1
            val s = step; val at = System.currentTimeMillis()
            save(prefs) { putInt("step", s).putLong("saved_at", at) }
            render()
            main.postDelayed(this, 1000)
        }
    }

    private fun setRunning(on: Boolean) {
        running = on
        save(prefs) { putBoolean("running", on) }
        main.removeCallbacks(tick); if (on && resumed) main.postDelayed(tick, 1000)
        render()
    }

    private fun render() {
        work.text = getString(R.string.sample_exit_step, step, TOTAL)
        bar.progress = step
        toggle.text = getString(if (running) R.string.sample_exit_pause else R.string.sample_exit_start)
    }

    private fun showLaunch() {
        // [snippet:relaunch]
        // Extra the platform adds when it relaunches a managed app: relaunch = after a crash or kill, start = first start after boot or after becoming managed; standard Android has none (null)
        val why = intent.getStringExtra("cel.restart_reason")
        val count = intent.getIntExtra("cel.restart_count", -1)
        // [/snippet]
        val upSec = (SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime()) / 1000
        // 平台的 intent 送到啟動 Activity（首頁），首頁 onAppLaunch 記下來；這頁通常是之後手動點進來的，自己的 intent 沒有 extra。
        // 所以先看這頁的 intent（被轉過來時有），再看首頁記的那次啟動——兩者只顯示一個，不會一行說沒有、一行又說 relaunch。
        // 先看這個行程記在記憶體的那次（剛存、背景可能還沒寫完），沒有才讀磁碟（上一個行程存的）。
        val l = lastLaunch ?: Launch(prefs.getString("launch_reason", null), prefs.getInt("launch_count", -1), prefs.getLong("launch_at", 0L))
        val last = l.reason
        val at = time(l.at)
        launch.text = when {
            why != null -> getString(R.string.sample_exit_launch_extra, why, count)
            last != null -> getString(R.string.sample_exit_launch_extra_home, last, l.count, at)
            else -> getString(R.string.sample_exit_launch_none, at)
        } + "\n" + getString(R.string.sample_exit_process_up, upSec)
    }

    private fun time(ms: Long) = if (ms <= 0) "–" else SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(Date(ms))

    private fun reason(r: Int) = when (r) {
        ApplicationExitInfo.REASON_CRASH -> getString(R.string.sample_crash)
        ApplicationExitInfo.REASON_CRASH_NATIVE -> getString(R.string.sample_native_crash)
        ApplicationExitInfo.REASON_ANR -> "ANR"
        ApplicationExitInfo.REASON_SIGNALED -> getString(R.string.sample_killed_by_signal)
        ApplicationExitInfo.REASON_LOW_MEMORY -> getString(R.string.sample_low_memory)
        ApplicationExitInfo.REASON_USER_REQUESTED -> getString(R.string.sample_stopped_by_user_system)
        ApplicationExitInfo.REASON_EXIT_SELF -> getString(R.string.sample_exited_itself)
        ApplicationExitInfo.REASON_PACKAGE_UPDATED -> getString(R.string.sample_app_updated)
        ApplicationExitInfo.REASON_PERMISSION_CHANGE -> getString(R.string.sample_permission_changed)
        ApplicationExitInfo.REASON_OTHER -> getString(R.string.sample_other)
        else -> "reason=$r"
    }
}

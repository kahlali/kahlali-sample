// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.sample

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import com.coreedgelab.cel.diag.Cel
import com.coreedgelab.cel.diag.CelDiag
import com.coreedgelab.cel.diag.Ui
import com.coreedgelab.cel.diag.tr
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService

/** 儀表板上的一格。start／stop 跟著 Activity 的 onResume／onPause。 */
interface DashCard {
    val view: View
    fun start()
    fun stop()
    /** 展示模式（am start --ez demo true）：自己動一動，無人操作也看得到效果。 */
    fun demo() {}
    /** Activity 結束（onDestroy）：收掉自己的執行緒。 */
    fun destroy() {}
}

/**
 * 儀表板：一頁多格，每格一個平台能力。整合版才有的主題（topics.json 的 edition: full）從首頁 [MainActivity] 開這裡，
 * 展示模式（`am start -n …/.MainActivity --ez demo true`）也轉到這裡。
 * 偵測不到 Kahlali 服務時整頁自動切到模擬模式（畫面明確標「模擬」），一般手機／模擬器也能完整展示。
 */
class DashboardActivity : Activity() {
    private lateinit var bg: ScheduledExecutorService
    private lateinit var cards: List<DashCard>
    private val modeBadge by lazy { Ui.badge(this) }
    private val modeText by lazy { Ui.text(this, "", 12f, Ui.DIM) }
    private var started = false

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Cel.init(this)
        bg = Executors.newScheduledThreadPool(4)
        window.statusBarColor = Ui.BG
        window.navigationBarColor = Ui.BG

        cards = listOf(
            CameraCard(this),
        ) + ioCards(this, bg) + listOf(           // 版本專屬的格子（src/<edition>/java）
            NetCard(this, bg), LocationCard(this, bg), SelfHealCard(this, bg),
        )

        val sim = Switch(this).apply {
            text = tr(R.string.sample_force_simulation); setTextColor(Ui.DIM); textSize = 12f
            setOnCheckedChangeListener { _, on -> Cel.forceSim = on; restart() }
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(Ui.row(this@DashboardActivity,
                Ui.text(this@DashboardActivity, getString(R.string.sample_app_name), 22f, Ui.TEXT, bold = true), modeBadge))
            addView(modeText)
            addView(Ui.row(this@DashboardActivity, sim, Ui.spacer(this@DashboardActivity),
                Ui.button(this@DashboardActivity, tr(R.string.sample_diagnostics)) { CelDiag.open(this@DashboardActivity) }),
                LinearLayout.LayoutParams(-1, -2).apply { topMargin = Ui.dp(this@DashboardActivity, 4) })
        }

        val cols = when {
            resources.configuration.screenWidthDp >= 1000 -> 3
            resources.configuration.screenWidthDp >= 640 -> 2
            else -> 1
        }
        val grid = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val columns = List(cols) { LinearLayout(this).apply { orientation = LinearLayout.VERTICAL } }
        columns.forEachIndexed { i, c ->
            grid.addView(c, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (i > 0) leftMargin = Ui.dp(this@DashboardActivity, 12)
            })
        }
        cards.forEachIndexed { i, card ->
            columns[i % cols].addView(card.view, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(this@DashboardActivity, 12) })
        }

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = Ui.dp(this@DashboardActivity, 16)
            setPadding(p, p, p, p)
            addView(header, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(this@DashboardActivity, 12) })
            addView(grid, LinearLayout.LayoutParams(-1, -2))
            addView(Ui.text(this@DashboardActivity,
                "${getString(R.string.sample_app_name)} ${packageManager.getPackageInfo(packageName, 0).versionName} · Apache-2.0 OR MIT · " +
                        tr(R.string.sample_object_detection_model_efficientdet_lite), 11f, Ui.DIM))
        }
        setContentView(ScrollView(this).apply {
            setBackgroundColor(Ui.BG); fitsSystemWindows = true
            addView(page)
        })

        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.CAMERA), 1)
    }

    override fun onNewIntent(i: android.content.Intent) { super.onNewIntent(i); setIntent(i) }

    override fun onRequestPermissionsResult(rc: Int, p: Array<out String>, r: IntArray) {
        if (started) restart()
    }

    override fun onResume() {
        super.onResume()
        updateMode()
        cards.forEach { it.start() }
        started = true
        if (intent.getBooleanExtra("demo", false))
            window.decorView.postDelayed({ if (started) cards.forEach { it.demo() } }, 2500)
    }

    override fun onPause() {
        cards.forEach { it.stop() }
        started = false
        super.onPause()
    }

    override fun onDestroy() {
        cards.forEach { it.destroy() }
        bg.shutdownNow()
        super.onDestroy()
    }

    private fun restart() {
        cards.forEach { it.stop() }
        updateMode()
        cards.forEach { it.start() }
    }

    private fun updateMode() {
        bg.execute {
            val present = Cel.platformPresent()
            val ver = Cel.platformVersion()
            runOnUiThread {
                when {
                    Cel.forceSim -> { Ui.setBadge(modeBadge, Cel.Source.SIM.label, Ui.SIM); modeText.text = tr(R.string.sample_simulation_forced_every_card_uses_simula) }
                    present -> { Ui.setBadge(modeBadge, "Kahlali", Ui.OK); modeText.text = tr(R.string.sample_connected_to_platform_services, ver) }
                    else -> { Ui.setBadge(modeBadge, Cel.Source.SIM.label, Ui.SIM); modeText.text = tr(R.string.sample_services_not_found_running_in) }
                }
            }
        }
    }
}

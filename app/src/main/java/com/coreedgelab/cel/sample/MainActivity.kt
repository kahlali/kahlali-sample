// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.sample

import android.app.Activity
import android.content.Intent
import android.content.res.Configuration
import android.hardware.camera2.CameraManager
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.coreedgelab.cel.diag.Cel
import com.coreedgelab.cel.diag.CelDiag
import com.coreedgelab.cel.diag.Ui
import com.coreedgelab.cel.sample.ai.DetectActivity
import com.coreedgelab.cel.sample.ai.MeasuredBackendActivity
import com.coreedgelab.cel.sample.app.ExitReasonsActivity
import com.coreedgelab.cel.sample.app.SelfHealActivity
import com.coreedgelab.cel.sample.diag.EmbedActivity
import com.coreedgelab.cel.sample.topic.Topic
import com.coreedgelab.cel.sample.topic.TopicIcon
import com.coreedgelab.cel.sample.topic.Topics
import com.coreedgelab.cel.sample.topic.V2
import com.coreedgelab.cel.sample.topic.SubtopicActivity

/**
 * Kahlali SDK Samples 首頁：一列＝一個主題（topics.json 產生），點進去是「左程式、右結果」的主題頁。
 * 燈號＝本機實跑狀態（●實機／○模擬／–不支援）。
 * 展示模式（`am start -n …/.MainActivity --ez demo true`，展場用）開儀表板（[DashboardActivity]）；
 * 自癒示範（崩潰／ANR）不必靠它：首頁「Self-healing／自我修復」列開 [SelfHealActivity]（同一張 [SelfHealCard]）。
 */
class MainActivity : Activity() {
    private val list by lazy { LinearLayout(this).apply { orientation = LinearLayout.VERTICAL } }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Cel.init(this)
        if (forwardDemo(intent)) return
        window.statusBarColor = V2.BG; window.navigationBarColor = V2.BG
        render()
        ExitReasonsActivity.onAppLaunch(this, intent)   // 平台拉回時帶的 cel.restart_reason；工作做到一半就回到「app 結束原因」接續
    }

    override fun onNewIntent(i: Intent) { super.onNewIntent(i); setIntent(i); forwardDemo(i) }

    override fun onConfigurationChanged(c: Configuration) { super.onConfigurationChanged(c); render() }

    override fun onResume() { super.onResume(); refreshLamps() }

    private fun forwardDemo(i: Intent): Boolean {
        if (!i.getBooleanExtra("demo", false)) return false
        startActivity(Intent(this, DashboardActivity::class.java).putExtras(i))
        finish(); return true
    }

    private val lamps = HashMap<String, Pair<V2.LampView, TextView>>()

    private fun render() {
        val wide = resources.configuration.screenWidthDp >= 840
        lamps.clear(); list.removeAllViews()
        val sdkLine = getString(R.string.sample_home_sub, 1)
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(V2.BG); fitsSystemWindows = true }
        page.addView(V2.topBar(this, getString(R.string.sample_app_name), sdkLine, onBack = null))
        page.addView(V2.divider(this), LinearLayout.LayoutParams(-1, 1))
        val legend = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.dp(this@MainActivity, 28), Ui.dp(this@MainActivity, 10), Ui.dp(this@MainActivity, 28), Ui.dp(this@MainActivity, 4))
            for (l in V2.Lamp.entries) addView(V2.lampRow(this@MainActivity, l, V2.lampLabel(this@MainActivity, l), 12f),
                LinearLayout.LayoutParams(-2, -2).apply { rightMargin = Ui.dp(this@MainActivity, 28) })
            addView(Ui.spacer(this@MainActivity))
            if (wide) addView(Ui.text(this@MainActivity, getString(R.string.sample_home_hint), 12f, Ui.DIM))
        }
        page.addView(legend)
        for (t in Topics.all(this)) list.addView(row(t, wide), LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(this@MainActivity, 6) })
        list.setPadding(Ui.dp(this, 20), Ui.dp(this, 8), Ui.dp(this, 20), Ui.dp(this, 16))
        (list.parent as? android.view.ViewGroup)?.removeView(list)
        page.addView(ScrollView(this).apply { addView(list) }, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(page)
        refreshLamps()
    }

    private fun row(t: Topic, wide: Boolean): View {
        val locked = t.status == "locked"
        val name = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(Ui.text(this@MainActivity, t.title(this@MainActivity), 18f, if (locked) 0xFF5B6B7D.toInt() else Ui.TEXT, bold = true))
            if (!wide) addView(Ui.text(this@MainActivity, t.summary(this@MainActivity), 13f, Ui.DIM).apply { setPadding(0, Ui.dp(this@MainActivity, 4), 0, 0) })
            // 分類小標（topics.json 的 kind）：窄螢幕放在摘要下面一排
            if (!wide) addView(V2.kindTags(this@MainActivity, t.kind, vertical = false), LinearLayout.LayoutParams(-2, -2).apply { topMargin = Ui.dp(this@MainActivity, 6) })
        }
        val r = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.dp(this@MainActivity, 20), Ui.dp(this@MainActivity, 6), Ui.dp(this@MainActivity, 16), Ui.dp(this@MainActivity, 6))
            minimumHeight = Ui.dp(this@MainActivity, 64)
            background = if (locked) V2.dashed(this@MainActivity) else Ui.rounded(V2.ROW, Ui.dp(this@MainActivity, 10).toFloat(), 1, V2.LINE)
            addView(TopicIcon(this@MainActivity, t.icon, dim = locked), LinearLayout.LayoutParams(Ui.dp(this@MainActivity, 42), Ui.dp(this@MainActivity, 42)))
            addView(name, LinearLayout.LayoutParams(if (wide) Ui.dp(this@MainActivity, 290) else 0, -2, if (wide) 0f else 1f).apply { leftMargin = Ui.dp(this@MainActivity, 18) })
            if (wide) addView(Ui.text(this@MainActivity, t.summary(this@MainActivity), 14f, if (locked) 0xFF5B6B7D.toInt() else 0xFFB5C0CB.toInt()).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END },
                LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = Ui.dp(this@MainActivity, 12) })
            // 分類小標（標準 Android／Kahlali 加值）：寬螢幕在摘要右邊一欄，mixed 兩個上下疊
            if (wide) addView(V2.kindTags(this@MainActivity, t.kind, vertical = true),
                LinearLayout.LayoutParams(-2, -2).apply { leftMargin = Ui.dp(this@MainActivity, 12); rightMargin = Ui.dp(this@MainActivity, 16) })
            if (!locked) {
                val lv = V2.LampView(this@MainActivity); val lt = Ui.text(this@MainActivity, "", 13f, Ui.TEXT).apply { maxLines = 1 }
                lamps[t.id] = lv to lt
                addView(LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                    addView(lv, LinearLayout.LayoutParams(Ui.dp(this@MainActivity, 16), Ui.dp(this@MainActivity, 16)))
                    addView(lt, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = Ui.dp(this@MainActivity, 6) })
                }, LinearLayout.LayoutParams(Ui.dp(this@MainActivity, if (wide) 130 else 104), -2))
                addView(Ui.text(this@MainActivity, "›", 22f, Ui.DIM))
                isClickable = true; setOnClickListener { open(t) }
            }
        }
        return r
    }

    /** ready＝主題頁；legacy＝整合版才有的主題（edition: full），開儀表板；locked 不能點（社群版的鎖頭列）。 */
    private fun open(t: Topic) {
        when {
            t.status == "ready" && t.id == "self_heal" -> startActivity(Intent(this, SelfHealActivity::class.java))
            t.status == "ready" && t.id == "camera_ai" -> startActivity(Intent(this, DetectActivity::class.java))
            t.status == "ready" && t.id == "accel" -> startActivity(Intent(this, MeasuredBackendActivity::class.java))
            t.status == "ready" && t.id == "exit_reasons" -> startActivity(Intent(this, ExitReasonsActivity::class.java))
            t.status == "ready" && t.id == "diag" -> startActivity(Intent(this, EmbedActivity::class.java))
            t.status == "ready" -> SubtopicActivity.open(this, t, null)   // 一個子主題一個 Activity（類別由 topics.json 的 file 推出）
            t.status == "legacy" && t.id == "diag" -> CelDiag.open(this)
            t.status == "legacy" -> startActivity(Intent(this, DashboardActivity::class.java))
        }
    }

    /** 每列的燈：相機＝有沒有相機；平台＝Kahlali 服務在不在；本機＝標準 API／本機運算，一律實機；
     *  stock＝有 Kahlali 才是實機，沒有就跟主題頁卡片同一個字「一般 Android」（自我修復：手機上沒有東西在監督）。 */
    private fun refreshLamps() {
        val topics = Topics.all(this)
        Thread {
            val present = Cel.platformPresent()
            val cams = try { getSystemService(CameraManager::class.java).cameraIdList.size } catch (e: Exception) { 0 }
            val states = topics.associate { t ->
                t.id to when (t.lamp) {
                    "camera" -> if (cams > 0) V2.Lamp.REAL to getString(R.string.sample_lamp_real) else V2.Lamp.NA to getString(R.string.sample_lamp_no_camera)
                    "platform" -> if (present) V2.Lamp.REAL to getString(R.string.sample_lamp_real) else V2.Lamp.SIM to getString(R.string.sample_lamp_sim)
                    "stock" -> if (present) V2.Lamp.REAL to getString(R.string.sample_lamp_real) else V2.Lamp.SIM to getString(R.string.sample_stock_android)
                    else -> V2.Lamp.REAL to getString(R.string.sample_lamp_real)
                }
            }
            runOnUiThread { for ((id, s) in states) lamps[id]?.let { (lv, lt) -> lv.lamp = s.first; lt.text = s.second } }
        }.start()
    }
}

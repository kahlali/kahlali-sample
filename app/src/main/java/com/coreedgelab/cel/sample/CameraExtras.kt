// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.sample

import android.app.Activity
import android.content.Context
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.Log
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import com.coreedgelab.cel.diag.Cel
import com.coreedgelab.cel.diag.Ui
import com.coreedgelab.cel.diag.tr

/*
 * 相機格的兩個小功能：手電筒、偵測到指定類別就震動。都只用標準 Android API，手機上也能用；
 * 裝置沒有那個硬體（沒閃光燈、沒震動器，例如 emulator、容器）時整列隱藏，不顯示「不支援」。
 */

/**
 * 一列設定：控制項＋「?」。點「?」在下面展開／收起說明（跟主控台的「?」同一個慣例：說明就地展開，不跳頁）。
 * 回傳整列（含說明），呼叫端控制 visibility。
 */
internal fun helpRow(act: Activity, control: View, label: String, help: String): LinearLayout {
    val helpText = Ui.text(act, help, 12f, Ui.DIM).apply { visibility = View.GONE }
    val q = TextView(act).apply {
        text = "?"; textSize = 12f; setTextColor(Ui.TEXT); gravity = Gravity.CENTER
        background = Ui.rounded(Ui.LINE, Ui.dp(act, 11).toFloat())
        contentDescription = tr(R.string.sample_help_for, label)
        setOnClickListener { helpText.visibility = if (helpText.visibility == View.VISIBLE) View.GONE else View.VISIBLE }
    }
    val row = LinearLayout(act).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        addView(control, LinearLayout.LayoutParams(0, -2, 1f))
        addView(q, LinearLayout.LayoutParams(Ui.dp(act, 22), Ui.dp(act, 22)).apply { leftMargin = Ui.dp(act, 8) })
    }
    return LinearLayout(act).apply {
        orientation = LinearLayout.VERTICAL
        addView(row); addView(helpText)
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = Ui.dp(act, 6) }
    }
}

internal fun uiSwitch(act: Activity, label: String) = Switch(act).apply { text = label; setTextColor(Ui.TEXT); textSize = 13f }

/**
 * 偵測到指定類別就震動一下（有冷卻時間，不會一直震）。設定存在 SharedPreferences。
 * 沒有震動器（[available]=false）時呼叫端把設定列藏起來，[onDetections] 也什麼都不做。
 */
internal class DetectBuzz(private val act: Activity) {
    private val prefs = act.getSharedPreferences("camera_buzz", Context.MODE_PRIVATE)
    private val vib: Vibrator = act.getSystemService(VibratorManager::class.java).defaultVibrator
    val available: Boolean = vib.hasVibrator()

    @Volatile private var enabled = prefs.getBoolean(K_ON, false)
    @Volatile private var classes = parse(prefs.getString(K_CLASSES, DEFAULT_CLASSES)!!)
    @Volatile private var cooldownMs = prefs.getInt(K_COOLDOWN, DEFAULT_COOLDOWN_S) * 1000L
    @Volatile private var lastAt = 0L

    /** 設定 UI（開關＋類別＋冷卻），各自有「?」。 */
    val view: LinearLayout = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL }

    init {
        val sw = uiSwitch(act, tr(R.string.sample_buzz_on_detection)).apply { isChecked = enabled }
        val classesEdit = edit(act, prefs.getString(K_CLASSES, DEFAULT_CLASSES)!!, InputType.TYPE_CLASS_TEXT) {
            classes = parse(it); prefs.edit().putString(K_CLASSES, it).apply()
        }
        val coolEdit = edit(act, (cooldownMs / 1000).toString(), InputType.TYPE_CLASS_NUMBER) {
            val s = it.toIntOrNull()?.coerceIn(0, 600) ?: DEFAULT_COOLDOWN_S
            cooldownMs = s * 1000L; prefs.edit().putInt(K_COOLDOWN, s).apply()
        }
        val details = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            addView(helpRow(act, labeled(act, tr(R.string.sample_buzz_classes), classesEdit),
                tr(R.string.sample_buzz_classes), tr(R.string.sample_buzz_classes_help)))
            addView(helpRow(act, labeled(act, tr(R.string.sample_buzz_cooldown_s), coolEdit),
                tr(R.string.sample_buzz_cooldown_s), tr(R.string.sample_buzz_cooldown_help)))
            visibility = if (enabled) View.VISIBLE else View.GONE
        }
        sw.setOnCheckedChangeListener { _, on ->
            enabled = on; prefs.edit().putBoolean(K_ON, on).apply()
            details.visibility = if (on) View.VISIBLE else View.GONE
        }
        view.addView(helpRow(act, sw, tr(R.string.sample_buzz_on_detection), tr(R.string.sample_buzz_on_detection_help)))
        view.addView(details)
        view.visibility = if (available) View.VISIBLE else View.GONE
    }

    /** AI 執行緒：這一幀的偵測結果（已過信心門檻）。命中指定類別且過了冷卻就震一下。 */
    fun onDetections(labels: List<String>) {
        if (!available || !enabled || classes.isEmpty()) return
        val hit = labels.firstOrNull { it.lowercase() in classes } ?: return
        val now = SystemClock.elapsedRealtime()
        if (now - lastAt < cooldownMs) return
        lastAt = now
        Log.i(Cel.TAG, "detected $hit → vibrate (cooldown ${cooldownMs / 1000} s)")
        vib.vibrate(VibrationEffect.createOneShot(150, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    private companion object {
        const val K_ON = "on"; const val K_CLASSES = "classes"; const val K_COOLDOWN = "cooldown_s"
        const val DEFAULT_CLASSES = "person"
        const val DEFAULT_COOLDOWN_S = 3
        fun parse(s: String) = s.split(',', '，').map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()

        fun edit(act: Activity, value: String, type: Int, onChange: (String) -> Unit) = EditText(act).apply {
            setText(value); inputType = type; setSingleLine(); textSize = 13f
            setTextColor(Ui.TEXT); setHintTextColor(Ui.DIM)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, n: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, n: Int) {}
                override fun afterTextChanged(s: Editable?) { onChange(s?.toString().orEmpty()) }
            })
        }

        fun labeled(act: Activity, label: String, v: View) = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(Ui.text(act, label, 13f, Ui.TEXT), LinearLayout.LayoutParams(Ui.dp(act, 120), -2))
            addView(v, LinearLayout.LayoutParams(0, -2, 1f))
        }
    }
}

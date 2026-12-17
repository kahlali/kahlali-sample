// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.sample.topic

import android.content.Context
import org.json.JSONObject

/**
 * 主題清單（build 時由 topics.json 產生 assets/topics/topics.json＋字串資源 topic_<id>_title 等，見 app/build.gradle genTopics）。
 * 首頁與 SAMPLES.md 是同一份資料；這裡只讀，不寫死任何主題。
 */
class Topic(val id: String, val icon: String, val status: String, val lamp: String, val kind: String, val subtopics: List<Sub>) {
    /** [kind]：standard＝標準 Android 就做得到、kahlali＝要 Kahlali 平台才有、mixed＝標準 API＋Kahlali 加值（子主題沒寫就跟主題）。 */
    class Sub(val id: String, val file: String, val snippet: String, val minSdk: String, val kind: String)
    fun title(c: Context) = str(c, "topic_${id}_title")
    fun summary(c: Context) = str(c, "topic_${id}_summary")
    /** 主題頁頂端說明：標準 Android 做得到的部分（kind＝standard／mixed）。 */
    fun basisStandard(c: Context) = strOrNull(c, "topic_${id}_basis_standard")
    /** 主題頁頂端說明：Kahlali 多做的部分（kind＝kahlali／mixed）。 */
    fun basisLali(c: Context) = strOrNull(c, "topic_${id}_basis_lali")
    fun subTitle(c: Context, sub: String) = str(c, "topic_${id}_${sub}_title")
    /** 「?」裡的 API 說明（中英，topics.json 的 api 欄位）。 */
    fun subApi(c: Context, sub: String) = str(c, "topic_${id}_${sub}_api")
}

object Topics {
    @Volatile private var cache: List<Topic>? = null

    fun all(c: Context): List<Topic> = cache ?: load(c).also { cache = it }

    fun get(c: Context, id: String): Topic = all(c).first { it.id == id }

    private fun load(c: Context): List<Topic> {
        val root = JSONObject(c.assets.open("topics/topics.json").bufferedReader().use { it.readText() })
        val arr = root.getJSONArray("topics")
        return (0 until arr.length()).map { i ->
            val t = arr.getJSONObject(i)
            val subs = t.getJSONArray("subtopics")
            Topic(t.getString("id"), t.getString("icon"), t.getString("status"), t.getString("lamp"), t.getString("kind"),
                (0 until subs.length()).map { j -> subs.getJSONObject(j).let {
                    Topic.Sub(it.getString("id"), it.getString("file"), it.getString("snippet"), it.getString("minSdk"), it.getString("kind"))
                } })
        }
    }
}

/** 產生的字串資源用名稱查（topics.json 改了不用改程式）。 */
internal fun str(c: Context, name: String): String {
    val id = c.resources.getIdentifier(name, "string", c.packageName)
    return if (id != 0) c.getString(id) else name
}

internal fun strOrNull(c: Context, name: String): String? {
    val id = c.resources.getIdentifier(name, "string", c.packageName)
    return if (id != 0) c.getString(id) else null
}

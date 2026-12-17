// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
//
// topics.json → 首頁資料（assets/topics.json）、主題字串（values／values-zh-rTW）、SAMPLES.md、
// 已上色的程式片段（assets/code/<snippet>.json）。純 Groovy、不依賴 Gradle API：
// app/build.gradle 用 GroovyClassLoader 載入；主機端測試（hosttest/TopicsGenTest.groovy）載入同一份。
// 不引入第三方高亮函式庫：Kotlin 的上色在這裡用一個小 tokenizer 做完，app 只照 kind 套顏色。
import groovy.json.JsonOutput
import groovy.json.JsonSlurper

class TopicsGen {
    static final Set<String> STATUS = ['ready', 'legacy', 'locked'] as Set
    static final Set<String> ICONS = ['camera', 'chip', 'wifi', 'pin', 'restart', 'check', 'pulse', 'lock', 'heal'] as Set
    /** 首頁燈：camera＝有沒有相機；platform＝Kahlali 服務在不在（沒有＝模擬）；local＝標準 API，一律實機；
     *  stock＝有 Kahlali 才是實機，沒有＝「一般 Android」（照樣真的跑，但這頁要示範的 Kahlali 行為不在，例：自我修復）；none＝不顯示。 */
    static final Set<String> LAMPS = ['camera', 'platform', 'local', 'stock', 'none'] as Set
    /** standard＝標準 Android 就做得到（Kahlali 只示範寫法）；kahlali＝要 Kahlali 平台才有；mixed＝標準 API＋Kahlali 加值。 */
    static final List<String> KINDS = ['standard', 'mixed', 'lali']
    /** 每種 kind 要寫哪幾段說明（basis_standard／basis_lali）：standard 只寫標準、kahlali 只寫 Kahlali、mixed 兩段都寫。 */
    static final Map<String, List<String>> BASIS = [standard: ['standard'], lali: ['lali'], mixed: ['standard', 'lali']]
    static final List<String> LANGS = ['en', 'zh-TW']
    static final String ID = /[a-z][a-z0-9_]*/

    static Map parse(String text) { (Map) new JsonSlurper().parseText(text) }

    /** 子主題實際的分類：自己有寫 kind 就用自己的，沒寫跟主題。 */
    static String subKind(Map t, Map s) { (s.kind ?: t.kind) as String }

    /** 檢查結構；回錯誤清單（空＝OK）。fileExists／readLines 給「檔案與片段存在」的檢查用（null＝不檢查）。 */
    static List<String> validate(Map spec, Closure<List<String>> readLines = null) {
        def errs = []
        if (!(spec.topics instanceof List) || spec.topics.isEmpty()) return ['topics 必須是非空陣列']
        def seen = [] as Set
        spec.topics.eachWithIndex { t, i ->
            def where = "topics[$i]${t.id ? '（' + t.id + '）' : ''}"
            if (!(t.id instanceof String) || !(t.id ==~ ID)) errs << "$where：id 必須符合 $ID"
            else if (!seen.add(t.id)) errs << "$where：id 重複"
            if (!(t.status in STATUS)) errs << "$where：status 只能是 ${STATUS.sort()}"
            if (!(t.icon in ICONS)) errs << "$where：icon 只能是 ${ICONS.sort()}"
            if (!(t.lamp in LAMPS)) errs << "$where：lamp 只能是 ${LAMPS.sort()}"
            ['title', 'summary'].each { k -> LANGS.each { l -> if (!(t[k] instanceof Map) || !t[k][l]) errs << "$where：缺 ${k}.${l}" } }
            if (!(t.kind in KINDS)) errs << "$where：kind 只能是 $KINDS（標準 Android／Kahlali 加值的分類，必填）"
            else ['standard', 'lali'].each { b ->
                def want = b in BASIS[t.kind]
                if (want) LANGS.each { l -> if (!(t["basis_$b"] instanceof Map) || !t["basis_$b"][l]) errs << "$where：kind=${t.kind} 要寫 basis_${b}.${l}" }
                else if (t["basis_$b"] != null) errs << "$where：kind=${t.kind} 不寫 basis_$b（${b == 'lali' ? '標準 Android 就做得到的主題不寫 Kahlali 加值' : '要 Kahlali 才有的主題把原因寫在 basis_lali'}）"
            }
            def subs = t.subtopics ?: []
            if (t.status == 'ready' && subs.isEmpty()) errs << "$where：ready 主題至少要一個子主題"
            def subSeen = [] as Set
            subs.eachWithIndex { s, j ->
                def w = "${where}.subtopics[$j]${s.id ? '（' + s.id + '）' : ''}"
                if (!(s.id instanceof String) || !(s.id ==~ ID)) errs << "$w：id 必須符合 $ID"
                else if (!subSeen.add(s.id)) errs << "$w：id 重複"
                LANGS.each { l -> if (!(s.title instanceof Map) || !s.title[l]) errs << "$w：缺 title.$l" }
                ['file', 'snippet', 'minSdk'].each { k -> if (!(s[k] instanceof String) || !s[k]) errs << "$w：缺 $k" }
                LANGS.each { l -> if (!(s.api instanceof Map) || !s.api[l]) errs << "$w：缺 api.$l（API 說明要中英兩種）" }
                if (s.kind != null) {
                    if (!(s.kind in KINDS)) errs << "$w：kind 只能是 $KINDS"
                    else if (t.kind != 'mixed') errs << "$w：只有 kind=mixed 的主題底下，子主題才能另寫 kind"
                }
                if (readLines != null && s.file instanceof String && s.snippet instanceof String) {
                    def lines = readLines(s.file)
                    if (lines == null) errs << "$w：找不到檔案 ${s.file}"
                    else try { extract(lines, s.snippet) } catch (IllegalArgumentException e) { errs << "$w：${e.message}" }
                }
            }
        }
        errs
    }

    /**
     * 從原始檔切出 `// [snippet:名稱]` … `// [/snippet]`（標記要獨佔一行註解）。回 [start, end, lines]：start／end＝兩個標記行的行號（1 起算），
     * lines＝[[行號, 文字, 是否標記行]]（含兩個標記行；文字去掉共同縮排）。
     */
    static Map extract(List<String> src, String name) {
        int start = -1, end = -1
        src.eachWithIndex { line, i ->
            def m = line =~ /^\s*(?:\/\/|#)\s*\[snippet:([a-z0-9_-]+)\]/   // 只認整行註解的標記（說明文字裡提到不算）
            if (m.find() && m.group(1) == name) {
                if (start >= 0) throw new IllegalArgumentException("[snippet:$name] 出現兩次")
                start = i
            } else if (start >= 0 && end < 0 && line ==~ /^\s*(?:\/\/|#)\s*\[\/snippet\].*/) end = i
        }
        if (start < 0) throw new IllegalArgumentException("找不到 [snippet:$name]")
        if (end < 0) throw new IllegalArgumentException("[snippet:$name] 沒有對應的 [/snippet]")
        if (end == start + 1) throw new IllegalArgumentException("[snippet:$name] 是空的")
        def body = src.subList(start + 1, end)
        int ind = body.findAll { it.trim() }.collect { (it =~ /^\s*/)[0].length() }.min() ?: 0
        def strip = { String s -> s.length() >= ind && s.substring(0, ind).trim().isEmpty() ? s.substring(ind) : s.trim() }
        def lines = (start..end).collect { i -> [i + 1, strip(src[i]).replaceAll(/\s+$/, ''), i == start || i == end] }
        [start: start + 1, end: end + 1, lines: lines]
    }

    static final Set<String> KOTLIN_KW = ('package import class interface object fun val var if else when for while do return ' +
        'try catch finally throw in is as null true false this super private internal public protected override ' +
        'open abstract data enum companion inner lateinit const by get set init typealias break continue suspend inline').split(' ') as Set

    /**
     * 一行 Kotlin → [[kind, 文字]]。kind：k 關鍵字、s 字串、c 註解、n 數字、t 型別（大寫開頭）、f 呼叫（後面接「(」或「{」的名稱）、
     * a 標註（@Xxx）、p 其他。只求片段好讀，不是完整的 Kotlin lexer（多行字串、巢狀模板不處理）。拼回去一定等於原文。
     */
    static List<List<String>> tokenizeKotlin(String line) {
        def out = []
        def add = { String k, String s -> if (!s) return; if (out && out[-1][0] == k) out[-1][1] += s else out << [k, s] }
        int i = 0, n = line.length()
        while (i < n) {
            char c = line.charAt(i)
            if (line.startsWith('//', i)) { add('c', line.substring(i)); break }
            if (c == '"' as char || c == '\'' as char) {
                int j = i + 1
                while (j < n && line.charAt(j) != c) { if (line.charAt(j) == '\\' as char) j++; j++ }
                j = Math.min(j + 1, n); add('s', line.substring(i, j)); i = j; continue
            }
            if (Character.isDigit(c)) {
                int j = i; while (j < n && (Character.isLetterOrDigit(line.charAt(j)) || line.charAt(j) == '.' as char || line.charAt(j) == '_' as char)) j++
                add('n', line.substring(i, j)); i = j; continue
            }
            if (c == '@' as char || Character.isJavaIdentifierStart(c)) {
                int j = i + 1; while (j < n && Character.isJavaIdentifierPart(line.charAt(j))) j++
                def w = line.substring(i, j)
                int k = j; while (k < n && line.charAt(k) == ' ' as char) k++
                def next = k < n ? line.charAt(k) : (char) 0
                def kind = c == '@' as char ? 'a' : w in KOTLIN_KW ? 'k' : Character.isUpperCase(c) ? 't' :
                    (next == '(' as char || (next == '{' as char && k == j + 1)) ? 'f' : 'p'
                add(kind, w); i = j; continue
            }
            add('p', String.valueOf(c)); i++
        }
        out
    }

    /** 一個片段的資產（JSON）：file、start、end、lines[{n, m(標記行), t[[kind,text]]}]。 */
    static String codeAsset(String file, Map ex) {
        JsonOutput.toJson([file: file, start: ex.start, end: ex.end,
            lines: ex.lines.collect { l -> [n: l[0], m: l[2] ? 1 : 0, t: tokenizeKotlin(l[1])] }])
    }

    /** 首頁用的精簡資料（字串改由資源提供；這份只留結構）。 */
    static String homeAsset(Map spec) {
        JsonOutput.prettyPrint(JsonOutput.toJson([sdk: spec.sdk, topics: spec.topics.collect { t ->
            [id: t.id, icon: t.icon, status: t.status, lamp: t.lamp, edition: t.edition ?: 'all', kind: t.kind,
             subtopics: (t.subtopics ?: []).collect { s -> [id: s.id, file: s.file, snippet: s.snippet, minSdk: s.minSdk, kind: subKind(t, s)] }]
        }]))
    }

    static String xmlEsc(String raw) {
        def s = raw.replace('&', '&amp;').replace('<', '&lt;').replace('>', '&gt;').replace('\\', '\\\\')
         .replace('\'', '\\\'').replace('"', '\\"')
        (s.startsWith('@') || s.startsWith('?')) ? '\\' + s : s   // 開頭的 @／? 會被當成資源參照
    }

    /** 主題字串資源：lang → strings.xml 內容。名稱 topic_<id>_title／_summary／_basis_standard／_basis_lali、topic_<id>_<sub>_title／_api。 */
    static Map<String, String> stringsXml(Map spec) {
        LANGS.collectEntries { l ->
            def sb = new StringBuilder('<?xml version="1.0" encoding="utf-8"?>\n<!-- 由 topics.json 產生（:app:genTopics），不要手改 -->\n<resources>\n')
            spec.topics.each { t ->
                sb << "    <string name=\"topic_${t.id}_title\">${xmlEsc(t.title[l])}</string>\n"
                sb << "    <string name=\"topic_${t.id}_summary\">${xmlEsc(t.summary[l])}</string>\n"
                ['standard', 'lali'].each { b -> if (t["basis_$b"] instanceof Map) sb << "    <string name=\"topic_${t.id}_basis_${b}\">${xmlEsc(t["basis_$b"][l])}</string>\n" }
                (t.subtopics ?: []).each { s ->
                    sb << "    <string name=\"topic_${t.id}_${s.id}_title\">${xmlEsc(s.title[l])}</string>\n"
                    sb << "    <string name=\"topic_${t.id}_${s.id}_api\">${xmlEsc(s.api[l])}</string>\n"
                }
            }
            sb << '</resources>\n'
            [(l == 'en' ? 'values' : 'values-zh-rTW'): sb.toString()]
        }
    }

    static final Map<String, String> STATUS_MD = [
        ready: 'ready ／ 完成', legacy: 'integrated version ／ 整合版', locked: 'integrated version ／ 整合版']

    static final Map<String, String> KIND_MD = [
        standard: 'Standard Android ／ 標準 Android', mixed: 'Standard Android + Kahlali extras ／ 標準 Android＋Kahlali 加值', lali: 'Kahlali extras ／ Kahlali 加值']

    static String mdCell(String s) { s.replace('|', '\\|') }

    /** SAMPLES.md 全文（只由 topics.json 決定；與版本無關）。 */
    static String samplesMd(Map spec) {
        def sb = new StringBuilder()
        sb << '<!-- Generated from topics.json by ./gradlew :app:updateSamplesMd — do not edit by hand. 由 topics.json 產生，不要手改。 -->\n'
        sb << "# Kahlali SDK Samples — topics ／ 主題（SDK v${spec.sdk}）\n\n"
        sb << 'One row per topic on the home screen; each topic page shows the code (left) and the live result (right).\n'
        sb << '首頁一列＝一個主題；主題頁左邊是程式、右邊是本機實跑結果。\n\n'
        sb << '| # | Topic ／ 主題 | Status ／ 狀態 | Sub-topic ／ 子主題 | Basis ／ 分類 | File ／ 檔案 | Snippet | API | Min SDK |\n'
        sb << '|---|---|---|---|---|---|---|---|---|\n'
        spec.topics.eachWithIndex { t, i ->
            def name = "${mdCell(t.title.en)} ／ ${mdCell(t.title['zh-TW'])}"
            def subs = t.subtopics ?: []
            if (subs.isEmpty()) sb << "| ${i + 1} | $name | ${STATUS_MD[t.status]} | – | ${KIND_MD[t.kind]} | – | – | – | – |\n"
            subs.eachWithIndex { s, j ->
                sb << "| ${j == 0 ? i + 1 : ''} | ${j == 0 ? name : ''} | ${j == 0 ? STATUS_MD[t.status] : ''} | " +
                    "${mdCell(s.title.en)} ／ ${mdCell(s.title['zh-TW'])} | ${KIND_MD[subKind(t, s)]} | `${s.file}` | `${s.snippet}` | ${mdCell(s.api.en)} ／ ${mdCell(s.api['zh-TW'])} | ${s.minSdk} |\n"
            }
        }
        sb << '\nMin SDK `-` = standard Android API only (no Kahlali SDK needed). 最低 SDK 為 `-`＝只用標準 Android API。\n'
        sb << '\n## Standard Android vs Kahlali ／ 標準 Android 與 Kahlali\n\n'
        sb << 'Basis: **Standard Android** = standard Android APIs are enough, the page only shows one way to write it; '
        sb << '**Kahlali extras** = needs the Kahlali platform; both = standard API plus what Kahlali adds. The same text is shown at the top of each topic page.\n'
        sb << '分類：**標準 Android**＝標準 Android API 就做得到，這頁只示範寫法；**Kahlali 加值**＝要 Kahlali 平台才有；兩個都有＝標準 API＋Kahlali 多做的部分。主題頁頂端顯示同一段說明。\n\n'
        spec.topics.eachWithIndex { t, i ->
            sb << "### ${i + 1}. ${t.title.en} ／ ${t.title['zh-TW']} — ${KIND_MD[t.kind]}\n\n"
            BASIS[t.kind].each { b -> sb << "- ${t["basis_$b"].en}\n- ${t["basis_$b"]['zh-TW']}\n" }
            sb << '\n'
        }
        sb.toString()
    }
}

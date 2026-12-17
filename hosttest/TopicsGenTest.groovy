// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
// 主機端測試：gradle/TopicsGen.groovy（topics.json → 首頁／SAMPLES.md／片段上色）。bash hosttest/run.sh 會跑。
import groovy.json.JsonSlurper

def here = new File(getClass().protectionDomain.codeSource.location.path).parentFile
def root = here.parentFile
def G = new GroovyClassLoader(getClass().classLoader).parseClass(new File(root, 'gradle/TopicsGen.groovy'))

int passed = 0, failed = 0
def check = { String name, boolean ok, got = null ->
    if (ok) passed++ else { failed++; println "FAIL $name${got != null ? ': got ' + got : ''}" }
}
def expectThrows = { String name, String msgPart, Closure c ->
    try { c(); check(name, false, '沒有丟例外') } catch (IllegalArgumentException e) { check(name, e.message.contains(msgPart), e.message) }
}

// ── 片段切出 ──
def src = '''package x
class A {
    fun f() {
        // [snippet:demo]
        val a = 1
            foo(a)
        // [/snippet]
    }
}'''.readLines()
def ex = G.extract(src, 'demo')
check('start／end 是標記行行號', ex.start == 4 && ex.end == 7, [ex.start, ex.end])
check('含兩個標記行', ex.lines.size() == 4 && ex.lines[0][2] && ex.lines[3][2] && !ex.lines[1][2])
check('行號照原始檔', ex.lines*.getAt(0) == [4, 5, 6, 7])
check('去掉共同縮排、保留相對縮排', ex.lines[1][1] == 'val a = 1' && ex.lines[2][1] == '    foo(a)', ex.lines*.getAt(1))
expectThrows('找不到', '找不到') { G.extract(src, 'nope') }
expectThrows('沒結尾', '沒有對應') { G.extract(['// [snippet:x]', 'a()'], 'x') }
expectThrows('出現兩次', '兩次') { G.extract(['// [snippet:x]', 'a()', '// [/snippet]', '// [snippet:x]', 'b()', '// [/snippet]'], 'x') }
expectThrows('空片段', '空的') { G.extract(['// [snippet:x]', '// [/snippet]'], 'x') }
check('說明文字裡提到標記不算', G.extract(['/** 見 [snippet:x] 與 [/snippet] */', '// [snippet:x]', 'a()', '// [/snippet]'], 'x').start == 2)
check('Python 註解標記', G.extract(['# [snippet:p]', 'f()', '# [/snippet]'], 'p').end == 3)
check('同檔多個片段各切各的', G.extract(['// [snippet:a]', 'a()', '// [/snippet]', '// [snippet:b]', 'b()', '// [/snippet]'], 'b').start == 4)

// ── 上色 ──
def tk = G.tokenizeKotlin('    val det = Detector.create(this, "x\\"y") // 註解')
check('拼回原文', tk.collect { it[1] }.join('') == '    val det = Detector.create(this, "x\\"y") // 註解', tk)
check('關鍵字', tk.any { it == ['k', 'val'] } && tk.any { it == ['k', 'this'] })
check('型別', tk.any { it == ['t', 'Detector'] })
check('呼叫', tk.any { it == ['f', 'create'] })
check('字串含跳脫引號', tk.any { it == ['s', '"x\\"y"'] }, tk)
check('行尾註解', tk[-1] == ['c', '// 註解'])
def tk2 = G.tokenizeKotlin('feed.onFrame { f -> counts.update(r.size, 0.4f) }')
check('lambda 呼叫（名稱後接 { ）', tk2.any { it == ['f', 'onFrame'] }, tk2)
check('數字', tk2.any { it == ['n', '0.4f'] }, tk2)
check('@ 標註', G.tokenizeKotlin('@Volatile var x = 0')[0] == ['a', '@Volatile'])
check('空行', G.tokenizeKotlin('') == [])

// ── 結構檢查 ──
def good = G.parse('''{"sdk":1,"topics":[{"id":"cam","icon":"camera","status":"ready","lamp":"camera","kind":"standard",
  "basis_standard":{"en":"Std only","zh-TW":"標準就有"},
  "title":{"en":"Cam","zh-TW":"相機"},"summary":{"en":"s","zh-TW":"說"},
  "subtopics":[{"id":"d","title":{"en":"D","zh-TW":"偵"},"file":"A.kt","snippet":"demo","api":{"en":"Camera2","zh-TW":"相機2"},"minSdk":"-"}]}]}''')
check('正確的通過', G.validate(good, { f -> f == 'A.kt' ? src : null }).isEmpty(), G.validate(good, { f -> src }))
def bad = G.parse('''{"sdk":1,"topics":[
  {"id":"Cam","icon":"x","status":"done","lamp":"camera","title":{"en":"C"},"summary":{"en":"s","zh-TW":"說"},"subtopics":[]},
  {"id":"net","icon":"wifi","status":"ready","lamp":"platform","title":{"en":"N","zh-TW":"網"},"summary":{"en":"s","zh-TW":"說"},"subtopics":[]},
  {"id":"net","icon":"wifi","status":"ready","lamp":"platform","title":{"en":"N","zh-TW":"網"},"summary":{"en":"s","zh-TW":"說"},
   "subtopics":[{"id":"s","title":{"en":"S","zh-TW":"狀"},"file":"Missing.kt","snippet":"zz","api":{"en":"x","zh-TW":"x"},"minSdk":"1"},
                {"id":"t","title":{"en":"T","zh-TW":"事"},"file":"A.kt","snippet":"zz","api":"x","minSdk":"1"}]}]}''')
def errs = G.validate(bad, { f -> f == 'A.kt' ? src : null })
[['id 格式', 'id 必須符合'], ['icon', 'icon 只能'], ['status', 'status 只能'], ['缺中文標題', '缺 title.zh-TW'],
 ['ready 沒子主題', 'ready 主題至少'], ['id 重複', 'id 重複'], ['檔案不在', '找不到檔案 Missing.kt'], ['片段不在', '找不到 [snippet:zz]'], ['API 只有一種語言', '缺 api.en']].each { n, part ->
    check("錯誤：$n", errs.any { it.contains(part) }, errs)
}

// ── 產出 ──
def md = G.samplesMd(good)
check('SAMPLES.md 有標頭與列', md.contains('do not edit') && md.contains('| 1 | Cam ／ 相機 | ready ／ 完成 | D ／ 偵 | Standard Android ／ 標準 Android | `A.kt` | `demo` | Camera2 ／ 相機2 | - |'), md)
check('SAMPLES.md 有分類說明段（中英）', md.contains('### 1. Cam ／ 相機 — Standard Android ／ 標準 Android') && md.contains('- Std only\n- 標準就有\n'), md)
check('SAMPLES.md 決定性（同輸入同輸出）', md == G.samplesMd(G.parse(groovy.json.JsonOutput.toJson(good))))
check('表格儲存格的 | 會跳脫', G.mdCell('a|b') == 'a\\|b')
def xml = G.stringsXml(good)
check('兩種語言的字串檔', xml.keySet() == ['values', 'values-zh-rTW'] as Set)
check('字串名稱', xml['values-zh-rTW'].contains('<string name="topic_cam_title">相機</string>') && xml['values'].contains('topic_cam_d_title'))
check('API 說明中英字串', xml['values-zh-rTW'].contains('<string name="topic_cam_d_api">相機2</string>') && xml['values'].contains('<string name="topic_cam_d_api">Camera2</string>'))
check('首頁資產不帶 API 文字（走字串資源）', !G.homeAsset(good).contains('Camera2'))
check('XML 跳脫', G.xmlEsc("It's <a> & \"b\" ?@") == "It\\'s &lt;a&gt; &amp; \\\"b\\\" ?@", G.xmlEsc("It's <a> & \"b\" ?@"))
check('開頭的 @／? 跳脫', G.xmlEsc('@x') == '\\@x' && G.xmlEsc('?y') == '\\?y')
check('分類說明字串（中英）', xml['values-zh-rTW'].contains('<string name="topic_cam_basis_standard">標準就有</string>') && !xml['values'].contains('topic_cam_basis_lali'))

// ── kind（標準 Android／Kahlali 加值）──
def mk = { String topicExtra, String subExtra = '' -> G.parse('''{"sdk":1,"topics":[{"id":"n","icon":"wifi","status":"ready","lamp":"platform",''' + topicExtra +
    ''',"title":{"en":"N","zh-TW":"網"},"summary":{"en":"s","zh-TW":"說"},"subtopics":[{"id":"a","title":{"en":"A","zh-TW":"甲"},"file":"A.kt","snippet":"demo","api":{"en":"x","zh-TW":"x"},"minSdk":"1"''' +
    subExtra + '''},{"id":"b","title":{"en":"B","zh-TW":"乙"},"file":"A.kt","snippet":"demo","api":{"en":"x","zh-TW":"x"},"minSdk":"1"}]}]}''') }
def bothBasis = '"basis_standard":{"en":"S","zh-TW":"標"},"basis_lali":{"en":"L","zh-TW":"加"}'
def kErr = { Map spec -> G.validate(spec) }
check('kind 必填', kErr(mk('"x":1')).any { it.contains('kind 只能是') }, kErr(mk('"x":1')))
check('kind 只能三種', kErr(mk('"kind":"lali-only","basis_lali":{"en":"L","zh-TW":"加"}')).any { it.contains('kind 只能是') })
check('mixed 兩段都要', kErr(mk('"kind":"mixed","basis_standard":{"en":"S","zh-TW":"標"}')).any { it.contains('要寫 basis_lali.en') })
check('mixed 兩段齊全＋子主題覆寫通過', kErr(mk('"kind":"mixed",' + bothBasis, ',"kind":"lali"')).isEmpty(), kErr(mk('"kind":"mixed",' + bothBasis, ',"kind":"lali"')))
check('standard 不能寫 Kahlali 加值', kErr(mk('"kind":"standard",' + bothBasis)).any { it.contains('不寫 basis_lali') })
check('kahlali 不寫標準段', kErr(mk('"kind":"lali",' + bothBasis)).any { it.contains('不寫 basis_standard') })
check('kahlali 缺中文說明', kErr(mk('"kind":"lali","basis_lali":{"en":"L"}')).any { it.contains('basis_lali.zh-TW') })
check('非 mixed 主題的子主題不能另寫 kind', kErr(mk('"kind":"lali","basis_lali":{"en":"L","zh-TW":"加"}', ',"kind":"standard"')).any { it.contains('只有 kind=mixed') })
check('子主題 kind 只能三種', kErr(mk('"kind":"mixed",' + bothBasis, ',"kind":"gms"')).any { it.contains('kind 只能是') })
def mixed = mk('"kind":"mixed",' + bothBasis, ',"kind":"standard"')
def mh = new JsonSlurper().parseText(G.homeAsset(mixed))
check('首頁資產帶 kind（子主題沒寫就跟主題）', mh.topics[0].kind == 'mixed' && mh.topics[0].subtopics*.kind == ['standard', 'mixed'], mh.topics[0])
def mmd = G.samplesMd(mixed)
check('SAMPLES.md 子主題列用實際分類', mmd.contains('| A ／ 甲 | Standard Android ／ 標準 Android |') && mmd.contains('| B ／ 乙 | Standard Android + Kahlali extras ／ 標準 Android＋Kahlali 加值 |'), mmd)
check('SAMPLES.md mixed 兩段都列', mmd.contains('- S\n- 標\n- L\n- 加\n'), mmd)

def asset = new JsonSlurper().parseText(G.codeAsset('A.kt', ex))
check('片段資產', asset.file == 'A.kt' && asset.start == 4 && asset.lines.size() == 4 && asset.lines[0].m == 1 && asset.lines[1].t[0] == ['k', 'val'], asset)
def home = new JsonSlurper().parseText(G.homeAsset(good))
check('首頁資產沒有字串（字串走資源）', home.topics[0].id == 'cam' && home.topics[0].title == null && home.topics[0].subtopics[0].snippet == 'demo')

// ── 這個 repo 本身：topics.json 合法、SAMPLES.md 與它一致 ──
def real = G.parse(new File(root, 'topics.json').getText('UTF-8'))
def realErrs = G.validate(real, { f -> def ff = new File(root, f); ff.isFile() ? ff.readLines('UTF-8') : null })
check('repo 的 topics.json 合法', realErrs.isEmpty(), realErrs)
def mdFile = new File(root, 'SAMPLES.md')
check('repo 的 SAMPLES.md 與 topics.json 一致', mdFile.isFile() && mdFile.getText('UTF-8') == G.samplesMd(real), 'run ./gradlew :app:updateSamplesMd')

// ── 首頁的「Self-healing／自我修復」列（p30：不必打 am start --ez demo true 開展示儀表板，首頁一列就到）──
def realTopics = real.topics
def sh = realTopics.find { it.id == 'self_heal' }
check('首頁有 Self-healing 主題', sh != null, realTopics*.id)
if (sh != null) {
    check('Self-healing 放在前面（前兩列）', realTopics.indexOf(sh) <= 1, realTopics*.id)
    check('Self-healing 標題（中英）', sh.title.en == 'Self-healing' && sh.title['zh-TW'] == '自我修復', sh.title)
    // 2026-12-12（DOCS-RESULT Problems 4）：手機上首頁列寫「實機」、點進去卡片寫「一般 Android」→ 首頁燈改成 stock：
    // 有 Kahlali＝實機；沒有＝跟卡片同一個字（sample_stock_android），因為手機上沒有東西在監督這個應用程式
    check('Self-healing 跟其他列同格式：ready、Kahlali 加值、stock 燈（沒有 Kahlali 時跟卡片一樣寫「一般 Android」）', sh.status == 'ready' && sh.kind == 'lali' && sh.lamp == 'stock', [sh.status, sh.kind, sh.lamp])
    check('Self-healing 子主題有崩潰與 ANR', ['crash', 'anr'].every { id -> sh.subtopics.any { it.id == id } }, sh.subtopics*.id)
    check('Self-healing 程式片段取自 SelfHealCard.kt（重用儀表板那張卡，不另寫一份）',
        sh.subtopics.every { it.file.endsWith('/SelfHealCard.kt') }, sh.subtopics*.file)
}
def ktDir = new File(root, 'app/src/main/java')
def kt = { String rel -> def f = new File(ktDir, rel); f.isFile() ? f.getText('UTF-8') : '' }
def mainKt = kt('com/coreedgelab/cel/sample/MainActivity.kt')
check('首頁 stock 燈：沒有 Kahlali 時用卡片同一個字串 sample_stock_android',
    mainKt.contains('"stock" -> if (present) V2.Lamp.REAL to getString(R.string.sample_lamp_real) else V2.Lamp.SIM to getString(R.string.sample_stock_android)'),
    'MainActivity.refreshLamps')
check('Self-healing 卡片沒有 Kahlali 時也是 sample_stock_android（兩邊同一個字）',
    kt('com/coreedgelab/cel/sample/SelfHealCard.kt').contains('if (present) "Kahlali" else tr(R.string.sample_stock_android)'), 'SelfHealCard.start')
def mainSrc = kt('com/coreedgelab/cel/sample/MainActivity.kt')
check('首頁點 Self-healing 開 SelfHealActivity', (mainSrc =~ /t\.id == "self_heal" -> startActivity\(Intent\(this, SelfHealActivity::class\.java\)\)/).find())
def shAct = kt('com/coreedgelab/cel/sample/app/SelfHealActivity.kt')
check('SelfHealActivity 用 SelfHealCard（同一個元件）', shAct.contains('SelfHealCard('), 'SelfHealActivity.kt 不存在或沒用 SelfHealCard')
def crashImpl = []
ktDir.eachFileRecurse { f -> if (f.name.endsWith('.kt') && f.getText('UTF-8').contains('R.string.sample_the_app_will_crash_immediately')) crashImpl << f.name }
check('「Crash now」的確認＋崩潰只有一份（SelfHealCard）', crashImpl == ['SelfHealCard.kt'], crashImpl)
check('「應用程式結束原因」頁的 Crash now 呼叫同一份', kt('com/coreedgelab/cel/sample/app/ExitReasonsActivity.kt').contains('SelfHealCard.confirmCrash('))
def zhUi = new File(root, 'app/src/main/res/values-zh-rTW/strings_ui.xml').getText('UTF-8')
check('自癒卡標題跟首頁列同名（自我修復）', zhUi.contains('<string name="sample_self_healing">自我修復</string>'))

println "TopicsGen: $passed passed, $failed failed"
if (failed > 0) System.exit(1)

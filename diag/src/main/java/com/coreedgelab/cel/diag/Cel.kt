// SPDX-License-Identifier: Apache-2.0 OR MIT
// Copyright (C) 2026 Hsin-Hsien Lee
package com.coreedgelab.cel.diag

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.IInterface
import android.util.Log
import com.coreedgelab.cel.location.ICelLocation
import com.coreedgelab.cel.net.ICelNetwork
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Kahlali 客戶 API 的連線層：綁定平台服務，拿不到就換成**同一個介面**的模擬實作。
 *
 * 網路（ICelNetwork）、定位（ICelLocation）在這裡；版本專屬的成員由 [PlatformEdition]（src/<edition>/java）
 * 以介面委派接成 Cel 本身的成員。
 *
 * 呼叫端永遠拿到 ICelXxx（真的或模擬的），所以畫面程式只有一份；`Svc.source` 告訴你是哪一種、為什麼。
 *
 *  - 綁定是非同步的：`get()` 會等（最多 timeout），⛔ 不要在主執行緒呼叫。
 *  - 綁不到 ＝ 這台不是 Kahlali（或 manifest 少了 `<queries>`，見 AndroidManifest.xml）→ 模擬。
 *  - 綁到了但呼叫丟 SecurityException ＝ 不在 Kahlali API allowlist → 由呼叫端顯示「未授權」並決定要不要退回模擬
 *    （見 [denied]）。讀取類方法被擋時丟 SecurityException、設定類回 STATUS_DENIED，是平台的契約。
 */
object Cel : PlatformEdition by PlatformEditionImpl {
    const val PACKAGE = "com.coreedgelab.celshell"
    const val TAG = "CelSample"
    const val ACTION_NET = "com.coreedgelab.cel.net.ICelNetwork"
    const val ACTION_LOC = "com.coreedgelab.cel.location.ICelLocation"

    enum class Source(private val res: Int) {
        REAL(R.string.celdiag_source_device),
        SIM(R.string.celdiag_source_simulated);
        val label: String get() = tr(res)
    }

    /** 一支服務：真的或模擬的，加上為什麼。 */
    class Svc<T>(val api: T, val source: Source, val why: String) {
        val isReal get() = source == Source.REAL
    }

    /** 使用者在畫面上強制模擬（例：在真機上展示沒接的周邊）。 */
    @Volatile var forceSim = false

    private lateinit var app: Context
    @Volatile private var sim: Simulator? = null

    fun init(ctx: Context) {
        synchronized(this) { if (!::app.isInitialized) app = ctx.applicationContext }
        if (L10n.ctx == null) L10n.ctx = ctx.applicationContext
    }

    val context: Context get() = app

    /** CelShell 在這台上嗎（需要 manifest 的 <queries>，否則一律看不到）。 */
    fun platformPresent(): Boolean = try {
        app.packageManager.getPackageInfo(PACKAGE, 0); true
    } catch (e: PackageManager.NameNotFoundException) { false }

    fun platformVersion(): String? = try {
        app.packageManager.getPackageInfo(PACKAGE, 0).versionName
    } catch (e: PackageManager.NameNotFoundException) { null }

    fun simulator(): Simulator = sim ?: synchronized(this) { sim ?: Simulator().also { sim = it } }

    private val net = Conn(ACTION_NET) { ICelNetwork.Stub.asInterface(it) }
    private val loc = Conn(ACTION_LOC) { ICelLocation.Stub.asInterface(it) }

    fun network(): Svc<ICelNetwork> = pick(net) { simulator().network }
    fun location(): Svc<ICelLocation> = pick(loc) { simulator().location }

    /** 真的服務（不退回模擬）；拿不到回 null。給診斷頁用。 */
    fun realNetwork(): ICelNetwork? = if (platformPresent()) net.get() else null
    fun realLocation(): ICelLocation? = if (platformPresent()) loc.get() else null

    internal fun <T : IInterface> pick(c: Conn<T>, simOf: () -> T): Svc<T> {
        if (forceSim) return Svc(simOf(), Source.SIM, tr(R.string.celdiag_simulation_forced))
        if (!platformPresent()) return Svc(simOf(), Source.SIM, tr(R.string.celdiag_services_not_found))
        val s = c.get() ?: return Svc(simOf(), Source.SIM, tr(R.string.celdiag_binding_timed_out, c.short))
        return Svc(s, Source.REAL, "")
    }

    /** 這個例外是不是「不在 allowlist」。 */
    fun denied(t: Throwable): Boolean = t is SecurityException || t.cause is SecurityException

    /** 給畫面用的一句話：怎麼把本 app 加進 allowlist。 */
    fun allowlistHint(): String = tr(R.string.celdiag_not_authorized_add_to_the_api, app.packageName)

    /** 這段文字是不是 [allowlistHint]（畫面要改顯示「未授權」徽章）。 */
    fun isAllowlistHint(msg: String): Boolean = msg == allowlistHint()

    internal class Conn<T : IInterface>(private val action: String, private val asIf: (IBinder) -> T) : ServiceConnection {
        val short = action.substringAfterLast('.')
        private val lock = Object()
        @Volatile private var svc: T? = null
        private var latch = CountDownLatch(1)
        private var bound = false

        fun get(timeoutMs: Long = 3000): T? {
            val l: CountDownLatch
            synchronized(lock) {
                svc?.let { if (it.asBinder().isBinderAlive) return it }
                if (!bound) {
                    val i = Intent(action).setPackage(PACKAGE)
                    // 回呼走自己的執行緒：呼叫端在背景執行緒等，也不會等不到 onServiceConnected。
                    bound = try {
                        app.bindService(i, Context.BIND_AUTO_CREATE, Executors.newSingleThreadExecutor(), this)
                    } catch (e: SecurityException) {
                        Log.w(TAG, "bind $short: ${e.message}"); false
                    }
                    if (!bound) { Log.w(TAG, "bindService($short) returned false: not Kahlali, or the manifest has no <queries>"); return null }
                }
                l = latch
            }
            return try { if (l.await(timeoutMs, TimeUnit.MILLISECONDS)) svc else null }
            catch (e: InterruptedException) { Thread.currentThread().interrupt(); null }
        }

        override fun onServiceConnected(n: ComponentName?, b: IBinder) {
            svc = asIf(b); latch.countDown()
        }
        override fun onServiceDisconnected(n: ComponentName?) {
            // CelShell 重啟：Android 會自己重綁；讓下一次呼叫重新等待。
            synchronized(lock) { svc = null; latch = CountDownLatch(1) }
        }
        override fun onBindingDied(n: ComponentName?) {
            synchronized(lock) {
                svc = null; latch = CountDownLatch(1)
                try { app.unbindService(this) } catch (_: IllegalArgumentException) {}
                bound = false
            }
        }
        override fun onNullBinding(n: ComponentName?) {
            Log.w(TAG, "$short: the service refused the binding (null binding)"); latch.countDown()
        }
    }
}

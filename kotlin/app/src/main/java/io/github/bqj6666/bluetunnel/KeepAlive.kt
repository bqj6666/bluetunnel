package io.github.bqj6666.bluetunnel

import android.content.Context
import android.util.Log

/**
 * 免冻结加固（全部通过 Shizuku 的 shell 身份执行）：
 * 1) RUN_ANY_IN_BACKGROUND allow —— 允许任何后台活动
 * 2) standby bucket = active —— 最高活跃档，不被打入 rare/frequent
 * 3) deviceidle 白名单 —— 不受 Doze 限制
 *
 * 重装应用后系统会重置这些项，所以服务启动与开机时各重放一次。
 * 不使用 use_freezer=false（会显著增加耗电）。
 */
object KeepAlive {

    private const val TAG = "BTPipe"
    private const val PKG = "io.github.bqj6666.bluetunnel"
    private const val PREFS = "bluetunnel"
    private const val KEY = "keep_alive"

    fun enabled(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, true)

    fun setEnabled(ctx: Context, on: Boolean) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, on).apply()
        io.github.bqj6666.bluetunnel.ui.TunnelState.keepAlive(on)
        if (on) Thread({ apply() }, "keepalive-apply").apply { isDaemon = true }.start()
    }

    /** 三项豁免一次重放；返回是否全部执行成功 */
    fun apply(): Boolean {
        if (!ShizukuBridge.granted()) {
            Log.i(TAG, "保活加固跳过：Shizuku 未授权")
            return false
        }
        val ok = ShizukuBridge.shell(
            "cmd appops set $PKG RUN_ANY_IN_BACKGROUND allow; " +
                "am set-standby-bucket $PKG active; " +
                "dumpsys deviceidle whitelist +$PKG"
        )
        Log.i(TAG, "保活加固已重放 ok=$ok")
        return ok
    }

    /** 读回三项当前状态，供设置页展示 */
    fun status(): Triple<String, String, String> {
        val ops = ShizukuBridge.exec("cmd appops get $PKG RUN_ANY_IN_BACKGROUND")?.trim() ?: "未知"
        val bucket = ShizukuBridge.exec("am get-standby-bucket $PKG")?.trim() ?: "未知"
        val idle = ShizukuBridge.exec("dumpsys deviceidle whitelist")?.trim() ?: ""
        val whitelisted = if (idle.contains(PKG)) "已豁免" else "未豁免"
        return Triple(ops, bucket, whitelisted)
    }
}

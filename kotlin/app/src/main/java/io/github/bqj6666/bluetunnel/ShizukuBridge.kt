package io.github.bqj6666.bluetunnel

import android.content.pm.PackageManager
import android.util.Log
import rikka.shizuku.Shizuku

/** Shizuku 桥：申请权限并以 shell 身份兜底拉起服务 */
object ShizukuBridge {

    private const val TAG = "BTPipe"
    private const val REQ = 0x5A1

    fun available(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    fun granted(): Boolean = runCatching {
        Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    fun request() {
        runCatching {
            if (!available() || granted() || Shizuku.isPreV11()) return
            Shizuku.requestPermission(REQ)
            Log.i(TAG, "已请求 Shizuku 权限")
        }.onFailure { Log.i(TAG, "请求 Shizuku 权限失败: $it") }
    }

    /** 通过内部 API 以 shell 身份执行命令 */
    fun shell(cmd: String): Boolean {
        if (!granted()) return false
        return runCatching {
            val m = Shizuku::class.java.getDeclaredMethod(
                "newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java
            )
            m.isAccessible = true
            val p = m.invoke(null, arrayOf("sh", "-c", cmd), null, null) as Process
            p.waitFor()
            true
        }.getOrElse {
            Log.i(TAG, "Shizuku 执行失败: $it")
            false
        }
    }

    fun startWatchService() = shell("am start-foreground-service -n io.github.bqj6666.bluetunnel/.WatchProxyService")

    fun startPhoneService() = shell("am start-foreground-service -n io.github.bqj6666.bluetunnel/.PhoneService")
}

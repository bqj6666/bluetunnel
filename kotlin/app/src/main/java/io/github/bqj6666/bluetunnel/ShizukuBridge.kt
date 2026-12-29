package io.github.bqj6666.bluetunnel

import android.content.pm.PackageManager
import android.util.Log
import rikka.shizuku.Shizuku
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** Shizuku 桥：申请权限、以 shell 身份执行命令（带超时与退出码检查） */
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

    private fun newProcess(cmd: String): Process {
        val m = Shizuku::class.java.getDeclaredMethod(
            "newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java
        )
        m.isAccessible = true
        return m.invoke(null, arrayOf("sh", "-c", cmd), null, null) as Process
    }

    /** 执行并丢弃输出；返回退出码是否为 0 */
    fun shell(cmd: String, timeoutMs: Long = 8000): Boolean {
        if (!granted()) return false
        return runCatching {
            val p = newProcess(cmd)
            val finished = p.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
            if (!finished) {
                p.destroyForcibly()
                Log.i(TAG, "Shizuku 命令超时: $cmd")
                false
            } else {
                p.exitValue() == 0
            }
        }.getOrElse {
            Log.i(TAG, "Shizuku 执行失败: $it")
            false
        }
    }

    /** 执行并读取 stdout（带超时，失败或超时返回 null） */
    fun exec(cmd: String, timeoutMs: Long = 4000): String? {
        if (!granted()) return null
        return runCatching {
            val p = newProcess(cmd)
            val outputRef = AtomicReference("")
            val reader = Thread({
                runCatching { outputRef.set(p.inputStream.bufferedReader().readText()) }
            }, "shizuku-read").apply {
                isDaemon = true
                start()
            }
            val finished = p.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
            if (!finished) {
                p.destroyForcibly()
                reader.join(200)
                Log.i(TAG, "Shizuku 读取超时: $cmd")
                return@runCatching null
            }
            reader.join(500)
            outputRef.get()
        }.getOrElse {
            Log.i(TAG, "Shizuku 读取失败: $it")
            null
        }
    }

    fun startWatchService() = shell("am start-foreground-service -n io.github.bqj6666.bluetunnel/.WatchProxyService")
    fun startPhoneService() = shell("am start-foreground-service -n io.github.bqj6666.bluetunnel/.PhoneService")

    /** 修正强制门户检测地址，避免代理环境下误判无网 */
    fun fixCaptivePortal() = shell(
        "settings put global captive_portal_http_url http://connectivitycheck.gstatic.com/generate_204"
    )
}

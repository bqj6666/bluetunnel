package io.github.bqj6666.bluetunnel

import android.content.pm.PackageManager
import android.os.SystemClock
import android.util.Log
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuRemoteProcess
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.lang.reflect.InvocationTargetException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** Shizuku 桥：申请权限、以 shell/root 身份执行命令（带超时、stderr 捕获与退出码检查） */
object ShizukuBridge {

    private const val TAG = "BTPipe"
    private const val REQ = 0x5A1
    private const val MAX_ERR_BYTES = 4096

    data class ExecResult(
        val ok: Boolean,
        val exitCode: Int = -1,
        val stdout: String = "",
        val stderr: String = "",
        val timedOut: Boolean = false,
        val error: String = "",
        val elapsedMs: Long = 0L
    ) {
        fun failureSummary(): String = when {
            timedOut -> "超时（${elapsedMs}ms）"
            error.isNotBlank() -> error
            stderr.isNotBlank() -> "exit=$exitCode: ${stderr.replace('\n', ' ').trim().take(80)}"
            exitCode != -1 -> "exit=$exitCode"
            else -> "未知错误"
        }
    }

    fun available(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    fun granted(): Boolean = runCatching {
        Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    fun isRoot(): Boolean = runCatching {
        granted() && Shizuku.getUid() == 0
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

    private fun readBoundedAsync(stream: InputStream, name: String, maxBytes: Int): Pair<Thread, AtomicReference<String>> {
        val ref = AtomicReference("")
        val t = Thread({
            runCatching {
                val out = ByteArrayOutputStream()
                val buf = ByteArray(1024)
                while (true) {
                    val n = stream.read(buf)
                    if (n < 0) break
                    val remain = maxBytes - out.size()
                    if (remain > 0) {
                        out.write(buf, 0, minOf(n, remain))
                    }
                }
                ref.set(out.toString(Charsets.UTF_8.name()))
            }
        }, name).apply {
            isDaemon = true
            start()
        }
        return t to ref
    }

    private fun readAllAsync(stream: InputStream, name: String): Pair<Thread, AtomicReference<String>> {
        val ref = AtomicReference("")
        val t = Thread({
            runCatching { ref.set(stream.bufferedReader().readText()) }
        }, name).apply {
            isDaemon = true
            start()
        }
        return t to ref
    }

    private fun waitProcess(p: Process, timeoutMs: Long): Boolean {
        if (p is ShizukuRemoteProcess) {
            return try {
                p.waitForTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            } catch (_: Throwable) {
                p.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
            }
        }
        return p.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
    }

    private fun describeThrowable(t: Throwable): String {
        val root = if (t is InvocationTargetException && t.targetException != null) t.targetException else t
        val msg = root.message?.trim().orEmpty()
        return if (msg.isNotBlank()) "${root.javaClass.simpleName}: ${msg.take(80)}" else root.javaClass.simpleName
    }

    /** 执行并捕获完整结果（stdout、受限 stderr、超时与真实异常信息） */
    fun execResult(cmd: String, timeoutMs: Long = 6000): ExecResult {
        if (!available()) return ExecResult(ok = false, error = "Shizuku 服务未运行")
        if (!granted()) return ExecResult(ok = false, error = "Shizuku 未授权")
        val start = SystemClock.elapsedRealtime()
        var p: Process? = null
        var stdoutStream: InputStream? = null
        var stderrStream: InputStream? = null
        return try {
            p = newProcess(cmd)
            runCatching { p.outputStream.close() }
            stdoutStream = p.inputStream
            stderrStream = p.errorStream
            val (outThread, outRef) = readAllAsync(stdoutStream, "shizuku-out")
            val (errThread, errRef) = readBoundedAsync(stderrStream, "shizuku-err", MAX_ERR_BYTES)
            val finished = waitProcess(p, timeoutMs)
            val elapsed = (SystemClock.elapsedRealtime() - start).coerceAtLeast(1L)
            if (!finished) {
                runCatching { p.destroyForcibly() }
                runCatching { p.destroy() }
                outThread.join(200)
                errThread.join(200)
                Log.i(TAG, "Shizuku 命令超时(${elapsed}ms): $cmd")
                ExecResult(
                    ok = false,
                    stdout = outRef.get(),
                    stderr = errRef.get(),
                    timedOut = true,
                    elapsedMs = elapsed
                )
            } else {
                outThread.join(1000)
                errThread.join(300)
                val code = runCatching { p.exitValue() }.getOrDefault(-1)
                ExecResult(
                    ok = code == 0,
                    exitCode = code,
                    stdout = outRef.get(),
                    stderr = errRef.get(),
                    elapsedMs = elapsed
                )
            }
        } catch (t: Throwable) {
            val elapsed = (SystemClock.elapsedRealtime() - start).coerceAtLeast(1L)
            val desc = describeThrowable(t)
            Log.i(TAG, "Shizuku 执行失败(${elapsed}ms): $desc | $cmd")
            ExecResult(ok = false, error = desc, elapsedMs = elapsed)
        } finally {
            runCatching { stdoutStream?.close() }
            runCatching { stderrStream?.close() }
            runCatching { p?.destroy() }
        }
    }

    /** 执行并丢弃输出；返回退出码是否为 0 */
    fun shell(cmd: String, timeoutMs: Long = 8000): Boolean = execResult(cmd, timeoutMs).ok

    /** 执行并读取 stdout（失败或超时返回 null；忽略非零退出码以兼容部分探测命令） */
    fun exec(cmd: String, timeoutMs: Long = 6000): String? {
        val res = execResult(cmd, timeoutMs)
        return if (res.timedOut || res.error.isNotBlank()) null else res.stdout
    }

    fun startWatchService() = shell("am start-foreground-service -n io.github.bqj6666.bluetunnel/.WatchProxyService")
    fun startPhoneService() = shell("am start-foreground-service -n io.github.bqj6666.bluetunnel/.PhoneService")

    /** 修正强制门户检测地址，避免代理环境下误判无网 */
    fun fixCaptivePortal() = shell(
        "settings put global captive_portal_http_url http://connectivitycheck.gstatic.com/generate_204"
    )
}

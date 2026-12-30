package io.github.bqj6666.bluetunnel

import android.content.Context
import android.os.SystemClock
import io.github.bqj6666.bluetunnel.ui.TunnelState
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/** 管理 Google Wear 伴侣应用（WearProxyService）的状态检测与安全重启 */
object CompanionHealer {

    const val PKG = "com.google.android.apps.wear.companion"
    const val SERVICE = "$PKG/com.google.android.libraries.wear.companion.proxy.service.WearProxyService"

    private const val PREFS = "bluetunnel"
    private const val KEY_AUTO_HEAL = "auto_heal_companion"
    private const val COOLDOWN_MS = 10 * 60 * 1000L
    private const val SU_NEG_CACHE_MS = 60 * 1000L
    private const val SU_POS_CACHE_MS = 5 * 60 * 1000L
    private const val MAX_ERR_BYTES = 4096

    private val PID_LINE_RE = Regex("^\\s*(\\d+)\\s+com\\.google\\.android\\.apps\\.wear\\.companion(?::.*)?\\s*$")
    private val PID_NUM_RE = Regex("\\d+")

    private val restarting = AtomicBoolean(false)
    @Volatile private var lastHealElapsed: Long = 0L
    @Volatile private var suProbeResult: Boolean? = null
    @Volatile private var suProbeElapsed: Long = 0L

    enum class Mode { SHIZUKU_ROOT, ROOT_SU, SHIZUKU_SHELL, NONE }

    data class RestartResult(val ok: Boolean, val detail: String)

    fun autoHealEnabled(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_AUTO_HEAL, true)

    fun setAutoHealEnabled(ctx: Context, on: Boolean) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_AUTO_HEAL, on).apply()
        TunnelState.autoHealCompanion(on)
    }

    private fun modeLabel(mode: Mode): String = when (mode) {
        Mode.SHIZUKU_ROOT -> "Shizuku(Root)"
        Mode.ROOT_SU -> "Root"
        Mode.SHIZUKU_SHELL -> "Shizuku"
        Mode.NONE -> "无权限"
    }

    private fun execSuResult(cmd: String, timeoutMs: Long): ShizukuBridge.ExecResult {
        val start = SystemClock.elapsedRealtime()
        var p: Process? = null
        var stdoutStream: InputStream? = null
        var stderrStream: InputStream? = null
        return try {
            p = Runtime.getRuntime().exec(arrayOf("su", "-c", cmd))
            runCatching { p.outputStream.close() }
            stdoutStream = p.inputStream
            stderrStream = p.errorStream
            val outRef = AtomicReference("")
            val outReader = Thread({
                runCatching { outRef.set(stdoutStream.bufferedReader().readText()) }
            }, "su-out").apply {
                isDaemon = true
                start()
            }
            val errRef = AtomicReference("")
            val errReader = Thread({
                runCatching {
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(1024)
                    while (true) {
                        val n = stderrStream.read(buf)
                        if (n < 0) break
                        val remain = MAX_ERR_BYTES - out.size()
                        if (remain > 0) out.write(buf, 0, minOf(n, remain))
                    }
                    errRef.set(out.toString(Charsets.UTF_8.name()))
                }
            }, "su-err").apply {
                isDaemon = true
                start()
            }
            val finished = p.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
            val elapsed = (SystemClock.elapsedRealtime() - start).coerceAtLeast(1L)
            if (!finished) {
                runCatching { p.destroyForcibly() }
                outReader.join(200)
                errReader.join(200)
                ShizukuBridge.ExecResult(
                    ok = false,
                    stdout = outRef.get(),
                    stderr = errRef.get(),
                    timedOut = true,
                    elapsedMs = elapsed
                )
            } else {
                outReader.join(1000)
                errReader.join(300)
                val code = runCatching { p.exitValue() }.getOrDefault(-1)
                ShizukuBridge.ExecResult(
                    ok = code == 0,
                    exitCode = code,
                    stdout = outRef.get(),
                    stderr = errRef.get(),
                    elapsedMs = elapsed
                )
            }
        } catch (t: Throwable) {
            val elapsed = (SystemClock.elapsedRealtime() - start).coerceAtLeast(1L)
            val msg = t.message?.trim().orEmpty()
            val desc = if (msg.isNotBlank()) "${t.javaClass.simpleName}: ${msg.take(80)}" else t.javaClass.simpleName
            ShizukuBridge.ExecResult(ok = false, error = desc, elapsedMs = elapsed)
        } finally {
            runCatching { stdoutStream?.close() }
            runCatching { stderrStream?.close() }
            runCatching { p?.destroy() }
        }
    }

    private fun hasSuRoot(): Boolean {
        val now = SystemClock.elapsedRealtime()
        val cached = suProbeResult
        if (cached != null) {
            val ttl = if (cached) SU_POS_CACHE_MS else SU_NEG_CACHE_MS
            if (now - suProbeElapsed < ttl) return cached
        }
        val res = execSuResult("id", 1500L)
        val ok = res.ok && res.stdout.contains("uid=0")
        suProbeResult = ok
        suProbeElapsed = SystemClock.elapsedRealtime()
        return ok
    }

    fun detectMode(): Mode = when {
        ShizukuBridge.isRoot() -> Mode.SHIZUKU_ROOT
        hasSuRoot() -> Mode.ROOT_SU
        ShizukuBridge.granted() -> Mode.SHIZUKU_SHELL
        else -> Mode.NONE
    }

    fun hasSilentRoot(): Boolean {
        val mode = detectMode()
        return mode == Mode.SHIZUKU_ROOT || mode == Mode.ROOT_SU
    }

    private fun execResultWithMode(mode: Mode, cmd: String, timeoutMs: Long = 8000L): ShizukuBridge.ExecResult {
        return when (mode) {
            Mode.SHIZUKU_ROOT, Mode.SHIZUKU_SHELL -> ShizukuBridge.execResult(cmd, timeoutMs)
            Mode.ROOT_SU -> execSuResult(cmd, timeoutMs)
            Mode.NONE -> ShizukuBridge.ExecResult(ok = false, error = "无权限")
        }
    }

    private fun parseValue(output: String, key: String): String {
        val prefix = "$key="
        return output.lineSequence()
            .firstOrNull { it.startsWith(prefix) }
            ?.removePrefix(prefix)
            ?.trim()
            .orEmpty()
    }

    private fun extractPidsFromPidof(output: String): List<String> =
        PID_NUM_RE.findAll(output).map { it.value }.distinct().toList()

    private fun extractPidsFromPs(output: String): List<String> =
        output.lineSequence()
            .mapNotNull { PID_LINE_RE.find(it)?.groupValues?.getOrNull(1) }
            .distinct()
            .toList()

    private fun serviceActiveInDump(output: String): Boolean {
        if (!output.contains("WearProxyService")) return false
        return output.contains("SERVICE ") ||
            output.contains("ServiceRecord{") ||
            output.contains("app=ProcessRecord{")
    }

    fun inspect(ctx: Context? = null): Diagnostics.Check {
        val mode = detectMode()
        if (mode == Mode.NONE) {
            return Diagnostics.Check("Wear 伴侣服务", false, "需要 Root 或 Shizuku 权限以检测/重启")
        }
        val label = modeLabel(mode)

        // 步骤 1：先用极轻量的 pidof 探测进程，区分“Shizuku 通道本身异常”与“dumpsys 超时”
        val pidofRes = execResultWithMode(mode, "pidof $PKG 2>/dev/null", timeoutMs = 3000L)
        if (pidofRes.timedOut || pidofRes.error.isNotBlank()) {
            val detail = "$label 读取失败：${pidofRes.failureSummary()}"
            if (ctx != null) FileLog.log(ctx, "伴侣体检失败(pidof/$label): ${pidofRes.failureSummary()}")
            return Diagnostics.Check("Wear 伴侣服务", false, detail)
        }

        var pids = extractPidsFromPidof(pidofRes.stdout)
        if (pids.isEmpty()) {
            val psRes = execResultWithMode(
                mode,
                "ps -A -o PID,NAME 2>/dev/null | grep -E 'com\\.google\\.android\\.apps\\.wear\\.companion(:|$)'",
                timeoutMs = 3000L
            )
            if (psRes.timedOut || psRes.error.isNotBlank()) {
                val detail = "$label 读取进程列表失败：${psRes.failureSummary()}"
                if (ctx != null) FileLog.log(ctx, "伴侣体检失败(ps/$label): ${psRes.failureSummary()}")
                return Diagnostics.Check("Wear 伴侣服务", false, detail)
            }
            pids = extractPidsFromPs(psRes.stdout)
        }

        val pidText = pids.joinToString(" ")
        if (pids.isEmpty()) {
            return Diagnostics.Check("Wear 伴侣服务", false, "Wear 伴侣进程未运行（$label）")
        }

        // 步骤 2：定向查询单个服务并限制 dumpsys 自身超时，避免全包 dump 卡死
        val svcRes = execResultWithMode(
            mode,
            "dumpsys -t 6 activity service $SERVICE",
            timeoutMs = 8000L
        )
        if (svcRes.timedOut || svcRes.error.isNotBlank()) {
            val detail = "伴侣存活（PID $pidText），查询 WearProxyService 失败：${svcRes.failureSummary()}"
            if (ctx != null) FileLog.log(ctx, "伴侣体检失败(service/$label): ${svcRes.failureSummary()}")
            return Diagnostics.Check("Wear 伴侣服务", false, detail)
        }
        if (serviceActiveInDump(svcRes.stdout)) {
            return Diagnostics.Check("Wear 伴侣服务", true, "WearProxyService 运行中（PID $pidText · $label）")
        }
        if (svcRes.stdout.contains("(nothing)")) {
            return Diagnostics.Check("Wear 伴侣服务", false, "伴侣存活（PID $pidText），但 WearProxyService 未运行")
        }

        // 兜底：部分系统需要按包名查询 services
        val fallbackRes = execResultWithMode(
            mode,
            "dumpsys -t 6 activity services $PKG",
            timeoutMs = 8000L
        )
        if (fallbackRes.timedOut || fallbackRes.error.isNotBlank()) {
            val detail = "伴侣存活（PID $pidText），查询 WearProxyService 失败：${fallbackRes.failureSummary()}"
            if (ctx != null) FileLog.log(ctx, "伴侣体检失败(services/$label): ${fallbackRes.failureSummary()}")
            return Diagnostics.Check("Wear 伴侣服务", false, detail)
        }
        return if (serviceActiveInDump(fallbackRes.stdout)) {
            Diagnostics.Check("Wear 伴侣服务", true, "WearProxyService 运行中（PID $pidText · $label）")
        } else {
            Diagnostics.Check("Wear 伴侣服务", false, "伴侣存活（PID $pidText），但 WearProxyService 未运行")
        }
    }

    fun restart(ctx: Context, reason: String, manual: Boolean = false): RestartResult {
        if (!restarting.compareAndSet(false, true)) {
            return RestartResult(false, "正在重启 Wear 伴侣...")
        }
        try {
            val now = SystemClock.elapsedRealtime()
            if (!manual) {
                if (!autoHealEnabled(ctx)) return RestartResult(false, "已关闭自动自愈")
                if (lastHealElapsed > 0L && now - lastHealElapsed < COOLDOWN_MS) {
                    return RestartResult(false, "冷却中")
                }
            }
            TunnelState.companionRestarting(true)
            val mode = detectMode()
            if (mode == Mode.NONE) {
                val msg = "需要 Root 或 Shizuku 权限"
                TunnelState.companionStatus(msg)
                FileLog.log(ctx, "伴侣自愈($reason): $msg")
                return RestartResult(false, msg)
            }

            val isRootMode = mode == Mode.SHIZUKU_ROOT || mode == Mode.ROOT_SU
            // Root 模式直接 kill -9 触发系统静默拉回，避免 am kill 对前台/绑定服务无效，也不会弹出界面
            val cmd = if (isRootMode) {
                """
                    PKG=$PKG
                    SVC=$SERVICE
                    OLD=${'$'}(ps -A -o PID,NAME 2>/dev/null | grep -E "[[:space:]]${'$'}PKG(:|${'$'})" | tr -s ' ' | sed 's/^ //' | cut -d' ' -f1 | tr '\n' ' ')
                    [ -z "${'$'}OLD" ] && OLD=${'$'}(pidof "${'$'}PKG" 2>/dev/null)
                    if [ -n "${'$'}OLD" ]; then
                      kill -9 ${'$'}OLD 2>/dev/null
                    else
                      am force-stop "${'$'}PKG" 2>/dev/null
                    fi
                    sleep 2
                    NEW=${'$'}(pidof "${'$'}PKG" 2>/dev/null)
                    if [ -z "${'$'}NEW" ]; then
                      am start-foreground-service -n "${'$'}SVC" 2>/dev/null || am startservice -n "${'$'}SVC" 2>/dev/null
                      sleep 1
                      NEW=${'$'}(pidof "${'$'}PKG" 2>/dev/null)
                    fi
                    echo "OLD=${'$'}OLD"
                    echo "NEW=${'$'}NEW"
                """.trimIndent()
            } else {
                """
                    PKG=$PKG
                    SVC=$SERVICE
                    OLD=${'$'}(pidof "${'$'}PKG" 2>/dev/null)
                    am force-stop "${'$'}PKG" 2>/dev/null
                    sleep 1
                    am start-foreground-service -n "${'$'}SVC" 2>/dev/null || am startservice -n "${'$'}SVC" 2>/dev/null
                    sleep 1
                    NEW=${'$'}(pidof "${'$'}PKG" 2>/dev/null)
                    if [ -z "${'$'}NEW" ]; then
                      monkey -p "${'$'}PKG" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
                      sleep 1
                      NEW=${'$'}(pidof "${'$'}PKG" 2>/dev/null)
                    fi
                    echo "OLD=${'$'}OLD"
                    echo "NEW=${'$'}NEW"
                """.trimIndent()
            }

            val res = execResultWithMode(mode, cmd, timeoutMs = 12000L)
            lastHealElapsed = SystemClock.elapsedRealtime()
            val label = modeLabel(mode)

            if (res.timedOut || res.error.isNotBlank()) {
                val msg = "通过 $label 重启 Wear 伴侣失败：${res.failureSummary()}"
                TunnelState.companionStatus(msg)
                FileLog.log(ctx, "伴侣自愈($reason): $msg")
                return RestartResult(false, msg)
            }

            val oldPid = parseValue(res.stdout, "OLD").replace(Regex("\\s+"), " ").trim()
            val newPid = parseValue(res.stdout, "NEW").replace(Regex("\\s+"), " ").trim()
            val ok = newPid.isNotBlank()
            val detail = when {
                ok && oldPid.isNotBlank() -> "已通过 $label 重启 Wear 伴侣（PID $oldPid → $newPid）"
                ok -> "已通过 $label 启动 Wear 伴侣（PID $newPid）"
                else -> "已尝试通过 $label 重启 Wear 伴侣，但未检测到新进程"
            }
            TunnelState.companionStatus(detail)
            FileLog.log(ctx, "伴侣自愈($reason): $detail")
            return RestartResult(ok, detail)
        } finally {
            TunnelState.companionRestarting(false)
            restarting.set(false)
        }
    }
}

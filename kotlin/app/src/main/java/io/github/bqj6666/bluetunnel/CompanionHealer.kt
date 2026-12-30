package io.github.bqj6666.bluetunnel

import android.content.Context
import android.os.SystemClock
import io.github.bqj6666.bluetunnel.ui.TunnelState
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

    private val restarting = AtomicBoolean(false)
    @Volatile private var lastHealElapsed: Long = 0L

    enum class Mode { SHIZUKU_ROOT, ROOT_SU, SHIZUKU_SHELL, NONE }

    data class RestartResult(val ok: Boolean, val detail: String)

    fun autoHealEnabled(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_AUTO_HEAL, true)

    fun setAutoHealEnabled(ctx: Context, on: Boolean) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_AUTO_HEAL, on).apply()
        TunnelState.autoHealCompanion(on)
    }

    private fun execSu(cmd: String, timeoutMs: Long): Pair<Boolean, String?> {
        return runCatching {
            val p = Runtime.getRuntime().exec(arrayOf("su", "-c", cmd))
            val outRef = AtomicReference("")
            val outReader = Thread({
                runCatching { outRef.set(p.inputStream.bufferedReader().readText()) }
            }, "su-out").apply {
                isDaemon = true
                start()
            }
            val errDrainer = Thread({
                runCatching {
                    val buf = ByteArray(1024)
                    while (p.errorStream.read(buf) >= 0) {
                        // 排空 stderr 避免阻塞
                    }
                }
            }, "su-err").apply {
                isDaemon = true
                start()
            }
            val finished = p.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
            if (!finished) {
                p.destroyForcibly()
                outReader.join(200)
                errDrainer.join(200)
                return@runCatching false to null
            }
            outReader.join(500)
            errDrainer.join(200)
            (p.exitValue() == 0) to outRef.get()
        }.getOrDefault(false to null)
    }

    private fun hasSuRoot(): Boolean {
        val (ok, out) = execSu("id", 3000L)
        return ok && out?.contains("uid=0") == true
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

    private fun execWithMode(mode: Mode, cmd: String, timeoutMs: Long = 8000L): Pair<Boolean, String?> {
        return when (mode) {
            Mode.SHIZUKU_ROOT, Mode.SHIZUKU_SHELL -> {
                val out = ShizukuBridge.exec(cmd, timeoutMs)
                (out != null) to out
            }
            Mode.ROOT_SU -> execSu(cmd, timeoutMs)
            Mode.NONE -> false to null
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

    fun inspect(): Diagnostics.Check {
        val mode = detectMode()
        if (mode == Mode.NONE) {
            return Diagnostics.Check("Wear 伴侣服务", false, "需要 Root 或 Shizuku 权限以检测/重启")
        }
        val cmd = """
            PIDS=${'$'}(pidof $PKG 2>/dev/null)
            if [ -z "${'$'}PIDS" ]; then
              PIDS=${'$'}(ps -A -o PID,NAME 2>/dev/null | grep -E '[[:space:]]com\.google\.android\.apps\.wear\.companion(:|${'$'})' | awk '{print ${'$'}1}' | tr '\n' ' ')
            fi
            SVC=${'$'}(dumpsys activity services $PKG 2>/dev/null | grep -E 'ServiceRecord\{.*WearProxyService' | head -n 2)
            echo "PIDS=${'$'}PIDS"
            echo "SVC=${'$'}SVC"
        """.trimIndent()
        val (_, out) = execWithMode(mode, cmd, timeoutMs = 5000L)
        if (out == null) {
            return Diagnostics.Check("Wear 伴侣服务", false, "读取服务状态超时")
        }
        val pids = parseValue(out, "PIDS").replace(Regex("\\s+"), " ").trim()
        val svc = parseValue(out, "SVC")
        return when {
            pids.isNotBlank() && svc.contains("WearProxyService") ->
                Diagnostics.Check("Wear 伴侣服务", true, "WearProxyService 运行中（PID $pids）")
            pids.isNotBlank() ->
                Diagnostics.Check("Wear 伴侣服务", false, "伴侣存活（PID $pids），但 WearProxyService 未运行")
            else ->
                Diagnostics.Check("Wear 伴侣服务", false, "Wear 伴侣进程未运行")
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
                    OLD=${'$'}(ps -A -o PID,NAME 2>/dev/null | grep -E "[[:space:]]${'$'}PKG(:|${'$'})" | awk '{print ${'$'}1}' | tr '\n' ' ' | sed 's/ *${'$'}//')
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

            val (_, out) = execWithMode(mode, cmd, timeoutMs = 12000L)
            lastHealElapsed = SystemClock.elapsedRealtime()
            val modeLabel = when (mode) {
                Mode.SHIZUKU_ROOT -> "Shizuku(Root)"
                Mode.ROOT_SU -> "Root"
                Mode.SHIZUKU_SHELL -> "Shizuku"
                Mode.NONE -> "无权限"
            }

            if (out == null) {
                val msg = "通过 $modeLabel 重启 Wear 伴侣超时"
                TunnelState.companionStatus(msg)
                FileLog.log(ctx, "伴侣自愈($reason): $msg")
                return RestartResult(false, msg)
            }

            val oldPid = parseValue(out, "OLD").replace(Regex("\\s+"), " ").trim()
            val newPid = parseValue(out, "NEW").replace(Regex("\\s+"), " ").trim()
            val ok = newPid.isNotBlank()
            val detail = when {
                ok && oldPid.isNotBlank() -> "已通过 $modeLabel 重启 Wear 伴侣（PID $oldPid → $newPid）"
                ok -> "已通过 $modeLabel 启动 Wear 伴侣（PID $newPid）"
                else -> "已尝试通过 $modeLabel 重启 Wear 伴侣，但未检测到新进程"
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

package io.github.bqj6666.bluetunnel.ui

import android.app.ActivityManager
import android.content.Context
import io.github.bqj6666.bluetunnel.Diagnostics
import io.github.bqj6666.bluetunnel.PhoneService
import io.github.bqj6666.bluetunnel.WatchProxyService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update as flowUpdate

/** 界面只订阅这个状态，服务负责更新 */
object TunnelState {

    enum class Phase { IDLE, CONNECTING, CONNECTED, ERROR }

    data class Snapshot(
        val phase: Phase = Phase.IDLE,
        val detail: String = "",
        val serviceRunning: Boolean = false,
        val activeStreams: Int = 0,
        val proxy: String = "127.0.0.1:7890",
        val shizuku: String = "未运行",
        val bluetoothGranted: Boolean = true,
        val themeMode: Int = 0,
        val lastHandshakeMs: Long = -1,
        val txBytes: Long = 0,
        val rxBytes: Long = 0,
        val checks: List<Diagnostics.Check> = emptyList(),
        val checksLoading: Boolean = false,
        val captiveFix: Boolean = false,
        val keepAlive: Boolean = true,
        val companionRestarting: Boolean = false,
        val companionStatus: String = "",
        val autoHealCompanion: Boolean = true,
        val watchName: String = ""
    )

    private val _state = MutableStateFlow(Snapshot())
    val state: StateFlow<Snapshot> = _state

    @Volatile private var app: Context? = null
    @Volatile private var lastPersistMs: Long = 0L

    /** 进程启动时挂上下文，之后状态变化按需落盘，供重开应用时秒显真实状态 */
    fun attach(ctx: Context) {
        app = ctx.applicationContext
        runCatching { restore() }
    }

    private fun persistIfNeeded(prev: Snapshot, next: Snapshot) {
        val c = app ?: return
        val metadataChanged = prev.phase != next.phase ||
            prev.detail != next.detail ||
            prev.activeStreams != next.activeStreams ||
            prev.watchName != next.watchName
        if (!metadataChanged) return
        val now = System.currentTimeMillis()
        // 仅关键字段变更立即落盘，避免每次流量包都写 SharedPreferences
        if (prev.phase == next.phase && prev.watchName == next.watchName && now - lastPersistMs < 1500L) {
            return
        }
        lastPersistMs = now
        runCatching {
            c.getSharedPreferences("bluetunnel", Context.MODE_PRIVATE).edit()
                .putString("st_phase", next.phase.name)
                .putString("st_detail", next.detail)
                .putInt("st_streams", next.activeStreams)
                .putString("st_watch", next.watchName)
                .putLong("st_ts", now)
                .apply()
        }
    }

    fun update(block: (Snapshot) -> Snapshot) {
        var prevSnapshot: Snapshot? = null
        var nextSnapshot: Snapshot? = null
        _state.flowUpdate { current ->
            prevSnapshot = current
            block(current).also { nextSnapshot = it }
        }
        val prev = prevSnapshot
        val next = nextSnapshot
        if (prev != null && next != null) {
            persistIfNeeded(prev, next)
        }
    }

    /** 从落盘快照恢复；服务没在跑就退回 IDLE，避免显示假的“已连接” */
    fun restore() {
        val c = app ?: return
        val p = c.getSharedPreferences("bluetunnel", Context.MODE_PRIVATE)
        val phase = runCatching {
            Phase.valueOf(p.getString("st_phase", "IDLE") ?: "IDLE")
        }.getOrDefault(Phase.IDLE)
        val ts = p.getLong("st_ts", 0L)
        val fresh = System.currentTimeMillis() - ts < 15000L
        val inProcessRunning = PhoneService.RUNNING || WatchProxyService.RUNNING
        val alive = inProcessRunning || runCatching {
            val am = c.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            @Suppress("DEPRECATION")
            am.getRunningServices(Int.MAX_VALUE).any {
                it.service.packageName == c.packageName &&
                    (it.service.className.endsWith("PhoneService") ||
                        it.service.className.endsWith("WatchProxyService"))
            }
        }.getOrDefault(false)
        val trusted = alive && fresh
        val themeMode = p.getInt("theme_mode", 0)
        val captiveFix = p.getBoolean("captive_fix", false)
        val keepAlive = p.getBoolean("keep_alive", true)
        val autoHealCompanion = p.getBoolean("auto_heal_companion", true)
        _state.flowUpdate { current ->
            current.copy(
                serviceRunning = alive,
                themeMode = themeMode,
                captiveFix = captiveFix,
                keepAlive = keepAlive,
                autoHealCompanion = autoHealCompanion,
                phase = if (inProcessRunning) current.phase else if (trusted) phase else Phase.IDLE,
                detail = if (inProcessRunning && current.detail.isNotBlank()) current.detail
                else if (trusted) p.getString("st_detail", "") ?: ""
                else if (alive) "服务运行中，正在同步状态"
                else "服务未启动",
                activeStreams = if (inProcessRunning) current.activeStreams
                else if (trusted) p.getInt("st_streams", 0) else 0,
                watchName = p.getString("st_watch", "") ?: current.watchName
            )
        }
    }

    fun serviceRunning(running: Boolean) = update { it.copy(serviceRunning = running) }
    fun phase(p: Phase, detail: String = "") = update { it.copy(phase = p, detail = detail) }
    fun streams(n: Int) = update { it.copy(activeStreams = n) }
    fun handshake(ms: Long) = update { it.copy(lastHandshakeMs = ms) }
    fun shizuku(text: String) = update { it.copy(shizuku = text) }
    fun bluetoothGranted(granted: Boolean) = update { it.copy(bluetoothGranted = granted) }
    fun themeMode(mode: Int) = update { it.copy(themeMode = mode) }
    fun addTx(n: Int) {
        if (n <= 0) return
        _state.flowUpdate { it.copy(txBytes = it.txBytes + n) }
    }
    fun addRx(n: Int) {
        if (n <= 0) return
        _state.flowUpdate { it.copy(rxBytes = it.rxBytes + n) }
    }
    fun checks(list: List<Diagnostics.Check>) = update { it.copy(checks = list, checksLoading = false) }
    fun checksLoading(loading: Boolean) = update { it.copy(checksLoading = loading) }
    fun captive(on: Boolean) = update { it.copy(captiveFix = on) }
    fun keepAlive(on: Boolean) = update { it.copy(keepAlive = on) }
    fun companionRestarting(restarting: Boolean) = update { it.copy(companionRestarting = restarting) }
    fun companionStatus(status: String) = update { it.copy(companionStatus = status) }
    fun autoHealCompanion(on: Boolean) = update { it.copy(autoHealCompanion = on) }
    fun watch(name: String) = update { it.copy(watchName = name) }
}

package io.github.bqj6666.bluetunnel.ui

import io.github.bqj6666.bluetunnel.Diagnostics

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** 界面只订阅这个状态，服务负责更新 */
object TunnelState {

    enum class Phase { IDLE, CONNECTING, CONNECTED, ERROR }

    data class Snapshot(
        val phase: Phase = Phase.IDLE,
        val detail: String = "",
        val activeStreams: Int = 0,
        val proxy: String = "127.0.0.1:7890",
        val shizuku: String = "未运行",
        val lastHandshakeMs: Long = -1,
        val txBytes: Long = 0,
        val rxBytes: Long = 0,
        val checks: List<Diagnostics.Check> = emptyList(),
        val captiveFix: Boolean = false,
        val watchName: String = ""
    )

    private val _state = MutableStateFlow(Snapshot())
    val state: StateFlow<Snapshot> = _state

    @Volatile private var app: android.content.Context? = null

    /** 进程启动时挂上下文，之后每次状态变化都落盘，供重开应用时秒显真实状态 */
    fun attach(ctx: android.content.Context) {
        app = ctx.applicationContext
        runCatching { restore() }
    }

    fun update(block: (Snapshot) -> Snapshot) {
        val next = block(_state.value)
        _state.value = next
        app?.let { c ->
            c.getSharedPreferences("bluetunnel", 0).edit()
                .putString("st_phase", next.phase.name)
                .putString("st_detail", next.detail)
                .putInt("st_streams", next.activeStreams)
                .putString("st_watch", next.watchName)
                .putLong("st_ts", System.currentTimeMillis())
                .apply()
        }
    }

    /** 从落盘快照恢复；服务没在跑就退回 IDLE，避免显示假的“已连接” */
    fun restore() {
        val c = app ?: return
        val p = c.getSharedPreferences("bluetunnel", 0)
        val phase = runCatching {
            Phase.valueOf(p.getString("st_phase", "IDLE") ?: "IDLE")
        }.getOrDefault(Phase.IDLE)
        val ts = p.getLong("st_ts", 0L)
        val fresh = System.currentTimeMillis() - ts < 15000L
        val alive = runCatching {
            val am = c.getSystemService(android.content.Context.ACTIVITY_SERVICE)
                as android.app.ActivityManager
            am.getRunningServices(Int.MAX_VALUE).any {
                it.service.packageName == c.packageName
            }
        }.getOrDefault(false)
        // 只有“服务在跑 + 快照是 15 秒内的新鲜数据”才沿用，避免显示假的已连接
        val trusted = alive && fresh
        _state.value = _state.value.copy(
            phase = if (trusted) phase else Phase.IDLE,
            detail = if (trusted) p.getString("st_detail", "") ?: "" else "服务已启动，正在同步状态",
            activeStreams = if (trusted) p.getInt("st_streams", 0) else 0,
            watchName = p.getString("st_watch", "") ?: ""   // 设备名不随时间失效，始终保留上次连接的设备
        )
    }

    fun phase(p: Phase, detail: String = "") = update { it.copy(phase = p, detail = detail) }
    fun streams(n: Int) = update { it.copy(activeStreams = n) }
    fun handshake(ms: Long) = update { it.copy(lastHandshakeMs = ms) }
    fun shizuku(text: String) = update { it.copy(shizuku = text) }
    fun addTx(n: Int) = update { it.copy(txBytes = it.txBytes + n) }
    fun addRx(n: Int) = update { it.copy(rxBytes = it.rxBytes + n) }
    fun checks(list: List<Diagnostics.Check>) = update { it.copy(checks = list) }
    fun captive(on: Boolean) = update { it.copy(captiveFix = on) }
    fun watch(name: String) = update { it.copy(watchName = name) }
}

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

    fun update(block: (Snapshot) -> Snapshot) {
        _state.value = block(_state.value)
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

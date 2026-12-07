package io.github.bqj6666.bluetunnel.ui.wear

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.OutlinedButton
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import io.github.bqj6666.bluetunnel.BuildConfig
import io.github.bqj6666.bluetunnel.ShizukuBridge
import io.github.bqj6666.bluetunnel.ui.TunnelState

private const val PREFS = "bluetunnel"

/** 手表端：三页（概览 / 设置 / 关于），Wear Material 3 */
@Composable
fun WearScreen(
    onStart: () -> Unit,
    onStop: () -> Unit,
    onHeal: () -> Unit,
    onRequestShizuku: () -> Unit
) {
    val ctx = LocalContext.current
    val s by TunnelState.state.collectAsState()
    var page by remember { mutableIntStateOf(0) }

    AppScaffold {
        ScreenScaffold {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    PageTab("概览", page == 0) { page = 0 }
                    PageTab("设置", page == 1) { page = 1 }
                    PageTab("关于", page == 2) { page = 2 }
                }
                when (page) {
                    0 -> Overview(s, onStart, onStop, onHeal)
                    1 -> Settings(s, ctx, onRequestShizuku)
                    else -> About()
                }
            }
        }
    }
}

@Composable
private fun PageTab(label: String, selected: Boolean, onClick: () -> Unit) {
    if (selected) {
        Button(onClick = onClick) { Text(label, style = MaterialTheme.typography.labelMedium) }
    } else {
        OutlinedButton(onClick = onClick) { Text(label, style = MaterialTheme.typography.labelMedium) }
    }
}

@Composable
private fun Overview(
    s: TunnelState.Snapshot,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onHeal: () -> Unit
) {
    Text(
        text = when (s.phase) {
            TunnelState.Phase.CONNECTED -> "已连接"
            TunnelState.Phase.CONNECTING -> "连接中"
            TunnelState.Phase.ERROR -> "异常"
            else -> "未连接"
        },
        style = MaterialTheme.typography.titleLarge,
        textAlign = TextAlign.Center
    )
    Text("连接 ${s.activeStreams}", style = MaterialTheme.typography.bodySmall)
    Text(
        "↑${fmt(s.txBytes)} ↓${fmt(s.rxBytes)}",
        style = MaterialTheme.typography.bodySmall
    )
    Button(onClick = onStart, modifier = Modifier.fillMaxWidth()) { Text("启动") }
    OutlinedButton(onClick = onStop, modifier = Modifier.fillMaxWidth()) { Text("停止") }
    OutlinedButton(onClick = onHeal, modifier = Modifier.fillMaxWidth()) { Text("修复通道") }
}

@Composable
private fun Settings(
    s: TunnelState.Snapshot,
    ctx: Context,
    onRequestShizuku: () -> Unit
) {
    val prefs = remember { ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    var captive by remember { mutableStateOf(prefs.getBoolean("captive_fix", false)) }
    val granted = s.shizuku == "已授权"

    Button(onClick = onRequestShizuku, enabled = !granted, modifier = Modifier.fillMaxWidth()) {
        Text(if (granted) "Shizuku 已授权" else "授权 Shizuku", style = MaterialTheme.typography.labelMedium)
    }
    OutlinedButton(
        enabled = granted,
        onClick = {
            captive = !captive
            prefs.edit().putBoolean("captive_fix", captive).apply()
            TunnelState.captive(captive)
            if (captive) ShizukuBridge.fixCaptivePortal()
        },
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            if (granted) "门户修正：${if (captive) "开" else "关"}" else "门户修正：需授权",
            style = MaterialTheme.typography.labelMedium
        )
    }
    Text("Shizuku：${s.shizuku}", style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun About() {
    Text("BlueTunnel", style = MaterialTheme.typography.titleMedium)
    Text("v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall)
    Text(
        "蓝牙隧道 · MIT",
        style = MaterialTheme.typography.bodySmall,
        textAlign = TextAlign.Center
    )
    Text(
        "io.github.bqj6666.bluetunnel",
        style = MaterialTheme.typography.bodySmall,
        textAlign = TextAlign.Center
    )
}

private fun fmt(n: Long): String = when {
    n < 1024 -> "$n B"
    n < 1024 * 1024 -> "%.0f KB".format(n / 1024.0)
    else -> "%.1f MB".format(n / 1024.0 / 1024.0)
}

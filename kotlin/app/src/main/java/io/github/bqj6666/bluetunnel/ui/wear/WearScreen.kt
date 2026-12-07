package io.github.bqj6666.bluetunnel.ui.wear

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.AutoCenteringParams
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.PositionIndicator
import androidx.wear.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import io.github.bqj6666.bluetunnel.BuildConfig
import io.github.bqj6666.bluetunnel.ShizukuBridge
import io.github.bqj6666.bluetunnel.ui.TunnelState

private const val PREFS = "bluetunnel"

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
    val listState = rememberScalingLazyListState()

    val prefs = remember { ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    var captive by remember { mutableStateOf(prefs.getBoolean("captive_fix", false)) }
    val granted = s.shizuku == "已授权"

    AppScaffold {
        Box(Modifier.fillMaxSize()) {
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 32.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            autoCentering = AutoCenteringParams(itemIndex = 0)
        ) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    val icons = listOf(Icons.Outlined.Home, Icons.Outlined.Settings, Icons.Outlined.Info)
                    icons.forEachIndexed { i, icon ->
                        if (i == page) {
                            Button(onClick = { page = i }) { Icon(icon, contentDescription = null) }
                        } else {
                            FilledTonalButton(onClick = { page = i }) { Icon(icon, contentDescription = null) }
                        }
                    }
                }
            }

            when (page) {
                0 -> {
                    item {
                        Text(
                            when (s.phase) {
                                TunnelState.Phase.CONNECTED -> "已连接"
                                TunnelState.Phase.CONNECTING -> "连接中"
                                TunnelState.Phase.ERROR -> "异常"
                                else -> "未连接"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    item {
                        Text(
                            "连接 ${s.activeStreams} · ↑${fmt(s.txBytes)} ↓${fmt(s.rxBytes)}",
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    item {
                        Button(onClick = onHeal, modifier = Modifier.fillMaxWidth()) { Text("修复通道") }
                    }
                    item {
                        FilledTonalButton(onClick = onStart, modifier = Modifier.fillMaxWidth()) {
                            Text("重启服务")
                        }
                    }
                }

                1 -> {
                    item {
                        Button(
                            onClick = onRequestShizuku,
                            enabled = !granted,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (granted) "Shizuku 已授权" else "授权 Shizuku") }
                    }
                    item {
                        Button(
                            enabled = granted,
                            onClick = {
                                captive = !captive
                                prefs.edit().putBoolean("captive_fix", captive).apply()
                                TunnelState.captive(captive)
                                if (captive) ShizukuBridge.fixCaptivePortal()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (granted) "门户修正：${if (captive) "开" else "关"}" else "门户修正：需授权") }
                    }
                }

                else -> {
                    item {
                        Text("BlueTunnel v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleSmall)
                    }
                    item {
                        Text(
                            "io.github.bqj6666.bluetunnel",
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    item {
                        Text(
                            "蓝牙隧道 · MIT",
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
            PositionIndicator(
                scalingLazyListState = listState,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 2.dp)
            )
        }
    }
}

private fun fmt(n: Long): String = when {
    n < 1024 -> "$n B"
    n < 1024 * 1024 -> "%.0f KB".format(n / 1024.0)
    else -> "%.1f MB".format(n / 1024.0 / 1024.0)
}

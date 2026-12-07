package io.github.bqj6666.bluetunnel.ui.phone

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.unit.dp
import io.github.bqj6666.bluetunnel.Diagnostics
import io.github.bqj6666.bluetunnel.ShizukuBridge
import io.github.bqj6666.bluetunnel.ui.TunnelState

private const val PREFS = "bluetunnel"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhoneScreen(
    onStart: () -> Unit,
    onStop: () -> Unit,
    onRequestShizuku: () -> Unit,
    onHeal: () -> Unit
) {
    val ctx = LocalContext.current
    val s by TunnelState.state.collectAsState()
    var page by remember { mutableIntStateOf(0) }
    val prefs = remember { ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }

    val titles = listOf("概览", "网络体检", "设置")
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        topBar = {
            TopAppBar(
                title = { Text("BlueTunnel · ${titles[page]}") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                )
            )
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                NavigationBarItem(
                    selected = page == 0,
                    onClick = { page = 0 },
                    icon = { Icon(Icons.Outlined.Home, null) },
                    label = { Text("概览") }
                )
                NavigationBarItem(
                    selected = page == 1,
                    onClick = { page = 1 },
                    icon = { Icon(Icons.Outlined.Build, null) },
                    label = { Text("体检") }
                )
                NavigationBarItem(
                    selected = page == 2,
                    onClick = { page = 2 },
                    icon = { Icon(Icons.Outlined.Settings, null) },
                    label = { Text("设置") }
                )
            }
        }
    ) { pad ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(pad)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (page) {
                0 -> OverviewPage(s, onStart, onStop, onHeal)
                1 -> DiagnosticsPage(s)
                else -> SettingsPage(s, prefs, onRequestShizuku)
            }
        }
    }
}

@Composable
private fun OverviewPage(
    s: TunnelState.Snapshot,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onHeal: () -> Unit
) {
    StatusCard(s)
    ElevatedCard(Modifier.fillMaxWidth()) {
        ListItem(
            leadingContent = { Icon(Icons.Outlined.Dns, null) },
            headlineContent = { Text("系统代理") },
            supportingContent = { Text(s.proxy) }
        )
        ListItem(
            leadingContent = { Icon(Icons.Outlined.Speed, null) },
            headlineContent = { Text("活跃连接") },
            supportingContent = { Text(s.activeStreams.toString()) }
        )
        ListItem(
            leadingContent = { Icon(Icons.Outlined.Bluetooth, null) },
            headlineContent = { Text("流量 上行 / 下行") },
            supportingContent = { Text("${fmt(s.txBytes)} / ${fmt(s.rxBytes)}") }
        )
        ListItem(
            leadingContent = { Icon(Icons.Outlined.Settings, null) },
            headlineContent = { Text("最近握手") },
            supportingContent = {
                Text(if (s.lastHandshakeMs >= 0) "${s.lastHandshakeMs} ms" else "暂无数据")
            }
        )
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(onClick = onStart, modifier = Modifier.weight(1f)) {
            Icon(Icons.Outlined.PlayArrow, null, Modifier.size(18.dp))
            Spacer(Modifier.size(8.dp))
            Text("启动")
        }
        OutlinedButton(onClick = onStop, modifier = Modifier.weight(1f)) {
            Icon(Icons.Outlined.PowerSettingsNew, null, Modifier.size(18.dp))
            Spacer(Modifier.size(8.dp))
            Text("停止")
        }
    }
    OutlinedButton(onClick = onHeal, modifier = Modifier.fillMaxWidth()) { Text("修复蓝牙通道") }
}

@Composable
private fun DiagnosticsPage(s: TunnelState.Snapshot) {
    var busy by remember { mutableStateOf(false) }
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 8.dp)) {
            Text(
                "网络体检",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
            )
            if (s.checks.isEmpty()) {
                Text(
                    "点下方按钮运行（需要 Shizuku 授权）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                )
            }
            s.checks.forEach { c ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(c.title, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        c.detail,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (c.ok) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.error
                    )
                }
            }
            FilledTonalButton(
                onClick = {
                    busy = true
                    Thread {
                        TunnelState.checks(Diagnostics.run(false))
                        busy = false
                    }.start()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                enabled = !busy
            ) { Text(if (busy) "检查中…" else "重新体检") }
        }
    }
}

@Composable
private fun SettingsPage(
    s: TunnelState.Snapshot,
    prefs: android.content.SharedPreferences,
    onRequestShizuku: () -> Unit
) {
    var captive by remember { mutableStateOf(prefs.getBoolean("captive_fix", false)) }
    val granted = s.shizuku == "已授权"

    ElevatedCard(Modifier.fillMaxWidth()) {
        ListItem(
            leadingContent = { Icon(Icons.Outlined.Settings, null) },
            headlineContent = { Text("Shizuku") },
            supportingContent = { Text(if (granted) "已授权，可用于体检与自愈" else "未授权") },
            trailingContent = {
                FilledTonalButton(onClick = onRequestShizuku, enabled = !granted) {
                    Text(if (granted) "已授权" else "授权")
                }
            }
        )
        ListItem(
            leadingContent = { Icon(Icons.Outlined.Dns, null) },
            headlineContent = { Text("门户检测修正") },
            supportingContent = { Text("把强制门户检测地址改成可直连的 204 地址，避免误判无网络") },
            trailingContent = {
                Switch(
                    checked = captive,
                    onCheckedChange = { on ->
                        captive = on
                        prefs.edit().putBoolean("captive_fix", on).apply()
                        TunnelState.captive(on)
                        if (on) ShizukuBridge.fixCaptivePortal()
                    }
                )
            }
        )
    }
}

private fun fmt(n: Long): String = when {
    n < 1024 -> "$n B"
    n < 1024 * 1024 -> "%.1f KB".format(n / 1024.0)
    else -> "%.1f MB".format(n / 1024.0 / 1024.0)
}

@Composable
private fun StatusCard(s: TunnelState.Snapshot) {
    val label = when (s.phase) {
        TunnelState.Phase.CONNECTED -> "已连接"
        TunnelState.Phase.CONNECTING -> "连接中"
        TunnelState.Phase.ERROR -> "连接异常"
        else -> "未连接"
    }
    val tint = when (s.phase) {
        TunnelState.Phase.CONNECTED -> MaterialTheme.colorScheme.primary
        TunnelState.Phase.CONNECTING -> MaterialTheme.colorScheme.tertiary
        TunnelState.Phase.ERROR -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.outline
    }
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (s.phase == TunnelState.Phase.CONNECTING) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Surface(color = tint, shape = CircleShape, modifier = Modifier.size(12.dp)) {}
                }
                Spacer(Modifier.size(12.dp))
                Text(label, style = MaterialTheme.typography.titleLarge)
            }
            if (s.detail.isNotBlank()) {
                Text(
                    s.detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (s.phase == TunnelState.Phase.CONNECTING) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
    }
}

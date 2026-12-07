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
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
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
import io.github.bqj6666.bluetunnel.BuildConfig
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
    val titles = listOf("概览", "设置", "关于")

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
                    icon = { Icon(Icons.Outlined.Settings, null) },
                    label = { Text("设置") }
                )
                NavigationBarItem(
                    selected = page == 2,
                    onClick = { page = 2 },
                    icon = { Icon(Icons.Outlined.Info, null) },
                    label = { Text("关于") }
                )
            }
        }
    ) { pad ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(pad)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (page) {
                0 -> OverviewActions(s, onStart, onStop)
                1 -> SettingsPage(s, ctx, onRequestShizuku)
                else -> AboutPage()
            }
        }
    }
}

@Composable
private fun OverviewActions(s: TunnelState.Snapshot, onStart: () -> Unit, onStop: () -> Unit) {
    StatusCard(s)
    ElevatedCard(Modifier.fillMaxWidth()) {
        ListItem(
            leadingContent = { Icon(Icons.Outlined.Dns, null) },
            headlineContent = { Text("手表代理地址") },
            supportingContent = { Text(s.proxy) }
        )
        ListItem(
            leadingContent = { Icon(Icons.Outlined.Speed, null) },
            headlineContent = { Text("活跃连接") },
            supportingContent = { Text(s.activeStreams.toString()) }
        )
        ListItem(
            leadingContent = { Icon(Icons.Outlined.Bluetooth, null) },
            headlineContent = { Text("上行 / 下行") },
            supportingContent = { Text("${fmt(s.txBytes)} / ${fmt(s.rxBytes)}") }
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
}

@Composable
private fun SettingsPage(
    s: TunnelState.Snapshot,
    ctx: Context,
    onRequestShizuku: () -> Unit
) {
    val prefs = remember { ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    val granted = s.shizuku == "已授权"
    var captive by remember { mutableStateOf(prefs.getBoolean("captive_fix", false)) }
    var themeMode by remember { mutableIntStateOf(prefs.getInt("theme_mode", 0)) }

    ElevatedCard(Modifier.fillMaxWidth()) {
        ListItem(
            leadingContent = { Icon(Icons.Outlined.Settings, null) },
            headlineContent = { Text("Shizuku") },
            supportingContent = { Text(if (granted) "已授权" else "未授权") },
            trailingContent = {
                FilledTonalButton(onClick = onRequestShizuku, enabled = !granted) {
                    Text(if (granted) "已授权" else "授权")
                }
            }
        )
        ListItem(
            leadingContent = { Icon(Icons.Outlined.Settings, null) },
            headlineContent = { Text("主题") },
            supportingContent = {
                Text(listOf("跟随系统", "浅色", "深色")[themeMode])
            },
            trailingContent = {
                FilledTonalButton(onClick = {
                    themeMode = (themeMode + 1) % 3
                    prefs.edit().putInt("theme_mode", themeMode).apply()
                    (ctx as? android.app.Activity)?.recreate()
                }) { Text("切换") }
            }
        )
        ListItem(
            leadingContent = { Icon(Icons.Outlined.Dns, null) },
            headlineContent = { Text("手表门户检测修正") },
            supportingContent = {
                Text(if (granted) "由手表端执行（设置项持久化）" else "需要 Shizuku 授权后才能开启")
            },
            trailingContent = {
                Switch(
                    enabled = granted,
                    checked = captive,
                    onCheckedChange = { on ->
                        captive = on
                        prefs.edit().putBoolean("captive_fix", on).apply()
                        TunnelState.captive(on)
                        ShizukuBridge.fixCaptivePortal()
                    }
                )
            }
        )
    }
}

@Composable
private fun AboutPage() {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("BlueTunnel", style = MaterialTheme.typography.headlineSmall)
            Text(
                "版本 ${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）",
                style = MaterialTheme.typography.bodyMedium
            )
            Text("包名 io.github.bqj6666.bluetunnel", style = MaterialTheme.typography.bodySmall)
            Text(
                "蓝牙隧道：把手机的 VPN 出口借给手表，无需 Wi-Fi 与热点。",
                style = MaterialTheme.typography.bodyMedium
            )
            Text("协议：帧多路复用（OPEN/DATA/CLOSE/PING/PONG）", style = MaterialTheme.typography.bodySmall)
            Text("许可：MIT · github.com/bqj6666/bt-pipe", style = MaterialTheme.typography.bodySmall)
        }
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

package io.github.bqj6666.bluetunnel.ui.phone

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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.bqj6666.bluetunnel.ui.TunnelState

/** 手机端：Material 3 标准组件（TopAppBar + ElevatedCard + ListItem） */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhoneScreen(
    onStart: () -> Unit,
    onStop: () -> Unit,
    onRequestShizuku: () -> Unit
) {
    val s by TunnelState.state.collectAsState()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        topBar = {
            TopAppBar(
                title = { Text("BlueTunnel") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                )
            )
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
            StatusCard(s)

            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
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
                    headlineContent = { Text("最近握手") },
                    supportingContent = {
                        Text(if (s.lastHandshakeMs >= 0) "${s.lastHandshakeMs} ms" else "暂无数据")
                    }
                )
                ListItem(
                    leadingContent = { Icon(Icons.Outlined.Settings, null) },
                    headlineContent = { Text("Shizuku 状态") },
                    supportingContent = { Text(s.shizuku) }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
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

            FilledTonalButton(onClick = onRequestShizuku, modifier = Modifier.fillMaxWidth()) {
                Text("请求 Shizuku 权限")
            }
        }
    }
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

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (s.phase == TunnelState.Phase.CONNECTING) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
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
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

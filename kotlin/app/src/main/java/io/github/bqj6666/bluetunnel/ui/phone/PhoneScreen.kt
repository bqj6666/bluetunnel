package io.github.bqj6666.bluetunnel.ui.phone

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.bqj6666.bluetunnel.ui.TunnelState

/** 手机端：Material 3 界面 */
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
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StatusCard(s)
            InfoCard(s)
            Actions(onStart, onStop, onRequestShizuku)
        }
    }
}

@Composable
private fun StatusCard(s: TunnelState.Snapshot) {
    val (label, tint) = when (s.phase) {
        TunnelState.Phase.CONNECTED -> "已连接" to MaterialTheme.colorScheme.primary
        TunnelState.Phase.CONNECTING -> "连接中" to MaterialTheme.colorScheme.tertiary
        TunnelState.Phase.ERROR -> "异常" to MaterialTheme.colorScheme.error
        else -> "未连接" to MaterialTheme.colorScheme.onSurfaceVariant
    }
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(color = tint, shape = CircleShape, modifier = Modifier.size(12.dp)) {}
            Spacer(Modifier.size(12.dp))
            Column {
                Text(label, style = MaterialTheme.typography.headlineSmall)
                if (s.detail.isNotBlank()) {
                    Text(
                        s.detail,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun InfoCard(s: TunnelState.Snapshot) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 8.dp)) {
            InfoRow("系统代理", s.proxy)
            InfoRow("活跃连接", s.activeStreams.toString())
            InfoRow("最近握手", if (s.lastHandshakeMs >= 0) "${s.lastHandshakeMs} ms" else "—")
            InfoRow("Shizuku", s.shizuku)
        }
    }
}

@Composable
private fun Actions(onStart: () -> Unit, onStop: () -> Unit, onRequestShizuku: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onStart, modifier = Modifier.weight(1f)) { Text("启动服务") }
            OutlinedButton(onClick = onStop, modifier = Modifier.weight(1f)) { Text("停止") }
        }
        FilledTonalButton(onClick = onRequestShizuku, modifier = Modifier.fillMaxWidth()) {
            Text("请求 Shizuku 权限")
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

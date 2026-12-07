package io.github.bqj6666.bluetunnel.ui.phone

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.bqj6666.bluetunnel.ui.TunnelState

/**
 * 手机端界面：Material 3。
 * 后续升级到 M3 Expressive 只需替换为 MaterialExpressiveTheme 与 expressive 组件。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhoneScreen(
    onStart: () -> Unit,
    onStop: () -> Unit,
    onRequestShizuku: () -> Unit
) {
    val s by TunnelState.state.collectAsState()

    Scaffold(
        topBar = { TopAppBar(title = { Text("BT Pipe") }) }
    ) { pad ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(pad)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("连接状态", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(s.phase.name, style = MaterialTheme.typography.headlineSmall)
                    if (s.detail.isNotBlank()) {
                        Text(s.detail, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    InfoRow("系统代理", s.proxy)
                    InfoRow("活跃连接", s.activeStreams.toString())
                    InfoRow("最近握手", if (s.lastHandshakeMs >= 0) "${s.lastHandshakeMs} ms" else "-")
                    InfoRow("Shizuku", s.shizuku)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = onStart) { Text("启动") }
                OutlinedButton(onClick = onStop) { Text("停止") }
                OutlinedButton(onClick = onRequestShizuku) { Text("Shizuku") }
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

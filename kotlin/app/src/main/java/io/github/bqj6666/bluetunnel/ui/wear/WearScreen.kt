package io.github.bqj6666.bluetunnel.ui.wear

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.OutlinedButton
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import io.github.bqj6666.bluetunnel.ui.TunnelState

/** 手表端：Wear Material 3 圆屏布局 */
@Composable
fun WearScreen(
    onStart: () -> Unit,
    onStop: () -> Unit,
    onHeal: () -> Unit
) {
    val s by TunnelState.state.collectAsState()

    AppScaffold {
        ScreenScaffold {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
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
                Text("连接 ${s.activeStreams}", style = MaterialTheme.typography.bodyMedium)
                if (s.lastHandshakeMs >= 0) {
                    Text("${s.lastHandshakeMs}ms", style = MaterialTheme.typography.bodySmall)
                }
                Button(onClick = onStart, modifier = Modifier.fillMaxWidth()) { Text("启动") }
                OutlinedButton(onClick = onStop, modifier = Modifier.fillMaxWidth()) { Text("停止") }
                OutlinedButton(onClick = onHeal, modifier = Modifier.fillMaxWidth()) { Text("修复通道") }
            }
        }
    }
}

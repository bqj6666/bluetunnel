package io.github.bqj6666.bluetunnel.ui.phone

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import io.github.bqj6666.bluetunnel.ui.TunnelState

/** 手机端：官方 Material 3 结构（LargeTopAppBar + ListItem + 官方图标） */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhoneScreen(
    onStart: () -> Unit,
    onStop: () -> Unit,
    onRequestShizuku: () -> Unit
) {
    val s by TunnelState.state.collectAsState()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text("BlueTunnel") },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.largeTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            )
        }
    ) { pad ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(pad),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            item { StatusHeader(s) }

            items(
                listOf(
                    Triple(Icons.Outlined.Dns, "系统代理", s.proxy),
                    Triple(Icons.Outlined.Speed, "活跃连接", s.activeStreams.toString()),
                    Triple(
                        Icons.Outlined.Bluetooth, "最近握手",
                        if (s.lastHandshakeMs >= 0) "${s.lastHandshakeMs} ms" else "—"
                    ),
                    Triple(Icons.Outlined.Settings, "Shizuku", s.shizuku)
                )
            ) { (icon, label, value) ->
                ListItem(
                    headlineContent = { Text(label) },
                    supportingContent = { Text(value) },
                    leadingContent = { Icon(icon, contentDescription = null) }
                )
            }

            item {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(onClick = onStart, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.PlayArrow, null, Modifier.size(18.dp))
                            Spacer(Modifier.size(8.dp))
                            Text("启动服务")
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
    }
}

@Composable
private fun StatusHeader(s: TunnelState.Snapshot) {
    val (label, tint) = when (s.phase) {
        TunnelState.Phase.CONNECTED -> "已连接" to MaterialTheme.colorScheme.primary
        TunnelState.Phase.CONNECTING -> "连接中" to MaterialTheme.colorScheme.tertiary
        TunnelState.Phase.ERROR -> "异常" to MaterialTheme.colorScheme.error
        else -> "未连接" to MaterialTheme.colorScheme.outline
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (s.phase == TunnelState.Phase.CONNECTING) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        } else {
            Surface(color = tint, shape = CircleShape, modifier = Modifier.size(12.dp)) {}
        }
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

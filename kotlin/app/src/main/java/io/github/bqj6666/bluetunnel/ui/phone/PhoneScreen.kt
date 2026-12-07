package io.github.bqj6666.bluetunnel.ui.phone

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.ui.graphics.vector.ImageVector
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.bqj6666.bluetunnel.BuildConfig
import io.github.bqj6666.bluetunnel.ShizukuBridge
import io.github.bqj6666.bluetunnel.ui.TunnelState

private const val PREFS = "bluetunnel"

// FxxkMoondrop 规格：卡片 28dp、页面左右 16dp、卡片内 20dp
private val CARD_SHAPE = RoundedCornerShape(28.dp)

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
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val titles = listOf("概览", "设置", "关于")

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        topBar = {
            LargeTopAppBar(
                title = { Text(titles[page]) },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.largeTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                )
            )
        },
        bottomBar = {
            // 复刻 FxxkMoondrop：底部居中的悬浮胶囊，内边距 8dp、圆角 28dp、距底 24dp
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                Row(
                    modifier = Modifier
                        .background(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(28.dp)
                        )
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NavCell(Icons.Outlined.Home, "概览", page == 0) { page = 0 }
                    NavCell(Icons.Outlined.Settings, "设置", page == 1) { page = 1 }
                    NavCell(Icons.Outlined.Info, "关于", page == 2) { page = 2 }
                }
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
                0 -> Overview(s, onStart, onStop, onHeal)
                1 -> SettingsPage(s, ctx, onRequestShizuku)
                else -> About()
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 8.dp, top = 8.dp, bottom = 2.dp)
    )
}

@Composable
private fun Overview(
    s: TunnelState.Snapshot,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onHeal: () -> Unit
) {
    Card(
        shape = CARD_SHAPE,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        border = androidx.compose.foundation.BorderStroke(
            1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusDot(s)
                Spacer(Modifier.size(12.dp))
                Text(
                    when (s.phase) {
                        TunnelState.Phase.CONNECTED -> "已连接"
                        TunnelState.Phase.CONNECTING -> "连接中"
                        TunnelState.Phase.ERROR -> "连接异常"
                        else -> "未连接"
                    },
                    style = MaterialTheme.typography.headlineSmall
                )
            }
            if (s.detail.isNotBlank()) {
                Text(
                    s.detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    SectionTitle("运行信息")
    Card(
        shape = CARD_SHAPE,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        border = androidx.compose.foundation.BorderStroke(
            1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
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
    }

    SectionTitle("操作")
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
    FilledTonalButton(onClick = onHeal, modifier = Modifier.fillMaxWidth()) { Text("修复蓝牙通道") }
}

@Composable
private fun SettingsPage(
    s: TunnelState.Snapshot,
    ctx: Context,
    onRequestShizuku: () -> Unit
) {
    val prefs = remember { ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    val granted = s.shizuku == "已授权"
    var themeMode by remember { mutableIntStateOf(prefs.getInt("theme_mode", 0)) }

    SectionTitle("权限")
    Card(
        shape = CARD_SHAPE,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        border = androidx.compose.foundation.BorderStroke(
            1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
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
    }

    SectionTitle("外观")
    Card(
        shape = CARD_SHAPE,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        border = androidx.compose.foundation.BorderStroke(
            1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        ListItem(
            leadingContent = { Icon(Icons.Outlined.Info, null) },
            headlineContent = { Text("主题") },
            supportingContent = { Text(listOf("跟随系统", "浅色", "深色")[themeMode]) },
            trailingContent = {
                FilledTonalButton(onClick = {
                    themeMode = (themeMode + 1) % 3
                    prefs.edit().putInt("theme_mode", themeMode).apply()
                    (ctx as? Activity)?.recreate()
                }) { Text("切换") }
            }
        )
    }

}

@Composable
private fun About() {
    Card(
        shape = CARD_SHAPE,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        border = androidx.compose.foundation.BorderStroke(
            1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("BlueTunnel", style = MaterialTheme.typography.headlineSmall)
            Text(
                "版本 ${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）",
                style = MaterialTheme.typography.bodyMedium
            )
            Text("包名 io.github.bqj6666.bluetunnel", style = MaterialTheme.typography.bodySmall)
            Text(
                "把手机 VPN 出口借给手表的蓝牙隧道，无需 Wi-Fi 与热点。",
                style = MaterialTheme.typography.bodyMedium
            )
            Text("帧协议 OPEN / DATA / CLOSE / PING / PONG", style = MaterialTheme.typography.bodySmall)
            Text("许可 MIT · github.com/bqj6666/bt-pipe", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun StatusDot(s: TunnelState.Snapshot) {
    val tint = when (s.phase) {
        TunnelState.Phase.CONNECTED -> MaterialTheme.colorScheme.primary
        TunnelState.Phase.CONNECTING -> MaterialTheme.colorScheme.tertiary
        TunnelState.Phase.ERROR -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.outline
    }
    if (s.phase == TunnelState.Phase.CONNECTING) {
        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
    } else {
        Surface(color = tint, shape = CircleShape, modifier = Modifier.size(12.dp)) {}
    }
}

private fun fmt(n: Long): String = when {
    n < 1024 -> "$n B"
    n < 1024 * 1024 -> "%.1f KB".format(n / 1024.0)
    else -> "%.1f MB".format(n / 1024.0 / 1024.0)
}

@Composable
private fun NavCell(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = androidx.compose.animation.core.tween(120),
        label = "press"
    )
    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = RoundedCornerShape(20.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer
        else androidx.compose.ui.graphics.Color.Transparent,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .height(40.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(24.dp))
            androidx.compose.animation.AnimatedVisibility(visible = selected) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(start = 6.dp)
                )
            }
        }
    }
}

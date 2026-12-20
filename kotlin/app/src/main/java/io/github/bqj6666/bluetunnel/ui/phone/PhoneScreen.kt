package io.github.bqj6666.bluetunnel.ui.phone

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.unit.sp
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
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            LargeTopAppBar(
                title = {
                    Text(
                        "BlueTunnel",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = 28.sp,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                            letterSpacing = androidx.compose.ui.unit.TextUnit.Unspecified
                        )
                    )
                },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.largeTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 20.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                Row(
                    modifier = Modifier
                        .background(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(28.dp)
                        )
                        .padding(8.dp),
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
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.24f),
                shape = CircleShape,
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        when (s.phase) {
                            TunnelState.Phase.CONNECTED -> "✓"
                            TunnelState.Phase.CONNECTING -> "…"
                            else -> "!"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
            Spacer(Modifier.size(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    when (s.phase) {
                        TunnelState.Phase.CONNECTED -> "运行中"
                        TunnelState.Phase.CONNECTING -> "连接中"
                        TunnelState.Phase.ERROR -> "异常"
                        else -> "未连接"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    s.detail.ifBlank { "BlueTunnel" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                )
            }
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(50)
            ) {
                Text(
                    if (s.watchName.isNotBlank()) s.watchName else "${s.activeStreams} 条连接",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }

    SectionTitle("运行信息")
    Card(
        shape = CARD_SHAPE,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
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
    val running = s.phase == TunnelState.Phase.CONNECTED ||
        s.phase == TunnelState.Phase.CONNECTING
    Button(
        onClick = { if (running) onStop() else onStart() },
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(
            if (running) Icons.Outlined.PowerSettingsNew else Icons.Outlined.PlayArrow,
            null, Modifier.size(18.dp)
        )
        Spacer(Modifier.size(8.dp))
        Text(if (running) "停止服务" else "启动服务")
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
    var themeMode by remember { mutableIntStateOf(prefs.getInt("theme_mode", 0)) }

    SectionTitle("权限")
    Card(
        shape = CARD_SHAPE,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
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
        modifier = Modifier.fillMaxWidth()
    ) {
        ListItem(
            leadingContent = { Icon(Icons.Outlined.Info, null) },
            headlineContent = { Text("主题") },
            supportingContent = { Text(listOf("跟随系统", "浅色", "深色")[themeMode]) },
            trailingContent = {
                var open by remember { mutableStateOf(false) }
                Box {
                    FilledTonalButton(onClick = { open = true }) {
                        Text(listOf("跟随系统", "浅色", "深色")[themeMode])
                    }
                    androidx.compose.material3.DropdownMenu(
                        expanded = open,
                        onDismissRequest = { open = false }
                    ) {
                        listOf("跟随系统", "浅色", "深色").forEachIndexed { i, label ->
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    open = false
                                    themeMode = i
                                    prefs.edit().putInt("theme_mode", i).apply()
                                    (ctx as? Activity)?.recreate()
                                }
                            )
                        }
                    }
                }
            }
        )
    }

}

@Composable
private fun About() {
    Card(
        shape = CARD_SHAPE,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "BlueTunnel",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Text(
                "蓝牙隧道 · 把手机 VPN 借给手表",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
            )
        }
    }

    SectionTitle("版本")
    Card(
        shape = CARD_SHAPE,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            AboutRow("版本号", "${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）")
            AboutRow("包名", "io.github.bqj6666.bluetunnel")
            AboutRow("协议", "OPEN / DATA / CLOSE / PING / PONG")
        }
    }

    SectionTitle("开源")
    Card(
        shape = CARD_SHAPE,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            AboutRow("许可", "MITNC-1.0")
            AboutRow("仓库", "github.com/bqj6666/bluetunnel")
        }
    }
}

@Composable
private fun AboutRow(label: String, value: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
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
        animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 1400f),
        label = "press"
    )
    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = RoundedCornerShape(20.dp),
        color = androidx.compose.animation.animateColorAsState(
            targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer
            else androidx.compose.ui.graphics.Color.Transparent,
            animationSpec = androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 3800f),
            label = "navCellColor"
        ).value,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .height(48.dp)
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

@Composable
private fun BottomItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Surface(
            color = if (selected) MaterialTheme.colorScheme.secondaryContainer
            else androidx.compose.ui.graphics.Color.Transparent,
            shape = RoundedCornerShape(50),
            modifier = Modifier.size(width = 48.dp, height = 32.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    icon, contentDescription = label,
                    tint = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Spacer(Modifier.size(2.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

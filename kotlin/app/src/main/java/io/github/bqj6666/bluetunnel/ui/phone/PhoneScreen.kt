package io.github.bqj6666.bluetunnel.ui.phone

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.BluetoothSearching
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarArrangement
import androidx.compose.material3.ShortNavigationBarDefaults
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.bqj6666.bluetunnel.BuildConfig
import io.github.bqj6666.bluetunnel.KeepAlive
import io.github.bqj6666.bluetunnel.ui.TunnelState

private val HERO_SHAPE = RoundedCornerShape(28.dp)
private val METRIC_SHAPE = RoundedCornerShape(22.dp)

private fun segmentedShape(index: Int, count: Int): Shape {
    val outer = 24.dp
    val inner = 6.dp
    return when {
        count <= 1 -> RoundedCornerShape(outer)
        index == 0 -> RoundedCornerShape(topStart = outer, topEnd = outer, bottomStart = inner, bottomEnd = inner)
        index == count - 1 -> RoundedCornerShape(topStart = inner, topEnd = inner, bottomStart = outer, bottomEnd = outer)
        else -> RoundedCornerShape(inner)
    }
}

private data class NavDestination(
    val title: String,
    val subtitle: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val Destinations = listOf(
    NavDestination(
        title = "BlueTunnel",
        subtitle = "纯蓝牙多路复用隧道",
        label = "概览",
        selectedIcon = Icons.Rounded.Home,
        unselectedIcon = Icons.Outlined.Home
    ),
    NavDestination(
        title = "设置",
        subtitle = "权限、保活与外观",
        label = "设置",
        selectedIcon = Icons.Rounded.Settings,
        unselectedIcon = Icons.Outlined.Settings
    ),
    NavDestination(
        title = "关于",
        subtitle = "版本信息与开源许可",
        label = "关于",
        selectedIcon = Icons.Rounded.Info,
        unselectedIcon = Icons.Outlined.Info
    )
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PhoneScreen(
    onStart: () -> Unit,
    onStop: () -> Unit,
    onHeal: () -> Unit,
    onRunDiagnostics: () -> Unit,
    onRequestShizuku: () -> Unit,
    onRequestBluetooth: () -> Unit,
    onThemeModeChange: (Int) -> Unit
) {
    val ctx = LocalContext.current
    val s by TunnelState.state.collectAsState()
    var page by rememberSaveable { mutableIntStateOf(0) }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val dest = Destinations[page]

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            LargeFlexibleTopAppBar(
                title = {
                    Text(
                        dest.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                subtitle = {
                    Text(
                        dest.subtitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            )
        },
        bottomBar = {
            ShortNavigationBar(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                arrangement = ShortNavigationBarArrangement.EqualWeight,
                windowInsets = ShortNavigationBarDefaults.windowInsets
            ) {
                Destinations.forEachIndexed { index, item ->
                    val selected = page == index
                    ShortNavigationBarItem(
                        selected = selected,
                        onClick = { page = index },
                        icon = {
                            Icon(
                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                contentDescription = item.label
                            )
                        },
                        label = { Text(item.label) }
                    )
                }
            }
        }
    ) { pad ->
        val fadeSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
        AnimatedContent(
            targetState = page,
            transitionSpec = {
                fadeIn(animationSpec = fadeSpec) togetherWith fadeOut(animationSpec = fadeSpec)
            },
            label = "tabTransition",
            modifier = Modifier
                .fillMaxSize()
                .padding(pad)
        ) { targetPage ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (targetPage) {
                    0 -> OverviewPage(
                        s = s,
                        onStart = onStart,
                        onStop = onStop,
                        onHeal = onHeal,
                        onRunDiagnostics = onRunDiagnostics,
                        onRequestBluetooth = onRequestBluetooth
                    )
                    1 -> SettingsPage(
                        s = s,
                        ctx = ctx,
                        onRequestShizuku = onRequestShizuku,
                        onRequestBluetooth = onRequestBluetooth,
                        onThemeModeChange = onThemeModeChange
                    )
                    else -> AboutPage()
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(
    text: String,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 4.dp, top = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
        )
        trailing?.invoke()
    }
}

@Composable
private fun SegmentedGroup(
    count: Int,
    content: @Composable (index: Int, shape: Shape) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        for (i in 0 until count) {
            content(i, segmentedShape(i, count))
        }
    }
}

@Composable
private fun SegmentedRowItem(
    shape: Shape,
    icon: ImageVector,
    headline: String,
    supporting: String? = null,
    iconTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    trailing: (@Composable () -> Unit)? = null
) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            leadingContent = {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(20.dp)
                    )
                }
            },
            supportingContent = supporting?.let {
                {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            },
            trailingContent = trailing
        ) {
            Text(
                headline,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun OverviewPage(
    s: TunnelState.Snapshot,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onHeal: () -> Unit,
    onRunDiagnostics: () -> Unit,
    onRequestBluetooth: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme

    val targetContainer = when {
        !s.serviceRunning -> colorScheme.surfaceContainerHighest
        s.phase == TunnelState.Phase.CONNECTED -> colorScheme.primaryContainer
        s.phase == TunnelState.Phase.CONNECTING -> colorScheme.tertiaryContainer
        s.phase == TunnelState.Phase.ERROR -> colorScheme.errorContainer
        else -> colorScheme.secondaryContainer
    }
    val targetContent = when {
        !s.serviceRunning -> colorScheme.onSurfaceVariant
        s.phase == TunnelState.Phase.CONNECTED -> colorScheme.onPrimaryContainer
        s.phase == TunnelState.Phase.CONNECTING -> colorScheme.onTertiaryContainer
        s.phase == TunnelState.Phase.ERROR -> colorScheme.onErrorContainer
        else -> colorScheme.onSecondaryContainer
    }
    val heroContainer by animateColorAsState(targetContainer, motion.slowEffectsSpec(), label = "heroBg")
    val heroContent by animateColorAsState(targetContent, motion.slowEffectsSpec(), label = "heroFg")

    val statusTitle = when {
        !s.serviceRunning -> "服务已停止"
        s.phase == TunnelState.Phase.CONNECTED -> "隧道已连接"
        s.phase == TunnelState.Phase.CONNECTING -> "正在连接"
        s.phase == TunnelState.Phase.ERROR -> "连接异常"
        else -> "等待手表连接"
    }
    val statusDetail = when {
        s.detail.isNotBlank() -> s.detail
        !s.serviceRunning -> "点击下方启动服务以监听蓝牙通道"
        s.phase == TunnelState.Phase.CONNECTED -> "RFCOMM 多路复用通道正常运行"
        else -> "保持手表 BlueTunnel 开启"
    }
    val badgeShape = when {
        !s.serviceRunning -> MaterialShapes.Circle.toShape()
        s.phase == TunnelState.Phase.CONNECTED -> MaterialShapes.Cookie9Sided.toShape()
        s.phase == TunnelState.Phase.CONNECTING -> MaterialShapes.SoftBurst.toShape()
        s.phase == TunnelState.Phase.ERROR -> MaterialShapes.Square.toShape()
        else -> MaterialShapes.Clover4Leaf.toShape()
    }
    val statusIcon = when {
        !s.serviceRunning -> Icons.Rounded.BluetoothDisabled
        s.phase == TunnelState.Phase.CONNECTED -> Icons.Rounded.BluetoothConnected
        s.phase == TunnelState.Phase.ERROR -> Icons.Rounded.ErrorOutline
        else -> Icons.AutoMirrored.Rounded.BluetoothSearching
    }

    // 英雄状态卡
    Card(
        shape = HERO_SHAPE,
        colors = CardDefaults.cardColors(
            containerColor = heroContainer,
            contentColor = heroContent
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(badgeShape)
                        .background(heroContent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (s.phase == TunnelState.Phase.CONNECTING && s.serviceRunning) {
                        LoadingIndicator(
                            modifier = Modifier.size(36.dp),
                            color = heroContent
                        )
                    } else {
                        Icon(
                            imageVector = statusIcon,
                            contentDescription = statusTitle,
                            tint = heroContent,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = statusTitle,
                        style = MaterialTheme.typography.headlineSmallEmphasized,
                        color = heroContent
                    )
                    Text(
                        text = statusDetail,
                        style = MaterialTheme.typography.bodyMedium,
                        color = heroContent.copy(alpha = 0.85f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (s.watchName.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = heroContent.copy(alpha = 0.12f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Watch,
                            contentDescription = null,
                            tint = heroContent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = s.watchName,
                            style = MaterialTheme.typography.labelLarge,
                            color = heroContent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { if (s.serviceRunning) onStop() else onStart() },
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Icon(
                        imageVector = if (s.serviceRunning) Icons.Rounded.PowerSettingsNew else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(if (s.serviceRunning) "停止服务" else "启动服务")
                }

                FilledTonalButton(
                    onClick = onHeal,
                    enabled = s.serviceRunning,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.heightIn(min = 50.dp),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("重建")
                }
            }
        }
    }

    // Android 12+ 蓝牙权限缺失提示
    if (!s.bluetoothGranted) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = colorScheme.errorContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = colorScheme.onErrorContainer
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "需要“附近设备”权限",
                        style = MaterialTheme.typography.titleSmall,
                        color = colorScheme.onErrorContainer
                    )
                    Text(
                        "未授予蓝牙连接权限时无法监听手表连接",
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onErrorContainer.copy(alpha = 0.85f)
                    )
                }
                FilledTonalButton(onClick = onRequestBluetooth) {
                    Text("授权")
                }
            }
        }
    }

    // 实时指标卡片
    SectionHeader("实时统计")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        MetricCard(
            label = "活跃连接",
            value = s.activeStreams.toString(),
            icon = Icons.Rounded.Speed,
            modifier = Modifier.weight(1f)
        )
        MetricCard(
            label = "上行",
            value = fmt(s.txBytes),
            icon = Icons.Rounded.ArrowUpward,
            modifier = Modifier.weight(1f)
        )
        MetricCard(
            label = "下行",
            value = fmt(s.rxBytes),
            icon = Icons.Rounded.ArrowDownward,
            modifier = Modifier.weight(1f)
        )
    }

    // 连接参数分组
    SectionHeader("通道信息")
    val infoItems = listOf(
        Triple(Icons.Rounded.Dns, "手表代理地址", s.proxy),
        Triple(
            Icons.Rounded.Watch,
            "配对设备",
            s.watchName.ifBlank { "尚未建立连接" }
        ),
        Triple(Icons.Rounded.Shield, "Shizuku 状态", s.shizuku)
    )
    SegmentedGroup(count = infoItems.size) { index, shape ->
        val (icon, title, value) = infoItems[index]
        SegmentedRowItem(
            shape = shape,
            icon = icon,
            headline = title,
            supporting = value,
            iconTint = colorScheme.primary
        )
    }

    // 网络体检（Shizuku 已授权时可用）
    val shizukuGranted = s.shizuku == "已授权"
    SectionHeader(
        text = "网络体检",
        trailing = {
            TextButton(
                onClick = onRunDiagnostics,
                enabled = shizukuGranted && !s.checksLoading
            ) {
                if (s.checksLoading) {
                    LoadingIndicator(modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text(if (shizukuGranted) "立即体检" else "需 Shizuku")
            }
        }
    )
    if (s.checks.isEmpty()) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = if (shizukuGranted) "点击“立即体检”检查蓝牙、代理、VPN 与门户检测状态"
                else "在“设置”中授权 Shizuku 后，可一键诊断网络状态",
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)
            )
        }
    } else {
        SegmentedGroup(count = s.checks.size) { index, shape ->
            val check = s.checks[index]
            SegmentedRowItem(
                shape = shape,
                icon = if (check.ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                iconTint = if (check.ok) colorScheme.primary else colorScheme.error,
                headline = check.title,
                supporting = check.detail
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MetricCard(
    label: String,
    value: String,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = METRIC_SHAPE,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SettingsPage(
    s: TunnelState.Snapshot,
    ctx: Context,
    onRequestShizuku: () -> Unit,
    onRequestBluetooth: () -> Unit,
    onThemeModeChange: (Int) -> Unit
) {
    val shizukuGranted = s.shizuku == "已授权"
    val themeLabels = listOf("跟随系统", "浅色", "深色")

    SectionHeader("权限与保活")
    SegmentedGroup(count = 3) { index, shape ->
        when (index) {
            0 -> SegmentedRowItem(
                shape = shape,
                icon = Icons.Rounded.Bluetooth,
                iconTint = if (s.bluetoothGranted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                headline = "附近设备权限",
                supporting = if (s.bluetoothGranted) "已授权，可建立 RFCOMM 连接" else "未授权，连接功能不可用",
                trailing = {
                    FilledTonalButton(onClick = onRequestBluetooth, enabled = !s.bluetoothGranted) {
                        Text(if (s.bluetoothGranted) "已授权" else "授权")
                    }
                }
            )
            1 -> SegmentedRowItem(
                shape = shape,
                icon = Icons.Rounded.Security,
                iconTint = if (shizukuGranted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                headline = "Shizuku",
                supporting = when (s.shizuku) {
                    "已授权" -> "已授权，可用于体检、保活与伴侣自愈"
                    "待授权" -> "服务已运行，等待授权"
                    else -> "未检测到 Shizuku 服务"
                },
                trailing = {
                    FilledTonalButton(
                        onClick = onRequestShizuku,
                        enabled = s.shizuku == "待授权"
                    ) {
                        Text(if (shizukuGranted) "已授权" else "授权")
                    }
                }
            )
            else -> SegmentedRowItem(
                shape = shape,
                icon = Icons.Rounded.Shield,
                iconTint = MaterialTheme.colorScheme.primary,
                headline = "免冻结保活",
                supporting = if (shizukuGranted) "启动时重放后台豁免、active 活跃档与 Doze 白名单"
                else "需先授权 Shizuku",
                trailing = {
                    Switch(
                        checked = s.keepAlive,
                        enabled = shizukuGranted,
                        onCheckedChange = { KeepAlive.setEnabled(ctx, it) }
                    )
                }
            )
        }
    }

    SectionHeader("外观")
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Palette,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column {
                    Text("主题模式", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "支持 Android 12+ 动态取色与即时切换",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // MD3E 官方连接式切换按钮组
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
            ) {
                themeLabels.forEachIndexed { index, label ->
                    ToggleButton(
                        checked = s.themeMode == index,
                        onCheckedChange = { onThemeModeChange(index) },
                        shapes = when (index) {
                            0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                            themeLabels.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .semantics { role = Role.RadioButton }
                    ) {
                        Text(label, maxLines = 1)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AboutPage() {
    Card(
        shape = HERO_SHAPE,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(MaterialShapes.Cookie9Sided.toShape())
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bluetooth,
                    contentDescription = "BlueTunnel",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(30.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "BlueTunnel",
                    style = MaterialTheme.typography.headlineSmallEmphasized
                )
                Text(
                    "纯蓝牙隧道 · 把手机 VPN 借给手表",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                )
                Spacer(Modifier.height(2.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.12f)
                ) {
                    Text(
                        "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }

    SectionHeader("版本信息")
    val versionItems = listOf(
        Triple(Icons.Rounded.Info, "版本号", "${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）"),
        Triple(Icons.Rounded.Code, "包名", "io.github.bqj6666.bluetunnel"),
        Triple(Icons.Rounded.Dns, "帧协议", "OPEN / DATA / CLOSE / PING / PONG")
    )
    SegmentedGroup(count = versionItems.size) { index, shape ->
        val (icon, label, value) = versionItems[index]
        SegmentedRowItem(
            shape = shape,
            icon = icon,
            headline = label,
            supporting = value,
            iconTint = MaterialTheme.colorScheme.primary
        )
    }

    SectionHeader("开源")
    val ossItems = listOf(
        Triple(Icons.Rounded.Gavel, "许可协议", "MITNC-1.0"),
        Triple(Icons.Rounded.Code, "源码仓库", "github.com/bqj6666/bluetunnel")
    )
    SegmentedGroup(count = ossItems.size) { index, shape ->
        val (icon, label, value) = ossItems[index]
        SegmentedRowItem(
            shape = shape,
            icon = icon,
            headline = label,
            supporting = value,
            iconTint = MaterialTheme.colorScheme.primary
        )
    }
}

private fun fmt(n: Long): String = when {
    n < 1024 -> "$n B"
    n < 1024 * 1024 -> "%.1f KB".format(n / 1024.0)
    else -> "%.1f MB".format(n / 1024.0 / 1024.0)
}

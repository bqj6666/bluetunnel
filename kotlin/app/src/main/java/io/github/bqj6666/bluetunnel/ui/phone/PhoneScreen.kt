package io.github.bqj6666.bluetunnel.ui.phone

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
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
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarArrangement
import androidx.compose.material3.ShortNavigationBarDefaults
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.bqj6666.bluetunnel.BuildConfig
import io.github.bqj6666.bluetunnel.CompanionHealer
import io.github.bqj6666.bluetunnel.KeepAlive
import io.github.bqj6666.bluetunnel.ui.TunnelState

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
        subtitle = "权限、自愈与外观",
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
    darkTheme: Boolean,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onHeal: () -> Unit,
    onRestartCompanion: () -> Unit,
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

    val colorScheme = MaterialTheme.colorScheme
    // Android 16 / MD3E 官方表面层级
    val canvasColor = if (darkTheme) colorScheme.surface else colorScheme.surfaceContainer
    val itemContainerColor = if (darkTheme) colorScheme.surfaceContainer else colorScheme.surfaceContainerLowest
    val navBarColor = colorScheme.surfaceContainerHigh

    val slowEffects = MaterialTheme.motionScheme.slowEffectsSpec<Float>()
    val fastEffects = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val fastSpatial = MaterialTheme.motionScheme.fastSpatialSpec<Float>()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = canvasColor,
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
                    containerColor = canvasColor,
                    scrolledContainerColor = colorScheme.surfaceContainerHigh
                )
            )
        },
        bottomBar = {
            ShortNavigationBar(
                containerColor = navBarColor,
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
        AnimatedContent(
            targetState = page,
            transitionSpec = {
                (fadeIn(animationSpec = slowEffects) + scaleIn(initialScale = 0.92f, animationSpec = fastSpatial)) togetherWith
                    fadeOut(animationSpec = fastEffects)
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
                        itemContainerColor = itemContainerColor,
                        onStart = onStart,
                        onStop = onStop,
                        onHeal = onHeal,
                        onRestartCompanion = onRestartCompanion,
                        onRunDiagnostics = onRunDiagnostics,
                        onRequestBluetooth = onRequestBluetooth
                    )
                    1 -> SettingsPage(
                        s = s,
                        ctx = ctx,
                        itemContainerColor = itemContainerColor,
                        onRequestShizuku = onRequestShizuku,
                        onRequestBluetooth = onRequestBluetooth,
                        onThemeModeChange = onThemeModeChange
                    )
                    else -> AboutPage(itemContainerColor = itemContainerColor)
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SwitchThumbIcon(checked: Boolean) {
    Icon(
        imageVector = if (checked) Icons.Rounded.Check else Icons.Rounded.Close,
        contentDescription = null,
        modifier = Modifier.size(SwitchDefaults.IconSize)
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun OverviewPage(
    s: TunnelState.Snapshot,
    itemContainerColor: Color,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onHeal: () -> Unit,
    onRestartCompanion: () -> Unit,
    onRunDiagnostics: () -> Unit,
    onRequestBluetooth: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val itemColors = ListItemDefaults.segmentedColors(containerColor = itemContainerColor)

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
        shape = MaterialTheme.shapes.extraLarge,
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
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (s.phase == TunnelState.Phase.CONNECTING && s.serviceRunning) {
                    ContainedLoadingIndicator(
                        modifier = Modifier.size(64.dp),
                        containerColor = heroContent.copy(alpha = 0.14f),
                        indicatorColor = heroContent
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(badgeShape)
                            .background(heroContent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = statusIcon,
                            contentDescription = statusTitle,
                            tint = heroContent,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = statusTitle,
                        style = MaterialTheme.typography.headlineMediumEmphasized,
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

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { if (s.serviceRunning) onStop() else onStart() },
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier
                            .weight(1f)
                            .height(ButtonDefaults.MediumContainerHeight),
                        contentPadding = PaddingValues(horizontal = 16.dp)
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
                        modifier = Modifier.height(ButtonDefaults.MediumContainerHeight),
                        contentPadding = PaddingValues(horizontal = 20.dp)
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

                FilledTonalButton(
                    onClick = onRestartCompanion,
                    enabled = !s.companionRestarting,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    if (s.companionRestarting) {
                        LoadingIndicator(modifier = Modifier.size(18.dp))
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Sync,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(if (s.companionRestarting) "正在重启 Wear 伴侣..." else "重启 Wear 伴侣")
                }

                if (s.companionStatus.isNotBlank()) {
                    Text(
                        text = s.companionStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = heroContent.copy(alpha = 0.85f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }
        }
    }

    // Android 12+ 蓝牙权限缺失提示
    if (!s.bluetoothGranted) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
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
                FilledTonalButton(onClick = onRequestBluetooth, shapes = ButtonDefaults.shapes()) {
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
            containerColor = itemContainerColor,
            modifier = Modifier.weight(1f)
        )
        MetricCard(
            label = "上行",
            value = fmt(s.txBytes),
            icon = Icons.Rounded.ArrowUpward,
            containerColor = itemContainerColor,
            modifier = Modifier.weight(1f)
        )
        MetricCard(
            label = "下行",
            value = fmt(s.rxBytes),
            icon = Icons.Rounded.ArrowDownward,
            containerColor = itemContainerColor,
            modifier = Modifier.weight(1f)
        )
    }

    // 连接参数分段列表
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
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        infoItems.forEachIndexed { index, (icon, title, value) ->
            SegmentedListItem(
                shapes = ListItemDefaults.segmentedShapes(index = index, count = infoItems.size),
                colors = itemColors,
                leadingContent = {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                },
                supportingContent = {
                    Text(
                        value,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            ) {
                Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }

    // 网络体检（无需 Shizuku 亦可运行原生检测；有权限时额外检查 WearProxyService）
    SectionHeader(
        text = "网络体检",
        trailing = {
            TextButton(
                onClick = onRunDiagnostics,
                enabled = !s.checksLoading
            ) {
                if (s.checksLoading) {
                    LoadingIndicator(modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text("立即体检")
            }
        }
    )
    if (s.checks.isEmpty()) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = itemContainerColor,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "点击“立即体检”检测蓝牙通道、Wear 伴侣服务、手机网络与出网连通性",
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)
            )
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            s.checks.forEachIndexed { index, check ->
                SegmentedListItem(
                    shapes = ListItemDefaults.segmentedShapes(index = index, count = s.checks.size),
                    colors = itemColors,
                    leadingContent = {
                        Icon(
                            imageVector = if (check.ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = if (check.ok) colorScheme.primary else colorScheme.error,
                            modifier = Modifier.size(24.dp)
                        )
                    },
                    supportingContent = {
                        Text(
                            check.detail,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                ) {
                    Text(check.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MetricCard(
    label: String,
    value: String,
    icon: ImageVector,
    containerColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = containerColor,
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
                    style = MaterialTheme.typography.titleLargeEmphasized.copy(
                        fontFeatureSettings = "tnum"
                    ),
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
    itemContainerColor: Color,
    onRequestShizuku: () -> Unit,
    onRequestBluetooth: () -> Unit,
    onThemeModeChange: (Int) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val itemColors = ListItemDefaults.segmentedColors(containerColor = itemContainerColor)
    val shizukuGranted = s.shizuku == "已授权"
    val themeLabels = listOf("跟随系统", "浅色", "深色")

    SectionHeader("权限与保活")
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        val count = 4
        SegmentedListItem(
            onClick = { if (!s.bluetoothGranted) onRequestBluetooth() },
            enabled = true,
            shapes = ListItemDefaults.segmentedShapes(index = 0, count = count),
            colors = itemColors,
            leadingContent = {
                Icon(
                    imageVector = Icons.Rounded.Bluetooth,
                    contentDescription = null,
                    tint = if (s.bluetoothGranted) colorScheme.primary else colorScheme.error,
                    modifier = Modifier.size(24.dp)
                )
            },
            supportingContent = {
                Text(
                    if (s.bluetoothGranted) "已授权，可建立 RFCOMM 连接" else "未授权，点击授予以监听手表连接"
                )
            },
            trailingContent = {
                FilledTonalButton(
                    onClick = onRequestBluetooth,
                    enabled = !s.bluetoothGranted,
                    shapes = ButtonDefaults.shapes()
                ) {
                    Text(if (s.bluetoothGranted) "已授权" else "授权")
                }
            }
        ) {
            Text("附近设备权限", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }

        SegmentedListItem(
            onClick = { if (s.shizuku == "待授权") onRequestShizuku() },
            enabled = true,
            shapes = ListItemDefaults.segmentedShapes(index = 1, count = count),
            colors = itemColors,
            leadingContent = {
                Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = null,
                    tint = if (shizukuGranted) colorScheme.primary else colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
            },
            supportingContent = {
                Text(
                    when (s.shizuku) {
                        "已授权" -> "已授权，可用于伴侣检测与保活"
                        "待授权" -> "服务已运行，点击授权"
                        else -> "未检测到 Shizuku 服务"
                    }
                )
            },
            trailingContent = {
                FilledTonalButton(
                    onClick = onRequestShizuku,
                    enabled = s.shizuku == "待授权",
                    shapes = ButtonDefaults.shapes()
                ) {
                    Text(if (shizukuGranted) "已授权" else "授权")
                }
            }
        ) {
            Text("Shizuku", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }

        SegmentedListItem(
            checked = s.keepAlive,
            onCheckedChange = { KeepAlive.setEnabled(ctx, it) },
            enabled = shizukuGranted,
            shapes = ListItemDefaults.segmentedShapes(index = 2, count = count),
            colors = itemColors,
            leadingContent = {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
            },
            supportingContent = {
                Text(
                    if (shizukuGranted) "启动时重放后台豁免、active 活跃档与 Doze 白名单"
                    else "需先授权 Shizuku"
                )
            },
            trailingContent = {
                Switch(
                    checked = s.keepAlive,
                    enabled = shizukuGranted,
                    onCheckedChange = null,
                    thumbContent = { SwitchThumbIcon(s.keepAlive) }
                )
            }
        ) {
            Text("免冻结保活", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }

        SegmentedListItem(
            checked = s.autoHealCompanion,
            onCheckedChange = { CompanionHealer.setAutoHealEnabled(ctx, it) },
            enabled = true,
            shapes = ListItemDefaults.segmentedShapes(index = 3, count = count),
            colors = itemColors,
            leadingContent = {
                Icon(
                    imageVector = Icons.Rounded.Sync,
                    contentDescription = null,
                    tint = colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
            },
            supportingContent = {
                Text("开机、网络切换或断连超时自动重启 WearProxyService（Root 静默 / Shizuku 兜底）")
            },
            trailingContent = {
                Switch(
                    checked = s.autoHealCompanion,
                    onCheckedChange = null,
                    thumbContent = { SwitchThumbIcon(s.autoHealCompanion) }
                )
            }
        ) {
            Text("Wear 伴侣自动自愈", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }

    SectionHeader("外观")
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = itemContainerColor,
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
                Icon(
                    imageVector = Icons.Rounded.Palette,
                    contentDescription = null,
                    tint = colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Column {
                    Text("主题模式", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "支持 Android 12+ 动态取色与即时切换",
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )
                }
            }

            // MD3E 官方连接式切换按钮组
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
            ) {
                themeLabels.forEachIndexed { index, label ->
                    val checked = s.themeMode == index
                    ToggleButton(
                        checked = checked,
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
                        if (checked) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(label, maxLines = 1)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AboutPage(itemContainerColor: Color) {
    val colorScheme = MaterialTheme.colorScheme
    val itemColors = ListItemDefaults.segmentedColors(containerColor = itemContainerColor)

    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = colorScheme.primaryContainer,
            contentColor = colorScheme.onPrimaryContainer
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
                    .background(colorScheme.primary.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bluetooth,
                    contentDescription = "BlueTunnel",
                    tint = colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(30.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "BlueTunnel",
                    style = MaterialTheme.typography.headlineMediumEmphasized
                )
                Text(
                    "纯蓝牙隧道 · 通过蓝牙共享手机网络",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                )
                Spacer(Modifier.height(2.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = colorScheme.onPrimaryContainer.copy(alpha = 0.12f)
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
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        versionItems.forEachIndexed { index, (icon, label, value) ->
            SegmentedListItem(
                shapes = ListItemDefaults.segmentedShapes(index = index, count = versionItems.size),
                colors = itemColors,
                leadingContent = {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                },
                supportingContent = { Text(value) }
            ) {
                Text(label)
            }
        }
    }

    SectionHeader("开源")
    val ossItems = listOf(
        Triple(Icons.Rounded.Gavel, "许可协议", "MITNC-1.0"),
        Triple(Icons.Rounded.Code, "源码仓库", "github.com/bqj6666/bluetunnel")
    )
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        ossItems.forEachIndexed { index, (icon, label, value) ->
            SegmentedListItem(
                shapes = ListItemDefaults.segmentedShapes(index = index, count = ossItems.size),
                colors = itemColors,
                leadingContent = {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                },
                supportingContent = { Text(value) }
            ) {
                Text(label)
            }
        }
    }
}

private fun fmt(n: Long): String = when {
    n < 1024 -> "$n B"
    n < 1024 * 1024 -> "%.1f KB".format(n / 1024.0)
    else -> "%.1f MB".format(n / 1024.0 / 1024.0)
}

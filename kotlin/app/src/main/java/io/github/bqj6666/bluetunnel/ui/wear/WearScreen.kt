package io.github.bqj6666.bluetunnel.ui.wear

import android.content.Context
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.foundation.pager.HorizontalPager
import androidx.wear.compose.foundation.pager.rememberPagerState
import androidx.wear.compose.material3.AnimatedPage
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.CardDefaults
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.HorizontalPagerScaffold
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.ListHeaderDefaults
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.PagerScaffoldDefaults
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TitleCard
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import io.github.bqj6666.bluetunnel.BuildConfig
import io.github.bqj6666.bluetunnel.KeepAlive
import io.github.bqj6666.bluetunnel.ShizukuBridge
import io.github.bqj6666.bluetunnel.ui.TunnelState

private const val PREFS = "bluetunnel"

@Composable
fun WearScreen(
    onStart: () -> Unit,
    onStop: () -> Unit,
    onHeal: () -> Unit,
    onRequestShizuku: () -> Unit,
    onRequestBluetooth: () -> Unit
) {
    val ctx = LocalContext.current
    val s by TunnelState.state.collectAsState()
    val prefs = remember { ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    val pagerState = rememberPagerState(pageCount = { 3 })

    AppScaffold {
        HorizontalPagerScaffold(pagerState = pagerState) {
            HorizontalPager(
                state = pagerState,
                flingBehavior = PagerScaffoldDefaults.snapWithSpringFlingBehavior(
                    state = pagerState
                )
            ) { page ->
                AnimatedPage(pageIndex = page, pagerState = pagerState) {
                    when (page) {
                        0 -> WearStatusPage(
                            s = s,
                            onStart = onStart,
                            onHeal = onHeal,
                            onRequestBluetooth = onRequestBluetooth
                        )
                        1 -> WearSettingsPage(
                            s = s,
                            ctx = ctx,
                            prefs = prefs,
                            onStart = onStart,
                            onStop = onStop,
                            onRequestShizuku = onRequestShizuku
                        )
                        else -> WearAboutPage()
                    }
                }
            }
        }
    }
}

@Composable
private fun WearStatusPage(
    s: TunnelState.Snapshot,
    onStart: () -> Unit,
    onHeal: () -> Unit,
    onRequestBluetooth: () -> Unit
) {
    val listState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()
    val colorScheme = MaterialTheme.colorScheme

    val statusText = when {
        !s.serviceRunning -> "已停止"
        s.phase == TunnelState.Phase.CONNECTED -> "已连接"
        s.phase == TunnelState.Phase.CONNECTING -> "连接中"
        s.phase == TunnelState.Phase.ERROR -> "异常"
        else -> "等待连接"
    }
    val statusSub = when {
        s.watchName.isNotBlank() && s.phase == TunnelState.Phase.CONNECTED -> {
            if (s.lastHandshakeMs > 0) "${s.watchName} · ${s.lastHandshakeMs}ms" else s.watchName
        }
        s.detail.isNotBlank() -> s.detail
        s.lastHandshakeMs > 0 -> "握手 ${s.lastHandshakeMs}ms"
        else -> "滑动切换设置"
    }
    val cardColors = when {
        !s.serviceRunning -> CardDefaults.cardColors(
            containerColor = colorScheme.surfaceContainer,
            contentColor = colorScheme.onSurfaceVariant,
            titleColor = colorScheme.onSurface
        )
        s.phase == TunnelState.Phase.CONNECTED -> CardDefaults.cardColors(
            containerColor = colorScheme.primaryContainer,
            contentColor = colorScheme.onPrimaryContainer,
            titleColor = colorScheme.onPrimaryContainer
        )
        s.phase == TunnelState.Phase.CONNECTING -> CardDefaults.cardColors(
            containerColor = colorScheme.tertiaryContainer,
            contentColor = colorScheme.onTertiaryContainer,
            titleColor = colorScheme.onTertiaryContainer
        )
        s.phase == TunnelState.Phase.ERROR -> CardDefaults.cardColors(
            containerColor = colorScheme.errorContainer,
            contentColor = colorScheme.onErrorContainer,
            titleColor = colorScheme.onErrorContainer
        )
        else -> CardDefaults.cardColors(
            containerColor = colorScheme.secondaryContainer,
            contentColor = colorScheme.onSecondaryContainer,
            titleColor = colorScheme.onSecondaryContainer
        )
    }

    ScreenScaffold(
        scrollState = listState,
        edgeButton = {
            EdgeButton(
                onClick = if (s.serviceRunning) onHeal else onStart,
                modifier = Modifier.scrollable(
                    state = listState,
                    orientation = Orientation.Vertical,
                    reverseDirection = true,
                    overscrollEffect = rememberOverscrollEffect()
                )
            ) {
                Text(if (s.serviceRunning) "修复通道" else "启动服务")
            }
        }
    ) { contentPadding ->
        TransformingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            item {
                ListHeader(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ListHeaderDefaults.minimumTopListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec)
                ) {
                    Text("BlueTunnel")
                }
            }
            item {
                TitleCard(
                    onClick = if (s.serviceRunning) onHeal else onStart,
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(CardDefaults.minimumVerticalListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                    colors = cardColors,
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (s.serviceRunning && s.phase == TunnelState.Phase.CONNECTING) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.5.dp
                                )
                            } else {
                                Icon(
                                    imageVector = when {
                                        !s.serviceRunning -> Icons.Rounded.BluetoothDisabled
                                        s.phase == TunnelState.Phase.CONNECTED -> Icons.Rounded.BluetoothConnected
                                        s.phase == TunnelState.Phase.ERROR -> Icons.Rounded.ErrorOutline
                                        else -> Icons.AutoMirrored.Rounded.BluetoothSearching
                                    },
                                    contentDescription = statusText
                                )
                            }
                            Text(statusText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    },
                    subtitle = {
                        Text(statusSub, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                )
            }
            if (!s.bluetoothGranted) {
                item {
                    Button(
                        onClick = onRequestBluetooth,
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                        transformation = SurfaceTransformation(transformationSpec),
                        icon = { Icon(Icons.Rounded.ErrorOutline, contentDescription = null) }
                    ) {
                        Text("授予蓝牙权限", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            item {
                Card(
                    onClick = onHeal,
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(CardDefaults.minimumVerticalListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        WearMetric("连接", s.activeStreams.toString())
                        WearMetric("上行", fmt(s.txBytes))
                        WearMetric("下行", fmt(s.rxBytes))
                    }
                }
            }
            item {
                FilledTonalButton(
                    onClick = onStart,
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                    icon = { Icon(Icons.Rounded.Refresh, contentDescription = null) }
                ) {
                    Text("重启服务", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun WearMetric(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyExtraSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun WearSettingsPage(
    s: TunnelState.Snapshot,
    ctx: Context,
    prefs: android.content.SharedPreferences,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onRequestShizuku: () -> Unit
) {
    val listState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()
    val granted = s.shizuku == "已授权"

    ScreenScaffold(scrollState = listState) { contentPadding ->
        TransformingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            item {
                ListHeader(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ListHeaderDefaults.minimumTopListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec)
                ) {
                    Text("设置")
                }
            }
            item {
                Button(
                    onClick = onRequestShizuku,
                    enabled = s.shizuku == "待授权",
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                    icon = { Icon(Icons.Rounded.Security, contentDescription = null) }
                ) {
                    Text(
                        when (s.shizuku) {
                            "已授权" -> "Shizuku 已授权"
                            "待授权" -> "授权 Shizuku"
                            else -> "Shizuku 未运行"
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            item {
                SwitchButton(
                    checked = s.captiveFix,
                    enabled = granted,
                    onCheckedChange = { enabled ->
                        prefs.edit().putBoolean("captive_fix", enabled).apply()
                        TunnelState.captive(enabled)
                        if (enabled) {
                            Thread({ ShizukuBridge.fixCaptivePortal() }, "wear-captive").apply {
                                isDaemon = true
                                start()
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                    label = { Text("门户修正", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    secondaryLabel = {
                        Text(
                            if (granted) "避免误判无网" else "需授权 Shizuku",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }
            item {
                SwitchButton(
                    checked = s.keepAlive,
                    enabled = granted,
                    onCheckedChange = { KeepAlive.setEnabled(ctx, it) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                    label = { Text("免冻结保活", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    secondaryLabel = {
                        Text(
                            if (granted) "后台与 Doze 豁免" else "需授权 Shizuku",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }
            item {
                FilledTonalButton(
                    onClick = if (s.serviceRunning) onStop else onStart,
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                    icon = {
                        Icon(
                            if (s.serviceRunning) Icons.Rounded.PowerSettingsNew else Icons.Rounded.PlayArrow,
                            contentDescription = null
                        )
                    }
                ) {
                    Text(
                        if (s.serviceRunning) "停止服务" else "启动服务",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun WearAboutPage() {
    val listState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()

    ScreenScaffold(scrollState = listState) { contentPadding ->
        TransformingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            item {
                ListHeader(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ListHeaderDefaults.minimumTopListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec)
                ) {
                    Text("关于")
                }
            }
            item {
                TitleCard(
                    onClick = {},
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(CardDefaults.minimumVerticalListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                    title = {
                        Text("BlueTunnel v${BuildConfig.VERSION_NAME}", maxLines = 1)
                    },
                    subtitle = {
                        Text("纯蓝牙隧道 · MITNC-1.0")
                    }
                )
            }
            item {
                Text(
                    text = "io.github.bqj6666.bluetunnel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

private fun fmt(n: Long): String = when {
    n < 1024 -> "$n B"
    n < 1024 * 1024 -> "%.0f KB".format(n / 1024.0)
    else -> "%.1f MB".format(n / 1024.0 / 1024.0)
}

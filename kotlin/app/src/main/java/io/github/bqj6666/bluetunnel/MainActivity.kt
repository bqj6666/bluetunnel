package io.github.bqj6666.bluetunnel

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.expressiveLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.wear.compose.material3.ColorScheme as WearColorScheme
import androidx.wear.compose.material3.MaterialTheme as WearMaterialTheme
import androidx.wear.compose.material3.MotionScheme as WearMotionScheme
import androidx.wear.compose.material3.dynamicColorScheme as wearDynamicColorScheme
import io.github.bqj6666.bluetunnel.ui.TunnelState
import io.github.bqj6666.bluetunnel.ui.phone.PhoneScreen
import io.github.bqj6666.bluetunnel.ui.wear.WearScreen
import rikka.shizuku.Shizuku

class MainActivity : ComponentActivity() {

    private var isWatch = false

    private val btPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        TunnelState.bluetoothGranted(granted)
        if (granted) {
            startServiceByRole(isWatch)
        }
    }

    private val shizukuPermissionListener = Shizuku.OnRequestPermissionResultListener { _, _ ->
        refreshShizuku()
    }

    private val shizukuBinderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshShizuku()
    }

    private val shizukuBinderDeadListener = Shizuku.OnBinderDeadListener {
        refreshShizuku()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        TunnelState.attach(this)
        enableEdgeToEdge()

        isWatch = DeviceRole.isWatch(this)

        runCatching {
            Shizuku.addRequestPermissionResultListener(shizukuPermissionListener)
            Shizuku.addBinderReceivedListenerSticky(shizukuBinderReceivedListener)
            Shizuku.addBinderDeadListener(shizukuBinderDeadListener)
        }

        refreshBluetoothPermission()
        startServiceByRole(isWatch)
        refreshShizuku()
        ShizukuBridge.request()

        setContent { App(isWatch) }
    }

    override fun onDestroy() {
        runCatching {
            Shizuku.removeRequestPermissionResultListener(shizukuPermissionListener)
            Shizuku.removeBinderReceivedListener(shizukuBinderReceivedListener)
            Shizuku.removeBinderDeadListener(shizukuBinderDeadListener)
        }
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        refreshBluetoothPermission()
        refreshShizuku()
        val captiveOn = getSharedPreferences("bluetunnel", MODE_PRIVATE)
            .getBoolean("captive_fix", false)
        TunnelState.captive(captiveOn)
        if (isWatch && captiveOn && ShizukuBridge.granted()) {
            Thread({ ShizukuBridge.fixCaptivePortal() }, "captive-fix").apply {
                isDaemon = true
                start()
            }
        }
    }

    private fun refreshBluetoothPermission() {
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        TunnelState.bluetoothGranted(granted)
    }

    private fun requestBluetoothPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            btPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
        }
    }

    private fun refreshShizuku() {
        TunnelState.shizuku(
            when {
                !ShizukuBridge.available() -> "未运行"
                ShizukuBridge.granted() -> "已授权"
                else -> "待授权"
            }
        )
    }

    private fun heal(watch: Boolean) {
        val cls = if (watch) WatchProxyService::class.java else PhoneService::class.java
        runCatching {
            startService(Intent(this, cls).setAction(WatchProxyService.ACTION_HEAL))
        }
        TunnelState.phase(TunnelState.Phase.CONNECTING, "正在重建通道")
        if (watch && ShizukuBridge.granted()) {
            Thread({ ShizukuBridge.fixCaptivePortal() }, "heal-captive").apply {
                isDaemon = true
                start()
            }
        }
    }

    private fun restartCompanion() {
        Thread({
            CompanionHealer.restart(this, "手动重启", manual = true)
            if (PhoneService.RUNNING && TunnelState.state.value.phase != TunnelState.Phase.CONNECTED) {
                runCatching {
                    startService(Intent(this, PhoneService::class.java).setAction(WatchProxyService.ACTION_HEAL))
                }
            }
            if (TunnelState.state.value.checks.isNotEmpty()) {
                val results = runCatching { Diagnostics.run(this, false) }.getOrDefault(emptyList())
                TunnelState.checks(results)
            }
        }, "manual-companion-restart").apply {
            isDaemon = true
            start()
        }
    }

    private fun runDiagnostics(watch: Boolean) {
        TunnelState.checksLoading(true)
        Thread({
            val results = runCatching { Diagnostics.run(this, watch) }.getOrDefault(emptyList())
            TunnelState.checks(results)
        }, "diagnostics").apply {
            isDaemon = true
            start()
        }
    }

    private fun startServiceByRole(watch: Boolean) {
        val alreadyRunning = if (watch) WatchProxyService.RUNNING else PhoneService.RUNNING
        val cls = if (watch) WatchProxyService::class.java else PhoneService::class.java
        runCatching { startForegroundService(Intent(this, cls)) }
        GuardJob.schedule(this)
        TunnelState.serviceRunning(true)
        if (!alreadyRunning) {
            TunnelState.phase(
                TunnelState.Phase.IDLE,
                if (watch) "服务已启动，等待通道建立" else "服务已启动，等待手表连接"
            )
        }
    }

    private fun stopServiceByRole(watch: Boolean) {
        val cls = if (watch) WatchProxyService::class.java else PhoneService::class.java
        stopService(Intent(this, cls))
        TunnelState.serviceRunning(false)
        TunnelState.streams(0)
        TunnelState.phase(TunnelState.Phase.IDLE, "已停止")
    }

    @Composable
    private fun App(watch: Boolean) {
        val ctx = LocalContext.current
        val snapshot by TunnelState.state.collectAsState()

        if (watch) {
            val wearScheme = wearDynamicColorScheme(ctx) ?: WearColorScheme()
            WearMaterialTheme(
                colorScheme = wearScheme,
                motionScheme = WearMotionScheme.expressive()
            ) {
                WearScreen(
                    onStart = { startServiceByRole(true) },
                    onStop = { stopServiceByRole(true) },
                    onHeal = { heal(true) },
                    onRequestShizuku = { ShizukuBridge.request() },
                    onRequestBluetooth = { requestBluetoothPermission() }
                )
            }
            return
        }

        val dark = when (snapshot.themeMode) {
            1 -> false
            2 -> true
            else -> (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        }

        DisposableEffect(dark) {
            enableEdgeToEdge(
                statusBarStyle = if (dark) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT
                    )
                },
                navigationBarStyle = if (dark) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT
                    )
                }
            )
            onDispose {}
        }

        val scheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        } else {
            if (dark) darkColorScheme() else expressiveLightColorScheme()
        }

        MaterialExpressiveTheme(
            colorScheme = scheme,
            motionScheme = MotionScheme.expressive()
        ) {
            PhoneScreen(
                darkTheme = dark,
                onStart = { startServiceByRole(false) },
                onStop = { stopServiceByRole(false) },
                onHeal = { heal(false) },
                onRestartCompanion = { restartCompanion() },
                onRunDiagnostics = { runDiagnostics(false) },
                onRequestShizuku = { ShizukuBridge.request() },
                onRequestBluetooth = { requestBluetoothPermission() },
                onThemeModeChange = { mode ->
                    ctx.getSharedPreferences("bluetunnel", MODE_PRIVATE)
                        .edit().putInt("theme_mode", mode).apply()
                    TunnelState.themeMode(mode)
                }
            )
        }
    }
}

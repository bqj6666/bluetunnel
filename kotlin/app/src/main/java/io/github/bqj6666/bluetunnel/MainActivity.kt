package io.github.bqj6666.bluetunnel

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import io.github.bqj6666.bluetunnel.ui.TunnelState
import io.github.bqj6666.bluetunnel.ui.phone.PhoneScreen
import io.github.bqj6666.bluetunnel.ui.wear.WearScreen

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val isWatch = (resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_TYPE_MASK) ==
            android.content.res.Configuration.UI_MODE_TYPE_WATCH ||
            packageManager.hasSystemFeature("android.hardware.type.watch") ||
            packageManager.hasSystemFeature("android.hardware.type.watch.round")
        startServiceByRole(isWatch)

        TunnelState.shizuku(
            when {
                !ShizukuBridge.available() -> "未运行"
                ShizukuBridge.granted() -> "已授权"
                else -> "待授权"
            }
        )
        ShizukuBridge.request()

        setContent { App(isWatch) }
    }

    private fun heal(isWatch: Boolean) {
        val cls = if (isWatch) WatchProxyService::class.java else PhoneService::class.java
        runCatching {
            startService(android.content.Intent(this, cls).setAction(WatchProxyService.ACTION_HEAL))
        }
        ShizukuBridge.fixCaptivePortal()
        TunnelState.phase(TunnelState.Phase.CONNECTING, "正在重建通道")
    }

    override fun onResume() {
        super.onResume()
        refreshShizuku()
        if (getSharedPreferences("bluetunnel", MODE_PRIVATE).getBoolean("captive_fix", false)) {
            TunnelState.captive(true)
            ShizukuBridge.fixCaptivePortal()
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

    private fun startServiceByRole(isWatch: Boolean) {
        val cls = if (isWatch) WatchProxyService::class.java else PhoneService::class.java
        runCatching { startForegroundService(android.content.Intent(this, cls)) }
        GuardJob.schedule(this)
        TunnelState.phase(TunnelState.Phase.IDLE, "服务已启动，等待通道建立")
    }

    @Composable
    private fun App(isWatch: Boolean) {
        val ctx = LocalContext.current
        val mode = ctx.getSharedPreferences("bluetunnel", android.content.Context.MODE_PRIVATE)
            .getInt("theme_mode", 0)
        val dark = when (mode) {
            1 -> false
            2 -> true
            else -> (ctx.resources.configuration.uiMode and
                    android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                    android.content.res.Configuration.UI_MODE_NIGHT_YES
        }
        val scheme = if (android.os.Build.VERSION.SDK_INT >= 31) {
            if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        } else {
            if (dark) darkColorScheme() else lightColorScheme()
        }
        MaterialExpressiveTheme(
            colorScheme = scheme,
            motionScheme = androidx.compose.material3.MotionScheme.expressive(),
            shapes = androidx.compose.material3.Shapes(
                extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
                small = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                medium = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                large = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
                extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(28.dp)
            )
        ) {
            if (isWatch) {
                WearScreen(
                    onStart = { startServiceByRole(true) },
                    onHeal = { heal(true) },
                    onRequestShizuku = { ShizukuBridge.request() },
                    onStop = {
                        stopService(android.content.Intent(this, WatchProxyService::class.java))
                        TunnelState.phase(TunnelState.Phase.IDLE, "已停止")
                    }
                )
            } else {
                PhoneScreen(
                    onStart = { startServiceByRole(false) },
                    onStop = {
                        stopService(android.content.Intent(this, PhoneService::class.java))
                        TunnelState.phase(TunnelState.Phase.IDLE, "已停止")
                    },
                    onHeal = { heal(false) },
                    onRequestShizuku = { ShizukuBridge.request() }
                )
            }
        }
    }
}

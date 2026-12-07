package io.github.bqj6666.bluetunnel

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.bqj6666.bluetunnel.ui.TunnelState
import io.github.bqj6666.bluetunnel.ui.phone.PhoneScreen
import io.github.bqj6666.bluetunnel.ui.wear.WearScreen

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val isWatch = packageManager.hasSystemFeature("android.hardware.type.watch")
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

    private fun startServiceByRole(isWatch: Boolean) {
        val cls = if (isWatch) WatchProxyService::class.java else PhoneService::class.java
        runCatching { startForegroundService(android.content.Intent(this, cls)) }
        GuardJob.schedule(this)
        TunnelState.phase(TunnelState.Phase.CONNECTING, "服务已启动")
    }

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    private fun App(isWatch: Boolean) {
        MaterialTheme(motionScheme = MotionScheme.expressive()) {
            if (isWatch) {
                WearScreen(
                    onStart = { startServiceByRole(true) },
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
                    onRequestShizuku = { ShizukuBridge.request() }
                )
            }
        }
    }
}

package io.github.bqj6666.bluetunnel

import android.Manifest
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import io.github.bqj6666.bluetunnel.ui.TunnelState
import java.net.HttpURLConnection
import java.net.URL

/** 网络体检：优先使用原生系统 API + 轻量定向检查，避免慢速 dumpsys 超时 */
object Diagnostics {

    data class Check(val title: String, val ok: Boolean, val detail: String)

    fun run(ctx: Context, isWatch: Boolean): List<Check> = buildList {
        if (isWatch) {
            add(proxyCheck(ctx))
            add(bluetoothCheck(ctx, isWatch = true))
            add(captiveCheck(ctx))
            add(batteryOptCheck(ctx))
        } else {
            add(bluetoothCheck(ctx, isWatch = false))
            add(CompanionHealer.inspect(ctx))
            add(phoneNetworkCheck(ctx))
            add(outboundProbeCheck())
            add(batteryOptCheck(ctx))
        }
    }

    private fun proxyCheck(ctx: Context): Check {
        val raw = runCatching {
            Settings.Global.getString(ctx.contentResolver, Settings.Global.HTTP_PROXY)
        }.getOrNull()?.trim().orEmpty()
        val unset = raw.isBlank() || raw == "null" || raw == ":0"
        return Check(
            "系统代理",
            raw == "127.0.0.1:${WatchProxyService.PORT}",
            if (unset) "未设置" else raw
        )
    }

    private fun bluetoothCheck(ctx: Context, isWatch: Boolean): Check {
        val hasPerm = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ctx.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) {
            return Check("蓝牙通道", false, "缺少“附近设备”连接权限")
        }
        val bm = ctx.getSystemService(BluetoothManager::class.java)
        val adapter = bm?.adapter
        if (adapter == null || !adapter.isEnabled) {
            return Check("蓝牙通道", false, "蓝牙未开启")
        }
        val serviceRunning = if (isWatch) WatchProxyService.RUNNING else PhoneService.RUNNING
        if (!serviceRunning) {
            return Check("蓝牙通道", false, "本地服务未运行")
        }
        val snap = TunnelState.state.value
        return when (snap.phase) {
            TunnelState.Phase.CONNECTED -> {
                val extra = buildList {
                    if (snap.watchName.isNotBlank()) add(snap.watchName)
                    if (isWatch && snap.lastHandshakeMs > 0) add("握手 ${snap.lastHandshakeMs}ms")
                    if (!isWatch && snap.activeStreams > 0) add("${snap.activeStreams} 条活跃流")
                }.joinToString(" · ")
                Check("蓝牙通道", true, if (extra.isNotBlank()) "已连接（$extra）" else "已连接")
            }
            TunnelState.Phase.CONNECTING -> Check("蓝牙通道", false, snap.detail.ifBlank { "正在建立连接" })
            TunnelState.Phase.ERROR -> Check("蓝牙通道", false, snap.detail.ifBlank { "连接异常" })
            TunnelState.Phase.IDLE -> Check(
                "蓝牙通道",
                false,
                if (isWatch) "等待连接手机" else "监听中，等待手表连接"
            )
        }
    }

    private fun phoneNetworkCheck(ctx: Context): Check {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
            ?: return Check("手机网络", false, "无法获取网络服务")
        val net = cm.activeNetwork ?: return Check("手机网络", false, "当前无可用默认网络")
        val caps = cm.getNetworkCapabilities(net) ?: return Check("手机网络", false, "无法读取网络能力")
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val transports = buildList {
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) add("Wi-Fi")
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) add("移动网络")
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) add("以太网")
        }.joinToString(" / ").ifBlank { "系统网络" }
        val status = when {
            hasInternet && validated -> "$transports · 已验证"
            hasInternet -> "$transports · 待验证"
            else -> "$transports · 无互联网能力"
        }
        return Check("手机网络", hasInternet, status)
    }

    private fun outboundProbeCheck(): Check {
        val urls = listOf(
            "https://connectivitycheck.gstatic.com/generate_204",
            "http://connectivitycheck.gstatic.com/generate_204"
        )
        var lastErr = "未知错误"
        for (target in urls) {
            val start = SystemClock.elapsedRealtime()
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(target).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 4000
                    readTimeout = 4000
                    instanceFollowRedirects = false
                    requestMethod = "GET"
                    setRequestProperty("Connection", "close")
                }
                val code = conn.responseCode
                val rtt = (SystemClock.elapsedRealtime() - start).coerceAtLeast(1L)
                if (code in 200..399) {
                    return Check("出网连通性", true, "HTTP $code · ${rtt}ms")
                }
                lastErr = "HTTP $code"
            } catch (e: Exception) {
                lastErr = e.message?.take(60) ?: e.javaClass.simpleName
            } finally {
                runCatching { conn?.disconnect() }
            }
        }
        return Check("出网连通性", false, "探测失败：$lastErr")
    }

    private fun captiveCheck(ctx: Context): Check {
        val raw = runCatching {
            Settings.Global.getString(ctx.contentResolver, "captive_portal_http_url")
        }.getOrNull()?.trim().orEmpty()
        val unset = raw.isBlank() || raw == "null"
        val ok = raw.contains("generate_204")
        return Check("门户检测", ok, if (unset) "默认" else raw)
    }

    private fun batteryOptCheck(ctx: Context): Check {
        val pm = ctx.getSystemService(PowerManager::class.java)
            ?: return Check("电池优化白名单", false, "无法读取电源管理状态")
        val ignoring = runCatching { pm.isIgnoringBatteryOptimizations(ctx.packageName) }.getOrDefault(false)
        return Check(
            "电池优化白名单",
            ignoring,
            if (ignoring) "已加入白名单（后台更稳定）" else "未豁免，系统可能限制后台运行"
        )
    }
}

package io.github.bqj6666.bluetunnel

/** 网络体检：只用 Shizuku shell 读取状态，不做任何修改 */
object Diagnostics {

    data class Check(val title: String, val ok: Boolean, val detail: String)

    fun run(isWatch: Boolean): List<Check> = buildList {
        add(proxyCheck(isWatch))
        add(bluetoothCheck())
        add(vpnCheck())
        add(captiveCheck())
    }

    private fun proxyCheck(isWatch: Boolean): Check {
        val raw = ShizukuBridge.exec("settings get global http_proxy")?.trim().orEmpty()
        val unset = raw.isBlank() || raw == "null" || raw == ":0"
        return if (isWatch) {
            Check(
                "系统代理",
                raw == "127.0.0.1:7890",
                if (unset) "未设置" else raw
            )
        } else {
            Check("手机代理", true, if (unset) "未设置（正常）" else raw)
        }
    }

    private fun bluetoothCheck(): Check {
        val out = ShizukuBridge.exec("dumpsys bluetooth_manager") ?: return Check("蓝牙通道", false, "无法读取")
        val connected = out.contains("STATE_CONNECTED")
        return Check("蓝牙通道", connected, if (connected) "已连接" else "未连接")
    }

    private fun vpnCheck(): Check {
        val out = ShizukuBridge.exec("dumpsys connectivity") ?: return Check("VPN", false, "无法读取")
        val vpn = out.contains("VPN")
        return Check("手机 VPN", vpn, if (vpn) "已启用" else "未检测到")
    }

    private fun captiveCheck(): Check {
        val raw = ShizukuBridge.exec("settings get global captive_portal_http_url")?.trim().orEmpty()
        val unset = raw.isBlank() || raw == "null"
        val ok = raw.contains("generate_204")
        return Check("门户检测", ok, if (unset) "默认" else raw)
    }
}

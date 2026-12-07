package com.eta.btpipe

import android.app.Activity
import android.os.Bundle
import android.util.TypedValue
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 48, 24, 24)
        }
        val tv = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            text = buildString {
                val isWatch = packageManager.hasSystemFeature("android.hardware.type.watch")
                append(if (isWatch) "手表模式\n" else "手机模式\n")
                append("Shizuku: ")
                append(
                    when {
                        !ShizukuBridge.available() -> "未运行"
                        ShizukuBridge.granted() -> "已授权"
                        else -> "待授权"
                    }
                )
            }
        }
        root.addView(tv)
        root.addView(Button(this).apply {
            text = "请求 Shizuku 权限"
            setOnClickListener { ShizukuBridge.request() }
        })
        root.addView(Button(this).apply {
            text = "启动服务"
            setOnClickListener {
                val isWatch = packageManager.hasSystemFeature("android.hardware.type.watch")
                val cls = if (isWatch) WatchProxyService::class.java else PhoneService::class.java
                runCatching { startForegroundService(android.content.Intent(this@MainActivity, cls)) }
                GuardJob.schedule(this@MainActivity)
            }
        })
        setContentView(root)
        ShizukuBridge.request()
    }
}

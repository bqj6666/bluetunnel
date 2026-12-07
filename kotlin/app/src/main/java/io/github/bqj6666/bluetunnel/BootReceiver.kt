package io.github.bqj6666.bluetunnel

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent?) {
        val isWatch = ctx.packageManager.hasSystemFeature("android.hardware.type.watch")
        val cls = if (isWatch) WatchProxyService::class.java else PhoneService::class.java
        runCatching { ctx.startForegroundService(Intent(ctx, cls)) }
            .onFailure { runCatching { ctx.startService(Intent(ctx, cls)) } }
        GuardJob.schedule(ctx)
        ShizukuBridge.request()
    }
}

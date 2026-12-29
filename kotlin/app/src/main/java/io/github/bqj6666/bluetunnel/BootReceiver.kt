package io.github.bqj6666.bluetunnel

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_LOCKED_BOOT_COMPLETED) return
        val isWatch = ctx.packageManager.hasSystemFeature("android.hardware.type.watch")
        val cls = if (isWatch) WatchProxyService::class.java else PhoneService::class.java
        runCatching { ctx.startForegroundService(Intent(ctx, cls)) }
            .onFailure { runCatching { ctx.startService(Intent(ctx, cls)) } }
        runCatching { GuardJob.schedule(ctx) }
        if (action == Intent.ACTION_BOOT_COMPLETED) {
            runCatching { ShizukuBridge.request() }
        }
    }
}

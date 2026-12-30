package io.github.bqj6666.bluetunnel

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_LOCKED_BOOT_COMPLETED) return
        val isWatch = DeviceRole.isWatch(ctx)
        val cls = if (isWatch) WatchProxyService::class.java else PhoneService::class.java
        val svcIntent = Intent(ctx, cls).apply {
            if (!isWatch && action == Intent.ACTION_BOOT_COMPLETED) {
                putExtra(PhoneService.EXTRA_FROM_BOOT, true)
            }
        }
        runCatching { ctx.startForegroundService(svcIntent) }
            .onFailure { runCatching { ctx.startService(svcIntent) } }
        runCatching { GuardJob.schedule(ctx) }
        if (action == Intent.ACTION_BOOT_COMPLETED) {
            runCatching { ShizukuBridge.request() }
        }
    }
}

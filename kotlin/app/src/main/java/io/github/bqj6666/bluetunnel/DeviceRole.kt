package io.github.bqj6666.bluetunnel

import android.content.Context
import android.content.res.Configuration

object DeviceRole {
    fun isWatch(ctx: Context): Boolean =
        (ctx.resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK) ==
            Configuration.UI_MODE_TYPE_WATCH ||
            ctx.packageManager.hasSystemFeature("android.hardware.type.watch") ||
            ctx.packageManager.hasSystemFeature("android.hardware.type.watch.round")
}

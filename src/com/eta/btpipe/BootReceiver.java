package com.eta.btpipe;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** 开机自动拉起对应模式的服务，并注册周期守护 */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context ctx, Intent intent) {
        boolean isWatch = ctx.getPackageManager().hasSystemFeature("android.hardware.type.watch");
        Intent svc = new Intent(ctx, isWatch ? WatchProxyService.class : PhoneService.class);
        try {
            ctx.startForegroundService(svc);
        } catch (Exception ignored) {
            ctx.startService(svc);
        }
        GuardJob.schedule(ctx);
    }
}

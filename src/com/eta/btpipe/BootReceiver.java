package com.eta.btpipe;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;

/** 开机自动拉起对应模式的服务 */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context ctx, Intent intent) {
        boolean isWatch = ctx.getPackageManager().hasSystemFeature("android.hardware.type.watch");
        Intent svc = new Intent(ctx, isWatch ? WatchProxyService.class : PhoneService.class);
        ctx.startForegroundService(svc);
    }
}

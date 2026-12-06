package com.eta.btpipe;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.util.Log;

/** 周期守护：服务没跑就拉起；拉不起来时清掉代理设置，避免整机断网 */
public class GuardJob extends JobService {

    private static final int JOB_ID = 0x6274;

    static void schedule(Context ctx) {
        JobScheduler js = ctx.getSystemService(JobScheduler.class);
        if (js == null) return;
        JobInfo job = new JobInfo.Builder(JOB_ID, new ComponentName(ctx, GuardJob.class))
                .setPeriodic(15 * 60 * 1000L, 5 * 60 * 1000L)
                .setPersisted(true)
                .build();
        js.schedule(job);
        Log.i("BTPipe", "守护任务已注册");
    }

    @Override
    public boolean onStartJob(JobParameters params) {
        boolean isWatch = getPackageManager().hasSystemFeature("android.hardware.type.watch");
        if (isWatch && !WatchProxyService.RUNNING) {
            Log.i("BTPipe", "守护：手表服务未运行，拉起");
            startForegroundService(new android.content.Intent(this, WatchProxyService.class));
        } else if (!isWatch && !PhoneService.RUNNING) {
            Log.i("BTPipe", "守护：手机服务未运行，拉起");
            startForegroundService(new android.content.Intent(this, PhoneService.class));
        }
        return false;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return true;
    }
}

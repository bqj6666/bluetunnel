package io.github.bqj6666.bluetunnel

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Log

/** 周期守护：服务没跑就拉起；有 Shizuku 权限时用 shell 兜底 */
class GuardJob : JobService() {

    companion object {
        private const val JOB_ID = 0x6274
        fun schedule(ctx: Context) {
            val js = ctx.getSystemService(JobScheduler::class.java) ?: return
            val job = JobInfo.Builder(JOB_ID, ComponentName(ctx, GuardJob::class.java))
                .setPeriodic(15 * 60 * 1000L, 5 * 60 * 1000L)
                .setPersisted(true)
                .build()
            runCatching { js.schedule(job) }
            Log.i("BTPipe", "守护任务已注册")
        }
    }

    override fun onStartJob(params: JobParameters): Boolean {
        val isWatch = packageManager.hasSystemFeature("android.hardware.type.watch")
        if (isWatch && !WatchProxyService.RUNNING) {
            Log.i("BTPipe", "守护：手表服务未运行，拉起")
            runCatching { startForegroundService(android.content.Intent(this, WatchProxyService::class.java)) }
            ShizukuBridge.startWatchService()
        } else if (!isWatch && !PhoneService.RUNNING) {
            Log.i("BTPipe", "守护：手机服务未运行，拉起")
            runCatching { startForegroundService(android.content.Intent(this, PhoneService::class.java)) }
            ShizukuBridge.startPhoneService()
        }
        return false
    }

    override fun onStopJob(params: JobParameters) = true
}

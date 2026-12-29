package io.github.bqj6666.bluetunnel

import android.content.Context
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 文件日志：logcat 缓冲容易被刷爆，关键路径同时落盘 */
object FileLog {
    private val fmt = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue() = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)
    }
    private val lock = Any()

    fun log(ctx: Context, msg: String) {
        Log.i("BTPipe", msg)
        runCatching {
            val line = "${fmt.get()?.format(Date()).orEmpty()} $msg\n"
            synchronized(lock) {
                val dir = ctx.getExternalFilesDir(null) ?: ctx.filesDir
                val f = File(dir, "btpipe.log")
                if (f.exists() && f.length() > 1_000_000) f.delete()
                f.appendText(line)
            }
        }
    }
}

package com.eta.btpipe

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.Intent
import android.os.IBinder
import android.util.Log
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID

/** 手机侧：蓝牙服务端 + 多路复用转发 */
class PhoneService : Service() {

    companion object {
        const val TAG = "BTPipe"
        val SVC: UUID = UUID.fromString("8b7f1e2a-5c1d-4a3e-9f2b-1c7d6e5f4a3b")
        @Volatile var RUNNING = false
    }

    @Volatile private var running = true

    override fun onCreate() {
        super.onCreate()
        RUNNING = true
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("btpipe", "BT Pipe", NotificationManager.IMPORTANCE_MIN))
        startForeground(1, Notification.Builder(this, "btpipe")
            .setContentTitle("BT Pipe")
            .setContentText("蓝牙共享运行中")
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .build())
        Log.i(TAG, "PhoneService 启动")
        Thread { acceptLoop() }.start()
    }

    private fun acceptLoop() {
        val ad = BluetoothAdapter.getDefaultAdapter()
        while (running) {
            try {
                ad.listenUsingRfcommWithServiceRecord("BTPipe", SVC).use { ss: BluetoothServerSocket ->
                    Log.i(TAG, "服务端监听中")
                    while (running) {
                        val s = ss.accept()
                        Log.i(TAG, "连接来自 ${s.remoteDevice.address}")
                        Thread { session(s) }.start()
                    }
                }
            } catch (t: Throwable) {
                Log.i(TAG, "监听异常: $t")
                try { Thread.sleep(1000) } catch (_: InterruptedException) {}
            }
        }
    }

    private fun session(bt: BluetoothSocket) {
        val targets = HashMap<Int, Socket>()
        val wlock = Any()
        try {
            val input = DataInputStream(bt.inputStream)
            val out = DataOutputStream(bt.outputStream)
            while (true) {
                val f = Frames.read(input)
                when (f.type) {
                    Frames.PING -> Frames.writeSmall(out, Frames.PONG, 0, "PONG")
                    Frames.OPEN -> {
                        val hp = String(f.payload, Charsets.UTF_8)
                        val idx = hp.lastIndexOf(':')
                        val host = hp.substring(0, idx)
                        val port = hp.substring(idx + 1).toInt()
                        val t = Socket()
                        try {
                            t.connect(InetSocketAddress(host, port), 9000)
                            targets[f.id] = t
                            Frames.writeSmall(out, Frames.OPEN_OK, f.id, "OK")
                            Log.i(TAG, "stream ${f.id} -> $hp")
                            pump(f.id, t, out, wlock)
                        } catch (e: Exception) {
                            Frames.writeSmall(out, Frames.OPEN_FAIL, f.id, e.toString())
                            Log.i(TAG, "stream ${f.id} 失败 $e")
                            runCatching { t.close() }
                        }
                    }
                    Frames.DATA -> targets[f.id]?.let {
                        it.getOutputStream().write(f.payload)
                        it.getOutputStream().flush()
                    }
                    Frames.CLOSE -> targets.remove(f.id)?.let { runCatching { it.close() } }
                }
            }
        } catch (e: Exception) {
            Log.i(TAG, "会话结束: $e")
        } finally {
            targets.values.forEach { runCatching { it.close() } }
            runCatching { bt.close() }
        }
    }

    private fun pump(id: Int, t: Socket, out: DataOutputStream, wlock: Any) {
        Thread {
            val buf = ByteArray(4096)
            try {
                val ins = t.getInputStream()
                while (true) {
                    val n = ins.read(buf)
                    if (n <= 0) break
                    synchronized(wlock) { Frames.write(out, Frames.DATA, id, buf, n) }
                }
            } catch (_: Exception) {
            } finally {
                runCatching { synchronized(wlock) { Frames.write(out, Frames.CLOSE, id, null, 0) } }
            }
        }.start()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        running = false
        RUNNING = false
        super.onDestroy()
    }
}

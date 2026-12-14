package io.github.bqj6666.bluetunnel

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import io.github.bqj6666.bluetunnel.ui.TunnelState
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.content.Intent
import android.content.pm.PackageManager
import android.os.IBinder
import android.provider.Settings
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue

/** 手表侧：常驻单条蓝牙通道 + 多路复用 + 本地 HTTP 代理 */
class WatchProxyService : Service() {

    private fun flog(m: String) = FileLog.log(this, m)

    companion object {
        const val ACTION_HEAL = "io.github.bqj6666.bluetunnel.HEAL"
        const val TAG = "BTPipe"
        const val PORT = 7890
        @Volatile var RUNNING = false
    }

    private class Stream(val id: Int) {
        val queue = LinkedBlockingQueue<ByteArray>()
        val opened = CountDownLatch(1)
        @Volatile var ok = false
        @Volatile var closed = false
    }

    @Volatile private var bt: BluetoothSocket? = null
    @Volatile private var bout: DataOutputStream? = null
    private val wlock = Any()
    private val streams = HashMap<Int, Stream>()
    private var nextId = 1
    @Volatile private var lastPong = System.currentTimeMillis()
    @Volatile private var silentStrikes = 0
    @Volatile private var reconnectDelayMs = 5000L
    @Volatile private var running = true

    private var wakeLock: android.os.PowerManager.WakeLock? = null

    override fun onCreate() {
        io.github.bqj6666.bluetunnel.ui.TunnelState.attach(this)   // 服务启动也能恢复上次设备名
        super.onCreate()
        RUNNING = true
        val nm = getSystemService(NotificationManager::class.java)
        // 通知权限保持授予（前台服务才不会被回收），但频道设为 NONE，用户侧完全无感
        runCatching { nm.deleteNotificationChannel("btpipe") }
        nm.createNotificationChannel(
            NotificationChannel("btpipe", "BT Pipe", NotificationManager.IMPORTANCE_NONE)
        )
        startForeground(1, Notification.Builder(this, "btpipe")
            .setContentTitle("BT Pipe")
            .setContentText("蓝牙代理运行中")
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .build())
        flog("WatchProxyService 启动")
        ensureProxySetting()
        runCatching {
            val pm = getSystemService(POWER_SERVICE) as android.os.PowerManager
            wakeLock = pm.newWakeLock(
                android.os.PowerManager.PARTIAL_WAKE_LOCK, "BlueTunnel::bt"
            ).apply { setReferenceCounted(false); acquire(12 * 60 * 60 * 1000L) }
        }
        Thread { btLoop() }.start()
        // 轻量状态同步：把真实通道状态回写给 UI，避免界面停在“未连接”
        if (KeepAlive.enabled(this)) Thread { KeepAlive.apply() }.start()
        Thread {
            while (running) {
                runCatching {
                    TunnelState.streams(streams.size)
                    if (bt != null) {
                        TunnelState.phase(TunnelState.Phase.CONNECTED, "蓝牙通道正常")
                    } else if (TunnelState.state.value.phase == TunnelState.Phase.CONNECTED) {
                        TunnelState.phase(TunnelState.Phase.IDLE, "等待通道建立")
                    }
                }
                try { Thread.sleep(3000) } catch (_: InterruptedException) {}
            }
        }.also { it.isDaemon = true; it.name = "stateTicker" }.start()
        Thread { proxyLoop() }.start()
        Thread { heartbeatLoop() }.start()
    }

    private fun ensureProxySetting() {
        if (checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS) != PackageManager.PERMISSION_GRANTED) {
            flog("无 WRITE_SECURE_SETTINGS，跳过代理自动设置")
            return
        }
        runCatching {
            Settings.Global.putString(contentResolver, Settings.Global.HTTP_PROXY, "127.0.0.1:$PORT")
            flog("已自动设置系统代理 127.0.0.1:$PORT")
        }
    }

    private fun clearProxySetting() {
        if (checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS) != PackageManager.PERMISSION_GRANTED) return
        runCatching {
            Settings.Global.putString(contentResolver, Settings.Global.HTTP_PROXY, ":0")
            flog("已清除系统代理")
        }
    }

    private fun btLoop() {
        var backoff = 1
        while (running) {
            try {
                connectOnce()
                val t0 = System.currentTimeMillis()
                lastPong = t0
                val reader = Thread { runCatching { readLoop() }.onFailure { flog("readLoop: $it") } }
                reader.start()
                if (!waitPong(t0)) {
                    closeBt()
                    reader.join(2000)
                    throw java.io.IOException("握手超时，丢弃旧通道")
                }
                TunnelState.phase(TunnelState.Phase.CONNECTED, "蓝牙通道已建立")
                TunnelState.handshake(System.currentTimeMillis() - t0)
                reader.join()
                TunnelState.phase(TunnelState.Phase.ERROR, "通道断开")
                backoff = 1
            } catch (e: Exception) {
                flog("蓝牙通道断开: $e")
            }
            closeBt()
            try { Thread.sleep(backoff * 1000L) } catch (_: InterruptedException) {}
            backoff = minOf(backoff * 2, 30)
        }
    }

    /** 建链后 PING/PONG 验证通道是否真活，避免复用僵尸连接 */
    private fun waitPong(t0: Long): Boolean {
        val out = bout ?: return false
        return try {
            synchronized(wlock) { Frames.writeSmall(out, Frames.PING, 0, "PING") }
            val deadline = t0 + 6000
            while (System.currentTimeMillis() < deadline) {
                if (lastPong > t0) return true
                Thread.sleep(100)
            }
            flog("握手超时")
            false
        } catch (e: Exception) {
            flog("握手异常: $e")
            false
        }
    }

    private fun connectOnce() {
        val ad = BluetoothAdapter.getDefaultAdapter()
        var last: Exception? = null
        for (d in ad.bondedDevices) {
            // 先试固定通道 1（与可用版本一致），失败再走 SDP
            try {
                val m = d.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
                val s = m.invoke(d, 1) as BluetoothSocket
                s.connect()
                bt = s
                bout = DataOutputStream(s.outputStream)
                flog("蓝牙通道已建立(反射) -> ${d.address}")
                return
            } catch (e: Exception) { last = e }
            try {
                val s = d.createRfcommSocketToServiceRecord(PhoneService.SVC)
                s.connect()
                bt = s
                bout = DataOutputStream(s.outputStream)
                flog("蓝牙通道已建立 -> ${d.address}")
                return
            } catch (e: Exception) { last = e }
        }
        throw last ?: Exception("无已配对设备")
    }

    private fun readLoop() {
        val input = DataInputStream(bt!!.inputStream)
        while (true) {
            val f = Frames.read(input)
            lastPong = System.currentTimeMillis()   // 任何入站帧都算链路存活
            if (f.type == Frames.PONG) continue
            val st = streams[f.id] ?: continue
            when (f.type) {
                Frames.OPEN_OK -> { st.ok = true; st.opened.countDown() }
                Frames.OPEN_FAIL -> { st.ok = false; st.opened.countDown() }
                Frames.DATA -> {
                    TunnelState.addRx(f.payload.size)
                    st.queue.offer(f.payload)
                }
                Frames.CLOSE -> { st.closed = true; st.queue.offer(ByteArray(0)) }
            }
        }
    }

    private fun closeBt() {
        runCatching { bt?.close() }
        bt = null
        bout = null
        // 拷贝快照后再遍历，避免其他线程增删 stream 触发 ConcurrentModificationException
        val snapshot = runCatching { streams.values.toList() }.getOrDefault(emptyList())
        snapshot.forEach { st ->
            runCatching {
                st.closed = true
                st.opened.countDown()
                st.queue.offer(ByteArray(0))
            }
        }
    }

    private fun heartbeatLoop() {
        while (running) {
            try { Thread.sleep(15000) } catch (_: InterruptedException) {}
            val out = bout ?: continue
            try {
                synchronized(wlock) { Frames.writeSmall(out, Frames.PING, 0, "PING") }
            } catch (e: Exception) {
                flog("心跳发送失败: $e")
                closeBt()
                continue
            }
            val idle = System.currentTimeMillis() - lastPong
            if (idle > 45000) {
                silentStrikes++
                flog("通道静默 ${idle / 1000}s（第 $silentStrikes 次）")
                if (silentStrikes >= 1) {
                    silentStrikes = 0
                    reconnectDelayMs = minOf(reconnectDelayMs * 2, 60000L)
                    closeBt()
                    flog("重连退避 ${reconnectDelayMs / 1000}s")
                    runCatching { Thread.sleep(reconnectDelayMs) }
                    continue
                }
            } else {
                silentStrikes = 0
                reconnectDelayMs = 5000L
            }
        }
    }

    private fun proxyLoop() {
        while (running) {
            try {
                ServerSocket(PORT, 128, InetAddress.getByName("127.0.0.1")).use { ss ->
                    flog("本地代理 127.0.0.1:$PORT")
                    while (true) {
                        val c = ss.accept()
                        Thread { handleClient(c) }.start()
                    }
                }
            } catch (e: Exception) {
                flog("代理异常: $e")
                try { Thread.sleep(1000) } catch (_: InterruptedException) {}
            }
        }
    }

    private fun openStream(hostPort: String): Stream {
        val st: Stream
        synchronized(this) {
            st = Stream(nextId++)
            streams[st.id] = st
            TunnelState.streams(streams.size)
        }
        val out = bout ?: throw java.io.IOException("通道未建立")
        synchronized(wlock) { Frames.writeSmall(out, Frames.OPEN, st.id, hostPort) }
        flog("OPEN sent id=${st.id} $hostPort")
        st.opened.await()
        flog("OPEN result id=${st.id} ok=${st.ok}")
        return st
    }

    private fun handleClient(c: Socket) {
        var st: Stream? = null
        try {
            val ins = c.getInputStream()
            val out = c.getOutputStream()
            if (bout == null) {
                out.write("HTTP/1.1 502 Bad Gateway\r\n\r\n".toByteArray())
                out.flush(); c.close(); return
            }
            val line = readLine(ins) ?: run { c.close(); return }
            var hostPort: String
            var firstLine: String? = null
            if (line.startsWith("CONNECT ")) {
                hostPort = line.substring(8).split(" ")[0].trim()
                var h = readLine(ins)
                while (h != null && h.isNotEmpty()) h = readLine(ins)
            } else if (line.startsWith("GET http") || line.startsWith("POST http")) {
                val p = line.split(" ")
                val url = p[1]
                val rest = url.substring(url.indexOf("://") + 3)
                val slash = rest.indexOf('/')
                val host = if (slash > 0) rest.substring(0, slash) else rest
                val path = if (slash > 0) rest.substring(slash) else "/"
                hostPort = "$host:80"
                firstLine = "${p[0]} $path ${if (p.size > 2) p[2] else "HTTP/1.1"}"
            } else { c.close(); return }

            st = openStream(hostPort)
            if (!st.ok) {
                out.write("HTTP/1.1 502 Bad Gateway\r\n\r\n".toByteArray())
                out.flush(); c.close(); return
            }
            if (firstLine != null) send(Frames.DATA, st.id, "$firstLine\r\n".toByteArray())
            else {
                out.write("HTTP/1.1 200 Connection Established\r\n\r\n".toByteArray())
                out.flush()
            }
            val fs = st
            Thread {
                val buf = ByteArray(4096)
                try {
                    while (true) {
                        val n = ins.read(buf)
                        if (n <= 0) break
                        send(Frames.DATA, fs.id, buf.copyOf(n))
                    }
                } catch (_: Exception) {
                } finally { send(Frames.CLOSE, fs.id, null) }
            }.start()
            while (true) {
                val data = fs.queue.take()
                if (data.isEmpty() && fs.closed) break
                if (data.isNotEmpty()) { out.write(data); out.flush() }
            }
            c.close()
        } catch (e: Exception) {
            flog("代理会话结束: $e")
            runCatching { c.close() }
        } finally {
            st?.let {
                streams.remove(it.id)
                TunnelState.streams(streams.size)
            }
        }
    }

    private fun send(type: Int, id: Int, data: ByteArray?) {
        if (type == Frames.DATA) TunnelState.addTx(data?.size ?: 0)
        val out = bout ?: return
        synchronized(wlock) {
            runCatching { Frames.write(out, type, id, data, data?.size ?: 0) }
        }
    }

    private fun readLine(ins: InputStream): String? {
        val sb = StringBuilder()
        try {
            while (true) {
                val c = ins.read()
                if (c == -1) break
                if (c == '\n'.code) break
                if (c != '\r'.code) sb.append(c.toChar())
                if (sb.length > 8192) break
            }
        } catch (_: Exception) { return null }
        return if (sb.isEmpty()) null else sb.toString()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_HEAL) {
            flog("收到自愈请求：断开旧通道")
            closeBt()
        }
        return START_STICKY
    }

    
    /** 从最近任务划掉后，用非唤醒 AlarmManager 拉回服务（对齐 FxxkMoondrop 的兜底策略） */
    override fun onTaskRemoved(rootIntent: android.content.Intent?) {
        super.onTaskRemoved(rootIntent)
        runCatching {
            val am = getSystemService(ALARM_SERVICE) as android.app.AlarmManager
            val intent = android.content.Intent(this, this.javaClass)
            val pi = android.app.PendingIntent.getService(
                this, 0x6274, intent,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
            )
            // Doze 下 RTC 闹钟会被推迟，改用 allowWhileIdle
            if (android.os.Build.VERSION.SDK_INT >= 23) {
                am.setAndAllowWhileIdle(
                    android.app.AlarmManager.RTC,
                    System.currentTimeMillis() + 3000, pi
                )
            } else {
                am.set(android.app.AlarmManager.RTC, System.currentTimeMillis() + 3000, pi)
            }
            flog("任务被移除，已安排 3 秒后拉回服务")
        }
    }

override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        running = false
        RUNNING = false
        runCatching { wakeLock?.release() }
        closeBt()
        clearProxySetting()
        super.onDestroy()
    }
}

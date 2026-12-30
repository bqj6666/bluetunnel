package io.github.bqj6666.bluetunnel

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import io.github.bqj6666.bluetunnel.ui.TunnelState
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** 手表侧：常驻单条蓝牙通道 + 多路复用 + 本地 HTTP 代理 */
class WatchProxyService : Service() {

    private fun flog(m: String) = FileLog.log(this, m)

    companion object {
        const val ACTION_HEAL = "io.github.bqj6666.bluetunnel.HEAL"
        const val TAG = "BTPipe"
        const val PORT = 7890
        private const val PREFS = "bluetunnel"
        private const val KEY_LAST_PHONE = "last_phone_addr"
        private const val OPEN_TIMEOUT_SEC = 15L
        private const val HANDSHAKE_TIMEOUT_SEC = 5L
        private const val HEARTBEAT_INTERVAL_MS = 15_000L
        private const val HEARTBEAT_IDLE_TIMEOUT_MS = 45_000L
        @Volatile var RUNNING = false
    }

    private class Stream(val id: Int) {
        val queue = LinkedBlockingQueue<ByteArray>(512)
        val opened = CountDownLatch(1)
        @Volatile var ok = false
        val closed = AtomicBoolean(false)
    }

    @Volatile private var bt: BluetoothSocket? = null
    @Volatile private var connectingSocket: BluetoothSocket? = null
    @Volatile private var bout: DataOutputStream? = null
    @Volatile private var handshakeOk = false
    @Volatile private var handshakeLatch: CountDownLatch? = null
    @Volatile private var proxyServer: ServerSocket? = null
    private val wlock = Any()
    private val streams = ConcurrentHashMap<Int, Stream>()
    private val idLock = Any()
    private var nextId = 1
    @Volatile private var lastPongElapsed = SystemClock.elapsedRealtime()
    @Volatile private var running = true

    private var btThread: Thread? = null
    private var heartbeatThread: Thread? = null
    private var tickerThread: Thread? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        TunnelState.attach(this)
        super.onCreate()
        RUNNING = true
        TunnelState.serviceRunning(true)

        val nm = getSystemService(NotificationManager::class.java)
        runCatching { nm.deleteNotificationChannel("btpipe") }
        nm.createNotificationChannel(
            NotificationChannel("btpipe", "BT Pipe", NotificationManager.IMPORTANCE_NONE)
        )
        startForeground(
            1,
            Notification.Builder(this, "btpipe")
                .setContentTitle("BT Pipe")
                .setContentText("蓝牙代理运行中")
                .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
                .build()
        )
        flog("WatchProxyService 启动")
        ensureProxySetting()
        runCatching {
            val pm = getSystemService(POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK, "BlueTunnel::bt"
            ).apply { setReferenceCounted(false); acquire(12 * 60 * 60 * 1000L) }
        }.onFailure { flog("获取 WakeLock 失败: $it") }
        btThread = Thread({ btLoop() }, "bt-loop").also {
            it.isDaemon = true
            it.start()
        }
        if (KeepAlive.enabled(this)) {
            Thread({ KeepAlive.apply() }, "keepalive-apply").apply { isDaemon = true }.start()
        }
        tickerThread = Thread({
            while (running) {
                runCatching {
                    TunnelState.streams(streams.size)
                    val phase = TunnelState.state.value.phase
                    if (bt != null && handshakeOk) {
                        if (phase != TunnelState.Phase.CONNECTED) {
                            TunnelState.phase(TunnelState.Phase.CONNECTED, "蓝牙通道正常")
                        }
                    } else if (phase == TunnelState.Phase.CONNECTED) {
                        TunnelState.phase(TunnelState.Phase.IDLE, "等待通道建立")
                    }
                }
                try {
                    Thread.sleep(3000)
                } catch (_: InterruptedException) {
                    if (!running) break
                }
            }
        }, "stateTicker").also {
            it.isDaemon = true
            it.start()
        }
        Thread({ proxyLoop() }, "proxy-loop").apply { isDaemon = true }.start()
        heartbeatThread = Thread({ heartbeatLoop() }, "bt-heartbeat").also {
            it.isDaemon = true
            it.start()
        }
    }

    private fun hasBluetoothPermission(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    }

    private fun ensureProxySetting() {
        if (checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) != PackageManager.PERMISSION_GRANTED) {
            flog("无 WRITE_SECURE_SETTINGS，跳过代理自动设置")
            return
        }
        runCatching {
            Settings.Global.putString(contentResolver, Settings.Global.HTTP_PROXY, "127.0.0.1:$PORT")
            flog("已自动设置系统代理 127.0.0.1:$PORT")
        }
    }

    private fun clearProxySetting() {
        if (checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) != PackageManager.PERMISSION_GRANTED) return
        runCatching {
            Settings.Global.putString(contentResolver, Settings.Global.HTTP_PROXY, ":0")
            flog("已清除系统代理")
        }
    }

    private fun btLoop() {
        var backoff = 1
        while (running) {
            try {
                if (!hasBluetoothPermission()) {
                    TunnelState.phase(TunnelState.Phase.ERROR, "缺少蓝牙连接权限")
                    flog("缺少 BLUETOOTH_CONNECT 权限，3s 后重试")
                    Thread.sleep(3000)
                    continue
                }
                TunnelState.phase(TunnelState.Phase.CONNECTING, "正在连接手机")
                val (reader, _) = connectAndHandshake()
                backoff = 1
                reader.join()
                if (running) TunnelState.phase(TunnelState.Phase.ERROR, "通道断开")
            } catch (_: InterruptedException) {
                if (!running) break
                backoff = 1
                continue
            } catch (e: Exception) {
                if (running) {
                    flog("蓝牙通道断开: $e")
                    TunnelState.phase(TunnelState.Phase.ERROR, e.message ?: "通道断开")
                }
            }
            closeBt()
            if (!running) break
            try {
                Thread.sleep(backoff * 1000L)
            } catch (_: InterruptedException) {
                if (!running) break
                backoff = 1
                continue
            }
            backoff = minOf(backoff * 2, 30)
        }
    }

    private fun tryConnectReflect(d: BluetoothDevice): BluetoothSocket {
        val m = d.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
        val s = m.invoke(d, 1) as BluetoothSocket
        connectingSocket = s
        try {
            s.connect()
            return s
        } catch (e: Exception) {
            runCatching { s.close() }
            throw e
        } finally {
            connectingSocket = null
        }
    }

    private fun tryConnectSdp(d: BluetoothDevice): BluetoothSocket {
        val s = d.createRfcommSocketToServiceRecord(PhoneService.SVC)
        connectingSocket = s
        try {
            s.connect()
            return s
        } catch (e: Exception) {
            runCatching { s.close() }
            throw e
        } finally {
            connectingSocket = null
        }
    }

    /**
     * 对每台已配对设备优先尝试 SDP UUID（避免手机重启后 RFCOMM 通道 1 被 WearProxyService 抢占），
     * 只有连接或 PING/PONG 握手失败才回退到通道 1 反射，并逐候选校验握手。
     */
    private fun connectAndHandshake(): Pair<Thread, BluetoothDevice> {
        val bm = getSystemService(BluetoothManager::class.java)
        val ad: BluetoothAdapter? = bm?.adapter ?: @Suppress("DEPRECATION") BluetoothAdapter.getDefaultAdapter()
        if (ad == null || !ad.isEnabled) {
            throw IOException("蓝牙未开启")
        }
        val bonded = ad.bondedDevices.orEmpty()
        if (bonded.isEmpty()) throw IOException("无已配对设备")

        val lastAddr = runCatching {
            getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY_LAST_PHONE, null)
        }.getOrNull()
        val ordered = bonded.sortedByDescending { runCatching { it.address == lastAddr }.getOrDefault(false) }

        var lastError: Exception? = null
        for (d in ordered) {
            val addr = runCatching { d.address }.getOrDefault("unknown")
            val candidates = listOf<Pair<String, () -> BluetoothSocket>>(
                "SDP" to { tryConnectSdp(d) },
                "反射" to { tryConnectReflect(d) }
            )
            for ((via, connector) in candidates) {
                if (!running) throw IOException("服务已停止")
                val socket = try {
                    connector()
                } catch (e: Exception) {
                    lastError = e
                    continue
                }
                val out = try {
                    DataOutputStream(BufferedOutputStream(socket.outputStream, 16384))
                } catch (e: Exception) {
                    runCatching { socket.close() }
                    lastError = e
                    continue
                }
                val t0 = SystemClock.elapsedRealtime()
                val latch = CountDownLatch(1)
                handshakeOk = false
                handshakeLatch = latch
                bt = socket
                bout = out
                lastPongElapsed = t0
                flog("蓝牙通道已连接($via) -> $addr，等待握手")

                val reader = Thread({
                    runCatching { readLoop(socket) }
                        .onFailure { if (running) flog("readLoop($via): $it") }
                }, "bt-read").apply { isDaemon = true }
                reader.start()

                val pingSent = try {
                    synchronized(wlock) { Frames.writeSmall(out, Frames.PING, 0, "PING") }
                    true
                } catch (e: Exception) {
                    lastError = e
                    flog("握手发送失败($via -> $addr): $e")
                    false
                }

                val ok = pingSent && try {
                    latch.await(HANDSHAKE_TIMEOUT_SEC, TimeUnit.SECONDS)
                } catch (ie: InterruptedException) {
                    handshakeLatch = null
                    runCatching { socket.close() }
                    reader.join(1000)
                    if (bt === socket) {
                        bt = null
                        bout = null
                    }
                    throw ie
                }

                handshakeLatch = null
                if (ok && running && bt === socket) {
                    handshakeOk = true
                    val elapsed = (SystemClock.elapsedRealtime() - t0).coerceAtLeast(1L)
                    val name = runCatching { d.name }.getOrNull()
                    if (addr.isNotBlank() && addr != "unknown") {
                        runCatching {
                            getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                                .putString(KEY_LAST_PHONE, addr)
                                .apply()
                        }
                    }
                    TunnelState.watch(name?.takeIf { it.isNotBlank() } ?: addr)
                    TunnelState.phase(TunnelState.Phase.CONNECTED, "蓝牙通道已建立")
                    TunnelState.handshake(elapsed)
                    flog("蓝牙握手成功($via) -> $addr (${elapsed}ms)")
                    return reader to d
                }

                flog("握手超时($via -> $addr)，尝试下一种方式")
                handshakeOk = false
                runCatching { socket.close() }
                reader.join(1500)
                if (bt === socket) {
                    bt = null
                    bout = null
                }
                lastError = IOException("握手超时($via -> $addr)")
            }
        }
        throw lastError ?: IOException("无法连接已配对设备")
    }

    private fun readLoop(socket: BluetoothSocket) {
        val input = DataInputStream(BufferedInputStream(socket.inputStream, 16384))
        while (running && bt === socket) {
            val f = Frames.read(input)
            lastPongElapsed = SystemClock.elapsedRealtime()
            handshakeLatch?.countDown()
            if (f.type == Frames.PONG) continue
            val st = streams[f.id] ?: continue
            when (f.type) {
                Frames.OPEN_OK -> {
                    st.ok = true
                    st.opened.countDown()
                }
                Frames.OPEN_FAIL -> {
                    st.ok = false
                    st.opened.countDown()
                }
                Frames.DATA -> {
                    TunnelState.addRx(f.payload.size)
                    if (!st.closed.get()) {
                        val queued = runCatching {
                            st.queue.offer(f.payload, 10, TimeUnit.SECONDS)
                        }.getOrDefault(false)
                        if (!queued) {
                            flog("stream ${f.id} 本地接收队列拥塞超时，关闭流")
                            st.closed.set(true)
                            st.queue.clear()
                            st.queue.offer(ByteArray(0))
                        }
                    }
                }
                Frames.CLOSE -> {
                    st.closed.set(true)
                    st.opened.countDown()
                    if (!st.queue.offer(ByteArray(0))) {
                        st.queue.clear()
                        st.queue.offer(ByteArray(0))
                    }
                }
            }
        }
    }

    private fun closeBt() {
        handshakeOk = false
        handshakeLatch?.countDown()
        handshakeLatch = null
        val c = connectingSocket
        connectingSocket = null
        runCatching { c?.close() }
        val cur = bt
        bt = null
        bout = null
        runCatching { cur?.close() }
        val snapshot = streams.values.toList()
        snapshot.forEach { st ->
            runCatching {
                st.closed.set(true)
                st.opened.countDown()
                if (!st.queue.offer(ByteArray(0))) {
                    st.queue.clear()
                    st.queue.offer(ByteArray(0))
                }
            }
        }
    }

    private fun heartbeatLoop() {
        while (running) {
            try {
                Thread.sleep(HEARTBEAT_INTERVAL_MS)
            } catch (_: InterruptedException) {
                if (!running) break
                continue
            }
            val out = bout ?: continue
            if (!handshakeOk) continue
            try {
                synchronized(wlock) { Frames.writeSmall(out, Frames.PING, 0, "PING") }
            } catch (e: Exception) {
                if (running) flog("心跳发送失败: $e")
                closeBt()
                continue
            }
            val idle = SystemClock.elapsedRealtime() - lastPongElapsed
            if (idle > HEARTBEAT_IDLE_TIMEOUT_MS) {
                flog("通道静默 ${idle / 1000}s，主动断开触发重连")
                closeBt()
            }
        }
    }

    private fun proxyLoop() {
        while (running) {
            try {
                val ss = ServerSocket(PORT, 128, InetAddress.getByName("127.0.0.1"))
                proxyServer = ss
                ss.use {
                    flog("本地代理 127.0.0.1:$PORT")
                    while (running) {
                        val c = try {
                            ss.accept()
                        } catch (e: IOException) {
                            if (running) throw e
                            break
                        }
                        Thread({ handleClient(c) }, "proxy-client").apply { isDaemon = true }.start()
                    }
                }
            } catch (e: Exception) {
                if (running) {
                    flog("代理异常: $e")
                    try { Thread.sleep(1000) } catch (_: InterruptedException) {}
                }
            } finally {
                proxyServer = null
            }
        }
    }

    private fun allocateStreamId(): Int {
        synchronized(idLock) {
            var attempts = 0
            while (attempts < 65535) {
                val id = nextId
                nextId = if (nextId >= 65535) 1 else nextId + 1
                if (!streams.containsKey(id)) return id
                attempts++
            }
            throw IOException("流 ID 已耗尽")
        }
    }

    private fun openStream(hostPort: String): Stream {
        val out = bout ?: throw IOException("通道未建立")
        if (!handshakeOk) throw IOException("通道握手未完成")
        val id = allocateStreamId()
        val st = Stream(id)
        streams[id] = st
        TunnelState.streams(streams.size)
        try {
            synchronized(wlock) { Frames.writeSmall(out, Frames.OPEN, id, hostPort) }
        } catch (e: Exception) {
            streams.remove(id)
            TunnelState.streams(streams.size)
            throw e
        }
        flog("OPEN sent id=$id $hostPort")
        val signaled = st.opened.await(OPEN_TIMEOUT_SEC, TimeUnit.SECONDS)
        if (!signaled) {
            flog("OPEN 超时 id=$id $hostPort")
            send(Frames.CLOSE, id, null)
            throw IOException("OPEN 超时")
        }
        flog("OPEN result id=$id ok=${st.ok}")
        return st
    }

    private fun parseHttpProxyLine(line: String): Pair<String, String>? {
        val parts = line.split(" ")
        if (parts.size < 2) return null
        val method = parts[0].uppercase()
        val supported = method in setOf("GET", "POST", "PUT", "DELETE", "HEAD", "OPTIONS", "PATCH")
        if (!supported) return null
        val rawUrl = parts[1]
        if (!rawUrl.startsWith("http://", ignoreCase = true)) return null
        val uri = runCatching { URI(rawUrl) }.getOrNull() ?: return null
        val host = uri.host ?: return null
        val port = if (uri.port > 0) uri.port else 80
        val hostPort = if (host.contains(':')) "[$host]:$port" else "$host:$port"
        val rawPath = uri.rawPath?.takeIf { it.isNotEmpty() } ?: "/"
        val pathAndQuery = if (!uri.rawQuery.isNullOrEmpty()) "$rawPath?${uri.rawQuery}" else rawPath
        val version = if (parts.size > 2) parts[2] else "HTTP/1.1"
        return hostPort to "$method $pathAndQuery $version"
    }

    private fun handleClient(c: Socket) {
        var st: Stream? = null
        try {
            val ins = c.getInputStream()
            val out = c.getOutputStream()
            if (bout == null || !handshakeOk) {
                out.write("HTTP/1.1 502 Bad Gateway\r\n\r\n".toByteArray())
                out.flush()
                c.close()
                return
            }
            val line = readLine(ins) ?: run { c.close(); return }
            val hostPort: String
            var firstLine: String? = null
            if (line.startsWith("CONNECT ", ignoreCase = true)) {
                val target = line.substring(8).split(" ")[0].trim()
                hostPort = if (target.contains(':')) target else "$target:443"
                var h = readLine(ins)
                while (h != null && h.isNotEmpty()) h = readLine(ins)
            } else {
                val parsed = parseHttpProxyLine(line) ?: run { c.close(); return }
                hostPort = parsed.first
                firstLine = parsed.second
            }

            st = openStream(hostPort)
            if (!st.ok) {
                out.write("HTTP/1.1 502 Bad Gateway\r\n\r\n".toByteArray())
                out.flush()
                c.close()
                return
            }
            if (firstLine != null) {
                send(Frames.DATA, st.id, "$firstLine\r\n".toByteArray())
            } else {
                out.write("HTTP/1.1 200 Connection Established\r\n\r\n".toByteArray())
                out.flush()
            }
            val fs = st
            Thread({
                val buf = ByteArray(4096)
                try {
                    while (!fs.closed.get()) {
                        val n = ins.read(buf)
                        if (n <= 0) break
                        send(Frames.DATA, fs.id, buf.copyOf(n))
                    }
                } catch (_: Exception) {
                } finally {
                    send(Frames.CLOSE, fs.id, null)
                }
            }, "proxy-up-${fs.id}").apply { isDaemon = true }.start()

            while (true) {
                val data = fs.queue.take()
                if (data.isEmpty() && fs.closed.get()) break
                if (data.isNotEmpty()) {
                    out.write(data)
                    out.flush()
                }
            }
            c.close()
        } catch (e: Exception) {
            if (running) flog("代理会话结束: $e")
            runCatching { c.close() }
        } finally {
            st?.let {
                it.closed.set(true)
                streams.remove(it.id)
                TunnelState.streams(streams.size)
            }
        }
    }

    private fun send(type: Int, id: Int, data: ByteArray?) {
        if (type == Frames.DATA && data != null && data.isNotEmpty()) {
            TunnelState.addTx(data.size)
        }
        val out = bout ?: return
        runCatching {
            synchronized(wlock) { Frames.write(out, type, id, data, data?.size ?: 0) }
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
        } catch (_: Exception) {
            return null
        }
        return if (sb.isEmpty()) null else sb.toString()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_HEAL) {
            flog("收到自愈请求：断开旧通道并立即重连")
            TunnelState.phase(TunnelState.Phase.CONNECTING, "正在重建通道")
            Thread({
                closeBt()
                btThread?.interrupt()
            }, "watch-heal").apply { isDaemon = true }.start()
        }
        return START_STICKY
    }

    /** 从最近任务划掉后，用非唤醒 AlarmManager 拉回服务 */
    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        runCatching {
            val am = getSystemService(ALARM_SERVICE) as AlarmManager
            val intent = Intent(this, this.javaClass)
            val pi = PendingIntent.getService(
                this,
                0x6274,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            am.setAndAllowWhileIdle(
                AlarmManager.RTC,
                System.currentTimeMillis() + 3000,
                pi
            )
            flog("任务被移除，已安排 3 秒后拉回服务")
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        running = false
        RUNNING = false
        tickerThread?.interrupt()
        heartbeatThread?.interrupt()
        btThread?.interrupt()
        runCatching { proxyServer?.close() }
        runCatching { wakeLock?.release() }
        closeBt()
        clearProxySetting()
        TunnelState.serviceRunning(false)
        TunnelState.streams(0)
        TunnelState.phase(TunnelState.Phase.IDLE, "已停止")
        super.onDestroy()
    }
}

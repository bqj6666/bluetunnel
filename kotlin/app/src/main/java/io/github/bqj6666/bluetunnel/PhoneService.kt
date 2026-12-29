package io.github.bqj6666.bluetunnel

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.os.IBinder
import io.github.bqj6666.bluetunnel.ui.TunnelState
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** 手机侧：蓝牙服务端 + 多路复用转发 */
class PhoneService : Service() {

    private fun flog(m: String) = FileLog.log(this, m)

    companion object {
        const val TAG = "BTPipe"
        val SVC: UUID = UUID.fromString("8b7f1e2a-5c1d-4a3e-9f2b-1c7d6e5f4a3b")
        @Volatile var RUNNING = false
    }

    private class OutboundStream(val id: Int) {
        val queue = LinkedBlockingQueue<ByteArray>(256)
        val closed = AtomicBoolean(false)
        @Volatile var socket: Socket? = null
    }

    @Volatile private var running = true
    @Volatile private var sessionActive = false
    @Volatile private var currentBt: BluetoothSocket? = null
    @Volatile private var serverSocket: BluetoothServerSocket? = null
    @Volatile private var activeStreams = 0

    @Volatile private var lastNetReset = 0L
    @Volatile private var lastNetwork: Network? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private val liveSockets: MutableSet<Socket> = ConcurrentHashMap.newKeySet()

    private val openExecutor = Executors.newCachedThreadPool { r ->
        Thread(r, "bt-open").apply { isDaemon = true }
    }
    private var tickerThread: Thread? = null

    private val failTimes = ArrayDeque<Long>()
    @Volatile private var lastCompanionKill = 0L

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
                .setContentText("蓝牙共享运行中")
                .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
                .build()
        )
        flog("PhoneService 启动")
        Thread({ acceptLoop() }, "bt-accept").apply { isDaemon = true }.start()
        watchNetwork()
        tickerThread = Thread({
            while (running) {
                runCatching {
                    val phase = TunnelState.state.value.phase
                    if (sessionActive) {
                        if (phase != TunnelState.Phase.CONNECTED) {
                            TunnelState.phase(TunnelState.Phase.CONNECTED, "手表已连接")
                        }
                    } else if (phase == TunnelState.Phase.CONNECTED) {
                        TunnelState.phase(TunnelState.Phase.IDLE, "等待手表连接")
                    }
                    TunnelState.streams(activeStreams)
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
    }

    /** 连续 OPEN 失败 → 温和重启 Wear 伴侣（am kill，系统会自动拉回），冷却 10 分钟 */
    @Synchronized
    private fun noteOpenFailure() {
        val now = System.currentTimeMillis()
        failTimes.addLast(now)
        while (failTimes.isNotEmpty() && now - failTimes.first() > 60000L) failTimes.removeFirst()
        if (failTimes.size < 2) return
        if (now - lastCompanionKill < 10 * 60 * 1000L) return
        lastCompanionKill = now
        failTimes.clear()
        flog("60s 内 OPEN 失败 2 次，am kill Wear 伴侣以重建网络")
        Thread({
            val root = runCatching {
                val p = Runtime.getRuntime().exec(arrayOf("su", "-c", "id"))
                val done = p.waitFor(5, TimeUnit.SECONDS)
                if (!done) { p.destroyForcibly(); false } else p.exitValue() == 0
            }.getOrDefault(false)
            if (root) {
                runCatching {
                    val p = Runtime.getRuntime().exec(
                        arrayOf("su", "-c", "am kill com.google.android.apps.wear.companion")
                    )
                    if (!p.waitFor(5, TimeUnit.SECONDS)) p.destroyForcibly()
                }
                flog("伴侣已 am kill（root）")
            } else {
                val cmd = "am force-stop com.google.android.apps.wear.companion; " +
                    "sleep 1; monkey -p com.google.android.apps.wear.companion -c android.intent.category.LAUNCHER 1"
                val ok = ShizukuBridge.shell(cmd)
                flog("伴侣已 force-stop 并拉起（shizuku=$ok）")
            }
        }, "companion-heal").apply { isDaemon = true }.start()
    }

    private fun closeLiveSockets(reason: String) {
        val now = System.currentTimeMillis()
        if (liveSockets.isEmpty()) {
            flog("$reason（无活跃出站流）")
            return
        }
        if (now - lastNetReset < 10000L) return
        lastNetReset = now
        val snapshot = liveSockets.toList()
        liveSockets.clear()
        snapshot.forEach { runCatching { it.close() } }
        flog("$reason，关闭旧网络上的 ${snapshot.size} 条流，蓝牙会话保留")
    }

    private fun watchNetwork() {
        runCatching {
            val cm = getSystemService(ConnectivityManager::class.java) ?: return
            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    val prev = lastNetwork
                    lastNetwork = network
                    if (prev == null || prev == network) return
                    closeLiveSockets("默认网络切换（VPN 重连）")
                }

                override fun onLost(network: Network) {
                    if (lastNetwork == network) {
                        lastNetwork = null
                    }
                    closeLiveSockets("默认网络断开（VPN 断开）")
                }
            }
            networkCallback = cb
            cm.registerDefaultNetworkCallback(cb)
        }
    }

    private fun hasBluetoothPermission(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    }

    private fun acceptLoop() {
        val bm = getSystemService(BluetoothManager::class.java)
        while (running) {
            if (!hasBluetoothPermission()) {
                TunnelState.phase(TunnelState.Phase.ERROR, "缺少蓝牙连接权限，请在设置中授权")
                flog("缺少 BLUETOOTH_CONNECT 权限，等待授权")
                try { Thread.sleep(3000) } catch (_: InterruptedException) {}
                continue
            }
            val ad: BluetoothAdapter? = bm?.adapter ?: @Suppress("DEPRECATION") BluetoothAdapter.getDefaultAdapter()
            if (ad == null || !ad.isEnabled) {
                TunnelState.phase(TunnelState.Phase.ERROR, "蓝牙未开启")
                flog("蓝牙未开启，3s 后重试")
                try { Thread.sleep(3000) } catch (_: InterruptedException) {}
                continue
            }
            if (!sessionActive && TunnelState.state.value.phase == TunnelState.Phase.ERROR) {
                TunnelState.phase(TunnelState.Phase.IDLE, "等待手表连接")
            }
            try {
                val ss = ad.listenUsingRfcommWithServiceRecord("BTPipe", SVC)
                serverSocket = ss
                ss.use {
                    flog("服务端监听中")
                    var lastAccept = System.currentTimeMillis()
                    var staleRounds = 0
                    while (running) {
                        val s = try {
                            ss.accept(60000)
                        } catch (_: SocketTimeoutException) {
                            if (!sessionActive && System.currentTimeMillis() - lastAccept > 90000) {
                                staleRounds++
                                flog("监听空闲 ${(System.currentTimeMillis() - lastAccept) / 1000}s，重建通道（第 $staleRounds 次）")
                                break
                            }
                            continue
                        } catch (e: IOException) {
                            if (running) flog("accept 异常: $e，重建监听")
                            break
                        }
                        if (!running) {
                            runCatching { s.close() }
                            break
                        }
                        lastAccept = System.currentTimeMillis()
                        staleRounds = 0
                        val addr = runCatching { s.remoteDevice.address }.getOrDefault("unknown")
                        val name = runCatching { s.remoteDevice.name }.getOrNull()
                        flog("连接来自 $addr")

                        // 新会话接管前主动断开旧会话，防止僵尸连接残留或状态互相覆盖
                        val old = currentBt
                        currentBt = s
                        if (old != null && old !== s) {
                            runCatching { old.close() }
                        }
                        sessionActive = true
                        TunnelState.watch(name?.takeIf { it.isNotBlank() } ?: addr)
                        TunnelState.phase(TunnelState.Phase.CONNECTED, "手表已连接")
                        Thread({ session(s) }, "bt-session").apply { isDaemon = true }.start()
                    }
                }
            } catch (se: SecurityException) {
                TunnelState.phase(TunnelState.Phase.ERROR, "蓝牙权限被拒绝")
                flog("监听权限异常: $se")
                try { Thread.sleep(3000) } catch (_: InterruptedException) {}
            } catch (t: Throwable) {
                if (running) flog("监听异常: $t")
                try { Thread.sleep(3000) } catch (_: InterruptedException) {}
            } finally {
                serverSocket = null
            }
        }
    }

    private fun parseHostPort(payload: String): Pair<String, Int>? {
        val trimmed = payload.trim()
        val idx = trimmed.lastIndexOf(':')
        if (idx <= 0 || idx >= trimmed.length - 1) return null
        val host = trimmed.substring(0, idx).removePrefix("[").removeSuffix("]")
        val port = trimmed.substring(idx + 1).toIntOrNull() ?: return null
        if (host.isBlank() || port !in 1..65535) return null
        return host to port
    }

    private fun session(bt: BluetoothSocket) {
        val streams = ConcurrentHashMap<Int, OutboundStream>()
        val wlock = Any()
        val sessionAlive = AtomicBoolean(true)

        fun updateStreamCount() {
            if (currentBt === bt) {
                activeStreams = streams.size
                TunnelState.streams(activeStreams)
            }
        }

        fun closeStream(out: DataOutputStream?, id: Int, sendClose: Boolean) {
            val st = streams.remove(id) ?: return
            st.closed.set(true)
            st.socket?.let { sock ->
                liveSockets.remove(sock)
                runCatching { sock.close() }
            }
            if (!st.queue.offer(ByteArray(0))) {
                st.queue.clear()
                st.queue.offer(ByteArray(0))
            }
            updateStreamCount()
            if (sendClose && out != null && sessionAlive.get()) {
                runCatching {
                    synchronized(wlock) { Frames.write(out, Frames.CLOSE, id, null, 0) }
                }
            }
        }

        var outRef: DataOutputStream? = null
        try {
            val input = DataInputStream(BufferedInputStream(bt.inputStream, 16384))
            val out = DataOutputStream(BufferedOutputStream(bt.outputStream, 16384))
            outRef = out
            while (running && sessionAlive.get()) {
                val f = Frames.read(input)
                if (f.type != Frames.DATA && f.type != Frames.PING) {
                    flog("frame type=${f.type} id=${f.id} len=${f.payload.size}")
                }
                when (f.type) {
                    Frames.PING -> synchronized(wlock) {
                        Frames.writeSmall(out, Frames.PONG, 0, "PONG")
                    }
                    Frames.OPEN -> {
                        val hp = String(f.payload, Charsets.UTF_8)
                        val parsed = parseHostPort(hp)
                        if (parsed == null) {
                            flog("stream ${f.id} 非法地址: $hp")
                            synchronized(wlock) {
                                Frames.writeSmall(out, Frames.OPEN_FAIL, f.id, "invalid host:port")
                            }
                            continue
                        }
                        val (host, port) = parsed
                        // 先登记流，再异步建链，避免单个慢目标阻塞整条 RFCOMM 读循环
                        val st = OutboundStream(f.id)
                        streams[f.id] = st
                        updateStreamCount()
                        openExecutor.execute {
                            val t = Socket()
                            try {
                                t.connect(InetSocketAddress(host, port), 9000)
                                if (!sessionAlive.get() || st.closed.get()) {
                                    runCatching { t.close() }
                                    return@execute
                                }
                                st.socket = t
                                liveSockets.add(t)
                                startWriter(t, st, out) { closeStream(out, f.id, sendClose = true) }
                                synchronized(wlock) {
                                    Frames.writeSmall(out, Frames.OPEN_OK, f.id, "OK")
                                }
                                flog("stream ${f.id} -> $host:$port")
                                pump(f.id, t, out, wlock) { closeStream(out, f.id, sendClose = true) }
                            } catch (e: Exception) {
                                noteOpenFailure()
                                flog("stream ${f.id} 失败 $e")
                                runCatching { t.close() }
                                closeStream(out, f.id, sendClose = false)
                                if (sessionAlive.get()) {
                                    runCatching {
                                        synchronized(wlock) {
                                            Frames.writeSmall(out, Frames.OPEN_FAIL, f.id, e.toString())
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Frames.DATA -> {
                        TunnelState.addRx(f.payload.size)
                        streams[f.id]?.let { st ->
                            if (!st.closed.get()) {
                                runCatching {
                                    st.queue.offer(f.payload, 5, TimeUnit.SECONDS)
                                }
                            }
                        }
                    }
                    Frames.CLOSE -> {
                        closeStream(out, f.id, sendClose = false)
                    }
                }
            }
        } catch (e: Exception) {
            if (running && currentBt === bt) flog("会话结束: $e")
        } finally {
            sessionAlive.set(false)
            val ids = streams.keys.toList()
            ids.forEach { closeStream(outRef, it, sendClose = false) }
            runCatching { bt.close() }
            if (currentBt === bt) {
                currentBt = null
                sessionActive = false
                activeStreams = 0
                TunnelState.streams(0)
                TunnelState.phase(
                    TunnelState.Phase.IDLE,
                    if (running) "等待手表连接" else "已停止"
                )
            }
        }
    }

    private fun startWriter(
        t: Socket,
        st: OutboundStream,
        out: DataOutputStream,
        onDone: () -> Unit
    ) {
        Thread({
            try {
                val os = t.getOutputStream()
                while (!st.closed.get()) {
                    val d = st.queue.take()
                    if (d.isEmpty()) break
                    os.write(d)
                    os.flush()
                }
            } catch (_: Exception) {
            } finally {
                onDone()
            }
        }, "bt-tx-${st.id}").apply { isDaemon = true }.start()
    }

    private fun pump(
        id: Int,
        t: Socket,
        out: DataOutputStream,
        wlock: Any,
        onDone: () -> Unit
    ) {
        Thread({
            val buf = ByteArray(4096)
            try {
                val ins = t.getInputStream()
                while (running) {
                    val n = ins.read(buf)
                    if (n <= 0) break
                    TunnelState.addTx(n)
                    synchronized(wlock) { Frames.write(out, Frames.DATA, id, buf, n) }
                }
            } catch (_: Exception) {
            } finally {
                onDone()
            }
        }, "bt-rx-$id").apply { isDaemon = true }.start()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == WatchProxyService.ACTION_HEAL) {
            flog("收到自愈请求：重建监听并断开旧会话")
            TunnelState.phase(TunnelState.Phase.CONNECTING, "正在重建通道")
            Thread({
                runCatching { currentBt?.close() }
                runCatching { serverSocket?.close() }
            }, "phone-heal").apply { isDaemon = true }.start()
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    /** 从最近任务划掉后，用非唤醒 AlarmManager 拉回服务（对齐 FxxkMoondrop 的兜底策略） */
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

    override fun onDestroy() {
        running = false
        RUNNING = false
        networkCallback?.let { cb ->
            runCatching {
                getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(cb)
            }
        }
        networkCallback = null
        tickerThread?.interrupt()
        runCatching { currentBt?.close() }
        runCatching { serverSocket?.close() }
        closeLiveSockets("服务停止")
        openExecutor.shutdownNow()
        TunnelState.serviceRunning(false)
        TunnelState.streams(0)
        TunnelState.phase(TunnelState.Phase.IDLE, "已停止")
        super.onDestroy()
    }
}

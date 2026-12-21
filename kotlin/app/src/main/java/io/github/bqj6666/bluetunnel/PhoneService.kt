package io.github.bqj6666.bluetunnel

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.Intent
import android.os.IBinder
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import io.github.bqj6666.bluetunnel.ui.TunnelState
import java.util.UUID
import java.util.concurrent.LinkedBlockingQueue

/** 手机侧：蓝牙服务端 + 多路复用转发 */
class PhoneService : Service() {

    private fun flog(m: String) = FileLog.log(this, m)

    companion object {
        const val TAG = "BTPipe"
        val SVC: UUID = UUID.fromString("8b7f1e2a-5c1d-4a3e-9f2b-1c7d6e5f4a3b")
        @Volatile var RUNNING = false
    }

    @Volatile private var running = true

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
            .setContentText("蓝牙共享运行中")
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .build())
        flog("PhoneService 启动")
        Thread { acceptLoop() }.start()
        watchNetwork()
        // 每 3 秒按真实会话状态回写 UI，避免重开应用后一直显示“未连接”
        Thread {
            while (running) {
                runCatching {
                    if (sessionActive) {
                        TunnelState.phase(TunnelState.Phase.CONNECTED, "手表已连接")
                    } else if (TunnelState.state.value.phase == TunnelState.Phase.CONNECTED) {
                        TunnelState.phase(TunnelState.Phase.IDLE, "等待手表连接")
                    }
                    TunnelState.streams(activeStreams)
                }
                try { Thread.sleep(3000) } catch (_: InterruptedException) {}
            }
        }.also { it.isDaemon = true; it.name = "stateTicker" }.start()
    }

    @Volatile private var sessionActive = false
    @Volatile private var currentBt: android.bluetooth.BluetoothSocket? = null
    @Volatile private var lastNetReset = 0L
    private val liveSockets: MutableSet<java.net.Socket> =
        java.util.Collections.newSetFromMap(java.util.concurrent.ConcurrentHashMap())
    @Volatile private var activeStreams = 0

    private val failTimes = java.util.ArrayDeque<Long>()
    @Volatile private var lastCompanionKill = 0L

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
        Thread {
            // 有 root：am kill（进程被杀后系统按需拉回，不弹界面）
            // 无 root：只能用 shell 的 force-stop 加拉起
            val root = runCatching {
                Runtime.getRuntime().exec(arrayOf("su", "-c", "id")).waitFor() == 0
            }.getOrDefault(false)
            if (root) {
                runCatching {
                    Runtime.getRuntime().exec(arrayOf("su", "-c", "am kill com.google.android.apps.wear.companion")).waitFor()
                }
                flog("伴侣已 am kill（root）")
            } else {
                val cmd = "am force-stop com.google.android.apps.wear.companion; " +
                    "sleep 1; monkey -p com.google.android.apps.wear.companion -c android.intent.category.LAUNCHER 1"
                val ok = ShizukuBridge.shell(cmd)
                flog("伴侣已 force-stop 并拉起（shizuku=$ok）")
            }
        }.start()
    }

    private fun watchNetwork() {
        runCatching {
            val cm = getSystemService(android.net.ConnectivityManager::class.java) ?: return
            cm.registerDefaultNetworkCallback(object : android.net.ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: android.net.Network) {
                    val now = System.currentTimeMillis()
                    if (now - lastNetReset < 30000) return   // 30 秒内只重置一次，避免抖动导致的连接风暴
                    lastNetReset = now
                    val n = liveSockets.size
                    liveSockets.forEach { runCatching { it.close() } }
                    liveSockets.clear()
                    flog("默认网络切换（VPN 重连），关闭旧网络上的 $n 条流，蓝牙会话保留")
                }
                override fun onLost(network: android.net.Network) {
                    val now = System.currentTimeMillis()
                    if (now - lastNetReset < 30000) return
                    lastNetReset = now
                    val n2 = liveSockets.size
                    liveSockets.forEach { runCatching { it.close() } }
                    liveSockets.clear()
                    flog("默认网络断开（VPN 断开），关闭 $n2 条流")
                }
            })
        }
    }

    private fun acceptLoop() {
        val ad = BluetoothAdapter.getDefaultAdapter()
        while (running) {
            try {
                ad.listenUsingRfcommWithServiceRecord("BTPipe", SVC).use { ss: BluetoothServerSocket ->
                    flog("服务端监听中")
                    var lastAccept = System.currentTimeMillis()
                    var staleRounds = 0
                    while (running) {
                        val s = try {
                            ss.accept(60000)
                        } catch (e: java.net.SocketTimeoutException) {
                            // 空闲超过阈值且没有活跃会话 → 主动重建监听（替代“重启手机”）
                            if (!sessionActive && System.currentTimeMillis() - lastAccept > 90000) {
                                staleRounds++
                                flog("监听空闲 ${(System.currentTimeMillis() - lastAccept) / 1000}s，重建通道（第 $staleRounds 次）")
                                break
                            }
                            continue
                        } catch (e: java.io.IOException) {
                            flog("accept 异常: $e，重建监听")
                            break
                        }
                        lastAccept = System.currentTimeMillis()
                        staleRounds = 0
                        flog("连接来自 ${s.remoteDevice.address}")
                        currentBt = s
                        sessionActive = true
                        TunnelState.watch(s.remoteDevice.name ?: s.remoteDevice.address)
                        TunnelState.phase(TunnelState.Phase.CONNECTED, "手表已连接")
                        Thread { session(s) }.start()
                    }
                }
            } catch (t: Throwable) {
                flog("监听异常: $t")
                try { Thread.sleep(3000) } catch (_: InterruptedException) {}
            }
        }
    }

    private fun session(bt: BluetoothSocket) {
        // 会话期间状态由下面各处更新，退出时统一复位
        val targets = HashMap<Int, LinkedBlockingQueue<ByteArray>>()
        val sockets = HashMap<Int, Socket>()
        val wlock = Any()
        try {
            val input = DataInputStream(bt.inputStream)
            val out = DataOutputStream(bt.outputStream)
            while (true) {
                val f = Frames.read(input)
                flog("frame type=${f.type} id=${f.id} len=${f.payload.size}")
                when (f.type) {
                    Frames.PING -> synchronized(wlock) { Frames.writeSmall(out, Frames.PONG, 0, "PONG") }
                    Frames.OPEN -> {
                        val hp = String(f.payload, Charsets.UTF_8)
                        val idx = hp.lastIndexOf(':')
                        val host = hp.substring(0, idx)
                        val port = hp.substring(idx + 1).toInt()
                        val t = Socket()
                        try {
                            t.connect(InetSocketAddress(host, port), 9000)
                            val q = LinkedBlockingQueue<ByteArray>(256)
                            targets[f.id] = q
                            activeStreams = targets.size
                            TunnelState.streams(activeStreams)
                            sockets[f.id] = t
                            liveSockets.add(t)
                            startWriter(t, q, f.id)
                            Frames.writeSmall(out, Frames.OPEN_OK, f.id, "OK")
                            flog("stream ${f.id} -> $hp")
                            pump(f.id, t, out, wlock)
                        } catch (e: Exception) {
                            noteOpenFailure()
                            Frames.writeSmall(out, Frames.OPEN_FAIL, f.id, e.toString())
                            flog("stream ${f.id} 失败 $e")
                            runCatching { t.close() }
                        }
                    }
                    Frames.DATA -> {
                        TunnelState.addRx(f.payload.size)
                        targets[f.id]?.let { q -> runCatching { q.offer(f.payload, 5, java.util.concurrent.TimeUnit.SECONDS) } }
                    }
                    Frames.CLOSE -> {
                        targets.remove(f.id)
                        activeStreams = targets.size
                        TunnelState.streams(activeStreams)
                        sockets.remove(f.id)?.let { runCatching { it.close() }; liveSockets.remove(it) }
                    }
                }
            }
        } catch (e: Exception) {
            flog("会话结束: $e")
            sessionActive = false
            activeStreams = 0
            TunnelState.streams(0)
            TunnelState.phase(TunnelState.Phase.IDLE, "等待手表连接")
        } finally {
            sockets.values.forEach { runCatching { it.close() } }
            runCatching { bt.close() }
        }
    }

    private fun startWriter(t: Socket, q: LinkedBlockingQueue<ByteArray>, id: Int) {
        Thread {
            try {
                val os = t.getOutputStream()
                while (true) {
                    val d = q.take()
                    if (d.isEmpty()) break
                    os.write(d); os.flush()
                }
            } catch (_: Exception) {
            } finally {
                runCatching { t.close() }
            }
        }.start()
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

    override fun onDestroy() {
        running = false
        RUNNING = false
        super.onDestroy()
    }
}

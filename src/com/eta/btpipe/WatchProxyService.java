package com.eta.btpipe;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.content.Intent;
import android.os.IBinder;
import android.util.Log;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;

/** 手表侧：常驻单条蓝牙通道 + 多路复用 + 本地 HTTP 代理 */
public class WatchProxyService extends Service {

    static final String TAG = "BTPipe";
    static final int PORT = 7890;
    static volatile boolean RUNNING = false;

    private volatile BluetoothSocket bt;
    private volatile DataOutputStream bout;
    private final Object wlock = new Object();
    private final Map<Integer, Stream> streams = new HashMap<>();
    private int nextId = 1;
    private volatile long lastPong = System.currentTimeMillis();
    private volatile boolean running = true;

    static final class Stream {
        final int id;
        final LinkedBlockingQueue<byte[]> queue = new LinkedBlockingQueue<>();
        final CountDownLatch opened = new CountDownLatch(1);
        volatile boolean ok = false;
        volatile boolean closed = false;
        Stream(int id) { this.id = id; }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        RUNNING = true;
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("btpipe", "BT Pipe", NotificationManager.IMPORTANCE_MIN));
        startForeground(1, new Notification.Builder(this, "btpipe")
                .setContentTitle("BT Pipe")
                .setContentText("蓝牙代理运行中")
                .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
                .build());
        Log.i(TAG, "WatchProxyService 启动");
        ensureProxySetting();
        new Thread(this::btLoop).start();
        new Thread(this::proxyLoop).start();
        new Thread(this::heartbeatLoop).start();
    }

    /** 心跳：通道假死时主动断开重连，避免代理端口挂着但不出网 */
    private void heartbeatLoop() {
        while (running) {
            try { Thread.sleep(30000); } catch (InterruptedException ignored) {}
            if (bout == null) continue;
            try {
                synchronized (wlock) {
                    Frames.writeSmall(bout, Frames.PING, 0, "PING");
                }
            } catch (Exception e) {
                Log.i(TAG, "心跳发送失败: " + e);
                closeBt();
                continue;
            }
            if (System.currentTimeMillis() - lastPong > 90000) {
                Log.i(TAG, "通道无响应，重连");
                closeBt();
            }
        }
    }

    /** 若已授予 WRITE_SECURE_SETTINGS，则自动把系统代理指到本地 */
    private void ensureProxySetting() {
        if (checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            Log.i(TAG, "无 WRITE_SECURE_SETTINGS，跳过代理自动设置");
            return;
        }
        try {
            android.provider.Settings.Global.putString(getContentResolver(),
                    android.provider.Settings.Global.HTTP_PROXY, "127.0.0.1:" + PORT);
            Log.i(TAG, "已自动设置系统代理 127.0.0.1:" + PORT);
        } catch (Exception e) {
            Log.i(TAG, "设置代理失败: " + e);
        }
    }

    // ---------- 蓝牙单通道 ----------
    private void btLoop() {
        int backoff = 1;
        while (running) {
            try {
                connectOnce();
                readLoop();
                backoff = 1;
            } catch (Exception e) {
                Log.i(TAG, "蓝牙通道断开: " + e);
            }
            closeBt();
            try { Thread.sleep(backoff * 1000L); } catch (InterruptedException ignored) {}
            backoff = Math.min(backoff * 2, 30);
        }
    }

    private void connectOnce() throws Exception {
        BluetoothAdapter ad = BluetoothAdapter.getDefaultAdapter();
        Exception last = null;
        for (BluetoothDevice d : ad.getBondedDevices()) {
            try {
                BluetoothSocket s = d.createRfcommSocketToServiceRecord(PhoneService.SVC);
                s.connect();
                bt = s;
                bout = new DataOutputStream(s.getOutputStream());
                Log.i(TAG, "蓝牙通道已建立 -> " + d.getAddress());
                return;
            } catch (Exception e) {
                last = e;
            }
            try {
                Method m = d.getClass().getMethod("createRfcommSocket", int.class);
                BluetoothSocket s = (BluetoothSocket) m.invoke(d, 1);
                s.connect();
                bt = s;
                bout = new DataOutputStream(s.getOutputStream());
                Log.i(TAG, "蓝牙通道已建立(反射) -> " + d.getAddress());
                return;
            } catch (Exception e) {
                last = e;
            }
        }
        throw last == null ? new Exception("无已配对设备") : last;
    }

    private void readLoop() throws Exception {
        DataInputStream in = new DataInputStream(bt.getInputStream());
        while (true) {
            Frames.Frame f = Frames.read(in);
            Stream st = streams.get(f.id);
            if (st == null) continue;
            if (f.type == Frames.OPEN_OK) {
                st.ok = true;
                st.opened.countDown();
            } else if (f.type == Frames.PONG) {
                lastPong = System.currentTimeMillis();
            } else if (f.type == Frames.OPEN_FAIL) {                st.ok = false;
                st.opened.countDown();
            } else if (f.type == Frames.DATA) {
                st.queue.offer(f.payload);
            } else if (f.type == Frames.CLOSE) {
                st.closed = true;
                st.queue.offer(new byte[0]);
            }
        }
    }

    private void closeBt() {
        try { if (bt != null) bt.close(); } catch (Exception ignored) {}
        bt = null;
        bout = null;
        for (Stream s : streams.values()) {
            s.closed = true;
            s.opened.countDown();
            s.queue.offer(new byte[0]);
        }
    }

    // ---------- 本地代理 ----------
    private void proxyLoop() {
        while (running) {
            try (ServerSocket ss = new ServerSocket(PORT, 128, InetAddress.getByName("127.0.0.1"))) {
                Log.i(TAG, "本地代理 127.0.0.1:" + PORT);
                while (true) {
                    Socket c = ss.accept();
                    new Thread(() -> handleClient(c)).start();
                }
            } catch (Exception e) {
                Log.i(TAG, "代理异常: " + e);
                try { Thread.sleep(1000); } catch (InterruptedException ignored) {}
            }
        }
    }

    private Stream openStream(String hostPort) throws Exception {
        Stream st = new Stream(nextId++);
        streams.put(st.id, st);
        synchronized (wlock) {
            Frames.writeSmall(bout, Frames.OPEN, st.id, hostPort);
        }
        st.opened.await();
        return st;
    }

    private void handleClient(Socket c) {
        Stream st = null;
        try {
            InputStream in = c.getInputStream();
            OutputStream out = c.getOutputStream();
            if (bout == null) {
                out.write("HTTP/1.1 502 Bad Gateway\r\n\r\n".getBytes("UTF-8"));
                out.flush();
                c.close();
                return;
            }
            String line = readLine(in);
            if (line == null) { c.close(); return; }
            String hostPort;
            String firstLineToSend = null;
            if (line.startsWith("CONNECT ")) {
                hostPort = line.substring(8).split(" ")[0].trim();
                String h;
                while ((h = readLine(in)) != null && h.length() > 0) { /* 丢弃代理请求头 */ }
            } else if (line.startsWith("GET http") || line.startsWith("POST http")) {
                String[] p = line.split(" ");
                String url = p[1];
                String rest = url.substring(url.indexOf("://") + 3);
                int slash = rest.indexOf('/');
                String host = slash > 0 ? rest.substring(0, slash) : rest;
                String path = slash > 0 ? rest.substring(slash) : "/";
                hostPort = host + ":80";
                firstLineToSend = p[0] + " " + path + " " + (p.length > 2 ? p[2] : "HTTP/1.1");
            } else {
                c.close();
                return;
            }
            st = openStream(hostPort);
            Log.i(TAG, "stream " + st.id + " open=" + st.ok + " -> " + hostPort);
            if (!st.ok) {
                out.write("HTTP/1.1 502 Bad Gateway\r\n\r\n".getBytes("UTF-8"));
                out.flush();
                c.close();
                return;
            }
            if (firstLineToSend != null) {
                send(Frames.DATA, st.id, (firstLineToSend + "\r\n").getBytes("UTF-8"));
            } else {
                out.write("HTTP/1.1 200 Connection Established\r\n\r\n".getBytes("UTF-8"));
                out.flush();
                Log.i(TAG, "已回 200 for " + hostPort);
            }
            final Stream fs = st;
            final InputStream cin = in;
            new Thread(() -> {
                byte[] buf = new byte[4096];
                try {
                    int n;
                    while ((n = cin.read(buf)) > 0) send(Frames.DATA, fs.id, java.util.Arrays.copyOf(buf, n));
                } catch (Exception ignored) {
                } finally {
                    send(Frames.CLOSE, fs.id, null);
                }
            }).start();
            while (true) {
                byte[] data = fs.queue.take();
                if (data.length == 0 && fs.closed) break;
                if (data.length > 0) {
                    out.write(data);
                    out.flush();
                }
            }
            c.close();
        } catch (Exception e) {
            Log.i(TAG, "代理会话结束: " + e);
            try { c.close(); } catch (Exception ignored) {}
        } finally {
            if (st != null) streams.remove(st.id);
        }
    }

    private void send(int type, int id, byte[] data) {
        DataOutputStream out;
        synchronized (wlock) {
            out = bout;
            if (out == null) return;
            try {
                Frames.write(out, type, id, data, data == null ? 0 : data.length);
            } catch (Exception e) {
                Log.i(TAG, "发送失败: " + e);
            }
        }
    }

    private static String readLine(InputStream in) {
        StringBuilder sb = new StringBuilder();
        try {
            int c;
            while ((c = in.read()) != -1) {
                if (c == '\n') break;
                if (c != '\r') sb.append((char) c);
                if (sb.length() > 8192) break;
            }
        } catch (Exception e) {
            return null;
        }
        return sb.length() == 0 ? null : sb.toString();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        RUNNING = false;
        running = false;
        closeBt();
        clearProxySetting();
        super.onDestroy();
    }

    /** 服务结束时撤掉系统代理，避免“代理没了但设置还在”导致整机断网 */
    private void clearProxySetting() {
        if (checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) return;
        try {
            android.provider.Settings.Global.putString(getContentResolver(),
                    android.provider.Settings.Global.HTTP_PROXY, ":0");
            Log.i(TAG, "已清除系统代理");
        } catch (Exception ignored) {}
    }
}

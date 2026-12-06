package com.eta.btpipe;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothServerSocket;
import android.bluetooth.BluetoothSocket;
import android.content.Intent;
import android.os.IBinder;
import android.util.Log;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 手机侧：蓝牙服务端 + 多路复用转发 */
public class PhoneService extends Service {

    static final String TAG = "BTPipe";
    static final UUID SVC = UUID.fromString("8b7f1e2a-5c1d-4a3e-9f2b-1c7d6e5f4a3b");
    static volatile boolean RUNNING = false;
    private static final String CH = "btpipe";

    private volatile boolean running = true;
    private volatile BluetoothServerSocket listener;
    private volatile long lastAccept = System.currentTimeMillis();

    @Override
    public void onCreate() {
        super.onCreate();
        RUNNING = true;
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("btpipe", "BT Pipe", NotificationManager.IMPORTANCE_MIN));
        startForeground(1, new Notification.Builder(this, "btpipe")
                .setContentTitle("BT Pipe")
                .setContentText("蓝牙共享运行中")
                .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
                .build());
        Log.i(TAG, "PhoneService 启动");
        new Thread(this::acceptLoop).start();
    }

    private void acceptLoop() {
        BluetoothAdapter ad = BluetoothAdapter.getDefaultAdapter();
        while (running) {
            try (BluetoothServerSocket ss = ad.listenUsingRfcommWithServiceRecord("BTPipe", SVC)) {
                listener = ss;
                Log.i(TAG, "服务端监听中");
                while (running) {
                    final BluetoothSocket s = ss.accept();
                    lastAccept = System.currentTimeMillis();
                    Log.i(TAG, "连接来自 " + s.getRemoteDevice().getAddress());
                    new Thread(() -> session(s)).start();
                }
            } catch (Throwable e) {
                Log.i(TAG, "监听异常: " + e);
                try { Thread.sleep(1000); } catch (InterruptedException ignored) {}
            }
        }
    }

    private void session(BluetoothSocket bt) {
        final Map<Integer, Socket> targets = new HashMap<>();
        final Object wlock = new Object();
        try {
            DataInputStream in = new DataInputStream(bt.getInputStream());
            DataOutputStream out = new DataOutputStream(bt.getOutputStream());
            while (true) {
                Frames.Frame f = Frames.read(in);
                if (f.type == Frames.PING) {
                    Frames.writeSmall(out, Frames.PONG, 0, "PONG");
                    continue;
                }
                if (f.type == Frames.OPEN) {                    String hp = new String(f.payload, "UTF-8");
                    int idx = hp.lastIndexOf(':');
                    String host = hp.substring(0, idx);
                    int port = Integer.parseInt(hp.substring(idx + 1));
                    Socket t = new Socket();
                    try {
                        t.connect(new InetSocketAddress(host, port), 9000);
                        targets.put(f.id, t);
                        Frames.writeSmall(out, Frames.OPEN_OK, f.id, "OK");
                        Log.i(TAG, "stream " + f.id + " -> " + hp);
                        startPump(f.id, t, out, wlock);
                    } catch (Exception e) {
                        Frames.writeSmall(out, Frames.OPEN_FAIL, f.id, String.valueOf(e));
                        Log.i(TAG, "stream " + f.id + " 失败 " + e);
                        try { t.close(); } catch (Exception ignored) {}
                    }
                } else if (f.type == Frames.DATA) {
                    Socket t = targets.get(f.id);
                    if (t != null) {
                        OutputStream to = t.getOutputStream();
                        to.write(f.payload);
                        to.flush();
                    }
                } else if (f.type == Frames.CLOSE) {
                    Socket t = targets.remove(f.id);
                    if (t != null) try { t.close(); } catch (Exception ignored) {}
                }
            }
        } catch (Exception e) {
            Log.i(TAG, "会话结束: " + e);
        } finally {
            for (Socket t : targets.values()) try { t.close(); } catch (Exception ignored) {}
            try { bt.close(); } catch (Exception ignored) {}
        }
    }

    private void startPump(int id, Socket t, DataOutputStream out, Object wlock) {
        new Thread(() -> {
            byte[] buf = new byte[4096];
            try {
                InputStream is = t.getInputStream();
                int n;
                while ((n = is.read(buf)) > 0) {
                    synchronized (wlock) {
                        Frames.write(out, Frames.DATA, id, buf, n);
                    }
                }
            } catch (Exception ignored) {
            } finally {
                try { synchronized (wlock) { Frames.write(out, Frames.CLOSE, id, null, 0); } } catch (Exception ignored) {}
            }
        }).start();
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
        super.onDestroy();
    }
}

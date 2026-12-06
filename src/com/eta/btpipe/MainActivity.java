package com.eta.btpipe;

import android.Manifest;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothServerSocket;
import android.bluetooth.BluetoothSocket;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Set;
import java.util.UUID;

public class MainActivity extends Activity {

    private static final UUID SVC = UUID.fromString("8b7f1e2a-5c1d-4a3e-9f2b-1c7d6e5f4a3b");
    private static final String SVC_NAME = "BTPipe";

    private final Handler ui = new Handler(Looper.getMainLooper());
    private TextView log;
    private volatile boolean serverRunning = false;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.BLACK);

        log = new TextView(this);
        log.setTextColor(Color.GREEN);
        log.setTextSize(11);
        ScrollView sc = new ScrollView(this);
        sc.addView(log);
        root.addView(sc, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        Button server = new Button(this);
        server.setText("作为服务端(手机)");
        server.setOnClickListener(v -> startServer());
        root.addView(server);

        Button client = new Button(this);
        client.setText("测试链路(经手机出网)");
        client.setOnClickListener(v -> runClient());
        root.addView(client);

        setContentView(root);
        if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, 1);
        }
        say("就绪");
        boolean isWatch = getPackageManager().hasSystemFeature("android.hardware.type.watch");
        android.content.Intent svc = new android.content.Intent(this,
                isWatch ? WatchProxyService.class : PhoneService.class);
        startService(svc);
        say(isWatch ? "手表模式: 代理服务已启动" : "手机模式: 服务端已启动");
        GuardJob.schedule(this);
    }

    private void say(String s) {
        android.util.Log.i("BTPipe", s);
        ui.post(() -> log.append(s + "\n"));
    }

    // ---------- 服务端（手机侧） ----------
    private void startServer() {
        if (serverRunning) { say("服务端已在运行"); return; }
        serverRunning = true;
        new Thread(() -> {
            BluetoothAdapter ad = BluetoothAdapter.getDefaultAdapter();
            try (BluetoothServerSocket ss = ad.listenUsingRfcommWithServiceRecord(SVC_NAME, SVC)) {
                say("服务端监听中");
                while (serverRunning) {
                    final BluetoothSocket s = ss.accept();
                    say("连接来自 " + s.getRemoteDevice().getAddress());
                    new Thread(() -> handle(s)).start();
                }
            } catch (Exception e) {
                say("服务端异常: " + e);
                serverRunning = false;
            }
        }).start();
    }

    private void handle(BluetoothSocket s) {
        try {
            BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream()));
            OutputStream out = s.getOutputStream();
            String line;
            while ((line = in.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;
                say("请求: " + line);
                if (line.startsWith("CONNECT ")) {
                    relay(s, line.substring(8).trim());
                    return;
                }
                String resp = fetch(line);
                out.write((resp + "\n").getBytes("UTF-8"));
                out.flush();
            }
        } catch (Exception e) {
            say("会话结束: " + e);
        } finally {
            try { s.close(); } catch (Exception ignored) {}
        }
    }

    private String fetch(String cmd) {
        try {
            String url = cmd.startsWith("GET ") ? cmd.substring(4).trim() : cmd;
            if (url.startsWith("http://")) url = "https://" + url.substring(7);
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            int code = c.getResponseCode();
            byte[] buf = new byte[256];
            int n = c.getInputStream().read(buf);
            String head = new String(buf, 0, Math.max(n, 0), "UTF-8").replace("\n", " ");
            return "OK " + code + " " + head;
        } catch (Exception e) {
            return "ERR " + e;
        }
    }

    private void relay(BluetoothSocket s, String hostPort) {
        int idx = hostPort.lastIndexOf(':');
        String host = idx > 0 ? hostPort.substring(0, idx) : hostPort;
        int port = idx > 0 ? Integer.parseInt(hostPort.substring(idx + 1)) : 80;
        java.net.Socket t = new java.net.Socket();
        try {
            t.connect(new java.net.InetSocketAddress(host, port), 8000);
            OutputStream out = s.getOutputStream();
            out.write("OK\n".getBytes("UTF-8"));
            out.flush();
            say("隧道建立 " + host + ":" + port);
            final java.io.InputStream cin = s.getInputStream();
            final OutputStream tout = t.getOutputStream();
            Thread up = new Thread(() -> copyBlocking(cin, tout));
            up.start();
            copyBlocking(t.getInputStream(), s.getOutputStream());
            try { t.close(); } catch (Exception ignored) {}
        } catch (Exception e) {
            say("隧道失败 " + hostPort + " " + e);
        } finally {
            try { t.close(); } catch (Exception ignored) {}
        }
    }

    private static void copyBlocking(java.io.InputStream in, OutputStream out) {
        byte[] buf = new byte[8192];
        try {
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                out.flush();
            }
        } catch (Exception ignored) {}
    }

    private static void pump(final java.io.InputStream in, final OutputStream out) {
        new Thread(() -> {
            byte[] buf = new byte[4096];
            try {
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    out.flush();
                }
            } catch (Exception ignored) {}
        }).start();
    }

    // ---------- 手表侧本地代理 ----------
    private void startProxy() {
        new Thread(() -> {
            try (java.net.ServerSocket ss = new java.net.ServerSocket(7890, 64,
                    java.net.InetAddress.getByName("127.0.0.1"))) {
                say("本地代理 127.0.0.1:7890");
                while (true) {
                    java.net.Socket c = ss.accept();
                    new Thread(() -> handleProxy(c)).start();
                }
            } catch (Exception e) {
                say("代理启动失败: " + e);
            }
        }).start();
    }

    private void handleProxy(java.net.Socket c) {
        BluetoothSocket bt = null;
        try {
            java.io.InputStream in = c.getInputStream();
            String line = readLine(in);
            if (line == null) { c.close(); return; }
            say("代理请求: " + line);
            String target;
            boolean plain = false;
            if (line.startsWith("CONNECT ")) {
                target = line.substring(8).trim();
                target = target.split(" ")[0];
            } else if (line.startsWith("GET http://") || line.startsWith("POST http://")) {
                String url = line.split(" ")[1];
                String rest = url.substring(7);
                int slash = rest.indexOf('/');
                target = (slash > 0 ? rest.substring(0, slash) : rest) + ":80";
                plain = true;
            } else {
                c.close();
                return;
            }
            BluetoothSocket s0 = connectAny();
            if (s0 != null) {
                OutputStream bo = s0.getOutputStream();
                bo.write(("CONNECT " + target + "\n").getBytes("UTF-8"));
                bo.flush();
                String reply = readLine(s0.getInputStream());
                if (reply != null && reply.startsWith("OK")) {
                    bt = s0;
                } else {
                    say("握手失败: " + reply);
                    s0.close();
                }
            }
            int tried = bt == null ? 1 : 0;
            if (bt == null) {
                say("无可用通道, 失败设备数=" + tried);
                c.getOutputStream().write("HTTP/1.1 502 Bad Gateway\r\n\r\n".getBytes("UTF-8"));
                c.close();
                return;
            }
            OutputStream co = c.getOutputStream();
            if (plain) {
                String url = line.split(" ")[1];
                String path = url.substring(7);
                int slash = path.indexOf('/');
                path = slash > 0 ? path.substring(slash) : "/";
                String first = line.split(" ")[0] + " " + path + " " +
                        (line.split(" ").length > 2 ? line.split(" ")[2] : "HTTP/1.1");
                co.write((first + "\r\n").getBytes("UTF-8"));
            } else {
                co.write("HTTP/1.1 200 Connection Established\r\n\r\n".getBytes("UTF-8"));
            }
            co.flush();
            final java.io.InputStream btIn = bt.getInputStream();
            final OutputStream btOut = bt.getOutputStream();
            final java.io.InputStream cliIn = in;
            new Thread(() -> copyBlocking(cliIn, btOut)).start();
            copyBlocking(btIn, co);
        } catch (Exception e) {
            say("代理会话失败: " + e);
        }
    }

    private static final Object BT_LOCK = new Object();

    private BluetoothSocket connectAny() {
        synchronized (BT_LOCK) {
            BluetoothAdapter ad = BluetoothAdapter.getDefaultAdapter();
            for (int attempt = 0; attempt < 3; attempt++) {
                for (BluetoothDevice d : ad.getBondedDevices()) {
                    BluetoothSocket s = connectQuiet(d);
                    if (s != null) return s;
                }
                try { Thread.sleep(400); } catch (InterruptedException ignored) {}
            }
            return null;
        }
    }

    private BluetoothSocket connectQuiet(BluetoothDevice d) {
        try {
            Method m = d.getClass().getMethod("createRfcommSocket", int.class);
            BluetoothSocket s = (BluetoothSocket) m.invoke(d, 1);
            s.connect();
            return s;
        } catch (Exception e) {
            say("  反射连 " + d.getAddress() + " 失败: " + e);
        }
        try {
            BluetoothSocket s = d.createRfcommSocketToServiceRecord(SVC);
            s.connect();
            return s;
        } catch (Exception e) {
            say("  安全连 " + d.getAddress() + " 失败: " + e);
            return null;
        }
    }

    private static String readLine(java.io.InputStream in) {
        StringBuilder sb = new StringBuilder();
        try {
            int c;
            while ((c = in.read()) != -1) {
                if (c == '\n') break;
                if (c != '\r') sb.append((char) c);
                if (sb.length() > 4096) break;
            }
        } catch (Exception e) {
            return null;
        }
        return sb.length() == 0 ? null : sb.toString();
    }

    // ---------- 客户端（手表侧） ----------
    private void runClient() {
        new Thread(() -> {
            BluetoothAdapter ad = BluetoothAdapter.getDefaultAdapter();
            Set<BluetoothDevice> bonded = ad.getBondedDevices();
            say("已配对设备: " + bonded.size());
            for (BluetoothDevice d : bonded) {
                say("尝试 " + d.getName() + " " + d.getAddress());
                BluetoothSocket s = connect(d);
                if (s == null) { say("  连接失败"); continue; }
                try {
                    OutputStream out = s.getOutputStream();
                    BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream()));
                    out.write("GET http://connectivitycheck.gstatic.com/generate_204\n".getBytes("UTF-8"));
                    out.flush();
                    String r = in.readLine();
                    say("返回: " + r);
                    if (r != null && r.startsWith("OK")) { say("链路成功"); s.close(); return; }
                    s.close();
                } catch (Exception e) {
                    say("会话失败: " + e);
                    try { s.close(); } catch (Exception ignored) {}
                }
            }
            say("全部失败");
        }).start();
    }

    private BluetoothSocket connect(BluetoothDevice d) {
        try {
            BluetoothSocket s = d.createRfcommSocketToServiceRecord(SVC);
            s.connect();
            return s;
        } catch (Exception e) {
            say("  安全连接失败: " + e);
        }
        try {
            Method m = d.getClass().getMethod("createRfcommSocket", int.class);
            BluetoothSocket s = (BluetoothSocket) m.invoke(d, 1);
            s.connect();
            return s;
        } catch (Exception e) {
            say("  反射连接失败: " + e);
            return null;
        }
    }
}

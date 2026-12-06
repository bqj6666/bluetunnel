# 踩坑记录

都是实际踩过、并且影响可用性的点。

## 1. `createRfcommSocketToServiceRecord` 不会自动连接

它只创建对象，必须显式 `connect()`；否则后续 `getOutputStream()` 返回 null，报 NPE。

## 2. RFCOMM 通道不能“一连接一通道”

手表侧并发发起多条 TCP 时，后续连接会 `read failed, socket might closed or timeout`。
解法：**单条常驻通道 + 帧内多路复用**（见 `docs/PROTOCOL.md`）。

## 3. `CONNECT` 的代理请求头要丢掉

TLS 握手前若把 `Host:`、`Proxy-Connection:` 等头部当 DATA 发进去，目标服务器会直接断，表现为 curl 一直卡在 `Establish HTTP proxy tunnel`。必须读到空行为止。

## 4. targetSdk 35 默认禁止明文 HTTP

手机端 `HttpURLConnection` 拉 `http://` 会抛 `Cleartext HTTP traffic ... not permitted`。两种解法：`android:usesCleartextTraffic="true"`，或把 URL 升级成 https。

## 5. 服务端 accept 循环里不要同步处理会话

`handle()` 在 accept 线程里阻塞时，后续连接全部超时。每个会话要丢到独立线程。

## 6. `am start-foreground-service` 报 “Not found”

两个原因：`android:exported="false"` 时 shell 无法启动；以及 `am force-stop` 之后包处于 stopped 状态。先 `am start` 一次 Activity 解 stopped，或把服务导出。

## 7. 老 aapt2 读不了新版 android.jar

发行版自带的 aapt2（2.19）无法解析 API 35 的 `resources.arsc`，需要用一个较老的 `android.jar`（例如 API 29）做资源链接，编译仍用新 jar。

## 8. 手表关 Wi-Fi 会断 ADB

Wear OS 的无线调试依赖 Wi-Fi，关掉就 `offline`；调试期间要么保持 Wi-Fi，要么改用蓝牙 ADB。

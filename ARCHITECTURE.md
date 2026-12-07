# 架构

## 组件

| 组件 | 运行位置 | 职责 |
|---|---|---|
| `WatchProxyService` | 手表 | 本地 HTTP 代理（127.0.0.1:7890）、蓝牙客户端、单通道多路复用、心跳 |
| `PhoneService` | 手机 | 蓝牙服务端、按帧 dial 出站、每流写队列 |
| `Frames` | 两端 | 帧编解码 |
| `BootReceiver` | 两端 | 开机拉起服务并注册守护 |
| `GuardJob` | 两端 | JobScheduler 周期守护（15 分钟，persisted） |
| `ShizukuBridge` | 两端 | 申请 Shizuku 权限，以 shell 身份兜底拉起服务 |
| `MainActivity` | 两端 | 最小交互界面（当前为 TextView + 按钮，待 Material 化） |

## 数据流

1. 应用按系统代理把请求发到 `127.0.0.1:7890`
2. `WatchProxyService` 解析 `CONNECT host:port`（或普通 HTTP 绝对 URI），分配 streamId，发送 `OPEN`
3. `PhoneService` 收到 `OPEN`，`Socket.connect()` 到目标，回 `OPEN_OK`
4. 之后双向以 `DATA` 帧传输；任一方向 EOF 发 `CLOSE`
5. 手机端 socket 由系统 VPN 路由，出口即手机 VPN

## 并发模型

- 蓝牙通道：**一条**。读线程（readLoop）与写线程（心跳/流数据）分离，所有写操作共用一把锁
- 手机端：每个 stream 一个写队列 + 写线程，会话线程只做「读帧 → 分发」，绝不阻塞在网络写上
- 手表端：每个客户端连接一个线程，读客户端 → 发 DATA，收 DATA → 写客户端

## 故障处理

| 故障 | 处理 |
|---|---|
| 通道静默假死 | 30 秒 PING，90 秒无 PONG 断开重连 |
| 连接失败 | 指数退避 1→2→4→8→16→30 秒，成功复位 |
| `OPEN` 无响应 | 10 秒超时，回 502 |
| 服务被杀 | `GuardJob` 15 分钟内拉起；Shizuku 可用时立即 shell 拉起 |
| 进程被系统冻结 | 必须加入 standby active / deviceidle 白名单 / appops 允许后台 |

## 曾修复的关键缺陷

1. `createRfcommSocketToServiceRecord` 不会自动连接，必须显式 `connect()`
2. `accept` 后立即关闭监听套接字会连带断开已建立连接
3. 手机端同步写目标 socket 会阻塞整条通道（改为每流写队列）
4. `CONNECT` 请求头未丢弃会污染 TLS 握手

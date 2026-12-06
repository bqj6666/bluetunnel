# 协议

两端共用一个蓝牙 RFCOMM 通道，通道内按帧多路复用。

## 帧格式

| 字段 | 长度 | 说明 |
|---|---|---|
| type | 1 字节 | 见下表 |
| streamId | 2 字节 | 无符号，表内唯一 |
| length | 4 字节 | payload 长度，最大 1 MiB |
| payload | length 字节 | 数据 |

| type | 名称 | 方向 | 含义 |
|---|---|---|---|
| 1 | OPEN | 手表 → 手机 | payload 为 `host:port`，请求建链 |
| 2 | DATA | 双向 | 该流的字节数据 |
| 3 | CLOSE | 双向 | 关闭该流 |
| 4 | OPEN_OK | 手机 → 手表 | 建链成功 |
| 5 | OPEN_FAIL | 手机 → 手表 | 建链失败，payload 为错误信息 |

## 建链时序

```
手表                                手机
 |  OPEN(id, "example.com:443")  ->   |
 |                                    |  connect(example.com:443)
 |  <-  OPEN_OK(id) / OPEN_FAIL(id)   |
 |  DATA / CLOSE  <->  DATA / CLOSE   |
```

## 约定

- 一条蓝牙连接可承载多条 stream；连接断开时所有 stream 视为关闭
- DATA 帧的顺序必须保持；实现上用单一写锁串行化写出
- 手表端本地代理解析 `CONNECT host:port` 后直接映射为一条 stream；普通 HTTP 请求则改写为 origin-form 后作为首个 DATA 帧发送
- 代理请求头必须丢弃后再进入隧道，否则会污染 TLS 握手

## 版本

当前为 v1，未做版本协商；两端需同版本。

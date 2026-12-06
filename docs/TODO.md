# 待办

## P0：ECG 权益未下发（暂停，等 Google 或降级方案）

**现象**：Pixel Watch 5（德国版，Wi-Fi）上 `com.fitbit.ecg` 打开即报不可用；手机 Health 应用内无 ECG 入口。

**已排除**：
- 网络、VPN、代理（关掉 BT Pipe 结果一致）
- 账号国家、付款资料国家、Health 资料位置（都设为台湾）
- 手表应用语言、手机 SIM 国家码（resetprop 改 tw 无效）
- 系统组件缺失（GMS 26.46.33、ECG 1.0.16011.2 均为最新）

**关键证据**：
- 打开 ECG 后**不发起任何网络请求**；`ECGlib` 每秒报 `the size of ecg_ReqPayload is 0`
- `libecg.so` 通过 JNI 查找 `com.google.data_provider.KeyPayload` 与 `DeviceVersionInfoPayload`，两个类在 ECG 与手机健康应用的 dex 中都不存在
- ECG manifest 声明 `uses-library: wear-sdk`（`required=false`），说明这两个类应由 GMS 的 Wear 共享库提供
- 与 2026-05 底 Pixel Watch ECG 全球故障、2026-06-04 修复的时间线吻合

**下一步候选**：
1. 从 APKMirror 找 2026-05 之前的 `com.fitbit.ecg` 旧版本，`adb install -r -d` 降级测试（最可行）
2. 手表恢复出厂 + 重新配对，强制重走权益下发
3. 带日志找 Google Health 客服

## P1：BT Pipe 去掉前台通知

- 手机端改由 root 看门狗保活，不再常驻通知
- 手表端如果没有持续特权通道，仍需前台服务；需验证 Shizuku 能否维持看门狗

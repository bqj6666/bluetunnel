# TODO

## ECG 权益下发（阻塞，暂缓）

**现象**：手表 `com.fitbit.ecg` 打开后不发起任何网络请求，日志固定：

```
E ECGlib: [ERR] the size of ecg_ReqPayload is 0
E ECGlib: FileTransfer: failed to write response - /data/user/0/com.fitbit.ecg/inbox/rsp-onboarding.pb
```

**已排查（全部无效）**：

- 账号地区台湾、付款资料台湾、出口台湾
- Fitbit/Health 资料位置台湾、繁体中文
- 手机 SIM 国家码 `cn → tw`（resetprop，已还原）
- 手表 `com.fitbit.ecg` 单独 zh-TW、清空应用数据重走 onboarding
- 关闭本项目的系统代理做对照（结果一致）
- GMS 与 ECG 应用均为最新版；手表系统也是最新

**已确认的技术事实**：

- `libecg.so` 通过 JNI 查找 `com.google.data_provider.KeyPayload` 与 `DeviceVersionInfoPayload`
- 这两个类**不在 ECG 应用 dex 里，也不在手机端健康应用里**，应由 `uses-library: wear-sdk`（GMS Wear 共享库，`required=false`）提供
- 当前 wear-sdk 里没有这两个类 → payload 序列化为 0 字节
- 与 2026-05 全球性 ECG 故障形态一致（[9to5Google](https://9to5google.com/2026/05/30/google-pixel-watch-find-my-phone-ecg-app-issues/)），6/4 曾通过应用更新修复

**未尝试、可作下一步**：

1. 降级 `com.fitbit.ecg` 到 2026-05 之前的版本（APKMirror），观察是否恢复
2. 手表恢复出厂后用同一账号重配，强制重走权益下发
3. 向 Google Issue Tracker 提交带上述日志的反馈

**结论**：本地伪装/模块无法解决，权益与类库都在服务端/系统侧。

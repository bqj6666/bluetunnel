
## 必须解除系统冻结（v2.0）

重装应用后系统会把它当“新应用”重新纳入后台冻结，表现为蓝牙能连上但请求全部超时。两端都要执行：

```bash
adb shell am set-standby-bucket com.eta.btpipe active
adb shell dumpsys deviceidle whitelist +com.eta.btpipe
adb shell cmd appops set com.eta.btpipe RUN_IN_BACKGROUND allow
adb shell cmd appops set com.eta.btpipe RUN_ANY_IN_BACKGROUND allow
```

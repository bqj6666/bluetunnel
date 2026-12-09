# 手表重置后恢复清单

备份目录：`/storage/emulated/0/watch-backup/20261209-1315/`（24 个第三方应用，含 split）

## 1. 配对完成后先确认地区

    adb shell settings get global wear_companion_locale_country
    # 期望 TW（或 US）

如果变成 `CN`，先把手机语言改成 English (US) 再重新配对一次。

## 2. 批量装回应用

    # 单包
    adb install -r -g /sdcard/watch-backup/20261209-1315/<pkg>/base.apk

    # 有 split 的（支付宝等）
    adb install-multiple -r -g /sdcard/watch-backup/20261209-1315/<pkg>/*.apk

## 3. BlueTunnel 权限与豁免

    adb shell pm grant io.github.bqj6666.bluetunnel android.permission.WRITE_SECURE_SETTINGS
    adb shell am set-standby-bucket io.github.bqj6666.bluetunnel active
    adb shell dumpsys deviceidle whitelist +io.github.bqj6666.bluetunnel
    adb shell cmd appops set io.github.bqj6666.bluetunnel RUN_IN_BACKGROUND allow
    adb shell cmd appops set io.github.bqj6666.bluetunnel RUN_ANY_IN_BACKGROUND allow

新版 BlueTunnel 启动时会用 Shizuku 自动重放后三条。

## 4. 系统 settings（ilink / 代理）

    adb shell settings put global ilink_device_id "a0990a6bada46ecc5240c1e6ee541ae5"
    adb shell settings put global ilink_device_signature "MEUCIDTgmbEyQPM5rmgf/XdyJS6/dhaUPCavWBygWYZaiRzmAiEAhJ5EWdmbI+fBMK9yYL35Ocb9T1Z8y2L9QHVGy7X4Hts="
    adb shell settings put global ilink_key_version "1"
    adb shell settings put global ilink_product_id "2591"
    adb shell settings put global ilink_support "1"

## 5. 装回后验证

    adb shell settings get global http_proxy          # 127.0.0.1:7890
    adb shell pidof io.github.bqj6666.bluetunnel      # 有 pid
    adb shell dumpsys activity services io.github.bqj6666.bluetunnel | grep isForeground

## 6. 需要手动重做的（没有备份）

- 表盘选择（设置 → 表盘）
- 支付宝登录 / 手表支付绑定
- Shizuku 或 Whizuku 重新授权（BlueTunnel、AppOpsShizuku）
- RegionSpoof 在 LSPosed 中的作用域勾选（Fitbit / Wear 伴侣 / 健康数据共享）

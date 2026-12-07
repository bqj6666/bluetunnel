# 开发环境

## 与 FxxkMoondrop 的工具链对齐情况

目标是把本项目的构建链与 FxxkMoondrop 对齐：

| 项 | FxxkMoondrop | 本项目当前 | 说明 |
|---|---|---|---|
| Gradle | 9.6.0 | **8.7** | Gradle 9.6 在本机 PRoot 环境启动即报 `Mount point not found`，无法使用 |
| AGP | 9.4.1 | **8.5.2** | AGP 9.x 需要 Gradle 9.x，受上一条限制 |
| Kotlin | 2.4.10 | **2.1.0** | 已启用 `kotlin.plugin.compose` |
| compileSdk | 37 | 35 | SDK 内仅有 platform-35 |
| minSdk / targetSdk | 32 / 37 | 30 / 35 | 手表为 Wear OS 7（API 36），30 足够 |
| Java / jvmTarget | 21 | **21** | 已对齐 |
| Compose | 有 | 已启用（BOM 2024.09.03 + Material3） | 为 Material 界面做准备 |

结论：**能用 Gradle 8.7 的部分已全部对齐（Java 21、Kotlin 2.x、Compose 插件、依赖版本策略）**；Gradle 9.6 / AGP 9.4.1 需要一台正常的 x86_64 开发机，本设备上不可行。换机后只需改 `gradle-9.6.0` 与 AGP 版本号即可。

## 本机构建

```bash
cd kotlin
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-arm64
export ANDROID_HOME=/path/to/sdk        # 需含 platforms/android-35 与 build-tools/35.0.0
gradle assembleDebug --no-daemon
```

内存紧张时在 `gradle.properties` 保持：

```properties
org.gradle.jvmargs=-Xmx640m -XX:MaxMetaspaceSize=320m
kotlin.compiler.execution.strategy=in-process
org.gradle.workers.max=1
```

## 签名

调试包固定使用 Gradle 的 debug keystore；**不要更换签名**，否则 `install -r` 会失败，只能卸载重装，从而丢失冻结豁免。

## 发布检查清单

- [ ] `versionCode` / `versionName` 已递增
- [ ] 两端均 `install -r` 覆盖安装并回读 `versionName`
- [ ] 重跑四条冻结豁免命令
- [ ] 手表 `settings get global http_proxy` = `127.0.0.1:7890`
- [ ] `curl -x 127.0.0.1:7890` 返回 204
- [ ] 观察 5 分钟无 `通道无响应` 日志

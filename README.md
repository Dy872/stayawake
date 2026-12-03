# 常亮守护 StayAwake

> 让白名单里的 App 在前台时屏幕不熄灭。无网络权限、无广告、无统计，配置只存在本机。

[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
[![minSdk](https://img.shields.io/badge/minSdk-24-green.svg)]()
[![version](https://img.shields.io/badge/version-1.3-blue.svg)]()
[![targetSdk](https://img.shields.io/badge/targetSdk-34-green.svg)]()

## 它做什么

指定几个 App 加入白名单。这些 App 处于前台时，服务持续保持屏幕常亮；切到其他 App 后立刻恢复正常息屏，不烧屏、不无谓耗电。

- **多套白名单**：工作 / 阅读 / 投屏各存一份，下拉即时切换，同一时刻只有当前名单生效
- **搜索 + 全选 / 全取消**：几十个应用也能几秒配好，全选只作用于当前搜索结果
- **控制中心磁贴**：下拉通知栏添加「常亮」磁贴，点一下即可开关
- **通知栏操作**：暂停 / 恢复 / 关闭三个动作，暂停不动配置，恢复可继续
- **仅充电时生效**：插着电才常亮，避免电池焦虑
- **兼容模式**：唤醒锁被部分 ROM（如 HyperOS）忽略时，改用改写屏幕超时，退出即自动还原
- **诊断页**：一屏看清使用情况访问、唤醒锁、前台包名、电池优化、当前屏幕超时

## 安装

从 [Releases](../../releases) 下载最新 `StayAwake-x.x.apk` 直接安装（未上架应用商店，需允许「安装未知来源应用」）。

首次使用请完成三件事，否则不会生效：

1. 授予 **使用情况访问权限**（系统判定前台应用依赖它）
2. 允许 **通知**（前台服务需要常驻通知）
3. 把 **省电策略** 设为「无限制」，并允许 **自启动**（国产 ROM 会清理后台）

## 权限说明

| 权限 | 用途 |
|---|---|
| `PACKAGE_USAGE_STATS` | 判断当前前台应用，仅本机查询，不上传 |
| `WAKE_LOCK` | 持有屏幕唤醒锁（部分 ROM 可能忽略） |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE` | 常驻前台服务 |
| `POST_NOTIFICATIONS` | 前台服务通知与快捷操作 |
| `RECEIVE_BOOT_COMPLETED` | 开机自启（可关） |
| `WRITE_SETTINGS` | 仅「兼容模式」使用，改屏幕超时并在退出时还原 |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | 拉起系统电池优化豁免页 |

**没有** `INTERNET`、存储、通讯录、电话状态、`GET_TASKS`、计费权限。应用无法联网，也就无法外传任何数据。

## 构建

不依赖 Gradle / Android Studio，纯命令行：

```bash
# 依赖：platform-34 的 android.jar、build-tools 34、ecj、openssl
export BT=/path/to/build-tools/34.0.0
export JAR=/path/to/platforms/android-34/android.jar
export ECJ=/path/to/ecj.jar
./build.sh                      # 产出 StayAwake-1.0.apk（默认名）
OUT=StayAwake-1.4.apk ./build.sh
```

脚本流程：`aapt2 compile` → `aapt2 link`（生成 R）→ `ecj` 编译 → `d8` 转 dex → 塞回 APK → `zipalign` → `apksigner`（v1/v2/v3）。

签名需要你自己的密钥库：

```bash
KS=your.p12 KSPASS=yourpass ./build.sh
```

> 仓库不含任何签名密钥。**请勿提交 keystore 与私钥**，否则任何人都能伪造你的更新包。

## 已知限制

- `SCREEN_BRIGHT_WAKE_LOCK` 自 API 17 起废弃，Android 9+ 的多数 ROM 不再兑现。遇到仍会息屏，请开启「兼容模式」。
- 兼容模式修改的是系统全局屏幕超时；服务被系统强杀时超时可能残留，重新打开 App 会自动还原，诊断页也可手动「恢复屏幕超时」。
- 前台判定依赖 `UsageStatsManager`，个别 ROM 存在数秒延迟。
- 未做多语言，界面为简体中文。

## 隐私

不采集、不存储、不上传任何用户数据；无第三方 SDK；无崩溃上报。所有配置保存在应用私有目录的 SharedPreferences 中，卸载即清除。

## 许可证

[MIT](LICENSE)。图标与源码可自由使用、修改、再分发，请保留版权声明。

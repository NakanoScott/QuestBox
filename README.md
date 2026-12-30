# QuestBox — Meta Quest 3 实用工具箱

> [!WARNING]
> **免责声明 / 风险提示**
>
> 本软件目前仅在作者本人的 **Meta Quest 3** 设备上实测稳定有效，且当前仍处于 **测试版（Prerelease）** 阶段。由于部分功能涉及 Android / Horizon OS 底层权限与系统配置修改，无法 100% 保证在所有系统版本或设备环境下绝对不会出现异常。
>
> 应用已针对网络配置、后台规则与自动更新拦截内置 **一键还原默认** 功能，但在使用前请充分知晓相关风险；**如因使用本软件产生任何异常、数据丢失或设备问题，作者不承担任何后果与责任**。

专为中国大陆及进阶 **Meta Quest 3 / Horizon OS（Android 12–14）** 用户打造的原生 2D 悬浮窗系统工具箱。采用极简苹果风深色卡片设计，针对 VR 手柄射线与 90Hz 流畅缩放/滑动专门优化，所有系统与网络修改**安全可逆、严格防变砖**。

## 实机预览（Meta Quest 3）

![QuestBox 在 Meta Quest 3 中的实机运行效果](docs/screenshots/quest3-preview.png)

---

## 核心功能

1. **网络与系统修复（L2 + L3）**
   - **Wi-Fi 204 连通性检测修复**：内置小米 / 华为 / V2EX 节点与自定义 URL，支持先实测 HTTP 204 状态码与延迟后再写入，同步配置国内备用回退节点（`captive_portal_fallback_url`），彻底消除国内网络下 Wi-Fi 叹号与 0 格信号假象。
   - **WLAN「无法自动连接」一键修复（L3）**：针对修改 204 前已被系统标记为 `NETWORK_SELECTION_DISABLED_NO_INTERNET_PERMANENT` 的历史已保存 Wi-Fi，直接通过系统 `IWifiManager` 清除禁用标记并恢复自动加入。
   - **NTP 国内校时服务器**：一键切换阿里云 / 腾讯云 / 自定义 NTP。
   - **强制可逆快照**：首次修改前自动快照系统原始值，支持单项还原、恢复快照或一键全部清除为 Horizon OS 出厂默认。
2. **关闭自动更新（独立功能区，L3）**
   - 针对新版 Horizon OS（2.3+ / v82+）锁死 `pm disable-user com.oculus.updater` 的限制，提供 **6 层可逆彻底拦截**：
     1. 内核级 eBPF 专属断网防火墙（仅阻断 `com.oculus.updater` 独立 UID，不影响 Meta 商店、联机游戏与 Clash/NekoBox）
     2. 移出系统省电白名单（`cmd deviceidle sys-whitelist`）
     3. AppOps 限制后台运行 / 严格后台 / 前台保活 / 休眠唤醒
     4. NetPolicy 后台联网黑名单
     5. Android 全局 OTA 开关（`ota_disable_automatic_update=1`）
     6. 受限休眠桶 + 强行停止更新进程
   - 内置一键复制 **Clash / Mihomo 按包名精准屏蔽规则** 与 **路由器 / AdGuard 官方更新域名规则**（重启零依赖），底部常驻 **「一键还原设置（开启自动更新）」** 按钮并配备高风险二次确认弹窗，防止误触还原。
3. **应用管理与快捷卸载（L1 + L3）**
   - 智能分类：`侧载 2D 应用` / `VR 应用与游戏` / `已冻结应用` / `系统应用（默认隐藏）`。
   - **默认隐藏所有系统应用**：除 Android 系统分区/标志位（`FLAG_SYSTEM` / `FLAG_UPDATED_SYSTEM_APP`）外，已将 Horizon OS 通过 OTA 更新到 `/data/app` 的 `com.oculus.*`、`com.meta.*`、`com.facebook.*`、`com.android.*`、`com.qualcomm.*`、`com.qti.*` 等内置系统组件统一归为系统应用，在**应用管理、自启动与后台、权限总管**三个模块中默认全部隐藏，仅在用户手动打开「显示系统应用」开关后才会显示，大幅降低误操作风险。
   - 支持快捷启动、L1 系统卸载、L3 批量静默卸载、冻结/解冻与原生详情页容错跳转。
   - 硬编码防变砖白名单，禁止对 `com.oculus.*`、`com.meta.*`、`com.facebook.*` 及 Android 核心组件执行卸载/冻结。
4. **自启动与后台管控（L3）**
   - 可视化管控 `RUN_IN_BACKGROUND`、`RUN_ANY_IN_BACKGROUND`、`BOOT_COMPLETED`（在无该 AppOp 的 Horizon OS 上自动切换为强停拦截 + 受限休眠桶，可彻底压制 APKPure 等后台常驻软件）、`START_FOREGROUND`（前台服务保活）与 `WAKE_LOCK`。
5. **权限总管（L1 只读 + L3 直改）**
   - 分类查看相机、麦克风、存储、定位、蓝牙、悬浮窗、通知等敏感权限，激活 L3 后支持应用内直接开关。

---

## 电脑有线 ADB 完整指令速查（推荐，最方便）

> **前置条件**：
> 1. 在手机 Meta Horizon App 中开启头显的 **开发者模式**。
> 2. 用 USB-C 数据线连接 Quest 3 与电脑，戴上头显勾选 **「始终允许此计算机进行 USB 调试」**。
> 3. 若需使用 **L3 高级功能**，请先在头显中安装 **Shizuku**（包名：`moe.shizuku.privileged.api`），APK 下载地址（GitHub Releases）：https://github.com/RikkaApps/Shizuku/releases 。**只需安装好 APK 即可，不要在头显里手动折腾开启 Shizuku**，直接用下方 **第 4 步（单开 L3 / Shizuku）** 或 **第 5 步（L2 + L3 一起开）** 的电脑有线 ADB 指令一键启动。
>
> 以下所有指令均已适配 **macOS (zsh/bash) / Linux / Windows CMD / Windows PowerShell 5.1 & 7**，直接复制粘贴执行即可。

### 1. 检查头显连接状态
```bash
adb devices
```
确认输出中出现你的设备序列号且状态为 `device`。

### 2. 安装 / 覆盖安装 QuestBox
可以使用下方的 ADB 命令安装，同时作者也推荐使用 **Meta Quest Developer Hub（MQDH）** 进行安装——直接将 APK 文件拖入软件窗口即可完成安装/覆盖更新，更加方便且与 ADB 指令安装效果完全相同。

```bash
adb install -r QuestBox-v1.0.2.apk
```
*(可选) 安装后立即触发 ART 全量 AOT 编译，首帧即享极致 90Hz 流畅度：*
```bash
adb shell cmd package compile -m speed -f com.questbox.app
```

> [!NOTE]
> **关于这一步（ART 全量 AOT 编译）的说明**
> - **为什么有这一步？** QuestBox 基于 Jetpack Compose 构建。Android 侧载安装 APK 时默认不会立即将全部字节码预编译为原生 ARM64 机器码（AOT），首次打开需要靠 JIT 边运行边编译；提前执行该命令可把整个应用一次性预编译为原生机器码，消除刚装完首次打开/滑动列表时的 JIT 编译开销，直接获得稳定 90Hz 流畅度。
> - **为什么要手动操作？** 出于 Android 系统权限限制，普通应用无法自行触发全量 AOT 编译（仅系统后台任务或 ADB Shell 有权限），且侧载 APK 没有应用商店云端下发的预热编译配置，Horizon OS 默认只会等到头显**插电且息屏闲置**时才在后台排队优化。
> - **不操作会怎么样？** **完全不影响任何功能、稳定性或安全性**，不执行也可以正常使用。唯一区别是刚安装完的前一两次打开或快速滑动长列表时可能会有短暂轻微掉帧；正常使用片刻或头显插电息屏待机一段时间，系统后台自动完成优化后即会同样流畅。

### 3. 开启 L2 全局配置权限（永久生效，重启不失效）
解锁修改/还原 Wi-Fi 204 节点、备用回退节点与 NTP 时间服务器（仅需执行一次，卸载前永久有效）：
```bash
adb shell pm grant com.questbox.app android.permission.WRITE_SECURE_SETTINGS
```

### 4. 直接开启 Shizuku（激活 L3 权限，强烈推荐用电脑 ADB 指令启动）

> [!TIP]
> **不要在头显里手动开启 Shizuku！**
> 在 Quest 头显内通过无线调试、分屏输配对码等方式启动 Shizuku 非常繁琐且容易失败。**只需提前把 Shizuku 安装到头显中，然后直接用电脑有线 ADB 执行下方对应指令，即可一步直接启动 Shizuku 服务（即激活 L3 权限）**，无需在头显的 Shizuku App 里做任何启动配置。
>
> 执行成功后，打开头显中的 QuestBox，点击顶部 L3 状态条并在授权弹窗中点一次 **「始终允许」** 即可解锁全部 L3 高级功能（WLAN 无法自动连接修复、关闭自动更新、自启动管控、冻结/批量卸载、权限直改）。
> *(注：头显每次重启后 Shizuku 服务会停止，届时只需重新连电脑执行一次下方指令即可，此前已写入的后台限制、冻结状态、网络与大部分自动更新策略会持久保留。)*

- **【直接启动 Shizuku / 开启 L3 权限】Shizuku v13.5 及以上（当前推荐，绝大多数用户直接复制执行这一条即可）**：
```bash
adb shell "pm path moe.shizuku.privileged.api | grep base.apk | head -n 1 | sed 's/^package://;s:base.apk:lib/arm64/libshizuku.so:' | sh"
```
- **【直接启动 Shizuku / 开启 L3 权限】旧版 Shizuku（v13.4 及以下备用）**：
```bash
adb shell sh /sdcard/Android/data/moe.shizuku.privileged.api/start.sh
```

### 5. 一键同时开启 L2 + L3（直接启动 Shizuku 的最省事组合命令）
不想分两步执行的话，直接用电脑执行这一条命令即可**同时授予 L2 永久权限 + 直接启动 Shizuku（L3 权限）**（同样无需在头显内操作 Shizuku，启动后打开 QuestBox 点一次授权即可）：
```bash
adb shell "pm grant com.questbox.app android.permission.WRITE_SECURE_SETTINGS && pm path moe.shizuku.privileged.api | grep base.apk | head -n 1 | sed 's/^package://;s:base.apk:lib/arm64/libshizuku.so:' | sh"
```

---

## 进阶：Clash / 路由器永久屏蔽 Quest 3 自动更新规则

如果头显上运行了 Clash / Mihomo 或家庭网络配有软路由 / AdGuard，可配合以下规则实现**重启零依赖**永久屏蔽系统更新：

- **头显本机 Clash / Mihomo 精准按包名屏蔽（最推荐，不影响商店/联机/登录）**：
```yaml
- PROCESS-NAME,com.oculus.updater,REJECT
```

- **路由器 / Clash / AdGuard 域名屏蔽规则（实测提取自 Quest 3 `OSUpdater.apk`）**：
```yaml
# 1) 拦截 OTA 固件更新域名（推荐）
- DOMAIN-SUFFIX,updates.oculus.com,REJECT
- DOMAIN,graph-fallback.oculus.com,REJECT
- DOMAIN,graph.facebook-hardware.com,REJECT

# 2) 如需连“检查更新”也彻底阻断可取消注释（注意：会同时影响 Meta 官方商店）
# - DOMAIN,graph.oculus.com,REJECT
# - DOMAIN,meta.graph.meta.com,REJECT
# - DOMAIN,securecdn.oculus.com,REJECT
```

---

## 本地构建

- JDK 17 + Android SDK (API 35)
- 单元测试与 R8 Release 构建：
```bash
./gradlew testDebugUnitTest assembleRelease
```
- 如需使用自有正式签名，可在项目根目录创建 `keystore.properties`（已被 `.gitignore` 忽略，切勿提交到仓库）：
```properties
storeFile=release.jks
storePassword=your_store_password
keyAlias=your_key_alias
keyPassword=your_key_password
```
未配置 `keystore.properties` 时，本地构建会默认使用本机 Android Debug 签名以方便 Quest 3 侧载覆盖安装。

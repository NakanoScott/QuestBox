# Quest 3 多功能工具箱（QuestBox）开发规格书（AI Agent 专用）

## 1. 项目概述

* **项目名称**：QuestBox（暂定）
* **目标平台**：Meta Quest 3 / Horizon OS（基于 Android 12+，以原生 2D 悬浮窗模式运行）
* **核心定位**：专为中国大陆及进阶 Quest 3 用户打造的轻量级 2D 系统设置与侧载应用管理工具箱。
* **解决痛点**：
  1. 国内网络环境下 Wi-Fi 无法自动重连、信号图标长期显示 0 格/叹号（Captive Portal 检测超时与 NTP 时间同步失败）。
  2. Quest 原生系统缺少便捷的应用卸载、冻结、自启动管控与权限管理入口。
* **核心原则**：
  1. **绝对安全与可逆**：所有网络与系统配置修改必须可逆，必须提供明确的单顶还原与一键全部回退默认按钮。
  2. **防变砖保护**：严禁误操作卸载或冻结 Quest 核心系统组件。
  3. **渐进式权限**：零特权即可使用基础功能，按需引导开启 `WRITE_SECURE_SETTINGS` 或 Shizuku。

---

## 2. 技术栈与开发环境

* **开发语言**：Kotlin
* **UI 框架**：Jetpack Compose + Material 3（深度定制为简洁苹果风卡片布局，避免厚重的默认 Material 阴影）
* **最低/目标 SDK**：`minSdk = 29` (Android 10), `targetSdk = 34` (Android 14)
* **核心依赖**：
  * `dev.rikka.shizuku:api` & `dev.rikka.shizuku:provider`（用于 L3 级 ADB Shell 权限调用）
  * `androidx.datastore:datastore-preferences`（用于持久化保存用户的原始配置快照与操作日志）
  * `kotlinx.coroutines`（所有 Shell 命令、网络测速、包列表扫描均在 `Dispatchers.IO` 异步执行）
* **Manifest 关键配置**：
  * 声明 `<uses-permission android:name="android.permission.QUERY_ALL_PACKAGES" />`
  * 声明 `<uses-permission android:name="android.permission.REQUEST_DELETE_PACKAGES" />`
  * 声明 `<uses-permission android:name="android.permission.WRITE_SECURE_SETTINGS" />`（由用户通过 ADB 授权）
  * 声明 `<uses-permission android:name="android.permission.INTERNET" />`（用于实测 204 节点连通性）

---

## 3. UI/UX 设计规范（简洁苹果风开源工具风格）

整体视觉参考 **Shizuku、App Ops (Rikka)、Scene** 的极简现代风格，并针对 **VR 头显 2D 悬浮窗 + 手柄射线/手势操作** 进行专门适配：

### 3.1 视觉风格
* **配色方案**：默认采用 **深色模式（Dark Mode First）** 以减少 VR 内的眩光，同时支持跟随系统或手动切换浅色模式。
  * 深色背景：`#0E0F12`（主画布），卡片表面：`#181A20`（微弱层级区分），细边框：`1dp` `#262933`。
  * 强调色：清爽的苹果蓝（`#0A84FF`），成功绿（`#30D158`），警告橙（`#FF9F0A`），危险/回退红（`#FF453A`）。
* **布局结构**：
  * 采用 **iOS Settings 风格的圆角分组卡片（Grouped Inset Cards）**，圆角半径 `16dp`，卡片间距 `12dp`，内边距 `16dp`。
  * 拒绝花哨渐变和冗余装饰，依靠清晰的字号层级（Title / Body / Caption）、留白与微弱分割线表达信息密度。
  * 状态展示使用简洁的 **胶囊徽章（Status Pill）**，例如：`已就绪`、`未授权`、`已修改`、`官方默认`。
* **导航方式**：
  * 宽屏（Quest 2D 窗口默认横向）采用 **左侧精简导航栏（NavigationRail） + 右侧内容区**；窄屏自动切换为底部导航栏。
  * 顶部常驻一个紧凑的 **权限状态条**，直观显示 `L1 基础` / `L2 全局配置` / `L3 Shizuku` 的当前状态，点击未就绪项直接弹出带“一键复制 ADB 命令”的引导弹窗。

### 3.2 VR 头显交互适配（强制要求）
* **大触控热区**：所有按钮、列表项、Switch 开关的最小交互高度不低于 `48dp`–`56dp`，方便手柄射线精准点击。
* **禁止依赖复杂手势**：不要设计“长按呼出菜单”、“左滑删除”或“双指缩放”，所有操作必须通过直接点击按钮或二级菜单完成。
* **高风险操作二次确认**：涉及重置、冻结、卸载、批量修改时，必须弹出清晰的确认对话框。

---

## 4. 三级权限架构

| 层级 | 权限来源 | 持久性 | 对应功能 | 引导方式 |
| :--- | :--- | :--- | :--- | :--- |
| **L1 基础** | 普通应用权限 | 永久 | 应用列表分类、快捷启动、调用系统卸载弹窗、尝试跳转原生应用详情页 | 安装即用 |
| **L2 配置** | `WRITE_SECURE_SETTINGS` | 永久（重启不失效） | 修改/还原 `Settings.Global`（Wi-Fi 204 检测、NTP 服务器等） | 弹窗展示 `adb shell pm grant <pkg> android.permission.WRITE_SECURE_SETTINGS` |
| **L3 高级** | Shizuku（UID 2000） | 重启需重新激活 Shizuku，但**已改规则持久化** | AppOps 自启动/后台管控、应用内直接 `pm grant/revoke` 权限、应用冻结/解冻、批量静默卸载 | 检测 Shizuku 安装与运行状态，提供一键请求授权 |

---

## 5. 核心功能模块详细规格

### 模块一：网络与系统修复（依赖 L2，核心模块）

#### 5.1 功能项
1. **Wi-Fi 连通性检测（Captive Portal）配置**：
   * 实时读取并展示当前系统值：`captive_portal_mode`、`captive_portal_http_url`、`captive_portal_https_url`。
   * 提供预设节点单选卡片：
     * **小米节点（推荐）**：`http://connect.rom.miui.com/generate_204` / `https://connect.rom.miui.com/generate_204`
     * **华为节点**：`http://connectivitycheck.platform.hicloud.com/generate_204` / `https://connectivitycheck.platform.hicloud.com/generate_204`
     * **高通中国节点**：`http://captive.v2ex.co/generate_204`（或允许用户自定义输入 URL）
     * **关闭连通性检测（备选）**：将 `captive_portal_mode` 设为 `0`（附带提示：可能影响酒店/校园网认证弹窗）。
   * **节点实测按钮**：点击后在 App 内直接向对应 URL 发起 HTTP GET 请求，显示状态码（期望 `204`）和延迟（ms），确认可用后再写入。
2. **NTP 时间服务器配置**：
   * 实时读取并展示当前 `ntp_server` 值。
   * 预设节点：`ntp.aliyun.com`（阿里云）、`ntp.tencent.com`（腾讯云）、自定义输入。
3. **生效提示与快捷重启**：
   * 修改完成后，顶部显示清晰提示：“配置已写入，重启头显或重新开关 Wi-Fi 后生效”。若 L3 可用，提供快捷重启按钮（需二次确认）。

#### 5.2 强制可逆与回退机制（CRITICAL）
* **首次修改前自动快照**：在应用首次修改任何 `Settings.Global` 键值之前，先读取其原始值并存入本地 `DataStore`（若原始值为 `null`，记录为 `SYSTEM_DEFAULT`）。
* **状态可视化**：每个配置项旁边必须标注当前状态——`官方默认` 或 `已修改（当前值：xxx）`。
* **单顶还原按钮**：每个配置卡片右侧均提供一个醒目的 **“还原默认”** 按钮。
* **全局一键回退按钮**：在网络修复页底部固定放置一个红色描边按钮 **“一键回退所有网络设置为官方默认”**。
* **还原底层实现**：
  * 优先使用 `Settings.Global.putString(contentResolver, key, null)` 或通过 Shell/API 执行 `settings delete global <key>`（彻底删除自定义覆盖项，让 Horizon OS 恢复出厂默认值），而非随意填入一个硬编码的境外地址。
  * 若存在非空的原始快照，也允许用户在回退弹窗中选择“恢复到修改前快照”或“彻底清除为系统默认”。

---

### 模块二：应用管理与快捷卸载（L1 基础 + L3 增强）

1. **智能分类标签**：
   * `侧载 2D 应用`（默认展示，最常用）
   * `VR 应用与游戏`
   * `已冻结应用`
   * `系统应用`（默认折叠/隐藏，需手动开启开关才显示）
2. **列表与搜索**：支持按应用名、包名实时搜索，显示图标、名称、包名、版本号。
3. **单应用操作面板**：
   * **启动**：直接拉起应用主 Activity。
   * **卸载**：L1 模式下调用 `ACTION_DELETE` 弹窗卸载；L3 模式下支持勾选多个应用进行**批量静默卸载**（`pm uninstall --user 0 <pkg>`）。
   * **冻结 / 解冻（L3）**：执行 `pm disable-user --user 0 <pkg>` / `pm enable <pkg>`。
   * **应用详情（L1）**：尝试跳转 `Settings.ACTION_APPLICATION_DETAILS_SETTINGS`，必须用 `try-catch` 包裹，若当前 Horizon OS 版本屏蔽了该页面，则友好提示并引导使用模块四的 L3 权限管理。

---

### 模块三：自启动与后台管控（依赖 L3 / Shizuku）

针对 Quest 3 没有国产手机“自启动管理”的问题，通过 `appops` 实现可视化管控：

1. **核心管控项（按应用展示开关）**：
   * `RUN_IN_BACKGROUND`（后台运行）
   * `RUN_ANY_IN_BACKGROUND`（严格后台限制）
   * `BOOT_COMPLETED`（开机自启动，若应用声明了 `RECEIVE_BOOT_COMPLETED` 权限则高亮标注）
   * `WAKE_LOCK`（阻止休眠唤醒）
2. **快捷操作**：
   * 每个应用提供 **“一键严格限制后台”** 和 **“恢复默认允许”** 两个快捷按钮。
   * 列表顶部支持筛选：“仅看有开机自启权限的应用”、“仅看已限制的应用”。
3. **可逆性保障**：每次修改 AppOps 均提供对应的“恢复默认（`appops set <pkg> <op> default`）”按钮。

---

### 模块四：权限总管（L1 跳转 + L3 直改）

1. **应用权限视图**：列出目标应用声明的所有危险权限（相机、麦克风、存储、定位、附近设备、悬浮窗等）及当前授权状态（已允许 / 已拒绝）。
2. **直接开关（L3）**：点击开关直接执行 `pm grant <pkg> <perm>` 或 `pm revoke <pkg> <perm>`，立即刷新 UI 状态。
3. **L1 降级体验**：未激活 Shizuku 时，权限列表仍可只读查看，点击开关时提示“需激活 Shizuku 以直接修改，或点击下方尝试打开系统原生设置页”。

---

## 6. 安全与防变砖规则（HARD CONSTRAINTS）

AI Agent 在编写代码时必须硬编码以下安全保护机制：

1. **核心包名保护白名单**：
   * 任何包名以 `com.oculus.`、`com.meta.`、`com.facebook.` 开头，或等于 `android`、`com.android.systemui`、`com.android.settings`、`com.android.shell`、`com.android.providers.settings` 的应用，**严禁**执行卸载、冻结、禁用 `RUN_IN_BACKGROUND` 操作。
   * 在 UI 层直接禁用这些应用的危险操作按钮，并显示“受保护的系统核心组件”。
2. **命令执行安全**：
   * 所有传给 Shell 的包名、URL、权限名必须经过严格的正则校验（防命令注入与非法字符导致配置损坏）。
   * 所有 `Settings.Global` 写入后必须立即回读一次，验证写入是否真正生效，并将结果反馈给用户。
3. **无静默失败**：任何 ADB/Shizuku 命令返回非 0 退出码时，必须在 UI 弹出清晰的错误提示（附带简短原因，如“权限未授予”或“当前系统版本不支持该项”）。

---

## 7. 建议的工程目录结构

```text
app/src/main/java/com/questbox/app/
├── MainActivity.kt                  // 入口与自适应导航框架
├── data/
│   ├── SettingsRepository.kt        // Settings.Global 读写、快照备份与回退逻辑
│   ├── ShizukuShellExecutor.kt      // Shizuku Binder / 进程命令执行封装
│   ├── AppRepository.kt             // 包列表扫描、分类与白名单过滤
│   └── NetworkTester.kt             // 204 节点连通性与延迟测试
├── domain/
│   ├── SafetyWhitelist.kt           // 防变砖核心包名保护规则
│   └── PermissionState.kt           // L1 / L2 / L3 权限实时检测
└── ui/
    ├── theme/                       // 苹果风深浅色主题、圆角与排版规范
    ├── components/                  // 通用分组卡片、状态胶囊、权限引导弹窗、确认框
    ├── network/                     // 模块一：网络修复与回退界面
    ├── apps/                        // 模块二：应用管理界面
    ├── autostart/                   // 模块三：自启动与 AppOps 界面
    └── permissions/                 // 模块四：权限总管界面
```

---

## 8. 建议的迭代开发顺序（给 AI Agent 的执行指引）

请按以下阶段逐步实现并确保每个阶段均可编译通过：

* **Phase 1（骨架与网络修复）**：搭建 Jetpack Compose 苹果风主题与自适应导航 -> 实现 L1/L2/L3 权限状态条 -> 完整实现**模块一（网络与系统修复）**，重点测试 204 节点测速、写入、快照保存与“一键回退默认”。
* **Phase 2（应用管理与安全白名单）**：实现 `SafetyWhitelist` -> 完成**模块二（应用分类、搜索、启动、L1 卸载与原生详情页容错跳转）**。
* **Phase 3（Shizuku 深度集成）**：接入 Shizuku API 与 Shell 执行器 -> 解锁**模块二（冻结/批量卸载）**、**模块三（AppOps 自启动/后台管控）**与**模块四（权限直接开关）**。
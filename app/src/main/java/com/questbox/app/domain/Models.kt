package com.questbox.app.domain

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap

/**
 * Result of executing a shell command via Shizuku or a Settings.Global operation.
 */
@Immutable
data class CommandResult(
    val exitCode: Int,
    val stdout: String = "",
    val stderr: String = "",
    val errorMessage: String? = null
) {
    val isSuccess: Boolean get() = exitCode == 0 && errorMessage == null

    fun userReadableError(): String {
        if (!errorMessage.isNullOrBlank()) return errorMessage
        val detail = stderr.ifBlank { stdout }.trim()
        return when {
            detail.contains("SecurityException", ignoreCase = true) ||
                detail.contains("Permission denied", ignoreCase = true) ||
                detail.contains("requires android.permission", ignoreCase = true) ->
                "权限未授予或被系统拒绝：$detail"
            detail.contains("Unknown package", ignoreCase = true) ->
                "目标应用包名不存在：$detail"
            detail.contains("not found", ignoreCase = true) ||
                detail.contains("unsupported", ignoreCase = true) ->
                "当前系统版本不支持该项：$detail"
            detail.isNotBlank() -> "命令执行失败 (退出码 $exitCode)：$detail"
            else -> "命令执行失败 (退出码 $exitCode)"
        }
    }
}

/**
 * Theme appearance preference.
 */
enum class ThemeMode {
    DARK,
    LIGHT,
    SYSTEM
}

/**
 * Top-level navigation destinations for QuestBox.
 */
enum class QuestBoxTab(val label: String, val shortLabel: String) {
    NETWORK("网络与系统修复", "网络"),
    AUTO_UPDATE("关闭自动更新", "防更新"),
    APPS("应用管理", "应用"),
    AUTOSTART("自启动与后台", "自启"),
    PERMISSIONS("权限总管", "权限")
}

// ============================================================
// Module 1: Network & System Repair Models
// ============================================================

enum class CaptivePortalPreset(
    val id: String,
    val title: String,
    val subtitle: String,
    val httpUrl: String?,
    val httpsUrl: String?,
    val fallbackUrl: String?,
    val otherFallbackUrls: String?,
    val modeValue: String,
    val recommended: Boolean = false,
    val warning: String? = null
) {
    XIAOMI(
        id = "xiaomi",
        title = "小米节点",
        subtitle = "connect.rom.miui.com/generate_204",
        httpUrl = "http://connect.rom.miui.com/generate_204",
        httpsUrl = "https://connect.rom.miui.com/generate_204",
        fallbackUrl = "http://connectivitycheck.platform.hicloud.com/generate_204",
        otherFallbackUrls = "http://connectivitycheck.platform.hicloud.com/generate_204,http://captive.v2ex.co/generate_204",
        modeValue = "1",
        recommended = true
    ),
    HUAWEI(
        id = "huawei",
        title = "华为节点",
        subtitle = "connectivitycheck.platform.hicloud.com/generate_204",
        httpUrl = "http://connectivitycheck.platform.hicloud.com/generate_204",
        httpsUrl = "https://connectivitycheck.platform.hicloud.com/generate_204",
        fallbackUrl = "http://connect.rom.miui.com/generate_204",
        otherFallbackUrls = "http://connect.rom.miui.com/generate_204,http://captive.v2ex.co/generate_204",
        modeValue = "1"
    ),
    QUALCOMM_CN(
        id = "qualcomm_cn",
        title = "高通中国 / V2EX 节点",
        subtitle = "captive.v2ex.co/generate_204",
        httpUrl = "http://captive.v2ex.co/generate_204",
        httpsUrl = "https://captive.v2ex.co/generate_204",
        fallbackUrl = "http://connect.rom.miui.com/generate_204",
        otherFallbackUrls = "http://connect.rom.miui.com/generate_204,http://connectivitycheck.platform.hicloud.com/generate_204",
        modeValue = "1"
    ),
    DISABLE_DETECTION(
        id = "disable",
        title = "关闭连通性检测（备选）",
        subtitle = "将 captive_portal_mode 设为 0",
        httpUrl = null,
        httpsUrl = null,
        fallbackUrl = null,
        otherFallbackUrls = null,
        modeValue = "0",
        warning = "关闭后将不再自动弹出酒店或校园网的认证登录页，但可彻底消除 Wi-Fi 叹号。"
    )
}

enum class NtpPreset(
    val id: String,
    val title: String,
    val host: String,
    val recommended: Boolean = false
) {
    ALIYUN("aliyun", "阿里云 NTP", "ntp.aliyun.com", recommended = true),
    TENCENT("tencent", "腾讯云 NTP", "ntp.tencent.com")
}

@Immutable
data class SettingEntryState(
    val key: String,
    val currentValue: String?,
    val snapshotSaved: Boolean,
    val snapshotValue: String? // null means SYSTEM_DEFAULT
) {
    val isDefault: Boolean
        get() = currentValue == null

    val hasNonNullSnapshot: Boolean
        get() = snapshotSaved && snapshotValue != null

    val differsFromSnapshot: Boolean
        get() = snapshotSaved && currentValue != snapshotValue
}

@Immutable
data class OperationLogEntry(
    val timestampMs: Long,
    val action: String,
    val detail: String,
    val success: Boolean
)

@Immutable
data class NetworkSettingsState(
    val captivePortalMode: SettingEntryState = SettingEntryState(KEY_CAPTIVE_PORTAL_MODE, null, false, null),
    val captivePortalHttpUrl: SettingEntryState = SettingEntryState(KEY_CAPTIVE_PORTAL_HTTP_URL, null, false, null),
    val captivePortalHttpsUrl: SettingEntryState = SettingEntryState(KEY_CAPTIVE_PORTAL_HTTPS_URL, null, false, null),
    val captivePortalFallbackUrl: SettingEntryState = SettingEntryState(KEY_CAPTIVE_PORTAL_FALLBACK_URL, null, false, null),
    val captivePortalOtherFallbackUrls: SettingEntryState = SettingEntryState(KEY_CAPTIVE_PORTAL_OTHER_FALLBACK_URLS, null, false, null),
    val ntpServer: SettingEntryState = SettingEntryState(KEY_NTP_SERVER, null, false, null)
) {
    val isCaptivePortalModified: Boolean
        get() = !captivePortalMode.isDefault ||
            !captivePortalHttpUrl.isDefault ||
            !captivePortalHttpsUrl.isDefault ||
            !captivePortalFallbackUrl.isDefault ||
            !captivePortalOtherFallbackUrls.isDefault

    val isNtpModified: Boolean
        get() = !ntpServer.isDefault

    val hasAnySnapshot: Boolean
        get() = captivePortalMode.hasNonNullSnapshot ||
            captivePortalHttpUrl.hasNonNullSnapshot ||
            captivePortalHttpsUrl.hasNonNullSnapshot ||
            captivePortalFallbackUrl.hasNonNullSnapshot ||
            captivePortalOtherFallbackUrls.hasNonNullSnapshot ||
            ntpServer.hasNonNullSnapshot

    companion object {
        const val KEY_CAPTIVE_PORTAL_MODE = "captive_portal_mode"
        const val KEY_CAPTIVE_PORTAL_HTTP_URL = "captive_portal_http_url"
        const val KEY_CAPTIVE_PORTAL_HTTPS_URL = "captive_portal_https_url"
        const val KEY_CAPTIVE_PORTAL_FALLBACK_URL = "captive_portal_fallback_url"
        const val KEY_CAPTIVE_PORTAL_OTHER_FALLBACK_URLS = "captive_portal_other_fallback_urls"
        const val KEY_NTP_SERVER = "ntp_server"
        const val KEY_OTA_DISABLE_AUTO_UPDATE = "ota_disable_automatic_update"
        const val SYSTEM_DEFAULT_SENTINEL = "__SYSTEM_DEFAULT__"

        val ALL_KEYS = listOf(
            KEY_CAPTIVE_PORTAL_MODE,
            KEY_CAPTIVE_PORTAL_HTTP_URL,
            KEY_CAPTIVE_PORTAL_HTTPS_URL,
            KEY_CAPTIVE_PORTAL_FALLBACK_URL,
            KEY_CAPTIVE_PORTAL_OTHER_FALLBACK_URLS,
            KEY_NTP_SERVER
        )

        val CAPTIVE_PORTAL_KEYS = listOf(
            KEY_CAPTIVE_PORTAL_MODE,
            KEY_CAPTIVE_PORTAL_HTTP_URL,
            KEY_CAPTIVE_PORTAL_HTTPS_URL,
            KEY_CAPTIVE_PORTAL_FALLBACK_URL,
            KEY_CAPTIVE_PORTAL_OTHER_FALLBACK_URLS
        )
    }
}

enum class ResetStrategy {
    CLEAR_TO_SYSTEM_DEFAULT,
    RESTORE_SNAPSHOT
}

@Immutable
data class ProbeResult(
    val url: String,
    val statusCode: Int?,
    val latencyMs: Long,
    val isSuccess204: Boolean,
    val errorMessage: String? = null
)

@Immutable
data class SavedWifiNetworkInfo(
    val networkId: Int,
    val ssid: String,
    val currentlyConnected: Boolean,
    val allowAutojoin: Boolean,
    val selectionDisabled: Boolean,
    val disableReason: String? = null,
    val validatedInternetAccess: Boolean = false
) {
    val needsAutoConnectRepair: Boolean
        get() = selectionDisabled || !allowAutojoin

    val statusDescription: String
        get() = when {
            selectionDisabled && disableReason?.contains("NO_INTERNET", ignoreCase = true) == true ->
                "无法自动连接（被系统标记为无网络永久禁用）"
            selectionDisabled && !disableReason.isNullOrBlank() ->
                "无法自动连接（禁用原因：$disableReason）"
            selectionDisabled ->
                "无法自动连接（系统已禁用自动选网）"
            !allowAutojoin ->
                "已关闭自动加入（allowAutojoin=false）"
            currentlyConnected ->
                "已连接 · 可自动连接"
            else ->
                "正常 · 可自动连接"
        }
}

@Immutable
data class WifiAutoConnectState(
    val networks: List<SavedWifiNetworkInfo> = emptyList(),
    val loaded: Boolean = false,
    val loading: Boolean = false,
    val repairing: Boolean = false,
    val errorMessage: String? = null
) {
    val brokenNetworks: List<SavedWifiNetworkInfo>
        get() = networks.filter { it.needsAutoConnectRepair }
}

@Immutable
data class OtaUpdateBlockStatus(
    val updaterUid: Int = -1,
    val ebpfFirewallBlocked: Boolean = false,
    val appOpsRestricted: Boolean = false,
    val anyAppOpsRestricted: Boolean = appOpsRestricted,
    val deviceIdleRemoved: Boolean = false,
    val netPolicyBlacklisted: Boolean = false,
    val globalOtaFlagDisabled: Boolean = false,
    val updaterRunning: Boolean = false,
    val loaded: Boolean = false,
    val loading: Boolean = false,
    val mutating: Boolean = false,
    val mutatingTargetBlock: Boolean? = null,
    val errorMessage: String? = null
) {
    /** True when all core L3 blocking layers (including kernel eBPF firewall) are active. */
    val isFullyBlocked: Boolean
        get() = loaded && ebpfFirewallBlocked && appOpsRestricted && deviceIdleRemoved && globalOtaFlagDisabled

    /** True when persistent or partial blocking layers are active (e.g. after a reboot before eBPF is re-applied). */
    val isPartiallyBlocked: Boolean
        get() = loaded && !isFullyBlocked && (
            ebpfFirewallBlocked ||
                appOpsRestricted ||
                anyAppOpsRestricted ||
                deviceIdleRemoved ||
                netPolicyBlacklisted ||
                globalOtaFlagDisabled
            )
}

// ============================================================
// Module 2: App Management Models
// ============================================================

enum class AppCategory(val label: String) {
    SIDELOADED_2D("侧载 2D 应用"),
    VR_APPS("VR 应用与游戏"),
    FROZEN("已冻结应用"),
    SYSTEM("系统应用")
}

@Immutable
data class InstalledAppInfo(
    val packageName: String,
    val appName: String,
    val versionName: String,
    val versionCode: Long,
    val isSystemApp: Boolean,
    val isVrApp: Boolean,
    val isFrozen: Boolean,
    val isProtected: Boolean,
    val hasBootCompletedPermission: Boolean,
    val hasLaunchIntent: Boolean,
    val isStopped: Boolean = false,
    val iconBitmap: ImageBitmap? = null
) {
    val primaryCategory: AppCategory
        get() = when {
            isFrozen -> AppCategory.FROZEN
            isSystemApp -> AppCategory.SYSTEM
            isVrApp -> AppCategory.VR_APPS
            else -> AppCategory.SIDELOADED_2D
        }
}

// ============================================================
// Module 3: Auto-Start & Background (AppOps) Models
// ============================================================

enum class ManagedAppOp(
    val opName: String,
    val title: String,
    val description: String
) {
    RUN_IN_BACKGROUND(
        opName = "RUN_IN_BACKGROUND",
        title = "后台运行",
        description = "允许应用在切到后台后继续运行服务"
    ),
    RUN_ANY_IN_BACKGROUND(
        opName = "RUN_ANY_IN_BACKGROUND",
        title = "严格后台限制",
        description = "更严格地限制后台作业、广播与唤醒"
    ),
    BOOT_COMPLETED(
        opName = "BOOT_COMPLETED",
        title = "开机自启动",
        description = "Horizon OS 无独立 BOOT_COMPLETED 项，关闭时将自动强行停止进程并结合受限休眠桶拦截开机自启"
    ),
    START_FOREGROUND(
        opName = "START_FOREGROUND",
        title = "前台服务保活",
        description = "限制类似 APKPure 的后台常驻前台服务保活（关闭后应用切后台无法挂前台通知保活）"
    ),
    WAKE_LOCK(
        opName = "WAKE_LOCK",
        title = "阻止休眠唤醒",
        description = "允许应用保持 CPU 唤醒，可能增加待机耗电"
    )
}

enum class AppOpMode(val cliValue: String, val displayName: String) {
    ALLOW("allow", "允许"),
    IGNORE("ignore", "已限制"),
    DENY("deny", "拒绝"),
    DEFAULT("default", "默认"),
    UNKNOWN("unknown", "未知");

    val isRestricted: Boolean get() = this == IGNORE || this == DENY

    companion object {
        fun fromRaw(raw: String?): AppOpMode {
            val normalized = raw?.trim()?.lowercase() ?: return UNKNOWN
            return when {
                normalized.startsWith("allow") -> ALLOW
                normalized.startsWith("ignore") -> IGNORE
                normalized.startsWith("deny") -> DENY
                normalized.startsWith("default") -> DEFAULT
                else -> UNKNOWN
            }
        }
    }
}

@Immutable
data class AppOpsSummary(
    val app: InstalledAppInfo,
    val opModes: Map<ManagedAppOp, AppOpMode>,
    val loaded: Boolean = false
) {
    val isAnyRestricted: Boolean
        get() = opModes.values.any { it.isRestricted }
}

// ============================================================
// Module 4: Permission Manager Models
// ============================================================

@Immutable
data class AppPermissionItem(
    val permissionName: String,
    val label: String,
    val category: String,
    val description: String,
    val isGranted: Boolean,
    val isSpecialAppOp: Boolean = false,
    val specialAppOpName: String? = null
)

package com.questbox.app.domain

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import rikka.shizuku.Shizuku
import java.io.File

enum class ShizukuStatus(val label: String) {
    NOT_INSTALLED("未安装"),
    NOT_RUNNING("未运行"),
    UNAUTHORIZED("未授权"),
    READY("已就绪")
}

@Immutable
data class PrivilegeSnapshot(
    val l1Ready: Boolean = true,
    val l2WriteSecureSettings: Boolean = false,
    val l3ShizukuStatus: ShizukuStatus = ShizukuStatus.NOT_INSTALLED,
    val packageName: String = "com.questbox.app",
    val shizukuBinaryPath: String? = null,
    val l3PermissionDeniedHint: String? = null
) {
    val l3Ready: Boolean
        get() = l3ShizukuStatus == ShizukuStatus.READY

    val adbGrantL2Command: String
        get() = "adb shell pm grant $packageName android.permission.WRITE_SECURE_SETTINGS"

    /**
     * Exact wired ADB command to start Shizuku on this Quest 3 (works in macOS/Linux/Windows CMD/PowerShell).
     * Prefers the verified `libshizuku.so` path (Shizuku v13.5+) when installed, otherwise falls back to
     * the cross-platform universal shell pipeline command (zero `$` inside double quotes).
     */
    val adbStartL3Command: String
        get() = if (!shizukuBinaryPath.isNullOrBlank()) {
            "adb shell $shizukuBinaryPath"
        } else {
            adbStartL3UniversalCommand
        }

    /**
     * Universal wired ADB command for Shizuku v13.5+ that avoids host-shell `$` expansion on
     * macOS zsh, Linux bash, Windows CMD, and Windows PowerShell 5.1/7, while handling split APKs.
     */
    val adbStartL3UniversalCommand: String
        get() = "adb shell \"$UNIVERSAL_L3_REMOTE_CMD\""

    /**
     * Legacy Shizuku (<= v13.4) wired ADB start script command.
     */
    val adbStartL3LegacyCommand: String
        get() = "adb shell sh /sdcard/Android/data/$SHIZUKU_PKG/start.sh"

    /**
     * Combined one-line wired ADB command to grant L2 (persistent) and start L3 (Shizuku) together.
     * Runs `&&` inside Quest 3's `/system/bin/sh` so it works identically on macOS, Linux, Windows CMD,
     * and Windows PowerShell 5.1 (which does not support host-level `&&`).
     */
    val adbEnableL2AndL3Command: String
        get() {
            val l2Remote = "pm grant $packageName android.permission.WRITE_SECURE_SETTINGS"
            val l3Remote = if (!shizukuBinaryPath.isNullOrBlank()) {
                shizukuBinaryPath
            } else {
                UNIVERSAL_L3_REMOTE_CMD
            }
            return "adb shell \"$l2Remote && $l3Remote\""
        }

    companion object {
        const val SHIZUKU_PKG = "moe.shizuku.privileged.api"
        private const val UNIVERSAL_L3_REMOTE_CMD =
            "pm path $SHIZUKU_PKG | grep base.apk | head -n 1 | sed 's/^package://;s:base.apk:lib/arm64/libshizuku.so:' | sh"
    }
}

/**
 * Monitors L1 (Basic), L2 (WRITE_SECURE_SETTINGS), and L3 (Shizuku) privileges in real time.
 */
class PermissionStateMonitor(private val context: Context) {

    private val _state = MutableStateFlow(computeSnapshot())
    val state: StateFlow<PrivilegeSnapshot> = _state.asStateFlow()

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refresh()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        refresh()
    }

    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == SHIZUKU_REQUEST_CODE) {
                val deniedHint = if (grantResult != PackageManager.PERMISSION_GRANTED) {
                    val permanentlyDenied = try {
                        !Shizuku.shouldShowRequestPermissionRationale()
                    } catch (_: Throwable) {
                        false
                    }
                    if (permanentlyDenied) {
                        "Shizuku 授权已被拒绝且不再询问，请打开 Shizuku 应用，在「已授权应用」中手动允许 QuestBox。"
                    } else {
                        "您拒绝了 Shizuku 授权请求，可再次点击下方按钮重新申请。"
                    }
                } else {
                    null
                }
                _state.value = computeSnapshot(deniedHint = deniedHint)
            }
        }

    private var registered = false

    fun register() {
        if (registered) return
        registered = true
        try {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(permissionResultListener)
        } catch (_: Throwable) {
            // Safe fallback if Shizuku binder cannot be initialized in test/non-standard env
        }
        refresh()
    }

    fun unregister() {
        if (!registered) return
        registered = false
        try {
            Shizuku.removeBinderReceivedListener(binderReceivedListener)
            Shizuku.removeBinderDeadListener(binderDeadListener)
            Shizuku.removeRequestPermissionResultListener(permissionResultListener)
        } catch (_: Throwable) {
            // Ignore cleanup errors
        }
    }

    fun refresh(clearDeniedHint: Boolean = false) {
        _state.update { prev ->
            val currentHint = if (clearDeniedHint) null else prev.l3PermissionDeniedHint
            val next = computeSnapshot(deniedHint = currentHint)
            if (next.l3Ready) next.copy(l3PermissionDeniedHint = null) else next
        }
    }

    fun clearDeniedHint() {
        _state.update { it.copy(l3PermissionDeniedHint = null) }
    }

    /**
     * Launches the installed Shizuku app so the user can start the service or manage permissions.
     */
    fun launchShizukuApp(): String? {
        return try {
            val intent = context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE_NAME)
                ?: return "未找到可启动的 Shizuku 应用入口，请确认已安装 Shizuku。"
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            null
        } catch (t: Throwable) {
            "无法打开 Shizuku 应用：${t.message ?: t::class.java.simpleName}"
        }
    }

    /**
     * Triggers the Shizuku authorization prompt if Shizuku is running and unauthorized.
     * Returns an error message if authorization cannot be requested directly.
     */
    fun requestShizukuPermission(): String? {
        refresh()
        return when (_state.value.l3ShizukuStatus) {
            ShizukuStatus.READY -> null
            ShizukuStatus.NOT_INSTALLED -> "未检测到 Shizuku 应用，请先在头显中安装 Shizuku（moe.shizuku.privileged.api）。"
            ShizukuStatus.NOT_RUNNING -> "Shizuku 服务未启动，请在电脑浏览器打开项目主页（github.com/NakanoScott/QuestBox）复制并执行有线 ADB 启动命令。"
            ShizukuStatus.UNAUTHORIZED -> {
                try {
                    if (Shizuku.isPreV11()) {
                        "Shizuku 版本过旧，请更新到最新版本。"
                    } else if (Shizuku.shouldShowRequestPermissionRationale()) {
                        Shizuku.requestPermission(SHIZUKU_REQUEST_CODE)
                        "请在弹出的 Shizuku 窗口中选择「始终允许」；若未弹出，请打开 Shizuku 应用手动授权。"
                    } else {
                        Shizuku.requestPermission(SHIZUKU_REQUEST_CODE)
                        null
                    }
                } catch (t: Throwable) {
                    "请求 Shizuku 授权失败：${t.message ?: "未知错误"}"
                }
            }
        }
    }

    private fun computeSnapshot(deniedHint: String? = null): PrivilegeSnapshot {
        val hasL2 = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_SECURE_SETTINGS
        ) == PackageManager.PERMISSION_GRANTED

        val shizukuStatus = detectShizukuStatus()
        val shizukuBinaryPath = resolveShizukuBinaryPath()

        return PrivilegeSnapshot(
            l1Ready = true,
            l2WriteSecureSettings = hasL2,
            l3ShizukuStatus = shizukuStatus,
            packageName = context.packageName,
            shizukuBinaryPath = shizukuBinaryPath,
            l3PermissionDeniedHint = if (shizukuStatus == ShizukuStatus.READY) null else deniedHint
        )
    }

    private fun detectShizukuStatus(): ShizukuStatus {
        val isInstalled = isShizukuInstalled()
        val binderAlive = try {
            Shizuku.pingBinder()
        } catch (_: Throwable) {
            false
        }

        if (!binderAlive) {
            return if (isInstalled) ShizukuStatus.NOT_RUNNING else ShizukuStatus.NOT_INSTALLED
        }

        val granted = try {
            !Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (_: Throwable) {
            false
        }

        return if (granted) ShizukuStatus.READY else ShizukuStatus.UNAUTHORIZED
    }

    private fun isShizukuInstalled(): Boolean {
        return try {
            context.packageManager.getPackageInfo(SHIZUKU_PACKAGE_NAME, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        } catch (_: Throwable) {
            false
        }
    }

    private fun resolveShizukuBinaryPath(): String? {
        return try {
            val appInfo = context.packageManager.getApplicationInfo(SHIZUKU_PACKAGE_NAME, 0)
            val libDir = appInfo.nativeLibraryDir ?: return null
            val candidate = File(libDir, "libshizuku.so")
            if (candidate.exists()) candidate.absolutePath else null
        } catch (_: Throwable) {
            null
        }
    }

    companion object {
        const val SHIZUKU_REQUEST_CODE = 3001
        const val SHIZUKU_PACKAGE_NAME = "moe.shizuku.privileged.api"
    }
}

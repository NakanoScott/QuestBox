package com.questbox.app.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import com.questbox.app.domain.AppOpMode
import com.questbox.app.domain.CommandResult
import com.questbox.app.domain.ManagedAppOp
import com.questbox.app.domain.SafetyWhitelist

/**
 * Queries and updates AppOps background/autostart rules via [ShizukuShellExecutor].
 *
 * On Horizon OS / AOSP Android 14, `BOOT_COMPLETED` is not a native AppOps string (passing it to
 * `appops set` fails with `Unknown operation string: BOOT_COMPLETED`). This repository automatically
 * detects that condition and handles [ManagedAppOp.BOOT_COMPLETED] using Android's native
 * `FLAG_STOPPED` (`am force-stop`) + Restricted Standby Bucket (`am set-standby-bucket`) +
 * `RUN_ANY_IN_BACKGROUND` restriction, so apps such as APKPure can be blocked cleanly without errors.
 */
class AppOpsRepository(
    private val context: Context,
    private val shellExecutor: ShizukuShellExecutor
) {

    @Volatile
    private var bootCompletedAppOpSupported: Boolean? = null

    suspend fun queryAppOps(packageName: String): Pair<Map<ManagedAppOp, AppOpMode>, CommandResult> {
        val result = shellExecutor.getAppOps(packageName)
        if (!result.isSuccess) {
            return emptyMap<ManagedAppOp, AppOpMode>() to result
        }
        val parsed = parseAppOpsOutput(result.stdout).toMutableMap()

        // If the OS lacks a native BOOT_COMPLETED AppOp (Horizon OS / AOSP Android 12-14),
        // require RUN_ANY_IN_BACKGROUND restriction alongside FLAG_STOPPED or restricted standby bucket
        // so freshly-installed apps aren't misreported and restoring to default round-trips cleanly.
        if (parsed[ManagedAppOp.BOOT_COMPLETED] == AppOpMode.DEFAULT && bootCompletedAppOpSupported != true) {
            val runAnyRestricted = parsed[ManagedAppOp.RUN_ANY_IN_BACKGROUND]?.isRestricted == true
            if (runAnyRestricted) {
                val isStopped = isPackageStopped(packageName)
                if (isStopped) {
                    parsed[ManagedAppOp.BOOT_COMPLETED] = AppOpMode.IGNORE
                } else {
                    val bucket = readStandbyBucketCode(packageName)
                    if (bucket != null && bucket >= STANDBY_BUCKET_RARE) {
                        parsed[ManagedAppOp.BOOT_COMPLETED] = AppOpMode.IGNORE
                    }
                }
            }
        }

        return parsed to result
    }

    suspend fun setAppOp(
        packageName: String,
        op: ManagedAppOp,
        mode: AppOpMode
    ): CommandResult {
        if (mode == AppOpMode.UNKNOWN) {
            return CommandResult(-1, errorMessage = "无效的 AppOp 模式：UNKNOWN")
        }
        if (SafetyWhitelist.isProtectedPackage(packageName) && mode.isRestricted) {
            return CommandResult(-1, errorMessage = "受保护的系统核心组件，禁止限制后台运行")
        }

        if (op == ManagedAppOp.BOOT_COMPLETED) {
            return setBootAutoStart(packageName, mode)
        }

        return shellExecutor.setAppOp(packageName, op.opName, mode.cliValue)
    }

    private suspend fun setBootAutoStart(packageName: String, mode: AppOpMode): CommandResult {
        // 1. Try native BOOT_COMPLETED AppOp if not already known to be unsupported on this OS
        if (bootCompletedAppOpSupported != false) {
            val nativeRes = shellExecutor.setAppOp(packageName, ManagedAppOp.BOOT_COMPLETED.opName, mode.cliValue)
            if (nativeRes.isSuccess) {
                bootCompletedAppOpSupported = true
                return nativeRes
            }
            if (isUnsupportedOpError(nativeRes)) {
                bootCompletedAppOpSupported = false
            } else {
                return nativeRes
            }
        }

        // 2. Horizon OS / AOSP Android 14 native strategy (no BOOT_COMPLETED AppOp in AOSP):
        //    - Restricting: set RUN_ANY_IN_BACKGROUND=ignore + standby-bucket restricted + force-stop
        //      (In Android, `am force-stop` sets FLAG_STOPPED=true, which excludes the package from
        //      ACTION_BOOT_COMPLETED broadcasts and cancels persisted WorkManager/JobScheduler jobs.)
        //    - Allowing / Default: restore standby-bucket to active + restore RUN_ANY_IN_BACKGROUND
        return if (mode.isRestricted) {
            val runAnyRes = shellExecutor.setAppOp(
                packageName,
                ManagedAppOp.RUN_ANY_IN_BACKGROUND.opName,
                AppOpMode.IGNORE.cliValue
            )
            if (!runAnyRes.isSuccess) {
                return runAnyRes
            }

            // Best-effort standby bucket downgrade (Android may clamp recently-active apps to 20, which is fine)
            shellExecutor.setStandbyBucket(packageName, "restricted")

            val stopRes = shellExecutor.forceStopPackage(packageName)
            if (!stopRes.isSuccess) {
                return stopRes
            }

            CommandResult(
                exitCode = 0,
                stdout = "已禁止「$packageName」开机自启：已强行停止后台进程并标记停用状态（重启后系统不会再派发 BOOT_COMPLETED，同时已限制后台作业）。"
            )
        } else {
            val bucketRes = shellExecutor.setStandbyBucket(packageName, "active")
            if (!bucketRes.isSuccess && bucketRes.userReadableError().contains("Shizuku")) {
                return bucketRes
            }
            val runAnyRes = shellExecutor.setAppOp(
                packageName,
                ManagedAppOp.RUN_ANY_IN_BACKGROUND.opName,
                mode.cliValue
            )
            if (!runAnyRes.isSuccess) {
                return runAnyRes
            }

            CommandResult(
                exitCode = 0,
                stdout = "已恢复「$packageName」开机自启策略为「${mode.displayName}」（若此前已强行停止，下次手动打开该应用后即恢复正常接收开机广播）。"
            )
        }
    }

    suspend fun applyStrictRestrict(packageName: String): CommandResult {
        if (!SafetyWhitelist.isValidPackageName(packageName)) {
            return CommandResult(-1, errorMessage = "包名格式无效：$packageName")
        }
        if (SafetyWhitelist.isProtectedPackage(packageName)) {
            return CommandResult(-1, errorMessage = "受保护的系统核心组件，禁止限制后台运行")
        }

        val failures = mutableListOf<String>()
        val skippedUnsupported = mutableListOf<String>()

        // Apply AppOps restrictions first (excluding BOOT_COMPLETED which also force-stops)
        val appOpsToRestrict = listOf(
            ManagedAppOp.RUN_IN_BACKGROUND,
            ManagedAppOp.RUN_ANY_IN_BACKGROUND,
            ManagedAppOp.START_FOREGROUND,
            ManagedAppOp.WAKE_LOCK
        )
        for (op in appOpsToRestrict) {
            val result = shellExecutor.setAppOp(packageName, op.opName, AppOpMode.IGNORE.cliValue)
            if (!result.isSuccess) {
                val msg = result.userReadableError()
                if (msg.contains("Shizuku")) {
                    return result
                }
                if (op == ManagedAppOp.START_FOREGROUND && isUnsupportedOpError(result)) {
                    skippedUnsupported += op.opName
                    continue
                }
                failures += "${op.opName}: $msg"
            }
        }

        // Finally block boot auto-start (native op or Horizon OS force-stop + restricted bucket)
        val bootRes = setBootAutoStart(packageName, AppOpMode.IGNORE)
        if (!bootRes.isSuccess) {
            val msg = bootRes.userReadableError()
            if (msg.contains("Shizuku")) return bootRes
            failures += "${ManagedAppOp.BOOT_COMPLETED.opName}: $msg"
        }

        return if (failures.isEmpty()) {
            val suffix = if (skippedUnsupported.isNotEmpty()) {
                "（当前系统不支持 ${skippedUnsupported.joinToString(", ")}，已自动跳过）"
            } else {
                ""
            }
            CommandResult(
                exitCode = 0,
                stdout = "已对 $packageName 应用严格后台限制并强停清理后台进程$suffix"
            )
        } else {
            CommandResult(
                exitCode = -1,
                errorMessage = "部分限制项设置失败：\n${failures.joinToString("\n")}"
            )
        }
    }

    suspend fun resetAllAppOpsToDefault(packageName: String): CommandResult {
        if (!SafetyWhitelist.isValidPackageName(packageName)) {
            return CommandResult(-1, errorMessage = "包名格式无效：$packageName")
        }
        if (SafetyWhitelist.isProtectedPackage(packageName)) {
            return CommandResult(-1, errorMessage = "受保护的系统核心组件，禁止修改后台策略")
        }

        val failures = mutableListOf<String>()
        val skippedUnsupported = mutableListOf<String>()
        val appOpsToReset = listOf(
            ManagedAppOp.RUN_IN_BACKGROUND,
            ManagedAppOp.RUN_ANY_IN_BACKGROUND,
            ManagedAppOp.START_FOREGROUND,
            ManagedAppOp.WAKE_LOCK
        )
        for (op in appOpsToReset) {
            val result = shellExecutor.setAppOp(packageName, op.opName, AppOpMode.DEFAULT.cliValue)
            if (!result.isSuccess) {
                val msg = result.userReadableError()
                if (msg.contains("Shizuku")) {
                    return result
                }
                if (op == ManagedAppOp.START_FOREGROUND && isUnsupportedOpError(result)) {
                    skippedUnsupported += op.opName
                    continue
                }
                failures += "${op.opName}: $msg"
            }
        }

        val bootResetRes = setBootAutoStart(packageName, AppOpMode.DEFAULT)
        if (!bootResetRes.isSuccess) {
            val msg = bootResetRes.userReadableError()
            if (msg.contains("Shizuku")) return bootResetRes
            failures += "${ManagedAppOp.BOOT_COMPLETED.opName}: $msg"
        }

        return if (failures.isEmpty()) {
            val suffix = if (skippedUnsupported.isNotEmpty()) {
                "（当前系统不支持 ${skippedUnsupported.joinToString(", ")}，已自动跳过）"
            } else {
                ""
            }
            CommandResult(exitCode = 0, stdout = "已将 $packageName 的后台与自启规则全部恢复默认$suffix")
        } else {
            CommandResult(
                exitCode = -1,
                errorMessage = "部分恢复默认操作失败：\n${failures.joinToString("\n")}"
            )
        }
    }

    private fun isPackageStopped(packageName: String): Boolean {
        return try {
            val pm = context.packageManager
            val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(
                    packageName,
                    PackageManager.ApplicationInfoFlags.of(PackageManager.MATCH_UNINSTALLED_PACKAGES.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, PackageManager.MATCH_UNINSTALLED_PACKAGES)
            }
            (appInfo.flags and ApplicationInfo.FLAG_STOPPED) != 0
        } catch (_: Throwable) {
            false
        }
    }

    private suspend fun readStandbyBucketCode(packageName: String): Int? {
        val res = shellExecutor.getStandbyBucket(packageName)
        if (!res.isSuccess) return null
        return res.stdout.trim().toIntOrNull()
    }

    private fun isUnsupportedOpError(result: CommandResult): Boolean {
        val raw = "${result.stderr} ${result.stdout}".lowercase()
        return raw.contains("unknown operation") ||
            raw.contains("unknown op") ||
            raw.contains("no such operation") ||
            raw.contains("not found") ||
            raw.contains("unsupported")
    }

    companion object {
        private const val STANDBY_BUCKET_RARE = 40

        private val MANAGED_BY_OP_NAME: Map<String, ManagedAppOp> =
            ManagedAppOp.entries.associateBy { it.opName }

        /**
         * Parses `appops get <pkg>` stdout into a complete map covering every [ManagedAppOp].
         * Operations not present in the output (or when output is `No operations.`) default to
         * [AppOpMode.DEFAULT], matching Android's AppOps semantics.
         */
        fun parseAppOpsOutput(stdout: String): Map<ManagedAppOp, AppOpMode> {
            val modes = ManagedAppOp.entries.associateWith { AppOpMode.DEFAULT }.toMutableMap()
            val trimmedAll = stdout.trim()
            if (trimmedAll.isEmpty() || trimmedAll.equals("No operations.", ignoreCase = true)) {
                return modes
            }

            for (rawLine in trimmedAll.lineSequence()) {
                var line = rawLine.trim()
                if (line.isEmpty()) continue

                // Some Android builds prefix UID-level overrides with "Uid mode: "
                if (line.startsWith("Uid mode:", ignoreCase = true)) {
                    line = line.substringAfter(':').trim()
                    if (line.isEmpty()) continue
                }

                val colonIndex = line.indexOf(':')
                if (colonIndex <= 0) continue

                val opToken = line.substring(0, colonIndex).trim().uppercase()
                val managedOp = MANAGED_BY_OP_NAME[opToken] ?: continue

                val valuePart = line.substring(colonIndex + 1).trim()
                val modeToken = valuePart.substringBefore(';').trim()
                val parsed = AppOpMode.fromRaw(modeToken)
                if (parsed != AppOpMode.UNKNOWN) {
                    modes[managedOp] = parsed
                }
            }

            return modes
        }
    }
}

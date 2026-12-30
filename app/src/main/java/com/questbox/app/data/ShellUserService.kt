package com.questbox.app.data

import android.annotation.SuppressLint
import android.content.Context
import android.os.Bundle
import android.os.IBinder
import androidx.annotation.Keep
import com.questbox.app.IShellService
import com.questbox.app.domain.NetworkSettingsState
import com.questbox.app.domain.OtaUpdateBlockStatus
import com.questbox.app.domain.SafetyWhitelist
import com.questbox.app.domain.SavedWifiNetworkInfo
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.system.exitProcess

/**
 * Shizuku UserService executed in the privileged shell (UID 2000) process.
 *
 * Security notes:
 * - Commands are executed via [ProcessBuilder] using a direct argv array (NEVER `sh -c`),
 *   preventing shell metacharacter interpretation or command injection.
 * - Stdout and stderr are drained concurrently on separate threads to prevent pipe buffer deadlocks.
 * - Output is bounded to stay safely within Android's Binder transaction size limit.
 */
@Keep
class ShellUserService : IShellService.Stub {

    @Keep
    constructor() : super()

    @Keep
    constructor(@Suppress("UNUSED_PARAMETER") context: Context) : super()

    override fun destroy() {
        exitProcess(0)
    }

    override fun exec(command: Array<String>?): Bundle {
        if (command.isNullOrEmpty()) {
            return buildResultBundle(
                exitCode = -1,
                stdout = "",
                stderr = "Command argv array is empty"
            )
        }

        val validationError = validateCommandAllowlist(command)
        if (validationError != null) {
            return buildResultBundle(
                exitCode = -1,
                stdout = "",
                stderr = validationError
            )
        }

        return runProcess(command)
    }

    override fun inspectSavedWifiNetworks(): Bundle {
        return try {
            val networks = readSavedWifiNetworksFromDumpsys()
            buildWifiBundle(
                exitCode = 0,
                stdout = "共检测到 ${networks.size} 个已保存 WLAN，其中 ${networks.count { it.needsAutoConnectRepair }} 个无法自动连接",
                stderr = "",
                networks = networks
            )
        } catch (t: Throwable) {
            buildResultBundle(
                exitCode = -1,
                stdout = "",
                stderr = "读取已保存 WLAN 状态失败：${t.message ?: t::class.java.simpleName}"
            )
        }
    }

    @SuppressLint("PrivateApi")
    override fun repairWifiAutoConnect(networkIds: IntArray?): Bundle {
        return try {
            val beforeNetworks = readSavedWifiNetworksFromDumpsys()
            val targetIds = if (networkIds != null && networkIds.isNotEmpty()) {
                networkIds.distinct()
            } else {
                beforeNetworks.filter { it.needsAutoConnectRepair }.map { it.networkId }
            }

            if (targetIds.isEmpty()) {
                return buildWifiBundle(
                    exitCode = 0,
                    stdout = "所有已保存 WLAN 均已处于可自动连接状态，无需修复。",
                    stderr = "",
                    networks = beforeNetworks
                )
            }

            val serviceManagerClass = Class.forName("android.os.ServiceManager")
            val getServiceMethod = serviceManagerClass.getMethod("getService", String::class.java)
            val wifiBinder = getServiceMethod.invoke(null, "wifi") as? IBinder
                ?: return buildResultBundle(
                    exitCode = -1,
                    stdout = "",
                    stderr = "无法获取系统 Wi-Fi Binder 服务（ServiceManager.getService(\"wifi\") 返回空）。"
                )

            val stubClass = Class.forName("android.net.wifi.IWifiManager\$Stub")
            val asInterfaceMethod = stubClass.getMethod("asInterface", IBinder::class.java)
            val wifiManager = asInterfaceMethod.invoke(null, wifiBinder)
                ?: return buildResultBundle(
                    exitCode = -1,
                    stdout = "",
                    stderr = "无法绑定 android.net.wifi.IWifiManager 接口。"
                )

            val wifiManagerClass = wifiManager.javaClass
            val enableNetwork3 = findMethodOrNull(
                wifiManagerClass,
                "enableNetwork",
                Int::class.javaPrimitiveType!!,
                Boolean::class.javaPrimitiveType!!,
                String::class.java
            )
            val enableNetwork2 = findMethodOrNull(
                wifiManagerClass,
                "enableNetwork",
                Int::class.javaPrimitiveType!!,
                Boolean::class.javaPrimitiveType!!
            )
            val allowAutojoinMethod = findMethodOrNull(
                wifiManagerClass,
                "allowAutojoin",
                Int::class.javaPrimitiveType!!,
                Boolean::class.javaPrimitiveType!!
            )
            val allowAutojoinGlobalMethod = findMethodOrNull(
                wifiManagerClass,
                "allowAutojoinGlobal",
                Boolean::class.javaPrimitiveType!!,
                String::class.java,
                Bundle::class.java
            )

            if (enableNetwork3 == null && enableNetwork2 == null && allowAutojoinMethod == null) {
                return buildResultBundle(
                    exitCode = -1,
                    stdout = "",
                    stderr = "当前 Horizon OS 的 IWifiManager 不支持 enableNetwork / allowAutojoin 调用。"
                )
            }

            // Ensure global auto-join is enabled
            runCatching {
                allowAutojoinGlobalMethod?.invoke(wifiManager, true, SHELL_PACKAGE_NAME, Bundle())
            }

            val failures = mutableListOf<String>()
            var attemptedCount = 0
            for (netId in targetIds) {
                attemptedCount++
                var enabledOk = false
                try {
                    enabledOk = when {
                        enableNetwork3 != null -> (enableNetwork3.invoke(wifiManager, netId, false, SHELL_PACKAGE_NAME) as? Boolean) ?: false
                        enableNetwork2 != null -> (enableNetwork2.invoke(wifiManager, netId, false) as? Boolean) ?: false
                        else -> false
                    }
                } catch (t: Throwable) {
                    val cause = t.cause ?: t
                    failures += "ID=$netId enableNetwork 失败(${cause.message ?: cause::class.java.simpleName})"
                }

                try {
                    allowAutojoinMethod?.invoke(wifiManager, netId, true)
                } catch (t: Throwable) {
                    val cause = t.cause ?: t
                    if (!enabledOk) {
                        failures += "ID=$netId allowAutojoin 失败(${cause.message ?: cause::class.java.simpleName})"
                    }
                }
            }

            // Read back state from dumpsys wifi to verify repair took effect
            val afterNetworks = readSavedWifiNetworksFromDumpsys()
            val afterById = afterNetworks.associateBy { it.networkId }
            val repairedCount = targetIds.count { id ->
                val after = afterById[id]
                after != null && !after.needsAutoConnectRepair
            }
            val remainingBroken = targetIds.count { id ->
                val after = afterById[id]
                after == null || after.needsAutoConnectRepair
            }

            if (repairedCount > 0 && remainingBroken == 0) {
                buildWifiBundle(
                    exitCode = 0,
                    stdout = "已成功修复 $repairedCount 个 WLAN 的“无法自动连接”禁用标记（已恢复 NETWORK_SELECTION_ENABLED 与自动加入）。",
                    stderr = "",
                    networks = afterNetworks
                )
            } else if (repairedCount > 0) {
                buildWifiBundle(
                    exitCode = 0,
                    stdout = "已修复 $repairedCount / $attemptedCount 个 WLAN，仍有 $remainingBroken 个未恢复（${failures.joinToString("; ")}）。",
                    stderr = "",
                    networks = afterNetworks
                )
            } else {
                buildWifiBundle(
                    exitCode = -1,
                    stdout = "",
                    stderr = if (failures.isNotEmpty()) {
                        "修复 WLAN 自动连接失败：${failures.joinToString("; ")}"
                    } else {
                        "已调用系统 Wi-Fi 接口但回读仍显示无法自动连接，请尝试在系统设置中重新开关 Wi-Fi。"
                    },
                    networks = afterNetworks
                )
            }
        } catch (t: Throwable) {
            val cause = t.cause ?: t
            buildResultBundle(
                exitCode = -1,
                stdout = "",
                stderr = "修复 WLAN 自动连接异常：${cause.message ?: cause::class.java.simpleName}"
            )
        }
    }

    override fun inspectOtaUpdateBlockStatus(): Bundle {
        return try {
            val status = readOtaUpdateBlockStatus()
            buildOtaStatusBundle(
                exitCode = 0,
                stdout = if (status.isFullyBlocked) {
                    "Quest 3 自动更新已全面拦截（内核 eBPF 防火墙 + 后台/白名单/全局开关均已生效）"
                } else if (status.isPartiallyBlocked) {
                    "Quest 3 自动更新处于部分拦截状态（持久策略已生效，如需内核级断网请重新应用一键拦截）"
                } else {
                    "Quest 3 自动更新当前处于默认放行状态"
                },
                stderr = "",
                status = status
            )
        } catch (t: Throwable) {
            val cause = t.cause ?: t
            buildResultBundle(
                exitCode = -1,
                stdout = "",
                stderr = "读取自动更新拦截状态失败：${cause.message ?: cause::class.java.simpleName}"
            )
        }
    }

    override fun setOtaUpdateBlocked(block: Boolean): Bundle {
        return try {
            val uid = resolvePackageUid(OCULUS_UPDATER_PKG)
            if (uid <= 0) {
                return buildResultBundle(
                    exitCode = -1,
                    stdout = "",
                    stderr = "未在系统中找到 $OCULUS_UPDATER_PKG 的 UID，无法执行自动更新拦截。"
                )
            }

            val errors = mutableListOf<String>()

            // Layer 1: Kernel eBPF per-UID firewall via IConnectivityManager (requires NETWORK_SETTINGS, granted to UID 2000)
            val fwError = applyOtaEbpfFirewallRule(uid = uid, deny = block)
            if (fwError != null) {
                errors += "eBPF 内核防火墙：$fwError"
            }

            // Layer 2: NetworkPolicyManager background data blacklist (persists in netpolicy.xml)
            val npCmd = if (block) {
                arrayOf("cmd", "netpolicy", "add", "restrict-background-blacklist", uid.toString())
            } else {
                arrayOf("cmd", "netpolicy", "remove", "restrict-background-blacklist", uid.toString())
            }
            val npRes = runProcess(npCmd)
            if (npRes.getInt(KEY_EXIT_CODE, -1) != 0) {
                errors += "NetPolicy 黑名单：${npRes.getString(KEY_STDERR, "").ifBlank { "退出码 ${npRes.getInt(KEY_EXIT_CODE)}" }}"
            }

            // Layer 3: Remove/restore com.oculus.updater from system Doze/PowerSave whitelist
            val wlArg = if (block) "-$OCULUS_UPDATER_PKG" else "+$OCULUS_UPDATER_PKG"
            val wlRes = runProcess(arrayOf("cmd", "deviceidle", "sys-whitelist", wlArg))
            if (wlRes.getInt(KEY_EXIT_CODE, -1) != 0) {
                errors += "系统白名单：${wlRes.getString(KEY_STDERR, "").ifBlank { "退出码 ${wlRes.getInt(KEY_EXIT_CODE)}" }}"
            }

            // Layer 4: AppOps background/foreground-service/wake-lock restriction (persists across reboot)
            val opMode = if (block) "ignore" else "default"
            for (op in OTA_RESTRICTED_APPOPS) {
                val opRes = runProcess(arrayOf("appops", "set", OCULUS_UPDATER_PKG, op, opMode))
                if (opRes.getInt(KEY_EXIT_CODE, -1) != 0) {
                    errors += "AppOps($op)：${opRes.getString(KEY_STDERR, "").ifBlank { "退出码 ${opRes.getInt(KEY_EXIT_CODE)}" }}"
                }
            }

            // Layer 5: Standby bucket + force-stop when blocking
            val bucket = if (block) "restricted" else "active"
            val bucketRes = runProcess(arrayOf("am", "set-standby-bucket", "--user", "0", OCULUS_UPDATER_PKG, bucket))
            if (bucketRes.getInt(KEY_EXIT_CODE, -1) != 0) {
                errors += "休眠桶策略：${bucketRes.getString(KEY_STDERR, "").ifBlank { "退出码 ${bucketRes.getInt(KEY_EXIT_CODE)}" }}"
            }
            if (block) {
                val stopRes = runProcess(arrayOf("am", "force-stop", OCULUS_UPDATER_PKG))
                if (stopRes.getInt(KEY_EXIT_CODE, -1) != 0) {
                    errors += "强停进程：${stopRes.getString(KEY_STDERR, "").ifBlank { "退出码 ${stopRes.getInt(KEY_EXIT_CODE)}" }}"
                }
            }

            // Layer 6: Android Global OTA auto-update toggle (persists across reboot)
            val globalRes = if (block) {
                runProcess(arrayOf("settings", "put", "global", NetworkSettingsState.KEY_OTA_DISABLE_AUTO_UPDATE, "1"))
            } else {
                runProcess(arrayOf("settings", "delete", "global", NetworkSettingsState.KEY_OTA_DISABLE_AUTO_UPDATE))
            }
            if (globalRes.getInt(KEY_EXIT_CODE, -1) != 0) {
                errors += "全局 OTA 开关：${globalRes.getString(KEY_STDERR, "").ifBlank { "退出码 ${globalRes.getInt(KEY_EXIT_CODE)}" }}"
            }

            val verified = readOtaUpdateBlockStatus()
            val targetReached = if (block) {
                verified.isFullyBlocked
            } else {
                !verified.ebpfFirewallBlocked &&
                    !verified.anyAppOpsRestricted &&
                    !verified.deviceIdleRemoved &&
                    !verified.netPolicyBlacklisted &&
                    !verified.globalOtaFlagDisabled
            }

            if (errors.isEmpty() && targetReached) {
                val msg = if (block) {
                    "已一键彻底拦截 Quest 3 自动更新：内核 eBPF 防火墙已阻断 OSUpdater (UID $uid) 全部联网，同时已移除系统白名单、限制后台与休眠唤醒、关闭全局 OTA 并清理更新进程（不影响商店、游戏与 Clash）。"
                } else {
                    "已一键还原设置并开启 Quest 3 系统自动更新至官方默认状态（已解除 eBPF 断网规则并还原系统省电白名单、后台策略、休眠桶与全局 OTA 开关）。"
                }
                buildOtaStatusBundle(exitCode = 0, stdout = msg, stderr = "", status = verified)
            } else if (errors.isEmpty()) {
                val msg = if (block) {
                    "已下发自动更新拦截规则（部分持久层已生效；若重启后 eBPF 规则重置可再次点击开启）。"
                } else {
                    "已下发一键还原命令，请核对上方 6 层实时状态。"
                }
                buildOtaStatusBundle(exitCode = 0, stdout = msg, stderr = "", status = verified)
            } else {
                buildOtaStatusBundle(
                    exitCode = -1,
                    stdout = "",
                    stderr = "部分操作未成功：${errors.joinToString("；")}",
                    status = verified
                )
            }
        } catch (t: Throwable) {
            val cause = t.cause ?: t
            buildResultBundle(
                exitCode = -1,
                stdout = "",
                stderr = "切换 Quest 3 自动更新拦截异常：${cause.message ?: cause::class.java.simpleName}"
            )
        }
    }

    @SuppressLint("PrivateApi")
    private fun readOtaUpdateBlockStatus(): OtaUpdateBlockStatus {
        val uid = resolvePackageUid(OCULUS_UPDATER_PKG)
        val ebpfBlocked = if (uid > 0) queryOtaEbpfFirewallBlocked(uid) else false

        val appOpsRes = runProcess(arrayOf("appops", "get", OCULUS_UPDATER_PKG))
        val appOpsOut = appOpsRes.getString(KEY_STDOUT, "").orEmpty()
        val parsedOps = AppOpsRepository.parseAppOpsOutput(appOpsOut)
        val managedOtaOpModes = listOf(
            parsedOps[com.questbox.app.domain.ManagedAppOp.RUN_IN_BACKGROUND],
            parsedOps[com.questbox.app.domain.ManagedAppOp.RUN_ANY_IN_BACKGROUND],
            parsedOps[com.questbox.app.domain.ManagedAppOp.START_FOREGROUND],
            parsedOps[com.questbox.app.domain.ManagedAppOp.WAKE_LOCK]
        )
        val appOpsRestricted = managedOtaOpModes.all { it?.isRestricted == true }
        val anyAppOpsRestricted = managedOtaOpModes.any { it?.isRestricted == true }

        val wlRes = runProcess(arrayOf("dumpsys", "deviceidle", "whitelist"))
        val wlOut = wlRes.getString(KEY_STDOUT, "").orEmpty()
        val stillInSysWhitelist = wlOut.lineSequence().any { line ->
            line.startsWith("system,$OCULUS_UPDATER_PKG,")
        }
        val deviceIdleRemoved = !stillInSysWhitelist

        val npRes = runProcess(arrayOf("cmd", "netpolicy", "list", "restrict-background-blacklist"))
        val npOut = npRes.getString(KEY_STDOUT, "").orEmpty()
        val netPolicyBlacklisted = uid > 0 && Regex("""\b$uid\b""").containsMatchIn(npOut)

        val globalRes = runProcess(arrayOf("settings", "get", "global", NetworkSettingsState.KEY_OTA_DISABLE_AUTO_UPDATE))
        val globalVal = globalRes.getString(KEY_STDOUT, "").orEmpty().trim()
        val globalOtaFlagDisabled = globalVal == "1"

        val pidRes = runProcess(arrayOf("pidof", OCULUS_UPDATER_PKG))
        val updaterRunning = pidRes.getInt(KEY_EXIT_CODE, -1) == 0 &&
            pidRes.getString(KEY_STDOUT, "").orEmpty().trim().isNotEmpty()

        return OtaUpdateBlockStatus(
            updaterUid = uid,
            ebpfFirewallBlocked = ebpfBlocked,
            appOpsRestricted = appOpsRestricted,
            anyAppOpsRestricted = anyAppOpsRestricted,
            deviceIdleRemoved = deviceIdleRemoved,
            netPolicyBlacklisted = netPolicyBlacklisted,
            globalOtaFlagDisabled = globalOtaFlagDisabled,
            updaterRunning = updaterRunning,
            loaded = true
        )
    }

    private fun resolvePackageUid(packageName: String): Int {
        val res = runProcess(arrayOf("pm", "list", "packages", "-U", packageName))
        val out = res.getString(KEY_STDOUT, "").orEmpty()
        return parsePackageUidFromPmList(out, packageName)
    }

    @SuppressLint("PrivateApi")
    private fun getConnectivityManagerInterface(): Any? {
        val serviceManagerClass = Class.forName("android.os.ServiceManager")
        val getServiceMethod = serviceManagerClass.getMethod("getService", String::class.java)
        val binder = getServiceMethod.invoke(null, "connectivity") as? IBinder ?: return null
        val stubClass = Class.forName("android.net.IConnectivityManager\$Stub")
        val asInterfaceMethod = stubClass.getMethod("asInterface", IBinder::class.java)
        return asInterfaceMethod.invoke(null, binder)
    }

    private fun resolveFirewallConstants(): Triple<Int, Int, Int> {
        val cmClass = android.net.ConnectivityManager::class.java
        val chain = runCatching { cmClass.getField("FIREWALL_CHAIN_OEM_DENY_3").getInt(null) }
            .getOrElse {
                runCatching { cmClass.getField("FIREWALL_CHAIN_OEM_DENY_1").getInt(null) }.getOrDefault(7)
            }
        val ruleDeny = runCatching { cmClass.getField("FIREWALL_RULE_DENY").getInt(null) }.getOrDefault(2)
        val ruleDefault = runCatching { cmClass.getField("FIREWALL_RULE_DEFAULT").getInt(null) }.getOrDefault(0)
        return Triple(chain, ruleDeny, ruleDefault)
    }

    @SuppressLint("PrivateApi")
    private fun queryOtaEbpfFirewallBlocked(uid: Int): Boolean {
        return try {
            val cm = getConnectivityManagerInterface() ?: return false
            val (chain, ruleDeny, _) = resolveFirewallConstants()
            val getChainEnabled = findMethodOrNull(cm.javaClass, "getFirewallChainEnabled", Int::class.javaPrimitiveType!!)
            val getUidRule = findMethodOrNull(
                cm.javaClass,
                "getUidFirewallRule",
                Int::class.javaPrimitiveType!!,
                Int::class.javaPrimitiveType!!
            )
            if (getChainEnabled == null || getUidRule == null) return false
            val enabled = (getChainEnabled.invoke(cm, chain) as? Boolean) ?: false
            val rule = (getUidRule.invoke(cm, chain, uid) as? Int) ?: 0
            enabled && rule == ruleDeny
        } catch (_: Throwable) {
            false
        }
    }

    @SuppressLint("PrivateApi")
    private fun applyOtaEbpfFirewallRule(uid: Int, deny: Boolean): String? {
        return try {
            val cm = getConnectivityManagerInterface()
                ?: return "无法获取系统 connectivity Binder 服务"
            val (chain, ruleDeny, ruleDefault) = resolveFirewallConstants()
            val setChainEnabled = findMethodOrNull(
                cm.javaClass,
                "setFirewallChainEnabled",
                Int::class.javaPrimitiveType!!,
                Boolean::class.javaPrimitiveType!!
            )
            val setUidRule = findMethodOrNull(
                cm.javaClass,
                "setUidFirewallRule",
                Int::class.javaPrimitiveType!!,
                Int::class.javaPrimitiveType!!,
                Int::class.javaPrimitiveType!!
            )
            if (setChainEnabled == null || setUidRule == null) {
                return "当前系统 IConnectivityManager 不支持 eBPF 防火墙链接口"
            }

            if (deny) {
                setUidRule.invoke(cm, chain, uid, ruleDeny)
                setChainEnabled.invoke(cm, chain, true)
            } else {
                // Only clear this UID's rule so we never disturb any other OEM-managed UIDs on the shared chain
                setUidRule.invoke(cm, chain, uid, ruleDefault)
            }
            null
        } catch (t: Throwable) {
            val cause = t.cause ?: t
            cause.message ?: cause::class.java.simpleName
        }
    }

    private fun buildOtaStatusBundle(
        exitCode: Int,
        stdout: String,
        stderr: String,
        status: OtaUpdateBlockStatus
    ): Bundle {
        return buildResultBundle(exitCode, stdout, stderr).apply {
            putInt(KEY_OTA_UID, status.updaterUid)
            putBoolean(KEY_OTA_EBPF, status.ebpfFirewallBlocked)
            putBoolean(KEY_OTA_APPOPS, status.appOpsRestricted)
            putBoolean(KEY_OTA_APPOPS_ANY, status.anyAppOpsRestricted)
            putBoolean(KEY_OTA_DEVICEIDLE, status.deviceIdleRemoved)
            putBoolean(KEY_OTA_NETPOLICY, status.netPolicyBlacklisted)
            putBoolean(KEY_OTA_GLOBAL_FLAG, status.globalOtaFlagDisabled)
            putBoolean(KEY_OTA_RUNNING, status.updaterRunning)
        }
    }

    private fun readSavedWifiNetworksFromDumpsys(): List<SavedWifiNetworkInfo> {
        var process: Process? = null
        try {
            val started = ProcessBuilder("dumpsys", "wifi")
                .redirectErrorStream(false)
                .start()
            process = started

            val stderrRef = AtomicReference("")
            val stderrThread = Thread({
                stderrRef.set(readBounded(started.errorStream))
            }, "questbox-wifi-stderr").apply {
                isDaemon = true
                start()
            }

            val relevantLinesRef = AtomicReference<List<String>>(emptyList())
            val stdoutThread = Thread({
                val collected = ArrayList<String>(512)
                try {
                    BufferedReader(InputStreamReader(started.inputStream, StandardCharsets.UTF_8)).use { reader ->
                        var inNetworkBlock = false
                        var reachedDuplicateSection = false
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (reachedDuplicateSection) continue

                            val trimmed = line.trim()
                            if (trimmed.startsWith("mPerId=") || trimmed.startsWith("mPerIDForCurrentUser=")) {
                                reachedDuplicateSection = true
                                continue
                            }

                            if (WIFI_NETWORK_HEADER_REGEX.containsMatchIn(trimmed)) {
                                inNetworkBlock = true
                                collected += trimmed
                                continue
                            }

                            if (inNetworkBlock) {
                                if (trimmed.isEmpty() || (!line.startsWith(" ") && !line.startsWith("\t") && !trimmed.startsWith("NETWORK_SELECTION"))) {
                                    inNetworkBlock = false
                                } else if (
                                    trimmed.contains("NetworkSelectionStatus") ||
                                    trimmed.contains("mNetworkSelectionDisableReason") ||
                                    trimmed.contains("allowAutojoin=") ||
                                    trimmed.contains("validatedInternetAccess")
                                ) {
                                    collected += trimmed
                                }
                            }
                        }
                    }
                } catch (_: Throwable) {
                    // Stream forcibly closed on timeout
                }
                relevantLinesRef.set(collected)
            }, "questbox-wifi-stdout").apply {
                isDaemon = true
                start()
            }

            val finished = started.waitFor(COMMAND_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            if (!finished) {
                started.destroyForcibly()
            }
            stdoutThread.join(STREAM_JOIN_TIMEOUT_MS)
            stderrThread.join(STREAM_JOIN_TIMEOUT_MS)

            if (!finished) {
                throw IllegalStateException("读取 dumpsys wifi 超时（超过 ${COMMAND_TIMEOUT_SECONDS} 秒）")
            }

            return parseSavedWifiNetworks(relevantLinesRef.get())
        } finally {
            process?.destroyForcibly()
        }
    }

    private fun runProcess(command: Array<String>): Bundle {
        var process: Process? = null
        return try {
            val started = ProcessBuilder(*command)
                .redirectErrorStream(false)
                .start()
            process = started

            val stdoutRef = AtomicReference("")
            val stderrRef = AtomicReference("")

            val stdoutThread = Thread({
                stdoutRef.set(readBounded(started.inputStream))
            }, "questbox-stdout").apply {
                isDaemon = true
                start()
            }

            val stderrThread = Thread({
                stderrRef.set(readBounded(started.errorStream))
            }, "questbox-stderr").apply {
                isDaemon = true
                start()
            }

            val finished = started.waitFor(COMMAND_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            if (!finished) {
                started.destroyForcibly()
                stdoutThread.join(STREAM_JOIN_TIMEOUT_MS)
                stderrThread.join(STREAM_JOIN_TIMEOUT_MS)
                return buildResultBundle(
                    exitCode = -1,
                    stdout = stdoutRef.get(),
                    stderr = "Command timed out after ${COMMAND_TIMEOUT_SECONDS}s"
                )
            }

            stdoutThread.join(STREAM_JOIN_TIMEOUT_MS)
            stderrThread.join(STREAM_JOIN_TIMEOUT_MS)

            buildResultBundle(
                exitCode = started.exitValue(),
                stdout = stdoutRef.get(),
                stderr = stderrRef.get()
            )
        } catch (t: Throwable) {
            process?.destroyForcibly()
            buildResultBundle(
                exitCode = -1,
                stdout = "",
                stderr = t.message ?: t::class.java.simpleName
            )
        }
    }

    private fun readBounded(stream: InputStream): String {
        val sb = StringBuilder()
        var truncated = false
        try {
            InputStreamReader(stream, StandardCharsets.UTF_8).use { reader ->
                val buffer = CharArray(4096)
                while (true) {
                    val count = reader.read(buffer)
                    if (count == -1) break
                    val remaining = MAX_OUTPUT_CHARS - sb.length
                    if (remaining > 0) {
                        val toAppend = minOf(count, remaining)
                        sb.append(buffer, 0, toAppend)
                        if (toAppend < count) {
                            truncated = true
                        }
                    } else {
                        truncated = true
                    }
                }
            }
        } catch (_: Throwable) {
            // Stream closed forcibly (e.g., on timeout)
        }
        if (truncated) {
            sb.append("\n...[output truncated]")
        }
        return sb.toString()
    }

    private fun buildResultBundle(exitCode: Int, stdout: String, stderr: String): Bundle {
        return Bundle().apply {
            putInt(KEY_EXIT_CODE, exitCode)
            putString(KEY_STDOUT, stdout)
            putString(KEY_STDERR, stderr)
        }
    }

    private fun buildWifiBundle(
        exitCode: Int,
        stdout: String,
        stderr: String,
        networks: List<SavedWifiNetworkInfo>
    ): Bundle {
        return buildResultBundle(exitCode, stdout, stderr).apply {
            putIntArray(KEY_WIFI_IDS, networks.map { it.networkId }.toIntArray())
            putStringArray(KEY_WIFI_SSIDS, networks.map { it.ssid }.toTypedArray())
            putBooleanArray(KEY_WIFI_CONNECTED, networks.map { it.currentlyConnected }.toBooleanArray())
            putBooleanArray(KEY_WIFI_AUTOJOIN, networks.map { it.allowAutojoin }.toBooleanArray())
            putBooleanArray(KEY_WIFI_DISABLED, networks.map { it.selectionDisabled }.toBooleanArray())
            putStringArray(KEY_WIFI_REASONS, networks.map { it.disableReason.orEmpty() }.toTypedArray())
            putBooleanArray(KEY_WIFI_VALIDATED, networks.map { it.validatedInternetAccess }.toBooleanArray())
        }
    }

    private fun findMethodOrNull(cls: Class<*>, name: String, vararg params: Class<*>): java.lang.reflect.Method? {
        return try {
            cls.getMethod(name, *params)
        } catch (_: NoSuchMethodException) {
            null
        }
    }

    companion object {
        const val KEY_EXIT_CODE = "exit_code"
        const val KEY_STDOUT = "stdout"
        const val KEY_STDERR = "stderr"

        const val KEY_WIFI_IDS = "wifi_ids"
        const val KEY_WIFI_SSIDS = "wifi_ssids"
        const val KEY_WIFI_CONNECTED = "wifi_connected"
        const val KEY_WIFI_AUTOJOIN = "wifi_autojoin"
        const val KEY_WIFI_DISABLED = "wifi_disabled"
        const val KEY_WIFI_REASONS = "wifi_reasons"
        const val KEY_WIFI_VALIDATED = "wifi_validated"

        const val KEY_OTA_UID = "ota_uid"
        const val KEY_OTA_EBPF = "ota_ebpf"
        const val KEY_OTA_APPOPS = "ota_appops"
        const val KEY_OTA_APPOPS_ANY = "ota_appops_any"
        const val KEY_OTA_DEVICEIDLE = "ota_deviceidle"
        const val KEY_OTA_NETPOLICY = "ota_netpolicy"
        const val KEY_OTA_GLOBAL_FLAG = "ota_global_flag"
        const val KEY_OTA_RUNNING = "ota_running"

        private const val OCULUS_UPDATER_PKG = "com.oculus.updater"
        private val OTA_RESTRICTED_APPOPS = listOf(
            "RUN_IN_BACKGROUND",
            "RUN_ANY_IN_BACKGROUND",
            "START_FOREGROUND",
            "WAKE_LOCK"
        )

        private const val SHELL_PACKAGE_NAME = "com.android.shell"
        private const val COMMAND_TIMEOUT_SECONDS = 20L
        private const val STREAM_JOIN_TIMEOUT_MS = 2_000L
        private const val MAX_OUTPUT_CHARS = 256 * 1024

        private val WIFI_NETWORK_HEADER_REGEX =
            Regex("""^(?:[*-]\s+(?:DSBLE\s+)?)?ID:\s+(\d+)\s+SSID:\s+"([^"]*)"(.*)$""")

        /**
         * Parses filtered `dumpsys wifi` saved network lines into structured [SavedWifiNetworkInfo] entries.
         */
        internal fun parseSavedWifiNetworks(lines: List<String>): List<SavedWifiNetworkInfo> {
            val resultById = LinkedHashMap<Int, SavedWifiNetworkInfo>()

            var currentId: Int? = null
            var currentSsid = ""
            var currentConnected = false
            var currentAllowAutojoin = true
            var currentDisabled = false
            var currentDisableReason: String? = null
            var currentValidated = false

            fun flushCurrent() {
                val id = currentId ?: return
                if (id !in resultById) {
                    resultById[id] = SavedWifiNetworkInfo(
                        networkId = id,
                        ssid = currentSsid,
                        currentlyConnected = currentConnected,
                        allowAutojoin = currentAllowAutojoin,
                        selectionDisabled = currentDisabled,
                        disableReason = currentDisableReason,
                        validatedInternetAccess = currentValidated
                    )
                }
                currentId = null
            }

            for (rawLine in lines) {
                val trimmed = rawLine.trim()
                val headerMatch = WIFI_NETWORK_HEADER_REGEX.find(trimmed)
                if (headerMatch != null) {
                    flushCurrent()
                    currentId = headerMatch.groupValues[1].toIntOrNull()
                    currentSsid = headerMatch.groupValues[2]
                    val rest = headerMatch.groupValues[3]
                    currentConnected = rest.contains("Currently Connected: true", ignoreCase = true)
                    currentAllowAutojoin = true
                    currentDisabled = trimmed.startsWith("- DSBLE")
                    currentDisableReason = null
                    currentValidated = false
                    continue
                }

                if (currentId == null) continue

                if (trimmed.startsWith("NetworkSelectionStatus")) {
                    val statusToken = trimmed.substringAfter("NetworkSelectionStatus").trim()
                    if (statusToken.contains("DISABLED", ignoreCase = true)) {
                        currentDisabled = true
                    } else if (statusToken.contains("ENABLED", ignoreCase = true)) {
                        currentDisabled = false
                    }
                } else if (trimmed.startsWith("mNetworkSelectionDisableReason")) {
                    val reason = trimmed.substringAfter("mNetworkSelectionDisableReason")
                        .trimStart(' ', '=', ':')
                        .trim()
                    if (reason.isNotBlank() && !reason.equals("NETWORK_SELECTION_ENABLE", ignoreCase = true)) {
                        currentDisableReason = reason
                    }
                }

                if (trimmed.contains("allowAutojoin=false")) {
                    currentAllowAutojoin = false
                } else if (trimmed.contains("allowAutojoin=true")) {
                    currentAllowAutojoin = true
                }

                if (trimmed.contains("validatedInternetAccess")) {
                    currentValidated = true
                }
            }

            flushCurrent()
            return resultById.values.sortedWith(
                compareByDescending<SavedWifiNetworkInfo> { it.needsAutoConnectRepair }
                    .thenByDescending { it.currentlyConnected }
                    .thenBy { it.networkId }
            )
        }

        /**
         * Defense-in-depth command allowlist enforced inside the privileged UID 2000 UserService.
         * Returns null if allowed, or an error string if rejected.
         */
        internal fun validateCommandAllowlist(command: Array<String>): String? {
            if (command.isEmpty()) return "Command argv array is empty"
            return when (command[0]) {
                "settings" -> when {
                    command.size == 4 && command[1] == "delete" && command[2] == "global" -> {
                        if (SafetyWhitelist.isValidSettingsKey(command[3])) null
                        else "Rejected settings key: ${command[3]}"
                    }
                    command.size == 5 && command[1] == "put" && command[2] == "global" -> {
                        val key = command[3]
                        val value = command[4]
                        if (!SafetyWhitelist.isValidSettingsKey(key)) {
                            "Rejected settings key: $key"
                        } else if (!isValidSettingValue(key, value)) {
                            "Rejected settings value for $key"
                        } else {
                            null
                        }
                    }
                    else -> "Rejected settings subcommand"
                }

                "pm" -> when {
                    command.size == 5 && command[1] == "uninstall" && command[2] == "--user" && command[3] == "0" -> {
                        val pkg = command[4]
                        when {
                            !SafetyWhitelist.isValidPackageName(pkg) -> "Invalid package name: $pkg"
                            SafetyWhitelist.isProtectedPackage(pkg) -> "Protected core package cannot be uninstalled: $pkg"
                            else -> null
                        }
                    }
                    command.size == 5 && command[1] == "disable-user" && command[2] == "--user" && command[3] == "0" -> {
                        val pkg = command[4]
                        when {
                            !SafetyWhitelist.isValidPackageName(pkg) -> "Invalid package name: $pkg"
                            SafetyWhitelist.isProtectedPackage(pkg) -> "Protected core package cannot be frozen: $pkg"
                            else -> null
                        }
                    }
                    command.size == 3 && command[1] == "enable" -> {
                        val pkg = command[2]
                        if (SafetyWhitelist.isValidPackageName(pkg)) null else "Invalid package name: $pkg"
                    }
                    command.size == 4 && (command[1] == "grant" || command[1] == "revoke") -> {
                        val pkg = command[2]
                        val perm = command[3]
                        when {
                            !SafetyWhitelist.isValidPackageName(pkg) -> "Invalid package name: $pkg"
                            !SafetyWhitelist.isValidPermissionName(perm) -> "Invalid permission name: $perm"
                            command[1] == "revoke" && SafetyWhitelist.isProtectedPackage(pkg) ->
                                "Protected core package permission cannot be revoked: $pkg"
                            else -> null
                        }
                    }
                    else -> "Rejected pm subcommand"
                }

                "appops" -> when {
                    command.size == 3 && command[1] == "get" -> {
                        if (SafetyWhitelist.isValidPackageName(command[2])) null
                        else "Invalid package name: ${command[2]}"
                    }
                    command.size == 5 && command[1] == "set" -> {
                        val pkg = command[2]
                        val op = command[3]
                        val mode = command[4]
                        when {
                            !SafetyWhitelist.isValidPackageName(pkg) -> "Invalid package name: $pkg"
                            !SafetyWhitelist.isValidAppOp(op) -> "Invalid AppOp: $op"
                            !SafetyWhitelist.isValidAppOpMode(mode) -> "Invalid AppOp mode: $mode"
                            SafetyWhitelist.isProtectedPackage(pkg) && mode != "allow" && mode != "default" ->
                                "Protected core package AppOp cannot be restricted: $pkg"
                            else -> null
                        }
                    }
                    else -> "Rejected appops subcommand"
                }

                "am" -> when {
                    command.size == 3 && command[1] == "force-stop" -> {
                        val pkg = command[2]
                        when {
                            !SafetyWhitelist.isValidPackageName(pkg) -> "Invalid package name: $pkg"
                            SafetyWhitelist.isProtectedPackage(pkg) -> "Protected core package cannot be force-stopped: $pkg"
                            else -> null
                        }
                    }
                    command.size == 5 && command[1] == "get-standby-bucket" && command[2] == "--user" && command[3] == "0" -> {
                        val pkg = command[4]
                        if (SafetyWhitelist.isValidPackageName(pkg)) null else "Invalid package name: $pkg"
                    }
                    command.size == 6 && command[1] == "set-standby-bucket" && command[2] == "--user" && command[3] == "0" -> {
                        val pkg = command[4]
                        val bucket = command[5]
                        when {
                            !SafetyWhitelist.isValidPackageName(pkg) -> "Invalid package name: $pkg"
                            !SafetyWhitelist.isValidStandbyBucket(bucket) -> "Invalid standby bucket: $bucket"
                            SafetyWhitelist.isProtectedPackage(pkg) && (bucket == "rare" || bucket == "restricted") ->
                                "Protected core package standby bucket cannot be restricted: $pkg"
                            else -> null
                        }
                    }
                    else -> "Rejected am subcommand"
                }

                "svc" -> {
                    if (command.size == 3 && command[1] == "power" && command[2] == "reboot") null
                    else "Rejected svc subcommand"
                }

                else -> "Rejected command executable: ${command[0]}"
            }
        }

        internal fun parsePackageUidFromPmList(stdout: String, packageName: String): Int {
            val escaped = Regex.escape(packageName)
            val match = Regex("""package:$escaped\s+uid:(\d+)""").find(stdout)
            return match?.groupValues?.getOrNull(1)?.toIntOrNull() ?: -1
        }

        private fun isValidSettingValue(key: String, value: String): Boolean = when (key) {
            NetworkSettingsState.KEY_CAPTIVE_PORTAL_MODE -> SafetyWhitelist.isValidCaptivePortalMode(value)
            NetworkSettingsState.KEY_CAPTIVE_PORTAL_HTTP_URL,
            NetworkSettingsState.KEY_CAPTIVE_PORTAL_HTTPS_URL,
            NetworkSettingsState.KEY_CAPTIVE_PORTAL_FALLBACK_URL -> SafetyWhitelist.isValidHttpUrl(value)
            NetworkSettingsState.KEY_CAPTIVE_PORTAL_OTHER_FALLBACK_URLS -> SafetyWhitelist.isValidFallbackUrlList(value)
            NetworkSettingsState.KEY_NTP_SERVER -> SafetyWhitelist.isValidNtpHost(value)
            NetworkSettingsState.KEY_OTA_DISABLE_AUTO_UPDATE -> SafetyWhitelist.isValidBinaryFlag(value)
            else -> false
        }
    }
}

package com.questbox.app.data

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import android.os.RemoteException
import com.questbox.app.BuildConfig
import com.questbox.app.IShellService
import com.questbox.app.domain.CommandResult
import com.questbox.app.domain.NetworkSettingsState
import com.questbox.app.domain.OtaUpdateBlockStatus
import com.questbox.app.domain.PermissionStateMonitor
import com.questbox.app.domain.SafetyWhitelist
import com.questbox.app.domain.SavedWifiNetworkInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import rikka.shizuku.Shizuku

/**
 * Manages binding to [ShellUserService] via Shizuku and executes validated shell commands
 * and privileged UID 2000 Binder operations on [Dispatchers.IO] without silent failures.
 */
class ShizukuShellExecutor(
    private val context: Context,
    private val permissionMonitor: PermissionStateMonitor
) {

    private val bindMutex = Mutex()

    @Volatile
    private var shellService: IShellService? = null

    @Volatile
    private var pendingBind: CompletableDeferred<IShellService>? = null

    private val userServiceArgs: Shizuku.UserServiceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(context.packageName, ShellUserService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("shell")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            if (service != null && service.pingBinder()) {
                val iface = IShellService.Stub.asInterface(service)
                shellService = iface
                pendingBind?.complete(iface)
            } else {
                shellService = null
                pendingBind?.completeExceptionally(
                    IllegalStateException("Shizuku ShellUserService 返回了无效的 Binder。")
                )
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            shellService = null
            pendingBind?.completeExceptionally(
                IllegalStateException("Shizuku ShellUserService 连接已断开。")
            )
        }
    }

    /**
     * Executes a direct argv command via Shizuku's [ShellUserService].
     */
    suspend fun exec(args: List<String>): CommandResult = withContext(Dispatchers.IO) {
        if (args.isEmpty()) {
            return@withContext CommandResult(
                exitCode = -1,
                errorMessage = "命令参数不能为空。"
            )
        }

        runWithShellService { service ->
            val bundle = service.exec(args.toTypedArray())
            bundleToCommandResult(bundle)
        }
    }

    suspend fun inspectSavedWifiNetworks(): Pair<List<SavedWifiNetworkInfo>, CommandResult> =
        withContext(Dispatchers.IO) {
            var parsed: List<SavedWifiNetworkInfo> = emptyList()
            val result = runWithShellService { service ->
                val bundle = service.inspectSavedWifiNetworks()
                parsed = extractWifiNetworks(bundle)
                bundleToCommandResult(bundle)
            }
            parsed to result
        }

    suspend fun repairWifiAutoConnect(networkIds: List<Int> = emptyList()): Pair<List<SavedWifiNetworkInfo>, CommandResult> =
        withContext(Dispatchers.IO) {
            var parsed: List<SavedWifiNetworkInfo> = emptyList()
            val result = runWithShellService { service ->
                val bundle = service.repairWifiAutoConnect(networkIds.toIntArray())
                parsed = extractWifiNetworks(bundle)
                bundleToCommandResult(bundle)
            }
            parsed to result
        }

    suspend fun inspectOtaUpdateBlockStatus(): Pair<OtaUpdateBlockStatus, CommandResult> =
        withContext(Dispatchers.IO) {
            var status = OtaUpdateBlockStatus()
            val result = runWithShellService { service ->
                val bundle = service.inspectOtaUpdateBlockStatus()
                status = extractOtaBlockStatus(bundle)
                bundleToCommandResult(bundle)
            }
            status to result
        }

    suspend fun setOtaUpdateBlocked(block: Boolean): Pair<OtaUpdateBlockStatus, CommandResult> =
        withContext(Dispatchers.IO) {
            var status = OtaUpdateBlockStatus()
            val result = runWithShellService { service ->
                val bundle = service.setOtaUpdateBlocked(block)
                status = extractOtaBlockStatus(bundle)
                bundleToCommandResult(bundle)
            }
            status to result
        }

    suspend fun deleteGlobalSetting(key: String): CommandResult {
        if (!SafetyWhitelist.isValidSettingsKey(key)) {
            return CommandResult(-1, errorMessage = "非法的系统设置项：$key")
        }
        return exec(listOf("settings", "delete", "global", key))
    }

    suspend fun putGlobalSetting(key: String, value: String): CommandResult {
        if (!SafetyWhitelist.isValidSettingsKey(key)) {
            return CommandResult(-1, errorMessage = "非法的系统设置项：$key")
        }
        val valueValid = when (key) {
            NetworkSettingsState.KEY_CAPTIVE_PORTAL_MODE -> SafetyWhitelist.isValidCaptivePortalMode(value)
            NetworkSettingsState.KEY_CAPTIVE_PORTAL_HTTP_URL,
            NetworkSettingsState.KEY_CAPTIVE_PORTAL_HTTPS_URL,
            NetworkSettingsState.KEY_CAPTIVE_PORTAL_FALLBACK_URL -> SafetyWhitelist.isValidHttpUrl(value)
            NetworkSettingsState.KEY_CAPTIVE_PORTAL_OTHER_FALLBACK_URLS -> SafetyWhitelist.isValidFallbackUrlList(value)
            NetworkSettingsState.KEY_NTP_SERVER -> SafetyWhitelist.isValidNtpHost(value)
            NetworkSettingsState.KEY_OTA_DISABLE_AUTO_UPDATE -> SafetyWhitelist.isValidBinaryFlag(value)
            else -> false
        }
        if (!valueValid) {
            return CommandResult(-1, errorMessage = "系统设置项 $key 的值格式校验失败。")
        }
        return exec(listOf("settings", "put", "global", key, value))
    }

    suspend fun uninstallPackage(packageName: String): CommandResult {
        if (!SafetyWhitelist.isValidPackageName(packageName)) {
            return CommandResult(-1, errorMessage = "包名格式无效：$packageName")
        }
        if (SafetyWhitelist.isProtectedPackage(packageName)) {
            return CommandResult(-1, errorMessage = "受保护的系统核心组件，禁止卸载：$packageName")
        }
        return exec(listOf("pm", "uninstall", "--user", "0", packageName))
    }

    suspend fun disablePackage(packageName: String): CommandResult {
        if (!SafetyWhitelist.isValidPackageName(packageName)) {
            return CommandResult(-1, errorMessage = "包名格式无效：$packageName")
        }
        if (SafetyWhitelist.isProtectedPackage(packageName)) {
            return CommandResult(-1, errorMessage = "受保护的系统核心组件，禁止冻结：$packageName")
        }
        return exec(listOf("pm", "disable-user", "--user", "0", packageName))
    }

    suspend fun enablePackage(packageName: String): CommandResult {
        if (!SafetyWhitelist.isValidPackageName(packageName)) {
            return CommandResult(-1, errorMessage = "包名格式无效：$packageName")
        }
        return exec(listOf("pm", "enable", packageName))
    }

    suspend fun getAppOps(packageName: String): CommandResult {
        if (!SafetyWhitelist.isValidPackageName(packageName)) {
            return CommandResult(-1, errorMessage = "包名格式无效：$packageName")
        }
        return exec(listOf("appops", "get", packageName))
    }

    suspend fun setAppOp(packageName: String, opName: String, mode: String): CommandResult {
        if (!SafetyWhitelist.isValidPackageName(packageName)) {
            return CommandResult(-1, errorMessage = "包名格式无效：$packageName")
        }
        if (!SafetyWhitelist.isValidAppOp(opName)) {
            return CommandResult(-1, errorMessage = "无效的 AppOp 项：$opName")
        }
        if (!SafetyWhitelist.isValidAppOpMode(mode)) {
            return CommandResult(-1, errorMessage = "无效的 AppOp 模式：$mode")
        }
        if (SafetyWhitelist.isProtectedPackage(packageName) && mode != "allow" && mode != "default") {
            return CommandResult(-1, errorMessage = "受保护的系统核心组件，禁止限制后台运行")
        }
        return exec(listOf("appops", "set", packageName, opName, mode))
    }

    suspend fun forceStopPackage(packageName: String): CommandResult {
        if (!SafetyWhitelist.isValidPackageName(packageName)) {
            return CommandResult(-1, errorMessage = "包名格式无效：$packageName")
        }
        if (SafetyWhitelist.isProtectedPackage(packageName)) {
            return CommandResult(-1, errorMessage = "受保护的系统核心组件，禁止强行停止：$packageName")
        }
        return exec(listOf("am", "force-stop", packageName))
    }

    suspend fun getStandbyBucket(packageName: String): CommandResult {
        if (!SafetyWhitelist.isValidPackageName(packageName)) {
            return CommandResult(-1, errorMessage = "包名格式无效：$packageName")
        }
        return exec(listOf("am", "get-standby-bucket", "--user", "0", packageName))
    }

    suspend fun setStandbyBucket(packageName: String, bucket: String): CommandResult {
        if (!SafetyWhitelist.isValidPackageName(packageName)) {
            return CommandResult(-1, errorMessage = "包名格式无效：$packageName")
        }
        if (!SafetyWhitelist.isValidStandbyBucket(bucket)) {
            return CommandResult(-1, errorMessage = "无效的休眠桶策略：$bucket")
        }
        if (SafetyWhitelist.isProtectedPackage(packageName) && (bucket == "rare" || bucket == "restricted")) {
            return CommandResult(-1, errorMessage = "受保护的系统核心组件，禁止限制后台休眠策略")
        }
        return exec(listOf("am", "set-standby-bucket", "--user", "0", packageName, bucket))
    }

    suspend fun grantPermission(packageName: String, permission: String): CommandResult {
        if (!SafetyWhitelist.isValidPackageName(packageName)) {
            return CommandResult(-1, errorMessage = "包名格式无效：$packageName")
        }
        if (!SafetyWhitelist.isValidPermissionName(permission)) {
            return CommandResult(-1, errorMessage = "权限名格式无效：$permission")
        }
        return exec(listOf("pm", "grant", packageName, permission))
    }

    suspend fun revokePermission(packageName: String, permission: String): CommandResult {
        if (!SafetyWhitelist.isValidPackageName(packageName)) {
            return CommandResult(-1, errorMessage = "包名格式无效：$packageName")
        }
        if (!SafetyWhitelist.isValidPermissionName(permission)) {
            return CommandResult(-1, errorMessage = "权限名格式无效：$permission")
        }
        if (SafetyWhitelist.isProtectedPackage(packageName)) {
            return CommandResult(-1, errorMessage = "受保护的系统核心组件，禁止撤销权限：$packageName")
        }
        return exec(listOf("pm", "revoke", packageName, permission))
    }

    suspend fun rebootDevice(): CommandResult {
        return exec(listOf("svc", "power", "reboot"))
    }

    fun unbind() {
        shellService = null
        pendingBind?.cancel()
        pendingBind = null
        try {
            Shizuku.unbindUserService(userServiceArgs, serviceConnection, true)
        } catch (_: Throwable) {
            // Safe cleanup when Shizuku is already dead or unbound
        }
    }

    private suspend fun runWithShellService(block: (IShellService) -> CommandResult): CommandResult {
        permissionMonitor.refresh()
        if (!permissionMonitor.state.value.l3Ready) {
            return CommandResult(
                exitCode = -1,
                errorMessage = "Shizuku 未就绪或未授权，请先激活 Shizuku。"
            )
        }

        return try {
            val service = getOrBindService()
            block(service)
        } catch (_: TimeoutCancellationException) {
            CommandResult(
                exitCode = -1,
                errorMessage = "连接 Shizuku Shell 服务超时（超过 5 秒），请确认 Shizuku 正常运行。"
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: SecurityException) {
            CommandResult(
                exitCode = -1,
                errorMessage = "Shizuku 权限被拒绝：${e.message ?: "请重新授权"}"
            )
        } catch (e: RemoteException) {
            shellService = null
            CommandResult(
                exitCode = -1,
                errorMessage = "Shizuku 服务通信异常：${e.message ?: "Binder 已断开，请重试"}"
            )
        } catch (t: Throwable) {
            CommandResult(
                exitCode = -1,
                errorMessage = "执行命令失败：${t.message ?: t::class.java.simpleName}"
            )
        }
    }

    private fun bundleToCommandResult(bundle: Bundle): CommandResult {
        val exitCode = bundle.getInt(ShellUserService.KEY_EXIT_CODE, -1)
        val stdout = bundle.getString(ShellUserService.KEY_STDOUT, "")
        val stderr = bundle.getString(ShellUserService.KEY_STDERR, "")
        return CommandResult(
            exitCode = exitCode,
            stdout = stdout,
            stderr = stderr
        )
    }

    private fun extractWifiNetworks(bundle: Bundle): List<SavedWifiNetworkInfo> {
        val ids = bundle.getIntArray(ShellUserService.KEY_WIFI_IDS) ?: return emptyList()
        val ssids = bundle.getStringArray(ShellUserService.KEY_WIFI_SSIDS) ?: return emptyList()
        val connected = bundle.getBooleanArray(ShellUserService.KEY_WIFI_CONNECTED)
        val autojoin = bundle.getBooleanArray(ShellUserService.KEY_WIFI_AUTOJOIN)
        val disabled = bundle.getBooleanArray(ShellUserService.KEY_WIFI_DISABLED)
        val reasons = bundle.getStringArray(ShellUserService.KEY_WIFI_REASONS)
        val validated = bundle.getBooleanArray(ShellUserService.KEY_WIFI_VALIDATED)

        val count = minOf(ids.size, ssids.size)
        return List(count) { i ->
            SavedWifiNetworkInfo(
                networkId = ids[i],
                ssid = ssids[i],
                currentlyConnected = connected?.getOrNull(i) ?: false,
                allowAutojoin = autojoin?.getOrNull(i) ?: true,
                selectionDisabled = disabled?.getOrNull(i) ?: false,
                disableReason = reasons?.getOrNull(i)?.takeIf { it.isNotBlank() },
                validatedInternetAccess = validated?.getOrNull(i) ?: false
            )
        }
    }

    private fun extractOtaBlockStatus(bundle: Bundle): OtaUpdateBlockStatus {
        val uid = bundle.getInt(ShellUserService.KEY_OTA_UID, -1)
        if (uid <= 0 && !bundle.containsKey(ShellUserService.KEY_OTA_EBPF)) {
            return OtaUpdateBlockStatus(loaded = false)
        }
        val appOpsRestricted = bundle.getBoolean(ShellUserService.KEY_OTA_APPOPS, false)
        val anyAppOpsRestricted = bundle.getBoolean(ShellUserService.KEY_OTA_APPOPS_ANY, appOpsRestricted)
        return OtaUpdateBlockStatus(
            updaterUid = uid,
            ebpfFirewallBlocked = bundle.getBoolean(ShellUserService.KEY_OTA_EBPF, false),
            appOpsRestricted = appOpsRestricted,
            anyAppOpsRestricted = anyAppOpsRestricted,
            deviceIdleRemoved = bundle.getBoolean(ShellUserService.KEY_OTA_DEVICEIDLE, false),
            netPolicyBlacklisted = bundle.getBoolean(ShellUserService.KEY_OTA_NETPOLICY, false),
            globalOtaFlagDisabled = bundle.getBoolean(ShellUserService.KEY_OTA_GLOBAL_FLAG, false),
            updaterRunning = bundle.getBoolean(ShellUserService.KEY_OTA_RUNNING, false),
            loaded = true
        )
    }

    private suspend fun getOrBindService(): IShellService {
        return bindMutex.withLock {
            val current = shellService
            if (current != null && current.asBinder().isBinderAlive) {
                return@withLock current
            }

            shellService = null
            val deferred = CompletableDeferred<IShellService>()
            pendingBind = deferred

            try {
                Shizuku.bindUserService(userServiceArgs, serviceConnection)
                withTimeout(BIND_TIMEOUT_MS) {
                    deferred.await()
                }
            } catch (t: Throwable) {
                if (pendingBind === deferred) {
                    pendingBind = null
                }
                deferred.cancel()
                throw t
            } finally {
                if (pendingBind === deferred) {
                    pendingBind = null
                }
            }
        }
    }

    companion object {
        private const val BIND_TIMEOUT_MS = 5_000L
    }
}

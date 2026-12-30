package com.questbox.app.data

import android.content.Context
import android.provider.Settings
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.questbox.app.domain.CaptivePortalPreset
import com.questbox.app.domain.CommandResult
import com.questbox.app.domain.NetworkSettingsState
import com.questbox.app.domain.OperationLogEntry
import com.questbox.app.domain.OtaUpdateBlockStatus
import com.questbox.app.domain.ResetStrategy
import com.questbox.app.domain.SafetyWhitelist
import com.questbox.app.domain.SavedWifiNetworkInfo
import com.questbox.app.domain.SettingEntryState
import com.questbox.app.domain.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.IOException

private val Context.questBoxSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "questbox_settings_snapshots"
)

/**
 * Manages safe read/write/read-back verification of `Settings.Global` network parameters,
 * first-modification original snapshots, reversible resets, Wi-Fi auto-connect repair,
 * and app theme preferences.
 */
class SettingsRepository(
    private val context: Context,
    private val shellExecutor: ShizukuShellExecutor
) {

    private val dataStore: DataStore<Preferences>
        get() = context.questBoxSettingsDataStore

    val themeModeFlow: Flow<ThemeMode> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            val raw = prefs[KEY_THEME_MODE]
            raw?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.DARK
        }

    val operationLogsFlow: Flow<List<OperationLogEntry>> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            parseOperationLogs(prefs[KEY_OPERATION_LOGS].orEmpty())
        }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { prefs ->
            prefs[KEY_THEME_MODE] = mode.name
        }
    }

    suspend fun recordOperationLog(action: String, detail: String, success: Boolean) {
        val entry = OperationLogEntry(
            timestampMs = System.currentTimeMillis(),
            action = action,
            detail = detail,
            success = success
        )
        runCatching {
            dataStore.edit { prefs ->
                val current = parseOperationLogs(prefs[KEY_OPERATION_LOGS].orEmpty())
                val updated = (listOf(entry) + current).take(MAX_LOG_ENTRIES)
                prefs[KEY_OPERATION_LOGS] = serializeOperationLogs(updated)
            }
        }
    }

    suspend fun loadNetworkSettings(): NetworkSettingsState = withContext(Dispatchers.IO) {
        val prefs = readPreferencesSafely()
        NetworkSettingsState(
            captivePortalMode = buildEntryState(NetworkSettingsState.KEY_CAPTIVE_PORTAL_MODE, prefs),
            captivePortalHttpUrl = buildEntryState(NetworkSettingsState.KEY_CAPTIVE_PORTAL_HTTP_URL, prefs),
            captivePortalHttpsUrl = buildEntryState(NetworkSettingsState.KEY_CAPTIVE_PORTAL_HTTPS_URL, prefs),
            captivePortalFallbackUrl = buildEntryState(NetworkSettingsState.KEY_CAPTIVE_PORTAL_FALLBACK_URL, prefs),
            captivePortalOtherFallbackUrls = buildEntryState(NetworkSettingsState.KEY_CAPTIVE_PORTAL_OTHER_FALLBACK_URLS, prefs),
            ntpServer = buildEntryState(NetworkSettingsState.KEY_NTP_SERVER, prefs)
        )
    }

    suspend fun applyCaptivePortalPreset(preset: CaptivePortalPreset): CommandResult =
        withContext(Dispatchers.IO) {
            if (!SafetyWhitelist.isValidCaptivePortalMode(preset.modeValue)) {
                return@withContext CommandResult(-1, errorMessage = "无效的连通性检测模式：${preset.modeValue}")
            }

            if (preset == CaptivePortalPreset.DISABLE_DETECTION) {
                val res = writeAndVerifySetting(
                    NetworkSettingsState.KEY_CAPTIVE_PORTAL_MODE,
                    preset.modeValue
                )
                recordOperationLog(
                    action = "关闭 Wi-Fi 连通性检测",
                    detail = if (res.isSuccess) "captive_portal_mode=0" else res.userReadableError(),
                    success = res.isSuccess
                )
                return@withContext res
            }

            val httpUrl = preset.httpUrl?.trim().orEmpty()
            val httpsUrl = preset.httpsUrl?.trim().orEmpty()
            if (!SafetyWhitelist.isValidHttpUrl(httpUrl) || !SafetyWhitelist.isValidHttpUrl(httpsUrl)) {
                return@withContext CommandResult(-1, errorMessage = "预设节点 URL 格式校验失败。")
            }

            // Write primary & fallback URLs before enabling mode so Android NetworkMonitor never falls back to Google
            val batch = buildList {
                add(NetworkSettingsState.KEY_CAPTIVE_PORTAL_HTTP_URL to httpUrl)
                add(NetworkSettingsState.KEY_CAPTIVE_PORTAL_HTTPS_URL to httpsUrl)
                preset.fallbackUrl?.trim()?.takeIf { SafetyWhitelist.isValidHttpUrl(it) }?.let {
                    add(NetworkSettingsState.KEY_CAPTIVE_PORTAL_FALLBACK_URL to it)
                }
                preset.otherFallbackUrls?.trim()?.takeIf { SafetyWhitelist.isValidFallbackUrlList(it) }?.let {
                    add(NetworkSettingsState.KEY_CAPTIVE_PORTAL_OTHER_FALLBACK_URLS to it)
                }
                add(NetworkSettingsState.KEY_CAPTIVE_PORTAL_MODE to preset.modeValue)
            }
            val res = writeSettingsBatch(batch)
            recordOperationLog(
                action = "写入预设节点：${preset.title}",
                detail = if (res.isSuccess) "$httpUrl（含国内备用回退节点）" else res.userReadableError(),
                success = res.isSuccess
            )
            res
        }

    suspend fun applyCustomCaptivePortal(httpUrl: String, httpsUrl: String): CommandResult =
        withContext(Dispatchers.IO) {
            val trimmedHttp = httpUrl.trim()
            val trimmedHttps = httpsUrl.trim()

            if (!SafetyWhitelist.isValidHttpUrl(trimmedHttp)) {
                return@withContext CommandResult(
                    exitCode = -1,
                    errorMessage = "HTTP 检测地址无效，请输入合法的 http:// 或 https:// URL。"
                )
            }
            if (!SafetyWhitelist.isValidHttpUrl(trimmedHttps)) {
                return@withContext CommandResult(
                    exitCode = -1,
                    errorMessage = "HTTPS 检测地址无效，请输入合法的 http:// 或 https:// URL。"
                )
            }

            val res = writeSettingsBatch(
                listOf(
                    NetworkSettingsState.KEY_CAPTIVE_PORTAL_HTTP_URL to trimmedHttp,
                    NetworkSettingsState.KEY_CAPTIVE_PORTAL_HTTPS_URL to trimmedHttps,
                    NetworkSettingsState.KEY_CAPTIVE_PORTAL_FALLBACK_URL to trimmedHttp,
                    NetworkSettingsState.KEY_CAPTIVE_PORTAL_MODE to "1"
                )
            )
            recordOperationLog(
                action = "写入自定义 204 节点",
                detail = if (res.isSuccess) "$trimmedHttp / $trimmedHttps" else res.userReadableError(),
                success = res.isSuccess
            )
            res
        }

    suspend fun applyNtpServer(host: String): CommandResult = withContext(Dispatchers.IO) {
        val trimmed = host.trim()
        if (!SafetyWhitelist.isValidNtpHost(trimmed)) {
            return@withContext CommandResult(
                exitCode = -1,
                errorMessage = "NTP 服务器地址无效，请输入合法的域名或 IP（如 ntp.aliyun.com）。"
            )
        }
        val res = writeAndVerifySetting(NetworkSettingsState.KEY_NTP_SERVER, trimmed)
        recordOperationLog(
            action = "写入 NTP 服务器",
            detail = if (res.isSuccess) trimmed else res.userReadableError(),
            success = res.isSuccess
        )
        res
    }

    suspend fun resetCaptivePortal(strategy: ResetStrategy): CommandResult =
        withContext(Dispatchers.IO) {
            val res = resetKeys(NetworkSettingsState.CAPTIVE_PORTAL_KEYS, strategy)
            recordOperationLog(
                action = if (strategy == ResetStrategy.RESTORE_SNAPSHOT) "恢复 Wi-Fi 探测快照" else "清除 Wi-Fi 探测为默认",
                detail = if (res.isSuccess) res.stdout else res.userReadableError(),
                success = res.isSuccess
            )
            res
        }

    suspend fun resetNtpServer(strategy: ResetStrategy): CommandResult =
        withContext(Dispatchers.IO) {
            val res = resetKeys(listOf(NetworkSettingsState.KEY_NTP_SERVER), strategy)
            recordOperationLog(
                action = if (strategy == ResetStrategy.RESTORE_SNAPSHOT) "恢复 NTP 快照" else "清除 NTP 为默认",
                detail = if (res.isSuccess) res.stdout else res.userReadableError(),
                success = res.isSuccess
            )
            res
        }

    suspend fun resetAllNetworkSettings(strategy: ResetStrategy): CommandResult =
        withContext(Dispatchers.IO) {
            val res = resetKeys(NetworkSettingsState.ALL_KEYS, strategy)
            recordOperationLog(
                action = if (strategy == ResetStrategy.RESTORE_SNAPSHOT) "一键恢复网络快照" else "一键回退全部网络设置",
                detail = if (res.isSuccess) res.stdout else res.userReadableError(),
                success = res.isSuccess
            )
            res
        }

    suspend fun inspectSavedWifiNetworks(): Pair<List<SavedWifiNetworkInfo>, CommandResult> {
        return shellExecutor.inspectSavedWifiNetworks()
    }

    suspend fun repairWifiAutoConnect(networkIds: List<Int> = emptyList()): Pair<List<SavedWifiNetworkInfo>, CommandResult> {
        val (networks, res) = shellExecutor.repairWifiAutoConnect(networkIds)
        recordOperationLog(
            action = "修复 WLAN 无法自动连接",
            detail = if (res.isSuccess) res.stdout else res.userReadableError(),
            success = res.isSuccess
        )
        return networks to res
    }

    suspend fun inspectOtaUpdateBlockStatus(): Pair<OtaUpdateBlockStatus, CommandResult> {
        return shellExecutor.inspectOtaUpdateBlockStatus()
    }

    suspend fun setOtaUpdateBlocked(block: Boolean): Pair<OtaUpdateBlockStatus, CommandResult> {
        val (status, res) = shellExecutor.setOtaUpdateBlocked(block)
        recordOperationLog(
            action = if (block) "一键彻底拦截 Quest 3 自动更新" else "一键还原设置（开启 Quest 3 自动更新）",
            detail = if (res.isSuccess) res.stdout else res.userReadableError(),
            success = res.isSuccess
        )
        return status to res
    }

    suspend fun rebootDevice(): CommandResult {
        val res = shellExecutor.rebootDevice()
        recordOperationLog(
            action = "快捷重启头显",
            detail = if (res.isSuccess) "已下发重启指令" else res.userReadableError(),
            success = res.isSuccess
        )
        return res
    }

    private suspend fun writeSettingsBatch(entries: List<Pair<String, String>>): CommandResult {
        val priorValues = entries.associate { (key, _) ->
            key to readGlobalSetting(key)
        }
        val written = mutableListOf<Pair<String, String>>()

        for ((key, value) in entries) {
            val result = writeAndVerifySetting(key, value)
            if (!result.isSuccess) {
                val rollbackErrors = mutableListOf<String>()
                for ((writtenKey, _) in written.asReversed()) {
                    val prev = priorValues[writtenKey]
                    val rbRes = if (prev == null) {
                        clearSettingToSystemDefault(writtenKey, saveSnapshotFirst = false)
                    } else {
                        writeAndVerifySetting(writtenKey, prev, saveSnapshotFirst = false)
                    }
                    if (!rbRes.isSuccess) {
                        rollbackErrors += "$writtenKey(${rbRes.userReadableError()})"
                    }
                }
                val rollbackSuffix = when {
                    written.isEmpty() -> ""
                    rollbackErrors.isEmpty() -> "（已自动回滚前面已写入的 ${written.size} 项配置）"
                    else -> "（尝试自动回滚失败：${rollbackErrors.joinToString("; ")}）"
                }
                return CommandResult(
                    exitCode = result.exitCode,
                    stderr = result.stderr,
                    errorMessage = "${result.userReadableError()}$rollbackSuffix"
                )
            }
            written += key to value
        }
        return CommandResult(
            exitCode = 0,
            stdout = written.joinToString("\n") { (k, v) -> "$k=$v" }
        )
    }

    private suspend fun resetKeys(keys: List<String>, strategy: ResetStrategy): CommandResult {
        val prefs = readPreferencesSafely()
        val errors = mutableListOf<String>()
        var changedCount = 0
        var skippedCount = 0

        for (key in keys) {
            val result = when (strategy) {
                ResetStrategy.CLEAR_TO_SYSTEM_DEFAULT -> clearSettingToSystemDefault(key)
                ResetStrategy.RESTORE_SNAPSHOT -> {
                    val saved = prefs[snapshotSavedKey(key)] ?: false
                    if (!saved) {
                        skippedCount++
                        continue
                    }
                    val rawSnapshot = prefs[snapshotValueKey(key)]
                    val snapshotValue = if (
                        rawSnapshot == null ||
                        rawSnapshot == NetworkSettingsState.SYSTEM_DEFAULT_SENTINEL
                    ) {
                        null
                    } else {
                        rawSnapshot
                    }

                    if (snapshotValue == null) {
                        clearSettingToSystemDefault(key, saveSnapshotFirst = false)
                    } else {
                        writeAndVerifySetting(key, snapshotValue, saveSnapshotFirst = false)
                    }
                }
            }

            if (result.isSuccess) {
                changedCount++
            } else {
                errors += "$key: ${result.userReadableError()}"
            }
        }

        return when {
            errors.isEmpty() && changedCount == 0 && skippedCount > 0 -> {
                CommandResult(
                    exitCode = 0,
                    stdout = "目标项均未曾修改（无快照），已保持原样。"
                )
            }
            errors.isEmpty() -> {
                val suffix = if (skippedCount > 0) "（跳过 $skippedCount 项未修改配置）" else ""
                CommandResult(exitCode = 0, stdout = "已还原 $changedCount 项系统网络配置$suffix")
            }
            else -> {
                val prefix = if (changedCount > 0) "已还原 $changedCount 项，但部分配置还原失败：" else "配置还原失败："
                CommandResult(
                    exitCode = -1,
                    errorMessage = "$prefix\n${errors.joinToString("\n")}"
                )
            }
        }
    }

    private suspend fun writeAndVerifySetting(
        key: String,
        value: String,
        saveSnapshotFirst: Boolean = true
    ): CommandResult {
        if (!SafetyWhitelist.isValidSettingsKey(key)) {
            return CommandResult(-1, errorMessage = "不支持修改该系统设置项：$key")
        }

        if (saveSnapshotFirst) {
            ensureSnapshotSaved(key)
        }

        var l2Denied = false
        val putSucceeded = try {
            Settings.Global.putString(context.contentResolver, key, value)
        } catch (_: SecurityException) {
            l2Denied = true
            false
        } catch (t: Throwable) {
            return CommandResult(
                exitCode = -1,
                errorMessage = "写入 $key 失败：${t.message ?: t::class.java.simpleName}"
            )
        }

        if (l2Denied) {
            val shellResult = shellExecutor.putGlobalSetting(key, value)
            if (!shellResult.isSuccess) {
                return CommandResult(
                    exitCode = -1,
                    stderr = shellResult.stderr,
                    errorMessage = L2_MISSING_ERROR
                )
            }
        }

        val readBackResult = readGlobalSettingResult(key)
        if (readBackResult.isFailure) {
            val cause = readBackResult.exceptionOrNull()?.message ?: "读取异常"
            return CommandResult(
                exitCode = -1,
                errorMessage = "写入 $key 后无法回读验证（$cause）。"
            )
        }

        val readBack = readBackResult.getOrNull()
        if ((!l2Denied && !putSucceeded) || readBack != value) {
            return CommandResult(
                exitCode = -1,
                errorMessage = "写入 $key 后回读校验失败（期望：$value，实际：${readBack ?: "null"}），当前系统可能拒绝了该项修改。"
            )
        }

        return CommandResult(exitCode = 0, stdout = "$key=$readBack")
    }

    private suspend fun clearSettingToSystemDefault(
        key: String,
        saveSnapshotFirst: Boolean = true
    ): CommandResult {
        if (!SafetyWhitelist.isValidSettingsKey(key)) {
            return CommandResult(-1, errorMessage = "不支持还原该系统设置项：$key")
        }

        if (saveSnapshotFirst) {
            ensureSnapshotSaved(key)
        }

        var l2Denied = false
        try {
            Settings.Global.putString(context.contentResolver, key, null)
        } catch (_: SecurityException) {
            l2Denied = true
        } catch (t: Throwable) {
            return CommandResult(
                exitCode = -1,
                errorMessage = "清除 $key 失败：${t.message ?: t::class.java.simpleName}"
            )
        }

        if (!l2Denied) {
            val readBackResult = readGlobalSettingResult(key)
            if (readBackResult.isFailure) {
                val cause = readBackResult.exceptionOrNull()?.message ?: "读取异常"
                return CommandResult(
                    exitCode = -1,
                    errorMessage = "清除 $key 后无法回读验证（$cause）。"
                )
            }
            if (readBackResult.getOrNull() == null) {
                return CommandResult(exitCode = 0, stdout = "$key=null")
            }
        }

        val shellResult = shellExecutor.deleteGlobalSetting(key)
        val readBackAfterDeleteResult = readGlobalSettingResult(key)
        if (readBackAfterDeleteResult.isFailure) {
            val cause = readBackAfterDeleteResult.exceptionOrNull()?.message ?: "读取异常"
            return CommandResult(
                exitCode = -1,
                stderr = shellResult.stderr,
                errorMessage = "清除 $key 后无法回读验证（$cause）。"
            )
        }

        val readBackAfterDelete = readBackAfterDeleteResult.getOrNull()
        if (readBackAfterDelete == null) {
            return CommandResult(exitCode = 0, stdout = "$key deleted via shell")
        }

        if (l2Denied) {
            return CommandResult(
                exitCode = -1,
                errorMessage = L2_MISSING_ERROR
            )
        }

        val reason = if (!shellResult.isSuccess) {
            shellResult.userReadableError()
        } else {
            "回读结果仍为：$readBackAfterDelete"
        }
        return CommandResult(
            exitCode = -1,
            stderr = shellResult.stderr,
            errorMessage = "无法彻底清除 $key 为官方默认（$reason）。"
        )
    }

    private suspend fun ensureSnapshotSaved(key: String) {
        dataStore.edit { prefs ->
            val savedKey = snapshotSavedKey(key)
            if (prefs[savedKey] != true) {
                val originalValue = readGlobalSetting(key)
                prefs[savedKey] = true
                prefs[snapshotValueKey(key)] =
                    originalValue ?: NetworkSettingsState.SYSTEM_DEFAULT_SENTINEL
            }
        }
    }

    private suspend fun readPreferencesSafely(): Preferences {
        return dataStore.data
            .catch { exception ->
                if (exception is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw exception
                }
            }
            .first()
    }

    private fun buildEntryState(key: String, prefs: Preferences): SettingEntryState {
        val current = readGlobalSetting(key)
        val saved = prefs[snapshotSavedKey(key)] ?: false
        val rawSnapshot = prefs[snapshotValueKey(key)]
        val snapshotValue = if (
            !saved ||
            rawSnapshot == null ||
            rawSnapshot == NetworkSettingsState.SYSTEM_DEFAULT_SENTINEL
        ) {
            null
        } else {
            rawSnapshot
        }
        return SettingEntryState(
            key = key,
            currentValue = current,
            snapshotSaved = saved,
            snapshotValue = snapshotValue
        )
    }

    private fun readGlobalSetting(key: String): String? {
        return readGlobalSettingResult(key).getOrNull()
    }

    private fun readGlobalSettingResult(key: String): Result<String?> {
        return runCatching {
            Settings.Global.getString(context.contentResolver, key)
        }
    }

    private fun snapshotSavedKey(settingKey: String) =
        booleanPreferencesKey("snapshot_saved_$settingKey")

    private fun snapshotValueKey(settingKey: String) =
        stringPreferencesKey("snapshot_val_$settingKey")

    companion object {
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_OPERATION_LOGS = stringPreferencesKey("operation_logs")
        private const val MAX_LOG_ENTRIES = 30
        private const val LOG_FIELD_SEP = "\u001F"
        private const val L2_MISSING_ERROR =
            "缺少 L2 权限 (WRITE_SECURE_SETTINGS)，请先通过 ADB 授权。"

        internal fun serializeOperationLogs(entries: List<OperationLogEntry>): String {
            return entries.joinToString("\n") { e ->
                val cleanAction = e.action.replace("\n", " ").replace(LOG_FIELD_SEP, " ")
                val cleanDetail = e.detail.replace("\n", " ").replace(LOG_FIELD_SEP, " ")
                "${e.timestampMs}$LOG_FIELD_SEP${if (e.success) "1" else "0"}$LOG_FIELD_SEP$cleanAction$LOG_FIELD_SEP$cleanDetail"
            }
        }

        internal fun parseOperationLogs(raw: String): List<OperationLogEntry> {
            if (raw.isBlank()) return emptyList()
            return raw.lineSequence().mapNotNull { line ->
                val parts = line.split(LOG_FIELD_SEP)
                if (parts.size < 4) return@mapNotNull null
                val ts = parts[0].toLongOrNull() ?: return@mapNotNull null
                val ok = parts[1] == "1"
                OperationLogEntry(
                    timestampMs = ts,
                    action = parts[2],
                    detail = parts[3],
                    success = ok
                )
            }.toList()
        }
    }
}

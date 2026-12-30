package com.questbox.app.ui.network

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.questbox.app.data.NetworkTester
import com.questbox.app.data.SettingsRepository
import com.questbox.app.domain.CaptivePortalPreset
import com.questbox.app.domain.NetworkSettingsState
import com.questbox.app.domain.NtpPreset
import com.questbox.app.domain.OperationLogEntry
import com.questbox.app.domain.OtaUpdateBlockStatus
import com.questbox.app.domain.ProbeResult
import com.questbox.app.domain.ResetStrategy
import com.questbox.app.domain.WifiAutoConnectState
import com.questbox.app.ui.components.PillTone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class NetworkUiState(
    val settings: NetworkSettingsState = NetworkSettingsState(),
    val selectedPresetId: String = CaptivePortalPreset.XIAOMI.id,
    val customHttpUrl: String = NetworkViewModel.DEFAULT_CUSTOM_HTTP_URL,
    val customHttpsUrl: String = NetworkViewModel.DEFAULT_CUSTOM_HTTPS_URL,
    val selectedNtpId: String = NtpPreset.ALIYUN.id,
    val customNtpHost: String = "",
    val probeResults: Map<String, ProbeResult> = emptyMap(),
    val probingId: String? = null,
    val busy: Boolean = false,
    val showEffectNotice: Boolean = false,
    val feedbackMessage: String? = null,
    val feedbackTone: PillTone = PillTone.INFO,
    val otaFeedbackMessage: String? = null,
    val otaFeedbackTone: PillTone = PillTone.INFO,
    val operationLogs: List<OperationLogEntry> = emptyList(),
    val wifiAutoConnect: WifiAutoConnectState = WifiAutoConnectState(),
    val otaBlockStatus: OtaUpdateBlockStatus = OtaUpdateBlockStatus()
)

class NetworkViewModel(
    private val settingsRepository: SettingsRepository,
    private val networkTester: NetworkTester
) : ViewModel() {

    private val _uiState = MutableStateFlow(NetworkUiState())
    val uiState: StateFlow<NetworkUiState> = _uiState.asStateFlow()

    init {
        refreshSettings(syncSelection = true)
        viewModelScope.launch {
            settingsRepository.operationLogsFlow.collect { logs ->
                _uiState.update { it.copy(operationLogs = logs) }
            }
        }
    }

    fun refreshSettings(syncSelection: Boolean = false) {
        viewModelScope.launch {
            try {
                val loaded = settingsRepository.loadNetworkSettings()
                _uiState.update { state ->
                    if (!syncSelection) {
                        state.copy(settings = loaded)
                    } else {
                        syncSelectionsWithSystem(state.copy(settings = loaded), loaded)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        feedbackMessage = "读取系统网络配置失败：${t.message ?: "未知错误"}",
                        feedbackTone = PillTone.DANGER
                    )
                }
            }
        }
    }

    fun inspectSavedWifiNetworks(showFeedbackOnError: Boolean = false) {
        if (_uiState.value.wifiAutoConnect.loading || _uiState.value.wifiAutoConnect.repairing) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    wifiAutoConnect = it.wifiAutoConnect.copy(
                        loading = true,
                        errorMessage = null
                    )
                )
            }
            try {
                val (networks, result) = settingsRepository.inspectSavedWifiNetworks()
                _uiState.update { state ->
                    if (result.isSuccess) {
                        state.copy(
                            wifiAutoConnect = WifiAutoConnectState(
                                networks = networks,
                                loaded = true,
                                loading = false,
                                repairing = false,
                                errorMessage = null
                            )
                        )
                    } else {
                        val err = result.userReadableError()
                        state.copy(
                            wifiAutoConnect = state.wifiAutoConnect.copy(
                                loading = false,
                                errorMessage = err
                            ),
                            feedbackMessage = if (showFeedbackOnError) err else state.feedbackMessage,
                            feedbackTone = if (showFeedbackOnError) PillTone.DANGER else state.feedbackTone
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val err = "读取已保存 WLAN 状态异常：${t.message ?: "未知错误"}"
                _uiState.update { state ->
                    state.copy(
                        wifiAutoConnect = state.wifiAutoConnect.copy(
                            loading = false,
                            errorMessage = err
                        ),
                        feedbackMessage = if (showFeedbackOnError) err else state.feedbackMessage,
                        feedbackTone = if (showFeedbackOnError) PillTone.DANGER else state.feedbackTone
                    )
                }
            }
        }
    }

    fun repairWifiAutoConnect(networkIds: List<Int> = emptyList()) {
        if (_uiState.value.wifiAutoConnect.repairing) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    wifiAutoConnect = it.wifiAutoConnect.copy(
                        repairing = true,
                        errorMessage = null
                    ),
                    feedbackMessage = null
                )
            }
            try {
                val (networks, result) = settingsRepository.repairWifiAutoConnect(networkIds)
                _uiState.update { state ->
                    val updatedWifiState = WifiAutoConnectState(
                        networks = if (networks.isNotEmpty() || result.isSuccess) networks else state.wifiAutoConnect.networks,
                        loaded = true,
                        loading = false,
                        repairing = false,
                        errorMessage = if (result.isSuccess) null else result.userReadableError()
                    )
                    state.copy(
                        wifiAutoConnect = updatedWifiState,
                        feedbackMessage = if (result.isSuccess) {
                            result.stdout.ifBlank { "已修复 WLAN 自动连接状态。" }
                        } else {
                            result.userReadableError()
                        },
                        feedbackTone = if (result.isSuccess) PillTone.SUCCESS else PillTone.DANGER
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val err = "修复 WLAN 自动连接异常：${t.message ?: "未知错误"}"
                _uiState.update { state ->
                    state.copy(
                        wifiAutoConnect = state.wifiAutoConnect.copy(
                            repairing = false,
                            errorMessage = err
                        ),
                        feedbackMessage = err,
                        feedbackTone = PillTone.DANGER
                    )
                }
            }
        }
    }

    fun inspectOtaUpdateBlockStatus(showFeedbackOnError: Boolean = false) {
        if (_uiState.value.otaBlockStatus.loading || _uiState.value.otaBlockStatus.mutating) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    otaBlockStatus = it.otaBlockStatus.copy(
                        loading = true,
                        errorMessage = null
                    )
                )
            }
            try {
                val (status, result) = settingsRepository.inspectOtaUpdateBlockStatus()
                _uiState.update { state ->
                    if (result.isSuccess) {
                        state.copy(
                            otaBlockStatus = status.copy(
                                loaded = true,
                                loading = false,
                                mutating = false,
                                errorMessage = null
                            )
                        )
                    } else {
                        val err = result.userReadableError()
                        state.copy(
                            otaBlockStatus = state.otaBlockStatus.copy(
                                loading = false,
                                errorMessage = err
                            ),
                            otaFeedbackMessage = if (showFeedbackOnError) err else state.otaFeedbackMessage,
                            otaFeedbackTone = if (showFeedbackOnError) PillTone.DANGER else state.otaFeedbackTone
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val err = "检测自动更新拦截状态异常：${t.message ?: "未知错误"}"
                _uiState.update { state ->
                    state.copy(
                        otaBlockStatus = state.otaBlockStatus.copy(
                            loading = false,
                            errorMessage = err
                        ),
                        otaFeedbackMessage = if (showFeedbackOnError) err else state.otaFeedbackMessage,
                        otaFeedbackTone = if (showFeedbackOnError) PillTone.DANGER else state.otaFeedbackTone
                    )
                }
            }
        }
    }

    fun setOtaUpdateBlocked(block: Boolean) {
        if (_uiState.value.otaBlockStatus.mutating) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    otaBlockStatus = it.otaBlockStatus.copy(
                        mutating = true,
                        mutatingTargetBlock = block,
                        errorMessage = null
                    ),
                    otaFeedbackMessage = null
                )
            }
            try {
                val (status, result) = settingsRepository.setOtaUpdateBlocked(block)
                _uiState.update { state ->
                    val nextStatus = if (status.loaded) {
                        status.copy(
                            loading = false,
                            mutating = false,
                            mutatingTargetBlock = null,
                            errorMessage = if (result.isSuccess) null else result.userReadableError()
                        )
                    } else {
                        state.otaBlockStatus.copy(
                            loading = false,
                            mutating = false,
                            mutatingTargetBlock = null,
                            errorMessage = if (result.isSuccess) null else result.userReadableError()
                        )
                    }
                    state.copy(
                        otaBlockStatus = nextStatus,
                        otaFeedbackMessage = if (result.isSuccess) {
                            result.stdout.ifBlank {
                                if (block) "已开启 Quest 3 自动更新彻底拦截。" else "已一键还原设置并开启 Quest 3 系统自动更新。"
                            }
                        } else {
                            result.userReadableError()
                        },
                        otaFeedbackTone = if (result.isSuccess) PillTone.SUCCESS else PillTone.DANGER
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val err = "操作自动更新拦截异常：${t.message ?: "未知错误"}"
                _uiState.update { state ->
                    state.copy(
                        otaBlockStatus = state.otaBlockStatus.copy(
                            mutating = false,
                            mutatingTargetBlock = null,
                            errorMessage = err
                        ),
                        otaFeedbackMessage = err,
                        otaFeedbackTone = PillTone.DANGER
                    )
                }
            }
        }
    }

    fun selectCaptivePortalPreset(presetId: String) {
        _uiState.update { it.copy(selectedPresetId = presetId) }
    }

    fun updateCustomHttpUrl(url: String) {
        _uiState.update {
            it.copy(
                customHttpUrl = url,
                probeResults = it.probeResults - CUSTOM_PRESET_ID
            )
        }
    }

    fun updateCustomHttpsUrl(url: String) {
        _uiState.update {
            it.copy(
                customHttpsUrl = url,
                probeResults = it.probeResults - CUSTOM_PRESET_ID
            )
        }
    }

    fun selectNtpPreset(ntpId: String) {
        _uiState.update { it.copy(selectedNtpId = ntpId) }
    }

    fun updateCustomNtpHost(host: String) {
        _uiState.update { it.copy(customNtpHost = host) }
    }

    fun probeSelectedPreset() {
        probePreset(_uiState.value.selectedPresetId)
    }

    fun probePreset(presetId: String) {
        val currentState = _uiState.value
        if (currentState.probingId != null) return

        if (presetId == CaptivePortalPreset.DISABLE_DETECTION.id) {
            _uiState.update {
                it.copy(
                    feedbackMessage = "「关闭连通性检测」无需联网测速，直接写入即可生效。",
                    feedbackTone = PillTone.INFO
                )
            }
            return
        }

        val (httpUrl, httpsUrl) = if (presetId == CUSTOM_PRESET_ID) {
            currentState.customHttpUrl.trim() to currentState.customHttpsUrl.trim()
        } else {
            val preset = CaptivePortalPreset.entries.firstOrNull { it.id == presetId }
            preset?.httpUrl.orEmpty() to preset?.httpsUrl.orEmpty()
        }

        val urlsToProbe = buildList {
            if (httpUrl.isNotBlank()) add("HTTP" to httpUrl)
            if (httpsUrl.isNotBlank() && httpsUrl != httpUrl) add("HTTPS" to httpsUrl)
        }

        if (urlsToProbe.isEmpty()) {
            _uiState.update {
                it.copy(
                    feedbackMessage = "请先填写需要实测的 HTTP 或 HTTPS 204 检测地址。",
                    feedbackTone = PillTone.WARNING
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(probingId = presetId) }
            try {
                val results = urlsToProbe.map { (scheme, url) ->
                    scheme to networkTester.probe204(url)
                }
                val allPassed = results.all { it.second.isSuccess204 }
                val maxLatency = results.maxOf { it.second.latencyMs }
                val firstFailed = results.firstOrNull { !it.second.isSuccess204 }

                val combinedResult = if (results.size == 1) {
                    results.first().second
                } else if (allPassed) {
                    ProbeResult(
                        url = urlsToProbe.first().second,
                        statusCode = 204,
                        latencyMs = maxLatency,
                        isSuccess204 = true,
                        errorMessage = null
                    )
                } else {
                    val failedScheme = firstFailed!!.first
                    val failedRes = firstFailed.second
                    ProbeResult(
                        url = failedRes.url,
                        statusCode = failedRes.statusCode,
                        latencyMs = maxLatency,
                        isSuccess204 = false,
                        errorMessage = "$failedScheme 实测失败：${failedRes.errorMessage ?: "未返回 HTTP 204"}"
                    )
                }

                val summaryMessage = if (allPassed) {
                    val detail = results.joinToString(" / ") { (scheme, res) ->
                        "$scheme ${res.latencyMs} ms"
                    }
                    "204 节点实测通过（$detail），均返回 HTTP 204，可安全写入。"
                } else {
                    combinedResult.errorMessage ?: "节点实测未返回 HTTP 204（耗时 ${combinedResult.latencyMs} ms）"
                }

                _uiState.update { state ->
                    state.copy(
                        probingId = null,
                        probeResults = state.probeResults + (presetId to combinedResult),
                        feedbackMessage = summaryMessage,
                        feedbackTone = if (allPassed) PillTone.SUCCESS else PillTone.DANGER
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        probingId = null,
                        feedbackMessage = "节点实测异常：${t.message ?: "未知错误"}",
                        feedbackTone = PillTone.DANGER
                    )
                }
            }
        }
    }

    fun applySelectedCaptivePortal() {
        val currentState = _uiState.value
        if (currentState.busy) return

        viewModelScope.launch {
            _uiState.update { it.copy(busy = true, feedbackMessage = null) }
            try {
                val result = if (currentState.selectedPresetId == CUSTOM_PRESET_ID) {
                    settingsRepository.applyCustomCaptivePortal(
                        httpUrl = currentState.customHttpUrl,
                        httpsUrl = currentState.customHttpsUrl
                    )
                } else {
                    val preset = CaptivePortalPreset.entries.firstOrNull {
                        it.id == currentState.selectedPresetId
                    } ?: CaptivePortalPreset.XIAOMI
                    settingsRepository.applyCaptivePortalPreset(preset)
                }

                val refreshed = settingsRepository.loadNetworkSettings()
                _uiState.update { state ->
                    if (result.isSuccess) {
                        state.copy(
                            settings = refreshed,
                            busy = false,
                            showEffectNotice = true,
                            feedbackMessage = "Wi-Fi 连通性检测配置（含国内备用回退节点）已写入并回读校验通过。",
                            feedbackTone = PillTone.SUCCESS
                        )
                    } else {
                        state.copy(
                            settings = refreshed,
                            busy = false,
                            feedbackMessage = result.userReadableError(),
                            feedbackTone = PillTone.DANGER
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        busy = false,
                        feedbackMessage = "写入 Wi-Fi 配置异常：${t.message ?: "未知错误"}",
                        feedbackTone = PillTone.DANGER
                    )
                }
            }
        }
    }

    fun applySelectedNtp() {
        val currentState = _uiState.value
        if (currentState.busy) return

        val targetHost = if (currentState.selectedNtpId == CUSTOM_NTP_ID) {
            currentState.customNtpHost.trim()
        } else {
            NtpPreset.entries.firstOrNull { it.id == currentState.selectedNtpId }?.host.orEmpty()
        }

        if (targetHost.isBlank()) {
            _uiState.update {
                it.copy(
                    feedbackMessage = "请输入自定义 NTP 服务器地址（如 ntp.aliyun.com）。",
                    feedbackTone = PillTone.WARNING
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(busy = true, feedbackMessage = null) }
            try {
                val result = settingsRepository.applyNtpServer(targetHost)
                val refreshed = settingsRepository.loadNetworkSettings()

                _uiState.update { state ->
                    if (result.isSuccess) {
                        state.copy(
                            settings = refreshed,
                            busy = false,
                            showEffectNotice = true,
                            feedbackMessage = "NTP 时间服务器已写入为 $targetHost 并回读校验通过。",
                            feedbackTone = PillTone.SUCCESS
                        )
                    } else {
                        state.copy(
                            settings = refreshed,
                            busy = false,
                            feedbackMessage = result.userReadableError(),
                            feedbackTone = PillTone.DANGER
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        busy = false,
                        feedbackMessage = "写入 NTP 配置异常：${t.message ?: "未知错误"}",
                        feedbackTone = PillTone.DANGER
                    )
                }
            }
        }
    }

    fun resetCaptivePortal(strategy: ResetStrategy) {
        if (_uiState.value.busy) return
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true, feedbackMessage = null) }
            try {
                val result = settingsRepository.resetCaptivePortal(strategy)
                val refreshed = settingsRepository.loadNetworkSettings()
                val successMsg = when (strategy) {
                    ResetStrategy.CLEAR_TO_SYSTEM_DEFAULT -> "Wi-Fi 连通性检测已彻底清除为系统官方默认。"
                    ResetStrategy.RESTORE_SNAPSHOT -> result.stdout.ifBlank {
                        "Wi-Fi 连通性检测已恢复至首次修改前的快照值。"
                    }
                }
                _uiState.update { state ->
                    if (result.isSuccess) {
                        syncSelectionsWithSystem(
                            state.copy(
                                settings = refreshed,
                                busy = false,
                                showEffectNotice = true,
                                feedbackMessage = successMsg,
                                feedbackTone = PillTone.SUCCESS
                            ),
                            refreshed
                        )
                    } else {
                        state.copy(
                            settings = refreshed,
                            busy = false,
                            feedbackMessage = result.userReadableError(),
                            feedbackTone = PillTone.DANGER
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        busy = false,
                        feedbackMessage = "还原 Wi-Fi 配置异常：${t.message ?: "未知错误"}",
                        feedbackTone = PillTone.DANGER
                    )
                }
            }
        }
    }

    fun resetNtpServer(strategy: ResetStrategy) {
        if (_uiState.value.busy) return
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true, feedbackMessage = null) }
            try {
                val result = settingsRepository.resetNtpServer(strategy)
                val refreshed = settingsRepository.loadNetworkSettings()
                val successMsg = when (strategy) {
                    ResetStrategy.CLEAR_TO_SYSTEM_DEFAULT -> "NTP 时间服务器已彻底清除为系统官方默认。"
                    ResetStrategy.RESTORE_SNAPSHOT -> result.stdout.ifBlank {
                        "NTP 时间服务器已恢复至首次修改前的快照值。"
                    }
                }
                _uiState.update { state ->
                    if (result.isSuccess) {
                        syncSelectionsWithSystem(
                            state.copy(
                                settings = refreshed,
                                busy = false,
                                showEffectNotice = true,
                                feedbackMessage = successMsg,
                                feedbackTone = PillTone.SUCCESS
                            ),
                            refreshed
                        )
                    } else {
                        state.copy(
                            settings = refreshed,
                            busy = false,
                            feedbackMessage = result.userReadableError(),
                            feedbackTone = PillTone.DANGER
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        busy = false,
                        feedbackMessage = "还原 NTP 配置异常：${t.message ?: "未知错误"}",
                        feedbackTone = PillTone.DANGER
                    )
                }
            }
        }
    }

    fun resetAllNetworkSettings(strategy: ResetStrategy) {
        if (_uiState.value.busy) return
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true, feedbackMessage = null) }
            try {
                val result = settingsRepository.resetAllNetworkSettings(strategy)
                val refreshed = settingsRepository.loadNetworkSettings()
                val successMsg = when (strategy) {
                    ResetStrategy.CLEAR_TO_SYSTEM_DEFAULT -> "所有网络与时间设置已一键回退为官方默认。"
                    ResetStrategy.RESTORE_SNAPSHOT -> result.stdout.ifBlank {
                        "所有网络与时间设置已恢复至首次修改前的快照。"
                    }
                }
                _uiState.update { state ->
                    if (result.isSuccess) {
                        syncSelectionsWithSystem(
                            state.copy(
                                settings = refreshed,
                                busy = false,
                                showEffectNotice = true,
                                feedbackMessage = successMsg,
                                feedbackTone = PillTone.SUCCESS
                            ),
                            refreshed
                        )
                    } else {
                        state.copy(
                            settings = refreshed,
                            busy = false,
                            feedbackMessage = result.userReadableError(),
                            feedbackTone = PillTone.DANGER
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        busy = false,
                        feedbackMessage = "一键回退网络设置异常：${t.message ?: "未知错误"}",
                        feedbackTone = PillTone.DANGER
                    )
                }
            }
        }
    }

    fun rebootDevice() {
        if (_uiState.value.busy) return
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true, feedbackMessage = null) }
            try {
                val result = settingsRepository.rebootDevice()
                _uiState.update { state ->
                    if (result.isSuccess) {
                        state.copy(
                            busy = false,
                            feedbackMessage = "已发送重启指令，头显即将重启…",
                            feedbackTone = PillTone.INFO
                        )
                    } else {
                        state.copy(
                            busy = false,
                            feedbackMessage = result.userReadableError(),
                            feedbackTone = PillTone.DANGER
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        busy = false,
                        feedbackMessage = "下发重启指令异常：${t.message ?: "未知错误"}",
                        feedbackTone = PillTone.DANGER
                    )
                }
            }
        }
    }

    fun dismissFeedback() {
        _uiState.update { it.copy(feedbackMessage = null) }
    }

    fun dismissOtaFeedback() {
        _uiState.update { it.copy(otaFeedbackMessage = null) }
    }

    fun dismissEffectNotice() {
        _uiState.update { it.copy(showEffectNotice = false) }
    }

    private fun syncSelectionsWithSystem(
        state: NetworkUiState,
        loaded: NetworkSettingsState
    ): NetworkUiState {
        val currentMode = loaded.captivePortalMode.currentValue
        val currentHttp = loaded.captivePortalHttpUrl.currentValue
        val currentHttps = loaded.captivePortalHttpsUrl.currentValue

        val matchedPresetId = when {
            currentMode == "0" -> CaptivePortalPreset.DISABLE_DETECTION.id
            currentHttp != null || currentHttps != null -> {
                val matched = CaptivePortalPreset.entries.firstOrNull { preset ->
                    if (preset.httpUrl == null) return@firstOrNull false
                    val httpOk = currentHttp == null || preset.httpUrl == currentHttp
                    val httpsOk = currentHttps == null || preset.httpsUrl == currentHttps
                    httpOk && httpsOk
                }
                matched?.id ?: CUSTOM_PRESET_ID
            }
            else -> CaptivePortalPreset.XIAOMI.id
        }

        val updatedCustomHttp = if (matchedPresetId == CUSTOM_PRESET_ID && !currentHttp.isNullOrBlank()) {
            currentHttp
        } else {
            state.customHttpUrl
        }
        val updatedCustomHttps = if (matchedPresetId == CUSTOM_PRESET_ID && !currentHttps.isNullOrBlank()) {
            currentHttps
        } else {
            state.customHttpsUrl
        }

        val currentNtp = loaded.ntpServer.currentValue
        val matchedNtpId = when {
            currentNtp.isNullOrBlank() -> NtpPreset.ALIYUN.id
            else -> NtpPreset.entries.firstOrNull { it.host.equals(currentNtp, ignoreCase = true) }?.id
                ?: CUSTOM_NTP_ID
        }
        val updatedCustomNtp = if (matchedNtpId == CUSTOM_NTP_ID && !currentNtp.isNullOrBlank()) {
            currentNtp
        } else {
            state.customNtpHost
        }

        return state.copy(
            selectedPresetId = matchedPresetId,
            customHttpUrl = updatedCustomHttp,
            customHttpsUrl = updatedCustomHttps,
            selectedNtpId = matchedNtpId,
            customNtpHost = updatedCustomNtp
        )
    }

    class Factory(
        private val settingsRepository: SettingsRepository,
        private val networkTester: NetworkTester
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(NetworkViewModel::class.java)) {
                return NetworkViewModel(settingsRepository, networkTester) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }

    companion object {
        const val CUSTOM_PRESET_ID = "custom"
        const val CUSTOM_NTP_ID = "custom"
        const val DEFAULT_CUSTOM_HTTP_URL = "http://captive.v2ex.co/generate_204"
        const val DEFAULT_CUSTOM_HTTPS_URL = "https://captive.v2ex.co/generate_204"

        fun factory(
            settingsRepository: SettingsRepository,
            networkTester: NetworkTester
        ): ViewModelProvider.Factory = Factory(settingsRepository, networkTester)
    }
}

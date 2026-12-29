package com.questbox.app.ui.autostart

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.questbox.app.data.AppOpsRepository
import com.questbox.app.data.AppRepository
import com.questbox.app.domain.AppOpMode
import com.questbox.app.domain.InstalledAppInfo
import com.questbox.app.domain.ManagedAppOp
import com.questbox.app.ui.components.PillTone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class AutoStartUiState(
    val apps: List<InstalledAppInfo> = emptyList(),
    val baseFilteredApps: List<InstalledAppInfo> = emptyList(),
    val filteredApps: List<InstalledAppInfo> = emptyList(),
    val appOpsMap: Map<String, Map<ManagedAppOp, AppOpMode>> = emptyMap(),
    val failedPackages: Map<String, String> = emptyMap(),
    val loadingPackages: Set<String> = emptySet(),
    val isLoadingList: Boolean = false,
    val isScanningOps: Boolean = false,
    val scanProgressText: String? = null,
    val searchQuery: String = "",
    val filterBootCompletedOnly: Boolean = false,
    val filterRestrictedOnly: Boolean = false,
    val showSystemApps: Boolean = false,
    val expandedPackageName: String? = null,
    val feedbackMessage: String? = null,
    val feedbackTone: PillTone = PillTone.INFO
)

class AutoStartViewModel(
    private val appRepository: AppRepository,
    private val appOpsRepository: AppOpsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(AutoStartUiState())
    val uiState: StateFlow<AutoStartUiState> = _uiState.asStateFlow()

    private var scanJob: Job? = null

    init {
        refreshApps()
    }

    private fun updateState(transform: (AutoStartUiState) -> AutoStartUiState) {
        _uiState.update { prev ->
            val next = transform(prev)
            val baseChanged = next.apps !== prev.apps ||
                next.showSystemApps != prev.showSystemApps ||
                next.filterBootCompletedOnly != prev.filterBootCompletedOnly ||
                next.searchQuery != prev.searchQuery
            val restrictedChanged = baseChanged ||
                next.filterRestrictedOnly != prev.filterRestrictedOnly ||
                (next.filterRestrictedOnly && next.appOpsMap !== prev.appOpsMap)

            if (!baseChanged && !restrictedChanged) {
                next
            } else {
                val base = if (baseChanged) {
                    val query = next.searchQuery.trim()
                    next.apps.filter { app ->
                        val matchesSystem = next.showSystemApps || !app.isSystemApp
                        val matchesBoot = !next.filterBootCompletedOnly || app.hasBootCompletedPermission
                        val matchesQuery = query.isEmpty() ||
                            app.appName.contains(query, ignoreCase = true) ||
                            app.packageName.contains(query, ignoreCase = true)
                        matchesSystem && matchesBoot && matchesQuery
                    }
                } else {
                    next.baseFilteredApps
                }
                val filtered = if (!next.filterRestrictedOnly) {
                    base
                } else {
                    base.filter { app ->
                        next.appOpsMap[app.packageName]?.values?.any { it.isRestricted } == true
                    }
                }
                next.copy(
                    baseFilteredApps = base,
                    filteredApps = filtered
                )
            }
        }
    }

    fun refreshApps() {
        viewModelScope.launch {
            updateState { it.copy(isLoadingList = true) }
            try {
                val loaded = appRepository.loadInstalledApps()
                updateState { state ->
                    val expandedStillExists = state.expandedPackageName?.takeIf { pkg ->
                        loaded.any { it.packageName == pkg }
                    }
                    state.copy(
                        apps = loaded,
                        isLoadingList = false,
                        expandedPackageName = expandedStillExists
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                updateState {
                    it.copy(
                        isLoadingList = false,
                        feedbackMessage = "读取应用列表失败：${t.message ?: "未知错误"}",
                        feedbackTone = PillTone.DANGER
                    )
                }
            }
        }
    }

    fun updateSearchQuery(query: String) {
        updateState { it.copy(searchQuery = query) }
    }

    fun toggleBootCompletedFilter() {
        updateState { it.copy(filterBootCompletedOnly = !it.filterBootCompletedOnly) }
    }

    fun toggleShowSystemApps() {
        updateState { state ->
            val nextShow = !state.showSystemApps
            val nextExpanded = if (nextShow) {
                state.expandedPackageName
            } else {
                val expandedIsSystem = state.expandedPackageName?.let { pkg ->
                    state.apps.any { it.packageName == pkg && it.isSystemApp }
                } == true
                if (expandedIsSystem) null else state.expandedPackageName
            }
            state.copy(
                showSystemApps = nextShow,
                expandedPackageName = nextExpanded
            )
        }
    }

    fun toggleRestrictedFilter(l3Ready: Boolean) {
        val turningOn = !_uiState.value.filterRestrictedOnly
        if (turningOn && !l3Ready) {
            updateState {
                it.copy(
                    feedbackMessage = "需要激活 Shizuku (L3) 才能扫描并筛选已限制后台的应用。",
                    feedbackTone = PillTone.WARNING
                )
            }
            return
        }

        updateState { it.copy(filterRestrictedOnly = turningOn) }

        if (turningOn) {
            val current = _uiState.value
            val hasUnscannedVisible = current.baseFilteredApps.any { it.packageName !in current.appOpsMap }
            if (hasUnscannedVisible && !current.isScanningOps) {
                scanVisibleAppOps(l3Ready = true)
            }
        }
    }

    fun toggleExpandApp(packageName: String, l3Ready: Boolean) {
        val currentlyExpanded = _uiState.value.expandedPackageName == packageName
        val nextExpanded = if (currentlyExpanded) null else packageName
        updateState { it.copy(expandedPackageName = nextExpanded) }

        if (nextExpanded != null && l3Ready) {
            val state = _uiState.value
            if (nextExpanded !in state.appOpsMap && nextExpanded !in state.loadingPackages) {
                loadAppOps(nextExpanded)
            }
        }
    }

    fun loadAppOps(packageName: String, showErrorBanner: Boolean = true) {
        viewModelScope.launch {
            updateState {
                it.copy(
                    loadingPackages = it.loadingPackages + packageName,
                    failedPackages = it.failedPackages - packageName
                )
            }
            try {
                val (modes, result) = appOpsRepository.queryAppOps(packageName)
                updateState { state ->
                    val updatedMap = if (result.isSuccess) {
                        state.appOpsMap + (packageName to modes)
                    } else {
                        state.appOpsMap
                    }
                    val updatedFailed = if (result.isSuccess) {
                        state.failedPackages - packageName
                    } else {
                        state.failedPackages + (packageName to result.userReadableError())
                    }
                    state.copy(
                        appOpsMap = updatedMap,
                        failedPackages = updatedFailed,
                        loadingPackages = state.loadingPackages - packageName,
                        feedbackMessage = if (!result.isSuccess && showErrorBanner) {
                            result.userReadableError()
                        } else {
                            state.feedbackMessage
                        },
                        feedbackTone = if (!result.isSuccess && showErrorBanner) {
                            PillTone.DANGER
                        } else {
                            state.feedbackTone
                        }
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val err = "读取 AppOps 失败：${t.message ?: "未知错误"}"
                updateState { state ->
                    state.copy(
                        loadingPackages = state.loadingPackages - packageName,
                        failedPackages = state.failedPackages + (packageName to err),
                        feedbackMessage = if (showErrorBanner) err else state.feedbackMessage,
                        feedbackTone = if (showErrorBanner) PillTone.DANGER else state.feedbackTone
                    )
                }
            }
        }
    }

    fun scanVisibleAppOps(l3Ready: Boolean) {
        if (!l3Ready) {
            updateState {
                it.copy(
                    feedbackMessage = "请先激活 Shizuku (L3) 后再扫描当前列表的 AppOps 限制状态。",
                    feedbackTone = PillTone.WARNING
                )
            }
            return
        }

        scanJob?.cancel()
        lateinit var currentJob: Job
        currentJob = viewModelScope.launch {
            val targets = _uiState.value.baseFilteredApps
            if (targets.isEmpty()) {
                updateState {
                    it.copy(
                        isScanningOps = false,
                        scanProgressText = null,
                        feedbackMessage = "当前筛选条件下没有可扫描的应用。",
                        feedbackTone = PillTone.INFO
                    )
                }
                return@launch
            }

            updateState {
                it.copy(
                    isScanningOps = true,
                    scanProgressText = "正在扫描 0 / ${targets.size}..."
                )
            }

            var failureCount = 0
            var firstFailureDetail: String? = null
            var abortedError: String? = null

            try {
                for ((index, app) in targets.withIndex()) {
                    updateState {
                        it.copy(scanProgressText = "正在扫描 ${index + 1} / ${targets.size}...")
                    }

                    val (modes, result) = appOpsRepository.queryAppOps(app.packageName)
                    if (result.isSuccess) {
                        // Merge incrementally so concurrent single-app mutations are never clobbered
                        updateState {
                            it.copy(
                                appOpsMap = it.appOpsMap + (app.packageName to modes),
                                failedPackages = it.failedPackages - app.packageName
                            )
                        }
                    } else {
                        val error = result.userReadableError()
                        if (error.contains("Shizuku", ignoreCase = true)) {
                            abortedError = error
                            break
                        }
                        failureCount++
                        if (firstFailureDetail == null) {
                            firstFailureDetail = "${app.appName} (${app.packageName}): $error"
                        }
                    }
                }

                if (abortedError != null) {
                    updateState {
                        it.copy(
                            isScanningOps = false,
                            scanProgressText = null,
                            feedbackMessage = abortedError,
                            feedbackTone = PillTone.DANGER
                        )
                    }
                } else {
                    val latestMap = _uiState.value.appOpsMap
                    val restrictedCount = targets.count { app ->
                        latestMap[app.packageName]?.values?.any { it.isRestricted } == true
                    }
                    val summary = if (failureCount > 0) {
                        "已完成扫描：共发现 $restrictedCount 个已限制后台的应用（$failureCount 个应用读取失败，如 $firstFailureDetail）。"
                    } else {
                        "已完成扫描：在 ${targets.size} 个应用中发现 $restrictedCount 个已限制后台的应用。"
                    }
                    updateState {
                        it.copy(
                            isScanningOps = false,
                            scanProgressText = null,
                            feedbackMessage = summary,
                            feedbackTone = if (failureCount > 0) PillTone.WARNING else PillTone.SUCCESS
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                updateState {
                    it.copy(
                        isScanningOps = false,
                        scanProgressText = null,
                        feedbackMessage = "批量扫描 AppOps 异常：${t.message ?: "未知错误"}",
                        feedbackTone = PillTone.DANGER
                    )
                }
            } finally {
                if (scanJob === currentJob) {
                    updateState {
                        if (it.isScanningOps) {
                            it.copy(isScanningOps = false, scanProgressText = null)
                        } else {
                            it
                        }
                    }
                }
            }
        }
        scanJob = currentJob
    }

    fun setSingleAppOp(app: InstalledAppInfo, op: ManagedAppOp, mode: AppOpMode) {
        if (app.packageName in _uiState.value.loadingPackages) return
        if (app.isProtected) {
            updateState {
                it.copy(
                    feedbackMessage = "受保护的系统核心组件，禁止限制后台运行以防系统异常",
                    feedbackTone = PillTone.WARNING
                )
            }
            return
        }

        viewModelScope.launch {
            updateState { it.copy(loadingPackages = it.loadingPackages + app.packageName) }
            try {
                val result = appOpsRepository.setAppOp(app.packageName, op, mode)
                val (refreshedModes, queryResult) = if (result.isSuccess) {
                    appOpsRepository.queryAppOps(app.packageName)
                } else {
                    emptyMap<ManagedAppOp, AppOpMode>() to result
                }

                updateState { state ->
                    val newMap = if (result.isSuccess && queryResult.isSuccess) {
                        state.appOpsMap + (app.packageName to refreshedModes)
                    } else {
                        state.appOpsMap
                    }

                    val (msg, tone) = when {
                        !result.isSuccess -> result.userReadableError() to PillTone.DANGER
                        !queryResult.isSuccess -> "已下发将「${app.appName}」的${op.title}设为「${mode.displayName}」，但状态回读失败，请点击刷新确认。" to PillTone.WARNING
                        op == ManagedAppOp.BOOT_COMPLETED && result.stdout.isNotBlank() ->
                            result.stdout to PillTone.SUCCESS
                        else -> "已将「${app.appName}」的${op.title}设为「${mode.displayName}」" to PillTone.SUCCESS
                    }

                    state.copy(
                        appOpsMap = newMap,
                        loadingPackages = state.loadingPackages - app.packageName,
                        feedbackMessage = msg,
                        feedbackTone = tone
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                updateState { state ->
                    state.copy(
                        loadingPackages = state.loadingPackages - app.packageName,
                        feedbackMessage = "修改 AppOps 异常：${t.message ?: "未知错误"}",
                        feedbackTone = PillTone.DANGER
                    )
                }
            }
        }
    }

    fun applyStrictRestrict(app: InstalledAppInfo) {
        if (app.packageName in _uiState.value.loadingPackages) return
        if (app.isProtected) {
            updateState {
                it.copy(
                    feedbackMessage = "受保护的系统核心组件，禁止限制后台运行以防系统异常",
                    feedbackTone = PillTone.WARNING
                )
            }
            return
        }

        viewModelScope.launch {
            updateState { it.copy(loadingPackages = it.loadingPackages + app.packageName) }
            try {
                val result = appOpsRepository.applyStrictRestrict(app.packageName)
                val (refreshedModes, queryResult) = appOpsRepository.queryAppOps(app.packageName)

                updateState { state ->
                    val newMap = if (queryResult.isSuccess) {
                        state.appOpsMap + (app.packageName to refreshedModes)
                    } else {
                        state.appOpsMap
                    }

                    val (msg, tone) = when {
                        !result.isSuccess -> result.userReadableError() to PillTone.DANGER
                        !queryResult.isSuccess -> "已下发严格后台限制，但状态回读失败，请点击刷新确认。" to PillTone.WARNING
                        else -> result.stdout.ifBlank {
                            "已对「${app.appName}」应用一键严格后台限制，随时可点击「恢复默认允许」回退。"
                        } to PillTone.SUCCESS
                    }

                    state.copy(
                        appOpsMap = newMap,
                        loadingPackages = state.loadingPackages - app.packageName,
                        feedbackMessage = msg,
                        feedbackTone = tone
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                updateState { state ->
                    state.copy(
                        loadingPackages = state.loadingPackages - app.packageName,
                        feedbackMessage = "应用严格后台限制异常：${t.message ?: "未知错误"}",
                        feedbackTone = PillTone.DANGER
                    )
                }
            }
        }
    }

    fun resetAllToDefault(app: InstalledAppInfo) {
        if (app.packageName in _uiState.value.loadingPackages) return
        if (app.isProtected) {
            updateState {
                it.copy(
                    feedbackMessage = "受保护的系统核心组件，禁止修改后台策略",
                    feedbackTone = PillTone.WARNING
                )
            }
            return
        }

        viewModelScope.launch {
            updateState { it.copy(loadingPackages = it.loadingPackages + app.packageName) }
            try {
                val result = appOpsRepository.resetAllAppOpsToDefault(app.packageName)
                val (refreshedModes, queryResult) = appOpsRepository.queryAppOps(app.packageName)

                updateState { state ->
                    val newMap = if (queryResult.isSuccess) {
                        state.appOpsMap + (app.packageName to refreshedModes)
                    } else {
                        state.appOpsMap
                    }

                    val (msg, tone) = when {
                        !result.isSuccess -> result.userReadableError() to PillTone.DANGER
                        !queryResult.isSuccess -> "已下发恢复默认允许，但状态回读失败，请点击刷新确认。" to PillTone.WARNING
                        else -> result.stdout.ifBlank {
                            "已将「${app.appName}」的全部后台与自启规则恢复为默认允许。"
                        } to PillTone.SUCCESS
                    }

                    state.copy(
                        appOpsMap = newMap,
                        loadingPackages = state.loadingPackages - app.packageName,
                        feedbackMessage = msg,
                        feedbackTone = tone
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                updateState { state ->
                    state.copy(
                        loadingPackages = state.loadingPackages - app.packageName,
                        feedbackMessage = "恢复默认策略异常：${t.message ?: "未知错误"}",
                        feedbackTone = PillTone.DANGER
                    )
                }
            }
        }
    }

    fun dismissFeedback() {
        updateState { it.copy(feedbackMessage = null) }
    }

    companion object {
        fun factory(
            appRepository: AppRepository,
            appOpsRepository: AppOpsRepository
        ): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    if (modelClass.isAssignableFrom(AutoStartViewModel::class.java)) {
                        return AutoStartViewModel(appRepository, appOpsRepository) as T
                    }
                    throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
                }
            }
        }
    }
}

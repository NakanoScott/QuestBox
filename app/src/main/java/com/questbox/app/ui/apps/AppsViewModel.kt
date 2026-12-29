package com.questbox.app.ui.apps

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.questbox.app.data.AppRepository
import com.questbox.app.domain.AppCategory
import com.questbox.app.domain.InstalledAppInfo
import com.questbox.app.ui.components.PillTone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class AppsUiState(
    val allApps: List<InstalledAppInfo> = emptyList(),
    val categoryCounts: Map<AppCategory, Int> = emptyMap(),
    val filteredApps: List<InstalledAppInfo> = emptyList(),
    val selectedApps: List<InstalledAppInfo> = emptyList(),
    val isLoading: Boolean = true,
    val busy: Boolean = false,
    val selectedCategory: AppCategory = AppCategory.SIDELOADED_2D,
    val showSystemApps: Boolean = false,
    val searchQuery: String = "",
    val expandedPackageName: String? = null,
    val batchSelectMode: Boolean = false,
    val selectedPackages: Set<String> = emptySet(),
    val feedbackMessage: String? = null,
    val feedbackTone: PillTone = PillTone.INFO,
    val detailsFallbackPackage: String? = null,
    val detailsFallbackReason: String? = null
)

class AppsViewModel(
    private val appRepository: AppRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(AppsUiState())
    val uiState: StateFlow<AppsUiState> = _uiState.asStateFlow()

    private var pendingResumeRefresh = false

    init {
        refreshApps()
    }

    private fun updateState(transform: (AppsUiState) -> AppsUiState) {
        _uiState.update { prev ->
            val next = transform(prev)
            val appsChanged = next.allApps !== prev.allApps
            val showSystemChanged = next.showSystemApps != prev.showSystemApps
            val filterChanged = appsChanged ||
                showSystemChanged ||
                next.selectedCategory != prev.selectedCategory ||
                next.searchQuery != prev.searchQuery
            val selectionChanged = appsChanged || next.selectedPackages != prev.selectedPackages

            if (!appsChanged && !filterChanged && !selectionChanged) {
                next
            } else {
                val counts = if (appsChanged || showSystemChanged) {
                    EnumMapHelper.countByCategory(next.allApps, next.showSystemApps)
                } else {
                    next.categoryCounts
                }
                val filtered = if (filterChanged) {
                    computeFilteredApps(
                        allApps = next.allApps,
                        selectedCategory = next.selectedCategory,
                        showSystemApps = next.showSystemApps,
                        searchQuery = next.searchQuery
                    )
                } else {
                    next.filteredApps
                }
                val selected = if (selectionChanged) {
                    if (next.selectedPackages.isEmpty()) {
                        emptyList()
                    } else {
                        next.allApps.filter { it.packageName in next.selectedPackages && !it.isProtected }
                    }
                } else {
                    next.selectedApps
                }
                next.copy(
                    categoryCounts = counts,
                    filteredApps = filtered,
                    selectedApps = selected
                )
            }
        }
    }

    private fun computeFilteredApps(
        allApps: List<InstalledAppInfo>,
        selectedCategory: AppCategory,
        showSystemApps: Boolean,
        searchQuery: String
    ): List<InstalledAppInfo> {
        if (selectedCategory == AppCategory.SYSTEM && !showSystemApps) {
            return emptyList()
        }
        val query = searchQuery.trim()
        return allApps.filter { app ->
            if (!showSystemApps && app.isSystemApp) {
                return@filter false
            }
            app.primaryCategory == selectedCategory && (
                query.isEmpty() ||
                    app.appName.contains(query, ignoreCase = true) ||
                    app.packageName.contains(query, ignoreCase = true)
                )
        }
    }

    private object EnumMapHelper {
        fun countByCategory(
            apps: List<InstalledAppInfo>,
            showSystemApps: Boolean
        ): Map<AppCategory, Int> {
            val counts = HashMap<AppCategory, Int>(AppCategory.entries.size)
            for (cat in AppCategory.entries) {
                counts[cat] = 0
            }
            for (app in apps) {
                if (!showSystemApps && app.isSystemApp) continue
                val cat = app.primaryCategory
                counts[cat] = (counts[cat] ?: 0) + 1
            }
            return counts
        }
    }

    fun onHostResume() {
        if (pendingResumeRefresh) {
            pendingResumeRefresh = false
            refreshApps()
        }
    }

    fun refreshApps() {
        viewModelScope.launch {
            updateState { it.copy(isLoading = true) }
            try {
                val apps = appRepository.loadInstalledApps()
                val validSelectablePackages = apps
                    .filterNot { it.isProtected }
                    .map { it.packageName }
                    .toSet()
                val allPackageNames = apps.map { it.packageName }.toSet()

                updateState { state ->
                    state.copy(
                        allApps = apps,
                        isLoading = false,
                        selectedPackages = state.selectedPackages.intersect(validSelectablePackages),
                        expandedPackageName = state.expandedPackageName?.takeIf { it in allPackageNames }
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                updateState {
                    it.copy(
                        isLoading = false,
                        feedbackMessage = "扫描已安装应用失败：${t.message ?: "未知错误"}",
                        feedbackTone = PillTone.DANGER
                    )
                }
            }
        }
    }

    fun selectCategory(category: AppCategory) {
        if (category == AppCategory.SYSTEM && !_uiState.value.showSystemApps) return
        updateState { it.copy(selectedCategory = category) }
    }

    fun setShowSystemApps(show: Boolean) {
        updateState { state ->
            val nextCategory = if (!show && state.selectedCategory == AppCategory.SYSTEM) {
                AppCategory.SIDELOADED_2D
            } else {
                state.selectedCategory
            }
            val nextSelected = if (show) {
                state.selectedPackages
            } else {
                val systemPkgs = state.allApps
                    .filter { it.isSystemApp }
                    .map { it.packageName }
                    .toSet()
                state.selectedPackages - systemPkgs
            }
            val nextExpanded = if (show) {
                state.expandedPackageName
            } else {
                val expandedIsSystem = state.expandedPackageName?.let { pkg ->
                    state.allApps.any { it.packageName == pkg && it.isSystemApp }
                } == true
                if (expandedIsSystem) null else state.expandedPackageName
            }
            state.copy(
                showSystemApps = show,
                selectedCategory = nextCategory,
                selectedPackages = nextSelected,
                expandedPackageName = nextExpanded
            )
        }
    }

    fun updateSearchQuery(query: String) {
        updateState { it.copy(searchQuery = query) }
    }

    fun toggleExpanded(packageName: String) {
        updateState { state ->
            state.copy(
                expandedPackageName = if (state.expandedPackageName == packageName) null else packageName
            )
        }
    }

    fun setBatchSelectMode(enabled: Boolean) {
        updateState { state ->
            state.copy(
                batchSelectMode = enabled,
                selectedPackages = if (enabled) state.selectedPackages else emptySet(),
                expandedPackageName = if (enabled) null else state.expandedPackageName
            )
        }
    }

    fun togglePackageSelection(app: InstalledAppInfo) {
        if (app.isProtected) {
            updateState {
                it.copy(
                    feedbackMessage = "「${app.appName}」属于受保护的系统核心组件，严禁选中或卸载。",
                    feedbackTone = PillTone.WARNING
                )
            }
            return
        }
        updateState { state ->
            val next = if (app.packageName in state.selectedPackages) {
                state.selectedPackages - app.packageName
            } else {
                state.selectedPackages + app.packageName
            }
            state.copy(selectedPackages = next)
        }
    }

    fun clearSelection() {
        updateState { it.copy(selectedPackages = emptySet()) }
    }

    fun launchApp(app: InstalledAppInfo) {
        val result = appRepository.launchApp(app.packageName)
        updateState { state ->
            if (result.isSuccess) {
                state.copy(
                    feedbackMessage = "正在启动「${app.appName}」…",
                    feedbackTone = PillTone.INFO
                )
            } else {
                state.copy(
                    feedbackMessage = result.userReadableError(),
                    feedbackTone = PillTone.DANGER
                )
            }
        }
    }

    fun uninstallAppL1(app: InstalledAppInfo) {
        if (app.isProtected) {
            updateState {
                it.copy(
                    feedbackMessage = "「${app.appName}」是受保护的系统核心组件，禁止卸载。",
                    feedbackTone = PillTone.WARNING
                )
            }
            return
        }

        val result = appRepository.requestUninstallL1(app.packageName)
        if (result.isSuccess) {
            pendingResumeRefresh = true
        }
        updateState { state ->
            if (result.isSuccess) {
                state.copy(
                    feedbackMessage = "已调起「${app.appName}」的系统卸载弹窗，返回后将自动刷新应用列表。",
                    feedbackTone = PillTone.INFO
                )
            } else {
                state.copy(
                    feedbackMessage = result.userReadableError(),
                    feedbackTone = PillTone.DANGER
                )
            }
        }
    }

    fun uninstallAppL3(app: InstalledAppInfo) {
        if (_uiState.value.busy) return
        if (app.isProtected) {
            updateState {
                it.copy(
                    feedbackMessage = "「${app.appName}」是受保护的系统核心组件，禁止静默卸载。",
                    feedbackTone = PillTone.WARNING
                )
            }
            return
        }

        viewModelScope.launch {
            updateState { it.copy(busy = true, feedbackMessage = null) }
            try {
                val resultMap = appRepository.batchUninstallL3(listOf(app.packageName))
                val result = resultMap[app.packageName]
                if (result != null && result.isSuccess) {
                    updateState {
                        it.copy(
                            busy = false,
                            expandedPackageName = null,
                            feedbackMessage = "已通过 Shizuku 静默卸载「${app.appName}」。",
                            feedbackTone = PillTone.SUCCESS
                        )
                    }
                    refreshApps()
                } else {
                    updateState {
                        it.copy(
                            busy = false,
                            feedbackMessage = result?.userReadableError() ?: "静默卸载失败：未知错误",
                            feedbackTone = PillTone.DANGER
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                updateState {
                    it.copy(
                        busy = false,
                        feedbackMessage = "静默卸载异常：${t.message ?: "未知错误"}",
                        feedbackTone = PillTone.DANGER
                    )
                }
            }
        }
    }

    fun batchUninstallSelectedL3() {
        val currentState = _uiState.value
        if (currentState.busy) return

        val targets = currentState.selectedApps.filterNot { it.isProtected }
        if (targets.isEmpty()) {
            updateState {
                it.copy(
                    feedbackMessage = "当前没有可卸载的已选应用。",
                    feedbackTone = PillTone.WARNING
                )
            }
            return
        }

        viewModelScope.launch {
            updateState { it.copy(busy = true, feedbackMessage = null) }
            try {
                val results = appRepository.batchUninstallL3(targets.map { it.packageName })
                val succeeded = results.count { it.value.isSuccess }
                val failedEntries = results.entries.filterNot { it.value.isSuccess }

                val (message, tone) = if (failedEntries.isEmpty()) {
                    "批量静默卸载完成：已成功卸载 $succeeded 个应用。" to PillTone.SUCCESS
                } else {
                    val failureDetails = failedEntries.joinToString("\n") { (pkg, res) ->
                        "• $pkg：${res.userReadableError()}"
                    }
                    val summary = "批量卸载完成：成功 $succeeded 个，失败 ${failedEntries.size} 个：\n$failureDetails"
                    summary to PillTone.DANGER
                }

                updateState {
                    it.copy(
                        busy = false,
                        batchSelectMode = false,
                        selectedPackages = emptySet(),
                        feedbackMessage = message,
                        feedbackTone = tone
                    )
                }
                refreshApps()
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                updateState {
                    it.copy(
                        busy = false,
                        feedbackMessage = "批量卸载异常：${t.message ?: "未知错误"}",
                        feedbackTone = PillTone.DANGER
                    )
                }
            }
        }
    }

    fun freezeApp(app: InstalledAppInfo) {
        if (_uiState.value.busy) return
        if (app.isProtected) {
            updateState {
                it.copy(
                    feedbackMessage = "「${app.appName}」是受保护的系统核心组件，禁止冻结。",
                    feedbackTone = PillTone.WARNING
                )
            }
            return
        }

        viewModelScope.launch {
            updateState { it.copy(busy = true, feedbackMessage = null) }
            try {
                val result = appRepository.freezeApp(app.packageName)
                if (result.isSuccess) {
                    updateState {
                        it.copy(
                            busy = false,
                            feedbackMessage = "已冻结「${app.appName}」，可在「已冻结应用」分类中随时解冻。",
                            feedbackTone = PillTone.SUCCESS
                        )
                    }
                    refreshApps()
                } else {
                    updateState {
                        it.copy(
                            busy = false,
                            feedbackMessage = result.userReadableError(),
                            feedbackTone = PillTone.DANGER
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                updateState {
                    it.copy(
                        busy = false,
                        feedbackMessage = "冻结应用异常：${t.message ?: "未知错误"}",
                        feedbackTone = PillTone.DANGER
                    )
                }
            }
        }
    }

    fun unfreezeApp(app: InstalledAppInfo) {
        if (_uiState.value.busy) return
        viewModelScope.launch {
            updateState { it.copy(busy = true, feedbackMessage = null) }
            try {
                val result = appRepository.unfreezeApp(app.packageName)
                if (result.isSuccess) {
                    updateState {
                        it.copy(
                            busy = false,
                            feedbackMessage = "已解冻「${app.appName}」，应用已恢复正常可用状态。",
                            feedbackTone = PillTone.SUCCESS
                        )
                    }
                    refreshApps()
                } else {
                    updateState {
                        it.copy(
                            busy = false,
                            feedbackMessage = result.userReadableError(),
                            feedbackTone = PillTone.DANGER
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                updateState {
                    it.copy(
                        busy = false,
                        feedbackMessage = "解冻应用异常：${t.message ?: "未知错误"}",
                        feedbackTone = PillTone.DANGER
                    )
                }
            }
        }
    }

    fun openNativeAppDetails(app: InstalledAppInfo) {
        val result = appRepository.openNativeAppDetails(app.packageName)
        if (result.isSuccess) {
            updateState {
                it.copy(
                    detailsFallbackPackage = null,
                    detailsFallbackReason = null,
                    feedbackMessage = "已尝试打开「${app.appName}」的系统原生详情页。",
                    feedbackTone = PillTone.INFO
                )
            }
        } else {
            updateState {
                it.copy(
                    detailsFallbackPackage = app.packageName,
                    detailsFallbackReason = result.userReadableError(),
                    feedbackMessage = null
                )
            }
        }
    }

    fun dismissDetailsFallback() {
        updateState {
            it.copy(
                detailsFallbackPackage = null,
                detailsFallbackReason = null
            )
        }
    }

    fun dismissFeedback() {
        updateState { it.copy(feedbackMessage = null) }
    }

    class Factory(
        private val appRepository: AppRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(AppsViewModel::class.java)) {
                return AppsViewModel(appRepository) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }

    companion object {
        fun factory(appRepository: AppRepository): ViewModelProvider.Factory =
            Factory(appRepository)
    }
}

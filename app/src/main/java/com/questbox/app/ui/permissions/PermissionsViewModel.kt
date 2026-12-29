package com.questbox.app.ui.permissions

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.questbox.app.data.AppRepository
import com.questbox.app.data.PermissionManagerRepository
import com.questbox.app.domain.AppPermissionItem
import com.questbox.app.domain.InstalledAppInfo
import com.questbox.app.ui.components.PillTone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class PermissionsUiState(
    val apps: List<InstalledAppInfo> = emptyList(),
    val filteredApps: List<InstalledAppInfo> = emptyList(),
    val selectedApp: InstalledAppInfo? = null,
    val permissions: List<AppPermissionItem> = emptyList(),
    val groupedPermissions: Map<String, List<AppPermissionItem>> = emptyMap(),
    val grantedPermissionsCount: Int = 0,
    val permissionsLoadError: String? = null,
    val isLoadingApps: Boolean = false,
    val isLoadingPermissions: Boolean = false,
    val searchQuery: String = "",
    val showSystemApps: Boolean = false,
    val mutatingPermission: String? = null,
    val feedbackMessage: String? = null,
    val feedbackTone: PillTone = PillTone.INFO,
    val showL1DegradedDialog: Boolean = false,
    val l1PromptPermissionLabel: String? = null
)

class PermissionsViewModel(
    private val appRepository: AppRepository,
    private val permissionRepository: PermissionManagerRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(PermissionsUiState())
    val uiState: StateFlow<PermissionsUiState> = _uiState.asStateFlow()

    private var pendingPackageName: String? = null
    private var permissionLoadJob: Job? = null

    init {
        refreshApps()
    }

    private fun updateState(transform: (PermissionsUiState) -> PermissionsUiState) {
        _uiState.update { prev ->
            val next = transform(prev)
            val appsChanged = next.apps !== prev.apps ||
                next.showSystemApps != prev.showSystemApps ||
                next.searchQuery != prev.searchQuery
            val permsChanged = next.permissions !== prev.permissions

            if (!appsChanged && !permsChanged) {
                next
            } else {
                val filtered = if (appsChanged) {
                    val query = next.searchQuery.trim()
                    next.apps.filter { app ->
                        val matchesSystem = next.showSystemApps || !app.isSystemApp
                        val matchesQuery = query.isEmpty() ||
                            app.appName.contains(query, ignoreCase = true) ||
                            app.packageName.contains(query, ignoreCase = true)
                        matchesSystem && matchesQuery
                    }
                } else {
                    next.filteredApps
                }
                val grouped = if (permsChanged) {
                    next.permissions.groupBy { it.category }
                } else {
                    next.groupedPermissions
                }
                val grantedCount = if (permsChanged) {
                    next.permissions.count { it.isGranted }
                } else {
                    next.grantedPermissionsCount
                }
                next.copy(
                    filteredApps = filtered,
                    groupedPermissions = grouped,
                    grantedPermissionsCount = grantedCount
                )
            }
        }
    }

    fun refreshApps() {
        viewModelScope.launch {
            updateState { it.copy(isLoadingApps = true) }
            try {
                val loaded = appRepository.loadInstalledApps()
                val targetPackage = pendingPackageName ?: _uiState.value.selectedApp?.packageName
                val matchedApp = targetPackage?.let { pkg -> loaded.find { it.packageName == pkg } }

                val hadPending = pendingPackageName != null
                pendingPackageName = null

                updateState { state ->
                    val shouldShowSystem = if (matchedApp != null && matchedApp.isSystemApp && hadPending) {
                        true
                    } else {
                        state.showSystemApps
                    }
                    state.copy(
                        apps = loaded,
                        selectedApp = matchedApp,
                        showSystemApps = shouldShowSystem,
                        isLoadingApps = false,
                        permissions = if (matchedApp == null) emptyList() else state.permissions,
                        feedbackMessage = if (hadPending && matchedApp == null && targetPackage != null) {
                            "未找到目标应用：$targetPackage"
                        } else {
                            state.feedbackMessage
                        },
                        feedbackTone = if (hadPending && matchedApp == null) {
                            PillTone.WARNING
                        } else {
                            state.feedbackTone
                        }
                    )
                }

                if (matchedApp != null) {
                    loadPermissions(matchedApp.packageName)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                updateState {
                    it.copy(
                        isLoadingApps = false,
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

    fun toggleShowSystemApps() {
        val nextShow = !_uiState.value.showSystemApps
        val selectedIsSystem = _uiState.value.selectedApp?.isSystemApp == true
        if (!nextShow && selectedIsSystem) {
            permissionLoadJob?.cancel()
        }
        updateState { state ->
            if (!nextShow && state.selectedApp?.isSystemApp == true) {
                state.copy(
                    showSystemApps = false,
                    selectedApp = null,
                    permissions = emptyList(),
                    permissionsLoadError = null,
                    isLoadingPermissions = false,
                    mutatingPermission = null,
                    showL1DegradedDialog = false
                )
            } else {
                state.copy(showSystemApps = nextShow)
            }
        }
    }

    fun selectApp(app: InstalledAppInfo) {
        pendingPackageName = null
        updateState {
            it.copy(
                selectedApp = app,
                permissions = emptyList(),
                permissionsLoadError = null,
                mutatingPermission = null,
                showL1DegradedDialog = false
            )
        }
        loadPermissions(app.packageName)
    }

    fun clearSelection() {
        pendingPackageName = null
        permissionLoadJob?.cancel()
        updateState {
            it.copy(
                selectedApp = null,
                permissions = emptyList(),
                permissionsLoadError = null,
                isLoadingPermissions = false,
                mutatingPermission = null,
                showL1DegradedDialog = false
            )
        }
    }

    fun selectPackageByName(packageName: String) {
        val currentState = _uiState.value
        val existing = currentState.apps.find { it.packageName == packageName }
        if (existing != null) {
            if (existing.isSystemApp && !currentState.showSystemApps) {
                updateState { it.copy(showSystemApps = true) }
            }
            selectApp(existing)
        } else {
            pendingPackageName = packageName
            if (!currentState.isLoadingApps) {
                refreshApps()
            }
        }
    }

    fun refreshSelectedAppPermissions() {
        val pkg = _uiState.value.selectedApp?.packageName ?: return
        loadPermissions(pkg)
    }

    private fun loadPermissions(packageName: String) {
        permissionLoadJob?.cancel()
        permissionLoadJob = viewModelScope.launch {
            updateState { it.copy(isLoadingPermissions = true, permissionsLoadError = null) }
            try {
                val result = permissionRepository.getAppPermissions(packageName)
                updateState { state ->
                    if (state.selectedApp?.packageName != packageName) {
                        state
                    } else if (result.isSuccess) {
                        state.copy(
                            permissions = result.getOrDefault(emptyList()),
                            permissionsLoadError = null,
                            isLoadingPermissions = false
                        )
                    } else {
                        val err = result.exceptionOrNull()?.message ?: "读取权限列表失败"
                        state.copy(
                            permissionsLoadError = err,
                            isLoadingPermissions = false,
                            feedbackMessage = err,
                            feedbackTone = PillTone.DANGER
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val err = "读取权限列表失败：${t.message ?: "未知错误"}"
                updateState { state ->
                    if (state.selectedApp?.packageName != packageName) {
                        state
                    } else {
                        state.copy(
                            permissionsLoadError = err,
                            isLoadingPermissions = false,
                            feedbackMessage = err,
                            feedbackTone = PillTone.DANGER
                        )
                    }
                }
            }
        }
    }

    fun onPermissionToggle(
        item: AppPermissionItem,
        targetGrant: Boolean,
        l3Ready: Boolean
    ) {
        if (_uiState.value.mutatingPermission != null) return
        val app = _uiState.value.selectedApp ?: return

        if (app.isProtected) {
            updateState {
                it.copy(
                    feedbackMessage = "受保护的系统核心组件，权限为只读状态，禁止直接修改。",
                    feedbackTone = PillTone.WARNING
                )
            }
            return
        }

        if (!l3Ready) {
            updateState {
                it.copy(
                    showL1DegradedDialog = true,
                    l1PromptPermissionLabel = item.label
                )
            }
            return
        }

        viewModelScope.launch {
            updateState { it.copy(mutatingPermission = item.permissionName) }
            try {
                val result = permissionRepository.setPermissionGranted(app.packageName, item, targetGrant)
                val refreshResult = permissionRepository.getAppPermissions(app.packageName)

                updateState { state ->
                    val stillSameApp = state.selectedApp?.packageName == app.packageName
                    val actionText = if (targetGrant) "已允许" else "已拒绝"
                    val updatedPermissions = if (stillSameApp && refreshResult.isSuccess) {
                        refreshResult.getOrDefault(state.permissions)
                    } else {
                        state.permissions
                    }
                    val (msg, tone) = when {
                        !result.isSuccess -> result.userReadableError() to PillTone.DANGER
                        refreshResult.isFailure -> "已下发将「${app.appName}」的「${item.label}」设为$actionText，但权限回读失败，请点击刷新确认。" to PillTone.WARNING
                        else -> "已将「${app.appName}」的「${item.label}」权限设为$actionText" to PillTone.SUCCESS
                    }
                    state.copy(
                        permissions = updatedPermissions,
                        mutatingPermission = if (stillSameApp) null else state.mutatingPermission,
                        feedbackMessage = msg,
                        feedbackTone = tone
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                updateState { state ->
                    val stillSameApp = state.selectedApp?.packageName == app.packageName
                    state.copy(
                        mutatingPermission = if (stillSameApp) null else state.mutatingPermission,
                        feedbackMessage = "修改权限异常：${t.message ?: "未知错误"}",
                        feedbackTone = PillTone.DANGER
                    )
                }
            }
        }
    }

    fun openNativeAppDetails(packageName: String) {
        val result = appRepository.openNativeAppDetails(packageName)
        updateState {
            it.copy(
                feedbackMessage = if (result.isSuccess) {
                    result.stdout.ifBlank { "已尝试打开系统原生应用详情页" }
                } else {
                    result.userReadableError()
                },
                feedbackTone = if (result.isSuccess) PillTone.INFO else PillTone.WARNING
            )
        }
    }

    fun dismissL1DegradedDialog() {
        updateState {
            it.copy(
                showL1DegradedDialog = false,
                l1PromptPermissionLabel = null
            )
        }
    }

    fun dismissFeedback() {
        updateState { it.copy(feedbackMessage = null) }
    }

    companion object {
        fun factory(
            appRepository: AppRepository,
            permissionRepository: PermissionManagerRepository
        ): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    if (modelClass.isAssignableFrom(PermissionsViewModel::class.java)) {
                        return PermissionsViewModel(appRepository, permissionRepository) as T
                    }
                    throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
                }
            }
        }
    }
}

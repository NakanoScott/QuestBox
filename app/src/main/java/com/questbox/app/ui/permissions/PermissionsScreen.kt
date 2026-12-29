package com.questbox.app.ui.permissions

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.questbox.app.domain.AppPermissionItem
import com.questbox.app.domain.InstalledAppInfo
import com.questbox.app.domain.PrivilegeSnapshot
import com.questbox.app.ui.components.FeedbackBanner
import com.questbox.app.ui.components.GroupedCard
import com.questbox.app.ui.components.PillTone
import com.questbox.app.ui.components.SectionHeader
import com.questbox.app.ui.components.StatusPill
import com.questbox.app.ui.components.SubtleDivider
import com.questbox.app.ui.components.VrDialogContainer
import com.questbox.app.ui.components.VrPrimaryButton
import com.questbox.app.ui.components.VrSecondaryButton
import com.questbox.app.ui.theme.QuestBoxMonoTextStyle
import com.questbox.app.ui.theme.QuestBoxTheme

@Composable
fun PermissionsScreen(
    viewModel: PermissionsViewModel,
    privileges: PrivilegeSnapshot,
    initialPackageName: String?,
    onConsumeInitialPackage: () -> Unit,
    onOpenL3Guide: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(initialPackageName) {
        if (!initialPackageName.isNullOrBlank()) {
            viewModel.selectPackageByName(initialPackageName)
            onConsumeInitialPackage()
        }
    }

    val filteredApps = uiState.filteredApps
    val groupedPermissions = uiState.groupedPermissions
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val availableContentWidthDp = if (screenWidthDp >= 760) {
        (screenWidthDp - 224).coerceAtMost(1120)
    } else {
        screenWidthDp - 24
    }
    val isTwoPane = availableContentWidthDp >= 600

    Box(modifier = modifier.fillMaxSize()) {

        if (isTwoPane) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                AppSelectorPane(
                    apps = filteredApps,
                    selectedPackageName = uiState.selectedApp?.packageName,
                    searchQuery = uiState.searchQuery,
                    showSystemApps = uiState.showSystemApps,
                    isLoadingApps = uiState.isLoadingApps,
                    onSearchQueryChange = viewModel::updateSearchQuery,
                    onToggleShowSystemApps = viewModel::toggleShowSystemApps,
                    onRefreshApps = viewModel::refreshApps,
                    onSelectApp = viewModel::selectApp,
                    modifier = Modifier
                        .weight(0.38f)
                        .fillMaxHeight()
                )

                PermissionDetailPane(
                    selectedApp = uiState.selectedApp,
                    groupedPermissions = groupedPermissions,
                    permissionsLoadError = uiState.permissionsLoadError,
                    totalPermissions = uiState.permissions.size,
                    grantedPermissions = uiState.grantedPermissionsCount,
                    isLoadingPermissions = uiState.isLoadingPermissions,
                    mutatingPermission = uiState.mutatingPermission,
                    feedbackMessage = uiState.feedbackMessage,
                    feedbackTone = uiState.feedbackTone,
                    l3Ready = privileges.l3Ready,
                    showBackButton = false,
                    onBack = {},
                    onDismissFeedback = viewModel::dismissFeedback,
                    onOpenNativeDetails = { pkg -> viewModel.openNativeAppDetails(pkg) },
                    onRefreshPermissions = viewModel::refreshSelectedAppPermissions,
                    onOpenL3Guide = onOpenL3Guide,
                    onTogglePermission = { item, grant ->
                        viewModel.onPermissionToggle(item, grant, privileges.l3Ready)
                    },
                    modifier = Modifier
                        .weight(0.62f)
                        .fillMaxHeight()
                )
            }
        } else {
            if (uiState.selectedApp == null) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val feedback = uiState.feedbackMessage
                    if (!feedback.isNullOrBlank()) {
                        FeedbackBanner(
                            message = feedback,
                            tone = uiState.feedbackTone,
                            onDismiss = viewModel::dismissFeedback
                        )
                    }
                    AppSelectorPane(
                        apps = filteredApps,
                        selectedPackageName = null,
                        searchQuery = uiState.searchQuery,
                        showSystemApps = uiState.showSystemApps,
                        isLoadingApps = uiState.isLoadingApps,
                        onSearchQueryChange = viewModel::updateSearchQuery,
                        onToggleShowSystemApps = viewModel::toggleShowSystemApps,
                        onRefreshApps = viewModel::refreshApps,
                        onSelectApp = viewModel::selectApp,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                }
            } else {
                PermissionDetailPane(
                    selectedApp = uiState.selectedApp,
                    groupedPermissions = groupedPermissions,
                    permissionsLoadError = uiState.permissionsLoadError,
                    totalPermissions = uiState.permissions.size,
                    grantedPermissions = uiState.grantedPermissionsCount,
                    isLoadingPermissions = uiState.isLoadingPermissions,
                    mutatingPermission = uiState.mutatingPermission,
                    feedbackMessage = uiState.feedbackMessage,
                    feedbackTone = uiState.feedbackTone,
                    l3Ready = privileges.l3Ready,
                    showBackButton = true,
                    onBack = viewModel::clearSelection,
                    onDismissFeedback = viewModel::dismissFeedback,
                    onOpenNativeDetails = { pkg -> viewModel.openNativeAppDetails(pkg) },
                    onRefreshPermissions = viewModel::refreshSelectedAppPermissions,
                    onOpenL3Guide = onOpenL3Guide,
                    onTogglePermission = { item, grant ->
                        viewModel.onPermissionToggle(item, grant, privileges.l3Ready)
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }

    if (uiState.showL1DegradedDialog) {
        val targetApp = uiState.selectedApp
        L1DegradedPermissionDialog(
            permissionLabel = uiState.l1PromptPermissionLabel,
            onOpenL3Guide = {
                viewModel.dismissL1DegradedDialog()
                onOpenL3Guide()
            },
            onOpenNativeDetails = {
                viewModel.dismissL1DegradedDialog()
                if (targetApp != null) {
                    viewModel.openNativeAppDetails(targetApp.packageName)
                }
            },
            onDismiss = viewModel::dismissL1DegradedDialog
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppSelectorPane(
    apps: List<InstalledAppInfo>,
    selectedPackageName: String?,
    searchQuery: String,
    showSystemApps: Boolean,
    isLoadingApps: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onToggleShowSystemApps: () -> Unit,
    onRefreshApps: () -> Unit,
    onSelectApp: (InstalledAppInfo) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = QuestBoxTheme.colors
    val listState = rememberLazyListState()

    // Only scroll when the selected app is off-screen (e.g., navigated from Module 2)
    LaunchedEffect(selectedPackageName, apps.size) {
        if (selectedPackageName != null) {
            val idx = apps.indexOfFirst { it.packageName == selectedPackageName }
            if (idx >= 0) {
                val isAlreadyVisible = listState.layoutInfo.visibleItemsInfo.any { it.index == idx }
                if (!isAlreadyVisible) {
                    listState.animateScrollToItem(idx)
                }
            }
        }
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        GroupedCard(contentPadding = PaddingValues(14.dp)) {
            SectionHeader(
                title = "选择应用",
                trailing = {
                    StatusPill(text = "${apps.size} 个", tone = PillTone.INFO)
                }
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                placeholder = {
                    Text(
                        text = "搜索应用…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textTertiary
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = colors.textSecondary
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { onSearchQueryChange("") },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "清除搜索",
                                tint = colors.textSecondary
                            )
                        }
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accentBlue,
                    unfocusedBorderColor = colors.cardBorder,
                    focusedContainerColor = colors.elevatedSurface,
                    unfocusedContainerColor = colors.elevatedSurface,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    cursorColor = colors.accentBlue
                )
            )

            Spacer(modifier = Modifier.height(10.dp))

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = onToggleShowSystemApps,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = if (showSystemApps) colors.accentBlue.copy(alpha = 0.16f) else colors.elevatedSurface,
                    contentColor = if (showSystemApps) colors.accentBlue else colors.textPrimary,
                    tonalElevation = 0.dp,
                    shadowElevation = 0.dp,
                    border = BorderStroke(
                        1.dp,
                        if (showSystemApps) colors.accentBlue.copy(alpha = 0.55f) else colors.cardBorder
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Android,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "显示系统应用（默认隐藏）",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1
                        )
                    }
                }

                VrSecondaryButton(
                    text = "刷新",
                    onClick = onRefreshApps,
                    enabled = !isLoadingApps,
                    icon = Icons.Rounded.Refresh
                )
            }
        }

        if (isLoadingApps && apps.isEmpty()) {
            GroupedCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = colors.accentBlue
                    )
                    Text(
                        text = "正在加载应用列表...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }
            }
        } else if (apps.isEmpty()) {
            GroupedCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Apps,
                        contentDescription = null,
                        tint = colors.textTertiary,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = "未找到匹配的应用",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary
                    )
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    items = apps,
                    key = { it.packageName },
                    contentType = { "app_selector_row" }
                ) { app ->
                    val isSelected = app.packageName == selectedPackageName
                    AppSelectorRow(
                        app = app,
                        selected = isSelected,
                        onClick = { onSelectApp(app) }
                    )
                }
            }
        }
    }
}

@Composable
private fun AppSelectorRow(
    app: InstalledAppInfo,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = QuestBoxTheme.colors
    val backgroundColor = if (selected) {
        colors.accentBlue.copy(alpha = 0.14f)
    } else {
        colors.cardSurface
    }
    val borderColor = if (selected) {
        colors.accentBlue.copy(alpha = 0.65f)
    } else {
        colors.cardBorder
    }

    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 64.dp),
        shape = RoundedCornerShape(14.dp),
        color = backgroundColor,
        contentColor = colors.textPrimary,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PermissionAppIcon(
                packageName = app.packageName,
                iconBitmap = app.iconBitmap,
                sizeDp = 40
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = app.appName,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (selected) colors.accentBlue else colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (app.isProtected) {
                        StatusPill(text = "受保护", tone = PillTone.NEUTRAL)
                    }
                }
                Text(
                    text = app.packageName,
                    style = QuestBoxMonoTextStyle,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PermissionDetailPane(
    selectedApp: InstalledAppInfo?,
    groupedPermissions: Map<String, List<AppPermissionItem>>,
    permissionsLoadError: String?,
    totalPermissions: Int,
    grantedPermissions: Int,
    isLoadingPermissions: Boolean,
    mutatingPermission: String?,
    feedbackMessage: String?,
    feedbackTone: PillTone,
    l3Ready: Boolean,
    showBackButton: Boolean,
    onBack: () -> Unit,
    onDismissFeedback: () -> Unit,
    onOpenNativeDetails: (String) -> Unit,
    onRefreshPermissions: () -> Unit,
    onOpenL3Guide: () -> Unit,
    onTogglePermission: (AppPermissionItem, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = QuestBoxTheme.colors

    if (selectedApp == null) {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!feedbackMessage.isNullOrBlank()) {
                FeedbackBanner(
                    message = feedbackMessage,
                    tone = feedbackTone,
                    onDismiss = onDismissFeedback
                )
            }
            GroupedCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Security,
                        contentDescription = null,
                        tint = colors.accentBlue,
                        modifier = Modifier.size(38.dp)
                    )
                    Text(
                        text = "权限总管",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "请先在左侧选择一个应用，查看并管理其声明的相机、麦克风、存储、定位、蓝牙、悬浮窗与通知等敏感权限。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }
            }
        }
        return
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Pinned operation feedback banner (always visible when toggling permissions at bottom of list)
        if (!feedbackMessage.isNullOrBlank()) {
            FeedbackBanner(
                message = feedbackMessage,
                tone = feedbackTone,
                onDismiss = onDismissFeedback
            )
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (showBackButton) {
                item(key = "back_button") {
                    VrSecondaryButton(
                        text = "← 返回应用列表",
                        onClick = onBack,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            item(key = "app_header") {
                GroupedCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        PermissionAppIcon(
                            packageName = selectedApp.packageName,
                            iconBitmap = selectedApp.iconBitmap,
                            sizeDp = 52
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = selectedApp.appName,
                                style = MaterialTheme.typography.titleLarge,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${selectedApp.packageName}  ·  v${selectedApp.versionName}",
                                style = QuestBoxMonoTextStyle,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (selectedApp.isProtected) {
                                    StatusPill(text = "受保护的系统核心组件", tone = PillTone.WARNING)
                                }
                                if (!isLoadingPermissions && permissionsLoadError == null) {
                                    StatusPill(
                                        text = "$grantedPermissions / $totalPermissions 已允许",
                                        tone = if (grantedPermissions > 0) PillTone.SUCCESS else PillTone.NEUTRAL
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        VrSecondaryButton(
                            text = "尝试打开原生详情页",
                            onClick = { onOpenNativeDetails(selectedApp.packageName) },
                            icon = Icons.AutoMirrored.Rounded.OpenInNew
                        )
                        VrSecondaryButton(
                            text = "刷新权限",
                            onClick = onRefreshPermissions,
                            enabled = !isLoadingPermissions,
                            icon = Icons.Rounded.Refresh
                        )
                    }
                }
            }

            if (!l3Ready) {
                item(key = "l1_readonly_banner") {
                    FeedbackBanner(
                        message = "当前为 L1 只读模式：可查看应用权限状态。激活 Shizuku 后可直接开关授权，或尝试打开原生详情页。",
                        tone = PillTone.INFO,
                        actionLabel = "激活 Shizuku",
                        onAction = onOpenL3Guide
                    )
                }
            }

            if (selectedApp.isProtected) {
                item(key = "protected_banner") {
                    FeedbackBanner(
                        message = "受保护的系统核心组件，权限开关已在界面层禁用，仅支持只读查看以防 Horizon OS 异常。",
                        tone = PillTone.WARNING
                    )
                }
            }

            if (isLoadingPermissions && groupedPermissions.isEmpty()) {
                item(key = "loading_permissions") {
                    GroupedCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.5.dp,
                                color = colors.accentBlue
                            )
                            Text(
                                text = "正在读取该应用的权限声明...",
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            } else if (!permissionsLoadError.isNullOrBlank() && groupedPermissions.isEmpty()) {
                item(key = "error_permissions") {
                    GroupedCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Error,
                                contentDescription = null,
                                tint = colors.dangerRed,
                                modifier = Modifier.size(34.dp)
                            )
                            Text(
                                text = "读取权限清单失败",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary
                            )
                            Text(
                                text = permissionsLoadError,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary
                            )
                            VrSecondaryButton(
                                text = "重试读取",
                                icon = Icons.Rounded.Refresh,
                                onClick = onRefreshPermissions
                            )
                        }
                    }
                }
            } else if (groupedPermissions.isEmpty()) {
                item(key = "empty_permissions") {
                    GroupedCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VerifiedUser,
                                contentDescription = null,
                                tint = colors.successGreen,
                                modifier = Modifier.size(34.dp)
                            )
                            Text(
                                text = "该应用未声明敏感权限",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary
                            )
                            Text(
                                text = "未在清单中检测到相机、麦克风、存储、定位、蓝牙、悬浮窗、通知或其他危险权限。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            } else {
                groupedPermissions.forEach { (category, categoryItems) ->
                    item(key = "category_$category", contentType = "perm_category") {
                        GroupedCard {
                            val categoryGranted = categoryItems.count { it.isGranted }
                            SectionHeader(
                                title = category,
                                trailing = {
                                    StatusPill(
                                        text = "$categoryGranted / ${categoryItems.size} 已允许",
                                        tone = if (categoryGranted > 0) PillTone.SUCCESS else PillTone.NEUTRAL
                                    )
                                }
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            categoryItems.forEachIndexed { index, item ->
                                PermissionItemRow(
                                    item = item,
                                    isProtected = selectedApp.isProtected,
                                    isMutating = mutatingPermission == item.permissionName,
                                    anyMutating = mutatingPermission != null,
                                    onToggle = { targetGrant -> onTogglePermission(item, targetGrant) }
                                )
                                if (index < categoryItems.lastIndex) {
                                    SubtleDivider()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PermissionItemRow(
    item: AppPermissionItem,
    isProtected: Boolean,
    isMutating: Boolean,
    anyMutating: Boolean,
    onToggle: (Boolean) -> Unit
) {
    val colors = QuestBoxTheme.colors
    val rowShape = RoundedCornerShape(12.dp)
    val interactive = !anyMutating && !isProtected

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 60.dp)
            .clip(rowShape)
            .clickable(
                enabled = interactive,
                role = Role.Switch,
                onClick = { onToggle(!item.isGranted) }
            )
            .alpha(if (isProtected) 0.65f else 1f)
            .padding(horizontal = 6.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = colors.textPrimary
                )
                StatusPill(
                    text = if (item.isGranted) "已允许" else "已拒绝",
                    tone = if (item.isGranted) PillTone.SUCCESS else PillTone.NEUTRAL
                )
                if (item.isSpecialAppOp) {
                    StatusPill(text = "特殊权限", tone = PillTone.INFO)
                }
                if (isProtected) {
                    StatusPill(text = "只读保护", tone = PillTone.WARNING)
                }
            }
            Text(
                text = item.permissionName,
                style = QuestBoxMonoTextStyle,
                color = colors.textTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = item.description,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }

        Box(
            modifier = Modifier.defaultMinSize(minWidth = 52.dp, minHeight = 48.dp),
            contentAlignment = Alignment.Center
        ) {
            if (isMutating) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = colors.accentBlue
                )
            } else {
                Switch(
                    checked = item.isGranted,
                    onCheckedChange = null,
                    enabled = interactive,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = colors.accentBlue,
                        checkedBorderColor = Color.Transparent,
                        uncheckedThumbColor = Color.White,
                        uncheckedTrackColor = colors.elevatedSurface,
                        uncheckedBorderColor = colors.cardBorder,
                        disabledCheckedThumbColor = Color.White.copy(alpha = 0.7f),
                        disabledCheckedTrackColor = colors.accentBlue.copy(alpha = 0.35f),
                        disabledUncheckedThumbColor = colors.textTertiary,
                        disabledUncheckedTrackColor = colors.elevatedSurface.copy(alpha = 0.5f),
                        disabledUncheckedBorderColor = colors.cardBorder.copy(alpha = 0.5f)
                    )
                )
            }
        }
    }
}

@Composable
private fun L1DegradedPermissionDialog(
    permissionLabel: String?,
    onOpenL3Guide: () -> Unit,
    onOpenNativeDetails: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = QuestBoxTheme.colors
    val detailPrefix = if (!permissionLabel.isNullOrBlank()) {
        "当前无法直接修改「$permissionLabel」权限。"
    } else {
        "当前处于 L1 只读模式。"
    }

    VrDialogContainer(
        onDismissRequest = onDismiss,
        maxWidth = 500.dp,
        header = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = null,
                    tint = colors.accentBlue,
                    modifier = Modifier.size(24.dp)
                )
                Text(
                    text = "需要 L3 (Shizuku) 权限",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary
                )
            }
        },
        footer = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                VrPrimaryButton(
                    text = "激活 Shizuku 引导",
                    onClick = onOpenL3Guide,
                    icon = Icons.Rounded.Security,
                    modifier = Modifier.fillMaxWidth()
                )
                VrSecondaryButton(
                    text = "尝试打开系统原生设置页",
                    onClick = onOpenNativeDetails,
                    icon = Icons.AutoMirrored.Rounded.OpenInNew,
                    modifier = Modifier.fillMaxWidth()
                )
                VrSecondaryButton(
                    text = "关闭",
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    ) {
        Text(
            text = "${detailPrefix}需激活 Shizuku 以直接修改，或点击下方尝试打开系统原生设置页。",
            style = MaterialTheme.typography.bodyLarge,
            color = colors.textSecondary
        )
    }
}

@Composable
private fun PermissionAppIcon(
    packageName: String,
    iconBitmap: ImageBitmap?,
    sizeDp: Int
) {
    val colors = QuestBoxTheme.colors

    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.elevatedSurface),
        contentAlignment = Alignment.Center
    ) {
        if (iconBitmap != null) {
            Image(
                bitmap = iconBitmap,
                contentDescription = null,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Shield,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size((sizeDp / 2).dp)
            )
        }
    }
}

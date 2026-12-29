package com.questbox.app.ui.apps

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.questbox.app.domain.AppCategory
import com.questbox.app.domain.InstalledAppInfo
import com.questbox.app.domain.PrivilegeSnapshot
import com.questbox.app.ui.components.ConfirmActionDialog
import com.questbox.app.ui.components.FeedbackBanner
import com.questbox.app.ui.components.GroupedCard
import com.questbox.app.ui.components.PillTone
import com.questbox.app.ui.components.StatusPill
import com.questbox.app.ui.components.SubtleDivider
import com.questbox.app.ui.components.VrDangerOutlinedButton
import com.questbox.app.ui.components.VrPrimaryButton
import com.questbox.app.ui.components.VrSecondaryButton
import com.questbox.app.ui.components.VrSwitchRow
import com.questbox.app.ui.theme.QuestBoxMonoTextStyle
import com.questbox.app.ui.theme.QuestBoxTheme

private val AppsInputShape = RoundedCornerShape(12.dp)
private val AppsIconShape = RoundedCornerShape(10.dp)
private val AppsBannerShape = RoundedCornerShape(16.dp)

private sealed interface PendingAppAction {
    data class UninstallL1(val app: InstalledAppInfo) : PendingAppAction
    data class UninstallL3(val app: InstalledAppInfo) : PendingAppAction
    data class Freeze(val app: InstalledAppInfo) : PendingAppAction
    data class Unfreeze(val app: InstalledAppInfo) : PendingAppAction
    data object BatchUninstallL3 : PendingAppAction
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppsScreen(
    viewModel: AppsViewModel,
    privileges: PrivilegeSnapshot,
    onOpenL3Guide: () -> Unit,
    onNavigateToPermissions: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = QuestBoxTheme.colors
    var pendingAction by remember { mutableStateOf<PendingAppAction?>(null) }

    // Exit L3 batch select mode and clear L3 confirmation dialogs if Shizuku disconnects
    LaunchedEffect(privileges.l3Ready) {
        if (!privileges.l3Ready) {
            if (uiState.batchSelectMode) {
                viewModel.setBatchSelectMode(false)
            }
            if (pendingAction !is PendingAppAction.UninstallL1) {
                pendingAction = null
            }
        }
    }

    val visibleCategories = remember(uiState.showSystemApps) {
        buildList {
            add(AppCategory.SIDELOADED_2D)
            add(AppCategory.VR_APPS)
            add(AppCategory.FROZEN)
            if (uiState.showSystemApps) {
                add(AppCategory.SYSTEM)
            }
        }
    }
    val categoryCounts = uiState.categoryCounts
    val filteredApps = uiState.filteredApps
    val inBatchMode = uiState.batchSelectMode && privileges.l3Ready

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Pinned operation feedback banner (always visible regardless of scroll position)
        val feedback = uiState.feedbackMessage
        if (!feedback.isNullOrBlank()) {
            FeedbackBanner(
                message = feedback,
                tone = uiState.feedbackTone,
                onDismiss = viewModel::dismissFeedback
            )
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            // Top controls card
            item(key = "top_controls_card", contentType = "controls") {
                GroupedCard {
                    // Real-time search bar (>= 52dp height)
                    OutlinedTextField(
                        value = uiState.searchQuery,
                        onValueChange = viewModel::updateSearchQuery,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp),
                        singleLine = true,
                        placeholder = {
                            Text(
                                text = "按应用名称或包名实时搜索…",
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
                            if (uiState.searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { viewModel.updateSearchQuery("") },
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
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.accentBlue,
                            unfocusedBorderColor = colors.cardBorder,
                            cursorColor = colors.accentBlue,
                            focusedContainerColor = colors.elevatedSurface,
                            unfocusedContainerColor = colors.elevatedSurface
                        )
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Category chips (>= 48dp height each)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        visibleCategories.forEach { category ->
                            val count = categoryCounts[category] ?: 0
                            CategoryChipButton(
                                label = "${category.label} ($count)",
                                selected = uiState.selectedCategory == category,
                                onClick = { viewModel.selectCategory(category) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    SubtleDivider()
                    Spacer(modifier = Modifier.height(4.dp))

                    VrSwitchRow(
                        title = "显示系统应用（默认隐藏）",
                        subtitle = "默认隐藏所有系统与 Horizon OS 内置应用；仅在手动开启后显示，核心系统组件仍受防变砖保护禁止卸载与冻结",
                        checked = uiState.showSystemApps,
                        onCheckedChange = viewModel::setShowSystemApps
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        VrSecondaryButton(
                            text = if (uiState.isLoading) "扫描中…" else "刷新列表",
                            icon = Icons.Rounded.Refresh,
                            enabled = !uiState.isLoading && !uiState.busy,
                            onClick = viewModel::refreshApps
                        )

                        if (privileges.l3Ready) {
                            if (uiState.batchSelectMode) {
                                VrPrimaryButton(
                                    text = "退出批量卸载模式",
                                    icon = Icons.Rounded.Close,
                                    enabled = !uiState.busy,
                                    onClick = { viewModel.setBatchSelectMode(false) }
                                )
                            } else {
                                VrSecondaryButton(
                                    text = "批量静默卸载",
                                    icon = Icons.Rounded.Checklist,
                                    enabled = !uiState.busy,
                                    onClick = { viewModel.setBatchSelectMode(true) }
                                )
                            }
                        } else {
                            VrSecondaryButton(
                                text = "批量静默卸载（需 L3）",
                                icon = Icons.Rounded.Checklist,
                                onClick = onOpenL3Guide
                            )
                        }
                    }
                }
            }

            // Loading / Empty / App List
            if (uiState.isLoading && uiState.allApps.isEmpty()) {
                item(key = "loading_state", contentType = "status") {
                    GroupedCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.5.dp,
                                color = colors.accentBlue
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "正在扫描已安装应用…",
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            } else if (filteredApps.isEmpty()) {
                item(key = "empty_state", contentType = "status") {
                    GroupedCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Apps,
                                contentDescription = null,
                                tint = colors.textTertiary,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = if (uiState.searchQuery.isNotBlank()) {
                                    "在「${uiState.selectedCategory.label}」中未找到匹配「${uiState.searchQuery}」的应用"
                                } else {
                                    "「${uiState.selectedCategory.label}」分类下暂无应用"
                                },
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.textSecondary
                            )
                            if (uiState.searchQuery.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                VrSecondaryButton(
                                    text = "清除搜索条件",
                                    icon = Icons.Rounded.Close,
                                    onClick = { viewModel.updateSearchQuery("") }
                                )
                            }
                        }
                    }
                }
            } else {
                items(
                    items = filteredApps,
                    key = { it.packageName },
                    contentType = { "app_card" }
                ) { app ->
                    val isExpanded = uiState.expandedPackageName == app.packageName
                    val isSelected = app.packageName in uiState.selectedPackages

                    AppItemCard(
                        app = app,
                        isExpanded = isExpanded,
                        batchSelectMode = inBatchMode,
                        isSelected = isSelected,
                        l3Ready = privileges.l3Ready,
                        busy = uiState.busy,
                        onCardTap = {
                            if (inBatchMode) {
                                viewModel.togglePackageSelection(app)
                            } else {
                                viewModel.toggleExpanded(app.packageName)
                            }
                        },
                        onLaunch = { viewModel.launchApp(app) },
                        onUninstallL1 = { pendingAction = PendingAppAction.UninstallL1(app) },
                        onUninstallL3 = { pendingAction = PendingAppAction.UninstallL3(app) },
                        onToggleFreeze = {
                            if (!privileges.l3Ready) {
                                onOpenL3Guide()
                            } else if (app.isFrozen) {
                                pendingAction = PendingAppAction.Unfreeze(app)
                            } else {
                                pendingAction = PendingAppAction.Freeze(app)
                            }
                        },
                        onOpenDetails = { viewModel.openNativeAppDetails(app) },
                        onOpenPermissions = { onNavigateToPermissions(app.packageName) }
                    )
                }
            }
        }

        // Pinned Batch Selection Action Bar (stays reachable while scrolling long app lists)
        AnimatedVisibility(visible = inBatchMode) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                shape = RoundedCornerShape(16.dp),
                color = colors.cardSurface,
                contentColor = colors.textPrimary,
                tonalElevation = 0.dp,
                shadowElevation = 0.dp,
                border = BorderStroke(1.5.dp, colors.accentBlue.copy(alpha = 0.55f))
            ) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(
                        modifier = Modifier.align(Alignment.CenterVertically),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "已选择 ${uiState.selectedPackages.size} 个应用",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "点击任意应用勾选；受保护的核心组件不可选中",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VrSecondaryButton(
                            text = "退出批量",
                            icon = Icons.Rounded.Close,
                            enabled = !uiState.busy,
                            onClick = { viewModel.setBatchSelectMode(false) }
                        )
                        VrSecondaryButton(
                            text = "清空已选",
                            enabled = uiState.selectedPackages.isNotEmpty() && !uiState.busy,
                            onClick = viewModel::clearSelection
                        )
                        VrDangerOutlinedButton(
                            text = "批量卸载 (${uiState.selectedPackages.size})",
                            icon = Icons.Rounded.DeleteForever,
                            enabled = uiState.selectedPackages.isNotEmpty() && !uiState.busy,
                            onClick = { pendingAction = PendingAppAction.BatchUninstallL3 }
                        )
                    }
                }
            }
        }
    }

    // Horizon OS native App Details fallback dialog -> direct jump to Module 4 Permissions
    val fallbackPkg = uiState.detailsFallbackPackage
    if (fallbackPkg != null) {
        ConfirmActionDialog(
            title = "无法打开系统原生应用详情页",
            message = uiState.detailsFallbackReason
                ?: "当前 Horizon OS 版本屏蔽了原生应用详情页，建议直接前往「权限总管」模块查看或通过 Shizuku (L3) 管理该应用权限。",
            confirmText = "前往权限总管",
            cancelText = "关闭",
            isDanger = false,
            onConfirm = {
                viewModel.dismissDetailsFallback()
                onNavigateToPermissions(fallbackPkg)
            },
            onDismiss = viewModel::dismissDetailsFallback
        )
    }

    // Confirmation Dialogs for high-risk actions
    when (val action = pendingAction) {
        is PendingAppAction.UninstallL1 -> {
            ConfirmActionDialog(
                title = "确认卸载「${action.app.appName}」？",
                message = "包名：${action.app.packageName}\n将调起系统原生卸载弹窗完成卸载操作。",
                confirmText = "继续卸载",
                isDanger = true,
                onConfirm = {
                    pendingAction = null
                    viewModel.uninstallAppL1(action.app)
                },
                onDismiss = { pendingAction = null }
            )
        }

        is PendingAppAction.UninstallL3 -> {
            ConfirmActionDialog(
                title = "确认静默卸载「${action.app.appName}」？",
                message = "包名：${action.app.packageName}\n将通过 Shizuku 执行 pm uninstall --user 0 静默卸载，应用数据可能会被清除，此操作不可撤销。",
                confirmText = "确认静默卸载",
                isDanger = true,
                onConfirm = {
                    pendingAction = null
                    viewModel.uninstallAppL3(action.app)
                },
                onDismiss = { pendingAction = null }
            )
        }

        is PendingAppAction.Freeze -> {
            ConfirmActionDialog(
                title = "确认冻结「${action.app.appName}」？",
                message = "包名：${action.app.packageName}\n冻结后该应用将无法自启动或在后台运行，图标也会暂时隐藏。你可以随时在「已冻结应用」分类中一键解冻。",
                confirmText = "确认冻结",
                isDanger = true,
                onConfirm = {
                    pendingAction = null
                    viewModel.freezeApp(action.app)
                },
                onDismiss = { pendingAction = null }
            )
        }

        is PendingAppAction.Unfreeze -> {
            ConfirmActionDialog(
                title = "确认解冻「${action.app.appName}」？",
                message = "包名：${action.app.packageName}\n解冻后该应用将恢复启用并可正常启动。",
                confirmText = "确认解冻",
                isDanger = false,
                onConfirm = {
                    pendingAction = null
                    viewModel.unfreezeApp(action.app)
                },
                onDismiss = { pendingAction = null }
            )
        }

        PendingAppAction.BatchUninstallL3 -> {
            val selectedApps = uiState.selectedApps
            val listPreview = buildString {
                appendLine("即将通过 Shizuku 批量静默卸载以下 ${selectedApps.size} 个应用：")
                appendLine()
                selectedApps.forEachIndexed { index, info ->
                    appendLine("${index + 1}. ${info.appName}（${info.packageName}）")
                }
                appendLine()
                append("静默卸载会直接移除所选应用且不可撤销，请再次核对清单。")
            }
            ConfirmActionDialog(
                title = "确认批量静默卸载 (${selectedApps.size})",
                message = listPreview,
                confirmText = "确认批量卸载",
                isDanger = true,
                onConfirm = {
                    pendingAction = null
                    viewModel.batchUninstallSelectedL3()
                },
                onDismiss = { pendingAction = null }
            )
        }

        null -> Unit
    }
}

@Composable
private fun CategoryChipButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = QuestBoxTheme.colors
    Surface(
        onClick = onClick,
        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) colors.accentBlue else colors.elevatedSurface,
        contentColor = if (selected) Color.White else colors.textPrimary,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) colors.accentBlue else colors.cardBorder
        ),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppItemCard(
    app: InstalledAppInfo,
    isExpanded: Boolean,
    batchSelectMode: Boolean,
    isSelected: Boolean,
    l3Ready: Boolean,
    busy: Boolean,
    onCardTap: () -> Unit,
    onLaunch: () -> Unit,
    onUninstallL1: () -> Unit,
    onUninstallL3: () -> Unit,
    onToggleFreeze: () -> Unit,
    onOpenDetails: () -> Unit,
    onOpenPermissions: () -> Unit
) {
    val colors = QuestBoxTheme.colors
    val iconBitmap = app.iconBitmap
    val highlightBatchSelected = batchSelectMode && isSelected && !app.isProtected

    GroupedCard(
        contentPadding = PaddingValues(0.dp),
        borderColor = if (highlightBatchSelected) colors.accentBlue else colors.cardBorder,
        borderWidth = if (highlightBatchSelected) 1.5.dp else 1.dp,
        backgroundColor = if (highlightBatchSelected) {
            colors.accentBlue.copy(alpha = 0.10f)
        } else {
            colors.cardSurface
        }
    ) {
        // Primary tap target row (direct click only, no long-press or swipe)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 72.dp)
                .clickable(
                    enabled = !(batchSelectMode && app.isProtected),
                    role = if (batchSelectMode) Role.Checkbox else Role.Button,
                    onClick = onCardTap
                )
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (batchSelectMode) {
                Checkbox(
                    checked = isSelected && !app.isProtected,
                    onCheckedChange = null, // Handled by whole row for >= 56dp VR hitbox
                    enabled = !app.isProtected,
                    colors = CheckboxDefaults.colors(
                        checkedColor = colors.accentBlue,
                        uncheckedColor = colors.textSecondary,
                        disabledUncheckedColor = colors.textTertiary.copy(alpha = 0.45f)
                    )
                )
            }

            // App Icon
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(AppsIconShape)
                    .background(colors.elevatedSurface)
                    .border(1.dp, colors.cardBorder, AppsIconShape)
                    .alpha(if (app.isFrozen) 0.55f else 1f),
                contentAlignment = Alignment.Center
            ) {
                if (iconBitmap != null) {
                    Image(
                        bitmap = iconBitmap,
                        contentDescription = app.appName,
                        modifier = Modifier.size(40.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Apps,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            // App Info
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = app.appName,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        text = "v${app.versionName}",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 110.dp)
                    )
                }

                Text(
                    text = app.packageName,
                    style = QuestBoxMonoTextStyle,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                val hasBadges = app.isProtected || app.isFrozen || app.isVrApp || app.isSystemApp || highlightBatchSelected
                if (hasBadges) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (highlightBatchSelected) {
                            StatusPill(text = "已勾选", tone = PillTone.INFO)
                        }
                        if (app.isProtected) {
                            StatusPill(text = "系统核心保护", tone = PillTone.WARNING)
                        }
                        if (app.isFrozen) {
                            StatusPill(text = "已冻结", tone = PillTone.DANGER)
                        }
                        if (app.isVrApp) {
                            StatusPill(text = "VR", tone = PillTone.INFO)
                        }
                        if (app.isSystemApp) {
                            StatusPill(text = "系统", tone = PillTone.NEUTRAL)
                        }
                    }
                }
            }

            if (!batchSelectMode) {
                Icon(
                    imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (isExpanded) "收起操作面板" else "展开操作面板",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        // Inline expanded action panel with clear separation between routine and destructive actions
        AnimatedVisibility(visible = isExpanded && !batchSelectMode) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.elevatedSurface.copy(alpha = 0.55f))
            ) {
                SubtleDivider()

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (app.isProtected) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.warningOrange.copy(alpha = 0.12f))
                                .border(
                                    1.dp,
                                    colors.warningOrange.copy(alpha = 0.35f),
                                    RoundedCornerShape(10.dp)
                                )
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = colors.warningOrange,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "受保护的系统核心组件（已禁用卸载与冻结）",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = colors.warningOrange
                            )
                        }
                    }

                    // Routine actions group
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        VrPrimaryButton(
                            text = "启动",
                            icon = Icons.Rounded.PlayArrow,
                            enabled = !app.isFrozen && app.hasLaunchIntent && !busy,
                            onClick = onLaunch
                        )

                        VrSecondaryButton(
                            text = "应用详情 (L1)",
                            icon = Icons.Rounded.Info,
                            enabled = !busy,
                            onClick = onOpenDetails
                        )

                        VrSecondaryButton(
                            text = "权限管理",
                            icon = Icons.Rounded.Security,
                            enabled = !busy,
                            onClick = onOpenPermissions
                        )

                        VrSecondaryButton(
                            text = if (app.isFrozen) {
                                if (l3Ready) "解冻 (L3)" else "解冻（需 L3）"
                            } else {
                                if (l3Ready) "冻结 (L3)" else "冻结（需 L3）"
                            },
                            icon = if (app.isFrozen) Icons.Rounded.PlayCircleOutline else Icons.Rounded.AcUnit,
                            enabled = !app.isProtected && !busy,
                            onClick = onToggleFreeze
                        )
                    }

                    SubtleDivider()

                    // Destructive actions group (physically separated from Launch to prevent VR raycast misclicks)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        VrDangerOutlinedButton(
                            text = "卸载 (L1)",
                            icon = Icons.Rounded.DeleteOutline,
                            enabled = !app.isProtected && !busy,
                            onClick = onUninstallL1
                        )

                        if (l3Ready) {
                            VrDangerOutlinedButton(
                                text = "静默卸载 (L3)",
                                icon = Icons.Rounded.DeleteForever,
                                enabled = !app.isProtected && !busy,
                                onClick = onUninstallL3
                            )
                        }
                    }
                }
            }
        }
    }
}

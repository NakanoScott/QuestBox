package com.questbox.app.ui.autostart

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FactCheck
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.questbox.app.domain.AppOpMode
import com.questbox.app.domain.InstalledAppInfo
import com.questbox.app.domain.ManagedAppOp
import com.questbox.app.domain.PrivilegeSnapshot
import com.questbox.app.ui.components.ConfirmActionDialog
import com.questbox.app.ui.components.FeedbackBanner
import com.questbox.app.ui.components.GroupedCard
import com.questbox.app.ui.components.PillTone
import com.questbox.app.ui.components.SectionHeader
import com.questbox.app.ui.components.StatusPill
import com.questbox.app.ui.components.SubtleDivider
import com.questbox.app.ui.components.VrDangerOutlinedButton
import com.questbox.app.ui.components.VrPrimaryButton
import com.questbox.app.ui.components.VrSecondaryButton
import com.questbox.app.ui.theme.QuestBoxMonoTextStyle
import com.questbox.app.ui.theme.QuestBoxTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AutoStartScreen(
    viewModel: AutoStartViewModel,
    privileges: PrivilegeSnapshot,
    onOpenL3Guide: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = QuestBoxTheme.colors
    var pendingStrictRestrictApp by remember { mutableStateOf<InstalledAppInfo?>(null) }
    var pendingResetDefaultApp by remember { mutableStateOf<InstalledAppInfo?>(null) }

    // Automatically load AppOps for the currently expanded app once Shizuku L3 becomes ready,
    // and dismiss L3 confirmation dialogs if Shizuku disconnects
    LaunchedEffect(privileges.l3Ready, uiState.expandedPackageName) {
        if (!privileges.l3Ready) {
            pendingStrictRestrictApp = null
            pendingResetDefaultApp = null
        } else {
            val pkg = uiState.expandedPackageName
            if (pkg != null && pkg !in uiState.appOpsMap && pkg !in uiState.loadingPackages) {
                viewModel.loadAppOps(pkg)
            }
        }
    }

    val filteredApps = uiState.filteredApps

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
            contentPadding = PaddingValues(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!privileges.l3Ready) {
                item(key = "l3_banner", contentType = "banner") {
                    FeedbackBanner(
                        message = "自启动与后台管控 (AppOps) 依赖 L3 (Shizuku) 权限。您现在仍可查看应用列表及开机自启权限声明，点击右侧查看电脑有线 ADB 开启命令。",
                        tone = PillTone.WARNING,
                        actionLabel = "激活 Shizuku",
                        onAction = onOpenL3Guide
                    )
                }
            }

            item(key = "filter_card", contentType = "controls") {
                GroupedCard {
                    SectionHeader(
                        title = "自启动与后台管控",
                        subtitle = "基于 AppOps 管控应用后台驻留、开机自启与休眠唤醒，每项均支持单项或一键恢复默认",
                        trailing = {
                            StatusPill(
                                text = "显示 ${filteredApps.size} 项",
                                tone = PillTone.INFO
                            )
                        }
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    OutlinedTextField(
                        value = uiState.searchQuery,
                        onValueChange = viewModel::updateSearchQuery,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        placeholder = {
                            Text(
                                text = "按应用名称或包名搜索...",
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

                    Spacer(modifier = Modifier.height(12.dp))

                    // Filter toggle chips (separated from action buttons for clear hierarchy)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VrFilterToggleChip(
                            label = "仅看有开机自启权限",
                            selected = uiState.filterBootCompletedOnly,
                            icon = Icons.Rounded.PowerSettingsNew,
                            onClick = viewModel::toggleBootCompletedFilter
                        )
                        VrFilterToggleChip(
                            label = "仅看已限制的应用",
                            selected = uiState.filterRestrictedOnly,
                            icon = Icons.Rounded.Block,
                            onClick = { viewModel.toggleRestrictedFilter(privileges.l3Ready) }
                        )
                        VrFilterToggleChip(
                            label = "显示系统应用（默认隐藏）",
                            selected = uiState.showSystemApps,
                            icon = Icons.Rounded.Android,
                            onClick = viewModel::toggleShowSystemApps
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    SubtleDivider()
                    Spacer(modifier = Modifier.height(12.dp))

                    // Action buttons row
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        VrSecondaryButton(
                            text = if (uiState.isScanningOps) "正在扫描…" else "扫描当前列表限制状态",
                            onClick = { viewModel.scanVisibleAppOps(privileges.l3Ready) },
                            enabled = privileges.l3Ready && !uiState.isScanningOps && !uiState.isLoadingList,
                            icon = Icons.AutoMirrored.Rounded.FactCheck
                        )
                        VrSecondaryButton(
                            text = "刷新应用列表",
                            onClick = viewModel::refreshApps,
                            enabled = !uiState.isLoadingList,
                            icon = Icons.Rounded.Refresh
                        )
                    }

                    if (uiState.isScanningOps && !uiState.scanProgressText.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = colors.accentBlue
                            )
                            Text(
                                text = uiState.scanProgressText.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }

            if (uiState.isLoadingList && uiState.apps.isEmpty()) {
                item(key = "loading_apps", contentType = "status") {
                    GroupedCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.5.dp,
                                color = colors.accentBlue
                            )
                            Text(
                                text = "正在扫描已安装应用...",
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            } else if (filteredApps.isEmpty()) {
                item(key = "empty_apps", contentType = "status") {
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
                                text = if (uiState.filterRestrictedOnly) {
                                    "暂未发现已限制后台的应用"
                                } else {
                                    "没有匹配当前筛选条件的应用"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary
                            )
                            Text(
                                text = if (uiState.filterRestrictedOnly && privileges.l3Ready) {
                                    "可点击上方「扫描当前列表限制状态」检测全部应用的 AppOps 策略。"
                                } else {
                                    "请调整搜索关键词或放宽上方筛选条件。"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary
                            )
                            if (uiState.filterRestrictedOnly && privileges.l3Ready && !uiState.isScanningOps) {
                                Spacer(modifier = Modifier.height(4.dp))
                                VrPrimaryButton(
                                    text = "扫描当前列表限制状态",
                                    onClick = { viewModel.scanVisibleAppOps(true) },
                                    icon = Icons.AutoMirrored.Rounded.FactCheck
                                )
                            }
                        }
                    }
                }
            } else {
                items(
                    items = filteredApps,
                    key = { it.packageName },
                    contentType = { "autostart_card" }
                ) { app ->
                    val isExpanded = uiState.expandedPackageName == app.packageName
                    val isLoadingOps = app.packageName in uiState.loadingPackages
                    val opModes = uiState.appOpsMap[app.packageName]
                    val loadError = uiState.failedPackages[app.packageName]

                    AutoStartAppCard(
                        app = app,
                        opModes = opModes,
                        loadError = loadError,
                        isExpanded = isExpanded,
                        isLoadingOps = isLoadingOps,
                        l3Ready = privileges.l3Ready,
                        onToggleExpand = { viewModel.toggleExpandApp(app.packageName, privileges.l3Ready) },
                        onRefreshOps = { viewModel.loadAppOps(app.packageName) },
                        onRequestStrictRestrict = { pendingStrictRestrictApp = app },
                        onRequestResetAllDefault = { pendingResetDefaultApp = app },
                        onToggleOp = { op, checked ->
                            if (!privileges.l3Ready) {
                                onOpenL3Guide()
                            } else {
                                val targetMode = if (checked) AppOpMode.ALLOW else AppOpMode.IGNORE
                                viewModel.setSingleAppOp(app, op, targetMode)
                            }
                        },
                        onResetSingleOp = { op ->
                            viewModel.setSingleAppOp(app, op, AppOpMode.DEFAULT)
                        },
                        onOpenL3Guide = onOpenL3Guide
                    )
                }
            }
        }
    }

    val confirmStrictApp = pendingStrictRestrictApp
    if (confirmStrictApp != null) {
        ConfirmActionDialog(
            title = "一键严格限制后台",
            message = "确定对「${confirmStrictApp.appName}」(${confirmStrictApp.packageName}) 应用严格后台限制吗？\n\n将同时限制后台运行、严格后台作业、前台服务保活、阻止休眠唤醒，并强行停止当前进程结合受限休眠桶阻止开机自启。\n\n此操作完全可逆，您随时可点击「恢复默认允许」一键还原。",
            confirmText = "确认严格限制",
            isDanger = true,
            onConfirm = {
                pendingStrictRestrictApp = null
                viewModel.applyStrictRestrict(confirmStrictApp)
            },
            onDismiss = { pendingStrictRestrictApp = null }
        )
    }

    val confirmResetApp = pendingResetDefaultApp
    if (confirmResetApp != null) {
        ConfirmActionDialog(
            title = "恢复默认允许",
            message = "确定将「${confirmResetApp.appName}」(${confirmResetApp.packageName}) 的全部后台与自启动 AppOps 策略批量恢复为系统默认（default）吗？",
            confirmText = "确认恢复默认",
            isDanger = false,
            onConfirm = {
                pendingResetDefaultApp = null
                viewModel.resetAllToDefault(confirmResetApp)
            },
            onDismiss = { pendingResetDefaultApp = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AutoStartAppCard(
    app: InstalledAppInfo,
    opModes: Map<ManagedAppOp, AppOpMode>?,
    loadError: String?,
    isExpanded: Boolean,
    isLoadingOps: Boolean,
    l3Ready: Boolean,
    onToggleExpand: () -> Unit,
    onRefreshOps: () -> Unit,
    onRequestStrictRestrict: () -> Unit,
    onRequestResetAllDefault: () -> Unit,
    onToggleOp: (ManagedAppOp, Boolean) -> Unit,
    onResetSingleOp: (ManagedAppOp) -> Unit,
    onOpenL3Guide: () -> Unit
) {
    val colors = QuestBoxTheme.colors
    val isAnyRestricted = opModes?.values?.any { it.isRestricted } == true
    val opsLoaded = opModes != null

    GroupedCard(contentPadding = PaddingValues(0.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 76.dp)
                .clickable(role = Role.Button, onClick = onToggleExpand)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SafeAppIcon(
                packageName = app.packageName,
                iconBitmap = app.iconBitmap,
                sizeDp = 46
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = app.appName,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = app.packageName,
                    style = QuestBoxMonoTextStyle,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (app.hasBootCompletedPermission || app.isProtected || isAnyRestricted || app.isFrozen) {
                    Spacer(modifier = Modifier.height(2.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (app.hasBootCompletedPermission) {
                            StatusPill(text = "声明开机自启", tone = PillTone.WARNING)
                        }
                        if (app.isProtected) {
                            StatusPill(text = "系统核心保护", tone = PillTone.NEUTRAL)
                        }
                        if (isAnyRestricted) {
                            StatusPill(text = "已限制后台", tone = PillTone.INFO)
                        }
                        if (app.isFrozen) {
                            StatusPill(text = "已冻结", tone = PillTone.NEUTRAL)
                        }
                    }
                }
            }

            if (isLoadingOps) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = colors.accentBlue
                )
            }

            Icon(
                imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (isExpanded) "收起控制面板" else "展开控制面板",
                tint = colors.textSecondary,
                modifier = Modifier.size(24.dp)
            )
        }

        AnimatedVisibility(visible = isExpanded) {
            Column(
                modifier = Modifier.fillMaxWidth()
            ) {
                SubtleDivider()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (app.isProtected) {
                        FeedbackBanner(
                            message = "受保护的系统核心组件，禁止限制后台运行以防系统异常",
                            tone = PillTone.WARNING
                        )
                    } else {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            VrDangerOutlinedButton(
                                text = "一键严格限制后台",
                                onClick = onRequestStrictRestrict,
                                enabled = l3Ready && opsLoaded && !isLoadingOps,
                                icon = Icons.Rounded.Block
                            )
                            VrSecondaryButton(
                                text = "恢复默认允许",
                                onClick = onRequestResetAllDefault,
                                enabled = l3Ready && opsLoaded && !isLoadingOps,
                                icon = Icons.Rounded.RestartAlt
                            )
                            VrSecondaryButton(
                                text = "刷新状态",
                                onClick = onRefreshOps,
                                enabled = l3Ready && !isLoadingOps,
                                icon = Icons.Rounded.Refresh
                            )
                        }
                    }

                    if (!l3Ready) {
                        FeedbackBanner(
                            message = "当前未激活 Shizuku，无法读取或修改此应用的 AppOps 状态。",
                            tone = PillTone.INFO,
                            actionLabel = "激活 Shizuku",
                            onAction = onOpenL3Guide
                        )
                    } else if (!loadError.isNullOrBlank()) {
                        FeedbackBanner(
                            message = "读取 AppOps 状态失败：$loadError",
                            tone = PillTone.DANGER,
                            actionLabel = "重试读取",
                            onAction = onRefreshOps
                        )
                    } else if (isLoadingOps && opModes == null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = colors.accentBlue
                            )
                            Text(
                                text = "正在查询 AppOps 当前状态...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = colors.elevatedSurface,
                        contentColor = colors.textPrimary,
                        tonalElevation = 0.dp,
                        shadowElevation = 0.dp,
                        border = BorderStroke(1.dp, colors.cardBorder)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            ManagedAppOp.entries.forEachIndexed { index, op ->
                                val mode = opModes?.get(op) ?: AppOpMode.UNKNOWN
                                ManagedAppOpRow(
                                    op = op,
                                    mode = mode,
                                    opsLoaded = opsLoaded,
                                    highlightBootPermission = op == ManagedAppOp.BOOT_COMPLETED &&
                                        app.hasBootCompletedPermission,
                                    isProtected = app.isProtected,
                                    l3Ready = l3Ready,
                                    busy = isLoadingOps,
                                    onToggle = { checked -> onToggleOp(op, checked) },
                                    onResetDefault = { onResetSingleOp(op) }
                                )
                                if (index < ManagedAppOp.entries.lastIndex) {
                                    SubtleDivider(modifier = Modifier.padding(horizontal = 14.dp))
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
private fun ManagedAppOpRow(
    op: ManagedAppOp,
    mode: AppOpMode,
    opsLoaded: Boolean,
    highlightBootPermission: Boolean,
    isProtected: Boolean,
    l3Ready: Boolean,
    busy: Boolean,
    onToggle: (Boolean) -> Unit,
    onResetDefault: () -> Unit
) {
    val colors = QuestBoxTheme.colors
    val modeTone = when {
        !opsLoaded -> PillTone.NEUTRAL
        mode == AppOpMode.ALLOW -> PillTone.SUCCESS
        mode == AppOpMode.IGNORE || mode == AppOpMode.DENY -> PillTone.WARNING
        else -> PillTone.NEUTRAL
    }
    val modeLabel = if (opsLoaded) mode.displayName else "未读取"
    val switchChecked = opsLoaded && !mode.isRestricted
    val switchInteractive = !isProtected && !busy && l3Ready && opsLoaded
    val resetEnabled = !isProtected && l3Ready && opsLoaded && !busy

    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val estimatedRowWidth = if (screenWidthDp >= 760) (screenWidthDp - 280).coerceAtMost(1060) else (screenWidthDp - 80)
    val useStackedLayout = estimatedRowWidth < 500

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isProtected || !opsLoaded) 0.62f else 1f)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {

        if (useStackedLayout) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Full-width clickable toggle header + Switch
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 56.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .toggleable(
                            value = switchChecked,
                            enabled = switchInteractive,
                            role = Role.Switch,
                            onValueChange = onToggle
                        )
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AppOpInfoColumn(
                        op = op,
                        modeLabel = modeLabel,
                        modeTone = modeTone,
                        highlightBootPermission = highlightBootPermission,
                        modifier = Modifier.weight(1f)
                    )
                    AppOpSwitch(
                        checked = switchChecked,
                        enabled = switchInteractive
                    )
                }

                // Dedicated full-width / right-aligned Reset action with safe spacing
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    VrSecondaryButton(
                        text = "恢复默认",
                        onClick = onResetDefault,
                        enabled = resetEnabled
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 64.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Whole left info + Switch area is one unified VR-friendly toggle row
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 56.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .toggleable(
                            value = switchChecked,
                            enabled = switchInteractive,
                            role = Role.Switch,
                            onValueChange = onToggle
                        )
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AppOpInfoColumn(
                        op = op,
                        modeLabel = modeLabel,
                        modeTone = modeTone,
                        highlightBootPermission = highlightBootPermission,
                        modifier = Modifier.weight(1f)
                    )
                    AppOpSwitch(
                        checked = switchChecked,
                        enabled = switchInteractive
                    )
                }

                VrSecondaryButton(
                    text = "恢复默认",
                    onClick = onResetDefault,
                    enabled = resetEnabled
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppOpInfoColumn(
    op: ManagedAppOp,
    modeLabel: String,
    modeTone: PillTone,
    highlightBootPermission: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = QuestBoxTheme.colors
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = op.title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = colors.textPrimary
            )
            StatusPill(text = modeLabel, tone = modeTone)
            if (highlightBootPermission) {
                StatusPill(text = "声明自启权限", tone = PillTone.WARNING)
            }
        }
        Text(
            text = op.description,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
        Text(
            text = op.opName,
            style = QuestBoxMonoTextStyle,
            color = colors.textTertiary
        )
    }
}

@Composable
private fun AppOpSwitch(
    checked: Boolean,
    enabled: Boolean
) {
    val colors = QuestBoxTheme.colors
    Switch(
        checked = checked,
        onCheckedChange = null,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = colors.accentBlue,
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = Color.White,
            uncheckedTrackColor = colors.cardSurface,
            uncheckedBorderColor = colors.cardBorder,
            disabledCheckedThumbColor = Color.White.copy(alpha = 0.65f),
            disabledCheckedTrackColor = colors.accentBlue.copy(alpha = 0.30f),
            disabledUncheckedThumbColor = colors.textTertiary,
            disabledUncheckedTrackColor = colors.cardSurface.copy(alpha = 0.5f),
            disabledUncheckedBorderColor = colors.cardBorder.copy(alpha = 0.5f)
        )
    )
}

@Composable
private fun VrFilterToggleChip(
    label: String,
    selected: Boolean,
    icon: ImageVector,
    onClick: () -> Unit
) {
    val colors = QuestBoxTheme.colors
    val containerColor = if (selected) colors.accentBlue.copy(alpha = 0.16f) else colors.elevatedSurface
    val contentColor = if (selected) colors.accentBlue else colors.textPrimary
    val borderColor = if (selected) colors.accentBlue.copy(alpha = 0.55f) else colors.cardBorder

    Surface(
        onClick = onClick,
        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        contentColor = contentColor,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SafeAppIcon(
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

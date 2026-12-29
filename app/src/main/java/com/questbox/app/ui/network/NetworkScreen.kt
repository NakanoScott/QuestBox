package com.questbox.app.ui.network

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiFind
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.questbox.app.domain.CaptivePortalPreset
import com.questbox.app.domain.NetworkSettingsState
import com.questbox.app.domain.NtpPreset
import com.questbox.app.domain.OperationLogEntry
import com.questbox.app.domain.PrivilegeSnapshot
import com.questbox.app.domain.ProbeResult
import com.questbox.app.domain.ResetStrategy
import com.questbox.app.domain.SavedWifiNetworkInfo
import com.questbox.app.domain.SettingEntryState
import com.questbox.app.domain.WifiAutoConnectState
import com.questbox.app.ui.components.ConfirmActionDialog
import com.questbox.app.ui.components.FeedbackBanner
import com.questbox.app.ui.components.GroupedCard
import com.questbox.app.ui.components.PillTone
import com.questbox.app.ui.components.StatusPill
import com.questbox.app.ui.components.SubtleDivider
import com.questbox.app.ui.components.VrDangerOutlinedButton
import com.questbox.app.ui.components.VrDialogContainer
import com.questbox.app.ui.components.VrPrimaryButton
import com.questbox.app.ui.components.VrSecondaryButton
import com.questbox.app.ui.theme.QuestBoxMonoTextStyle
import com.questbox.app.ui.theme.QuestBoxTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val NetworkCardShape = RoundedCornerShape(16.dp)
private val OptionCardShape = RoundedCornerShape(14.dp)
private val InnerBoxShape = RoundedCornerShape(12.dp)
private val SmallShape = RoundedCornerShape(10.dp)

private enum class RollbackTarget {
    CAPTIVE_PORTAL,
    NTP,
    ALL
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NetworkScreen(
    viewModel: NetworkViewModel,
    privileges: PrivilegeSnapshot,
    onOpenL2Guide: () -> Unit,
    onOpenL3Guide: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = QuestBoxTheme.colors
    var rollbackTarget by remember { mutableStateOf<RollbackTarget?>(null) }
    var showRebootConfirm by remember { mutableStateOf(false) }
    var logsExpanded by remember { mutableStateOf(false) }

    val canModifyOrReset = privileges.l2WriteSecureSettings || privileges.l3Ready

    // Re-inspect saved Wi-Fi networks whenever L3 Shizuku connects/reconnects
    LaunchedEffect(privileges.l3Ready) {
        if (privileges.l3Ready) {
            if (!uiState.wifiAutoConnect.loading) {
                viewModel.inspectSavedWifiNetworks(showFeedbackOnError = false)
            }
        } else {
            showRebootConfirm = false
        }
    }

    val standardPresets = remember {
        listOf(
            CaptivePortalPreset.XIAOMI,
            CaptivePortalPreset.HUAWEI,
            CaptivePortalPreset.QUALCOMM_CN
        )
    }

    Column(
        modifier = modifier.fillMaxSize()
    ) {
        // Pinned top feedback & effect notices
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (uiState.showEffectNotice) {
                FeedbackBanner(
                    message = "配置已写入，重启头显或重新开关 Wi-Fi 后生效",
                    tone = PillTone.SUCCESS,
                    actionLabel = if (privileges.l3Ready) "快捷重启头显" else "开启 L3 快捷重启",
                    onAction = {
                        if (privileges.l3Ready) {
                            showRebootConfirm = true
                        } else {
                            onOpenL3Guide()
                        }
                    },
                    onDismiss = viewModel::dismissEffectNotice
                )
            }

            val feedback = uiState.feedbackMessage
            if (!feedback.isNullOrBlank()) {
                FeedbackBanner(
                    message = feedback,
                    tone = uiState.feedbackTone,
                    onDismiss = viewModel::dismissFeedback
                )
            }
        }

        if (uiState.showEffectNotice || !uiState.feedbackMessage.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
        }

        // LazyColumn replaces verticalScroll for buttery 90Hz scroll & off-screen recycling
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!privileges.l2WriteSecureSettings) {
                item(key = "l2_missing_banner", contentType = "banner") {
                    FeedbackBanner(
                        message = if (privileges.l3Ready) {
                            "未检测到 L2 权限，当前可通过 L3 (Shizuku) 写入与还原配置；建议授予 L2 实现重启后免激活。"
                        } else {
                            "未检测到 L2 全局配置权限（WRITE_SECURE_SETTINGS）。你仍可查看当前值与实测 204 节点，点击右侧查看电脑有线 ADB 一键授权命令。"
                        },
                        tone = PillTone.WARNING,
                        actionLabel = "查看有线 ADB 命令",
                        onAction = onOpenL2Guide
                    )
                }
            }

            // ============================================================
            // Card 1: Wi-Fi Captive Portal Configuration
            // ============================================================
            item(key = "captive_portal_card", contentType = "captive_portal") {
                GroupedCard {
                    CardHeaderWithReset(
                        icon = Icons.Rounded.Wifi,
                        title = "Wi-Fi 连通性检测（Captive Portal）",
                        subtitle = "替换国内可达的 204 探测与备用回退节点，消除 Wi-Fi 叹号与 0 格信号假象",
                        isModified = uiState.settings.isCaptivePortalModified,
                        resetEnabled = !uiState.busy,
                        onResetClick = {
                            if (canModifyOrReset) {
                                rollbackTarget = RollbackTarget.CAPTIVE_PORTAL
                            } else {
                                onOpenL2Guide()
                            }
                        }
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    val captiveEntries = remember(uiState.settings) {
                        buildList {
                            add(uiState.settings.captivePortalMode)
                            add(uiState.settings.captivePortalHttpUrl)
                            add(uiState.settings.captivePortalHttpsUrl)
                            if (!uiState.settings.captivePortalFallbackUrl.isDefault) {
                                add(uiState.settings.captivePortalFallbackUrl)
                            }
                            if (!uiState.settings.captivePortalOtherFallbackUrls.isDefault) {
                                add(uiState.settings.captivePortalOtherFallbackUrls)
                            }
                        }
                    }

                    CurrentValuesBox(
                        title = "当前系统 Settings.Global 实时值",
                        entries = captiveEntries,
                        onRefresh = { viewModel.refreshSettings(syncSelection = false) }
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = "选择预设或自定义 204 节点",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        standardPresets.forEach { preset ->
                            val selected = uiState.selectedPresetId == preset.id
                            val probeResult = uiState.probeResults[preset.id]
                            val isProbing = uiState.probingId == preset.id

                            SelectableOptionCard(
                                selected = selected,
                                title = preset.title,
                                subtitle = preset.subtitle,
                                badge = if (preset.recommended) {
                                    { StatusPill(text = "推荐", tone = PillTone.INFO) }
                                } else {
                                    null
                                },
                                onClick = { viewModel.selectCaptivePortalPreset(preset.id) }
                            ) {
                                if (isProbing || probeResult != null) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    ProbeResultRow(isProbing = isProbing, result = probeResult)
                                }
                            }
                        }

                        // Custom URL Preset Card
                        val customSelected = uiState.selectedPresetId == NetworkViewModel.CUSTOM_PRESET_ID
                        val customProbe = uiState.probeResults[NetworkViewModel.CUSTOM_PRESET_ID]
                        val customProbing = uiState.probingId == NetworkViewModel.CUSTOM_PRESET_ID

                        SelectableOptionCard(
                            selected = customSelected,
                            title = "自定义 URL 节点",
                            subtitle = "手动指定支持 HTTP 204 响应的 HTTP / HTTPS 探测地址",
                            onClick = { viewModel.selectCaptivePortalPreset(NetworkViewModel.CUSTOM_PRESET_ID) }
                        ) {
                            if (customProbing || customProbe != null) {
                                Spacer(modifier = Modifier.height(8.dp))
                                ProbeResultRow(isProbing = customProbing, result = customProbe)
                            }
                            AnimatedVisibility(visible = customSelected) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    VrOutlinedTextField(
                                        value = uiState.customHttpUrl,
                                        onValueChange = viewModel::updateCustomHttpUrl,
                                        label = "HTTP 探测地址",
                                        placeholder = NetworkViewModel.DEFAULT_CUSTOM_HTTP_URL
                                    )
                                    VrOutlinedTextField(
                                        value = uiState.customHttpsUrl,
                                        onValueChange = viewModel::updateCustomHttpsUrl,
                                        label = "HTTPS 探测地址",
                                        placeholder = NetworkViewModel.DEFAULT_CUSTOM_HTTPS_URL
                                    )
                                }
                            }
                        }

                        // Disable Captive Portal Detection (Fallback)
                        val disablePreset = CaptivePortalPreset.DISABLE_DETECTION
                        val disableSelected = uiState.selectedPresetId == disablePreset.id
                        SelectableOptionCard(
                            selected = disableSelected,
                            title = disablePreset.title,
                            subtitle = disablePreset.subtitle,
                            badge = { StatusPill(text = "备选", tone = PillTone.WARNING) },
                            onClick = { viewModel.selectCaptivePortalPreset(disablePreset.id) }
                        ) {
                            if (!disablePreset.warning.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(SmallShape)
                                        .background(colors.warningOrange.copy(alpha = 0.12f))
                                        .border(
                                            1.dp,
                                            colors.warningOrange.copy(alpha = 0.35f),
                                            SmallShape
                                        )
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Warning,
                                        contentDescription = null,
                                        tint = colors.warningOrange,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = disablePreset.warning,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.warningOrange
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    SubtleDivider()
                    Spacer(modifier = Modifier.height(14.dp))

                    val canProbeSelected = uiState.selectedPresetId != CaptivePortalPreset.DISABLE_DETECTION.id
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        VrSecondaryButton(
                            text = if (uiState.probingId != null) "正在实测 204 节点…" else "实测 204 节点",
                            icon = Icons.Rounded.Speed,
                            enabled = canProbeSelected && uiState.probingId == null && !uiState.busy,
                            onClick = viewModel::probeSelectedPreset
                        )
                        VrPrimaryButton(
                            text = if (canModifyOrReset) {
                                "写入选中的 Wi-Fi 检测配置"
                            } else {
                                "写入 Wi-Fi 配置（需 L2）"
                            },
                            icon = Icons.Rounded.Save,
                            enabled = !uiState.busy,
                            loading = uiState.busy,
                            onClick = {
                                if (canModifyOrReset) {
                                    viewModel.applySelectedCaptivePortal()
                                } else {
                                    onOpenL2Guide()
                                }
                            }
                        )
                    }
                }
            }

            // ============================================================
            // Card 2: WLAN "无法自动连接" Diagnostic & One-Tap Repair (L3)
            // ============================================================
            item(key = "wifi_autoconnect_card", contentType = "wifi_autoconnect") {
                WifiAutoConnectRepairCard(
                    state = uiState.wifiAutoConnect,
                    l3Ready = privileges.l3Ready,
                    onRefresh = { viewModel.inspectSavedWifiNetworks(showFeedbackOnError = true) },
                    onRepairAll = { viewModel.repairWifiAutoConnect() },
                    onRepairSingle = { netId -> viewModel.repairWifiAutoConnect(listOf(netId)) },
                    onOpenL3Guide = onOpenL3Guide
                )
            }

            // ============================================================
            // Card 3: NTP Time Server Configuration
            // ============================================================
            item(key = "ntp_card", contentType = "ntp") {
                GroupedCard {
                    CardHeaderWithReset(
                        icon = Icons.Rounded.Schedule,
                        title = "NTP 时间服务器配置",
                        subtitle = "配置国内低延迟 NTP 校时服务器，防止证书与商店时间校验异常",
                        isModified = uiState.settings.isNtpModified,
                        resetEnabled = !uiState.busy,
                        onResetClick = {
                            if (canModifyOrReset) {
                                rollbackTarget = RollbackTarget.NTP
                            } else {
                                onOpenL2Guide()
                            }
                        }
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    CurrentValuesBox(
                        title = "当前系统 ntp_server 实时值",
                        entries = listOf(uiState.settings.ntpServer),
                        onRefresh = { viewModel.refreshSettings(syncSelection = false) }
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        NtpPreset.entries.forEach { preset ->
                            val selected = uiState.selectedNtpId == preset.id
                            SelectableOptionCard(
                                selected = selected,
                                title = preset.title,
                                subtitle = preset.host,
                                badge = if (preset.recommended) {
                                    { StatusPill(text = "推荐", tone = PillTone.INFO) }
                                } else {
                                    null
                                },
                                onClick = { viewModel.selectNtpPreset(preset.id) }
                            )
                        }

                        val customNtpSelected = uiState.selectedNtpId == NetworkViewModel.CUSTOM_NTP_ID
                        SelectableOptionCard(
                            selected = customNtpSelected,
                            title = "自定义 NTP 服务器",
                            subtitle = "手动填写 NTP 域名或 IP 地址",
                            onClick = { viewModel.selectNtpPreset(NetworkViewModel.CUSTOM_NTP_ID) }
                        ) {
                            AnimatedVisibility(visible = customNtpSelected) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 12.dp)
                                ) {
                                    VrOutlinedTextField(
                                        value = uiState.customNtpHost,
                                        onValueChange = viewModel::updateCustomNtpHost,
                                        label = "NTP 服务器地址",
                                        placeholder = "例如：ntp.ntsc.ac.cn"
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    SubtleDivider()
                    Spacer(modifier = Modifier.height(14.dp))

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        VrPrimaryButton(
                            text = if (canModifyOrReset) {
                                "写入 NTP 配置"
                            } else {
                                "写入 NTP 配置（需 L2）"
                            },
                            icon = Icons.Rounded.Save,
                            enabled = !uiState.busy,
                            loading = uiState.busy,
                            onClick = {
                                if (canModifyOrReset) {
                                    viewModel.applySelectedNtp()
                                } else {
                                    onOpenL2Guide()
                                }
                            }
                        )
                    }
                }
            }

            // ============================================================
            // Card 4: Collapsible Persisted Operation Log (DataStore)
            // ============================================================
            if (uiState.operationLogs.isNotEmpty()) {
                item(key = "operation_logs_card", contentType = "logs") {
                    GroupedCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(SmallShape)
                                .clickable(role = Role.Button) { logsExpanded = !logsExpanded }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                tint = colors.accentBlue,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "最近操作日志（已持久化）",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = "共记录 ${uiState.operationLogs.size} 条配置变更与还原记录",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                            Icon(
                                imageVector = if (logsExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = if (logsExpanded) "收起日志" else "展开日志",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        AnimatedVisibility(visible = logsExpanded) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SubtleDivider()
                                uiState.operationLogs.take(10).forEach { log ->
                                    OperationLogRow(entry = log)
                                }
                            }
                        }
                    }
                }
            }
        }

        // ============================================================
        // Pinned Global Rollback Footer Bar (quest_3.md §5.2)
        // ============================================================
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp, top = 4.dp),
            shape = NetworkCardShape,
            color = colors.cardSurface,
            contentColor = colors.textPrimary,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            border = BorderStroke(1.dp, colors.cardBorder)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                VrDangerOutlinedButton(
                    text = "一键回退所有网络设置为官方默认",
                    icon = Icons.Rounded.Restore,
                    enabled = !uiState.busy,
                    onClick = {
                        if (canModifyOrReset) {
                            rollbackTarget = RollbackTarget.ALL
                        } else {
                            onOpenL2Guide()
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    // Rollback Confirmation Dialog
    val activeRollbackTarget = rollbackTarget
    if (activeRollbackTarget != null) {
        NetworkRollbackDialog(
            target = activeRollbackTarget,
            settings = uiState.settings,
            onConfirmStrategy = { strategy ->
                rollbackTarget = null
                when (activeRollbackTarget) {
                    RollbackTarget.CAPTIVE_PORTAL -> viewModel.resetCaptivePortal(strategy)
                    RollbackTarget.NTP -> viewModel.resetNtpServer(strategy)
                    RollbackTarget.ALL -> viewModel.resetAllNetworkSettings(strategy)
                }
            },
            onDismiss = { rollbackTarget = null }
        )
    }

    // Reboot Confirmation Dialog (L3)
    if (showRebootConfirm) {
        ConfirmActionDialog(
            title = "确认重启 Quest 3 头显？",
            message = "将通过 Shizuku 执行系统重启，使新的 Wi-Fi 连通性检测与 NTP 时间配置彻底生效。请确认当前没有未保存的游戏或应用进度。",
            confirmText = "确认重启头显",
            isDanger = true,
            onConfirm = {
                showRebootConfirm = false
                viewModel.rebootDevice()
            },
            onDismiss = { showRebootConfirm = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WifiAutoConnectRepairCard(
    state: WifiAutoConnectState,
    l3Ready: Boolean,
    onRefresh: () -> Unit,
    onRepairAll: () -> Unit,
    onRepairSingle: (Int) -> Unit,
    onOpenL3Guide: () -> Unit
) {
    val colors = QuestBoxTheme.colors
    val brokenCount = state.brokenNetworks.size

    GroupedCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            HeaderIconBox(icon = Icons.Rounded.WifiFind)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "WLAN「无法自动连接」一键修复",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                Text(
                    text = "此前因 Google 204 检测超时被系统永久拉黑的已保存 WLAN（NETWORK_SELECTION_DISABLED_NO_INTERNET_PERMANENT）不会随修改 204 节点自动解除，在此一键清除禁用标记即可恢复自动重连。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            if (l3Ready && state.loaded) {
                StatusPill(
                    text = if (brokenCount > 0) "$brokenCount 个异常" else "全部正常",
                    tone = if (brokenCount > 0) PillTone.WARNING else PillTone.SUCCESS
                )
            } else if (!l3Ready) {
                StatusPill(text = "需 L3", tone = PillTone.WARNING)
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (!l3Ready) {
            FeedbackBanner(
                message = "读取并重置系统 Wi-Fi 自动连接黑名单需要 L3 (Shizuku) 权限。用电脑数据线连接 Quest 3 运行一条 ADB 命令即可立即开启。",
                tone = PillTone.INFO,
                actionLabel = "查看有线 ADB 命令",
                onAction = onOpenL3Guide
            )
        } else {
            if (!state.errorMessage.isNullOrBlank()) {
                FeedbackBanner(
                    message = state.errorMessage,
                    tone = PillTone.DANGER
                )
                Spacer(modifier = Modifier.height(10.dp))
            }

            if (state.loading && !state.loaded) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = colors.accentBlue
                    )
                    Text(
                        text = "正在扫描系统已保存的 WLAN 自动连接状态…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }
            } else if (state.networks.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(InnerBoxShape)
                        .background(colors.elevatedSurface)
                        .border(1.dp, colors.cardBorder, InnerBoxShape)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "已保存 WLAN 列表（共 ${state.networks.size} 个）",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textSecondary
                        )
                        if (brokenCount == 0) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = colors.successGreen,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "全部可自动连接",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.successGreen
                                )
                            }
                        }
                    }

                    state.networks.forEachIndexed { index, wifi ->
                        SavedWifiRow(
                            wifi = wifi,
                            repairing = state.repairing,
                            onRepairSingle = { onRepairSingle(wifi.networkId) }
                        )
                        if (index < state.networks.lastIndex) {
                            SubtleDivider()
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
                VrPrimaryButton(
                    text = when {
                        state.repairing -> "正在修复…"
                        brokenCount > 0 -> "一键修复全部异常 WLAN ($brokenCount)"
                        else -> "所有 WLAN 均已可自动连接"
                    },
                    icon = Icons.Rounded.AutoFixHigh,
                    enabled = !state.loading && !state.repairing && brokenCount > 0,
                    loading = state.repairing,
                    onClick = onRepairAll
                )

                VrSecondaryButton(
                    text = if (state.loading) "检测中…" else "重新检测 WLAN 状态",
                    icon = Icons.Rounded.Refresh,
                    enabled = !state.loading && !state.repairing,
                    onClick = onRefresh
                )
            }
        }
    }
}

@Composable
private fun SavedWifiRow(
    wifi: SavedWifiNetworkInfo,
    repairing: Boolean,
    onRepairSingle: () -> Unit
) {
    val colors = QuestBoxTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = wifi.ssid.ifBlank { "未知 SSID (#${wifi.networkId})" },
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                StatusPill(
                    text = when {
                        wifi.needsAutoConnectRepair -> "无法自动连接"
                        wifi.currentlyConnected -> "已连接"
                        else -> "可自动连接"
                    },
                    tone = when {
                        wifi.needsAutoConnectRepair -> PillTone.WARNING
                        wifi.currentlyConnected -> PillTone.INFO
                        else -> PillTone.SUCCESS
                    }
                )
            }
            Text(
                text = wifi.statusDescription,
                style = MaterialTheme.typography.bodySmall,
                color = if (wifi.needsAutoConnectRepair) colors.warningOrange else colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (wifi.needsAutoConnectRepair) {
            VrSecondaryButton(
                text = "修复",
                enabled = !repairing,
                onClick = onRepairSingle
            )
        }
    }
}

@Composable
private fun OperationLogRow(entry: OperationLogEntry) {
    val colors = QuestBoxTheme.colors
    val timeText = remember(entry.timestampMs) {
        SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault()).format(Date(entry.timestampMs))
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(SmallShape)
            .background(colors.elevatedSurface)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = entry.action,
                style = MaterialTheme.typography.labelLarge,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.width(8.dp))
            StatusPill(
                text = if (entry.success) "成功" else "失败",
                tone = if (entry.success) PillTone.SUCCESS else PillTone.DANGER
            )
        }
        Text(
            text = "$timeText · ${entry.detail}",
            style = QuestBoxMonoTextStyle,
            color = colors.textSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CardHeaderWithReset(
    icon: ImageVector,
    title: String,
    subtitle: String,
    isModified: Boolean,
    resetEnabled: Boolean,
    onResetClick: () -> Unit
) {
    val colors = QuestBoxTheme.colors
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val estimatedCardWidth = if (screenWidthDp >= 760) (screenWidthDp - 256).coerceAtMost(1088) else (screenWidthDp - 56)
    val stackActions = estimatedCardWidth < 520

    if (stackActions) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HeaderIconBox(icon = icon)
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                StatusPill(
                    text = if (isModified) "已修改" else "官方默认",
                    tone = if (isModified) PillTone.INFO else PillTone.SUCCESS
                )
                VrSecondaryButton(
                    text = "还原默认",
                    icon = Icons.Rounded.Restore,
                    enabled = resetEnabled,
                    onClick = onResetClick
                )
            }
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HeaderIconBox(icon = icon)
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatusPill(
                    text = if (isModified) "已修改" else "官方默认",
                    tone = if (isModified) PillTone.INFO else PillTone.SUCCESS
                )
                VrSecondaryButton(
                    text = "还原默认",
                    icon = Icons.Rounded.Restore,
                    enabled = resetEnabled,
                    onClick = onResetClick
                )
            }
        }
    }
}

@Composable
private fun HeaderIconBox(icon: ImageVector) {
    val colors = QuestBoxTheme.colors
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(SmallShape)
            .background(colors.accentBlue.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.accentBlue,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun CurrentValuesBox(
    title: String,
    entries: List<SettingEntryState>,
    onRefresh: () -> Unit
) {
    val colors = QuestBoxTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(InnerBoxShape)
            .background(colors.elevatedSurface)
            .border(1.dp, colors.cardBorder, InnerBoxShape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Surface(
                onClick = onRefresh,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                shape = SmallShape,
                color = colors.cardSurface,
                contentColor = colors.textPrimary,
                border = BorderStroke(1.dp, colors.cardBorder),
                tonalElevation = 0.dp,
                shadowElevation = 0.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "刷新当前系统值",
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "回读刷新",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        entries.forEach { entry ->
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = entry.key,
                        style = QuestBoxMonoTextStyle.copy(fontWeight = FontWeight.Medium),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    StatusPill(
                        text = if (entry.currentValue == null) "官方默认" else "已修改",
                        tone = if (entry.currentValue == null) PillTone.SUCCESS else PillTone.INFO
                    )
                }
                SelectionContainer {
                    Text(
                        text = if (entry.currentValue == null) {
                            "官方默认（未覆盖）"
                        } else {
                            "当前值：${entry.currentValue}"
                        },
                        style = QuestBoxMonoTextStyle,
                        color = if (entry.currentValue == null) colors.successGreen else colors.textPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectableOptionCard(
    selected: Boolean,
    title: String,
    subtitle: String,
    badge: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
    extraContent: (@Composable () -> Unit)? = null
) {
    val colors = QuestBoxTheme.colors
    val borderColor = if (selected) colors.accentBlue else colors.cardBorder
    val bgColor = if (selected) colors.accentBlue.copy(alpha = 0.10f) else colors.elevatedSurface

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clip(OptionCardShape)
            .background(bgColor)
            .border(width = if (selected) 1.5.dp else 1.dp, color = borderColor, shape = OptionCardShape)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            RadioButton(
                selected = selected,
                onClick = null,
                colors = RadioButtonDefaults.colors(
                    selectedColor = colors.accentBlue,
                    unselectedColor = colors.textTertiary
                )
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (badge != null) {
                        badge()
                    }
                }
                Text(
                    text = subtitle,
                    style = QuestBoxMonoTextStyle,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (extraContent != null) {
            extraContent()
        }
    }
}

@Composable
private fun ProbeResultRow(
    isProbing: Boolean,
    result: ProbeResult?
) {
    val colors = QuestBoxTheme.colors
    if (isProbing) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = colors.accentBlue
            )
            Text(
                text = "正在发起 HTTP / HTTPS 204 实测…",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
    } else if (result != null) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (result.isSuccess204) {
                    StatusPill(
                        text = "HTTP 204 正常 · ${result.latencyMs} ms",
                        tone = PillTone.SUCCESS
                    )
                } else {
                    val codePart = result.statusCode?.let { "HTTP $it" } ?: "连接失败"
                    StatusPill(
                        text = "$codePart · ${result.latencyMs} ms",
                        tone = PillTone.DANGER
                    )
                }
            }
            if (!result.errorMessage.isNullOrBlank()) {
                Text(
                    text = result.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.dangerRed
                )
            }
        }
    }
}

@Composable
private fun VrOutlinedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    val colors = QuestBoxTheme.colors
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp),
        singleLine = true,
        textStyle = QuestBoxMonoTextStyle.copy(color = colors.textPrimary),
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium
            )
        },
        placeholder = {
            Text(
                text = placeholder,
                style = QuestBoxMonoTextStyle,
                color = colors.textTertiary
            )
        },
        shape = InnerBoxShape,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = colors.accentBlue,
            unfocusedBorderColor = colors.cardBorder,
            focusedLabelColor = colors.accentBlue,
            unfocusedLabelColor = colors.textSecondary,
            cursorColor = colors.accentBlue,
            focusedContainerColor = colors.cardSurface,
            unfocusedContainerColor = colors.cardSurface
        )
    )
}

@Composable
private fun NetworkRollbackDialog(
    target: RollbackTarget,
    settings: NetworkSettingsState,
    onConfirmStrategy: (ResetStrategy) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = QuestBoxTheme.colors

    val targetEntries = when (target) {
        RollbackTarget.CAPTIVE_PORTAL -> listOf(
            settings.captivePortalMode,
            settings.captivePortalHttpUrl,
            settings.captivePortalHttpsUrl,
            settings.captivePortalFallbackUrl,
            settings.captivePortalOtherFallbackUrls
        )
        RollbackTarget.NTP -> listOf(settings.ntpServer)
        RollbackTarget.ALL -> listOf(
            settings.captivePortalMode,
            settings.captivePortalHttpUrl,
            settings.captivePortalHttpsUrl,
            settings.captivePortalFallbackUrl,
            settings.captivePortalOtherFallbackUrls,
            settings.ntpServer
        )
    }

    val title = when (target) {
        RollbackTarget.CAPTIVE_PORTAL -> "还原 Wi-Fi 连通性检测配置"
        RollbackTarget.NTP -> "还原 NTP 时间服务器配置"
        RollbackTarget.ALL -> "一键回退所有网络设置"
    }

    val description = when (target) {
        RollbackTarget.CAPTIVE_PORTAL ->
            "将清除 captive_portal_mode、HTTP/HTTPS 与备用回退节点的自定义覆盖，恢复为 Horizon OS 出厂默认行为。"
        RollbackTarget.NTP ->
            "将清除 ntp_server 的自定义覆盖，恢复为 Horizon OS 出厂默认校时服务器。"
        RollbackTarget.ALL ->
            "将一次性还原全部网络与时间 Settings.Global 配置（Wi-Fi 204 检测参数、备用回退节点与 NTP 服务器），确保完全可逆。"
    }

    val snapshottedEntries = targetEntries.filter { it.snapshotSaved }
    val hasNonNullSnapshot = snapshottedEntries.any { it.hasNonNullSnapshot }

    VrDialogContainer(
        onDismissRequest = onDismiss,
        maxWidth = 560.dp,
        header = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Restore,
                    contentDescription = null,
                    tint = colors.dangerRed,
                    modifier = Modifier.size(24.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
            }
        },
        footer = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                VrDangerOutlinedButton(
                    text = "彻底清除为系统默认",
                    icon = Icons.Rounded.RestartAlt,
                    onClick = { onConfirmStrategy(ResetStrategy.CLEAR_TO_SYSTEM_DEFAULT) },
                    modifier = Modifier.fillMaxWidth()
                )

                if (hasNonNullSnapshot) {
                    VrPrimaryButton(
                        text = "恢复到修改前快照（未修改项保持不变）",
                        icon = Icons.Rounded.Restore,
                        onClick = { onConfirmStrategy(ResetStrategy.RESTORE_SNAPSHOT) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                VrSecondaryButton(
                    text = "取消",
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    ) {
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary
        )

        if (snapshottedEntries.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(InnerBoxShape)
                    .background(colors.elevatedSurface)
                    .border(1.dp, colors.cardBorder, InnerBoxShape)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "首次修改前的快照记录：",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.accentBlue
                )
                targetEntries.forEach { entry ->
                    val summary = when {
                        !entry.snapshotSaved -> "未修改（恢复快照时保持原样）"
                        entry.snapshotValue == null -> "官方默认（SYSTEM_DEFAULT）"
                        else -> entry.snapshotValue
                    }
                    Text(
                        text = "${entry.key} = $summary",
                        style = QuestBoxMonoTextStyle,
                        color = if (entry.snapshotSaved) colors.textPrimary else colors.textTertiary
                    )
                }
            }
        }
    }
}

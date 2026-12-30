package com.questbox.app.ui.update

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.questbox.app.domain.OperationLogEntry
import com.questbox.app.domain.OtaUpdateBlockStatus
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
import com.questbox.app.ui.network.NetworkViewModel
import com.questbox.app.ui.theme.QuestBoxMonoTextStyle
import com.questbox.app.ui.theme.QuestBoxTheme
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val AutoUpdateCardShape = RoundedCornerShape(16.dp)
private val InnerPanelShape = RoundedCornerShape(12.dp)
private val SmallBadgeBoxShape = RoundedCornerShape(10.dp)

private const val CLASH_PROCESS_OTA_RULE = "- PROCESS-NAME,com.oculus.updater,REJECT"

private const val ROUTER_DNS_OTA_RULES = """# 1) 拦截 OTA 固件更新域名（推荐，不影响大部分联网）
- DOMAIN-SUFFIX,updates.oculus.com,REJECT
- DOMAIN,graph-fallback.oculus.com,REJECT
- DOMAIN,graph.facebook-hardware.com,REJECT
# 2) 如需连“检查更新”也彻底阻断可取消下方注释（注意：会同时影响官方商店）
# - DOMAIN,graph.oculus.com,REJECT
# - DOMAIN,meta.graph.meta.com,REJECT
# - DOMAIN,securecdn.oculus.com,REJECT"""

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AutoUpdateScreen(
    viewModel: NetworkViewModel,
    privileges: PrivilegeSnapshot,
    onOpenL3Guide: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val status = uiState.otaBlockStatus
    val colors = QuestBoxTheme.colors
    val clipboardManager = LocalClipboardManager.current

    var pendingOtaBlockAction by remember { mutableStateOf<Boolean?>(null) }
    var copiedTag by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(copiedTag) {
        if (copiedTag != null) {
            delay(2500)
            copiedTag = null
        }
    }

    LaunchedEffect(privileges.l3Ready) {
        if (privileges.l3Ready) {
            if (!status.loading) {
                viewModel.inspectOtaUpdateBlockStatus(showFeedbackOnError = false)
            }
        } else {
            pendingOtaBlockAction = null
        }
    }

    val otaLogs = remember(uiState.operationLogs) {
        uiState.operationLogs.filter { it.action.contains("自动更新") }.take(8)
    }

    val isBlocking = status.mutating && status.mutatingTargetBlock == true
    val isRestoring = status.mutating && status.mutatingTargetBlock == false

    Column(
        modifier = modifier.fillMaxSize()
    ) {
        // Pinned top feedback banner (scoped exclusively to AutoUpdateScreen)
        val feedback = uiState.otaFeedbackMessage
        val hasTopBanner = !feedback.isNullOrBlank() || copiedTag != null
        if (hasTopBanner) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!feedback.isNullOrBlank()) {
                    FeedbackBanner(
                        message = feedback,
                        tone = uiState.otaFeedbackTone,
                        onDismiss = viewModel::dismissOtaFeedback
                    )
                }

                if (copiedTag != null) {
                    FeedbackBanner(
                        message = "已复制网络屏蔽规则到剪贴板",
                        tone = PillTone.SUCCESS
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // ============================================================
            // Card 1: One-Tap Control & Overview
            // ============================================================
            item(key = "ota_hero_card", contentType = "ota_hero") {
                GroupedCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(SmallBadgeBoxShape)
                                .background(colors.accentBlue.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = null,
                                tint = colors.accentBlue,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "Quest 3 系统自动更新彻底拦截",
                                style = MaterialTheme.typography.titleLarge,
                                color = colors.textPrimary
                            )
                            Text(
                                text = "绕过 Horizon OS 对 pm disable-user 的锁死限制，精准针对 com.oculus.updater 独立 UID 施加内核 eBPF 断网与 6 层后台压制，不碰商店、联机游戏与 Clash。",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                        when {
                            !privileges.l3Ready -> StatusPill(text = "需 L3", tone = PillTone.WARNING)
                            status.isFullyBlocked -> StatusPill(text = "已全面拦截", tone = PillTone.SUCCESS)
                            status.isPartiallyBlocked -> StatusPill(text = "部分拦截", tone = PillTone.WARNING)
                            status.loaded -> StatusPill(text = "官方默认", tone = PillTone.NEUTRAL)
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    if (!privileges.l3Ready) {
                        FeedbackBanner(
                            message = "内核级 eBPF 断网与系统更新服务压制需要 L3 (Shizuku) 权限，请在电脑打开项目主页执行有线 ADB 启动命令即可立即激活。",
                            tone = PillTone.WARNING,
                            actionLabel = "查看电脑开启指引",
                            onAction = onOpenL3Guide
                        )
                    } else {
                        if (!status.errorMessage.isNullOrBlank()) {
                            FeedbackBanner(
                                message = status.errorMessage,
                                tone = PillTone.DANGER
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                        }

                        if (status.isPartiallyBlocked && !status.ebpfFirewallBlocked) {
                            FeedbackBanner(
                                message = "检测到持久层规则仍生效，但内核 eBPF 防火墙链已随上次重启重置；点击下方按钮即可重新开启内核级断网。",
                                tone = PillTone.WARNING
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                        }

                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            VrPrimaryButton(
                                text = when {
                                    isBlocking && status.isFullyBlocked -> "正在加固…"
                                    isBlocking -> "正在关闭自动更新…"
                                    status.isFullyBlocked -> "重新加固拦截"
                                    else -> "一键彻底关闭自动更新"
                                },
                                icon = if (status.isFullyBlocked) Icons.Rounded.Shield else Icons.Rounded.Block,
                                enabled = !status.loading && !status.mutating,
                                loading = isBlocking,
                                onClick = { pendingOtaBlockAction = true }
                            )

                            VrSecondaryButton(
                                text = if (status.loading) "检测中…" else "刷新实时状态",
                                icon = Icons.Rounded.Refresh,
                                enabled = !status.loading && !status.mutating,
                                onClick = { viewModel.inspectOtaUpdateBlockStatus(showFeedbackOnError = true) }
                            )
                        }
                    }
                }
            }

            // ============================================================
            // Card 2: 6-Layer Real-Time Status Breakdown
            // ============================================================
            if (privileges.l3Ready) {
                item(key = "ota_layers_card", contentType = "ota_layers") {
                    GroupedCard {
                        SectionHeader(
                            title = "6 层防护实时状态",
                            subtitle = if (status.updaterUid > 0) {
                                "目标系统更新服务：com.oculus.updater (独立 UID ${status.updaterUid})"
                            } else {
                                "目标系统更新服务：com.oculus.updater"
                            },
                            trailing = {
                                if (status.loading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = colors.accentBlue
                                    )
                                }
                            }
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        if (status.loading && !status.loaded) {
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
                                    text = "正在读取内核 eBPF 与系统更新策略状态…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textSecondary
                                )
                            }
                        } else {
                            OtaProtectionLayerList(status = status)
                        }
                    }
                }
            }

            // ============================================================
            // Card 3: Permanent Network Block Rules (Clash / Router DNS)
            // ============================================================
            item(key = "ota_network_rules_card", contentType = "ota_rules") {
                GroupedCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(SmallBadgeBoxShape)
                                .background(colors.accentBlue.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Router,
                                contentDescription = null,
                                tint = colors.accentBlue,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "永久断链：Clash / 路由器网络屏蔽规则",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary
                            )
                            Text(
                                text = "配合头显本机 Clash 或家庭软路由/AdGuard 使用，重启头显后无需重新激活 Shizuku 也能永久屏蔽官方更新链接。",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    RuleCopyBox(
                        title = "方式一（最推荐）：头显本机 Clash / Mihomo 精准按包名屏蔽",
                        subtitle = "放到 rules 最顶部，100% 仅阻断 OSUpdater 进程，完全不影响 Meta 商店、联机游戏与账号登录",
                        ruleText = CLASH_PROCESS_OTA_RULE,
                        badgeText = "零副作用",
                        badgeTone = PillTone.SUCCESS,
                        copied = copiedTag == "clash_proc",
                        onCopy = {
                            clipboardManager.setText(AnnotatedString(CLASH_PROCESS_OTA_RULE))
                            copiedTag = "clash_proc"
                        }
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    RuleCopyBox(
                        title = "方式二：路由器 / Clash / AdGuard 官方更新域名屏蔽规则",
                        subtitle = "直接提取自 Quest 3 本机 /system_ext/priv-app/OSUpdater/OSUpdater.apk",
                        ruleText = ROUTER_DNS_OTA_RULES,
                        badgeText = "路由通用",
                        badgeTone = PillTone.INFO,
                        copied = copiedTag == "dns_rules",
                        onCopy = {
                            clipboardManager.setText(AnnotatedString(ROUTER_DNS_OTA_RULES))
                            copiedTag = "dns_rules"
                        }
                    )
                }
            }

            // ============================================================
            // Card 4: Recent Auto-Update Operation Logs
            // ============================================================
            if (otaLogs.isNotEmpty()) {
                item(key = "ota_logs_card", contentType = "ota_logs") {
                    GroupedCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                tint = colors.accentBlue,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "自动更新拦截操作记录",
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            otaLogs.forEach { entry ->
                                OtaLogRow(entry = entry)
                            }
                        }
                    }
                }
            }
        }

        // ============================================================
        // Pinned One-Tap Restore Footer Bar (matches NetworkScreen)
        // ============================================================
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp, top = 4.dp),
            shape = AutoUpdateCardShape,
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
                    text = when {
                        isRestoring -> "正在还原设置并开启自动更新…"
                        privileges.l3Ready -> "一键还原设置（开启自动更新）"
                        else -> "一键还原设置（开启自动更新 · 需 L3）"
                    },
                    icon = Icons.Rounded.Restore,
                    enabled = !status.loading && !status.mutating,
                    loading = isRestoring,
                    onClick = {
                        if (privileges.l3Ready) {
                            pendingOtaBlockAction = false
                        } else {
                            onOpenL3Guide()
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    // Confirmation Dialog for Block / Restore (Two-step confirmation to prevent misclicks)
    val action = pendingOtaBlockAction
    if (action != null) {
        val alreadyDefaultNote = if (!action && status.loaded && !status.isFullyBlocked && !status.isPartiallyBlocked) {
            "当前实时检测显示已处于官方默认（允许自动更新）状态；如怀疑存在残留策略，仍可继续执行一次完整还原以确保全部 6 项归位。\n\n"
        } else {
            ""
        }
        ConfirmActionDialog(
            title = if (action) "确认彻底关闭 Quest 3 自动更新？" else "确认一键还原设置（开启自动更新）？",
            message = if (action) {
                "将针对系统更新服务 com.oculus.updater 应用 6 层防护（内核 eBPF 专属断网防火墙 + 移出系统省电白名单 + AppOps 后台/保活限制 + NetPolicy 黑名单 + 强停进程 + 全局 OTA 开关）。\n\n仅作用于更新服务独立 UID，不影响 Meta 商店、联机游戏与 Clash/NekoBox；随时可通过底部按钮一键还原并开启自动更新。"
            } else {
                "${alreadyDefaultNote}确定将自动更新拦截设置一键还原为官方默认并重新开启 Quest 3 系统自动更新吗？\n\n将依次还原以下 6 项系统策略：\n" +
                    "• 解除 com.oculus.updater 内核 eBPF 断网防火墙规则\n" +
                    "• 恢复系统省电白名单（DeviceIdle）\n" +
                    "• 将 4 项 AppOps 后台 / 保活 / 唤醒策略恢复为默认（default）\n" +
                    "• 移出 NetPolicy 后台联网黑名单\n" +
                    "• 清除全局 OTA 关闭开关（ota_disable_automatic_update）\n" +
                    "• 将更新服务休眠桶恢复为正常活跃状态（active）\n\n" +
                    "提示：还原后头显将恢复自动检测与下载系统固件更新；若您此前在 Clash 或路由器中手动添加了屏蔽规则，需在对应工具中同步移除。"
            },
            confirmText = if (action) "确认一键彻底关闭" else "确认还原并开启自动更新",
            isDanger = !action,
            onConfirm = {
                pendingOtaBlockAction = null
                viewModel.setOtaUpdateBlocked(action)
            },
            onDismiss = { pendingOtaBlockAction = null }
        )
    }
}

@Composable
private fun OtaProtectionLayerList(status: OtaUpdateBlockStatus) {
    val colors = QuestBoxTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = InnerPanelShape,
        color = colors.elevatedSurface,
        border = BorderStroke(1.dp, colors.cardBorder),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LayerRow(
                title = "1. 内核 eBPF 专属断网防火墙",
                detail = "内核层直接丢弃 OSUpdater 全部 TCP/UDP/DNS 数据包并切断现有连接（重启后需重新激活）",
                active = status.ebpfFirewallBlocked,
                activeLabel = "已阻断",
                inactiveLabel = "未启用"
            )
            SubtleDivider()
            LayerRow(
                title = "2. 移出系统省电白名单 (DeviceIdle)",
                detail = "防止 OSUpdater 在头显息屏待机或插电时绕过休眠机制自动拉起下载",
                active = status.deviceIdleRemoved,
                activeLabel = "已移出",
                inactiveLabel = "在白名单"
            )
            SubtleDivider()
            LayerRow(
                title = "3. AppOps 后台 / 前台保活 / 唤醒限制",
                detail = "限制 RUN_IN_BACKGROUND、RUN_ANY_IN_BACKGROUND、START_FOREGROUND 与 WAKE_LOCK（重启持久）",
                statusLabel = when {
                    status.appOpsRestricted -> "已限制"
                    status.anyAppOpsRestricted -> "部分限制"
                    else -> "默认允许"
                },
                statusTone = when {
                    status.appOpsRestricted -> PillTone.SUCCESS
                    status.anyAppOpsRestricted -> PillTone.WARNING
                    else -> PillTone.NEUTRAL
                }
            )
            SubtleDivider()
            LayerRow(
                title = "4. NetPolicy 后台联网黑名单",
                detail = "将 OSUpdater UID 加入系统网络策略后台限制黑名单（写入 netpolicy.xml，重启持久）",
                active = status.netPolicyBlacklisted,
                activeLabel = "已拉黑",
                inactiveLabel = "未拉黑"
            )
            SubtleDivider()
            LayerRow(
                title = "5. Android 全局 OTA 自动更新开关",
                detail = "Settings.Global.ota_disable_automatic_update = 1（重启持久）",
                active = status.globalOtaFlagDisabled,
                activeLabel = "已关闭",
                inactiveLabel = "默认开启"
            )
            SubtleDivider()
            LayerRow(
                title = "6. OSUpdater 后台进程状态",
                detail = "强行停止 com.oculus.updater 进程并设为受限休眠桶 (restricted)",
                active = !status.updaterRunning,
                activeLabel = "已停止",
                inactiveLabel = "运行中"
            )
        }
    }
}

@Composable
private fun LayerRow(
    title: String,
    detail: String,
    active: Boolean,
    activeLabel: String,
    inactiveLabel: String
) {
    LayerRow(
        title = title,
        detail = detail,
        statusLabel = if (active) activeLabel else inactiveLabel,
        statusTone = if (active) PillTone.SUCCESS else PillTone.NEUTRAL
    )
}

@Composable
private fun LayerRow(
    title: String,
    detail: String,
    statusLabel: String,
    statusTone: PillTone
) {
    val colors = QuestBoxTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = colors.textPrimary
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
        StatusPill(
            text = statusLabel,
            tone = statusTone
        )
    }
}

@Composable
private fun RuleCopyBox(
    title: String,
    subtitle: String,
    ruleText: String,
    badgeText: String,
    badgeTone: PillTone,
    copied: Boolean,
    onCopy: () -> Unit
) {
    val colors = QuestBoxTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(InnerPanelShape)
            .background(colors.elevatedSurface)
            .border(1.dp, colors.cardBorder, InnerPanelShape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    StatusPill(text = badgeText, tone = badgeTone)
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            VrSecondaryButton(
                text = if (copied) "已复制" else "复制规则",
                icon = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                onClick = onCopy
            )
        }
        SelectionContainer {
            Text(
                text = ruleText,
                style = QuestBoxMonoTextStyle,
                color = colors.textPrimary
            )
        }
    }
}

@Composable
private fun OtaLogRow(entry: OperationLogEntry) {
    val colors = QuestBoxTheme.colors
    val timeText = remember(entry.timestampMs) {
        SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault()).format(Date(entry.timestampMs))
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(SmallBadgeBoxShape)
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
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
    }
}

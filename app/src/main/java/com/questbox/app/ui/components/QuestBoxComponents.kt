package com.questbox.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.questbox.app.domain.PrivilegeSnapshot
import com.questbox.app.domain.ShizukuStatus
import com.questbox.app.domain.ThemeMode
import com.questbox.app.ui.theme.QuestBoxMonoTextStyle
import com.questbox.app.ui.theme.QuestBoxTheme

private const val QUESTBOX_REPO_URL = "https://github.com/NakanoScott/QuestBox"

private val PillShape = RoundedCornerShape(50)
private val CardShape = RoundedCornerShape(16.dp)
private val ButtonShape = RoundedCornerShape(12.dp)
private val BannerShape = RoundedCornerShape(14.dp)
private val SmallButtonShape = RoundedCornerShape(10.dp)

enum class PillTone {
    SUCCESS,
    WARNING,
    DANGER,
    INFO,
    NEUTRAL
}

@Composable
private fun toneAccentColor(tone: PillTone): Color {
    val colors = QuestBoxTheme.colors
    return when (tone) {
        PillTone.SUCCESS -> colors.successGreen
        PillTone.WARNING -> colors.warningOrange
        PillTone.DANGER -> colors.dangerRed
        PillTone.INFO -> colors.accentBlue
        PillTone.NEUTRAL -> colors.textSecondary
    }
}

/**
 * Crisp capsule status badge with 14% tinted fill and 1dp tinted border.
 */
@Composable
fun StatusPill(
    text: String,
    tone: PillTone,
    modifier: Modifier = Modifier
) {
    val accent = toneAccentColor(tone)

    Row(
        modifier = modifier
            .clip(PillShape)
            .background(accent.copy(alpha = 0.14f))
            .border(width = 1.dp, color = accent.copy(alpha = 0.34f), shape = PillShape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(accent)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * iOS Settings-style grouped inset card: 16dp corners, 1dp hairline border, zero heavy elevation.
 */
@Composable
fun GroupedCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    borderColor: Color? = null,
    backgroundColor: Color? = null,
    borderWidth: Dp = 1.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = QuestBoxTheme.colors
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = CardShape,
        color = backgroundColor ?: colors.cardSurface,
        contentColor = colors.textPrimary,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(borderWidth, borderColor ?: colors.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            content = content
        )
    }
}

/**
 * Clean section header with optional subtitle and trailing action/status slot.
 */
@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = QuestBoxTheme.colors
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(12.dp))
            trailing()
        }
    }
}

/**
 * Subtle 1dp hairline divider matching the card border tone.
 */
@Composable
fun SubtleDivider(
    modifier: Modifier = Modifier
) {
    HorizontalDivider(
        modifier = modifier.fillMaxWidth(),
        thickness = 1.dp,
        color = QuestBoxTheme.colors.divider
    )
}

/**
 * Primary VR-friendly button (minHeight 50dp, 12dp radius, flat Apple Blue fill).
 */
@Composable
fun VrPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: ImageVector? = null
) {
    val colors = QuestBoxTheme.colors
    val isInteractive = enabled && !loading

    Button(
        onClick = onClick,
        enabled = isInteractive,
        modifier = modifier.defaultMinSize(minHeight = 50.dp),
        shape = ButtonShape,
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 0.dp,
            pressedElevation = 0.dp,
            focusedElevation = 0.dp,
            hoveredElevation = 0.dp,
            disabledElevation = 0.dp
        ),
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.accentBlue,
            contentColor = Color.White,
            disabledContainerColor = colors.accentBlue.copy(alpha = 0.35f),
            disabledContentColor = Color.White.copy(alpha = 0.65f)
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = Color.White
            )
            Spacer(modifier = Modifier.width(8.dp))
        } else if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 2,
            textAlign = TextAlign.Center,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Secondary VR-friendly button (minHeight 48dp, 12dp radius, elevated surface + hairline border).
 */
@Composable
fun VrSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null
) {
    val colors = QuestBoxTheme.colors
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.defaultMinSize(minHeight = 48.dp),
        shape = ButtonShape,
        border = BorderStroke(
            width = 1.dp,
            color = if (enabled) colors.cardBorder else colors.cardBorder.copy(alpha = 0.5f)
        ),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = colors.elevatedSurface,
            contentColor = colors.textPrimary,
            disabledContainerColor = colors.elevatedSurface.copy(alpha = 0.45f),
            disabledContentColor = colors.textTertiary
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 2,
            textAlign = TextAlign.Center,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * High-visibility destructive / reset outlined button (minHeight 52dp, 12dp radius, 1.5dp red border).
 */
@Composable
fun VrDangerOutlinedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: ImageVector? = null
) {
    val colors = QuestBoxTheme.colors
    val red = colors.dangerRed
    val isInteractive = enabled && !loading
    OutlinedButton(
        onClick = onClick,
        enabled = isInteractive,
        modifier = modifier.defaultMinSize(minHeight = 52.dp),
        shape = ButtonShape,
        border = BorderStroke(
            width = 1.5.dp,
            color = if (isInteractive) red else red.copy(alpha = 0.35f)
        ),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = red.copy(alpha = 0.10f),
            contentColor = red,
            disabledContainerColor = red.copy(alpha = 0.04f),
            disabledContentColor = red.copy(alpha = 0.40f)
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = red
            )
            Spacer(modifier = Modifier.width(8.dp))
        } else if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 2,
            textAlign = TextAlign.Center,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Full-row VR-friendly toggle switch row (minHeight 56dp, whole row clickable when enabled).
 */
@Composable
fun VrSwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    badge: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = QuestBoxTheme.colors

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clip(ButtonShape)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
            .alpha(if (enabled) 1f else 0.55f)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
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
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (badge != null) {
                    badge()
                }
            }
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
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

/**
 * Inline status / feedback banner using LocalConfiguration width (no BoxWithConstraints subcomposition).
 */
@Composable
fun FeedbackBanner(
    message: String,
    tone: PillTone,
    onDismiss: (() -> Unit)? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val accent = toneAccentColor(tone)
    val colors = QuestBoxTheme.colors
    val icon = when (tone) {
        PillTone.SUCCESS -> Icons.Rounded.CheckCircle
        PillTone.WARNING -> Icons.Rounded.Warning
        PillTone.DANGER -> Icons.Rounded.Error
        PillTone.INFO, PillTone.NEUTRAL -> Icons.Rounded.Info
    }
    val hasAction = !actionLabel.isNullOrBlank() && onAction != null
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val estimatedContentWidth = if (screenWidthDp >= 760) screenWidthDp - 224 else screenWidthDp - 24
    val stackActionBelow = hasAction && estimatedContentWidth < 460

    Box(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .clip(BannerShape)
            .background(accent.copy(alpha = 0.12f))
            .border(width = 1.dp, color = accent.copy(alpha = 0.35f), shape = BannerShape)
            .padding(
                start = 14.dp,
                end = if (onDismiss != null) 6.dp else 14.dp,
                top = 8.dp,
                bottom = 8.dp
            )
    ) {
        if (stackActionBelow) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    if (onDismiss != null) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "关闭提示",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                OutlinedButton(
                    onClick = onAction,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = if (onDismiss != null) 8.dp else 0.dp)
                        .defaultMinSize(minHeight = 48.dp),
                    shape = SmallButtonShape,
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = accent.copy(alpha = 0.14f),
                        contentColor = accent
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 2,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                if (hasAction) {
                    OutlinedButton(
                        onClick = onAction,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        shape = SmallButtonShape,
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = accent.copy(alpha = 0.14f),
                            contentColor = accent
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = actionLabel,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 2,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                if (onDismiss != null) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "关闭提示",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Unified VR-safe dialog shell using LocalConfiguration instead of BoxWithConstraints.
 */
@Composable
fun VrDialogContainer(
    onDismissRequest: () -> Unit,
    maxWidth: Dp = 560.dp,
    header: @Composable () -> Unit,
    footer: @Composable (dialogInnerWidth: Dp) -> Unit,
    body: @Composable ColumnScope.() -> Unit
) {
    val colors = QuestBoxTheme.colors
    val config = LocalConfiguration.current
    val cappedHeight = (config.screenHeightDp.dp * 0.88f).coerceAtLeast(240.dp)
    val availableWidth = (config.screenWidthDp.dp - 32.dp).coerceAtLeast(240.dp)
    val dialogWidth = maxWidth.coerceAtMost(availableWidth)
    val innerWidth = (dialogWidth - 40.dp).coerceAtLeast(200.dp)

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = maxWidth)
                    .heightIn(max = cappedHeight),
                shape = CardShape,
                color = colors.cardSurface,
                contentColor = colors.textPrimary,
                tonalElevation = 0.dp,
                shadowElevation = 0.dp,
                border = BorderStroke(1.dp, colors.cardBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    header()

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        content = body
                    )

                    SubtleDivider()

                    footer(innerWidth)
                }
            }
        }
    }
}

/**
 * VR-friendly confirmation dialog for high-risk actions (reset, freeze, uninstall, batch edit).
 */
@Composable
fun ConfirmActionDialog(
    title: String,
    message: String,
    confirmText: String,
    cancelText: String = "取消",
    isDanger: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = QuestBoxTheme.colors
    VrDialogContainer(
        onDismissRequest = onDismiss,
        maxWidth = 520.dp,
        header = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isDanger) {
                    Icon(
                        imageVector = Icons.Rounded.Warning,
                        contentDescription = null,
                        tint = colors.dangerRed,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
            }
        },
        footer = { innerWidth ->
            if (innerWidth < 360.dp) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isDanger) {
                        VrDangerOutlinedButton(
                            text = confirmText,
                            onClick = onConfirm,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        VrPrimaryButton(
                            text = confirmText,
                            onClick = onConfirm,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    VrSecondaryButton(
                        text = cancelText,
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)
                ) {
                    VrSecondaryButton(
                        text = cancelText,
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    )
                    if (isDanger) {
                        VrDangerOutlinedButton(
                            text = confirmText,
                            onClick = onConfirm,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        VrPrimaryButton(
                            text = confirmText,
                            onClick = onConfirm,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    ) {
        SelectionContainer {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                color = colors.textSecondary
            )
        }
    }
}

/**
 * Explicit 3-choice theme dialog so VR users never accidentally flash full-white light mode
 * from a single misclick on a cycling button.
 */
@Composable
fun ThemeSelectionDialog(
    currentMode: ThemeMode,
    onSelectMode: (ThemeMode) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = QuestBoxTheme.colors
    val options = remember {
        listOf(
            Triple(ThemeMode.DARK, "深色模式（推荐）", "低眩光深空灰，专为 VR 头显长时间阅读优化"),
            Triple(ThemeMode.SYSTEM, "跟随系统", "自动匹配 Horizon OS 当前深浅色外观"),
            Triple(ThemeMode.LIGHT, "浅色模式", "明亮苹果风白底卡片，适合强光透视环境")
        )
    }

    VrDialogContainer(
        onDismissRequest = onDismiss,
        maxWidth = 460.dp,
        header = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.DarkMode,
                    contentDescription = null,
                    tint = colors.accentBlue,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "外观主题设置",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary
                )
            }
        },
        footer = {
            VrSecondaryButton(
                text = "关闭",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth()
            )
        }
    ) {
        options.forEach { (mode, title, subtitle) ->
            val selected = mode == currentMode
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 56.dp)
                    .clip(ButtonShape)
                    .background(
                        if (selected) colors.accentBlue.copy(alpha = 0.12f) else colors.elevatedSurface
                    )
                    .border(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) colors.accentBlue else colors.cardBorder,
                        shape = ButtonShape
                    )
                    .selectable(
                        selected = selected,
                        role = Role.RadioButton,
                        onClick = {
                            onSelectMode(mode)
                            onDismiss()
                        }
                    )
                    .padding(horizontal = 14.dp, vertical = 12.dp),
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
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                        color = colors.textPrimary
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }
        }
    }
}

/**
 * Persistent compact privilege bar showing L1 / L2 / L3 status pills, refresh, and theme selector.
 * Uses LocalConfiguration instead of BoxWithConstraints to eliminate resize subcomposition.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PermissionStatusBar(
    privileges: PrivilegeSnapshot,
    themeMode: ThemeMode,
    onClickL2: () -> Unit,
    onClickL3: () -> Unit,
    onOpenThemePicker: () -> Unit,
    onRefreshPrivileges: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = QuestBoxTheme.colors
    val l2Tone = if (privileges.l2WriteSecureSettings) PillTone.SUCCESS else PillTone.WARNING
    val l3Tone = when (privileges.l3ShizukuStatus) {
        ShizukuStatus.READY -> PillTone.SUCCESS
        ShizukuStatus.UNAUTHORIZED, ShizukuStatus.NOT_RUNNING -> PillTone.WARNING
        ShizukuStatus.NOT_INSTALLED -> PillTone.NEUTRAL
    }

    val (themeIcon, themeLabel) = when (themeMode) {
        ThemeMode.DARK -> Icons.Rounded.DarkMode to "深色"
        ThemeMode.LIGHT -> Icons.Rounded.LightMode to "浅色"
        ThemeMode.SYSTEM -> Icons.Rounded.BrightnessAuto to "系统"
    }

    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val barWidthDp = if (screenWidthDp >= 760) (screenWidthDp - 224).coerceAtMost(1120) else (screenWidthDp - 24)
    val compact = barWidthDp < 540

    val l1Text = if (compact) "L1 就绪" else "L1 基础: 已就绪"
    val l2Text = if (compact) {
        if (privileges.l2WriteSecureSettings) "L2 已就绪" else "L2 未授权"
    } else {
        if (privileges.l2WriteSecureSettings) "L2 全局配置: 已就绪" else "L2 全局配置: 未授权"
    }
    val l3Text = if (compact) {
        "L3 ${privileges.l3ShizukuStatus.label}"
    } else {
        "L3 Shizuku: ${privileges.l3ShizukuStatus.label}"
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = CardShape,
        color = colors.cardSurface,
        contentColor = colors.textPrimary,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(1.dp, colors.cardBorder)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            if (compact) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        StatusPill(text = l1Text, tone = PillTone.SUCCESS)

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatusBarActionButton(
                                icon = Icons.Rounded.Refresh,
                                contentDescription = "刷新权限状态",
                                label = null,
                                showChevron = false,
                                onClick = onRefreshPrivileges
                            )
                            StatusBarActionButton(
                                icon = themeIcon,
                                contentDescription = "外观主题设置（当前：$themeLabel）",
                                label = null,
                                showChevron = false,
                                onClick = onOpenThemePicker
                            )
                        }
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PrivilegeInteractiveChip(
                            text = l2Text,
                            tone = l2Tone,
                            onClick = onClickL2
                        )
                        PrivilegeInteractiveChip(
                            text = l3Text,
                            tone = l3Tone,
                            onClick = onClickL3
                        )
                    }
                }
            } else {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatusPill(
                            text = l1Text,
                            tone = PillTone.SUCCESS,
                            modifier = Modifier.align(Alignment.CenterVertically)
                        )
                        PrivilegeInteractiveChip(
                            text = l2Text,
                            tone = l2Tone,
                            onClick = onClickL2
                        )
                        PrivilegeInteractiveChip(
                            text = l3Text,
                            tone = l3Tone,
                            onClick = onClickL3
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatusBarActionButton(
                            icon = Icons.Rounded.Refresh,
                            contentDescription = "刷新权限状态",
                            label = null,
                            showChevron = false,
                            onClick = onRefreshPrivileges
                        )
                        StatusBarActionButton(
                            icon = themeIcon,
                            contentDescription = "外观主题设置",
                            label = themeLabel,
                            showChevron = true,
                            onClick = onOpenThemePicker
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusBarActionButton(
    icon: ImageVector,
    contentDescription: String,
    label: String?,
    showChevron: Boolean,
    onClick: () -> Unit
) {
    val colors = QuestBoxTheme.colors
    Surface(
        onClick = onClick,
        modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
        shape = ButtonShape,
        color = colors.elevatedSurface,
        contentColor = colors.textPrimary,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(1.dp, colors.cardBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (label != null) 12.dp else 0.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(18.dp)
            )
            if (label != null) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1
                )
            }
            if (showChevron) {
                Icon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

/**
 * Full-height (>= 48dp) clickable privilege badge whose visible border matches its VR hitbox 1:1.
 */
@Composable
private fun PrivilegeInteractiveChip(
    text: String,
    tone: PillTone,
    onClick: () -> Unit
) {
    val accent = toneAccentColor(tone)

    Surface(
        onClick = onClick,
        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
        shape = ButtonShape,
        color = accent.copy(alpha = 0.14f),
        contentColor = accent,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.42f))
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = accent.copy(alpha = 0.85f),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

/**
 * Highlights the QuestBox GitHub project URL so users can open it on their PC browser
 * and copy the wired ADB commands directly (since Quest 3 and PC clipboards do not sync).
 */
@Composable
private fun PcGuideRepoCard(
    sectionHint: String
) {
    val colors = QuestBoxTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ButtonShape)
            .background(colors.accentBlue.copy(alpha = 0.08f))
            .border(1.dp, colors.accentBlue.copy(alpha = 0.35f), ButtonShape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Computer,
                    contentDescription = null,
                    tint = colors.accentBlue,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "请在电脑浏览器打开项目主页复制命令",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            StatusPill(text = "电脑端操作", tone = PillTone.INFO)
        }

        Text(
            text = "头显剪贴板与电脑不同步，且有线 ADB 命令需在电脑终端执行。请直接在电脑浏览器访问下方项目主页，从项目介绍中一键复制命令并运行：",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(SmallButtonShape)
                .background(colors.cardSurface)
                .border(1.dp, colors.cardBorder, SmallButtonShape)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Public,
                contentDescription = null,
                tint = colors.accentBlue,
                modifier = Modifier.size(18.dp)
            )
            SelectionContainer(modifier = Modifier.weight(1f)) {
                Text(
                    text = QUESTBOX_REPO_URL,
                    style = QuestBoxMonoTextStyle.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.accentBlue
                )
            }
        }

        Text(
            text = sectionHint,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
    }
}

/**
 * L2 WRITE_SECURE_SETTINGS PC wired ADB guide dialog directing users to copy commands on their PC.
 */
@Composable
fun L2AdbGuideDialog(
    privileges: PrivilegeSnapshot,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = QuestBoxTheme.colors

    VrDialogContainer(
        onDismissRequest = onDismiss,
        maxWidth = 600.dp,
        header = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Terminal,
                        contentDescription = null,
                        tint = colors.accentBlue,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "L2 全局配置 · 电脑开启指引",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary,
                        maxLines = 2
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                StatusPill(
                    text = if (privileges.l2WriteSecureSettings) "已就绪" else "未授权",
                    tone = if (privileges.l2WriteSecureSettings) PillTone.SUCCESS else PillTone.WARNING
                )
            }
        },
        footer = { innerWidth ->
            val refreshLabel = if (privileges.l2WriteSecureSettings) "刷新状态" else "已执行，刷新状态"
            if (innerWidth < 400.dp) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    VrPrimaryButton(
                        text = refreshLabel,
                        icon = Icons.Rounded.Refresh,
                        onClick = onRefresh,
                        modifier = Modifier.fillMaxWidth()
                    )
                    VrSecondaryButton(
                        text = "关闭",
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    VrPrimaryButton(
                        text = refreshLabel,
                        icon = Icons.Rounded.Refresh,
                        onClick = onRefresh,
                        modifier = Modifier.weight(1.2f)
                    )
                    VrSecondaryButton(
                        text = "关闭",
                        onClick = onDismiss,
                        modifier = Modifier.weight(0.8f)
                    )
                }
            }
        }
    ) {
        Text(
            text = "L2 全局配置权限（WRITE_SECURE_SETTINGS）用于修改与还原 Wi-Fi 204 检测节点及 NTP 校时服务器。只需通过电脑有线 ADB 授权一次即永久生效，重启头显不会失效（卸载应用前持续有效）。",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary
        )

        if (privileges.l2WriteSecureSettings) {
            FeedbackBanner(
                message = "L2 全局配置权限已就绪，可直接修改与还原网络设置。",
                tone = PillTone.SUCCESS
            )
        }

        PcGuideRepoCard(
            sectionHint = "进入页面后查看「电脑有线 ADB 完整指令速查」→ 第 3 步（单开 L2）或第 5 步（一键同时开启 L2 + L3）。"
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(ButtonShape)
                .background(colors.elevatedSurface)
                .border(1.dp, colors.cardBorder, ButtonShape)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "操作步骤",
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary
            )
            GuideStepRow(
                step = "1",
                text = "用 USB-C 数据线连接 Quest 3 与电脑，戴上头显勾选「始终允许此计算机进行 USB 调试」。"
            )
            GuideStepRow(
                step = "2",
                text = "在电脑浏览器打开上方项目主页，复制第 3 步（仅开 L2）或第 5 步（L2 + L3 一步到位）命令并在电脑终端运行。"
            )
            GuideStepRow(
                step = "3",
                text = "执行完成后回到本窗口点击下方「已执行，刷新状态」，顶部 L2 变为「已就绪」即可。"
            )
        }
    }
}

/**
 * L3 Shizuku PC wired ADB guide dialog directing users to copy commands on their PC,
 * while preserving in-headset Shizuku authorization and status refresh actions.
 */
@Composable
fun L3ShizukuGuideDialog(
    privileges: PrivilegeSnapshot,
    errorHint: String?,
    onRequestPermission: () -> Unit,
    onOpenShizukuApp: () -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = QuestBoxTheme.colors
    val status = privileges.l3ShizukuStatus
    val statusTone = when (status) {
        ShizukuStatus.READY -> PillTone.SUCCESS
        ShizukuStatus.UNAUTHORIZED, ShizukuStatus.NOT_RUNNING -> PillTone.WARNING
        ShizukuStatus.NOT_INSTALLED -> PillTone.NEUTRAL
    }
    val effectiveHint = errorHint ?: privileges.l3PermissionDeniedHint

    VrDialogContainer(
        onDismissRequest = onDismiss,
        maxWidth = 620.dp,
        header = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Security,
                        contentDescription = null,
                        tint = colors.accentBlue,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "L3 Shizuku · 电脑开启指引",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary,
                        maxLines = 2
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                StatusPill(
                    text = status.label,
                    tone = statusTone
                )
            }
        },
        footer = { innerWidth ->
            val primaryLabel = when (status) {
                ShizukuStatus.READY -> "Shizuku 已授权"
                ShizukuStatus.UNAUTHORIZED -> "一键请求 Shizuku 授权"
                ShizukuStatus.NOT_RUNNING -> "已执行，刷新状态"
                ShizukuStatus.NOT_INSTALLED -> "已安装并执行，刷新"
            }
            val primaryIcon = when (status) {
                ShizukuStatus.READY -> Icons.Rounded.Check
                ShizukuStatus.UNAUTHORIZED -> Icons.Rounded.Security
                ShizukuStatus.NOT_RUNNING, ShizukuStatus.NOT_INSTALLED -> Icons.Rounded.Refresh
            }
            val primaryClick = when (status) {
                ShizukuStatus.READY -> ({})
                ShizukuStatus.UNAUTHORIZED -> onRequestPermission
                ShizukuStatus.NOT_RUNNING, ShizukuStatus.NOT_INSTALLED -> onRefresh
            }
            val showSecondaryRefresh = status == ShizukuStatus.UNAUTHORIZED || status == ShizukuStatus.READY
            val showOpenShizuku = status == ShizukuStatus.NOT_RUNNING

            if (innerWidth < 500.dp) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    VrPrimaryButton(
                        text = primaryLabel,
                        icon = primaryIcon,
                        enabled = status != ShizukuStatus.READY,
                        onClick = primaryClick,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (showSecondaryRefresh) {
                            VrSecondaryButton(
                                text = "刷新状态",
                                icon = Icons.Rounded.Refresh,
                                onClick = onRefresh,
                                modifier = Modifier.weight(1f)
                            )
                        } else if (showOpenShizuku) {
                            VrSecondaryButton(
                                text = "打开 Shizuku",
                                icon = Icons.AutoMirrored.Rounded.OpenInNew,
                                onClick = onOpenShizukuApp,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        VrSecondaryButton(
                            text = "关闭",
                            onClick = onDismiss,
                            modifier = Modifier.weight(if (showSecondaryRefresh || showOpenShizuku) 0.75f else 1f)
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    VrPrimaryButton(
                        text = primaryLabel,
                        icon = primaryIcon,
                        enabled = status != ShizukuStatus.READY,
                        onClick = primaryClick,
                        modifier = Modifier.weight(1.25f)
                    )
                    if (showSecondaryRefresh) {
                        VrSecondaryButton(
                            text = "刷新状态",
                            icon = Icons.Rounded.Refresh,
                            onClick = onRefresh,
                            modifier = Modifier.weight(0.85f)
                        )
                    } else if (showOpenShizuku) {
                        VrSecondaryButton(
                            text = "打开 Shizuku",
                            icon = Icons.AutoMirrored.Rounded.OpenInNew,
                            onClick = onOpenShizukuApp,
                            modifier = Modifier.weight(0.95f)
                        )
                    }
                    VrSecondaryButton(
                        text = "关闭",
                        onClick = onDismiss
                    )
                }
            }
        }
    ) {
        Text(
            text = "Shizuku 提供 ADB Shell（UID 2000）权限，可解锁 WLAN「无法自动连接」一键修复、关闭自动更新、自启动与后台管控、应用冻结/批量卸载与权限直改。头显重启后需在电脑重新执行一次启动命令，但此前写入的策略均持久保留。",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary
        )

        if (!effectiveHint.isNullOrBlank()) {
            FeedbackBanner(
                message = effectiveHint,
                tone = PillTone.WARNING
            )
        } else {
            val (statusMsg, bannerTone) = when (status) {
                ShizukuStatus.READY ->
                    "Shizuku（L3）已就绪，全部高级功能已解锁。" to PillTone.SUCCESS
                ShizukuStatus.UNAUTHORIZED ->
                    "检测到 Shizuku 服务正在运行！点击下方「一键请求 Shizuku 授权」并在弹窗中选择「始终允许」即可完成激活。" to PillTone.INFO
                ShizukuStatus.NOT_RUNNING ->
                    "已检测到 Shizuku 应用但服务尚未运行：无需在头显内手动折腾无线调试，直接用电脑打开项目主页执行启动命令即可一步启动。" to PillTone.WARNING
                ShizukuStatus.NOT_INSTALLED ->
                    "未检测到 Shizuku 应用（moe.shizuku.privileged.api）：请先按项目主页说明安装 Shizuku APK，再用电脑有线 ADB 一键启动。" to PillTone.WARNING
            }
            FeedbackBanner(
                message = statusMsg,
                tone = bannerTone
            )
        }

        PcGuideRepoCard(
            sectionHint = "进入页面后查看「电脑有线 ADB 完整指令速查」→ 前置条件（Shizuku 官方下载链接）及第 4 步（直接启动 Shizuku）/ 第 5 步（L2 + L3 一步到位）。"
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(ButtonShape)
                .background(colors.elevatedSurface)
                .border(1.dp, colors.cardBorder, ButtonShape)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "电脑有线开启步骤（推荐，无需在头显内手动启动 Shizuku）",
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary
            )
            GuideStepRow(
                step = "1",
                text = "如尚未安装 Shizuku，先从项目主页提供的官方 Releases 链接下载并安装 APK 到头显（装好即可，无需手动在头显里配置启动）。"
            )
            GuideStepRow(
                step = "2",
                text = "用 USB-C 数据线连接 Quest 3 与电脑，并在头显中勾选「始终允许此计算机进行 USB 调试」。"
            )
            GuideStepRow(
                step = "3",
                text = "在电脑浏览器打开上方项目主页，复制第 4 步（单开 L3）或第 5 步（L2 + L3 一起开）命令并在电脑终端运行。"
            )
            GuideStepRow(
                step = "4",
                text = "回到本窗口点击下方「已执行，刷新状态」，待识别到服务运行后点击「一键请求 Shizuku 授权」并选择「始终允许」。"
            )
        }
    }
}

@Composable
private fun GuideStepRow(
    step: String,
    text: String
) {
    val colors = QuestBoxTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(colors.accentBlue.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = step,
                style = MaterialTheme.typography.labelMedium,
                color = colors.accentBlue
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            modifier = Modifier.weight(1f)
        )
    }
}

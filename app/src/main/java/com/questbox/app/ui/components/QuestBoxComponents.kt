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
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Usb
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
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
import kotlinx.coroutines.delay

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
 * Reusable wired ADB command card with one-tap clipboard copy and confirmation state.
 */
@Composable
private fun AdbCommandCard(
    title: String,
    subtitle: String? = null,
    command: String,
    badgeText: String? = null,
    badgeTone: PillTone = PillTone.INFO,
    onCopy: (String) -> Unit,
    copied: Boolean
) {
    val colors = QuestBoxTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ButtonShape)
            .background(colors.elevatedSurface)
            .border(1.dp, colors.cardBorder, ButtonShape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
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
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (!badgeText.isNullOrBlank()) {
                    StatusPill(text = badgeText, tone = badgeTone)
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            OutlinedButton(
                onClick = { onCopy(command) },
                modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                shape = SmallButtonShape,
                border = BorderStroke(
                    1.dp,
                    if (copied) colors.successGreen else colors.accentBlue.copy(alpha = 0.55f)
                ),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = if (copied) {
                        colors.successGreen.copy(alpha = 0.14f)
                    } else {
                        colors.accentBlue.copy(alpha = 0.12f)
                    },
                    contentColor = if (copied) colors.successGreen else colors.accentBlue
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Icon(
                    imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (copied) "已复制" else "复制命令",
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }

        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }

        SelectionContainer {
            Text(
                text = command,
                style = QuestBoxMonoTextStyle,
                color = colors.textPrimary
            )
        }
    }
}

/**
 * L2 WRITE_SECURE_SETTINGS wired ADB guide dialog with one-tap copy for L2 and combined L2+L3 commands.
 */
@Composable
fun L2AdbGuideDialog(
    privileges: PrivilegeSnapshot,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = QuestBoxTheme.colors
    val clipboardManager = LocalClipboardManager.current
    var copiedTag by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(copiedTag) {
        if (copiedTag != null) {
            delay(2500)
            copiedTag = null
        }
    }

    val copyWithTag: (String, String) -> Unit = { tag, cmd ->
        clipboardManager.setText(AnnotatedString(cmd))
        copiedTag = tag
    }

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
                        imageVector = Icons.Rounded.Terminal,
                        contentDescription = null,
                        tint = colors.accentBlue,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "L2 全局配置 · 电脑有线 ADB 引导",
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
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (innerWidth < 500.dp) {
                    VrPrimaryButton(
                        text = if (copiedTag == "l2") "已复制 L2 命令" else "一键复制 L2 授权命令",
                        icon = if (copiedTag == "l2") Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                        onClick = { copyWithTag("l2", privileges.adbGrantL2Command) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        VrSecondaryButton(
                            text = "已执行，刷新",
                            icon = Icons.Rounded.Refresh,
                            onClick = onRefresh,
                            modifier = Modifier.weight(1f)
                        )
                        VrSecondaryButton(
                            text = "关闭",
                            onClick = onDismiss,
                            modifier = Modifier.weight(0.75f)
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        VrPrimaryButton(
                            text = if (copiedTag == "l2") "已复制 L2 命令" else "一键复制 L2 命令",
                            icon = if (copiedTag == "l2") Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                            onClick = { copyWithTag("l2", privileges.adbGrantL2Command) },
                            modifier = Modifier.weight(1.2f)
                        )
                        VrSecondaryButton(
                            text = "已执行，刷新",
                            icon = Icons.Rounded.Refresh,
                            onClick = onRefresh,
                            modifier = Modifier.weight(1f)
                        )
                        VrSecondaryButton(
                            text = "关闭",
                            onClick = onDismiss
                        )
                    }
                }
            }
        }
    ) {
        Text(
            text = "用 USB 数据线将 Quest 3 连接电脑（确认 adb devices 已识别并在头显中允许 USB 调试），在电脑终端执行以下有线 ADB 命令。L2 权限授权一次即永久生效，重启头显不会失效（除非卸载应用）。",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary
        )

        AdbCommandCard(
            title = "1. 单独开启 L2（永久全局配置权限）",
            subtitle = "解锁修改/还原 Wi-Fi 204 检测、备用回退节点与 NTP 时间服务器",
            command = privileges.adbGrantL2Command,
            badgeText = "永久有效",
            badgeTone = PillTone.SUCCESS,
            copied = copiedTag == "l2",
            onCopy = { copyWithTag("l2", it) }
        )

        AdbCommandCard(
            title = "2. 一键同时开启 L2 + L3 (Shizuku)",
            subtitle = "连着电脑数据线时最省事，一条命令同时授予 L2 并启动 Shizuku 服务",
            command = privileges.adbEnableL2AndL3Command,
            badgeText = "推荐",
            badgeTone = PillTone.INFO,
            copied = copiedTag == "l2l3",
            onCopy = { copyWithTag("l2l3", it) }
        )

        if (copiedTag != null) {
            FeedbackBanner(
                message = "已复制有线 ADB 命令到剪贴板",
                tone = PillTone.SUCCESS
            )
        }
    }
}

/**
 * L3 Shizuku guide dialog prioritizing Wired ADB activation commands + Wireless ADB fallback.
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
    val clipboardManager = LocalClipboardManager.current
    var copiedTag by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(copiedTag) {
        if (copiedTag != null) {
            delay(2500)
            copiedTag = null
        }
    }

    val copyWithTag: (String, String) -> Unit = { tag, cmd ->
        clipboardManager.setText(AnnotatedString(cmd))
        copiedTag = tag
    }

    val status = privileges.l3ShizukuStatus
    val statusTone = when (status) {
        ShizukuStatus.READY -> PillTone.SUCCESS
        ShizukuStatus.UNAUTHORIZED, ShizukuStatus.NOT_RUNNING -> PillTone.WARNING
        ShizukuStatus.NOT_INSTALLED -> PillTone.NEUTRAL
    }
    val effectiveHint = errorHint ?: privileges.l3PermissionDeniedHint

    VrDialogContainer(
        onDismissRequest = onDismiss,
        maxWidth = 640.dp,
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
                        text = "L3 Shizuku · 电脑有线 ADB 引导",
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
                ShizukuStatus.NOT_RUNNING -> "打开 Shizuku 应用"
                ShizukuStatus.NOT_INSTALLED -> "已安装，重新检测"
            }
            val primaryIcon = when (status) {
                ShizukuStatus.READY -> Icons.Rounded.Check
                ShizukuStatus.UNAUTHORIZED -> Icons.Rounded.Security
                ShizukuStatus.NOT_RUNNING -> Icons.AutoMirrored.Rounded.OpenInNew
                ShizukuStatus.NOT_INSTALLED -> Icons.Rounded.Refresh
            }
            val primaryClick = when (status) {
                ShizukuStatus.READY -> ({})
                ShizukuStatus.UNAUTHORIZED -> onRequestPermission
                ShizukuStatus.NOT_RUNNING -> onOpenShizukuApp
                ShizukuStatus.NOT_INSTALLED -> onRefresh
            }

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
                        VrSecondaryButton(
                            text = "刷新状态",
                            icon = Icons.Rounded.Refresh,
                            onClick = onRefresh,
                            modifier = Modifier.weight(1f)
                        )
                        VrSecondaryButton(
                            text = "关闭",
                            onClick = onDismiss,
                            modifier = Modifier.weight(0.75f)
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
                        modifier = Modifier.weight(1.3f)
                    )
                    VrSecondaryButton(
                        text = "刷新状态",
                        icon = Icons.Rounded.Refresh,
                        onClick = onRefresh,
                        modifier = Modifier.weight(0.85f)
                    )
                    VrSecondaryButton(
                        text = "关闭",
                        onClick = onDismiss
                    )
                }
            }
        }
    ) {
        Text(
            text = "Shizuku 提供 ADB Shell（UID 2000）权限，可解锁 WLAN「无法自动连接」一键修复、自启动与后台管控、应用冻结/解冻、批量静默卸载与权限直改。头显重启后需重新激活 Shizuku，但已写入的限制与网络修复均持久保留。",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary
        )

        if (!effectiveHint.isNullOrBlank()) {
            FeedbackBanner(
                message = effectiveHint,
                tone = PillTone.WARNING
            )
        }

        if (copiedTag != null) {
            FeedbackBanner(
                message = "已复制电脑有线 ADB 命令到剪贴板",
                tone = PillTone.SUCCESS
            )
        }

        // Priority 1: Wired ADB commands (user's preferred workflow)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Usb,
                contentDescription = null,
                tint = colors.accentBlue,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = "方式一：电脑有线 ADB 启动（最方便 · 推荐）",
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary
            )
        }

        AdbCommandCard(
            title = if (privileges.shizukuBinaryPath != null) {
                "1. 启动 L3 Shizuku（已自动匹配本机路径）"
            } else {
                "1. 启动 L3 Shizuku（Shizuku v13.5+ 通用命令）"
            },
            subtitle = "连接数据线并在电脑终端直接运行，支持 macOS / Linux / Windows；启动后点击下方刷新并授权即可",
            command = privileges.adbStartL3Command,
            badgeText = "有线推荐",
            badgeTone = PillTone.SUCCESS,
            copied = copiedTag == "l3_direct",
            onCopy = { copyWithTag("l3_direct", it) }
        )

        AdbCommandCard(
            title = "2. 一键同时开启 L2 + L3 组合命令",
            subtitle = "首次配置或重装后一条命令搞定 L2 永久授权 + L3 服务启动",
            command = privileges.adbEnableL2AndL3Command,
            badgeText = "一步到位",
            badgeTone = PillTone.INFO,
            copied = copiedTag == "l2l3",
            onCopy = { copyWithTag("l2l3", it) }
        )

        if (privileges.shizukuBinaryPath != null) {
            AdbCommandCard(
                title = "3. 通用动态命令（Shizuku 更新版本后仍有效）",
                subtitle = "自动解析最新安装路径，无需手动查找 base.apk 所在目录",
                command = privileges.adbStartL3UniversalCommand,
                copied = copiedTag == "l3_universal",
                onCopy = { copyWithTag("l3_universal", it) }
            )
        }

        Text(
            text = "提示：若你安装的是旧版 Shizuku（v13.4 及以下），请改用：${privileges.adbStartL3LegacyCommand}",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textTertiary
        )

        // Priority 2: Wireless ADB fallback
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
                text = "方式二：无电脑时的无线调试备用步骤",
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary
            )
            GuideStepRow(
                step = "1",
                text = "在头显中安装并打开 Shizuku（包名：moe.shizuku.privileged.api）。"
            )
            GuideStepRow(
                step = "2",
                text = "在 Shizuku 中通过 Quest 无线调试配对并启动服务。"
            )
            GuideStepRow(
                step = "3",
                text = "待 Shizuku 显示「正在运行」后返回本页，点击下方按钮完成授权。"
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

package com.questbox.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.UpdateDisabled
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.questbox.app.domain.PrivilegeSnapshot
import com.questbox.app.domain.QuestBoxTab
import com.questbox.app.domain.ThemeMode
import com.questbox.app.ui.apps.AppsScreen
import com.questbox.app.ui.apps.AppsViewModel
import com.questbox.app.ui.autostart.AutoStartScreen
import com.questbox.app.ui.autostart.AutoStartViewModel
import com.questbox.app.ui.components.L2AdbGuideDialog
import com.questbox.app.ui.components.L3ShizukuGuideDialog
import com.questbox.app.ui.components.PermissionStatusBar
import com.questbox.app.ui.components.ThemeSelectionDialog
import com.questbox.app.ui.network.NetworkScreen
import com.questbox.app.ui.network.NetworkViewModel
import com.questbox.app.ui.permissions.PermissionsScreen
import com.questbox.app.ui.permissions.PermissionsViewModel
import com.questbox.app.ui.theme.QuestBoxTheme
import com.questbox.app.ui.update.AutoUpdateScreen
import kotlinx.coroutines.launch

private val NavItemShape = RoundedCornerShape(12.dp)

class MainActivity : ComponentActivity() {

    private val app: QuestBoxApp
        get() = application as QuestBoxApp

    private val resumeSignal = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val themeMode by app.settingsRepository.themeModeFlow
                .collectAsStateWithLifecycle(initialValue = ThemeMode.DARK)
            val privileges by app.permissionMonitor.state.collectAsStateWithLifecycle()

            QuestBoxTheme(themeMode = themeMode) {
                QuestBoxRootScreen(
                    app = app,
                    privileges = privileges,
                    themeMode = themeMode,
                    resumeTick = resumeSignal.intValue
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        app.permissionMonitor.refresh()
        resumeSignal.intValue += 1
    }
}

@Composable
private fun QuestBoxRootScreen(
    app: QuestBoxApp,
    privileges: PrivilegeSnapshot,
    themeMode: ThemeMode,
    resumeTick: Int
) {
    val coroutineScope = rememberCoroutineScope()
    var currentTab by rememberSaveable { mutableStateOf(QuestBoxTab.NETWORK) }
    var pendingPermissionPackage by rememberSaveable { mutableStateOf<String?>(null) }

    var showL2Dialog by rememberSaveable { mutableStateOf(false) }
    var showL3Dialog by rememberSaveable { mutableStateOf(false) }
    var showThemeDialog by rememberSaveable { mutableStateOf(false) }
    var l3ErrorHint by remember { mutableStateOf<String?>(null) }

    val networkViewModel: NetworkViewModel = viewModel(
        factory = NetworkViewModel.factory(app.settingsRepository, app.networkTester)
    )
    val appsViewModel: AppsViewModel = viewModel(
        factory = AppsViewModel.factory(app.appRepository)
    )
    val autoStartViewModel: AutoStartViewModel = viewModel(
        factory = AutoStartViewModel.factory(app.appRepository, app.appOpsRepository)
    )
    val permissionsViewModel: PermissionsViewModel = viewModel(
        factory = PermissionsViewModel.factory(app.appRepository, app.permissionManagerRepository)
    )

    // Auto-refresh app list & system network settings when returning from system dialogs or external ADB changes
    LaunchedEffect(resumeTick) {
        if (resumeTick > 0) {
            appsViewModel.onHostResume()
            networkViewModel.refreshSettings()
        }
    }

    // Clear stale L3 error hint as soon as Shizuku becomes ready
    LaunchedEffect(privileges.l3Ready) {
        if (privileges.l3Ready) {
            l3ErrorHint = null
        }
    }

    val colors = QuestBoxTheme.colors
    // Use LocalConfiguration instead of BoxWithConstraints to avoid full-tree subcomposition on every resize frame
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val isWideScreen = screenWidthDp >= 760

    val selectTheme: (ThemeMode) -> Unit = remember(app, coroutineScope) {
        { selected ->
            coroutineScope.launch {
                app.settingsRepository.setThemeMode(selected)
            }
        }
    }

    val refreshAllPrivileges: () -> Unit = remember(app, networkViewModel) {
        {
            app.permissionMonitor.refresh(clearDeniedHint = true)
            networkViewModel.refreshSettings()
            if (app.permissionMonitor.state.value.l3Ready) {
                networkViewModel.inspectSavedWifiNetworks()
                networkViewModel.inspectOtaUpdateBlockStatus()
            }
        }
    }

    val openL2Guide = remember { { showL2Dialog = true } }
    val openL3Guide = remember {
        {
            l3ErrorHint = null
            showL3Dialog = true
        }
    }
    val openThemePicker = remember { { showThemeDialog = true } }
    val consumeInitialPackage = remember { { pendingPermissionPackage = null } }
    val navigateToPermissions: (String) -> Unit = remember {
        { pkg ->
            pendingPermissionPackage = pkg
            currentTab = QuestBoxTab.PERMISSIONS
        }
    }
    val selectTab: (QuestBoxTab) -> Unit = remember { { currentTab = it } }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = colors.canvas
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            if (isWideScreen) {
                Row(modifier = Modifier.fillMaxSize()) {
                    QuestBoxSideRail(
                        currentTab = currentTab,
                        onSelectTab = selectTab,
                        modifier = Modifier
                            .width(184.dp)
                            .fillMaxHeight()
                    )

                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(colors.cardBorder)
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth()
                                .widthIn(max = 1120.dp)
                        ) {
                            PermissionStatusBar(
                                privileges = privileges,
                                themeMode = themeMode,
                                onClickL2 = openL2Guide,
                                onClickL3 = openL3Guide,
                                onOpenThemePicker = openThemePicker,
                                onRefreshPrivileges = refreshAllPrivileges,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 12.dp)
                            )

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp)
                            ) {
                                QuestBoxTabContent(
                                    currentTab = currentTab,
                                    privileges = privileges,
                                    networkViewModel = networkViewModel,
                                    appsViewModel = appsViewModel,
                                    autoStartViewModel = autoStartViewModel,
                                    permissionsViewModel = permissionsViewModel,
                                    pendingPermissionPackage = pendingPermissionPackage,
                                    onConsumeInitialPackage = consumeInitialPackage,
                                    onOpenL2Guide = openL2Guide,
                                    onOpenL3Guide = openL3Guide,
                                    onNavigateToPermissions = navigateToPermissions
                                )
                            }
                        }
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    PermissionStatusBar(
                        privileges = privileges,
                        themeMode = themeMode,
                        onClickL2 = openL2Guide,
                        onClickL3 = openL3Guide,
                        onOpenThemePicker = openThemePicker,
                        onRefreshPrivileges = refreshAllPrivileges,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                    ) {
                        QuestBoxTabContent(
                            currentTab = currentTab,
                            privileges = privileges,
                            networkViewModel = networkViewModel,
                            appsViewModel = appsViewModel,
                            autoStartViewModel = autoStartViewModel,
                            permissionsViewModel = permissionsViewModel,
                            pendingPermissionPackage = pendingPermissionPackage,
                            onConsumeInitialPackage = consumeInitialPackage,
                            onOpenL2Guide = openL2Guide,
                            onOpenL3Guide = openL3Guide,
                            onNavigateToPermissions = navigateToPermissions
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(colors.cardBorder)
                    )

                    QuestBoxBottomBar(
                        currentTab = currentTab,
                        onSelectTab = selectTab,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }

    if (showThemeDialog) {
        ThemeSelectionDialog(
            currentMode = themeMode,
            onSelectMode = selectTheme,
            onDismiss = { showThemeDialog = false }
        )
    }

    if (showL2Dialog) {
        L2AdbGuideDialog(
            privileges = privileges,
            onRefresh = {
                app.permissionMonitor.refresh()
                networkViewModel.refreshSettings()
            },
            onDismiss = { showL2Dialog = false }
        )
    }

    if (showL3Dialog) {
        L3ShizukuGuideDialog(
            privileges = privileges,
            errorHint = l3ErrorHint,
            onRequestPermission = {
                app.permissionMonitor.clearDeniedHint()
                l3ErrorHint = app.permissionMonitor.requestShizukuPermission()
            },
            onOpenShizukuApp = {
                l3ErrorHint = app.permissionMonitor.launchShizukuApp()
            },
            onRefresh = {
                l3ErrorHint = null
                app.permissionMonitor.refresh(clearDeniedHint = true)
                if (app.permissionMonitor.state.value.l3Ready) {
                    networkViewModel.inspectSavedWifiNetworks()
                    networkViewModel.inspectOtaUpdateBlockStatus()
                }
            },
            onDismiss = {
                l3ErrorHint = null
                showL3Dialog = false
            }
        )
    }
}

@Composable
private fun QuestBoxTabContent(
    currentTab: QuestBoxTab,
    privileges: PrivilegeSnapshot,
    networkViewModel: NetworkViewModel,
    appsViewModel: AppsViewModel,
    autoStartViewModel: AutoStartViewModel,
    permissionsViewModel: PermissionsViewModel,
    pendingPermissionPackage: String?,
    onConsumeInitialPackage: () -> Unit,
    onOpenL2Guide: () -> Unit,
    onOpenL3Guide: () -> Unit,
    onNavigateToPermissions: (String) -> Unit
) {
    when (currentTab) {
        QuestBoxTab.NETWORK -> NetworkScreen(
            viewModel = networkViewModel,
            privileges = privileges,
            onOpenL2Guide = onOpenL2Guide,
            onOpenL3Guide = onOpenL3Guide,
            modifier = Modifier.fillMaxSize()
        )
        QuestBoxTab.AUTO_UPDATE -> AutoUpdateScreen(
            viewModel = networkViewModel,
            privileges = privileges,
            onOpenL3Guide = onOpenL3Guide,
            modifier = Modifier.fillMaxSize()
        )
        QuestBoxTab.APPS -> AppsScreen(
            viewModel = appsViewModel,
            privileges = privileges,
            onOpenL3Guide = onOpenL3Guide,
            onNavigateToPermissions = onNavigateToPermissions,
            modifier = Modifier.fillMaxSize()
        )
        QuestBoxTab.AUTOSTART -> AutoStartScreen(
            viewModel = autoStartViewModel,
            privileges = privileges,
            onOpenL3Guide = onOpenL3Guide,
            modifier = Modifier.fillMaxSize()
        )
        QuestBoxTab.PERMISSIONS -> PermissionsScreen(
            viewModel = permissionsViewModel,
            privileges = privileges,
            initialPackageName = pendingPermissionPackage,
            onConsumeInitialPackage = onConsumeInitialPackage,
            onOpenL3Guide = onOpenL3Guide,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun QuestBoxSideRail(
    currentTab: QuestBoxTab,
    onSelectTab: (QuestBoxTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = QuestBoxTheme.colors

    Column(
        modifier = modifier
            .background(colors.cardSurface)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "QuestBox",
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Quest 3 实用工具箱",
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        QuestBoxTab.entries.forEach { tab ->
            val selected = tab == currentTab
            val containerColor = if (selected) {
                colors.accentBlue.copy(alpha = 0.16f)
            } else {
                Color.Transparent
            }
            val borderColor = if (selected) {
                colors.accentBlue.copy(alpha = 0.35f)
            } else {
                Color.Transparent
            }
            val contentColor = if (selected) colors.accentBlue else colors.textSecondary

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(NavItemShape)
                    .clickable { onSelectTab(tab) },
                shape = NavItemShape,
                color = containerColor,
                border = BorderStroke(1.dp, borderColor),
                tonalElevation = 0.dp,
                shadowElevation = 0.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = tab.icon(),
                        contentDescription = tab.label,
                        tint = contentColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) colors.textPrimary else colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "v${BuildConfig.VERSION_NAME} · 安全可逆",
            style = MaterialTheme.typography.labelSmall,
            color = colors.textTertiary,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
    }
}

@Composable
private fun QuestBoxBottomBar(
    currentTab: QuestBoxTab,
    onSelectTab: (QuestBoxTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = QuestBoxTheme.colors

    Row(
        modifier = modifier
            .background(colors.cardSurface)
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        QuestBoxTab.entries.forEach { tab ->
            val selected = tab == currentTab
            val containerColor = if (selected) {
                colors.accentBlue.copy(alpha = 0.16f)
            } else {
                Color.Transparent
            }
            val contentColor = if (selected) colors.accentBlue else colors.textSecondary

            Surface(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 56.dp)
                    .clip(NavItemShape)
                    .clickable { onSelectTab(tab) },
                shape = NavItemShape,
                color = containerColor,
                tonalElevation = 0.dp,
                shadowElevation = 0.dp
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = tab.icon(),
                        contentDescription = tab.shortLabel,
                        tint = contentColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = tab.shortLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) colors.textPrimary else colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun QuestBoxTab.icon(): ImageVector = when (this) {
    QuestBoxTab.NETWORK -> Icons.Rounded.Wifi
    QuestBoxTab.AUTO_UPDATE -> Icons.Rounded.UpdateDisabled
    QuestBoxTab.APPS -> Icons.Rounded.Apps
    QuestBoxTab.AUTOSTART -> Icons.Rounded.PowerSettingsNew
    QuestBoxTab.PERMISSIONS -> Icons.Rounded.Security
}

package com.questbox.app.data

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import com.questbox.app.domain.CommandResult
import com.questbox.app.domain.InstalledAppInfo
import com.questbox.app.domain.SafetyWhitelist
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Scans installed packages on Quest 3 / Horizon OS, classifies sideloaded 2D / VR / frozen / system apps,
 * enforces anti-brick package protection, caches pre-converted [ImageBitmap] icons for 90Hz scroll
 * performance, and bridges L1 intents & L3 Shizuku app operations.
 */
class AppRepository(
    private val context: Context,
    private val shellExecutor: ShizukuShellExecutor
) {

    // In-memory cache of downscaled ImageBitmaps keyed by packageName -> (lastUpdateTime, ImageBitmap)
    private val iconCache = ConcurrentHashMap<String, Pair<Long, ImageBitmap>>()

    suspend fun loadInstalledApps(): List<InstalledAppInfo> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val vrLauncherPackages = queryVrLauncherPackages(pm)
        val packages = getInstalledPackagesCompat(pm)

        val installedList = packages.mapNotNull { pkgInfo ->
            val appInfo = pkgInfo.applicationInfo ?: return@mapNotNull null
            if ((appInfo.flags and ApplicationInfo.FLAG_INSTALLED) == 0) {
                return@mapNotNull null
            }

            val packageName = pkgInfo.packageName
            val appName = try {
                appInfo.loadLabel(pm).toString().trim().takeIf { it.isNotEmpty() } ?: packageName
            } catch (_: Throwable) {
                packageName
            }

            val isSystemApp = isSystemPackage(packageName, appInfo)
            val isFrozen = isPackageFrozen(pm, packageName, appInfo)
            val isVrApp = detectVrApp(pkgInfo, appInfo, vrLauncherPackages)
            val hasBootCompleted =
                pkgInfo.requestedPermissions?.contains(Manifest.permission.RECEIVE_BOOT_COMPLETED) == true
            val isProtected = SafetyWhitelist.isProtectedPackage(packageName)
            val hasLaunchIntent = resolveLaunchIntent(pm, packageName) != null
            val isStopped = (appInfo.flags and ApplicationInfo.FLAG_STOPPED) != 0
            val iconBitmap = loadCachedIconBitmap(pm, appInfo, packageName, pkgInfo.lastUpdateTime)

            InstalledAppInfo(
                packageName = packageName,
                appName = appName,
                versionName = pkgInfo.versionName ?: "未知",
                versionCode = pkgInfo.longVersionCode,
                isSystemApp = isSystemApp,
                isVrApp = isVrApp,
                isFrozen = isFrozen,
                isProtected = isProtected,
                hasBootCompletedPermission = hasBootCompleted,
                hasLaunchIntent = hasLaunchIntent,
                isStopped = isStopped,
                iconBitmap = iconBitmap
            )
        }.sortedWith(
            compareBy<InstalledAppInfo> { it.appName.lowercase(Locale.getDefault()) }
                .thenBy { it.packageName }
        )

        // Evict uninstalled packages from the icon cache so memory stays bounded
        val activePackageNames = installedList.mapTo(HashSet(installedList.size)) { it.packageName }
        iconCache.keys.retainAll(activePackageNames)
        installedList
    }

    private fun loadCachedIconBitmap(
        pm: PackageManager,
        appInfo: ApplicationInfo,
        packageName: String,
        lastUpdateTime: Long
    ): ImageBitmap? {
        val cached = iconCache[packageName]
        if (cached != null && cached.first == lastUpdateTime) {
            return cached.second
        }
        val converted = try {
            appInfo.loadIcon(pm)
                .toBitmap(width = ICON_SIZE_PX, height = ICON_SIZE_PX)
                .asImageBitmap()
        } catch (_: Throwable) {
            null
        }
        if (converted != null) {
            iconCache[packageName] = lastUpdateTime to converted
        }
        return converted
    }

    fun launchApp(packageName: String): CommandResult {
        if (!SafetyWhitelist.isValidPackageName(packageName)) {
            return CommandResult(-1, errorMessage = "包名格式无效：$packageName")
        }
        val intent = resolveLaunchIntent(context.packageManager, packageName)
            ?: return CommandResult(
                exitCode = -1,
                errorMessage = "未找到可启动的主界面（该应用可能是纯后台服务或已被冻结）。"
            )

        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            CommandResult(exitCode = 0, stdout = "已启动 $packageName")
        } catch (t: Throwable) {
            CommandResult(
                exitCode = -1,
                errorMessage = "启动应用失败：${t.message ?: t::class.java.simpleName}"
            )
        }
    }

    fun requestUninstallL1(packageName: String): CommandResult {
        if (!SafetyWhitelist.isValidPackageName(packageName)) {
            return CommandResult(-1, errorMessage = "包名格式无效：$packageName")
        }
        if (SafetyWhitelist.isProtectedPackage(packageName)) {
            return CommandResult(
                exitCode = -1,
                errorMessage = "受保护的系统核心组件，禁止卸载：$packageName"
            )
        }

        val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            CommandResult(exitCode = 0, stdout = "已调起系统卸载弹窗：$packageName")
        } catch (t: Throwable) {
            CommandResult(
                exitCode = -1,
                errorMessage = "无法拉起系统卸载弹窗：${t.message ?: "当前系统版本可能不支持直接卸载"}"
            )
        }
    }

    fun openNativeAppDetails(packageName: String): CommandResult {
        if (!SafetyWhitelist.isValidPackageName(packageName)) {
            return CommandResult(-1, errorMessage = "包名格式无效：$packageName")
        }
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:$packageName")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            CommandResult(exitCode = 0, stdout = "已打开应用详情页：$packageName")
        } catch (_: ActivityNotFoundException) {
            CommandResult(
                exitCode = -1,
                errorMessage = "当前 Horizon OS 版本屏蔽了原生应用详情页，请使用「权限总管」模块（L3）直接管理权限。"
            )
        } catch (_: SecurityException) {
            CommandResult(
                exitCode = -1,
                errorMessage = "系统拒绝打开原生应用详情页，请使用「权限总管」模块（L3）直接管理权限。"
            )
        } catch (t: Throwable) {
            CommandResult(
                exitCode = -1,
                errorMessage = "无法跳转原生应用详情页（${t.message ?: "系统不支持"}），建议使用「权限总管」模块。"
            )
        }
    }

    suspend fun freezeApp(packageName: String): CommandResult {
        return shellExecutor.disablePackage(packageName)
    }

    suspend fun unfreezeApp(packageName: String): CommandResult {
        return shellExecutor.enablePackage(packageName)
    }

    suspend fun batchUninstallL3(packageNames: List<String>): Map<String, CommandResult> =
        withContext(Dispatchers.IO) {
            val results = LinkedHashMap<String, CommandResult>()
            for (pkg in packageNames.distinct()) {
                results[pkg] = shellExecutor.uninstallPackage(pkg)
            }
            results
        }

    private fun getInstalledPackagesCompat(pm: PackageManager): List<PackageInfo> {
        val flags = PackageManager.GET_META_DATA or
            PackageManager.GET_PERMISSIONS or
            PackageManager.GET_CONFIGURATIONS or
            PackageManager.MATCH_DISABLED_COMPONENTS or
            PackageManager.MATCH_UNINSTALLED_PACKAGES

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getInstalledPackages(flags)
        }
    }

    private fun queryVrLauncherPackages(pm: PackageManager): Set<String> {
        val vrIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(VR_INTENT_CATEGORY)
        }
        val resolved = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(
                    vrIntent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(vrIntent, PackageManager.MATCH_ALL)
            }
        } catch (_: Throwable) {
            emptyList()
        }
        return resolved.mapNotNull { it.activityInfo?.packageName }.toSet()
    }

    private fun isSystemPackage(packageName: String, appInfo: ApplicationInfo): Boolean {
        val systemFlags = ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP
        if ((appInfo.flags and systemFlags) != 0) return true
        if (SafetyWhitelist.isSystemPartitionPath(appInfo.sourceDir) ||
            SafetyWhitelist.isSystemPartitionPath(appInfo.publicSourceDir)
        ) {
            return true
        }
        return SafetyWhitelist.isBuiltInSystemPackage(packageName)
    }

    private fun isPackageFrozen(
        pm: PackageManager,
        packageName: String,
        appInfo: ApplicationInfo
    ): Boolean {
        if (!appInfo.enabled) return true
        val state = try {
            pm.getApplicationEnabledSetting(packageName)
        } catch (_: Throwable) {
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        }
        return state == PackageManager.COMPONENT_ENABLED_STATE_DISABLED ||
            state == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER ||
            state == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED
    }

    private fun detectVrApp(
        pkgInfo: PackageInfo,
        appInfo: ApplicationInfo,
        vrLauncherPackages: Set<String>
    ): Boolean {
        if (pkgInfo.packageName in vrLauncherPackages) return true

        val metaData = appInfo.metaData
        if (metaData != null) {
            for (key in metaData.keySet()) {
                if (key in VR_METADATA_KEYS) return true
                val lower = key.lowercase(Locale.US)
                if (lower.contains("headtracking") || lower.contains("openxr")) return true
            }
        }

        val features = pkgInfo.reqFeatures
        if (features != null) {
            for (feature in features) {
                val name = feature.name?.lowercase(Locale.US) ?: continue
                if (name.contains("headtracking") || name.contains("openxr")) {
                    return true
                }
            }
        }

        return false
    }

    private fun resolveLaunchIntent(pm: PackageManager, packageName: String): Intent? {
        return try {
            pm.getLaunchIntentForPackage(packageName)
                ?: pm.getLeanbackLaunchIntentForPackage(packageName)
        } catch (_: Throwable) {
            null
        }
    }

    companion object {
        private const val ICON_SIZE_PX = 64
        private const val VR_INTENT_CATEGORY = "com.oculus.intent.category.VR"

        private val VR_METADATA_KEYS = setOf(
            "com.samsung.android.vr.application.mode",
            "com.oculus.supportedDevices",
            "com.oculus.vr.focusaware",
            "com.oculus.intent.category.VR",
            "com.oculus.ossplash"
        )
    }
}

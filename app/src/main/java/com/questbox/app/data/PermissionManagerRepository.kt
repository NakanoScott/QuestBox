package com.questbox.app.data

import android.app.AppOpsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.PermissionInfo
import android.os.Build
import com.questbox.app.domain.AppPermissionItem
import com.questbox.app.domain.CommandResult
import com.questbox.app.domain.SafetyWhitelist
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Inspects dangerous & special permissions declared by an app and toggles them via L3 Shizuku.
 */
class PermissionManagerRepository(
    private val context: Context,
    private val shellExecutor: ShizukuShellExecutor
) {

    private data class PermissionDescriptor(
        val permissionName: String,
        val label: String,
        val category: String,
        val description: String,
        val isSpecialAppOp: Boolean = false,
        val specialAppOpName: String? = null
    )

    suspend fun getAppPermissions(packageName: String): Result<List<AppPermissionItem>> =
        withContext(Dispatchers.IO) {
            if (!SafetyWhitelist.isValidPackageName(packageName)) {
                return@withContext Result.failure(IllegalArgumentException("包名格式无效：$packageName"))
            }

            val pkgInfo = getPackageInfoWithPermissions(packageName)
                ?: return@withContext Result.failure(IllegalStateException("无法读取应用「$packageName」的权限清单，可能已被卸载或被系统限制访问。"))

            val requested = pkgInfo.requestedPermissions ?: return@withContext Result.success(emptyList())
            val flags = pkgInfo.requestedPermissionsFlags

            val requestedFlagByName = LinkedHashMap<String, Int>(requested.size)
            for (index in requested.indices) {
                val perm = requested[index]
                val permFlags = if (flags != null && index < flags.size) flags[index] else 0
                requestedFlagByName[perm] = permFlags
            }

            val appInfo = pkgInfo.applicationInfo
            val appUid = appInfo?.uid
            val isSystemApp = appInfo != null && (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val appOpsManager = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
            val pm = context.packageManager

            val items = mutableListOf<AppPermissionItem>()
            val handledNames = HashSet<String>()

            // 1. Catalogued dangerous & special AppOp permissions (rich Chinese descriptions)
            for (descriptor in PERMISSION_CATALOG) {
                val permFlags = requestedFlagByName[descriptor.permissionName] ?: continue
                handledNames += descriptor.permissionName
                val grantedByFlags = (permFlags and PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0

                val isGranted = if (descriptor.isSpecialAppOp) {
                    checkSpecialAppOpGranted(
                        appOpsManager = appOpsManager,
                        permissionName = descriptor.permissionName,
                        uid = appUid,
                        packageName = packageName,
                        isSystemApp = isSystemApp,
                        fallbackGranted = grantedByFlags
                    )
                } else {
                    grantedByFlags
                }

                items += AppPermissionItem(
                    permissionName = descriptor.permissionName,
                    label = descriptor.label,
                    category = descriptor.category,
                    description = descriptor.description,
                    isGranted = isGranted,
                    isSpecialAppOp = descriptor.isSpecialAppOp,
                    specialAppOpName = descriptor.specialAppOpName
                )
            }

            // 2. Dynamically enumerate any additional dangerous permissions declared by the app
            for ((permName, permFlags) in requestedFlagByName) {
                if (permName in handledNames) continue
                if (!SafetyWhitelist.isValidPermissionName(permName)) continue
                val permInfo = try {
                    pm.getPermissionInfo(permName, 0)
                } catch (_: Throwable) {
                    null
                } ?: continue

                val baseProtection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    permInfo.protection
                } else {
                    @Suppress("DEPRECATION")
                    permInfo.protectionLevel and PermissionInfo.PROTECTION_MASK_BASE
                }
                if (baseProtection != PermissionInfo.PROTECTION_DANGEROUS) continue

                val label = try {
                    permInfo.loadLabel(pm).toString().trim().takeIf { it.isNotEmpty() }
                } catch (_: Throwable) {
                    null
                } ?: permName.substringAfterLast('.')

                val desc = try {
                    permInfo.loadDescription(pm)?.toString()?.trim().takeIf { !it.isNullOrEmpty() }
                } catch (_: Throwable) {
                    null
                } ?: "应用声明的危险运行时权限"

                val granted = (permFlags and PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0
                items += AppPermissionItem(
                    permissionName = permName,
                    label = label,
                    category = "其他敏感权限",
                    description = desc,
                    isGranted = granted
                )
            }

            Result.success(items)
        }

    suspend fun setPermissionGranted(
        packageName: String,
        item: AppPermissionItem,
        grant: Boolean
    ): CommandResult {
        return if (item.isSpecialAppOp && item.specialAppOpName != null) {
            val mode = if (grant) "allow" else "ignore"
            shellExecutor.setAppOp(packageName, item.specialAppOpName, mode)
        } else if (grant) {
            shellExecutor.grantPermission(packageName, item.permissionName)
        } else {
            shellExecutor.revokePermission(packageName, item.permissionName)
        }
    }

    private fun getPackageInfoWithPermissions(packageName: String): PackageInfo? {
        val pm = context.packageManager
        val flags = PackageManager.GET_PERMISSIONS or PackageManager.MATCH_UNINSTALLED_PACKAGES
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, flags)
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun checkSpecialAppOpGranted(
        appOpsManager: AppOpsManager?,
        permissionName: String,
        uid: Int?,
        packageName: String,
        isSystemApp: Boolean,
        fallbackGranted: Boolean
    ): Boolean {
        val opStr = when (permissionName) {
            PERM_SYSTEM_ALERT_WINDOW -> AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW
            PERM_WRITE_SETTINGS -> AppOpsManager.OPSTR_WRITE_SETTINGS
            else -> return fallbackGranted
        }
        if (appOpsManager == null || uid == null) return isSystemApp && fallbackGranted
        return try {
            when (appOpsManager.unsafeCheckOpNoThrow(opStr, uid, packageName)) {
                AppOpsManager.MODE_ALLOWED -> true
                AppOpsManager.MODE_IGNORED, AppOpsManager.MODE_ERRORED -> false
                AppOpsManager.MODE_DEFAULT -> isSystemApp && fallbackGranted
                else -> false
            }
        } catch (_: Throwable) {
            isSystemApp && fallbackGranted
        }
    }

    companion object {
        private const val PERM_SYSTEM_ALERT_WINDOW = "android.permission.SYSTEM_ALERT_WINDOW"
        private const val PERM_WRITE_SETTINGS = "android.permission.WRITE_SETTINGS"

        private val PERMISSION_CATALOG = listOf(
            // 相机
            PermissionDescriptor(
                permissionName = "android.permission.CAMERA",
                label = "相机",
                category = "相机",
                description = "允许应用访问头显摄像头或拍摄图像/视频"
            ),
            // 麦克风
            PermissionDescriptor(
                permissionName = "android.permission.RECORD_AUDIO",
                label = "麦克风",
                category = "麦克风",
                description = "允许应用录制音频或进行语音通话"
            ),
            // 存储与媒体
            PermissionDescriptor(
                permissionName = "android.permission.READ_EXTERNAL_STORAGE",
                label = "读取存储空间",
                category = "存储与媒体",
                description = "允许应用读取本地共享存储中的文件"
            ),
            PermissionDescriptor(
                permissionName = "android.permission.WRITE_EXTERNAL_STORAGE",
                label = "写入存储空间",
                category = "存储与媒体",
                description = "允许应用向本地共享存储写入或修改文件"
            ),
            PermissionDescriptor(
                permissionName = "android.permission.READ_MEDIA_IMAGES",
                label = "读取图片",
                category = "存储与媒体",
                description = "允许应用访问设备中的照片与图片文件"
            ),
            PermissionDescriptor(
                permissionName = "android.permission.READ_MEDIA_VIDEO",
                label = "读取视频",
                category = "存储与媒体",
                description = "允许应用访问设备中的本地视频文件"
            ),
            PermissionDescriptor(
                permissionName = "android.permission.READ_MEDIA_AUDIO",
                label = "读取音频",
                category = "存储与媒体",
                description = "允许应用访问设备中的音乐与音频文件"
            ),
            PermissionDescriptor(
                permissionName = "android.permission.READ_MEDIA_VISUAL_USER_SELECTED",
                label = "部分照片与视频访问",
                category = "存储与媒体",
                description = "允许应用访问用户手动挑选的照片与视频"
            ),
            PermissionDescriptor(
                permissionName = "android.permission.ACCESS_MEDIA_LOCATION",
                label = "读取媒体位置信息",
                category = "存储与媒体",
                description = "允许应用读取照片或视频中的地理位置元数据"
            ),
            // 定位
            PermissionDescriptor(
                permissionName = "android.permission.ACCESS_FINE_LOCATION",
                label = "精确位置",
                category = "定位",
                description = "允许应用获取精确的地理位置信息"
            ),
            PermissionDescriptor(
                permissionName = "android.permission.ACCESS_COARSE_LOCATION",
                label = "大致位置",
                category = "定位",
                description = "允许应用获取大致的地理位置信息"
            ),
            PermissionDescriptor(
                permissionName = "android.permission.ACCESS_BACKGROUND_LOCATION",
                label = "后台位置",
                category = "定位",
                description = "允许应用在后台持续获取位置信息"
            ),
            // 附近设备与蓝牙
            PermissionDescriptor(
                permissionName = "android.permission.BLUETOOTH_CONNECT",
                label = "蓝牙连接",
                category = "附近设备与蓝牙",
                description = "允许应用连接已配对的蓝牙外设（如手柄、耳机）"
            ),
            PermissionDescriptor(
                permissionName = "android.permission.BLUETOOTH_SCAN",
                label = "蓝牙扫描",
                category = "附近设备与蓝牙",
                description = "允许应用扫描并发现附近的蓝牙设备"
            ),
            PermissionDescriptor(
                permissionName = "android.permission.BLUETOOTH_ADVERTISE",
                label = "蓝牙广播",
                category = "附近设备与蓝牙",
                description = "允许应用向附近蓝牙设备广播信号"
            ),
            PermissionDescriptor(
                permissionName = "android.permission.NEARBY_WIFI_DEVICES",
                label = "附近 Wi-Fi 设备",
                category = "附近设备与蓝牙",
                description = "允许应用发现并连接附近的 Wi-Fi 直连设备"
            ),
            // 悬浮窗与系统修改
            PermissionDescriptor(
                permissionName = PERM_SYSTEM_ALERT_WINDOW,
                label = "悬浮窗显示",
                category = "悬浮窗与系统设置",
                description = "允许应用在其他应用界面上层显示悬浮窗口",
                isSpecialAppOp = true,
                specialAppOpName = "SYSTEM_ALERT_WINDOW"
            ),
            PermissionDescriptor(
                permissionName = PERM_WRITE_SETTINGS,
                label = "修改系统设置",
                category = "悬浮窗与系统设置",
                description = "允许应用修改系统亮度、音量等基础设置",
                isSpecialAppOp = true,
                specialAppOpName = "WRITE_SETTINGS"
            ),
            // 通知
            PermissionDescriptor(
                permissionName = "android.permission.POST_NOTIFICATIONS",
                label = "发送通知",
                category = "通知",
                description = "允许应用向系统通知栏发送消息提醒"
            ),
            // 通讯录
            PermissionDescriptor(
                permissionName = "android.permission.READ_CONTACTS",
                label = "读取通讯录",
                category = "通讯录",
                description = "允许应用读取设备中的联系人数据"
            ),
            PermissionDescriptor(
                permissionName = "android.permission.WRITE_CONTACTS",
                label = "修改通讯录",
                category = "通讯录",
                description = "允许应用新增或修改设备中的联系人"
            ),
            // 日历
            PermissionDescriptor(
                permissionName = "android.permission.READ_CALENDAR",
                label = "读取日历",
                category = "日历",
                description = "允许应用读取日程与日历事件"
            ),
            PermissionDescriptor(
                permissionName = "android.permission.WRITE_CALENDAR",
                label = "修改日历",
                category = "日历",
                description = "允许应用添加或修改日程事件"
            ),
            // 身体传感器与健身运动
            PermissionDescriptor(
                permissionName = "android.permission.BODY_SENSORS",
                label = "身体传感器",
                category = "身体传感器",
                description = "允许应用读取心率等身体传感器数据"
            ),
            PermissionDescriptor(
                permissionName = "android.permission.BODY_SENSORS_BACKGROUND",
                label = "后台身体传感器",
                category = "身体传感器",
                description = "允许应用在后台持续读取身体传感器数据"
            ),
            PermissionDescriptor(
                permissionName = "android.permission.ACTIVITY_RECOGNITION",
                label = "健身运动识别",
                category = "身体传感器",
                description = "允许应用识别步数或运动姿态变化"
            ),
            // 电话与状态
            PermissionDescriptor(
                permissionName = "android.permission.READ_PHONE_STATE",
                label = "读取设备与通话状态",
                category = "电话与状态",
                description = "允许应用读取设备识别码及通话状态"
            )
        )
    }
}

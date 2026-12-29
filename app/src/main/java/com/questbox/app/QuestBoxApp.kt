package com.questbox.app

import android.app.Application
import com.questbox.app.data.AppOpsRepository
import com.questbox.app.data.AppRepository
import com.questbox.app.data.NetworkTester
import com.questbox.app.data.PermissionManagerRepository
import com.questbox.app.data.SettingsRepository
import com.questbox.app.data.ShizukuShellExecutor
import com.questbox.app.domain.PermissionStateMonitor

/**
 * Lightweight Application container holding shared QuestBox singletons.
 */
class QuestBoxApp : Application() {

    lateinit var permissionMonitor: PermissionStateMonitor
        private set

    lateinit var shellExecutor: ShizukuShellExecutor
        private set

    lateinit var networkTester: NetworkTester
        private set

    lateinit var settingsRepository: SettingsRepository
        private set

    lateinit var appRepository: AppRepository
        private set

    lateinit var appOpsRepository: AppOpsRepository
        private set

    lateinit var permissionManagerRepository: PermissionManagerRepository
        private set

    override fun onCreate() {
        super.onCreate()
        permissionMonitor = PermissionStateMonitor(this).apply { register() }
        shellExecutor = ShizukuShellExecutor(this, permissionMonitor)
        networkTester = NetworkTester()
        settingsRepository = SettingsRepository(this, shellExecutor)
        appRepository = AppRepository(this, shellExecutor)
        appOpsRepository = AppOpsRepository(this, shellExecutor)
        permissionManagerRepository = PermissionManagerRepository(this, shellExecutor)
    }

    override fun onTerminate() {
        shellExecutor.unbind()
        permissionMonitor.unregister()
        super.onTerminate()
    }
}

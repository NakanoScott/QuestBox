package com.questbox.app.data

import com.questbox.app.domain.OperationLogEntry
import com.questbox.app.domain.OtaUpdateBlockStatus
import com.questbox.app.domain.PrivilegeSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityAndLogTest {

    @Test
    fun `ShellUserService allowlist permits valid QuestBox commands`() {
        assertNull(
            ShellUserService.validateCommandAllowlist(
                arrayOf("settings", "delete", "global", "captive_portal_http_url")
            )
        )
        assertNull(
            ShellUserService.validateCommandAllowlist(
                arrayOf("settings", "put", "global", "ntp_server", "ntp.aliyun.com")
            )
        )
        assertNull(
            ShellUserService.validateCommandAllowlist(
                arrayOf("settings", "put", "global", "captive_portal_mode", "0")
            )
        )
        assertNull(
            ShellUserService.validateCommandAllowlist(
                arrayOf("pm", "uninstall", "--user", "0", "com.example.sideload")
            )
        )
        assertNull(
            ShellUserService.validateCommandAllowlist(
                arrayOf("pm", "disable-user", "--user", "0", "com.example.sideload")
            )
        )
        assertNull(
            ShellUserService.validateCommandAllowlist(
                arrayOf("pm", "enable", "com.example.sideload")
            )
        )
        assertNull(
            ShellUserService.validateCommandAllowlist(
                arrayOf("appops", "set", "com.example.sideload", "RUN_IN_BACKGROUND", "ignore")
            )
        )
        assertNull(
            ShellUserService.validateCommandAllowlist(
                arrayOf("svc", "power", "reboot")
            )
        )
        assertNull(
            ShellUserService.validateCommandAllowlist(
                arrayOf("am", "force-stop", "com.apkpure.aegon")
            )
        )
        assertNull(
            ShellUserService.validateCommandAllowlist(
                arrayOf("am", "set-standby-bucket", "--user", "0", "com.apkpure.aegon", "restricted")
            )
        )
        assertNull(
            ShellUserService.validateCommandAllowlist(
                arrayOf("settings", "put", "global", "captive_portal_fallback_url", "http://connect.rom.miui.com/generate_204")
            )
        )
        assertNull(
            ShellUserService.validateCommandAllowlist(
                arrayOf("settings", "put", "global", "ota_disable_automatic_update", "1")
            )
        )
    }

    @Test
    fun `ShellUserService parses indented Wi-Fi headers and equals-separated disable reasons`() {
        val sampleLines = listOf(
            """  - DSBLE ID: 4 SSID: "HUAWEI-O1CUR49_Wi-Fi5" PROVIDER-NAME: null Currently Connected: false""",
            "   NetworkSelectionStatus NETWORK_SELECTION_PERMANENTLY_DISABLED",
            "   mNetworkSelectionDisableReason=NETWORK_SELECTION_DISABLED_NO_INTERNET_PERMANENT",
            "   cuid=10100 allowAutojoin=true"
        )
        val parsed = ShellUserService.parseSavedWifiNetworks(sampleLines)
        assertEquals(1, parsed.size)
        assertEquals("HUAWEI-O1CUR49_Wi-Fi5", parsed[0].ssid)
        assertEquals("NETWORK_SELECTION_DISABLED_NO_INTERNET_PERMANENT", parsed[0].disableReason)
        assertTrue(parsed[0].needsAutoConnectRepair)
    }

    @Test
    fun `Wired ADB commands avoid host-shell dollar expansion and host && chaining`() {
        val snapshotWithoutPath = PrivilegeSnapshot(shizukuBinaryPath = null)
        assertFalse(snapshotWithoutPath.adbStartL3UniversalCommand.contains("$"))
        assertFalse(snapshotWithoutPath.adbEnableL2AndL3Command.contains("$"))
        assertTrue(snapshotWithoutPath.adbEnableL2AndL3Command.startsWith("adb shell \""))
        assertTrue(snapshotWithoutPath.adbEnableL2AndL3Command.contains("pm grant com.questbox.app android.permission.WRITE_SECURE_SETTINGS &&"))

        val snapshotWithPath = PrivilegeSnapshot(shizukuBinaryPath = "/data/app/test/lib/arm64/libshizuku.so")
        assertEquals("adb shell /data/app/test/lib/arm64/libshizuku.so", snapshotWithPath.adbStartL3Command)
        assertEquals(
            "adb shell \"pm grant com.questbox.app android.permission.WRITE_SECURE_SETTINGS && /data/app/test/lib/arm64/libshizuku.so\"",
            snapshotWithPath.adbEnableL2AndL3Command
        )
    }

    @Test
    fun `ShellUserService parses package UID from pm list packages -U output`() {
        val out = "package:com.oculus.updater uid:10006\n"
        assertEquals(10006, ShellUserService.parsePackageUidFromPmList(out, "com.oculus.updater"))
        assertEquals(-1, ShellUserService.parsePackageUidFromPmList("", "com.oculus.updater"))
    }

    @Test
    fun `ShellUserService parses saved Wi-Fi auto-connect disabled status accurately`() {
        val sampleLines = listOf(
            """- DSBLE ID: 0 SSID: "7-903" PROVIDER-NAME: null Currently Connected: false User Selected: false""",
            " NetworkSelectionStatus NETWORK_SELECTION_PERMANENTLY_DISABLED",
            " mNetworkSelectionDisableReason NETWORK_SELECTION_DISABLED_NO_INTERNET_PERMANENT",
            " cuid=10100 allowAutojoin=true noInternetAccessExpected=false",
            """* ID: 1 SSID: "7-903-5G" PROVIDER-NAME: null Currently Connected: true User Selected: true""",
            " NetworkSelectionStatus NETWORK_SELECTION_ENABLED",
            " validatedInternetAccess shared trusted",
            " cuid=1000 allowAutojoin=true noInternetAccessExpected=false"
        )
        val parsed = ShellUserService.parseSavedWifiNetworks(sampleLines)
        assertEquals(2, parsed.size)
        // Broken network sorted first
        assertEquals(0, parsed[0].networkId)
        assertEquals("7-903", parsed[0].ssid)
        assertEquals(true, parsed[0].needsAutoConnectRepair)
        assertEquals("NETWORK_SELECTION_DISABLED_NO_INTERNET_PERMANENT", parsed[0].disableReason)

        assertEquals(1, parsed[1].networkId)
        assertEquals("7-903-5G", parsed[1].ssid)
        assertEquals(false, parsed[1].needsAutoConnectRepair)
        assertEquals(true, parsed[1].currentlyConnected)
    }

    @Test
    fun `ShellUserService allowlist blocks arbitrary shells and protected core packages`() {
        assertNotNull(ShellUserService.validateCommandAllowlist(arrayOf("sh", "-c", "id")))
        assertNotNull(ShellUserService.validateCommandAllowlist(arrayOf("rm", "-rf", "/")))
        assertNotNull(
            ShellUserService.validateCommandAllowlist(
                arrayOf("am", "force-stop", "com.oculus.vrshell")
            )
        )
        assertNotNull(
            ShellUserService.validateCommandAllowlist(
                arrayOf("am", "set-standby-bucket", "--user", "0", "com.android.systemui", "restricted")
            )
        )
        assertNotNull(
            ShellUserService.validateCommandAllowlist(
                arrayOf("settings", "put", "global", "adb_enabled", "0")
            )
        )
        assertNotNull(
            ShellUserService.validateCommandAllowlist(
                arrayOf("pm", "uninstall", "--user", "0", "com.oculus.vrshell")
            )
        )
        assertNotNull(
            ShellUserService.validateCommandAllowlist(
                arrayOf("pm", "disable-user", "--user", "0", "com.meta.horizon.platform")
            )
        )
        assertNotNull(
            ShellUserService.validateCommandAllowlist(
                arrayOf("pm", "revoke", "com.android.systemui", "android.permission.CAMERA")
            )
        )
        assertNotNull(
            ShellUserService.validateCommandAllowlist(
                arrayOf("appops", "set", "com.android.settings", "RUN_IN_BACKGROUND", "ignore")
            )
        )
    }

    @Test
    fun `operation logs round-trip cleanly with newline sanitization`() {
        val entries = listOf(
            OperationLogEntry(1700000001000L, "写入 NTP 服务器", "ntp.aliyun.com", true),
            OperationLogEntry(1700000002000L, "一键回退\n全部配置", "失败原因\n细节", false)
        )

        val serialized = SettingsRepository.serializeOperationLogs(entries)
        val parsed = SettingsRepository.parseOperationLogs(serialized)

        assertEquals(2, parsed.size)
        assertEquals(1700000001000L, parsed[0].timestampMs)
        assertEquals("写入 NTP 服务器", parsed[0].action)
        assertEquals("ntp.aliyun.com", parsed[0].detail)
        assertEquals(true, parsed[0].success)

        assertEquals(1700000002000L, parsed[1].timestampMs)
        assertEquals("一键回退 全部配置", parsed[1].action)
        assertEquals("失败原因 细节", parsed[1].detail)
        assertEquals(false, parsed[1].success)
    }

    @Test
    fun `OtaUpdateBlockStatus detects full, partial, partial-AppOps, and default states`() {
        val defaultStatus = OtaUpdateBlockStatus(loaded = true)
        assertFalse(defaultStatus.isFullyBlocked)
        assertFalse(defaultStatus.isPartiallyBlocked)

        val fullStatus = OtaUpdateBlockStatus(
            updaterUid = 10006,
            ebpfFirewallBlocked = true,
            appOpsRestricted = true,
            anyAppOpsRestricted = true,
            deviceIdleRemoved = true,
            netPolicyBlacklisted = true,
            globalOtaFlagDisabled = true,
            loaded = true
        )
        assertTrue(fullStatus.isFullyBlocked)
        assertFalse(fullStatus.isPartiallyBlocked)

        val partialAppOpsOnly = OtaUpdateBlockStatus(
            updaterUid = 10006,
            appOpsRestricted = false,
            anyAppOpsRestricted = true,
            loaded = true
        )
        assertFalse(partialAppOpsOnly.isFullyBlocked)
        assertTrue(partialAppOpsOnly.isPartiallyBlocked)

        val unloaded = OtaUpdateBlockStatus(
            ebpfFirewallBlocked = true,
            appOpsRestricted = true,
            deviceIdleRemoved = true,
            globalOtaFlagDisabled = true,
            loaded = false
        )
        assertFalse(unloaded.isFullyBlocked)
        assertFalse(unloaded.isPartiallyBlocked)
    }
}

package com.questbox.app.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafetyWhitelistTest {

    @Test
    fun `protected core Quest and Android packages are always blocked`() {
        val mustProtect = listOf(
            "com.oculus.vrshell",
            "com.oculus.systemux",
            "com.oculus.updater",
            "com.meta.horizon.platform",
            "com.meta.environment",
            "com.facebook.orca",
            "com.facebook.system",
            "android",
            "com.android.systemui",
            "com.android.settings",
            "com.android.shell",
            "com.android.providers.settings",
            "com.questbox.app"
        )
        mustProtect.forEach { pkg ->
            assertTrue("Expected $pkg to be protected", SafetyWhitelist.isProtectedPackage(pkg))
        }
    }

    @Test
    fun `regular sideloaded 2D and third-party VR apps are not protected`() {
        val nonProtected = listOf(
            "com.bilibili.app.in",
            "com.zhiliaoapp.musically",
            "com.beatgames.beatsaber",
            "org.videolan.vlc",
            "com.moonlight.stream"
        )
        nonProtected.forEach { pkg ->
            assertFalse("Expected $pkg NOT to be protected", SafetyWhitelist.isProtectedPackage(pkg))
        }
    }

    @Test
    fun `package name validator rejects shell injection attempts`() {
        assertTrue(SafetyWhitelist.isValidPackageName("com.example.app_1"))
        assertTrue(SafetyWhitelist.isValidPackageName("android"))

        assertFalse(SafetyWhitelist.isValidPackageName(""))
        assertFalse(SafetyWhitelist.isValidPackageName("com.example; rm -rf /"))
        assertFalse(SafetyWhitelist.isValidPackageName("com.example && reboot"))
        assertFalse(SafetyWhitelist.isValidPackageName("com.example|id"))
        assertFalse(SafetyWhitelist.isValidPackageName("com.example`whoami`"))
        assertFalse(SafetyWhitelist.isValidPackageName("com.example\$(id)"))
        assertFalse(SafetyWhitelist.isValidPackageName("com.example\nreboot"))
        assertFalse(SafetyWhitelist.isValidPackageName("123.invalid"))
    }

    @Test
    fun `http url validator accepts valid 204 URLs and rejects malformed or malicious URLs`() {
        assertTrue(SafetyWhitelist.isValidHttpUrl("http://connect.rom.miui.com/generate_204"))
        assertTrue(SafetyWhitelist.isValidHttpUrl("https://connectivitycheck.platform.hicloud.com/generate_204"))
        assertTrue(SafetyWhitelist.isValidHttpUrl("http://captive.v2ex.co/generate_204"))
        assertTrue(SafetyWhitelist.isValidHttpUrl("http://192.168.1.1:8080/generate_204"))
        assertFalse(SafetyWhitelist.isValidHttpUrl("http://192.168.1.1:65536/generate_204"))
        assertFalse(SafetyWhitelist.isValidHttpUrl("http://192.168.1.1:0/generate_204"))

        assertFalse(SafetyWhitelist.isValidHttpUrl(""))
        assertFalse(SafetyWhitelist.isValidHttpUrl("ftp://connect.rom.miui.com/generate_204"))
        assertFalse(SafetyWhitelist.isValidHttpUrl("http://evil.com/204;reboot"))
        assertFalse(SafetyWhitelist.isValidHttpUrl("http://evil.com/204 && id"))
        assertFalse(SafetyWhitelist.isValidHttpUrl("http://evil.com/\"test\""))
        assertFalse(SafetyWhitelist.isValidHttpUrl("javascript:alert(1)"))
    }

    @Test
    fun `ntp host validator accepts valid hostnames and rejects injection`() {
        assertTrue(SafetyWhitelist.isValidNtpHost("ntp.aliyun.com"))
        assertTrue(SafetyWhitelist.isValidNtpHost("ntp.tencent.com"))
        assertTrue(SafetyWhitelist.isValidNtpHost("time1.cloud.tencent.com"))
        assertTrue(SafetyWhitelist.isValidNtpHost("120.25.115.20"))

        assertFalse(SafetyWhitelist.isValidNtpHost(""))
        assertFalse(SafetyWhitelist.isValidNtpHost("localhost"))
        assertFalse(SafetyWhitelist.isValidNtpHost("http://ntp.aliyun.com"))
        assertFalse(SafetyWhitelist.isValidNtpHost("ntp.aliyun.com;id"))
        assertFalse(SafetyWhitelist.isValidNtpHost("ntp.aliyun.com | nc"))
    }

    @Test
    fun `permission and appop validators enforce strict allowlists`() {
        assertTrue(SafetyWhitelist.isValidPermissionName("android.permission.CAMERA"))
        assertTrue(SafetyWhitelist.isValidPermissionName("android.permission.RECORD_AUDIO"))
        assertFalse(SafetyWhitelist.isValidPermissionName("CAMERA"))
        assertFalse(SafetyWhitelist.isValidPermissionName("android.permission.CAMERA;reboot"))

        assertTrue(SafetyWhitelist.isValidAppOp("RUN_IN_BACKGROUND"))
        assertTrue(SafetyWhitelist.isValidAppOp("BOOT_COMPLETED"))
        assertFalse(SafetyWhitelist.isValidAppOp("run_in_background"))
        assertFalse(SafetyWhitelist.isValidAppOp("RUN_IN_BACKGROUND;id"))

        assertTrue(SafetyWhitelist.isValidAppOpMode("allow"))
        assertTrue(SafetyWhitelist.isValidAppOpMode("ignore"))
        assertTrue(SafetyWhitelist.isValidAppOpMode("deny"))
        assertTrue(SafetyWhitelist.isValidAppOpMode("default"))
        assertFalse(SafetyWhitelist.isValidAppOpMode("errored"))
    }

    @Test
    fun `built-in Horizon OS and Android system packages are classified as system apps`() {
        val systemPkgs = listOf(
            "com.oculus.browser",
            "com.oculus.tv",
            "com.oculus.updater",
            "com.meta.horizon.platform",
            "com.meta.worlds",
            "com.facebook.spatial_persistence_service",
            "android",
            "com.android.bluetooth",
            "com.android.networkstack",
            "com.qualcomm.qti.services.systemhelper",
            "com.qti.diagservice"
        )
        systemPkgs.forEach { pkg ->
            assertTrue("Expected $pkg to be classified as built-in system app", SafetyWhitelist.isBuiltInSystemPackage(pkg))
        }

        val userPkgs = listOf(
            "com.questbox.app",
            "com.bilibili.app.in",
            "com.beatgames.beatsaber",
            "org.videolan.vlc",
            "moe.shizuku.privileged.api",
            "com.apkpure.aegon"
        )
        userPkgs.forEach { pkg ->
            assertFalse("Expected $pkg NOT to be classified as built-in system app", SafetyWhitelist.isBuiltInSystemPackage(pkg))
        }

        assertTrue(SafetyWhitelist.isSystemPartitionPath("/system/priv-app/SystemUI/SystemUI.apk"))
        assertTrue(SafetyWhitelist.isSystemPartitionPath("/system_ext/priv-app/MetaCore/MetaCore.apk"))
        assertTrue(SafetyWhitelist.isSystemPartitionPath("/product/app/WebView/WebView.apk"))
        assertTrue(SafetyWhitelist.isSystemPartitionPath("/vendor/app/QtiService/QtiService.apk"))
        assertFalse(SafetyWhitelist.isSystemPartitionPath("/data/app/~~abc/com.bilibili.app.in/base.apk"))
        assertFalse(SafetyWhitelist.isSystemPartitionPath(null))
    }
}

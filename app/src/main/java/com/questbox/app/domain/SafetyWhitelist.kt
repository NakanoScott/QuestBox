package com.questbox.app.domain

/**
 * Hard-coded anti-brick safety whitelist and strict input validators.
 *
 * Per QuestBox Hard Constraints:
 * 1. Core system packages (com.oculus.*, com.meta.*, com.facebook.*, android,
 *    com.android.systemui, com.android.settings, com.android.shell,
 *    com.android.providers.settings) MUST NEVER be uninstalled, frozen, force-stopped,
 *    or have RUN_IN_BACKGROUND restricted.
 * 2. All package names, URLs, hostnames, permission names, and AppOps arguments
 *    passed to Shell or Settings.Global MUST pass strict regex validation to prevent
 *    command injection and invalid configuration corruption.
 */
object SafetyWhitelist {

    private val PROTECTED_PREFIXES = listOf(
        "com.oculus.",
        "com.meta.",
        "com.facebook."
    )

    private val PROTECTED_EXACT_PACKAGES = setOf(
        "android",
        "com.android.systemui",
        "com.android.settings",
        "com.android.shell",
        "com.android.providers.settings",
        "com.questbox.app" // Protect QuestBox itself from accidental self-brick/freeze
    )

    // Prefixes for Android / Horizon OS / Qualcomm built-in system packages, including
    // Meta OTA-updated system apps in /data/app that may not carry ApplicationInfo.FLAG_SYSTEM.
    private val BUILTIN_SYSTEM_PREFIXES = listOf(
        "com.oculus.",
        "com.meta.",
        "com.facebook.",
        "com.android.",
        "android.",
        "com.qualcomm.",
        "com.qti.",
        "vendor.",
        "org.codeaurora."
    )

    private val SYSTEM_PARTITION_PREFIXES = listOf(
        "/system/",
        "/system_ext/",
        "/product/",
        "/vendor/",
        "/odm/",
        "/apex/"
    )

    private val PACKAGE_NAME_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)*$")
    private val PERMISSION_NAME_REGEX = Regex("^[a-zA-Z0-9_.]+$")
    private val APPOP_NAME_REGEX = Regex("^[A-Z0-9_]+$")
    private val APPOP_MODE_SET = setOf("allow", "ignore", "deny", "default")
    private val STANDBY_BUCKET_SET = setOf("active", "working_set", "frequent", "rare", "restricted")
    private val SETTINGS_KEY_SET = setOf(
        NetworkSettingsState.KEY_CAPTIVE_PORTAL_MODE,
        NetworkSettingsState.KEY_CAPTIVE_PORTAL_HTTP_URL,
        NetworkSettingsState.KEY_CAPTIVE_PORTAL_HTTPS_URL,
        NetworkSettingsState.KEY_CAPTIVE_PORTAL_FALLBACK_URL,
        NetworkSettingsState.KEY_CAPTIVE_PORTAL_OTHER_FALLBACK_URLS,
        NetworkSettingsState.KEY_NTP_SERVER,
        NetworkSettingsState.KEY_OTA_DISABLE_AUTO_UPDATE
    )

    // Strict HTTP/HTTPS URL regex without spaces, quotes, shell metacharacters, or control chars
    private val HTTP_URL_REGEX = Regex(
        "^https?://[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?" +
            "(?:\\.[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?)*" +
            "(?::\\d{1,5})?" +
            "(?:/[a-zA-Z0-9._~:/?#\\[\\]@!$&'()*+,;=%-]*)?$"
    )

    // Strict hostname or IPv4 address for NTP servers
    private val HOSTNAME_REGEX = Regex(
        "^[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?" +
            "(?:\\.[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?)+$"
    )

    private val SHELL_DANGEROUS_CHARS = charArrayOf(';', '&', '|', '`', '$', '\n', '\r', '\'', '"', '\\', '<', '>', ' ', '\t')

    /**
     * Returns true if the package is a protected Quest/Android core component.
     */
    fun isProtectedPackage(packageName: String): Boolean {
        val trimmed = packageName.trim()
        if (trimmed in PROTECTED_EXACT_PACKAGES) return true
        return PROTECTED_PREFIXES.any { trimmed.startsWith(it) }
    }

    /**
     * Returns true if the package is specifically a core system component (excluding self).
     */
    fun isCoreSystemProtected(packageName: String): Boolean {
        val trimmed = packageName.trim()
        if (trimmed == "com.questbox.app") return false
        return isProtectedPackage(trimmed)
    }

    /**
     * Returns true if the package belongs to Horizon OS / Android / Qualcomm built-in system
     * software, even when updated to /data/app without ApplicationInfo.FLAG_SYSTEM.
     */
    fun isBuiltInSystemPackage(packageName: String): Boolean {
        val trimmed = packageName.trim()
        if (trimmed.isEmpty() || trimmed == "com.questbox.app") return false
        if (trimmed == "android" || isCoreSystemProtected(trimmed)) return true
        return BUILTIN_SYSTEM_PREFIXES.any { trimmed.startsWith(it) }
    }

    /**
     * Returns true if an APK path resides on a read-only system/vendor/product partition.
     */
    fun isSystemPartitionPath(apkPath: String?): Boolean {
        if (apkPath.isNullOrBlank()) return false
        return SYSTEM_PARTITION_PREFIXES.any { apkPath.startsWith(it) }
    }

    fun isValidPackageName(packageName: String): Boolean {
        if (packageName.isBlank() || packageName.length > 256) return false
        if (containsShellMetacharacters(packageName)) return false
        return PACKAGE_NAME_REGEX.matches(packageName)
    }

    fun isValidHttpUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.isBlank() || trimmed.length > 512) return false
        if (containsShellMetacharacters(trimmed)) return false
        if (!HTTP_URL_REGEX.matches(trimmed)) return false
        val authority = trimmed.substringAfter("://").substringBefore('/')
        val portStr = authority.substringAfter(':', "")
        if (portStr.isNotEmpty()) {
            val port = portStr.toIntOrNull() ?: return false
            if (port !in 1..65535) return false
        }
        return true
    }

    fun isValidFallbackUrlList(urls: String): Boolean {
        val trimmed = urls.trim()
        if (trimmed.isBlank() || trimmed.length > 1024) return false
        if (containsShellMetacharacters(trimmed)) return false
        val parts = trimmed.split(',')
        return parts.isNotEmpty() && parts.all { isValidHttpUrl(it.trim()) }
    }

    fun isValidNtpHost(host: String): Boolean {
        val trimmed = host.trim()
        if (trimmed.isBlank() || trimmed.length > 253) return false
        if (containsShellMetacharacters(trimmed)) return false
        return HOSTNAME_REGEX.matches(trimmed)
    }

    fun isValidCaptivePortalMode(mode: String): Boolean {
        return mode == "0" || mode == "1" || mode == "2"
    }

    fun isValidBinaryFlag(value: String): Boolean {
        return value == "0" || value == "1"
    }

    fun isValidSettingsKey(key: String): Boolean {
        return key in SETTINGS_KEY_SET
    }

    fun isValidPermissionName(permission: String): Boolean {
        if (permission.isBlank() || permission.length > 256) return false
        if (containsShellMetacharacters(permission)) return false
        return PERMISSION_NAME_REGEX.matches(permission) && permission.contains('.')
    }

    fun isValidAppOp(opName: String): Boolean {
        if (opName.isBlank() || opName.length > 64) return false
        return APPOP_NAME_REGEX.matches(opName)
    }

    fun isValidAppOpMode(mode: String): Boolean {
        return mode in APPOP_MODE_SET
    }

    fun isValidStandbyBucket(bucket: String): Boolean {
        return bucket in STANDBY_BUCKET_SET
    }

    fun containsShellMetacharacters(value: String): Boolean {
        return value.any { it in SHELL_DANGEROUS_CHARS }
    }
}

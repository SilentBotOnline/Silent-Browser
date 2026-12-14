package com.example.model

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

const val STANDARD_MAX_THREADS = 5

enum class DevicePresetId(val storageKey: String, val label: String) {
    ANDROID_PIXEL("android_pixel", "Android 15 · Pixel 9 Pro"),
    ANDROID_GALAXY("android_galaxy", "Android 14 · Galaxy S24 Ultra"),
    IOS_IPHONE("ios_iphone", "iPhone 16 Pro · Safari iOS 18.1"),
    DESKTOP_WINDOWS("desktop_windows", "Windows 11 · Chrome 131"),
    DESKTOP_MACOS("desktop_macos", "macOS Sequoia · Safari 18.1"),
    DESKTOP_LINUX("desktop_linux", "Ubuntu Linux · Firefox 120");

    companion object {
        fun fromKey(key: String?): DevicePresetId =
            entries.firstOrNull { it.storageKey.equals(key?.trim(), ignoreCase = true) } ?: ANDROID_PIXEL
    }
}

enum class TabDeviceMode(val storageKey: String, val label: String, val isMobile: Boolean) {
    MOBILE_ANDROID("mobile_android", "Mobile Android", true),
    MOBILE_IOS("mobile_ios", "iPhone iOS", true),
    DESKTOP_WINDOWS("desktop_windows", "Desktop Windows", false),
    DESKTOP_MACOS("desktop_macos", "Desktop macOS", false),
    DESKTOP_LINUX("desktop_linux", "Desktop Linux", false);

    companion object {
        fun fromKey(key: String?): TabDeviceMode =
            entries.firstOrNull { it.storageKey.equals(key?.trim(), ignoreCase = true) } ?: MOBILE_ANDROID
    }
}

data class DevicePresetSpec(
    val id: DevicePresetId,
    val label: String,
    val isMobile: Boolean,
    val defaultDeviceMode: TabDeviceMode,
    val userAgent: String,
    val navigatorPlatform: String,
    val vendor: String,
    val screenWidth: Int,
    val screenHeight: Int,
    val deviceScaleFactor: Double,
    val maxTouchPoints: Int,
    val hardwareConcurrency: Int,
    val deviceMemoryGb: Int,
    val webglVendor: String,
    val webglRenderer: String,
    val defaultTimezone: String,
    val defaultLocale: String,
    val sensorProfile: String
)

object DevicePresetCatalog {
    val specs: Map<DevicePresetId, DevicePresetSpec> = mapOf(
        DevicePresetId.ANDROID_PIXEL to DevicePresetSpec(
            id = DevicePresetId.ANDROID_PIXEL,
            label = "Android 15 · Pixel 9 Pro",
            isMobile = true,
            defaultDeviceMode = TabDeviceMode.MOBILE_ANDROID,
            userAgent = "Mozilla/5.0 (Linux; Android 15; Pixel 9 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36",
            navigatorPlatform = "Linux armv8l",
            vendor = "Google Inc.",
            screenWidth = 412,
            screenHeight = 915,
            deviceScaleFactor = 2.625,
            maxTouchPoints = 5,
            hardwareConcurrency = 8,
            deviceMemoryGb = 8,
            webglVendor = "Qualcomm",
            webglRenderer = "Adreno (TM) 750",
            defaultTimezone = "America/New_York",
            defaultLocale = "en-US",
            sensorProfile = "BMI260 Accel/Gyro + Magnetometer (Calibrated)"
        ),
        DevicePresetId.ANDROID_GALAXY to DevicePresetSpec(
            id = DevicePresetId.ANDROID_GALAXY,
            label = "Android 14 · Galaxy S24 Ultra",
            isMobile = true,
            defaultDeviceMode = TabDeviceMode.MOBILE_ANDROID,
            userAgent = "Mozilla/5.0 (Linux; Android 14; SM-S928U) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36",
            navigatorPlatform = "Linux armv81",
            vendor = "Google Inc.",
            screenWidth = 384,
            screenHeight = 854,
            deviceScaleFactor = 3.0,
            maxTouchPoints = 5,
            hardwareConcurrency = 8,
            deviceMemoryGb = 12,
            webglVendor = "Qualcomm",
            webglRenderer = "Adreno (TM) 740",
            defaultTimezone = "America/Chicago",
            defaultLocale = "en-US",
            sensorProfile = "LSM6DSO 6-Axis IMU + Barometer (Calibrated)"
        ),
        DevicePresetId.IOS_IPHONE to DevicePresetSpec(
            id = DevicePresetId.IOS_IPHONE,
            label = "iPhone 16 Pro · Safari iOS 18.1",
            isMobile = true,
            defaultDeviceMode = TabDeviceMode.MOBILE_IOS,
            userAgent = "Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Mobile/15E148 Safari/604.1",
            navigatorPlatform = "iPhone",
            vendor = "Apple Computer, Inc.",
            screenWidth = 393,
            screenHeight = 852,
            deviceScaleFactor = 3.0,
            maxTouchPoints = 5,
            hardwareConcurrency = 6,
            deviceMemoryGb = 6,
            webglVendor = "Apple Inc.",
            webglRenderer = "Apple GPU",
            defaultTimezone = "America/Los_Angeles",
            defaultLocale = "en-US",
            sensorProfile = "Apple Motion Co-Processor M18 (Mobile)"
        ),
        DevicePresetId.DESKTOP_WINDOWS to DevicePresetSpec(
            id = DevicePresetId.DESKTOP_WINDOWS,
            label = "Windows 11 · Chrome 131",
            isMobile = false,
            defaultDeviceMode = TabDeviceMode.DESKTOP_WINDOWS,
            userAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
            navigatorPlatform = "Win32",
            vendor = "Google Inc.",
            screenWidth = 1920,
            screenHeight = 1080,
            deviceScaleFactor = 1.0,
            maxTouchPoints = 0,
            hardwareConcurrency = 8,
            deviceMemoryGb = 16,
            webglVendor = "Google Inc. (NVIDIA)",
            webglRenderer = "ANGLE (NVIDIA, NVIDIA GeForce RTX 4070 Direct3D11 vs_5_0 ps_5_0)",
            defaultTimezone = "America/New_York",
            defaultLocale = "en-US",
            sensorProfile = "Desktop Workstation (No Inertial Sensors)"
        ),
        DevicePresetId.DESKTOP_MACOS to DevicePresetSpec(
            id = DevicePresetId.DESKTOP_MACOS,
            label = "macOS Sequoia · Safari 18.1",
            isMobile = false,
            defaultDeviceMode = TabDeviceMode.DESKTOP_MACOS,
            userAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 14_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Safari/605.1.15",
            navigatorPlatform = "MacIntel",
            vendor = "Apple Computer, Inc.",
            screenWidth = 1440,
            screenHeight = 900,
            deviceScaleFactor = 2.0,
            maxTouchPoints = 0,
            hardwareConcurrency = 10,
            deviceMemoryGb = 16,
            webglVendor = "Apple Inc.",
            webglRenderer = "Apple M3 Pro",
            defaultTimezone = "America/Los_Angeles",
            defaultLocale = "en-US",
            sensorProfile = "Desktop MacBook Trackpad (No Mobile IMU)"
        ),
        DevicePresetId.DESKTOP_LINUX to DevicePresetSpec(
            id = DevicePresetId.DESKTOP_LINUX,
            label = "Ubuntu Linux · Firefox 120",
            isMobile = false,
            defaultDeviceMode = TabDeviceMode.DESKTOP_LINUX,
            userAgent = "Mozilla/5.0 (X11; Linux x86_64; rv:120.0) Gecko/20100101 Firefox/120.0",
            navigatorPlatform = "Linux x86_64",
            vendor = "",
            screenWidth = 1920,
            screenHeight = 1080,
            deviceScaleFactor = 1.0,
            maxTouchPoints = 0,
            hardwareConcurrency = 8,
            deviceMemoryGb = 16,
            webglVendor = "Intel",
            webglRenderer = "Mesa Intel(R) Arc(tm) Graphics (MTL)",
            defaultTimezone = "Europe/London",
            defaultLocale = "en-GB",
            sensorProfile = "Linux X11 Workstation (No Mobile IMU)"
        )
    )

    fun specForPreset(presetId: DevicePresetId): DevicePresetSpec =
        specs[presetId] ?: specs.getValue(DevicePresetId.ANDROID_PIXEL)

    fun specForTabMode(mode: TabDeviceMode): DevicePresetSpec = when (mode) {
        TabDeviceMode.MOBILE_ANDROID -> specForPreset(DevicePresetId.ANDROID_PIXEL)
        TabDeviceMode.MOBILE_IOS -> specForPreset(DevicePresetId.IOS_IPHONE)
        TabDeviceMode.DESKTOP_WINDOWS -> specForPreset(DevicePresetId.DESKTOP_WINDOWS)
        TabDeviceMode.DESKTOP_MACOS -> specForPreset(DevicePresetId.DESKTOP_MACOS)
        TabDeviceMode.DESKTOP_LINUX -> specForPreset(DevicePresetId.DESKTOP_LINUX)
    }
}

data class FingerprintProfileSnapshot(
    val deviceId: String,
    val presetId: DevicePresetId,
    val webglVendor: String,
    val webglRenderer: String,
    val webglHash: String,
    val canvasSeed: String,
    val canvasHash: String,
    val timezone: String,
    val locale: String,
    val screenWidth: Int,
    val screenHeight: Int,
    val deviceScaleFactor: Double,
    val maxTouchPoints: Int,
    val hardwareConcurrency: Int,
    val deviceMemoryGb: Int,
    val sensorProfile: String,
    val userAgent: String,
    val navigatorPlatform: String,
    val vendor: String,
    val stabilityStatus: String = "locked",
    val lastVerifiedAt: Long = System.currentTimeMillis()
)

data class IsolatedProfileRecord(
    val id: String,
    val name: String,
    val clientWorkspace: String,
    val partitionName: String,
    val deviceMode: TabDeviceMode,
    val fingerprint: FingerprintProfileSnapshot,
    val proxyNote: String = "",
    val notes: String = "",
    val tags: List<String> = emptyList(),
    val storageFootprintKb: Int = 0,
    val cookieCount: Int = 0,
    val cacheClearedAt: Long? = null,
    val lastLaunchedAt: Long? = null,
    val accessRevoked: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

enum class WorkspaceRole(val storageKey: String, val label: String) {
    OWNER("owner", "Owner"),
    ADMIN("admin", "Admin"),
    OPERATOR("operator", "Operator"),
    VIEWER("viewer", "Viewer");

    companion object {
        fun fromKey(key: String?): WorkspaceRole =
            entries.firstOrNull { it.storageKey.equals(key?.trim(), ignoreCase = true) } ?: OPERATOR
    }
}

enum class WorkspaceAuditAction(val storageKey: String) {
    PROFILE_CREATED("profile_created"),
    PROFILE_LAUNCHED("profile_launched"),
    PROFILE_EDITED("profile_edited"),
    PROFILE_CLONED("profile_cloned"),
    PROFILE_DELETED("profile_deleted"),
    CACHE_CLEARED("cache_cleared"),
    FINGERPRINT_RECALIBRATED("fingerprint_recalibrated"),
    DEVICE_MODE_SWITCHED("device_mode_switched"),
    SESSION_EXPORTED("session_exported"),
    SESSION_IMPORTED("session_imported"),
    ROLE_CHANGED("role_changed"),
    ACCESS_REVOKED("access_revoked"),
    ACCESS_RESTORED("access_restored"),
    STORE_CREATED("store_created"),
    STORE_UPDATED("store_updated"),
    STORE_LAUNCHED("store_launched");

    companion object {
        fun fromKey(key: String?): WorkspaceAuditAction =
            entries.firstOrNull { it.storageKey.equals(key?.trim(), ignoreCase = true) } ?: PROFILE_CREATED
    }
}

data class WorkspaceMemberRecord(
    val id: String,
    val displayName: String,
    val email: String,
    val role: WorkspaceRole,
    val clientWorkspace: String,
    val isRevoked: Boolean = false,
    val revokedAt: Long? = null,
    val revokedReason: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

enum class StoreMarketplace(val storageKey: String, val label: String, val defaultUrl: String) {
    SHOPIFY("shopify", "Shopify Admin", "https://admin.shopify.com/"),
    AMAZON("amazon", "Amazon Seller", "https://sellercentral.amazon.com/"),
    EBAY("ebay", "eBay Seller Hub", "https://www.ebay.com/sh/ovw"),
    ETSY("etsy", "Etsy Shop Manager", "https://www.etsy.com/your/shops/me/dashboard"),
    TIKTOK_SHOP("tiktok_shop", "TikTok Shop Seller", "https://seller-us.tiktok.com/"),
    STRIPE("stripe", "Stripe Dashboard", "https://dashboard.stripe.com/"),
    CUSTOM("custom", "Custom Storefront", "https://duckduckgo.com/");

    companion object {
        fun fromKey(key: String?): StoreMarketplace =
            entries.firstOrNull { it.storageKey.equals(key?.trim(), ignoreCase = true) } ?: SHOPIFY
    }
}

enum class StoreStatus(val storageKey: String, val label: String) {
    ACTIVE("active", "Active"),
    WARMUP("warmup", "Warmup"),
    FLAGGED("flagged", "Flagged"),
    PAUSED("paused", "Paused");

    companion object {
        fun fromKey(key: String?): StoreStatus =
            entries.firstOrNull { it.storageKey.equals(key?.trim(), ignoreCase = true) } ?: ACTIVE
    }
}

data class MultiStoreRecord(
    val id: String,
    val storeName: String,
    val marketplace: StoreMarketplace,
    val storeUrl: String,
    val clientWorkspace: String,
    val profileId: String,
    val status: StoreStatus = StoreStatus.ACTIVE,
    val tags: List<String> = emptyList(),
    val notes: String = "",
    val lastLaunchedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class WorkspaceAuditEntry(
    val id: String,
    val action: WorkspaceAuditAction,
    val actor: String,
    val clientWorkspace: String,
    val targetId: String,
    val targetLabel: String,
    val detail: String,
    val timestamp: Long = System.currentTimeMillis()
)

data class ThreadPoolState(
    val standardMaxThreads: Int = STANDARD_MAX_THREADS,
    val activeThreads: Int = 0,
    val queuedJobs: Int = 0
)

object IdentityFingerprintBuilder {
    fun deterministicHexHash(seedInput: String, length: Int = 16): String {
        var h1 = 0x811c9dc5.toInt()
        var h2 = 0xdeadbeef.toInt()
        for (i in seedInput.indices) {
            val ch = seedInput[i].code
            h1 = h1 xor ch
            h1 *= 0x01000193
            h2 = h2 xor (ch + (i shl 1))
            h2 *= 0x85ebca6b.toInt()
        }
        val partA = h1.toUInt().toString(16).padStart(8, '0')
        val partB = h2.toUInt().toString(16).padStart(8, '0')
        val partC = (h1 xor h2).toUInt().toString(16).padStart(8, '0')
        return "$partA$partB$partC".take(length)
    }

    fun buildStableFingerprint(
        presetId: DevicePresetId,
        seed: String,
        nowMs: Long = System.currentTimeMillis(),
        stabilityStatus: String = "locked"
    ): FingerprintProfileSnapshot {
        val spec = DevicePresetCatalog.specForPreset(presetId)
        val normalizedSeed = seed.trim().ifBlank { presetId.storageKey }
        val deviceId = "sbdev-${deterministicHexHash("dev:${presetId.storageKey}:$normalizedSeed", 12)}"
        val canvasSeed = deterministicHexHash("canvas-seed:${presetId.storageKey}:$normalizedSeed", 12)
        val canvasHash = deterministicHexHash("canvas-hash:${presetId.storageKey}:$canvasSeed", 16)
        val webglHash = deterministicHexHash(
            "webgl:${spec.webglVendor}:${spec.webglRenderer}:$normalizedSeed",
            16
        )

        return FingerprintProfileSnapshot(
            deviceId = deviceId,
            presetId = spec.id,
            webglVendor = spec.webglVendor,
            webglRenderer = spec.webglRenderer,
            webglHash = webglHash,
            canvasSeed = canvasSeed,
            canvasHash = canvasHash,
            timezone = spec.defaultTimezone,
            locale = spec.defaultLocale,
            screenWidth = spec.screenWidth,
            screenHeight = spec.screenHeight,
            deviceScaleFactor = spec.deviceScaleFactor,
            maxTouchPoints = spec.maxTouchPoints,
            hardwareConcurrency = spec.hardwareConcurrency,
            deviceMemoryGb = spec.deviceMemoryGb,
            sensorProfile = spec.sensorProfile,
            userAgent = spec.userAgent,
            navigatorPlatform = spec.navigatorPlatform,
            vendor = spec.vendor,
            stabilityStatus = stabilityStatus,
            lastVerifiedAt = nowMs
        )
    }

    fun buildDeterministicFingerprintShim(
        fingerprint: FingerprintProfileSnapshot,
        overrideMode: TabDeviceMode? = null
    ): String {
        val activeSpec = overrideMode?.let { DevicePresetCatalog.specForTabMode(it) }
            ?: DevicePresetCatalog.specForPreset(fingerprint.presetId)

        val ua = if (overrideMode != null) activeSpec.userAgent else fingerprint.userAgent
        val platform = if (overrideMode != null) activeSpec.navigatorPlatform else fingerprint.navigatorPlatform
        val vendor = if (overrideMode != null) activeSpec.vendor else fingerprint.vendor
        val width = if (overrideMode != null) activeSpec.screenWidth else fingerprint.screenWidth
        val height = if (overrideMode != null) activeSpec.screenHeight else fingerprint.screenHeight
        val dpr = if (overrideMode != null) activeSpec.deviceScaleFactor else fingerprint.deviceScaleFactor
        val touchPoints = if (overrideMode != null) activeSpec.maxTouchPoints else fingerprint.maxTouchPoints
        val isMobile = activeSpec.isMobile

        val cfg = JSONObject().apply {
            put("deviceId", fingerprint.deviceId)
            put("ua", ua)
            put("platform", platform)
            put("vendor", vendor)
            put("width", width)
            put("height", height)
            put("dpr", dpr)
            put("touchPoints", touchPoints)
            put("isMobile", isMobile)
            put("hardwareConcurrency", fingerprint.hardwareConcurrency)
            put("deviceMemoryGb", fingerprint.deviceMemoryGb)
            put("webglVendor", fingerprint.webglVendor)
            put("webglRenderer", fingerprint.webglRenderer)
            put("canvasSeed", fingerprint.canvasSeed)
            put("timezone", fingerprint.timezone)
            put("locale", fingerprint.locale)
        }

        return """
            (function() {
                try {
                    const cfg = ${cfg};
                    const def = function(obj, prop, val) {
                        try {
                            Object.defineProperty(obj, prop, {
                                get: function() { return val; },
                                configurable: true
                            });
                        } catch (e) {}
                    };
                    def(navigator, 'userAgent', cfg.ua);
                    def(navigator, 'platform', cfg.platform);
                    def(navigator, 'vendor', cfg.vendor);
                    def(navigator, 'maxTouchPoints', cfg.touchPoints);
                    def(navigator, 'hardwareConcurrency', cfg.hardwareConcurrency);
                    def(navigator, 'deviceMemory', cfg.deviceMemoryGb);
                    def(navigator, 'language', cfg.locale);
                    def(window, 'devicePixelRatio', cfg.dpr);
                    if (typeof screen !== 'undefined') {
                        def(screen, 'width', cfg.width);
                        def(screen, 'height', cfg.height);
                        def(screen, 'availWidth', cfg.width);
                        def(screen, 'availHeight', cfg.height);
                    }
                    if (cfg.isMobile && !('ontouchstart' in window)) {
                        try { window.ontouchstart = null; } catch (e) {}
                    }
                    if (typeof WebGLRenderingContext !== 'undefined') {
                        const origGet = WebGLRenderingContext.prototype.getParameter;
                        WebGLRenderingContext.prototype.getParameter = function(param) {
                            if (param === 37445) return cfg.webglVendor;
                            if (param === 37446) return cfg.webglRenderer;
                            return origGet.apply(this, arguments);
                        };
                    }
                    if (typeof WebGL2RenderingContext !== 'undefined') {
                        const origGet2 = WebGL2RenderingContext.prototype.getParameter;
                        WebGL2RenderingContext.prototype.getParameter = function(param) {
                            if (param === 37445) return cfg.webglVendor;
                            if (param === 37446) return cfg.webglRenderer;
                            return origGet2.apply(this, arguments);
                        };
                    }
                    if (typeof Intl !== 'undefined' && Intl.DateTimeFormat) {
                        const origRes = Intl.DateTimeFormat.prototype.resolvedOptions;
                        Intl.DateTimeFormat.prototype.resolvedOptions = function() {
                            const base = origRes.apply(this, arguments);
                            return Object.assign({}, base, { timeZone: cfg.timezone, locale: cfg.locale });
                        };
                    }
                    window.__SILENT_PROFILE_IDENTITY__ = {
                        deviceId: cfg.deviceId,
                        canvasSeed: cfg.canvasSeed,
                        timezone: cfg.timezone,
                        isMobile: cfg.isMobile
                    };
                } catch (err) {}
            })();
        """.trimIndent()
    }
}

class WorkspaceGovernanceStore {
    private val profiles = mutableListOf<IsolatedProfileRecord>()
    private val members = mutableListOf<WorkspaceMemberRecord>()
    private val stores = mutableListOf<MultiStoreRecord>()
    private val auditLogs = mutableListOf<WorkspaceAuditEntry>()

    init {
        ensureSeedDefaults()
    }

    private fun ensureSeedDefaults() {
        val now = System.currentTimeMillis()
        if (profiles.none { it.id == "default" }) {
            val fp = IdentityFingerprintBuilder.buildStableFingerprint(
                presetId = DevicePresetId.ANDROID_PIXEL,
                seed = "silent-default-primary-identity",
                nowMs = now,
                stabilityStatus = "locked"
            )
            profiles.add(
                IsolatedProfileRecord(
                    id = "default",
                    name = "Primary Isolated Identity",
                    clientWorkspace = "Personal Workspace",
                    partitionName = "persist:profile-default",
                    deviceMode = TabDeviceMode.MOBILE_ANDROID,
                    fingerprint = fp,
                    proxyNote = "",
                    notes = "Default isolated mobile container with zero-drift locked fingerprint.",
                    tags = listOf("default", "zero-drift"),
                    createdAt = now,
                    updatedAt = now
                )
            )
        }
        if (members.isEmpty()) {
            members.add(
                WorkspaceMemberRecord(
                    id = "mem-owner",
                    displayName = "Workspace Owner",
                    email = "owner@silent.local",
                    role = WorkspaceRole.OWNER,
                    clientWorkspace = "Personal Workspace",
                    updatedAt = now
                )
            )
        }
    }

    fun listProfiles(clientWorkspace: String? = null): List<IsolatedProfileRecord> {
        val ws = clientWorkspace?.trim()
        return if (!ws.isNullOrEmpty() && !ws.equals("all", ignoreCase = true)) {
            profiles.filter { it.clientWorkspace.equals(ws, ignoreCase = true) }
        } else {
            profiles.toList()
        }
    }

    fun getProfile(profileId: String): IsolatedProfileRecord? =
        profiles.firstOrNull { it.id == profileId }

    fun createProfile(
        name: String,
        presetId: DevicePresetId,
        clientWorkspace: String = "Personal Workspace",
        proxyNote: String = "",
        notes: String = ""
    ): IsolatedProfileRecord {
        val now = System.currentTimeMillis()
        val id = "prof-${UUID.randomUUID().toString().take(8)}"
        val cleanName = name.trim().ifBlank { "Isolated Profile" }.take(80)
        val cleanWorkspace = clientWorkspace.trim().ifBlank { "Personal Workspace" }.take(80)
        val fp = IdentityFingerprintBuilder.buildStableFingerprint(presetId, "$id-$now", now, "locked")
        val spec = DevicePresetCatalog.specForPreset(presetId)
        val rec = IsolatedProfileRecord(
            id = id,
            name = cleanName,
            clientWorkspace = cleanWorkspace,
            partitionName = "persist:profile-$id",
            deviceMode = spec.defaultDeviceMode,
            fingerprint = fp,
            proxyNote = proxyNote.trim().take(200),
            notes = notes.trim().take(400),
            createdAt = now,
            updatedAt = now
        )
        profiles.add(0, rec)
        recordAudit(
            action = WorkspaceAuditAction.PROFILE_CREATED,
            actor = "Workspace Owner",
            clientWorkspace = cleanWorkspace,
            targetId = id,
            targetLabel = cleanName,
            detail = "Created isolated ${presetId.storageKey} container (${rec.partitionName}) · WebGL ${fp.webglHash}"
        )
        return rec
    }

    fun cloneProfile(profileId: String, newName: String? = null): IsolatedProfileRecord? {
        val src = getProfile(profileId) ?: return null
        val now = System.currentTimeMillis()
        val id = "prof-${UUID.randomUUID().toString().take(8)}"
        val cloneName = (newName?.trim()?.takeIf { it.isNotEmpty() } ?: "${src.name} (Clone)").take(80)
        val fp = IdentityFingerprintBuilder.buildStableFingerprint(
            src.fingerprint.presetId,
            "$id-clone-$now",
            now,
            "locked"
        ).copy(timezone = src.fingerprint.timezone)
        val cloned = src.copy(
            id = id,
            name = cloneName,
            partitionName = "persist:profile-$id",
            fingerprint = fp,
            storageFootprintKb = 0,
            cookieCount = 0,
            cacheClearedAt = null,
            lastLaunchedAt = null,
            accessRevoked = false,
            createdAt = now,
            updatedAt = now
        )
        profiles.add(0, cloned)
        recordAudit(
            action = WorkspaceAuditAction.PROFILE_CLONED,
            actor = "Workspace Owner",
            clientWorkspace = cloned.clientWorkspace,
            targetId = id,
            targetLabel = cloneName,
            detail = "Cloned container from '${src.name}' into isolated partition ${cloned.partitionName}"
        )
        return cloned
    }

    fun recalibrateFingerprint(profileId: String): IsolatedProfileRecord? {
        val idx = profiles.indexOfFirst { it.id == profileId }
        if (idx == -1) return null
        val existing = profiles[idx]
        val now = System.currentTimeMillis()
        val nextFp = IdentityFingerprintBuilder.buildStableFingerprint(
            existing.fingerprint.presetId,
            "${existing.id}-recal-$now-${UUID.randomUUID().toString().take(6)}",
            now,
            "recalibrated"
        ).copy(timezone = existing.fingerprint.timezone)
        val updated = existing.copy(fingerprint = nextFp, updatedAt = now)
        profiles[idx] = updated
        recordAudit(
            action = WorkspaceAuditAction.FINGERPRINT_RECALIBRATED,
            actor = "Workspace Owner",
            clientWorkspace = existing.clientWorkspace,
            targetId = existing.id,
            targetLabel = existing.name,
            detail = "Recalibrated deterministic fingerprint → ${nextFp.deviceId} · WebGL ${nextFp.webglHash}"
        )
        return updated
    }

    fun clearProfileCache(profileId: String): IsolatedProfileRecord? {
        val idx = profiles.indexOfFirst { it.id == profileId }
        if (idx == -1) return null
        val existing = profiles[idx]
        val now = System.currentTimeMillis()
        val updated = existing.copy(
            storageFootprintKb = 0,
            cookieCount = 0,
            cacheClearedAt = now,
            updatedAt = now
        )
        profiles[idx] = updated
        recordAudit(
            action = WorkspaceAuditAction.CACHE_CLEARED,
            actor = "Workspace Owner",
            clientWorkspace = existing.clientWorkspace,
            targetId = existing.id,
            targetLabel = existing.name,
            detail = "Cleared partition cache & cookies for ${existing.partitionName}"
        )
        return updated
    }

    fun deleteProfile(profileId: String): Boolean {
        if (profileId == "default") return false
        val target = getProfile(profileId) ?: return false
        profiles.removeAll { it.id == profileId }
        recordAudit(
            action = WorkspaceAuditAction.PROFILE_DELETED,
            actor = "Workspace Owner",
            clientWorkspace = target.clientWorkspace,
            targetId = target.id,
            targetLabel = target.name,
            detail = "Deleted isolated container ${target.partitionName}"
        )
        return true
    }

    fun checkLaunchAllowed(profileId: String): Pair<Boolean, String> {
        val profile = getProfile(profileId) ?: return Pair(false, "Isolated profile not found.")
        if (profile.accessRevoked) {
            return Pair(false, "Profile '${profile.name}' access has been revoked.")
        }
        val revokedMember = members.firstOrNull {
            it.clientWorkspace.equals(profile.clientWorkspace, ignoreCase = true) &&
                it.isRevoked &&
                (it.role == WorkspaceRole.OWNER || it.role == WorkspaceRole.ADMIN || it.role == WorkspaceRole.OPERATOR)
        }
        if (revokedMember != null) {
            return Pair(
                false,
                revokedMember.revokedReason.ifBlank {
                    "Access revoked for ${revokedMember.displayName} in workspace '${profile.clientWorkspace}'."
                }
            )
        }
        return Pair(true, "")
    }

    fun markLaunched(profileId: String, storageDeltaKb: Int = 14): IsolatedProfileRecord? {
        val idx = profiles.indexOfFirst { it.id == profileId }
        if (idx == -1) return null
        val existing = profiles[idx]
        val now = System.currentTimeMillis()
        val updated = existing.copy(
            lastLaunchedAt = now,
            storageFootprintKb = existing.storageFootprintKb + storageDeltaKb.coerceAtLeast(0),
            updatedAt = now
        )
        profiles[idx] = updated
        recordAudit(
            action = WorkspaceAuditAction.PROFILE_LAUNCHED,
            actor = "Workspace Owner",
            clientWorkspace = existing.clientWorkspace,
            targetId = existing.id,
            targetLabel = existing.name,
            detail = "Launched isolated sandbox ${existing.partitionName} (${existing.deviceMode.label})"
        )
        return updated
    }

    fun switchProfileDeviceMode(profileId: String, mode: TabDeviceMode): IsolatedProfileRecord? {
        val idx = profiles.indexOfFirst { it.id == profileId }
        if (idx == -1) return null
        val existing = profiles[idx]
        val prev = existing.deviceMode
        val updated = existing.copy(deviceMode = mode, updatedAt = System.currentTimeMillis())
        profiles[idx] = updated
        recordAudit(
            action = WorkspaceAuditAction.DEVICE_MODE_SWITCHED,
            actor = "Workspace Owner",
            clientWorkspace = existing.clientWorkspace,
            targetId = existing.id,
            targetLabel = existing.name,
            detail = "Switched tab mode ${prev.label} → ${mode.label} (session cookies preserved)"
        )
        return updated
    }

    fun listMembers(clientWorkspace: String? = null): List<WorkspaceMemberRecord> {
        val ws = clientWorkspace?.trim()
        return if (!ws.isNullOrEmpty() && !ws.equals("all", ignoreCase = true)) {
            members.filter { it.clientWorkspace.equals(ws, ignoreCase = true) }
        } else {
            members.toList()
        }
    }

    fun upsertMember(
        displayName: String,
        email: String,
        role: WorkspaceRole,
        clientWorkspace: String
    ): WorkspaceMemberRecord {
        val now = System.currentTimeMillis()
        val cleanWs = clientWorkspace.trim().ifBlank { "Personal Workspace" }.take(80)
        val cleanName = displayName.trim().ifBlank { "Team Operator" }.take(80)
        val cleanEmail = email.trim().ifBlank { "operator@silent.local" }.take(160)
        val existingIdx = members.indexOfFirst {
            it.email.equals(cleanEmail, ignoreCase = true) && it.clientWorkspace.equals(cleanWs, ignoreCase = true)
        }
        val rec = if (existingIdx >= 0) {
            members[existingIdx].copy(
                displayName = cleanName,
                role = role,
                updatedAt = now
            ).also { members[existingIdx] = it }
        } else {
            WorkspaceMemberRecord(
                id = "mem-${UUID.randomUUID().toString().take(8)}",
                displayName = cleanName,
                email = cleanEmail,
                role = role,
                clientWorkspace = cleanWs,
                updatedAt = now
            ).also { members.add(0, it) }
        }
        recordAudit(
            action = WorkspaceAuditAction.ROLE_CHANGED,
            actor = "Workspace Owner",
            clientWorkspace = cleanWs,
            targetId = rec.id,
            targetLabel = rec.displayName,
            detail = "Assigned role ${role.name} (${rec.email}) in '$cleanWs'"
        )
        return rec
    }

    fun revokeMember(memberId: String, reason: String = "Manual operator revocation"): WorkspaceMemberRecord? {
        val idx = members.indexOfFirst { it.id == memberId }
        if (idx == -1) return null
        val existing = members[idx]
        val now = System.currentTimeMillis()
        val cleanReason = reason.trim().ifBlank { "Manual operator revocation" }
        val updated = existing.copy(
            isRevoked = true,
            revokedAt = now,
            revokedReason = cleanReason,
            updatedAt = now
        )
        members[idx] = updated
        profiles.forEachIndexed { pIdx, prof ->
            if (prof.clientWorkspace.equals(existing.clientWorkspace, ignoreCase = true) && prof.id != "default") {
                profiles[pIdx] = prof.copy(accessRevoked = true, updatedAt = now)
            }
        }
        recordAudit(
            action = WorkspaceAuditAction.ACCESS_REVOKED,
            actor = "Workspace Owner",
            clientWorkspace = existing.clientWorkspace,
            targetId = existing.id,
            targetLabel = existing.displayName,
            detail = "Instant access revocation for ${existing.email} ($cleanReason)"
        )
        return updated
    }

    fun restoreMember(memberId: String): WorkspaceMemberRecord? {
        val idx = members.indexOfFirst { it.id == memberId }
        if (idx == -1) return null
        val existing = members[idx]
        val now = System.currentTimeMillis()
        val updated = existing.copy(
            isRevoked = false,
            revokedAt = null,
            revokedReason = "",
            updatedAt = now
        )
        members[idx] = updated
        profiles.forEachIndexed { pIdx, prof ->
            if (prof.clientWorkspace.equals(existing.clientWorkspace, ignoreCase = true)) {
                profiles[pIdx] = prof.copy(accessRevoked = false, updatedAt = now)
            }
        }
        recordAudit(
            action = WorkspaceAuditAction.ACCESS_RESTORED,
            actor = "Workspace Owner",
            clientWorkspace = existing.clientWorkspace,
            targetId = existing.id,
            targetLabel = existing.displayName,
            detail = "Restored access for ${existing.email}"
        )
        return updated
    }

    fun listStores(clientWorkspace: String? = null): List<MultiStoreRecord> {
        val ws = clientWorkspace?.trim()
        return if (!ws.isNullOrEmpty() && !ws.equals("all", ignoreCase = true)) {
            stores.filter { it.clientWorkspace.equals(ws, ignoreCase = true) }
        } else {
            stores.toList()
        }
    }

    fun saveStore(
        id: String? = null,
        storeName: String,
        marketplace: StoreMarketplace,
        storeUrl: String,
        clientWorkspace: String,
        profileId: String,
        status: StoreStatus,
        notes: String = ""
    ): MultiStoreRecord {
        val now = System.currentTimeMillis()
        val cleanId = id?.trim()?.takeIf { it.isNotEmpty() } ?: "store-${UUID.randomUUID().toString().take(8)}"
        val existingIdx = stores.indexOfFirst { it.id == cleanId }
        val cleanWs = clientWorkspace.trim().ifBlank { "Personal Workspace" }.take(80)
        val rec = MultiStoreRecord(
            id = cleanId,
            storeName = storeName.trim().ifBlank { "Isolated Storefront" }.take(80),
            marketplace = marketplace,
            storeUrl = storeUrl.trim().ifBlank { marketplace.defaultUrl }.take(512),
            clientWorkspace = cleanWs,
            profileId = profileId.trim().ifBlank { "default" },
            status = status,
            notes = notes.trim().take(400),
            lastLaunchedAt = if (existingIdx >= 0) stores[existingIdx].lastLaunchedAt else null,
            createdAt = if (existingIdx >= 0) stores[existingIdx].createdAt else now,
            updatedAt = now
        )
        if (existingIdx >= 0) {
            stores[existingIdx] = rec
        } else {
            stores.add(0, rec)
        }
        recordAudit(
            action = if (existingIdx >= 0) WorkspaceAuditAction.STORE_UPDATED else WorkspaceAuditAction.STORE_CREATED,
            actor = "Workspace Owner",
            clientWorkspace = cleanWs,
            targetId = rec.id,
            targetLabel = rec.storeName,
            detail = "${if (existingIdx >= 0) "Updated" else "Mapped"} ${marketplace.label} → profile '${rec.profileId}' (${status.label})"
        )
        return rec
    }

    fun deleteStore(storeId: String): Boolean = stores.removeAll { it.id == storeId }

    fun markStoreLaunched(storeId: String): MultiStoreRecord? {
        val idx = stores.indexOfFirst { it.id == storeId }
        if (idx == -1) return null
        val existing = stores[idx]
        val updated = existing.copy(lastLaunchedAt = System.currentTimeMillis(), updatedAt = System.currentTimeMillis())
        stores[idx] = updated
        recordAudit(
            action = WorkspaceAuditAction.STORE_LAUNCHED,
            actor = "Workspace Owner",
            clientWorkspace = existing.clientWorkspace,
            targetId = existing.id,
            targetLabel = existing.storeName,
            detail = "Launched isolated ${existing.marketplace.label} via profile '${existing.profileId}'"
        )
        return updated
    }

    fun listAuditLogs(clientWorkspace: String? = null, limit: Int = 120): List<WorkspaceAuditEntry> {
        val ws = clientWorkspace?.trim()
        val filtered = if (!ws.isNullOrEmpty() && !ws.equals("all", ignoreCase = true)) {
            auditLogs.filter { it.clientWorkspace.equals(ws, ignoreCase = true) }
        } else {
            auditLogs
        }
        return filtered.take(limit.coerceIn(1, 500))
    }

    fun exportSafeBundleJson(profileId: String): String? {
        val profile = getProfile(profileId) ?: return null
        val fp = profile.fingerprint
        val root = JSONObject().apply {
            put("schema", "silent-browser-profile-bundle-v1")
            put("exportedAt", System.currentTimeMillis())
            put("profile", JSONObject().apply {
                put("name", profile.name)
                put("clientWorkspace", profile.clientWorkspace)
                put("deviceMode", profile.deviceMode.storageKey)
                put("proxyNote", profile.proxyNote)
                put("notes", profile.notes)
                put("fingerprint", JSONObject().apply {
                    put("deviceId", fp.deviceId)
                    put("presetId", fp.presetId.storageKey)
                    put("webglVendor", fp.webglVendor)
                    put("webglRenderer", fp.webglRenderer)
                    put("webglHash", fp.webglHash)
                    put("canvasSeed", fp.canvasSeed)
                    put("canvasHash", fp.canvasHash)
                    put("timezone", fp.timezone)
                    put("locale", fp.locale)
                    put("screenWidth", fp.screenWidth)
                    put("screenHeight", fp.screenHeight)
                    put("deviceScaleFactor", fp.deviceScaleFactor)
                    put("maxTouchPoints", fp.maxTouchPoints)
                    put("hardwareConcurrency", fp.hardwareConcurrency)
                    put("deviceMemoryGb", fp.deviceMemoryGb)
                    put("sensorProfile", fp.sensorProfile)
                    put("userAgent", fp.userAgent)
                    put("navigatorPlatform", fp.navigatorPlatform)
                    put("vendor", fp.vendor)
                    put("stabilityStatus", fp.stabilityStatus)
                    put("lastVerifiedAt", fp.lastVerifiedAt)
                })
            })
        }
        recordAudit(
            action = WorkspaceAuditAction.SESSION_EXPORTED,
            actor = "Workspace Owner",
            clientWorkspace = profile.clientWorkspace,
            targetId = profile.id,
            targetLabel = profile.name,
            detail = "Exported safe session & deterministic fingerprint bundle (${fp.deviceId})"
        )
        return root.toString(2)
    }

    fun importSafeBundleJson(rawJson: String): IsolatedProfileRecord {
        val root = JSONObject(rawJson)
        require(root.optString("schema") == "silent-browser-profile-bundle-v1") {
            "Invalid Silent Browser profile bundle schema."
        }
        val pObj = root.getJSONObject("profile")
        val fObj = pObj.getJSONObject("fingerprint")
        val presetId = DevicePresetId.fromKey(fObj.optString("presetId"))
        val now = System.currentTimeMillis()
        val id = "prof-${UUID.randomUUID().toString().take(8)}"
        val fp = FingerprintProfileSnapshot(
            deviceId = fObj.getString("deviceId"),
            presetId = presetId,
            webglVendor = fObj.optString("webglVendor"),
            webglRenderer = fObj.optString("webglRenderer"),
            webglHash = fObj.getString("webglHash"),
            canvasSeed = fObj.optString("canvasSeed"),
            canvasHash = fObj.getString("canvasHash"),
            timezone = fObj.optString("timezone", "America/New_York"),
            locale = fObj.optString("locale", "en-US"),
            screenWidth = fObj.optInt("screenWidth", 412),
            screenHeight = fObj.optInt("screenHeight", 915),
            deviceScaleFactor = fObj.optDouble("deviceScaleFactor", 2.0),
            maxTouchPoints = fObj.optInt("maxTouchPoints", 5),
            hardwareConcurrency = fObj.optInt("hardwareConcurrency", 8),
            deviceMemoryGb = fObj.optInt("deviceMemoryGb", 8),
            sensorProfile = fObj.optString("sensorProfile", "Calibrated Mobile Sensor"),
            userAgent = fObj.optString("userAgent", DevicePresetCatalog.specForPreset(presetId).userAgent),
            navigatorPlatform = fObj.optString("navigatorPlatform", "Linux armv8l"),
            vendor = fObj.optString("vendor", "Google Inc."),
            stabilityStatus = fObj.optString("stabilityStatus", "locked"),
            lastVerifiedAt = fObj.optLong("lastVerifiedAt", now)
        )
        val cleanName = "${pObj.optString("name", "Imported Profile")} (Imported)".take(80)
        val cleanWs = pObj.optString("clientWorkspace", "Personal Workspace").ifBlank { "Personal Workspace" }
        val imported = IsolatedProfileRecord(
            id = id,
            name = cleanName,
            clientWorkspace = cleanWs,
            partitionName = "persist:profile-$id",
            deviceMode = TabDeviceMode.fromKey(pObj.optString("deviceMode")),
            fingerprint = fp,
            proxyNote = pObj.optString("proxyNote", ""),
            notes = pObj.optString("notes", ""),
            createdAt = now,
            updatedAt = now
        )
        profiles.add(0, imported)
        recordAudit(
            action = WorkspaceAuditAction.SESSION_IMPORTED,
            actor = "Workspace Owner",
            clientWorkspace = cleanWs,
            targetId = id,
            targetLabel = cleanName,
            detail = "Imported safe profile bundle with preserved fingerprint ${fp.deviceId}"
        )
        return imported
    }

    fun executeBatchWithThreadCap(
        profileIds: List<String>,
        maxThreads: Int = STANDARD_MAX_THREADS,
        launcher: (IsolatedProfileRecord) -> Unit
    ): Pair<Int, Int> {
        val cap = maxThreads.coerceIn(1, STANDARD_MAX_THREADS)
        val chunks = profileIds.distinct().chunked(cap)
        var launched = 0
        var skipped = 0
        for (chunk in chunks) {
            for (pid in chunk) {
                val (allowed, _) = checkLaunchAllowed(pid)
                val profile = getProfile(pid)
                if (allowed && profile != null) {
                    markLaunched(pid)
                    launcher(profile)
                    launched += 1
                } else {
                    skipped += 1
                }
            }
        }
        return Pair(launched, skipped)
    }

    fun toJsonString(): String {
        val root = JSONObject()
        root.put("profiles", JSONArray().apply {
            profiles.forEach { p ->
                put(JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("clientWorkspace", p.clientWorkspace)
                    put("partitionName", p.partitionName)
                    put("deviceMode", p.deviceMode.storageKey)
                    put("proxyNote", p.proxyNote)
                    put("notes", p.notes)
                    put("storageFootprintKb", p.storageFootprintKb)
                    put("accessRevoked", p.accessRevoked)
                    put("createdAt", p.createdAt)
                    put("updatedAt", p.updatedAt)
                    put("fingerprint", JSONObject().apply {
                        put("deviceId", p.fingerprint.deviceId)
                        put("presetId", p.fingerprint.presetId.storageKey)
                        put("webglVendor", p.fingerprint.webglVendor)
                        put("webglRenderer", p.fingerprint.webglRenderer)
                        put("webglHash", p.fingerprint.webglHash)
                        put("canvasSeed", p.fingerprint.canvasSeed)
                        put("canvasHash", p.fingerprint.canvasHash)
                        put("timezone", p.fingerprint.timezone)
                        put("locale", p.fingerprint.locale)
                        put("screenWidth", p.fingerprint.screenWidth)
                        put("screenHeight", p.fingerprint.screenHeight)
                        put("deviceScaleFactor", p.fingerprint.deviceScaleFactor)
                        put("maxTouchPoints", p.fingerprint.maxTouchPoints)
                        put("hardwareConcurrency", p.fingerprint.hardwareConcurrency)
                        put("deviceMemoryGb", p.fingerprint.deviceMemoryGb)
                        put("sensorProfile", p.fingerprint.sensorProfile)
                        put("userAgent", p.fingerprint.userAgent)
                        put("navigatorPlatform", p.fingerprint.navigatorPlatform)
                        put("vendor", p.fingerprint.vendor)
                        put("stabilityStatus", p.fingerprint.stabilityStatus)
                        put("lastVerifiedAt", p.fingerprint.lastVerifiedAt)
                    })
                })
            }
        })
        root.put("members", JSONArray().apply {
            members.forEach { m ->
                put(JSONObject().apply {
                    put("id", m.id)
                    put("displayName", m.displayName)
                    put("email", m.email)
                    put("role", m.role.storageKey)
                    put("clientWorkspace", m.clientWorkspace)
                    put("isRevoked", m.isRevoked)
                    put("revokedReason", m.revokedReason)
                    put("updatedAt", m.updatedAt)
                })
            }
        })
        root.put("stores", JSONArray().apply {
            stores.forEach { s ->
                put(JSONObject().apply {
                    put("id", s.id)
                    put("storeName", s.storeName)
                    put("marketplace", s.marketplace.storageKey)
                    put("storeUrl", s.storeUrl)
                    put("clientWorkspace", s.clientWorkspace)
                    put("profileId", s.profileId)
                    put("status", s.status.storageKey)
                    put("notes", s.notes)
                    put("createdAt", s.createdAt)
                    put("updatedAt", s.updatedAt)
                })
            }
        })
        root.put("auditLogs", JSONArray().apply {
            auditLogs.take(120).forEach { a ->
                put(JSONObject().apply {
                    put("id", a.id)
                    put("action", a.action.storageKey)
                    put("actor", a.actor)
                    put("clientWorkspace", a.clientWorkspace)
                    put("targetId", a.targetId)
                    put("targetLabel", a.targetLabel)
                    put("detail", a.detail)
                    put("timestamp", a.timestamp)
                })
            }
        })
        return root.toString()
    }

    fun loadFromJsonString(raw: String) {
        if (raw.isBlank()) return
        runCatching {
            val root = JSONObject(raw)
            val pArr = root.optJSONArray("profiles")
            if (pArr != null && pArr.length() > 0) {
                profiles.clear()
                for (i in 0 until pArr.length()) {
                    val o = pArr.getJSONObject(i)
                    val fObj = o.getJSONObject("fingerprint")
                    val preset = DevicePresetId.fromKey(fObj.optString("presetId"))
                    profiles.add(
                        IsolatedProfileRecord(
                            id = o.getString("id"),
                            name = o.getString("name"),
                            clientWorkspace = o.optString("clientWorkspace", "Personal Workspace"),
                            partitionName = o.optString("partitionName", "persist:profile-default"),
                            deviceMode = TabDeviceMode.fromKey(o.optString("deviceMode")),
                            proxyNote = o.optString("proxyNote", ""),
                            notes = o.optString("notes", ""),
                            storageFootprintKb = o.optInt("storageFootprintKb", 0),
                            accessRevoked = o.optBoolean("accessRevoked", false),
                            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                            updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
                            fingerprint = FingerprintProfileSnapshot(
                                deviceId = fObj.getString("deviceId"),
                                presetId = preset,
                                webglVendor = fObj.optString("webglVendor"),
                                webglRenderer = fObj.optString("webglRenderer"),
                                webglHash = fObj.getString("webglHash"),
                                canvasSeed = fObj.optString("canvasSeed"),
                                canvasHash = fObj.optString("canvasHash"),
                                timezone = fObj.optString("timezone", "America/New_York"),
                                locale = fObj.optString("locale", "en-US"),
                                screenWidth = fObj.optInt("screenWidth", 412),
                                screenHeight = fObj.optInt("screenHeight", 915),
                                deviceScaleFactor = fObj.optDouble("deviceScaleFactor", 2.0),
                                maxTouchPoints = fObj.optInt("maxTouchPoints", 5),
                                hardwareConcurrency = fObj.optInt("hardwareConcurrency", 8),
                                deviceMemoryGb = fObj.optInt("deviceMemoryGb", 8),
                                sensorProfile = fObj.optString("sensorProfile", "Calibrated"),
                                userAgent = fObj.optString("userAgent", DevicePresetCatalog.specForPreset(preset).userAgent),
                                navigatorPlatform = fObj.optString("navigatorPlatform", "Linux armv8l"),
                                vendor = fObj.optString("vendor", "Google Inc."),
                                stabilityStatus = fObj.optString("stabilityStatus", "locked"),
                                lastVerifiedAt = fObj.optLong("lastVerifiedAt", System.currentTimeMillis())
                            )
                        )
                    )
                }
            }

            val mArr = root.optJSONArray("members")
            if (mArr != null && mArr.length() > 0) {
                members.clear()
                for (i in 0 until mArr.length()) {
                    val o = mArr.getJSONObject(i)
                    members.add(
                        WorkspaceMemberRecord(
                            id = o.getString("id"),
                            displayName = o.getString("displayName"),
                            email = o.getString("email"),
                            role = WorkspaceRole.fromKey(o.optString("role")),
                            clientWorkspace = o.optString("clientWorkspace", "Personal Workspace"),
                            isRevoked = o.optBoolean("isRevoked", false),
                            revokedReason = o.optString("revokedReason", ""),
                            updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
                        )
                    )
                }
            }

            val sArr = root.optJSONArray("stores")
            if (sArr != null) {
                stores.clear()
                for (i in 0 until sArr.length()) {
                    val o = sArr.getJSONObject(i)
                    stores.add(
                        MultiStoreRecord(
                            id = o.getString("id"),
                            storeName = o.getString("storeName"),
                            marketplace = StoreMarketplace.fromKey(o.optString("marketplace")),
                            storeUrl = o.getString("storeUrl"),
                            clientWorkspace = o.optString("clientWorkspace", "Personal Workspace"),
                            profileId = o.optString("profileId", "default"),
                            status = StoreStatus.fromKey(o.optString("status")),
                            notes = o.optString("notes", ""),
                            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                            updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
                        )
                    )
                }
            }

            val aArr = root.optJSONArray("auditLogs")
            if (aArr != null) {
                auditLogs.clear()
                for (i in 0 until aArr.length()) {
                    val o = aArr.getJSONObject(i)
                    auditLogs.add(
                        WorkspaceAuditEntry(
                            id = o.getString("id"),
                            action = WorkspaceAuditAction.fromKey(o.optString("action")),
                            actor = o.optString("actor", "Workspace Owner"),
                            clientWorkspace = o.optString("clientWorkspace", "Personal Workspace"),
                            targetId = o.optString("targetId", ""),
                            targetLabel = o.optString("targetLabel", ""),
                            detail = o.optString("detail", ""),
                            timestamp = o.optLong("timestamp", System.currentTimeMillis())
                        )
                    )
                }
            }
            ensureSeedDefaults()
        }
    }

    private fun recordAudit(
        action: WorkspaceAuditAction,
        actor: String,
        clientWorkspace: String,
        targetId: String,
        targetLabel: String,
        detail: String
    ) {
        auditLogs.add(
            0,
            WorkspaceAuditEntry(
                id = "aud-${UUID.randomUUID().toString().take(10)}",
                action = action,
                actor = actor,
                clientWorkspace = clientWorkspace,
                targetId = targetId,
                targetLabel = targetLabel,
                detail = detail,
                timestamp = System.currentTimeMillis()
            )
        )
        if (auditLogs.size > 300) {
            auditLogs.removeAt(auditLogs.lastIndex)
        }
    }
}

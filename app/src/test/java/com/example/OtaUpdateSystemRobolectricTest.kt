package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ota.IntegrityCheckResult
import com.example.ota.OtaAppEntry
import com.example.ota.OtaConfig
import com.example.ota.OtaInstallKind
import com.example.ota.OtaManifestParser
import com.example.ota.OtaSecurityAndPlanner
import com.example.ota.OtaStore
import com.example.ota.PlanDecision
import com.example.ota.QueuedOtaItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OtaUpdateSystemRobolectricTest {

    private val dashBeatSha = "2b40239bf3190cd4a33ddc43fcf16096def6ddfeb6da7e61845ec005a015d125"
    private val validDummySha = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"

    @Test
    fun adminPinAndDashBeatBaseline_matchSpecification() {
        assertEquals("2048", OtaConfig.ADMIN_PIN)
        assertEquals("com.aistudio.dashbeat.krmvpx", OtaConfig.DASHBEAT_BASELINE.packageName)
        assertEquals("6.1.0", OtaConfig.DASHBEAT_BASELINE.versionName)
        assertEquals(10L, OtaConfig.DASHBEAT_BASELINE.versionCode)
        assertEquals(26, OtaConfig.DASHBEAT_BASELINE.minSdk)
        assertEquals(33, OtaConfig.DASHBEAT_BASELINE.targetSdk)
        assertEquals(23_340_010L, OtaConfig.DASHBEAT_BASELINE.apkSizeBytes)
        assertEquals(dashBeatSha, OtaConfig.DASHBEAT_BASELINE.sha256)
    }

    @Test
    fun manifestParser_parsesObjectAndRejectsUnsafeEntries() {
        val json = """
            {
              "schemaVersion": 1,
              "generatedAt": "2026-12-29T05:00:00Z",
              "apps": [
                {
                  "packageName": "com.aistudio.dashbeat.krmvpx",
                  "displayName": "DashBeat",
                  "versionName": "6.1.0",
                  "versionCode": 10,
                  "minSdk": 26,
                  "targetSdk": 33,
                  "required": true,
                  "apkFileName": "6.1.0 DashBeat.apk",
                  "downloadUrl": "https://github.com/user/repo/releases/download/v6.1.0/6.1.0%20DashBeat.apk",
                  "apkSizeBytes": 23340010,
                  "sha256": "$dashBeatSha"
                },
                {
                  "packageName": "com.aistudio.insecure",
                  "displayName": "BadHttp",
                  "versionName": "1.0.0",
                  "versionCode": 1,
                  "downloadUrl": "http://example.com/app.apk",
                  "sha256": "$validDummySha"
                },
                {
                  "packageName": "../evil.pkg",
                  "displayName": "Traversal",
                  "versionName": "1.0.0",
                  "versionCode": 1,
                  "downloadUrl": "https://github.com/user/repo/app.apk",
                  "sha256": "$validDummySha"
                },
                {
                  "packageName": "com.aistudio.badsha",
                  "displayName": "BadSha",
                  "versionName": "1.0.0",
                  "versionCode": 1,
                  "downloadUrl": "https://github.com/user/repo/app.apk",
                  "sha256": "not-a-sha"
                },
                {
                  "packageName": "com.aistudio.autovault",
                  "name": "AutoVault",
                  "versionName": "1.0.0",
                  "longVersionCode": 3,
                  "url": "https://github.com/user/repo/releases/download/v1.0.0/autovault.apk",
                  "sizeBytes": 12000000,
                  "sha256": "$validDummySha",
                  "required": false
                }
              ]
            }
        """.trimIndent()

        val result = OtaManifestParser.parse(json)
        assertTrue(result.isSuccess)
        val apps = result.getOrThrow().apps
        assertEquals(2, apps.size)
        assertEquals("com.aistudio.dashbeat.krmvpx", apps[0].packageName)
        assertEquals(10L, apps[0].versionCode)
        assertEquals("com.aistudio.autovault", apps[1].packageName)
        assertEquals(3L, apps[1].versionCode)
        assertFalse(apps[1].required)
    }

    @Test
    fun versionComparison_usesStrictNumericVersionCodeNotString() {
        val entryLowerCodeHigherName = OtaAppEntry(
            packageName = "com.aistudio.dashbeat.krmvpx",
            displayName = "DashBeat",
            versionName = "10.0.0",
            versionCode = 9L,
            apkFileName = "10.0.0 DashBeat.apk",
            downloadUrl = "https://github.com/user/repo/db.apk",
            sha256 = dashBeatSha
        )
        assertEquals(
            PlanDecision.SKIP_UP_TO_DATE,
            OtaSecurityAndPlanner.evaluateEntry(
                entry = entryLowerCodeHigherName,
                isInstalled = true,
                installedVersionCode = 10L,
                deviceSdkInt = 29,
                failureCount = 0,
                isUserSkipped = false
            )
        )

        val entryHigherCodeLowerName = entryLowerCodeHigherName.copy(
            versionName = "2.0.0",
            versionCode = 11L
        )
        assertEquals(
            PlanDecision.QUEUE_UPDATE,
            OtaSecurityAndPlanner.evaluateEntry(
                entry = entryHigherCodeLowerName,
                isInstalled = true,
                installedVersionCode = 10L,
                deviceSdkInt = 29,
                failureCount = 0,
                isUserSkipped = false
            )
        )
    }

    @Test
    fun planner_handlesMissingRequiredOptionalMinSdkAndTwoFailureThrottle() {
        val requiredApp = OtaAppEntry(
            packageName = "com.aistudio.dashbeat.krmvpx",
            displayName = "DashBeat",
            versionName = "6.1.0",
            versionCode = 10L,
            minSdk = 26,
            required = true,
            apkFileName = "6.1.0 DashBeat.apk",
            downloadUrl = "https://github.com/user/repo/db.apk",
            sha256 = dashBeatSha
        )
        val optionalApp = requiredApp.copy(packageName = "com.aistudio.optional", required = false)
        val api31App = requiredApp.copy(packageName = "com.aistudio.modern", minSdk = 31)

        // Missing required -> install
        assertEquals(
            PlanDecision.QUEUE_FRESH_INSTALL,
            OtaSecurityAndPlanner.evaluateEntry(requiredApp, false, null, 29, 0, false)
        )
        // Missing optional -> skip
        assertEquals(
            PlanDecision.SKIP_NOT_REQUIRED_MISSING,
            OtaSecurityAndPlanner.evaluateEntry(optionalApp, false, null, 29, 0, false)
        )
        // Android 10 (API 29) skips API 31 app
        assertEquals(
            PlanDecision.SKIP_LOW_SDK,
            OtaSecurityAndPlanner.evaluateEntry(api31App, false, null, 29, 0, false)
        )
        // 1 failure still retries; 2 failures throttles unless forceInclude=true
        assertEquals(
            PlanDecision.QUEUE_UPDATE,
            OtaSecurityAndPlanner.evaluateEntry(requiredApp, true, 9L, 29, 1, false)
        )
        assertEquals(
            PlanDecision.SKIP_FAILURE_THROTTLED,
            OtaSecurityAndPlanner.evaluateEntry(requiredApp, true, 9L, 29, 2, false)
        )
        assertEquals(
            PlanDecision.QUEUE_UPDATE,
            OtaSecurityAndPlanner.evaluateEntry(requiredApp, true, 9L, 29, 2, false, forceInclude = true)
        )
    }

    @Test
    fun queueOrdering_alwaysPlacesAeroDashStrictlyLast() {
        val selfPkg = "com.aistudio.aerodash.launcher"
        val aero = QueuedOtaItem(
            OtaAppEntry(selfPkg, "AeroDash", "1.2.0", 3L, apkFileName = "a.apk", downloadUrl = "https://example.com/a.apk", sha256 = validDummySha),
            OtaInstallKind.UPDATE
        )
        val dashBeat = QueuedOtaItem(OtaConfig.DASHBEAT_BASELINE.copy(downloadUrl = "https://example.com/d.apk"), OtaInstallKind.UPDATE)
        val autoVault = QueuedOtaItem(
            OtaAppEntry("com.aistudio.autovault", "AutoVault", "1.0.0", 1L, apkFileName = "v.apk", downloadUrl = "https://example.com/v.apk", sha256 = validDummySha),
            OtaInstallKind.FRESH_INSTALL
        )

        val ordered = OtaSecurityAndPlanner.orderQueueSelfLast(listOf(aero, dashBeat, autoVault), selfPkg)
        assertEquals(listOf("com.aistudio.dashbeat.krmvpx", "com.aistudio.autovault", selfPkg), ordered.map { it.entry.packageName })
    }

    @Test
    fun storageCheck_requiresApkPlus250MbMargin() {
        val apkSize = 23_340_010L
        val exactRequired = apkSize + OtaConfig.STORAGE_SAFETY_MARGIN_BYTES
        assertTrue(OtaSecurityAndPlanner.hasEnoughStorage(exactRequired, apkSize))
        assertFalse(OtaSecurityAndPlanner.hasEnoughStorage(exactRequired - 1L, apkSize))
    }

    @Test
    fun sha256Verification_acceptsValidAndRejectsCorruptOrWrongSize() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempFile = File.createTempFile("ota_test_", ".apk", context.cacheDir)
        try {
            val payload = "AeroDash verified OTA test payload".toByteArray(Charsets.UTF_8)
            tempFile.writeBytes(payload)
            val expectedHex = MessageDigest.getInstance("SHA-256")
                .digest(payload)
                .joinToString("") { "%02x".format(it) }

            assertEquals(
                IntegrityCheckResult.Valid,
                OtaSecurityAndPlanner.verifyApkIntegrity(tempFile, expectedHex, payload.size.toLong())
            )
            assertTrue(
                OtaSecurityAndPlanner.verifyApkIntegrity(tempFile, validDummySha, payload.size.toLong())
                    is IntegrityCheckResult.Invalid
            )
            assertTrue(
                OtaSecurityAndPlanner.verifyApkIntegrity(tempFile, expectedHex, payload.size.toLong() + 10L)
                    is IntegrityCheckResult.Invalid
            )
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun urlHardening_blocksHttpLoopbackAndPrivateHosts() {
        assertTrue(OtaSecurityAndPlanner.validateHttpsUrl("https://github.com/user/repo/releases/download/tag/updates.json"))
        assertFalse(OtaSecurityAndPlanner.validateHttpsUrl("http://github.com/user/repo/updates.json"))
        assertFalse(OtaSecurityAndPlanner.validateHttpsUrl("https://localhost/updates.json"))
        assertFalse(OtaSecurityAndPlanner.validateHttpsUrl("https://127.0.0.1/updates.json"))
        assertFalse(OtaSecurityAndPlanner.validateHttpsUrl("https://192.168.1.10/updates.json"))
        assertFalse(OtaSecurityAndPlanner.validateHttpsUrl("https://10.0.0.5/updates.json"))
    }

    @Test
    fun otaStore_persistsQueueAndCapsDiagnosticLogAt40Entries() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = OtaStore(context)
        store.clearLogs()
        store.clearRemainingQueue()
        store.clearAllFailureCounts()

        val item = QueuedOtaItem(
            entry = OtaConfig.DASHBEAT_BASELINE.copy(
                downloadUrl = "https://github.com/user/repo/releases/download/v6.1.0/dashbeat.apk"
            ),
            installKind = OtaInstallKind.UPDATE,
            installedVersionCode = 9L,
            isDownloaded = true
        )
        store.saveRemainingQueue(listOf(item))
        val loaded = store.loadRemainingQueue()
        assertEquals(1, loaded.size)
        assertEquals("com.aistudio.dashbeat.krmvpx", loaded[0].entry.packageName)
        assertTrue(loaded[0].isDownloaded)

        assertEquals(1, store.incrementFailureCount(item.entry.versionKey))
        assertEquals(2, store.incrementFailureCount(item.entry.versionKey))
        store.resetFailureCount(item.entry.versionKey)
        assertEquals(0, store.getFailureCount(item.entry.versionKey))

        repeat(48) { i ->
            store.appendLog("TEST_EVENT", "Entry #$i")
        }
        val logs = store.getDiagnosticLogs()
        assertEquals(OtaConfig.MAX_DIAGNOSTIC_LOGS, logs.size)
        assertEquals("Entry #47", logs.first().message)
    }
}

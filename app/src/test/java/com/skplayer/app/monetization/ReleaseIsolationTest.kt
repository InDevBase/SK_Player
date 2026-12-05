package com.skplayer.app.monetization

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Proves the isolation rules from `ARCHITECTURE.md` §8 against the real source tree, not against
 * intent: the release build type must contain no demo inventory, no ad/billing SDK reference and no
 * fake provider, and the debug-only files must actually live in the debug source set.
 *
 * This is a source-level gate. The binary-level gate is the APK dex check recorded in
 * `MONETIZATION_TEST_REPORT.md` (0 ad/billing/UMP classes in the release APK).
 */
class ReleaseIsolationTest {

    private val moduleDir = File(".").absoluteFile
    private val mainSrc = File(moduleDir, "src/main/java")
    private val releaseSrc = File(moduleDir, "src/release/java")
    private val debugSrc = File(moduleDir, "src/debug/java")

    private fun kotlinFiles(root: File): List<File> =
        root.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

    private fun text(files: List<File>): String = files.joinToString("\n") { it.readText() }

    @Test
    fun `the source tree is where the test expects it`() {
        assertTrue("main source set missing at $mainSrc", mainSrc.isDirectory)
        assertTrue("release source set missing at $releaseSrc", releaseSrc.isDirectory)
        assertTrue("debug source set missing at $debugSrc", debugSrc.isDirectory)
    }

    @Test
    fun `no demo inventory in main or release sources`() {
        // The publisher prefix itself is allowed in main: it is the detector that recognises demo
        // inventory. What must never appear is a demo ad unit or demo app id to request with.
        val forbidden = listOf(
            "ca-app-pub-3940256099942544/9214589741",
            "ca-app-pub-3940256099942544~3347511713",
        )
        for (root in listOf(mainSrc, releaseSrc)) {
            val files = kotlinFiles(root)
            for (token in forbidden) {
                val hits = files.filter { it.readText().contains(token) }
                assertTrue("demo inventory $token in $root: $hits", hits.isEmpty())
            }
        }
    }

    @Test
    fun `no advertising or billing sdk reference in main sources`() {
        val forbidden = listOf(
            "com.google.android.gms.ads",
            "com.google.android.ump",
            "com.android.billingclient",
            "FakeBillingGateway",
            "PlayBillingGateway",
            "consumeAsync",
            "InterstitialAd",
            "RewardedAd",
            "AppOpenAd",
        )
        val files = kotlinFiles(mainSrc)
        for (token in forbidden) {
            val hits = files.filter { it.readText().contains(token) }
            assertTrue("$token referenced from src/main: $hits", hits.isEmpty())
        }
    }

    @Test
    fun `the fake provider and the ad sdk live only in the debug source set`() {
        assertTrue(File(debugSrc, "com/skplayer/app/monetization/BillingGateways.kt").isFile)
        assertTrue(File(debugSrc, "com/skplayer/app/monetization/DebugMonetization.kt").isFile)
        assertFalse(
            File(mainSrc, "com/skplayer/app/monetization/BillingGateways.kt").exists()
        )
        assertFalse(
            File(mainSrc, "com/skplayer/app/monetization/DebugMonetization.kt").exists()
        )
    }

    @Test
    fun `the release build config keeps ads off and ids empty`() {
        val gradle = File(moduleDir, "build.gradle.kts").readText()
        val releaseBlock = gradle.substringAfter("release {").substringBefore("compileOptions")
        assertTrue("ads not OFF in release", releaseBlock.contains("ADS_MODE\", \"\\\"OFF\\\""))
        assertTrue("billing not DISABLED", releaseBlock.contains("BILLING_MODE\", \"\\\"DISABLED\\\""))
        assertTrue("app id not empty", releaseBlock.contains("ADMOB_APP_ID\", \"\\\"\\\""))
        assertFalse("demo id in release block", releaseBlock.contains("ca-app-pub"))
    }

    @Test
    fun `monetization sdks are debug only dependencies`() {
        val gradle = File(moduleDir, "build.gradle.kts").readText()
        val adsLine = gradle.lines().first { it.contains("play-services-ads") }
        val billingLine = gradle.lines().first { it.contains("billingclient") }
        val umpLine = gradle.lines().first { it.contains("user-messaging-platform") }
        for (line in listOf(adsLine, billingLine, umpLine)) {
            assertTrue("not debug-only: $line", line.trimStart().startsWith("debugImplementation"))
        }
    }

    @Test
    fun `the database of forbidden surfaces is not accidentally declared`() {
        val manifest = File(moduleDir, "src/debug/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("com.google.android.gms.ads.APPLICATION_ID"))
        val mainManifest = File(moduleDir, "src/main/AndroidManifest.xml").readText()
        assertFalse(mainManifest.contains("com.google.android.gms.ads.APPLICATION_ID"))
        assertFalse(mainManifest.contains(AdsModeResolver.DEMO_PUBLISHER_PREFIX))
    }
}

package com.patronhubdevs.keyboard

import com.patronhubdevs.keyboard.release.InstalledIdentity
import com.patronhubdevs.keyboard.release.IntegrityStatus
import com.patronhubdevs.keyboard.release.ReleaseIntegrity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ReleaseIntegrityTest {
    private val apk = "a".repeat(64)
    private val cert = "b".repeat(64)
    private val manifest = """
        {
          "schemaVersion": 1,
          "publisher": "PatronHubDevs IT Services",
          "applicationName": "KeyBoard",
          "packageId": "com.patronhubdevs.keyboard",
          "versionName": "1.4.1",
          "versionCode": 7,
          "apkFileName": "app-release.apk",
          "apkSizeBytes": 123456,
          "apkSha256": "$apk",
          "signingCertSha256": "$cert",
          "buildTimestampUtc": "2026-11-26T06:00:00Z",
          "releaseChannel": "stable"
        }
    """.trimIndent()

    private fun installed(
        hash: String? = apk, signers: List<String> = listOf(cert), version: String = "1.4.1", code: Int = 7,
        pkg: String = "com.patronhubdevs.keyboard", split: Boolean = false,
    ) = InstalledIdentity(pkg, version, code, hash, signers, debuggable = false, splitInstall = split)

    private fun status(i: InstalledIdentity) = ReleaseIntegrity.compare(ReleaseIntegrity.parseManifest(manifest)!!, i)

    @Test fun parsesPythonToolManifest() {
        val m = ReleaseIntegrity.parseManifest(manifest)!!
        assertEquals("com.patronhubdevs.keyboard", m.packageId)
        assertEquals(7, m.versionCode)
        assertEquals(apk, m.apkSha256)
        assertEquals("stable", m.releaseChannel)
    }

    @Test fun rejectsBadManifests() {
        assertNull(ReleaseIntegrity.parseManifest("not json"))
        assertNull(ReleaseIntegrity.parseManifest(manifest.replace(apk, "xyz")))
        assertNull(ReleaseIntegrity.parseManifest(manifest.replace("\"versionCode\": 7,", "")))
        // A duplicated key could hide a second value; refuse it.
        assertNull(ReleaseIntegrity.parseManifest(manifest.replace("\"releaseChannel\"", "\"versionName\": \"9.9\",\n\"releaseChannel\"")))
        assertNull(ReleaseIntegrity.parseManifest(manifest + " ".repeat(ReleaseIntegrity.MAX_MANIFEST_BYTES)))
        assertNotNull(ReleaseIntegrity.parseManifest(manifest.replace(apk, apk.uppercase())))  // case is normalised
    }

    @Test fun matchesWhenEverythingAgrees() = assertEquals(IntegrityStatus.MATCHES_MANIFEST, status(installed()))

    @Test fun detectsHashMismatch() = assertEquals(IntegrityStatus.HASH_MISMATCH, status(installed(hash = "c".repeat(64))))

    @Test fun detectsOtherSigner() {
        assertEquals(IntegrityStatus.SIGNATURE_MISMATCH, status(installed(signers = listOf("d".repeat(64)))))
        // Extra signers beyond the expected one are not accepted.
        assertEquals(IntegrityStatus.SIGNATURE_MISMATCH, status(installed(signers = listOf(cert, "d".repeat(64)))))
        assertEquals(IntegrityStatus.SIGNATURE_MISMATCH, status(installed(signers = emptyList())))
    }

    @Test fun detectsWrongRelease() {
        assertEquals(IntegrityStatus.WRONG_RELEASE, status(installed(version = "1.4.0")))
        assertEquals(IntegrityStatus.WRONG_RELEASE, status(installed(code = 6)))
        assertEquals(IntegrityStatus.WRONG_RELEASE, status(installed(pkg = "com.example.other")))
    }

    @Test fun splitAndUnreadableAreNotReportedAsMatches() {
        assertEquals(IntegrityStatus.SPLIT_INSTALL, status(installed(split = true)))
        assertEquals(IntegrityStatus.APK_UNREADABLE, status(installed(hash = null)))
    }

    @Test fun formatting() {
        assertEquals("aaaaaaaa aaaaaaaa", ReleaseIntegrity.group("a".repeat(16)))
        assertEquals(cert, ReleaseIntegrity.normalizeSha256(" " + cert.uppercase().chunked(2).joinToString(":") + " "))
        assertNull(ReleaseIntegrity.normalizeSha256("abc"))
    }
}

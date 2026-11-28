package com.patronhubdevs.keyboard.release

/**
 * PatronHubDevs Release Integrity: pure logic (no Android types), so it is unit-tested on the JVM.
 *
 * An APK cannot vouch for itself: any checksum shown inside it was produced by that same file.
 * What the app can do honestly is (1) compute the SHA-256 of the APK file Android installed and
 * of the certificate that signed it, and (2) compare those with a release manifest that the user
 * obtained from a separate, trusted source (tools/release/apk_integrity.py writes it).
 */
data class ReleaseManifest(
    val publisher: String,
    val applicationName: String,
    val packageId: String,
    val versionName: String,
    val versionCode: Int,
    val apkFileName: String,
    val apkSha256: String,
    val signingCertSha256: String,
    val buildTimestampUtc: String,
    val releaseChannel: String,
)

/** What this installation is, as read from the device. */
data class InstalledIdentity(
    val packageId: String,
    val versionName: String,
    val versionCode: Int,
    /** SHA-256 of the installed base APK, or null when it could not be read. */
    val apkSha256: String?,
    /** SHA-256 of each signing certificate (current signers). */
    val signerSha256: List<String>,
    val debuggable: Boolean,
    /** True when the app was installed as split APKs: the base APK alone is not the released file. */
    val splitInstall: Boolean,
)

enum class IntegrityStatus(val label: String) {
    NOT_CHECKED("Not checked: import the official release manifest to compare"),
    MATCHES_MANIFEST("MATCHES MANIFEST: APK hash and signing certificate"),
    HASH_MISMATCH("HASH MISMATCH: this APK differs from the manifest"),
    SIGNATURE_MISMATCH("SIGNATURE MISMATCH: signed by a different certificate"),
    WRONG_RELEASE("MANIFEST IS FOR A DIFFERENT APP OR VERSION"),
    MANIFEST_INVALID("MANIFEST UNREADABLE OR INVALID"),
    SPLIT_INSTALL("CANNOT COMPARE: installed as split APKs"),
    APK_UNREADABLE("CANNOT READ THE INSTALLED APK"),
}

object ReleaseIntegrity {
    const val MAX_MANIFEST_BYTES = 64 * 1024
    private val HEX64 = Regex("^[0-9a-f]{64}$")

    /** Lower-case hex without separators, or null when [text] is not a SHA-256. */
    fun normalizeSha256(text: String): String? =
        text.trim().replace(":", "").replace(" ", "").lowercase().takeIf { HEX64.matches(it) }

    /** Eight-character groups for reading: "0a1b2c3d 4e5f6071 ...". Copy the ungrouped value. */
    fun group(hex: String): String = hex.chunked(8).joinToString(" ")

    private fun stringField(text: String, key: String): String? {
        val hits = Regex("\"" + Regex.escape(key) + "\"\\s*:\\s*\"([^\"\\\\]*)\"").findAll(text).toList()
        return if (hits.size == 1) hits[0].groupValues[1] else null  // missing, duplicated or escaped: reject
    }

    private fun intField(text: String, key: String): Int? {
        val hits = Regex("\"" + Regex.escape(key) + "\"\\s*:\\s*(\\d{1,9})\\b").findAll(text).toList()
        return if (hits.size == 1) hits[0].groupValues[1].toIntOrNull() else null
    }

    /**
     * Reads the flat manifest written by tools/release/apk_integrity.py. Strict: every required
     * field must be present exactly once and both checksums must be 64 hex characters.
     */
    fun parseManifest(text: String): ReleaseManifest? {
        if (text.length > MAX_MANIFEST_BYTES) return null
        val apkHash = normalizeSha256(stringField(text, "apkSha256") ?: return null) ?: return null
        val certHash = normalizeSha256(stringField(text, "signingCertSha256") ?: return null) ?: return null
        return ReleaseManifest(
            publisher = stringField(text, "publisher") ?: return null,
            applicationName = stringField(text, "applicationName") ?: return null,
            packageId = stringField(text, "packageId") ?: return null,
            versionName = stringField(text, "versionName") ?: return null,
            versionCode = intField(text, "versionCode") ?: return null,
            apkFileName = stringField(text, "apkFileName") ?: return null,
            apkSha256 = apkHash,
            signingCertSha256 = certHash,
            buildTimestampUtc = stringField(text, "buildTimestampUtc") ?: return null,
            releaseChannel = stringField(text, "releaseChannel") ?: return null,
        )
    }

    /** Compares this installation with a manifest. Order: split, wrong release, signer, hash. */
    fun compare(manifest: ReleaseManifest, installed: InstalledIdentity): IntegrityStatus = when {
        installed.splitInstall -> IntegrityStatus.SPLIT_INSTALL
        manifest.packageId != installed.packageId || manifest.versionName != installed.versionName ||
            manifest.versionCode != installed.versionCode -> IntegrityStatus.WRONG_RELEASE
        installed.signerSha256 != listOf(manifest.signingCertSha256) -> IntegrityStatus.SIGNATURE_MISMATCH
        installed.apkSha256 == null -> IntegrityStatus.APK_UNREADABLE
        installed.apkSha256 != manifest.apkSha256 -> IntegrityStatus.HASH_MISMATCH
        else -> IntegrityStatus.MATCHES_MANIFEST
    }

    const val INSTRUCTIONS =
        "1. Get the official release manifest from the PatronHubDevs release page (not from the place you got the APK).\n" +
        "2. Tap \"Import release manifest\" and choose it. The app compares this installed APK's SHA-256 and signing certificate with it.\n" +
        "3. To check an APK file before installing, use tools/release/apk_integrity.py verify --apk <file> --manifest <manifest> on a computer.\n" +
        "A match means this is the released file. The values shown here are computed on your device; they prove nothing on their own " +
        "unless you compare them with a manifest you trust."
}

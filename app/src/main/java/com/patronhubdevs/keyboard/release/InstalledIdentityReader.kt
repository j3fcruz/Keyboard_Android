package com.patronhubdevs.keyboard.release

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/** Reads what Android actually installed: the base APK file and the certificates that signed it. */
object InstalledIdentityReader {
    private fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }

    private fun sha256(bytes: ByteArray): String = hex(MessageDigest.getInstance("SHA-256").digest(bytes))

    private fun sha256(file: File): String? = try {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                md.update(buffer, 0, n)
            }
        }
        hex(md.digest())
    } catch (e: java.io.IOException) {
        null
    } catch (e: SecurityException) {
        null
    }

    @SuppressLint("PackageManagerGetSignatures")
    @Suppress("DEPRECATION")
    suspend fun read(context: Context): InstalledIdentity = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES
        else PackageManager.GET_SIGNATURES
        val info = pm.getPackageInfo(context.packageName, flags)
        val signatures: List<Signature> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners?.toList().orEmpty()
        } else {
            info.signatures?.toList().orEmpty()
        }
        val app = info.applicationInfo
        InstalledIdentity(
            packageId = context.packageName,
            versionName = info.versionName.orEmpty(),
            versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode.toInt() else info.versionCode,
            apkSha256 = app?.sourceDir?.let { sha256(File(it)) },
            signerSha256 = signatures.map { sha256(it.toByteArray()) },
            debuggable = app != null && (app.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0,
            splitInstall = !app?.splitSourceDirs.isNullOrEmpty(),
        )
    }

    /** Reads a manifest the user picked; null if unreadable or larger than the cap. */
    suspend fun readManifestText(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8 * 1024)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                    if (out.size() > ReleaseIntegrity.MAX_MANIFEST_BYTES) return@use null
                }
                String(out.toByteArray(), Charsets.UTF_8)
            }
        } catch (e: java.io.IOException) {
            null
        } catch (e: SecurityException) {
            null
        }
    }
}

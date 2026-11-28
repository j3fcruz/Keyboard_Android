package com.patronhubdevs.keyboard.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.patronhubdevs.keyboard.BuildConfig
import com.patronhubdevs.keyboard.release.InstalledIdentity
import com.patronhubdevs.keyboard.release.InstalledIdentityReader
import com.patronhubdevs.keyboard.release.IntegrityStatus
import com.patronhubdevs.keyboard.release.ReleaseIntegrity
import com.patronhubdevs.keyboard.release.ReleaseManifest
import kotlinx.coroutines.launch

private fun copy(context: Context, label: String, value: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, value))
    Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
}

@Composable
private fun HashRow(label: String, values: List<String>) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (values.isEmpty()) Text("Unavailable", style = MaterialTheme.typography.bodyMedium)
        for (v in values) Text(ReleaseIntegrity.group(v), style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace)
    }
}

/**
 * About › PatronHubDevs Release Integrity. Every value is computed on the device from the installed
 * APK, or read from a manifest the user imported. Nothing here is a self-certification: the status
 * stays "Not checked" until the user supplies a manifest from a trusted source.
 */
@Composable
fun ReleaseIntegritySection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var installed by remember { mutableStateOf<InstalledIdentity?>(null) }
    var manifest by remember { mutableStateOf<ReleaseManifest?>(null) }
    var manifestInvalid by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { installed = InstalledIdentityReader.read(context) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val parsed = InstalledIdentityReader.readManifestText(context, uri)?.let { ReleaseIntegrity.parseManifest(it) }
            manifest = parsed
            manifestInvalid = parsed == null
        }
    }

    val id = installed
    val status = when {
        manifestInvalid -> IntegrityStatus.MANIFEST_INVALID
        manifest == null -> IntegrityStatus.NOT_CHECKED
        id == null -> IntegrityStatus.NOT_CHECKED
        else -> ReleaseIntegrity.compare(manifest!!, id)
    }

    SectionHeader("PatronHubDevs Release Integrity")
    InfoRow("Publisher", "PatronHubDevs IT Services")
    InfoRow("Application", "KeyBoard")
    InfoRow("Version", BuildConfig.VERSION_NAME)
    InfoRow("Build number", BuildConfig.VERSION_CODE.toString())
    InfoRow("Release date", manifest?.buildTimestampUtc ?: "Shown after you import the release manifest")
    HashRow("APK SHA-256 (this installed file, computed on this device)", listOfNotNull(id?.apkSha256))
    HashRow("Signing certificate SHA-256", id?.signerSha256.orEmpty())
    InfoRow("Release verification", if (id == null) "Calculating…" else status.label)
    if (id?.debuggable == true) InfoRow("Note", "Debug build: not an official release")
    if (id?.splitInstall == true) InfoRow("Note", "Installed as split APKs; only the base APK is hashed")

    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { id?.apkSha256?.let { copy(context, "APK SHA-256", it) } }, enabled = id?.apkSha256 != null) { Text("Copy SHA-256") }
        OutlinedButton(onClick = { id?.let { copy(context, "Signing fingerprint", it.signerSha256.joinToString("\n")) } }, enabled = id?.signerSha256?.isNotEmpty() == true) { Text("Copy fingerprint") }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { showInfo = true }) { Text("Release information") }
        OutlinedButton(onClick = { picker.launch(arrayOf("application/json", "text/plain", "*/*")) }) { Text("Import release manifest") }
    }

    if (showInfo) {
        AlertDialog(
            onDismissRequest = { showInfo = false },
            title = { Text("Release information") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    val m = manifest
                    Text(
                        "Installed: ${BuildConfig.APPLICATION_ID} ${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})\n" +
                            "APK SHA-256: ${id?.apkSha256 ?: "unavailable"}\n" +
                            "Signing certificate SHA-256: ${id?.signerSha256?.joinToString(", ").orEmpty().ifEmpty { "unavailable" }}\n\n" +
                            if (m == null) "No release manifest imported.\n\n"
                            else "Manifest: ${m.applicationName} ${m.versionName} (build ${m.versionCode}), channel ${m.releaseChannel}\n" +
                                "Built (UTC): ${m.buildTimestampUtc}\nFile: ${m.apkFileName}\n" +
                                "Manifest APK SHA-256: ${m.apkSha256}\nManifest certificate SHA-256: ${m.signingCertSha256}\n\n" +
                                "Result: ${status.label}\n\n",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                    )
                    Text("How to verify", style = MaterialTheme.typography.titleSmall)
                    Text(ReleaseIntegrity.INSTRUCTIONS, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = { showInfo = false }) { Text("Close") } },
        )
    }
}

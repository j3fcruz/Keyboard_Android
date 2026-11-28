package com.patronhubdevs.keyboard.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.patronhubdevs.keyboard.BuildConfig
import com.patronhubdevs.keyboard.KeyboardApp
import com.patronhubdevs.keyboard.language.LanguageEngineInfo
import com.patronhubdevs.keyboard.R
import java.util.Calendar

@Composable
fun AboutScreen(go: (Screen) -> Unit) {
    val context = LocalContext.current
    fun open(url: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            // No browser installed; nothing to do.
        }
    }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Image(painterResource(R.drawable.ic_logo), contentDescription = null, modifier = Modifier.size(72.dp))
            Text("KeyBoard", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 12.dp))
            Text("Version ${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})", style = MaterialTheme.typography.bodyMedium)
        }
        SectionHeader("App information")
        InfoRow("Application", "KeyBoard")
        InfoRow("Version", BuildConfig.VERSION_NAME)
        InfoRow("Build number", BuildConfig.VERSION_CODE.toString())
        InfoRow("Package ID", BuildConfig.APPLICATION_ID)
        InfoRow("Build type", BuildConfig.BUILD_TYPE)
        InfoRow("Android version", "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        InfoRow("Language engine", "PatronHubDevs Offline Language Engine ${LanguageEngineInfo.ENGINE_VERSION}")
        InfoRow("Dictionary data", LanguageEngineInfo.DATA_VERSION)
        val vocab = KeyboardApp.from(context.applicationContext as android.app.Application).vocabulary
        InfoRow(
            "Vocabulary",
            if (vocab.isLoaded) "English ${"%,d".format(vocab.english!!.lexicon.size)} · Filipino ${"%,d".format(vocab.filipino!!.lexicon.size)} words"
            else "Loading…",
        )
        SectionHeader("What's new in ${BuildConfig.VERSION_NAME}")
        for (line in ReleaseNotes.forVersion(BuildConfig.VERSION_NAME)) {
            Text("• $line", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 20.dp, vertical = 3.dp))
        }
        ReleaseIntegritySection()
        SectionHeader("Publisher")
        InfoRow("Publisher", "PatronHubDevs IT Services")
        NavRow("Official Website", "https://patronhubdevs.com") { open("https://patronhubdevs.com") }
        NavRow("Privacy Policy") { go(Screen.PRIVACY_POLICY) }
        NavRow("Open-source licenses") { go(Screen.LICENSES) }
        Text(
            "© ${Calendar.getInstance().get(Calendar.YEAR)} PatronHubDevs IT Services. All rights reserved.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(20.dp),
        )
    }
}

@Composable
fun LicensesScreen() {
    val items = listOf(
        "English vocabulary — SCOWL 2020.12.07" to
            "Spell Checker Oriented Word Lists by Kevin Atkinson and contributors (wordlist.aspell.net), American English " +
            "sizes 35/50/70, via the Debian wamerican packages. Copyright 2000-2018 Kevin Atkinson; permission to use, " +
            "copy, modify, distribute and sell granted provided the copyright and permission notices are kept. Includes " +
            "public-domain material (Moby Words II, UK English Wordlist with Frequency Classification) and other permissively " +
            "licensed sources listed in SCOWL's Copyright file.",
        "Filipino vocabulary — tl-wordlist 0.4" to
            "Tagalog word list by Kevin P. Scannell (An Crúbadán), Ramil Sagum and Jan Alonzo, via Debian myspell-tl " +
            "0.4-0-22. Licensed under the GNU General Public License version 2 or later. The derived asset dict/fil.phlex " +
            "is distributed under the same licence; its source (tl.dic, tl.aff) and build script ship with this project's " +
            "source in third_party/tl-wordlist and tools/language.",
        "Additional Filipino words — Pinoy Dictionary and PSGC" to
            "Headwords from the Pinoy Dictionary (tagalog.pinoydictionary.com) collected with the Apache-2.0 tgl-dictionary-parser " +
            "by andrianllmm; place names from the Philippine Standard Geographic Code data (MIT, pcofilada/psgc, derived from PSA " +
            "publications). Only single words are used. They are merged into dict/fil.phlex, which is therefore distributed " +
            "under the GPL as above; the word lists and merge script are in tools/language/extras.",
        "Word frequencies — FrequencyWords" to
            "English and Tagalog frequency lists by Hermit Dave (github.com/hermitdave/FrequencyWords), from OpenSubtitles " +
            "data. CC BY-SA 4.0. Used to rank words in dict/en.phlex and dict/fil.phlex.",
        "Next-word data — Universal Dependencies" to
            "UD English-EWT (Silveira et al., LDC English Web Treebank text) and UD Tagalog-TRG (Samson), " +
            "universaldependencies.org. CC BY-SA 4.0. Word-pair counts in dict/en.bigrams and dict/fil.bigrams.",
        "English filter list" to
            "dwyl/english-words (github.com/dwyl/english-words), public domain (Unlicense); used at build time only.",
        "AndroidX, Jetpack Compose, Material 3, DataStore" to "Copyright The Android Open Source Project. Apache License 2.0.",
        "Kotlin standard library and kotlinx.coroutines" to "Copyright JetBrains s.r.o. and contributors. Apache License 2.0.",
    )
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        for ((title, body) in items) {
            SectionHeader(title)
            Text(body, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 20.dp))
        }
        SectionHeader("Licence texts")
        Text(
            "Apache License 2.0: https://www.apache.org/licenses/LICENSE-2.0\nCC BY-SA 4.0: https://creativecommons.org/licenses/by-sa/4.0/\n" +
                "GNU GPL 2.0: https://www.gnu.org/licenses/old-licenses/gpl-2.0.html",
            style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 20.dp),
        )
    }
}

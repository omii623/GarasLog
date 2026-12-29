package io.github.omii623.garaslog.ui.about

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.ui.TestTags
import io.github.omii623.garaslog.ui.settings.Divider
import io.github.omii623.garaslog.ui.settings.LinkRow
import io.github.omii623.garaslog.ui.settings.SettingsCard
import io.github.omii623.garaslog.ui.settings.appVersion
import kotlinx.coroutines.launch

internal const val SOURCE_URL = "https://github.com/omii623/GarasLog"

/** Az app licencének SPDX-azonosítója. */
internal const val LICENSE_NAME = "GPL-3.0-or-later"

@Composable
fun AboutRoute(onBack: () -> Unit, onLicense: () -> Unit) {
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val linkFailed = stringResource(R.string.about_link_failed, SOURCE_URL)
    AboutScreen(
        version = appVersion(),
        onBack = onBack,
        onLicense = onLicense,
        onOpenSource = { if (!openLink(context, SOURCE_URL)) scope.launch { snackbar.showSnackbar(linkFailed) } },
        snackbar = snackbar,
    )
}

/** Névjegy: az app adatai, a licenc és a forráskód. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(
    version: String,
    onBack: () -> Unit,
    onLicense: () -> Unit,
    onOpenSource: () -> Unit,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
) {
    Scaffold(
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0),
                title = { Text(stringResource(R.string.about_title), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack, Modifier.testTag(TestTags.BACK)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
        ) {
            SettingsCard {
                AppSummary(version)
                Divider()
                LinkRow(
                    stringResource(R.string.about_license),
                    onLicense,
                    Modifier.testTag(TestTags.ABOUT_LICENSE),
                    hint = LICENSE_NAME,
                )
                Divider()
                LinkRow(
                    stringResource(R.string.about_source),
                    onOpenSource,
                    Modifier.testTag(TestTags.ABOUT_SOURCE),
                    hint = SOURCE_URL.removePrefix("https://"),
                    icon = Icons.AutoMirrored.Filled.OpenInNew,
                )
            }
        }
    }
}

@Composable
private fun AppSummary(version: String) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.about_version, version), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(R.string.about_copyright), style = MaterialTheme.typography.bodyMedium)
        Text(
            stringResource(R.string.about_free_software),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

package io.github.omii623.garaslog.ui.about

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.ui.TestTags

/** Az app licencének teljes szövege az appba csomagolt fájlból, internet nélkül is. Az eredeti (angol) szöveg, mert jogilag az a mérvadó. */
@Composable
fun LicenseTextRoute(onBack: () -> Unit) {
    val resources = LocalResources.current
    val paragraphs = remember {
        licenseParagraphs(resources.openRawResource(R.raw.license_gpl_3).bufferedReader().use { it.readText() })
    }
    LicenseTextScreen(paragraphs, onBack)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LicenseTextScreen(paragraphs: List<String>, onBack: () -> Unit) {
    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0),
                title = { Text(LICENSE_NAME, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack, Modifier.testTag(TestTags.BACK)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).testTag(TestTags.LICENSE_TEXT),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(paragraphs) { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

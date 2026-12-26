package io.github.omii623.garaslog.ui.reconcile

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.omii623.garaslog.R

/** „Rendben, a számla egyezik · Visszavonás”, vagy ha a visszavonás nem sikerült: „… · Újra”. */
@Composable
internal fun ReconcileMessage(viewModel: ReconcileUndoViewModel, snackbar: SnackbarHostState) {
    val current by viewModel.message.collectAsStateWithLifecycle()
    val message = current ?: return
    val count = message.checkIds.size
    val failed = message.failedAttempts > 0
    val text = when {
        failed -> stringResource(R.string.chk_undo_failed)
        count == 1 -> stringResource(R.string.chk_done)
        else -> pluralStringResource(R.plurals.chk_all_done, count, count)
    }
    val action = stringResource(if (failed) R.string.chk_undo_retry else R.string.chk_undo)
    LaunchedEffect(message) {
        val result = snackbar.showSnackbar(text, action, duration = SnackbarDuration.Long)
        if (result == SnackbarResult.ActionPerformed) viewModel.undo(message)
        viewModel.onMessageGone(message)
    }
}

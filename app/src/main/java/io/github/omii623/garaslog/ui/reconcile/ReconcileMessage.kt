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

/** „Rendben, a számla egyezik · Visszavonás”. */
@Composable
internal fun ReconcileMessage(viewModel: ReconcileUndoViewModel, snackbar: SnackbarHostState) {
    val finished by viewModel.finished.collectAsStateWithLifecycle()
    val ids = finished ?: return
    val text = if (ids.size == 1) stringResource(R.string.chk_done) else pluralStringResource(R.plurals.chk_all_done, ids.size, ids.size)
    val undo = stringResource(R.string.chk_undo)
    LaunchedEffect(ids) {
        val result = snackbar.showSnackbar(text, undo, duration = SnackbarDuration.Long)
        if (result == SnackbarResult.ActionPerformed) viewModel.undo(ids)
        viewModel.onMessageGone(ids)
    }
}

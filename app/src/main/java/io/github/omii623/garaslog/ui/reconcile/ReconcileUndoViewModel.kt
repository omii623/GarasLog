package io.github.omii623.garaslog.ui.reconcile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.omii623.garaslog.data.repository.ReconcileRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * A „Rendben, a számla egyezik · Visszavonás” üzenet állapota. Az Activityhez tartozik, mert az üzenet már azon az
 * oldalon jelenik meg, ahova az egyeztetés után visszajutunk (számla, számlák listája vagy főoldal).
 */
class ReconcileUndoViewModel(private val reconcileRepository: ReconcileRepository) : ViewModel() {

    private val _finished = MutableStateFlow<List<Long>?>(null)

    /** A most rögzített egyeztetések azonosítói; null: nincs üzenet. */
    val finished: StateFlow<List<Long>?> = _finished

    /** Üres lista (utólagos rendezés): nincs mit visszavonni, üzenet sem kell. */
    fun onSaved(checkIds: List<Long>) {
        _finished.value = checkIds.ifEmpty { null }
    }

    fun onMessageGone(checkIds: List<Long>) {
        _finished.compareAndSet(checkIds, null)
    }

    fun undo(checkIds: List<Long>) {
        viewModelScope.launch { reconcileRepository.undo(checkIds) }
    }
}

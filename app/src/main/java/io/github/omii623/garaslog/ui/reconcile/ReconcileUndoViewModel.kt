package io.github.omii623.garaslog.ui.reconcile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.omii623.garaslog.data.repository.ReconcileRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Az egyeztetés utáni „Rendben · Visszavonás” üzenet állapota. Az Activityhez tartozik, mert az üzenet már azon az
 * oldalon jelenik meg, ahova az egyeztetés után visszajutunk (számla, számlák listája vagy főoldal).
 */
class ReconcileUndoViewModel(private val reconcileRepository: ReconcileRepository) : ViewModel() {

    /** [failedAttempts] > 0: a visszavonás nem sikerült, újra lehet próbálni. */
    data class Message(val checkIds: List<Long>, val failedAttempts: Int = 0)

    private val _message = MutableStateFlow<Message?>(null)

    /** A megjelenítendő üzenet; null: nincs. */
    val message: StateFlow<Message?> = _message

    /** Üres lista (utólagos rendezés): nincs mit visszavonni, üzenet sem kell. */
    fun onSaved(checkIds: List<Long>) {
        _message.value = checkIds.ifEmpty { null }?.let { Message(it) }
    }

    fun onMessageGone(message: Message) {
        _message.compareAndSet(message, null)
    }

    /** A visszavonás egy adatbázis-tranzakció: hibánál semmi nem törlődött, ezért újra felkínáljuk. */
    fun undo(message: Message) {
        viewModelScope.launch {
            try {
                reconcileRepository.undo(message.checkIds)
            } catch (e: CancellationException) {
                throw e
            } catch (@Suppress("TooGenericExceptionCaught") _: Exception) {
                _message.value = message.copy(failedAttempts = message.failedAttempts + 1)
            }
        }
    }
}

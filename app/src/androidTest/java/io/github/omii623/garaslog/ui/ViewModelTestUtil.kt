package io.github.omii623.garaslog.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/** Megvárja, amíg az állapot teljesíti a feltételt (valódi idő, a Room és a viewModelScope a saját szálain fut). */
suspend fun <T> StateFlow<T>.awaitState(timeoutMs: Long = 5_000, predicate: (T) -> Boolean): T =
    withContext(Dispatchers.Default) { withTimeout(timeoutMs) { first(predicate) } }

/**
 * Feliratkozva tartja a `WhileSubscribed` állapotot (mint a képernyő), hogy a `uiState.value` friss legyen
 * pl. a `save()` hívásakor. A teszt végén: `job.cancel()`.
 */
fun CoroutineScope.keepSubscribed(flow: StateFlow<*>): Job = launch(Dispatchers.Default) { flow.collect {} }

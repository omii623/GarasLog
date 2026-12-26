package io.github.omii623.garaslog.data.security

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

/**
 * Memóriában tartott Preferences DataStore. A fájlos DataStore Windowson JVM-en nem használható tesztben: a második
 * írásnál a `.tmp` fájl átnevezése elbukik („Unable to rename …”), mert a `File.renameTo` ott nem ír felül.
 */
class InMemoryPreferencesStore : DataStore<Preferences> {
    private val state = MutableStateFlow(emptyPreferences())
    private val mutex = Mutex()
    override val data: Flow<Preferences> = state

    /** A következő írás hibára fut (szimulált írási hiba), az állapot nem változik. */
    var failNextEdit = false

    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
        mutex.withLock {
            if (failNextEdit) {
                failNextEdit = false
                throw IOException("szimulált írási hiba")
            }
            transform(state.value).also { state.value = it }
        }
}

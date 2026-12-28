package io.github.omii623.garaslog.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * A már elküldött költségkeret-értesítések, hogy ugyanarról ne szóljunk kétszer. A beállítások
 * tárolójában van (azokkal együtt törlődik), de a mentésbe nem kerül.
 */
class BudgetNoticeLog(private val store: DataStore<Preferences>) {

    /** Az elküldött értesítések kulcsai. */
    val sent: Flow<Set<String>> = store.data.map { it[KEY_SENT].orEmpty() }

    suspend fun setSent(keys: Set<String>) {
        store.edit { it[KEY_SENT] = keys }
    }

    private companion object {
        val KEY_SENT = stringSetPreferencesKey("budget_notices")
    }
}

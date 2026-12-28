package io.github.omii623.garaslog.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate

/**
 * Mikor szóltunk utoljára az esedékes ismétlődő tételekről, hogy ugyanarról ne szóljunk kétszer. A beállítások
 * tárolójában van (azokkal együtt törlődik), de a mentésbe nem kerül.
 */
class RecurringNoticeLog(private val store: DataStore<Preferences>) {

    /** Az utolsó értesítés napja; null: még nem volt. */
    val lastShown: Flow<LocalDate?> = store.data.map { prefs -> prefs[KEY_LAST_SHOWN]?.let(LocalDate::ofEpochDay) }

    suspend fun setLastShown(date: LocalDate) {
        store.edit { it[KEY_LAST_SHOWN] = date.toEpochDay() }
    }

    private companion object {
        val KEY_LAST_SHOWN = longPreferencesKey("last_recurring_notice")
    }
}

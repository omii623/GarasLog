package io.github.omii623.garaslog.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import io.github.omii623.garaslog.domain.model.TransactionType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Egy kitett widget egyik gombja. */
data class WidgetButton(val widgetId: Int, val type: TransactionType)

/**
 * A kitett widgetek gombjaihoz választott számlák (ami nincs benne, az alapszámlával nyílik). A beállítások tárolójában
 * van, így azokkal együtt törlődik; az app mentésébe nem kerül, mert a widgetek azonosítója csak ezen a telefonon érvényes.
 *
 * A kulcsban a widget fajtája (`kind`) is benne van: új telefonra költözéskor a rendszer fajtánként külön szól az új
 * azonosítókról, és az egyik fajta új azonosítója egybeeshet a másik még át nem írt, régi azonosítójával.
 */
class WidgetAccounts(private val store: DataStore<Preferences>) {

    val all: Flow<Map<WidgetButton, Long>> = store.data.map { it.chosenAccounts() }

    /** [accountId] = null: az alapszámla. */
    suspend fun set(kind: String, button: WidgetButton, accountId: Long?) {
        val key = Entry(kind, button).key()
        store.edit { if (accountId == null) it.remove(key) else it[key] = accountId }
    }

    /** A kezdőképernyőről levett widgetek beállításai. */
    suspend fun remove(widgetIds: Collection<Int>) {
        store.edit { prefs -> prefs.entries().keys.filter { it.button.widgetId in widgetIds }.forEach { prefs.remove(it.key()) } }
    }

    /** Új telefonra költözéskor a rendszer új azonosítókat ad a [kind] fajta widgetjeinek: [newIds] régi → új. */
    suspend fun move(kind: String, newIds: Map<Int, Int>) {
        store.edit { prefs ->
            val moved = prefs.entries().filterKeys { it.kind == kind && it.button.widgetId in newIds }
            moved.keys.forEach { prefs.remove(it.key()) }
            moved.forEach { (entry, account) ->
                val button = entry.button.copy(widgetId = newIds.getValue(entry.button.widgetId))
                prefs[Entry(kind, button).key()] = account
            }
        }
    }

    private data class Entry(val kind: String, val button: WidgetButton) {
        fun key() = longPreferencesKey(listOf(PREFIX, kind, button.widgetId, button.type.name).joinToString(SEPARATOR))
    }

    private fun Preferences.chosenAccounts(): Map<WidgetButton, Long> = entries().mapKeys { it.key.button }

    private fun Preferences.entries(): Map<Entry, Long> = buildMap {
        asMap().forEach { (key, value) ->
            val parts = key.name.split(SEPARATOR).takeIf { it.size == KEY_PARTS && it.first() == PREFIX }.orEmpty()
            val id = parts.getOrNull(2)?.toIntOrNull()
            val type = TransactionType.entries.firstOrNull { it.name == parts.lastOrNull() }
            if (id != null && type != null && value is Long) put(Entry(parts[1], WidgetButton(id, type)), value)
        }
    }

    private companion object {
        const val PREFIX = "widget_account"
        const val SEPARATOR = ":"
        const val KEY_PARTS = 4
    }
}

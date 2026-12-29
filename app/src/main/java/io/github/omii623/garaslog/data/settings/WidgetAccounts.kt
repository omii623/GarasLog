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
 * van, így azokkal együtt törlődik. Az app saját mentésébe nem kerül, mert a widgetek azonosítója csak ezen a telefonon
 * érvényes; az Android mentése viszont átviszi, hogy a vele költöző widgetek megtartsák a számlájukat ([move]).
 *
 * A kulcsban a telepítés azonosítója is benne van: az átvitt választás addig nem érvényes, amíg a rendszer meg nem adja a
 * widget új azonosítóját, különben egy azonos számú, új widgetre ragadna. A widget fajtája (`kind`) azért kell, mert a
 * rendszer fajtánként külön szól az új azonosítókról.
 *
 * @param installation ennek a telepítésnek az azonosítója; mentésbe nem kerülhet
 */
class WidgetAccounts(private val store: DataStore<Preferences>, private val installation: suspend () -> String) {

    val all: Flow<Map<WidgetButton, Long>> = store.data.map { prefs ->
        val here = installation()
        prefs.entries().filterKeys { it.installation == here }.mapKeys { it.key.button }
    }

    /** [accountId] = null: az alapszámla. */
    suspend fun set(kind: String, button: WidgetButton, accountId: Long?) {
        val key = Entry(installation(), kind, button).key()
        store.edit { if (accountId == null) it.remove(key) else it[key] = accountId }
    }

    /** A kezdőképernyőről levett widgetek beállításai. */
    suspend fun remove(widgetIds: Collection<Int>) {
        val here = installation()
        store.edit { prefs ->
            prefs.entries().keys.filter { it.installation == here && it.button.widgetId in widgetIds }.forEach { prefs.remove(it.key()) }
        }
    }

    /** Új telefonra költözéskor a rendszer új azonosítókat ad a [kind] fajta widgetjeinek: [newIds] régi → új. */
    suspend fun move(kind: String, newIds: Map<Int, Int>) {
        val here = installation()
        store.edit { prefs ->
            val moved = prefs.entries().filterKeys { it.installation != here && it.kind == kind && it.button.widgetId in newIds }
            moved.keys.forEach { prefs.remove(it.key()) }
            moved.forEach { (entry, account) ->
                val button = entry.button.copy(widgetId = newIds.getValue(entry.button.widgetId))
                prefs[Entry(here, kind, button).key()] = account
            }
        }
    }

    private data class Entry(val installation: String, val kind: String, val button: WidgetButton) {
        fun key() = longPreferencesKey(listOf(PREFIX, installation, kind, button.widgetId, button.type.name).joinToString(SEPARATOR))
    }

    private fun Preferences.entries(): Map<Entry, Long> = buildMap {
        asMap().forEach { (key, value) ->
            val parts = key.name.split(SEPARATOR).takeIf { it.size == KEY_PARTS && it.first() == PREFIX }.orEmpty()
            val id = parts.getOrNull(3)?.toIntOrNull()
            val type = TransactionType.entries.firstOrNull { it.name == parts.lastOrNull() }
            if (id != null && type != null && value is Long) put(Entry(parts[1], parts[2], WidgetButton(id, type)), value)
        }
    }

    private companion object {
        const val PREFIX = "widget_account"
        const val SEPARATOR = ":"
        const val KEY_PARTS = 5
    }
}

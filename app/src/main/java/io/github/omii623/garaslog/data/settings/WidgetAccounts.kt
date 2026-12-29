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
 * van, így azokkal együtt törlődik; a mentésbe nem kerül, mert a widgetek azonosítója csak ezen a telefonon érvényes.
 */
class WidgetAccounts(private val store: DataStore<Preferences>) {

    val all: Flow<Map<WidgetButton, Long>> = store.data.map { it.chosenAccounts() }

    /** [accountId] = null: az alapszámla. */
    suspend fun set(button: WidgetButton, accountId: Long?) {
        store.edit { if (accountId == null) it.remove(button.key()) else it[button.key()] = accountId }
    }

    /** A kezdőképernyőről levett widgetek beállításai. */
    suspend fun remove(widgetIds: Collection<Int>) {
        store.edit { prefs -> prefs.chosenAccounts().keys.filter { it.widgetId in widgetIds }.forEach { prefs.remove(it.key()) } }
    }

    /** Új telefonra költözéskor a rendszer új azonosítókat ad: [newIds] régi → új. */
    suspend fun move(newIds: Map<Int, Int>) {
        store.edit { prefs ->
            val moved = prefs.chosenAccounts().filterKeys { it.widgetId in newIds }
            moved.keys.forEach { prefs.remove(it.key()) }
            moved.forEach { (button, account) -> prefs[button.copy(widgetId = newIds.getValue(button.widgetId)).key()] = account }
        }
    }

    private fun WidgetButton.key() = longPreferencesKey("$PREFIX${widgetId}_${type.name}")

    private fun Preferences.chosenAccounts(): Map<WidgetButton, Long> = buildMap {
        asMap().forEach { (key, value) ->
            val parts = key.name.takeIf { it.startsWith(PREFIX) }?.removePrefix(PREFIX)?.split('_', limit = 2)
            val id = parts?.first()?.toIntOrNull()
            val type = TransactionType.entries.firstOrNull { it.name == parts?.last() }
            if (id != null && type != null && value is Long) put(WidgetButton(id, type), value)
        }
    }

    private companion object {
        const val PREFIX = "widget_account_"
    }
}

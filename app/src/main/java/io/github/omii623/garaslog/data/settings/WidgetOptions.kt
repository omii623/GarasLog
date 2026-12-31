package io.github.omii623.garaslog.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Egy adatot mutató widget beállításai. */
data class WidgetOptions(
    /** A választott elemek (kategória vagy kedvenc azonosítója, pénznem kódja); üres: még nem választott, az elsők látszanak. */
    val items: List<String> = emptyList(),
    /**
     * Az „Összegek mutatása” engedélye: a zár azonosítója (`SecurityRepository.lockStateId`) az engedélyezéskor; `null`: nincs.
     * A zár be- és kikapcsolásakor az azonosító megváltozik, ezért a régi engedély magától érvényét veszti: aki PIN-t állít be,
     * annak az összegei ne maradjanak kint, amíg újra nem kéri.
     */
    val amounts: String? = null,
    /** Csak a darabszám látszik, a nevek nem. */
    val countOnly: Boolean = false,
) {
    /**
     * Kikerülhetnek-e összegek a kezdőképernyőre.
     *
     * @param lockStateId a zár mostani azonosítója
     * @param hiddenInApp a Beállítások „Összegek elrejtése” kapcsolója: a widgetnél is erősebb
     */
    fun showsAmounts(lockStateId: String, hiddenInApp: Boolean): Boolean = !hiddenInApp && amounts == lockStateId
}

/**
 * Az adatot mutató widgetek beállításai, widgetenként. A tárolás szabályai ugyanazok, mint a [WidgetAccounts]-nál: az app
 * saját mentésébe nem kerülnek, az Android mentésével átköltöznek, és a [move]-ig nem érvényesek.
 */
class WidgetOptionsStore(private val store: DataStore<Preferences>, private val installation: suspend () -> String) {

    /** A [kind] fajtájú widgetek azonosítója → beállításai; ami nincs benne, az alapértékekkel működik. */
    fun of(kind: String): Flow<Map<Int, WidgetOptions>> = store.data.map { prefs ->
        val here = installation()
        prefs.entries().filterKeys { it.installation == here && it.kind == kind }.mapKeys { it.key.widgetId }
    }

    suspend fun update(kind: String, widgetId: Int, change: (WidgetOptions) -> WidgetOptions) {
        val entry = Entry(installation(), kind, widgetId)
        store.edit { it[entry.key()] = change(it.entries()[entry] ?: WidgetOptions()).encode() }
    }

    /** A kezdőképernyőről levett widgetek beállításai. */
    suspend fun remove(widgetIds: Collection<Int>) {
        val here = installation()
        store.edit { prefs ->
            prefs.entries().keys.filter { it.installation == here && it.widgetId in widgetIds }.forEach { prefs.remove(it.key()) }
        }
    }

    /**
     * Csak a kitett widgetek beállításai maradnak. A leállított app nem értesül a widget levételéről, az azonosítója pedig
     * újra kiosztható: egy új widget ne örökölje a régi engedélyét.
     */
    suspend fun keepOnly(kind: String, widgetIds: Collection<Int>) {
        val here = installation()
        store.edit { prefs ->
            prefs.entries().keys.filter { it.installation == here && it.kind == kind && it.widgetId !in widgetIds }.forEach { prefs.remove(it.key()) }
        }
    }

    /**
     * Ami egy mentés visszaállítása után is érvényes: a „Csak a darabszám”, különben a nevek kérés nélkül megjelennének. A választott
     * elemek azonosítója a visszaállított adatban mást jelenthet, az összegekhez pedig újra engedély kell.
     */
    internal suspend fun keptOnRestore(prefs: Preferences): Map<Preferences.Key<String>, String> {
        val here = installation()
        return prefs.entries().filter { (entry, options) -> entry.installation == here && options.countOnly }.keys
            .associate { Pair(it.key(), WidgetOptions(countOnly = true).encode()) }
    }

    /** Új telefonra költözéskor: [newIds] régi → új azonosító. Az összegek ott kikapcsolva indulnak. */
    suspend fun move(kind: String, newIds: Map<Int, Int>) {
        val here = installation()
        store.edit { prefs ->
            val moved = prefs.entries().filterKeys { it.installation != here && it.kind == kind && it.widgetId in newIds }
            moved.keys.forEach { prefs.remove(it.key()) }
            moved.forEach { (entry, options) ->
                prefs[Entry(here, kind, newIds.getValue(entry.widgetId)).key()] = options.copy(amounts = null).encode()
            }
        }
    }

    private data class Entry(val installation: String, val kind: String, val widgetId: Int) {
        fun key() = stringPreferencesKey(listOf(PREFIX, installation, kind, widgetId).joinToString(SEPARATOR))
    }

    private fun Preferences.entries(): Map<Entry, WidgetOptions> = buildMap {
        asMap().forEach { (key, value) ->
            val parts = key.name.split(SEPARATOR).takeIf { it.size == KEY_PARTS && it.first() == PREFIX }.orEmpty()
            val id = parts.lastOrNull()?.toIntOrNull()
            if (id != null && value is String) put(Entry(parts[1], parts[2], id), decode(value))
        }
    }

    private companion object {
        const val PREFIX = "widget_options"
        const val SEPARATOR = ":"
        const val KEY_PARTS = 4
        const val FIELD = ";"
        const val ITEM = ","

        fun WidgetOptions.encode() = listOf(amounts.orEmpty(), countOnly.toString(), items.joinToString(ITEM)).joinToString(FIELD)

        fun decode(text: String): WidgetOptions {
            val fields = text.split(FIELD)
            return WidgetOptions(
                items = fields.getOrNull(2)?.split(ITEM)?.filter { it.isNotEmpty() }.orEmpty(),
                amounts = fields.first().ifEmpty { null },
                countOnly = fields.getOrNull(1).toBoolean(),
            )
        }
    }
}

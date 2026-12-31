package io.github.omii623.garaslog.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.omii623.garaslog.data.local.seed.DefaultData
import io.github.omii623.garaslog.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.File

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/** Egyszerű felhasználói beállítások (nem relációs adat → DataStore). */
@Suppress("TooManyFunctions") // minden beállításnak saját írója van
class SettingsRepository(context: Context) {

    private val store = context.dataStore
    private val installationId = InstallationId(File(context.noBackupFilesDir, "installation_id"))

    /** Az ismétlődő tételekről küldött értesítések nyilvántartása. */
    val recurringNoticeLog = RecurringNoticeLog(store)

    val baseCurrency: Flow<String> =
        store.data.map { it[KEY_BASE_CURRENCY] ?: DefaultData.BASE_CURRENCY }

    /** A költségkeretekről küldött értesítések nyilvántartása. */
    val budgetNoticeLog = BudgetNoticeLog(store)

    /** A widgetek gombjaihoz választott számlák. */
    val widgetAccounts = WidgetAccounts(store) { installationId.get() }

    /** Az adatot mutató widgetek beállításai. */
    val widgetOptions = WidgetOptionsStore(store) { installationId.get() }

    val themeMode: Flow<ThemeMode> =
        store.data.map { prefs ->
            prefs[KEY_THEME]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM
        }

    /** Összegek elrejtése (csillagozás) a Beállításokban: ez az alapérték, az app indulásakor ez érvényes. */
    val hideAmountsDefault: Flow<Boolean> = store.data.map { it[KEY_HIDE_AMOUNTS] ?: false }

    /** A főoldali szem ikonnal váltott állapot; csak a futó alkalmazásra érvényes (null: az alapérték szerint). */
    private val hideAmountsOverride = MutableStateFlow<Boolean?>(null)

    /** Most el vannak-e rejtve az összegek: a szem ikonnal váltott állapot, ha van, különben az alapérték. */
    val hideAmounts: Flow<Boolean> =
        combine(hideAmountsDefault, hideAmountsOverride) { default, override -> override ?: default }

    /** Beállítás (alapérték) módosítása: azonnal érvényes, az ideiglenes váltás elvész. */
    suspend fun setHideAmounts(hide: Boolean) {
        store.edit { it[KEY_HIDE_AMOUNTS] = hide }
        hideAmountsOverride.value = null
    }

    /** Ideiglenes váltás (főoldali szem ikon): a következő indításkor ismét az alapérték érvényes. */
    fun setHideAmountsTemporarily(hide: Boolean) {
        hideAmountsOverride.value = hide
    }

    /** Az app indulásakor: vissza az alapértékre. */
    fun resetHideAmountsToDefault() {
        hideAmountsOverride.value = null
    }

    /** Értesítés az esedékes ismétlődő tételekről (alapból be). */
    val recurringNotifications: Flow<Boolean> = store.data.map { it[KEY_RECURRING_NOTIFY] ?: true }

    suspend fun setRecurringNotifications(enabled: Boolean) {
        store.edit { it[KEY_RECURRING_NOTIFY] = enabled }
    }

    /** A gyors rögzítés alapszámlája; `null`: az első aktív számla. */
    val quickEntryAccountId: Flow<Long?> = store.data.map { it[KEY_QUICK_ACCOUNT] }

    suspend fun setQuickEntryAccount(id: Long) {
        store.edit { it[KEY_QUICK_ACCOUNT] = id }
    }

    /** Animáció nélküli mód: a gyors rögzítés ablaka csúszás helyett rövid áttűnéssel nyílik (alapból ki). */
    val quickNoMotion: Flow<Boolean> = store.data.map { it[KEY_QUICK_NO_MOTION] ?: false }

    suspend fun setQuickNoMotion(enabled: Boolean) {
        store.edit { it[KEY_QUICK_NO_MOTION] = enabled }
    }

    suspend fun setBaseCurrency(code: String) {
        store.edit { it[KEY_BASE_CURRENCY] = code }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        store.edit { it[KEY_THEME] = mode.name }
    }

    /** Minden beállítás alaphelyzetbe (az „Összes adat törlése” része). */
    suspend fun clear() {
        store.edit { it.clear() }
    }

    /**
     * Ha a beállított alap pénznem nincs a [codes] között (pl. félbemaradt visszaállítás után), egy létezőre vált –
     * különben az összesített összegek nem lennének megjeleníthetők.
     */
    suspend fun ensureBaseCurrency(codes: Collection<String>) {
        val current = baseCurrency.first()
        validBaseCurrency(current, codes)?.takeIf { it != current }?.let { setBaseCurrency(it) }
    }

    /**
     * Mentéshez: a beállítások szövegként (csak a ténylegesen beállítottak).
     * A zár adatai (`SecurityRepository`) szándékosan nincsenek benne: a PIN-hash másik eszközön használhatatlan.
     */
    suspend fun snapshot(): Map<String, String> {
        val prefs = store.data.first()
        return buildMap {
            prefs[KEY_BASE_CURRENCY]?.let { put(BACKUP_BASE_CURRENCY, it) }
            prefs[KEY_THEME]?.let { put(BACKUP_THEME, it) }
            prefs[KEY_HIDE_AMOUNTS]?.let { put(BACKUP_HIDE_AMOUNTS, it.toString()) }
            prefs[KEY_RECURRING_NOTIFY]?.let { put(BACKUP_RECURRING_NOTIFY, it.toString()) }
            prefs[KEY_QUICK_ACCOUNT]?.let { put(BACKUP_QUICK_ACCOUNT, it.toString()) }
            prefs[KEY_QUICK_NO_MOTION]?.let { put(BACKUP_QUICK_NO_MOTION, it.toString()) }
        }
    }

    /** Visszaállításkor: a mentett beállítások (a hiányzók alapértékre állnak). */
    suspend fun restore(values: Map<String, String>) {
        store.edit { prefs ->
            val widgets = widgetOptions.keptOnRestore(prefs)
            prefs.clear()
            widgets.forEach { (key, value) -> prefs[key] = value }
            values[BACKUP_BASE_CURRENCY]?.let { prefs[KEY_BASE_CURRENCY] = it }
            values[BACKUP_THEME]?.takeIf { v -> ThemeMode.entries.any { it.name == v } }?.let { prefs[KEY_THEME] = it }
            values[BACKUP_HIDE_AMOUNTS]?.toBooleanStrictOrNull()?.let { prefs[KEY_HIDE_AMOUNTS] = it }
            values[BACKUP_RECURRING_NOTIFY]?.toBooleanStrictOrNull()?.let { prefs[KEY_RECURRING_NOTIFY] = it }
            values[BACKUP_QUICK_ACCOUNT]?.toLongOrNull()?.let { prefs[KEY_QUICK_ACCOUNT] = it }
            values[BACKUP_QUICK_NO_MOTION]?.toBooleanStrictOrNull()?.let { prefs[KEY_QUICK_NO_MOTION] = it }
        }
    }

    companion object {
        /** A [wanted] pénznem, ha létezik; különben az alapértelmezett, vagy ha az sincs, az első. Null: nincs pénznem. */
        fun validBaseCurrency(wanted: String, codes: Collection<String>): String? = when {
            wanted in codes -> wanted
            DefaultData.BASE_CURRENCY in codes -> DefaultData.BASE_CURRENCY
            else -> codes.firstOrNull()
        }

        private const val BACKUP_BASE_CURRENCY = "baseCurrency"
        private const val BACKUP_THEME = "themeMode"
        private const val BACKUP_HIDE_AMOUNTS = "hideAmounts"
        private const val BACKUP_RECURRING_NOTIFY = "recurringNotifications"
        private const val BACKUP_QUICK_ACCOUNT = "quickEntryAccount"
        private const val BACKUP_QUICK_NO_MOTION = "quickNoMotion"

        private val KEY_BASE_CURRENCY = stringPreferencesKey("base_currency")
        private val KEY_THEME = stringPreferencesKey("theme_mode")
        private val KEY_HIDE_AMOUNTS = booleanPreferencesKey("hide_amounts")
        private val KEY_RECURRING_NOTIFY = booleanPreferencesKey("recurring_notifications")
        private val KEY_QUICK_ACCOUNT = longPreferencesKey("quick_entry_account")
        private val KEY_QUICK_NO_MOTION = booleanPreferencesKey("quick_no_motion")
    }
}

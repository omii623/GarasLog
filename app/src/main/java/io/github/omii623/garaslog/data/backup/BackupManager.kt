package io.github.omii623.garaslog.data.backup

import android.content.ContentResolver
import android.database.Cursor
import android.net.Uri
import android.provider.OpenableColumns
import androidx.room.withTransaction
import io.github.omii623.garaslog.data.local.CashDatabase
import io.github.omii623.garaslog.data.local.seed.DefaultData
import io.github.omii623.garaslog.data.repository.RecurringRepository
import io.github.omii623.garaslog.data.settings.SettingsRepository
import io.github.omii623.garaslog.domain.model.PendingStatus
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** Egy beolvasott mentésfájl: sima (már ellenőrzött) vagy jelszavas (a jelszó megadásáig zárt boríték). */
sealed interface BackupFile {
    /** A fájl megjelenített neve (a jelszókérő ablakhoz); null, ha nem ismert. */
    val displayName: String?

    data class Plain(val backup: Backup, override val displayName: String?) : BackupFile

    /** Titkosított boríték (`format: 2`); a tartalma csak a [BackupOperations.decrypt]-tel olvasható. */
    class Encrypted(val envelope: String, override val displayName: String?) : BackupFile
}

/** A mentés-képernyő műveletei (a [BackupManager] valósítja meg; a ViewModel-tesztek hamis változatot kapnak). */
interface BackupOperations {
    /** JSON mentés; [password] esetén titkosítva (a tömb a végén nullázódik), null esetén sima (`format: 1`). */
    suspend fun exportJson(uri: Uri, password: CharArray?)

    suspend fun exportCsv(uri: Uri)

    /** Beolvas egy mentésfájlt (még nem ír semmit); a sima mentést ellenőrzi is. */
    suspend fun open(uri: Uri): BackupFile

    /** A jelszavas mentés kinyitása és ellenőrzése; a [password] tömb a végén nullázódik. */
    suspend fun decrypt(file: BackupFile.Encrypted, password: CharArray): Backup

    fun summarize(b: Backup): BackupManager.Summary

    /**
     * A jelenlegi adatok cseréje a mentésre. Visszaadja, hogy fel kell-e ajánlani a PIN beállítását: a mentésben be volt
     * kapcsolva az alkalmazászár, de most nincs beállítva PIN (K5).
     */
    suspend fun restore(backup: Backup): Boolean
}

/**
 * Export / import (terv.md 4.11, PIN-terv 2.12):
 * - JSON mentés: az összes tábla + beállítások, jelszóval titkosítva ([BackupCrypto], `format: 2`) vagy simán
 *   (`format: 1`); visszaállításkor a jelenlegi adatok helyére kerül.
 * - CSV: a tételek táblázatként (csak export, mindig sima).
 *
 * A táblák nyers SQL-lel mennek, így a mentés minden oszlopot tartalmaz, és új oszlopnál sem kell ide nyúlni.
 * Az alkalmazászár adatai (PIN-hash, kulcsok) nem kerülnek a mentésbe, csak az, hogy be volt-e kapcsolva ([appLockEnabled]).
 */
class BackupManager(
    private val database: CashDatabase,
    private val settingsRepository: SettingsRepository,
    private val recurringRepository: RecurringRepository,
    private val contentResolver: ContentResolver,
    private val appLockEnabled: suspend () -> Boolean = { false },
    private val crypto: BackupCrypto = BackupCrypto(),
    private val cryptoDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : BackupOperations {
    /** Visszaállítás előtti összesítő a megerősítő ablakhoz. */
    data class Summary(val exportedAt: Long, val accounts: Int, val transactions: Int, val categories: Int, val rules: Int)

    // ---------------------------------------------------------------- JSON mentés

    override suspend fun exportJson(uri: Uri, password: CharArray?) {
        try {
            val lockEnabled = appLockEnabled()
            val json = withContext(Dispatchers.IO) {
                val backup = database.withTransaction {
                    Backup(
                        dbVersion = sql.version,
                        exportedAt = System.currentTimeMillis(),
                        settings = settingsRepository.snapshot() + (BackupCodec.SETTING_APP_LOCK to lockEnabled.toString()),
                        tables = TABLES.associateWith { readTable(it) },
                    )
                }
                BackupCodec.encode(backup)
            }
            // A kulcsszármaztatás lassú (600 000 iteráció): a számításra szánt szálon.
            val content = password?.let { withContext(cryptoDispatcher) { crypto.encrypt(json.toByteArray(Charsets.UTF_8), it) } } ?: json
            withContext(Dispatchers.IO) { write(uri, content) }
        } finally {
            password?.fill(ZERO_CHAR)
        }
    }

    override suspend fun open(uri: Uri): BackupFile = withContext(Dispatchers.IO) {
        val text = contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
            ?: throw BackupFormatException(BackupFormatException.Reason.UNREADABLE)
        val name = displayName(uri)
        if (BackupCrypto.isEncrypted(text)) BackupFile.Encrypted(text, name) else BackupFile.Plain(decodeChecked(text), name)
    }

    override suspend fun decrypt(file: BackupFile.Encrypted, password: CharArray): Backup {
        // A nullázás itt is: ha a megszakítás miatt a számítási blokk el sem indul, a BackupCrypto nem nulláz.
        val json = try {
            withContext(cryptoDispatcher) { crypto.decrypt(file.envelope, password).decodeToString() }
        } finally {
            password.fill(ZERO_CHAR)
        }
        return withContext(Dispatchers.IO) { decodeChecked(json) }
    }

    /** Beolvas és ellenőriz egy sima mentést (még nem ír semmit). */
    private fun decodeChecked(text: String): Backup = BackupCodec.decode(text, maxDbVersion = sql.version).also { b ->
        if (b.count("currencies") == 0 || b.count("accounts") == 0) throw BackupFormatException(BackupFormatException.Reason.EMPTY)
    }

    override fun summarize(b: Backup) = Summary(b.exportedAt, b.count("accounts"), b.count("transactions"), b.count("categories"), b.count("recurring_rules"))

    override suspend fun restore(backup: Backup): Boolean {
        restoreData(backup)
        return appLockWasEnabled(backup) && !appLockEnabled()
    }

    /**
     * A jelenlegi adatok cseréje a mentésre, egyetlen tranzakcióban:
     * ha bármi hibás (pl. sérült hivatkozás), semmi nem változik.
     */
    private suspend fun restoreData(backup: Backup): Unit = withContext(Dispatchers.IO) {
        database.withTransaction {
            TABLES.asReversed().forEach { sql.execSQL("DELETE FROM $it") }
            TABLES.forEach { table ->
                val rows = backup.tables[table].orEmpty()
                insertRows(table, if (table == "pending_recurring") withoutDuplicatePending(rows) else rows)
            }
            // Hivatkozási hibát a tranzakció végén is ellenőrzünk (pl. hiányzó számla).
            sql.query("PRAGMA foreign_key_check").use { c ->
                if (c.moveToFirst()) throw BackupFormatException(BackupFormatException.Reason.BROKEN_REFERENCE, c.getString(0))
            }
        }
        settingsRepository.restore(validSettings(backup))
        // A mentés óta esedékessé vált ismétlődő tételek azonnal jelenjenek meg (ne csak a következő indításkor).
        runCatching { recurringRepository.generateDue() }
    }

    // ---------------------------------------------------------------- CSV export

    override suspend fun exportCsv(uri: Uri): Unit = withContext(Dispatchers.IO) {
        val decimals = mutableMapOf<String, Int>()
        sql.query("SELECT code, decimals FROM currencies").use { c -> while (c.moveToNext()) decimals[c.getString(0)] = c.getInt(1) }
        val rows = mutableListOf<CsvRow>()
        sql.query(CSV_QUERY).use { c ->
            while (c.moveToNext()) {
                rows += CsvRow(
                    date = LocalDate.ofEpochDay(c.getLong(0)).toString(),
                    type = c.getString(1),
                    amountMinor = c.getLong(2),
                    currencyCode = c.getString(3),
                    accountName = c.getString(4),
                    accountAmountMinor = c.getLong(5),
                    accountCurrencyCode = c.getString(6),
                    categoryName = c.stringOrNull(7),
                    subcategoryName = c.stringOrNull(8),
                    targetAccountName = c.stringOrNull(9),
                    targetAmountMinor = c.longOrNull(10),
                    targetCurrencyCode = c.stringOrNull(11),
                    rate = c.doubleOrNull(12) ?: c.doubleOrNull(13),
                    feeMinor = c.longOrNull(14),
                    note = c.getString(15).orEmpty(),
                    loanName = c.stringOrNull(16),
                )
            }
        }
        write(uri, CsvExport.build(rows) { decimals[it] ?: 2 })
    }

    // ---------------------------------------------------------------- segédek

    private val sql get() = database.openHelper.writableDatabase

    private fun readTable(table: String): Rows = sql.query("SELECT * FROM $table").use { c ->
        buildList {
            while (c.moveToNext()) {
                add((0 until c.columnCount).associate { i -> c.getColumnName(i) to c.value(i) })
            }
        }
    }

    /** Csak a táblában ténylegesen létező oszlopok kerülnek be (régebbi mentésnél a hiányzók alapértéket kapnak). */
    private fun insertRows(table: String, rows: Rows) {
        if (rows.isEmpty()) return
        val columns = sql.query("PRAGMA table_info($table)").use { c -> buildSet { while (c.moveToNext()) add(c.getString(1)) } }
        rows.forEach { row ->
            val entries = row.filterKeys { it in columns }
            if (entries.isEmpty()) return@forEach
            val names = entries.keys.joinToString(",") { "`$it`" }
            val marks = entries.keys.joinToString(",") { "?" }
            sql.execSQL("INSERT INTO $table ($names) VALUES ($marks)", entries.values.toTypedArray())
        }
    }

    /** A fájl megjelenített neve (pl. „garaslog-mentes-2026-12-21.json”); ha a szolgáltató nem adja, az útvonal vége. */
    private fun displayName(uri: Uri): String? = runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment

    /** Kiírás, majd ellenőrzés visszaolvasással: egy csonka mentés csak a visszaállításkor derülne ki. */
    private suspend fun write(uri: Uri, text: String) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        val out = contentResolver.openOutputStream(uri, "wt") ?: error("A fájl nem írható")
        out.use { it.write(bytes) }
        // Felhős tárhelynél az új tartalom kis késéssel válhat olvashatóvá: csak a tartós eltérés hiba.
        repeat(VERIFY_ATTEMPTS) { attempt ->
            if (attempt > 0) delay(VERIFY_DELAY_MS)
            // Ha a tárhely nem engedi visszaolvasni, nincs mivel összevetni: az írás hiba nélkül lezajlott.
            val written = runCatching { contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull() ?: return
            if (bytes.contentEquals(written)) return
        }
        error("A kiírt fájl tartalma hiányos")
    }

    private fun Cursor.value(i: Int): Any? = when (getType(i)) {
        Cursor.FIELD_TYPE_NULL -> null
        Cursor.FIELD_TYPE_INTEGER -> getLong(i)
        Cursor.FIELD_TYPE_FLOAT -> getDouble(i)
        else -> getString(i)
    }

    private fun Cursor.stringOrNull(i: Int) = if (isNull(i)) null else getString(i)
    private fun Cursor.longOrNull(i: Int) = if (isNull(i)) null else getLong(i)
    private fun Cursor.doubleOrNull(i: Int) = if (isNull(i)) null else getDouble(i)

    companion object {
        private const val ZERO_CHAR = '\u0000'
        private const val VERIFY_ATTEMPTS = 5
        private const val VERIFY_DELAY_MS = 300L

        /** A mentés szerint be volt-e kapcsolva az alkalmazászár (K5); régi mentésben nincs ilyen adat → false. */
        internal fun appLockWasEnabled(backup: Backup): Boolean = backup.settings[BackupCodec.SETTING_APP_LOCK] == true.toString()

        /**
         * Az alap pénznem csak a mentésben ténylegesen szereplő pénznem lehet. Ha nincs ilyen
         * (pl. kézzel szerkesztett fájl), az alapértelmezett, vagy ha az sincs, az első pénznem lesz.
         */
        internal fun validSettings(backup: Backup): Map<String, String> {
            val codes = backup.tables["currencies"].orEmpty().mapNotNull { it["code"] as? String }
            val base = SettingsRepository.validBaseCurrency(backup.settings["baseCurrency"] ?: DefaultData.BASE_CURRENCY, codes)
                ?: return backup.settings
            return backup.settings + ("baseCurrency" to base)
        }

        /**
         * A 3-as adatbázis-verzió előtti mentésben egy szabálynak ugyanarra a napra több függő tétele is lehet, amit az
         * egyedi index már nem enged. Ugyanaz marad meg, mint a telefonon a `MIGRATION_2_3` után: a már elbírált, ennek
         * híján a legkisebb azonosítójú.
         */
        internal fun withoutDuplicatePending(rows: Rows): Rows = rows
            .groupBy { it["ruleId"] to it["dueDate"] }
            .values
            .map { same -> same.minWith(compareBy({ it["status"] == PendingStatus.PENDING.name }, { (it["id"] as? Number)?.toLong() })) }

        /** Beszúrási sorrend: előbb az, amire hivatkoznak (törlés fordítva). */
        val TABLES = listOf(
            "currencies", "accounts", "balance_checks", "categories", "subcategories", "recurring_rules", "loans", "bank_loans",
            "transactions", "exchange_details", "pending_recurring", "budgets", "exchange_rates", "bank_loan_events", "favorites",
        )

        private const val CSV_QUERY = """
            SELECT t.date, t.type, t.amountMinor, t.currencyCode, a.name, t.accountAmountMinor, a.currencyCode,
                   COALESCE(c.name, CASE WHEN t.balanceCheckId IS NOT NULL AND t.type != 'EXCHANGE' THEN '${CsvExport.ADJUSTMENT_NAME}' END),
                   s.name, ta.name, e.targetAmountMinor, e.targetCurrencyCode, e.rate, t.rateToAccount,
                   e.feeMinor, t.note, COALESCE(l.personName, b.name)
            FROM transactions t
            JOIN accounts a ON a.id = t.accountId
            LEFT JOIN categories c ON c.id = t.categoryId
            LEFT JOIN subcategories s ON s.id = t.subcategoryId
            LEFT JOIN exchange_details e ON e.transactionId = t.id
            LEFT JOIN accounts ta ON ta.id = e.targetAccountId
            LEFT JOIN loans l ON l.id = t.loanId
            LEFT JOIN bank_loans b ON b.id = t.bankLoanId
            ORDER BY t.date, t.id
        """
    }
}

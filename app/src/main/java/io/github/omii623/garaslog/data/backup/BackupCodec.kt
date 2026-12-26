package io.github.omii623.garaslog.data.backup

import org.json.JSONArray
import org.json.JSONObject

/** Egy tábla sorai: oszlopnév → érték (Long, Double, String vagy null). */
typealias Rows = List<Map<String, Any?>>

/** A teljes mentés tartalma. */
data class Backup(
    val dbVersion: Int,
    val exportedAt: Long,
    val settings: Map<String, String>,
    /** Tábla neve → sorai. */
    val tables: Map<String, Rows>,
) {
    fun count(table: String): Int = tables[table]?.size ?: 0
}

/**
 * Hibás / idegen / újabb verziójú mentésfájl. A [reason] alapján a UI a felhasználó nyelvén ír hibát.
 * `WRONG_PASSWORD`: a titkosított mentés nem nyitható ki – hibás jelszó, vagy a fájl sérült (a kettő nem különböztethető meg).
 */
class BackupFormatException(val reason: Reason, detail: String? = null, cause: Throwable? = null) : Exception(detail ?: reason.name, cause) {
    enum class Reason { NOT_JSON, NOT_CASHAPP, UNKNOWN_FORMAT, NEWER_VERSION, CORRUPT, UNREADABLE, EMPTY, BROKEN_REFERENCE, WRONG_PASSWORD }
}

/**
 * JSON mentés kódolása és ellenőrzött beolvasása. Android-függetlenül tesztelhető.
 *
 * Formátum: `{"app":"GarasLog","format":1,"dbVersion":2,"exportedAt":…,"settings":{…},"tables":{"accounts":[{…}],…}}`
 *
 * A jelszavas mentés (`format: 2`) egy boríték, amelyben ez a JSON titkosítva van ([BackupCrypto]); a [decode] csak a
 * sima (`format: 1`) mentést olvassa, a borítékot előbb a [BackupCrypto.decrypt] nyitja ki.
 */
object BackupCodec {
    private const val APP = "GarasLog"

    /** A régi név (2.0 előtt): az akkor készült mentések is visszaállíthatók. */
    private val ACCEPTED_APPS = setOf(APP, "cashApp")
    const val FORMAT = 1

    /**
     * A mentett beállítások között: be volt-e kapcsolva az alkalmazászár (csak a tény, a PIN nélkül – TERV 2.8, K5).
     * Visszaállításkor a zár kikapcsolva marad; ha ez `true`, az app felajánlja a PIN beállítását.
     */
    const val SETTING_APP_LOCK = "appLockEnabled"

    fun encode(backup: Backup): String {
        val tables = JSONObject()
        backup.tables.forEach { (name, rows) ->
            tables.put(name, JSONArray().apply { rows.forEach { row -> put(JSONObject().apply { row.forEach { (k, v) -> put(k, v ?: JSONObject.NULL) } }) } })
        }
        return JSONObject()
            .put("app", APP)
            .put("format", FORMAT)
            .put("dbVersion", backup.dbVersion)
            .put("exportedAt", backup.exportedAt)
            .put("settings", JSONObject(backup.settings))
            .put("tables", tables)
            .toString()
    }

    /**
     * @param maxDbVersion a futó app adatbázis-verziója; újabb verziójú mentést nem tölt be
     * @throws BackupFormatException ha a fájl nem GarasLog (vagy régi cashApp) mentés
     */
    fun decode(json: String, maxDbVersion: Int): Backup {
        val root = runCatching { JSONObject(json) }.getOrElse { throw BackupFormatException(BackupFormatException.Reason.NOT_JSON) }
        if (root.optString("app") !in ACCEPTED_APPS) throw BackupFormatException(BackupFormatException.Reason.NOT_CASHAPP)
        if (root.optInt("format", -1) != FORMAT) {
            // A titkosított boríték jelszót kér (a hívó előbb a BackupCrypto.isEncrypted-del nézi meg); más formátum ismeretlen.
            val reason = if (BackupCrypto.isEncrypted(json)) BackupFormatException.Reason.WRONG_PASSWORD else BackupFormatException.Reason.UNKNOWN_FORMAT
            throw BackupFormatException(reason)
        }
        val dbVersion = root.optInt("dbVersion", -1)
        if (dbVersion < 1 || dbVersion > maxDbVersion) throw BackupFormatException(BackupFormatException.Reason.NEWER_VERSION)
        val tablesJson = root.optJSONObject("tables") ?: throw BackupFormatException(BackupFormatException.Reason.CORRUPT, "tables")

        val tables = tablesJson.keys().asSequence().associateWith { name ->
            val arr = tablesJson.optJSONArray(name) ?: throw BackupFormatException(BackupFormatException.Reason.CORRUPT, name)
            (0 until arr.length()).map { i ->
                val obj = arr.optJSONObject(i) ?: throw BackupFormatException(BackupFormatException.Reason.CORRUPT, name)
                obj.keys().asSequence().associateWith { key -> obj.get(key).let { v -> normalize(v) } }
            }
        }
        val settingsJson = root.optJSONObject("settings")
        val settings = settingsJson?.keys()?.asSequence()?.associateWith { settingsJson.getString(it) }.orEmpty()
        return Backup(dbVersion, root.optLong("exportedAt"), settings, tables)
    }

    /** JSON érték → SQLite-ba írható érték. */
    private fun normalize(v: Any?): Any? = when (v) {
        null, JSONObject.NULL -> null
        is Int -> v.toLong()
        is Long, is Double, is String -> v
        is Boolean -> if (v) 1L else 0L
        is Number -> v.toDouble()
        else -> throw BackupFormatException(BackupFormatException.Reason.CORRUPT, v.toString())
    }
}

package io.github.omii623.garaslog.data.local

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.data.local.entity.FavoriteEntity
import io.github.omii623.garaslog.domain.model.TransactionType
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/** A 7 → 8 migráció (kedvencek) emulátor nélkül is: a Room megnyitáskor összeveti a kapott táblát az osztályokkal. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class FavoritesMigrationTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    private fun JSONArray.objects() = (0 until length()).map(::getJSONObject)

    /** Üres adatbázis a kiadott 7-es séma szerint. */
    private fun createVersion7() {
        val file = context.getDatabasePath(NAME).apply { parentFile?.mkdirs() }
        val schema = JSONObject(File("schemas/${CashDatabase::class.java.name}/7.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            schema.getJSONArray("entities").objects().forEach { table ->
                val statements = listOf(table) + (table.optJSONArray("indices")?.objects().orEmpty())
                statements.forEach { db.execSQL(it.getString("createSql").replace("\${TABLE_NAME}", table.getString("tableName"))) }
            }
            schema.getJSONArray("setupQueries").let { queries -> (0 until queries.length()).forEach { db.execSQL(queries.getString(it)) } }
            db.execSQL("INSERT INTO currencies (code, name, symbol, decimals, isActive, sortOrder) VALUES ('HUF', 'Forint', 'Ft', 0, 1, 0)")
            db.execSQL("INSERT INTO categories (id, name, type, icon, color, sortOrder, isArchived) VALUES (1, 'Étel', 'EXPENSE', 'food', 0, 0, 0)")
            db.version = 7
        }
    }

    @Test fun `a 7-es adatbázis megnyílik, az adatai megmaradnak, és kedvenc is felvehető bele`() = runBlocking {
        createVersion7()
        val database = Room.databaseBuilder(context, CashDatabase::class.java, NAME).addMigrations(*Migrations.ALL).build()
        try {
            assertTrue(database.favoriteDao().getAll().isEmpty())
            assertEquals("Étel", database.categoryDao().getById(1)?.name)
            val id = database.favoriteDao().insert(
                FavoriteEntity(name = "Kávé", type = TransactionType.EXPENSE, categoryId = 1, amountMinor = 890, currencyCode = "HUF"),
            )
            assertEquals(890L, database.favoriteDao().getById(id)?.amountMinor)
        } finally {
            database.close()
        }
    }

    private companion object {
        const val NAME = "favorites-migration.db"
    }
}

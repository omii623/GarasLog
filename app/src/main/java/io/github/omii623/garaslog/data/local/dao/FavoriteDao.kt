package io.github.omii623.garaslog.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import io.github.omii623.garaslog.data.local.entity.FavoriteEntity
import io.github.omii623.garaslog.data.local.model.FavoriteItem
import kotlinx.coroutines.flow.Flow

/** Kedvencek: előre kitöltött gyors rögzítések. */
@Dao
interface FavoriteDao {

    /** A felhasználó sorrendjében; az archivált kategóriájúak is (a listában javíthatók). */
    @Query(
        """
        SELECT f.*, c.name AS categoryName, c.icon AS categoryIcon, c.color AS categoryColor, c.isArchived AS categoryArchived,
               s.name AS subcategoryName, a.name AS accountName
        FROM favorites f
        JOIN categories c ON c.id = f.categoryId
        LEFT JOIN subcategories s ON s.id = f.subcategoryId
        LEFT JOIN accounts a ON a.id = f.accountId
        ORDER BY f.sortOrder, f.id
        """
    )
    fun observeAll(): Flow<List<FavoriteItem>>

    @Query("SELECT * FROM favorites ORDER BY sortOrder, id")
    suspend fun getAll(): List<FavoriteEntity>

    @Query("SELECT * FROM favorites WHERE id = :id")
    suspend fun getById(id: Long): FavoriteEntity?

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM favorites")
    suspend fun maxSortOrder(): Int

    @Insert
    suspend fun insert(favorite: FavoriteEntity): Long

    @Update
    suspend fun update(favorite: FavoriteEntity)

    @Update
    suspend fun updateAll(favorites: List<FavoriteEntity>)

    @Query("DELETE FROM favorites WHERE id = :id")
    suspend fun delete(id: Long)

    /** A számla pénzneme megváltozott: a hozzá megadott összegek már nem érvényesek. */
    @Query("UPDATE favorites SET amountMinor = NULL, currencyCode = NULL WHERE accountId = :accountId")
    suspend fun clearAmountsOfAccount(accountId: Long)
}

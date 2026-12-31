package io.github.omii623.garaslog.data.repository

import androidx.room.withTransaction
import io.github.omii623.garaslog.data.local.CashDatabase
import io.github.omii623.garaslog.data.local.entity.FavoriteEntity
import io.github.omii623.garaslog.data.local.model.FavoriteItem
import kotlinx.coroutines.flow.Flow

/**
 * Kedvencek: a gyors rögzítést kitöltő, a felhasználó által felvett gombok.
 *
 * Egy kedvenc nem számít használatnak: kategória, számla vagy pénznem miatta nem marad meg. A kategóriájával együtt
 * törlődik, a többi hivatkozása kiürül.
 */
class FavoriteRepository(private val db: CashDatabase) {

    private val dao = db.favoriteDao()

    fun observe(): Flow<List<FavoriteItem>> = dao.observeAll()

    suspend fun get(id: Long): FavoriteEntity? = dao.getById(id)

    /** Az új kedvenc a lista végére kerül; meglévőnél a helye nem változik. Visszaadja az azonosítóját. */
    suspend fun save(favorite: FavoriteEntity): Long {
        require((favorite.amountMinor == null) == (favorite.currencyCode == null)) { "Az összeg és a pénzneme csak együtt adható meg" }
        return db.withTransaction {
            val existing = favorite.id.takeIf { it != 0L }?.let { dao.getById(it) }
            if (existing == null) {
                dao.insert(favorite.copy(id = 0, sortOrder = dao.maxSortOrder() + 1))
            } else {
                dao.update(favorite.copy(sortOrder = existing.sortOrder))
                existing.id
            }
        }
    }

    suspend fun delete(id: Long) = dao.delete(id)

    /** Sorrend mentése: a lista sorrendje lesz az új sortOrder. */
    suspend fun reorder(orderedIds: List<Long>) = db.withTransaction {
        val byId = dao.getAll().associateBy { it.id }
        dao.updateAll(orderedIds.mapIndexedNotNull { index, id -> byId[id]?.copy(sortOrder = index) })
    }
}

package ru.haykor.carmanager.core.data.local.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction
import kotlinx.coroutines.flow.Flow
import ru.haykor.carmanager.core.data.local.entity.service.ServiceCategoryEntity
import ru.haykor.carmanager.core.domain.ServiceCategoryId

enum class CategoryDeletionCheck {
    ALLOWED,
    IN_USE,
    LAST_CATEGORY,
    NOT_FOUND
}

@Dao
abstract class ServiceCategoryDao {

    @Insert
    abstract suspend fun insert(category: ServiceCategoryEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertAll(categories: List<ServiceCategoryEntity>)

    @Query("SELECT * FROM service_categories ORDER BY name COLLATE NOCASE")
    abstract fun observeAll(): Flow<List<ServiceCategoryEntity>>

    @Query("SELECT * FROM service_categories")
    abstract suspend fun getAll(): List<ServiceCategoryEntity>

    @Query("UPDATE service_categories SET name = :name WHERE id = :id")
    abstract suspend fun rename(id: ServiceCategoryId, name: String): Int

    @Query("SELECT COUNT(*) FROM service_categories")
    abstract suspend fun countAll(): Int

    @Query("SELECT EXISTS(SELECT 1 FROM service_categories WHERE id = :id)")
    abstract suspend fun exists(id: ServiceCategoryId): Boolean

    @Query("SELECT COUNT(*) FROM service_records WHERE categoryId = :id")
    abstract suspend fun countRecordsUsing(id: ServiceCategoryId): Int

    @Query("DELETE FROM service_categories WHERE id = :id")
    abstract suspend fun deleteById(id: ServiceCategoryId): Int

    @Transaction
    open suspend fun checkDeletionEligibility(id: ServiceCategoryId): CategoryDeletionCheck = when {
        !exists(id) -> CategoryDeletionCheck.NOT_FOUND
        countRecordsUsing(id) > 0 -> CategoryDeletionCheck.IN_USE
        countAll() <= 1 -> CategoryDeletionCheck.LAST_CATEGORY
        else -> CategoryDeletionCheck.ALLOWED
    }

    @Transaction
    open suspend fun deleteIfAllowed(id: ServiceCategoryId): CategoryDeletionCheck {
        val check = checkDeletionEligibility(id)
        if (check != CategoryDeletionCheck.ALLOWED) return check
        deleteById(id)
        return CategoryDeletionCheck.ALLOWED
    }
}

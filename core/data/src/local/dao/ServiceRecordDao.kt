package ru.haykor.carmanager.core.data.local.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Update
import kotlinx.coroutines.flow.Flow
import ru.haykor.carmanager.core.data.local.entity.service.AttachmentEntity
import ru.haykor.carmanager.core.data.local.entity.service.ServiceRecordEntity
import ru.haykor.carmanager.core.data.local.entity.service.ServiceRecordWithCategory
import ru.haykor.carmanager.core.data.model.MileageBoundsRow
import ru.haykor.carmanager.core.data.model.ServiceRecordUpdate
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceBundleId
import ru.haykor.carmanager.core.domain.ServiceRecordId

@Dao
abstract class ServiceRecordDao {

    @Insert
    abstract suspend fun insert(record: ServiceRecordEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertAll(records: List<ServiceRecordEntity>)

    @Insert
    abstract suspend fun insertAttachments(attachments: List<AttachmentEntity>)

    @Update(entity = ServiceRecordEntity::class)
    abstract suspend fun update(update: ServiceRecordUpdate)

    @Query("DELETE FROM service_records WHERE id = :id")
    abstract suspend fun delete(id: ServiceRecordId)

    @Query("DELETE FROM attachments WHERE recordId = :recordId")
    abstract suspend fun deleteAttachmentsByRecordId(recordId: ServiceRecordId)

    @Query("SELECT relativePath FROM attachments WHERE recordId IN (:ids)")
    abstract suspend fun getAttachmentPathsByRecordIds(ids: List<ServiceRecordId>): List<String>

    @Query("DELETE FROM service_records WHERE id IN (:ids)")
    abstract suspend fun deleteByIdsChunk(ids: List<ServiceRecordId>)

    @Transaction
    open suspend fun deleteByIdCollectingAttachments(id: ServiceRecordId): List<String> {
        val paths = getAttachmentPathsByRecordIds(listOf(id))
        delete(id)
        return paths
    }

    @Transaction
    open suspend fun deleteByIds(ids: Collection<ServiceRecordId>): List<String> {
        if (ids.isEmpty()) return emptyList()
        val paths = mutableListOf<String>()
        ids.chunked(DELETE_CHUNK_SIZE).forEach { chunk ->
            paths += getAttachmentPathsByRecordIds(chunk)
            deleteByIdsChunk(chunk)
        }
        return paths
    }

    @Query("UPDATE cars SET mileage = :mileage, mileageUpdatedAt = :mileageAt WHERE id = :carId")
    abstract suspend fun setCarMileage(carId: CarId, mileage: Long, mileageAt: Long): Int

    @Transaction
    open suspend fun insertWithCarMileage(
        record: ServiceRecordEntity,
        attachments: List<AttachmentEntity>,
        // null = leave the car as is
        newCarMileage: Long?,
        newCarMileageAt: Long?
    ) {
        insert(record)
        if (attachments.isNotEmpty()) {
            insertAttachments(attachments)
        }
        if (newCarMileage != null) {
            check(setCarMileage(record.carId, newCarMileage, checkNotNull(newCarMileageAt)) == 1) {
                "Car ${record.carId} not found"
            }
        }
    }

    @Transaction
    open suspend fun updateWithCarMileage(
        recordUpdate: ServiceRecordUpdate,
        attachments: List<AttachmentEntity>,
        // null = leave the car as is
        newCarMileage: Long?,
        newCarMileageAt: Long?
    ) {
        update(recordUpdate)
        deleteAttachmentsByRecordId(recordUpdate.id)
        if (attachments.isNotEmpty()) {
            insertAttachments(attachments)
        }
        if (newCarMileage != null) {
            check(setCarMileage(recordUpdate.carId, newCarMileage, checkNotNull(newCarMileageAt)) == 1) {
                "Car ${recordUpdate.carId} not found"
            }
        }
    }

    @Query(
        """
    SELECT
      (SELECT MAX(atMileage) FROM service_records
        WHERE carId = :carId AND date < :date
          AND (:excludeId IS NULL OR id != :excludeId)
          AND (:excludeBundleId IS NULL OR bundleId IS NULL OR bundleId != :excludeBundleId)) AS lower,
      (SELECT MIN(atMileage) FROM service_records
        WHERE carId = :carId AND date > :date
          AND (:excludeId IS NULL OR id != :excludeId)
          AND (:excludeBundleId IS NULL OR bundleId IS NULL OR bundleId != :excludeBundleId)) AS upper
    """
    )
    abstract suspend fun mileageBounds(
        carId: CarId,
        date: Long,
        excludeId: ServiceRecordId?,
        excludeBundleId: ServiceBundleId? = null
    ): MileageBoundsRow

    // excludeId нужен для Edit: запись не должна сравниваться сама с собой
    @Query(
        """
    SELECT MAX(date) FROM service_records
    WHERE carId = :carId
      AND (:excludeId IS NULL OR id != :excludeId)
      AND (:excludeBundleId IS NULL OR bundleId IS NULL OR bundleId != :excludeBundleId)
    """
    )
    abstract suspend fun latestDate(
        carId: CarId,
        excludeId: ServiceRecordId?,
        excludeBundleId: ServiceBundleId? = null
    ): Long?

    @Transaction
    @Query("SELECT * FROM service_records WHERE id = :id")
    abstract fun observeWithCategory(id: ServiceRecordId): Flow<ServiceRecordWithCategory?>

    @Transaction
    @Query("SELECT * FROM service_records WHERE carId = :carId ORDER BY date DESC")
    abstract fun observeByCar(carId: CarId): Flow<List<ServiceRecordWithCategory>>

    @Transaction
    @Query("SELECT * FROM service_records WHERE carId = :carId AND bundleId IS NULL ORDER BY date DESC, createdAt DESC")
    abstract fun observeStandaloneByCar(carId: CarId): Flow<List<ServiceRecordWithCategory>>

    @Query("SELECT * FROM service_records")
    abstract fun observeAll(): Flow<List<ServiceRecordEntity>>

    @Query("SELECT * FROM service_records")
    abstract suspend fun getAll(): List<ServiceRecordEntity>

    private companion object {
        const val DELETE_CHUNK_SIZE = 500
    }
}

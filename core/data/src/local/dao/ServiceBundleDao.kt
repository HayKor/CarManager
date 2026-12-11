package ru.haykor.carmanager.core.data.local.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Update
import kotlinx.coroutines.flow.Flow
import ru.haykor.carmanager.core.data.local.entity.service.AttachmentEntity
import ru.haykor.carmanager.core.data.local.entity.service.ServiceBundleEntity
import ru.haykor.carmanager.core.data.local.entity.service.ServiceBundleWithDetails
import ru.haykor.carmanager.core.data.local.entity.service.ServiceRecordEntity
import ru.haykor.carmanager.core.data.model.ServiceBundleUpdate
import ru.haykor.carmanager.core.data.model.ServiceRecordUpdate
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceBundleId
import ru.haykor.carmanager.core.domain.ServiceRecordId

@Dao
abstract class ServiceBundleDao {

    @Insert
    abstract suspend fun insertBundle(bundle: ServiceBundleEntity)

    @Update(entity = ServiceBundleEntity::class)
    abstract suspend fun updateBundle(update: ServiceBundleUpdate): Int

    @Insert
    abstract suspend fun insertRecords(records: List<ServiceRecordEntity>)

    @Update(entity = ServiceRecordEntity::class)
    abstract suspend fun updateRecord(update: ServiceRecordUpdate)

    @Insert
    abstract suspend fun insertAttachments(attachments: List<AttachmentEntity>)

    @Query("DELETE FROM attachments WHERE bundleId = :bundleId")
    abstract suspend fun deleteAttachmentsByBundleId(bundleId: ServiceBundleId)

    @Query("SELECT id FROM service_records WHERE bundleId = :bundleId")
    abstract suspend fun getRecordIdsByBundleId(bundleId: ServiceBundleId): List<ServiceRecordId>

    @Query("DELETE FROM service_records WHERE id IN (:ids)")
    abstract suspend fun deleteRecordsByIdsChunk(ids: List<ServiceRecordId>)

    @Query("DELETE FROM service_bundles WHERE id IN (:ids)")
    abstract suspend fun deleteBundlesByIdsChunk(ids: List<ServiceBundleId>)

    @Query("SELECT relativePath FROM attachments WHERE recordId IN (:ids)")
    abstract suspend fun getAttachmentPathsByRecordIds(ids: List<ServiceRecordId>): List<String>

    @Query(
        """
        SELECT relativePath FROM attachments
        WHERE bundleId IN (:ids)
           OR recordId IN (SELECT id FROM service_records WHERE bundleId IN (:ids))
        """
    )
    abstract suspend fun getAttachmentPathsByBundleIds(ids: List<ServiceBundleId>): List<String>

    @Query("UPDATE cars SET mileage = :mileage, mileageUpdatedAt = :mileageAt WHERE id = :carId")
    abstract suspend fun setCarMileage(carId: CarId, mileage: Long, mileageAt: Long): Int

    @Transaction
    open suspend fun insertBundleWithItems(
        bundle: ServiceBundleEntity,
        items: List<ServiceRecordEntity>,
        attachments: List<AttachmentEntity>,
        newCarMileage: Long?,
        newCarMileageAt: Long?
    ) {
        insertBundle(bundle)
        if (items.isNotEmpty()) {
            insertRecords(items)
        }
        if (attachments.isNotEmpty()) {
            insertAttachments(attachments)
        }
        if (newCarMileage != null) {
            check(setCarMileage(bundle.carId, newCarMileage, checkNotNull(newCarMileageAt)) == 1) {
                "Car ${bundle.carId} not found"
            }
        }
    }

    @Transaction
    open suspend fun updateBundleWithItems(
        bundleUpdate: ServiceBundleUpdate,
        itemsToUpdate: List<ServiceRecordUpdate>,
        itemsToInsert: List<ServiceRecordEntity>,
        attachments: List<AttachmentEntity>,
        newCarMileage: Long?,
        newCarMileageAt: Long?
    ): Boolean {
        if (updateBundle(bundleUpdate) == 0) return false

        val existingIds = getRecordIdsByBundleId(bundleUpdate.id).toSet()
        val keptIds = itemsToUpdate.mapTo(hashSetOf()) { it.id }
        val removedIds = existingIds - keptIds

        if (removedIds.isNotEmpty()) {
            removedIds.chunked(DELETE_CHUNK_SIZE).forEach { chunk ->
                deleteRecordsByIdsChunk(chunk)
            }
        }
        itemsToUpdate.forEach { updateRecord(it) }
        if (itemsToInsert.isNotEmpty()) {
            insertRecords(itemsToInsert)
        }

        deleteAttachmentsByBundleId(bundleUpdate.id)
        if (attachments.isNotEmpty()) {
            insertAttachments(attachments)
        }

        if (newCarMileage != null) {
            check(setCarMileage(bundleUpdate.carId, newCarMileage, checkNotNull(newCarMileageAt)) == 1) {
                "Car ${bundleUpdate.carId} not found"
            }
        }
        return true
    }

    @Transaction
    open suspend fun deleteByIds(ids: Collection<ServiceBundleId>): List<String> {
        if (ids.isEmpty()) return emptyList()
        val paths = mutableListOf<String>()
        ids.chunked(DELETE_CHUNK_SIZE).forEach { chunk ->
            paths += getAttachmentPathsByBundleIds(chunk)
            deleteBundlesByIdsChunk(chunk)
        }
        return paths
    }

    @Transaction
    open suspend fun deleteTimelineItems(
        recordIds: Collection<ServiceRecordId>,
        bundleIds: Collection<ServiceBundleId>
    ): List<String> {
        if (recordIds.isEmpty() && bundleIds.isEmpty()) return emptyList()
        val paths = mutableListOf<String>()
        recordIds.chunked(DELETE_CHUNK_SIZE).forEach { chunk ->
            paths += getAttachmentPathsByRecordIds(chunk)
            deleteRecordsByIdsChunk(chunk)
        }
        bundleIds.chunked(DELETE_CHUNK_SIZE).forEach { chunk ->
            paths += getAttachmentPathsByBundleIds(chunk)
            deleteBundlesByIdsChunk(chunk)
        }
        return paths
    }

    @Transaction
    @Query("SELECT * FROM service_bundles WHERE carId = :carId ORDER BY date DESC, createdAt DESC")
    abstract fun observeByCar(carId: CarId): Flow<List<ServiceBundleWithDetails>>

    @Transaction
    @Query("SELECT * FROM service_bundles WHERE id = :id")
    abstract fun observeById(id: ServiceBundleId): Flow<ServiceBundleWithDetails?>

    @Transaction
    @Query("SELECT * FROM service_bundles ORDER BY date DESC, createdAt DESC")
    abstract fun observeAll(): Flow<List<ServiceBundleWithDetails>>

    @Transaction
    @Query(
        """
        SELECT b.* FROM service_bundles b
        WHERE (:noCars = 1 OR b.carId IN (:carIds))
          AND (:from IS NULL OR b.date >= :from)
          AND (:to IS NULL OR b.date <= :to)
          AND (
            :noCats = 1 OR EXISTS (
              SELECT 1 FROM service_records sc
              WHERE sc.bundleId = b.id AND sc.categoryId IN (:categories)
            )
          )
          AND (
            (:t1 IS NULL AND :t2 IS NULL AND :t3 IS NULL AND :t4 IS NULL)
            OR (:t1 IS NOT NULL AND (
              b.rowid IN (SELECT rowid FROM bundles_fts WHERE bundles_fts MATCH :t1)
              OR EXISTS (
                SELECT 1 FROM service_records sr1
                WHERE sr1.bundleId = b.id
                  AND sr1.rowid IN (SELECT rowid FROM records_fts WHERE records_fts MATCH :t1)
              )
            ))
            OR (:t2 IS NOT NULL AND (
              b.rowid IN (SELECT rowid FROM bundles_fts WHERE bundles_fts MATCH :t2)
              OR EXISTS (
                SELECT 1 FROM service_records sr2
                WHERE sr2.bundleId = b.id
                  AND sr2.rowid IN (SELECT rowid FROM records_fts WHERE records_fts MATCH :t2)
              )
            ))
            OR (:t3 IS NOT NULL AND (
              b.rowid IN (SELECT rowid FROM bundles_fts WHERE bundles_fts MATCH :t3)
              OR EXISTS (
                SELECT 1 FROM service_records sr3
                WHERE sr3.bundleId = b.id
                  AND sr3.rowid IN (SELECT rowid FROM records_fts WHERE records_fts MATCH :t3)
              )
            ))
            OR (:t4 IS NOT NULL AND (
              b.rowid IN (SELECT rowid FROM bundles_fts WHERE bundles_fts MATCH :t4)
              OR EXISTS (
                SELECT 1 FROM service_records sr4
                WHERE sr4.bundleId = b.id
                  AND sr4.rowid IN (SELECT rowid FROM records_fts WHERE records_fts MATCH :t4)
              )
            ))
          )
        ORDER BY b.date DESC, b.createdAt DESC
        """
    )
    abstract fun searchBundles(
        t1: String?,
        t2: String?,
        t3: String?,
        t4: String?,
        noCars: Int,
        carIds: List<String>,
        noCats: Int,
        categories: List<String>,
        from: Long?,
        to: Long?
    ): Flow<List<ServiceBundleWithDetails>>

    private companion object {
        const val DELETE_CHUNK_SIZE = 500
    }
}

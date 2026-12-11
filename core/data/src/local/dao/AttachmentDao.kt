package ru.haykor.carmanager.core.data.local.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import ru.haykor.carmanager.core.data.local.entity.service.AttachmentEntity
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceBundleId
import ru.haykor.carmanager.core.domain.ServiceRecordId

@Dao
interface AttachmentDao {

    @Insert
    suspend fun insertAll(attachments: List<AttachmentEntity>)

    @Query("DELETE FROM attachments WHERE recordId = :recordId")
    suspend fun deleteByRecordId(recordId: ServiceRecordId)

    @Query("DELETE FROM attachments WHERE bundleId = :bundleId")
    suspend fun deleteByBundleId(bundleId: ServiceBundleId)

    @Query("SELECT relativePath FROM attachments WHERE recordId IN (:recordIds)")
    suspend fun getPathsByRecordIds(recordIds: List<ServiceRecordId>): List<String>

    @Query(
        """
        SELECT relativePath FROM attachments
        WHERE bundleId IN (:bundleIds)
           OR recordId IN (SELECT id FROM service_records WHERE bundleId IN (:bundleIds))
        """
    )
    suspend fun getPathsByBundleIds(bundleIds: List<ServiceBundleId>): List<String>

    @Query(
        """
        SELECT a.relativePath FROM attachments a
        LEFT JOIN service_records sr ON sr.id = a.recordId
        LEFT JOIN service_bundles sb ON sb.id = a.bundleId
        WHERE sr.carId = :carId OR sb.carId = :carId
        """
    )
    suspend fun getAllPathsByCarId(carId: CarId): List<String>
}

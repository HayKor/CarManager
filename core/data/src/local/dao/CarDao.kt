package ru.haykor.carmanager.core.data.local.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Update
import kotlinx.coroutines.flow.Flow
import ru.haykor.carmanager.core.data.local.entity.car.CarEntity
import ru.haykor.carmanager.core.data.local.entity.car.CarWithRecords
import ru.haykor.carmanager.core.data.model.CarRecordSearchRow
import ru.haykor.carmanager.core.data.model.CarUpdate
import ru.haykor.carmanager.core.domain.CarId

@Dao
abstract class CarDao {
    @Query("SELECT * FROM cars WHERE id = :id")
    abstract fun observeCar(id: CarId): Flow<CarEntity?>

    @Query("SELECT * FROM cars ORDER BY createdAt")
    abstract fun observeCars(): Flow<List<CarEntity>>

    @Query("SELECT * FROM cars WHERE id = :id")
    abstract suspend fun get(id: CarId): CarEntity?

    @Query("SELECT * FROM cars ORDER BY createdAt")
    abstract suspend fun getAll(): List<CarEntity>

    @Query("UPDATE cars SET mileage = :mileage, mileageUpdatedAt = :at, updatedAt = :at WHERE id = :id")
    abstract suspend fun updateMileage(id: CarId, mileage: Long, at: Long): Int

    @Transaction
    @Query("SELECT * FROM cars WHERE id = :carId")
    abstract fun observeCarWithRecords(carId: CarId): Flow<CarWithRecords?>

    @Transaction
    @Query("SELECT * FROM cars")
    abstract fun observeAllWithRecords(): Flow<List<CarWithRecords>>

    @Query(
        """
        SELECT cars.*
        FROM cars
        JOIN cars_fts ON cars.rowid = cars_fts.rowid
        WHERE cars_fts MATCH :sanitizedQuery
        """
    )
    abstract fun searchCars(sanitizedQuery: String): Flow<List<CarEntity>>

    @Query(
        """
        SELECT
          c.id AS car_id, c.brand AS car_brand, c.model AS car_model, c.year AS car_year,
          c.note AS car_note, c.vin AS car_vin, c.plateCountry AS car_plateCountry,
          c.plate AS car_plate, c.mileage AS car_mileage, c.photoUri AS car_photoUri,
          c.createdAt AS car_createdAt, c.updatedAt AS car_updatedAt,
          c.mileageUpdatedAt AS car_mileageUpdatedAt,
          r.id AS record_id, r.carId AS record_carId, r.atMileage AS record_atMileage,
          r.price AS record_price, r.categoryId AS record_categoryId, r.note AS record_note,
          r.date AS record_date,
          r.createdAt AS record_createdAt, r.updatedAt AS record_updatedAt,
          sc.name AS record_categoryName
        FROM cars c
        LEFT JOIN service_records r
          ON r.carId = c.id
          AND r.bundleId IS NULL
          AND (:noCats = 1 OR r.categoryId IN (:categories))
          AND (:from IS NULL OR r.date >= :from)
          AND (:to IS NULL OR r.date <= :to)
          AND (
            (:t1 IS NULL AND :t2 IS NULL AND :t3 IS NULL AND :t4 IS NULL)
            OR (:t1 IS NOT NULL AND r.rowid IN (SELECT rowid FROM records_fts WHERE records_fts MATCH :t1))
            OR (:t2 IS NOT NULL AND r.rowid IN (SELECT rowid FROM records_fts WHERE records_fts MATCH :t2))
            OR (:t3 IS NOT NULL AND r.rowid IN (SELECT rowid FROM records_fts WHERE records_fts MATCH :t3))
            OR (:t4 IS NOT NULL AND r.rowid IN (SELECT rowid FROM records_fts WHERE records_fts MATCH :t4))
          )
        LEFT JOIN service_categories sc ON sc.id = r.categoryId
        WHERE (:t1 IS NULL OR (
          c.rowid IN (SELECT rowid FROM cars_fts WHERE cars_fts MATCH :t1)
          OR EXISTS (
            SELECT 1 FROM service_records r1
            WHERE r1.carId = c.id
              AND r1.bundleId IS NULL
              AND r1.rowid IN (SELECT rowid FROM records_fts WHERE records_fts MATCH :t1)
              AND (:noCats = 1 OR r1.categoryId IN (:categories))
              AND (:from IS NULL OR r1.date >= :from)
              AND (:to IS NULL OR r1.date <= :to)
          )
          OR EXISTS (
            SELECT 1 FROM service_bundles b1
            WHERE b1.carId = c.id
              AND (
                b1.rowid IN (SELECT rowid FROM bundles_fts WHERE bundles_fts MATCH :t1)
                OR EXISTS (
                  SELECT 1 FROM service_records br1
                  WHERE br1.bundleId = b1.id
                    AND br1.rowid IN (SELECT rowid FROM records_fts WHERE records_fts MATCH :t1)
                )
              )
              AND (
                :noCats = 1 OR EXISTS (
                  SELECT 1 FROM service_records bc1
                  WHERE bc1.bundleId = b1.id AND bc1.categoryId IN (:categories)
                )
              )
              AND (:from IS NULL OR b1.date >= :from)
              AND (:to IS NULL OR b1.date <= :to)
          )
        ))
        AND (:t2 IS NULL OR (
          c.rowid IN (SELECT rowid FROM cars_fts WHERE cars_fts MATCH :t2)
          OR EXISTS (
            SELECT 1 FROM service_records r2
            WHERE r2.carId = c.id
              AND r2.bundleId IS NULL
              AND r2.rowid IN (SELECT rowid FROM records_fts WHERE records_fts MATCH :t2)
              AND (:noCats = 1 OR r2.categoryId IN (:categories))
              AND (:from IS NULL OR r2.date >= :from)
              AND (:to IS NULL OR r2.date <= :to)
          )
          OR EXISTS (
            SELECT 1 FROM service_bundles b2
            WHERE b2.carId = c.id
              AND (
                b2.rowid IN (SELECT rowid FROM bundles_fts WHERE bundles_fts MATCH :t2)
                OR EXISTS (
                  SELECT 1 FROM service_records br2
                  WHERE br2.bundleId = b2.id
                    AND br2.rowid IN (SELECT rowid FROM records_fts WHERE records_fts MATCH :t2)
                )
              )
              AND (
                :noCats = 1 OR EXISTS (
                  SELECT 1 FROM service_records bc2
                  WHERE bc2.bundleId = b2.id AND bc2.categoryId IN (:categories)
                )
              )
              AND (:from IS NULL OR b2.date >= :from)
              AND (:to IS NULL OR b2.date <= :to)
          )
        ))
        AND (:t3 IS NULL OR (
          c.rowid IN (SELECT rowid FROM cars_fts WHERE cars_fts MATCH :t3)
          OR EXISTS (
            SELECT 1 FROM service_records r3
            WHERE r3.carId = c.id
              AND r3.bundleId IS NULL
              AND r3.rowid IN (SELECT rowid FROM records_fts WHERE records_fts MATCH :t3)
              AND (:noCats = 1 OR r3.categoryId IN (:categories))
              AND (:from IS NULL OR r3.date >= :from)
              AND (:to IS NULL OR r3.date <= :to)
          )
          OR EXISTS (
            SELECT 1 FROM service_bundles b3
            WHERE b3.carId = c.id
              AND (
                b3.rowid IN (SELECT rowid FROM bundles_fts WHERE bundles_fts MATCH :t3)
                OR EXISTS (
                  SELECT 1 FROM service_records br3
                  WHERE br3.bundleId = b3.id
                    AND br3.rowid IN (SELECT rowid FROM records_fts WHERE records_fts MATCH :t3)
                )
              )
              AND (
                :noCats = 1 OR EXISTS (
                  SELECT 1 FROM service_records bc3
                  WHERE bc3.bundleId = b3.id AND bc3.categoryId IN (:categories)
                )
              )
              AND (:from IS NULL OR b3.date >= :from)
              AND (:to IS NULL OR b3.date <= :to)
          )
        ))
        AND (:t4 IS NULL OR (
          c.rowid IN (SELECT rowid FROM cars_fts WHERE cars_fts MATCH :t4)
          OR EXISTS (
            SELECT 1 FROM service_records r4
            WHERE r4.carId = c.id
              AND r4.bundleId IS NULL
              AND r4.rowid IN (SELECT rowid FROM records_fts WHERE records_fts MATCH :t4)
              AND (:noCats = 1 OR r4.categoryId IN (:categories))
              AND (:from IS NULL OR r4.date >= :from)
              AND (:to IS NULL OR r4.date <= :to)
          )
          OR EXISTS (
            SELECT 1 FROM service_bundles b4
            WHERE b4.carId = c.id
              AND (
                b4.rowid IN (SELECT rowid FROM bundles_fts WHERE bundles_fts MATCH :t4)
                OR EXISTS (
                  SELECT 1 FROM service_records br4
                  WHERE br4.bundleId = b4.id
                    AND br4.rowid IN (SELECT rowid FROM records_fts WHERE records_fts MATCH :t4)
                )
              )
              AND (
                :noCats = 1 OR EXISTS (
                  SELECT 1 FROM service_records bc4
                  WHERE bc4.bundleId = b4.id AND bc4.categoryId IN (:categories)
                )
              )
              AND (:from IS NULL OR b4.date >= :from)
              AND (:to IS NULL OR b4.date <= :to)
          )
        ))
        AND (:noCars = 1 OR c.id IN (:carIds))
        AND (
          (:noCats = 1 AND :from IS NULL AND :to IS NULL)
          OR r.id IS NOT NULL
          OR EXISTS (
            SELECT 1 FROM service_bundles bf
            WHERE bf.carId = c.id
              AND (
                :noCats = 1 OR EXISTS (
                  SELECT 1 FROM service_records bfc
                  WHERE bfc.bundleId = bf.id AND bfc.categoryId IN (:categories)
                )
              )
              AND (:from IS NULL OR bf.date >= :from)
              AND (:to IS NULL OR bf.date <= :to)
          )
        )
        ORDER BY c.createdAt, c.id, r.date DESC
        """
    )
    abstract fun searchCarsAndRecords(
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
    ): Flow<List<CarRecordSearchRow>>

    @Insert
    abstract suspend fun insert(entity: CarEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertAll(entities: List<CarEntity>)

    @Query("SELECT EXISTS(SELECT 1 FROM cars LIMIT 1)")
    abstract suspend fun hasAny(): Boolean

    @Update(entity = CarEntity::class)
    abstract suspend fun update(update: CarUpdate)

    @Query("SELECT photoUri FROM cars WHERE id = :id")
    abstract suspend fun getPhotoUri(id: CarId): String?

    @Query(
        """
        SELECT a.relativePath FROM attachments a
        LEFT JOIN service_records sr ON sr.id = a.recordId
        LEFT JOIN service_bundles sb ON sb.id = a.bundleId
        WHERE sr.carId = :carId OR sb.carId = :carId
        """
    )
    abstract suspend fun getAllAttachmentPathsForCar(carId: CarId): List<String>

    @Query("DELETE FROM cars WHERE id = :id")
    abstract suspend fun delete(id: CarId)

    @Transaction
    open suspend fun deleteCarCollectingAttachments(id: CarId): List<String> {
        val carPhoto = getPhotoUri(id)
        val attachmentPaths = getAllAttachmentPathsForCar(id)
        delete(id)
        return listOfNotNull(carPhoto) + attachmentPaths
    }
}

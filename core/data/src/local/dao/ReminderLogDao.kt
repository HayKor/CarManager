package ru.haykor.carmanager.core.data.local.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction
import kotlinx.coroutines.flow.Flow
import ru.haykor.carmanager.core.data.local.entity.reminder.ReminderLogEntity
import ru.haykor.carmanager.core.data.local.entity.reminder.ReminderSnoozeEntity
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceCategoryId

@Dao
abstract class ReminderLogDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertLogs(logs: List<ReminderLogEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertSnooze(snooze: ReminderSnoozeEntity)

    @Query("DELETE FROM reminder_logs WHERE carId = :carId AND categoryId = :categoryId")
    abstract suspend fun deleteLog(carId: CarId, categoryId: ServiceCategoryId): Int

    @Query("DELETE FROM reminder_snoozes WHERE carId = :carId")
    abstract suspend fun clearSnooze(carId: CarId): Int

    @Query("SELECT * FROM reminder_logs")
    abstract suspend fun getAllLogs(): List<ReminderLogEntity>

    @Query("SELECT * FROM reminder_snoozes")
    abstract suspend fun getAllSnoozes(): List<ReminderSnoozeEntity>

    @Query("SELECT until FROM reminder_snoozes WHERE carId = :carId")
    abstract fun observeSnoozedUntil(carId: CarId): Flow<Long?>

    @Transaction
    open suspend fun apply(
        logUpserts: List<ReminderLogEntity>,
        logDeletes: List<Pair<CarId, ServiceCategoryId>>,
        snoozeClears: List<CarId>
    ) {
        upsertLogs(logUpserts)
        logDeletes.forEach { (carId, categoryId) -> deleteLog(carId, categoryId) }
        snoozeClears.forEach { clearSnooze(it) }
    }
}

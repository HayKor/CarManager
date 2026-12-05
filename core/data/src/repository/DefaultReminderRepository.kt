package ru.haykor.carmanager.core.data.repository

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import ru.haykor.carmanager.core.data.local.dao.CarDao
import ru.haykor.carmanager.core.data.local.dao.ReminderLogDao
import ru.haykor.carmanager.core.data.local.dao.ReminderRuleDao
import ru.haykor.carmanager.core.data.local.dao.ServiceCategoryDao
import ru.haykor.carmanager.core.data.local.dao.ServiceRecordDao
import ru.haykor.carmanager.core.data.local.entity.reminder.ReminderSnoozeEntity
import ru.haykor.carmanager.core.data.mapper.toDomain
import ru.haykor.carmanager.core.data.mapper.toEntity
import ru.haykor.carmanager.core.data.safeCall
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.model.ReminderPlan
import ru.haykor.carmanager.core.domain.model.ReminderSnapshot
import ru.haykor.carmanager.core.domain.repository.ReminderRepository
import ru.haykor.carmanager.core.result.DataResult
import ru.haykor.carmanager.core.result.EmptyResult

@Inject
@ContributesBinding(AppScope::class)
class DefaultReminderRepository(
    private val carDao: CarDao,
    private val recordDao: ServiceRecordDao,
    private val categoryDao: ServiceCategoryDao,
    private val ruleDao: ReminderRuleDao,
    private val logDao: ReminderLogDao
) : ReminderRepository {

    override suspend fun loadSnapshot(): DataResult<ReminderSnapshot, DataError> = safeCall {
        ReminderSnapshot(
            cars = carDao.getAll().map { it.toDomain() },
            records = recordDao.getAll().map { it.toDomain() },
            categories = categoryDao.getAll().map { it.toDomain() },
            rules = ruleDao.getAllCategoryRules().map { it.toDomain() } +
                ruleDao.getAllCarRules().map { it.toDomain() },
            logs = logDao.getAllLogs().map { it.toDomain() },
            snoozes = logDao.getAllSnoozes().map { it.toDomain() }
        )
    }

    override suspend fun apply(plan: ReminderPlan): EmptyResult<DataError> = safeCall {
        logDao.apply(
            logUpserts = plan.logUpserts.map { it.toEntity() },
            logDeletes = plan.logDeletes,
            snoozeClears = plan.snoozeClears
        )
    }

    override suspend fun snooze(carId: CarId, until: Long): EmptyResult<DataError> = safeCall {
        logDao.upsertSnooze(ReminderSnoozeEntity(carId = carId, until = until))
    }

    override fun observeSnoozedUntil(carId: CarId): Flow<Long?> =
        logDao.observeSnoozedUntil(carId).distinctUntilChanged()
}

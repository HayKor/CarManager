package ru.haykor.carmanager.core.data.repository

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import ru.haykor.carmanager.core.data.local.AppDatabase
import ru.haykor.carmanager.core.data.local.BundledSqliteNative
import ru.haykor.carmanager.core.data.local.entity.car.CarEntity
import ru.haykor.carmanager.core.data.local.entity.reminder.ReminderCarRuleEntity
import ru.haykor.carmanager.core.data.local.entity.reminder.ReminderCategoryRuleEntity
import ru.haykor.carmanager.core.data.local.entity.reminder.ReminderLogEntity
import ru.haykor.carmanager.core.data.local.entity.reminder.ReminderSnoozeEntity
import ru.haykor.carmanager.core.data.local.entity.service.ServiceCategoryEntity
import ru.haykor.carmanager.core.data.local.entity.service.ServiceRecordEntity
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.model.ReminderLevel
import ru.haykor.carmanager.core.domain.model.ReminderLog
import ru.haykor.carmanager.core.domain.model.ReminderPlan
import ru.haykor.carmanager.core.domain.model.ReminderRule
import ru.haykor.carmanager.core.domain.model.ReminderSnapshot
import ru.haykor.carmanager.core.domain.model.ReminderSnooze
import ru.haykor.carmanager.core.result.DataResult
import kotlin.test.assertEquals
import kotlin.test.assertIs

class DefaultReminderRepositoryTest {

    private lateinit var database: AppDatabase
    private lateinit var repository: DefaultReminderRepository
    private val carId = CarId.random()
    private val categoryId = ServiceCategoryId.random()
    private val otherCategoryId = ServiceCategoryId.random()

    @Before
    fun setUp() {
        BundledSqliteNative.install()
        database = Room.inMemoryDatabaseBuilder<AppDatabase>()
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()
        repository = DefaultReminderRepository(
            carDao = database.carDao(),
            recordDao = database.serviceRecordDao(),
            categoryDao = database.serviceCategoryDao(),
            ruleDao = database.reminderRuleDao(),
            logDao = database.reminderLogDao()
        )
        runBlocking {
            database.serviceCategoryDao().insertAll(
                listOf(
                    ServiceCategoryEntity(id = categoryId, name = "Oil Change"),
                    ServiceCategoryEntity(id = otherCategoryId, name = "Brake Service")
                )
            )
            database.carDao().insert(car())
        }
    }

    @After
    fun tearDown() = runBlocking {
        database.close()
    }

    @Test
    fun loadSnapshotReturnsAllSixCollections() = runBlocking {
        val record = insertRecord(categoryId)
        database.reminderRuleDao().upsertCategoryRule(
            ReminderCategoryRuleEntity(categoryId, intervalKm = 10_000, intervalMonths = 6, enabled = true)
        )
        database.reminderRuleDao().upsertCarRule(
            ReminderCarRuleEntity(carId, otherCategoryId, intervalKm = 5_000, intervalMonths = 3, enabled = true)
        )
        database.reminderLogDao().upsertLogs(
            listOf(ReminderLogEntity(carId, categoryId, record.id, ReminderLevel.SOON.name))
        )
        database.reminderLogDao().upsertSnooze(ReminderSnoozeEntity(carId, until = 999))

        val snapshot = requireSuccess(repository.loadSnapshot())

        assertEquals(listOf(carId), snapshot.cars.map { it.id })
        assertEquals(listOf(record.id), snapshot.records.map { it.id })
        assertEquals(setOf("Oil Change", "Brake Service"), snapshot.categories.map { it.name }.toSet())
        assertEquals(
            setOf(
                ReminderRule(categoryId, null, intervalKm = 10_000, intervalMonths = 6, enabled = true),
                ReminderRule(otherCategoryId, carId, intervalKm = 5_000, intervalMonths = 3, enabled = true)
            ),
            snapshot.rules.toSet()
        )
        assertEquals(
            listOf(ReminderLog(carId, categoryId, record.id, ReminderLevel.SOON)),
            snapshot.logs
        )
        assertEquals(listOf(ReminderSnooze(carId, until = 999)), snapshot.snoozes)
    }

    @Test
    fun applyUpsertsLogDeletesLogAndClearsSnooze() = runBlocking {
        val anchor = insertRecord(categoryId)
        val otherAnchor = insertRecord(otherCategoryId)
        database.reminderLogDao().upsertLogs(
            listOf(ReminderLogEntity(carId, categoryId, anchor.id, ReminderLevel.OK.name))
        )
        database.reminderLogDao().upsertSnooze(ReminderSnoozeEntity(carId, until = 111))

        val upsert = ReminderLog(carId, otherCategoryId, otherAnchor.id, ReminderLevel.OVERDUE)
        val plan = ReminderPlan(
            notifications = emptyList(),
            cancelCarIds = emptyList(),
            logUpserts = listOf(upsert),
            logDeletes = listOf(carId to categoryId),
            snoozeClears = listOf(carId)
        )

        assertSuccess(repository.apply(plan))

        val snapshot = requireSuccess(repository.loadSnapshot())
        assertEquals(listOf(upsert), snapshot.logs)
        assertEquals(emptyList(), snapshot.snoozes)
    }

    @Test
    fun snoozePersistsAndReplacesTimestamp() = runBlocking {
        assertSuccess(repository.snooze(carId, until = 1_000))
        assertEquals(listOf(ReminderSnooze(carId, until = 1_000)), requireSuccess(repository.loadSnapshot()).snoozes)

        assertSuccess(repository.snooze(carId, until = 2_000))
        assertEquals(listOf(ReminderSnooze(carId, until = 2_000)), requireSuccess(repository.loadSnapshot()).snoozes)
    }

    @Test
    fun observeSnoozedUntilReadsAndClearsOnlyTheSelectedCar() = runBlocking {
        withTimeout(5_000) {
            val otherCarId = CarId.random()
            database.carDao().insert(car().copy(id = otherCarId))
            val deadlines = Channel<Long?>(Channel.UNLIMITED)
            val observer = launch {
                repository.observeSnoozedUntil(carId).collect { deadlines.send(it) }
            }
            try {
                assertEquals(null, deadlines.receive())
                assertSuccess(repository.snooze(otherCarId, until = 900))
                assertSuccess(repository.snooze(carId, until = 1_000))
                assertEquals(1_000L, deadlines.receive())

                assertSuccess(
                    repository.apply(
                        ReminderPlan(
                            notifications = emptyList(),
                            cancelCarIds = emptyList(),
                            logUpserts = emptyList(),
                            logDeletes = emptyList(),
                            snoozeClears = listOf(carId)
                        )
                    )
                )
                assertEquals(null, deadlines.receive())
                assertEquals(900L, repository.observeSnoozedUntil(otherCarId).first())
            } finally {
                observer.cancel()
            }
        }
    }

    @Test
    fun applyRollsBackWholePlanWhenALogInsertFails() = runBlocking {
        val record = insertRecord(categoryId)
        val existing = ReminderLogEntity(carId, categoryId, record.id, ReminderLevel.OK.name)
        database.reminderLogDao().upsertLogs(listOf(existing))
        database.reminderLogDao().upsertSnooze(ReminderSnoozeEntity(carId, until = 100))

        val broken = ReminderLog(carId, otherCategoryId, ServiceRecordId.random(), ReminderLevel.OVERDUE)
        val plan = ReminderPlan(
            notifications = emptyList(),
            cancelCarIds = emptyList(),
            logUpserts = listOf(
                ReminderLog(carId, otherCategoryId, record.id, ReminderLevel.SOON),
                broken
            ),
            logDeletes = listOf(carId to categoryId),
            snoozeClears = listOf(carId)
        )

        assertEquals(DataResult.Failure(DataError.Local.Unknown), repository.apply(plan))
        assertEquals(listOf(existing), database.reminderLogDao().getAllLogs())
        assertEquals(listOf(ReminderSnoozeEntity(carId, until = 100)), database.reminderLogDao().getAllSnoozes())
    }

    private fun requireSuccess(result: DataResult<ReminderSnapshot, DataError>): ReminderSnapshot =
        assertIs<DataResult.Success<ReminderSnapshot>>(result).data

    private fun assertSuccess(result: DataResult<Unit, DataError>) {
        assertIs<DataResult.Success<Unit>>(result)
    }

    private fun car() = CarEntity(
        id = carId,
        brand = "Toyota",
        model = "Camry",
        year = 2020,
        note = null,
        vin = null,
        plateCountry = null,
        plate = null,
        mileage = 20_000,
        photoUri = null,
        createdAt = 1,
        updatedAt = 1
    )

    private suspend fun insertRecord(categoryId: ServiceCategoryId): ServiceRecordEntity {
        val entity = ServiceRecordEntity(
            id = ServiceRecordId.random(),
            carId = carId,
            atMileage = 20_000,
            price = null,
            categoryId = categoryId,
            note = null,
            photoUri = null,
            date = 1,
            createdAt = 1,
            updatedAt = 1
        )
        database.serviceRecordDao().insert(entity)
        return entity
    }
}

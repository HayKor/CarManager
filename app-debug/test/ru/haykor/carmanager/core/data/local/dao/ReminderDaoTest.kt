package ru.haykor.carmanager.core.data.local.dao

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ReminderDaoTest {

    private lateinit var database: AppDatabase
    private lateinit var ruleDao: ReminderRuleDao
    private lateinit var logDao: ReminderLogDao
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
        ruleDao = database.reminderRuleDao()
        logDao = database.reminderLogDao()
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
    fun categoryRuleInsertIsIdempotentAndUpsertReplaces() = runBlocking {
        val original = ReminderCategoryRuleEntity(categoryId, intervalKm = 10_000, intervalMonths = 6, enabled = true)

        ruleDao.insertCategoryIfAbsent(original)
        ruleDao.insertCategoryIfAbsent(
            ReminderCategoryRuleEntity(categoryId, intervalKm = 1, intervalMonths = 1, enabled = false)
        )

        assertEquals(listOf(original), ruleDao.observeCategoryRules().first())
        assertEquals(listOf(original), ruleDao.getAllCategoryRules())

        val edited = ReminderCategoryRuleEntity(categoryId, intervalKm = 20_000, intervalMonths = 12, enabled = false)
        ruleDao.upsertCategoryRule(edited)

        assertEquals(listOf(edited), ruleDao.observeCategoryRules().first())
    }

    @Test
    fun carRuleUpsertObserveAndDelete() = runBlocking {
        val rule = ReminderCarRuleEntity(carId, categoryId, intervalKm = 5_000, intervalMonths = 3, enabled = true)
        ruleDao.upsertCarRule(rule)

        assertEquals(listOf(rule), ruleDao.observeCarRules().first())

        val edited = rule.copy(intervalKm = 7_500, enabled = false)
        ruleDao.upsertCarRule(edited)

        assertEquals(listOf(edited), ruleDao.getAllCarRules())

        ruleDao.deleteCarRule(carId, categoryId)

        assertTrue(ruleDao.observeCarRules().first().isEmpty())
    }

    @Test
    fun applyUpsertsDeletesAndClearsSnoozesAtomically() = runBlocking {
        val record = record()
        database.serviceRecordDao().insert(record)
        logDao.upsertLogs(listOf(log(categoryId, record.id, "OK")))
        logDao.upsertSnooze(ReminderSnoozeEntity(carId, until = 100))

        logDao.apply(
            logUpserts = listOf(log(otherCategoryId, record.id, "OVERDUE")),
            logDeletes = listOf(carId to categoryId),
            snoozeClears = listOf(carId)
        )

        assertEquals(listOf(log(otherCategoryId, record.id, "OVERDUE")), logDao.getAllLogs())
        assertTrue(logDao.getAllSnoozes().isEmpty())
    }

    @Test
    fun applyRollsBackWhenAnUpsertFails() = runBlocking {
        val record = record()
        database.serviceRecordDao().insert(record)
        val existing = log(categoryId, record.id, "OK")
        logDao.upsertLogs(listOf(existing))
        logDao.upsertSnooze(ReminderSnoozeEntity(carId, until = 100))

        val failure = runCatching {
            logDao.apply(
                logUpserts = listOf(
                    log(otherCategoryId, record.id, "SOON"),
                    log(otherCategoryId, ServiceRecordId.random(), "OVERDUE")
                ),
                logDeletes = listOf(carId to categoryId),
                snoozeClears = listOf(carId)
            )
        }

        assertTrue(failure.isFailure)
        assertEquals(listOf(existing), logDao.getAllLogs())
        assertEquals(listOf(ReminderSnoozeEntity(carId, until = 100)), logDao.getAllSnoozes())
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

    private fun record() = ServiceRecordEntity(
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

    private fun log(categoryId: ServiceCategoryId, anchorRecordId: ServiceRecordId, level: String) =
        ReminderLogEntity(
            carId = carId,
            categoryId = categoryId,
            anchorRecordId = anchorRecordId,
            lastLevel = level
        )
}

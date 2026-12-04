package ru.haykor.carmanager.core.data.repository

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
import ru.haykor.carmanager.core.data.local.dao.ReminderRuleDao
import ru.haykor.carmanager.core.data.local.entity.car.CarEntity
import ru.haykor.carmanager.core.data.local.entity.reminder.ReminderCategoryRuleEntity
import ru.haykor.carmanager.core.data.local.entity.service.ServiceCategoryEntity
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.model.ReminderRule
import ru.haykor.carmanager.core.result.DataResult
import kotlin.test.assertEquals
import kotlin.test.assertIs

class DefaultReminderRuleRepositoryTest {

    private lateinit var database: AppDatabase
    private lateinit var ruleDao: ReminderRuleDao
    private lateinit var repository: DefaultReminderRuleRepository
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
        repository = DefaultReminderRuleRepository(ruleDao)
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
    fun setCategoryRuleUpsertsAndObserves() = runBlocking {
        assertSuccess(repository.setCategoryRule(categoryId, intervalKm = 10_000, intervalMonths = 6, enabled = true))

        assertEquals(
            listOf(ReminderRule(categoryId, null, intervalKm = 10_000, intervalMonths = 6, enabled = true)),
            repository.observeRules().first()
        )

        assertSuccess(repository.setCategoryRule(categoryId, intervalKm = 20_000, intervalMonths = 12, enabled = false))

        assertEquals(
            listOf(ReminderRule(categoryId, null, intervalKm = 20_000, intervalMonths = 12, enabled = false)),
            repository.observeRules().first()
        )
    }

    @Test
    fun secondCategoryRuleForTheSameCategoryDoesNotDuplicate() = runBlocking {
        assertSuccess(repository.setCategoryRule(categoryId, intervalKm = 10_000, intervalMonths = 6, enabled = true))
        assertSuccess(repository.setCategoryRule(categoryId, intervalKm = 20_000, intervalMonths = 12, enabled = true))
        // Seeding uses an IGNORE insert and must not duplicate an existing rule either.
        ruleDao.insertCategoryIfAbsent(
            ReminderCategoryRuleEntity(categoryId, intervalKm = 1, intervalMonths = 1, enabled = false)
        )

        assertEquals(1, ruleDao.getAllCategoryRules().size)
        assertEquals(
            listOf(ReminderRule(categoryId, null, intervalKm = 20_000, intervalMonths = 12, enabled = true)),
            repository.observeRules().first()
        )
    }

    @Test
    fun setCarRuleUpsertsAndObserves() = runBlocking {
        assertSuccess(repository.setCarRule(carId, categoryId, intervalKm = 5_000, intervalMonths = 3, enabled = true))

        assertEquals(
            listOf(ReminderRule(categoryId, carId, intervalKm = 5_000, intervalMonths = 3, enabled = true)),
            repository.observeRules().first()
        )

        assertSuccess(repository.setCarRule(carId, categoryId, intervalKm = 7_500, intervalMonths = 4, enabled = false))

        assertEquals(
            listOf(ReminderRule(categoryId, carId, intervalKm = 7_500, intervalMonths = 4, enabled = false)),
            repository.observeRules().first()
        )
    }

    @Test
    fun clearCarRuleRemovesOnlyTheCarOverride() = runBlocking {
        assertSuccess(repository.setCategoryRule(categoryId, intervalKm = 10_000, intervalMonths = 6, enabled = true))
        assertSuccess(repository.setCarRule(carId, categoryId, intervalKm = 5_000, intervalMonths = 3, enabled = true))

        assertSuccess(repository.clearCarRule(carId, categoryId))

        assertEquals(
            listOf(ReminderRule(categoryId, null, intervalKm = 10_000, intervalMonths = 6, enabled = true)),
            repository.observeRules().first()
        )
    }

    @Test
    fun observeRulesEmitsBothScopes() = runBlocking {
        assertSuccess(repository.setCategoryRule(categoryId, intervalKm = 10_000, intervalMonths = 6, enabled = true))
        assertSuccess(
            repository.setCategoryRule(otherCategoryId, intervalKm = 15_000, intervalMonths = 12, enabled = true)
        )
        assertSuccess(repository.setCarRule(carId, categoryId, intervalKm = 5_000, intervalMonths = 3, enabled = false))

        assertEquals(
            setOf(
                ReminderRule(categoryId, null, intervalKm = 10_000, intervalMonths = 6, enabled = true),
                ReminderRule(otherCategoryId, null, intervalKm = 15_000, intervalMonths = 12, enabled = true),
                ReminderRule(categoryId, carId, intervalKm = 5_000, intervalMonths = 3, enabled = false)
            ),
            repository.observeRules().first().toSet()
        )
    }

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
}

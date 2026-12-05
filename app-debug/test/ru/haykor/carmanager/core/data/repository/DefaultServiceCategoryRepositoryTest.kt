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
import ru.haykor.carmanager.core.data.local.entity.car.CarEntity
import ru.haykor.carmanager.core.data.local.entity.reminder.ReminderCategoryRuleEntity
import ru.haykor.carmanager.core.data.local.entity.service.ServiceCategoryEntity
import ru.haykor.carmanager.core.data.local.entity.service.ServiceRecordEntity
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.core.domain.error.CategoryError
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.model.ServiceCategory
import ru.haykor.carmanager.core.result.DataResult
import kotlin.test.assertEquals
import kotlin.test.assertIs

class DefaultServiceCategoryRepositoryTest {

    private lateinit var database: AppDatabase
    private lateinit var repository: DefaultServiceCategoryRepository
    private val oilId = ServiceCategoryId.random()
    private val repairId = ServiceCategoryId.random()

    @Before
    fun setUp() {
        BundledSqliteNative.install()
        database = Room.inMemoryDatabaseBuilder<AppDatabase>()
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()
        repository = DefaultServiceCategoryRepository(database.serviceCategoryDao())
        runBlocking {
            database.serviceCategoryDao().insertAll(
                listOf(
                    ServiceCategoryEntity(id = oilId, name = "Oil Change"),
                    ServiceCategoryEntity(id = repairId, name = "Repair")
                )
            )
        }
    }

    @After
    fun tearDown() = runBlocking {
        database.close()
    }

    @Test
    fun createInsertsAndObserveAllSortsCaseInsensitively() = runBlocking {
        val created = ServiceCategory(id = ServiceCategoryId.random(), name = "alignment")

        assertIs<DataResult.Success<Unit>>(repository.create(created))

        assertEquals(
            listOf("alignment", "Oil Change", "Repair"),
            repository.observeAll().first().map { it.name }
        )
    }

    @Test
    fun renameUpdatesExistingCategoryAndFailsForMissingId() = runBlocking {
        assertIs<DataResult.Success<Unit>>(repository.rename(oilId, "Engine Oil"))
        assertEquals(
            listOf("Engine Oil", "Repair"),
            repository.observeAll().first().map { it.name }
        )

        val missing = repository.rename(ServiceCategoryId.random(), "Nope")
        assertEquals(DataResult.Failure(DataError.Local.Unknown), missing)
    }

    @Test
    fun deleteRemovesUnusedCategoryAndCascadesReminderRules() = runBlocking {
        database.reminderRuleDao().upsertCategoryRule(
            ReminderCategoryRuleEntity(categoryId = oilId, intervalKm = 10_000, intervalMonths = 6, enabled = true)
        )

        assertIs<DataResult.Success<Unit>>(repository.checkCanDelete(oilId))
        assertIs<DataResult.Success<Unit>>(repository.delete(oilId))

        assertEquals(listOf(ServiceCategory(repairId, "Repair")), repository.observeAll().first())
        assertEquals(emptyList(), database.reminderRuleDao().getAllCategoryRules())
    }

    @Test
    fun deleteIsBlockedWhenCategoryIsUsedByServiceRecord() = runBlocking {
        val carId = CarId.random()
        database.carDao().insert(
            CarEntity(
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
        )
        database.serviceRecordDao().insert(
            ServiceRecordEntity(
                id = ServiceRecordId.random(),
                carId = carId,
                atMileage = 20_000,
                price = null,
                categoryId = oilId,
                note = null,
                photoUri = null,
                date = 100,
                createdAt = 1,
                updatedAt = 1
            )
        )

        assertEquals(DataResult.Failure(CategoryError.InUse), repository.checkCanDelete(oilId))
        assertEquals(DataResult.Failure(CategoryError.InUse), repository.delete(oilId))
        assertEquals(2, repository.observeAll().first().size)
    }

    @Test
    fun deleteIsBlockedForLastRemainingCategory() = runBlocking {
        assertIs<DataResult.Success<Unit>>(repository.delete(oilId))

        assertEquals(DataResult.Failure(CategoryError.LastCategory), repository.checkCanDelete(repairId))
        assertEquals(DataResult.Failure(CategoryError.LastCategory), repository.delete(repairId))
        assertEquals(listOf(ServiceCategory(repairId, "Repair")), repository.observeAll().first())
    }
}

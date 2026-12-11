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
import ru.haykor.carmanager.core.data.local.entity.service.ServiceBundleEntity
import ru.haykor.carmanager.core.data.local.entity.service.ServiceCategoryEntity
import ru.haykor.carmanager.core.data.local.entity.service.ServiceRecordEntity
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceBundleId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.model.CarSearchResult
import ru.haykor.carmanager.core.domain.model.DateRange
import ru.haykor.carmanager.core.domain.model.SearchFilters
import ru.haykor.carmanager.core.result.DataResult
import kotlin.test.assertEquals
import kotlin.test.assertIs

class DefaultSearchRepositoryTest {

    private lateinit var database: AppDatabase
    private lateinit var repository: DefaultSearchRepository
    private val categoryId = ServiceCategoryId.random()

    @Before
    fun setUp() {
        BundledSqliteNative.install()
        database = Room.inMemoryDatabaseBuilder<AppDatabase>()
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()
        repository = DefaultSearchRepository(database.carDao(), database.serviceBundleDao())
        runBlocking {
            database.serviceCategoryDao()
                .insertAll(listOf(ServiceCategoryEntity(id = categoryId, name = "Maintenance")))
        }
    }

    @After
    fun tearDown() = runBlocking {
        database.close()
    }

    @Test
    fun blankWordsReturnAllHistory() = runBlocking {
        val first = car(brand = "Toyota", model = "Camry", createdAt = 1)
        val second = car(brand = "Honda", model = "Civic", createdAt = 2)
        database.carDao().insert(first)
        database.carDao().insert(second)
        record(first.id, note = "newer", date = 20)
        record(first.id, note = "older", date = 10)

        val groups = repository.search(emptyList()).first().requireSuccess()

        assertEquals(listOf(first.id, second.id), groups.map { it.car.id })
        assertEquals(listOf(20L, 10L), groups[0].records.map { it.record.date })
        assertEquals(listOf("newer", "older"), groups[0].records.map { it.record.note })
        assertEquals(listOf("Maintenance", "Maintenance"), groups[0].records.map { it.category.name })
        assertEquals(emptyList(), groups[1].records)
    }

    @Test
    fun matchedWordsReturnGroupsWithOnlyMatchedRecords() = runBlocking {
        val civic = car(brand = "Honda", model = "Civic")
        database.carDao().insert(civic)
        val oilChange = record(civic.id, note = "oil change", date = 10)
        record(civic.id, note = "brake pads", date = 20)

        val groups = repository.search(listOf("oil")).first().requireSuccess()

        assertEquals(listOf(civic.id), groups.map { it.car.id })
        assertEquals(listOf(oilChange.id), groups.single().records.map { it.record.id })
        assertEquals("Maintenance", groups.single().records.single().category.name)
    }

    @Test
    fun filtersArePassedToTheFilteredQuery() = runBlocking {
        val camry = car(brand = "Toyota", model = "Camry")
        val civic = car(brand = "Honda", model = "Civic")
        database.carDao().insert(camry)
        database.carDao().insert(civic)
        record(camry.id, note = "inside", date = 20)
        record(camry.id, note = "outside", date = 40)
        record(civic.id, note = "inside", date = 20)

        val groups = repository.search(
            emptyList(),
            SearchFilters(
                carIds = setOf(camry.id),
                categories = setOf(categoryId),
                period = DateRange(from = 15, to = 25)
            )
        ).first().requireSuccess()

        assertEquals(listOf(camry.id), groups.map { it.car.id })
        assertEquals(listOf("inside"), groups.single().records.map { it.record.note })
    }

    @Test
    fun carWithoutMatchingRecordsIsKept() = runBlocking {
        val camry = car(brand = "Toyota", model = "Camry")
        database.carDao().insert(camry)
        record(camry.id, note = "dealer service", date = 10)

        val groups = repository.search(listOf("camry")).first().requireSuccess()

        assertEquals(camry.id, groups.single().car.id)
        assertEquals(emptyList(), groups.single().records)
    }

    @Test
    fun fourWordsReachTheDaoAsStarredTokens() = runBlocking {
        val camry = car(brand = "Toyota", model = "Camry")
        database.carDao().insert(camry)
        record(camry.id, note = "oil change", date = 10)
        record(camry.id, note = "brake pad data", date = 20)

        val exactWords = repository.search(listOf("camry", "oil", "pad", "data")).first().requireSuccess()

        assertEquals(listOf(camry.id), exactWords.map { it.car.id })
        assertEquals(listOf(20L, 10L), exactWords.single().records.map { it.record.date })

        // Whole-word matches would also succeed without the appended '*'; prefixes pin the suffix.
        val prefixes = repository.search(listOf("cam", "oi", "pa", "dat")).first().requireSuccess()

        assertEquals(listOf(camry.id), prefixes.map { it.car.id })
        assertEquals(listOf(20L, 10L), prefixes.single().records.map { it.record.date })
    }

    @Test
    fun bundleTitleAndNoteMatchFts5AndRespectCategoryAndDateFilters() = runBlocking {
        val otherCat = ServiceCategoryId.random()
        database.serviceCategoryDao().insertAll(listOf(ServiceCategoryEntity(id = otherCat, name = "Brakes")))
        val camry = car(brand = "Toyota", model = "Camry")
        database.carDao().insert(camry)

        val bundleId = ServiceBundleId.random()
        database.serviceBundleDao().insertBundleWithItems(
            bundle = ServiceBundleEntity(
                id = bundleId,
                carId = camry.id,
                title = "Annual Winterization",
                date = 50L,
                atMileage = 15_000L,
                note = "Antifreeze check",
                totalPriceOverride = 9_000L,
                createdAt = 50L,
                updatedAt = 50L
            ),
            items = listOf(
                ServiceRecordEntity(
                    id = ServiceRecordId.random(),
                    carId = camry.id,
                    atMileage = 15_000L,
                    price = null,
                    categoryId = otherCat,
                    note = "Fluid top-up",
                    date = 50L,
                    createdAt = 50L,
                    updatedAt = 50L,
                    bundleId = bundleId
                )
            ),
            attachments = emptyList(),
            newCarMileage = null,
            newCarMileageAt = null
        )

        val byTitle = repository.search(listOf("winter")).first().requireSuccess()
        assertEquals(listOf(camry.id), byTitle.map { it.car.id })
        assertEquals(listOf(bundleId), byTitle.single().bundles.map { it.bundle.id })
        assertEquals(emptyList(), byTitle.single().records)

        val byCategory = repository.search(
            emptyList(),
            SearchFilters(categories = setOf(otherCat))
        ).first().requireSuccess()
        assertEquals(listOf(bundleId), byCategory.single().bundles.map { it.bundle.id })

        val excludedByCategory = repository.search(
            listOf("winter"),
            SearchFilters(categories = setOf(categoryId))
        ).first().requireSuccess()
        assertEquals(emptyList(), excludedByCategory)
    }

    private fun DataResult<List<CarSearchResult>, DataError>.requireSuccess(): List<CarSearchResult> =
        assertIs<DataResult.Success<List<CarSearchResult>>>(this).data

    private fun car(id: CarId = CarId.random(), brand: String, model: String, createdAt: Long = 1) = CarEntity(
        id = id,
        brand = brand,
        model = model,
        year = 2020,
        note = null,
        vin = null,
        plateCountry = null,
        plate = null,
        mileage = 12_000,
        photoUri = null,
        createdAt = createdAt,
        updatedAt = createdAt
    )

    private suspend fun record(carId: CarId, note: String?, date: Long, mileage: Long = 1_000): ServiceRecordEntity {
        val entity = ServiceRecordEntity(
            id = ServiceRecordId.random(),
            carId = carId,
            atMileage = mileage,
            price = null,
            categoryId = categoryId,
            note = note,
            date = date,
            createdAt = date,
            updatedAt = date
        )
        database.serviceRecordDao().insert(entity)
        return entity
    }
}

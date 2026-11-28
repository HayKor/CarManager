package ru.haykor.carmanager.core.data.local.dao

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import ru.haykor.carmanager.core.data.local.AppDatabase
import ru.haykor.carmanager.core.data.local.BundledSqliteNative
import ru.haykor.carmanager.core.data.local.entity.car.CarEntity
import ru.haykor.carmanager.core.data.local.entity.service.ServiceCategoryEntity
import ru.haykor.carmanager.core.data.local.entity.service.ServiceRecordEntity
import ru.haykor.carmanager.core.data.model.ServiceRecordUpdate
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.ServiceRecordId

class CarDaoSearchRecordsTest {

    private lateinit var database: AppDatabase
    private lateinit var dao: CarDao
    private lateinit var recordDao: ServiceRecordDao
    private val categoryId = ServiceCategoryId.random()
    private val otherCategoryId = ServiceCategoryId.random()

    @Before
    fun setUp() {
        BundledSqliteNative.install()
        database = Room.inMemoryDatabaseBuilder<AppDatabase>()
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()
        dao = database.carDao()
        recordDao = database.serviceRecordDao()
        runBlocking {
            database.serviceCategoryDao()
                .insertAll(
                    listOf(
                        ServiceCategoryEntity(id = categoryId, name = "Maintenance"),
                        ServiceCategoryEntity(id = otherCategoryId, name = "Brakes")
                    )
                )
        }
    }

    @After
    fun tearDown() = runBlocking {
        database.close()
    }

    @Test
    fun oneWordQueryDoesNotAttachUnmatchedRecords() = runBlocking {
        val camry = car(brand = "Toyota", model = "Camry")
        dao.insert(camry)
        record(camry.id, note = "Engine camry parts", date = 10)
        record(camry.id, note = "Dealer service", date = 20)

        val rows = search("cam*", null, null, null).first()

        assertEquals(listOf("Engine camry parts"), rows.map { it.note })
    }

    @Test
    fun recordMatchReturnsCarWithOnlyMatchedRecords() = runBlocking {
        val civic = car(brand = "Honda", model = "Civic")
        dao.insert(civic)
        record(civic.id, note = "oil change", date = 10)
        record(civic.id, note = "brake pads", date = 20)

        val rows = search("oil*", null, null, null).first()

        assertEquals(listOf(civic.id), rows.map { it.car.id })
        assertEquals(listOf("oil change"), rows.map { it.note })
    }

    @Test
    fun carMatchWithNoMatchingRecordsReturnsCarWithEmptyRecords() = runBlocking {
        val camry = car(brand = "Toyota", model = "Camry")
        dao.insert(camry)
        record(camry.id, note = "dealer service", date = 10)

        val row = search("cam*", null, null, null).first().single()

        assertEquals(camry.id, row.car.id)
        assertNull(row.recordId)
        assertNull(row.note)
        assertNull(row.categoryName)
    }

    @Test
    fun allTokensMustMatchCarOrItsRecords() = runBlocking {
        val camry = car(brand = "Toyota", model = "Camry")
        dao.insert(camry)
        record(camry.id, note = "oil change", date = 10)

        assertTrue(search("cam*", "brak*", null, null).first().isEmpty())
    }

    @Test
    fun tokensMayMatchDifferentRecordsOfSameCar() = runBlocking {
        val camry = car(brand = "Toyota", model = "Camry")
        dao.insert(camry)
        record(camry.id, note = "camry parts", date = 10)
        record(camry.id, note = "oil change", date = 20)

        val rows = search("cam*", "oil*", null, null).first()

        assertEquals(listOf(camry.id, camry.id), rows.map { it.car.id })
        assertEquals(listOf(20L, 10L), rows.map { it.date })
    }

    @Test
    fun recordsMatchingAnyTokenAreReturnedNewestFirst() = runBlocking {
        val honda = car(brand = "Honda", model = "Accord")
        dao.insert(honda)
        record(honda.id, note = "camry parts", date = 10)
        record(honda.id, note = "oil change", date = 20)

        val rows = search("cam*", "oil*", null, null).first()

        assertEquals(listOf("oil change", "camry parts"), rows.map { it.note })
        assertEquals(listOf(20L, 10L), rows.map { it.date })
    }

    @Test
    fun fourTokensMatchCarsAndAttachEveryMatchedRecord() = runBlocking {
        val camry = car(brand = "Toyota", model = "Camry")
        dao.insert(camry)
        record(camry.id, note = "oil change", date = 10)
        record(camry.id, note = "brake pad data", date = 20)

        val rows = search("cam*", "oil*", "pad*", "data*").first()

        assertEquals(listOf(camry.id, camry.id), rows.map { it.car.id })
        assertEquals(listOf(20L, 10L), rows.map { it.date })
    }

    @Test
    fun searchOrdersCarsByCreatedAtNotInsertionOrder() = runBlocking {
        val later = car(brand = "Toyota", model = "Camry", createdAt = 5)
        val earlier = car(brand = "Toyota", model = "Camry", createdAt = 1)
        dao.insert(later)
        dao.insert(earlier)
        record(earlier.id, note = "camry oil", date = 30)
        record(earlier.id, note = "camry brake", date = 10)
        record(later.id, note = "camry tires", date = 20)

        val rows = search("cam*", null, null, null).first()

        assertEquals(listOf(earlier.id, earlier.id, later.id), rows.map { it.car.id })
        assertEquals(listOf(30L, 10L), rows.filter { it.car.id == earlier.id }.map { it.date })
        assertEquals(listOf(20L), rows.filter { it.car.id == later.id }.map { it.date })
    }

    @Test
    fun recordFtsFollowsInsertUpdateAndDelete() = runBlocking {
        val corolla = car(brand = "Toyota", model = "Corolla")
        dao.insert(corolla)
        val oilChange = record(corolla.id, note = "oil change", date = 10)

        assertEquals(
            listOf(oilChange.id),
            search("oil*", null, null, null).first().map { it.recordId }
        )

        recordDao.update(
            ServiceRecordUpdate(
                id = oilChange.id,
                carId = oilChange.carId,
                atMileage = oilChange.atMileage,
                price = oilChange.price,
                categoryId = oilChange.categoryId,
                note = "brake pads",
                photoUri = oilChange.photoUri,
                date = oilChange.date,
                updatedAt = oilChange.updatedAt + 1
            )
        )

        assertTrue(search("oil*", null, null, null).first().isEmpty())
        assertEquals(
            listOf(oilChange.id),
            search("brak*", null, null, null).first().map { it.recordId }
        )

        recordDao.delete(oilChange.id)

        assertTrue(search("brak*", null, null, null).first().isEmpty())
    }

    @Test
    fun categoryFilterKeepsOnlyMatchingRecords() = runBlocking {
        val camry = car(brand = "Toyota", model = "Camry")
        dao.insert(camry)
        record(camry.id, note = "camry масло", date = 10, category = categoryId)
        record(camry.id, note = "camry brake", date = 20, category = otherCategoryId)

        val rows = search("cam*", categories = setOf(categoryId)).first()

        assertEquals(listOf(camry.id), rows.map { it.car.id })
        assertEquals(listOf("camry масло"), rows.map { it.note })
    }

    @Test
    fun tokenMatchedOnlyByFilteredOutRecordExcludesCar() = runBlocking {
        val camry = car(brand = "Toyota", model = "Camry")
        dao.insert(camry)
        record(camry.id, note = "масло", date = 10, category = otherCategoryId)
        record(camry.id, note = "oil", date = 20, category = categoryId)

        val rows = search("мас*", categories = setOf(categoryId)).first()

        assertTrue(rows.isEmpty())
    }

    @Test
    fun tokenMatchedOnlyByRecordOutsidePeriodExcludesCar() = runBlocking {
        val camry = car(brand = "Toyota", model = "Camry")
        dao.insert(camry)
        record(camry.id, note = "масло", date = 10)
        record(camry.id, note = "oil", date = 20)

        val rows = search("мас*", from = 15, to = 25).first()

        assertTrue(rows.isEmpty())
    }

    @Test
    fun carFilterOnlyKeepsCarsWithoutRecords() = runBlocking {
        val camry = car(brand = "Toyota", model = "Camry")
        val civic = car(brand = "Honda", model = "Civic")
        dao.insert(camry)
        dao.insert(civic)
        record(civic.id, note = "oil change", date = 20)

        val rows = search(t1 = null, carIds = setOf(camry.id)).first()

        assertEquals(listOf(camry.id), rows.map { it.car.id })
        assertNull(rows.single().recordId)
    }

    @Test
    fun categoryFilterExcludesCarsWithoutMatchingRecords() = runBlocking {
        val camry = car(brand = "Toyota", model = "Camry")
        val civic = car(brand = "Honda", model = "Civic")
        val corolla = car(brand = "Toyota", model = "Corolla")
        dao.insert(camry)
        dao.insert(civic)
        dao.insert(corolla)
        record(civic.id, note = "brake pads", date = 20, category = otherCategoryId)
        record(corolla.id, note = "oil change", date = 30, category = categoryId)

        val rows = search(t1 = null, categories = setOf(categoryId)).first()

        assertEquals(listOf(corolla.id), rows.map { it.car.id })
        assertEquals(listOf("oil change"), rows.map { it.note })
    }

    @Test
    fun periodFilterKeepsOnlyRecordsInsideRange() = runBlocking {
        val camry = car(brand = "Toyota", model = "Camry")
        val civic = car(brand = "Honda", model = "Civic")
        dao.insert(camry)
        dao.insert(civic)
        record(camry.id, note = "early", date = 10)
        record(camry.id, note = "inside", date = 20)
        record(civic.id, note = "late", date = 30)

        val rows = search(t1 = null, from = 15, to = 25).first()

        assertEquals(listOf(camry.id), rows.map { it.car.id })
        assertEquals(listOf("inside"), rows.map { it.note })
    }

    @Test
    fun emptyQueryWithCarCategoryAndPeriodFiltersMatchesOnlySelectedCar() = runBlocking {
        val camry = car(brand = "Toyota", model = "Camry")
        val civic = car(brand = "Honda", model = "Civic")
        dao.insert(camry)
        dao.insert(civic)
        record(camry.id, note = "matching", date = 20, category = categoryId)
        record(camry.id, note = "wrong category", date = 20, category = otherCategoryId)
        record(camry.id, note = "wrong date", date = 40, category = categoryId)
        record(civic.id, note = "matching", date = 20, category = categoryId)

        val rows = search(
            t1 = null,
            carIds = setOf(camry.id),
            categories = setOf(categoryId),
            from = 15,
            to = 25
        ).first()

        assertEquals(listOf(camry.id), rows.map { it.car.id })
        assertEquals(listOf("matching"), rows.map { it.note })
    }

    @Test
    fun cyrillicSearchIsCaseInsensitiveAndRespectsCategory() = runBlocking {
        val camry = car(brand = "Тойота", model = "Камри")
        dao.insert(camry)
        record(camry.id, note = "Масло в двигателе", date = 10, category = categoryId)
        record(camry.id, note = "масло в коробке", date = 20, category = otherCategoryId)

        val rows = search("мас*", categories = setOf(categoryId)).first()

        assertEquals(listOf("Масло в двигателе"), rows.map { it.note })
    }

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

    private fun search(
        t1: String?,
        t2: String? = null,
        t3: String? = null,
        t4: String? = null,
        carIds: Set<CarId> = emptySet(),
        categories: Set<ServiceCategoryId> = emptySet(),
        from: Long? = null,
        to: Long? = null
    ) = dao.searchCarsAndRecords(
        t1 = t1,
        t2 = t2,
        t3 = t3,
        t4 = t4,
        noCars = if (carIds.isEmpty()) 1 else 0,
        carIds = carIds.map { it.value },
        noCats = if (categories.isEmpty()) 1 else 0,
        categories = categories.map { it.value },
        from = from,
        to = to
    )

    private suspend fun record(
        carId: CarId,
        note: String?,
        date: Long,
        mileage: Long = 1_000,
        category: ServiceCategoryId = categoryId
    ): ServiceRecordEntity {
        val entity = ServiceRecordEntity(
            id = ServiceRecordId.random(),
            carId = carId,
            atMileage = mileage,
            price = null,
            categoryId = category,
            note = note,
            photoUri = null,
            date = date,
            createdAt = date,
            updatedAt = date
        )
        recordDao.insert(entity)
        return entity
    }
}

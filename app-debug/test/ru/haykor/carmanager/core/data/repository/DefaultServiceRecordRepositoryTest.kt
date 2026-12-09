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
import ru.haykor.carmanager.core.data.local.entity.service.ServiceCategoryEntity
import ru.haykor.carmanager.core.data.local.entity.service.ServiceRecordEntity
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.core.result.DataResult
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

class DefaultServiceRecordRepositoryTest {

    private lateinit var database: AppDatabase
    private lateinit var repository: DefaultServiceRecordRepository
    private lateinit var searchRepository: DefaultSearchRepository
    private val carId = CarId.random()
    private val categoryId = ServiceCategoryId.random()

    @Before
    fun setUp() {
        BundledSqliteNative.install()
        database = Room.inMemoryDatabaseBuilder<AppDatabase>()
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()
        repository = DefaultServiceRecordRepository(database.serviceRecordDao(), FixedClock(NOW))
        searchRepository = DefaultSearchRepository(database.carDao())
        runBlocking {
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
                    mileage = 50_000,
                    photoUri = null,
                    createdAt = NOW,
                    updatedAt = NOW
                )
            )
            database.serviceCategoryDao().insertAll(
                listOf(ServiceCategoryEntity(id = categoryId, name = "Maintenance"))
            )
        }
    }

    @After
    fun tearDown() = runBlocking {
        database.close()
    }

    @Test
    fun `deleteAll deletes targets atomically, leaves others, and returns non-null photoUris`() = runBlocking {
        val withPhoto = insertRecord(photoUri = "photo/1.jpg", note = "oil change")
        val withoutPhoto = insertRecord(photoUri = null, note = "brake pads")
        val survivor = insertRecord(photoUri = "photo/keep.jpg", note = "coolant flush")

        val result = repository.deleteAll(setOf(withPhoto.id, withoutPhoto.id))

        val deletedPhotos = assertIs<DataResult.Success<List<String>>>(result).data
        assertEquals(listOf("photo/1.jpg"), deletedPhotos)
        val remainingIds = database.serviceRecordDao().getAll().map { it.id }
        assertEquals(listOf(survivor.id), remainingIds)
    }

    @Test
    fun `deleteAll keeps records_fts synchronized`() = runBlocking {
        val target = insertRecord(note = "transmission fluid")
        val survivor = insertRecord(note = "air filter")

        val before = assertIs<DataResult.Success<List<*>>>(
            searchRepository.search(listOf("transmission")).first()
        ).data
        assertEquals(1, before.size)

        val result = repository.deleteAll(setOf(target.id))
        assertIs<DataResult.Success<List<String>>>(result)

        val afterDeletedSearch = assertIs<DataResult.Success<List<*>>>(
            searchRepository.search(listOf("transmission")).first()
        ).data
        assertTrue(afterDeletedSearch.isEmpty())

        val survivorSearch = assertIs<DataResult.Success<List<*>>>(
            searchRepository.search(listOf("filter")).first()
        ).data
        assertEquals(1, survivorSearch.size)
        assertEquals(listOf(survivor.id), database.serviceRecordDao().getAll().map { it.id })
    }

    @Test
    fun `deleteAll chunks more than 500 ids without hitting SQLite parameter limit`() = runBlocking {
        val targets = (1..600).map { index ->
            insertRecord(photoUri = if (index % 2 == 0) "photo/$index.jpg" else null, note = "record $index")
        }
        val survivor = insertRecord(photoUri = "photo/survivor.jpg", note = "survivor")

        val result = repository.deleteAll(targets.mapTo(hashSetOf()) { it.id })

        val deletedPhotos = assertIs<DataResult.Success<List<String>>>(result).data
        assertEquals(300, deletedPhotos.size)
        assertEquals(listOf(survivor.id), database.serviceRecordDao().getAll().map { it.id })
    }

    private suspend fun insertRecord(photoUri: String? = null, note: String? = null): ServiceRecordEntity {
        val entity = ServiceRecordEntity(
            id = ServiceRecordId.random(),
            carId = carId,
            atMileage = 10_000,
            price = null,
            categoryId = categoryId,
            note = note,
            photoUri = photoUri,
            date = NOW,
            createdAt = NOW,
            updatedAt = NOW
        )
        database.serviceRecordDao().insert(entity)
        return entity
    }

    private class FixedClock(private val at: Long) : Clock {
        override fun now(): Instant = Instant.fromEpochMilliseconds(at)
    }

    private companion object {
        const val NOW = 1_000L
    }
}

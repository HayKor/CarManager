package ru.haykor.carmanager.core.data.repository

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import ru.haykor.carmanager.core.data.local.AppDatabase
import ru.haykor.carmanager.core.data.local.BundledSqliteNative
import ru.haykor.carmanager.core.data.local.dao.CarDao
import ru.haykor.carmanager.core.data.local.entity.service.AttachmentEntity
import ru.haykor.carmanager.core.data.local.entity.service.ServiceBundleEntity
import ru.haykor.carmanager.core.data.local.entity.service.ServiceCategoryEntity
import ru.haykor.carmanager.core.data.local.entity.service.ServiceRecordEntity
import ru.haykor.carmanager.core.domain.AttachmentId
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceBundleId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.model.AttachmentKind
import ru.haykor.carmanager.core.domain.model.CarDraft
import ru.haykor.carmanager.core.result.DataResult
import ru.haykor.carmanager.core.result.getOrNull
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.time.Clock
import kotlin.time.Instant

class DefaultCarRepositoryTest {

    private lateinit var database: AppDatabase
    private lateinit var dao: CarDao

    @Before
    fun setUp() {
        BundledSqliteNative.install()
        database = Room.inMemoryDatabaseBuilder<AppDatabase>()
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()
        dao = database.carDao()
    }

    @After
    fun tearDown() = runBlocking {
        database.close()
    }

    @Test
    fun `create stores the current time as the mileage update date`() = runBlocking {
        val repository = repositoryAt(NOW)

        val id = assertNotNull(repository.create(draft(mileage = 10_000L)).getOrNull())

        val stored = assertNotNull(dao.get(id))
        assertEquals(NOW, stored.mileageUpdatedAt)
        assertEquals(NOW, stored.updatedAt)
    }

    @Test
    fun `update with a new mileage stores the current time`() = runBlocking {
        val id = createCar(mileage = 10_000L, at = EARLIER)
        val repository = repositoryAt(NOW)

        val result = repository.update(id, draft(mileage = 12_000L))

        assertIs<DataResult.Success<*>>(result)
        val stored = assertNotNull(dao.get(id))
        assertEquals(12_000L, stored.mileage)
        assertEquals(NOW, stored.mileageUpdatedAt)
        assertEquals(NOW, stored.updatedAt)
    }

    @Test
    fun `update with the same mileage keeps the existing mileage update date`() = runBlocking {
        val id = createCar(mileage = 10_000L, at = EARLIER)
        val repository = repositoryAt(NOW)

        val result = repository.update(id, draft(mileage = 10_000L))

        assertIs<DataResult.Success<*>>(result)
        val stored = assertNotNull(dao.get(id))
        assertEquals(EARLIER, stored.mileageUpdatedAt)
        assertEquals(NOW, stored.updatedAt)
    }

    @Test
    fun `update of a missing car fails`() = runBlocking {
        val repository = repositoryAt(NOW)

        val result = repository.update(CarId.random(), draft(mileage = 12_000L))

        assertEquals(DataResult.Failure(DataError.Local.Unknown), result)
    }

    @Test
    fun `delete collects car photo and all record and bundle attachments before cascading delete`() = runBlocking {
        val repo = repositoryAt(NOW)
        val catId = ServiceCategoryId.random()
        database.serviceCategoryDao().insertAll(listOf(ServiceCategoryEntity(catId, "Oil")))
        val carId = assertNotNull(
            repo.create(
                draft(mileage = 10_000L).copy(photoUri = "photo/car.jpg")
            ).getOrNull()
        )
        val recordId = ServiceRecordId.random()
        database.serviceRecordDao().insertWithCarMileage(
            record = ServiceRecordEntity(
                id = recordId,
                carId = carId,
                atMileage = 10_000L,
                price = null,
                categoryId = catId,
                note = null,
                date = NOW,
                createdAt = NOW,
                updatedAt = NOW
            ),
            attachments = listOf(
                AttachmentEntity(
                    id = AttachmentId.random(),
                    recordId = recordId,
                    sortOrder = 0,
                    kind = AttachmentKind.IMAGE,
                    mimeType = "image/jpeg",
                    displayName = "r.jpg",
                    sizeBytes = 10L,
                    relativePath = "attachments/r.jpg",
                    createdAt = NOW
                )
            ),
            newCarMileage = null,
            newCarMileageAt = null
        )
        val bundleId = ServiceBundleId.random()
        database.serviceBundleDao().insertBundleWithItems(
            bundle = ServiceBundleEntity(
                id = bundleId,
                carId = carId,
                title = "TO",
                date = NOW,
                atMileage = 10_000L,
                note = null,
                totalPriceOverride = null,
                createdAt = NOW,
                updatedAt = NOW
            ),
            items = emptyList(),
            attachments = listOf(
                AttachmentEntity(
                    id = AttachmentId.random(),
                    bundleId = bundleId,
                    sortOrder = 0,
                    kind = AttachmentKind.PDF,
                    mimeType = "application/pdf",
                    displayName = "b.pdf",
                    sizeBytes = 20L,
                    relativePath = "attachments/b.pdf",
                    createdAt = NOW
                )
            ),
            newCarMileage = null,
            newCarMileageAt = null
        )

        val paths = assertIs<DataResult.Success<List<String>>>(repo.delete(carId)).data

        assertEquals(setOf("photo/car.jpg", "attachments/r.jpg", "attachments/b.pdf"), paths.toSet())
    }

    @Test
    fun `updateMileage stores the new value and the current time`() = runBlocking {
        val id = createCar(mileage = 10_000L, at = EARLIER)
        val repository = repositoryAt(NOW)

        val result = repository.updateMileage(id, 55_000L)

        assertIs<DataResult.Success<*>>(result)
        val stored = assertNotNull(dao.get(id))
        assertEquals(55_000L, stored.mileage)
        assertEquals(NOW, stored.mileageUpdatedAt)
        assertEquals(NOW, stored.updatedAt)
    }

    @Test
    fun `updateMileage of a missing car fails`() = runBlocking {
        val repository = repositoryAt(NOW)

        val result = repository.updateMileage(CarId.random(), 55_000L)

        assertEquals(DataResult.Failure(DataError.Local.Unknown), result)
    }

    private fun repositoryAt(at: Long) = DefaultCarRepository(dao, FixedClock(at))

    private suspend fun createCar(mileage: Long, at: Long): CarId =
        assertNotNull(repositoryAt(at).create(draft(mileage)).getOrNull())

    private fun draft(mileage: Long) = CarDraft(
        brand = "Nissan",
        model = "Qashqai",
        year = 2010,
        note = null,
        vin = null,
        plateCountry = null,
        plate = null,
        mileage = mileage,
        photoUri = null
    )

    private class FixedClock(private val at: Long) : Clock {
        override fun now(): Instant = Instant.fromEpochMilliseconds(at)
    }

    private companion object {
        const val EARLIER = 1_000L
        const val NOW = 2_000L
    }
}

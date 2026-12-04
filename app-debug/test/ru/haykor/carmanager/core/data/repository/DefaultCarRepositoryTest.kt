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
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.error.DataError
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

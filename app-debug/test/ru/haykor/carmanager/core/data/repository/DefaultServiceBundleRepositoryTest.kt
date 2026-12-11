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
import ru.haykor.carmanager.core.domain.AttachmentId
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceBundleId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.model.Attachment
import ru.haykor.carmanager.core.domain.model.AttachmentKind
import ru.haykor.carmanager.core.domain.model.ServiceBundleDraft
import ru.haykor.carmanager.core.domain.model.ServiceBundleItemDraft
import ru.haykor.carmanager.core.result.DataResult
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

class DefaultServiceBundleRepositoryTest {

    private lateinit var database: AppDatabase
    private lateinit var repository: DefaultServiceBundleRepository
    private val carId = CarId.random()
    private val catOil = ServiceCategoryId.random()
    private val catFilter = ServiceCategoryId.random()
    private val catBrakes = ServiceCategoryId.random()

    @Before
    fun setUp() {
        BundledSqliteNative.install()
        database = Room.inMemoryDatabaseBuilder<AppDatabase>()
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .addCallback(AppDatabase.ATTACHMENT_PARENT_CHECK_CALLBACK)
            .build()
        repository = DefaultServiceBundleRepository(database.serviceBundleDao(), FixedClock(NOW))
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
                    mileage = 50_000L,
                    photoUri = null,
                    createdAt = NOW,
                    updatedAt = NOW
                )
            )
            database.serviceCategoryDao().insertAll(
                listOf(
                    ServiceCategoryEntity(catOil, "Oil"),
                    ServiceCategoryEntity(catFilter, "Filter"),
                    ServiceCategoryEntity(catBrakes, "Brakes")
                )
            )
        }
    }

    @After
    fun tearDown() = runBlocking {
        database.close()
    }

    @Test
    fun `create update reconcile items and delete bundle collects attachments and cascades`() = runBlocking {
        val att1 = Attachment(
            id = AttachmentId.random(),
            kind = AttachmentKind.IMAGE,
            mimeType = "image/jpeg",
            displayName = "1.jpg",
            sizeBytes = 10L,
            relativePath = "attachments/1.jpg",
            sortOrder = 0,
            createdAt = NOW
        )
        val att2 = Attachment(
            id = AttachmentId.random(),
            kind = AttachmentKind.PDF,
            mimeType = "application/pdf",
            displayName = "2.pdf",
            sizeBytes = 20L,
            relativePath = "attachments/2.pdf",
            sortOrder = 1,
            createdAt = NOW
        )
        val createResult = repository.createWithMileage(
            draft = ServiceBundleDraft(
                carId = carId,
                title = "60k TO",
                date = 2_000L,
                atMileage = 60_000L,
                note = "Dealer",
                totalPriceOverride = null,
                items = listOf(
                    ServiceBundleItemDraft(categoryId = catOil, price = 3000L, note = "5W-30"),
                    ServiceBundleItemDraft(categoryId = catFilter, price = 1000L, note = null)
                ),
                attachments = listOf(att1, att2)
            ),
            newCarMileage = 60_000L,
            newCarMileageAt = 2_000L
        )
        val bundleId = assertIs<DataResult.Success<ServiceBundleId>>(createResult).data

        val created = repository.observeById(bundleId).first()!!
        assertEquals(2, created.items.size)
        assertEquals(4000L, created.totalPrice)
        assertEquals(listOf("attachments/1.jpg", "attachments/2.pdf"), created.attachments.map { it.relativePath })
        assertEquals(60_000L, database.carDao().get(carId)?.mileage)

        val keptItemId = created.items.first().record.id
        val updateResult = repository.updateWithMileage(
            id = bundleId,
            draft = ServiceBundleDraft(
                carId = carId,
                title = "60k TO Updated",
                date = 2_500L,
                atMileage = 61_000L,
                note = "Updated",
                totalPriceOverride = 12_000L,
                items = listOf(
                    ServiceBundleItemDraft(
                        existingRecordId = keptItemId,
                        categoryId = catOil,
                        price = 3500L,
                        note = "5W-30"
                    ),
                    ServiceBundleItemDraft(categoryId = catBrakes, price = 4000L, note = "Pads")
                ),
                attachments = listOf(att2.copy(sortOrder = 0))
            ),
            newCarMileage = null,
            newCarMileageAt = null
        )
        assertIs<DataResult.Success<Unit>>(updateResult)

        val updated = repository.observeById(bundleId).first()!!
        assertEquals(12_000L, updated.totalPrice)
        assertEquals(listOf(keptItemId), updated.items.take(1).map { it.record.id })
        assertEquals(listOf(catOil, catBrakes), updated.items.map { it.record.categoryId })
        assertTrue(updated.items.all { it.record.atMileage == 61_000L && it.record.date == 2_500L })
        assertEquals(listOf("attachments/2.pdf"), updated.attachments.map { it.relativePath })

        val deletedPaths = assertIs<DataResult.Success<List<String>>>(repository.delete(bundleId)).data
        assertEquals(listOf("attachments/2.pdf"), deletedPaths)
        assertNull(repository.observeById(bundleId).first())
        assertTrue(database.serviceRecordDao().getAll().isEmpty())
    }

    private class FixedClock(private val at: Long) : Clock {
        override fun now(): Instant = Instant.fromEpochMilliseconds(at)
    }

    private companion object {
        const val NOW = 1_000L
    }
}

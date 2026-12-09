package ru.haykor.carmanager.core.domain.usecase

import kotlinx.coroutines.test.runTest
import org.junit.Test
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.fixtures.FakePhotoRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeReminderScheduler
import ru.haykor.carmanager.core.domain.fixtures.FakeServiceRecordRepository
import ru.haykor.carmanager.core.domain.fixtures.aCategory
import ru.haykor.carmanager.core.domain.fixtures.aRecord
import ru.haykor.carmanager.core.result.DataResult
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class DeleteServiceRecordsUseCaseTest {

    private val category = aCategory()

    @Test
    fun `empty ids returns success without touching repositories or scheduler`() = runTest {
        val recordRepo = FakeServiceRecordRepository(emptyList(), category)
        val photoRepo = FakePhotoRepository()
        val scheduler = FakeReminderScheduler()
        val useCase = DeleteServiceRecordsUseCase(recordRepo, photoRepo, scheduler)

        val result = useCase(emptySet())

        assertIs<DataResult.Success<Unit>>(result)
        assertTrue(recordRepo.deletedBatches.isEmpty())
        assertTrue(photoRepo.deleted.isEmpty())
        assertEquals(0, scheduler.immediateChecks)
    }

    @Test
    fun `success deletes records, cleans up non-null photos, and requests reminder check`() = runTest {
        val withPhoto = aRecord(categoryId = category.id, photoUri = "photo/1.jpg")
        val withoutPhoto = aRecord(categoryId = category.id, photoUri = null)
        val untouched = aRecord(categoryId = category.id, photoUri = "photo/2.jpg")
        val recordRepo = FakeServiceRecordRepository(listOf(withPhoto, withoutPhoto, untouched), category)
        val photoRepo = FakePhotoRepository()
        val scheduler = FakeReminderScheduler()
        val useCase = DeleteServiceRecordsUseCase(recordRepo, photoRepo, scheduler)

        val targetIds = setOf(withPhoto.id, withoutPhoto.id)
        val result = useCase(targetIds)

        assertIs<DataResult.Success<Unit>>(result)
        assertEquals(listOf(targetIds), recordRepo.deletedBatches)
        assertEquals(listOf(listOf("photo/1.jpg")), photoRepo.deleted)
        assertEquals(1, scheduler.immediateChecks)
    }

    @Test
    fun `success without photos skips photo deletion`() = runTest {
        val record = aRecord(categoryId = category.id, photoUri = null)
        val recordRepo = FakeServiceRecordRepository(listOf(record), category)
        val photoRepo = FakePhotoRepository()
        val scheduler = FakeReminderScheduler()
        val useCase = DeleteServiceRecordsUseCase(recordRepo, photoRepo, scheduler)

        val result = useCase(setOf(record.id))

        assertIs<DataResult.Success<Unit>>(result)
        assertTrue(photoRepo.deleted.isEmpty())
        assertEquals(1, scheduler.immediateChecks)
    }

    @Test
    fun `repository failure returns failure without deleting photos or calling scheduler`() = runTest {
        val record = aRecord(categoryId = category.id, photoUri = "photo/1.jpg")
        val recordRepo = FakeServiceRecordRepository(listOf(record), category).apply {
            writeError = DataError.Local.Unknown
        }
        val photoRepo = FakePhotoRepository()
        val scheduler = FakeReminderScheduler()
        val useCase = DeleteServiceRecordsUseCase(recordRepo, photoRepo, scheduler)

        val result = useCase(setOf(record.id))

        assertEquals(DataResult.Failure(DataError.Local.Unknown), result)
        assertTrue(photoRepo.deleted.isEmpty())
        assertEquals(0, scheduler.immediateChecks)
    }

    @Test
    fun `scheduler failure is best-effort and still returns success`() = runTest {
        val record = aRecord(categoryId = category.id, photoUri = null)
        val recordRepo = FakeServiceRecordRepository(listOf(record), category)
        val photoRepo = FakePhotoRepository()
        val scheduler = FakeReminderScheduler().apply {
            immediateCheckError = IllegalStateException("scheduler unavailable")
        }
        val useCase = DeleteServiceRecordsUseCase(recordRepo, photoRepo, scheduler)

        val result = useCase(setOf(ServiceRecordId(record.id.value)))

        assertIs<DataResult.Success<Unit>>(result)
        assertEquals(1, scheduler.immediateChecks)
    }
}

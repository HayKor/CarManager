package ru.haykor.carmanager.core.domain.usecase

import kotlinx.coroutines.test.runTest
import org.junit.Test
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.fixtures.FakeAttachmentRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeReminderScheduler
import ru.haykor.carmanager.core.domain.fixtures.FakeServiceRecordRepository
import ru.haykor.carmanager.core.domain.fixtures.aCategory
import ru.haykor.carmanager.core.domain.fixtures.aRecord
import ru.haykor.carmanager.core.domain.fixtures.anAttachment
import ru.haykor.carmanager.core.result.DataResult
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class DeleteServiceRecordsUseCaseTest {

    private val category = aCategory()

    @Test
    fun `empty ids returns success without touching repositories or scheduler`() = runTest {
        val recordRepo = FakeServiceRecordRepository(emptyList(), category)
        val attachmentRepo = FakeAttachmentRepository()
        val scheduler = FakeReminderScheduler()
        val useCase = DeleteServiceRecordsUseCase(recordRepo, attachmentRepo, scheduler)

        val result = useCase(emptySet())

        assertIs<DataResult.Success<Unit>>(result)
        assertTrue(recordRepo.deletedBatches.isEmpty())
        assertTrue(attachmentRepo.deletedFiles.isEmpty())
        assertEquals(0, scheduler.immediateChecks)
    }

    @Test
    fun `success deletes records, cleans up attachments, and requests reminder check`() = runTest {
        val withAttachment = aRecord(categoryId = category.id)
        val withoutAttachment = aRecord(categoryId = category.id)
        val untouched = aRecord(categoryId = category.id)
        val recordRepo = FakeServiceRecordRepository(
            initial = listOf(withAttachment, withoutAttachment, untouched),
            category = category,
            initialAttachments = mapOf(
                withAttachment.id to listOf(anAttachment(relativePath = "photo/1.jpg")),
                untouched.id to listOf(anAttachment(relativePath = "photo/2.jpg"))
            )
        )
        val attachmentRepo = FakeAttachmentRepository()
        val scheduler = FakeReminderScheduler()
        val useCase = DeleteServiceRecordsUseCase(recordRepo, attachmentRepo, scheduler)

        val targetIds = setOf(withAttachment.id, withoutAttachment.id)
        val result = useCase(targetIds)

        assertIs<DataResult.Success<Unit>>(result)
        assertEquals(listOf(targetIds), recordRepo.deletedBatches)
        assertEquals(listOf(listOf("photo/1.jpg")), attachmentRepo.deletedFiles)
        assertEquals(1, scheduler.immediateChecks)
    }

    @Test
    fun `success without attachments skips file deletion`() = runTest {
        val record = aRecord(categoryId = category.id)
        val recordRepo = FakeServiceRecordRepository(listOf(record), category)
        val attachmentRepo = FakeAttachmentRepository()
        val scheduler = FakeReminderScheduler()
        val useCase = DeleteServiceRecordsUseCase(recordRepo, attachmentRepo, scheduler)

        val result = useCase(setOf(record.id))

        assertIs<DataResult.Success<Unit>>(result)
        assertTrue(attachmentRepo.deletedFiles.isEmpty())
        assertEquals(1, scheduler.immediateChecks)
    }

    @Test
    fun `repository failure returns failure without deleting files or calling scheduler`() = runTest {
        val record = aRecord(categoryId = category.id)
        val recordRepo = FakeServiceRecordRepository(
            initial = listOf(record),
            category = category,
            initialAttachments = mapOf(record.id to listOf(anAttachment(relativePath = "photo/1.jpg")))
        ).apply {
            writeError = DataError.Local.Unknown
        }
        val attachmentRepo = FakeAttachmentRepository()
        val scheduler = FakeReminderScheduler()
        val useCase = DeleteServiceRecordsUseCase(recordRepo, attachmentRepo, scheduler)

        val result = useCase(setOf(record.id))

        assertEquals(DataResult.Failure(DataError.Local.Unknown), result)
        assertTrue(attachmentRepo.deletedFiles.isEmpty())
        assertEquals(0, scheduler.immediateChecks)
    }

    @Test
    fun `scheduler failure is best-effort and still returns success`() = runTest {
        val record = aRecord(categoryId = category.id)
        val recordRepo = FakeServiceRecordRepository(listOf(record), category)
        val attachmentRepo = FakeAttachmentRepository()
        val scheduler = FakeReminderScheduler().apply {
            immediateCheckError = IllegalStateException("scheduler unavailable")
        }
        val useCase = DeleteServiceRecordsUseCase(recordRepo, attachmentRepo, scheduler)

        val result = useCase(setOf(ServiceRecordId(record.id.value)))

        assertIs<DataResult.Success<Unit>>(result)
        assertEquals(1, scheduler.immediateChecks)
    }
}

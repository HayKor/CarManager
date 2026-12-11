package ru.haykor.carmanager.core.domain.usecase

import kotlinx.coroutines.test.runTest
import org.junit.Test
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.fixtures.FakeAttachmentRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeReminderScheduler
import ru.haykor.carmanager.core.domain.fixtures.FakeServiceBundleRepository
import ru.haykor.carmanager.core.domain.fixtures.aBundle
import ru.haykor.carmanager.core.domain.fixtures.aBundleDetails
import ru.haykor.carmanager.core.domain.fixtures.anAttachment
import ru.haykor.carmanager.core.result.DataResult
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class DeleteServiceBundleUseCaseTest {

    @Test
    fun `success deletes bundle, cleans up attachments, and requests reminder check`() = runTest {
        val bundle = aBundle()
        val details = aBundleDetails(
            bundle = bundle,
            attachments = listOf(anAttachment(relativePath = "attachments/1.pdf"))
        )
        val bundleRepo = FakeServiceBundleRepository(listOf(details))
        val attachmentRepo = FakeAttachmentRepository()
        val scheduler = FakeReminderScheduler()
        val useCase = DeleteServiceBundleUseCase(bundleRepo, attachmentRepo, scheduler)

        val result = useCase(bundle.id)

        assertIs<DataResult.Success<Unit>>(result)
        assertEquals(listOf(bundle.id), bundleRepo.deletedIds)
        assertEquals(listOf(listOf("attachments/1.pdf")), attachmentRepo.deletedFiles)
        assertEquals(1, scheduler.immediateChecks)
    }

    @Test
    fun `failure does not delete attachment files or schedule reminder check`() = runTest {
        val bundle = aBundle()
        val details = aBundleDetails(
            bundle = bundle,
            attachments = listOf(anAttachment(relativePath = "attachments/1.pdf"))
        )
        val bundleRepo = FakeServiceBundleRepository(listOf(details)).apply {
            writeError = DataError.Local.Unknown
        }
        val attachmentRepo = FakeAttachmentRepository()
        val scheduler = FakeReminderScheduler()
        val useCase = DeleteServiceBundleUseCase(bundleRepo, attachmentRepo, scheduler)

        val result = useCase(bundle.id)

        assertEquals(DataResult.Failure(DataError.Local.Unknown), result)
        assertTrue(attachmentRepo.deletedFiles.isEmpty())
        assertEquals(0, scheduler.immediateChecks)
    }
}

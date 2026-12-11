package ru.haykor.carmanager.core.domain.usecase

import kotlinx.coroutines.test.runTest
import org.junit.Test
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.fixtures.FakeAttachmentRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeCarRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeReminderScheduler
import ru.haykor.carmanager.core.domain.fixtures.aCar
import ru.haykor.carmanager.core.result.DataResult
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class DeleteCarUseCaseTest {

    @Test
    fun `deletes car, cleans up car photo and all record and bundle attachments, and requests reminder check`() =
        runTest {
            val car = aCar(photoUri = "photo/car.jpg")
            val carRepo = FakeCarRepository(listOf(car)).apply {
                deleteAttachmentPaths = mapOf(
                    car.id to listOf("attachments/record.jpg", "attachments/bundle.pdf")
                )
            }
            val attachmentRepo = FakeAttachmentRepository()
            val scheduler = FakeReminderScheduler()
            val useCase = DeleteCarUseCase(carRepo, attachmentRepo, scheduler)

            val result = useCase(car.id)

            assertIs<DataResult.Success<Unit>>(result)
            assertEquals(listOf(car.id), carRepo.deleted)
            assertEquals(
                listOf(listOf("photo/car.jpg", "attachments/record.jpg", "attachments/bundle.pdf")),
                attachmentRepo.deletedFiles
            )
            assertEquals(1, scheduler.immediateChecks)
        }

    @Test
    fun `failure skips file cleanup and reminder check`() = runTest {
        val car = aCar(photoUri = "photo/car.jpg")
        val carRepo = FakeCarRepository(listOf(car)).apply {
            deleteError = DataError.Local.Unknown
        }
        val attachmentRepo = FakeAttachmentRepository()
        val scheduler = FakeReminderScheduler()
        val useCase = DeleteCarUseCase(carRepo, attachmentRepo, scheduler)

        val result = useCase(car.id)

        assertEquals(DataResult.Failure(DataError.Local.Unknown), result)
        assertTrue(attachmentRepo.deletedFiles.isEmpty())
        assertEquals(0, scheduler.immediateChecks)
    }
}

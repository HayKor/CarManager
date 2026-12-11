package ru.haykor.carmanager.core.domain.usecase

import dev.zacsweers.metro.Inject
import ru.haykor.carmanager.core.domain.ServiceBundleId
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.repository.AttachmentRepository
import ru.haykor.carmanager.core.domain.repository.ReminderScheduler
import ru.haykor.carmanager.core.domain.repository.ServiceBundleRepository
import ru.haykor.carmanager.core.result.DataResult
import ru.haykor.carmanager.core.result.EmptyResult
import kotlin.coroutines.cancellation.CancellationException

@Inject
class DeleteServiceBundleUseCase(
    private val bundleRepository: ServiceBundleRepository,
    private val attachmentRepository: AttachmentRepository,
    private val scheduler: ReminderScheduler
) {
    suspend operator fun invoke(id: ServiceBundleId): EmptyResult<DataError> =
        when (val result = bundleRepository.delete(id)) {
            is DataResult.Failure -> DataResult.Failure(result.error)

            is DataResult.Success -> {
                if (result.data.isNotEmpty()) {
                    attachmentRepository.deleteFiles(result.data)
                }
                try {
                    scheduler.requestImmediateCheck()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                }
                DataResult.Success(Unit)
            }
        }
}

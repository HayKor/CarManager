package ru.haykor.carmanager.core.domain.usecase

import dev.zacsweers.metro.Inject
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.repository.AttachmentRepository
import ru.haykor.carmanager.core.domain.repository.ReminderScheduler
import ru.haykor.carmanager.core.domain.repository.ServiceRecordRepository
import ru.haykor.carmanager.core.result.DataResult
import ru.haykor.carmanager.core.result.EmptyResult
import kotlin.coroutines.cancellation.CancellationException

@Inject
class DeleteServiceRecordsUseCase(
    private val recordRepository: ServiceRecordRepository,
    private val attachmentRepository: AttachmentRepository,
    private val scheduler: ReminderScheduler
) {
    suspend operator fun invoke(ids: Set<ServiceRecordId>): EmptyResult<DataError> {
        if (ids.isEmpty()) return DataResult.Success(Unit)

        return when (val result = recordRepository.deleteAll(ids)) {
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
}

package ru.haykor.carmanager.core.domain.usecase

import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.first
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceBundleDraftParser
import ru.haykor.carmanager.core.domain.ServiceBundleParseResult
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.model.BundleEditorMode
import ru.haykor.carmanager.core.domain.model.BundleField
import ru.haykor.carmanager.core.domain.model.BundleFieldError
import ru.haykor.carmanager.core.domain.model.BundleItemField
import ru.haykor.carmanager.core.domain.model.MileageOutOfSequence
import ru.haykor.carmanager.core.domain.model.ServiceBundleFormInput
import ru.haykor.carmanager.core.domain.repository.CarRepository
import ru.haykor.carmanager.core.domain.repository.ReminderScheduler
import ru.haykor.carmanager.core.domain.repository.ServiceBundleRepository
import ru.haykor.carmanager.core.domain.repository.ServiceRecordRepository
import ru.haykor.carmanager.core.result.AppError
import ru.haykor.carmanager.core.result.DataResult
import ru.haykor.carmanager.core.result.EmptyResult
import ru.haykor.carmanager.core.result.getOrReturn
import ru.haykor.carmanager.core.result.map
import ru.haykor.carmanager.core.result.mapError
import kotlin.coroutines.cancellation.CancellationException

@Inject
class SaveServiceBundleUseCase(
    private val bundles: ServiceBundleRepository,
    private val records: ServiceRecordRepository,
    private val cars: CarRepository,
    private val parser: ServiceBundleDraftParser,
    private val scheduler: ReminderScheduler
) {
    suspend operator fun invoke(
        mode: BundleEditorMode,
        input: ServiceBundleFormInput,
        carId: CarId,
        resolution: MileageResolution = MileageResolution.ASK
    ): EmptyResult<SaveBundleError> {
        val draft = when (val parsed = parser.parse(input)) {
            is ServiceBundleParseResult.Invalid -> {
                return DataResult.Failure(SaveBundleError.FieldErrors(parsed.errors, parsed.itemErrors))
            }

            is ServiceBundleParseResult.Valid -> parsed.draft
        }

        val carMileage = cars.observeCar(carId).first()?.mileage ?: return DataResult.Failure(
            SaveBundleError.Data(DataError.Local.Unknown)
        )

        val excludeBundleId = (mode as? BundleEditorMode.Edit)?.bundleId
        val bounds = records.mileageBounds(
            carId = carId,
            date = draft.date,
            excludeId = null,
            excludeBundleId = excludeBundleId
        ).getOrReturn { return DataResult.Failure(SaveBundleError.Data(it)) }

        val lower = bounds.lower
        val upper = bounds.upper
        val mileage = draft.atMileage
        if ((lower != null && mileage < lower) || (upper != null && mileage > upper)) {
            return DataResult.Failure(
                SaveBundleError.FieldErrors(
                    errors = mapOf(BundleField.AT_MILEAGE to MileageOutOfSequence(lower, upper, mileage))
                )
            )
        }
        val isLatest = upper == null

        if (resolution == MileageResolution.ASK && isLatest && draft.atMileage < carMileage) {
            return DataResult.Failure(SaveBundleError.MileageMismatch(carMileage, draft.atMileage))
        }

        val newCarMileage: Long? = draft.atMileage.takeIf {
            isLatest && it != carMileage && (resolution == MileageResolution.UPDATE_CAR || it > carMileage)
        }
        val newCarMileageAt = draft.date.takeIf { newCarMileage != null }

        val result = when (mode) {
            is BundleEditorMode.Create -> bundles.createWithMileage(
                draft = draft,
                newCarMileage = newCarMileage,
                newCarMileageAt = newCarMileageAt
            ).map { }

            is BundleEditorMode.Edit -> bundles.updateWithMileage(
                id = mode.bundleId,
                draft = draft,
                newCarMileage = newCarMileage,
                newCarMileageAt = newCarMileageAt
            )
        }.mapError(SaveBundleError::Data)

        if (result is DataResult.Success) {
            try {
                scheduler.requestImmediateCheck()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
            }
        }
        return result
    }
}

sealed interface SaveBundleError : AppError {
    data class FieldErrors(
        val errors: Map<BundleField, BundleFieldError> = emptyMap(),
        val itemErrors: Map<String, Map<BundleItemField, BundleFieldError>> = emptyMap()
    ) : SaveBundleError

    data class MileageMismatch(val carMileage: Long, val recordMileage: Long) : SaveBundleError
    data class Data(val dataError: DataError) : SaveBundleError
}

package ru.haykor.carmanager.core.domain.usecase

import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.first
import ru.haykor.carmanager.core.domain.model.Attachment
import ru.haykor.carmanager.core.domain.model.Car
import ru.haykor.carmanager.core.domain.model.EditorMode
import ru.haykor.carmanager.core.domain.model.ReminderRule
import ru.haykor.carmanager.core.domain.model.ServiceCategory
import ru.haykor.carmanager.core.domain.model.ServiceRecord
import ru.haykor.carmanager.core.domain.model.ServiceRecordFormInput
import ru.haykor.carmanager.core.domain.repository.CarRepository
import ru.haykor.carmanager.core.domain.repository.ReminderRuleRepository
import ru.haykor.carmanager.core.domain.repository.ServiceCategoryRepository
import ru.haykor.carmanager.core.domain.repository.ServiceRecordRepository
import kotlin.time.Clock

data class ServiceEditorData(
    val input: ServiceRecordFormInput,
    val car: Car,
    val categories: List<ServiceCategory>,
    val rules: List<ReminderRule>
)

@Inject
class GetInitialServiceEditorDataUseCase(
    private val cars: CarRepository,
    private val records: ServiceRecordRepository,
    private val categories: ServiceCategoryRepository,
    private val rules: ReminderRuleRepository,
    private val clock: Clock
) {
    suspend operator fun invoke(mode: EditorMode): ServiceEditorData? {
        val allCategories = categories.observeAll().first()
        val allRules = rules.observeRules().first()

        return when (mode) {
            is EditorMode.Create -> {
                val car = cars.observeCar(mode.carId).first() ?: return null
                ServiceEditorData(
                    input = ServiceRecordFormInput(
                        carId = car.id,
                        categoryId = allCategories.first().id,
                        date = clock.now().toEpochMilliseconds(),
                        atMileage = car.mileage.toString()
                    ),
                    car = car,
                    categories = allCategories,
                    rules = allRules
                )
            }

            is EditorMode.Edit -> {
                val recordDetails = records.observeById(mode.recordId).first() ?: return null
                val car = cars.observeCar(recordDetails.record.carId).first() ?: return null
                ServiceEditorData(
                    input = recordDetails.record.toFormInput(recordDetails.attachments),
                    car = car,
                    categories = allCategories,
                    rules = allRules
                )
            }
        }
    }

    private fun ServiceRecord.toFormInput(attachments: List<Attachment>) = ServiceRecordFormInput(
        carId = carId,
        categoryId = categoryId,
        atMileage = atMileage.toString(),
        price = price?.toString() ?: "",
        note = note.orEmpty(),
        attachments = attachments,
        date = date,
        nextDueKm = nextDueKm?.toString() ?: "",
        nextDueDate = nextDueDate
    )
}

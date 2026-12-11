package ru.haykor.carmanager.core.domain.usecase

import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.first
import ru.haykor.carmanager.core.domain.model.BundleEditorMode
import ru.haykor.carmanager.core.domain.model.Car
import ru.haykor.carmanager.core.domain.model.ReminderRule
import ru.haykor.carmanager.core.domain.model.ServiceBundleDetails
import ru.haykor.carmanager.core.domain.model.ServiceBundleFormInput
import ru.haykor.carmanager.core.domain.model.ServiceBundleItemFormInput
import ru.haykor.carmanager.core.domain.model.ServiceCategory
import ru.haykor.carmanager.core.domain.repository.CarRepository
import ru.haykor.carmanager.core.domain.repository.ReminderRuleRepository
import ru.haykor.carmanager.core.domain.repository.ServiceBundleRepository
import ru.haykor.carmanager.core.domain.repository.ServiceCategoryRepository
import kotlin.time.Clock
import kotlin.uuid.Uuid

data class BundleEditorData(
    val input: ServiceBundleFormInput,
    val car: Car,
    val categories: List<ServiceCategory>,
    val rules: List<ReminderRule>
)

@Inject
class GetInitialBundleEditorDataUseCase(
    private val cars: CarRepository,
    private val bundles: ServiceBundleRepository,
    private val categories: ServiceCategoryRepository,
    private val rules: ReminderRuleRepository,
    private val clock: Clock
) {
    suspend operator fun invoke(mode: BundleEditorMode): BundleEditorData? {
        val allCategories = categories.observeAll().first()
        if (allCategories.isEmpty()) return null
        val allRules = rules.observeRules().first()

        return when (mode) {
            is BundleEditorMode.Create -> {
                val car = cars.observeCar(mode.carId).first() ?: return null
                BundleEditorData(
                    input = ServiceBundleFormInput(
                        carId = car.id,
                        date = clock.now().toEpochMilliseconds(),
                        atMileage = car.mileage.toString(),
                        items = listOf(
                            ServiceBundleItemFormInput(
                                key = Uuid.random().toString(),
                                categoryId = allCategories.first().id
                            )
                        )
                    ),
                    car = car,
                    categories = allCategories,
                    rules = allRules
                )
            }

            is BundleEditorMode.Edit -> {
                val details = bundles.observeById(mode.bundleId).first() ?: return null
                val car = cars.observeCar(details.bundle.carId).first() ?: return null
                BundleEditorData(
                    input = details.toFormInput(),
                    car = car,
                    categories = allCategories,
                    rules = allRules
                )
            }
        }
    }

    private fun ServiceBundleDetails.toFormInput() = ServiceBundleFormInput(
        carId = bundle.carId,
        title = bundle.title.orEmpty(),
        date = bundle.date,
        atMileage = bundle.atMileage.toString(),
        note = bundle.note.orEmpty(),
        useLumpSumTotal = bundle.totalPriceOverride != null,
        totalPrice = bundle.totalPriceOverride?.toString() ?: "",
        items = items.map { item ->
            ServiceBundleItemFormInput(
                key = item.record.id.value,
                existingRecordId = item.record.id,
                categoryId = item.record.categoryId,
                price = item.record.price?.toString() ?: "",
                note = item.record.note.orEmpty(),
                nextDueKm = item.record.nextDueKm?.toString() ?: "",
                nextDueDate = item.record.nextDueDate
            )
        },
        attachments = attachments
    )
}

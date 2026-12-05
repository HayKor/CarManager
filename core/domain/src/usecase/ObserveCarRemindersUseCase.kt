package ru.haykor.carmanager.core.domain.usecase

import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.model.Car
import ru.haykor.carmanager.core.domain.model.ReminderRule
import ru.haykor.carmanager.core.domain.model.ReminderStatus
import ru.haykor.carmanager.core.domain.model.ServiceCategory
import ru.haykor.carmanager.core.domain.model.ServiceRecord
import ru.haykor.carmanager.core.domain.reminder.ReminderCalculator
import ru.haykor.carmanager.core.domain.reminder.sortReminderStatuses
import ru.haykor.carmanager.core.domain.repository.CarRepository
import ru.haykor.carmanager.core.domain.repository.ReminderRuleRepository
import ru.haykor.carmanager.core.domain.repository.ServiceCategoryRepository
import ru.haykor.carmanager.core.domain.repository.ServiceRecordRepository
import kotlin.time.Clock

@Inject
class ObserveCarRemindersUseCase(
    private val cars: CarRepository,
    private val records: ServiceRecordRepository,
    private val categories: ServiceCategoryRepository,
    private val rules: ReminderRuleRepository,
    private val clock: Clock
) {
    operator fun invoke(carId: CarId): Flow<List<ReminderStatus>> = combine(
        cars.observeCar(carId),
        records.observeByCar(carId),
        categories.observeAll(),
        rules.observeRules()
    ) { car, recordDetails, allCategories, allRules ->
        if (car == null) {
            emptyList()
        } else {
            val now = clock.now()
            val zone = TimeZone.currentSystemDefault()
            sortReminderStatuses(
                buildReminderStatuses(
                    car = car,
                    records = recordDetails.map { it.record },
                    categories = allCategories,
                    rules = allRules,
                    today = now.toLocalDateTime(zone).date,
                    zone = zone
                )
            )
        }
    }
}

internal fun buildReminderStatuses(
    car: Car,
    records: List<ServiceRecord>,
    categories: List<ServiceCategory>,
    rules: List<ReminderRule>,
    today: LocalDate,
    zone: TimeZone
): List<ReminderStatus> = categories.mapNotNull { category ->
    val anchor = ReminderCalculator.anchorOf(records, category.id) ?: return@mapNotNull null
    val rule = ReminderCalculator.resolveRule(category.id, car.id, rules) ?: return@mapNotNull null
    ReminderCalculator.calculate(
        category = category,
        rule = rule,
        anchor = anchor,
        car = car,
        records = records,
        today = today,
        zone = zone
    )
}

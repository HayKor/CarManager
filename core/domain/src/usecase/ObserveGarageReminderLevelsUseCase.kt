package ru.haykor.carmanager.core.domain.usecase

import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.model.ReminderLevel
import ru.haykor.carmanager.core.domain.reminder.ReminderCalculator
import ru.haykor.carmanager.core.domain.repository.CarRepository
import ru.haykor.carmanager.core.domain.repository.ReminderRuleRepository
import ru.haykor.carmanager.core.domain.repository.ServiceCategoryRepository
import ru.haykor.carmanager.core.domain.repository.ServiceRecordRepository
import kotlin.time.Clock

@Inject
class ObserveGarageReminderLevelsUseCase(
    private val cars: CarRepository,
    private val records: ServiceRecordRepository,
    private val categories: ServiceCategoryRepository,
    private val rules: ReminderRuleRepository,
    private val clock: Clock
) {
    operator fun invoke(): Flow<Map<CarId, ReminderLevel>> = combine(
        cars.observeCars(),
        records.observeAll(),
        categories.observeAll(),
        rules.observeRules()
    ) { allCars, allRecords, allCategories, allRules ->
        val zone = TimeZone.currentSystemDefault()
        val today = clock.now().toLocalDateTime(zone).date
        val recordsByCar = allRecords.groupBy { it.carId }
        val rulesByCar = allRules.groupBy { it.carId }
        val defaultRules = rulesByCar[null].orEmpty()

        buildMap {
            for (car in allCars) {
                val carRecords = recordsByCar[car.id] ?: continue
                val carRules = rulesByCar[car.id].orEmpty()
                var worst = ReminderLevel.OK
                for (category in allCategories) {
                    val rule = ReminderCalculator.resolveRule(category.id, car.id, carRules)
                        ?: ReminderCalculator.resolveRule(category.id, car.id, defaultRules)
                        ?: continue
                    val anchor = ReminderCalculator.anchorOf(carRecords, category.id) ?: continue
                    val status = ReminderCalculator.calculate(category, rule, anchor, car, carRecords, today, zone)
                        ?: continue
                    if (status.level > worst) worst = status.level
                    if (worst == ReminderLevel.OVERDUE) break
                }
                if (worst != ReminderLevel.OK) put(car.id, worst)
            }
        }
    }
}

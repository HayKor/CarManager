package ru.haykor.carmanager.core.domain.usecase

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.fixtures.FakeCarRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeReminderRuleRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeServiceCategoryRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeServiceRecordRepository
import ru.haykor.carmanager.core.domain.fixtures.aCar
import ru.haykor.carmanager.core.domain.fixtures.aCategory
import ru.haykor.carmanager.core.domain.fixtures.aRecord
import ru.haykor.carmanager.core.domain.fixtures.clock
import ru.haykor.carmanager.core.domain.model.ReminderLevel
import ru.haykor.carmanager.core.domain.model.ReminderRule
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class ObserveGarageReminderLevelsUseCaseTest {

    private val first = aCar(mileage = 109_000)
    private val second = aCar(mileage = 59_000)
    private val oil = aCategory(name = "Oil Change")
    private val brakes = aCategory(name = "Brakes")
    private val brakeRecord = aRecord(carId = first.id, categoryId = brakes.id, atMileage = 104_000)
    private val cars = FakeCarRepository(listOf(first, second))
    private val records = FakeServiceRecordRepository(
        listOf(
            aRecord(carId = first.id, categoryId = oil.id, atMileage = 100_000),
            brakeRecord,
            aRecord(carId = second.id, categoryId = brakes.id, atMileage = 54_500)
        ),
        oil
    )
    private val rules = FakeReminderRuleRepository(
        listOf(
            ReminderRule(oil.id, null, intervalKm = 10_000, intervalMonths = null, enabled = true),
            ReminderRule(brakes.id, null, intervalKm = 5_000, intervalMonths = null, enabled = true)
        )
    )
    private val observeLevels = ObserveGarageReminderLevelsUseCase(
        cars,
        records,
        FakeServiceCategoryRepository(listOf(oil, brakes)),
        rules,
        clock
    )

    @Test
    fun `worst severity per car honors Custom and Off over Default`() = runTest {
        val snapshots = collectLevels()
        assertEquals(mapOf(first.id to ReminderLevel.OVERDUE, second.id to ReminderLevel.SOON), snapshots.last())

        rules.setCarRule(first.id, brakes.id, intervalKm = 10_000, intervalMonths = null, enabled = true)
        runCurrent()
        assertEquals(mapOf(first.id to ReminderLevel.SOON, second.id to ReminderLevel.SOON), snapshots.last())

        rules.clearCarRule(first.id, brakes.id)
        runCurrent()
        assertEquals(mapOf(first.id to ReminderLevel.OVERDUE, second.id to ReminderLevel.SOON), snapshots.last())

        rules.setCarRule(first.id, brakes.id, intervalKm = null, intervalMonths = null, enabled = false)
        runCurrent()
        assertEquals(mapOf(first.id to ReminderLevel.SOON, second.id to ReminderLevel.SOON), snapshots.last())
    }

    @Test
    fun `mileage correction and anchor deletion each clear the badge when only OK remains`() = runTest {
        val snapshots = collectLevels()
        assertEquals(mapOf(first.id to ReminderLevel.OVERDUE, second.id to ReminderLevel.SOON), snapshots.last())

        cars.updateMileage(first.id, 108_000)
        runCurrent()
        assertEquals(mapOf(second.id to ReminderLevel.SOON), snapshots.last())

        cars.updateMileage(first.id, 108_500)
        runCurrent()
        assertEquals(mapOf(first.id to ReminderLevel.SOON, second.id to ReminderLevel.SOON), snapshots.last())

        records.delete(brakeRecord.id)
        runCurrent()
        assertEquals(mapOf(second.id to ReminderLevel.SOON), snapshots.last())
    }

    private fun TestScope.collectLevels(): List<Map<CarId, ReminderLevel>> {
        val snapshots = mutableListOf<Map<CarId, ReminderLevel>>()
        backgroundScope.launch { observeLevels().collect { snapshots += it } }
        runCurrent()
        return snapshots
    }
}

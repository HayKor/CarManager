package ru.haykor.carmanager.core.domain.usecase

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Test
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
import ru.haykor.carmanager.core.domain.model.ReminderStatus
import ru.haykor.carmanager.core.domain.model.ServiceCategory
import ru.haykor.carmanager.core.domain.model.ServiceRecordDraft
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ObserveCarRemindersUseCaseTest {

    private val car = aCar(mileage = 110_000)
    private val oil = aCategory(name = "Oil change")

    private fun rule(category: ServiceCategory, intervalKm: Long, enabled: Boolean = true) = ReminderRule(
        categoryId = category.id,
        carId = null,
        intervalKm = intervalKm,
        intervalMonths = null,
        enabled = enabled
    )

    private fun useCase(
        cars: FakeCarRepository = FakeCarRepository(listOf(car)),
        records: FakeServiceRecordRepository = FakeServiceRecordRepository(emptyList(), oil),
        categories: List<ServiceCategory> = listOf(oil),
        rules: List<ReminderRule> = listOf(rule(oil, 10_000))
    ) = ObserveCarRemindersUseCase(
        cars = cars,
        records = records,
        categories = FakeServiceCategoryRepository(categories),
        rules = FakeReminderRuleRepository(rules),
        clock = clock
    )

    @Test
    fun `combined flow emits after a record change`() = runTest {
        val initial = aRecord(carId = car.id, categoryId = oil.id, atMileage = 100_000, date = 0)
        val records = FakeServiceRecordRepository(listOf(initial), oil)
        val sut = useCase(records = records)

        val emissions = mutableListOf<List<ReminderStatus>>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            sut(car.id).take(2).collect { emissions += it }
        }
        advanceUntilIdle()
        assertEquals(initial.id, emissions.single().single().anchor.id)

        records.create(
            ServiceRecordDraft(
                carId = car.id,
                atMileage = 100_000,
                price = null,
                categoryId = oil.id,
                note = null,
                photoUri = null,
                date = 1_000
            )
        )
        advanceUntilIdle()

        assertTrue(job.isCompleted)
        assertEquals(2, emissions.size)
        assertNotEquals(initial.id, emissions.last().single().anchor.id)
    }

    @Test
    fun `disabled rule is hidden`() = runTest {
        val records = FakeServiceRecordRepository(
            listOf(aRecord(carId = car.id, categoryId = oil.id, atMileage = 100_000, date = 0)),
            oil
        )
        val sut = useCase(records = records, rules = listOf(rule(oil, 10_000, enabled = false)))

        assertTrue(sut(car.id).first().isEmpty())
    }

    @Test
    fun `category without a record is hidden`() = runTest {
        val other = aCategory(name = "Brakes")
        val records = FakeServiceRecordRepository(
            listOf(aRecord(carId = car.id, categoryId = oil.id, atMileage = 100_000, date = 0)),
            oil
        )
        val sut = useCase(
            records = records,
            categories = listOf(oil, other),
            rules = listOf(rule(oil, 10_000), rule(other, 10_000))
        )

        val statuses = sut(car.id).first()

        assertEquals(listOf(oil.id), statuses.map { it.category.id })
    }

    @Test
    fun `statuses are sorted by severity then smallest remaining`() = runTest {
        val overdue = aCategory(name = "Overdue")
        val soon = aCategory(name = "Soon")
        val ok = aCategory(name = "Ok")
        val records = FakeServiceRecordRepository(
            listOf(
                aRecord(carId = car.id, categoryId = overdue.id, atMileage = 100_000, date = 0),
                aRecord(carId = car.id, categoryId = soon.id, atMileage = 100_000, date = 1),
                aRecord(carId = car.id, categoryId = ok.id, atMileage = 100_000, date = 2)
            ),
            oil
        )
        val sut = useCase(
            records = records,
            categories = listOf(ok, soon, overdue),
            rules = listOf(rule(ok, 20_000), rule(soon, 10_500), rule(overdue, 10_000))
        )

        val statuses = sut(car.id).first()

        assertEquals(listOf(overdue.id, soon.id, ok.id), statuses.map { it.category.id })
        assertEquals(listOf(ReminderLevel.OVERDUE, ReminderLevel.SOON, ReminderLevel.OK), statuses.map { it.level })
    }
}

package ru.haykor.carmanager.core.domain.usecase

import kotlinx.coroutines.test.runTest
import org.junit.Test
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.fixtures.FakeReminderRepository
import ru.haykor.carmanager.core.domain.fixtures.aCar
import ru.haykor.carmanager.core.domain.fixtures.aCategory
import ru.haykor.carmanager.core.domain.fixtures.aRecord
import ru.haykor.carmanager.core.domain.fixtures.clock
import ru.haykor.carmanager.core.domain.model.ReminderLevel
import ru.haykor.carmanager.core.domain.model.ReminderRule
import ru.haykor.carmanager.core.domain.model.ReminderSnapshot
import ru.haykor.carmanager.core.result.DataResult
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CheckRemindersUseCaseTest {

    private val car = aCar(mileage = 110_000)
    private val category = aCategory(name = "Oil change")
    private val anchor = aRecord(
        carId = car.id,
        categoryId = category.id,
        atMileage = 100_000,
        date = 0
    ).copy(nextDueKm = 105_000)
    private val rule = ReminderRule(
        categoryId = category.id,
        carId = null,
        intervalKm = 5_000,
        intervalMonths = null,
        enabled = true
    )

    private fun DataResult<ReminderCheckResult, DataError>.data(): ReminderCheckResult = when (this) {
        is DataResult.Success -> data
        is DataResult.Failure -> throw AssertionError("Unexpected failure: $error")
    }

    private fun snapshot() = ReminderSnapshot(
        cars = listOf(car),
        records = listOf(anchor),
        categories = listOf(category),
        rules = listOf(rule),
        logs = emptyList(),
        snoozes = emptyList()
    )

    @Test
    fun `snapshot failure propagates`() = runTest {
        val repo = FakeReminderRepository().apply { loadError = DataError.Local.Unknown }
        val useCase = CheckRemindersUseCase(repo, clock)

        val result = useCase(notificationsEnabled = true)

        assertEquals(DataResult.Failure(DataError.Local.Unknown), result)
        assertTrue(repo.applied.isEmpty())
    }

    @Test
    fun `apply failure propagates`() = runTest {
        val repo = FakeReminderRepository(snapshot()).apply { applyError = DataError.Local.Unknown }
        val useCase = CheckRemindersUseCase(repo, clock)

        val result = useCase(notificationsEnabled = true)

        assertEquals(DataResult.Failure(DataError.Local.Unknown), result)
        assertEquals(1, repo.applied.size)
    }

    @Test
    fun `successful plan returns notifications and applies it`() = runTest {
        val repo = FakeReminderRepository(snapshot())
        val useCase = CheckRemindersUseCase(repo, clock)

        val result = useCase(notificationsEnabled = true)

        val data = result.data()
        val notification = data.notifications.single()
        assertEquals(car, notification.car)
        assertEquals(listOf(ReminderLevel.OVERDUE), notification.items.map { it.level })
        assertTrue(data.cancelCarIds.isEmpty())
        assertEquals(data.notifications, repo.applied.single().notifications)
    }

    @Test
    fun `no permission runs the planner but applies nothing`() = runTest {
        val repo = FakeReminderRepository(snapshot())
        val useCase = CheckRemindersUseCase(repo, clock)

        val result = useCase(notificationsEnabled = false)

        val data = result.data()
        assertTrue(data.notifications.isEmpty())
        assertTrue(data.cancelCarIds.isEmpty())
        assertTrue(repo.applied.isEmpty())
    }

    @Test
    fun `pending reminders are reported for cancellation when all statuses are OK`() = runTest {
        val okAnchor = aRecord(
            carId = car.id,
            categoryId = category.id,
            atMileage = 100_000,
            date = 0
        ).copy(nextDueKm = 200_000)
        val repo = FakeReminderRepository(snapshot().copy(records = listOf(okAnchor)))
        val useCase = CheckRemindersUseCase(repo, clock)

        val result = useCase(notificationsEnabled = true)

        val data = result.data()
        assertTrue(data.notifications.isEmpty())
        assertEquals(listOf(car.id), data.cancelCarIds)
        assertEquals(ReminderLevel.OK, repo.applied.single().logUpserts.single().lastLevel)
    }
}

package ru.haykor.carmanager.core.domain.usecase

import kotlinx.coroutines.test.runTest
import org.junit.Test
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.error.ReminderRuleError
import ru.haykor.carmanager.core.domain.fixtures.CarRuleCall
import ru.haykor.carmanager.core.domain.fixtures.CategoryRuleCall
import ru.haykor.carmanager.core.domain.fixtures.FakeReminderRuleRepository
import ru.haykor.carmanager.core.result.DataResult
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class SaveReminderRuleUseCaseTest {

    private val categoryId = ServiceCategoryId.random()
    private val carId = CarId.random()

    @Test
    fun `enabled with both intervals null requires an interval`() = runTest {
        val repo = FakeReminderRuleRepository()
        val useCase = SaveReminderRuleUseCase(repo)

        val result = useCase(ReminderRuleTarget.Category(categoryId), null, null, enabled = true)

        assertEquals(DataResult.Failure(ReminderRuleError.AtLeastOneIntervalRequired), result)
        assertTrue(repo.categoryCalls.isEmpty())
    }

    @Test
    fun `zero negative and oversized intervals are invalid`() = runTest {
        val repo = FakeReminderRuleRepository()
        val useCase = SaveReminderRuleUseCase(repo)

        listOf(0L, -5L, 10_000_000L).forEach { invalidKm ->
            val result = useCase(ReminderRuleTarget.Category(categoryId), invalidKm, null, enabled = true)
            assertEquals(DataResult.Failure(ReminderRuleError.InvalidInterval), result)
        }
        listOf(0, -1, 121).forEach { invalidMonths ->
            val result = useCase(ReminderRuleTarget.Category(categoryId), null, invalidMonths, enabled = true)
            assertEquals(DataResult.Failure(ReminderRuleError.InvalidInterval), result)
        }
        assertTrue(repo.categoryCalls.isEmpty())
    }

    @Test
    fun `disabled with null intervals succeeds`() = runTest {
        val repo = FakeReminderRuleRepository()
        val useCase = SaveReminderRuleUseCase(repo)

        val result = useCase(ReminderRuleTarget.Category(categoryId), null, null, enabled = false)

        assertIs<DataResult.Success<*>>(result)
        assertEquals(listOf(CategoryRuleCall(categoryId, null, null, false)), repo.categoryCalls)
    }

    @Test
    fun `category target calls the category rule repository method`() = runTest {
        val repo = FakeReminderRuleRepository()
        val useCase = SaveReminderRuleUseCase(repo)

        val result = useCase(ReminderRuleTarget.Category(categoryId), 10_000L, 12, enabled = true)

        assertIs<DataResult.Success<*>>(result)
        assertEquals(listOf(CategoryRuleCall(categoryId, 10_000L, 12, true)), repo.categoryCalls)
        assertTrue(repo.carCalls.isEmpty())
    }

    @Test
    fun `car target calls the car rule repository method`() = runTest {
        val repo = FakeReminderRuleRepository()
        val useCase = SaveReminderRuleUseCase(repo)

        val result = useCase(ReminderRuleTarget.Car(carId, categoryId), null, 6, enabled = true)

        assertIs<DataResult.Success<*>>(result)
        assertEquals(listOf(CarRuleCall(carId, categoryId, null, 6, true)), repo.carCalls)
        assertTrue(repo.categoryCalls.isEmpty())
    }

    @Test
    fun `repository failure maps to reminder rule data error`() = runTest {
        val repo = FakeReminderRuleRepository().apply { writeError = DataError.Local.Unknown }
        val useCase = SaveReminderRuleUseCase(repo)

        val result = useCase(ReminderRuleTarget.Car(carId, categoryId), 10_000L, null, enabled = true)

        assertEquals(DataResult.Failure(ReminderRuleError.Data(DataError.Local.Unknown)), result)
    }
}

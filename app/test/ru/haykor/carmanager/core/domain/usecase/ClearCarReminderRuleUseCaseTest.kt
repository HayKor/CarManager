package ru.haykor.carmanager.core.domain.usecase

import kotlinx.coroutines.test.runTest
import org.junit.Test
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.error.ReminderRuleError
import ru.haykor.carmanager.core.domain.fixtures.ClearCarRuleCall
import ru.haykor.carmanager.core.domain.fixtures.FakeReminderRuleRepository
import ru.haykor.carmanager.core.result.DataResult
import kotlin.test.assertEquals
import kotlin.test.assertIs

class ClearCarReminderRuleUseCaseTest {

    private val categoryId = ServiceCategoryId.random()
    private val carId = CarId.random()

    @Test
    fun `clears the car rule through the repository`() = runTest {
        val repo = FakeReminderRuleRepository()
        val useCase = ClearCarReminderRuleUseCase(repo)

        val result = useCase(carId, categoryId)

        assertIs<DataResult.Success<*>>(result)
        assertEquals(listOf(ClearCarRuleCall(carId, categoryId)), repo.clearCalls)
    }

    @Test
    fun `repository failure maps to reminder rule data error`() = runTest {
        val repo = FakeReminderRuleRepository().apply { writeError = DataError.Local.Unknown }
        val useCase = ClearCarReminderRuleUseCase(repo)

        val result = useCase(carId, categoryId)

        assertEquals(DataResult.Failure(ReminderRuleError.Data(DataError.Local.Unknown)), result)
    }
}

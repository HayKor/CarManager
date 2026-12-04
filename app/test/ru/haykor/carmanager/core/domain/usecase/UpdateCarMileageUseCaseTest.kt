package ru.haykor.carmanager.core.domain.usecase

import kotlinx.coroutines.test.runTest
import org.junit.Test
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.fixtures.FakeCarRepository
import ru.haykor.carmanager.core.domain.fixtures.aCar
import ru.haykor.carmanager.core.result.DataResult
import kotlin.test.assertEquals
import kotlin.test.assertIs

class UpdateCarMileageUseCaseTest {

    @Test
    fun `updates the car mileage through the repository`() = runTest {
        val car = aCar(mileage = 10_000L)
        val cars = FakeCarRepository(listOf(car))
        val useCase = UpdateCarMileageUseCase(cars)

        val result = useCase(car.id, 123_456L)

        assertIs<DataResult.Success<*>>(result)
        assertEquals(car.id to 123_456L, cars.updatedMileages.single())
    }

    @Test
    fun `returns the repository failure unchanged`() = runTest {
        val car = aCar(mileage = 10_000L)
        val cars = FakeCarRepository(listOf(car)).apply { updateMileageError = DataError.Local.Unknown }
        val useCase = UpdateCarMileageUseCase(cars)

        val result = useCase(car.id, 123_456L)

        assertEquals(DataResult.Failure(DataError.Local.Unknown), result)
    }
}

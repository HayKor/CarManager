package ru.haykor.carmanager.core.domain.usecase

import dev.zacsweers.metro.Inject
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.repository.CarRepository
import ru.haykor.carmanager.core.result.EmptyResult

@Inject
class UpdateCarMileageUseCase(private val cars: CarRepository) {
    suspend operator fun invoke(id: CarId, mileage: Long): EmptyResult<DataError> = cars.updateMileage(id, mileage)
}

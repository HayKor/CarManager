package ru.haykor.carmanager.core.data.repository

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import ru.haykor.carmanager.core.data.local.dao.CarDao
import ru.haykor.carmanager.core.data.mapper.toDomain
import ru.haykor.carmanager.core.data.mapper.toEntity
import ru.haykor.carmanager.core.data.mapper.toUpdate
import ru.haykor.carmanager.core.data.safeCall
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.model.Car
import ru.haykor.carmanager.core.domain.model.CarDraft
import ru.haykor.carmanager.core.domain.repository.CarRepository
import ru.haykor.carmanager.core.result.DataResult
import ru.haykor.carmanager.core.result.EmptyResult
import ru.haykor.carmanager.core.result.flatMap
import kotlin.time.Clock

@Inject
@ContributesBinding(AppScope::class)
class DefaultCarRepository(private val carDao: CarDao, private val clock: Clock) : CarRepository {

    override suspend fun create(draft: CarDraft): DataResult<CarId, DataError> = safeCall {
        val id = CarId.random()
        val now = clock.now().toEpochMilliseconds()
        carDao.insert(draft.toEntity(id, createdAt = now, updatedAt = now, mileageUpdatedAt = now))
        return@safeCall id
    }

    override suspend fun update(id: CarId, draft: CarDraft): EmptyResult<DataError> =
        safeCall { carDao.get(id) }.flatMap { current ->
            if (current == null) {
                DataResult.Failure(DataError.Local.Unknown)
            } else {
                safeCall {
                    val now = clock.now().toEpochMilliseconds()
                    carDao.update(
                        draft.toUpdate(
                            id = id,
                            now = now,
                            mileageUpdatedAt = if (draft.mileage != current.mileage) now else current.mileageUpdatedAt
                        )
                    )
                }
            }
        }

    override suspend fun delete(id: CarId): DataResult<List<String>, DataError> = safeCall {
        carDao.deleteCarCollectingAttachments(id)
    }

    override suspend fun updateMileage(id: CarId, mileage: Long): EmptyResult<DataError> = safeCall {
        val at = clock.now().toEpochMilliseconds()
        carDao.updateMileage(id, mileage, at)
    }.flatMap { updated ->
        if (updated == 0) DataResult.Failure(DataError.Local.Unknown) else DataResult.Success(Unit)
    }

    override fun observeCars(): Flow<List<Car>> = carDao.observeCars().map { entities ->
        entities.map { it.toDomain() }
    }

    override fun observeCar(id: CarId): Flow<Car?> = carDao.observeCar(id).map { entity ->
        entity?.toDomain()
    }

    override fun searchCars(query: String): Flow<List<Car>> = carDao.searchCars(query).map { entities ->
        entities.map { it.toDomain() }
    }
}

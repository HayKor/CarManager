package ru.haykor.carmanager.core.data.repository

import androidx.sqlite.SQLiteException
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import ru.haykor.carmanager.core.data.local.dao.CarDao
import ru.haykor.carmanager.core.data.local.dao.ServiceBundleDao
import ru.haykor.carmanager.core.data.mapper.toDetails
import ru.haykor.carmanager.core.data.mapper.toDomainGroup
import ru.haykor.carmanager.core.data.mapper.toDomainGroups
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.model.CarSearchResult
import ru.haykor.carmanager.core.domain.model.SearchFilters
import ru.haykor.carmanager.core.domain.repository.SearchRepository
import ru.haykor.carmanager.core.result.DataResult

@Inject
@ContributesBinding(AppScope::class)
class DefaultSearchRepository(private val carDao: CarDao, private val bundleDao: ServiceBundleDao) :
    SearchRepository {

    override fun search(
        words: List<String>,
        filters: SearchFilters
    ): Flow<DataResult<List<CarSearchResult>, DataError>> {
        val groups: Flow<List<CarSearchResult>> = if (words.isEmpty() && filters.isEmpty) {
            combine(
                carDao.observeAllWithRecords(),
                bundleDao.observeAll()
            ) { cars, bundles ->
                val bundlesByCar = bundles.groupBy { it.bundle.carId }
                cars.map { carWithRecords ->
                    carWithRecords.toDomainGroup(bundlesByCar[carWithRecords.car.id].orEmpty())
                }.sortedWith(compareBy({ it.car.createdAt }, { it.car.id.value }))
            }
        } else {
            val t1 = words.getOrNull(0)?.plus("*")
            val t2 = words.getOrNull(1)?.plus("*")
            val t3 = words.getOrNull(2)?.plus("*")
            val t4 = words.getOrNull(3)?.plus("*")
            val noCars = if (filters.carIds.isEmpty()) 1 else 0
            val carIds = filters.carIds.map { it.value }
            val noCats = if (filters.categories.isEmpty()) 1 else 0
            val categories = filters.categories.map { it.value }
            val from = filters.period?.from
            val to = filters.period?.to

            combine(
                carDao.searchCarsAndRecords(
                    t1 = t1,
                    t2 = t2,
                    t3 = t3,
                    t4 = t4,
                    noCars = noCars,
                    carIds = carIds,
                    noCats = noCats,
                    categories = categories,
                    from = from,
                    to = to
                ),
                bundleDao.searchBundles(
                    t1 = t1,
                    t2 = t2,
                    t3 = t3,
                    t4 = t4,
                    noCars = noCars,
                    carIds = carIds,
                    noCats = noCats,
                    categories = categories,
                    from = from,
                    to = to
                )
            ) { rows, bundles ->
                val bundlesByCar = bundles
                    .map { it.toDetails() }
                    .groupBy { it.bundle.carId }
                rows.toDomainGroups(bundlesByCar)
            }
        }
        return groups
            .map<List<CarSearchResult>, DataResult<List<CarSearchResult>, DataError>> { DataResult.Success(it) }
            .catch { throwable ->
                if (throwable is SQLiteException) {
                    emit(DataResult.Failure(DataError.Local.Unknown))
                } else {
                    throw throwable
                }
            }
    }
}

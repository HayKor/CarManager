package ru.haykor.carmanager.core.data.repository

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import ru.haykor.carmanager.core.data.local.dao.CategoryDeletionCheck
import ru.haykor.carmanager.core.data.local.dao.ServiceCategoryDao
import ru.haykor.carmanager.core.data.mapper.toDomain
import ru.haykor.carmanager.core.data.mapper.toEntity
import ru.haykor.carmanager.core.data.safeCall
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.error.CategoryError
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.model.ServiceCategory
import ru.haykor.carmanager.core.domain.repository.ServiceCategoryRepository
import ru.haykor.carmanager.core.result.DataResult
import ru.haykor.carmanager.core.result.EmptyResult
import ru.haykor.carmanager.core.result.flatMap

@Inject
@ContributesBinding(AppScope::class)
class DefaultServiceCategoryRepository(private val categoryDao: ServiceCategoryDao) : ServiceCategoryRepository {

    override fun observeAll(): Flow<List<ServiceCategory>> = categoryDao.observeAll().map { categoryEntities ->
        categoryEntities.map { it.toDomain() }
    }

    override suspend fun create(category: ServiceCategory): EmptyResult<DataError> = safeCall {
        categoryDao.insert(category.toEntity())
    }

    override suspend fun rename(id: ServiceCategoryId, name: String): EmptyResult<DataError> = safeCall {
        categoryDao.rename(id, name)
    }.flatMap { updated ->
        if (updated == 0) DataResult.Failure(DataError.Local.Unknown) else DataResult.Success(Unit)
    }

    override suspend fun checkCanDelete(id: ServiceCategoryId): EmptyResult<CategoryError> = safeCall {
        categoryDao.checkDeletionEligibility(id)
    }.toCategoryDeleteResult()

    override suspend fun delete(id: ServiceCategoryId): EmptyResult<CategoryError> = safeCall {
        categoryDao.deleteIfAllowed(id)
    }.toCategoryDeleteResult()

    private fun DataResult<CategoryDeletionCheck, DataError>.toCategoryDeleteResult(): EmptyResult<CategoryError> =
        when (this) {
            is DataResult.Failure -> DataResult.Failure(CategoryError.Data(error))

            is DataResult.Success -> when (data) {
                CategoryDeletionCheck.ALLOWED -> DataResult.Success(Unit)
                CategoryDeletionCheck.IN_USE -> DataResult.Failure(CategoryError.InUse)
                CategoryDeletionCheck.LAST_CATEGORY -> DataResult.Failure(CategoryError.LastCategory)
                CategoryDeletionCheck.NOT_FOUND -> DataResult.Failure(CategoryError.Data(DataError.Local.Unknown))
            }
        }
}

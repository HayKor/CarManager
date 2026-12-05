package ru.haykor.carmanager.core.domain.repository

import kotlinx.coroutines.flow.Flow
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.error.CategoryError
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.model.ServiceCategory
import ru.haykor.carmanager.core.result.EmptyResult

interface ServiceCategoryRepository {
    fun observeAll(): Flow<List<ServiceCategory>>
    suspend fun create(category: ServiceCategory): EmptyResult<DataError>
    suspend fun rename(id: ServiceCategoryId, name: String): EmptyResult<DataError>
    suspend fun checkCanDelete(id: ServiceCategoryId): EmptyResult<CategoryError>
    suspend fun delete(id: ServiceCategoryId): EmptyResult<CategoryError>
}

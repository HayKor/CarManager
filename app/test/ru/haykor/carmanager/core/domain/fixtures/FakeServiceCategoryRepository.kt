package ru.haykor.carmanager.core.domain.fixtures

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.error.CategoryError
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.model.ServiceCategory
import ru.haykor.carmanager.core.domain.repository.ServiceCategoryRepository
import ru.haykor.carmanager.core.result.DataResult
import ru.haykor.carmanager.core.result.EmptyResult

internal class FakeServiceCategoryRepository(
    initialCategories: List<ServiceCategory> = emptyList(),
    var inUseIds: Set<ServiceCategoryId> = emptySet(),
    var writeError: DataError? = null,
    var checkError: CategoryError? = null,
    var deleteError: CategoryError? = null
) : ServiceCategoryRepository {

    private val categoriesFlow = MutableStateFlow(initialCategories)

    fun emit(categories: List<ServiceCategory>) {
        categoriesFlow.value = categories
    }

    override fun observeAll(): Flow<List<ServiceCategory>> = categoriesFlow

    override suspend fun create(category: ServiceCategory): EmptyResult<DataError> {
        writeError?.let { return DataResult.Failure(it) }
        categoriesFlow.value = (categoriesFlow.value + category).sortedBy { it.name.lowercase() }
        return DataResult.Success(Unit)
    }

    override suspend fun rename(id: ServiceCategoryId, name: String): EmptyResult<DataError> {
        writeError?.let { return DataResult.Failure(it) }
        val current = categoriesFlow.value
        if (current.none { it.id == id }) return DataResult.Failure(DataError.Local.Unknown)
        categoriesFlow.value = current
            .map { if (it.id == id) it.copy(name = name) else it }
            .sortedBy { it.name.lowercase() }
        return DataResult.Success(Unit)
    }

    override suspend fun checkCanDelete(id: ServiceCategoryId): EmptyResult<CategoryError> {
        checkError?.let { return DataResult.Failure(it) }
        return deletionCheck(id)
    }

    override suspend fun delete(id: ServiceCategoryId): EmptyResult<CategoryError> {
        deleteError?.let { return DataResult.Failure(it) }
        val check = deletionCheck(id)
        if (check is DataResult.Failure) return check
        categoriesFlow.value = categoriesFlow.value.filterNot { it.id == id }
        return DataResult.Success(Unit)
    }

    private fun deletionCheck(id: ServiceCategoryId): EmptyResult<CategoryError> {
        val current = categoriesFlow.value
        if (current.none { it.id == id }) return DataResult.Failure(CategoryError.Data(DataError.Local.Unknown))
        if (id in inUseIds) return DataResult.Failure(CategoryError.InUse)
        if (current.size <= 1) return DataResult.Failure(CategoryError.LastCategory)
        return DataResult.Success(Unit)
    }
}

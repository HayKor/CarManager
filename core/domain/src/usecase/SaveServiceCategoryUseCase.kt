package ru.haykor.carmanager.core.domain.usecase

import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.first
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.error.CategoryError
import ru.haykor.carmanager.core.domain.model.ServiceCategory
import ru.haykor.carmanager.core.domain.repository.ServiceCategoryRepository
import ru.haykor.carmanager.core.result.DataResult
import ru.haykor.carmanager.core.result.EmptyResult
import ru.haykor.carmanager.core.result.mapError

@Inject
class SaveServiceCategoryUseCase(private val repo: ServiceCategoryRepository) {

    fun validate(
        rawName: String,
        existing: List<ServiceCategory>,
        excludeId: ServiceCategoryId? = null
    ): CategoryError? {
        val trimmed = rawName.trim()
        if (trimmed.isEmpty()) return CategoryError.NameRequired
        if (trimmed.length > MAX_NAME_LENGTH) return CategoryError.NameTooLong(MAX_NAME_LENGTH)
        if (existing.any { it.id != excludeId && it.name.equals(trimmed, ignoreCase = true) }) {
            return CategoryError.DuplicateName
        }
        return null
    }

    suspend operator fun invoke(id: ServiceCategoryId?, rawName: String): EmptyResult<CategoryError> {
        val existing = repo.observeAll().first()
        validate(rawName = rawName, existing = existing, excludeId = id)?.let { error ->
            return DataResult.Failure(error)
        }

        val trimmed = rawName.trim()
        val result = if (id == null) {
            repo.create(ServiceCategory(id = ServiceCategoryId.random(), name = trimmed))
        } else {
            repo.rename(id = id, name = trimmed)
        }
        return result.mapError { CategoryError.Data(it) }
    }

    companion object {
        const val MAX_NAME_LENGTH = 50
    }
}

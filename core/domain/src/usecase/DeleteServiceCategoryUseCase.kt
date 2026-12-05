package ru.haykor.carmanager.core.domain.usecase

import dev.zacsweers.metro.Inject
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.error.CategoryError
import ru.haykor.carmanager.core.domain.repository.ServiceCategoryRepository
import ru.haykor.carmanager.core.result.EmptyResult

@Inject
class DeleteServiceCategoryUseCase(private val repo: ServiceCategoryRepository) {

    suspend operator fun invoke(id: ServiceCategoryId): EmptyResult<CategoryError> = repo.delete(id)
}

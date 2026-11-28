package ru.haykor.carmanager.core.domain.model

import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceCategoryId

data class SearchFilters(
    val carIds: Set<CarId> = emptySet(),
    val categories: Set<ServiceCategoryId> = emptySet(),
    val period: DateRange? = null
) {
    val isEmpty: Boolean
        get() = carIds.isEmpty() && categories.isEmpty() && period == null
}

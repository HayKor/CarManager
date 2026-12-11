package ru.haykor.carmanager.core.domain.usecase

import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.model.ServiceTimelineItem
import ru.haykor.carmanager.core.domain.repository.ServiceBundleRepository
import ru.haykor.carmanager.core.domain.repository.ServiceRecordRepository

@Inject
class ObserveCarTimelineUseCase(
    private val recordRepository: ServiceRecordRepository,
    private val bundleRepository: ServiceBundleRepository
) {
    operator fun invoke(carId: CarId): Flow<List<ServiceTimelineItem>> = combine(
        recordRepository.observeStandaloneByCar(carId),
        bundleRepository.observeByCar(carId)
    ) { records, bundles ->
        (
            records.map(ServiceTimelineItem::SingleRecord) +
                bundles.map(ServiceTimelineItem::Bundle)
            ).sortedWith(compareByDescending<ServiceTimelineItem> { it.date }.thenByDescending { it.createdAt })
    }
}

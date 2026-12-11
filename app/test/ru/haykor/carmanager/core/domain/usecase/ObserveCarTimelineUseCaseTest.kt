package ru.haykor.carmanager.core.domain.usecase

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import ru.haykor.carmanager.core.domain.ServiceBundleId
import ru.haykor.carmanager.core.domain.fixtures.FakeServiceBundleRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeServiceRecordRepository
import ru.haykor.carmanager.core.domain.fixtures.aBundle
import ru.haykor.carmanager.core.domain.fixtures.aBundleDetails
import ru.haykor.carmanager.core.domain.fixtures.aCar
import ru.haykor.carmanager.core.domain.fixtures.aCategory
import ru.haykor.carmanager.core.domain.fixtures.aRecord
import ru.haykor.carmanager.core.domain.model.ServiceRecordDetails
import ru.haykor.carmanager.core.domain.model.ServiceTimelineItem
import kotlin.test.assertEquals

class ObserveCarTimelineUseCaseTest {

    @Test
    fun `combines standalone records and bundles newest-first without duplicating bundled items`() = runTest {
        val car = aCar()
        val cat = aCategory()
        val bundleId = ServiceBundleId.random()
        val standaloneOld = aRecord(carId = car.id, categoryId = cat.id, date = 100L, createdAt = 1L)
        val bundledChild =
            aRecord(carId = car.id, categoryId = cat.id, date = 200L, createdAt = 2L, bundleId = bundleId)
        val standaloneSameDateNewer = aRecord(carId = car.id, categoryId = cat.id, date = 200L, createdAt = 5L)

        val recordRepo = FakeServiceRecordRepository(
            initial = listOf(standaloneOld, bundledChild, standaloneSameDateNewer),
            category = cat
        )
        val bundle = aBundle(id = bundleId, carId = car.id, date = 200L, createdAt = 3L)
        val bundleDetails = aBundleDetails(
            bundle = bundle,
            items = listOf(ServiceRecordDetails(bundledChild, cat))
        )
        val bundleRepo = FakeServiceBundleRepository(listOf(bundleDetails))

        val timeline = ObserveCarTimelineUseCase(recordRepo, bundleRepo)(car.id).first()

        assertEquals(3, timeline.size)
        assertEquals(standaloneSameDateNewer.id, (timeline[0] as ServiceTimelineItem.SingleRecord).details.record.id)
        assertEquals(bundleId, (timeline[1] as ServiceTimelineItem.Bundle).details.bundle.id)
        assertEquals(standaloneOld.id, (timeline[2] as ServiceTimelineItem.SingleRecord).details.record.id)
    }
}

package ru.haykor.carmanager.core.domain.usecase

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test
import ru.haykor.carmanager.core.domain.ServiceBundleDraftParser
import ru.haykor.carmanager.core.domain.ServiceBundleId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.ServiceRecordId
import ru.haykor.carmanager.core.domain.fixtures.FakeCarRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeReminderScheduler
import ru.haykor.carmanager.core.domain.fixtures.FakeServiceBundleRepository
import ru.haykor.carmanager.core.domain.fixtures.FakeServiceRecordRepository
import ru.haykor.carmanager.core.domain.fixtures.aCar
import ru.haykor.carmanager.core.domain.fixtures.aCategory
import ru.haykor.carmanager.core.domain.fixtures.aRecord
import ru.haykor.carmanager.core.domain.model.BundleEditorMode
import ru.haykor.carmanager.core.domain.model.BundleField
import ru.haykor.carmanager.core.domain.model.MileageOutOfSequence
import ru.haykor.carmanager.core.domain.model.ServiceBundleFormInput
import ru.haykor.carmanager.core.domain.model.ServiceBundleItemFormInput
import ru.haykor.carmanager.core.domain.model.ServiceRecord
import ru.haykor.carmanager.core.result.DataResult
import kotlin.test.assertEquals
import kotlin.test.assertIs

@OptIn(ExperimentalCoroutinesApi::class)
class SaveServiceBundleUseCaseTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val car = aCar(mileage = 50_000L)
    private val cat1 = aCategory(name = "Oil")
    private val cat2 = aCategory(name = "Filters")

    private fun sut(
        records: List<ServiceRecord> = emptyList()
    ): Triple<SaveServiceBundleUseCase, FakeServiceBundleRepository, FakeReminderScheduler> {
        val recordRepo = FakeServiceRecordRepository(records, cat1)
        val bundleRepo = FakeServiceBundleRepository(
            categories = mapOf(cat1.id to cat1, cat2.id to cat2),
            recordRepository = recordRepo
        )
        val carRepo = FakeCarRepository(listOf(car))
        val scheduler = FakeReminderScheduler()
        val useCase = SaveServiceBundleUseCase(
            bundles = bundleRepo,
            records = recordRepo,
            cars = carRepo,
            parser = ServiceBundleDraftParser(),
            scheduler = scheduler
        )
        return Triple(useCase, bundleRepo, scheduler)
    }

    private fun input(atMileage: Long, date: Long) = ServiceBundleFormInput(
        carId = car.id,
        title = "Visit",
        date = date,
        atMileage = atMileage.toString(),
        items = listOf(
            ServiceBundleItemFormInput(key = "1", categoryId = cat1.id, price = "3000"),
            ServiceBundleItemFormInput(key = "2", categoryId = cat2.id, price = "1000")
        )
    )

    @Test
    fun `editing bundle excludes sibling records in same bundle from mileage bounds`() = runTest(dispatcher) {
        val bundleId = ServiceBundleId.random()
        val earlier = aRecord(carId = car.id, atMileage = 40_000L, date = 10L)
        val sibling1 =
            aRecord(id = ServiceRecordId.random(), carId = car.id, atMileage = 45_000L, date = 20L, bundleId = bundleId)
        val sibling2 =
            aRecord(id = ServiceRecordId.random(), carId = car.id, atMileage = 45_000L, date = 20L, bundleId = bundleId)
        val later = aRecord(carId = car.id, atMileage = 50_000L, date = 30L)
        val (useCase, bundleRepo, scheduler) = sut(listOf(earlier, sibling1, sibling2, later))

        // Change edited bundle's mileage from 45_000 to 42_000 (below old sibling mileage, within 40k..50k)
        val result = useCase(
            mode = BundleEditorMode.Edit(bundleId),
            input = input(atMileage = 42_000L, date = 20L),
            carId = car.id
        )

        assertIs<DataResult.Success<*>>(result)
        assertEquals(1, bundleRepo.updated.size)
        assertEquals(1, scheduler.immediateChecks)
    }

    @Test
    fun `out of sequence mileage is rejected against records outside bundle`() = runTest(dispatcher) {
        val earlier = aRecord(carId = car.id, atMileage = 40_000L, date = 10L)
        val later = aRecord(carId = car.id, atMileage = 50_000L, date = 30L)
        val (useCase, bundleRepo, scheduler) = sut(listOf(earlier, later))

        val result = useCase(
            mode = BundleEditorMode.Create(car.id),
            input = input(atMileage = 39_000L, date = 20L),
            carId = car.id
        )

        val failure = assertIs<DataResult.Failure<SaveBundleError>>(result)
        val fieldErrors = assertIs<SaveBundleError.FieldErrors>(failure.error)
        assertIs<MileageOutOfSequence>(fieldErrors.errors[BundleField.AT_MILEAGE])
        assertEquals(0, bundleRepo.created.size)
        assertEquals(0, scheduler.immediateChecks)
    }

    @Test
    fun `latest bundle below car mileage asks resolution and updates car on UPDATE_CAR`() = runTest(dispatcher) {
        val (useCase, bundleRepo, scheduler) = sut()

        val askResult = useCase(
            mode = BundleEditorMode.Create(car.id),
            input = input(atMileage = 48_000L, date = 10L),
            carId = car.id,
            resolution = MileageResolution.ASK
        )
        val failure = assertIs<DataResult.Failure<SaveBundleError>>(askResult)
        assertIs<SaveBundleError.MileageMismatch>(failure.error)
        assertEquals(0, bundleRepo.created.size)

        val updateResult = useCase(
            mode = BundleEditorMode.Create(car.id),
            input = input(atMileage = 48_000L, date = 10L),
            carId = car.id,
            resolution = MileageResolution.UPDATE_CAR
        )
        assertIs<DataResult.Success<*>>(updateResult)
        assertEquals(car.id to 48_000L, bundleRepo.updatedCars.single())
        assertEquals(1, scheduler.immediateChecks)
    }
}

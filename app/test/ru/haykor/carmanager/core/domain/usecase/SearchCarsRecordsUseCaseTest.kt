package ru.haykor.carmanager.core.domain.usecase

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.error.SearchError
import ru.haykor.carmanager.core.domain.fixtures.FakeSearchRepository
import ru.haykor.carmanager.core.domain.model.DateRange
import ru.haykor.carmanager.core.domain.model.SearchFilters
import ru.haykor.carmanager.core.result.DataResult
import kotlin.test.assertEquals

class SearchCarsRecordsUseCaseTest {

    @Test
    fun `blank query delegates an empty word list and empty filters`() = runTest {
        val repository = FakeSearchRepository()
        val useCase = SearchCarsRecordsUseCase(repository)

        useCase("   ").first()

        assertEquals(listOf(FakeSearchRepository.SearchCall(emptyList(), SearchFilters())), repository.searches)
    }

    @Test
    fun `filters are passed through when words are empty`() = runTest {
        val repository = FakeSearchRepository()
        val useCase = SearchCarsRecordsUseCase(repository)
        val filters = SearchFilters(
            carIds = setOf(CarId("car")),
            categories = setOf(ServiceCategoryId("category")),
            period = DateRange(from = 10, to = 20)
        )

        useCase("", filters).first()

        assertEquals(listOf(FakeSearchRepository.SearchCall(emptyList(), filters)), repository.searches)
    }

    @Test
    fun `sanitizes and caps at four words`() = runTest {
        val repository = FakeSearchRepository()
        val useCase = SearchCarsRecordsUseCase(repository)

        useCase(" a, b c d e f ").first()

        assertEquals(
            listOf(FakeSearchRepository.SearchCall(listOf("a", "b", "c", "d"), SearchFilters())),
            repository.searches
        )
    }

    @Test
    fun `invalid period fails without calling repository`() = runTest {
        val repository = FakeSearchRepository()
        val useCase = SearchCarsRecordsUseCase(repository)

        val result = useCase("camry", SearchFilters(period = DateRange(from = 20, to = 10))).first()

        assertEquals(DataResult.Failure(SearchError.InvalidPeriod), result)
        assertEquals(emptyList(), repository.searches)
    }

    @Test
    fun `maps data error to search error`() = runTest {
        val repository = FakeSearchRepository()
        repository.error = DataError.Local.Unknown
        val useCase = SearchCarsRecordsUseCase(repository)

        val result = useCase("Лада").first()

        assertEquals(DataResult.Failure(SearchError.Data(DataError.Local.Unknown)), result)
    }
}

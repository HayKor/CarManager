package ru.haykor.carmanager.core.domain.usecase

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import ru.haykor.carmanager.core.domain.error.CategoryError
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.fixtures.FakeServiceCategoryRepository
import ru.haykor.carmanager.core.domain.fixtures.aCategory
import ru.haykor.carmanager.core.result.DataResult
import kotlin.test.assertEquals
import kotlin.test.assertIs

class SaveServiceCategoryUseCaseTest {

    private val oil = aCategory(name = "Oil Change")
    private val repair = aCategory(name = "Repair")
    private val repository = FakeServiceCategoryRepository(listOf(oil, repair))
    private val useCase = SaveServiceCategoryUseCase(repository)

    @Test
    fun `creates trimmed category`() = runTest {
        val result = useCase(id = null, rawName = "  Diagnostics  ")

        assertIs<DataResult.Success<Unit>>(result)
        assertEquals(
            setOf("Oil Change", "Repair", "Diagnostics"),
            repository.observeAll().first().map { it.name }.toSet()
        )
    }

    @Test
    fun `blank name fails with NameRequired and does not persist`() = runTest {
        val result = useCase(id = null, rawName = "   ")

        assertEquals(DataResult.Failure(CategoryError.NameRequired), result)
        assertEquals(listOf(oil, repair), repository.observeAll().first())
    }

    @Test
    fun `name exceeding max length fails with NameTooLong`() = runTest {
        val tooLong = "a".repeat(SaveServiceCategoryUseCase.MAX_NAME_LENGTH + 1)

        val result = useCase(id = null, rawName = tooLong)

        assertEquals(DataResult.Failure(CategoryError.NameTooLong(SaveServiceCategoryUseCase.MAX_NAME_LENGTH)), result)
        assertEquals(listOf(oil, repair), repository.observeAll().first())
    }

    @Test
    fun `name at max length succeeds`() = runTest {
        val maxName = "a".repeat(SaveServiceCategoryUseCase.MAX_NAME_LENGTH)

        val result = useCase(id = null, rawName = maxName)

        assertIs<DataResult.Success<Unit>>(result)
    }

    @Test
    fun `duplicate name ignoring case fails on create`() = runTest {
        val result = useCase(id = null, rawName = "  oil change ")

        assertEquals(DataResult.Failure(CategoryError.DuplicateName), result)
        assertEquals(listOf(oil, repair), repository.observeAll().first())
    }

    @Test
    fun `renaming to another category name ignoring case fails`() = runTest {
        val result = useCase(id = oil.id, rawName = "REPAIR")

        assertEquals(DataResult.Failure(CategoryError.DuplicateName), result)
        assertEquals(listOf(oil, repair), repository.observeAll().first())
    }

    @Test
    fun `renaming category allows changing only letter case of itself`() = runTest {
        val result = useCase(id = oil.id, rawName = " oil change ")

        assertIs<DataResult.Success<Unit>>(result)
        assertEquals("oil change", repository.observeAll().first().first { it.id == oil.id }.name)
    }

    @Test
    fun `repository failure surfaces as CategoryError Data`() = runTest {
        repository.writeError = DataError.Local.Unknown

        val result = useCase(id = null, rawName = "Filters")

        assertEquals(DataResult.Failure(CategoryError.Data(DataError.Local.Unknown)), result)
    }
}

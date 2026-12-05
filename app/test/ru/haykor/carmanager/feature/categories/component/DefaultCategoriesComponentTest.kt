package ru.haykor.carmanager.feature.categories.component

import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.create
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.error.CategoryError
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.fixtures.FakeReminderScheduler
import ru.haykor.carmanager.core.domain.fixtures.FakeServiceCategoryRepository
import ru.haykor.carmanager.core.domain.fixtures.aCategory
import ru.haykor.carmanager.core.domain.model.ServiceCategory
import ru.haykor.carmanager.core.domain.repository.ServiceCategoryRepository
import ru.haykor.carmanager.core.domain.usecase.CheckCategoryDeletionUseCase
import ru.haykor.carmanager.core.domain.usecase.DeleteServiceCategoryUseCase
import ru.haykor.carmanager.core.domain.usecase.SaveServiceCategoryUseCase
import ru.haykor.carmanager.core.result.EmptyResult
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultCategoriesComponentTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val oil = aCategory(name = "Oil Change")
    private val repair = aCategory(name = "Repair")
    private val categoryRepository = FakeServiceCategoryRepository(listOf(oil, repair))
    private val scheduler = FakeReminderScheduler()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `loads categories from repository`() = runTest(dispatcher) {
        val component = createComponent()
        runCurrent()

        assertFalse(component.state.value.isLoading)
        assertEquals(listOf(oil, repair), component.state.value.categories)
    }

    @Test
    fun `adding a category creates it and closes dialog`() = runTest(dispatcher) {
        val component = createComponent()
        runCurrent()

        component.accept(CategoriesIntent.AddClicked)
        assertEquals(CategoryDialog.Editor(categoryId = null, name = ""), component.state.value.dialog)

        component.accept(CategoriesIntent.NameChanged("  Diagnostics  "))
        component.accept(CategoriesIntent.SaveClicked)
        runCurrent()

        assertNull(component.state.value.dialog)
        assertEquals(
            setOf("Diagnostics", "Oil Change", "Repair"),
            component.state.value.categories.map { it.name }.toSet()
        )
    }

    @Test
    fun `duplicate name keeps editor open with error and typing clears error`() = runTest(dispatcher) {
        val component = createComponent()
        runCurrent()

        component.accept(CategoriesIntent.AddClicked)
        component.accept(CategoriesIntent.NameChanged("oil change"))
        component.accept(CategoriesIntent.SaveClicked)
        runCurrent()

        val withError = assertIs<CategoryDialog.Editor>(component.state.value.dialog)
        assertEquals(CategoryError.DuplicateName, withError.error)

        component.accept(CategoriesIntent.NameChanged("Filters"))
        val cleared = assertIs<CategoryDialog.Editor>(component.state.value.dialog)
        assertNull(cleared.error)
    }

    @Test
    fun `changing a category opens prefilled editor and renames it`() = runTest(dispatcher) {
        val component = createComponent()
        runCurrent()

        component.accept(CategoriesIntent.ChangeClicked(oil))
        assertEquals(CategoryDialog.Editor(categoryId = oil.id, name = oil.name), component.state.value.dialog)

        component.accept(CategoriesIntent.NameChanged("Engine Oil"))
        component.accept(CategoriesIntent.SaveClicked)
        runCurrent()

        assertNull(component.state.value.dialog)
        assertEquals("Engine Oil", component.state.value.categories.first { it.id == oil.id }.name)
    }

    @Test
    fun `deleting category in use immediately shows DeleteBlocked without confirmation`() = runTest(dispatcher) {
        categoryRepository.inUseIds = setOf(oil.id)
        val component = createComponent()
        runCurrent()

        component.accept(CategoriesIntent.DeleteClicked(oil))
        runCurrent()

        assertEquals(
            CategoryDialog.DeleteBlocked(oil.name, DeleteBlockedReason.IN_USE),
            component.state.value.dialog
        )
        assertEquals(listOf(oil, repair), component.state.value.categories)
    }

    @Test
    fun `deleting last remaining category immediately shows DeleteBlocked`() = runTest(dispatcher) {
        categoryRepository.emit(listOf(oil))
        val component = createComponent()
        runCurrent()

        component.accept(CategoriesIntent.DeleteClicked(oil))
        runCurrent()

        assertEquals(
            CategoryDialog.DeleteBlocked(oil.name, DeleteBlockedReason.LAST_CATEGORY),
            component.state.value.dialog
        )
    }

    @Test
    fun `deleting unused category opens confirmation, deletes, and syncs reminders`() = runTest(dispatcher) {
        val component = createComponent()
        runCurrent()

        component.accept(CategoriesIntent.DeleteClicked(oil))
        runCurrent()
        assertEquals(CategoryDialog.ConfirmDelete(oil), component.state.value.dialog)

        component.accept(CategoriesIntent.DeleteConfirmed)
        runCurrent()

        assertNull(component.state.value.dialog)
        assertEquals(listOf(repair), component.state.value.categories)
        assertEquals(1, scheduler.syncCalls)
        assertEquals(1, scheduler.immediateChecks)
    }

    @Test
    fun `race condition where category becomes in use before confirm shows DeleteBlocked`() = runTest(dispatcher) {
        val component = createComponent()
        runCurrent()

        component.accept(CategoriesIntent.DeleteClicked(oil))
        runCurrent()
        assertEquals(CategoryDialog.ConfirmDelete(oil), component.state.value.dialog)

        categoryRepository.inUseIds = setOf(oil.id)
        component.accept(CategoriesIntent.DeleteConfirmed)
        runCurrent()

        assertEquals(
            CategoryDialog.DeleteBlocked(oil.name, DeleteBlockedReason.IN_USE),
            component.state.value.dialog
        )
        assertEquals(0, scheduler.syncCalls)
    }

    @Test
    fun `repository failure on save emits Failed event`() = runTest(dispatcher) {
        categoryRepository.writeError = DataError.Local.Unknown
        val component = createComponent()
        runCurrent()
        val event = async { component.events.first() }

        component.accept(CategoriesIntent.AddClicked)
        component.accept(CategoriesIntent.NameChanged("Filters"))
        component.accept(CategoriesIntent.SaveClicked)
        runCurrent()

        assertEquals(CategoriesEvent.Failed(DataError.Local.Unknown), event.await())
    }

    @Test
    fun `dialog cannot be dismissed while saving`() = runTest(dispatcher) {
        val allowWrite = CompletableDeferred<Unit>()
        val repo = object : ServiceCategoryRepository by categoryRepository {
            override suspend fun create(category: ServiceCategory): EmptyResult<DataError> {
                allowWrite.await()
                return categoryRepository.create(category)
            }
        }
        val component = createComponent(repo)
        runCurrent()

        component.accept(CategoriesIntent.AddClicked)
        component.accept(CategoriesIntent.NameChanged("Filters"))
        component.accept(CategoriesIntent.SaveClicked)
        runCurrent()

        try {
            val saving = assertIs<CategoryDialog.Editor>(component.state.value.dialog)
            assertEquals(true, saving.isSaving)
            component.accept(CategoriesIntent.DialogDismissed)
            assertIs<CategoryDialog.Editor>(component.state.value.dialog)
        } finally {
            allowWrite.complete(Unit)
            runCurrent()
        }

        assertNull(component.state.value.dialog)
    }

    @Test
    fun `back click invokes onBack only once`() = runTest(dispatcher) {
        var backClicks = 0
        val component = createComponent(onBack = { backClicks++ })

        component.accept(CategoriesIntent.BackClicked)
        component.accept(CategoriesIntent.BackClicked)

        assertEquals(1, backClicks)
    }

    private fun createComponent(
        repo: ServiceCategoryRepository = categoryRepository,
        onBack: () -> Unit = {}
    ): CategoriesComponent {
        val lifecycle = LifecycleRegistry().apply { create() }
        return DefaultCategoriesComponentFactory(
            categoryRepository = repo,
            saveCategory = SaveServiceCategoryUseCase(repo),
            checkCategoryDeletion = CheckCategoryDeletionUseCase(repo),
            deleteCategory = DeleteServiceCategoryUseCase(repo),
            scheduler = scheduler
        ).create(DefaultComponentContext(lifecycle), onBack = onBack)
    }
}

package ru.haykor.carmanager.feature.categories.component

import org.junit.Test
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.error.CategoryError
import ru.haykor.carmanager.core.domain.fixtures.aCategory
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CategoriesReducerTest {

    private val oil = aCategory(id = ServiceCategoryId("1"), name = "Oil Change")

    @Test
    fun `CategoriesLoaded updates list and clears loading`() {
        val next = CategoriesReducer.reduce(CategoriesState(), CategoriesMutation.CategoriesLoaded(listOf(oil)))

        assertFalse(next.isLoading)
        assertEquals(listOf(oil), next.categories)
    }

    @Test
    fun `NameChanged updates editor name and clears previous error`() {
        val state = CategoriesState(
            isLoading = false,
            dialog = CategoryDialog.Editor(categoryId = null, name = "", error = CategoryError.NameRequired)
        )

        val next = CategoriesReducer.reduce(state, CategoriesMutation.NameChanged("Filters"))

        assertEquals(CategoryDialog.Editor(categoryId = null, name = "Filters", error = null), next.dialog)
    }

    @Test
    fun `SaveFailed stops saving and keeps error in editor`() {
        val state = CategoriesState(
            isLoading = false,
            dialog = CategoryDialog.Editor(categoryId = oil.id, name = "Repair", isSaving = true)
        )

        val next = CategoriesReducer.reduce(state, CategoriesMutation.SaveFailed(CategoryError.DuplicateName))

        assertEquals(
            CategoryDialog.Editor(
                categoryId = oil.id,
                name = "Repair",
                error = CategoryError.DuplicateName,
                isSaving = false
            ),
            next.dialog
        )
    }

    @Test
    fun `OpenDeleteConfirm clears checking flag and sets ConfirmDelete dialog`() {
        val state = CategoriesState(isLoading = false, isCheckingDelete = true)

        val next = CategoriesReducer.reduce(state, CategoriesMutation.OpenDeleteConfirm(oil))

        assertFalse(next.isCheckingDelete)
        assertEquals(CategoryDialog.ConfirmDelete(oil), next.dialog)
    }

    @Test
    fun `OpenDeleteBlocked sets DeleteBlocked dialog`() {
        val state = CategoriesState(isLoading = false, isCheckingDelete = true)

        val next = CategoriesReducer.reduce(
            state,
            CategoriesMutation.OpenDeleteBlocked(oil.name, DeleteBlockedReason.IN_USE)
        )

        assertFalse(next.isCheckingDelete)
        assertEquals(CategoryDialog.DeleteBlocked(oil.name, DeleteBlockedReason.IN_USE), next.dialog)
    }

    @Test
    fun `DialogDismissed clears dialog`() {
        val state = CategoriesState(isLoading = false, dialog = CategoryDialog.ConfirmDelete(oil))

        val next = CategoriesReducer.reduce(state, CategoriesMutation.DialogDismissed)

        assertNull(next.dialog)
        assertTrue(state.dialog != null)
    }
}

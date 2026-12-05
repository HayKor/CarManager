package ru.haykor.carmanager.feature.categories.component

import androidx.compose.runtime.Stable
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.error.CategoryError
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.model.ServiceCategory

@Stable
data class CategoriesState(
    val isLoading: Boolean = true,
    val categories: List<ServiceCategory> = emptyList(),
    val dialog: CategoryDialog? = null,
    val isCheckingDelete: Boolean = false
)

sealed interface CategoryDialog {
    data class Editor(
        val categoryId: ServiceCategoryId?,
        val name: String,
        val error: CategoryError? = null,
        val isSaving: Boolean = false
    ) : CategoryDialog {
        val isEditing: Boolean get() = categoryId != null
    }

    data class ConfirmDelete(val category: ServiceCategory, val isDeleting: Boolean = false) : CategoryDialog

    data class DeleteBlocked(val categoryName: String, val reason: DeleteBlockedReason) : CategoryDialog
}

enum class DeleteBlockedReason {
    IN_USE,
    LAST_CATEGORY
}

sealed interface CategoriesIntent {
    data object BackClicked : CategoriesIntent
    data object AddClicked : CategoriesIntent
    data class ChangeClicked(val category: ServiceCategory) : CategoriesIntent
    data class DeleteClicked(val category: ServiceCategory) : CategoriesIntent
    data class NameChanged(val value: String) : CategoriesIntent
    data object SaveClicked : CategoriesIntent
    data object DeleteConfirmed : CategoriesIntent
    data object DialogDismissed : CategoriesIntent
}

sealed interface CategoriesEvent {
    data class Failed(val error: DataError) : CategoriesEvent
}

sealed interface CategoriesMutation {
    data class CategoriesLoaded(val categories: List<ServiceCategory>) : CategoriesMutation
    data class OpenEditor(val categoryId: ServiceCategoryId?, val name: String) : CategoriesMutation
    data class NameChanged(val value: String) : CategoriesMutation
    data object SaveStarted : CategoriesMutation
    data class SaveFailed(val error: CategoryError) : CategoriesMutation
    data object DeleteCheckStarted : CategoriesMutation
    data object DeleteCheckFinished : CategoriesMutation
    data class OpenDeleteConfirm(val category: ServiceCategory) : CategoriesMutation
    data class OpenDeleteBlocked(val categoryName: String, val reason: DeleteBlockedReason) : CategoriesMutation
    data object DeleteStarted : CategoriesMutation
    data object DeleteFailed : CategoriesMutation
    data object DialogDismissed : CategoriesMutation
}

object CategoriesReducer {
    fun reduce(state: CategoriesState, mutation: CategoriesMutation): CategoriesState = when (mutation) {
        is CategoriesMutation.CategoriesLoaded -> {
            state.copy(isLoading = false, categories = mutation.categories)
        }

        is CategoriesMutation.OpenEditor -> {
            state.copy(dialog = CategoryDialog.Editor(categoryId = mutation.categoryId, name = mutation.name))
        }

        is CategoriesMutation.NameChanged -> {
            val editor = state.dialog as? CategoryDialog.Editor ?: return state
            state.copy(dialog = editor.copy(name = mutation.value, error = null))
        }

        CategoriesMutation.SaveStarted -> {
            val editor = state.dialog as? CategoryDialog.Editor ?: return state
            state.copy(dialog = editor.copy(isSaving = true, error = null))
        }

        is CategoriesMutation.SaveFailed -> {
            val editor = state.dialog as? CategoryDialog.Editor ?: return state
            state.copy(dialog = editor.copy(isSaving = false, error = mutation.error))
        }

        CategoriesMutation.DeleteCheckStarted -> {
            state.copy(isCheckingDelete = true)
        }

        CategoriesMutation.DeleteCheckFinished -> {
            state.copy(isCheckingDelete = false)
        }

        is CategoriesMutation.OpenDeleteConfirm -> {
            state.copy(isCheckingDelete = false, dialog = CategoryDialog.ConfirmDelete(mutation.category))
        }

        is CategoriesMutation.OpenDeleteBlocked -> {
            state.copy(
                isCheckingDelete = false,
                dialog = CategoryDialog.DeleteBlocked(mutation.categoryName, mutation.reason)
            )
        }

        CategoriesMutation.DeleteStarted -> {
            val confirm = state.dialog as? CategoryDialog.ConfirmDelete ?: return state
            state.copy(dialog = confirm.copy(isDeleting = true))
        }

        CategoriesMutation.DeleteFailed -> {
            val confirm = state.dialog as? CategoryDialog.ConfirmDelete ?: return state
            state.copy(dialog = confirm.copy(isDeleting = false))
        }

        CategoriesMutation.DialogDismissed -> {
            state.copy(dialog = null)
        }
    }
}

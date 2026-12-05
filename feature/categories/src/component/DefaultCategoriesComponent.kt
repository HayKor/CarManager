package ru.haykor.carmanager.feature.categories.component

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.decompose.value.update
import com.arkivanov.essenty.lifecycle.Lifecycle
import com.arkivanov.essenty.lifecycle.doOnDestroy
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import ru.haykor.carmanager.core.domain.error.CategoryError
import ru.haykor.carmanager.core.domain.model.ServiceCategory
import ru.haykor.carmanager.core.domain.repository.ReminderScheduler
import ru.haykor.carmanager.core.domain.repository.ServiceCategoryRepository
import ru.haykor.carmanager.core.domain.usecase.CheckCategoryDeletionUseCase
import ru.haykor.carmanager.core.domain.usecase.DeleteServiceCategoryUseCase
import ru.haykor.carmanager.core.domain.usecase.SaveServiceCategoryUseCase
import ru.haykor.carmanager.core.presentation.component.createComponentScope
import ru.haykor.carmanager.core.result.DataResult
import kotlin.coroutines.cancellation.CancellationException

class DefaultCategoriesComponent(
    componentContext: ComponentContext,
    private val categoryRepository: ServiceCategoryRepository,
    private val saveCategory: SaveServiceCategoryUseCase,
    private val checkCategoryDeletion: CheckCategoryDeletionUseCase,
    private val deleteCategory: DeleteServiceCategoryUseCase,
    private val scheduler: ReminderScheduler,
    private val onBack: () -> Unit
) : CategoriesComponent,
    ComponentContext by componentContext {

    private val scope = createComponentScope()
    private var isExitHandled = false

    private val _state = MutableValue(CategoriesState())
    override val state: Value<CategoriesState> = _state

    private val _events = Channel<CategoriesEvent>(Channel.BUFFERED)
    override val events: Flow<CategoriesEvent> = _events.receiveAsFlow()

    init {
        lifecycle.doOnDestroy { _events.cancel() }
        categoryRepository.observeAll()
            .onEach { categories -> reduce(CategoriesMutation.CategoriesLoaded(categories)) }
            .launchIn(scope)
    }

    override fun accept(intent: CategoriesIntent) {
        if (lifecycle.state == Lifecycle.State.DESTROYED) return

        when (intent) {
            CategoriesIntent.BackClicked -> exit()

            CategoriesIntent.AddClicked -> openEditor(categoryId = null, name = "")

            is CategoriesIntent.ChangeClicked -> openEditor(
                categoryId = intent.category.id,
                name = intent.category.name
            )

            is CategoriesIntent.DeleteClicked -> startDeleteCheck(intent.category)

            is CategoriesIntent.NameChanged -> {
                val editor = state.value.dialog as? CategoryDialog.Editor ?: return
                if (!editor.isSaving) reduce(CategoriesMutation.NameChanged(intent.value))
            }

            CategoriesIntent.SaveClicked -> submitEditor()

            CategoriesIntent.DeleteConfirmed -> confirmDelete()

            CategoriesIntent.DialogDismissed -> dismissDialog()
        }
    }

    private fun openEditor(categoryId: ru.haykor.carmanager.core.domain.ServiceCategoryId?, name: String) {
        if (state.value.dialog != null || state.value.isCheckingDelete) return
        reduce(CategoriesMutation.OpenEditor(categoryId = categoryId, name = name))
    }

    private fun startDeleteCheck(category: ServiceCategory) {
        if (state.value.dialog != null || state.value.isCheckingDelete) return
        reduce(CategoriesMutation.DeleteCheckStarted)
        scope.launch {
            when (val result = checkCategoryDeletion(category.id)) {
                is DataResult.Success -> {
                    reduce(CategoriesMutation.OpenDeleteConfirm(category))
                }

                is DataResult.Failure -> when (val error = result.error) {
                    CategoryError.InUse -> {
                        reduce(CategoriesMutation.OpenDeleteBlocked(category.name, DeleteBlockedReason.IN_USE))
                    }

                    CategoryError.LastCategory -> {
                        reduce(CategoriesMutation.OpenDeleteBlocked(category.name, DeleteBlockedReason.LAST_CATEGORY))
                    }

                    is CategoryError.Data -> {
                        reduce(CategoriesMutation.DeleteCheckFinished)
                        _events.trySend(CategoriesEvent.Failed(error.error))
                    }

                    CategoryError.NameRequired,
                    is CategoryError.NameTooLong,
                    CategoryError.DuplicateName -> {
                        reduce(CategoriesMutation.DeleteCheckFinished)
                    }
                }
            }
        }
    }

    private fun submitEditor() {
        val editor = state.value.dialog as? CategoryDialog.Editor ?: return
        if (editor.isSaving) return

        reduce(CategoriesMutation.SaveStarted)
        scope.launch {
            when (val result = saveCategory(editor.categoryId, editor.name)) {
                is DataResult.Success -> reduce(CategoriesMutation.DialogDismissed)

                is DataResult.Failure -> {
                    val error = result.error
                    reduce(CategoriesMutation.SaveFailed(error))
                    if (error is CategoryError.Data) {
                        _events.trySend(CategoriesEvent.Failed(error.error))
                    }
                }
            }
        }
    }

    private fun confirmDelete() {
        val confirm = state.value.dialog as? CategoryDialog.ConfirmDelete ?: return
        if (confirm.isDeleting) return

        reduce(CategoriesMutation.DeleteStarted)
        scope.launch {
            when (val result = deleteCategory(confirm.category.id)) {
                is DataResult.Success -> {
                    reduce(CategoriesMutation.DialogDismissed)
                    syncRemindersBestEffort()
                }

                is DataResult.Failure -> when (val error = result.error) {
                    CategoryError.InUse -> {
                        reduce(
                            CategoriesMutation.OpenDeleteBlocked(confirm.category.name, DeleteBlockedReason.IN_USE)
                        )
                    }

                    CategoryError.LastCategory -> {
                        reduce(
                            CategoriesMutation.OpenDeleteBlocked(
                                confirm.category.name,
                                DeleteBlockedReason.LAST_CATEGORY
                            )
                        )
                    }

                    is CategoryError.Data -> {
                        reduce(CategoriesMutation.DeleteFailed)
                        _events.trySend(CategoriesEvent.Failed(error.error))
                    }

                    CategoryError.NameRequired,
                    is CategoryError.NameTooLong,
                    CategoryError.DuplicateName -> {
                        reduce(CategoriesMutation.DeleteFailed)
                    }
                }
            }
        }
    }

    private suspend fun syncRemindersBestEffort() {
        try {
            scheduler.sync()
            scheduler.requestImmediateCheck()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Best-effort: category deletion already succeeded.
        }
    }

    private fun dismissDialog() {
        val isBusy = when (val dialog = state.value.dialog) {
            is CategoryDialog.Editor -> dialog.isSaving
            is CategoryDialog.ConfirmDelete -> dialog.isDeleting
            is CategoryDialog.DeleteBlocked, null -> false
        }
        if (!isBusy) reduce(CategoriesMutation.DialogDismissed)
    }

    private fun exit() {
        if (isExitHandled || lifecycle.state == Lifecycle.State.DESTROYED) return
        isExitHandled = true
        onBack()
    }

    private fun reduce(mutation: CategoriesMutation) {
        _state.update { CategoriesReducer.reduce(it, mutation) }
    }
}

@Inject
@ContributesBinding(AppScope::class)
class DefaultCategoriesComponentFactory(
    private val categoryRepository: ServiceCategoryRepository,
    private val saveCategory: SaveServiceCategoryUseCase,
    private val checkCategoryDeletion: CheckCategoryDeletionUseCase,
    private val deleteCategory: DeleteServiceCategoryUseCase,
    private val scheduler: ReminderScheduler
) : CategoriesComponent.Factory {
    override fun create(ctx: ComponentContext, onBack: () -> Unit): CategoriesComponent = DefaultCategoriesComponent(
        componentContext = ctx,
        categoryRepository = categoryRepository,
        saveCategory = saveCategory,
        checkCategoryDeletion = checkCategoryDeletion,
        deleteCategory = deleteCategory,
        scheduler = scheduler,
        onBack = onBack
    )
}

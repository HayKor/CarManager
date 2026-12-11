package ru.haykor.carmanager.feature.bundleEditor.component

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.decompose.value.update
import com.arkivanov.essenty.backhandler.BackCallback
import com.arkivanov.essenty.lifecycle.Lifecycle
import com.arkivanov.essenty.lifecycle.doOnDestroy
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import ru.haykor.carmanager.core.domain.model.Attachment
import ru.haykor.carmanager.core.domain.model.AttachmentKind
import ru.haykor.carmanager.core.domain.model.BundleEditorMode
import ru.haykor.carmanager.core.domain.model.MileageConflict
import ru.haykor.carmanager.core.domain.policy.AttachmentPolicy
import ru.haykor.carmanager.core.domain.repository.AttachmentRepository
import ru.haykor.carmanager.core.domain.repository.ServiceBundleRepository
import ru.haykor.carmanager.core.domain.usecase.GetInitialBundleEditorDataUseCase
import ru.haykor.carmanager.core.domain.usecase.MileageResolution
import ru.haykor.carmanager.core.domain.usecase.SaveBundleError
import ru.haykor.carmanager.core.domain.usecase.SaveServiceBundleUseCase
import ru.haykor.carmanager.core.presentation.component.createComponentScope
import ru.haykor.carmanager.core.result.DataResult
import ru.haykor.carmanager.feature.bundleEditor.component.BundleEditorMutation.*
import kotlin.uuid.Uuid

class DefaultBundleEditorComponent(
    componentContext: ComponentContext,
    override val editorMode: BundleEditorMode,
    private val getInitialBundleEditorData: GetInitialBundleEditorDataUseCase,
    private val saveServiceBundle: SaveServiceBundleUseCase,
    private val bundleRepo: ServiceBundleRepository,
    private val attachmentRepo: AttachmentRepository,
    private val attachmentPolicy: AttachmentPolicy,
    private val scheduler: ru.haykor.carmanager.core.domain.repository.ReminderScheduler,
    private val onBack: () -> Unit,
    private val onOpenImages: (paths: List<String>, initialIndex: Int) -> Unit,
    private val onOpenPdf: (relativePath: String) -> Boolean
) : BundleEditorComponent,
    ComponentContext by componentContext {

    private val scope = createComponentScope()

    override val state: Value<BundleEditorState>
        get() = _state
    private val _state = MutableValue<BundleEditorState>(BundleEditorState.Loading)

    private val _events = Channel<BundleEditorEvent>(Channel.BUFFERED)
    override val events = _events.receiveAsFlow()

    private var isExitHandled = false

    private val backCallback = BackCallback(isEnabled = false) {
        accept(BundleEditorIntent.BackClicked)
    }

    private val newlyImportedPaths: MutableSet<String> = mutableSetOf()
    private var inFlightImports = 0

    init {
        loadInitialForm()
        backHandler.register(backCallback)
        lifecycle.doOnDestroy { backHandler.unregister(backCallback) }
    }

    override fun accept(intent: BundleEditorIntent): Unit = when (intent) {
        BundleEditorIntent.BackClicked -> onBackClicked()

        is BundleEditorIntent.FieldChanged -> reduce(FieldChanged(intent.field, intent.value))

        is BundleEditorIntent.FieldBlurred -> reduce(FieldBlurred(intent.field))

        is BundleEditorIntent.DatePicked -> reduce(DatePicked(intent.date))

        is BundleEditorIntent.PricingModeChanged -> reduce(PricingModeChanged(intent.useLumpSum))

        BundleEditorIntent.AddItemClicked -> reduce(ItemAdded(Uuid.random().toString()))

        is BundleEditorIntent.RemoveItemClicked -> reduce(ItemRemoved(intent.key))

        is BundleEditorIntent.ItemCategoryPicked -> reduce(ItemCategoryPicked(intent.key, intent.categoryId))

        is BundleEditorIntent.ItemFieldChanged -> reduce(ItemFieldChanged(intent.key, intent.field, intent.value))

        is BundleEditorIntent.ItemFieldBlurred -> reduce(ItemFieldBlurred(intent.key, intent.field))

        is BundleEditorIntent.ItemNextDueDatePicked -> reduce(ItemNextDueDatePicked(intent.key, intent.date))

        is BundleEditorIntent.ItemNextDueExpanded -> reduce(SetItemNextDueExpanded(intent.key, intent.expanded))

        is BundleEditorIntent.ItemResetNextDueClicked -> reduce(ItemNextDueReset(intent.key))

        is BundleEditorIntent.AttachmentClicked -> openAttachment(intent.attachment)

        is BundleEditorIntent.AttachmentPicked -> importAttachment(intent.sourcePath, intent.kind)

        is BundleEditorIntent.AttachmentRemoved -> reduce(AttachmentRemoved(intent.id))

        BundleEditorIntent.SaveClicked -> {
            reduce(AllFieldsTouched)
            trySaveBundle()
        }

        BundleEditorIntent.DeleteClicked -> deleteBundle()

        BundleEditorIntent.UpdateCarMileageClicked -> {
            reduce(AllFieldsTouched)
            reduce(MileageConflictResolved)
            trySaveBundle(resolution = MileageResolution.UPDATE_CAR)
        }

        BundleEditorIntent.KeepCarMileageClicked -> {
            reduce(AllFieldsTouched)
            reduce(MileageConflictResolved)
            trySaveBundle(resolution = MileageResolution.KEEP_CAR)
        }

        BundleEditorIntent.DismissSaveClicked -> reduce(MileageConflictResolved)

        BundleEditorIntent.DialogConfirmClicked -> {
            reduce(SetExitDialogVisible(false))
            reduce(AllFieldsTouched)
            trySaveBundle()
        }

        BundleEditorIntent.DialogIgnoreClicked -> {
            reduce(SetExitDialogVisible(false))
            exitAfterDiscard()
        }

        BundleEditorIntent.DialogDismissed -> reduce(SetExitDialogVisible(false))
    }

    private fun openAttachment(attachment: Attachment) {
        val form = state.value as? BundleEditorState.Form ?: return
        when (attachment.kind) {
            AttachmentKind.IMAGE -> {
                val images = form.input.attachments.filter { it.kind == AttachmentKind.IMAGE }
                val paths = images.map { it.relativePath }
                val index = images.indexOfFirst { it.id == attachment.id }.coerceAtLeast(0)
                if (paths.isNotEmpty()) {
                    onOpenImages(paths, index)
                }
            }

            AttachmentKind.PDF -> {
                if (!onOpenPdf(attachment.relativePath)) {
                    scope.launch { _events.send(BundleEditorEvent.PdfOpenFailed) }
                }
            }
        }
    }

    private fun exitAfterSave(committedPaths: Set<String>) {
        scope.launch {
            val orphans = (allAttachmentPaths() - committedPaths).toList()
            if (orphans.isNotEmpty()) {
                attachmentRepo.deleteFiles(orphans)
            }
            exit()
        }
    }

    private fun exitAfterDiscard() {
        scope.launch {
            if (newlyImportedPaths.isNotEmpty()) {
                attachmentRepo.deleteFiles(newlyImportedPaths.toList())
            }
            exit()
        }
    }

    private fun exitAfterDelete(deletedDbPaths: List<String>) {
        scope.launch {
            val toDelete = (deletedDbPaths + newlyImportedPaths).distinct()
            if (toDelete.isNotEmpty()) {
                attachmentRepo.deleteFiles(toDelete)
            }
            exit()
        }
    }

    private fun allAttachmentPaths(): Set<String> {
        val initialPaths = (state.value as? BundleEditorState.Form)
            ?.initialInput
            ?.attachments
            ?.map { it.relativePath }
            .orEmpty()
        return newlyImportedPaths + initialPaths
    }

    private fun onBackClicked() {
        val form = state.value as? BundleEditorState.Form
        if (form?.mileageConflict != null) {
            reduce(MileageConflictResolved)
            return
        }
        when {
            form != null && form.isDirty && !form.isBusy -> reduce(SetExitDialogVisible(true))
            form != null && form.isBusy -> exit()
            newlyImportedPaths.isNotEmpty() -> exitAfterDiscard()
            else -> exit()
        }
    }

    private fun exit() {
        if (isExitHandled || lifecycle.state == Lifecycle.State.DESTROYED) return
        isExitHandled = true
        onBack()
    }

    private fun loadInitialForm() {
        scope.launch {
            when (val data = getInitialBundleEditorData(editorMode)) {
                null -> reduce(SetNotFound)

                else -> reduce(
                    InitialFormLoaded(
                        input = data.input,
                        car = data.car,
                        categories = data.categories,
                        rules = data.rules,
                        maxAttachments = attachmentPolicy.maxCount,
                        allowedAttachmentKinds = attachmentPolicy.allowedKinds
                    )
                )
            }
        }
    }

    private fun trySaveBundle(resolution: MileageResolution = MileageResolution.ASK) {
        val form = (state.value as? BundleEditorState.Form) ?: return
        if (form.isBusy) return

        reduce(SetIsSaving(true))
        val committedPaths = form.input.attachments.mapTo(hashSetOf()) { it.relativePath }
        scope.launch {
            when (val result = saveServiceBundle(editorMode, form.input, form.input.carId, resolution)) {
                is DataResult.Failure -> {
                    reduce(SetIsSaving(false))
                    when (val error = result.error) {
                        is SaveBundleError.Data -> _events.send(BundleEditorEvent.StorageError(error.dataError))

                        is SaveBundleError.MileageMismatch -> {
                            reduce(
                                MileageConflictDetected(
                                    MileageConflict(error.carMileage, error.recordMileage)
                                )
                            )
                        }

                        is SaveBundleError.FieldErrors -> {
                            reduce(ErrorsUpdated(error.errors, error.itemErrors))
                        }
                    }
                }

                is DataResult.Success -> {
                    exitAfterSave(committedPaths)
                }
            }
        }
    }

    private fun deleteBundle() {
        if (editorMode !is BundleEditorMode.Edit) return
        val form = (state.value as? BundleEditorState.Form) ?: return
        if (form.isBusy) return

        reduce(SetIsDeleting(true))
        scope.launch {
            when (val result = bundleRepo.delete(editorMode.bundleId)) {
                is DataResult.Success -> {
                    scheduler.requestImmediateCheck()
                    exitAfterDelete(result.data)
                }

                is DataResult.Failure -> {
                    reduce(SetIsDeleting(false))
                    _events.send(BundleEditorEvent.DeleteFailed(result.error))
                }
            }
        }
    }

    private fun importAttachment(path: String?, kind: AttachmentKind) {
        if (path == null) return
        val form = state.value as? BundleEditorState.Form ?: return
        if (form.isSaving || form.isDeleting) return
        if (!attachmentPolicy.canAdd(form.input.attachments.size, kind)) return

        ++inFlightImports
        reduce(SetIsImporting(true))

        scope.launch {
            when (val result = attachmentRepo.importFile(path, kind)) {
                is DataResult.Success -> {
                    val attachment = result.data
                    newlyImportedPaths.add(attachment.relativePath)
                    val currentForm = state.value as? BundleEditorState.Form
                    if (!isExitHandled && currentForm != null &&
                        attachmentPolicy.canAdd(currentForm.input.attachments.size, kind)
                    ) {
                        reduce(AttachmentAdded(attachment))
                    } else {
                        updateBackCallback()
                    }
                }

                is DataResult.Failure -> {
                    _events.send(BundleEditorEvent.AttachmentImportFailed(result.error))
                }
            }

            --inFlightImports
            if (inFlightImports == 0) {
                reduce(SetIsImporting(false))
            }
        }
    }

    private fun reduce(mutation: BundleEditorMutation) {
        _state.update { BundleEditorReducer.reduce(it, mutation) }
        updateBackCallback()
    }

    private fun updateBackCallback() {
        val form = state.value as? BundleEditorState.Form
        backCallback.isEnabled = form != null &&
            (form.isDirty || newlyImportedPaths.isNotEmpty()) &&
            !form.isBusy
    }
}

@Inject
@ContributesBinding(AppScope::class)
class DefaultBundleEditorComponentFactory(
    private val getInitialBundleEditorData: GetInitialBundleEditorDataUseCase,
    private val saveServiceBundle: SaveServiceBundleUseCase,
    private val bundleRepo: ServiceBundleRepository,
    private val attachmentRepo: AttachmentRepository,
    private val attachmentPolicy: AttachmentPolicy,
    private val scheduler: ru.haykor.carmanager.core.domain.repository.ReminderScheduler
) : BundleEditorComponent.Factory {

    override fun create(
        ctx: ComponentContext,
        mode: BundleEditorMode,
        onOpenImages: (paths: List<String>, initialIndex: Int) -> Unit,
        onOpenPdf: (relativePath: String) -> Boolean,
        onBack: () -> Unit
    ): BundleEditorComponent = DefaultBundleEditorComponent(
        componentContext = ctx,
        editorMode = mode,
        getInitialBundleEditorData = getInitialBundleEditorData,
        saveServiceBundle = saveServiceBundle,
        bundleRepo = bundleRepo,
        attachmentRepo = attachmentRepo,
        attachmentPolicy = attachmentPolicy,
        scheduler = scheduler,
        onBack = onBack,
        onOpenImages = onOpenImages,
        onOpenPdf = onOpenPdf
    )
}

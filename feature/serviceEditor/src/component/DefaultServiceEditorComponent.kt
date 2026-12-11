package ru.haykor.carmanager.feature.serviceEditor.component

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
import ru.haykor.carmanager.core.domain.model.EditorMode
import ru.haykor.carmanager.core.domain.model.MileageConflict
import ru.haykor.carmanager.core.domain.policy.AttachmentPolicy
import ru.haykor.carmanager.core.domain.repository.AttachmentRepository
import ru.haykor.carmanager.core.domain.repository.ReminderScheduler
import ru.haykor.carmanager.core.domain.repository.ServiceRecordRepository
import ru.haykor.carmanager.core.domain.usecase.GetInitialServiceEditorDataUseCase
import ru.haykor.carmanager.core.domain.usecase.MileageResolution
import ru.haykor.carmanager.core.domain.usecase.SaveRecordError
import ru.haykor.carmanager.core.domain.usecase.SaveServiceRecordUseCase
import ru.haykor.carmanager.core.presentation.component.createComponentScope
import ru.haykor.carmanager.core.result.DataResult
import ru.haykor.carmanager.feature.serviceEditor.component.ServiceEditorMutation.*

class DefaultServiceEditorComponent(
    componentContext: ComponentContext,
    override val editorMode: EditorMode,
    private val getInitialServiceEditorData: GetInitialServiceEditorDataUseCase,
    private val saveServiceRecord: SaveServiceRecordUseCase,
    private val recordRepo: ServiceRecordRepository,
    private val attachmentRepo: AttachmentRepository,
    private val attachmentPolicy: AttachmentPolicy,
    private val scheduler: ReminderScheduler,
    private val onBack: () -> Unit,
    private val onOpenImages: (paths: List<String>, initialIndex: Int) -> Unit,
    private val onOpenPdf: (relativePath: String) -> Boolean
) : ServiceEditorComponent,
    ComponentContext by componentContext {

    private val scope = createComponentScope()

    override val state: Value<ServiceEditorState>
        field = MutableValue<ServiceEditorState>(ServiceEditorState.Loading)

    private val _events = Channel<ServiceEditorEvent>(Channel.BUFFERED)
    override val events = _events.receiveAsFlow()

    private var isExitHandled = false

    private val backCallback = BackCallback(isEnabled = false) {
        accept(ServiceEditorIntent.BackClicked)
    }

    /**
     * Paths of files copied into app storage during this editing session.
     * No saved record references them until a save succeeds, so on discard/exit any unreferenced
     * newly imported files are deleted.
     */
    private val newlyImportedPaths: MutableSet<String> = mutableSetOf()
    private var inFlightImports = 0

    override fun accept(intent: ServiceEditorIntent): Unit = when (intent) {
        ServiceEditorIntent.BackClicked -> onBackClicked()

        is ServiceEditorIntent.CategoryPicked -> reduce(CategoryPicked(intent.categoryId))

        is ServiceEditorIntent.DatePicked -> reduce(DatePicked(intent.date))

        is ServiceEditorIntent.NextDueDatePicked -> reduce(NextDueDatePicked(intent.date))

        is ServiceEditorIntent.NextDueExpanded -> reduce(SetNextDueExpanded(intent.expanded))

        ServiceEditorIntent.ResetNextDueClicked -> reduce(NextDueReset)

        is ServiceEditorIntent.AttachmentClicked -> openAttachment(intent.attachment)

        is ServiceEditorIntent.AttachmentPicked -> importAttachment(intent.sourcePath, intent.kind)

        is ServiceEditorIntent.AttachmentRemoved -> reduce(AttachmentRemoved(intent.id))

        is ServiceEditorIntent.FieldBlurred -> reduce(FieldBlurred(intent.field))

        is ServiceEditorIntent.FieldChanged -> reduce(FieldChanged(intent.field, intent.value))

        ServiceEditorIntent.SaveClicked -> {
            reduce(AllFieldsTouched)
            trySaveRecord()
        }

        ServiceEditorIntent.DeleteClicked -> deleteRecord()

        ServiceEditorIntent.UpdateCarMileageClicked -> {
            reduce(AllFieldsTouched)
            reduce(MileageConflictResolved)
            trySaveRecord(resolution = MileageResolution.UPDATE_CAR)
        }

        ServiceEditorIntent.KeepCarMileageClicked -> {
            reduce(AllFieldsTouched)
            reduce(MileageConflictResolved)
            trySaveRecord(resolution = MileageResolution.KEEP_CAR)
        }

        ServiceEditorIntent.DismissSaveClicked -> reduce(MileageConflictResolved)

        ServiceEditorIntent.DialogConfirmClicked -> {
            reduce(SetExitDialogVisible(false))
            reduce(AllFieldsTouched)
            trySaveRecord()
        }

        ServiceEditorIntent.DialogIgnoreClicked -> {
            reduce(SetExitDialogVisible(false))
            exitAfterDiscard()
        }

        ServiceEditorIntent.DialogDismissed -> reduce(SetExitDialogVisible(false))
    }

    init {
        loadInitialForm()
        backHandler.register(backCallback)
        lifecycle.doOnDestroy { backHandler.unregister(backCallback) }
    }

    private fun openAttachment(attachment: Attachment) {
        val form = state.value as? ServiceEditorState.Form ?: return
        when (attachment.kind) {
            AttachmentKind.IMAGE -> {
                val imageAttachments = form.input.attachments.filter { it.kind == AttachmentKind.IMAGE }
                val paths = imageAttachments.map { it.relativePath }
                val index = imageAttachments.indexOfFirst { it.id == attachment.id }.coerceAtLeast(0)
                if (paths.isNotEmpty()) {
                    onOpenImages(paths, index)
                }
            }

            AttachmentKind.PDF -> {
                if (!onOpenPdf(attachment.relativePath)) {
                    scope.launch { _events.send(ServiceEditorEvent.PdfOpenFailed) }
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
        val initialPaths = (state.value as? ServiceEditorState.Form)
            ?.initialInput
            ?.attachments
            ?.map { it.relativePath }
            .orEmpty()
        return newlyImportedPaths + initialPaths
    }

    private fun onBackClicked() {
        val form = state.value as? ServiceEditorState.Form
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
            when (val result = getInitialServiceEditorData(editorMode)) {
                null -> reduce(SetNotFound)

                else -> {
                    reduce(
                        InitialFormLoaded(
                            input = result.input,
                            car = result.car,
                            categories = result.categories,
                            rules = result.rules,
                            maxAttachments = attachmentPolicy.maxCount,
                            allowedAttachmentKinds = attachmentPolicy.allowedKinds
                        )
                    )
                }
            }
        }
    }

    private fun trySaveRecord(resolution: MileageResolution = MileageResolution.ASK) {
        val form = (state.value as? ServiceEditorState.Form) ?: return
        if (form.isBusy) return

        reduce(SetIsSaving(true))
        val committedPaths = form.input.attachments.mapTo(hashSetOf()) { it.relativePath }
        scope.launch {
            when (val result = saveServiceRecord(editorMode, form.input, form.input.carId, resolution)) {
                is DataResult.Failure -> {
                    reduce(SetIsSaving(false))
                    when (val error = result.error) {
                        is SaveRecordError.Data -> {
                            _events.send(ServiceEditorEvent.StorageError(error.dataError))
                        }

                        is SaveRecordError.MileageMismatch -> {
                            reduce(
                                MileageConflictDetected(
                                    MileageConflict(
                                        error.carMileage,
                                        error.recordMileage
                                    )
                                )
                            )
                        }

                        is SaveRecordError.FieldErrors -> {
                            reduce(ErrorsUpdated(error.errors))
                        }
                    }
                }

                is DataResult.Success -> {
                    scheduler.requestImmediateCheck()
                    exitAfterSave(committedPaths)
                }
            }
        }
    }

    private fun deleteRecord() {
        if (editorMode !is EditorMode.Edit) return
        val form = (state.value as? ServiceEditorState.Form) ?: return
        if (form.isBusy) return

        reduce(SetIsDeleting(true))
        scope.launch {
            when (val result = recordRepo.delete(id = editorMode.recordId)) {
                is DataResult.Success -> {
                    scheduler.requestImmediateCheck()
                    exitAfterDelete(result.data)
                }

                is DataResult.Failure -> {
                    reduce(SetIsDeleting(false))
                    _events.send(ServiceEditorEvent.DeleteFailed(result.error))
                }
            }
        }
    }

    private fun importAttachment(path: String?, kind: AttachmentKind) {
        if (path == null) return
        val form = state.value as? ServiceEditorState.Form ?: return
        if (form.isSaving || form.isDeleting) return
        if (!attachmentPolicy.canAdd(form.input.attachments.size, kind)) return

        ++inFlightImports
        reduce(SetIsImporting(true))

        scope.launch {
            when (val result = attachmentRepo.importFile(path, kind)) {
                is DataResult.Success -> {
                    val attachment = result.data
                    newlyImportedPaths.add(attachment.relativePath)
                    val currentForm = state.value as? ServiceEditorState.Form
                    if (!isExitHandled && currentForm != null &&
                        attachmentPolicy.canAdd(currentForm.input.attachments.size, kind)
                    ) {
                        reduce(AttachmentAdded(attachment))
                    } else {
                        updateBackCallback()
                    }
                }

                is DataResult.Failure -> {
                    _events.send(ServiceEditorEvent.AttachmentImportFailed(result.error))
                }
            }

            --inFlightImports
            if (inFlightImports == 0) {
                reduce(SetIsImporting(false))
            }
        }
    }

    private fun reduce(mutation: ServiceEditorMutation) {
        state.update { ServiceEditorReducer.reduce(it, mutation) }
        updateBackCallback()
    }

    private fun updateBackCallback() {
        val form = state.value as? ServiceEditorState.Form
        backCallback.isEnabled = form != null &&
            (form.isDirty || newlyImportedPaths.isNotEmpty()) &&
            !form.isBusy
    }
}

@Inject
@ContributesBinding(AppScope::class)
class DefaultServiceEditorComponentFactory(
    private val getInitialServiceEditorData: GetInitialServiceEditorDataUseCase,
    private val saveServiceRecord: SaveServiceRecordUseCase,
    private val recordRepo: ServiceRecordRepository,
    private val attachmentRepo: AttachmentRepository,
    private val attachmentPolicy: AttachmentPolicy,
    private val scheduler: ReminderScheduler
) : ServiceEditorComponent.Factory {

    override fun create(
        ctx: ComponentContext,
        mode: EditorMode,
        onOpenImages: (paths: List<String>, initialIndex: Int) -> Unit,
        onOpenPdf: (relativePath: String) -> Boolean,
        onBack: () -> Unit
    ): ServiceEditorComponent = DefaultServiceEditorComponent(
        componentContext = ctx,
        editorMode = mode,
        getInitialServiceEditorData = getInitialServiceEditorData,
        saveServiceRecord = saveServiceRecord,
        recordRepo = recordRepo,
        attachmentRepo = attachmentRepo,
        attachmentPolicy = attachmentPolicy,
        scheduler = scheduler,
        onBack = onBack,
        onOpenImages = onOpenImages,
        onOpenPdf = onOpenPdf
    )
}

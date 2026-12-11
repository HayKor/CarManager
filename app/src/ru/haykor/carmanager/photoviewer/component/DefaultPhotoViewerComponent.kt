package ru.haykor.carmanager.photoviewer.component

import com.arkivanov.decompose.ComponentContext
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import ru.haykor.carmanager.core.domain.repository.AttachmentRepository
import ru.haykor.carmanager.core.presentation.component.createComponentScope
import ru.haykor.carmanager.core.result.DataResult

class DefaultPhotoViewerComponent(
    componentContext: ComponentContext,
    private val attachmentRepository: AttachmentRepository,
    override val paths: List<String>,
    override val initialIndex: Int,
    private val onBack: () -> Unit
) : PhotoViewerComponent,
    ComponentContext by componentContext {

    private val scope = createComponentScope()

    private val _events = Channel<PhotoViewerEvent>(Channel.BUFFERED)
    override val events = _events.receiveAsFlow()

    override fun save(index: Int) {
        val path = paths.getOrNull(index) ?: return
        scope.launch {
            when (attachmentRepository.saveImageToGallery(path)) {
                is DataResult.Success -> _events.send(PhotoViewerEvent.ImageSaved)
                is DataResult.Failure -> _events.send(PhotoViewerEvent.ImageSaveFailed)
            }
        }
    }

    override fun back() = onBack()
}

@ContributesBinding(AppScope::class)
class DefaultPhotoViewerFactory(private val attachmentRepository: AttachmentRepository) :
    PhotoViewerComponent.Factory {
    override fun create(
        ctx: ComponentContext,
        paths: List<String>,
        initialIndex: Int,
        onBack: () -> Unit
    ): PhotoViewerComponent = DefaultPhotoViewerComponent(
        componentContext = ctx,
        attachmentRepository = attachmentRepository,
        paths = paths,
        initialIndex = initialIndex,
        onBack = onBack
    )
}

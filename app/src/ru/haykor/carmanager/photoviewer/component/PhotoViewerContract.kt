package ru.haykor.carmanager.photoviewer.component

import com.arkivanov.decompose.ComponentContext
import kotlinx.coroutines.flow.Flow

interface PhotoViewerComponent {
    val paths: List<String>
    val initialIndex: Int
    val events: Flow<PhotoViewerEvent>

    fun save(index: Int)
    fun back()

    fun interface Factory {
        fun create(
            ctx: ComponentContext,
            paths: List<String>,
            initialIndex: Int,
            onBack: () -> Unit
        ): PhotoViewerComponent
    }
}

sealed interface PhotoViewerEvent {
    data object ImageSaved : PhotoViewerEvent
    data object ImageSaveFailed : PhotoViewerEvent
}

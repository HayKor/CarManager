package ru.haykor.carmanager.feature.bundleEditor.component

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import kotlinx.coroutines.flow.Flow
import ru.haykor.carmanager.core.domain.model.BundleEditorMode

interface BundleEditorComponent {
    val editorMode: BundleEditorMode
    val state: Value<BundleEditorState>
    val events: Flow<BundleEditorEvent>

    fun accept(intent: BundleEditorIntent)

    fun interface Factory {
        fun create(
            ctx: ComponentContext,
            mode: BundleEditorMode,
            onOpenImages: (paths: List<String>, initialIndex: Int) -> Unit,
            onOpenPdf: (relativePath: String) -> Boolean,
            onBack: () -> Unit
        ): BundleEditorComponent
    }
}

package ru.haykor.carmanager.feature.categories.component

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import kotlinx.coroutines.flow.Flow

interface CategoriesComponent {
    val state: Value<CategoriesState>
    val events: Flow<CategoriesEvent>

    fun accept(intent: CategoriesIntent)

    fun interface Factory {
        fun create(ctx: ComponentContext, onBack: () -> Unit): CategoriesComponent
    }
}

package ru.haykor.carmanager.root.component

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.router.stack.ChildStack
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.backhandler.BackHandlerOwner
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.model.FormatSettings
import ru.haykor.carmanager.feature.bundleEditor.component.BundleEditorComponent
import ru.haykor.carmanager.feature.car.component.CarComponent
import ru.haykor.carmanager.feature.carEditor.component.CarEditorComponent
import ru.haykor.carmanager.feature.categories.component.CategoriesComponent
import ru.haykor.carmanager.feature.main.component.MainComponent
import ru.haykor.carmanager.feature.reminders.component.CarRemindersComponent
import ru.haykor.carmanager.feature.reminders.component.RemindersSettingsComponent
import ru.haykor.carmanager.feature.serviceEditor.component.ServiceEditorComponent
import ru.haykor.carmanager.photoviewer.component.PhotoViewerComponent

interface RootComponent : BackHandlerOwner {
    val childStack: Value<ChildStack<*, Child>>
    val formatSettings: Value<FormatSettings>

    fun onBack()

    fun openCar(carId: CarId)

    sealed interface Child {
        data class Main(val component: MainComponent) : Child
        data class Car(val component: CarComponent) : Child
        data class CarEditor(val component: CarEditorComponent) : Child
        data class ServiceEditor(val component: ServiceEditorComponent) : Child
        data class BundleEditor(val component: BundleEditorComponent) : Child
        data class CarReminders(val component: CarRemindersComponent) : Child
        data class ReminderRules(val component: RemindersSettingsComponent) : Child
        data class Categories(val component: CategoriesComponent) : Child
        data class PhotoViewer(val component: PhotoViewerComponent) : Child
    }

    fun interface Factory {
        fun create(ctx: ComponentContext): RootComponent
    }
}

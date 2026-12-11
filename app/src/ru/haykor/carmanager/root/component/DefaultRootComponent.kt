package ru.haykor.carmanager.root.component

import com.arkivanov.decompose.Cancellation
import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.router.stack.*
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.decompose.value.update
import com.arkivanov.essenty.backhandler.BackCallback
import com.arkivanov.essenty.lifecycle.doOnDestroy
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.serialization.Serializable
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.domain.model.BundleEditorMode
import ru.haykor.carmanager.core.domain.model.EditorMode
import ru.haykor.carmanager.core.domain.model.FormatSettings
import ru.haykor.carmanager.core.domain.repository.UserPreferencesRepository
import ru.haykor.carmanager.core.presentation.component.createComponentScope
import ru.haykor.carmanager.feature.bundleEditor.component.BundleEditorComponent
import ru.haykor.carmanager.feature.car.component.CarComponent
import ru.haykor.carmanager.feature.carEditor.component.CarEditorComponent
import ru.haykor.carmanager.feature.categories.component.CategoriesComponent
import ru.haykor.carmanager.feature.garage.component.GarageComponent
import ru.haykor.carmanager.feature.main.component.MainComponent
import ru.haykor.carmanager.feature.main.component.MainTab
import ru.haykor.carmanager.feature.reminders.component.CarRemindersComponent
import ru.haykor.carmanager.feature.reminders.component.RemindersSettingsComponent
import ru.haykor.carmanager.feature.search.component.SearchComponent
import ru.haykor.carmanager.feature.serviceEditor.component.ServiceEditorComponent
import ru.haykor.carmanager.feature.settings.component.SettingsComponent
import ru.haykor.carmanager.pdf.PdfOpener
import ru.haykor.carmanager.photoviewer.component.PhotoViewerComponent

class DefaultRootComponent(
    componentContext: ComponentContext,
    private val mainFactory: MainComponent.Factory,
    private val garageFactory: GarageComponent.Factory,
    private val searchFactory: SearchComponent.Factory,
    private val settingsFactory: SettingsComponent.Factory,
    private val remindersSettingsFactory: RemindersSettingsComponent.Factory,
    private val categoriesFactory: CategoriesComponent.Factory,
    private val carRemindersFactory: CarRemindersComponent.Factory,
    private val carFactory: CarComponent.Factory,
    private val carEditorFactory: CarEditorComponent.Factory,
    private val serviceEditorFactory: ServiceEditorComponent.Factory,
    private val bundleEditorFactory: BundleEditorComponent.Factory,
    private val photoViewerFactory: PhotoViewerComponent.Factory,
    private val onOpenPdf: (String) -> Boolean,
    userPreferencesRepository: UserPreferencesRepository
) : RootComponent,
    ComponentContext by componentContext {

    private val scope = createComponentScope()
    private val navigation = StackNavigation<Config>()
    private val _formatSettings = MutableValue(FormatSettings())
    override val formatSettings: Value<FormatSettings> = _formatSettings

    private val tabBackCallback = BackCallback(isEnabled = false) {
        activeMain()?.onTabSelected(MainTab.Garage)
    }

    private var pagesSubscription: Cancellation? = null
    private var stackSubscription: Cancellation? = null

    override val childStack: Value<ChildStack<*, RootComponent.Child>> =
        childStack(
            source = navigation,
            serializer = Config.serializer(),
            initialConfiguration = Config.Main,
            handleBackButton = true,
            childFactory = ::createChild
        )

    init {
        userPreferencesRepository.preferences
            .map { it.formatSettings }
            .distinctUntilChanged()
            .onEach { settings -> _formatSettings.update { settings } }
            .launchIn(scope)
        backHandler.register(tabBackCallback)
        pagesSubscription = activeMain()?.pages?.subscribe { updateTabBackCallback() }
        stackSubscription = childStack.subscribe { updateTabBackCallback() }
        updateTabBackCallback()
        lifecycle.doOnDestroy {
            pagesSubscription?.cancel()
            stackSubscription?.cancel()
            backHandler.unregister(tabBackCallback)
        }
    }

    override fun onBack() {
        navigation.pop()
    }

    override fun openCar(carId: CarId) {
        if (childStack.value.active.configuration == Config.Car(carId)) return
        navigation.popWhile { it !is Config.Main }
        navigation.pushNew(Config.Car(carId))
    }

    private fun activeMain(): MainComponent? =
        (childStack.value.active.instance as? RootComponent.Child.Main)?.component

    private fun updateTabBackCallback() {
        tabBackCallback.isEnabled =
            activeMain()?.pages?.value?.selectedIndex?.let { it != MainTab.Garage.ordinal } == true
    }

    private fun createChild(config: Config, ctx: ComponentContext) = when (config) {
        Config.Main -> RootComponent.Child.Main(
            mainFactory.create(
                ctx,
                garage = { c ->
                    garageFactory.create(
                        ctx = c,
                        onOpenCar = { id ->
                            navigation.pushNew(Config.Car(id))
                        },
                        onAddCar = {
                            navigation.pushNew(Config.CarEditor(null))
                        }
                    )
                },
                search = { c ->
                    searchFactory.create(
                        ctx = c,
                        onOpenCar = { id -> navigation.pushNew(Config.Car(id)) },
                        onOpenRecord = { id -> navigation.pushNew(Config.ServiceEditor(EditorMode.Edit(id))) },
                        onOpenBundle = { id -> navigation.pushNew(Config.BundleEditor(BundleEditorMode.Edit(id))) }
                    )
                },
                settings = { c ->
                    settingsFactory.create(
                        ctx = c,
                        onOpenReminderRules = { navigation.pushNew(Config.ReminderRules) },
                        onOpenCategories = { navigation.pushNew(Config.Categories) }
                    )
                }
            )
        )

        is Config.Car -> RootComponent.Child.Car(
            carFactory.create(
                ctx = ctx,
                carId = config.carId,
                onBack = { navigation.pop() },
                onOpenEdit = { navigation.pushNew(Config.CarEditor(config.carId)) },
                onOpenRecord = { recordId -> navigation.pushNew(Config.ServiceEditor(EditorMode.Edit(recordId))) },
                onOpenBundle = { bundleId -> navigation.pushNew(Config.BundleEditor(BundleEditorMode.Edit(bundleId))) },
                onOpenCreateRecord = { navigation.pushNew(Config.ServiceEditor(EditorMode.Create(config.carId))) },
                onOpenCreateBundle = {
                    navigation.pushNew(Config.BundleEditor(BundleEditorMode.Create(config.carId)))
                },
                onOpenReminderRules = { navigation.pushNew(Config.CarReminders(config.carId)) }
            )
        )

        is Config.CarEditor -> RootComponent.Child.CarEditor(
            carEditorFactory.create(
                ctx = ctx,
                id = config.carId,
                onBack = { navigation.pop() }
            )
        )

        is Config.CarReminders -> RootComponent.Child.CarReminders(
            carRemindersFactory.create(
                ctx = ctx,
                carId = config.carId,
                onBack = { navigation.pop() }
            )
        )

        Config.ReminderRules -> RootComponent.Child.ReminderRules(
            remindersSettingsFactory.create(ctx = ctx, onBack = { navigation.pop() })
        )

        Config.Categories -> RootComponent.Child.Categories(
            categoriesFactory.create(ctx = ctx, onBack = { navigation.pop() })
        )

        is Config.ServiceEditor -> RootComponent.Child.ServiceEditor(
            serviceEditorFactory.create(
                ctx = ctx,
                mode = config.mode,
                onOpenImages = { paths, initialIndex ->
                    navigation.pushNew(Config.PhotoViewer(paths, initialIndex))
                },
                onOpenPdf = onOpenPdf,
                onBack = { navigation.pop() }
            )
        )

        is Config.BundleEditor -> RootComponent.Child.BundleEditor(
            bundleEditorFactory.create(
                ctx = ctx,
                mode = config.mode,
                onOpenImages = { paths, initialIndex ->
                    navigation.pushNew(Config.PhotoViewer(paths, initialIndex))
                },
                onOpenPdf = onOpenPdf,
                onBack = { navigation.pop() }
            )
        )

        is Config.PhotoViewer -> RootComponent.Child.PhotoViewer(
            photoViewerFactory.create(
                ctx = ctx,
                paths = config.paths,
                initialIndex = config.initialIndex,
                onBack = { navigation.pop() }
            )
        )
    }

    @Serializable
    private sealed interface Config {
        @Serializable
        data object Main : Config

        @Serializable
        data class Car(val carId: CarId) : Config

        @Serializable
        data class CarEditor(val carId: CarId? = null) : Config

        @Serializable
        data class CarReminders(val carId: CarId) : Config

        @Serializable
        data object ReminderRules : Config

        @Serializable
        data object Categories : Config

        @Serializable
        data class ServiceEditor(val mode: EditorMode) : Config

        @Serializable
        data class BundleEditor(val mode: BundleEditorMode) : Config

        @Serializable
        data class PhotoViewer(val paths: List<String>, val initialIndex: Int = 0) : Config
    }
}

@ContributesBinding(AppScope::class)
@Inject
class DefaultRootComponentFactory(
    private val mainFactory: MainComponent.Factory,
    private val garageFactory: GarageComponent.Factory,
    private val searchFactory: SearchComponent.Factory,
    private val settingsFactory: SettingsComponent.Factory,
    private val remindersSettingsFactory: RemindersSettingsComponent.Factory,
    private val categoriesFactory: CategoriesComponent.Factory,
    private val carRemindersFactory: CarRemindersComponent.Factory,
    private val carFactory: CarComponent.Factory,
    private val carEditorFactory: CarEditorComponent.Factory,
    private val serviceEditorFactory: ServiceEditorComponent.Factory,
    private val bundleEditorFactory: BundleEditorComponent.Factory,
    private val photoViewerFactory: PhotoViewerComponent.Factory,
    private val pdfOpener: PdfOpener,
    private val userPreferencesRepository: UserPreferencesRepository
) : RootComponent.Factory {
    override fun create(ctx: ComponentContext): RootComponent = DefaultRootComponent(
        componentContext = ctx,
        mainFactory = mainFactory,
        garageFactory = garageFactory,
        searchFactory = searchFactory,
        settingsFactory = settingsFactory,
        remindersSettingsFactory = remindersSettingsFactory,
        categoriesFactory = categoriesFactory,
        carRemindersFactory = carRemindersFactory,
        carFactory = carFactory,
        carEditorFactory = carEditorFactory,
        serviceEditorFactory = serviceEditorFactory,
        bundleEditorFactory = bundleEditorFactory,
        photoViewerFactory = photoViewerFactory,
        onOpenPdf = pdfOpener::open,
        userPreferencesRepository = userPreferencesRepository
    )
}

package ru.haykor.carmanager

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.arkivanov.decompose.retainedComponent
import ru.haykor.carmanager.core.domain.CarId
import ru.haykor.carmanager.core.ui.theme.AppTheme
import ru.haykor.carmanager.root.component.RootComponent
import ru.haykor.carmanager.root.ui.RootContent

class MainActivity : ComponentActivity() {

    private lateinit var rootComponent: RootComponent

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        rootComponent = retainedComponent { ctx ->
            appGraph.rootComponentFactory.create(ctx)
        }
        enableEdgeToEdge()
        setContent {
            AppTheme {
                RootContent(
                    component = rootComponent,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val carId = intent?.getStringExtra(EXTRA_CAR_ID) ?: return
        intent.removeExtra(EXTRA_CAR_ID)
        rootComponent.openCar(CarId(carId))
    }

    companion object {
        const val EXTRA_CAR_ID = "car_id"
    }
}

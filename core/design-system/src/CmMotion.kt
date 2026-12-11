package ru.haykor.carmanager.core.designsystem

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import org.jetbrains.compose.resources.painterResource
import ru.haykor.carmanager.Res
import ru.haykor.carmanager.keyboard_arrow_right

/** Standard motion presets and rotation constants shared across screens and cards. */
object CmMotion {
    val ExpandVertical: EnterTransition = expandVertically(expandFrom = Alignment.Top) + fadeIn()
    val CollapseVertical: ExitTransition = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut()

    const val CHEVRON_COLLAPSED_DEGREES: Float = 0f
    const val CHEVRON_EXPANDED_DEGREES: Float = 90f

    const val AVATAR_FLIP_DEGREES: Float = 180f
    const val AVATAR_FLIP_MIDPOINT_DEGREES: Float = 90f
    const val AVATAR_FLIP_CAMERA_DISTANCE_FACTOR: Float = 12f
}

/** Right-pointing chevron that rotates smoothly between collapsed and expanded states. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CmRotatingChevron(
    expanded: Boolean,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    label: String = "ChevronRotation"
) {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) CmMotion.CHEVRON_EXPANDED_DEGREES else CmMotion.CHEVRON_COLLAPSED_DEGREES,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = label
    )

    Icon(
        painter = painterResource(Res.drawable.keyboard_arrow_right),
        contentDescription = null,
        tint = tint,
        modifier = modifier.graphicsLayer { rotationZ = rotation }
    )
}

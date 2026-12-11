package ru.haykor.carmanager.core.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import ru.haykor.carmanager.Res
import ru.haykor.carmanager.check
import ru.haykor.carmanager.core.designsystem.CmMotion

/** Selection-aware 48dp avatar tile that flips horizontally to reveal a checkmark when [selected]. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CmFlippableAvatar(
    selected: Boolean,
    icon: DrawableResource,
    containerColor: Color,
    iconTint: Color,
    modifier: Modifier = Modifier,
    label: String = "AvatarFlip"
) {
    val rotationState = animateFloatAsState(
        targetValue = if (selected) CmMotion.AVATAR_FLIP_DEGREES else 0f,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = label
    )
    val showCheckmark by remember {
        derivedStateOf { rotationState.value > CmMotion.AVATAR_FLIP_MIDPOINT_DEGREES }
    }
    val backgroundColor = if (showCheckmark) {
        MaterialTheme.colorScheme.primary
    } else {
        containerColor
    }

    Box(
        modifier = modifier
            .size(48.dp)
            .graphicsLayer {
                rotationY = rotationState.value
                cameraDistance = CmMotion.AVATAR_FLIP_CAMERA_DISTANCE_FACTOR * density
            }
            .clip(MaterialTheme.shapes.large)
            .background(backgroundColor),
        contentAlignment = Alignment.Center
    ) {
        if (showCheckmark) {
            Icon(
                painter = painterResource(Res.drawable.check),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.graphicsLayer { rotationY = CmMotion.AVATAR_FLIP_DEGREES }
            )
        } else {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = iconTint
            )
        }
    }
}

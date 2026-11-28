package ru.haykor.carmanager.core.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring

object ScreenTransition {
    val springSpec = spring<Float>(stiffness = Spring.StiffnessMediumLow)
}

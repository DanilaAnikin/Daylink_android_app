package com.daylink.app.ui.theme

import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition

/**
 * Standard animation specifications for the app
 */
object AppAnimations {
    // Durations
    const val DURATION_SHORT = 200
    const val DURATION_MEDIUM = 300
    const val DURATION_LONG = 400
    
    // Easing curves
    val FastOutSlowInEasing = CubicBezierEasing(0.4f, 0.0f, 0.2f, 1.0f)
    val LinearOutSlowInEasing = CubicBezierEasing(0.0f, 0.0f, 0.2f, 1.0f)
    
    // Standard specs
    val springSpec = spring<Float>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessLow
    )
    
    val tweenSpec = tween<Float>(
        durationMillis = DURATION_MEDIUM,
        easing = FastOutSlowInEasing
    )
    
    // Screen entry animations
    fun screenEnterTransition(): EnterTransition {
        return fadeIn(
            animationSpec = tween(DURATION_MEDIUM, easing = LinearOutSlowInEasing)
        ) + slideInVertically(
            animationSpec = tween(DURATION_MEDIUM, easing = FastOutSlowInEasing),
            initialOffsetY = { it / 8 }
        )
    }
    
    fun screenExitTransition(): ExitTransition {
        return fadeOut(
            animationSpec = tween(DURATION_SHORT)
        ) + slideOutVertically(
            animationSpec = tween(DURATION_SHORT),
            targetOffsetY = { -it / 8 }
        )
    }
    
    // Staggered list animations
    fun getStaggeredDelay(index: Int, baseDelay: Int = 50): Int {
        return baseDelay * index
    }
}

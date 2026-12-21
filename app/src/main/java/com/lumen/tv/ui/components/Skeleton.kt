package com.lumen.tv.ui.components

import androidx.compose.animation.animateColor
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.graphics.Color

/**
 * Subtle `#171717` ↔ `#232323` pulse matching `.skeleton` in the web UI.
 */
@Composable
fun rememberSkeletonColor(): State<Color> {
    val transition = rememberInfiniteTransition(label = "skeletonPulse")
    return transition.animateColor(
        initialValue = Color(0xFF171717),
        targetValue = Color(0xFF232323),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "skeletonColor",
    )
}

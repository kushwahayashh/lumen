package com.lumen.tv.ui.components

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlin.math.abs

/**
 * Smooth Android TV pivot BringIntoViewSpec.
 *
 * Instead of jumping the entire viewport when moving between rows or cards,
 * this keeps the focused item anchored smoothly at `parentFraction` of the
 * container using a gentle no-bounce spring.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun rememberTvPivotSpec(
    parentFraction: Float = 0.24f,
    childFraction: Float = 0f,
): BringIntoViewSpec = remember(parentFraction, childFraction) {
    object : BringIntoViewSpec {
        @Deprecated("Overrides deprecated property for Compose 1.7 compatibility")
        override val scrollAnimationSpec: AnimationSpec<Float> = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        )

        override fun calculateScrollDistance(
            offset: Float,
            size: Float,
            containerSize: Float,
        ): Float {
            val leadingEdge = containerSize * parentFraction - size * childFraction
            val targetOffset = if (size <= containerSize) {
                leadingEdge
            } else {
                0f
            }
            val delta = offset - targetOffset
            return if (abs(delta) < 1f) 0f else delta
        }
    }
}

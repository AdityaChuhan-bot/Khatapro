package com.example.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Material 3 Emphasized motion tokens and GPU-accelerated (graphicsLayer-only) animation modifiers.
 * Designed for 90Hz / 120Hz / 144Hz displays with zero layout thrashing during animations.
 */
object KhataMotion {
    val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
    val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)
    val StandardEasing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)

    const val DURATION_TAB_MS = 320
    const val DURATION_DETAIL_ENTER_MS = 360
    const val DURATION_DETAIL_EXIT_MS = 280
    const val DURATION_AMOUNT_MS = 520

    val pressSpring = spring<Float>(
        dampingRatio = 0.65f,
        stiffness = Spring.StiffnessMedium
    )

    val revealSpring = spring<Float>(
        dampingRatio = 0.82f,
        stiffness = Spring.StiffnessMediumLow
    )

    val bouncySpring = spring<Float>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMedium
    )

    val listPlacementSpring = spring<IntOffset>(
        dampingRatio = 0.84f,
        stiffness = Spring.StiffnessMediumLow
    )

    fun <T> emphasizedTween(durationMillis: Int = DURATION_DETAIL_ENTER_MS) =
        tween<T>(durationMillis = durationMillis, easing = EmphasizedDecelerate)
}

/**
 * GPU-only tactile spring press scale for interactive cards, chips, and buttons.
 */
fun Modifier.pressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.965f
): Modifier = composed {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = KhataMotion.pressSpring,
        label = "pressScale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Fluid, GPU-accelerated staggered entrance reveal for screen sections and cards.
 * Animates translationY, alpha, and subtle scale exclusively on graphicsLayer.
 */
fun Modifier.staggeredReveal(
    index: Int,
    stepDelayMs: Int = 45,
    slideOffset: Dp = 26.dp
): Modifier = composed {
    val density = LocalDensity.current
    val initialOffsetPx = with(density) { slideOffset.toPx() }
    val alpha = remember { Animatable(0f) }
    val offsetY = remember { Animatable(initialOffsetPx) }
    val scale = remember { Animatable(0.96f) }

    LaunchedEffect(Unit) {
        val delayMs = (index.coerceAtLeast(0) * stepDelayMs).coerceAtMost(320)
        if (delayMs > 0) delay(delayMs.toLong())
        launch {
            alpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 300, easing = KhataMotion.EmphasizedDecelerate)
            )
        }
        launch {
            offsetY.animateTo(
                targetValue = 0f,
                animationSpec = KhataMotion.revealSpring
            )
        }
        launch {
            scale.animateTo(
                targetValue = 1f,
                animationSpec = KhataMotion.revealSpring
            )
        }
    }

    this.graphicsLayer {
        this.alpha = alpha.value
        this.translationY = offsetY.value
        this.scaleX = scale.value
        this.scaleY = scale.value
    }
}

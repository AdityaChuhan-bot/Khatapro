package com.example.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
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
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Fluid, spring-driven motion tokens (GPU graphicsLayer-only for silky 60–120fps).
 * Tuned for smooth, responsive, springy navigation, scroll reveals, button taps, modals, and count-ups.
 */
object KhataMotion {
    val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
    val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0.0f, 0.8f, 1.0f)
    val StandardEasing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)
    val AmountRollEasing = CubicBezierEasing(0.16f, 1.0f, 0.3f, 1.0f)

    const val DURATION_TAB_MS = 340
    const val DURATION_DETAIL_ENTER_MS = 380
    const val DURATION_DETAIL_EXIT_MS = 320
    const val DURATION_AMOUNT_MS = 860

    /** Springy press release for buttons, cards, and interactive tiles */
    val pressSpring = spring<Float>(
        dampingRatio = 0.48f,
        stiffness = 420f
    )

    /** Expressive spring bounce for navigation tabs, chips, and primary action taps */
    val tabBounceSpring = spring<Float>(
        dampingRatio = 0.44f,
        stiffness = 380f
    )

    /** Smooth springy entrance for sections and scrolled list items */
    val revealSpring = spring<Float>(
        dampingRatio = 0.70f,
        stiffness = 240f
    )

    val bouncySpring = spring<Float>(
        dampingRatio = 0.56f,
        stiffness = 320f
    )

    /** Spring scale entrance for dialogs and modals */
    val modalEnterSpring = spring<Float>(
        dampingRatio = 0.68f,
        stiffness = 320f
    )

    /** Spring for smooth animated container sizing */
    val contentSizeSpring = spring<IntSize>(
        dampingRatio = 0.76f,
        stiffness = 300f
    )

    /** Smooth spring for screen-to-screen and back-stack slide navigation */
    val navSlideSpring = spring<IntOffset>(
        dampingRatio = 0.78f,
        stiffness = 290f
    )

    /** Smooth spring for bottom navigation show/hide on scroll */
    val bottomBarSpring = spring<IntOffset>(
        dampingRatio = 0.74f,
        stiffness = 340f
    )

    /** Smooth spring for screen scale transitions */
    val navScaleSpring = spring<Float>(
        dampingRatio = 0.76f,
        stiffness = 310f
    )

    /** Smooth spring for LazyColumn item placement / reordering */
    val listPlacementSpring = spring<IntOffset>(
        dampingRatio = 0.72f,
        stiffness = 260f
    )

    fun <T> emphasizedTween(durationMillis: Int = DURATION_DETAIL_ENTER_MS) =
        tween<T>(durationMillis = durationMillis, easing = EmphasizedDecelerate)
}

/**
 * Smooth, springy tactile press feedback for cards, buttons, and interactive rows.
 */
fun Modifier.pressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.95f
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
 * Smooth spring-scale entrance modifier for AlertDialogs and floating modal containers.
 */
fun Modifier.springScaleEntrance(
    initialScale: Float = 0.90f
): Modifier = composed {
    val scale = remember { Animatable(initialScale) }
    val alpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        launch {
            scale.animateTo(
                targetValue = 1f,
                animationSpec = KhataMotion.modalEnterSpring
            )
        }
        launch {
            alpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 190, easing = KhataMotion.EmphasizedDecelerate)
            )
        }
    }

    this.graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
        this.alpha = alpha.value
    }
}

/**
 * Smooth GPU-accelerated spring reveal for screen sections and scroll items entering the viewport.
 */
fun Modifier.staggeredReveal(
    index: Int,
    stepDelayMs: Int = 34,
    slideOffset: Dp = 16.dp
): Modifier = composed {
    val density = LocalDensity.current
    val initialOffsetPx = with(density) { slideOffset.toPx() }
    val alpha = remember { Animatable(0f) }
    val offsetY = remember { Animatable(initialOffsetPx) }
    val scale = remember { Animatable(0.96f) }

    LaunchedEffect(Unit) {
        val delayMs = (index.coerceAtLeast(0) * stepDelayMs).coerceAtMost(170)
        if (delayMs > 0) delay(delayMs.toLong())
        launch {
            alpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 260, easing = KhataMotion.EmphasizedDecelerate)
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

/**
 * Springy scroll-in reveal for LazyColumn items (no artificial stagger delay so scrolling feels fluid & alive).
 */
fun Modifier.springScrollReveal(
    slideOffset: Dp = 14.dp,
    initialScale: Float = 0.965f
): Modifier = composed {
    val density = LocalDensity.current
    val initialOffsetPx = with(density) { slideOffset.toPx() }
    val alpha = remember { Animatable(0.2f) }
    val offsetY = remember { Animatable(initialOffsetPx) }
    val scale = remember { Animatable(initialScale) }

    LaunchedEffect(Unit) {
        launch {
            alpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 220, easing = KhataMotion.EmphasizedDecelerate)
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

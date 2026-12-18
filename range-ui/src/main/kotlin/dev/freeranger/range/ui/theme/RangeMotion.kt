package dev.freeranger.range.ui.theme

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset

/**
 * Range's motion: springs, so things move like objects with a little weight and settle rather
 * than stop, and everything that changes on screen gets there by moving, not by jumping.
 * Page transitions are [RangeTransitions]; this is for what happens within a page.
 */
object RangeMotion {
    /** Things that move across the screen: a selection sliding to another day or segment. */
    fun <T> slide(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.78f, stiffness = 520f)

    /** Rows of a list making room, closing up or moving to another section. */
    val placement: FiniteAnimationSpec<IntOffset> = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow, visibilityThreshold = IntOffset(1, 1))

    /** Fades that go with a move, quick enough that nothing is half-seen for long. */
    fun <T> fade(): FiniteAnimationSpec<T> = tween(180)

    /** Sizes and fills changing in place, like a progress bar. */
    fun <T> grow(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)

    /** How far something pressed shrinks: enough to feel, not enough to notice. */
    const val PRESSED_SCALE = 0.96f

    /**
     * Text or a number changing in place: the new one rolls in from below when [up] (a later day,
     * a bigger number) and from above when not, as on a counter.
     */
    fun roll(up: Boolean, distance: (Int) -> Int = { it / 2 }): ContentTransform {
        val sign = if (up) 1 else -1
        return (slideInVertically(slide()) { sign * distance(it) } + fadeIn(fade())) togetherWith
            (slideOutVertically(slide()) { -sign * distance(it) } + fadeOut(fade()))
    }

    /** One view giving way to another of the same thing, like Week to Month. */
    fun swap(): ContentTransform =
        (fadeIn(tween(220, delayMillis = 60)) + scaleIn(grow(), initialScale = 0.97f)) togetherWith
            (fadeOut(tween(120)) + scaleOut(grow(), targetScale = 0.99f))

    /** [roll] for AnimatedContent over values that compare, rolling the way the value moved. */
    fun <T : Comparable<T>> AnimatedContentTransitionScope<T>.rollBy(): ContentTransform =
        roll(targetState > initialState)
}

/** Shrinks what it's on a little while [interactions] report it pressed, and springs it back. */
@Composable
fun Modifier.rangePressScale(interactions: InteractionSource, pressed: Float = RangeMotion.PRESSED_SCALE): Modifier {
    val isPressed by interactions.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (isPressed) pressed else 1f,
        spring(dampingRatio = if (isPressed) 1f else 0.5f, stiffness = if (isPressed) 1400f else 600f),
        label = "pressScale",
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** The left edge of the [index]th of equal cells spaced [gap] apart in [width]: for sliding a highlight between them. */
fun cellOffset(width: Dp, cells: Int, gap: Dp, index: Int): Dp = (width - gap * (cells - 1)) / cells * index + gap * index

/** The width of each of [cells] equal cells spaced [gap] apart in [width]. */
fun cellWidth(width: Dp, cells: Int, gap: Dp): Dp = (width - gap * (cells - 1)) / cells

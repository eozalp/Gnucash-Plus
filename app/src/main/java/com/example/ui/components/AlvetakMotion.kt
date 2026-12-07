package com.example.ui.components

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.GnuCashDarkCardElevated
import com.example.ui.theme.GnuCashGreen
import com.example.ui.theme.GnuCashOrange
import com.example.ui.theme.IncomeGreen

/**
 * Understated, critically damped motion tokens for Alvetak Ledger.
 * Calm, composed, zero-overshoot choreography (120–190ms) that clarifies spatial context
 * without ever feeling flashy, bouncy, or distracting.
 */
object AlvetakMotion {
    val EmphasizedDecelerate = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)
    val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0.0f, 1.0f, 1.0f)
    val StandardEasing = FastOutSlowInEasing

    fun <T> snappySpring() = spring<T>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMedium
    )

    fun <T> bouncySpring() = spring<T>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMedium
    )

    fun gentleSizeSpring() = spring<IntSize>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMedium
    )

    fun itemPlacementSpring() = spring<IntOffset>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMedium
    )

    /** Subtle horizontal drill-in (Accounts -> Register -> Sub-account). Zero scaling or size-clipping. */
    fun drillInTransition(): ContentTransform =
        ContentTransform(
            targetContentEnter = slideInHorizontally(
                animationSpec = tween(180, easing = EmphasizedDecelerate),
                initialOffsetX = { fullWidth -> (fullWidth * 0.05f).toInt() }
            ) + fadeIn(
                animationSpec = tween(150, easing = EmphasizedDecelerate)
            ),
            initialContentExit = slideOutHorizontally(
                animationSpec = tween(140, easing = EmphasizedAccelerate),
                targetOffsetX = { fullWidth -> -(fullWidth * 0.02f).toInt() }
            ) + fadeOut(
                animationSpec = tween(110, easing = FastOutLinearInEasing)
            ),
            sizeTransform = null
        )

    /** Subtle horizontal back navigation. Zero scaling or size-clipping. */
    fun drillOutTransition(): ContentTransform =
        ContentTransform(
            targetContentEnter = slideInHorizontally(
                animationSpec = tween(170, easing = EmphasizedDecelerate),
                initialOffsetX = { fullWidth -> -(fullWidth * 0.03f).toInt() }
            ) + fadeIn(
                animationSpec = tween(140, easing = EmphasizedDecelerate)
            ),
            initialContentExit = slideOutHorizontally(
                animationSpec = tween(140, easing = EmphasizedAccelerate),
                targetOffsetX = { fullWidth -> (fullWidth * 0.05f).toInt() }
            ) + fadeOut(
                animationSpec = tween(110, easing = FastOutLinearInEasing)
            ),
            sizeTransform = null
        )

    /** Calm vertical rise for full-screen Transaction Editor. Zero top-left size clip. */
    fun modalSlideUpTransition(): ContentTransform =
        ContentTransform(
            targetContentEnter = slideInVertically(
                animationSpec = tween(180, easing = EmphasizedDecelerate),
                initialOffsetY = { fullHeight -> (fullHeight * 0.05f).toInt() }
            ) + fadeIn(
                animationSpec = tween(140, easing = EmphasizedDecelerate)
            ),
            initialContentExit = fadeOut(
                animationSpec = tween(110, easing = FastOutLinearInEasing)
            ),
            targetContentZIndex = 1f,
            sizeTransform = null
        )

    /** Calm vertical dismiss for Transaction Editor — slides straight down cleanly over the screen below. */
    fun modalSlideDownTransition(): ContentTransform =
        ContentTransform(
            targetContentEnter = fadeIn(
                animationSpec = tween(140, easing = EmphasizedDecelerate)
            ),
            initialContentExit = slideOutVertically(
                animationSpec = tween(160, easing = EmphasizedAccelerate),
                targetOffsetY = { fullHeight -> (fullHeight * 0.06f).toInt() }
            ) + fadeOut(
                animationSpec = tween(130, easing = FastOutLinearInEasing)
            ),
            targetContentZIndex = -1f,
            sizeTransform = null
        )

    /** Crisp crossfade with minimal settle for top-level drawer/bottom-nav switches. */
    fun drawerDestinationTransition(): ContentTransform =
        ContentTransform(
            targetContentEnter = fadeIn(
                animationSpec = tween(150, easing = EmphasizedDecelerate)
            ),
            initialContentExit = fadeOut(
                animationSpec = tween(100, easing = FastOutLinearInEasing)
            ),
            sizeTransform = null
        )

    /** Understated directional whisper for tab & mode switches. */
    fun tabSlideTransition(forward: Boolean): ContentTransform {
        val dir = if (forward) 1 else -1
        return ContentTransform(
            targetContentEnter = slideInHorizontally(
                animationSpec = tween(160, easing = EmphasizedDecelerate),
                initialOffsetX = { fullWidth -> (fullWidth * 0.035f * dir).toInt() }
            ) + fadeIn(
                animationSpec = tween(140, easing = EmphasizedDecelerate)
            ),
            initialContentExit = slideOutHorizontally(
                animationSpec = tween(120, easing = EmphasizedAccelerate),
                targetOffsetX = { fullWidth -> -(fullWidth * 0.025f * dir).toInt() }
            ) + fadeOut(
                animationSpec = tween(90, easing = FastOutLinearInEasing)
            ),
            sizeTransform = null
        )
    }

    /** Clean crossfade between toolbar title and search input. */
    fun toolbarSwapTransition(toSearch: Boolean): ContentTransform =
        fadeIn(tween(140, easing = EmphasizedDecelerate)) togetherWith
            fadeOut(tween(90, easing = FastOutLinearInEasing))

    /** Clean crossfade for TopAppBar titles without vertical jumping. */
    fun titleSwapTransition(): ContentTransform =
        fadeIn(tween(140, easing = EmphasizedDecelerate)) togetherWith
            fadeOut(tween(90, easing = FastOutLinearInEasing))

    /** Smooth, calm expand/collapse for previews, split breakdowns, and banners. */
    fun panelExpandEnter(): EnterTransition =
        fadeIn(tween(140, easing = EmphasizedDecelerate)) +
            expandVertically(
                animationSpec = tween(170, easing = EmphasizedDecelerate),
                expandFrom = Alignment.Top
            )

    fun panelExpandExit(): ExitTransition =
        fadeOut(tween(100, easing = FastOutLinearInEasing)) +
            shrinkVertically(
                animationSpec = tween(140, easing = EmphasizedAccelerate),
                shrinkTowards = Alignment.Top
            )

    /** Clean bottom-anchored expand/collapse for calculator keyboards. */
    fun keyboardEnter(): EnterTransition =
        fadeIn(tween(120, easing = EmphasizedDecelerate)) +
            expandVertically(
                animationSpec = tween(170, easing = EmphasizedDecelerate),
                expandFrom = Alignment.Bottom
            )

    fun keyboardExit(): ExitTransition =
        fadeOut(tween(90, easing = FastOutLinearInEasing)) +
            shrinkVertically(
                animationSpec = tween(140, easing = EmphasizedAccelerate),
                shrinkTowards = Alignment.Bottom
            )
}

/**
 * Refined, barely perceptible tactile depress for compact interactive buttons & keycaps.
 * Critically damped (zero bounce) and clamped to >= 0.97f so controls feel solid, never rubbery.
 */
fun Modifier.tactilePress(
    pressedScale: Float = 0.98f,
    enabled: Boolean = true
): Modifier = composed {
    if (!enabled) return@composed this
    val refinedScale = pressedScale.coerceIn(0.97f, 0.995f)
    var isPressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isPressed) refinedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessHigh
        ),
        label = "tactilePressScale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(enabled) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                isPressed = true
                try {
                    waitForUpOrCancellation(pass = PointerEventPass.Initial)
                } finally {
                    isPressed = false
                }
            }
        }
}

/**
 * Composed toggle icon with a subtle critically-damped settle and smooth tint morph (zero overshoot).
 */
@Composable
fun BouncyToggleIcon(
    active: Boolean,
    activeIcon: ImageVector,
    inactiveIcon: ImageVector,
    activeTint: Color,
    inactiveTint: Color,
    contentDescription: String?,
    iconSize: Dp = 21.dp,
    modifier: Modifier = Modifier
) {
    val scaleAnim = remember { Animatable(1f) }
    var hasInitialized by remember { mutableStateOf(false) }

    LaunchedEffect(active) {
        if (!hasInitialized) {
            hasInitialized = true
        } else {
            scaleAnim.snapTo(0.92f)
            scaleAnim.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
        }
    }

    val tint by animateColorAsState(
        targetValue = if (active) activeTint else inactiveTint,
        animationSpec = tween(160),
        label = "toggleIconTint"
    )

    Icon(
        imageVector = if (active) activeIcon else inactiveIcon,
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier
            .size(iconSize)
            .graphicsLayer {
                scaleX = scaleAnim.value
                scaleY = scaleAnim.value
            }
    )
}

/**
 * Sleek dark-charcoal Alvetak Snackbar host with emerald feedback icon and optional action button.
 */
@Composable
fun AlvetakSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier
) {
    SnackbarHost(
        hostState = hostState,
        modifier = modifier
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) { data: SnackbarData ->
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerHighest,
            border = BorderStroke(1.dp, androidx.compose.material3.MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
            shadowElevation = 6.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = androidx.compose.material3.MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = data.visuals.message,
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                data.visuals.actionLabel?.let { actionLabel ->
                    TextButton(
                        onClick = { data.performAction() }
                    ) {
                        Text(
                            text = actionLabel,
                            color = androidx.compose.material3.MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }
    }
}

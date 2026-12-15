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
import androidx.compose.animation.scaleIn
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
    /** Official Material 3 / Android 14+ Emphasized Decelerate curve for buttery native transitions. */
    val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
    val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)
    val SnappyOut = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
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

    /**
     * Smooth Android-native Material 3 Shared-Axis-X push-in (250ms, 16% travel + gentle fade).
     * Matches GnuCash Pocket's native Activity transition feel with zero abrupt jump.
     */
    fun drillInTransition(): ContentTransform =
        ContentTransform(
            targetContentEnter = slideInHorizontally(
                animationSpec = tween(250, easing = EmphasizedDecelerate),
                initialOffsetX = { fullWidth -> (fullWidth * 0.16f).toInt() }
            ) + fadeIn(animationSpec = tween(140, easing = EmphasizedDecelerate)),
            initialContentExit = slideOutHorizontally(
                animationSpec = tween(220, easing = EmphasizedDecelerate),
                targetOffsetX = { fullWidth -> -(fullWidth * 0.05f).toInt() }
            ) + fadeOut(animationSpec = tween(110, easing = FastOutLinearInEasing)),
            targetContentZIndex = 1f,
            sizeTransform = null
        )

    /**
     * Smooth Android-native Material 3 Shared-Axis-X back-pop (220ms).
     */
    fun drillOutTransition(): ContentTransform =
        ContentTransform(
            targetContentEnter = slideInHorizontally(
                animationSpec = tween(220, easing = EmphasizedDecelerate),
                initialOffsetX = { fullWidth -> -(fullWidth * 0.08f).toInt() }
            ) + fadeIn(animationSpec = tween(130, easing = EmphasizedDecelerate)),
            initialContentExit = slideOutHorizontally(
                animationSpec = tween(220, easing = EmphasizedDecelerate),
                targetOffsetX = { fullWidth -> (fullWidth * 0.16f).toInt() }
            ) + fadeOut(animationSpec = tween(115, easing = FastOutLinearInEasing)),
            targetContentZIndex = -1f,
            sizeTransform = null
        )

    /** Smooth vertical Shared-Axis-Y rise for Transaction Editor / Smart Input (240ms, 8% lift). */
    fun modalSlideUpTransition(): ContentTransform =
        ContentTransform(
            targetContentEnter = slideInVertically(
                animationSpec = tween(240, easing = EmphasizedDecelerate),
                initialOffsetY = { fullHeight -> (fullHeight * 0.08f).toInt() }
            ) + fadeIn(animationSpec = tween(140, easing = EmphasizedDecelerate)),
            initialContentExit = fadeOut(animationSpec = tween(100, easing = FastOutLinearInEasing)),
            targetContentZIndex = 1f,
            sizeTransform = null
        )

    /** Smooth vertical Shared-Axis-Y dismiss for Transaction Editor / Smart Input (200ms). */
    fun modalSlideDownTransition(): ContentTransform =
        ContentTransform(
            targetContentEnter = fadeIn(animationSpec = tween(120, easing = EmphasizedDecelerate)),
            initialContentExit = slideOutVertically(
                animationSpec = tween(200, easing = EmphasizedDecelerate),
                targetOffsetY = { fullHeight -> (fullHeight * 0.08f).toInt() }
            ) + fadeOut(animationSpec = tween(110, easing = FastOutLinearInEasing)),
            targetContentZIndex = -1f,
            sizeTransform = null
        )

    /** Clean, weightless fade-glide for top-level drawer destination switches (200ms). */
    fun drawerDestinationTransition(): ContentTransform =
        ContentTransform(
            targetContentEnter = slideInHorizontally(
                animationSpec = tween(200, easing = EmphasizedDecelerate),
                initialOffsetX = { fullWidth -> (fullWidth * 0.05f).toInt() }
            ) + fadeIn(animationSpec = tween(130, easing = EmphasizedDecelerate)),
            initialContentExit = fadeOut(animationSpec = tween(90, easing = FastOutLinearInEasing)),
            targetContentZIndex = 1f,
            sizeTransform = null
        )

    /**
     * Smooth crossfade for Bottom Nav & Report Lens tabs (160ms fadeIn / 80ms fadeOut).
     */
    fun tabSlideTransition(forward: Boolean): ContentTransform =
        ContentTransform(
            targetContentEnter = fadeIn(animationSpec = tween(160, easing = EmphasizedDecelerate)),
            initialContentExit = fadeOut(animationSpec = tween(80, easing = FastOutLinearInEasing)),
            sizeTransform = null
        )

    /** Fast crossfade between toolbar title and search input. */
    fun toolbarSwapTransition(toSearch: Boolean): ContentTransform =
        fadeIn(tween(80, easing = EmphasizedDecelerate)) togetherWith
            fadeOut(tween(55, easing = FastOutLinearInEasing))

    /** Fast crossfade for TopAppBar titles without vertical jumping. */
    fun titleSwapTransition(): ContentTransform =
        fadeIn(tween(80, easing = EmphasizedDecelerate)) togetherWith
            fadeOut(tween(55, easing = FastOutLinearInEasing))

    /** Crisp expand/collapse for previews, split breakdowns, and banners. */
    fun panelExpandEnter(): EnterTransition =
        fadeIn(tween(85, easing = EmphasizedDecelerate)) +
            expandVertically(
                animationSpec = tween(105, easing = EmphasizedDecelerate),
                expandFrom = Alignment.Top
            )

    fun panelExpandExit(): ExitTransition =
        fadeOut(tween(65, easing = FastOutLinearInEasing)) +
            shrinkVertically(
                animationSpec = tween(90, easing = EmphasizedAccelerate),
                shrinkTowards = Alignment.Top
            )

    /** Snappy bottom-anchored expand/collapse for calculator keyboards. */
    fun keyboardEnter(): EnterTransition =
        fadeIn(tween(70, easing = EmphasizedDecelerate)) +
            expandVertically(
                animationSpec = tween(105, easing = EmphasizedDecelerate),
                expandFrom = Alignment.Bottom
            )

    fun keyboardExit(): ExitTransition =
        fadeOut(tween(60, easing = FastOutLinearInEasing)) +
            shrinkVertically(
                animationSpec = tween(90, easing = EmphasizedAccelerate),
                shrinkTowards = Alignment.Bottom
            )
}

/**
 * Zero-overhead pass-through so every control responds instantaneously with crisp native Material ripple
 * instead of delayed pointerInput / scale-shrink animations.
 */
fun Modifier.tactilePress(
    pressedScale: Float = 0.98f,
    enabled: Boolean = true
): Modifier = this

/**
 * Zero-overhead crisp toggle icon for hot scrolling lists (no per-row Animatable / LaunchedEffect allocations).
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
    Icon(
        imageVector = if (active) activeIcon else inactiveIcon,
        contentDescription = contentDescription,
        tint = if (active) activeTint else inactiveTint,
        modifier = modifier.size(iconSize)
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

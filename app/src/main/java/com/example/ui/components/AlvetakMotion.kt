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
import androidx.compose.animation.scaleOut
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
 * Centralized Material 3 Expressive Motion & Micro-Interaction tokens for Alvetak Ledger.
 * Fast, responsive, spring-driven choreography that stays crisp (160–280ms) and never blocks input.
 */
object AlvetakMotion {
    val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
    val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)
    val StandardEasing = FastOutSlowInEasing

    fun <T> snappySpring() = spring<T>(
        dampingRatio = 0.76f,
        stiffness = Spring.StiffnessMedium
    )

    fun <T> bouncySpring() = spring<T>(
        dampingRatio = 0.50f,
        stiffness = Spring.StiffnessMedium
    )

    fun gentleSizeSpring() = spring<IntSize>(
        dampingRatio = 0.86f,
        stiffness = Spring.StiffnessMediumLow
    )

    fun itemPlacementSpring() = spring<IntOffset>(
        dampingRatio = 0.82f,
        stiffness = Spring.StiffnessMediumLow
    )

    /** Shared-axis horizontal drill-in (e.g., Accounts -> Account Register -> Sub-account). */
    fun drillInTransition(): ContentTransform =
        (slideInHorizontally(
            animationSpec = tween(260, easing = EmphasizedDecelerate),
            initialOffsetX = { fullWidth -> (fullWidth * 0.22f).toInt() }
        ) + fadeIn(
            animationSpec = tween(200, easing = EmphasizedDecelerate)
        )) togetherWith (slideOutHorizontally(
            animationSpec = tween(220, easing = EmphasizedAccelerate),
            targetOffsetX = { fullWidth -> -(fullWidth * 0.08f).toInt() }
        ) + fadeOut(
            animationSpec = tween(160, easing = FastOutLinearInEasing)
        ) + scaleOut(
            animationSpec = tween(220, easing = EmphasizedAccelerate),
            targetScale = 0.97f
        ))

    /** Shared-axis horizontal pop/back navigation. */
    fun drillOutTransition(): ContentTransform =
        (slideInHorizontally(
            animationSpec = tween(240, easing = EmphasizedDecelerate),
            initialOffsetX = { fullWidth -> -(fullWidth * 0.10f).toInt() }
        ) + fadeIn(
            animationSpec = tween(200, easing = EmphasizedDecelerate)
        ) + scaleIn(
            animationSpec = tween(240, easing = EmphasizedDecelerate),
            initialScale = 0.97f
        )) togetherWith (slideOutHorizontally(
            animationSpec = tween(210, easing = EmphasizedAccelerate),
            targetOffsetX = { fullWidth -> (fullWidth * 0.26f).toInt() }
        ) + fadeOut(
            animationSpec = tween(150, easing = FastOutLinearInEasing)
        ))

    /** Bottom-up modal rise (e.g., opening Transaction Editor). */
    fun modalSlideUpTransition(): ContentTransform =
        (slideInVertically(
            animationSpec = tween(270, easing = EmphasizedDecelerate),
            initialOffsetY = { fullHeight -> (fullHeight * 0.14f).toInt() }
        ) + fadeIn(
            animationSpec = tween(190, easing = EmphasizedDecelerate)
        ) + scaleIn(
            animationSpec = tween(270, easing = EmphasizedDecelerate),
            initialScale = 0.97f
        )) togetherWith (fadeOut(
            animationSpec = tween(160, easing = FastOutLinearInEasing)
        ) + scaleOut(
            animationSpec = tween(220, easing = EmphasizedAccelerate),
            targetScale = 0.97f
        ))

    /** Smooth downward modal dismiss (closing Transaction Editor). */
    fun modalSlideDownTransition(): ContentTransform =
        (fadeIn(
            animationSpec = tween(210, easing = EmphasizedDecelerate)
        ) + scaleIn(
            animationSpec = tween(240, easing = EmphasizedDecelerate),
            initialScale = 0.97f
        )) togetherWith (slideOutVertically(
            animationSpec = tween(210, easing = EmphasizedAccelerate),
            targetOffsetY = { fullHeight -> (fullHeight * 0.16f).toInt() }
        ) + fadeOut(
            animationSpec = tween(160, easing = FastOutLinearInEasing)
        ))

    /** Top-level drawer destination switch: gentle vertical micro-glide + crisp crossfade. */
    fun drawerDestinationTransition(): ContentTransform =
        (fadeIn(
            animationSpec = tween(220, easing = EmphasizedDecelerate)
        ) + slideInVertically(
            animationSpec = tween(220, easing = EmphasizedDecelerate),
            initialOffsetY = { fullHeight -> (fullHeight * 0.03f).toInt().coerceIn(12, 36) }
        )) togetherWith (fadeOut(
            animationSpec = tween(130, easing = FastOutLinearInEasing)
        ))

    /** Directional horizontal slide for tab / segmented control switches. */
    fun tabSlideTransition(forward: Boolean): ContentTransform {
        val dir = if (forward) 1 else -1
        return (slideInHorizontally(
            animationSpec = tween(220, easing = EmphasizedDecelerate),
            initialOffsetX = { fullWidth -> (fullWidth * 0.14f * dir).toInt() }
        ) + fadeIn(
            animationSpec = tween(180, easing = EmphasizedDecelerate)
        )) togetherWith (slideOutHorizontally(
            animationSpec = tween(170, easing = EmphasizedAccelerate),
            targetOffsetX = { fullWidth -> -(fullWidth * 0.10f * dir).toInt() }
        ) + fadeOut(
            animationSpec = tween(130, easing = FastOutLinearInEasing)
        ))
    }

    /** Crisp toolbar title / search bar swap. */
    fun toolbarSwapTransition(toSearch: Boolean): ContentTransform {
        val dir = if (toSearch) 1 else -1
        return (fadeIn(tween(180, easing = EmphasizedDecelerate)) + slideInHorizontally(
            animationSpec = tween(210, easing = EmphasizedDecelerate),
            initialOffsetX = { (it * 0.08f * dir).toInt() }
        )) togetherWith (fadeOut(tween(120)) + slideOutHorizontally(
            animationSpec = tween(150),
            targetOffsetX = { -(it * 0.06f * dir).toInt() }
        ))
    }

    /** Smooth top-bar title crossfade with subtle vertical slide. */
    fun titleSwapTransition(): ContentTransform =
        (fadeIn(tween(190, easing = EmphasizedDecelerate)) + slideInVertically(
            animationSpec = tween(190, easing = EmphasizedDecelerate),
            initialOffsetY = { it / 3 }
        )) togetherWith (fadeOut(tween(120)) + slideOutVertically(
            animationSpec = tween(120),
            targetOffsetY = { -it / 4 }
        ))

    /** Fluid panel / card expand & collapse (previews, split details, suggestion strips). */
    fun panelExpandEnter(): EnterTransition =
        fadeIn(tween(180, easing = EmphasizedDecelerate)) +
            expandVertically(
                animationSpec = tween(220, easing = EmphasizedDecelerate),
                expandFrom = Alignment.Top
            )

    fun panelExpandExit(): ExitTransition =
        fadeOut(tween(130, easing = FastOutLinearInEasing)) +
            shrinkVertically(
                animationSpec = tween(180, easing = EmphasizedAccelerate),
                shrinkTowards = Alignment.Top
            )

    /** Bottom-anchored calculator keyboard entrance/exit. */
    fun keyboardEnter(): EnterTransition =
        fadeIn(tween(160, easing = EmphasizedDecelerate)) +
            expandVertically(
                animationSpec = tween(230, easing = EmphasizedDecelerate),
                expandFrom = Alignment.Bottom
            ) +
            slideInVertically(
                animationSpec = tween(230, easing = EmphasizedDecelerate),
                initialOffsetY = { it / 4 }
            )

    fun keyboardExit(): ExitTransition =
        fadeOut(tween(120, easing = FastOutLinearInEasing)) +
            shrinkVertically(
                animationSpec = tween(180, easing = EmphasizedAccelerate),
                shrinkTowards = Alignment.Bottom
            ) +
            slideOutVertically(
                animationSpec = tween(180, easing = EmphasizedAccelerate),
                targetOffsetY = { it / 5 }
            )
}

/**
 * Non-interfering tactile press-scale micro-interaction.
 * Uses [PointerEventPass.Initial] without consuming events so ripples, clicks, and scrolls
 * remain completely untouched while giving buttons, FABs, and keycaps a crisp physical squish.
 */
fun Modifier.tactilePress(
    pressedScale: Float = 0.95f,
    enabled: Boolean = true
): Modifier = composed {
    if (!enabled) return@composed this
    var isPressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = 0.58f,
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
 * Animated toggle icon with a spring pop bounce + smooth tint morph (ideal for Favorite hearts & stars).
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
            scaleAnim.snapTo(0.76f)
            scaleAnim.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.42f,
                    stiffness = Spring.StiffnessMedium
                )
            )
        }
    }

    val tint by animateColorAsState(
        targetValue = if (active) activeTint else inactiveTint,
        animationSpec = tween(200),
        label = "bouncyIconTint"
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
            color = GnuCashDarkCardElevated,
            border = BorderStroke(1.dp, GnuCashGreen.copy(alpha = 0.55f)),
            shadowElevation = 8.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = IncomeGreen,
                    modifier = Modifier.size(19.dp)
                )
                Text(
                    text = data.visuals.message,
                    color = Color(0xFFF2F2F2),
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
                            color = GnuCashOrange,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }
    }
}

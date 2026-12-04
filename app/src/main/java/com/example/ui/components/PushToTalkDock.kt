package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.VoiceCaptureState
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.ForestGreenPrimary
import com.example.ui.theme.ForestGreenSecondary
import com.example.ui.theme.GoldenCoin
import com.example.ui.theme.IncomeGreen
import kotlinx.coroutines.delay

/**
 * Thumb-ergonomic bottom Push-to-Talk dock:
 *   PUSH (hold) -> SPEAK -> RELEASE = DONE!
 * Also supports:
 * - Slide up while holding to cancel
 * - One-tap "Done" finish when launched hands-free from the Home Screen Widget
 * - Expandable compact keyboard note input
 * - One-thumb "Wake AI" shortcut button when memos are queued
 */
@Composable
fun PushToTalkDock(
    voiceState: VoiceCaptureState,
    isHandsFreeSession: Boolean,
    canWakeAi: Boolean,
    pendingMemosCount: Int,
    onCheckPermissionAndStart: () -> Boolean,
    onReleaseDone: () -> Unit,
    onCancelListening: () -> Unit,
    onClearSavedBanner: () -> Unit,
    onAddManualMemo: (String) -> Unit,
    onWakeAndProcess: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val cancelThresholdPx = with(density) { 72.dp.toPx() }

    var isPressed by remember { mutableStateOf(false) }
    var isCancellingByDrag by remember { mutableStateOf(false) }
    var showKeyboardInput by remember { mutableStateOf(false) }
    var manualText by remember { mutableStateOf("") }

    // Auto-dismiss the "Saved ✓" confirmation pill after 2.4s
    LaunchedEffect(voiceState.lastSavedText) {
        if (voiceState.lastSavedText != null) {
            delay(2400L)
            onClearSavedBanner()
        }
    }

    val pulseScale by animateFloatAsState(
        targetValue = when {
            isCancellingByDrag -> 0.94f
            voiceState.isListening -> 1.02f + (voiceState.rmsDb.coerceIn(0f, 12f) / 160f)
            isPressed -> 0.98f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 420f),
        label = "PttScale"
    )

    val pillBorderColor by animateColorAsState(
        targetValue = when {
            isCancellingByDrag -> ExpenseRed
            voiceState.isListening -> ExpenseRed
            else -> ForestGreenPrimary.copy(alpha = 0.3f)
        },
        label = "PttBorder"
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("push_to_talk_dock"),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 8.dp,
        shadowElevation = 10.dp,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 1. Live Speech Bubble / Saving / Saved Confirmation (floats above thumb!)
            AnimatedVisibility(
                visible = voiceState.isListening || voiceState.isFinalizing ||
                    voiceState.lastSavedText != null || voiceState.errorMessage != null,
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 }
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = when {
                        isCancellingByDrag -> ExpenseRed.copy(alpha = 0.14f)
                        voiceState.errorMessage != null -> MaterialTheme.colorScheme.errorContainer
                        voiceState.lastSavedText != null && !voiceState.isListening -> IncomeGreen.copy(alpha = 0.14f)
                        else -> ForestGreenPrimary.copy(alpha = 0.10f)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        when {
                            isCancellingByDrag -> {
                                Icon(Icons.Default.Close, contentDescription = null, tint = ExpenseRed, modifier = Modifier.size(18.dp))
                                Text(
                                    text = strings.cancel,
                                    color = ExpenseRed,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            voiceState.isFinalizing -> {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = ForestGreenPrimary
                                )
                                Text(
                                    text = if (voiceState.partialText.isNotBlank()) {
                                        "${strings.micSaving} “${voiceState.partialText}”"
                                    } else {
                                        strings.micSaving
                                    },
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = ForestGreenPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            voiceState.isListening -> {
                                // Live sound-reactive indicator dot
                                val barScale = 0.8f + (voiceState.rmsDb.coerceIn(0f, 12f) / 14f)
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .scale(barScale)
                                        .clip(CircleShape)
                                        .background(ExpenseRed)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (voiceState.partialText.isNotBlank()) {
                                            "“${voiceState.partialText}”"
                                        } else {
                                            strings.micListening
                                        },
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontStyle = if (voiceState.partialText.isNotBlank()) FontStyle.Italic else FontStyle.Normal
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (!isHandsFreeSession) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                Icons.Default.KeyboardArrowUp,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = strings.micSlideCancelHint,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                                if (isHandsFreeSession) {
                                    IconButton(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onCancelListening()
                                        },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = strings.cancel, tint = ExpenseRed)
                                    }
                                }
                            }
                            voiceState.errorMessage != null -> {
                                Text(
                                    text = voiceState.errorMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            voiceState.lastSavedText != null -> {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = IncomeGreen, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "${strings.micSavedToast} “${voiceState.lastSavedText}”",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = IncomeGreen,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // 2. Expandable Quick Keyboard Entry (stays tucked away until tapped)
            AnimatedVisibility(visible = showKeyboardInput || !voiceState.isAvailable) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = manualText,
                        onValueChange = { manualText = it },
                        placeholder = { Text(strings.quickNotePlaceholder, maxLines = 1, fontSize = 13.sp) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("voice_manual_input"),
                        shape = RoundedCornerShape(14.dp),
                        singleLine = true
                    )
                    FilledTonalButton(
                        onClick = {
                            if (manualText.isNotBlank()) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onAddManualMemo(manualText)
                                manualText = ""
                                showKeyboardInput = false
                            }
                        },
                        enabled = manualText.isNotBlank(),
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("add_voice_memo_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = strings.addNoteButton, modifier = Modifier.size(20.dp))
                    }
                }
            }

            // 3. Main Ergonomic Thumb Bar: [Keyboard]  [ PUSH · SPEAK · RELEASE ]  [Wake AI]
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Left thumb button: toggle manual text input
                FilledTonalIconButton(
                    onClick = { showKeyboardInput = !showKeyboardInput },
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("toggle_keyboard_input_button")
                ) {
                    Icon(
                        imageVector = if (showKeyboardInput) Icons.Default.Close else Icons.Default.Keyboard,
                        contentDescription = strings.typeInsteadLabel,
                        tint = ForestGreenPrimary
                    )
                }

                // Center HERO: Push · Speak · Release = Done Pill
                val pillBrush = when {
                    isCancellingByDrag -> Brush.horizontalGradient(listOf(Color(0xFFB71C1C), ExpenseRed))
                    voiceState.isListening -> Brush.horizontalGradient(listOf(ExpenseRed, Color(0xFFFF5252)))
                    else -> Brush.horizontalGradient(listOf(ForestGreenPrimary, ForestGreenSecondary))
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(58.dp)
                        .scale(pulseScale)
                        .clip(RoundedCornerShape(29.dp))
                        .background(pillBrush)
                        .pointerInput(isHandsFreeSession, voiceState.isListening, strings.language.bcp47) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val downY = down.position.y

                                // If already listening from Widget auto-start, a quick tap finishes & saves!
                                if (isHandsFreeSession && voiceState.isListening) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    do {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull() ?: break
                                    } while (change.pressed)
                                    onReleaseDone()
                                    return@awaitEachGesture
                                }

                                // Standard Push -> Speak -> Release = Done flow
                                isPressed = true
                                isCancellingByDrag = false
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)

                                val started = onCheckPermissionAndStart()
                                var cancelled = false

                                do {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull() ?: break
                                    if (started) {
                                        val dragUpDistance = downY - change.position.y
                                        val nowCancelling = dragUpDistance > cancelThresholdPx
                                        if (nowCancelling != cancelled) {
                                            cancelled = nowCancelling
                                            isCancellingByDrag = cancelled
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    }
                                    if (!change.pressed) break
                                } while (true)

                                isPressed = false
                                isCancellingByDrag = false

                                if (started) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (cancelled) {
                                        onCancelListening()
                                    } else {
                                        onReleaseDone()
                                    }
                                }
                            }
                        }
                        .testTag("voice_mic_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    ) {
                        Icon(
                            imageVector = when {
                                isCancellingByDrag -> Icons.Default.Close
                                isHandsFreeSession && voiceState.isListening -> Icons.Default.Check
                                else -> Icons.Default.Mic
                            },
                            contentDescription = strings.micHoldToSpeak,
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = when {
                                isCancellingByDrag -> strings.cancel
                                isHandsFreeSession && voiceState.isListening -> "${strings.micStop} ✓"
                                voiceState.isListening -> strings.micReleaseToSave
                                voiceState.isFinalizing -> strings.micSaving
                                else -> strings.micHoldToSpeak
                            },
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Right thumb button: Quick Wake AI shortcut when memos are queued & model is ready
                if (canWakeAi && pendingMemosCount > 0) {
                    BadgedBox(
                        badge = {
                            Badge(containerColor = GoldenCoin, contentColor = Color.Black) {
                                Text(pendingMemosCount.toString(), fontWeight = FontWeight.Bold)
                            }
                        }
                    ) {
                        Surface(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onWakeAndProcess()
                            },
                            shape = CircleShape,
                            color = ForestGreenPrimary.copy(alpha = 0.14f),
                            border = BorderStroke(1.5.dp, pillBorderColor),
                            modifier = Modifier
                                .size(52.dp)
                                .testTag("quick_wake_ai_thumb_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = strings.llmWakeAndProcess,
                                    tint = ForestGreenPrimary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

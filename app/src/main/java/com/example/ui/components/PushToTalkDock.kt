package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import com.example.ui.theme.DeepVaultBright
import com.example.ui.theme.DeepVaultDark
import com.example.ui.theme.DeepVaultMid
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.ForestGreenPrimary
import com.example.ui.theme.GoldShimmer
import com.example.ui.theme.GoldenCoin
import com.example.ui.theme.IncomeGreen
import kotlinx.coroutines.delay

/**
 * Reimagined Ergonomic Bottom Push-to-Talk Cockpit:
 *   PUSH (hold) -> SPEAK (with live animated acoustic bars) -> RELEASE = DONE!
 * Positioned directly in the natural one-handed thumb arc.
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

    LaunchedEffect(voiceState.lastSavedText) {
        if (voiceState.lastSavedText != null) {
            delay(2400L)
            onClearSavedBanner()
        }
    }

    val pulseScale by animateFloatAsState(
        targetValue = when {
            isCancellingByDrag -> 0.94f
            voiceState.isListening -> 1.025f + (voiceState.rmsDb.coerceIn(0f, 12f) / 150f)
            isPressed -> 0.97f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = 0.52f, stiffness = 420f),
        label = "PttScale"
    )

    val ringColor by animateColorAsState(
        targetValue = when {
            isCancellingByDrag -> ExpenseRed
            voiceState.isListening -> Color(0xFFFF6B6B)
            else -> GoldShimmer.copy(alpha = 0.55f)
        },
        label = "PttRingColor"
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("push_to_talk_dock"),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp,
        shadowElevation = 14.dp,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. Live Floating Speech Transcript / Saving / Saved Pill
            AnimatedVisibility(
                visible = voiceState.isListening || voiceState.isFinalizing ||
                    voiceState.lastSavedText != null || voiceState.errorMessage != null,
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 }
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = when {
                        isCancellingByDrag -> ExpenseRed.copy(alpha = 0.14f)
                        voiceState.errorMessage != null -> MaterialTheme.colorScheme.errorContainer
                        voiceState.lastSavedText != null && !voiceState.isListening -> IncomeGreen.copy(alpha = 0.14f)
                        else -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                    },
                    border = BorderStroke(
                        1.dp,
                        when {
                            isCancellingByDrag -> ExpenseRed.copy(alpha = 0.4f)
                            voiceState.lastSavedText != null && !voiceState.isListening -> IncomeGreen.copy(alpha = 0.35f)
                            else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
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
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = if (voiceState.partialText.isNotBlank()) {
                                        "${strings.micSaving} “${voiceState.partialText}”"
                                    } else {
                                        strings.micSaving
                                    },
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            voiceState.isListening -> {
                                LiveAcousticWaveform(rmsDb = voiceState.rmsDb)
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
                                        modifier = Modifier.size(40.dp)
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

            // 2. Expandable Quick Keyboard Entry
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
                        shape = RoundedCornerShape(16.dp),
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
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .height(54.dp)
                            .testTag("add_voice_memo_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = strings.addNoteButton, modifier = Modifier.size(20.dp))
                    }
                }
            }

            // 3. Ergonomic One-Thumb Bar: [Keyboard]  [ PUSH · SPEAK · RELEASE ]  [Wake AI]
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    onClick = { showKeyboardInput = !showKeyboardInput },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .size(54.dp)
                        .testTag("toggle_keyboard_input_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (showKeyboardInput) Icons.Default.Close else Icons.Default.Keyboard,
                            contentDescription = strings.typeInsteadLabel,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                // Center Tactile Hero Pill
                val pillBrush = when {
                    isCancellingByDrag -> Brush.horizontalGradient(listOf(Color(0xFF9E1F1D), ExpenseRed))
                    voiceState.isListening -> Brush.horizontalGradient(listOf(Color(0xFFC83E3B), Color(0xFFE85A4F)))
                    else -> Brush.horizontalGradient(listOf(DeepVaultDark, DeepVaultMid, DeepVaultBright))
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(60.dp)
                        .scale(pulseScale)
                        .clip(RoundedCornerShape(30.dp))
                        .background(pillBrush)
                        .border(1.4.dp, ringColor, RoundedCornerShape(30.dp))
                        .pointerInput(isHandsFreeSession, voiceState.isListening, strings.language.bcp47) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val downY = down.position.y

                                if (isHandsFreeSession && voiceState.isListening) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    do {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull() ?: break
                                    } while (change.pressed)
                                    onReleaseDone()
                                    return@awaitEachGesture
                                }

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
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(
                                    if (voiceState.isListening) Color.White.copy(alpha = 0.22f)
                                    else GoldShimmer.copy(alpha = 0.22f)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = when {
                                    isCancellingByDrag -> Icons.Default.Close
                                    isHandsFreeSession && voiceState.isListening -> Icons.Default.Check
                                    else -> Icons.Default.Mic
                                },
                                contentDescription = strings.micHoldToSpeak,
                                tint = if (voiceState.isListening) Color.White else GoldShimmer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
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

                // Right Thumb Orb: Wake AI shortcut with glowing golden badge
                if (canWakeAi && pendingMemosCount > 0) {
                    BadgedBox(
                        badge = {
                            Badge(containerColor = GoldenCoin, contentColor = Color(0xFF1F1400)) {
                                Text(pendingMemosCount.toString(), fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    ) {
                        Surface(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onWakeAndProcess()
                            },
                            shape = CircleShape,
                            color = GoldenCoin.copy(alpha = 0.16f),
                            border = BorderStroke(1.5.dp, GoldenCoin),
                            modifier = Modifier
                                .size(54.dp)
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

@Composable
private fun LiveAcousticWaveform(rmsDb: Float) {
    val level = (rmsDb.coerceIn(0f, 12f) / 12f)
    val multipliers = listOf(0.55f, 1.0f, 0.78f, 0.92f)
    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.height(22.dp)
    ) {
        multipliers.forEachIndexed { idx, mult ->
            val targetH by animateDpAsState(
                targetValue = (6f + (16f * level * mult)).dp,
                animationSpec = spring(dampingRatio = 0.5f, stiffness = 500f),
                label = "WaveBar$idx"
            )
            Box(
                modifier = Modifier
                    .width(3.5.dp)
                    .height(targetH)
                    .clip(RoundedCornerShape(2.dp))
                    .background(ExpenseRed)
            )
        }
    }
}

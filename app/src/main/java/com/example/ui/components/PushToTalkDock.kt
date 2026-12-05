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
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Mic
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.SmartParseResult
import com.example.ai.VoiceCaptureState
import com.example.model.Account
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.DeepVaultBright
import com.example.ui.theme.DeepVaultDark
import com.example.ui.theme.DeepVaultMid
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.ForestGreenPrimary
import com.example.ui.theme.GoldShimmer
import com.example.ui.theme.GoldenCoin
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.util.CurrencyUtils
import kotlinx.coroutines.delay

/**
 * Ergonomic Bottom Smart Entry Cockpit:
 *   - Push-to-Talk voice capture (hold -> speak -> release = instant parse)
 *   - Expandable Keyboard & Shorthand bar with 1-tap syntax chips (`@`, `->`, `+`, `#`, `>`, `//`)
 *     and real-time 0ms Live Parse Preview pill.
 */
@Composable
fun PushToTalkDock(
    voiceState: VoiceCaptureState,
    isHandsFreeSession: Boolean,
    accountMap: Map<String, Account> = emptyMap(),
    externalDraftText: String? = null,
    onExternalDraftConsumed: () -> Unit = {},
    onPreviewParse: (String) -> SmartParseResult? = { null },
    onCheckPermissionAndStart: () -> Boolean,
    onReleaseDone: () -> Unit,
    onCancelListening: () -> Unit,
    onClearSavedBanner: () -> Unit,
    onAddManualMemo: (String) -> Unit,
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

    LaunchedEffect(externalDraftText) {
        if (!externalDraftText.isNullOrBlank()) {
            manualText = externalDraftText
            showKeyboardInput = true
            onExternalDraftConsumed()
        }
    }

    LaunchedEffect(voiceState.lastSavedText) {
        if (voiceState.lastSavedText != null) {
            delay(2400L)
            onClearSavedBanner()
        }
    }

    val livePreview = remember(manualText, accountMap) {
        if (manualText.trim().length >= 3) onPreviewParse(manualText) else null
    }

    val submitManualText = {
        if (manualText.isNotBlank()) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onAddManualMemo(manualText)
            manualText = ""
            showKeyboardInput = false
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

            // 2. Expandable Quick Keyboard & Shorthand Syntax Bar
            AnimatedVisibility(visible = showKeyboardInput || !voiceState.isAvailable) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // 2a. Instant 0ms Live Parse Preview Pill
                    if (livePreview != null && livePreview.isSuccess) {
                        val proposals = livePreview.proposals
                        val totalsByCurrency = proposals
                            .groupBy { it.currencyCode }
                            .mapValues { (_, list) -> list.sumOf { it.amountCents } }
                        val totalText = totalsByCurrency.entries.joinToString(" + ") { (cur, cents) ->
                            CurrencyUtils.formatCents(cents, cur, strings.language.locale)
                        }
                        val flowSummary = if (proposals.size == 1) {
                            val p = proposals.first()
                            val fromName = accountMap[p.fromAccountId]?.name ?: "?"
                            val toName = accountMap[p.toAccountId]?.name ?: "?"
                            "$fromName ➔ $toName"
                        } else {
                            val countText = if (strings.language == AppLanguage.TURKISH) {
                                "${proposals.size} işlem"
                            } else {
                                "${proposals.size} items"
                            }
                            val targets = proposals.take(2).joinToString(", ") { p ->
                                accountMap[p.toAccountId]?.name ?: p.title
                            }
                            val more = if (proposals.size > 2) " +${proposals.size - 2}" else ""
                            "$countText · $targets$more"
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = IncomeGreen.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, IncomeGreen.copy(alpha = 0.32f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("live_parse_preview_pill")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Bolt,
                                        contentDescription = null,
                                        tint = IncomeGreen,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = flowSummary,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = totalText,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = IncomeGreen
                                )
                            }
                        }
                    }

                    // 2b. 1-Tap Shorthand Operator Chips
                    val syntaxTokens = listOf(
                        "@" to "@",
                        "->" to " -> ",
                        "+" to " + ",
                        "#" to "#",
                        ">" to ">",
                        "//" to " // "
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        syntaxTokens.forEach { (label, insertText) ->
                            Surface(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    manualText = if (
                                        manualText.isNotEmpty() &&
                                        !manualText.endsWith(" ") &&
                                        !insertText.startsWith(" ") &&
                                        label != ">"
                                    ) {
                                        "$manualText $insertText"
                                    } else {
                                        "$manualText$insertText"
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.testTag("syntax_chip_$label")
                            ) {
                                Text(
                                    text = label,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ForestGreenPrimary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    // 2c. Text Input + Instant Parse Submit Button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = manualText,
                            onValueChange = { manualText = it },
                            placeholder = {
                                Text(
                                    text = strings.quickNotePlaceholder,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontSize = 13.sp
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("voice_manual_input"),
                            shape = RoundedCornerShape(16.dp),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { submitManualText() })
                        )
                        FilledTonalButton(
                            onClick = submitManualText,
                            enabled = manualText.isNotBlank(),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("add_voice_memo_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Send,
                                contentDescription = strings.addNoteButton,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            // 3. Ergonomic One-Thumb Bar: [Keyboard]  [ PUSH · SPEAK · RELEASE ]
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    onClick = { showKeyboardInput = !showKeyboardInput },
                    shape = CircleShape,
                    color = if (showKeyboardInput) ForestGreenPrimary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(
                        1.dp,
                        if (showKeyboardInput) ForestGreenPrimary else MaterialTheme.colorScheme.outlineVariant
                    ),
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

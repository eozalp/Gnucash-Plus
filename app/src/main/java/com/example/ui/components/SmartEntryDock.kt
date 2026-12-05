package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.SpaceBar
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.InlineMathEvaluator
import com.example.ai.SmartParseResult
import com.example.ai.SmartSuggestion
import com.example.ai.SuggestionKind
import com.example.model.Account
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.DeepVaultBright
import com.example.ui.theme.DeepVaultDark
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.ForestGreenPrimary
import com.example.ui.theme.GoldShimmer
import com.example.ui.theme.GoldenCoin
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.util.CurrencyUtils

private data class OperatorChipSpec(
    val symbol: String,
    val insertText: String,
    val labelTr: String,
    val labelEn: String,
    val needsLeadingSpace: Boolean
)

private val OPERATOR_SPECS = listOf(
    OperatorChipSpec("@", "@", "Kaynak", "From", true),
    OperatorChipSpec("->", " -> ", "Akış", "Flow", false),
    OperatorChipSpec("#", "#", "Hedef", "To", true),
    OperatorChipSpec("+", " + ", "Ekle", "Split", false),
    OperatorChipSpec(">", ">", "Alt", "Path", false),
    OperatorChipSpec("//", " // ", "Not", "Note", false),
    OperatorChipSpec("<-", " <- ", "Ters", "Rev", false)
)

/**
 * Ergonomic, Keyboard-First Smart Entry Composer Cockpit:
 *   1. Rich Live Preview Card (inline math result chips + expandable multi-split breakdown)
 *   2. Context-Aware Autosuggestion & Autocomplete Strip (`@`, `#`, `>`, `->`, learned merchants)
 *   3. Always-Accessible Shorthand Operator Ribbon (`@`, `->`, `#`, `+`, `>`, `//`, `<-`)
 *   4. Cursor-Aware Input Field + 1-Tap Full Calculator Keyboard Toggle + Instant Submit
 *   5. Built-In Full Calculator Keyboard with inline math (`*`, `/`, `+`, `-`, `%`, `( )`, `00`, `=`)
 */
@Composable
fun SmartEntryDock(
    accountMap: Map<String, Account>,
    externalDraftText: String? = null,
    focusTrigger: Int = 0,
    onExternalDraftConsumed: () -> Unit = {},
    onPreviewParse: (String) -> SmartParseResult? = { null },
    onSuggest: (String, Int) -> List<SmartSuggestion> = { _, _ -> emptyList() },
    onSubmitEntry: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val isTurkish = strings.language == AppLanguage.TURKISH
    val haptic = LocalHapticFeedback.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }

    var inputValue by remember { mutableStateOf(TextFieldValue("")) }
    var showCalculator by remember { mutableStateOf(false) }
    var previewExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(externalDraftText) {
        if (!externalDraftText.isNullOrBlank()) {
            inputValue = TextFieldValue(
                text = externalDraftText,
                selection = TextRange(externalDraftText.length)
            )
            onExternalDraftConsumed()
        }
    }

    LaunchedEffect(focusTrigger) {
        if (focusTrigger > 0) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    val currentText = inputValue.text
    val cursorPos = inputValue.selection.end.coerceIn(0, currentText.length)

    val livePreview = remember(currentText, accountMap) {
        if (currentText.trim().length >= 2) onPreviewParse(currentText) else null
    }
    val activeMathAtCursor = remember(currentText, cursorPos) {
        InlineMathEvaluator.findActiveMathAtCursor(currentText, cursorPos)
    }
    val suggestions = remember(currentText, cursorPos, accountMap) {
        onSuggest(currentText, cursorPos)
    }

    fun replaceRangeAtCursor(start: Int, end: Int, insertion: String) {
        val safeStart = start.coerceIn(0, inputValue.text.length)
        val safeEnd = end.coerceIn(safeStart, inputValue.text.length)
        val newText = inputValue.text.substring(0, safeStart) + insertion + inputValue.text.substring(safeEnd)
        val newCursor = safeStart + insertion.length
        inputValue = TextFieldValue(text = newText, selection = TextRange(newCursor))
    }

    fun insertAtCursor(insertion: String) {
        val selStart = inputValue.selection.min.coerceIn(0, inputValue.text.length)
        val selEnd = inputValue.selection.max.coerceIn(selStart, inputValue.text.length)
        replaceRangeAtCursor(selStart, selEnd, insertion)
    }

    fun backspaceAtCursor() {
        val selStart = inputValue.selection.min.coerceIn(0, inputValue.text.length)
        val selEnd = inputValue.selection.max.coerceIn(selStart, inputValue.text.length)
        if (selStart != selEnd) {
            replaceRangeAtCursor(selStart, selEnd, "")
        } else if (selStart > 0) {
            replaceRangeAtCursor(selStart - 1, selStart, "")
        }
    }

    fun smartParenthesisInsert() {
        val before = inputValue.text.substring(0, cursorPos)
        val openCount = before.count { it == '(' }
        val closeCount = before.count { it == ')' }
        val lastNonSpace = before.trimEnd().lastOrNull()
        val toInsert = if (openCount > closeCount && lastNonSpace != null && (lastNonSpace.isDigit() || lastNonSpace == ')' || lastNonSpace == '%')) {
            ")"
        } else {
            "("
        }
        insertAtCursor(toInsert)
    }

    fun evaluateActiveMathInline() {
        val ev = activeMathAtCursor ?: return
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        replaceRangeAtCursor(ev.range.first, ev.range.last + 1, ev.formattedResult)
    }

    fun submitCurrent() {
        if (inputValue.text.isNotBlank()) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onSubmitEntry(inputValue.text.trim())
            inputValue = TextFieldValue("")
            previewExpanded = false
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("smart_entry_dock"),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 8.dp,
        shadowElevation = 16.dp,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 1. Live Interactive Parse & Inline Math Preview Card
            AnimatedVisibility(
                visible = currentText.trim().length >= 2 && (livePreview != null || activeMathAtCursor != null),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                LiveSmartPreviewCard(
                    preview = livePreview,
                    activeMath = activeMathAtCursor,
                    accountMap = accountMap,
                    expanded = previewExpanded,
                    isTurkish = isTurkish,
                    onToggleExpand = { previewExpanded = !previewExpanded },
                    onEvaluateMath = { evaluateActiveMathInline() }
                )
            }

            // 2. Context-Aware Autosuggestion & Autocomplete Strip
            AnimatedVisibility(
                visible = suggestions.isNotEmpty(),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .testTag("autosuggestion_strip"),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    suggestions.forEach { sug ->
                        SuggestionChipItem(
                            suggestion = sug,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                replaceRangeAtCursor(
                                    start = sug.replaceRange.first,
                                    end = sug.replaceRange.last + 1,
                                    insertion = sug.insertText
                                )
                            }
                        )
                    }
                }
            }

            // 3. Always-Accessible Shorthand Operator Ribbon
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .testTag("operator_ribbon"),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OPERATOR_SPECS.forEach { spec ->
                    Surface(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val beforeChar = inputValue.text.getOrNull(cursorPos - 1)
                            val prefixSpace = if (spec.needsLeadingSpace && beforeChar != null && !beforeChar.isWhitespace()) " " else ""
                            insertAtCursor(prefixSpace + spec.insertText)
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .testTag("syntax_chip_${spec.symbol}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = spec.symbol,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = ForestGreenPrimary
                            )
                            Text(
                                text = if (isTurkish) spec.labelTr else spec.labelEn,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // 4. Primary Ergonomic Composer Row: [Calculator Toggle] [Text Field] [Send]
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showCalculator = !showCalculator
                        if (showCalculator) {
                            keyboardController?.hide()
                        } else {
                            runCatching { focusRequester.requestFocus() }
                            keyboardController?.show()
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    color = if (showCalculator) ForestGreenPrimary else MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(
                        1.dp,
                        if (showCalculator) GoldShimmer.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("toggle_calculator_keyboard_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (showCalculator) Icons.Default.Keyboard else Icons.Default.Calculate,
                            contentDescription = if (isTurkish) "Hesap Makinesi Klavyesi" else "Calculator Keyboard",
                            tint = if (showCalculator) GoldShimmer else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = inputValue,
                    onValueChange = { inputValue = it },
                    placeholder = {
                        Text(
                            text = strings.quickNotePlaceholder,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 13.sp
                        )
                    },
                    trailingIcon = if (currentText.isNotEmpty()) {
                        {
                            IconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    inputValue = TextFieldValue("")
                                    previewExpanded = false
                                },
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("clear_smart_input_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = strings.cancel,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    } else null,
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester)
                        .onFocusChanged { state ->
                            if (state.isFocused && showCalculator) {
                                keyboardController?.hide()
                            }
                        }
                        .testTag("voice_manual_input"),
                    shape = RoundedCornerShape(16.dp),
                    maxLines = 3,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 14.sp
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ForestGreenPrimary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { submitCurrent() })
                )

                val canSubmit = currentText.isNotBlank()
                Surface(
                    onClick = { if (canSubmit) submitCurrent() },
                    enabled = canSubmit,
                    shape = RoundedCornerShape(16.dp),
                    color = Color.Transparent,
                    border = BorderStroke(
                        1.dp,
                        if (canSubmit) GoldShimmer.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("add_voice_memo_button")
                ) {
                    Box(
                        modifier = Modifier
                            .background(
                                if (canSubmit) {
                                    Brush.linearGradient(listOf(DeepVaultDark, DeepVaultBright))
                                } else {
                                    Brush.linearGradient(
                                        listOf(
                                            MaterialTheme.colorScheme.surfaceVariant,
                                            MaterialTheme.colorScheme.surfaceVariant
                                        )
                                    )
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = strings.addNoteButton,
                            tint = if (canSubmit) GoldShimmer else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
            }

            // 5. Built-In Full Calculator Keyboard (Inline Math + Currencies + 00)
            AnimatedVisibility(
                visible = showCalculator,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                InlineCalculatorKeyboard(
                    activeMath = activeMathAtCursor,
                    isTurkish = isTurkish,
                    onKey = { key ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        insertAtCursor(key)
                    },
                    onSmartParen = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        smartParenthesisInsert()
                    },
                    onBackspace = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        backspaceAtCursor()
                    },
                    onClear = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        val ev = activeMathAtCursor
                        if (ev != null) {
                            replaceRangeAtCursor(ev.range.first, ev.range.last + 1, "")
                        } else {
                            inputValue = TextFieldValue("")
                        }
                    },
                    onEvaluate = { evaluateActiveMathInline() }
                )
            }
        }
    }
}

@Composable
private fun LiveSmartPreviewCard(
    preview: SmartParseResult?,
    activeMath: com.example.ai.InlineMathEvaluation?,
    accountMap: Map<String, Account>,
    expanded: Boolean,
    isTurkish: Boolean,
    onToggleExpand: () -> Unit,
    onEvaluateMath: () -> Unit
) {
    val strings = LocalAppStrings.current
    val hasValidParse = preview != null && preview.isSuccess
    val mathList = preview?.mathEvaluations.orEmpty()
    val shownMath = activeMath ?: mathList.lastOrNull()

    val borderColor = if (hasValidParse) IncomeGreen.copy(alpha = 0.42f) else GoldenCoin.copy(alpha = 0.40f)
    val bgColor = if (hasValidParse) IncomeGreen.copy(alpha = 0.11f) else GoldenCoin.copy(alpha = 0.10f)

    Surface(
        onClick = {
            if (hasValidParse && (preview?.proposals?.size ?: 0) >= 2) {
                onToggleExpand()
            } else if (activeMath != null) {
                onEvaluateMath()
            }
        },
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("live_parse_preview_pill")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (hasValidParse) {
                val proposals = preview!!.proposals
                val totalsByCurrency = proposals
                    .groupBy { it.currencyCode }
                    .mapValues { (_, list) -> list.sumOf { it.amountCents } }
                val totalText = totalsByCurrency.entries.joinToString(" + ") { (cur, cents) ->
                    CurrencyUtils.formatCents(cents, cur, strings.language.locale)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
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
                            modifier = Modifier.size(16.dp)
                        )
                        if (proposals.size == 1) {
                            val p = proposals.first()
                            val fromName = accountMap[p.fromAccountId]?.name ?: "?"
                            val toName = accountMap[p.toAccountId]?.name ?: "?"
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "$fromName ➔ $toName",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (p.note.isNotBlank()) {
                                    Text(
                                        text = "// ${p.note}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        } else {
                            val countText = if (isTurkish) "${proposals.size} işlem" else "${proposals.size} splits"
                            val targets = proposals.take(2).joinToString(", ") { p ->
                                accountMap[p.toAccountId]?.name ?: p.title
                            }
                            val more = if (proposals.size > 2) " +${proposals.size - 2}" else ""
                            Text(
                                text = "$countText · $targets$more",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = null,
                                tint = IncomeGreen,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = totalText,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = IncomeGreen
                    )
                }

                // Inline Math Evaluation Pill(s) if user entered calculations like `3*450+80`
                if (shownMath != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Calculate,
                            contentDescription = null,
                            tint = GoldenCoin,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "${shownMath.expression} = ${shownMath.formattedResult}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = GoldenCoin,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Expandable per-split preview for multi-item entries
                if (expanded && proposals.size >= 2) {
                    HorizontalDivider(color = IncomeGreen.copy(alpha = 0.22f))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        proposals.forEach { p ->
                            val fromName = accountMap[p.fromAccountId]?.name ?: "?"
                            val toName = accountMap[p.toAccountId]?.name ?: "?"
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "$fromName ➔ $toName",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = CurrencyUtils.formatCents(p.amountCents, p.currencyCode, strings.language.locale),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = IncomeGreen
                                )
                            }
                        }
                    }
                }
            } else {
                // Not yet parseable (e.g. missing amount) or only math typed so far
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (shownMath != null) Icons.Default.Calculate else Icons.Default.Bolt,
                            contentDescription = null,
                            tint = GoldenCoin,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = when {
                                shownMath != null -> "${shownMath.expression} = ${shownMath.formattedResult}"
                                isTurkish -> "Tutar ekleyin (ör. 450 veya 3*150)"
                                else -> "Add amount (e.g. 450 or 3*150)"
                            },
                            fontFamily = if (shownMath != null) JetBrainsMonoFontFamily else null,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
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
private fun SuggestionChipItem(
    suggestion: SmartSuggestion,
    onClick: () -> Unit
) {
    val accent = when (suggestion.kind) {
        SuggestionKind.SOURCE_ACCOUNT -> ForestGreenPrimary
        SuggestionKind.TARGET_ACCOUNT -> IncomeGreen
        SuggestionKind.FOLDER_DRILLDOWN -> GoldenCoin
        SuggestionKind.MERCHANT_RULE -> GoldenCoin
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.13f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.38f)),
        modifier = Modifier
            .heightIn(min = 40.dp)
            .testTag("suggestion_${suggestion.id}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (suggestion.kind == SuggestionKind.FOLDER_DRILLDOWN) {
                Icon(
                    imageVector = Icons.Default.Folder,
                    contentDescription = null,
                    tint = GoldenCoin,
                    modifier = Modifier.size(14.dp)
                )
            }
            Column {
                Text(
                    text = suggestion.label,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (suggestion.subtitle.isNotBlank()) {
                    Text(
                        text = suggestion.subtitle,
                        fontSize = 9.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun InlineCalculatorKeyboard(
    activeMath: com.example.ai.InlineMathEvaluation?,
    isTurkish: Boolean,
    onKey: (String) -> Unit,
    onSmartParen: () -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onEvaluate: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("inline_calculator_keyboard")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Top Utility Bar: Currencies + Space + Live `= Result` Collapse Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf("₺" to "₺ ", "$" to "$ ", "€" to "€ ", "£" to "£ ").forEach { (sym, ins) ->
                    Surface(
                        onClick = { onKey(ins) },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .height(38.dp)
                            .width(42.dp)
                            .testTag("calc_cur_$sym")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = sym,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = GoldenCoin
                            )
                        }
                    }
                }

                Surface(
                    onClick = { onKey(" ") },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .height(38.dp)
                        .weight(1f)
                        .testTag("calc_space_key")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SpaceBar,
                            contentDescription = if (isTurkish) "Boşluk" else "Space",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Surface(
                    onClick = { if (activeMath != null) onEvaluate() },
                    enabled = activeMath != null,
                    shape = RoundedCornerShape(10.dp),
                    color = if (activeMath != null) ForestGreenPrimary else MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                    border = BorderStroke(
                        1.dp,
                        if (activeMath != null) GoldShimmer.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .height(38.dp)
                        .testTag("calc_eval_button")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    ) {
                        Text(
                            text = if (activeMath != null) "= ${activeMath.formattedResult}" else "=",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp,
                            color = if (activeMath != null) Color.White else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            maxLines = 1
                        )
                    }
                }
            }

            // 4×5 Ergonomic Full Calculator Grid
            val rows = listOf(
                listOf("AC", "()", "%", "÷"),
                listOf("7", "8", "9", "×"),
                listOf("4", "5", "6", "−"),
                listOf("1", "2", "3", "+"),
                listOf("00", "0", ".", "DEL")
            )

            rows.forEach { rowKeys ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    rowKeys.forEach { key ->
                        val isOperator = key in setOf("÷", "×", "−", "+", "%", "()")
                        val isDanger = key == "AC"
                        val isBackspace = key == "DEL"

                        val bg = when {
                            isDanger -> ExpenseRed.copy(alpha = 0.14f)
                            isOperator -> ForestGreenPrimary.copy(alpha = 0.16f)
                            isBackspace -> GoldenCoin.copy(alpha = 0.16f)
                            else -> MaterialTheme.colorScheme.surface
                        }
                        val border = when {
                            isDanger -> ExpenseRed.copy(alpha = 0.35f)
                            isOperator -> ForestGreenPrimary.copy(alpha = 0.38f)
                            isBackspace -> GoldenCoin.copy(alpha = 0.42f)
                            else -> MaterialTheme.colorScheme.outlineVariant
                        }
                        val fg = when {
                            isDanger -> ExpenseRed
                            isOperator -> ForestGreenPrimary
                            isBackspace -> GoldenCoin
                            else -> MaterialTheme.colorScheme.onSurface
                        }

                        Surface(
                            onClick = {
                                when (key) {
                                    "AC" -> onClear()
                                    "()" -> onSmartParen()
                                    "DEL" -> onBackspace()
                                    "÷" -> onKey("/")
                                    "×" -> onKey("*")
                                    "−" -> onKey("-")
                                    else -> onKey(key)
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = bg,
                            border = BorderStroke(1.dp, border),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .testTag("calc_key_$key")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (isBackspace) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Backspace,
                                        contentDescription = if (isTurkish) "Sil" else "Backspace",
                                        tint = fg,
                                        modifier = Modifier.size(20.dp)
                                    )
                                } else {
                                    Text(
                                        text = key,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = if (key == "AC" || key == "()" || key == "00") 15.sp else 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = fg
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

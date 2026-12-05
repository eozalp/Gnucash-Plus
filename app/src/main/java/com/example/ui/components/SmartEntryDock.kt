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
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.SpaceBar
import androidx.compose.material.icons.filled.SwapHoriz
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
import com.example.ai.InlineMathEvaluation
import com.example.ai.InlineMathEvaluator
import com.example.ai.SmartAutocompleteResult
import com.example.ai.SmartParseResult
import com.example.ai.SmartSuggestion
import com.example.ai.SuggestionKind
import com.example.model.Account
import com.example.model.AccountType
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

private enum class OperatorTone { SOURCE, TARGET, FLOW, DATE, NOTE }

private data class OperatorChipSpec(
    val symbol: String,
    val insertText: String,
    val labelTr: String,
    val labelEn: String,
    val needsLeadingSpace: Boolean,
    val tone: OperatorTone
)

private val OPERATOR_SPECS = listOf(
    OperatorChipSpec("@", "@", "Kaynak", "From", true, OperatorTone.SOURCE),
    OperatorChipSpec("->", " -> ", "Akış", "Flow", false, OperatorTone.FLOW),
    OperatorChipSpec("#", "#", "Hedef", "To", true, OperatorTone.TARGET),
    OperatorChipSpec("+", " + ", "Böl", "Split", false, OperatorTone.FLOW),
    OperatorChipSpec(">", ">", "Alt", "Path", false, OperatorTone.FLOW),
    OperatorChipSpec("?", "? ", "Kalan", "Rest", true, OperatorTone.FLOW),
    OperatorChipSpec("^", "^", "Tarih", "Date", true, OperatorTone.DATE),
    OperatorChipSpec("//", " // ", "Not", "Note", false, OperatorTone.NOTE),
    OperatorChipSpec("<-", " <- ", "Ters", "Rev", false, OperatorTone.FLOW)
)

private enum class PreviewPickerMode { NONE, SOURCE, TARGET, DATE }

/**
 * Ergonomic, Keyboard-First Smart Entry Composer Cockpit:
 *   1. Interactive Live Preview Card (tappable From/To account switchers, 1-tap `⇄` flow swap,
 *      date selector, inline math collapse, and multi-split percentage breakdown)
 *   2. Context-Guided Autosuggestion & Autocomplete Strip (`@`, `#`, `>`, `->`, `^date`, learned merchants)
 *   3. Color-Coded Shorthand Operator Ribbon (`@`, `->`, `#`, `+`, `>`, `?`, `^`, `//`, `<-`)
 *   4. Real-Time Syntax-Highlighted Input Field + 1-Tap Full Calculator Keyboard Toggle + Instant Submit
 *   5. Built-In Full Calculator Keyboard with inline math (`*`, `/`, `+`, `-`, `%`, `( )`, `00`, `=`)
 */
@Composable
fun SmartEntryDock(
    accountMap: Map<String, Account>,
    externalDraftText: String? = null,
    focusTrigger: Int = 0,
    onExternalDraftConsumed: () -> Unit = {},
    onPreviewParse: (String) -> SmartParseResult? = { null },
    onSuggest: (String, Int) -> SmartAutocompleteResult = { _, _ -> SmartAutocompleteResult() },
    onSubmitEntry: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val isTurkish = strings.language == AppLanguage.TURKISH
    val haptic = LocalHapticFeedback.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }

    val dateAccent = MaterialTheme.colorScheme.tertiary
    val noteAccent = MaterialTheme.colorScheme.onSurfaceVariant
    val syntaxVisualTransformation = remember(dateAccent, noteAccent) {
        SmartSyntaxVisualTransformation(
            sourceColor = ForestGreenPrimary,
            targetColor = IncomeGreen,
            operatorColor = GoldenCoin,
            dateColor = dateAccent,
            noteColor = noteAccent
        )
    }

    var inputValue by remember { mutableStateOf(TextFieldValue("")) }
    var showCalculator by remember { mutableStateOf(false) }
    var previewExpanded by remember { mutableStateOf(false) }
    var activePickerMode by remember { mutableStateOf(PreviewPickerMode.NONE) }

    LaunchedEffect(externalDraftText) {
        if (!externalDraftText.isNullOrBlank()) {
            inputValue = TextFieldValue(
                text = externalDraftText,
                selection = TextRange(externalDraftText.length)
            )
            activePickerMode = PreviewPickerMode.NONE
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
    val autocompleteResult = remember(currentText, cursorPos, accountMap) {
        onSuggest(currentText, cursorPos)
    }

    // Reset inline preview picker when input clears
    LaunchedEffect(currentText.isBlank()) {
        if (currentText.isBlank()) {
            activePickerMode = PreviewPickerMode.NONE
            previewExpanded = false
        }
    }

    fun setFullText(updated: String) {
        inputValue = TextFieldValue(text = updated, selection = TextRange(updated.length))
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
        val ev = activeMathAtCursor ?: livePreview?.mathEvaluations?.lastOrNull() ?: return
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        replaceRangeAtCursor(ev.range.first, ev.range.last + 1, ev.formattedResult)
    }

    fun submitCurrent() {
        if (inputValue.text.isNotBlank()) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onSubmitEntry(inputValue.text.trim())
            inputValue = TextFieldValue("")
            previewExpanded = false
            activePickerMode = PreviewPickerMode.NONE
        }
    }

    // Quick-pick pools for the interactive preview account switcher
    val quickSourceAccounts = remember(accountMap) {
        accountMap.values
            .filter { !it.isPlaceholder && !it.isHidden && (it.type == AccountType.ASSET || it.type == AccountType.LIABILITY) }
            .sortedBy { it.name }
            .take(12)
    }
    val quickTargetAccounts = remember(accountMap) {
        accountMap.values
            .filter { !it.isPlaceholder && !it.isHidden }
            .sortedWith(
                compareBy<Account> {
                    when (it.type) {
                        AccountType.EXPENSE -> 0
                        AccountType.ASSET -> 1
                        AccountType.INCOME -> 2
                        AccountType.LIABILITY -> 3
                        AccountType.EQUITY -> 4
                    }
                }.thenBy { it.name }
            )
            .take(16)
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
            // 1. Interactive Live Preview Card (Tap From/To to switch, Swap `⇄`, Date `^`, Math `=`)
            AnimatedVisibility(
                visible = currentText.trim().length >= 2 && (livePreview != null || activeMathAtCursor != null),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                LiveSmartPreviewCard(
                    preview = livePreview,
                    activeMath = activeMathAtCursor,
                    accountMap = accountMap,
                    quickSources = quickSourceAccounts,
                    quickTargets = quickTargetAccounts,
                    pickerMode = activePickerMode,
                    expanded = previewExpanded,
                    isTurkish = isTurkish,
                    onToggleExpand = { previewExpanded = !previewExpanded },
                    onTogglePicker = { mode ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        activePickerMode = if (activePickerMode == mode) PreviewPickerMode.NONE else mode
                    },
                    onPickSourceAccount = { acc ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        setFullText(SmartSyntaxEditor.replaceSourceAccount(currentText, acc.name))
                        activePickerMode = PreviewPickerMode.NONE
                    },
                    onPickTargetAccount = { acc ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        setFullText(SmartSyntaxEditor.replaceTargetAccount(currentText, acc.name))
                        activePickerMode = PreviewPickerMode.NONE
                    },
                    onSwapFlow = { fromName, toName ->
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        setFullText(SmartSyntaxEditor.swapFlowDirection(currentText, fromName, toName))
                        activePickerMode = PreviewPickerMode.NONE
                    },
                    onPickDateToken = { token ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        setFullText(SmartSyntaxEditor.setDateSigil(currentText, token))
                        activePickerMode = PreviewPickerMode.NONE
                    },
                    onEvaluateMath = { evaluateActiveMathInline() }
                )
            }

            // 2. Context-Guided Autosuggestion & Autocomplete Strip
            AnimatedVisibility(
                visible = autocompleteResult.suggestions.isNotEmpty(),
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
                    if (autocompleteResult.contextLabel.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Text(
                                text = autocompleteResult.contextLabel,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                maxLines = 1
                            )
                        }
                    }

                    autocompleteResult.suggestions.forEach { sug ->
                        SuggestionChipItem(
                            suggestion = sug,
                            dateAccent = dateAccent,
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

            // 3. Always-Accessible Color-Coded Shorthand Operator Ribbon
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .testTag("operator_ribbon"),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OPERATOR_SPECS.forEach { spec ->
                    val symbolColor = when (spec.tone) {
                        OperatorTone.SOURCE -> ForestGreenPrimary
                        OperatorTone.TARGET -> IncomeGreen
                        OperatorTone.FLOW -> GoldenCoin
                        OperatorTone.DATE -> dateAccent
                        OperatorTone.NOTE -> noteAccent
                    }
                    Surface(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val beforeChar = inputValue.text.getOrNull(cursorPos - 1)
                            val prefixSpace = if (spec.needsLeadingSpace && beforeChar != null && !beforeChar.isWhitespace()) " " else ""
                            insertAtCursor(prefixSpace + spec.insertText)
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, symbolColor.copy(alpha = 0.28f)),
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .testTag("syntax_chip_${spec.symbol}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = spec.symbol,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = symbolColor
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

            // 4. Primary Ergonomic Composer Row: [Calculator Toggle] [Syntax-Highlighted Field] [Send]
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
                    visualTransformation = syntaxVisualTransformation,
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
                                    activePickerMode = PreviewPickerMode.NONE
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

            // 5. Built-In Full Calculator Keyboard (Inline Math + Currencies + 00 + ?)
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
    activeMath: InlineMathEvaluation?,
    accountMap: Map<String, Account>,
    quickSources: List<Account>,
    quickTargets: List<Account>,
    pickerMode: PreviewPickerMode,
    expanded: Boolean,
    isTurkish: Boolean,
    onToggleExpand: () -> Unit,
    onTogglePicker: (PreviewPickerMode) -> Unit,
    onPickSourceAccount: (Account) -> Unit,
    onPickTargetAccount: (Account) -> Unit,
    onSwapFlow: (String?, String?) -> Unit,
    onPickDateToken: (String?) -> Unit,
    onEvaluateMath: () -> Unit
) {
    val strings = LocalAppStrings.current
    val hasValidParse = preview != null && preview.isSuccess
    val mathList = preview?.mathEvaluations.orEmpty()
    val shownMath = activeMath ?: mathList.lastOrNull()
    val dateAccent = MaterialTheme.colorScheme.tertiary

    val avgConfidence = if (hasValidParse) {
        preview!!.proposals.map { it.confidence }.average().toFloat()
    } else 0f
    val highConfidence = avgConfidence >= 0.85f

    val borderColor = when {
        !hasValidParse -> GoldenCoin.copy(alpha = 0.40f)
        highConfidence -> IncomeGreen.copy(alpha = 0.45f)
        else -> GoldenCoin.copy(alpha = 0.50f)
    }
    val bgColor = when {
        !hasValidParse -> GoldenCoin.copy(alpha = 0.10f)
        highConfidence -> IncomeGreen.copy(alpha = 0.10f)
        else -> GoldenCoin.copy(alpha = 0.10f)
    }

    Surface(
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

                // Top Row: Interactive Account Flow Pills (for 1 item) OR Multi-Split Header + Total
                if (proposals.size == 1) {
                    val p = proposals.first()
                    val fromAcc = accountMap[p.fromAccountId]
                    val toAcc = accountMap[p.toAccountId]
                    val fromName = fromAcc?.name ?: "?"
                    val toName = toAcc?.name ?: "?"

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        // Interactive FROM Account Pill
                        Surface(
                            onClick = { onTogglePicker(PreviewPickerMode.SOURCE) },
                            shape = RoundedCornerShape(9.dp),
                            color = if (pickerMode == PreviewPickerMode.SOURCE) {
                                ForestGreenPrimary.copy(alpha = 0.28f)
                            } else {
                                ForestGreenPrimary.copy(alpha = 0.14f)
                            },
                            border = BorderStroke(1.dp, ForestGreenPrimary.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .testTag("preview_pick_source_pill")
                        ) {
                            Text(
                                text = "@$fromName ▾",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                            )
                        }

                        // 1-Tap Swap Direction Button
                        Surface(
                            onClick = { onSwapFlow(fromName, toName) },
                            shape = RoundedCornerShape(8.dp),
                            color = GoldenCoin.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, GoldenCoin.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .size(26.dp)
                                .testTag("preview_swap_direction_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.SwapHoriz,
                                    contentDescription = if (isTurkish) "Yönü Değiştir" else "Swap Flow",
                                    tint = GoldenCoin,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        // Interactive TO Account Pill
                        Surface(
                            onClick = { onTogglePicker(PreviewPickerMode.TARGET) },
                            shape = RoundedCornerShape(9.dp),
                            color = if (pickerMode == PreviewPickerMode.TARGET) {
                                IncomeGreen.copy(alpha = 0.28f)
                            } else {
                                IncomeGreen.copy(alpha = 0.14f)
                            },
                            border = BorderStroke(1.dp, IncomeGreen.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .testTag("preview_pick_target_pill")
                        ) {
                            Text(
                                text = "#$toName ▾",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                            )
                        }

                        Spacer(modifier = Modifier.weight(0.15f))

                        Text(
                            text = totalText,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = IncomeGreen,
                            maxLines = 1
                        )
                    }
                } else {
                    // Multi-Split Header Row (tappable to expand/collapse)
                    Surface(
                        onClick = onToggleExpand,
                        color = Color.Transparent,
                        modifier = Modifier.fillMaxWidth()
                    ) {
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
                                val countText = if (isTurkish) "${proposals.size} bölünmüş işlem" else "${proposals.size} split legs"
                                Text(
                                    text = countText,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Icon(
                                    imageVector = if (expanded || proposals.size <= 3) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = null,
                                    tint = IncomeGreen,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = totalText,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = IncomeGreen
                            )
                        }
                    }
                }

                // Meta Pills Row: Confidence Badge + Interactive Date Pill + Optional Math Collapse Pill + Note
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Confidence indicator
                    val confPct = (avgConfidence * 100).toInt()
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (highConfidence) IncomeGreen.copy(alpha = 0.16f) else GoldenCoin.copy(alpha = 0.20f)
                    ) {
                        Text(
                            text = if (highConfidence) "✓ $confPct%" else "⚠ $confPct%",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (highConfidence) IncomeGreen else GoldenCoin,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }

                    // Interactive Date Pill (`^bugün` / `^dün` / custom)
                    val dateText = preview.resolvedDate?.label(strings.language)
                        ?: if (isTurkish) "Bugün" else "Today"
                    Surface(
                        onClick = { onTogglePicker(PreviewPickerMode.DATE) },
                        shape = RoundedCornerShape(8.dp),
                        color = if (preview.resolvedDate != null || pickerMode == PreviewPickerMode.DATE) {
                            dateAccent.copy(alpha = 0.20f)
                        } else {
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)
                        },
                        border = BorderStroke(1.dp, dateAccent.copy(alpha = 0.35f)),
                        modifier = Modifier.testTag("preview_date_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CalendarToday,
                                contentDescription = null,
                                tint = dateAccent,
                                modifier = Modifier.size(10.dp)
                            )
                            Text(
                                text = dateText,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    // Tappable Inline Math Pill (`3x450+80 = 1430`)
                    if (shownMath != null) {
                        Surface(
                            onClick = onEvaluateMath,
                            shape = RoundedCornerShape(8.dp),
                            color = GoldenCoin.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, GoldenCoin.copy(alpha = 0.42f)),
                            modifier = Modifier.testTag("preview_math_collapse_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Calculate,
                                    contentDescription = null,
                                    tint = GoldenCoin,
                                    modifier = Modifier.size(11.dp)
                                )
                                Text(
                                    text = "${shownMath.expression} = ${shownMath.formattedResult}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = GoldenCoin
                                )
                            }
                        }
                    }

                    val noteText = proposals.firstOrNull()?.note.orEmpty()
                    if (noteText.isNotBlank()) {
                        Text(
                            text = "// $noteText",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Inline Quick Picker Drawer (when user taps From, To, or Date pill in Live Preview!)
                AnimatedVisibility(visible = pickerMode != PreviewPickerMode.NONE) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        when (pickerMode) {
                            PreviewPickerMode.SOURCE -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    quickSources.forEach { acc ->
                                        Surface(
                                            onClick = { onPickSourceAccount(acc) },
                                            shape = RoundedCornerShape(9.dp),
                                            color = ForestGreenPrimary.copy(alpha = 0.16f),
                                            border = BorderStroke(1.dp, ForestGreenPrimary.copy(alpha = 0.42f))
                                        ) {
                                            Text(
                                                text = "@${acc.name}",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            PreviewPickerMode.TARGET -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    quickTargets.forEach { acc ->
                                        Surface(
                                            onClick = { onPickTargetAccount(acc) },
                                            shape = RoundedCornerShape(9.dp),
                                            color = IncomeGreen.copy(alpha = 0.16f),
                                            border = BorderStroke(1.dp, IncomeGreen.copy(alpha = 0.42f))
                                        ) {
                                            Text(
                                                text = "#${acc.name}",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            PreviewPickerMode.DATE -> {
                                val presets = if (isTurkish) {
                                    listOf(null to "Bugün", "^dün" to "Dün", "^-2g" to "-2 Gün", "^-3g" to "-3 Gün", "^-7g" to "-1 Hafta")
                                } else {
                                    listOf(null to "Today", "^yesterday" to "Yesterday", "^-2d" to "-2 Days", "^-3d" to "-3 Days", "^-7d" to "-1 Week")
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    presets.forEach { (tok, label) ->
                                        Surface(
                                            onClick = { onPickDateToken(tok) },
                                            shape = RoundedCornerShape(9.dp),
                                            color = dateAccent.copy(alpha = 0.16f),
                                            border = BorderStroke(1.dp, dateAccent.copy(alpha = 0.42f))
                                        ) {
                                            Text(
                                                text = label,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            PreviewPickerMode.NONE -> Unit
                        }
                    }
                }

                // Multi-Split Legs Breakdown (auto-visible for 2–3 splits, expandable for 4+)
                val showLegs = proposals.size >= 2 && (proposals.size <= 3 || expanded)
                if (showLegs) {
                    val grandSumCents = proposals.sumOf { it.amountCents }.coerceAtLeast(1L)
                    HorizontalDivider(color = IncomeGreen.copy(alpha = 0.22f))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        proposals.forEach { p ->
                            val fromName = accountMap[p.fromAccountId]?.name ?: "?"
                            val toName = accountMap[p.toAccountId]?.name ?: "?"
                            val pct = ((p.amountCents * 100.0) / grandSumCents).toInt()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "$fromName ➔ $toName",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "$pct%",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
                                isTurkish -> "Tutar ekleyin (ör. 450, 3x150 veya ? kalan)"
                                else -> "Add amount (e.g. 450, 3x150 or ? rest)"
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
    dateAccent: Color,
    onClick: () -> Unit
) {
    val accent = when (suggestion.kind) {
        SuggestionKind.SOURCE_ACCOUNT -> ForestGreenPrimary
        SuggestionKind.TARGET_ACCOUNT -> IncomeGreen
        SuggestionKind.FOLDER_DRILLDOWN -> GoldenCoin
        SuggestionKind.MERCHANT_RULE -> GoldenCoin
        SuggestionKind.DATE_SHORTCUT -> dateAccent
        SuggestionKind.ACTION_HINT -> GoldenCoin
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
            when (suggestion.kind) {
                SuggestionKind.FOLDER_DRILLDOWN -> Icon(
                    imageVector = Icons.Default.Folder,
                    contentDescription = null,
                    tint = GoldenCoin,
                    modifier = Modifier.size(14.dp)
                )
                SuggestionKind.DATE_SHORTCUT -> Icon(
                    imageVector = Icons.Default.CalendarToday,
                    contentDescription = null,
                    tint = dateAccent,
                    modifier = Modifier.size(13.dp)
                )
                else -> Unit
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
    activeMath: InlineMathEvaluation?,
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

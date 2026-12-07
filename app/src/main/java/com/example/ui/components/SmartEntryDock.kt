package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.SpaceBar
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.InlineMathEvaluation
import com.example.ai.InlineMathEvaluator
import com.example.ai.SmartAutocompleteEngine
import com.example.ai.SmartAutocompleteResult
import com.example.ai.SmartInputTrigger
import com.example.ai.SmartKeyboardAdvisor
import com.example.ai.SmartKeyboardMode
import com.example.ai.SmartLedgerParser
import com.example.ai.SmartParseResult
import com.example.ai.SmartSuggestion
import com.example.ai.SuggestionKind
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import com.example.model.Account
import com.example.model.AccountType
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.GnuCashCalcBg
import com.example.ui.theme.GnuCashCalcEquals
import com.example.ui.theme.GnuCashCalcNumber
import com.example.ui.theme.GnuCashCalcOperator
import com.example.ui.theme.GnuCashCalcUtility
import com.example.ui.theme.GnuCashGreen
import com.example.ui.theme.GnuCashOrange
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.TransferBlue
import com.example.ui.util.CurrencyUtils

private enum class OperatorTone { SOURCE, TARGET, FLOW, DATE, DESCRIPTION, NOTE }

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
    OperatorChipSpec("/", " / ", "Açıklama", "Desc", false, OperatorTone.DESCRIPTION),
    OperatorChipSpec("//", " // ", "Not", "Note", false, OperatorTone.NOTE),
    OperatorChipSpec("<-", " <- ", "Ters", "Rev", false, OperatorTone.FLOW)
)

private enum class PreviewPickerMode { NONE, SOURCE, TARGET, DATE }

/**
 * High-craft Floating Command Deck for GnuCash Pocket:
 *   - Borderless tonal hierarchy (Obsidian / Slate in dark mode, Porcelain in light mode)
 *   - Interactive Live Preview (1-tap From/To switchers, `⇄` direction swap, `^date`, inline math `=`, `/ desc`, `// note`)
 *   - Context-Guided Autosuggestion & Nested Path Autocomplete Strip
 *   - Color-Coded Shorthand Operator Ribbon
 *   - Real-Time Syntax-Highlighted Filled Input + Apple/Revolut-Grade Built-In Calculator Keyboard
 */
@OptIn(ExperimentalComposeUiApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SmartEntryDock(
    accountMap: Map<String, Account>,
    externalDraftText: String? = null,
    focusTrigger: Int = 0,
    hasUpperContent: Boolean = false,
    onDraftActiveChange: (Boolean) -> Unit = {},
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

    val sourceAccent = TransferBlue
    val primaryAccent = MaterialTheme.colorScheme.primary
    val dateAccent = TransferBlue
    val descriptionAccent = GnuCashOrange
    val noteAccent = MaterialTheme.colorScheme.onSurfaceVariant
    val syntaxVisualTransformation = remember(sourceAccent, primaryAccent, dateAccent, descriptionAccent, noteAccent) {
        SmartSyntaxVisualTransformation(
            sourceColor = sourceAccent,
            targetColor = IncomeGreen,
            operatorColor = primaryAccent,
            dateColor = dateAccent,
            descriptionColor = descriptionAccent,
            noteColor = noteAccent
        )
    }

    var inputValue by remember { mutableStateOf(TextFieldValue("")) }
    var showCalculator by remember { mutableStateOf(false) }
    var autoSwitchKeyboard by rememberSaveable { mutableStateOf(true) }
    var userInteractedKeyboard by remember { mutableStateOf(false) }
    var keyboardSwitchNonce by remember { mutableIntStateOf(0) }
    var previewExpanded by remember { mutableStateOf(false) }
    var activePickerMode by remember { mutableStateOf(PreviewPickerMode.NONE) }
    var showDatePickerDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = showCalculator) {
        userInteractedKeyboard = false
        showCalculator = false
    }

    fun setKeyboardMode(mode: SmartKeyboardMode, requestFocusWhenText: Boolean = true) {
        val nextCalc = mode == SmartKeyboardMode.CALCULATOR
        userInteractedKeyboard = requestFocusWhenText || nextCalc
        if (nextCalc) {
            keyboardController?.hide()
        }
        showCalculator = nextCalc
        keyboardSwitchNonce++
    }

    LaunchedEffect(showCalculator, keyboardSwitchNonce) {
        if (showCalculator) {
            keyboardController?.hide()
            runCatching { focusRequester.requestFocus() }
        } else if (userInteractedKeyboard) {
            // Wait one frame for InterceptPlatformTextInput's collectLatest to re-attach startInputMethod
            delay(90)
            runCatching { focusRequester.requestFocus() }
            keyboardController?.show()
        }
    }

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
            userInteractedKeyboard = true
            if (showCalculator) {
                showCalculator = false
                keyboardSwitchNonce++
            } else {
                delay(60)
                runCatching { focusRequester.requestFocus() }
                keyboardController?.show()
            }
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

    LaunchedEffect(currentText.isBlank()) {
        onDraftActiveChange(currentText.isNotBlank())
        if (currentText.isBlank()) {
            activePickerMode = PreviewPickerMode.NONE
            previewExpanded = false
        }
    }

    fun applyAutoSwitchIfEnabled(
        newValue: TextFieldValue,
        trigger: SmartInputTrigger,
        previousText: String = inputValue.text,
        previousCursorPos: Int = inputValue.selection.end,
        suggestionKind: SuggestionKind? = null,
        insertedText: String = "",
        operatorSymbol: String? = null
    ) {
        if (!autoSwitchKeyboard) return
        val currentMode = if (showCalculator) SmartKeyboardMode.CALCULATOR else SmartKeyboardMode.TEXT
        val recommended = SmartKeyboardAdvisor.recommendMode(
            newText = newValue.text,
            newCursorPos = newValue.selection.end,
            currentMode = currentMode,
            trigger = trigger,
            previousText = previousText,
            previousCursorPos = previousCursorPos,
            suggestionKind = suggestionKind,
            insertedText = insertedText,
            operatorSymbol = operatorSymbol
        )
        if (recommended != currentMode) {
            setKeyboardMode(recommended)
        }
    }

    fun setFullText(updated: String, maybeAutoSwitchAmount: Boolean = false) {
        val prevText = inputValue.text
        val prevCursor = inputValue.selection.end
        val nextVal = TextFieldValue(text = updated, selection = TextRange(updated.length))
        inputValue = nextVal
        if (maybeAutoSwitchAmount && autoSwitchKeyboard) {
            applyAutoSwitchIfEnabled(
                newValue = nextVal,
                trigger = SmartInputTrigger.PICKED_SUGGESTION,
                previousText = prevText,
                previousCursorPos = prevCursor,
                suggestionKind = SuggestionKind.SOURCE_ACCOUNT
            )
        }
    }

    fun replaceRangeAtCursor(start: Int, end: Int, insertion: String): TextFieldValue {
        val safeStart = start.coerceIn(0, inputValue.text.length)
        val safeEnd = end.coerceIn(safeStart, inputValue.text.length)
        val newText = inputValue.text.substring(0, safeStart) + insertion + inputValue.text.substring(safeEnd)
        val newCursor = safeStart + insertion.length
        val updated = TextFieldValue(text = newText, selection = TextRange(newCursor))
        inputValue = updated
        return updated
    }

    fun insertAtCursor(insertion: String): TextFieldValue {
        val selStart = inputValue.selection.min.coerceIn(0, inputValue.text.length)
        val selEnd = inputValue.selection.max.coerceIn(selStart, inputValue.text.length)
        return replaceRangeAtCursor(selStart, selEnd, insertion)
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
        val updated = replaceRangeAtCursor(ev.range.first, ev.range.last + 1, ev.formattedResult)
        applyAutoSwitchIfEnabled(updated, SmartInputTrigger.CALC_EVALUATE)
    }

    fun submitCurrent() {
        if (inputValue.text.isNotBlank()) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onSubmitEntry(inputValue.text.trim())
            inputValue = TextFieldValue("")
            previewExpanded = false
            activePickerMode = PreviewPickerMode.NONE
            if (showCalculator) {
                userInteractedKeyboard = false
                showCalculator = false
            }
            keyboardController?.hide()
        }
    }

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
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = if (showCalculator) 6.dp else 10.dp),
                verticalArrangement = Arrangement.spacedBy(if (showCalculator) 5.dp else 8.dp)
            ) {
                // 1. Live Preview Slot — expands generously when screen above is clear so legs & notes never clip
                val previewMaxHeight = when {
                    !hasUpperContent && showCalculator -> 248.dp
                    !hasUpperContent -> 340.dp
                    showCalculator -> 148.dp
                    else -> 220.dp
                }
                AnimatedVisibility(
                    visible = currentText.trim().length >= 2 && (livePreview != null || activeMathAtCursor != null),
                    enter = AlvetakMotion.panelExpandEnter(),
                    exit = AlvetakMotion.panelExpandExit(),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = previewMaxHeight)
                            .verticalScroll(rememberScrollState())
                    ) {
                        LiveSmartPreviewCard(
                            preview = livePreview,
                            rawInput = currentText,
                            activeMath = activeMathAtCursor,
                            accountMap = accountMap,
                            quickSources = quickSourceAccounts,
                            quickTargets = quickTargetAccounts,
                            pickerMode = activePickerMode,
                            expanded = previewExpanded,
                            compactMode = showCalculator && hasUpperContent,
                            hasGenerousSpace = !hasUpperContent,
                            isTurkish = isTurkish,
                            onToggleExpand = { previewExpanded = !previewExpanded },
                            onTogglePicker = { mode ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                activePickerMode = if (activePickerMode == mode) PreviewPickerMode.NONE else mode
                            },
                            onPickSourceAccount = { acc ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                setFullText(
                                    SmartSyntaxEditor.replaceSourceAccount(currentText, acc.name),
                                    maybeAutoSwitchAmount = true
                                )
                                activePickerMode = PreviewPickerMode.NONE
                            },
                            onPickTargetAccount = { acc ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                setFullText(
                                    SmartSyntaxEditor.replaceTargetAccount(currentText, acc.name),
                                    maybeAutoSwitchAmount = true
                                )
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
                            onOpenCalendarPicker = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                activePickerMode = PreviewPickerMode.NONE
                                showDatePickerDialog = true
                            },
                            onEvaluateMath = { evaluateActiveMathInline() }
                        )
                    }
                }

                // 2. Context-Guided Autosuggestion Strip — ALWAYS PINNED outside verticalScroll so it is never obstructed!
                AnimatedVisibility(
                    visible = autocompleteResult.suggestions.isNotEmpty(),
                    enter = AlvetakMotion.panelExpandEnter(),
                    exit = AlvetakMotion.panelExpandExit()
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
                            Text(
                                text = autocompleteResult.contextLabel.uppercase(),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.6.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 2.dp, end = 4.dp),
                                maxLines = 1
                            )
                        }

                        autocompleteResult.suggestions.forEach { sug ->
                            SuggestionChipItem(
                                suggestion = sug,
                                primaryAccent = sourceAccent,
                                dateAccent = dateAccent,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (sug.id == SmartAutocompleteEngine.DATE_CALENDAR_PICKER_ID) {
                                        activePickerMode = PreviewPickerMode.NONE
                                        showDatePickerDialog = true
                                    } else {
                                        val prevText = inputValue.text
                                        val prevCursor = inputValue.selection.end
                                        val updated = replaceRangeAtCursor(
                                            start = sug.replaceRange.first,
                                            end = sug.replaceRange.last + 1,
                                            insertion = sug.insertText
                                        )
                                        applyAutoSwitchIfEnabled(
                                            newValue = updated,
                                            trigger = SmartInputTrigger.PICKED_SUGGESTION,
                                            previousText = prevText,
                                            previousCursorPos = prevCursor,
                                            suggestionKind = sug.kind,
                                            insertedText = sug.insertText
                                        )
                                    }
                                }
                            )
                        }
                    }
                }

                // 3. Clean Tonal Shorthand Operator Ribbon + Auto Keyboard Toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .testTag("operator_ribbon"),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Auto Keyboard Switch Pill (Text <-> Calculator)
                    val autoSwitchBg by animateColorAsState(
                        targetValue = if (autoSwitchKeyboard) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        animationSpec = tween(180),
                        label = "autoSwitchBg"
                    )
                    Surface(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            autoSwitchKeyboard = !autoSwitchKeyboard
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = autoSwitchBg,
                        modifier = Modifier
                            .heightIn(min = 34.dp)
                            .tactilePress(0.94f)
                            .testTag("auto_keyboard_toggle_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Bolt,
                                contentDescription = if (isTurkish) "Otomatik Klavye Değişimi" else "Auto Keyboard Switch",
                                tint = if (autoSwitchKeyboard) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = if (isTurkish) "Oto" else "Auto",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (autoSwitchKeyboard) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    OPERATOR_SPECS.forEach { spec ->
                        val symbolColor = when (spec.tone) {
                            OperatorTone.SOURCE -> sourceAccent
                            OperatorTone.TARGET -> IncomeGreen
                            OperatorTone.FLOW -> MaterialTheme.colorScheme.primary
                            OperatorTone.DATE -> dateAccent
                            OperatorTone.DESCRIPTION -> descriptionAccent
                            OperatorTone.NOTE -> noteAccent
                        }
                        Surface(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val prevText = inputValue.text
                                val prevCursor = inputValue.selection.end
                                val beforeChar = inputValue.text.getOrNull(cursorPos - 1)
                                val prefixSpace = if (spec.needsLeadingSpace && beforeChar != null && !beforeChar.isWhitespace()) " " else ""
                                val inserted = prefixSpace + spec.insertText
                                val updated = insertAtCursor(inserted)
                                applyAutoSwitchIfEnabled(
                                    newValue = updated,
                                    trigger = SmartInputTrigger.INSERTED_OPERATOR,
                                    previousText = prevText,
                                    previousCursorPos = prevCursor,
                                    insertedText = inserted,
                                    operatorSymbol = spec.symbol
                                )
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .heightIn(min = 34.dp)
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
                                    fontSize = 12.sp,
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

                // 4. Primary Composer Row: [Calc Toggle] [Filled Syntax-Highlighted Input] [Primary Send]
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val calcToggleBg by animateColorAsState(
                        targetValue = if (showCalculator) {
                            GnuCashGreen
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        },
                        animationSpec = tween(180),
                        label = "calcToggleBg"
                    )
                    Surface(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            setKeyboardMode(
                                if (showCalculator) SmartKeyboardMode.TEXT else SmartKeyboardMode.CALCULATOR
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = calcToggleBg,
                        modifier = Modifier
                            .size(48.dp)
                            .tactilePress(0.91f)
                            .testTag("toggle_calculator_keyboard_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (showCalculator) Icons.Default.Keyboard else Icons.Default.Calculate,
                                contentDescription = if (isTurkish) "Hesap Makinesi Klavyesi" else "Calculator Keyboard",
                                tint = if (showCalculator) Color.White else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    // InterceptPlatformTextInput keeps the Android IME completely suppressed
                    // while the built-in Calculator Keyboard is active (even when tapping to
                    // move the cursor), and hands control straight back when switching to Text.
                    Box(modifier = Modifier.weight(1f)) {
                        InterceptPlatformTextInput(
                            interceptor = { request, nextHandler ->
                                snapshotFlow { showCalculator }.collectLatest { calcOpen ->
                                    if (calcOpen) {
                                        awaitCancellation()
                                    } else {
                                        nextHandler.startInputMethod(request)
                                    }
                                }
                                awaitCancellation()
                            }
                        ) {
                            OutlinedTextField(
                                value = inputValue,
                                onValueChange = { newVal ->
                                    val prevText = inputValue.text
                                    val prevSelection = inputValue.selection
                                    val prevCursor = prevSelection.end
                                    inputValue = newVal
                                    val trigger = when {
                                        newVal.text == prevText && newVal.selection != prevSelection ->
                                            SmartInputTrigger.CURSOR_MOVED
                                        newVal.text.length >= prevText.length ->
                                            SmartInputTrigger.TYPED_TEXT
                                        else ->
                                            SmartInputTrigger.DELETED_TEXT
                                    }
                                    if (newVal.text != prevText || newVal.selection != prevSelection) {
                                        applyAutoSwitchIfEnabled(
                                            newValue = newVal,
                                            trigger = trigger,
                                            previousText = prevText,
                                            previousCursorPos = prevCursor
                                        )
                                    }
                                },
                                visualTransformation = syntaxVisualTransformation,
                                placeholder = {
                                    Text(
                                        text = strings.quickNotePlaceholder,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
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
                                                if (showCalculator) {
                                                    setKeyboardMode(SmartKeyboardMode.TEXT)
                                                }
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
                                    .fillMaxWidth()
                                    .focusRequester(focusRequester)
                                    .onFocusChanged { state ->
                                        if (state.isFocused && showCalculator) {
                                            keyboardController?.hide()
                                        }
                                    }
                                    .testTag("voice_manual_input"),
                                shape = RoundedCornerShape(14.dp),
                                maxLines = 3,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                    cursorColor = MaterialTheme.colorScheme.primary
                                ),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Text,
                                    imeAction = ImeAction.Send
                                ),
                                keyboardActions = KeyboardActions(onSend = { submitCurrent() })
                            )
                        }
                    }

                    val canSubmit = currentText.isNotBlank()
                    val sendBg by animateColorAsState(
                        targetValue = if (canSubmit) {
                            GnuCashGreen
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        animationSpec = tween(180),
                        label = "smartSendBg"
                    )
                    Surface(
                        onClick = { if (canSubmit) submitCurrent() },
                        enabled = canSubmit,
                        shape = RoundedCornerShape(14.dp),
                        color = sendBg,
                        modifier = Modifier
                            .size(48.dp)
                            .tactilePress(0.91f, enabled = canSubmit)
                            .testTag("add_voice_memo_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = strings.addNoteButton,
                                tint = if (canSubmit) {
                                    Color.White
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                },
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // 5. Sleek Borderless Full Calculator Keyboard
                AnimatedVisibility(
                    visible = showCalculator,
                    enter = AlvetakMotion.keyboardEnter(),
                    exit = AlvetakMotion.keyboardExit()
                ) {
                    InlineCalculatorKeyboard(
                        activeMath = activeMathAtCursor,
                        isTurkish = isTurkish,
                        onKey = { key ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val prevText = inputValue.text
                            val prevCursor = inputValue.selection.end
                            val updated = insertAtCursor(key)
                            val trigger = if (key == " ") {
                                SmartInputTrigger.CALC_SPACE
                            } else {
                                SmartInputTrigger.CALC_KEY
                            }
                            applyAutoSwitchIfEnabled(
                                newValue = updated,
                                trigger = trigger,
                                previousText = prevText,
                                previousCursorPos = prevCursor,
                                insertedText = key
                            )
                        },
                        onSwitchToText = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            setKeyboardMode(SmartKeyboardMode.TEXT)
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

    if (showDatePickerDialog) {
        val initialLocalMs = livePreview?.resolvedDate?.timestampMs ?: System.currentTimeMillis()
        val initialUtcMidnight = remember(initialLocalMs) {
            val localCal = Calendar.getInstance().apply { timeInMillis = initialLocalMs }
            Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                clear()
                set(
                    localCal.get(Calendar.YEAR),
                    localCal.get(Calendar.MONTH),
                    localCal.get(Calendar.DAY_OF_MONTH)
                )
            }.timeInMillis
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMidnight)
        DatePickerDialog(
            onDismissRequest = { showDatePickerDialog = false },
            colors = DatePickerDefaults.colors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ),
            confirmButton = {
                TextButton(
                    onClick = {
                        val selectedUtcMillis = datePickerState.selectedDateMillis
                        if (selectedUtcMillis != null) {
                            val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                                timeInMillis = selectedUtcMillis
                            }
                            val day = utcCal.get(Calendar.DAY_OF_MONTH)
                            val month = utcCal.get(Calendar.MONTH) + 1
                            val year = utcCal.get(Calendar.YEAR)
                            val currentYear = Calendar.getInstance().get(Calendar.YEAR)
                            val dateToken = if (year == currentYear) {
                                String.format(Locale.US, "^%02d.%02d", day, month)
                            } else {
                                String.format(Locale.US, "^%02d.%02d.%04d", day, month, year)
                            }
                            val updated = SmartSyntaxEditor.setDateSigil(currentText, dateToken)
                            setFullText("$updated ")
                        }
                        showDatePickerDialog = false
                    },
                    modifier = Modifier.testTag("smart_date_picker_confirm")
                ) {
                    Text(
                        text = if (isTurkish) "Seç" else "Select",
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDatePickerDialog = false },
                    modifier = Modifier.testTag("smart_date_picker_cancel")
                ) {
                    Text(
                        text = strings.cancel,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        ) {
            DatePicker(
                state = datePickerState,
                colors = alvetakDatePickerColors()
            )
        }
    }
}

@Composable
private fun LiveSmartPreviewCard(
    preview: SmartParseResult?,
    rawInput: String = "",
    activeMath: InlineMathEvaluation?,
    accountMap: Map<String, Account>,
    quickSources: List<Account>,
    quickTargets: List<Account>,
    pickerMode: PreviewPickerMode,
    expanded: Boolean,
    compactMode: Boolean = false,
    hasGenerousSpace: Boolean = false,
    isTurkish: Boolean,
    onToggleExpand: () -> Unit,
    onTogglePicker: (PreviewPickerMode) -> Unit,
    onPickSourceAccount: (Account) -> Unit,
    onPickTargetAccount: (Account) -> Unit,
    onSwapFlow: (String?, String?) -> Unit,
    onPickDateToken: (String?) -> Unit,
    onOpenCalendarPicker: () -> Unit,
    onEvaluateMath: () -> Unit
) {
    val strings = LocalAppStrings.current
    val hasValidParse = preview != null && preview.isSuccess
    val mathList = preview?.mathEvaluations.orEmpty()
    val shownMath = activeMath ?: mathList.lastOrNull()
    val primaryAccent = IncomeGreen
    val dateAccent = TransferBlue

    val avgConfidence = if (hasValidParse) {
        preview!!.proposals.map { it.confidence }.average().toFloat()
    } else 0f
    val highConfidence = avgConfidence >= 0.85f

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("live_parse_preview_pill")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = if (compactMode) 6.dp else 10.dp),
            verticalArrangement = Arrangement.spacedBy(if (compactMode) 4.dp else 8.dp)
        ) {
            if (hasValidParse) {
                val proposals = preview!!.proposals
                val totalsByCurrency = proposals
                    .groupBy { it.currencyCode }
                    .mapValues { (_, list) -> list.sumOf { it.amountCents } }
                val totalText = totalsByCurrency.entries.joinToString(" + ") { (cur, cents) ->
                    CurrencyUtils.formatCents(cents, cur, strings.language.locale)
                }

                if (proposals.size == 1) {
                    val p = proposals.first()
                    val fromName = accountMap[p.fromAccountId]?.name ?: "?"
                    val toName = accountMap[p.toAccountId]?.name ?: "?"

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Interactive FROM Account Pill
                        Surface(
                            onClick = { onTogglePicker(PreviewPickerMode.SOURCE) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (pickerMode == PreviewPickerMode.SOURCE) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            },
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .widthIn(max = 128.dp)
                                .testTag("preview_pick_source_pill")
                        ) {
                            Text(
                                text = "@$fromName ▾",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (pickerMode == PreviewPickerMode.SOURCE) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }

                        // 1-Tap Swap Flow Direction Button
                        Surface(
                            onClick = { onSwapFlow(fromName, toName) },
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier
                                .size(28.dp)
                                .testTag("preview_swap_direction_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.SwapHoriz,
                                    contentDescription = if (isTurkish) "Yönü Değiştir" else "Swap Flow",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        // Interactive TO Account Pill
                        Surface(
                            onClick = { onTogglePicker(PreviewPickerMode.TARGET) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (pickerMode == PreviewPickerMode.TARGET) {
                                IncomeGreen.copy(alpha = 0.25f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            },
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .widthIn(max = 128.dp)
                                .testTag("preview_pick_target_pill")
                        ) {
                            Text(
                                text = "#$toName ▾",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }

                        Spacer(modifier = Modifier.weight(0.15f))

                        Text(
                            text = totalText,
                            fontFamily = SpaceGroteskFontFamily,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryAccent,
                            maxLines = 1
                        )
                    }
                } else {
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
                                    tint = primaryAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                                val countText = if (isTurkish) "${proposals.size} bölünmüş işlem" else "${proposals.size} split legs"
                                Text(
                                    text = countText,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                                val legsVisible = expanded || (hasGenerousSpace && proposals.size <= 4) || (!compactMode && proposals.size <= 3)
                                Icon(
                                    imageVector = if (legsVisible) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = totalText,
                                fontFamily = SpaceGroteskFontFamily,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = primaryAccent
                            )
                        }
                    }
                }

                val (_, explicitDesc, _) = remember(rawInput) {
                    SmartLedgerParser.extractDescriptionAndNote(rawInput)
                }

                // Meta Row: Confidence + Date + Math Collapse + Note
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val confPct = (avgConfidence * 100).toInt()
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (highConfidence) primaryAccent.copy(alpha = 0.16f) else GnuCashOrange.copy(alpha = 0.18f)
                    ) {
                        Text(
                            text = if (highConfidence) "✓ $confPct%" else "⚠ $confPct%",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (highConfidence) primaryAccent else GnuCashOrange,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }

                    val dateText = preview.resolvedDate?.label(strings.language)
                        ?: if (isTurkish) "Bugün" else "Today"
                    Surface(
                        onClick = { onTogglePicker(PreviewPickerMode.DATE) },
                        shape = RoundedCornerShape(8.dp),
                        color = if (preview.resolvedDate != null || pickerMode == PreviewPickerMode.DATE) {
                            dateAccent.copy(alpha = 0.18f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        },
                        modifier = Modifier.testTag("preview_date_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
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

                    if (shownMath != null) {
                        Surface(
                            onClick = onEvaluateMath,
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.testTag("preview_math_collapse_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Calculate,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(11.dp)
                                )
                                Text(
                                    text = "${shownMath.expression} = ${shownMath.formattedResult}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }

                    val firstProposal = proposals.firstOrNull()
                    val firstTargetName = firstProposal?.toAccountId?.let { accountMap[it]?.name }
                    val displayDesc = explicitDesc
                        ?: firstProposal?.title?.takeIf {
                            proposals.size == 1 &&
                                it.isNotBlank() &&
                                !it.equals(firstTargetName, ignoreCase = true) &&
                                !it.contains('>') &&
                                !it.contains("->") &&
                                !it.contains("<-")
                        }
                    if (!displayDesc.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = GnuCashOrange.copy(alpha = 0.16f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = "/",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = GnuCashOrange
                                )
                                Text(
                                    text = displayDesc,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 156.dp)
                                )
                            }
                        }
                    }

                    val noteText = firstProposal?.note.orEmpty()
                    if (noteText.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest
                        ) {
                            Text(
                                text = "// $noteText",
                                fontSize = 10.sp,
                                fontStyle = FontStyle.Italic,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .widthIn(max = 156.dp)
                                    .padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                // Inline Quick Picker Drawer
                AnimatedVisibility(visible = pickerMode != PreviewPickerMode.NONE) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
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
                                            shape = RoundedCornerShape(10.dp),
                                            color = primaryAccent.copy(alpha = 0.14f),
                                            modifier = Modifier.widthIn(max = 152.dp)
                                        ) {
                                            Text(
                                                text = "@${acc.name}",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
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
                                            shape = RoundedCornerShape(10.dp),
                                            color = IncomeGreen.copy(alpha = 0.14f),
                                            modifier = Modifier.widthIn(max = 152.dp)
                                        ) {
                                            Text(
                                                text = "#${acc.name}",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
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
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        onClick = onOpenCalendarPicker,
                                        shape = RoundedCornerShape(10.dp),
                                        color = dateAccent.copy(alpha = 0.24f),
                                        modifier = Modifier.testTag("preview_open_calendar_picker_button")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.DateRange,
                                                contentDescription = null,
                                                tint = dateAccent,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = if (isTurkish) "Tarih Seç..." else "Pick Date...",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = dateAccent
                                            )
                                        }
                                    }
                                    presets.forEach { (tok, label) ->
                                        Surface(
                                            onClick = { onPickDateToken(tok) },
                                            shape = RoundedCornerShape(10.dp),
                                            color = dateAccent.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = label,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            PreviewPickerMode.NONE -> Unit
                        }
                    }
                }

                // Multi-Split Legs Breakdown (auto-visible when upper space is free or expanded)
                val showLegs = proposals.size >= 2 && (expanded || (hasGenerousSpace && proposals.size <= 4) || (!compactMode && proposals.size <= 3))
                if (showLegs) {
                    val grandSumCents = proposals.sumOf { it.amountCents }.coerceAtLeast(1L)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        proposals.forEach { p ->
                            val fromName = accountMap[p.fromAccountId]?.name ?: "?"
                            val toName = accountMap[p.toAccountId]?.name ?: "?"
                            val pct = ((p.amountCents * 100.0) / grandSumCents).toInt()
                            val legCustomDesc = p.title.takeIf { title ->
                                title.isNotBlank() &&
                                    !title.equals(toName, ignoreCase = true) &&
                                    !title.contains('>') &&
                                    !title.contains("->") &&
                                    !title.contains("<-") &&
                                    !title.startsWith("@") &&
                                    !title.startsWith("#")
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "$fromName ➔ $toName",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (!legCustomDesc.isNullOrBlank()) {
                                        Text(
                                            text = if (explicitDesc != null) "/ $legCustomDesc" else legCustomDesc,
                                            fontSize = 10.sp,
                                            color = if (explicitDesc != null) GnuCashOrange else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "$pct%",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = CurrencyUtils.formatCents(p.amountCents, p.currencyCode, strings.language.locale),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = primaryAccent
                                )
                            }
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (shownMath != null) Icons.Default.Calculate else Icons.Default.Bolt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = when {
                            shownMath != null -> "${shownMath.expression} = ${shownMath.formattedResult}"
                            isTurkish -> "Tutar ekleyin (ör. 450, 3x150 veya ? kalan)"
                            else -> "Add amount (e.g. 450, 3x150 or ? rest)"
                        },
                        fontFamily = if (shownMath != null) JetBrainsMonoFontFamily else null,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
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
private fun SuggestionChipItem(
    suggestion: SmartSuggestion,
    primaryAccent: Color,
    dateAccent: Color,
    onClick: () -> Unit
) {
    val accent = when (suggestion.kind) {
        SuggestionKind.SOURCE_ACCOUNT -> primaryAccent
        SuggestionKind.TARGET_ACCOUNT -> IncomeGreen
        SuggestionKind.FOLDER_DRILLDOWN -> MaterialTheme.colorScheme.primary
        SuggestionKind.MERCHANT_RULE -> MaterialTheme.colorScheme.primary
        SuggestionKind.DATE_SHORTCUT -> dateAccent
        SuggestionKind.ACTION_HINT -> MaterialTheme.colorScheme.primary
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = accent.copy(alpha = 0.15f),
        modifier = Modifier
            .heightIn(min = 36.dp)
            .widthIn(max = 164.dp)
            .testTag("suggestion_${suggestion.id}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            when (suggestion.kind) {
                SuggestionKind.FOLDER_DRILLDOWN -> Icon(
                    imageVector = Icons.Default.Folder,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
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
                    fontWeight = FontWeight.SemiBold,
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
    onSwitchToText: () -> Unit,
    onSmartParen: () -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onEvaluate: () -> Unit
) {
    val quickCurrencies = remember(isTurkish) {
        if (isTurkish) {
            listOf("₺" to "₺ ", "$" to "$ ", "€" to "€ ")
        } else {
            listOf("$" to "$ ", "€" to "€ ", "£" to "£ ")
        }
    }

    // Unified GnuCash Pill Calculator Palette (matching TransactionEditorScreen)
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = GnuCashCalcBg,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("inline_calculator_keyboard")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            // Top Utility Strip: [ABC] + Currencies + Space + GnuCash Olive-Gold `= Result` Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = onSwitchToText,
                    shape = RoundedCornerShape(50),
                    color = GnuCashGreen.copy(alpha = 0.28f),
                    modifier = Modifier
                        .height(32.dp)
                        .testTag("calc_switch_text_button")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    ) {
                        Text(
                            text = "ABC",
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = IncomeGreen
                        )
                    }
                }

                quickCurrencies.forEach { (sym, ins) ->
                    Surface(
                        onClick = { onKey(ins) },
                        shape = RoundedCornerShape(50),
                        color = GnuCashCalcNumber,
                        modifier = Modifier
                            .height(32.dp)
                            .width(36.dp)
                            .testTag("calc_cur_$sym")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = sym,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = IncomeGreen
                            )
                        }
                    }
                }

                Surface(
                    onClick = { onKey(" ") },
                    shape = RoundedCornerShape(50),
                    color = GnuCashCalcNumber,
                    modifier = Modifier
                        .height(32.dp)
                        .weight(1f)
                        .testTag("calc_space_key")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.SpaceBar,
                            contentDescription = if (isTurkish) "Boşluk" else "Space",
                            tint = Color.White.copy(alpha = 0.78f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Surface(
                    onClick = { if (activeMath != null) onEvaluate() },
                    enabled = activeMath != null,
                    shape = RoundedCornerShape(50),
                    color = if (activeMath != null) GnuCashCalcEquals else GnuCashCalcNumber,
                    modifier = Modifier
                        .height(32.dp)
                        .testTag("calc_eval_button")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    ) {
                        Text(
                            text = if (activeMath != null) "= ${activeMath.formattedResult}" else "=",
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = if (activeMath != null) Color.White else Color.White.copy(alpha = 0.35f),
                            maxLines = 1
                        )
                    }
                }
            }

            // 4×5 Classic GnuCash Pill Keycap Grid (Compact 38.dp height so all 5 rows never clip)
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
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    rowKeys.forEach { key ->
                        val isOperator = key in setOf("÷", "×", "−", "+")
                        val isUtility = key == "AC" || key == "DEL"
                        val isBackspace = key == "DEL"

                        val bg = when {
                            isUtility -> GnuCashCalcUtility
                            isOperator -> GnuCashCalcOperator
                            else -> GnuCashCalcNumber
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
                            shape = RoundedCornerShape(50),
                            color = bg,
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .tactilePress(0.92f)
                                .testTag("calc_key_$key")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (isBackspace) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Backspace,
                                        contentDescription = if (isTurkish) "Sil" else "Backspace",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else {
                                    Text(
                                        text = key,
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontSize = if (key == "AC" || key == "()" || key == "00") 14.sp else 18.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White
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

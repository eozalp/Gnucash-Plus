package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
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
import com.example.ui.theme.accountTypeChipAccent
import com.example.ui.theme.accountTypeChipPrimaryFill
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
    OperatorChipSpec(":", " : ", "Yeni Kaynak", "Source", false, OperatorTone.SOURCE),
    OperatorChipSpec(">", ">", "Alt", "Path", false, OperatorTone.FLOW),
    OperatorChipSpec("?", "? ", "Kalan", "Rest", true, OperatorTone.FLOW),
    OperatorChipSpec("^", "^", "Tarih", "Date", true, OperatorTone.DATE),
    OperatorChipSpec("/", " / ", "Açıklama", "Desc", false, OperatorTone.DESCRIPTION),
    OperatorChipSpec("//", " // ", "Not", "Note", false, OperatorTone.NOTE),
    OperatorChipSpec("<-", " <- ", "Ters", "Rev", false, OperatorTone.FLOW)
)

/**
 * High-craft Smart Entry Workspace for Alvetak Ledger:
 *   - Full-canvas upper Live Preview occupying 100% of available space above the command deck
 *   - Context-Guided Autosuggestion & Nested Path Autocomplete Strip
 *   - Color-Coded Shorthand Operator Ribbon
 *   - Real-Time Syntax-Highlighted Input + Built-In Calculator Keyboard
 */
@OptIn(ExperimentalComposeUiApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SmartEntryDock(
    accountMap: Map<String, Account>,
    externalDraftText: String? = null,
    focusTrigger: Int = 0,
    pendingProposalsCount: Int = 0,
    activeUndoBanner: (@Composable () -> Unit)? = null,
    onExternalDraftConsumed: () -> Unit = {},
    onPreviewParse: (String) -> SmartParseResult? = { null },
    onSuggest: (String, Int) -> SmartAutocompleteResult = { _, _ -> SmartAutocompleteResult() },
    onSubmitEntry: (String) -> Unit,
    modifier: Modifier = Modifier,
    upperIdleContent: @Composable () -> Unit = {}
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
    val enterArmedSuggestion = autocompleteResult.suggestions.firstOrNull()

    LaunchedEffect(currentText.isBlank()) {
        if (currentText.isBlank()) {
            activePickerMode = PreviewPickerMode.NONE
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

    fun applySuggestion(sug: SmartSuggestion) {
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

    fun submitCurrent() {
        if (inputValue.text.isNotBlank()) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onSubmitEntry(inputValue.text.trim())
            inputValue = TextFieldValue("")
            activePickerMode = PreviewPickerMode.NONE
            if (showCalculator) {
                userInteractedKeyboard = false
                showCalculator = false
            }
            keyboardController?.hide()
        }
    }

    fun handleEnterKey() {
        val primary = enterArmedSuggestion
        if (primary != null) {
            applySuggestion(primary)
        } else {
            submitCurrent()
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

    Column(modifier = modifier.fillMaxSize()) {
        // FULL-CANVAS UPPER STAGE: 100% of available vertical space above the command deck
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            AnimatedContent(
                targetState = currentText.isNotBlank(),
                transitionSpec = {
                    fadeIn(tween(140)) togetherWith fadeOut(tween(100))
                },
                label = "SmartUpperStageTransition",
                modifier = Modifier.fillMaxSize()
            ) { typing ->
                if (typing) {
                    SmartLivePreviewCanvas(
                        preview = livePreview,
                        rawInput = currentText,
                        activeMath = activeMathAtCursor,
                        accountMap = accountMap,
                        quickSources = quickSourceAccounts,
                        quickTargets = quickTargetAccounts,
                        pickerMode = activePickerMode,
                        isTurkish = isTurkish,
                        pendingProposalsCount = pendingProposalsCount,
                        topBanner = activeUndoBanner,
                        onTogglePicker = { mode ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            activePickerMode = if (activePickerMode == mode) PreviewPickerMode.NONE else mode
                        },
                        onPickSourceAccount = { acc ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            setFullText(
                                SmartSyntaxEditor.replaceSourceAccount(currentText, acc.name),
                                maybeAutoSwitchAmount = false
                            )
                            activePickerMode = PreviewPickerMode.NONE
                        },
                        onPickTargetAccount = { acc ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            setFullText(
                                SmartSyntaxEditor.replaceTargetAccount(currentText, acc.name),
                                maybeAutoSwitchAmount = false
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
                        onEvaluateMath = { evaluateActiveMathInline() },
                        onAppendBudgetRemainder = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val base = inputValue.text.trimEnd()
                            val suffixIdx = SmartLedgerParser.findFirstSuffixIndex(base)
                            val updated = if (suffixIdx >= 0) {
                                val body = base.substring(0, suffixIdx).trimEnd()
                                val tail = base.substring(suffixIdx)
                                val joined = "$body + ?  $tail"
                                TextFieldValue(text = joined, selection = TextRange(body.length + 5))
                            } else {
                                val joined = "$base + ? "
                                TextFieldValue(text = joined, selection = TextRange(joined.length))
                            }
                            inputValue = updated
                            if (autoSwitchKeyboard) {
                                setKeyboardMode(SmartKeyboardMode.TEXT)
                            }
                        }
                    )
                } else {
                    upperIdleContent()
                }
            }
        }

        // BOTTOM COMMAND DECK: Suggestions + Operators + Input + Built-In Calculator
        Surface(
            modifier = Modifier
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
                    // 1. Context-Guided Autosuggestion Strip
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

                        autocompleteResult.suggestions.forEachIndexed { idx, sug ->
                            val matchedAccount = sug.accountId?.let { accountMap[it] }
                            SuggestionChipItem(
                                suggestion = sug,
                                account = matchedAccount,
                                primaryAccent = sourceAccent,
                                dateAccent = dateAccent,
                                isEnterPrimary = idx == 0,
                                onClick = { applySuggestion(sug) }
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
                                    // Swallow a newly inserted Enter newline when a primary suggestion is armed
                                    if (enterArmedSuggestion != null &&
                                        newVal.text.length == prevText.length + 1 &&
                                        newVal.text.count { it == '\n' } == prevText.count { it == '\n' } + 1
                                    ) {
                                        applySuggestion(enterArmedSuggestion)
                                        return@OutlinedTextField
                                    }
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
                                                activePickerMode = PreviewPickerMode.NONE
                                                if (showCalculator) {
                                                    setKeyboardMode(
                                                        SmartKeyboardMode.TEXT,
                                                        requestFocusWhenText = false
                                                    )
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
                                    .onPreviewKeyEvent { keyEvent ->
                                        if (keyEvent.type == KeyEventType.KeyDown &&
                                            (keyEvent.key == Key.Enter || keyEvent.key == Key.NumPadEnter)
                                        ) {
                                            handleEnterKey()
                                            true
                                        } else {
                                            false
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
                                keyboardActions = KeyboardActions(
                                    onSend = { handleEnterKey() },
                                    onDone = { handleEnterKey() },
                                    onGo = { handleEnterKey() },
                                    onNext = { handleEnterKey() }
                                )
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
                        hasPrimarySuggestion = enterArmedSuggestion != null,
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
                            val numRange = SmartKeyboardAdvisor.findNumericTokenRangeAtCursor(currentText, cursorPos)
                            when {
                                ev != null -> replaceRangeAtCursor(ev.range.first, ev.range.last + 1, "")
                                numRange != null -> replaceRangeAtCursor(numRange.first, numRange.last + 1, "")
                                currentText.trim().all { it.isDigit() || it in ".+-*/×÷()% " } -> {
                                    inputValue = TextFieldValue("")
                                }
                            }
                        },
                        onEvaluate = { evaluateActiveMathInline() },
                        onAcceptPrimarySuggestion = { enterArmedSuggestion?.let(::applySuggestion) }
                    )
                }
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
private fun SuggestionChipItem(
    suggestion: SmartSuggestion,
    account: Account?,
    primaryAccent: Color,
    dateAccent: Color,
    isEnterPrimary: Boolean = false,
    onClick: () -> Unit
) {
    val accountTypeAccent = account?.let { accountTypeChipAccent(it.type) }
    val accent = accountTypeAccent ?: when (suggestion.kind) {
        SuggestionKind.SOURCE_ACCOUNT -> primaryAccent
        SuggestionKind.TARGET_ACCOUNT -> IncomeGreen
        SuggestionKind.FOLDER_DRILLDOWN -> MaterialTheme.colorScheme.primary
        SuggestionKind.MERCHANT_RULE -> MaterialTheme.colorScheme.primary
        SuggestionKind.DATE_SHORTCUT -> dateAccent
        SuggestionKind.ACTION_HINT -> MaterialTheme.colorScheme.primary
    }

    val containerColor = if (isEnterPrimary) {
        account?.let { accountTypeChipPrimaryFill(it.type) } ?: GnuCashOrange
    } else {
        accent.copy(alpha = 0.16f)
    }
    val borderStroke = if (isEnterPrimary) {
        BorderStroke(1.25.dp, Color.White.copy(alpha = 0.42f))
    } else {
        BorderStroke(1.dp, accent.copy(alpha = 0.36f))
    }
    val labelColor = if (isEnterPrimary) Color.White else MaterialTheme.colorScheme.onSurface
    val subtitleColor = when {
        isEnterPrimary -> Color.White.copy(alpha = 0.86f)
        accountTypeAccent != null -> accountTypeAccent.copy(alpha = 0.92f)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val iconTint = if (isEnterPrimary) Color.White else accent

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        border = borderStroke,
        modifier = Modifier
            .heightIn(min = 36.dp)
            .widthIn(max = if (isEnterPrimary) 204.dp else 172.dp)
            .tactilePress(0.95f)
            .testTag("suggestion_${suggestion.id}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            when (suggestion.kind) {
                SuggestionKind.FOLDER_DRILLDOWN -> Icon(
                    imageVector = Icons.Default.Folder,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(14.dp)
                )
                SuggestionKind.DATE_SHORTCUT -> Icon(
                    imageVector = Icons.Default.CalendarToday,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(13.dp)
                )
                else -> if (accountTypeAccent != null) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (isEnterPrimary) Color.White.copy(alpha = 0.9f) else accountTypeAccent)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f, fill = false)) {
                Text(
                    text = suggestion.label,
                    fontSize = 12.sp,
                    fontWeight = if (isEnterPrimary) FontWeight.Bold else FontWeight.SemiBold,
                    color = labelColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (suggestion.subtitle.isNotBlank()) {
                    Text(
                        text = suggestion.subtitle,
                        fontSize = 9.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = if (accountTypeAccent != null) FontWeight.SemiBold else FontWeight.Normal,
                        color = subtitleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (isEnterPrimary) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color.White.copy(alpha = 0.24f),
                    modifier = Modifier.testTag("primary_enter_badge")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardReturn,
                            contentDescription = "Enter",
                            tint = Color.White,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineCalculatorKeyboard(
    activeMath: InlineMathEvaluation?,
    hasPrimarySuggestion: Boolean,
    isTurkish: Boolean,
    onKey: (String) -> Unit,
    onSwitchToText: () -> Unit,
    onSmartParen: () -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onEvaluate: () -> Unit,
    onAcceptPrimarySuggestion: () -> Unit
) {
    // Simplified, currency-free pill numpad & inline math pad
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
                .padding(horizontal = 7.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Clean 3-Slot Top Bar: [ABC]  [   Space   ]  [= Result / ↵]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = onSwitchToText,
                    shape = RoundedCornerShape(50),
                    color = GnuCashGreen.copy(alpha = 0.28f),
                    modifier = Modifier
                        .height(36.dp)
                        .testTag("calc_switch_text_button")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    ) {
                        Text(
                            text = "ABC",
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = IncomeGreen
                        )
                    }
                }

                Surface(
                    onClick = { onKey(" ") },
                    shape = RoundedCornerShape(50),
                    color = GnuCashCalcNumber,
                    modifier = Modifier
                        .height(36.dp)
                        .weight(1f)
                        .testTag("calc_space_key")
                ) {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Icon(
                            imageVector = Icons.Default.SpaceBar,
                            contentDescription = if (isTurkish) "Boşluk" else "Space",
                            tint = Color.White.copy(alpha = 0.78f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                val showAcceptSuggestion = activeMath == null && hasPrimarySuggestion
                Surface(
                    onClick = {
                        when {
                            activeMath != null -> onEvaluate()
                            hasPrimarySuggestion -> onAcceptPrimarySuggestion()
                        }
                    },
                    enabled = activeMath != null || hasPrimarySuggestion,
                    shape = RoundedCornerShape(50),
                    color = when {
                        activeMath != null -> GnuCashCalcEquals
                        showAcceptSuggestion -> GnuCashOrange
                        else -> GnuCashCalcNumber
                    },
                    modifier = Modifier
                        .height(36.dp)
                        .testTag(if (showAcceptSuggestion) "calc_accept_suggestion_button" else "calc_eval_button")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    ) {
                        if (showAcceptSuggestion) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardReturn,
                                contentDescription = if (isTurkish) "İlk öneriyi ekle" else "Insert top suggestion",
                                tint = Color.White,
                                modifier = Modifier.size(17.dp)
                            )
                        } else {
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
            }

            // Clean 4×5 Pill Keycap Grid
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
                                .height(40.dp)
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

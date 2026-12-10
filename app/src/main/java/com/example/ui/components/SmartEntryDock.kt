package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.SpaceBar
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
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
import com.example.ai.SmartNextSlot
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import com.example.ai.SmartLedgerParser
import com.example.ai.SmartParseResult
import com.example.ai.SmartSuggestion
import com.example.ai.SuggestionKind
import com.example.model.Account
import com.example.model.AccountType
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppStrings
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
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

private enum class OperatorTone { SOURCE, TARGET, FLOW, DATE, DESCRIPTION, NOTE }

private data class OperatorChipSpec(
    val symbol: String,
    val insertText: String,
    val labelTr: String,
    val labelEn: String,
    val needsLeadingSpace: Boolean,
    val tone: OperatorTone
)

// Ordered by frequency in a compact single-row horizontal strip to maximize vertical viewport above keyboard.
private val ALL_OPERATORS = listOf(
    OperatorChipSpec("@", "@", "Kaynak", "From", true, OperatorTone.SOURCE),
    OperatorChipSpec("->", " -> ", "Akış", "Flow", false, OperatorTone.FLOW),
    OperatorChipSpec("#", "#", "Hedef", "To", true, OperatorTone.TARGET),
    OperatorChipSpec("+", " + ", "Böl", "Split", false, OperatorTone.FLOW),
    OperatorChipSpec(":", " : ", "Yeni", "Next", false, OperatorTone.SOURCE),
    OperatorChipSpec("?", "? ", "Kalan", "Rest", true, OperatorTone.FLOW),
    OperatorChipSpec(">", ">", "Alt", "Sub", false, OperatorTone.FLOW),
    OperatorChipSpec("^", "^", "Tarih", "Date", true, OperatorTone.DATE),
    OperatorChipSpec("/", " / ", "Açık.", "Desc", false, OperatorTone.DESCRIPTION),
    OperatorChipSpec("//", " // ", "Not", "Note", false, OperatorTone.NOTE),
    OperatorChipSpec("<-", " <- ", "Ters", "Rev", false, OperatorTone.FLOW)
)

/**
 * High-efficiency Smart Entry Workspace:
 * - Upper stage uses maximum vertical height for Live Preview (while typing) or Quick-Start / Proposals (idle)
 * - Single-row horizontally scrollable Autosuggestion strip (reclaims ~50-80dp vertical height)
 * - Single-row horizontally scrollable Operator strip (all 11 operators ordered by frequency, 30dp tall)
 * - Compact Composer Row + Compact Currency-Free Built-In Calculator Keyboard
 */
@OptIn(ExperimentalComposeUiApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SmartEntryDock(
    accountMap: Map<String, Account>,
    externalDraftText: String? = null,
    focusTrigger: Int = 0,
    pendingProposalsCount: Int = 0,
    autoSwitchKeyboard: Boolean = true,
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
            // Wait one frame for InterceptPlatformTextInput to re-attach the InputConnection
            withFrameNanos { }
            runCatching { focusRequester.requestFocus() }
            keyboardController?.show()
            // Safety retry for Android OEM IMEs finishing a hide -> show animation
            delay(120)
            if (!showCalculator && userInteractedKeyboard) {
                keyboardController?.show()
            }
        }
    }

    LaunchedEffect(externalDraftText) {
        if (!externalDraftText.isNullOrBlank()) {
            val nextVal = TextFieldValue(
                text = externalDraftText,
                selection = TextRange(externalDraftText.length)
            )
            inputValue = nextVal
            activePickerMode = PreviewPickerMode.NONE
            onExternalDraftConsumed()
            if (autoSwitchKeyboard) {
                val recommended = SmartKeyboardAdvisor.recommendMode(
                    newText = nextVal.text,
                    newCursorPos = nextVal.selection.end,
                    currentMode = if (showCalculator) SmartKeyboardMode.CALCULATOR else SmartKeyboardMode.TEXT,
                    trigger = SmartInputTrigger.DRAFT_LOADED,
                    previousText = "",
                    previousCursorPos = 0,
                    insertedText = externalDraftText
                )
                setKeyboardMode(recommended)
            } else {
                userInteractedKeyboard = true
                keyboardSwitchNonce++
            }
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
    val enterArmedSuggestion = if (autocompleteResult.isEnterArmed) {
        autocompleteResult.suggestions.firstOrNull()
    } else {
        null
    }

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
                trigger = SmartInputTrigger.DRAFT_LOADED,
                previousText = prevText,
                previousCursorPos = prevCursor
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
        val rawParen = if (openCount > closeCount && lastNonSpace != null && (lastNonSpace.isDigit() || lastNonSpace == ')' || lastNonSpace == '%')) {
            ")"
        } else {
            "("
        }
        val toInsert = if (rawParen == "(" && SmartKeyboardAdvisor.needsLeadingSpaceBeforeCalculatorInput(before)) {
            " ("
        } else {
            rawParen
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
            .sortedWith(compareByDescending<Account> { it.isFavorite }.thenBy { it.name.lowercase() })
    }
    val quickTargetAccounts = remember(accountMap) {
        accountMap.values
            .filter { !it.isPlaceholder && !it.isHidden }
            .sortedWith(
                compareByDescending<Account> { it.isFavorite }
                    .thenBy {
                        when (it.type) {
                            AccountType.EXPENSE -> 0
                            AccountType.ASSET -> 1
                            AccountType.INCOME -> 2
                            AccountType.LIABILITY -> 3
                            AccountType.EQUITY -> 4
                        }
                    }
                    .thenBy { it.name.lowercase() }
            )
    }

    Column(modifier = modifier.fillMaxSize()) {
        // FULL-CANVAS UPPER STAGE: Instant zero-lag swap between Live Preview and Idle Workspace
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (currentText.isNotBlank()) {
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
                    onEvaluateMath = { evaluateActiveMathInline() },
                    onAppendBudgetRemainder = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val base = inputValue.text.trimEnd()
                        val blockStart = SmartAutocompleteEngine.findActiveColonBlockStart(base)
                        val activeTail = base.substring(blockStart)
                        val relNoteMatch = Regex("""(?<!:)//""").find(activeTail)
                        val updated = if (relNoteMatch != null) {
                            val absNoteIdx = blockStart + relNoteMatch.range.first
                            val body = base.substring(0, absNoteIdx).trimEnd()
                            val tail = base.substring(absNoteIdx)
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

        // BOTTOM COMMAND DECK: Wrapping Suggestions + 2-Row Complete Operator Grid + Composer + Compact Numpad
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("smart_entry_dock"),
            color = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // 1. Single-Row Horizontal Autosuggestion Strip (saves maximum vertical viewport!)
                    if (autocompleteResult.suggestions.isNotEmpty()) {
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("autosuggestion_strip"),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            contentPadding = PaddingValues(horizontal = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            itemsIndexed(
                                items = autocompleteResult.suggestions,
                                key = { _, sug -> sug.id }
                            ) { idx, sug ->
                                val matchedAccount = sug.accountId?.let { accountMap[it] }
                                SuggestionChipItem(
                                    suggestion = sug,
                                    account = matchedAccount,
                                    primaryAccent = sourceAccent,
                                    dateAccent = dateAccent,
                                    isEnterPrimary = idx == 0 && autocompleteResult.isEnterArmed,
                                    onClick = { applySuggestion(sug) }
                                )
                            }
                        }
                    }

                    // 2. Single-Row Horizontal Operator Strip (all 11 operators in 30dp vertical footprint)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .testTag("operator_ribbon"),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ALL_OPERATORS.forEach { spec ->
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
                                shape = RoundedCornerShape(7.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .height(30.dp)
                                    .testTag("syntax_chip_${spec.symbol}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = spec.symbol,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = symbolColor,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = if (isTurkish) spec.labelTr else spec.labelEn,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    // 3. Compact Primary Composer Row: [Calc/ABC] [Syntax-Highlighted Input] [Send]
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                setKeyboardMode(
                                    if (showCalculator) SmartKeyboardMode.TEXT else SmartKeyboardMode.CALCULATOR
                                )
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (showCalculator) GnuCashGreen else MaterialTheme.colorScheme.surfaceContainerHighest,
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("toggle_calculator_keyboard_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (showCalculator) Icons.Default.Keyboard else Icons.Default.Calculate,
                                    contentDescription = if (isTurkish) "Hesap Makinesi Klavyesi" else "Calculator Keyboard",
                                    tint = if (showCalculator) Color.White else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }

                        Box(modifier = Modifier.weight(1f)) {
                            InterceptPlatformTextInput(
                                interceptor = { request, nextHandler ->
                                    snapshotFlow { showCalculator }.collectLatest { calcOpen ->
                                        if (calcOpen) {
                                            awaitCancellation()
                                        } else {
                                            coroutineScope {
                                                launch {
                                                    withFrameNanos { }
                                                    if (userInteractedKeyboard) {
                                                        keyboardController?.show()
                                                    }
                                                }
                                                nextHandler.startInputMethod(request)
                                            }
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
                                            fontSize = 12.sp,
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
                                                    .size(34.dp)
                                                    .testTag("clear_smart_input_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Close,
                                                    contentDescription = strings.cancel,
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(17.dp)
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
                                    shape = RoundedCornerShape(10.dp),
                                    maxLines = 3,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 13.5.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    ),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        focusedBorderColor = GnuCashOrange,
                                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                        cursorColor = GnuCashOrange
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
                        Surface(
                            onClick = { if (canSubmit) submitCurrent() },
                            enabled = canSubmit,
                            shape = RoundedCornerShape(10.dp),
                            color = if (canSubmit) GnuCashGreen else MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("add_voice_memo_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = strings.addNoteButton,
                                    tint = if (canSubmit) Color.White else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }

                    // 4. Compact Built-In Calculator Keyboard (instant show/hide, zero lag)
                    if (showCalculator) {
                        val calcSpaceHandoffHint = remember(
                            currentText,
                            cursorPos,
                            autoSwitchKeyboard,
                            isTurkish
                        ) {
                            if (!autoSwitchKeyboard) return@remember null
                            val before = currentText.substring(0, cursorPos.coerceIn(0, currentText.length))
                            val trimmed = before.trimEnd()
                            val lastCh = trimmed.lastOrNull()
                            val endedWithNumber = lastCh != null &&
                                (lastCh.isDigit() || lastCh == '%' || lastCh == ')')
                            if (!endedWithNumber) return@remember null
                            when (SmartKeyboardAdvisor.predictNextSlot("$trimmed ")) {
                                SmartNextSlot.SOURCE_OR_TARGET -> if (isTurkish) "@Kaynak / #Hedef" else "@Source / #Target"
                                SmartNextSlot.SOURCE_ACCOUNT -> if (isTurkish) "@Kaynak" else "@Source"
                                SmartNextSlot.TARGET_ACCOUNT -> if (isTurkish) "#Hedef" else "#Target"
                                else -> null
                            }
                        }
                        InlineCalculatorKeyboard(
                            activeMath = activeMathAtCursor,
                            hasPrimarySuggestion = enterArmedSuggestion != null,
                            spaceHandoffHint = calcSpaceHandoffHint,
                            isTurkish = isTurkish,
                            onKey = { key ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val prevText = inputValue.text
                                val prevCursor = inputValue.selection.end
                                val beforeCursorStr = prevText.substring(0, prevCursor.coerceIn(0, prevText.length))
                                val isNumericStart = key != " " && (key[0].isDigit() || key == ".")
                                val actualInsertion = if (
                                    isNumericStart &&
                                    SmartKeyboardAdvisor.needsLeadingSpaceBeforeCalculatorInput(beforeCursorStr)
                                ) {
                                    " $key"
                                } else {
                                    key
                                }
                                val updated = insertAtCursor(actualInsertion)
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
                                    insertedText = actualInsertion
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
        BorderStroke(1.dp, Color.White.copy(alpha = 0.42f))
    } else {
        BorderStroke(1.dp, accent.copy(alpha = 0.34f))
    }
    val labelColor = if (isEnterPrimary) Color.White else MaterialTheme.colorScheme.onSurface
    val iconTint = if (isEnterPrimary) Color.White else accent

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = containerColor,
        border = borderStroke,
        modifier = Modifier
            .heightIn(min = 30.dp)
            .widthIn(max = if (isEnterPrimary) 186.dp else 156.dp)
            .testTag("suggestion_${suggestion.id}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            when (suggestion.kind) {
                SuggestionKind.FOLDER_DRILLDOWN -> Icon(
                    imageVector = Icons.Default.Folder,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(12.dp)
                )
                SuggestionKind.DATE_SHORTCUT -> Icon(
                    imageVector = Icons.Default.CalendarToday,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(11.dp)
                )
                else -> if (accountTypeAccent != null) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (isEnterPrimary) Color.White.copy(alpha = 0.9f) else accountTypeAccent)
                    )
                }
            }
            Text(
                text = suggestion.label,
                fontSize = 11.5.sp,
                fontWeight = if (isEnterPrimary) FontWeight.Bold else FontWeight.SemiBold,
                color = labelColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (isEnterPrimary) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.White.copy(alpha = 0.24f))
                        .padding(horizontal = 3.dp, vertical = 1.dp)
                        .testTag("primary_enter_badge"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardReturn,
                        contentDescription = "Enter",
                        tint = Color.White,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun InlineCalculatorKeyboard(
    activeMath: InlineMathEvaluation?,
    hasPrimarySuggestion: Boolean,
    spaceHandoffHint: String?,
    isTurkish: Boolean,
    onKey: (String) -> Unit,
    onSwitchToText: () -> Unit,
    onSmartParen: () -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onEvaluate: () -> Unit,
    onAcceptPrimarySuggestion: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = GnuCashCalcBg,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("inline_calculator_keyboard")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 5.dp, vertical = 5.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Compact 3-Slot Top Bar: [ABC]  [   Space -> Next Slot   ]  [= Result / ↵]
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
                        .height(33.dp)
                        .testTag("calc_switch_text_button")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 14.dp)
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

                Surface(
                    onClick = { onKey(" ") },
                    shape = RoundedCornerShape(50),
                    color = if (spaceHandoffHint != null) {
                        GnuCashGreen.copy(alpha = 0.22f)
                    } else {
                        GnuCashCalcNumber
                    },
                    border = if (spaceHandoffHint != null) {
                        BorderStroke(1.dp, IncomeGreen.copy(alpha = 0.42f))
                    } else {
                        null
                    },
                    modifier = Modifier
                        .height(33.dp)
                        .weight(1f)
                        .testTag("calc_space_key")
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SpaceBar,
                            contentDescription = if (isTurkish) "Boşluk" else "Space",
                            tint = if (spaceHandoffHint != null) IncomeGreen else Color.White.copy(alpha = 0.78f),
                            modifier = Modifier.size(16.dp)
                        )
                        if (spaceHandoffHint != null) {
                            Text(
                                text = spaceHandoffHint,
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp,
                                color = IncomeGreen,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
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
                        .height(33.dp)
                        .testTag(if (showAcceptSuggestion) "calc_accept_suggestion_button" else "calc_eval_button")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 14.dp)
                    ) {
                        if (showAcceptSuggestion) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardReturn,
                                contentDescription = if (isTurkish) "İlk öneriyi ekle" else "Insert top suggestion",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Text(
                                text = if (activeMath != null) "= ${activeMath.formattedResult}" else "=",
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = if (activeMath != null) Color.White else Color.White.copy(alpha = 0.35f),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Compact 4×5 Pill Keycap Grid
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
                                .height(36.dp)
                                .testTag("calc_key_$key")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (isBackspace) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Backspace,
                                        contentDescription = if (isTurkish) "Sil" else "Backspace",
                                        tint = Color.White,
                                        modifier = Modifier.size(17.dp)
                                    )
                                } else {
                                    Text(
                                        text = key,
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontSize = if (key == "AC" || key == "()" || key == "00") 13.sp else 17.sp,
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

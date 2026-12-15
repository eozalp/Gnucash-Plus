package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import com.example.data.repository.GnuCashRepository
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import com.example.ui.components.AlvetakMotion
import com.example.ui.components.tactilePress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.InlineMathEvaluator
import com.example.model.Account
import com.example.model.AccountType
import com.example.model.CurrencyInfo
import com.example.model.RecurrenceFrequency
import com.example.model.ScheduledTransaction
import com.example.model.Split
import com.example.model.SplitType
import com.example.model.SupportedCurrencies
import com.example.model.TransactionWithSplits
import com.example.ui.dialogs.AccountSearchPickerDialog
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.GnuCashCalcBg
import com.example.ui.theme.GnuCashCalcEquals
import com.example.ui.theme.GnuCashCalcNumber
import com.example.ui.theme.GnuCashCalcOperator
import com.example.ui.theme.GnuCashCalcUtility
import com.example.ui.theme.GnuCashDarkBg
import com.example.ui.theme.GnuCashDarkCard
import com.example.ui.theme.GnuCashDarkDivider
import com.example.ui.theme.GnuCashGreen
import com.example.ui.theme.GnuCashOrange
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.theme.resolveAccountHeaderBarColor
import com.example.ui.util.AccountSearchUtils
import com.example.ui.util.CurrencyUtils
import com.example.ui.util.DateFormatUtils
import com.example.ui.util.SuggestionMatchSource
import com.example.ui.util.TransactionSuggestion
import com.example.ui.util.TransactionSuggestionEngine
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import com.example.ui.viewmodel.QuickTxnTemplate
import java.text.SimpleDateFormat
import java.util.Calendar
import androidx.compose.runtime.produceState
import com.example.ui.viewmodel.AccountLookups
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToLong

private data class EditableSplitRow(
    val id: String,
    val accountId: String,
    val amountText: String,
    val type: SplitType,
    val memo: String
)

/**
 * Exact GnuCash Android Full-Screen Transaction Editor (Screenshot 7) +
 * Integrated Full-Screen Split Editor with 5x4 Pill Calculator Keyboard (Screenshot 8).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionEditorScreen(
    contextAccountId: String?,
    editingTransaction: TransactionWithSplits?,
    openSplitEditorInitially: Boolean,
    flatAccounts: List<Account>,
    baseCurrency: String,
    inputCurrency: String = baseCurrency,
    ledgerCurrency: String = baseCurrency,
    allCurrencies: List<CurrencyInfo> = SupportedCurrencies.ALL,
    ratesMap: Map<String, Double>,
    allTransactions: List<TransactionWithSplits> = emptyList(),
    quickTemplates: List<QuickTxnTemplate> = emptyList(),
    onBack: () -> Unit,
    onSaveSimple: (title: String, timestamp: Long, note: String, fromAccountId: String, toAccountId: String, amountCents: Long, currencyCode: String, transactionNumber: String, amountMicros: Long) -> Unit,
    onSaveSplits: (TransactionWithSplits) -> Unit,
    onSaveSchedule: (ScheduledTransaction) -> Unit,
    accountLookups: AccountLookups? = null
) {
    val strings = LocalAppStrings.current
    val isTr = strings.language == AppLanguage.TURKISH
    val focusManager = LocalFocusManager.current
    val haptic = LocalHapticFeedback.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val postableAccounts = accountLookups?.postableAccounts ?: remember(flatAccounts) {
        flatAccounts.filter { !it.isPlaceholder && !it.isHidden }
            .ifEmpty { flatAccounts.filter { !it.isPlaceholder } }
    }
    val accountMap = accountLookups?.accountMap ?: remember(flatAccounts) { flatAccounts.associateBy { it.id } }
    val fullPathMap = accountLookups?.fullPathMap ?: remember(flatAccounts) { AccountSearchUtils.buildFullPathMap(flatAccounts) }

    val primaryAccount = remember(contextAccountId, editingTransaction, postableAccounts, accountMap) {
        contextAccountId?.let { accountMap[it] }?.takeIf { !it.isPlaceholder }
            ?: editingTransaction?.splits?.firstOrNull()?.accountId?.let { accountMap[it] }
            ?: postableAccounts.firstOrNull { it.type == AccountType.EXPENSE }
            ?: postableAccounts.firstOrNull()
    }

    val headerColor = resolveAccountHeaderBarColor(primaryAccount)
    var activeInputCurrency by remember(inputCurrency, editingTransaction) {
        mutableStateOf(inputCurrency)
    }
    var showInputCurrencyMenu by remember { mutableStateOf(false) }
    val activeInputSymbol = SupportedCurrencies.symbolFor(activeInputCurrency).trim()

    // Determine initial transfer account & direction from editingTransaction or smart default
    val defaultTransferAccountId = remember(editingTransaction, primaryAccount, postableAccounts) {
        if (editingTransaction != null && primaryAccount != null) {
            editingTransaction.splits.firstOrNull { it.accountId != primaryAccount.id }?.accountId
                ?: postableAccounts.firstOrNull { it.id != primaryAccount.id }?.id.orEmpty()
        } else {
            val cashOrAsset = postableAccounts.firstOrNull {
                it.id != primaryAccount?.id && it.type == AccountType.ASSET
            }
            val expense = postableAccounts.firstOrNull {
                it.id != primaryAccount?.id && it.type == AccountType.EXPENSE
            }
            when (primaryAccount?.type) {
                AccountType.EXPENSE, AccountType.INCOME -> cashOrAsset?.id
                else -> expense?.id ?: cashOrAsset?.id
            } ?: postableAccounts.firstOrNull { it.id != primaryAccount?.id }?.id.orEmpty()
        }
    }

    // Core form state
    var description by remember(editingTransaction) { mutableStateOf(editingTransaction?.title ?: "") }
    var descriptionFocused by remember { mutableStateOf(false) }
    var dismissedSuggestionsForText by remember(editingTransaction) { mutableStateOf<String?>(editingTransaction?.title) }

    val initialAmountText = remember(editingTransaction, primaryAccount, inputCurrency, ratesMap) {
        if (editingTransaction != null) {
            val primarySplit = primaryAccount?.let { pa ->
                editingTransaction.splits.firstOrNull { it.accountId == pa.id }
            } ?: editingTransaction.splits.firstOrNull()
            val otherSplit = if (editingTransaction.splits.size == 2 && primarySplit != null) {
                editingTransaction.splits.firstOrNull { it.id != primarySplit.id }
            } else null

            val txnCurr = editingTransaction.primaryCurrencyCode
            val primarySplitCurr = primarySplit?.currencyCode?.ifBlank { txnCurr } ?: txnCurr

            // Prefer exact un-converted currency match first (value in inputCurrency, primary split in inputCurrency,
            // or counterparty split in inputCurrency for 2-split cross-currency txns), otherwise convert using exact micros.
            val displayMicros = when {
                primarySplit != null && txnCurr.equals(inputCurrency, ignoreCase = true) && primarySplit.effectiveValueMicros > 0L ->
                    primarySplit.effectiveValueMicros
                primarySplit != null && primarySplitCurr.equals(inputCurrency, ignoreCase = true) ->
                    primarySplit.effectiveAmountMicros
                otherSplit != null && otherSplit.currencyCode.equals(inputCurrency, ignoreCase = true) ->
                    otherSplit.effectiveAmountMicros
                primarySplit != null ->
                    CurrencyUtils.convertMicros(primarySplit.effectiveAmountMicros, primarySplitCurr, inputCurrency, ratesMap)
                else ->
                    CurrencyUtils.convertMicros(editingTransaction.totalAmountMicros, txnCurr, inputCurrency, ratesMap)
            }
            if (displayMicros > 0L) {
                CurrencyUtils.formatEditableMicros(displayMicros, inputCurrency, ratesMap)
            } else ""
        } else ""
    }
    var amountExpression by remember(editingTransaction) { mutableStateOf(initialAmountText) }

    // Switch state: false = Debit on primary account (e.g., Expense/Receive), true = Credit on primary account (e.g., Rebate/Spend)
    val initialIsCreditOnPrimary = remember(editingTransaction, primaryAccount) {
        if (editingTransaction != null && primaryAccount != null) {
            val s = editingTransaction.splits.firstOrNull { it.accountId == primaryAccount.id }
            s?.type == SplitType.CREDIT
        } else {
            // Default: For Expense account -> DEBIT (Expense, switch OFF = green, matches Screenshot 7!)
            // For Asset account -> CREDIT (Spend, switch ON = red)
            primaryAccount?.type == AccountType.ASSET || primaryAccount?.type == AccountType.INCOME
        }
    }
    var isCreditOnPrimary by remember(editingTransaction) { mutableStateOf(initialIsCreditOnPrimary) }

    var selectedPrimaryAccountId by remember(primaryAccount?.id) { mutableStateOf(primaryAccount?.id) }
    val effectivePrimaryAccount = selectedPrimaryAccountId?.let { accountMap[it] } ?: primaryAccount

    var transferAccountId by remember(editingTransaction) { mutableStateOf(defaultTransferAccountId) }
    val primaryCurr = effectivePrimaryAccount?.currency?.ifBlank { null } ?: ledgerCurrency
    val transferCurr = accountMap[transferAccountId]?.currency?.ifBlank { null } ?: primaryCurr
    val txnCurrency = remember(primaryCurr, transferCurr, activeInputCurrency) {
        when {
            primaryCurr.equals(transferCurr, ignoreCase = true) -> primaryCurr
            activeInputCurrency.equals(primaryCurr, ignoreCase = true) -> primaryCurr
            activeInputCurrency.equals(transferCurr, ignoreCase = true) -> transferCurr
            else -> primaryCurr
        }
    }
    val previewTargetCurr = when {
        !activeInputCurrency.equals(primaryCurr, ignoreCase = true) -> primaryCurr
        !activeInputCurrency.equals(transferCurr, ignoreCase = true) -> transferCurr
        else -> null
    }
    var timestampMs by remember(editingTransaction) { mutableLongStateOf(editingTransaction?.timestamp ?: System.currentTimeMillis()) }
    var txnNumber by remember(editingTransaction) { mutableStateOf(editingTransaction?.transactionNumber ?: "") }
    var notes by remember(editingTransaction) { mutableStateOf(editingTransaction?.note ?: "") }
    var selectedRecurrence by remember { mutableStateOf<RecurrenceFrequency?>(null) }

    // Built-in GnuCash 5x4 pill calculator keyboard state
    var showFormCalculator by remember { mutableStateOf(false) }
    var activeSplitCalcIndex by remember { mutableIntStateOf(0) }

    fun applyQuickTemplate(tpl: QuickTxnTemplate) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        description = tpl.title
        if (tpl.currencyCode.isNotBlank()) {
            activeInputCurrency = tpl.currencyCode
        }
        val currPrimaryId = effectivePrimaryAccount?.id
        when {
            currPrimaryId == tpl.toAccountId -> {
                transferAccountId = tpl.fromAccountId
                isCreditOnPrimary = false
            }
            currPrimaryId == tpl.fromAccountId -> {
                transferAccountId = tpl.toAccountId
                isCreditOnPrimary = true
            }
            else -> {
                selectedPrimaryAccountId = tpl.toAccountId
                transferAccountId = tpl.fromAccountId
                isCreditOnPrimary = false
            }
        }
        if (amountExpression.isBlank() && tpl.lastAmountCents > 0L) {
            amountExpression = InlineMathEvaluator.formatNumberClean(tpl.lastAmountCents / 100.0)
        }
        focusManager.clearFocus()
        keyboardController?.hide()
        showFormCalculator = true
    }

    // Split Editor state
    var isSplitEditorMode by remember {
        mutableStateOf(openSplitEditorInitially || (editingTransaction != null && editingTransaction.splits.size > 2))
    }
    var hasCustomMultiSplits by remember(editingTransaction) {
        mutableStateOf(editingTransaction != null && editingTransaction.splits.size > 2)
    }
    val splitRows = remember(editingTransaction) {
        mutableStateListOf<EditableSplitRow>().apply {
            if (editingTransaction != null && editingTransaction.splits.isNotEmpty()) {
                editingTransaction.splits.forEach { s ->
                    add(
                        EditableSplitRow(
                            id = s.id,
                            accountId = s.accountId,
                            amountText = if (s.effectiveAmountMicros > 0L) {
                                CurrencyUtils.formatEditableMicros(s.effectiveAmountMicros, s.currencyCode, ratesMap)
                            } else "",
                            type = s.type,
                            memo = s.memo
                        )
                    )
                }
            }
        }
    }

    fun applyTransactionSuggestion(suggestion: TransactionSuggestion) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        description = suggestion.displayTitle
        dismissedSuggestionsForText = suggestion.displayTitle

        if (suggestion.isMultiSplit && suggestion.transaction.splits.size > 2) {
            hasCustomMultiSplits = true
            splitRows.clear()
            suggestion.transaction.splits.forEach { s ->
                splitRows.add(
                    EditableSplitRow(
                        id = GnuCashRepository.newGnuCashGuid(),
                        accountId = s.accountId,
                        amountText = if (s.effectiveAmountMicros > 0L) {
                            CurrencyUtils.formatEditableMicros(s.effectiveAmountMicros, s.currencyCode, ratesMap)
                        } else "",
                        type = s.type,
                        memo = s.memo
                    )
                )
            }
            if (amountExpression.isBlank() && suggestion.primaryAmountMicros > 0L) {
                val displayMicros = CurrencyUtils.convertMicros(
                    suggestion.primaryAmountMicros,
                    suggestion.currencyCode,
                    activeInputCurrency,
                    ratesMap
                )
                if (displayMicros > 0L) {
                    amountExpression = CurrencyUtils.formatEditableMicros(displayMicros, activeInputCurrency, ratesMap)
                }
            }
        } else {
            hasCustomMultiSplits = false
            val currPrimaryId = effectivePrimaryAccount?.id
            val fromId = suggestion.fromAccountId
            val toId = suggestion.toAccountId
            when {
                currPrimaryId != null && currPrimaryId == toId && !fromId.isNullOrBlank() -> {
                    transferAccountId = fromId
                    isCreditOnPrimary = false
                }
                currPrimaryId != null && currPrimaryId == fromId && !toId.isNullOrBlank() -> {
                    transferAccountId = toId
                    isCreditOnPrimary = true
                }
                contextAccountId != null && currPrimaryId != null -> {
                    // Opened inside a specific account: keep active account and adopt the matched category/counterparty + direction
                    val toAcc = toId?.let { accountMap[it] }
                    val fromAcc = fromId?.let { accountMap[it] }
                    when {
                        toAcc != null && toAcc.id != currPrimaryId && toAcc.type == AccountType.EXPENSE -> {
                            transferAccountId = toAcc.id
                            isCreditOnPrimary = true
                        }
                        fromAcc != null && fromAcc.id != currPrimaryId && fromAcc.type == AccountType.INCOME -> {
                            transferAccountId = fromAcc.id
                            isCreditOnPrimary = false
                        }
                        toAcc != null && toAcc.id != currPrimaryId -> {
                            transferAccountId = toAcc.id
                            isCreditOnPrimary = true
                        }
                        fromAcc != null && fromAcc.id != currPrimaryId -> {
                            transferAccountId = fromAcc.id
                            isCreditOnPrimary = false
                        }
                    }
                }
                !fromId.isNullOrBlank() && !toId.isNullOrBlank() -> {
                    selectedPrimaryAccountId = fromId
                    transferAccountId = toId
                    isCreditOnPrimary = true
                }
            }

            if (amountExpression.isBlank() && suggestion.primaryAmountMicros > 0L) {
                val targetCurr = activeInputCurrency
                val displayMicros = CurrencyUtils.convertMicros(
                    suggestion.primaryAmountMicros,
                    suggestion.currencyCode,
                    targetCurr,
                    ratesMap
                )
                if (displayMicros > 0L) {
                    amountExpression = CurrencyUtils.formatEditableMicros(displayMicros, targetCurr, ratesMap)
                }
            }
        }

        if (notes.isBlank() && suggestion.transaction.note.isNotBlank()) {
            notes = suggestion.transaction.note
        }

        focusManager.clearFocus()
        keyboardController?.hide()
        showFormCalculator = true
    }

    // Pickers
    var showTransferPicker by remember { mutableStateOf(false) }
    var splitAccountPickerIndex by remember { mutableStateOf<Int?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showRecurrenceDialog by remember { mutableStateOf(false) }

    fun evaluateAmountMicros(expr: String): Long {
        val trimmed = expr.trim()
        if (trimmed.isEmpty()) return 0L
        val direct = trimmed.replace(',', '.').toDoubleOrNull()
        val value = direct ?: InlineMathEvaluator.evaluateExpression(trimmed) ?: 0.0
        return (abs(value) * CurrencyUtils.MICROS_PER_MAJOR.toDouble()).roundToLong()
    }

    fun evaluateAmountCents(expr: String): Long =
        CurrencyUtils.microsToCents(evaluateAmountMicros(expr))

    fun syncSimpleToSplitRows() {
        if (hasCustomMultiSplits && splitRows.size >= 2) return
        val enteredMicros = evaluateAmountMicros(amountExpression)
        val pId = effectivePrimaryAccount?.id ?: postableAccounts.firstOrNull()?.id.orEmpty()
        val tId = transferAccountId.ifBlank { postableAccounts.firstOrNull { it.id != pId }?.id.orEmpty() }
        val pAccCurr = accountMap[pId]?.currency?.ifBlank { txnCurrency } ?: txnCurrency
        val tAccCurr = accountMap[tId]?.currency?.ifBlank { txnCurrency } ?: txnCurrency
        val pAmtText = if (enteredMicros > 0L) {
            val pMicros = CurrencyUtils.convertMicros(enteredMicros, activeInputCurrency, pAccCurr, ratesMap)
            CurrencyUtils.formatEditableMicros(pMicros, pAccCurr, ratesMap)
        } else ""
        val tAmtText = if (enteredMicros > 0L) {
            val tMicros = CurrencyUtils.convertMicros(enteredMicros, activeInputCurrency, tAccCurr, ratesMap)
            CurrencyUtils.formatEditableMicros(tMicros, tAccCurr, ratesMap)
        } else ""
        val pType = if (isCreditOnPrimary) SplitType.CREDIT else SplitType.DEBIT
        val tType = if (pType == SplitType.DEBIT) SplitType.CREDIT else SplitType.DEBIT
        splitRows.clear()
        if (pId.isNotBlank()) {
            splitRows.add(EditableSplitRow(GnuCashRepository.newGnuCashGuid(), pId, pAmtText, pType, ""))
        }
        if (tId.isNotBlank()) {
            splitRows.add(EditableSplitRow(GnuCashRepository.newGnuCashGuid(), tId, tAmtText, tType, ""))
        }
        activeSplitCalcIndex = splitRows.lastIndex.coerceAtLeast(0)
    }

    fun performSave() {
        val cleanTitle = description.trim()

        if (hasCustomMultiSplits && splitRows.size >= 2) {
            val txnId = editingTransaction?.id ?: GnuCashRepository.newGnuCashGuid()
            val builtSplits = splitRows.mapNotNull { row ->
                val rowMicros = evaluateAmountMicros(row.amountText)
                if (row.accountId.isBlank() || rowMicros <= 0L) null
                else {
                    val rowCurr = accountMap[row.accountId]?.currency?.ifBlank { txnCurrency } ?: txnCurrency
                    val valMicros = if (rowCurr.equals(txnCurrency, ignoreCase = true)) rowMicros
                    else CurrencyUtils.convertMicros(rowMicros, rowCurr, txnCurrency, ratesMap)
                    Split(
                        id = row.id.ifBlank { GnuCashRepository.newGnuCashGuid() },
                        transactionId = txnId,
                        accountId = row.accountId,
                        amountCents = CurrencyUtils.microsToCents(rowMicros),
                        type = row.type,
                        currencyCode = rowCurr,
                        memo = row.memo.trim(),
                        valueCents = CurrencyUtils.microsToCents(valMicros),
                        amountMicros = rowMicros,
                        valueMicros = valMicros
                    )
                }
            }
            if (builtSplits.size >= 2) {
                onSaveSplits(
                    TransactionWithSplits(
                        id = txnId,
                        title = cleanTitle,
                        timestamp = timestampMs,
                        note = notes.trim(),
                        transactionNumber = txnNumber.trim(),
                        currencyCode = txnCurrency,
                        isRecurring = selectedRecurrence != null,
                        recurrenceRule = selectedRecurrence?.name,
                        splits = builtSplits
                    )
                )
            }
            return
        }

        val enteredMicros = evaluateAmountMicros(amountExpression)
        val pId = effectivePrimaryAccount?.id ?: return
        val tId = transferAccountId.ifBlank { return }
        if (enteredMicros <= 0L || pId == tId) return

        // From = CREDIT account, To = DEBIT account
        val fromId = if (isCreditOnPrimary) pId else tId
        val toId = if (isCreditOnPrimary) tId else pId

        val fromCurr = accountMap[fromId]?.currency?.ifBlank { txnCurrency } ?: txnCurrency
        val toCurr = accountMap[toId]?.currency?.ifBlank { txnCurrency } ?: txnCurrency

        // Direct single-hop conversion from (enteredMicros, activeInputCurrency) to each split currency
        // avoids quantizing through an intermediate high-value currency (like ALT/XAU/BTC).
        val fromMicros = CurrencyUtils.convertMicros(enteredMicros, activeInputCurrency, fromCurr, ratesMap)
        val toMicros = CurrencyUtils.convertMicros(enteredMicros, activeInputCurrency, toCurr, ratesMap)
        val (effectiveTxnCurr, effectiveValueMicros) = when {
            fromCurr.equals(toCurr, ignoreCase = true) -> fromCurr to toMicros
            activeInputCurrency.equals(toCurr, ignoreCase = true) -> toCurr to toMicros
            activeInputCurrency.equals(fromCurr, ignoreCase = true) -> fromCurr to fromMicros
            else -> toCurr to toMicros
        }
        val effectiveValueCents = CurrencyUtils.microsToCents(effectiveValueMicros)

        if (editingTransaction != null) {
            val txnId = editingTransaction.id
            onSaveSplits(
                editingTransaction.copy(
                    title = cleanTitle,
                    timestamp = timestampMs,
                    note = notes.trim(),
                    transactionNumber = txnNumber.trim(),
                    currencyCode = effectiveTxnCurr,
                    isRecurring = selectedRecurrence != null || editingTransaction.isRecurring,
                    recurrenceRule = selectedRecurrence?.name ?: editingTransaction.recurrenceRule,
                    splits = listOf(
                        Split(
                            id = GnuCashRepository.newGnuCashGuid(),
                            transactionId = txnId,
                            accountId = toId,
                            amountCents = CurrencyUtils.microsToCents(toMicros),
                            type = SplitType.DEBIT,
                            currencyCode = toCurr,
                            valueCents = effectiveValueCents,
                            amountMicros = toMicros,
                            valueMicros = effectiveValueMicros
                        ),
                        Split(
                            id = GnuCashRepository.newGnuCashGuid(),
                            transactionId = txnId,
                            accountId = fromId,
                            amountCents = CurrencyUtils.microsToCents(fromMicros),
                            type = SplitType.CREDIT,
                            currencyCode = fromCurr,
                            valueCents = effectiveValueCents,
                            amountMicros = fromMicros,
                            valueMicros = effectiveValueMicros
                        )
                    )
                )
            )
        } else {
            onSaveSimple(
                cleanTitle,
                timestampMs,
                notes.trim(),
                fromId,
                toId,
                CurrencyUtils.microsToCents(enteredMicros),
                activeInputCurrency,
                txnNumber.trim(),
                enteredMicros
            )
        }

        selectedRecurrence?.let { freq ->
            onSaveSchedule(
                ScheduledTransaction(
                    id = UUID.randomUUID().toString(),
                    templateTitle = cleanTitle,
                    frequency = freq,
                    startDate = timestampMs,
                    nextRunDate = freq.nextRunDateFrom(timestampMs),
                    fromAccountId = fromId,
                    toAccountId = toId,
                    amountCents = effectiveValueCents.coerceAtLeast(1L),
                    currencyCode = effectiveTxnCurr,
                    isEnabled = true,
                    note = notes.trim()
                )
            )
        }
    }

    BackHandler {
        if (isSplitEditorMode) {
            isSplitEditorMode = false
        } else if (showFormCalculator) {
            showFormCalculator = false
        } else {
            onBack()
        }
    }

    if (isSplitEditorMode) {
        // =====================================================================
        // MODE 2: FULL-SCREEN SPLIT EDITOR + 5x4 PILL CALCULATOR (Screenshot 8)
        // =====================================================================
        val debitSumMicros = splitRows.filter { it.type == SplitType.DEBIT }.sumOf { row ->
            val m = evaluateAmountMicros(row.amountText)
            val rowCurr = accountMap[row.accountId]?.currency?.ifBlank { txnCurrency } ?: txnCurrency
            CurrencyUtils.convertMicros(m, rowCurr, txnCurrency, ratesMap)
        }
        val creditSumMicros = splitRows.filter { it.type == SplitType.CREDIT }.sumOf { row ->
            val m = evaluateAmountMicros(row.amountText)
            val rowCurr = accountMap[row.accountId]?.currency?.ifBlank { txnCurrency } ?: txnCurrency
            CurrencyUtils.convertMicros(m, rowCurr, txnCurrency, ratesMap)
        }
        val imbalanceMicros = debitSumMicros - creditSumMicros
        val isBalanced = abs(imbalanceMicros) <= CurrencyUtils.MICROS_PER_CENT && debitSumMicros > 0L

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(headerColor)
                        .statusBarsPadding()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { isSplitEditorMode = false },
                            modifier = Modifier.testTag("split_editor_back")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = if (isTr) "Geri" else "Back", tint = Color.White)
                        }
                        Text(
                            text = if (isTr) "Bölünmüş Düzenleyici" else "Split Editor",
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 10.dp)
                        )
                        IconButton(
                            onClick = {
                                val nextType = if (imbalanceMicros > 0L) SplitType.CREDIT else SplitType.DEBIT
                                val defaultAcc = postableAccounts.firstOrNull { acc ->
                                    splitRows.none { it.accountId == acc.id }
                                }?.id ?: postableAccounts.firstOrNull()?.id.orEmpty()
                                val defaultAccCurr = accountMap[defaultAcc]?.currency?.ifBlank { txnCurrency } ?: txnCurrency
                                val autoAmt = if (imbalanceMicros != 0L) {
                                    val targetMicros = CurrencyUtils.convertMicros(abs(imbalanceMicros), txnCurrency, defaultAccCurr, ratesMap)
                                    CurrencyUtils.formatEditableMicros(targetMicros, defaultAccCurr, ratesMap)
                                } else ""
                                splitRows.add(
                                    EditableSplitRow(
                                        id = UUID.randomUUID().toString(),
                                        accountId = defaultAcc,
                                        amountText = autoAmt,
                                        type = nextType,
                                        memo = ""
                                    )
                                )
                                activeSplitCalcIndex = splitRows.lastIndex
                            },
                            modifier = Modifier.testTag("split_editor_add_row")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Add Split", tint = Color.White)
                        }
                        IconButton(
                            enabled = isBalanced,
                            onClick = {
                                val primaryMatch = splitRows.size == 2 &&
                                    splitRows.any { it.accountId == effectivePrimaryAccount?.id } &&
                                    splitRows[0].type != splitRows[1].type &&
                                    splitRows[0].accountId != splitRows[1].accountId
                                hasCustomMultiSplits = !primaryMatch
                                if (primaryMatch) {
                                    val first = splitRows.first()
                                    val second = splitRows.last()
                                    val firstCurr = accountMap[first.accountId]?.currency?.ifBlank { txnCurrency } ?: txnCurrency
                                    val firstMicros = evaluateAmountMicros(first.amountText)
                                    val displayMicros = CurrencyUtils.convertMicros(firstMicros, firstCurr, activeInputCurrency, ratesMap)
                                    amountExpression = if (displayMicros > 0L) {
                                        CurrencyUtils.formatEditableMicros(displayMicros, activeInputCurrency, ratesMap)
                                    } else ""
                                    transferAccountId = if (first.accountId == effectivePrimaryAccount?.id) second.accountId else first.accountId
                                    isCreditOnPrimary = (if (first.accountId == effectivePrimaryAccount?.id) first.type else second.type) == SplitType.CREDIT
                                } else {
                                    val displayMicros = CurrencyUtils.convertMicros(debitSumMicros, txnCurrency, activeInputCurrency, ratesMap)
                                    amountExpression = if (displayMicros > 0L) {
                                        CurrencyUtils.formatEditableMicros(displayMicros, activeInputCurrency, ratesMap)
                                    } else ""
                                }
                                isSplitEditorMode = false
                            },
                            modifier = Modifier.testTag("split_editor_done")
                        ) {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = if (isTr) "Tamam" else "Done",
                                tint = if (isBalanced) Color.White else Color.White.copy(alpha = 0.35f)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                // Imbalance Status Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isTr) "Dengesizlik:" else "Imbalance:",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 15.sp
                    )
                    Text(
                        text = CurrencyUtils.formatMicros(abs(imbalanceMicros), txnCurrency, strings.language.locale),
                        color = if (isBalanced || imbalanceMicros == 0L) MaterialTheme.colorScheme.onSurface else ExpenseRed,
                        fontSize = 15.sp,
                        fontWeight = if (isBalanced || imbalanceMicros == 0L) FontWeight.Normal else FontWeight.Bold
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)

                // Scrollable Split Rows
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                ) {
                    itemsIndexed(splitRows, key = { _, row -> row.id }) { idx, row ->
                        val isActiveRow = idx == activeSplitCalcIndex
                        val rowAccount = accountMap[row.accountId]
                        val rowCurrSym = SupportedCurrencies.symbolFor(rowAccount?.currency ?: txnCurrency)
                        val isCredit = row.type == SplitType.CREDIT
                        val (debitLabel, creditLabel) = splitToggleLabels(rowAccount?.type, isTr)
                        val activeLabel = if (isCredit) creditLabel else debitLabel
                        val financeColors = LocalFinanceColors.current
                        val amountColor = if (isCredit) financeColors.expense else financeColors.income
                        val signedDisplay = if (row.amountText.isBlank()) "" else if (isCredit) "-${row.amountText}" else row.amountText

                        val rowBg by animateColorAsState(
                            targetValue = if (isActiveRow) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surface,
                            animationSpec = tween(180),
                            label = "splitRowBg"
                        )
                        val animatedSplitAmountColor by animateColorAsState(
                            targetValue = amountColor,
                            animationSpec = tween(180),
                            label = "splitRowAmtColor"
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem(placementSpec = AlvetakMotion.itemPlacementSpring())
                                .background(rowBg)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    focusManager.clearFocus()
                                    keyboardController?.hide()
                                    activeSplitCalcIndex = idx
                                }
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isTr) "Tutar" else "Amount",
                                        color = if (isActiveRow) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 12.sp
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = rowCurrSym,
                                            color = amountColor,
                                            fontSize = 20.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = signedDisplay.ifBlank { "0" },
                                            color = if (signedDisplay.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else amountColor,
                                            fontSize = 22.sp,
                                            fontWeight = FontWeight.Normal
                                        )
                                        if (isActiveRow) {
                                            Box(
                                                modifier = Modifier
                                                    .padding(start = 2.dp)
                                                    .width(2.dp)
                                                    .height(24.dp)
                                                    .background(MaterialTheme.colorScheme.primary)
                                            )
                                        }
                                    }
                                }

                                Text(
                                    text = activeLabel,
                                    color = amountColor,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Switch(
                                    checked = isCredit,
                                    onCheckedChange = { checked ->
                                        splitRows[idx] = row.copy(type = if (checked) SplitType.CREDIT else SplitType.DEBIT)
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = ExpenseRed.copy(alpha = 0.72f),
                                        uncheckedThumbColor = Color.White,
                                        uncheckedTrackColor = GnuCashGreen.copy(alpha = 0.65f)
                                    )
                                )
                                IconButton(
                                    onClick = {
                                        if (splitRows.size > 1) {
                                            splitRows.removeAt(idx)
                                            activeSplitCalcIndex = activeSplitCalcIndex.coerceIn(0, (splitRows.size - 1).coerceAtLeast(0))
                                        }
                                    },
                                    enabled = splitRows.size > 1
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "Remove Split",
                                        tint = if (splitRows.size > 1) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.outlineVariant
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // Full Colon Path Account Dropdown Row
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { splitAccountPickerIndex = idx }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = fullPathMap[row.accountId] ?: rowAccount?.name ?: (if (isTr) "Hesap seç..." else "Select account..."),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 16.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            // Memo Input
                            GnuCashUnderlinedField(
                                value = row.memo,
                                onValueChange = { splitRows[idx] = row.copy(memo = it) },
                                placeholder = if (isTr) "Not" else "Memo",
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        HorizontalDivider(
                            color = if (isActiveRow) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            thickness = 1.dp
                        )
                    }
                }

                // Pinned 5x4 GnuCash Pill Calculator Keyboard (Exact Screenshot 8)
                GnuCashCalculatorKeyboard(
                    onKey = { key ->
                        val targetIdx = activeSplitCalcIndex.coerceIn(0, (splitRows.size - 1).coerceAtLeast(0))
                        if (targetIdx in splitRows.indices) {
                            val current = splitRows[targetIdx].amountText
                            val updated = applyCalculatorKey(current, key)
                            splitRows[targetIdx] = splitRows[targetIdx].copy(amountText = updated)
                        }
                    },
                    modifier = Modifier.navigationBarsPadding()
                )
            }
        }
    } else {
        // =====================================================================
        // MODE 1: FULL-SCREEN NEW / EDIT TRANSACTION FORM (Screenshot 7)
        // =====================================================================
        val (debitLabel, creditLabel) = splitToggleLabels(effectivePrimaryAccount?.type, isTr)
        val switchLabel = if (isCreditOnPrimary) creditLabel else debitLabel
        val financeColors = LocalFinanceColors.current
        val amountAccentColor by animateColorAsState(
            targetValue = if (isCreditOnPrimary) financeColors.expense else financeColors.income,
            animationSpec = tween(200),
            label = "txnEditorAccentColor"
        )

        val dateFormatter = remember(strings.language) {
            SimpleDateFormat(
                if (isTr) "d MMM yyyy" else "MMM d, yyyy",
                strings.language.locale
            )
        }
        val timeFormatter = remember(strings.language) {
            SimpleDateFormat(
                if (isTr) "HH:mm:ss" else "h:mm:ss a",
                strings.language.locale
            )
        }

        val canSave = if (hasCustomMultiSplits && splitRows.size >= 2) {
            val d = splitRows.filter { it.type == SplitType.DEBIT }.sumOf { row ->
                val m = evaluateAmountMicros(row.amountText)
                val rowCurr = accountMap[row.accountId]?.currency?.ifBlank { txnCurrency } ?: txnCurrency
                CurrencyUtils.convertMicros(m, rowCurr, txnCurrency, ratesMap)
            }
            val c = splitRows.filter { it.type == SplitType.CREDIT }.sumOf { row ->
                val m = evaluateAmountMicros(row.amountText)
                val rowCurr = accountMap[row.accountId]?.currency?.ifBlank { txnCurrency } ?: txnCurrency
                CurrencyUtils.convertMicros(m, rowCurr, txnCurrency, ratesMap)
            }
            kotlin.math.abs(d - c) <= CurrencyUtils.MICROS_PER_CENT && d > 0L
        } else {
            evaluateAmountMicros(amountExpression) > 0L && effectivePrimaryAccount != null && transferAccountId.isNotBlank() && transferAccountId != effectivePrimaryAccount.id
        }

        val transactionSuggestions by produceState(
            initialValue = emptyList<TransactionSuggestion>(),
            description,
            allTransactions,
            accountMap,
            fullPathMap,
            effectivePrimaryAccount?.id,
            editingTransaction?.id,
            descriptionFocused,
            dismissedSuggestionsForText
        ) {
            val trimmed = description.trim()
            if (!descriptionFocused || trimmed.isEmpty() || description == dismissedSuggestionsForText) {
                value = emptyList()
            } else {
                if (allTransactions.size > 150) {
                    delay(35)
                }
                value = withContext(Dispatchers.Default) {
                    TransactionSuggestionEngine.search(
                        query = trimmed,
                        allTransactions = allTransactions,
                        accountMap = accountMap,
                        fullPathMap = fullPathMap,
                        primaryAccountId = effectivePrimaryAccount?.id,
                        excludeTransactionId = editingTransaction?.id,
                        maxResults = 6
                    )
                }
            }
        }

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(headerColor)
                        .statusBarsPadding()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("txn_editor_back")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = if (isTr) "Geri" else "Back", tint = Color.White)
                        }
                        Text(
                            text = if (editingTransaction != null) {
                                if (isTr) "İşlemi düzenle" else "Edit transaction"
                            } else {
                                if (isTr) "Yeni işlem" else "New transaction"
                            },
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 10.dp)
                        )
                        IconButton(
                            onClick = { performSave() },
                            enabled = canSave,
                            modifier = Modifier.testTag("save_transaction_button")
                        ) {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = if (isTr) "Kaydet" else "Save",
                                tint = if (canSave) Color.White else Color.White.copy(alpha = 0.4f)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .imePadding()
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .verticalScroll(rememberScrollState())
                ) {
                    // 1. Description Row (Clean native GnuCash floating label + crisp orange focus underline — zero distractions)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Text(
                            text = if (isTr) "Açıklama" else "Description",
                            color = if (descriptionFocused || description.isEmpty()) GnuCashOrange else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        BasicTextField(
                            value = description,
                            onValueChange = {
                                description = it
                                if (it != dismissedSuggestionsForText) {
                                    dismissedSuggestionsForText = null
                                }
                            },
                            singleLine = true,
                            cursorBrush = SolidColor(GnuCashOrange),
                            textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 18.sp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { st ->
                                    descriptionFocused = st.isFocused
                                    if (st.isFocused) showFormCalculator = false
                                }
                                .testTag("txn_title_input")
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        HorizontalDivider(
                            color = if (descriptionFocused) GnuCashOrange else MaterialTheme.colorScheme.outline,
                            thickness = if (descriptionFocused) 2.dp else 1.dp
                        )

                        AnimatedVisibility(visible = transactionSuggestions.isNotEmpty()) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp)
                                    .testTag("txn_description_suggestions_panel"),
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                tonalElevation = 3.dp,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.History,
                                            contentDescription = null,
                                            tint = GnuCashOrange,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (isTr) {
                                                "Geçmiş işlemlerden öneriler (${transactionSuggestions.size})"
                                            } else {
                                                "Past transaction matches (${transactionSuggestions.size})"
                                            },
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(
                                            onClick = { dismissedSuggestionsForText = description },
                                            modifier = Modifier.testTag("txn_suggestions_dismiss")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = if (isTr) "Önerileri kapat" else "Dismiss suggestions",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                                    transactionSuggestions.forEachIndexed { idx, suggestion ->
                                        val displayViewMicros = CurrencyUtils.convertMicros(
                                            suggestion.primaryAmountMicros,
                                            suggestion.currencyCode,
                                            activeInputCurrency,
                                            ratesMap
                                        )
                                        val formattedAmt = CurrencyUtils.formatMicros(
                                            displayViewMicros,
                                            activeInputCurrency,
                                            strings.language.locale
                                        )
                                        val dateShort = DateFormatUtils.formatRelativeShortDate(
                                            suggestion.lastTimestamp,
                                            strings.language
                                        )
                                        val dirColor = when (suggestion.isCreditOnPrimary) {
                                            true -> financeColors.expense
                                            false -> financeColors.income
                                            null -> MaterialTheme.colorScheme.onSurface
                                        }
                                        val dirLabel = when (suggestion.isCreditOnPrimary) {
                                            true -> creditLabel
                                            false -> debitLabel
                                            null -> null
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { applyTransactionSuggestion(suggestion) }
                                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                                .testTag("txn_suggestion_item_$idx"),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text(
                                                        text = suggestion.displayTitle,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        fontSize = 14.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f, fill = false)
                                                    )
                                                    if (suggestion.usageCount > 1) {
                                                        Spacer(modifier = Modifier.width(6.dp))
                                                        Surface(
                                                            shape = RoundedCornerShape(4.dp),
                                                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                                        ) {
                                                            Text(
                                                                text = "${suggestion.usageCount}×",
                                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                                fontSize = 10.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                            )
                                                        }
                                                    }
                                                    if (suggestion.isMultiSplit) {
                                                        Spacer(modifier = Modifier.width(5.dp))
                                                        Surface(
                                                            shape = RoundedCornerShape(4.dp),
                                                            color = MaterialTheme.colorScheme.secondaryContainer
                                                        ) {
                                                            Text(
                                                                text = "⑂ ${suggestion.transaction.splits.size}",
                                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                                fontSize = 10.sp,
                                                                fontWeight = FontWeight.SemiBold,
                                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    if (dirLabel != null) {
                                                        Text(
                                                            text = dirLabel,
                                                            color = dirColor,
                                                            fontSize = 11.sp,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                        Text(
                                                            text = " · ",
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            fontSize = 11.sp
                                                        )
                                                    }
                                                    Text(
                                                        text = suggestion.accountSummaryPath,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        fontSize = 11.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                if (suggestion.matchSource == SuggestionMatchSource.NOTE && suggestion.transaction.note.isNotBlank()) {
                                                    Text(
                                                        text = "${if (isTr) "Not" else "Note"}: ${suggestion.transaction.note}",
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                                        fontSize = 11.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column(horizontalAlignment = Alignment.End) {
                                                Text(
                                                    text = formattedAmt,
                                                    color = dirColor,
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1
                                                )
                                                Text(
                                                    text = dateShort,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    fontSize = 10.sp,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                        if (idx < transactionSuggestions.lastIndex) {
                                            HorizontalDivider(
                                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                                modifier = Modifier.padding(horizontal = 12.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    // 2. Amount + Input Currency Switcher + Expense/Income Switch + Split Editor Icon
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                                showFormCalculator = true
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .testTag("txn_amount_row"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box {
                            Surface(
                                onClick = { showInputCurrencyMenu = true },
                                color = if (!activeInputCurrency.equals(txnCurrency, ignoreCase = true)) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .padding(end = 10.dp)
                                    .testTag("txn_input_currency_selector")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = activeInputSymbol,
                                        color = if (!activeInputCurrency.equals(txnCurrency, ignoreCase = true)) MaterialTheme.colorScheme.primary else amountAccentColor,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Icon(
                                        imageVector = Icons.Default.ArrowDropDown,
                                        contentDescription = if (isTr) "Giriş Para Birimi" else "Input Currency",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = showInputCurrencyMenu,
                                onDismissRequest = { showInputCurrencyMenu = false },
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                allCurrencies.forEach { curr ->
                                    val isSelected = curr.code.equals(activeInputCurrency, ignoreCase = true)
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "${curr.code} (${curr.symbol.trim()}) · ${if (isTr) curr.nameTr else curr.nameEn}",
                                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                fontSize = 13.sp
                                            )
                                        },
                                        onClick = {
                                            val oldEnteredMicros = evaluateAmountMicros(amountExpression)
                                            if (oldEnteredMicros > 0L && !curr.code.equals(activeInputCurrency, ignoreCase = true)) {
                                                val convertedMicros = CurrencyUtils.convertMicros(oldEnteredMicros, activeInputCurrency, curr.code, ratesMap)
                                                amountExpression = CurrencyUtils.formatEditableMicros(convertedMicros, curr.code, ratesMap)
                                            }
                                            activeInputCurrency = curr.code
                                            showInputCurrencyMenu = false
                                        }
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = amountExpression.ifBlank { if (isTr) "Tutar" else "Amount" },
                                color = if (amountExpression.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else amountAccentColor,
                                fontSize = 20.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (showFormCalculator) {
                                Box(
                                    modifier = Modifier
                                        .padding(start = 2.dp)
                                        .width(2.dp)
                                        .height(22.dp)
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                            }
                        }

                        Text(
                            text = switchLabel,
                            color = amountAccentColor,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = isCreditOnPrimary,
                            onCheckedChange = { isCreditOnPrimary = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = ExpenseRed.copy(alpha = 0.72f),
                                uncheckedThumbColor = Color.White,
                                uncheckedTrackColor = GnuCashGreen.copy(alpha = 0.65f)
                            ),
                            modifier = Modifier.testTag("txn_type_switch")
                        )

                        Spacer(modifier = Modifier.width(6.dp))

                        // Split Editor Icon (⑂)
                        IconButton(
                            onClick = {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                                showFormCalculator = false
                                syncSimpleToSplitRows()
                                isSplitEditorMode = true
                            },
                            modifier = Modifier.testTag("txn_open_split_editor")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.CallSplit,
                                contentDescription = if (isTr) "Bölünmüş Düzenleyici" else "Split Editor",
                                tint = if (hasCustomMultiSplits) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    // Live FX Conversion Pill when entering in a currency different from either account
                    if (previewTargetCurr != null) {
                        val previewEnteredMicros = evaluateAmountMicros(amountExpression)
                        val previewSavedMicros = if (previewEnteredMicros > 0L) {
                            CurrencyUtils.convertMicros(previewEnteredMicros, activeInputCurrency, previewTargetCurr, ratesMap)
                        } else 0L
                        val relRate = CurrencyUtils.rateRelativeTo(activeInputCurrency, previewTargetCurr, ratesMap)
                        val rateText = "1 $activeInputCurrency = ${CurrencyUtils.formatRate(relRate, previewTargetCurr, strings.language.locale)}"
                        val savedText = if (previewSavedMicros > 0L) {
                            val enteredFmt = CurrencyUtils.formatMicros(previewEnteredMicros, activeInputCurrency, strings.language.locale)
                            val savedFmt = CurrencyUtils.formatMicros(previewSavedMicros, previewTargetCurr, strings.language.locale)
                            "$enteredFmt ≈ $savedFmt · $rateText"
                        } else {
                            if (isTr) "⇄ Otomatik çeviri → $previewTargetCurr · $rateText"
                            else "⇄ Auto-converts → $previewTargetCurr · $rateText"
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, bottom = 10.dp)
                                .testTag("txn_input_conversion_preview")
                        ) {
                            Text(
                                text = savedText,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), modifier = Modifier.padding(start = 52.dp))

                    // 3. Transfer Account Full Colon Path Dropdown (Varlık:#Nakit ▾)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showFormCalculator = false
                                if (hasCustomMultiSplits) {
                                    isSplitEditorMode = true
                                } else {
                                    showTransferPicker = true
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 16.dp)
                            .testTag("txn_transfer_account_row"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccountBalance,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Text(
                            text = if (hasCustomMultiSplits) {
                                if (isTr) "${splitRows.size} bölünmüş hesap" else "${splitRows.size} splits"
                            } else {
                                fullPathMap[transferAccountId] ?: accountMap[transferAccountId]?.name
                                    ?: (if (isTr) "Transfer hesabı seç" else "Select transfer account")
                            },
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 16.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Dedicated prominent Split Transaction row so multi-split editing is always clearly visible
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                                showFormCalculator = false
                                syncSimpleToSplitRows()
                                isSplitEditorMode = true
                            }
                            .padding(start = 52.dp, end = 16.dp, top = 0.dp, bottom = 12.dp)
                            .testTag("txn_split_row_button"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (hasCustomMultiSplits) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.CallSplit,
                                    contentDescription = null,
                                    tint = if (hasCustomMultiSplits) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (hasCustomMultiSplits) {
                                        if (isTr) "Bölünmüş İşlem (${splitRows.size} kalem) · Düzenle"
                                        else "Split Transaction (${splitRows.size} splits) · Edit"
                                    } else {
                                        if (isTr) "İşlemi Böl (Split)" else "Split Transaction"
                                    },
                                    color = if (hasCustomMultiSplits) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), modifier = Modifier.padding(start = 52.dp))

                    // 4. Date & Time Row (Exact Screenshot 7)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.CalendarToday,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(4.dp))
                                .clickable {
                                    showFormCalculator = false
                                    showDatePicker = true
                                }
                                .padding(vertical = 6.dp)
                                .testTag("txn_date_picker_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = dateFormatter.format(Date(timestampMs)),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 15.sp
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(4.dp))
                                .clickable {
                                    showFormCalculator = false
                                    showTimePicker = true
                                }
                                .padding(vertical = 6.dp)
                                .testTag("txn_time_picker_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = timeFormatter.format(Date(timestampMs)),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 15.sp
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), modifier = Modifier.padding(start = 52.dp))

                    // 5. Number Row ("123" + Number field)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "123",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(36.dp)
                        )
                        GnuCashUnderlinedField(
                            value = txnNumber,
                            onValueChange = { txnNumber = it },
                            placeholder = if (isTr) "Numara" else "Number",
                            onFocused = { showFormCalculator = false },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), modifier = Modifier.padding(start = 52.dp))

                    // 6. Notes Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Notes,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        GnuCashUnderlinedField(
                            value = notes,
                            onValueChange = { notes = it },
                            placeholder = if (isTr) "Notlar" else "Notes",
                            onFocused = { showFormCalculator = false },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), modifier = Modifier.padding(start = 52.dp))

                    // 7. Schedule Row ("Tap to create schedule ▾")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showFormCalculator = false
                                showRecurrenceDialog = true
                            }
                            .padding(horizontal = 16.dp, vertical = 18.dp)
                            .testTag("txn_schedule_row"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Repeat,
                            contentDescription = null,
                            tint = if (selectedRecurrence != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Text(
                            text = selectedRecurrence?.let { freq ->
                                if (isTr) "Planlı: ${strings.frequencyName(freq)}" else "Scheduled: ${freq.displayName}"
                            } ?: if (isTr) "Planlamak için dokunun" else "Tap to create schedule",
                            color = if (selectedRecurrence != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 17.sp,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Built-in GnuCash 5x4 Pill Calculator when Amount row is focused
                AnimatedVisibility(
                    visible = showFormCalculator,
                    enter = AlvetakMotion.keyboardEnter(),
                    exit = AlvetakMotion.keyboardExit()
                ) {
                    GnuCashCalculatorKeyboard(
                        onKey = { key ->
                            amountExpression = applyCalculatorKey(amountExpression, key)
                        },
                        modifier = Modifier.navigationBarsPadding()
                    )
                }
            }
        }
    }

    // Transfer Account Search Picker
    if (showTransferPicker) {
        AccountSearchPickerDialog(
            title = if (isTr) "Transfer Hesabı" else "Transfer Account",
            selectedAccountId = transferAccountId,
            accounts = postableAccounts.filter { it.id != effectivePrimaryAccount?.id },
            onDismiss = { showTransferPicker = false },
            onAccountSelected = { id ->
                transferAccountId = id
                showTransferPicker = false
            }
        )
    }

    // Split Row Account Picker
    splitAccountPickerIndex?.let { rowIdx ->
        if (rowIdx in splitRows.indices) {
            AccountSearchPickerDialog(
                title = if (isTr) "Bölünmüş Hesap" else "Split Account",
                selectedAccountId = splitRows[rowIdx].accountId,
                accounts = postableAccounts,
                onDismiss = { splitAccountPickerIndex = null },
                onAccountSelected = { id ->
                    splitRows[rowIdx] = splitRows[rowIdx].copy(accountId = id)
                    splitAccountPickerIndex = null
                }
            )
        }
    }

    // Date Picker Dialog (Themed, UTC-midnight safe)
    if (showDatePicker) {
        val localInitCal = Calendar.getInstance().apply { timeInMillis = timestampMs }
        val initUtcMs = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(
                localInitCal.get(Calendar.YEAR),
                localInitCal.get(Calendar.MONTH),
                localInitCal.get(Calendar.DAY_OF_MONTH)
            )
        }.timeInMillis
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initUtcMs)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            colors = com.example.ui.components.alvetakDatePickerColors(),
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { pickedDateMs ->
                            // Unpack UTC date components so local timezone offset never shifts the picked day
                            val utcPicked = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
                                timeInMillis = pickedDateMs
                            }
                            val oldCal = Calendar.getInstance().apply { timeInMillis = timestampMs }
                            val newCal = Calendar.getInstance().apply {
                                timeInMillis = timestampMs
                                set(Calendar.YEAR, utcPicked.get(Calendar.YEAR))
                                set(Calendar.MONTH, utcPicked.get(Calendar.MONTH))
                                set(Calendar.DAY_OF_MONTH, utcPicked.get(Calendar.DAY_OF_MONTH))
                                set(Calendar.HOUR_OF_DAY, oldCal.get(Calendar.HOUR_OF_DAY))
                                set(Calendar.MINUTE, oldCal.get(Calendar.MINUTE))
                                set(Calendar.SECOND, oldCal.get(Calendar.SECOND))
                            }
                            timestampMs = newCal.timeInMillis
                        }
                        showDatePicker = false
                    }
                ) { Text(if (isTr) "Tamam" else "OK", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text(strings.cancel, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        ) {
            DatePicker(state = datePickerState, colors = com.example.ui.components.alvetakDatePickerColors())
        }
    }

    // Time Picker Bottom Sheet
    if (showTimePicker) {
        val cal = remember(timestampMs) { Calendar.getInstance().apply { timeInMillis = timestampMs } }
        val timeState = rememberTimePickerState(
            initialHour = cal.get(Calendar.HOUR_OF_DAY),
            initialMinute = cal.get(Calendar.MINUTE),
            is24Hour = isTr
        )
        com.example.ui.components.AlvetakBottomSheet(
            onDismissRequest = { showTimePicker = false },
            title = if (isTr) "Saat Seç" else "Select Time",
            titleIcon = Icons.Default.Schedule,
            footer = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = { showTimePicker = false }) {
                        Text(strings.cancel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    androidx.compose.material3.Button(
                        onClick = {
                            val updated = Calendar.getInstance().apply {
                                timeInMillis = timestampMs
                                set(Calendar.HOUR_OF_DAY, timeState.hour)
                                set(Calendar.MINUTE, timeState.minute)
                                set(Calendar.SECOND, 0)
                            }
                            timestampMs = updated.timeInMillis
                            showTimePicker = false
                        },
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = GnuCashGreen,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text(if (isTr) "Tamam" else "OK", fontWeight = FontWeight.Bold) }
                }
            }
        ) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                TimePicker(state = timeState)
            }
        }
    }

    // Recurrence Schedule Bottom Sheet
    if (showRecurrenceDialog) {
        com.example.ui.components.AlvetakBottomSheet(
            onDismissRequest = { showRecurrenceDialog = false },
            title = if (isTr) "Tekrarlama Planı" else "Recurrence Schedule",
            titleIcon = Icons.Default.Repeat
        ) {
            val options: List<RecurrenceFrequency?> = listOf(null) + RecurrenceFrequency.entries
            options.forEach { opt ->
                val isSel = selectedRecurrence == opt
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer)
                        .clickable {
                            selectedRecurrence = opt
                            showRecurrenceDialog = false
                        }
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = opt?.let { if (isTr) strings.frequencyName(it) else it.displayName }
                            ?: if (isTr) "Tekrar yok" else "No recurrence",
                        color = if (isSel) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 15.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun GnuCashUnderlinedField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    onFocused: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    Column(modifier = modifier) {
        Box(modifier = Modifier.fillMaxWidth()) {
            if (value.isEmpty()) {
                Text(text = placeholder, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 16.sp)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                cursorBrush = SolidColor(GnuCashOrange),
                textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged {
                        focused = it.isFocused
                        if (it.isFocused) onFocused()
                    }
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        HorizontalDivider(
            color = if (focused) GnuCashOrange else MaterialTheme.colorScheme.outline,
            thickness = if (focused) 1.5.dp else 1.dp
        )
    }
}

private fun splitToggleLabels(accountType: AccountType?, isTr: Boolean): Pair<String, String> {
    return when (accountType) {
        AccountType.EXPENSE -> if (isTr) "Gider" to "İade" else "Expense" to "Rebate"
        AccountType.INCOME -> if (isTr) "Ücret" to "Gelir" else "Charge" to "Income"
        AccountType.LIABILITY -> if (isTr) "Ödeme" to "Borç" else "Payment" to "Charge"
        AccountType.EQUITY -> if (isTr) "Azalış" to "Artış" else "Decrease" to "Increase"
        else -> if (isTr) "Giriş" to "Harca" else "Receive" to "Spend"
    }
}

private fun applyCalculatorKey(current: String, key: String): String {
    return when (key) {
        "AC" -> ""
        "BACKSPACE" -> if (current.isNotEmpty()) current.dropLast(1) else ""
        "=" -> {
            if (current.isBlank()) ""
            else {
                val res = InlineMathEvaluator.evaluateExpression(current)
                if (res != null && res.isFinite()) InlineMathEvaluator.formatNumberClean(abs(res))
                else current
            }
        }
        else -> current + key
    }
}

/**
 * Exact GnuCash Android 5x4 Pill Calculator Keyboard (Screenshot 8):
 * Row 1: AC  (   )   ÷
 * Row 2: 7   8   9   ×
 * Row 3: 4   5   6   -
 * Row 4: 1   2   3   +
 * Row 5: 0   .   ⌫   =
 */
@Composable
fun GnuCashCalculatorKeyboard(
    onKey: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val rows = listOf(
        listOf("AC", "(", ")", "÷"),
        listOf("7", "8", "9", "×"),
        listOf("4", "5", "6", "-"),
        listOf("1", "2", "3", "+"),
        listOf("0", ".", "BACKSPACE", "=")
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(GnuCashCalcBg)
            .padding(horizontal = 8.dp, vertical = 8.dp)
            .testTag("gnucash_calc_keyboard"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        rows.forEach { rowKeys ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                rowKeys.forEach { key ->
                    val bgColor = when (key) {
                        "AC", "BACKSPACE" -> GnuCashCalcUtility
                        "÷", "×", "-", "+" -> GnuCashCalcOperator
                        "=" -> GnuCashCalcEquals
                        else -> GnuCashCalcNumber
                    }
                    Surface(
                        onClick = {
                            haptic.performHapticFeedback(
                                if (key == "=" || key == "AC") HapticFeedbackType.LongPress
                                else HapticFeedbackType.TextHandleMove
                            )
                            onKey(key)
                        },
                        shape = RoundedCornerShape(50),
                        color = bgColor,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .tactilePress(0.92f)
                            .testTag("calc_key_$key")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (key == "BACKSPACE") {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Backspace,
                                    contentDescription = "Backspace",
                                    tint = Color(0xFFE6ECE8),
                                    modifier = Modifier.size(22.dp)
                                )
                            } else {
                                Text(
                                    text = key,
                                    color = Color.White,
                                    fontSize = if (key == "AC") 19.sp else 23.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

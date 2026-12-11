package com.example.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.Account
import com.example.model.AccountType
import com.example.model.Split
import com.example.model.SplitType
import com.example.model.SupportedCurrencies
import com.example.model.TransactionWithSplits
import com.example.ui.components.AlvetakBottomSheet
import com.example.ui.components.AlvetakDialogSurface
import com.example.ui.components.alvetakDatePickerColors
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.ForestGreenPrimary
import com.example.ui.theme.GnuCashDarkCard
import com.example.ui.theme.GnuCashDarkCardElevated
import com.example.ui.theme.GnuCashDarkDivider
import com.example.ui.theme.GnuCashGreen
import com.example.ui.theme.GnuCashOrange
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.util.AccountSearchUtils
import com.example.ui.util.CurrencyUtils
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TransactionDialog(
    flatAccounts: List<Account>,
    baseCurrency: String,
    ratesMap: Map<String, Double>,
    initialAccountId: String? = null,
    onDismiss: () -> Unit,
    onSaveSimple: (title: String, timestamp: Long, note: String, fromAcc: String, toAcc: String, amountCents: Long, currencyCode: String, number: String) -> Unit,
    onSaveSplits: (TransactionWithSplits) -> Unit
) {
    val strings = LocalAppStrings.current

    var modeTabIndex by remember { mutableIntStateOf(0) }
    var title by remember { mutableStateOf("") }
    var amountInput by remember { mutableStateOf("") }
    var selectedCurrency by remember { mutableStateOf(baseCurrency) }
    var note by remember { mutableStateOf("") }
    var transactionNumber by remember { mutableStateOf("") }
    var selectedTimestamp by remember { mutableStateOf(System.currentTimeMillis()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showCalculator by remember { mutableStateOf(false) }

    val selectableAccounts = remember(flatAccounts) { flatAccounts.filter { !it.isPlaceholder } }
    val accountMap = remember(flatAccounts) { flatAccounts.associateBy { it.id } }

    var fromAccountId by remember {
        mutableStateOf(
            if (initialAccountId != null) initialAccountId
            else selectableAccounts.firstOrNull { it.type == AccountType.ASSET }?.id ?: selectableAccounts.firstOrNull()?.id ?: ""
        )
    }

    var toAccountId by remember {
        mutableStateOf(
            selectableAccounts.firstOrNull { it.id != fromAccountId && (it.type == AccountType.EXPENSE || it.type == AccountType.ASSET) }?.id
                ?: selectableAccounts.firstOrNull { it.id != fromAccountId }?.id ?: ""
        )
    }

    val customSplits = remember {
        mutableStateListOf(
            Split(UUID.randomUUID().toString(), "", fromAccountId, 0L, SplitType.CREDIT, selectedCurrency, ""),
            Split(UUID.randomUUID().toString(), "", toAccountId, 0L, SplitType.DEBIT, selectedCurrency, "")
        )
    }

    val totalDebits = customSplits.filter { it.type == SplitType.DEBIT }.sumOf { it.amountCents }
    val totalCredits = customSplits.filter { it.type == SplitType.CREDIT }.sumOf { it.amountCents }
    val isMultiSplitBalanced = totalDebits > 0 && totalDebits == totalCredits

    val dateFormat = remember(strings.language) { SimpleDateFormat("EEE, dd MMM yyyy", strings.language.locale) }

    AlvetakBottomSheet(
        onDismissRequest = onDismiss,
        title = strings.newTransactionTitle,
        titleIcon = Icons.Default.ReceiptLong,
        titleIconTint = MaterialTheme.colorScheme.primary,
        scrollable = false,
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) {
                    Text(strings.cancel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        if (modeTabIndex == 0) {
                            val amountCents = ((amountInput.replace(',', '.').toDoubleOrNull() ?: 0.0) * 100.0).roundToLong()
                            if (title.isNotBlank() && amountCents > 0 && fromAccountId.isNotBlank() && toAccountId.isNotBlank()) {
                                onSaveSimple(title, selectedTimestamp, note, fromAccountId, toAccountId, amountCents, selectedCurrency, transactionNumber)
                            }
                        } else {
                            if (title.isNotBlank() && isMultiSplitBalanced) {
                                val txnId = UUID.randomUUID().toString()
                                val firstNativeCurr = customSplits.firstOrNull()?.let { accountMap[it.accountId]?.currency }
                                    ?: selectedCurrency
                                val finalSplits = customSplits.map { split ->
                                    val accCurr = accountMap[split.accountId]?.currency ?: firstNativeCurr
                                    val nativeQty = CurrencyUtils.convertCents(split.amountCents, selectedCurrency, accCurr, ratesMap)
                                    val txnVal = CurrencyUtils.convertCents(split.amountCents, selectedCurrency, firstNativeCurr, ratesMap)
                                    split.copy(
                                        id = UUID.randomUUID().toString(),
                                        transactionId = txnId,
                                        amountCents = nativeQty,
                                        valueCents = txnVal,
                                        currencyCode = accCurr
                                    )
                                }
                                onSaveSplits(
                                    TransactionWithSplits(
                                        id = txnId,
                                        title = title,
                                        timestamp = selectedTimestamp,
                                        note = note,
                                        transactionNumber = transactionNumber,
                                        currencyCode = firstNativeCurr,
                                        splits = finalSplits
                                    )
                                )
                            }
                        }
                    },
                    enabled = if (modeTabIndex == 0) {
                        title.isNotBlank() && (amountInput.replace(',', '.').toDoubleOrNull() ?: 0.0) > 0 &&
                            fromAccountId.isNotBlank() && toAccountId.isNotBlank() && fromAccountId != toAccountId
                    } else {
                        title.isNotBlank() && isMultiSplitBalanced
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GnuCashGreen,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("save_transaction_button")
                ) {
                    Text(strings.recordTransaction, fontWeight = FontWeight.Bold)
                }
            }
        }
    ) {
        TabRow(
            selectedTabIndex = modeTabIndex,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.onSurface,
            indicator = { tabPositions ->
                if (modeTabIndex < tabPositions.size) {
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(tabPositions[modeTabIndex]),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            },
            modifier = Modifier.clip(RoundedCornerShape(10.dp))
        ) {
            Tab(
                selected = modeTabIndex == 0,
                onClick = { modeTabIndex = 0 },
                text = {
                    Text(
                        strings.transferMode,
                        fontWeight = FontWeight.SemiBold,
                        color = if (modeTabIndex == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            )
            Tab(
                selected = modeTabIndex == 1,
                onClick = { modeTabIndex = 1 },
                text = {
                    Text(
                        strings.multiSplitMode,
                        fontWeight = FontWeight.SemiBold,
                        color = if (modeTabIndex == 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            )
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 480.dp)
                .weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
                    item {
                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            label = { Text("${strings.titlePayeeLabel} *") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("transaction_title_input"),
                            singleLine = true
                        )
                    }

                    // Currency Chips
                    item {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            SupportedCurrencies.ALL.forEach { curr ->
                                FilterChip(
                                    selected = selectedCurrency == curr.code,
                                    onClick = { selectedCurrency = curr.code },
                                    label = { Text("${curr.code} (${curr.symbol.trim()})", fontSize = 11.sp) }
                                )
                            }
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { showDatePicker = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(dateFormat.format(Date(selectedTimestamp)), maxLines = 1)
                            }

                            FilledTonalButton(
                                onClick = { showCalculator = !showCalculator },
                                modifier = Modifier.testTag("calculator_toggle")
                            ) {
                                Icon(Icons.Default.Calculate, contentDescription = strings.calcButton, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(strings.calcButton)
                            }
                        }
                    }

                    if (showCalculator) {
                        item {
                            CalculatorKeypad(
                                currentText = amountInput,
                                onResult = { calcVal -> amountInput = calcVal }
                            )
                        }
                    }

                    if (modeTabIndex == 0) {
                        item {
                            OutlinedTextField(
                                value = amountInput,
                                onValueChange = { input ->
                                    if (input.all { it.isDigit() || it == '.' || it == ',' }) {
                                        amountInput = input
                                    }
                                },
                                label = { Text("${strings.amountLabel} (${SupportedCurrencies.symbolFor(selectedCurrency)}) *") },
                                placeholder = { Text("0.00") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("amount_input"),
                                singleLine = true
                            )
                        }

                        item {
                            val fromAcc = accountMap[fromAccountId]
                            val toAcc = accountMap[toAccountId]
                            val parsedCents = ((amountInput.replace(',', '.').toDoubleOrNull() ?: 0.0) * 100.0).roundToLong()

                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                ),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(
                                        text = strings.doubleEntryAccountsTitle,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = ForestGreenPrimary
                                    )

                                    AccountDropdownPicker(
                                        label = strings.fromCreditLabel,
                                        selectedAccountId = fromAccountId,
                                        accounts = selectableAccounts,
                                        onAccountSelected = { fromAccountId = it }
                                    )

                                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Default.SwapHoriz,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    AccountDropdownPicker(
                                        label = strings.toDebitLabel,
                                        selectedAccountId = toAccountId,
                                        accounts = selectableAccounts,
                                        onAccountSelected = { toAccountId = it }
                                    )

                                    if (parsedCents > 0L && fromAcc != null && toAcc != null &&
                                        (!fromAcc.currency.equals(selectedCurrency, true) || !toAcc.currency.equals(selectedCurrency, true))
                                    ) {
                                        val fromConverted = CurrencyUtils.convertCents(parsedCents, selectedCurrency, fromAcc.currency, ratesMap)
                                        val toConverted = CurrencyUtils.convertCents(parsedCents, selectedCurrency, toAcc.currency, ratesMap)
                                        Text(
                                            text = "${strings.conversionPreviewPrefix} -${CurrencyUtils.formatCents(fromConverted, fromAcc.currency, strings.language.locale)} ➔ +${CurrencyUtils.formatCents(toConverted, toAcc.currency, strings.language.locale)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = ForestGreenPrimary
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = strings.doubleEntrySplitsHeader,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )

                                TextButton(
                                    onClick = {
                                        val firstAcc = selectableAccounts.firstOrNull()?.id ?: ""
                                        customSplits.add(
                                            Split(
                                                id = UUID.randomUUID().toString(),
                                                transactionId = "",
                                                accountId = firstAcc,
                                                amountCents = 0L,
                                                type = SplitType.DEBIT,
                                                currencyCode = selectedCurrency,
                                                memo = ""
                                            )
                                        )
                                    }
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(strings.addSplit)
                                }
                            }
                        }

                        itemsIndexed(customSplits) { index, split ->
                            Card(
                                shape = RoundedCornerShape(8.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            FilterChip(
                                                selected = split.type == SplitType.DEBIT,
                                                onClick = { customSplits[index] = split.copy(type = SplitType.DEBIT) },
                                                label = { Text(strings.debitChip) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = IncomeGreen.copy(alpha = 0.2f)
                                                )
                                            )
                                            FilterChip(
                                                selected = split.type == SplitType.CREDIT,
                                                onClick = { customSplits[index] = split.copy(type = SplitType.CREDIT) },
                                                label = { Text(strings.creditChip) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = ExpenseRed.copy(alpha = 0.2f)
                                                )
                                            )
                                        }

                                        if (customSplits.size > 2) {
                                            IconButton(
                                                onClick = { customSplits.removeAt(index) },
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(Icons.Default.Delete, contentDescription = strings.delete, tint = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                    }

                                    AccountDropdownPicker(
                                        label = strings.navAccounts,
                                        selectedAccountId = split.accountId,
                                        accounts = selectableAccounts,
                                        onAccountSelected = { customSplits[index] = split.copy(accountId = it) }
                                    )

                                    var splitAmountStr by remember(split.id) {
                                        mutableStateOf(if (split.amountCents > 0) String.format(Locale.US, "%.2f", split.amountCents / 100.0) else "")
                                    }

                                    OutlinedTextField(
                                        value = splitAmountStr,
                                        onValueChange = { str ->
                                            splitAmountStr = str
                                            val parsed = (str.replace(',', '.').toDoubleOrNull() ?: 0.0) * 100.0
                                            customSplits[index] = split.copy(
                                                amountCents = parsed.roundToLong(),
                                                currencyCode = selectedCurrency
                                            )
                                        },
                                        label = { Text("${strings.amountLabel} (${SupportedCurrencies.symbolFor(selectedCurrency)})") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.fillMaxWidth(),
                                        singleLine = true
                                    )
                                }
                            }
                        }

                        item {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isMultiSplitBalanced) ForestGreenPrimary.copy(alpha = 0.15f)
                                    else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        if (isMultiSplitBalanced) Icons.Default.CheckCircle else Icons.Default.Error,
                                        contentDescription = null,
                                        tint = if (isMultiSplitBalanced) ForestGreenPrimary else MaterialTheme.colorScheme.error
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (isMultiSplitBalanced) strings.balancedLedgerStatus
                                        else "${strings.unbalancedLedgerPrefix} ${CurrencyUtils.formatCents(abs(totalDebits - totalCredits), selectedCurrency, strings.language.locale)}",
                                        fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                        }
                    }

                    item {
                        OutlinedTextField(
                            value = transactionNumber,
                            onValueChange = { transactionNumber = it },
                            label = { Text(strings.txnNumberOptional) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                    }

                    item {
                        OutlinedTextField(
                            value = note,
                            onValueChange = { note = it },
                            label = { Text(strings.memoNoteLabel) },
                            modifier = Modifier.fillMaxWidth(),
                            maxLines = 3
                        )
                    }
                }

    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = selectedTimestamp)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            colors = alvetakDatePickerColors(),
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { selectedTimestamp = it }
                        showDatePicker = false
                    }
                ) {
                    Text("OK", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(strings.cancel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        ) {
            DatePicker(state = datePickerState, colors = alvetakDatePickerColors())
        }
    }
}

@Composable
fun AccountDropdownPicker(
    label: String,
    selectedAccountId: String,
    accounts: List<Account>,
    onAccountSelected: (String) -> Unit
) {
    var showPickerDialog by remember { mutableStateOf(false) }
    val selectedAcc = remember(accounts, selectedAccountId) {
        accounts.firstOrNull { it.id == selectedAccountId }
    }

    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = selectedAcc?.let { "${it.name} (${it.currency})" } ?: "...",
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = null) },
            modifier = Modifier.fillMaxWidth()
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .clickable { showPickerDialog = true }
        )
    }

    if (showPickerDialog) {
        AccountSearchPickerDialog(
            title = label,
            selectedAccountId = selectedAccountId,
            accounts = accounts,
            onDismiss = { showPickerDialog = false },
            onAccountSelected = { id ->
                onAccountSelected(id)
                showPickerDialog = false
            }
        )
    }
}

/**
 * Reusable Turkish-diacritic-insensitive instant-search account picker bottom sheet
 * with automatic keyboard focus on open, type filter chips, parent breadcrumb, and live match count.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountSearchPickerDialog(
    title: String,
    selectedAccountId: String?,
    accounts: List<Account>,
    onDismiss: () -> Unit,
    onAccountSelected: (String) -> Unit,
    allowClearSelection: Boolean = false,
    clearSelectionLabel: String = "",
    onClearSelection: (() -> Unit)? = null
) {
    val strings = LocalAppStrings.current
    val searchFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf<AccountType?>(null) }

    val parentNameMap = remember(accounts) { AccountSearchUtils.buildParentNameMap(accounts) }
    val availableTypes = remember(accounts) {
        AccountType.entries.filter { t -> accounts.any { it.type == t } }
    }

    val filtered = remember(accounts, searchQuery, selectedType, parentNameMap) {
        val queryTokens = AccountSearchUtils.tokenizeQuery(searchQuery)
        accounts.filter { acc ->
            val typeOk = selectedType == null || acc.type == selectedType
            typeOk && AccountSearchUtils.matchesAccountTokens(
                account = acc,
                tokens = queryTokens,
                parentName = parentNameMap[acc.id].orEmpty(),
                typeLabel = strings.accountTypeName(acc.type)
            )
        }
    }

    // Auto-focus search bar and open keyboard immediately when the sheet opens
    LaunchedEffect(Unit) {
        delay(120)
        runCatching { searchFocusRequester.requestFocus() }
        keyboardController?.show()
    }

    val chipColors = FilterChipDefaults.filterChipColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
    )

    AlvetakBottomSheet(
        onDismissRequest = {
            keyboardController?.hide()
            onDismiss()
        },
        title = title,
        titleIcon = Icons.Default.AccountBalance,
        titleIconTint = MaterialTheme.colorScheme.primary,
        scrollable = false,
        headerAction = {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Text(
                    text = "${filtered.size}/${accounts.size}",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }
        }
    ) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(
                            Icons.Default.Clear,
                            contentDescription = strings.clearFiltersButton,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            placeholder = { Text(strings.searchAccountsPlaceholder, color = MaterialTheme.colorScheme.onSurfaceVariant) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                cursorColor = MaterialTheme.colorScheme.primary,
                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                unfocusedTextColor = MaterialTheme.colorScheme.onSurface
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(
                onSearch = {
                    if (searchQuery.isNotBlank() && filtered.size == 1) {
                        keyboardController?.hide()
                        onAccountSelected(filtered.first().id)
                    } else {
                        keyboardController?.hide()
                    }
                }
            ),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(searchFocusRequester)
                .testTag("account_picker_search_input")
        )

        if (availableTypes.size > 1) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item(key = "__all_types__", contentType = "type_chip") {
                    FilterChip(
                        selected = selectedType == null,
                        onClick = { selectedType = null },
                        colors = chipColors,
                        label = { Text(strings.filterAllTypes, fontSize = 11.sp) }
                    )
                }
                items(availableTypes, key = { it.name }, contentType = { "type_chip" }) { accType ->
                    FilterChip(
                        selected = selectedType == accType,
                        onClick = { selectedType = if (selectedType == accType) null else accType },
                        colors = chipColors,
                        label = { Text(strings.accountTypeName(accType), fontSize = 11.sp) }
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 200.dp, max = 420.dp)
                .weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (allowClearSelection && onClearSelection != null) {
                item(key = "__clear_selection__") {
                    Surface(
                        onClick = {
                            keyboardController?.hide()
                            onClearSelection()
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selectedAccountId == null) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = clearSelectionLabel.ifBlank { strings.filterAllTypes },
                            fontWeight = FontWeight.SemiBold,
                            color = if (selectedAccountId == null) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                item(key = "__empty_accounts__") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = strings.noMatchingAccounts,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium
                        )
                        TextButton(
                            onClick = {
                                searchQuery = ""
                                selectedType = null
                            }
                        ) {
                            Text(strings.clearFiltersButton, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            } else {
                items(filtered, key = { it.id }, contentType = { "account_row" }) { acc ->
                    val isSelected = acc.id == selectedAccountId
                    val parentName = parentNameMap[acc.id]
                    Surface(
                        onClick = {
                            keyboardController?.hide()
                            onAccountSelected(acc.id)
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(CurrencyUtils.getAccountTypeColor(acc.type))
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = acc.name,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = buildString {
                                        if (!parentName.isNullOrBlank()) {
                                            append(parentName)
                                            append(" › ")
                                        }
                                        append(acc.currency)
                                        append(" · ")
                                        append(strings.accountTypeName(acc.type))
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                    else MaterialTheme.colorScheme.onSurfaceVariant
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
fun CalculatorKeypad(
    currentText: String,
    onResult: (String) -> Unit
) {
    var display by remember { mutableStateOf(currentText.ifBlank { "0" }) }
    var operand1 by remember { mutableStateOf<Double?>(null) }
    var pendingOp by remember { mutableStateOf<String?>(null) }
    var shouldClearOnNextDigit by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(8.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                Text(
                    text = display,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            val rows = listOf(
                listOf("C", "÷", "×", "DEL"),
                listOf("7", "8", "9", "-"),
                listOf("4", "5", "6", "+"),
                listOf("1", "2", "3", "="),
                listOf("0", ".", "USE")
            )

            for (row in rows) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (btn in row) {
                        val weight = if (btn == "USE") 2f else 1f
                        Box(
                            modifier = Modifier
                                .weight(weight)
                                .height(38.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    when (btn) {
                                        "USE" -> ForestGreenPrimary
                                        "=", "+", "-", "×", "÷" -> MaterialTheme.colorScheme.primaryContainer
                                        "C", "DEL" -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f)
                                        else -> MaterialTheme.colorScheme.surface
                                    }
                                )
                                .clickable {
                                    when (btn) {
                                        "C" -> {
                                            display = "0"
                                            operand1 = null
                                            pendingOp = null
                                            shouldClearOnNextDigit = false
                                        }
                                        "DEL" -> {
                                            display = if (display.length > 1) display.dropLast(1) else "0"
                                        }
                                        "+", "-", "×", "÷" -> {
                                            operand1 = display.toDoubleOrNull() ?: 0.0
                                            pendingOp = btn
                                            shouldClearOnNextDigit = true
                                        }
                                        "=" -> {
                                            if (operand1 != null && pendingOp != null) {
                                                val op2 = display.toDoubleOrNull() ?: 0.0
                                                val result = when (pendingOp) {
                                                    "+" -> operand1!! + op2
                                                    "-" -> operand1!! - op2
                                                    "×" -> operand1!! * op2
                                                    "÷" -> if (op2 != 0.0) operand1!! / op2 else 0.0
                                                    else -> op2
                                                }
                                                display = String.format(Locale.US, "%.2f", result)
                                                operand1 = null
                                                pendingOp = null
                                                shouldClearOnNextDigit = true
                                            }
                                        }
                                        "USE" -> onResult(display)
                                        else -> {
                                            if (shouldClearOnNextDigit || display == "0") {
                                                display = if (btn == ".") "0." else btn
                                                shouldClearOnNextDigit = false
                                            } else {
                                                if (btn != "." || !display.contains(".")) {
                                                    display += btn
                                                }
                                            }
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = btn,
                                fontWeight = FontWeight.SemiBold,
                                color = if (btn == "USE") Color.White else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
            }
        }
    }
}

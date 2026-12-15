package com.example.ui.dialogs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Notes
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.Account
import com.example.model.AccountType
import com.example.model.Split
import com.example.model.SplitType
import com.example.model.TransactionWithSplits
import com.example.ui.components.AlvetakBottomSheet
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.GnuCashGreen
import com.example.ui.theme.GnuCashOrange
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalHideBalances
import com.example.ui.theme.TransferBlue
import com.example.ui.theme.maskIfPrivate
import com.example.ui.util.CurrencyUtils
import java.text.SimpleDateFormat
import java.util.Date
import kotlin.math.abs

/**
 * Rich, helpful Transaction Detail sheet shown when tapping any transaction card in
 * Account Register or All Transactions (Ledger). Displays:
 * - Hero amount, context running balance, exact date/time, transaction number & reconciliation toggle
 * - Full interactive Double-Entry Splits table (tap any split account to jump to its Register)
 * - Notes / memo block
 * - Quick Edit, Duplicate, Move, and Delete actions
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionDetailSheet(
    transaction: TransactionWithSplits,
    contextAccount: Account?,
    accountMap: Map<String, Account>,
    fullPathMap: Map<String, String>,
    baseCurrency: String,
    ratesMap: Map<String, Double>,
    runningBalanceViewCents: Long? = null,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDuplicate: (() -> Unit)? = null,
    onMove: (() -> Unit)? = null,
    onToggleReconciliation: ((Split) -> Unit)? = null,
    onOpenAccount: ((String) -> Unit)? = null
) {
    val strings = LocalAppStrings.current
    val isTr = strings.language == AppLanguage.TURKISH
    val locale = strings.language.locale
    val hideBalances = LocalHideBalances.current

    val fullDateFmt = remember(locale) {
        SimpleDateFormat("EEEE, d MMMM yyyy · HH:mm", locale)
    }

    // Determine headline amount & color relative to contextAccount (or transaction debit total)
    val contextSplits = remember(transaction, contextAccount) {
        if (contextAccount != null) {
            transaction.splits.filter { it.accountId == contextAccount.id }
        } else {
            emptyList()
        }
    }

    val primarySplitForReconcile = contextSplits.firstOrNull() ?: transaction.splits.firstOrNull()

    val (heroAmountText, heroEquivalentText, heroColor) = remember(
        transaction, contextAccount, contextSplits, baseCurrency, ratesMap, locale, hideBalances
    ) {
        if (contextAccount != null && contextSplits.isNotEmpty()) {
            val isCreditNormal = contextAccount.type == AccountType.LIABILITY ||
                contextAccount.type == AccountType.INCOME ||
                contextAccount.type == AccountType.EQUITY
            var netNativeMicros = 0L
            for (s in contextSplits) {
                val signed = if (isCreditNormal) {
                    if (s.type == SplitType.CREDIT) s.effectiveAmountMicros else -s.effectiveAmountMicros
                } else {
                    if (s.type == SplitType.DEBIT) s.effectiveAmountMicros else -s.effectiveAmountMicros
                }
                netNativeMicros += signed
            }
            val nativeCurr = contextAccount.currency.ifBlank { transaction.currencyCode }
            val prefix = if (netNativeMicros > 0L) "+" else ""
            val mainText = (prefix + CurrencyUtils.formatMicros(netNativeMicros, nativeCurr, locale)).maskIfPrivate(hideBalances)
            val eqText = if (!nativeCurr.equals(baseCurrency, ignoreCase = true)) {
                val baseCents = CurrencyUtils.convertMicrosToCents(netNativeMicros, nativeCurr, baseCurrency, ratesMap)
                val eqPrefix = if (baseCents > 0L) "+" else ""
                ("≈ " + eqPrefix + CurrencyUtils.formatCents(baseCents, baseCurrency, locale)).maskIfPrivate(hideBalances)
            } else null
            val col = when {
                netNativeMicros > 0L -> IncomeGreen
                netNativeMicros < 0L -> ExpenseRed
                else -> TransferBlue
            }
            Triple(mainText, eqText, col)
        } else {
            val totalDebitMicros = transaction.splits
                .filter { it.type == SplitType.DEBIT }
                .sumOf { it.effectiveValueMicros }
            val curr = transaction.currencyCode
            val mainText = CurrencyUtils.formatMicros(totalDebitMicros, curr, locale).maskIfPrivate(hideBalances)
            val eqText = if (!curr.equals(baseCurrency, ignoreCase = true)) {
                val baseCents = CurrencyUtils.convertMicrosToCents(totalDebitMicros, curr, baseCurrency, ratesMap)
                ("≈ " + CurrencyUtils.formatCents(baseCents, baseCurrency, locale)).maskIfPrivate(hideBalances)
            } else null
            val hasExpense = transaction.splits.any { accountMap[it.accountId]?.type == AccountType.EXPENSE && it.type == SplitType.DEBIT }
            val hasIncome = transaction.splits.any { accountMap[it.accountId]?.type == AccountType.INCOME && it.type == SplitType.CREDIT }
            val col = when {
                hasIncome && !hasExpense -> IncomeGreen
                hasExpense && !hasIncome -> ExpenseRed
                else -> TransferBlue
            }
            Triple(mainText, eqText, col)
        }
    }

    val totalDebitValMicros = remember(transaction) {
        transaction.splits.filter { it.type == SplitType.DEBIT }.sumOf { it.effectiveValueMicros }
    }
    val totalCreditValMicros = remember(transaction) {
        transaction.splits.filter { it.type == SplitType.CREDIT }.sumOf { it.effectiveValueMicros }
    }
    val isBalanced = abs(totalDebitValMicros - totalCreditValMicros) <= CurrencyUtils.MICROS_PER_CENT

    AlvetakBottomSheet(
        onDismissRequest = onDismiss,
        title = if (isTr) "İşlem Detayı" else "Transaction Details",
        titleIcon = Icons.Default.ReceiptLong,
        titleIconTint = GnuCashGreen,
        scrollable = true,
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = {
                        onDismiss()
                        onEdit()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GnuCashGreen, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 11.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("txn_detail_edit")
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isTr) "Düzenle" else "Edit", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }

                if (onDuplicate != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        IconButton(
                            onClick = {
                                onDismiss()
                                onDuplicate()
                            },
                            modifier = Modifier.testTag("txn_detail_duplicate")
                        ) {
                            Icon(
                                Icons.Default.ContentCopy,
                                contentDescription = if (isTr) "Çoğalt" else "Duplicate",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }

                if (onMove != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        IconButton(
                            onClick = {
                                onDismiss()
                                onMove()
                            },
                            modifier = Modifier.testTag("txn_detail_move")
                        ) {
                            Icon(
                                Icons.Default.DriveFileMove,
                                contentDescription = if (isTr) "Taşı" else "Move",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ExpenseRed.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, ExpenseRed.copy(alpha = 0.35f))
                ) {
                    IconButton(
                        onClick = {
                            onDismiss()
                            onDelete()
                        },
                        modifier = Modifier.testTag("txn_detail_delete")
                    ) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = if (isTr) "Sil" else "Delete",
                            tint = ExpenseRed,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }
    ) {
        // 1. Hero Summary Card
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = transaction.title.ifBlank { if (isTr) "(Açıklamasız İşlem)" else "(No description)" },
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 22.sp
                        )
                        if (contextAccount != null) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = fullPathMap[contextAccount.id] ?: contextAccount.name,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.5.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (transaction.transactionNumber.isNotBlank()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Tag, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(12.dp))
                                Spacer(modifier = Modifier.width(2.dp))
                                Text(
                                    text = transaction.transactionNumber,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Hero Amount + Equivalent
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = heroAmountText,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = heroColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (heroEquivalentText != null) {
                        Text(
                            text = heroEquivalentText,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                // Date/Time & Running Balance & Reconciliation row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            Icons.Default.CalendarToday,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = fullDateFmt.format(Date(transaction.timestamp)),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (primarySplitForReconcile != null) {
                        Spacer(modifier = Modifier.width(8.dp))
                        val recState = primarySplitForReconcile.reconciledState
                        val (recLabel, recColor) = when (recState) {
                            "y" -> (if (isTr) "Mutabık" else "Reconciled") to IncomeGreen
                            "c" -> (if (isTr) "Onaylı" else "Cleared") to TransferBlue
                            else -> (if (isTr) "Bekliyor" else "Uncleared") to GnuCashOrange
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = recColor.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, recColor.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .then(
                                    if (onToggleReconciliation != null) {
                                        Modifier.clickable { onToggleReconciliation(primarySplitForReconcile) }
                                    } else Modifier
                                )
                        ) {
                            Text(
                                text = recLabel,
                                color = recColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                if (runningBalanceViewCents != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.AccountBalanceWallet,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isTr) "İşlem Sonrası Bakiye" else "Balance After",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = CurrencyUtils.formatCents(runningBalanceViewCents, baseCurrency, locale).maskIfPrivate(hideBalances),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (runningBalanceViewCents >= 0L) IncomeGreen else ExpenseRed,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // 2. Human-Readable Money Flow / Split Summary Card (From -> To)
        val orderedSplits = remember(transaction.splits) {
            // Show source (CREDIT / outgoing) legs first, then destination (DEBIT / incoming) legs
            transaction.splits.sortedBy { if (it.type == SplitType.CREDIT) 0 else 1 }
        }
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (orderedSplits.size > 2) {
                            if (isTr) "İŞLEM ÖZETİ · ${orderedSplits.size} KALEM" else "TRANSACTION SUMMARY · ${orderedSplits.size} SPLITS"
                        } else {
                            if (isTr) "İŞLEM ÖZETİ" else "TRANSACTION SUMMARY"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 0.7.sp
                    )
                    if (!isBalanced) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = ExpenseRed,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isTr) "Dengesiz" else "Imbalanced",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = ExpenseRed
                            )
                        }
                    }
                }

                orderedSplits.forEachIndexed { idx, split ->
                    val acc = accountMap[split.accountId]
                    val fullPath = fullPathMap[split.accountId] ?: acc?.name ?: split.accountId
                    val parentPath = fullPath.substringBeforeLast(':', missingDelimiterValue = "")
                    val displayName = acc?.name ?: fullPath.substringAfterLast(':')
                    val isDebit = split.type == SplitType.DEBIT
                    val isCurrentContext = contextAccount != null && split.accountId == contextAccount.id
                    val canJump = onOpenAccount != null && !isCurrentContext && acc != null

                    val (roleLabel, roleColor) = when {
                        !isDebit && acc?.type == AccountType.INCOME ->
                            (if (isTr) "Gelir" else "Income") to IncomeGreen
                        !isDebit && acc?.type == AccountType.LIABILITY ->
                            (if (isTr) "Borç +" else "Liability +") to ExpenseRed
                        !isDebit ->
                            (if (isTr) "Çıkan" else "From") to GnuCashOrange
                        acc?.type == AccountType.EXPENSE ->
                            (if (isTr) "Harcama" else "Expense") to ExpenseRed
                        acc?.type == AccountType.LIABILITY ->
                            (if (isTr) "Borç Ödeme" else "Paid off") to IncomeGreen
                        else ->
                            (if (isTr) "Giren" else "To") to TransferBlue
                    }

                    // Show a subtle directional divider when transitioning from source (CREDIT) to destination (DEBIT)
                    if (idx > 0 && orderedSplits[idx - 1].type == SplitType.CREDIT && split.type == SplitType.DEBIT) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            HorizontalDivider(
                                modifier = Modifier.weight(1f),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            )
                            Text(
                                text = " ↓ ",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            HorizontalDivider(
                                modifier = Modifier.weight(1f),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isCurrentContext) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .then(
                                if (canJump) {
                                    Modifier.clickable {
                                        onDismiss()
                                        onOpenAccount?.invoke(split.accountId)
                                    }
                                } else Modifier
                            )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 11.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(roleColor)
                            )
                            Spacer(modifier = Modifier.width(9.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = displayName,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (canJump) {
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Icon(
                                            Icons.AutoMirrored.Filled.OpenInNew,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }
                                if (parentPath.isNotBlank()) {
                                    Text(
                                        text = parentPath,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 10.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (split.memo.isNotBlank()) {
                                    Text(
                                        text = split.memo,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = CurrencyUtils.formatMicros(split.effectiveAmountMicros, split.currencyCode, locale).maskIfPrivate(hideBalances),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                                Text(
                                    text = roleLabel,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = roleColor
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Optional Note / Memo Card
        if (transaction.note.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        Icons.Default.Notes,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isTr) "Not" else "Note",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = transaction.note,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            lineHeight = 18.sp
                        )
                    }
                }
            }
        }
    }
}

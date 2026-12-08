package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.Account
import com.example.model.PendingAiProposal
import com.example.model.SupportedCurrencies
import com.example.ui.dialogs.AccountDropdownPicker
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.GnuCashGreen
import com.example.ui.theme.GnuCashOrange
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.accountTypeChipAccent
import com.example.ui.util.CurrencyUtils
import java.util.Locale
import kotlin.math.roundToLong

/**
 * Compact, solid, double-measure-free Confirm Proposal card so 3–4 pending entries fit on screen simultaneously.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConfirmProposalWidget(
    proposal: PendingAiProposal,
    usableAccounts: List<Account>,
    accountMap: Map<String, Account>,
    ratesMap: Map<String, Double>,
    baseCurrency: String,
    onToggleSelect: () -> Unit,
    onUpdateProposal: (PendingAiProposal) -> Unit,
    onAccept: () -> Unit,
    onDeny: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val haptic = LocalHapticFeedback.current
    var isEditing by remember(proposal.id) { mutableStateOf(false) }

    val fromAcc = accountMap[proposal.fromAccountId]
    val toAcc = accountMap[proposal.toAccountId]
    val fromColor = fromAcc?.let { accountTypeChipAccent(it.type) } ?: ExpenseRed
    val toColor = toAcc?.let { accountTypeChipAccent(it.type) } ?: IncomeGreen

    var editTitle by remember(proposal.id, proposal.title) { mutableStateOf(proposal.title) }
    var editAmount by remember(proposal.id, proposal.amountCents) {
        mutableStateOf(String.format(Locale.US, "%.2f", proposal.amountCents / 100.0))
    }
    var editCurrency by remember(proposal.id, proposal.currencyCode) { mutableStateOf(proposal.currencyCode) }
    var editFromId by remember(proposal.id, proposal.fromAccountId) { mutableStateOf(proposal.fromAccountId) }
    var editToId by remember(proposal.id, proposal.toAccountId) { mutableStateOf(proposal.toAccountId) }
    var editNote by remember(proposal.id, proposal.note) { mutableStateOf(proposal.note) }

    val confPct = (proposal.confidence * 100).toInt()
    val confColor = if (proposal.confidence >= 0.85f) IncomeGreen else GnuCashOrange
    val cardBg = if (proposal.isSelected) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
    val stripAccent = if (proposal.isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    val checkboxBg = if (proposal.isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest

    Surface(
        shape = RoundedCornerShape(6.dp),
        color = cardBg,
        modifier = modifier
            .fillMaxWidth()
            .testTag("confirm_widget_${proposal.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawRect(
                        color = stripAccent,
                        size = Size(3.5.dp.toPx(), size.height)
                    )
                }
                .padding(start = 12.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            // Row 1: Checkbox + Title + Flow + Amount
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleSelect()
                        }
                        .testTag("proposal_checkbox_${proposal.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(checkboxBg),
                        contentAlignment = Alignment.Center
                    ) {
                        if (proposal.isSelected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        val headlineText = proposal.title.ifBlank {
                            toAcc?.name ?: fromAcc?.name ?: proposal.toAccountId
                        }
                        Text(
                            text = headlineText,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (proposal.title.isNotBlank()) MaterialTheme.colorScheme.onSurface else toColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Text(
                            text = "$confPct%",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = confColor
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = fromAcc?.name ?: proposal.fromAccountId,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = fromColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = toAcc?.name ?: proposal.toAccountId,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = toColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (proposal.note.isNotBlank()) {
                            Text(
                                text = "· ${proposal.note}",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = CurrencyUtils.formatCents(
                            proposal.amountCents,
                            proposal.currencyCode,
                            strings.language.locale
                        ),
                        fontFamily = SpaceGroteskFontFamily,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                    if (!proposal.currencyCode.equals(baseCurrency, ignoreCase = true)) {
                        val convertedBase = CurrencyUtils.convertCents(
                            proposal.amountCents,
                            proposal.currencyCode,
                            baseCurrency,
                            ratesMap
                        )
                        Text(
                            text = "≈ ${CurrencyUtils.formatCents(convertedBase, baseCurrency, strings.language.locale)}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Inline Edit Expansion (only when tapped)
            if (isEditing) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    val editFieldColors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        focusedLabelColor = MaterialTheme.colorScheme.primary,
                        cursorColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    )

                    OutlinedTextField(
                        value = editTitle,
                        onValueChange = { editTitle = it },
                        label = { Text(strings.titlePayeeLabel) },
                        shape = RoundedCornerShape(8.dp),
                        colors = editFieldColors,
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = editAmount,
                        onValueChange = { str ->
                            if (str.all { it.isDigit() || it == '.' || it == ',' }) {
                                editAmount = str
                            }
                        },
                        label = { Text("${strings.amountLabel} (${SupportedCurrencies.symbolFor(editCurrency)})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(8.dp),
                        colors = editFieldColors,
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        SupportedCurrencies.ALL.forEach { curr ->
                            FilterChip(
                                selected = editCurrency == curr.code,
                                onClick = { editCurrency = curr.code },
                                label = { Text("${curr.code} (${curr.symbol.trim()})", fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = GnuCashGreen,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }

                    AccountDropdownPicker(
                        label = strings.fromAccountLabel,
                        selectedAccountId = editFromId,
                        accounts = usableAccounts,
                        onAccountSelected = { editFromId = it }
                    )

                    AccountDropdownPicker(
                        label = strings.toAccountLabel,
                        selectedAccountId = editToId,
                        accounts = usableAccounts,
                        onAccountSelected = { editToId = it }
                    )

                    OutlinedTextField(
                        value = editNote,
                        onValueChange = { editNote = it },
                        label = { Text(strings.memoNoteLabel) },
                        shape = RoundedCornerShape(8.dp),
                        colors = editFieldColors,
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 2
                    )
                }
            }

            // Row 2: Compact 36dp Action Strip ([✕] [✎ Düzenle] [✓ Onayla])
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = onDeny,
                    shape = RoundedCornerShape(8.dp),
                    color = ExpenseRed.copy(alpha = 0.14f),
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("deny_proposal_${proposal.id}")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = strings.deny,
                            tint = ExpenseRed,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Surface(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (isEditing) {
                            val parsed = editAmount.replace(',', '.').toDoubleOrNull() ?: 0.0
                            val updatedCents = (parsed * 100.0).roundToLong().coerceAtLeast(0L)
                            onUpdateProposal(
                                proposal.copy(
                                    title = editTitle.trim(),
                                    amountCents = updatedCents,
                                    currencyCode = editCurrency,
                                    fromAccountId = editFromId,
                                    toAccountId = editToId,
                                    note = editNote.trim()
                                )
                            )
                        }
                        isEditing = !isEditing
                    },
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .testTag("edit_proposal_${proposal.id}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    ) {
                        Icon(
                            imageVector = if (isEditing) Icons.Default.Check else Icons.Default.Edit,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (isEditing) strings.doneEditing else strings.editInline,
                            maxLines = 1,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Button(
                    onClick = {
                        if (isEditing) {
                            val parsed = editAmount.replace(',', '.').toDoubleOrNull() ?: 0.0
                            val updatedCents = (parsed * 100.0).roundToLong().coerceAtLeast(0L)
                            val updated = proposal.copy(
                                title = editTitle.trim(),
                                amountCents = updatedCents,
                                currencyCode = editCurrency,
                                fromAccountId = editFromId,
                                toAccountId = editToId,
                                note = editNote.trim()
                            )
                            onUpdateProposal(updated)
                            isEditing = false
                        }
                        onAccept()
                    },
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GnuCashGreen,
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1.1f)
                        .height(36.dp)
                        .testTag("accept_proposal_${proposal.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = strings.accept,
                        maxLines = 1,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

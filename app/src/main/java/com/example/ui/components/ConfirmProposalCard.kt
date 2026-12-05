package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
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
import com.example.ui.theme.ForestGreenPrimary
import com.example.ui.theme.GoldenCoin
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.util.CurrencyUtils
import java.util.Locale
import kotlin.math.roundToLong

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
    onDeny: () -> Unit
) {
    val strings = LocalAppStrings.current
    var isEditing by remember(proposal.id) { mutableStateOf(false) }

    val fromAcc = accountMap[proposal.fromAccountId]
    val toAcc = accountMap[proposal.toAccountId]

    var editTitle by remember(proposal.id, proposal.title) { mutableStateOf(proposal.title) }
    var editAmount by remember(proposal.id, proposal.amountCents) {
        mutableStateOf(String.format(Locale.US, "%.2f", proposal.amountCents / 100.0))
    }
    var editCurrency by remember(proposal.id, proposal.currencyCode) { mutableStateOf(proposal.currencyCode) }
    var editFromId by remember(proposal.id, proposal.fromAccountId) { mutableStateOf(proposal.fromAccountId) }
    var editToId by remember(proposal.id, proposal.toAccountId) { mutableStateOf(proposal.toAccountId) }
    var editNote by remember(proposal.id, proposal.note) { mutableStateOf(proposal.note) }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (proposal.isSelected) 1.5.dp else 1.dp,
            color = if (proposal.isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
            else MaterialTheme.colorScheme.outlineVariant
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (proposal.isSelected) 3.dp else 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("confirm_widget_${proposal.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header Row: Checkbox + Title + Confidence + Financial Amount
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = proposal.isSelected,
                    onCheckedChange = { onToggleSelect() },
                    colors = CheckboxDefaults.colors(checkedColor = ForestGreenPrimary),
                    modifier = Modifier.testTag("proposal_checkbox_${proposal.id}")
                )

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = proposal.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = GoldenCoin.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = "${strings.confidenceLabel} ${(proposal.confidence * 100).toInt()}%",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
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
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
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
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Spoken Quote & AI Reasoning Strip
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "“${proposal.sourceText}”",
                        style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (proposal.reasoning.isNotBlank()) {
                        Text(
                            text = "${strings.aiReasoningLabel} ${proposal.reasoning}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                        )
                    }
                }
            }

            // Double-Entry Flow Strip (From Credit ➔ To Debit)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(ExpenseRed)
                            )
                            Text(
                                text = fromAcc?.name ?: proposal.fromAccountId,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "${strings.flowOutShort} · ${fromAcc?.currency ?: proposal.currencyCode}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            color = ExpenseRed
                        )
                    }

                    Box(
                        modifier = Modifier
                            .padding(horizontal = 8.dp)
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = toAcc?.name ?: proposal.toAccountId,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(IncomeGreen)
                            )
                        }
                        Text(
                            text = "${strings.flowInShort} · ${toAcc?.currency ?: proposal.currencyCode}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            color = IncomeGreen
                        )
                    }
                }
            }

            // Inline Edit Expansion
            AnimatedVisibility(visible = isEditing) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    OutlinedTextField(
                        value = editTitle,
                        onValueChange = { editTitle = it },
                        label = { Text(strings.titlePayeeLabel) },
                        shape = RoundedCornerShape(14.dp),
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
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SupportedCurrencies.ALL.forEach { curr ->
                            FilterChip(
                                selected = editCurrency == curr.code,
                                onClick = { editCurrency = curr.code },
                                label = { Text("${curr.code} (${curr.symbol.trim()})", fontSize = 11.sp) }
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
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 2
                    )
                }
            }

            // Ergonomic Full-Width Action Trio (48dp touch height, crisp contrast & no truncation)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onDeny,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, ExpenseRed.copy(alpha = 0.45f)),
                    contentPadding = PaddingValues(horizontal = 0.dp),
                    modifier = Modifier
                        .width(48.dp)
                        .height(48.dp)
                        .testTag("deny_proposal_${proposal.id}")
                ) {
                    Icon(Icons.Default.Close, contentDescription = strings.deny, tint = ExpenseRed, modifier = Modifier.size(19.dp))
                }

                FilledTonalButton(
                    onClick = {
                        if (isEditing) {
                            val parsed = editAmount.replace(',', '.').toDoubleOrNull() ?: 0.0
                            val updatedCents = (parsed * 100.0).roundToLong().coerceAtLeast(0L)
                            onUpdateProposal(
                                proposal.copy(
                                    title = editTitle.trim().ifBlank { proposal.title },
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
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("edit_proposal_${proposal.id}")
                ) {
                    Icon(
                        if (isEditing) Icons.Default.Check else Icons.Default.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = if (isEditing) strings.doneEditing else strings.editInline,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Button(
                    onClick = {
                        if (isEditing) {
                            val parsed = editAmount.replace(',', '.').toDoubleOrNull() ?: 0.0
                            val updatedCents = (parsed * 100.0).roundToLong().coerceAtLeast(0L)
                            val updated = proposal.copy(
                                title = editTitle.trim().ifBlank { proposal.title },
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
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ForestGreenPrimary,
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1.15f)
                        .height(48.dp)
                        .testTag("accept_proposal_${proposal.id}")
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = strings.accept,
                        maxLines = 1,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

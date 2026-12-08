package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Update
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import com.example.ui.components.AlvetakMotion
import com.example.ui.components.tactilePress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.Account
import com.example.model.RecurrenceFrequency
import com.example.model.ScheduledTransaction
import com.example.model.SupportedCurrencies
import com.example.ui.dialogs.AccountDropdownPicker
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.ForestGreenPrimary
import com.example.ui.theme.GoldenCoin
import com.example.ui.util.CurrencyUtils
import java.util.UUID
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduledScreen(
    scheduledTransactions: List<ScheduledTransaction>,
    flatAccounts: List<Account>,
    baseCurrency: String,
    onSaveSchedule: (ScheduledTransaction) -> Unit,
    onDeleteSchedule: (String) -> Unit,
    onExecuteNow: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val isTr = strings.language == com.example.ui.i18n.AppLanguage.TURKISH
    val haptic = LocalHapticFeedback.current
    var showCreateDialog by remember { mutableStateOf(false) }
    var scheduleToDelete by remember { mutableStateOf<ScheduledTransaction?>(null) }
    val accountsMap = remember(flatAccounts) { flatAccounts.associateBy { it.id } }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Spacer(modifier = Modifier.height(8.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Update, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column {
                            Text(
                                text = strings.automatedLedgerTitle,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = strings.automatedLedgerSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.activeSchedulesHeader,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = "${scheduledTransactions.size} ${strings.tasksCountSuffix}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (scheduledTransactions.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 24.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(36.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(strings.noSchedulesTitle, fontWeight = FontWeight.SemiBold)
                            Text(strings.noSchedulesSubtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            } else {
                items(scheduledTransactions, key = { it.id }) { sched ->
                    val fromAcc = accountsMap[sched.fromAccountId]
                    val toAcc = accountsMap[sched.toAccountId]

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem(placementSpec = AlvetakMotion.itemPlacementSpring())
                            .testTag("schedule_card_${sched.id}"),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(ForestGreenPrimary.copy(alpha = 0.12f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.Schedule, contentDescription = null, tint = ForestGreenPrimary, modifier = Modifier.size(20.dp))
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = sched.templateTitle,
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = ForestGreenPrimary.copy(alpha = 0.15f)
                                        ) {
                                            Text(
                                                text = strings.frequencyName(sched.frequency),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = ForestGreenPrimary,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }

                                Text(
                                    text = CurrencyUtils.formatCents(sched.amountCents, sched.currencyCode, strings.language.locale),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Text(
                                text = "${fromAcc?.name ?: "Source"} ➔ ${toAcc?.name ?: "Destination"}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Text(
                                text = "${strings.nextExecutionPrefix} ${CurrencyUtils.formatDate(sched.nextRunDate, strings.language.locale)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (sched.note.isNotBlank()) {
                                Text(
                                    text = "${strings.memoNoteLabel}: ${sched.note}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilledTonalButton(
                                    onClick = { onExecuteNow(sched.id) },
                                    modifier = Modifier
                                        .tactilePress(0.95f)
                                        .testTag("run_now_${sched.id}")
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(strings.executeNow, fontSize = 12.sp)
                                }

                                IconButton(
                                    onClick = { scheduleToDelete = sched },
                                    modifier = Modifier.tactilePress(0.90f)
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = strings.delete, tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(80.dp))
            }
        }

        FloatingActionButton(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                showCreateDialog = true
            },
            containerColor = com.example.ui.theme.GnuCashGreen,
            contentColor = Color.White,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .tactilePress(0.92f)
                .testTag("add_schedule_fab")
        ) {
            Icon(Icons.Default.Add, contentDescription = strings.newScheduleTitle, modifier = Modifier.size(26.dp))
        }
    }

    if (showCreateDialog) {
        CreateScheduleDialog(
            flatAccounts = flatAccounts,
            baseCurrency = baseCurrency,
            onDismiss = { showCreateDialog = false },
            onSave = { sched ->
                onSaveSchedule(sched)
                showCreateDialog = false
            }
        )
    }

    scheduleToDelete?.let { sched ->
        com.example.ui.components.AlvetakBottomSheet(
            onDismissRequest = { scheduleToDelete = null },
            title = if (isTr) "Planlı İşlemi Sil" else "Delete Scheduled Transaction",
            titleIcon = Icons.Default.Delete,
            titleIconTint = com.example.ui.theme.ExpenseRed,
            footer = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TextButton(
                        onClick = { scheduleToDelete = null },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(strings.cancel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Button(
                        onClick = {
                            onDeleteSchedule(sched.id)
                            scheduleToDelete = null
                        },
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = com.example.ui.theme.ExpenseRed,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(strings.delete, fontWeight = FontWeight.Bold)
                    }
                }
            }
        ) {
            Text(
                text = if (isTr) {
                    "\"${sched.templateTitle}\" planlı işlemini silmek istediğinizden emin misiniz?"
                } else {
                    "Are you sure you want to delete the scheduled transaction \"${sched.templateTitle}\"?"
                },
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 14.sp
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CreateScheduleDialog(
    flatAccounts: List<Account>,
    baseCurrency: String,
    onDismiss: () -> Unit,
    onSave: (ScheduledTransaction) -> Unit
) {
    val strings = LocalAppStrings.current
    var title by remember { mutableStateOf("") }
    var frequency by remember { mutableStateOf(RecurrenceFrequency.MONTHLY) }
    var amountInput by remember { mutableStateOf("") }
    var currencyCode by remember { mutableStateOf(baseCurrency) }
    var note by remember { mutableStateOf("") }

    val usableAccounts = remember(flatAccounts) { flatAccounts.filter { !it.isPlaceholder } }
    var fromAccountId by remember { mutableStateOf(usableAccounts.firstOrNull()?.id ?: "") }
    var toAccountId by remember { mutableStateOf(usableAccounts.drop(1).firstOrNull()?.id ?: "") }

    val canSave = title.isNotBlank() && (amountInput.replace(',', '.').toDoubleOrNull() ?: 0.0) > 0 && fromAccountId != toAccountId

    com.example.ui.components.AlvetakBottomSheet(
        onDismissRequest = onDismiss,
        title = strings.newScheduleTitle,
        titleIcon = Icons.Default.Add,
        scrollable = true,
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) {
                    Text(strings.cancel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        val amt = ((amountInput.replace(',', '.').toDoubleOrNull() ?: 0.0) * 100.0).roundToLong()
                        if (title.isNotBlank() && amt > 0 && fromAccountId.isNotBlank() && toAccountId.isNotBlank()) {
                            val now = System.currentTimeMillis()
                            onSave(
                                ScheduledTransaction(
                                    id = UUID.randomUUID().toString(),
                                    templateTitle = title.trim(),
                                    frequency = frequency,
                                    startDate = now,
                                    nextRunDate = now + (frequency.approxDays * 86400000L),
                                    fromAccountId = fromAccountId,
                                    toAccountId = toAccountId,
                                    amountCents = amt,
                                    currencyCode = currencyCode,
                                    note = note.trim()
                                )
                            )
                        }
                    },
                    enabled = canSave,
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = com.example.ui.theme.GnuCashGreen,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(strings.createSchedule, fontWeight = FontWeight.Bold)
                }
            }
        }
    ) {
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text(strings.scheduleTitleLabel) },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        OutlinedTextField(
            value = amountInput,
            onValueChange = { if (it.all { c -> c.isDigit() || c == '.' || c == ',' }) amountInput = it },
            label = { Text("${strings.amountLabel} (${SupportedCurrencies.symbolFor(currencyCode)}) *") },
            placeholder = { Text("0.00") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SupportedCurrencies.ALL.forEach { curr ->
                FilterChip(
                    selected = currencyCode == curr.code,
                    onClick = { currencyCode = curr.code },
                    label = { Text(curr.code, fontSize = 11.sp) }
                )
            }
        }

        var freqDropdownExpanded by remember { mutableStateOf(false) }
        ExposedDropdownMenuBox(
            expanded = freqDropdownExpanded,
            onExpandedChange = { freqDropdownExpanded = !freqDropdownExpanded },
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedTextField(
                value = strings.frequencyName(frequency),
                onValueChange = {},
                readOnly = true,
                label = { Text(strings.recurrenceFrequencyLabel) },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = freqDropdownExpanded) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.menuAnchor().fillMaxWidth()
            )
            ExposedDropdownMenu(
                expanded = freqDropdownExpanded,
                onDismissRequest = { freqDropdownExpanded = false }
            ) {
                RecurrenceFrequency.entries.forEach { freq ->
                    DropdownMenuItem(
                        text = { Text(strings.frequencyName(freq)) },
                        onClick = {
                            frequency = freq
                            freqDropdownExpanded = false
                        }
                    )
                }
            }
        }

        AccountDropdownPicker(
            label = strings.fromAccountLabel,
            selectedAccountId = fromAccountId,
            accounts = usableAccounts,
            onAccountSelected = { fromAccountId = it }
        )

        AccountDropdownPicker(
            label = strings.toAccountLabel,
            selectedAccountId = toAccountId,
            accounts = usableAccounts,
            onAccountSelected = { toAccountId = it }
        )

        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            label = { Text(strings.memoNoteLabel) },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

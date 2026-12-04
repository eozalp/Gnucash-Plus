package com.example.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.Account
import com.example.model.AccountType
import com.example.model.SupportedCurrencies
import com.example.ui.i18n.LocalAppStrings
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AccountDialog(
    flatAccounts: List<Account>,
    accountToEdit: Account? = null,
    defaultType: AccountType = AccountType.EXPENSE,
    defaultCurrency: String = SupportedCurrencies.DEFAULT_CODE,
    onDismiss: () -> Unit,
    onSave: (Account) -> Unit
) {
    val strings = LocalAppStrings.current

    var name by remember { mutableStateOf(accountToEdit?.name ?: "") }
    var type by remember { mutableStateOf(accountToEdit?.type ?: defaultType) }
    var parentId by remember { mutableStateOf<String?>(accountToEdit?.parentId) }
    var currency by remember { mutableStateOf(accountToEdit?.currency ?: defaultCurrency) }
    var description by remember { mutableStateOf(accountToEdit?.description ?: "") }
    var isPlaceholder by remember { mutableStateOf(accountToEdit?.isPlaceholder ?: false) }
    var selectedColorHex by remember {
        mutableStateOf(accountToEdit?.colorHex ?: "#2E7D32")
    }

    val availableColors = listOf(
        "#2E7D32", "#388E3C", "#00897B", "#00ACC1",
        "#1565C0", "#5E35B1", "#C2185B", "#C62828",
        "#D84315", "#E65100", "#F9A825", "#455A64"
    )

    val potentialParents = remember(flatAccounts, type) {
        flatAccounts.filter { it.type == type && (accountToEdit == null || it.id != accountToEdit.id) }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 680.dp)
                .clip(RoundedCornerShape(20.dp)),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (accountToEdit != null) strings.editAccount else strings.newAccount,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = strings.close)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                LazyColumn(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text(strings.accountNameRequired) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("account_name_input"),
                            singleLine = true
                        )
                    }

                    // Account Type selector
                    item {
                        Column {
                            Text(
                                text = strings.accountTypeLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                AccountType.entries.forEach { accType ->
                                    FilterChip(
                                        selected = type == accType,
                                        onClick = {
                                            type = accType
                                            parentId = null
                                        },
                                        label = { Text(strings.accountTypeName(accType), fontSize = 12.sp) }
                                    )
                                }
                            }
                        }
                    }

                    // Currency Selector
                    item {
                        Column {
                            Text(
                                text = strings.accountCurrencyLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                SupportedCurrencies.ALL.forEach { curr ->
                                    FilterChip(
                                        selected = currency.equals(curr.code, ignoreCase = true),
                                        onClick = { currency = curr.code },
                                        label = { Text("${curr.code} (${curr.symbol.trim()})", fontSize = 12.sp) }
                                    )
                                }
                            }
                        }
                    }

                    // Parent Account Dropdown
                    item {
                        var parentDropdownExpanded by remember { mutableStateOf(false) }
                        val currentParent = potentialParents.firstOrNull { it.id == parentId }

                        ExposedDropdownMenuBox(
                            expanded = parentDropdownExpanded,
                            onExpandedChange = { parentDropdownExpanded = !parentDropdownExpanded },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = currentParent?.name ?: strings.topLevelNoParent,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text(strings.parentAccountLabel) },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = parentDropdownExpanded) },
                                modifier = Modifier
                                    .menuAnchor()
                                    .fillMaxWidth()
                            )

                            ExposedDropdownMenu(
                                expanded = parentDropdownExpanded,
                                onDismissRequest = { parentDropdownExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(strings.topLevelNoParent) },
                                    onClick = {
                                        parentId = null
                                        parentDropdownExpanded = false
                                    }
                                )
                                potentialParents.forEach { parentAcc ->
                                    DropdownMenuItem(
                                        text = { Text("${parentAcc.name} (${parentAcc.currency})") },
                                        onClick = {
                                            parentId = parentAcc.id
                                            parentDropdownExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Color Palette
                    item {
                        Column {
                            Text(strings.accountColorAccent, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                availableColors.forEach { hex ->
                                    val isSelected = selectedColorHex.equals(hex, ignoreCase = true)
                                    val parsedColor = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Color.Gray)
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .background(parsedColor)
                                            .then(
                                                if (isSelected) Modifier.border(2.5.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                                else Modifier
                                            )
                                            .clickable { selectedColorHex = hex }
                                    )
                                }
                            }
                        }
                    }

                    // Placeholder Switch
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(strings.placeholderAccount, fontWeight = FontWeight.SemiBold)
                                Text(
                                    strings.placeholderAccountDesc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = isPlaceholder,
                                onCheckedChange = { isPlaceholder = it }
                            )
                        }
                    }

                    // Description
                    item {
                        OutlinedTextField(
                            value = description,
                            onValueChange = { description = it },
                            label = { Text(strings.descriptionOptional) },
                            modifier = Modifier.fillMaxWidth(),
                            maxLines = 2
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(strings.cancel)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (name.isNotBlank()) {
                                onSave(
                                    Account(
                                        id = accountToEdit?.id ?: UUID.randomUUID().toString(),
                                        name = name.trim(),
                                        type = type,
                                        parentId = parentId,
                                        currency = currency,
                                        colorHex = selectedColorHex,
                                        description = description.trim(),
                                        isPlaceholder = isPlaceholder
                                    )
                                )
                            }
                        },
                        enabled = name.isNotBlank(),
                        modifier = Modifier.testTag("save_account_button")
                    ) {
                        Text(if (accountToEdit != null) strings.update else strings.createAccount)
                    }
                }
            }
        }
    }
}

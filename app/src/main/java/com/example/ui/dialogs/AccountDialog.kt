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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.Account
import com.example.model.AccountType
import com.example.model.SupportedCurrencies
import com.example.ui.components.AlvetakBottomSheet
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.GnuCashDarkCard
import com.example.ui.theme.GnuCashDarkCardElevated
import com.example.ui.theme.GnuCashDarkDivider
import com.example.ui.theme.GnuCashGreen
import com.example.ui.theme.GnuCashOrange
import kotlinx.coroutines.delay
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AccountDialog(
    flatAccounts: List<Account>,
    accountToEdit: Account? = null,
    defaultType: AccountType = AccountType.EXPENSE,
    defaultCurrency: String = SupportedCurrencies.DEFAULT_CODE,
    initialParentId: String? = null,
    onDismiss: () -> Unit,
    onSave: (Account) -> Unit
) {
    val strings = LocalAppStrings.current
    val nameFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    var name by remember { mutableStateOf(accountToEdit?.name ?: "") }
    var type by remember { mutableStateOf(accountToEdit?.type ?: defaultType) }
    var parentId by remember { mutableStateOf<String?>(accountToEdit?.parentId ?: initialParentId) }
    var currency by remember { mutableStateOf(accountToEdit?.currency ?: defaultCurrency) }
    var description by remember { mutableStateOf(accountToEdit?.description ?: "") }
    var isPlaceholder by remember { mutableStateOf(accountToEdit?.isPlaceholder ?: false) }
    var selectedColorHex by remember {
        mutableStateOf(accountToEdit?.colorHex ?: "#2E7D32")
    }
    var showParentPicker by remember { mutableStateOf(false) }

    val availableColors = listOf(
        "#2E7D32", "#388E3C", "#00897B", "#00ACC1",
        "#1565C0", "#5E35B1", "#C2185B", "#C62828",
        "#D84315", "#E65100", "#F9A825", "#455A64"
    )

    val potentialParents = remember(flatAccounts, type) {
        flatAccounts.filter { it.type == type && (accountToEdit == null || it.id != accountToEdit.id) }
    }

    LaunchedEffect(accountToEdit == null) {
        if (accountToEdit == null) {
            delay(120)
            runCatching { nameFocusRequester.requestFocus() }
            keyboardController?.show()
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
        focusedBorderColor = MaterialTheme.colorScheme.primary,
        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        cursorColor = MaterialTheme.colorScheme.primary,
        focusedTextColor = MaterialTheme.colorScheme.onSurface,
        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
        focusedLabelColor = MaterialTheme.colorScheme.primary,
        unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
    )

    val chipColors = FilterChipDefaults.filterChipColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
    )

    AlvetakBottomSheet(
        onDismissRequest = onDismiss,
        title = if (accountToEdit != null) strings.editAccount else strings.newAccount,
        titleIcon = Icons.Default.AccountBalance,
        titleIconTint = MaterialTheme.colorScheme.primary,
        scrollable = true,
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
                                    isPlaceholder = isPlaceholder,
                                    isHidden = accountToEdit?.isHidden ?: false,
                                    isFavorite = accountToEdit?.isFavorite ?: false
                                )
                            )
                        }
                    },
                    enabled = name.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GnuCashGreen,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("save_account_button")
                ) {
                    Text(
                        text = if (accountToEdit != null) strings.update else strings.createAccount,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(strings.accountNameRequired) },
            colors = fieldColors,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(nameFocusRequester)
                .testTag("account_name_input"),
            singleLine = true
        )

        // Account Type selector
        Column {
            Text(
                text = strings.accountTypeLabel,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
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
                        colors = chipColors,
                        label = { Text(strings.accountTypeName(accType), fontSize = 12.sp) }
                    )
                }
            }
        }

        // Currency Selector
        Column {
            Text(
                text = strings.accountCurrencyLabel,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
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
                        colors = chipColors,
                        label = { Text("${curr.code} (${curr.symbol.trim()})", fontSize = 12.sp) }
                    )
                }
            }
        }

        // Parent Account Searchable Sheet Picker
        val currentParent = remember(potentialParents, parentId) {
            potentialParents.firstOrNull { it.id == parentId }
        }
        Box(modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = currentParent?.name ?: strings.topLevelNoParent,
                onValueChange = {},
                readOnly = true,
                label = { Text(strings.parentAccountLabel) },
                trailingIcon = {
                    Icon(
                        Icons.Default.ArrowDropDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                colors = fieldColors,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clickable { showParentPicker = true }
            )
        }

        // Color Palette
        Column {
            Text(
                text = strings.accountColorAccent,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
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

        // Placeholder Switch
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(strings.placeholderAccount, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    strings.placeholderAccountDesc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = isPlaceholder,
                onCheckedChange = { isPlaceholder = it },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = GnuCashGreen
                )
            )
        }

        // Description
        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            label = { Text(strings.descriptionOptional) },
            colors = fieldColors,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
            maxLines = 2
        )
    }

    if (showParentPicker) {
        AccountSearchPickerDialog(
            title = strings.parentAccountLabel,
            selectedAccountId = parentId,
            accounts = potentialParents,
            onDismiss = { showParentPicker = false },
            onAccountSelected = { id ->
                parentId = id
                showParentPicker = false
            },
            allowClearSelection = true,
            clearSelectionLabel = strings.topLevelNoParent,
            onClearSelection = {
                parentId = null
                showParentPicker = false
            }
        )
    }
}

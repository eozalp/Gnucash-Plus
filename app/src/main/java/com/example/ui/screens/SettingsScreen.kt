package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.LedgerBook
import com.example.model.ExchangeRate
import com.example.model.SupportedCurrencies
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.ForestGreenPrimary
import com.example.ui.theme.GnuCashGreen
import com.example.ui.theme.GnuCashOrange
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    activeBook: LedgerBook,
    currentLanguage: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
    baseCurrency: String,
    onBaseCurrencyChange: (String) -> Unit,
    exchangeRates: List<ExchangeRate>,
    onUpdateExchangeRates: (Map<String, Double>) -> Unit,
    isFetchingLiveRates: Boolean = false,
    lastFxSyncInfo: String? = null,
    fxSyncError: String? = null,
    onFetchLiveRates: () -> Unit = {},
    onOpenAiDiagnostics: () -> Unit = {},
    onOpenFilePicker: () -> Unit,
    onOpenExportDialog: () -> Unit,
    onSaveToLinkedDrive: () -> Unit,
    onReloadFromLinkedDrive: () -> Unit,
    onUnlinkDriveFile: () -> Unit,
    hasPin: Boolean,
    onSetPin: (String?) -> Unit,
    onResetData: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val isTr = currentLanguage == AppLanguage.TURKISH
    val context = LocalContext.current

    var showPinDialog by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var showRatesDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Google Drive & GnuCash File Sync Card (Single unified entry point)
        item {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (isTr) "GOOGLE DRIVE VE GNUCASH DOSYASI" else "GOOGLE DRIVE & GNUCASH FILE",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                letterSpacing = 1.sp
            )
        }

        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (activeBook.isLinkedToFile) {
                        val syncStamp = remember(activeBook.lastSyncedAt, currentLanguage) {
                            if (activeBook.lastSyncedAt > 0L) {
                                SimpleDateFormat("dd MMM HH:mm", strings.language.locale)
                                    .format(Date(activeBook.lastSyncedAt))
                            } else ""
                        }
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
                                    imageVector = Icons.Default.CloudDone,
                                    contentDescription = null,
                                    tint = if (activeBook.hasUnsyncedChanges) GnuCashOrange else IncomeGreen,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = activeBook.linkedFileName ?: "GnuCash File",
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = when {
                                            activeBook.hasUnsyncedChanges ->
                                                if (isTr) "Kaydedilmemiş değişiklikler var" else "Unsaved local changes"
                                            syncStamp.isNotBlank() ->
                                                if (isTr) "Senkronize · $syncStamp" else "Synced · $syncStamp"
                                            else ->
                                                if (isTr) "Bağlı GnuCash dosyası" else "Linked GnuCash file"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (activeBook.hasUnsyncedChanges) GnuCashOrange else IncomeGreen
                                    )
                                }
                            }
                            IconButton(
                                onClick = onUnlinkDriveFile,
                                modifier = Modifier.testTag("settings_unlink_drive")
                            ) {
                                Icon(
                                    Icons.Default.LinkOff,
                                    contentDescription = if (isTr) "Bağlantıyı Kaldır" else "Unlink",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onSaveToLinkedDrive,
                                colors = ButtonDefaults.buttonColors(containerColor = GnuCashGreen),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_save_to_drive")
                            ) {
                                Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isTr) "Drive'a Kaydet" else "Save to Drive", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = onReloadFromLinkedDrive,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_reload_from_drive")
                            ) {
                                Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isTr) "Yenile" else "Reload", fontSize = 13.sp)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onOpenFilePicker,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("import_gnucash_button")
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isTr) "Drive / Dosya Aç" else "Open File", fontSize = 13.sp)
                        }
                        FilledTonalButton(
                            onClick = onOpenExportDialog,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("export_button")
                        ) {
                            Icon(Icons.Default.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.exportButton, fontSize = 13.sp)
                        }
                    }
                }
            }
        }

        // 2. Region, Language & Base Currency
        item {
            Text(
                text = strings.preferencesHeader,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                letterSpacing = 1.sp
            )
        }

        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Language, contentDescription = null, tint = ForestGreenPrimary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.languageLabel, fontWeight = FontWeight.Bold)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppLanguage.entries.forEach { lang ->
                                FilterChip(
                                    selected = currentLanguage == lang,
                                    onClick = { onLanguageChange(lang) },
                                    label = { Text(lang.nativeLabel) },
                                    modifier = Modifier.testTag("lang_${lang.code}")
                                )
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.AttachMoney, contentDescription = null, tint = ForestGreenPrimary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.baseCurrencyLabel, fontWeight = FontWeight.Bold)
                        }

                        var expanded by remember { mutableStateOf(false) }
                        val currentInfo = SupportedCurrencies.byCode(baseCurrency)
                        val currentDisplay = "${currentInfo.code} (${currentInfo.symbol.trim()}) - ${
                            if (isTr) currentInfo.nameTr else currentInfo.nameEn
                        }"

                        ExposedDropdownMenuBox(
                            expanded = expanded,
                            onExpandedChange = { expanded = !expanded },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = currentDisplay,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text(strings.currencyLabel) },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                                modifier = Modifier.menuAnchor().fillMaxWidth()
                            )
                            ExposedDropdownMenu(
                                expanded = expanded,
                                onDismissRequest = { expanded = false }
                            ) {
                                SupportedCurrencies.ALL.forEach { curr ->
                                    val label = "${curr.code} (${curr.symbol.trim()}) - ${
                                        if (isTr) curr.nameTr else curr.nameEn
                                    }"
                                    DropdownMenuItem(
                                        text = { Text(label) },
                                        onClick = {
                                            onBaseCurrencyChange(curr.code)
                                            expanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Exchange Rates (Price Database)
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.CurrencyExchange, contentDescription = null, tint = ForestGreenPrimary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.exchangeRatesHeader, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                        TextButton(
                            onClick = { showRatesDialog = true },
                            modifier = Modifier.testTag("edit_rates_button")
                        ) {
                            Text(strings.editRatesButton, color = GnuCashOrange)
                        }
                    }

                    val displayRates = if (exchangeRates.isNotEmpty()) exchangeRates
                    else SupportedCurrencies.ALL.map { ExchangeRate(it.code, it.defaultRateToTry) }

                    displayRates.filter { it.currencyCode != "TRY" }.forEach { rate ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("1 ${rate.currencyCode}", fontWeight = FontWeight.Medium, fontSize = 13.sp)
                            Text(
                                String.format(strings.language.locale, "₺%.2f", rate.rateToTry),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = ForestGreenPrimary,
                                fontSize = 13.sp
                            )
                        }
                    }

                    Button(
                        onClick = onFetchLiveRates,
                        enabled = !isFetchingLiveRates,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("fetch_live_rates_button")
                    ) {
                        if (isFetchingLiveRates) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.updatingLiveRatesLabel)
                        } else {
                            Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.updateLiveRatesButton)
                        }
                    }

                    if (!lastFxSyncInfo.isNullOrBlank()) {
                        Text(
                            text = "✓ $lastFxSyncInfo",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = IncomeGreen
                        )
                    }
                    if (!fxSyncError.isNullOrBlank()) {
                        Text(text = fxSyncError, style = MaterialTheme.typography.labelSmall, color = ExpenseRed)
                    }
                }
            }
        }

        // 4. Smart Input Settings & Security
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onOpenAiDiagnostics() }
                            .padding(vertical = 4.dp)
                            .testTag("open_ai_diagnostics_card"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Memory, contentDescription = null, tint = ForestGreenPrimary)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(strings.aiDiagnosticsNavTitle, fontWeight = FontWeight.Bold)
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = ForestGreenPrimary)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(strings.passcodeProtection, fontWeight = FontWeight.Bold)
                        }
                        Switch(
                            checked = hasPin,
                            onCheckedChange = { enable ->
                                if (enable) showPinDialog = true else onSetPin(null)
                            },
                            modifier = Modifier.testTag("pin_lock_switch")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.RestartAlt, contentDescription = null, tint = ExpenseRed)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(strings.resetLedgerTitle, fontWeight = FontWeight.Bold)
                        }
                        TextButton(
                            onClick = { showResetConfirm = true },
                            modifier = Modifier.testTag("reset_data_button")
                        ) {
                            Text(strings.resetButton, color = ExpenseRed)
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(48.dp)) }
    }

    if (showRatesDialog) {
        val currentMap = remember(exchangeRates) {
            val map = mutableStateMapOf<String, String>()
            val source = if (exchangeRates.isNotEmpty()) exchangeRates.associate { it.currencyCode to it.rateToTry }
            else SupportedCurrencies.ALL.associate { it.code to it.defaultRateToTry }
            SupportedCurrencies.ALL.filter { it.code != "TRY" }.forEach { curr ->
                val v = source[curr.code] ?: curr.defaultRateToTry
                map[curr.code] = String.format(Locale.US, "%.2f", v)
            }
            map
        }

        com.example.ui.components.AlvetakBottomSheet(
            onDismissRequest = { showRatesDialog = false },
            title = strings.exchangeRatesHeader,
            titleIcon = Icons.Default.CurrencyExchange,
            titleIconTint = GnuCashOrange,
            scrollable = true,
            footer = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = { showRatesDialog = false }) {
                        Text(strings.cancel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val updated = mutableMapOf("TRY" to 1.0)
                            currentMap.forEach { (code, str) ->
                                val parsed = str.replace(',', '.').toDoubleOrNull()
                                if (parsed != null && parsed > 0.0) {
                                    updated[code] = parsed
                                }
                            }
                            onUpdateExchangeRates(updated)
                            showRatesDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = GnuCashGreen, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(strings.saveRatesButton, fontWeight = FontWeight.Bold)
                    }
                }
            }
        ) {
            SupportedCurrencies.ALL.filter { it.code != "TRY" }.forEach { curr ->
                OutlinedTextField(
                    value = currentMap[curr.code] ?: "",
                    onValueChange = { input ->
                        if (input.all { it.isDigit() || it == '.' || it == ',' }) {
                            currentMap[curr.code] = input
                        }
                    },
                    label = { Text("1 ${curr.code} = ? TRY (₺)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    if (showPinDialog) {
        var pinInput by remember { mutableStateOf("") }
        com.example.ui.components.AlvetakBottomSheet(
            onDismissRequest = { showPinDialog = false },
            title = strings.setPinTitle,
            titleIcon = Icons.Default.Lock,
            titleIconTint = GnuCashOrange,
            scrollable = true,
            footer = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = { showPinDialog = false }) {
                        Text(strings.cancel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (pinInput.length == 4) {
                                onSetPin(pinInput)
                                showPinDialog = false
                            }
                        },
                        enabled = pinInput.length == 4,
                        colors = ButtonDefaults.buttonColors(containerColor = GnuCashGreen, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(strings.savePin, fontWeight = FontWeight.Bold)
                    }
                }
            }
        ) {
            Text(strings.setPinDesc, style = MaterialTheme.typography.bodyMedium, color = Color(0xFFE0E0E0))
            OutlinedTextField(
                value = pinInput,
                onValueChange = { if (it.length <= 4 && it.all { c -> c.isDigit() }) pinInput = it },
                label = { Text("PIN") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                shape = RoundedCornerShape(12.dp),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showResetConfirm) {
        com.example.ui.components.AlvetakBottomSheet(
            onDismissRequest = { showResetConfirm = false },
            title = strings.resetConfirmTitle,
            titleIcon = Icons.Default.RestartAlt,
            titleIconTint = ExpenseRed,
            footer = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TextButton(
                        onClick = { showResetConfirm = false },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(strings.cancel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Button(
                        onClick = {
                            onResetData()
                            showResetConfirm = false
                            Toast.makeText(context, strings.resetToast, Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ExpenseRed, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(strings.resetButton, fontWeight = FontWeight.Bold)
                    }
                }
            }
        ) {
            Text(strings.resetConfirmBody, color = Color(0xFFE0E0E0), fontSize = 14.sp)
        }
    }
}

package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ai.ImportedModelInfo
import com.example.ai.LlmBackendChoice
import com.example.data.importexport.ImportMode
import com.example.data.repository.ExportFormat
import com.example.model.ExchangeRate
import com.example.model.SupportedCurrencies
import com.example.ui.dialogs.HuggingFaceModelsDialog
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.ForestGreenPrimary
import com.example.ui.viewmodel.LedgerImportState
import kotlinx.coroutines.launch
import java.util.Locale

import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.filled.Key
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    currentLanguage: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
    baseCurrency: String,
    onBaseCurrencyChange: (String) -> Unit,
    exchangeRates: List<ExchangeRate>,
    onUpdateExchangeRates: (Map<String, Double>) -> Unit,
    importedModel: ImportedModelInfo?,
    llmBackend: LlmBackendChoice,
    savedHfToken: String = "",
    onSaveHfToken: (String) -> Unit = {},
    onImportModelUri: (Uri) -> Unit,
    onDownloadHfModel: (downloadUrl: String, fileName: String, hfToken: String?) -> Unit,
    onRemoveModel: () -> Unit,
    onSetLlmBackend: (LlmBackendChoice) -> Unit,
    ledgerImportState: LedgerImportState,
    onImportLedgerUri: (Uri, ImportMode) -> Unit,
    onClearLedgerImportState: () -> Unit,
    hasPin: Boolean,
    onSetPin: (String?) -> Unit,
    onResetData: () -> Unit,
    onGenerateExport: suspend (ExportFormat) -> String,
    debugLogCount: Int = 0,
    onBuildDebugLog: () -> String = { "" },
    onClearDebugLog: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val modelPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportModelUri(uri)
    }

    var pendingLedgerUri by remember { mutableStateOf<Uri?>(null) }
    val ledgerPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingLedgerUri = uri
        }
    }

    var showPinDialog by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showRatesDialog by remember { mutableStateOf(false) }
    var showHfDialog by remember { mutableStateOf(false) }
    var showDebugLogDialog by remember { mutableStateOf(false) }
    var debugLogSnapshot by remember { mutableStateOf("") }
    var exportFormat by remember { mutableStateOf(ExportFormat.GNUCASH_XML) }
    var exportPreviewText by remember { mutableStateOf("") }
    var isExportLoading by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Region, Language & Base Currency
        item {
            Spacer(modifier = Modifier.height(8.dp))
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
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    // Language Toggle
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

                    // Base Currency Dropdown
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.AttachMoney, contentDescription = null, tint = ForestGreenPrimary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.baseCurrencyLabel, fontWeight = FontWeight.Bold)
                        }

                        var expanded by remember { mutableStateOf(false) }
                        val currentInfo = SupportedCurrencies.byCode(baseCurrency)
                        val currentDisplay = "${currentInfo.code} (${currentInfo.symbol.trim()}) - ${
                            if (currentLanguage == AppLanguage.TURKISH) currentInfo.nameTr else currentInfo.nameEn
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
                                        if (currentLanguage == AppLanguage.TURKISH) curr.nameTr else curr.nameEn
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

        // Exchange Rates Card
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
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
                            Column {
                                Text(strings.exchangeRatesHeader, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text(strings.exchangeRatesSubtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        FilledTonalButton(
                            onClick = { showRatesDialog = true },
                            modifier = Modifier.testTag("edit_rates_button")
                        ) {
                            Text(strings.editRatesButton, fontSize = 12.sp)
                        }
                    }

                    val displayRates = if (exchangeRates.isNotEmpty()) exchangeRates
                    else SupportedCurrencies.ALL.map { ExchangeRate(it.code, it.defaultRateToTry) }

                    displayRates.filter { it.currencyCode != "TRY" }.forEach { rate ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("1 ${rate.currencyCode}", fontWeight = FontWeight.Medium)
                            Text(
                                String.format(strings.language.locale, "₺%.2f", rate.rateToTry),
                                fontWeight = FontWeight.Bold,
                                color = ForestGreenPrimary
                            )
                        }
                    }
                }
            }
        }

        // Local LLM Model Section
        item {
            Text(
                text = strings.localLlmSectionHeader,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                letterSpacing = 1.sp
            )
        }

        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = importedModel?.fileName ?: strings.llmStatusNoModel,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = importedModel?.sizeReadable ?: strings.llmNoModelHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (savedHfToken.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = IncomeGreen.copy(alpha = 0.14f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.Key, contentDescription = null, tint = IncomeGreen, modifier = Modifier.size(14.dp))
                                Text(
                                    text = "HF ${strings.hfTokenSavedBadge}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = IncomeGreen
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LlmBackendChoice.entries.forEach { choice ->
                            FilterChip(
                                selected = llmBackend == choice,
                                onClick = { onSetLlmBackend(choice) },
                                label = { Text("${strings.llmLoadedBackend}: ${choice.label}") }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = { modelPickerLauncher.launch(arrayOf("*/*")) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.testTag("settings_import_model_button")
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (importedModel != null) strings.llmReplaceModelButton else strings.llmImportButton)
                        }
                        if (importedModel != null) {
                            TextButton(onClick = onRemoveModel) {
                                Text(strings.llmRemoveModelButton, color = ExpenseRed)
                            }
                        }
                    }

                    Button(
                        onClick = { showHfDialog = true },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_hf_models_button")
                    ) {
                        Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("${strings.hfModelsButton} · API Key")
                    }
                }
            }
        }

        // Security & Privacy
        item {
            Text(
                text = strings.securityHeader,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                letterSpacing = 1.sp
            )
        }

        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = ForestGreenPrimary)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(strings.passcodeProtection, fontWeight = FontWeight.Bold)
                                Text(
                                    if (hasPin) strings.pinActiveDesc else strings.pinInactiveDesc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Switch(
                            checked = hasPin,
                            onCheckedChange = { enable ->
                                if (enable) {
                                    showPinDialog = true
                                } else {
                                    onSetPin(null)
                                }
                            },
                            modifier = Modifier.testTag("pin_lock_switch")
                        )
                    }
                }
            }
        }

        // Data & Backup
        item {
            Text(
                text = strings.dataBackupHeader,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                letterSpacing = 1.sp
            )
        }

        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // Import GnuCash File Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.FileUpload, contentDescription = null, tint = ForestGreenPrimary)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(strings.importLedgerTitle, fontWeight = FontWeight.Bold)
                                Text(
                                    strings.importLedgerDesc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Button(
                            onClick = { ledgerPickerLauncher.launch(arrayOf("*/*")) },
                            modifier = Modifier.testTag("import_gnucash_button")
                        ) {
                            Text(strings.importButton)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.FileDownload, contentDescription = null, tint = ForestGreenPrimary)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(strings.exportLedgerTitle, fontWeight = FontWeight.Bold)
                                Text(strings.exportLedgerDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        FilledTonalButton(
                            onClick = {
                                isExportLoading = true
                                showExportDialog = true
                                coroutineScope.launch {
                                    exportPreviewText = onGenerateExport(exportFormat)
                                    isExportLoading = false
                                }
                            },
                            modifier = Modifier.testTag("export_button")
                        ) {
                            Text(strings.exportButton)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.RestartAlt, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(strings.resetLedgerTitle, fontWeight = FontWeight.Bold)
                                Text(strings.resetLedgerDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        TextButton(
                            onClick = { showResetConfirm = true },
                            modifier = Modifier.testTag("reset_data_button")
                        ) {
                            Text(strings.resetButton, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }

        // Diagnostics & Debug Log
        item {
            Text(
                text = strings.debugLogSectionHeader,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                letterSpacing = 1.sp
            )
        }

        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.BugReport, contentDescription = null, tint = ForestGreenPrimary)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(strings.debugLogTitle, fontWeight = FontWeight.Bold)
                                Text(
                                    text = strings.debugLogDesc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                        ) {
                            Text(
                                text = "$debugLogCount ${strings.debugLogEventsSuffix}",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                val report = onBuildDebugLog()
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("GnuCash Debug Log", report))
                                Toast.makeText(context, strings.debugLogCopiedToast, Toast.LENGTH_SHORT).show()
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("copy_debug_log_button")
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.debugLogCopyButton, maxLines = 1)
                        }

                        FilledTonalButton(
                            onClick = {
                                debugLogSnapshot = onBuildDebugLog()
                                showDebugLogDialog = true
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.testTag("view_debug_log_button")
                        ) {
                            Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(strings.debugLogViewButton, maxLines = 1)
                        }
                    }

                    if (debugLogCount > 0) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                onClick = {
                                    onClearDebugLog()
                                    Toast.makeText(context, strings.debugLogClearedToast, Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.testTag("clear_debug_log_button")
                            ) {
                                Icon(
                                    Icons.Default.DeleteSweep,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(strings.debugLogClearButton, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }

        // About Card
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Info, contentDescription = null, tint = ForestGreenPrimary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.aboutTitle, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = strings.aboutBody,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "v3.2 · LiteRT-LM & MediaPipe Local AI · TR/EN Multi-Currency",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(80.dp))
        }
    }

    // Exchange Rates Editor Dialog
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

        AlertDialog(
            onDismissRequest = { showRatesDialog = false },
            title = { Text(strings.exchangeRatesHeader) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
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
                    }
                ) {
                    Text(strings.saveRatesButton)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRatesDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    // Set PIN Dialog
    if (showPinDialog) {
        var pinInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text(strings.setPinTitle) },
            text = {
                Column {
                    Text(strings.setPinDesc, style = MaterialTheme.typography.bodyMedium)
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { if (it.length <= 4 && it.all { c -> c.isDigit() }) pinInput = it },
                        label = { Text("PIN") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (pinInput.length == 4) {
                            onSetPin(pinInput)
                            showPinDialog = false
                        }
                    },
                    enabled = pinInput.length == 4
                ) {
                    Text(strings.savePin)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    // Reset Confirm Dialog
    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text(strings.resetConfirmTitle) },
            text = { Text(strings.resetConfirmBody) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onResetData()
                        showResetConfirm = false
                        Toast.makeText(context, strings.resetToast, Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text(strings.resetButton, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text(strings.cancel) }
            }
        )
    }

    // Export Dialog
    if (showExportDialog) {
        var selectedTabIndex by remember { mutableIntStateOf(0) }

        Dialog(
            onDismissRequest = { showExportDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .clip(RoundedCornerShape(20.dp)),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = strings.exportLedgerTitle,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    TabRow(selectedTabIndex = selectedTabIndex) {
                        Tab(
                            selected = selectedTabIndex == 0,
                            onClick = {
                                selectedTabIndex = 0
                                exportFormat = ExportFormat.GNUCASH_XML
                                coroutineScope.launch { exportPreviewText = onGenerateExport(ExportFormat.GNUCASH_XML) }
                            },
                            text = { Text("GnuCash XML") }
                        )
                        Tab(
                            selected = selectedTabIndex == 1,
                            onClick = {
                                selectedTabIndex = 1
                                exportFormat = ExportFormat.QIF
                                coroutineScope.launch { exportPreviewText = onGenerateExport(ExportFormat.QIF) }
                            },
                            text = { Text("QIF") }
                        )
                        Tab(
                            selected = selectedTabIndex == 2,
                            onClick = {
                                selectedTabIndex = 2
                                exportFormat = ExportFormat.CSV
                                coroutineScope.launch { exportPreviewText = onGenerateExport(ExportFormat.CSV) }
                            },
                            text = { Text("CSV") }
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    ) {
                        LazyColumn(modifier = Modifier.padding(10.dp)) {
                            item {
                                Text(
                                    text = if (isExportLoading) "..." else exportPreviewText,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { showExportDialog = false }) { Text(strings.close) }

                        Button(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val clip = ClipData.newPlainText("GnuCash Export", exportPreviewText)
                                clipboard.setPrimaryClip(clip)
                                Toast.makeText(context, "${exportFormat.name} ${strings.copiedToast}", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.copyToClipboard)
                        }
                    }
                }
            }
        }
    }

    // GnuCash Import Mode Selector Dialog (after user picks a file)
    if (pendingLedgerUri != null) {
        val uriToImport = pendingLedgerUri!!
        AlertDialog(
            onDismissRequest = { pendingLedgerUri = null },
            title = { Text(strings.importModeTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Card(
                        onClick = {
                            pendingLedgerUri = null
                            onImportLedgerUri(uriToImport, ImportMode.REPLACE_LEDGER)
                        },
                        colors = CardDefaults.cardColors(containerColor = ForestGreenPrimary.copy(alpha = 0.1f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("import_mode_replace")
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(strings.importModeReplace, fontWeight = FontWeight.Bold, color = ForestGreenPrimary)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(strings.importModeReplaceDesc, style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    Card(
                        onClick = {
                            pendingLedgerUri = null
                            onImportLedgerUri(uriToImport, ImportMode.MERGE_LEDGER)
                        },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("import_mode_merge")
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(strings.importModeMerge, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(strings.importModeMergeDesc, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { pendingLedgerUri = null }) { Text(strings.cancel) }
            }
        )
    }

    // GnuCash Import Progress / Result Dialog
    when (ledgerImportState) {
        is LedgerImportState.Idle -> Unit
        is LedgerImportState.Importing -> {
            AlertDialog(
                onDismissRequest = {},
                title = { Text(strings.importLedgerTitle) },
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp))
                        Text(strings.importingLedger)
                    }
                },
                confirmButton = {}
            )
        }
        is LedgerImportState.Success -> {
            val s = ledgerImportState.summary
            val summaryText = if (currentLanguage == AppLanguage.TURKISH) {
                "Format: ${s.formatLabel}\n• Hesaplar: ${s.accountsImported}\n• İşlemler: ${s.transactionsImported}\n• Kayıtlar (Splits): ${s.splitsImported}\n• Para Birimleri: ${s.currencies.joinToString(", ")}"
            } else {
                "Format: ${s.formatLabel}\n• Accounts: ${s.accountsImported}\n• Transactions: ${s.transactionsImported}\n• Splits: ${s.splitsImported}\n• Currencies: ${s.currencies.joinToString(", ")}"
            }
            AlertDialog(
                onDismissRequest = onClearLedgerImportState,
                title = { Text(strings.importSuccessTitle) },
                text = { Text(summaryText) },
                confirmButton = {
                    Button(onClick = onClearLedgerImportState) { Text(strings.close) }
                }
            )
        }
        is LedgerImportState.Error -> {
            AlertDialog(
                onDismissRequest = onClearLedgerImportState,
                title = { Text(strings.importFailedTitle, color = ExpenseRed) },
                text = { Text(ledgerImportState.message) },
                confirmButton = {
                    Button(onClick = onClearLedgerImportState) { Text(strings.close) }
                }
            )
        }
    }

    // Hugging Face Models Dialog
    if (showHfDialog) {
        HuggingFaceModelsDialog(
            savedHfToken = savedHfToken,
            onSaveHfToken = onSaveHfToken,
            onDismiss = { showHfDialog = false },
            onDirectDownload = onDownloadHfModel
        )
    }

    // Full Diagnostic Debug Log Viewer Dialog
    if (showDebugLogDialog) {
        Dialog(
            onDismissRequest = { showDebugLogDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .clip(RoundedCornerShape(22.dp)),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.BugReport, contentDescription = null, tint = ForestGreenPrimary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = strings.debugLogTitle,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        TextButton(
                            onClick = {
                                onClearDebugLog()
                                debugLogSnapshot = onBuildDebugLog()
                                Toast.makeText(context, strings.debugLogClearedToast, Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Text(strings.debugLogClearButton, color = ExpenseRed)
                        }
                    }

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(360.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        SelectionContainer {
                            LazyColumn(modifier = Modifier.padding(12.dp)) {
                                item {
                                    Text(
                                        text = debugLogSnapshot,
                                        fontSize = 11.sp,
                                        lineHeight = 15.sp,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { showDebugLogDialog = false }) {
                            Text(strings.close)
                        }
                        Button(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("GnuCash Debug Log", debugLogSnapshot))
                                Toast.makeText(context, strings.debugLogCopiedToast, Toast.LENGTH_SHORT).show()
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.testTag("dialog_copy_debug_log_button")
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.debugLogCopyButton)
                        }
                    }
                }
            }
        }
    }
}

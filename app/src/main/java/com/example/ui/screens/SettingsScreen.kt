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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material3.LinearProgressIndicator
import com.example.ai.ImportedModelInfo
import com.example.ai.LlmBackendChoice
import com.example.data.importexport.ImportMode
import com.example.data.importexport.ImportPhase
import com.example.data.repository.ExportFormat
import com.example.data.repository.ExportPhase
import com.example.data.repository.ExportPreviewResult
import com.example.model.ExchangeRate
import com.example.model.SupportedCurrencies
import com.example.ui.dialogs.HuggingFaceModelsDialog
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.ForestGreenPrimary
import com.example.ui.viewmodel.LedgerExportState
import com.example.ui.viewmodel.LedgerImportState
import kotlinx.coroutines.launch
import java.util.Locale

import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.filled.Key
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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
    ledgerExportState: LedgerExportState = LedgerExportState.Idle,
    onExportLedgerUri: (Uri, ExportFormat) -> Unit = { _, _ -> },
    onClearLedgerExportState: () -> Unit = {},
    hasPin: Boolean,
    onSetPin: (String?) -> Unit,
    onResetData: () -> Unit,
    onGenerateExportPreview: suspend (ExportFormat) -> ExportPreviewResult,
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
    var exportFormat by remember { mutableStateOf(ExportFormat.GNUCASH_GZIP) }
    var exportPreview by remember { mutableStateOf<ExportPreviewResult?>(null) }
    var isExportPreviewLoading by remember { mutableStateOf(false) }

    val exportFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        if (uri != null) {
            showExportDialog = false
            onExportLedgerUri(uri, exportFormat)
        }
    }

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
                                isExportPreviewLoading = true
                                showExportDialog = true
                                coroutineScope.launch {
                                    exportPreview = onGenerateExportPreview(exportFormat)
                                    isExportPreviewLoading = false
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

    // Export Dialog (Streaming File Save + Fast Capped Preview)
    if (showExportDialog) {
        Dialog(
            onDismissRequest = { showExportDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .clip(RoundedCornerShape(22.dp)),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = strings.exportLedgerTitle,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ExportFormat.entries.forEach { fmt ->
                            FilterChip(
                                selected = exportFormat == fmt,
                                onClick = {
                                    exportFormat = fmt
                                    isExportPreviewLoading = true
                                    coroutineScope.launch {
                                        exportPreview = onGenerateExportPreview(fmt)
                                        isExportPreviewLoading = false
                                    }
                                },
                                label = { Text(fmt.shortLabel, fontSize = 12.sp) },
                                modifier = Modifier.testTag("export_format_${fmt.name.lowercase()}")
                            )
                        }
                    }

                    exportPreview?.let { preview ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ForestGreenPrimary.copy(alpha = 0.1f)
                        ) {
                            val statsText = if (currentLanguage == AppLanguage.TURKISH) {
                                "${preview.accountsCount} hesap · ${preview.transactionsCount} işlem · ${preview.splitsCount} kayıt"
                            } else {
                                "${preview.accountsCount} accounts · ${preview.transactionsCount} txns · ${preview.splitsCount} splits"
                            }
                            Text(
                                text = statsText,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = ForestGreenPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }

                    // Primary Direct-to-File Streaming Save Button
                    Button(
                        onClick = { exportFileLauncher.launch(exportFormat.defaultFileName()) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("export_save_to_file_button")
                    ) {
                        Icon(Icons.Default.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${strings.exportSaveToFileButton} (${exportFormat.shortLabel})",
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (exportPreview?.isTruncated == true) {
                        Text(
                            text = strings.exportPreviewTruncatedNote,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        if (isExportPreviewLoading) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(28.dp))
                            }
                        } else {
                            LazyColumn(modifier = Modifier.padding(10.dp)) {
                                item {
                                    Text(
                                        text = exportPreview?.text.orEmpty(),
                                        fontSize = 10.sp,
                                        lineHeight = 14.sp,
                                        fontFamily = FontFamily.Monospace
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
                        TextButton(onClick = { showExportDialog = false }) { Text(strings.close) }

                        FilledTonalButton(
                            onClick = {
                                val textToCopy = exportPreview?.text.orEmpty()
                                if (textToCopy.isNotEmpty()) {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText("GnuCash Export", textToCopy))
                                    Toast.makeText(context, "${exportFormat.shortLabel} ${strings.copiedToast}", Toast.LENGTH_SHORT).show()
                                }
                            },
                            enabled = !isExportPreviewLoading && !exportPreview?.text.isNullOrEmpty()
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

    // GnuCash Live Import Progress / Result Dialog
    when (val state = ledgerImportState) {
        is LedgerImportState.Idle -> Unit
        is LedgerImportState.Importing -> {
            val pct = (state.progress * 100f).toInt().coerceIn(0, 100)
            val phaseLabel = when (state.phase) {
                ImportPhase.READING -> strings.importPhaseReading
                ImportPhase.PARSING -> strings.importPhaseParsing
                ImportPhase.SAVING -> strings.importPhaseSaving
            }
            val elapsedSec = String.format(Locale.US, "%.1f", state.elapsedMs / 1000.0)
            AlertDialog(
                onDismissRequest = {},
                title = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(strings.importLedgerTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = ForestGreenPrimary.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "$pct%",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = ForestGreenPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(phaseLabel, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        LinearProgressIndicator(
                            progress = { state.progress.coerceIn(0.02f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(6.dp)),
                            color = ForestGreenPrimary
                        )
                        val countsLine = if (currentLanguage == AppLanguage.TURKISH) {
                            "${state.accountsCount} hesap · ${state.transactionsCount} işlem · ${state.splitsCount} kayıt"
                        } else {
                            "${state.accountsCount} accounts · ${state.transactionsCount} txns · ${state.splitsCount} splits"
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = countsLine,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${elapsedSec}s",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                confirmButton = {}
            )
        }
        is LedgerImportState.Success -> {
            val s = state.summary
            val secStr = formatDuration(s.durationMs, currentLanguage)
            val summaryText = if (currentLanguage == AppLanguage.TURKISH) {
                "Format: ${s.formatLabel}\n• Hesaplar: ${s.accountsImported}\n• İşlemler: ${s.transactionsImported}\n• Kayıtlar (Splits): ${s.splitsImported}\n• Para Birimleri: ${s.currencies.joinToString(", ")}\n• ${strings.durationLabel}: $secStr"
            } else {
                "Format: ${s.formatLabel}\n• Accounts: ${s.accountsImported}\n• Transactions: ${s.transactionsImported}\n• Splits: ${s.splitsImported}\n• Currencies: ${s.currencies.joinToString(", ")}\n• ${strings.durationLabel}: $secStr"
            }
            AlertDialog(
                onDismissRequest = onClearLedgerImportState,
                icon = { Icon(Icons.Default.CheckCircle, contentDescription = null, tint = IncomeGreen) },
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
                text = { Text(state.message) },
                confirmButton = {
                    Button(onClick = onClearLedgerImportState) { Text(strings.close) }
                }
            )
        }
    }

    // GnuCash Live Export Progress / Result Dialog
    when (val expState = ledgerExportState) {
        is LedgerExportState.Idle -> Unit
        is LedgerExportState.Exporting -> {
            val pct = (expState.progress * 100f).toInt().coerceIn(0, 100)
            val phaseLabel = when (expState.phase) {
                ExportPhase.LOADING -> strings.exportPhaseLoading
                ExportPhase.WRITING -> strings.exportPhaseWriting
                ExportPhase.FINALIZING -> strings.exportPhaseFinalizing
            }
            val elapsedSec = String.format(Locale.US, "%.1f", expState.elapsedMs / 1000.0)
            AlertDialog(
                onDismissRequest = {},
                title = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(expState.format.shortLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = ForestGreenPrimary.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "$pct%",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = ForestGreenPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(phaseLabel, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        LinearProgressIndicator(
                            progress = { expState.progress.coerceIn(0.02f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(6.dp)),
                            color = ForestGreenPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (expState.totalItems > 0) "${expState.itemsWritten} / ${expState.totalItems}" else "...",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${elapsedSec}s",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                confirmButton = {}
            )
        }
        is LedgerExportState.Success -> {
            val s = expState.summary
            val sizeStr = formatByteSize(s.bytesWritten)
            val durStr = formatDuration(s.durationMs, currentLanguage)
            val summaryText = if (currentLanguage == AppLanguage.TURKISH) {
                "Format: ${s.format.shortLabel}\n• Hesaplar: ${s.accountsExported}\n• İşlemler: ${s.transactionsExported}\n• Kayıtlar: ${s.splitsExported}\n• ${strings.fileSizeLabel}: $sizeStr\n• ${strings.durationLabel}: $durStr"
            } else {
                "Format: ${s.format.shortLabel}\n• Accounts: ${s.accountsExported}\n• Transactions: ${s.transactionsExported}\n• Splits: ${s.splitsExported}\n• ${strings.fileSizeLabel}: $sizeStr\n• ${strings.durationLabel}: $durStr"
            }
            AlertDialog(
                onDismissRequest = onClearLedgerExportState,
                icon = { Icon(Icons.Default.CheckCircle, contentDescription = null, tint = IncomeGreen) },
                title = { Text(strings.exportSuccessTitle) },
                text = { Text(summaryText) },
                confirmButton = {
                    Button(onClick = onClearLedgerExportState) { Text(strings.close) }
                }
            )
        }
        is LedgerExportState.Error -> {
            AlertDialog(
                onDismissRequest = onClearLedgerExportState,
                title = { Text(strings.exportFailedTitle, color = ExpenseRed) },
                text = { Text(expState.message) },
                confirmButton = {
                    Button(onClick = onClearLedgerExportState) { Text(strings.close) }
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

private fun formatDuration(durationMs: Long, language: AppLanguage): String {
    return if (durationMs < 1000L) {
        "${durationMs} ms"
    } else {
        val sec = String.format(Locale.US, "%.2f", durationMs / 1000.0)
        if (language == AppLanguage.TURKISH) "$sec sn" else "${sec}s"
    }
}

private fun formatByteSize(bytes: Long): String {
    return when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
    }
}

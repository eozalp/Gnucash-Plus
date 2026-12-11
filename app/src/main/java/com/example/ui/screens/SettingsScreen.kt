package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.SettingsBrightness
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.backup.BackupSnapshot
import com.example.data.backup.LedgerIntegrityReport
import com.example.data.git.GitRepoStats
import com.example.data.local.LedgerBook
import com.example.data.local.LinkedStorageKind
import com.example.model.CurrencyInfo
import com.example.model.ExchangeRate
import com.example.model.SupportedCurrencies
import com.example.ui.components.AlvetakBottomSheet
import com.example.ui.components.AlvetakMotion
import com.example.ui.dialogs.CreateCurrencySheet
import com.example.ui.dialogs.ManualExchangeRatesSheet
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.ForestGreenPrimary
import com.example.ui.theme.GnuCashGreen
import com.example.ui.theme.GnuCashOrange
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.TransferBlue
import com.example.ui.util.CurrencyUtils
import com.example.ui.viewmodel.AppThemeMode
import java.text.SimpleDateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    activeBook: LedgerBook,
    currentLanguage: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
    ledgerCurrency: String,
    viewCurrency: String,
    onViewCurrencyChange: (String) -> Unit,
    inputCurrency: String,
    onInputCurrencyChange: (String) -> Unit,
    allCurrencies: List<CurrencyInfo>,
    ratesMap: Map<String, Double>,
    exchangeRates: List<ExchangeRate>,
    onUpdateManualRatesRelativeToLedger: (Map<String, Double>) -> Unit,
    onCreateCustomCurrency: (code: String, symbol: String, name: String, rateToLedger: Double) -> Result<CurrencyInfo>,
    onDeleteCustomCurrency: (String) -> Unit,
    isFetchingLiveRates: Boolean = false,
    lastFxSyncInfo: String? = null,
    fxSyncError: String? = null,
    onFetchLiveRates: () -> Unit = {},
    onOpenAiDiagnostics: () -> Unit = {},
    onOpenMcpServer: () -> Unit = {},
    mcpServerRunning: Boolean = false,
    mcpPendingReviewCount: Int = 0,
    onOpenFilePicker: () -> Unit,
    onOpenExportDialog: () -> Unit,
    onSaveToLinkedDrive: () -> Unit,
    onReloadFromLinkedDrive: () -> Unit,
    onUnlinkDriveFile: () -> Unit,
    isAutoSyncing: Boolean = false,
    autoSyncError: String? = null,
    needsFilePermissionRelink: Boolean = false,
    onRelinkMountedFile: () -> Unit = {},
    onToggleAutoSync: (Boolean) -> Unit = {},
    localBackups: List<BackupSnapshot> = emptyList(),
    integrityReport: LedgerIntegrityReport? = null,
    isBackupBusy: Boolean = false,
    onCreateManualBackup: () -> Unit = {},
    onOpenLocalBackups: () -> Unit = {},
    gitStats: GitRepoStats = GitRepoStats(),
    onOpenGitHistory: () -> Unit = {},
    themeMode: AppThemeMode = AppThemeMode.DARK,
    onThemeModeChange: (AppThemeMode) -> Unit = {},
    hideBalances: Boolean = false,
    onToggleHideBalances: () -> Unit = {},
    biometricEnabled: Boolean = true,
    onBiometricEnabledChange: (Boolean) -> Unit = {},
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
    var showUnlinkConfirm by remember { mutableStateOf(false) }
    var showRatesDialog by remember { mutableStateOf(false) }
    var showCreateCurrencyDialog by remember { mutableStateOf(false) }

    // 4 clean collapsible groups
    var syncExpanded by remember { mutableStateOf(true) }
    var appearanceExpanded by remember { mutableStateOf(true) }
    var currencyExpanded by remember { mutableStateOf(false) }
    var dataExpanded by remember { mutableStateOf(false) }

    val syncSummary = when {
        needsFilePermissionRelink -> if (isTr) "Erişim izni yenilenmeli" else "Permission relink needed"
        activeBook.isLinkedToFile -> activeBook.linkedFileName ?: if (isTr) "Bağlı dosya" else "Mounted file"
        else -> if (isTr) "Yerel defter · Dosya bağlı değil" else "Local book · No mounted file"
    }

    val themeLabel = when (themeMode) {
        AppThemeMode.SYSTEM -> if (isTr) "Sistem" else "System"
        AppThemeMode.DARK -> if (isTr) "Koyu" else "Dark"
        AppThemeMode.LIGHT -> if (isTr) "Açık" else "Light"
    }
    val appearanceSummary = buildString {
        append(themeLabel)
        append(" · ")
        append(currentLanguage.nativeLabel)
        if (hasPin) append(if (isTr) " · PIN Aktif" else " · PIN On")
    }
    val currencySummary = if (isTr) {
        "Defter $ledgerCurrency · Görünüm $viewCurrency · Giriş $inputCurrency"
    } else {
        "Ledger $ledgerCurrency · View $viewCurrency · Input $inputCurrency"
    }
    val dataSummary = if (isTr) {
        "${localBackups.size} yedek · ${gitStats.commitCount} git kayıt"
    } else {
        "${localBackups.size} backups · ${gitStats.commitCount} git commits"
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "top_spacer") { Spacer(modifier = Modifier.height(6.dp)) }

        // GROUP 1: MOUNTED FILE & SYNC
        item(key = "group_sync") {
            SettingsCollapsibleSection(
                title = if (isTr) "Dosya & Senkron" else "Mounted File & Sync",
                summary = syncSummary,
                icon = Icons.Default.CloudDone,
                iconTint = if (needsFilePermissionRelink || !autoSyncError.isNullOrBlank()) ExpenseRed else ForestGreenPrimary,
                expanded = syncExpanded,
                onToggle = { syncExpanded = !syncExpanded },
                testTag = "settings_section_sync"
            ) {
                val compactButtonPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (needsFilePermissionRelink) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, ExpenseRed.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (isTr) "Dosya Yazma İzni Yenilenmeli" else "File Write Permission Expired",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    text = if (isTr) {
                                        "Android veya bulut sağlayıcısı erişim iznini sıfırladı. Yerel verilerinizi kaybetmeden aynı dosyayı yeniden seçin."
                                    } else {
                                        "Android or the cloud provider revoked access. Re-pick the same file without losing any local edits."
                                    },
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Button(
                                    onClick = onRelinkMountedFile,
                                    colors = ButtonDefaults.buttonColors(containerColor = GnuCashGreen, contentColor = Color.White),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("settings_relink_file_button")
                                ) {
                                    Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (isTr) "Dosyayı Yeniden Bağla (Veriyi Kaybetmeden)" else "Relink File (Keep Local Data)",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    if (activeBook.isLinkedToFile) {
                        val syncStamp = remember(activeBook.lastSyncedAt, currentLanguage) {
                            if (activeBook.lastSyncedAt > 0L) {
                                SimpleDateFormat("dd MMM HH:mm", strings.language.locale)
                                    .format(Date(activeBook.lastSyncedAt))
                            } else ""
                        }
                        val (storageIcon, storageBadge) = when (activeBook.storageKind) {
                            LinkedStorageKind.LOCAL_DEVICE -> Icons.Default.PhoneAndroid to (if (isTr) "Cihaz" else "Device")
                            LinkedStorageKind.GOOGLE_DRIVE -> Icons.Default.CloudDone to "Google Drive"
                            LinkedStorageKind.NETWORK_MOUNT -> Icons.Default.Lan to (if (isTr) "Ağ / Mount" else "Network Mount")
                            LinkedStorageKind.CLOUD_PROVIDER -> Icons.Default.CloudDone to (if (isTr) "Bulut" else "Cloud")
                            LinkedStorageKind.UNKNOWN -> Icons.Default.FolderOpen to (if (isTr) "Dosya" else "File")
                        }
                        val statusColor = when {
                            !autoSyncError.isNullOrBlank() -> ExpenseRed
                            isAutoSyncing -> TransferBlue
                            activeBook.hasUnsyncedChanges -> GnuCashOrange
                            else -> IncomeGreen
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
                                if (isAutoSyncing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = TransferBlue
                                    )
                                } else {
                                    Icon(
                                        imageVector = storageIcon,
                                        contentDescription = null,
                                        tint = statusColor,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = activeBook.linkedFileName ?: "ledger.gnucash",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Surface(
                                            color = statusColor.copy(alpha = 0.14f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = storageBadge,
                                                color = statusColor,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                softWrap = false,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = when {
                                            isAutoSyncing ->
                                                if (isTr) "Dosyaya otomatik kaydediliyor…" else "Auto-saving to mounted file…"
                                            activeBook.hasUnsyncedChanges ->
                                                if (isTr) "Kaydedilmemiş yerel değişiklikler var" else "Unsaved local changes"
                                            syncStamp.isNotBlank() ->
                                                if (isTr) "Güncel · $syncStamp" else "Synced · $syncStamp"
                                            else ->
                                                if (isTr) "Bağlı GnuCash dosyası" else "Mounted GnuCash file"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = statusColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(
                                onClick = { showUnlinkConfirm = true },
                                modifier = Modifier.testTag("settings_unlink_drive")
                            ) {
                                Icon(
                                    Icons.Default.LinkOff,
                                    contentDescription = if (isTr) "Bağlantıyı Kaldır" else "Unmount",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        if (!autoSyncError.isNullOrBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, ExpenseRed.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = autoSyncError,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                )
                            }
                        }

                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isTr) "Otomatik Kaydet (Şeffaf Senkron)" else "Auto-Save to Mounted File",
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (isTr) {
                                            "Değişiklikleri bağlı dosyaya arka planda güvenle yazar"
                                        } else {
                                            "Silently writes edits back with conflict protection"
                                        },
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Switch(
                                    checked = activeBook.autoSyncEnabled,
                                    onCheckedChange = onToggleAutoSync,
                                    modifier = Modifier.testTag("settings_auto_sync_switch")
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
                                contentPadding = compactButtonPadding,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_save_to_drive")
                            ) {
                                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isTr) "Kaydet" else "Save",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            OutlinedButton(
                                onClick = onReloadFromLinkedDrive,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = compactButtonPadding,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_reload_from_drive")
                            ) {
                                Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isTr) "Yenile" else "Reload",
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    } else {
                        Text(
                            text = if (isTr) {
                                "Cihaz, Google Drive, Nextcloud veya CX File Explorer (SMB/WebDAV/SFTP) üzerindeki herhangi bir .gnucash dosyasını şeffaf olarak bağlayıp doğrudan düzenleyin."
                            } else {
                                "Mount any .gnucash file from Device, Google Drive, Nextcloud, or CX File Explorer (SMB/WebDAV/SFTP) and edit it transparently."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onOpenFilePicker,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = compactButtonPadding,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("import_gnucash_button")
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isTr) "Dosya Bağla" else "Mount File",
                                fontSize = 13.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        FilledTonalButton(
                            onClick = onOpenExportDialog,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = compactButtonPadding,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("export_button")
                        ) {
                            Icon(Icons.Default.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isTr) "Dışa Aktar" else "Export",
                                fontSize = 13.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // GROUP 2: APPEARANCE, PRIVACY & SECURITY
        item(key = "group_appearance") {
            SettingsCollapsibleSection(
                title = if (isTr) "Görünüm & Güvenlik" else "Appearance & Security",
                summary = appearanceSummary,
                icon = Icons.Default.Palette,
                iconTint = MaterialTheme.colorScheme.primary,
                expanded = appearanceExpanded,
                onToggle = { appearanceExpanded = !appearanceExpanded },
                testTag = "settings_section_appearance"
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // Theme Mode Switcher
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (isTr) "Tema" else "Theme",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val options = listOf(
                                Triple(AppThemeMode.SYSTEM, if (isTr) "Sistem" else "System", Icons.Default.SettingsBrightness),
                                Triple(AppThemeMode.DARK, if (isTr) "Koyu" else "Dark", Icons.Default.DarkMode),
                                Triple(AppThemeMode.LIGHT, if (isTr) "Açık" else "Light", Icons.Default.LightMode)
                            )
                            options.forEach { (mode, label, icon) ->
                                FilterChip(
                                    selected = themeMode == mode,
                                    onClick = { onThemeModeChange(mode) },
                                    leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    label = { Text(label, fontSize = 12.sp) },
                                    modifier = Modifier.testTag("theme_mode_${mode.code}")
                                )
                            }
                        }
                    }

                    // Privacy Mode
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = if (hideBalances) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = null,
                                tint = ForestGreenPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = if (isTr) "Gizlilik Modu (Bakiyeleri Gizle)" else "Privacy Mode (Hide Balances)",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = if (isTr) "Tüm tutarları •••• şeklinde maskeler" else "Masks all monetary amounts as ••••",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = hideBalances,
                            onCheckedChange = { onToggleHideBalances() },
                            modifier = Modifier.testTag("settings_privacy_switch")
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    // Language Switcher
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Language, contentDescription = null, tint = ForestGreenPrimary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.languageLabel, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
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

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    // PIN Lock
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = ForestGreenPrimary, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(strings.passcodeProtection, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        }
                        Switch(
                            checked = hasPin,
                            onCheckedChange = { enable ->
                                if (enable) showPinDialog = true else onSetPin(null)
                            },
                            modifier = Modifier.testTag("pin_lock_switch")
                        )
                    }

                    // Biometric Unlock (available when PIN lock is enabled)
                    AnimatedVisibility(visible = hasPin) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.Fingerprint, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = if (isTr) "Biyometrik Kilit Açma" else "Biometric Unlock",
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp
                                    )
                                    Text(
                                        text = if (isTr) "Parmak izi veya yüz tanıma ile hızlı giriş" else "Quick unlock via fingerprint or face",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = biometricEnabled,
                                onCheckedChange = onBiometricEnabledChange,
                                modifier = Modifier.testTag("settings_biometric_switch")
                            )
                        }
                    }
                }
            }
        }

        // GROUP 3: CURRENCIES & FX RATES
        item(key = "group_currency") {
            SettingsCollapsibleSection(
                title = if (isTr) "Para Birimi & Kurlar" else "Currencies & FX Rates",
                summary = currencySummary,
                icon = Icons.Default.CurrencyExchange,
                iconTint = ForestGreenPrimary,
                expanded = currencyExpanded,
                onToggle = { currencyExpanded = !currencyExpanded },
                testTag = "settings_section_currency"
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    val ledgerInfo = SupportedCurrencies.byCode(ledgerCurrency)
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_ledger_currency_locked")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Column {
                                    Text(
                                        text = if (isTr) "Defter Para Birimi (Kilitli)" else "Ledger Default Currency (Locked)",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                    Text(
                                        text = if (isTr) "Defter başına bir kez belirlenir" else "Set once per ledger book",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                            ) {
                                Text(
                                    text = "${ledgerInfo.code} (${ledgerInfo.symbol.trim()})",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    // View Currency
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Visibility, contentDescription = null, tint = ForestGreenPrimary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (isTr) "Görüntüleme Para Birimi" else "View Currency", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                        var viewExpanded by remember { mutableStateOf(false) }
                        val viewInfo = SupportedCurrencies.byCode(viewCurrency)
                        val viewDisplay = "${viewInfo.code} (${viewInfo.symbol.trim()}) - ${if (isTr) viewInfo.nameTr else viewInfo.nameEn}"

                        ExposedDropdownMenuBox(
                            expanded = viewExpanded,
                            onExpandedChange = { viewExpanded = !viewExpanded },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = viewDisplay,
                                onValueChange = {},
                                readOnly = true,
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = viewExpanded) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true)
                                    .fillMaxWidth()
                                    .testTag("settings_view_currency")
                            )
                            ExposedDropdownMenu(
                                expanded = viewExpanded,
                                onDismissRequest = { viewExpanded = false }
                            ) {
                                allCurrencies.forEach { curr ->
                                    val label = "${curr.code} (${curr.symbol.trim()}) - ${if (isTr) curr.nameTr else curr.nameEn}"
                                    DropdownMenuItem(
                                        text = { Text(label) },
                                        onClick = {
                                            onViewCurrencyChange(curr.code)
                                            viewExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Input Currency
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Edit, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (isTr) "Giriş Para Birimi" else "Input Currency", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                        var inputExpanded by remember { mutableStateOf(false) }
                        val inputInfo = SupportedCurrencies.byCode(inputCurrency)
                        val inputDisplay = "${inputInfo.code} (${inputInfo.symbol.trim()}) - ${if (isTr) inputInfo.nameTr else inputInfo.nameEn}"

                        ExposedDropdownMenuBox(
                            expanded = inputExpanded,
                            onExpandedChange = { inputExpanded = !inputExpanded },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = inputDisplay,
                                onValueChange = {},
                                readOnly = true,
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = inputExpanded) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true)
                                    .fillMaxWidth()
                                    .testTag("settings_input_currency")
                            )
                            ExposedDropdownMenu(
                                expanded = inputExpanded,
                                onDismissRequest = { inputExpanded = false }
                            ) {
                                allCurrencies.forEach { curr ->
                                    val label = "${curr.code} (${curr.symbol.trim()}) - ${if (isTr) curr.nameTr else curr.nameEn}"
                                    DropdownMenuItem(
                                        text = { Text(label) },
                                        onClick = {
                                            onInputCurrencyChange(curr.code)
                                            inputExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(strings.exchangeRatesHeader, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        TextButton(
                            onClick = { showRatesDialog = true },
                            modifier = Modifier.testTag("edit_rates_button")
                        ) {
                            Text(strings.editRatesButton, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        }
                    }

                    val quotedCurrencies = allCurrencies.filterNot { it.code.equals(ledgerCurrency, ignoreCase = true) }
                    quotedCurrencies.forEach { curr ->
                        val relRate = CurrencyUtils.rateRelativeTo(curr.code, ledgerCurrency, ratesMap)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = "1 ${curr.code}", fontWeight = FontWeight.Medium, fontSize = 13.sp)
                            Text(
                                text = CurrencyUtils.formatRate(relRate, ledgerCurrency, strings.language.locale),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = ForestGreenPrimary,
                                fontSize = 13.sp
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { showCreateCurrencyDialog = true },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("add_custom_currency_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(if (isTr) "Birim Ekle" else "New Currency", fontSize = 13.sp, maxLines = 1, softWrap = false)
                        }
                        Button(
                            onClick = onFetchLiveRates,
                            enabled = !isFetchingLiveRates,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("fetch_live_rates_button")
                        ) {
                            if (isFetchingLiveRates) {
                                CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(if (isTr) "Güncelleniyor" else "Updating", fontSize = 13.sp, maxLines = 1)
                            } else {
                                Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(if (isTr) "Canlı Kur" else "Live Rates", fontSize = 13.sp, maxLines = 1)
                            }
                        }
                    }

                    if (!lastFxSyncInfo.isNullOrBlank()) {
                        Text(text = "✓ $lastFxSyncInfo", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = IncomeGreen)
                    }
                    if (!fxSyncError.isNullOrBlank()) {
                        Text(text = fxSyncError, style = MaterialTheme.typography.labelSmall, color = ExpenseRed)
                    }
                }
            }
        }

        // GROUP 4: DATA SAFETY, GIT DIFF TRAIL & DIAGNOSTICS
        item(key = "group_data") {
            SettingsCollapsibleSection(
                title = if (isTr) "Veri, Yedekler & Git Geçmişi" else "Data, Backups & Git Log",
                summary = dataSummary,
                icon = Icons.Default.Shield,
                iconTint = if (integrityReport?.isHealthy != false) IncomeGreen else GnuCashOrange,
                expanded = dataExpanded,
                onToggle = { dataExpanded = !dataExpanded },
                testTag = "settings_section_data"
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val healthy = integrityReport?.isHealthy != false
                    val statusTint = if (healthy) IncomeGreen else GnuCashOrange
                    val latestBackupStamp = remember(localBackups.firstOrNull()?.timestampMs, currentLanguage) {
                        localBackups.firstOrNull()?.let { snap ->
                            SimpleDateFormat("dd MMM HH:mm", strings.language.locale).format(Date(snap.timestampMs))
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (healthy) Icons.Default.VerifiedUser else Icons.Default.WarningAmber,
                            contentDescription = null,
                            tint = statusTint,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            val titleLine = if (integrityReport != null) {
                                if (healthy) {
                                    if (isTr) "Defter Sağlıklı · ${integrityReport.accountCount} hesap · ${integrityReport.transactionCount} işlem"
                                    else "Healthy · ${integrityReport.accountCount} accounts · ${integrityReport.transactionCount} txns"
                                } else {
                                    if (isTr) "Bütünlük Uyarısı (${integrityReport.unbalancedTransactionCount} dengesiz)"
                                    else "Integrity Alert (${integrityReport.unbalancedTransactionCount} unbalanced)"
                                }
                            } else {
                                if (isTr) "Otomatik Koruma Aktif" else "Automatic Protection Active"
                            }
                            Text(text = titleLine, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val subtitleLine = if (localBackups.isNotEmpty() && latestBackupStamp != null) {
                                if (isTr) "${localBackups.size} doğrulanmış yerel yedek · Son: $latestBackupStamp"
                                else "${localBackups.size} verified local snapshots · Latest: $latestBackupStamp"
                            } else {
                                if (isTr) "Dosya kaydı, içe aktarma ve günlük otomatik yedekleme açık"
                                else "Auto-snapshots before file save, import & daily"
                            }
                            Text(
                                text = subtitleLine,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (healthy) MaterialTheme.colorScheme.onSurfaceVariant else GnuCashOrange
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onCreateManualBackup,
                            enabled = !isBackupBusy,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_backup_now")
                        ) {
                            if (isBackupBusy) {
                                CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isTr) "Yedekle" else "Backup", fontSize = 13.sp, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onOpenLocalBackups,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_open_backups")
                        ) {
                            Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isTr) "Yedekler (${localBackups.size})" else "Restore (${localBackups.size})", fontSize = 13.sp, maxLines = 1)
                        }
                    }

                    // Git Diff Trail row
                    val journalKb = if (gitStats.journalSizeBytes < 1024L) {
                        "${gitStats.journalSizeBytes} B"
                    } else {
                        String.format(java.util.Locale.US, "%.1f KB", gitStats.journalSizeBytes / 1024.0)
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onOpenGitHistory() }
                            .testTag("settings_open_git_history")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccountTree,
                                contentDescription = null,
                                tint = if (gitStats.chainValid) IncomeGreen else GnuCashOrange,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isTr) "Değişiklik Günlüğü (Diff Trail)" else "Diff Trail (Git Log)",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                                Text(
                                    text = buildString {
                                        if (gitStats.headHashShort.isNotBlank()) append("#${gitStats.headHashShort} · ")
                                        append(if (isTr) "${gitStats.commitCount} kayıt · $journalKb" else "${gitStats.commitCount} commits · $journalKb")
                                    },
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(
                            1.dp,
                            if (mcpServerRunning) ForestGreenPrimary.copy(alpha = 0.55f)
                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onOpenMcpServer() }
                            .testTag("open_mcp_server_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Hub,
                                contentDescription = null,
                                tint = if (mcpServerRunning) IncomeGreen else ForestGreenPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isTr) "Gömülü MCP Sunucusu" else "Embedded MCP Server",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                                Text(
                                    text = buildString {
                                        append(
                                            if (mcpServerRunning) {
                                                if (isTr) "Aktif" else "Running"
                                            } else {
                                                if (isTr) "Kapalı · İzinleri yapılandır" else "Stopped · Configure permissions"
                                            }
                                        )
                                        if (mcpPendingReviewCount > 0) {
                                            append(
                                                if (isTr) " · $mcpPendingReviewCount onay bekliyor"
                                                else " · $mcpPendingReviewCount pending review"
                                            )
                                        }
                                    },
                                    fontSize = 11.5.sp,
                                    color = if (mcpPendingReviewCount > 0) GnuCashOrange else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onOpenAiDiagnostics() }
                            .padding(vertical = 6.dp)
                            .testTag("open_ai_diagnostics_card"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Memory, contentDescription = null, tint = ForestGreenPrimary)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(strings.aiDiagnosticsNavTitle, fontWeight = FontWeight.SemiBold)
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.RestartAlt, contentDescription = null, tint = ExpenseRed)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(strings.resetLedgerTitle, fontWeight = FontWeight.SemiBold)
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

        item(key = "bottom_spacer") { Spacer(modifier = Modifier.height(48.dp)) }
    }

    if (showRatesDialog) {
        ManualExchangeRatesSheet(
            ledgerCurrency = ledgerCurrency,
            allCurrencies = allCurrencies,
            ratesMap = ratesMap,
            onSaveRatesRelativeToLedger = onUpdateManualRatesRelativeToLedger,
            onDeleteCustomCurrency = onDeleteCustomCurrency,
            onOpenCreateCurrency = {
                showRatesDialog = false
                showCreateCurrencyDialog = true
            },
            onDismiss = { showRatesDialog = false }
        )
    }

    if (showCreateCurrencyDialog) {
        CreateCurrencySheet(
            ledgerCurrency = ledgerCurrency,
            existingCodes = allCurrencies.map { it.code }.toSet(),
            onCreateCurrency = onCreateCustomCurrency,
            onDismiss = { showCreateCurrencyDialog = false }
        )
    }

    if (showPinDialog) {
        var pinInput by remember { mutableStateOf("") }
        AlvetakBottomSheet(
            onDismissRequest = { showPinDialog = false },
            title = strings.setPinTitle,
            titleIcon = Icons.Default.Lock,
            titleIconTint = MaterialTheme.colorScheme.primary,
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
            Text(strings.setPinDesc, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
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
        var resetApproved by remember { mutableStateOf(false) }
        AlvetakBottomSheet(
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
                        enabled = resetApproved,
                        colors = ButtonDefaults.buttonColors(containerColor = ExpenseRed, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(strings.resetButton, fontWeight = FontWeight.Bold)
                    }
                }
            }
        ) {
            com.example.ui.components.DangerApprovalBox(
                warningTitle = if (isTr) "Dikkat: Aktif Defter Tamamen Sıfırlanacak" else "Warning: Active Ledger Will Be Wiped",
                consequences = if (isTr) listOf(
                    "Aktif defterdeki tüm hesaplar, işlemler, bölünmüş kayıtlar ve öğrenilen kurallar silinip başlangıç hesap planı yüklenecek.",
                    "Sıfırlamadan önce Yerel Yedekler altına otomatik bir güvenlik kopyası (PRE_RESET) kaydedilir."
                ) else listOf(
                    "All accounts, transactions, splits, and learned rules in the active book will be erased and replaced with the starter Chart of Accounts.",
                    "An automatic local safety backup (PRE_RESET) is saved first under Local Backups."
                ),
                approvalLabel = if (isTr) "Tüm kayıtların sıfırlanmasını onaylıyorum" else "I understand and approve resetting the ledger",
                approved = resetApproved,
                onApprovedChange = { resetApproved = it }
            )
        }
    }

    if (showUnlinkConfirm) {
        AlvetakBottomSheet(
            onDismissRequest = { showUnlinkConfirm = false },
            title = if (isTr) "Dosya Bağlantısını Kaldır" else "Unmount Linked File",
            titleIcon = Icons.Default.LinkOff,
            titleIconTint = ExpenseRed,
            footer = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TextButton(
                        onClick = { showUnlinkConfirm = false },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(strings.cancel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Button(
                        onClick = {
                            onUnlinkDriveFile()
                            showUnlinkConfirm = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ExpenseRed, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (isTr) "Bağlantıyı Kes" else "Unmount", fontWeight = FontWeight.Bold)
                    }
                }
            }
        ) {
            Text(
                text = if (isTr) {
                    "\"${activeBook.linkedFileName ?: "ledger.gnucash"}\" dosyasıyla bağlantıyı kaldırmak istediğinizden emin misiniz? Yerel defter verileriniz korunur."
                } else {
                    "Are you sure you want to unlink \"${activeBook.linkedFileName ?: "ledger.gnucash"}\"? Your local ledger data will be kept."
                },
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 14.sp
            )
        }
    }
}

@Composable
private fun SettingsCollapsibleSection(
    title: String,
    summary: String,
    icon: ImageVector,
    iconTint: Color,
    expanded: Boolean,
    onToggle: () -> Unit,
    testTag: String,
    content: @Composable () -> Unit
) {
    val chevronRot by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = AlvetakMotion.snappySpring(),
        label = "settingsChevronRot"
    )
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .testTag(testTag),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(22.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = summary,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.graphicsLayer { rotationZ = chevronRot }
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = AlvetakMotion.panelExpandEnter(),
                exit = AlvetakMotion.panelExpandExit()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                ) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                        modifier = Modifier.padding(bottom = 14.dp)
                    )
                    content()
                }
            }
        }
    }
}

package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mcp.McpAccessPolicy
import com.example.mcp.McpActionStatus
import com.example.mcp.McpAuditEntry
import com.example.mcp.McpBindMode
import com.example.mcp.McpCapability
import com.example.mcp.McpPendingAction
import com.example.mcp.McpSafetyPreset
import com.example.mcp.McpServerConfig
import com.example.mcp.McpServerRuntimeState
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.ForestGreenPrimary
import com.example.ui.theme.GnuCashGreen
import com.example.ui.theme.GnuCashOrange
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun McpServerScreen(
    config: McpServerConfig,
    runtime: McpServerRuntimeState,
    pendingActions: List<McpPendingAction>,
    auditLog: List<McpAuditEntry>,
    baseCurrency: String,
    onSetEnabled: (Boolean) -> Unit,
    onSetBindMode: (McpBindMode) -> Unit,
    onSetPort: (Int) -> Unit,
    onApplyPreset: (McpSafetyPreset) -> Unit,
    onSetCapabilityPolicy: (McpCapability, McpAccessPolicy) -> Unit,
    onSetAutoAcceptCapCents: (Long) -> Unit,
    onSetProtectHiddenAccounts: (Boolean) -> Unit,
    onSetPauseWhenAppLocked: (Boolean) -> Unit,
    onSetKeepAwakeWithWakeLock: (Boolean) -> Unit,
    onRotateToken: () -> Unit,
    onApproveAction: (String) -> Unit,
    onRejectAction: (String) -> Unit,
    onApproveAllActions: () -> Unit,
    onRejectAllActions: () -> Unit,
    onClearResolvedActions: () -> Unit,
    onClearAuditLog: () -> Unit,
    onRunSelfTest: ((String) -> Unit) -> Unit,
    onRefreshNetwork: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val strings = LocalAppStrings.current
    val isTr = strings.language == AppLanguage.TURKISH
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    fun checkNotificationsGranted(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    var notificationsGranted by remember { mutableStateOf(checkNotificationsGranted()) }
    var batteryUnrestricted by remember {
        mutableStateOf(com.example.mcp.McpServiceController.isIgnoringBatteryOptimizations(context))
    }
    var pendingStartAfterNotifPrompt by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationsGranted = granted || checkNotificationsGranted()
        if (pendingStartAfterNotifPrompt) {
            pendingStartAfterNotifPrompt = false
            onSetEnabled(true)
        }
        if (!notificationsGranted) {
            Toast.makeText(
                context,
                if (isTr) "Bildirim izni kapalı: kalıcı uyarı çubuğu görünmeyebilir"
                else "Notifications denied: persistent status bar notice may be hidden",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationsGranted = checkNotificationsGranted()
                batteryUnrestricted = com.example.mcp.McpServiceController.isIgnoringBatteryOptimizations(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun requestNotificationPermissionOrOpenSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !checkNotificationsGranted()) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
            runCatching { context.startActivity(intent) }.onFailure {
                val fallback = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null)
                )
                runCatching { context.startActivity(fallback) }
            }
        }
    }

    fun openBatteryOptimizationSettings() {
        val batteryIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        val started = runCatching { context.startActivity(batteryIntent) }.isSuccess
        if (!started) {
            val fallback = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null)
            )
            runCatching { context.startActivity(fallback) }
        }
    }

    fun handleToggleServer(enabled: Boolean) {
        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !checkNotificationsGranted()) {
            pendingStartAfterNotifPrompt = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            onSetEnabled(enabled)
        }
    }

    val pendingCount = remember(pendingActions) {
        pendingActions.count { it.status == McpActionStatus.PENDING }
    }
    var selectedTab by rememberSaveable {
        mutableIntStateOf(if (pendingCount > 0) 1 else 0)
    }

    LaunchedEffect(Unit) {
        onRefreshNetwork()
    }

    fun copyToClipboard(text: String, toastMessage: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("MCP", text))
        Toast.makeText(context, toastMessage, Toast.LENGTH_SHORT).show()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = if (isTr) "Gömülü MCP Sunucusu" else "Embedded MCP Server",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isTr) "Güvenli Ajan Köprüsü · MCP 2025-03-26" else "Safe Agent Bridge · MCP 2025-03-26",
                            color = Color.White.copy(alpha = 0.80f),
                            fontSize = 11.5.sp,
                            maxLines = 1
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("mcp_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = if (isTr) "Geri" else "Back",
                            tint = Color.White
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = GnuCashGreen)
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Hero Control & Status Card
            item(key = "mcp_hero") {
                McpServerHeroCard(
                    config = config,
                    runtime = runtime,
                    pendingCount = pendingCount,
                    notificationsGranted = notificationsGranted,
                    batteryUnrestricted = batteryUnrestricted,
                    isTr = isTr,
                    onToggleEnabled = ::handleToggleServer,
                    onCopyEndpoint = {
                        copyToClipboard(
                            runtime.primaryEndpointUrl(config.bindMode),
                            if (isTr) "MCP adresi kopyalandı" else "MCP endpoint copied"
                        )
                    },
                    onRunSelfTest = {
                        onRunSelfTest { msg ->
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        }
                    },
                    onRequestNotificationPermission = ::requestNotificationPermissionOrOpenSettings,
                    onOpenBatterySettings = ::openBatteryOptimizationSettings
                )
            }

            // 4-Tab Segmented Bar
            item(key = "mcp_tabs") {
                val tabs = listOf(
                    0 to (if (isTr) "İzinler" else "Permissions"),
                    1 to (if (isTr) "Onay" else "Review"),
                    2 to (if (isTr) "Bağlan" else "Connect"),
                    3 to (if (isTr) "Günlük" else "Audit")
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        tabs.forEach { (idx, label) ->
                            val selected = selectedTab == idx
                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = if (selected) GnuCashGreen else Color.Transparent,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .clickable { selectedTab = idx }
                                    .testTag("mcp_tab_$idx")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (idx == 1 && pendingCount > 0) {
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Surface(
                                            shape = CircleShape,
                                            color = if (selected) Color.White else GnuCashOrange
                                        ) {
                                            Text(
                                                text = pendingCount.toString(),
                                                color = if (selected) GnuCashGreen else Color.White,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Active Tab Content
            item(key = "mcp_tab_body_$selectedTab") {
                when (selectedTab) {
                    0 -> McpPermissionsTabContent(
                        config = config,
                        baseCurrency = baseCurrency,
                        isTr = isTr,
                        onApplyPreset = onApplyPreset,
                        onSetPolicy = onSetCapabilityPolicy,
                        onSetAutoAcceptCapCents = onSetAutoAcceptCapCents,
                        onSetProtectHiddenAccounts = onSetProtectHiddenAccounts,
                        onSetPauseWhenAppLocked = onSetPauseWhenAppLocked
                    )
                    1 -> McpReviewQueueTabContent(
                        actions = pendingActions,
                        isTr = isTr,
                        onApprove = onApproveAction,
                        onReject = onRejectAction,
                        onApproveAll = onApproveAllActions,
                        onRejectAll = onRejectAllActions,
                        onClearResolved = onClearResolvedActions
                    )
                    2 -> McpConnectTabContent(
                        config = config,
                        runtime = runtime,
                        notificationsGranted = notificationsGranted,
                        batteryUnrestricted = batteryUnrestricted,
                        isTr = isTr,
                        onSetBindMode = onSetBindMode,
                        onSetPort = onSetPort,
                        onSetKeepAwakeWithWakeLock = onSetKeepAwakeWithWakeLock,
                        onRequestNotificationPermission = ::requestNotificationPermissionOrOpenSettings,
                        onOpenBatterySettings = ::openBatteryOptimizationSettings,
                        onRotateToken = {
                            onRotateToken()
                            Toast.makeText(
                                context,
                                if (isTr) "Yeni token üretildi ve eski oturumlar sonlandırıldı"
                                else "Token rotated & previous sessions invalidated",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        onCopyText = ::copyToClipboard
                    )
                    else -> McpAuditLogTabContent(
                        entries = auditLog,
                        isTr = isTr,
                        onClearLog = onClearAuditLog
                    )
                }
            }

            item(key = "mcp_bottom_spacer") {
                Spacer(modifier = Modifier.height(28.dp))
            }
        }
    }
}

@Composable
private fun McpServerHeroCard(
    config: McpServerConfig,
    runtime: McpServerRuntimeState,
    pendingCount: Int,
    notificationsGranted: Boolean,
    batteryUnrestricted: Boolean,
    isTr: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onCopyEndpoint: () -> Unit,
    onRunSelfTest: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenBatterySettings: () -> Unit
) {
    val running = runtime.isRunning
    val endpointUrl = runtime.primaryEndpointUrl(config.bindMode)
    val accentBrush = Brush.horizontalGradient(
        colors = if (running) {
            listOf(
                ForestGreenPrimary.copy(alpha = 0.22f),
                MaterialTheme.colorScheme.surfaceContainer
            )
        } else {
            listOf(
                MaterialTheme.colorScheme.surfaceContainerHigh,
                MaterialTheme.colorScheme.surfaceContainer
            )
        }
    )

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = 1.2.dp,
            color = if (running) ForestGreenPrimary.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(accentBrush)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (running) IncomeGreen.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Hub,
                                contentDescription = null,
                                tint = if (running) IncomeGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (running) IncomeGreen else MaterialTheme.colorScheme.outline)
                            )
                            Text(
                                text = if (running) {
                                    if (isTr) "Sunucu Aktif" else "Server Running"
                                } else {
                                    if (isTr) "Sunucu Kapalı" else "Server Stopped"
                                },
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }
                        Text(
                            text = if (config.bindMode == McpBindMode.LOOPBACK_ONLY) {
                                if (isTr) "Yalnızca yerel cihaz (127.0.0.1)" else "Localhost only (127.0.0.1)"
                            } else {
                                if (isTr) "Yerel Wi-Fi / LAN açık" else "Local Wi-Fi / LAN enabled"
                            },
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Switch(
                    checked = config.enabled,
                    onCheckedChange = onToggleEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = GnuCashGreen
                    ),
                    modifier = Modifier.testTag("mcp_master_switch")
                )
            }

            // Endpoint pill + live metrics
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.85f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = endpointUrl,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (running) ForestGreenPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onCopyEndpoint,
                        modifier = Modifier
                            .size(34.dp)
                            .testTag("mcp_hero_copy_url")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = if (isTr) "Adresi Kopyala" else "Copy URL",
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            if (!runtime.lastError.isNullOrBlank()) {
                Text(
                    text = runtime.lastError,
                    color = ExpenseRed,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            // Background Keep-Awake & Persistent Notification Status Strip
            if (running) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val notifOk = runtime.foregroundServiceActive && notificationsGranted
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = if (notifOk) IncomeGreen.copy(alpha = 0.14f) else GnuCashOrange.copy(alpha = 0.16f),
                        border = BorderStroke(
                            1.dp,
                            if (notifOk) IncomeGreen.copy(alpha = 0.4f) else GnuCashOrange.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .clickable(enabled = !notificationsGranted) { onRequestNotificationPermission() }
                            .testTag("mcp_hero_fgs_status")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = if (notifOk) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff,
                                contentDescription = null,
                                tint = if (notifOk) IncomeGreen else GnuCashOrange,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = when {
                                    notifOk && runtime.wakeLockHeld ->
                                        if (isTr) "Kalıcı Bildirim · Uyanık" else "Persistent Notice · Awake"
                                    notifOk ->
                                        if (isTr) "Kalıcı Bildirim Aktif" else "Persistent Notice Active"
                                    else ->
                                        if (isTr) "Bildirim İzni Ver" else "Enable Notification"
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (notifOk) IncomeGreen else GnuCashOrange,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = if (batteryUnrestricted) IncomeGreen.copy(alpha = 0.14f) else GnuCashOrange.copy(alpha = 0.16f),
                        border = BorderStroke(
                            1.dp,
                            if (batteryUnrestricted) IncomeGreen.copy(alpha = 0.4f) else GnuCashOrange.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .clickable { onOpenBatterySettings() }
                            .testTag("mcp_hero_battery_status")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.BatteryChargingFull,
                                contentDescription = null,
                                tint = if (batteryUnrestricted) IncomeGreen else GnuCashOrange,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (batteryUnrestricted) {
                                    if (isTr) "Pil: Sınırsız" else "Battery: Unrestricted"
                                } else {
                                    if (isTr) "Pil Kısıtlamasını Kaldır" else "Unrestrict Battery"
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (batteryUnrestricted) IncomeGreen else GnuCashOrange,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Compact live stats strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                McpStatPill(
                    icon = Icons.Default.VerifiedUser,
                    label = if (isTr) "İstek" else "Calls",
                    value = runtime.totalRequestsHandled.toString(),
                    tint = ForestGreenPrimary,
                    modifier = Modifier.weight(1f)
                )
                McpStatPill(
                    icon = Icons.Default.Shield,
                    label = if (isTr) "Onay Bekleyen" else "Pending Review",
                    value = pendingCount.toString(),
                    tint = if (pendingCount > 0) GnuCashOrange else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
            }

            // Quick Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onRunSelfTest,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("mcp_self_test_button")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isTr) "Test Ajanı Çalıştır" else "Test Agent Call",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
                OutlinedButton(
                    onClick = onCopyEndpoint,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.testTag("mcp_copy_endpoint_button")
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("URL", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun McpStatPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
            Column {
                Text(label, fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                Text(value, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = tint)
            }
        }
    }
}

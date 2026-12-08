package com.example.ui.dialogs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.CurrencyInfo
import com.example.model.SupportedCurrencies
import com.example.ui.components.AlvetakBottomSheet
import com.example.ui.components.AlvetakSheetInsetSurface
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.GnuCashDarkDivider
import com.example.ui.theme.GnuCashGreen
import com.example.ui.theme.GnuCashOrange
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.util.CurrencyUtils
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualExchangeRatesSheet(
    ledgerCurrency: String,
    allCurrencies: List<CurrencyInfo>,
    ratesMap: Map<String, Double>,
    onSaveRatesRelativeToLedger: (Map<String, Double>) -> Unit,
    onDeleteCustomCurrency: (String) -> Unit,
    onOpenCreateCurrency: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isTr = strings.language == AppLanguage.TURKISH
    val anchorCode = ledgerCurrency.uppercase()
    val anchorSymbol = SupportedCurrencies.symbolFor(anchorCode).trim()

    val editableCurrencies = remember(allCurrencies, anchorCode) {
        allCurrencies.filterNot { it.code.equals(anchorCode, ignoreCase = true) }
    }

    val rateInputs = remember(editableCurrencies, ratesMap, anchorCode) {
        val map = mutableStateMapOf<String, String>()
        editableCurrencies.forEach { curr ->
            val rel = CurrencyUtils.rateRelativeTo(curr.code, anchorCode, ratesMap)
            val pattern = when {
                rel < 0.01 -> "%.6f"
                rel < 1.0 -> "%.4f"
                else -> "%.2f"
            }
            map[curr.code] = String.format(Locale.US, pattern, rel)
        }
        map
    }
    var confirmingDeleteCode by remember { mutableStateOf<String?>(null) }

    AlvetakBottomSheet(
        onDismissRequest = onDismiss,
        title = if (isTr) "Manuel Döviz Kurları" else "Manual Exchange Rates",
        subtitle = if (isTr) {
            "Defter para birimi ($anchorCode) baz alınır"
        } else {
            "Quoted relative to ledger currency ($anchorCode)"
        },
        titleIcon = Icons.Default.CurrencyExchange,
        titleIconTint = MaterialTheme.colorScheme.primary,
        scrollable = true,
        headerAction = {
            TextButton(
                onClick = onOpenCreateCurrency,
                modifier = Modifier.testTag("rates_sheet_add_currency_btn")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = if (isTr) "Yeni" else "New",
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(strings.cancel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Button(
                    onClick = {
                        val updated = mutableMapOf<String, Double>()
                        rateInputs.forEach { (code, str) ->
                            val parsed = str.replace(',', '.').toDoubleOrNull()
                            if (parsed != null && parsed.isFinite() && parsed > 0.0) {
                                updated[code] = parsed
                            }
                        }
                        onSaveRatesRelativeToLedger(updated)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GnuCashGreen, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1.4f)
                        .testTag("save_manual_rates_button")
                ) {
                    Text(strings.saveRatesButton, fontWeight = FontWeight.Bold)
                }
            }
        }
    ) {
        // Anchor currency banner
        Surface(
            color = AlvetakSheetInsetSurface,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (isTr) "Defter Para Birimi: $anchorCode" else "Ledger Currency: $anchorCode",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = "1.00 $anchorSymbol",
                    color = MaterialTheme.colorScheme.primary,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        editableCurrencies.forEach { curr ->
            val isConfirmingDelete = confirmingDeleteCode == curr.code
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = rateInputs[curr.code] ?: "",
                        onValueChange = { input ->
                            if (input.all { it.isDigit() || it == '.' || it == ',' }) {
                                rateInputs[curr.code] = input
                            }
                        },
                        label = {
                            val badge = if (curr.isCustom) {
                                if (isTr) " · Özel" else " · Custom"
                            } else ""
                            Text("1 ${curr.code} (${curr.symbol.trim()}) = ? $anchorCode$badge")
                        },
                        suffix = {
                            Text(
                                text = anchorSymbol,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("manual_rate_input_${curr.code}")
                    )
                    if (curr.isCustom) {
                        IconButton(
                            onClick = {
                                confirmingDeleteCode = if (isConfirmingDelete) null else curr.code
                            },
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("delete_custom_currency_${curr.code}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = if (isTr) "Para Birimini Sil" else "Delete Currency",
                                tint = ExpenseRed
                            )
                        }
                    }
                }
                if (isConfirmingDelete) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ExpenseRed.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, ExpenseRed.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (isTr) "${curr.code} para birimini silmek istediğinizden emin misiniz?"
                                else "Delete custom currency ${curr.code}?",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { confirmingDeleteCode = null }) {
                                Text(strings.cancel, fontSize = 12.sp)
                            }
                            Button(
                                onClick = {
                                    confirmingDeleteCode = null
                                    onDeleteCustomCurrency(curr.code)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = ExpenseRed, contentColor = Color.White),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.testTag("confirm_delete_currency_${curr.code}")
                            ) {
                                Text(strings.delete, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateCurrencySheet(
    ledgerCurrency: String,
    existingCodes: Set<String>,
    onCreateCurrency: (code: String, symbol: String, name: String, rateToLedger: Double) -> Result<CurrencyInfo>,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isTr = strings.language == AppLanguage.TURKISH
    val anchorCode = ledgerCurrency.uppercase()
    val anchorSymbol = SupportedCurrencies.symbolFor(anchorCode).trim()

    var codeInput by remember { mutableStateOf("") }
    var symbolInput by remember { mutableStateOf("") }
    var nameInput by remember { mutableStateOf("") }
    var rateInput by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val cleanCode = SupportedCurrencies.sanitizeCode(codeInput)
    val parsedRate = rateInput.replace(',', '.').toDoubleOrNull()
    val codeExists = cleanCode.isNotBlank() && existingCodes.any { it.equals(cleanCode, ignoreCase = true) }

    val canSave = cleanCode.length in 2..10 &&
        !codeExists &&
        parsedRate != null &&
        parsedRate.isFinite() &&
        parsedRate > 0.0

    AlvetakBottomSheet(
        onDismissRequest = onDismiss,
        title = if (isTr) "Yeni Para Birimi Oluştur" else "Create Custom Currency",
        subtitle = if (isTr) "GnuCash uyumlu özel kur & sembol" else "GnuCash-compatible custom rate & symbol",
        titleIcon = Icons.Default.Add,
        titleIconTint = MaterialTheme.colorScheme.primary,
        scrollable = true,
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(strings.cancel)
                }
                Button(
                    onClick = {
                        val rate = parsedRate ?: return@Button
                        val result = onCreateCurrency(
                            cleanCode,
                            symbolInput.ifBlank { cleanCode },
                            nameInput.ifBlank { cleanCode },
                            rate
                        )
                        result.onSuccess {
                            onDismiss()
                        }.onFailure { err ->
                            errorMessage = err.localizedMessage ?: "Invalid currency"
                        }
                    },
                    enabled = canSave,
                    colors = ButtonDefaults.buttonColors(containerColor = GnuCashGreen, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1.4f)
                        .testTag("confirm_create_currency_button")
                ) {
                    Text(
                        text = if (isTr) "Oluştur" else "Create Currency",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = codeInput,
                onValueChange = { raw ->
                    codeInput = raw.uppercase(Locale.US).filter { it.isLetterOrDigit() }.take(10)
                    errorMessage = null
                },
                label = { Text(if (isTr) "Kod (örn. JPY, BTC)" else "Code (e.g. JPY, BTC)") },
                isError = codeExists,
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1.3f)
                    .testTag("create_currency_code_input")
            )
            OutlinedTextField(
                value = symbolInput,
                onValueChange = { symbolInput = it.take(6) },
                label = { Text(if (isTr) "Sembol" else "Symbol") },
                placeholder = { Text("¥ / ₿") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(0.9f)
                    .testTag("create_currency_symbol_input")
            )
        }

        if (codeExists) {
            Text(
                text = if (isTr) "$cleanCode zaten kayıtlı." else "$cleanCode already exists.",
                color = ExpenseRed,
                fontSize = 12.sp
            )
        }

        OutlinedTextField(
            value = nameInput,
            onValueChange = { nameInput = it.take(36) },
            label = { Text(if (isTr) "Adı (örn. Japon Yeni, Çeyrek Altın)" else "Name (e.g. Japanese Yen, Bitcoin)") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("create_currency_name_input")
        )

        OutlinedTextField(
            value = rateInput,
            onValueChange = { input ->
                if (input.all { it.isDigit() || it == '.' || it == ',' }) {
                    rateInput = input
                    errorMessage = null
                }
            },
            label = {
                val displayCode = cleanCode.ifBlank { "XXX" }
                Text(
                    if (isTr) "Kur: 1 $displayCode = ? $anchorCode"
                    else "Rate: 1 $displayCode = ? $anchorCode"
                )
            },
            suffix = {
                Text(
                    text = anchorSymbol,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("create_currency_rate_input")
        )

        if (!errorMessage.isNullOrBlank()) {
            Text(text = errorMessage!!, color = ExpenseRed, fontSize = 12.sp)
        }

        Surface(
            color = AlvetakSheetInsetSurface,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(top = 1.dp)
                        .size(16.dp)
                )
                Text(
                    text = if (isTr) {
                        "GnuCash uyumluluğu korunur: Özel para birimiyle girilen tutarlar kaydedilirken hesabın kendi para birimine ($anchorCode) otomatik çevrilir; okurken seçtiğiniz görüntüleme birimine çevrilerek gösterilir."
                    } else {
                        "GnuCash compatibility preserved: Amounts entered in a custom currency automatically convert to each account's native currency ($anchorCode) on save, and convert back on read."
                    },
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

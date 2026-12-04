package com.example.ui.dialogs

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ai.HuggingFaceModelCatalog
import com.example.ai.LocalLlmEngine
import com.example.ai.RecommendedHfModel
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.DeepVaultDark
import com.example.ui.theme.DeepVaultMid
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.ForestGreenPrimary
import com.example.ui.theme.GoldShimmer
import com.example.ui.theme.GoldenCoin
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LiabilityOrange

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HuggingFaceModelsDialog(
    savedHfToken: String = "",
    onSaveHfToken: (String) -> Unit = {},
    onDismiss: () -> Unit,
    onDirectDownload: (downloadUrl: String, fileName: String, hfToken: String?) -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val isTurkish = strings.language == AppLanguage.TURKISH

    var hfTokenInput by remember(savedHfToken) { mutableStateOf(savedHfToken) }
    var showTokenPlain by remember { mutableStateOf(false) }
    var showCustomUrlBox by remember { mutableStateOf(false) }
    var customUrlInput by remember { mutableStateOf("") }

    val hasSavedToken = savedHfToken.isNotBlank()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 720.dp)
                .clip(RoundedCornerShape(28.dp))
                .testTag("hf_models_dialog"),
            color = MaterialTheme.colorScheme.background,
            tonalElevation = 8.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Luxury Emerald Header Strip
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(listOf(DeepVaultDark, DeepVaultMid))
                        )
                        .padding(horizontal = 20.dp, vertical = 18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(GoldShimmer.copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.CloudDownload,
                                        contentDescription = null,
                                        tint = GoldShimmer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Text(
                                    text = strings.hfCatalogTitle,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = strings.hfCatalogSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.78f)
                            )
                        }

                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.12f))
                        ) {
                            Icon(Icons.Default.Close, contentDescription = strings.close, tint = Color.White)
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(horizontal = 16.dp),
                    contentPadding = PaddingValues(vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 1. Hugging Face API Key Vault Card
                    item {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(
                                1.dp,
                                if (hasSavedToken) IncomeGreen.copy(alpha = 0.45f)
                                else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Key,
                                            contentDescription = null,
                                            tint = GoldenCoin,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "Hugging Face API Key",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                        )
                                    }

                                    if (hasSavedToken) {
                                        Surface(
                                            shape = RoundedCornerShape(20.dp),
                                            color = IncomeGreen.copy(alpha = 0.14f)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.CheckCircle,
                                                    contentDescription = null,
                                                    tint = IncomeGreen,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                                Text(
                                                    text = strings.hfTokenSavedBadge,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = IncomeGreen
                                                )
                                            }
                                        }
                                    }
                                }

                                Text(
                                    text = strings.hfTokenInfoBanner,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                OutlinedTextField(
                                    value = hfTokenInput,
                                    onValueChange = { hfTokenInput = it },
                                    label = { Text(strings.hfTokenLabel, fontSize = 12.sp) },
                                    placeholder = { Text(strings.hfTokenHint, fontSize = 12.sp) },
                                    visualTransformation = if (showTokenPlain) VisualTransformation.None else PasswordVisualTransformation(),
                                    trailingIcon = {
                                        IconButton(onClick = { showTokenPlain = !showTokenPlain }) {
                                            Icon(
                                                imageVector = if (showTokenPlain) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("hf_token_input")
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                                ) {
                                    if (hfTokenInput.isNotBlank() || hasSavedToken) {
                                        TextButton(
                                            onClick = {
                                                hfTokenInput = ""
                                                onSaveHfToken("")
                                            },
                                            modifier = Modifier.testTag("hf_token_clear_button")
                                        ) {
                                            Text(strings.hfTokenClearButton, color = ExpenseRed, fontSize = 12.sp)
                                        }
                                    }
                                    FilledTonalButton(
                                        onClick = {
                                            onSaveHfToken(hfTokenInput.trim())
                                            Toast.makeText(context, strings.hfTokenSavedBadge, Toast.LENGTH_SHORT).show()
                                        },
                                        enabled = hfTokenInput.trim() != savedHfToken,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.testTag("hf_token_save_button")
                                    ) {
                                        Text(strings.hfTokenSaveButton, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }

                    // 2. Direct Download Custom URL + API Key Collapsible Card
                    item {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { showCustomUrlBox = !showCustomUrlBox }
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            Icons.Default.Link,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = strings.hfCustomUrlToggle,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                        )
                                    }
                                    Icon(
                                        imageVector = if (showCustomUrlBox) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                AnimatedVisibility(visible = showCustomUrlBox) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = customUrlInput,
                                            onValueChange = { customUrlInput = it },
                                            label = { Text(strings.hfCustomUrlLabel, fontSize = 12.sp) },
                                            placeholder = { Text(strings.hfCustomUrlPlaceholder, fontSize = 11.sp) },
                                            shape = RoundedCornerShape(14.dp),
                                            singleLine = true,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("hf_custom_url_input")
                                        )
                                        Button(
                                            onClick = {
                                                val normalized = LocalLlmEngine.normalizeHuggingFaceUrl(customUrlInput)
                                                val fileName = normalized.substringAfterLast('/')
                                                    .substringBefore('?')
                                                    .ifBlank { "custom_model.litertlm" }
                                                val tokenToUse = hfTokenInput.trim().ifBlank { null }
                                                if (tokenToUse != null) onSaveHfToken(tokenToUse)
                                                onDirectDownload(normalized, fileName, tokenToUse)
                                                onDismiss()
                                            },
                                            enabled = customUrlInput.isNotBlank(),
                                            shape = RoundedCornerShape(14.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = ForestGreenPrimary),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .testTag("hf_custom_url_download_button")
                                        ) {
                                            Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(strings.hfCustomUrlDownloadButton, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 3. Curated Turkish-ready Models List
                    items(HuggingFaceModelCatalog.MODELS, key = { it.id }) { model ->
                        HfModelCard(
                            model = model,
                            isTurkish = isTurkish,
                            onDirectDownload = {
                                val url = model.directDownloadUrl
                                if (url != null) {
                                    val tokenToUse = hfTokenInput.trim().ifBlank { null }
                                    if (tokenToUse != null) onSaveHfToken(tokenToUse)
                                    onDirectDownload(url, model.fileName, tokenToUse)
                                    onDismiss()
                                }
                            },
                            onOpenRepo = {
                                runCatching {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(model.repoUrl))
                                    context.startActivity(intent)
                                }.onFailure {
                                    Toast.makeText(context, model.repoUrl, Toast.LENGTH_LONG).show()
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HfModelCard(
    model: RecommendedHfModel,
    isTurkish: Boolean,
    onDirectDownload: () -> Unit,
    onOpenRepo: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isRecommended = model.id == "qwen25_15b_q8"
    val formatTag = if (model.fileName.endsWith(".litertlm", ignoreCase = true)) ".litertlm" else ".task"

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isRecommended) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
            else MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            width = if (isRecommended) 1.5.dp else 1.dp,
            color = if (isRecommended) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
            else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("hf_model_card_${model.id}")
    ) {
        Column(
            modifier = Modifier.padding(15.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = model.name,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (model.requiresHfLicense) LiabilityOrange.copy(alpha = 0.14f)
                    else MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (model.requiresHfLicense) {
                            Icon(
                                Icons.Default.Lock,
                                contentDescription = null,
                                tint = LiabilityOrange,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                        Text(
                            text = if (isTurkish) model.badgeTr else model.badgeEn,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (model.requiresHfLicense) LiabilityOrange else MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = formatTag,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = model.sizeLabel,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "• ${model.minRamGb} ${strings.hfMinRamSuffix}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "• ${strings.hfTurkishQuality}: ",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    repeat(model.turkishRating) {
                        Icon(
                            Icons.Default.Star,
                            contentDescription = null,
                            tint = GoldenCoin,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }

            Text(
                text = if (isTurkish) model.summaryTr else model.summaryEn,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = model.repoId,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
            )

            if (model.requiresHfLicense) {
                Text(
                    text = strings.hfLicenseHint,
                    style = MaterialTheme.typography.labelSmall,
                    color = LiabilityOrange
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (model.directDownloadUrl != null) {
                    Button(
                        onClick = onDirectDownload,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ForestGreenPrimary),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("hf_download_${model.id}")
                    ) {
                        Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.hfDirectDownload, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onOpenRepo,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("hf_open_${model.id}")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = strings.hfOpenBrowser, modifier = Modifier.size(17.dp))
                    }
                } else {
                    FilledTonalButton(
                        onClick = onOpenRepo,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("hf_open_${model.id}")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.hfOpenBrowser, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

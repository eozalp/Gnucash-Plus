package com.example.ui.dialogs

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ai.HuggingFaceModelCatalog
import com.example.ai.RecommendedHfModel
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.ForestGreenPrimary
import com.example.ui.theme.GoldenCoin
import com.example.ui.theme.LiabilityOrange

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HuggingFaceModelsDialog(
    onDismiss: () -> Unit,
    onDirectDownload: (downloadUrl: String, fileName: String, hfToken: String?) -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val isTurkish = strings.language == AppLanguage.TURKISH
    var hfToken by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 680.dp)
                .clip(RoundedCornerShape(22.dp))
                .testTag("hf_models_dialog"),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.hfCatalogTitle,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onDismiss) {
                        Text(strings.close)
                    }
                }

                Text(
                    text = strings.hfCatalogSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = hfToken,
                    onValueChange = { hfToken = it },
                    label = { Text(strings.hfTokenLabel, fontSize = 12.sp) },
                    placeholder = { Text(strings.hfTokenHint, fontSize = 12.sp) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hf_token_input")
                )

                LazyColumn(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(HuggingFaceModelCatalog.MODELS, key = { it.id }) { model ->
                        HfModelCard(
                            model = model,
                            isTurkish = isTurkish,
                            onDirectDownload = {
                                val url = model.directDownloadUrl
                                if (url != null) {
                                    onDirectDownload(url, model.fileName, hfToken.ifBlank { null })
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

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isRecommended) ForestGreenPrimary.copy(alpha = 0.08f)
            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        ),
        border = BorderStroke(
            width = if (isRecommended) 1.5.dp else 1.dp,
            color = if (isRecommended) ForestGreenPrimary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("hf_model_card_${model.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (model.requiresHfLicense) LiabilityOrange.copy(alpha = 0.16f)
                    else ForestGreenPrimary.copy(alpha = 0.16f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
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
                            color = if (model.requiresHfLicense) LiabilityOrange else ForestGreenPrimary
                        )
                    }
                }
            }

            // Repo ID & Specs Row
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = model.sizeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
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
                            modifier = Modifier.size(12.dp)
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
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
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
                        colors = ButtonDefaults.buttonColors(containerColor = ForestGreenPrimary),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("hf_download_${model.id}")
                    ) {
                        Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.hfDirectDownload, fontSize = 12.sp)
                    }
                }

                if (model.directDownloadUrl != null) {
                    OutlinedButton(
                        onClick = onOpenRepo,
                        modifier = Modifier.testTag("hf_open_${model.id}")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = strings.hfOpenBrowser, modifier = Modifier.size(16.dp))
                    }
                } else {
                    FilledTonalButton(
                        onClick = onOpenRepo,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hf_open_${model.id}")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.hfOpenBrowser, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

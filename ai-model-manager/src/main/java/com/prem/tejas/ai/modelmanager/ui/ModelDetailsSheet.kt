package com.prem.tejas.ai.modelmanager.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.prem.tejas.ai.modelmanager.domain.model.ModelInfo
import com.prem.tejas.ai.modelmanager.domain.model.ModelSource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelDetailsSheet(
    model: ModelInfo,
    onDismiss: () -> Unit,
    onVerify: (() -> Unit)? = null
) {
    val palette = LocalModelManagerPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val meta = model.metadata
    val installed = model.installedRecord

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = meta.displayName,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "${meta.family} · ${meta.parameterSize} · ${meta.quantization} · ${meta.format.displayName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.mutedLavender
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close details")
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = palette.surfaceElevated.copy(alpha = 0.72f),
                border = BorderStroke(
                    1.dp,
                    Brush.linearGradient(listOf(palette.glassBorderCyan.copy(alpha = 0.35f), palette.borderSubtle))
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DetailRow("Runtime", meta.compatibility.requiredRuntime)
                    DetailRow("Architecture", installed?.architecture ?: meta.compatibility.supportedArchitecture)
                    DetailRow("File Size", formatBytesHuman(installed?.fileSizeBytes ?: meta.approximateSizeBytes))
                    DetailRow(
                        "Context Window",
                        "${meta.compatibility.defaultContextLength} default" +
                            (meta.compatibility.maxVerifiedContextLength?.let { " / $it verified" } ?: "") +
                            (meta.compatibility.nativeMaxContextLength?.let { " ($it native)" } ?: "")
                    )
                    DetailRow("Expected Peak RAM", formatBytesHuman(meta.compatibility.expectedPeakRamBytes))
                    DetailRow("Publisher", meta.publisher)
                    DetailRow("License", meta.license.name)
                    meta.license.url?.let { DetailRow("License URL", it, monospace = true) }
                    when (val source = meta.source) {
                        is ModelSource.CatalogDownload -> {
                            DetailRow("Repository", source.repositoryUrl, monospace = true)
                            DetailRow("Download URL", source.downloadUrl, monospace = true)
                        }
                        is ModelSource.ManualImport -> {
                            DetailRow("Import Source", source.sourceDisplayName)
                        }
                    }
                    DetailRow("Status", model.status.label)
                    DetailRow("Compatibility", meta.compatibility.status.label)
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = palette.surfaceElevated.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, palette.borderSubtle)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Integrity & SHA-256",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.accentPrimary
                    )
                    val provenance = installed?.checksumProvenance ?: meta.checksumProvenance
                    val hash = installed?.sha256Hash ?: meta.expectedSha256
                    DetailRow("Provenance", provenance.label)
                    if (hash != null) {
                        Text(
                            text = hash,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = palette.mutedLavender
                        )
                    } else {
                        Text(
                            text = "No publisher SHA-256 provided; SHA-256 is computed locally on import.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.mutedLavender
                        )
                    }
                    if (installed != null) {
                        DetailRow("Managed File", installed.managedRelativePath, monospace = true)
                        DetailRow("GGUF Version", "v${installed.ggufVersion}")
                        DetailRow("Verification", installed.verificationStatus.label)
                    }
                }
            }

            if (meta.compatibility.notes.isNotBlank()) {
                Text(
                    text = meta.compatibility.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.mutedLavender
                )
            }

            if (installed != null && onVerify != null) {
                OutlinedButton(
                    onClick = onVerify,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp),
                    border = BorderStroke(1.dp, palette.accentPrimary.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.accentPrimary)
                ) {
                    Icon(Icons.Rounded.VerifiedUser, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Re-verify SHA-256 & GGUF Integrity")
                }
            }

            HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.4f))
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String, monospace: Boolean = false) {
    val palette = LocalModelManagerPalette.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = palette.mutedLavender
        )
        Text(
            text = value,
            style = if (monospace) {
                MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
            } else {
                MaterialTheme.typography.bodyMedium
            },
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}


package com.prem.tejas.ui.screens.assistant.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.prem.tejas.domain.knowledge.KnowledgeCitation
import com.prem.tejas.domain.knowledge.KnowledgeCitationNavigation
import com.prem.tejas.domain.knowledge.KnowledgeSourceType
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme

/**
 * Compact, minimal-premium row of tappable source citation chips rendered beneath an
 * assistant response after its Markdown content.
 *
 * Renders nothing when [citations] is empty. Long titles ellipsize cleanly without
 * breaking the chat bubble layout.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AssistantCitationRow(
    citations: List<KnowledgeCitation>,
    onCitationClick: (KnowledgeCitation) -> Unit,
    modifier: Modifier = Modifier
) {
    if (citations.isEmpty()) return

    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = TejasSpacing.sm),
        horizontalArrangement = Arrangement.spacedBy(TejasSpacing.xs),
        verticalArrangement = Arrangement.spacedBy(TejasSpacing.xs)
    ) {
        citations.forEach { citation ->
            AssistantCitationChip(
                citation = citation,
                onClick = { onCitationClick(citation) }
            )
        }
    }
}

@Composable
private fun AssistantCitationChip(
    citation: KnowledgeCitation,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors
    val label = KnowledgeCitationNavigation.formatLabel(citation)
    val icon = when (citation.sourceType) {
        KnowledgeSourceType.OCR_PAGE -> Icons.Rounded.PictureAsPdf
        KnowledgeSourceType.NOTE,
        KnowledgeSourceType.DOCUMENT -> Icons.Rounded.Description
    }

    Surface(
        onClick = onClick,
        modifier = modifier.widthIn(max = 280.dp),
        shape = RoundedCornerShape(10.dp),
        color = colors.surfaceElevated,
        border = BorderStroke(0.75.dp, colors.borderSubtle)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.accentPrimary,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}


package com.prem.tejas.ui.screens.home.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.prem.tejas.ui.components.GlassQuickActionTile
import com.prem.tejas.ui.components.TejasSectionHeader
import com.prem.tejas.ui.screens.home.QuickActionItem
import com.prem.tejas.ui.theme.TejasSpacing

@Composable
fun QuickActionsSection(
    actions: List<QuickActionItem>,
    onActionClick: (QuickActionItem) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        TejasSectionHeader(title = "Quick Actions")
        Spacer(modifier = Modifier.height(TejasSpacing.sm))

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val columns = if (maxWidth >= 600.dp) 4 else 2
            val rows = actions.chunked(columns)

            Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.md)) {
                rows.forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(TejasSpacing.md)
                    ) {
                        rowItems.forEach { item ->
                            key(item.id) {
                                GlassQuickActionTile(
                                    label = item.label,
                                    icon = item.icon,
                                    usePurpleAccent = item.usePurpleAccent,
                                    onClick = { onActionClick(item) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        repeat(columns - rowItems.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

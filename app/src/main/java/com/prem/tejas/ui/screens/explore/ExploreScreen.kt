package com.prem.tejas.ui.screens.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.prem.tejas.ui.components.SpatialGlassCard
import com.prem.tejas.ui.components.TejasSectionHeader
import com.prem.tejas.ui.theme.TejasShapeTokens
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme

@Composable
fun ExploreScreen(
    onModuleClick: (ExploreModuleItem) -> Unit = {},
    listState: LazyListState = rememberLazyListState(),
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            horizontal = TejasSpacing.screenHorizontal,
            vertical = TejasSpacing.lg
        ),
        verticalArrangement = Arrangement.spacedBy(TejasSpacing.sectionGap)
    ) {
        item(key = "explore_header") {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Explore",
                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(TejasSpacing.xs))
                Text(
                    text = "Discover TEJAS intelligence modules and personal tools.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.mutedLavender
                )
            }
        }

        items(
            items = ExploreSampleData.categories,
            key = { it.id }
        ) { category ->
            ExploreCategorySection(
                category = category,
                onModuleClick = onModuleClick
            )
        }
    }
}

@Composable
private fun ExploreCategorySection(
    category: ExploreCategory,
    onModuleClick: (ExploreModuleItem) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        TejasSectionHeader(title = category.title)
        Spacer(modifier = Modifier.height(TejasSpacing.sm))

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val columns = if (maxWidth >= 600.dp) 3 else 2
            val rows = category.modules.chunked(columns)

            Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.md)) {
                rows.forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(TejasSpacing.md)
                    ) {
                        rowItems.forEach { module ->
                            key(module.id) {
                                ExploreModuleCard(
                                    module = module,
                                    onClick = { onModuleClick(module) },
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

@Composable
private fun ExploreModuleCard(
    module: ExploreModuleItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors
    val iconTint = if (module.usePurpleAccent) colors.lavender else colors.brandCyan
    val badgeBrush = if (module.usePurpleAccent) {
        Brush.linearGradient(
            listOf(colors.electricPurple.copy(alpha = 0.28f), colors.purpleSurface.copy(alpha = 0.55f))
        )
    } else {
        Brush.linearGradient(
            listOf(colors.brandCyan.copy(alpha = 0.22f), colors.brandBlue.copy(alpha = 0.26f))
        )
    }

    SpatialGlassCard(
        onClick = onClick,
        modifier = modifier.defaultMinSize(minHeight = 104.dp),
        shape = TejasShapeTokens.CardShape
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(TejasShapeTokens.ChipShape)
                .background(badgeBrush),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = module.icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.height(TejasSpacing.md))
        Text(
            text = module.title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(TejasSpacing.xxs))
        Text(
            text = module.subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = colors.mutedLavender,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

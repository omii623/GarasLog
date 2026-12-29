package io.github.omii623.garaslog.ui.transaction

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.omii623.garaslog.ui.components.CategoryBadge
import io.github.omii623.garaslog.ui.components.CategorySymbol
import io.github.omii623.garaslog.ui.theme.CashTheme

/** 3 oszlopos kategória-rács (a látványterv csempéi). */
@Composable
fun CategoryGrid(
    categories: List<CategoryOption>,
    selectedId: Long?,
    accent: Color,
    onSelect: (Long) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        categories.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { cat ->
                    CategoryTile(cat, cat.id == selectedId, accent, { onSelect(cat.id) }, Modifier.weight(1f))
                }
                // Hiányos utolsó sor kitöltése, hogy a csempék egyforma szélesek maradjanak.
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Két, oldalra görgethető sor (kevés kategóriánál egy). A sorrend felülről lefelé, majd jobbra halad. */
@Composable
fun CategoryRows(
    categories: List<CategoryOption>,
    selectedId: Long?,
    accent: Color,
    onSelect: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val columns = categories.chunked(if (categories.size > FULL_COLUMNS) 2 else 1)
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // Ha nem fér ki minden, a következő oszlop széle belóg: ebből látszik, hogy görgethető.
        val shown = if (columns.size > FULL_COLUMNS) FULL_COLUMNS + PEEK else columns.size.coerceAtLeast(1).toFloat()
        val tileWidth = (maxWidth - RowsPadding * 2 - TileGap * (columns.size.coerceIn(1, FULL_COLUMNS + 1) - 1)) / shown
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = RowsPadding),
            horizontalArrangement = Arrangement.spacedBy(TileGap),
        ) {
            columns.forEach { column ->
                Column(verticalArrangement = Arrangement.spacedBy(TileGap)) {
                    column.forEach { cat -> CategoryTile(cat, cat.id == selectedId, accent, { onSelect(cat.id) }, Modifier.width(tileWidth)) }
                }
            }
        }
    }
}

private const val FULL_COLUMNS = 3
private const val PEEK = 0.4f
private val RowsPadding = 16.dp
private val TileGap = 8.dp

@Composable
private fun CategoryTile(category: CategoryOption, selected: Boolean, accent: Color, onClick: () -> Unit, modifier: Modifier) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) accent else MaterialTheme.colorScheme.surfaceContainer,
        contentColor = if (selected) CashTheme.colors.onAccent else MaterialTheme.colorScheme.onSurface,
        border = if (selected) null else BorderStroke(1.dp, Color(category.color).copy(alpha = 0.5f)),
        modifier = modifier.height(72.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 4.dp),
        ) {
            // Kijelölve fehér jel a színes csempén, különben a kategória színes köre.
            if (selected) CategorySymbol(category.icon, CashTheme.colors.onAccent, category.name, size = 28.dp)
            else CategoryBadge(category.icon, Color(category.color), category.name, size = 28.dp)
            Text(
                category.name,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SubcategoryChips(
    items: List<SubcategoryOption>,
    selectedId: Long?,
    accent: Color,
    onSelect: (Long) -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { sub ->
            FilterChip(
                selected = sub.id == selectedId,
                onClick = { onSelect(sub.id) },
                label = { Text(sub.name) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = accent.copy(alpha = 0.18f),
                    selectedLabelColor = accent,
                ),
            )
        }
    }
}

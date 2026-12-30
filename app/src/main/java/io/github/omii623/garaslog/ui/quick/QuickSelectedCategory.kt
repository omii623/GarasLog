package io.github.omii623.garaslog.ui.quick

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.ui.TestTags
import io.github.omii623.garaslog.ui.components.CategorySymbol
import io.github.omii623.garaslog.ui.theme.CashTheme
import io.github.omii623.garaslog.ui.transaction.CategoryOption
import io.github.omii623.garaslog.ui.transaction.SubcategoryOption

private val TileHeight = 72.dp
private val Gap = 8.dp
private val EdgePadding = 16.dp
private val SelectedWidth = 112.dp
private val TileShape = RoundedCornerShape(10.dp)

/** A hosszú összetett szavak („Nyugdíjmegtakarítás”) kötőjellel törnek. */
private val TileTextStyle: TextStyle
    @Composable get() = MaterialTheme.typography.bodyMedium.copy(hyphens = Hyphens.Auto, lineBreak = LineBreak.Paragraph)

/** Ennyi alkategória-oszlop fér ki görgetés nélkül; ha több van, a következő széle belóg. */
private const val FULL_COLUMNS = 2
private const val PEEK = 0.35f

/** A betűmérettel együtt nő: inkább görgetni kelljen, mint hogy a név szó közben törjön. */
private val MinSubcategoryWidth = 96.dp

/**
 * A kategóriák helyén a kiválasztott marad: balra rögzítve a csempéje (rákoppintva visszajön az összes), mellette az
 * alkategóriák oldalra görgethetők. A [rows] a kategóriák sorainak száma, így a magasság a választáskor nem változik.
 */
@Composable
internal fun QuickSelectedCategory(category: CategoryOption, rows: Int, state: QuickEntryUiState, accent: Color, actions: QuickEntryActions) {
    val height = TileHeight * rows + Gap * (rows - 1)
    Row(Modifier.fillMaxWidth().height(height).padding(start = EdgePadding), horizontalArrangement = Arrangement.spacedBy(Gap)) {
        val hasSubcategories = state.subcategories.isNotEmpty()
        SelectedTile(
            category,
            rows,
            accent,
            actions.onClearCategory,
            if (hasSubcategories) Modifier.width(SelectedWidth) else Modifier.weight(1f).padding(end = EdgePadding),
        )
        if (hasSubcategories) Subcategories(state, rows, accent, actions.onSubcategory, Modifier.weight(1f))
    }
}

@Composable
private fun SelectedTile(category: CategoryOption, rows: Int, accent: Color, onClear: () -> Unit, modifier: Modifier) {
    Surface(
        onClick = onClear,
        shape = TileShape,
        color = accent,
        contentColor = CashTheme.colors.onAccent,
        modifier = modifier.testTag(TestTags.QUICK_SELECTED_CATEGORY),
    ) {
        Box(Modifier.fillMaxSize()) {
            Icon(Icons.Filled.Close, stringResource(R.string.quick_change_category), Modifier.align(Alignment.TopEnd).padding(6.dp).size(16.dp))
            Column(Modifier.align(Alignment.Center).padding(horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                CategorySymbol(category.icon, CashTheme.colors.onAccent, category.name, size = 40.dp)
                Text(
                    category.name,
                    style = TileTextStyle,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = rows,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun Subcategories(state: QuickEntryUiState, rows: Int, accent: Color, onSelect: (Long) -> Unit, modifier: Modifier) {
    val columns = state.subcategories.chunked(rows)
    BoxWithConstraints(modifier) {
        val shown = if (columns.size > FULL_COLUMNS) FULL_COLUMNS + PEEK else columns.size.toFloat()
        val gaps = Gap * (columns.size.coerceAtMost(FULL_COLUMNS + 1) - 1)
        val width = max((maxWidth - EdgePadding - gaps) / shown, MinSubcategoryWidth * LocalDensity.current.fontScale)
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(end = EdgePadding),
            horizontalArrangement = Arrangement.spacedBy(Gap),
        ) {
            columns.forEach { column ->
                Column(verticalArrangement = Arrangement.spacedBy(Gap)) {
                    column.forEach { sub ->
                        SubcategoryTile(sub, sub.id == state.selectedSubcategoryId, accent, { onSelect(sub.id) }, Modifier.width(width))
                    }
                }
            }
        }
    }
}

@Composable
private fun SubcategoryTile(item: SubcategoryOption, selected: Boolean, accent: Color, onClick: () -> Unit, modifier: Modifier) {
    Surface(
        onClick = onClick,
        shape = TileShape,
        color = if (selected) accent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainer,
        contentColor = if (selected) accent else MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, if (selected) accent else MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.height(TileHeight).semantics { this.selected = selected },
    ) {
        Box(Modifier.padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
            Text(
                item.name,
                style = TileTextStyle,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

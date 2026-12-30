package io.github.omii623.garaslog.ui.quick

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.data.settings.WidgetButton
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.ui.AppViewModelProvider
import io.github.omii623.garaslog.ui.TestTags
import io.github.omii623.garaslog.ui.settings.Divider
import io.github.omii623.garaslog.ui.settings.DropdownRow
import io.github.omii623.garaslog.ui.settings.LinkRow
import io.github.omii623.garaslog.ui.settings.Section
import io.github.omii623.garaslog.ui.settings.SettingsCard
import io.github.omii623.garaslog.ui.settings.SwitchRow
import io.github.omii623.garaslog.ui.theme.CashTheme
import io.github.omii623.garaslog.ui.transaction.AccountOption
import io.github.omii623.garaslog.widget.DataWidget
import io.github.omii623.garaslog.widget.DataWidgets
import io.github.omii623.garaslog.widget.PlacedWidget
import io.github.omii623.garaslog.widget.QuickWidget
import io.github.omii623.garaslog.widget.QuickWidgets

@Composable
fun QuickSettingsRoute(
    onBack: () -> Unit,
    onFavorites: () -> Unit,
    viewModel: QuickSettingsViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val canPin = remember(context) { AppWidgetManager.getInstance(context)?.isRequestPinAppWidgetSupported == true }
    LifecycleResumeEffect(viewModel) {
        viewModel.onPlacedWidgets(QuickWidgets.placed(context), DataWidgets.placed(context))
        onPauseOrDispose {}
    }
    QuickSettingsScreen(
        state,
        canPinWidget = canPin,
        QuickSettingsActions(
            onBack,
            onAddWidget = { requestWidget(context, it.provider) },
            onConfigureWidget = { context.startActivity(QuickWidgetConfigActivity.intent(context, it)) },
            onAddDataWidget = { requestWidget(context, it.provider) },
            onConfigureDataWidget = { context.startActivity(DataWidgetConfigActivity.intent(context, it)) },
            onFavorites = onFavorites,
            onAccount = viewModel::setAccount,
            onNoMotion = viewModel::setNoMotion,
            onAskPin = viewModel::setAskPin,
        ),
    )
}

/** A kezdőképernyő saját ablaka kéri a megerősítést, a widgetet a felhasználó helyezi el. */
private fun requestWidget(context: Context, provider: Class<out AppWidgetProvider>) {
    AppWidgetManager.getInstance(context)?.requestPinAppWidget(ComponentName(context, provider), null, null)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickSettingsScreen(state: QuickSettingsUiState, canPinWidget: Boolean, actions: QuickSettingsActions) {
    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0),
                title = { Text(stringResource(R.string.quick_title), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = actions.onBack, Modifier.testTag(TestTags.BACK)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        if (state.isLoading) return@Scaffold
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Section(R.string.quick_set_section_widgets) {
                WidgetRow(QuickWidget.EXPENSE, stringResource(R.string.widget_expense_label), canPinWidget, actions.onAddWidget)
                Divider()
                WidgetRow(QuickWidget.EXPENSE_INCOME, stringResource(R.string.widget_expense_income_label), canPinWidget, actions.onAddWidget)
                DataWidget.entries.forEach { widget ->
                    Divider()
                    AddRow(stringResource(widget.label), widget.name, canPinWidget, Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                        actions.onAddDataWidget(widget)
                    }
                }
            }
            Note(stringResource(R.string.quick_set_data_hint))
            if (!canPinWidget) Note(stringResource(R.string.quick_set_add_manual))
            Note(stringResource(R.string.quick_set_shortcut_hint))
            SettingsCard {
                LinkRow(
                    stringResource(R.string.widget_favorites_label), actions.onFavorites, Modifier.testTag(TestTags.QUICK_SETTINGS_FAVORITES),
                    hint = stringResource(R.string.widget_favorites_description),
                )
            }

            if (state.placed.isNotEmpty() || state.placedData.isNotEmpty()) {
                Section(R.string.quick_set_section_placed) {
                    state.placed.forEachIndexed { i, placed ->
                        if (i > 0) Divider()
                        PlacedRow(placed, state.chosen, actions.onConfigureWidget)
                    }
                    state.placedData.forEachIndexed { i, placed ->
                        if (i > 0 || state.placed.isNotEmpty()) Divider()
                        LinkRow(
                            stringResource(placed.widget.label), { actions.onConfigureDataWidget(placed.id) },
                            Modifier.testTag(TestTags.placedWidget(placed.id)),
                        )
                    }
                }
                Note(stringResource(R.string.quick_set_placed_hint))
            }
            if (state.account != null) {
                Section(R.string.quick_set_section_defaults) {
                    DropdownRow(
                        label = stringResource(R.string.widget_config_default),
                        value = state.account.name,
                        options = state.accounts,
                        optionLabel = { accountLabel(it) },
                        onSelect = { actions.onAccount(it.id) },
                        hint = stringResource(R.string.quick_set_account_hint),
                    )
                }
            }
            Section(R.string.set_section_appearance) {
                SwitchRow(
                    stringResource(R.string.quick_set_no_motion), stringResource(R.string.quick_set_no_motion_hint), state.noMotion, actions.onNoMotion,
                    Modifier.testTag(TestTags.QUICK_SETTINGS_NO_MOTION),
                )
            }
            if (state.lockEnabled) {
                Section(R.string.set_section_security) {
                    SwitchRow(
                        stringResource(R.string.quick_set_pin), stringResource(R.string.quick_set_pin_hint), state.askPin, actions.onAskPin,
                        Modifier.testTag(TestTags.QUICK_SETTINGS_PIN),
                    )
                }
            }
        }
    }
}

@Composable
private fun Note(text: String) = Text(
    text,
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(horizontal = 4.dp),
)

/** Egy kitett widget: melyik gombja melyik számlára rögzít. Koppintásra a beállító ablak nyílik. */
@Composable
private fun PlacedRow(placed: PlacedWidget, chosen: Map<WidgetButton, AccountOption>, onConfigure: (Int) -> Unit) {
    val default = stringResource(R.string.widget_config_default)
    Row(
        Modifier.fillMaxWidth().clickable { onConfigure(placed.id) }.padding(16.dp).testTag(TestTags.placedWidget(placed.id)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            placed.widget.types.forEach { type ->
                val label = stringResource(if (type == TransactionType.INCOME) R.string.home_month_income else R.string.home_month_expense)
                val account = chosen[WidgetButton(placed.id, type)]?.name ?: default
                Text(stringResource(R.string.widget_button_account, label, account), style = MaterialTheme.typography.bodyLarge)
            }
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
    }
}

/** A widget kicsinyített képe és a hozzáadás gombja. */
@Composable
private fun WidgetRow(widget: QuickWidget, label: String, canAdd: Boolean, onAdd: (QuickWidget) -> Unit) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Csak minta: a felolvasó a feliratot és a gombot mondja.
        Row(Modifier.clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Sample(stringResource(R.string.home_month_expense), Icons.Filled.Remove, CashTheme.colors.expense, Modifier.weight(1f))
            if (TransactionType.INCOME in widget.types) {
                Sample(stringResource(R.string.home_month_income), Icons.Filled.Add, CashTheme.colors.income, Modifier.weight(1f))
            }
        }
        AddRow(label, widget.name, canAdd) { onAdd(widget) }
    }
}

/** Egy widget neve és a hozzáadás gombja. */
@Composable
private fun AddRow(label: String, key: String, canAdd: Boolean, modifier: Modifier = Modifier, onAdd: () -> Unit) {
    Row(modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        if (canAdd) {
            TextButton(onClick = onAdd, Modifier.testTag(TestTags.quickAddWidget(key))) { Text(stringResource(R.string.quick_set_add)) }
        }
    }
}

@Composable
private fun Sample(label: String, icon: ImageVector, color: Color, modifier: Modifier) {
    Surface(shape = RoundedCornerShape(22.dp), color = color, contentColor = CashTheme.colors.onAccent, modifier = modifier.height(52.dp)) {
        Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null)
            Text(label, Modifier.padding(start = 6.dp), fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

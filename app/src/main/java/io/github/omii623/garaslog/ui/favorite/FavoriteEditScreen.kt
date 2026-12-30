package io.github.omii623.garaslog.ui.favorite

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.ui.AppViewModelProvider
import io.github.omii623.garaslog.ui.TestTags
import io.github.omii623.garaslog.ui.components.ConfirmDialog
import io.github.omii623.garaslog.ui.components.DropdownSelector
import io.github.omii623.garaslog.ui.components.SaveErrorDialog
import io.github.omii623.garaslog.ui.recurring.TypeSelector
import io.github.omii623.garaslog.ui.theme.CashTheme
import io.github.omii623.garaslog.ui.transaction.AccountOption
import io.github.omii623.garaslog.ui.transaction.CategoryGrid
import io.github.omii623.garaslog.ui.transaction.ErrorText
import io.github.omii623.garaslog.ui.transaction.SectionLabel
import io.github.omii623.garaslog.ui.transaction.SubcategoryChips

@Composable
fun FavoriteEditRoute(onDone: () -> Unit, viewModel: FavoriteEditViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.isDone) { if (state.isDone) onDone() }
    if (state.saveFailed) SaveErrorDialog(viewModel::dismissSaveError)
    FavoriteEditScreen(
        state,
        FavoriteEditActions(
            onBack = onDone,
            onName = viewModel::onName,
            onType = viewModel::onType,
            onCategory = viewModel::onCategory,
            onSubcategory = viewModel::onSubcategory,
            onAccount = viewModel::onAccount,
            onAmount = viewModel::onAmount,
            onSave = viewModel::save,
            onDelete = viewModel::delete,
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoriteEditScreen(state: FavoriteEditUiState, actions: FavoriteEditActions) {
    var confirmDelete by remember { mutableStateOf(false) }
    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0),
                title = { Text(stringResource(if (state.isNew) R.string.fav_new else R.string.fav_edit_title), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = actions.onBack, Modifier.testTag(TestTags.BACK)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
            )
        },
        bottomBar = { BottomButtons(state, actions.onSave) { confirmDelete = true } },
    ) { padding ->
        if (state.isLoading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else {
            Form(state, actions, Modifier.padding(padding))
        }
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = stringResource(R.string.fav_delete_title),
            text = stringResource(R.string.fav_delete_text, state.name),
            onConfirm = { confirmDelete = false; actions.onDelete() },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun BottomButtons(state: FavoriteEditUiState, onSave: () -> Unit, onDelete: () -> Unit) {
    Row(
        Modifier.windowInsetsPadding(WindowInsets.ime.exclude(WindowInsets.navigationBars)).padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (!state.isNew) {
            OutlinedButton(
                onClick = onDelete,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).height(56.dp).testTag(TestTags.FAVORITE_DELETE),
            ) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
        }
        Button(
            onClick = onSave,
            enabled = !state.isLoading,
            colors = ButtonDefaults.buttonColors(containerColor = CashTheme.colors.hero, contentColor = Color.White),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.weight(1f).height(56.dp).testTag(TestTags.FAVORITE_SAVE),
        ) { Text(stringResource(R.string.save), fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun Form(state: FavoriteEditUiState, actions: FavoriteEditActions, modifier: Modifier) {
    val accent = if (state.type == TransactionType.INCOME) CashTheme.colors.income else CashTheme.colors.expense
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            value = state.name,
            onValueChange = actions.onName,
            label = { Text(stringResource(R.string.rec_name)) },
            placeholder = { Text(stringResource(R.string.fav_name_hint)) },
            isError = state.nameError,
            supportingText = if (state.nameError) ({ Text(stringResource(R.string.rec_name_error)) }) else null,
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth().testTag(TestTags.FAVORITE_NAME),
        )
        TypeSelector(state.type, actions.onType)
        AmountAndAccount(state, actions)

        SectionLabel(stringResource(R.string.form_category))
        if (state.categoryError) ErrorText(stringResource(R.string.form_category_error))
        CategoryGrid(state.categories, state.selectedCategoryId, accent, actions.onCategory)
        if (state.subcategories.isNotEmpty()) {
            SectionLabel(stringResource(R.string.fav_subcategory))
            SubcategoryChips(state.subcategories, state.selectedSubcategoryId, accent, actions.onSubcategory)
        }
    }
}

/** Számla nélkül nincs pénznem, ezért összeg sem adható meg. */
@Composable
private fun AmountAndAccount(state: FavoriteEditUiState, actions: FavoriteEditActions) {
    if (state.currency == null) return
    val default = stringResource(R.string.widget_config_default)
    val label = { account: AccountOption? -> account?.let { "${it.name} (${it.currencyCode})" } ?: default }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
        OutlinedTextField(
            value = state.amountText,
            onValueChange = actions.onAmount,
            label = { Text(stringResource(R.string.rec_amount)) },
            suffix = { Text(state.currency.symbol) },
            isError = state.amountError,
            supportingText = { Text(stringResource(if (state.amountError) R.string.form_amount_error else R.string.fav_amount_hint)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(1f).testTag(TestTags.FAVORITE_AMOUNT),
        )
        DropdownSelector(
            label = stringResource(R.string.form_account),
            value = label(state.account),
            options = listOf<AccountOption?>(null) + state.accounts,
            optionLabel = { label(it) },
            onSelect = { actions.onAccount(it?.id) },
            modifier = Modifier.weight(1f).padding(top = 8.dp),
        )
    }
}

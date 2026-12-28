package io.github.omii623.garaslog.ui.exchange

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.ui.AppViewModelProvider
import io.github.omii623.garaslog.ui.components.ConfirmDialog
import io.github.omii623.garaslog.ui.components.DateField
import io.github.omii623.garaslog.ui.components.ExchangeIcon
import io.github.omii623.garaslog.ui.components.SaveErrorDialog
import io.github.omii623.garaslog.ui.theme.CashTheme

@Composable
fun ExchangeRoute(
    onDone: () -> Unit,
    viewModel: ExchangeViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.isSaved) { if (state.isSaved) onDone() }
    if (state.saveFailed) SaveErrorDialog(viewModel::dismissSaveError)
    ExchangeScreen(
        state,
        ExchangeActions(
            onBack = onDone,
            onFromAccount = viewModel::onFromAccountSelect,
            onToAccount = viewModel::onToAccountSelect,
            onSwap = viewModel::swapAccounts,
            onFromAmount = viewModel::onFromAmountChange,
            onToAmount = viewModel::onToAmountChange,
            onRate = viewModel::onRateChange,
            onRateReset = viewModel::onRateReset,
            onFetch = viewModel::fetchRates,
            onDate = viewModel::onDateSelect,
            onFee = viewModel::onFeeChange,
            onNote = viewModel::onNoteChange,
            onSave = viewModel::save,
            onDelete = viewModel::delete,
        ),
    )
}

data class ExchangeActions(
    val onBack: () -> Unit = {},
    val onFromAccount: (Long) -> Unit = {},
    val onToAccount: (Long) -> Unit = {},
    val onSwap: () -> Unit = {},
    val onFromAmount: (String) -> Unit = {},
    val onToAmount: (String) -> Unit = {},
    val onRate: (String) -> Unit = {},
    val onRateReset: () -> Unit = {},
    val onFetch: () -> Unit = {},
    val onDate: (java.time.LocalDate) -> Unit = {},
    val onFee: (String) -> Unit = {},
    val onNote: (String) -> Unit = {},
    val onSave: () -> Unit = {},
    val onDelete: () -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExchangeScreen(state: ExchangeUiState, actions: ExchangeActions) {
    val accent = CashTheme.colors.exchange
    var confirmDelete by remember { mutableStateOf(false) }
    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(ExchangeIcon.vector, null, Modifier.size(22.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(if (state.isEditing) R.string.ex_title_edit else R.string.ex_title), fontWeight = FontWeight.Bold)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = actions.onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                },
                actions = {
                    if (state.isEditing) {
                        IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, stringResource(R.string.delete)) }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = accent,
                    titleContentColor = CashTheme.colors.onAccent,
                    navigationIconContentColor = CashTheme.colors.onAccent,
                    actionIconContentColor = CashTheme.colors.onAccent,
                ),
            )
        },
        bottomBar = {
            Button(
                onClick = actions.onSave,
                enabled = !state.isLoading && !state.isSaving && state.accounts.size > 1,
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = CashTheme.colors.onAccent),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.ime.exclude(WindowInsets.navigationBars))
                    .padding(16.dp)
                    .height(56.dp),
            ) { Text(stringResource(R.string.ex_save), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium) }
        },
    ) { padding ->
        if (state.isLoading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.accounts.size < 2) {
                Text(stringResource(R.string.ex_need_account), color = MaterialTheme.colorScheme.error)
            }
            Box {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    AmountCard(
                        label = stringResource(R.string.ex_from),
                        account = state.from,
                        accounts = state.accounts,
                        currency = state.fromCurrency,
                        amountText = state.fromAmountText,
                        amountColor = MaterialTheme.colorScheme.onSurface,
                        error = state.fromAmountError,
                        onAccount = actions.onFromAccount,
                        onAmount = actions.onFromAmount,
                    )
                    AmountCard(
                        label = stringResource(R.string.ex_to),
                        account = state.to,
                        accounts = state.accounts,
                        currency = state.toCurrency,
                        amountText = state.toAmountText,
                        amountColor = accent,
                        error = state.toAmountError,
                        onAccount = actions.onToAccount,
                        onAmount = actions.onToAmount,
                    )
                }
                // ⇅ a két kártya között
                Surface(
                    onClick = actions.onSwap,
                    shape = CircleShape,
                    color = accent,
                    contentColor = CashTheme.colors.onAccent,
                    modifier = Modifier.align(Alignment.Center).size(44.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) { Icon(Icons.Filled.SwapVert, stringResource(R.string.ex_swap)) }
                }
            }
            if (state.sameAccountError) {
                Text(stringResource(R.string.ex_same_account), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            val rate = state.rate
            if (rate == null) {
                Text(stringResource(R.string.ex_same_currency), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            } else {
                RateCard(state, rate, actions)
            }

            DateField(state.date, actions.onDate, Modifier.fillMaxWidth())

            OutlinedTextField(
                value = state.feeText,
                onValueChange = actions.onFee,
                label = { Text(stringResource(R.string.ex_fee)) },
                suffix = { Text(state.fromCurrency?.symbol ?: "") },
                supportingText = {
                    Text(stringResource(if (state.feeError) R.string.ex_fee_error else R.string.ex_fee_hint))
                },
                isError = state.feeError,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
            state.totalDebitText?.let {
                Text(
                    stringResource(R.string.ex_total_debit, it),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
            OutlinedTextField(
                value = state.note,
                onValueChange = actions.onNote,
                label = { Text(stringResource(R.string.form_note)) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = stringResource(R.string.tx_delete_title),
            text = stringResource(R.string.tx_delete_text),
            onConfirm = { confirmDelete = false; actions.onDelete() },
            onDismiss = { confirmDelete = false },
        )
    }
}

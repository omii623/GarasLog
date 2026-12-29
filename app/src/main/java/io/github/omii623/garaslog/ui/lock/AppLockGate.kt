package io.github.omii623.garaslog.ui.lock

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.withResumed
import io.github.omii623.garaslog.data.security.LockState
import io.github.omii623.garaslog.ui.AppViewModelProvider

/**
 * A zár rétege a [content] (a `CashApp`) fölött (TERV 2.5). Zárolva csak a [lockScreen] kompozícionálódik, a tartalom
 * nem (így az akadálymentesítési fába sem kerül). A tartalom mentett állapota (a navigáció back stackje, egy félig
 * kitöltött űrlap) közben megmarad, ugyanúgy, mint egy forgatásnál, és a feloldás után onnan folytatódik.
 * Hidegindításkor, amíg nem tudjuk, be van-e kapcsolva a zár ([LockState.Checking]), üres háttér látszik.
 */
@Composable
fun AppLockGate(state: LockState, lockScreen: @Composable () -> Unit, content: @Composable () -> Unit) {
    val holder = rememberSaveableStateHolder()
    when (state) {
        LockState.Checking -> Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
        LockState.Locked -> lockScreen()
        LockState.Unlocked -> holder.SaveableStateProvider(CONTENT_KEY) { content() }
    }
}

private const val CONTENT_KEY = "app_content"

/**
 * A zárolóképernyő a ViewModeljével: minden megjelenéskor tiszta lappal indul. Csak az előtérben lévő ablakban: egy
 * átlátszó ablak alatt a főablak zárolóképernyője is él, és két egyszerre kért ujjlenyomat közül az egyik kérés sosem
 * érne véget.
 */
@Composable
fun LockRoute(onBack: () -> Unit, viewModel: LockViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(viewModel, lifecycle) { lifecycle.withResumed { viewModel.onShown() } }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LockScreen(
        state = state,
        actions = LockActions(
            onDigit = viewModel::onDigit,
            onDelete = viewModel::onDelete,
            onBiometric = viewModel::onBiometric,
            onBack = onBack,
            onForgot = viewModel::onForgot,
            onForgotDismiss = viewModel::onForgotDismiss,
            onResetWithDeviceCredential = viewModel::onResetWithDeviceCredential,
            onResetDataNext = viewModel::onResetDataNext,
            onResetAllData = viewModel::onResetAllData,
            onNoticeAcknowledged = viewModel::onNoticeAcknowledged,
        ),
    )
}

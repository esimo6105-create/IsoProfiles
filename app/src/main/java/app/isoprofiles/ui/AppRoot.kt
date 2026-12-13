package app.isoprofiles.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.isoprofiles.AppViewModel
import app.isoprofiles.R
import app.isoprofiles.browser.SessionState

sealed interface Screen {
    data object Home : Screen
    data class Edit(val id: String?) : Screen
    data object Settings : Screen
}

@Composable
fun AppRoot(vm: AppViewModel) {
    var screen by remember { mutableStateOf<Screen>(Screen.Home) }
    val state by vm.session.collectAsState()

    // أثناء تشغيل جلسة يظهر المتصفح دائمًا
    when (val s = state) {
        is SessionState.Running -> BrowserScreen(s, vm)
        else -> when (val sc = screen) {
            is Screen.Home -> ProfilesScreen(
                vm, state,
                onEdit = { screen = Screen.Edit(it) },
                onSettings = { screen = Screen.Settings },
            )
            is Screen.Edit -> ProfileEditScreen(vm, sc.id) { screen = Screen.Home }
            is Screen.Settings -> SettingsScreen(vm) { screen = Screen.Home }
        }
    }
}

@Composable
fun LockScreen(onUnlock: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Button(onClick = onUnlock) { Text(stringResource(R.string.unlock)) }
    }
}

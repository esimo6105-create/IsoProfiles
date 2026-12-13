package app.isoprofiles.ui

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import app.isoprofiles.AppViewModel
import app.isoprofiles.R
import app.isoprofiles.data.AuditEntity
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: AppViewModel, onClose: () -> Unit) {
    val s = vm.settings
    val ctx = LocalContext.current
    var echo by remember { mutableStateOf(s.echoEndpoint) }
    var lock by remember { mutableStateOf(s.appLock) }
    var shots by remember { mutableStateOf(s.blockScreenshots) }
    var lang by remember { mutableStateOf(s.language) }
    var audit by remember { mutableStateOf<List<AuditEntity>>(emptyList()) }

    LaunchedEffect(Unit) { audit = vm.auditTail() }
    BackHandler(onBack = onClose)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings)) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
    ) { pad ->
        Column(
            Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = echo, onValueChange = { echo = it; s.echoEndpoint = it },
                label = { Text(stringResource(R.string.echo_endpoint)) },
                supportingText = { Text(stringResource(R.string.echo_hint)) },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            SwitchRow(stringResource(R.string.app_lock), lock) { lock = it; s.appLock = it }
            SwitchRow(stringResource(R.string.block_screenshots), shots) { on ->
                shots = on
                s.blockScreenshots = on
                (ctx as? Activity)?.window?.let { w ->
                    if (on) w.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
                    else w.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }
            ChoiceRow(
                stringResource(R.string.language),
                listOf(
                    "system" to stringResource(R.string.lang_system),
                    "ar" to stringResource(R.string.lang_ar),
                    "en" to stringResource(R.string.lang_en),
                ),
                lang,
            ) { tag ->
                lang = tag
                s.language = tag
                AppCompatDelegate.setApplicationLocales(
                    if (tag == "system") LocaleListCompat.getEmptyLocaleList()
                    else LocaleListCompat.forLanguageTags(tag)
                )
            }

            Text(stringResource(R.string.audit_title), style = MaterialTheme.typography.titleSmall)
            val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }
            audit.forEach {
                Text(
                    fmt.format(Date(it.ts)) + "  " + it.action + (it.code?.let { c -> "  [$c]" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

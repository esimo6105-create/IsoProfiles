package app.isoprofiles.ui

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.isoprofiles.AppViewModel
import app.isoprofiles.R
import app.isoprofiles.browser.SessionState
import app.isoprofiles.fingerprint.Severity

private const val DIAG_URL = "https://appassets.androidplatform.net/assets/diag.html"

private fun normalizeUrl(s: String): String {
    val t = s.trim()
    return if (t.startsWith("https://")) t else "https://" + t.removePrefix("http://")
}

@Composable
fun BrowserScreen(s: SessionState.Running, vm: AppViewModel) {
    val url by s.session.url.collectAsState()
    var input by remember { mutableStateOf("") }
    var showInfo by remember { mutableStateOf(false) }

    LaunchedEffect(url) { if (url.isNotEmpty()) input = url }
    LaunchedEffect(s.session) {
        if (s.profile.homeUrl.isNotBlank()) s.session.load(s.profile.homeUrl.trim())
    }
    BackHandler { if (!s.session.goBack()) vm.stop() }

    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.stop() }) {
                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.close))
            }
            OutlinedTextField(
                value = input, onValueChange = { input = it },
                modifier = Modifier.weight(1f), singleLine = true,
                placeholder = { Text(stringResource(R.string.address)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = {
                    if (input.isNotBlank()) s.session.load(normalizeUrl(input))
                }),
            )
            IconButton(onClick = { s.session.reload() }) {
                Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.reload))
            }
            IconButton(onClick = { showInfo = true }) {
                Icon(Icons.Default.Info, contentDescription = stringResource(R.string.info))
            }
        }
        AndroidView(
            factory = { ctx ->
                FrameLayout(ctx).apply {
                    (s.session.view.parent as? ViewGroup)?.removeView(s.session.view)
                    addView(
                        s.session.view,
                        FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
                    )
                }
            },
            onRelease = { it.removeAllViews() },
            modifier = Modifier.weight(1f).fillMaxWidth(),
        )
    }

    if (showInfo) {
        AlertDialog(
            onDismissRequest = { showInfo = false },
            title = { Text(s.profile.name) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.fp_title), style = MaterialTheme.typography.titleSmall)
                    Text("User-Agent: " + s.fp.userAgent, style = MaterialTheme.typography.bodySmall)
                    Text("Languages: " + s.fp.languages.joinToString(", "), style = MaterialTheme.typography.bodySmall)
                    Text("Timezone: " + s.fp.timezoneId, style = MaterialTheme.typography.bodySmall)
                    Text("Country: " + s.fp.geoCountry, style = MaterialTheme.typography.bodySmall)
                    Text(stringResource(R.string.issues_title), style = MaterialTheme.typography.titleSmall)
                    if (s.issues.isEmpty()) {
                        Text(stringResource(R.string.no_issues), style = MaterialTheme.typography.bodySmall)
                    }
                    s.issues.filter { it.severity == Severity.WARN }.forEach {
                        Text("• " + codeText(it.code), style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = { showInfo = false; s.session.load(DIAG_URL) }) {
                        Text(stringResource(R.string.diag_open))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showInfo = false }) { Text(stringResource(R.string.ok)) } },
        )
    }
}

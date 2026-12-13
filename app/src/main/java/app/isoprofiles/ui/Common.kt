package app.isoprofiles.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.isoprofiles.R
import app.isoprofiles.env.IsolationState

@Composable
fun <T> ChoiceRow(label: String, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (v, t) ->
                FilterChip(selected = v == selected, onClick = { onSelect(v) }, label = { Text(t) })
            }
        }
    }
}

@Composable
fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun IsolationBanner(state: IsolationState) {
    val res = when (state) {
        IsolationState.MANAGED_PROFILE -> R.string.isolation_ok
        IsolationState.MAIN_PROFILE -> R.string.isolation_main
        IsolationState.UNKNOWN -> R.string.isolation_unknown
    }
    Text(
        stringResource(res),
        Modifier.fillMaxWidth().padding(12.dp),
        style = MaterialTheme.typography.bodySmall,
    )
}

/** يحوّل رمزًا ثابتًا (فشل/تحذير/تحقق) إلى نص مترجم. الرمز المجهول يُعرض كما هو. */
@Composable
fun codeText(code: String): String = when (code) {
    "NO_PROFILE" -> stringResource(R.string.code_no_profile)
    "NO_WEBVIEW" -> stringResource(R.string.code_no_webview)
    "NO_PROXY" -> stringResource(R.string.code_no_proxy)
    "SOCKS_AUTH_UNSUPPORTED" -> stringResource(R.string.code_socks_auth)
    "PROXY_TEST_FAILED" -> stringResource(R.string.code_proxy_test)
    "PROXY_APPLY_FAILED" -> stringResource(R.string.code_proxy_apply)
    "NO_GEO" -> stringResource(R.string.code_no_geo)
    "FP_INCONSISTENT" -> stringResource(R.string.code_fp_inconsistent)
    "WEBVIEW_TOO_OLD" -> stringResource(R.string.code_webview_old)
    "INTERNAL" -> stringResource(R.string.code_internal)
    "GEO_UNVERIFIED" -> stringResource(R.string.issue_geo_unverified)
    "TZ_PARTIAL" -> stringResource(R.string.issue_tz_partial)
    "LANG_HEADER" -> stringResource(R.string.issue_lang_header)
    "LANG_GEO_MISMATCH" -> stringResource(R.string.issue_lang_geo)
    "IP_REUSED" -> stringResource(R.string.issue_ip_reused)
    "NAME" -> stringResource(R.string.val_name)
    "PROXY_REQUIRED" -> stringResource(R.string.val_proxy_required)
    "PROXY_HOST" -> stringResource(R.string.val_proxy_host)
    "PROXY_PORT" -> stringResource(R.string.val_proxy_port)
    "LANG_FORMAT" -> stringResource(R.string.val_lang)
    "COUNTRY_FORMAT" -> stringResource(R.string.val_country)
    "TZ_FORMAT" -> stringResource(R.string.val_tz)
    "HOME_URL" -> stringResource(R.string.val_home)
    else -> code
}

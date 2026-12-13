package app.isoprofiles.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.isoprofiles.AppViewModel
import app.isoprofiles.R
import app.isoprofiles.model.NetworkMode
import app.isoprofiles.model.Profile
import app.isoprofiles.model.ProxyConfig
import app.isoprofiles.model.ProxyType
import app.isoprofiles.model.RotationPolicy
import app.isoprofiles.model.SessionMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileEditScreen(vm: AppViewModel, id: String?, onClose: () -> Unit) {
    var p by remember { mutableStateOf<Profile?>(null) }
    var ptype by remember { mutableStateOf(ProxyType.HTTP) }
    var host by remember { mutableStateOf("") }
    var port by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var errors by remember { mutableStateOf<List<String>>(emptyList()) }
    var testMsg by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(id) {
        val loaded = vm.load(id)
        p = loaded
        loaded.proxy?.let { px ->
            ptype = px.type; host = px.host; port = px.port.toString()
            user = px.username.orEmpty(); pass = px.password.orEmpty()
        }
    }
    BackHandler(onBack = onClose)

    val cur = p ?: return

    fun assemble(): Profile = cur.copy(
        proxy = if (cur.networkMode == NetworkMode.APP_PROXY)
            ProxyConfig(ptype, host.trim(), port.trim().toIntOrNull() ?: -1,
                user.ifBlank { null }, pass.ifEmpty { null })
        else null,
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (id == null) R.string.profile_new else R.string.profile_edit)) },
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
                value = cur.name, onValueChange = { p = cur.copy(name = it) },
                label = { Text(stringResource(R.string.name)) },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = cur.notes, onValueChange = { p = cur.copy(notes = it) },
                label = { Text(stringResource(R.string.notes)) }, modifier = Modifier.fillMaxWidth(),
            )

            ChoiceRow(
                stringResource(R.string.session_mode),
                listOf(
                    SessionMode.EPHEMERAL to stringResource(R.string.mode_ephemeral),
                    SessionMode.PERSISTENT to stringResource(R.string.mode_persistent),
                ),
                cur.sessionMode,
            ) { p = cur.copy(sessionMode = it) }

            ChoiceRow(
                stringResource(R.string.rotation),
                listOf(
                    RotationPolicy.PER_SESSION to stringResource(R.string.rot_per_session),
                    RotationPolicy.FIXED to stringResource(R.string.rot_fixed),
                ),
                cur.rotationPolicy,
            ) { p = cur.copy(rotationPolicy = it) }

            ChoiceRow(
                stringResource(R.string.network),
                listOf(
                    NetworkMode.APP_PROXY to stringResource(R.string.net_app_proxy),
                    NetworkMode.SYSTEM_VPN to stringResource(R.string.net_system_vpn),
                ),
                cur.networkMode,
            ) { p = cur.copy(networkMode = it) }

            if (cur.networkMode == NetworkMode.APP_PROXY) {
                ChoiceRow(
                    stringResource(R.string.proxy_type),
                    listOf(ProxyType.HTTP to "HTTP", ProxyType.SOCKS5 to "SOCKS5"),
                    ptype,
                ) { ptype = it }
                OutlinedTextField(
                    value = host, onValueChange = { host = it }, singleLine = true,
                    label = { Text(stringResource(R.string.proxy_host)) }, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = port, onValueChange = { port = it.filter { c -> c.isDigit() }.take(5) },
                    singleLine = true, label = { Text(stringResource(R.string.proxy_port)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = user, onValueChange = { user = it }, singleLine = true,
                    label = { Text(stringResource(R.string.proxy_user)) }, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = pass, onValueChange = { pass = it }, singleLine = true,
                    label = { Text(stringResource(R.string.proxy_pass)) },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        testMsg = null
                        vm.testProxy(assemble()) { ok ->
                            testMsg = if (ok) R.string.test_ok else R.string.test_fail
                        }
                    }) { Text(stringResource(R.string.test_proxy)) }
                    testMsg?.let { Text(stringResource(it), Modifier.padding(top = 10.dp)) }
                }
            }

            Text(stringResource(R.string.geo_title), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(R.string.geo_hint), style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(
                value = cur.manualCountry, onValueChange = { p = cur.copy(manualCountry = it.take(2)) },
                singleLine = true, label = { Text(stringResource(R.string.manual_country)) },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = cur.manualTimezone, onValueChange = { p = cur.copy(manualTimezone = it) },
                singleLine = true, label = { Text(stringResource(R.string.manual_timezone)) },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = cur.languagesOverride, onValueChange = { p = cur.copy(languagesOverride = it) },
                singleLine = true, label = { Text(stringResource(R.string.languages_override)) },
                supportingText = { Text(stringResource(R.string.languages_hint)) },
                modifier = Modifier.fillMaxWidth(),
            )
            SwitchRow(stringResource(R.string.block_webrtc), cur.blockWebRtc) { p = cur.copy(blockWebRtc = it) }
            OutlinedTextField(
                value = cur.homeUrl, onValueChange = { p = cur.copy(homeUrl = it) },
                singleLine = true, label = { Text(stringResource(R.string.home_url)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth(),
            )
            Text(stringResource(R.string.hardware_note), style = MaterialTheme.typography.bodySmall)

            errors.forEach {
                Text(codeText(it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    vm.save(assemble()) { errs -> if (errs.isEmpty()) onClose() else errors = errs }
                }) { Text(stringResource(R.string.save)) }
                OutlinedButton(onClick = onClose) { Text(stringResource(R.string.cancel)) }
            }
        }
    }
}

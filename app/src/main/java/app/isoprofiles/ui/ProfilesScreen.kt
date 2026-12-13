package app.isoprofiles.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.isoprofiles.AppViewModel
import app.isoprofiles.R
import app.isoprofiles.browser.SessionState
import app.isoprofiles.model.Profile

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfilesScreen(
    vm: AppViewModel,
    state: SessionState,
    onEdit: (String?) -> Unit,
    onSettings: () -> Unit,
) {
    val list by vm.profiles.collectAsState()
    var deleteId by remember { mutableStateOf<String?>(null) }
    val starting = state is SessionState.Starting

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    IconButton(onClick = onSettings) {
                        Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.settings))
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { onEdit(null) }) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.add))
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            IsolationBanner(vm.isolation)
            if (starting) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (state is SessionState.Failed) FailureCard(state.code, onDismiss = vm::dismissError)
            if (list.isEmpty()) Text(stringResource(R.string.empty_list), Modifier.padding(24.dp))
            LazyColumn {
                items(list, key = { it.id }) { p ->
                    ProfileRow(
                        p, enabled = !starting,
                        onStart = { vm.start(p.id) },
                        onEdit = { onEdit(p.id) },
                        onDuplicate = { vm.duplicate(p.id) },
                        onDelete = { deleteId = p.id },
                    )
                }
            }
        }
    }

    deleteId?.let { id ->
        AlertDialog(
            onDismissRequest = { deleteId = null },
            title = { Text(stringResource(R.string.delete)) },
            text = { Text(stringResource(R.string.delete_confirm)) },
            confirmButton = {
                TextButton(onClick = { vm.delete(id); deleteId = null }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deleteId = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun FailureCard(code: String, onDismiss: () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(12.dp)) {
        Row(
            Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.failure_title), style = MaterialTheme.typography.titleSmall)
                Text(codeText(code), style = MaterialTheme.typography.bodyMedium)
            }
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.ok)) }
        }
    }
}

@Composable
private fun ProfileRow(
    p: Profile,
    enabled: Boolean,
    onStart: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val net = p.proxy?.let { it.type.name + " " + it.host + ":" + it.port }
        ?: stringResource(R.string.net_system_vpn)
    ListItem(
        headlineContent = { Text(p.name) },
        supportingContent = { Text(net, maxLines = 1) },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = onStart, enabled = enabled) { Text(stringResource(R.string.start)) }
                Box {
                    IconButton(onClick = { menu = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = null)
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.edit)) },
                            onClick = { menu = false; onEdit() })
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.duplicate)) },
                            onClick = { menu = false; onDuplicate() })
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.delete)) },
                            onClick = { menu = false; onDelete() })
                    }
                }
            }
        },
    )
}

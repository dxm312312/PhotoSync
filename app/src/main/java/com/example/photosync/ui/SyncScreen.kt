package com.example.photosync.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.photosync.R
import kotlinx.coroutines.launch

@Composable
fun SyncScreen(
    viewModel: SyncViewModel = viewModel(),
) {
    val form by viewModel.form.collectAsStateWithLifecycle()
    val selectedUris by viewModel.selectedUris.collectAsStateWithLifecycle()
    val syncState by viewModel.syncState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var pendingAnchorUri by remember { mutableStateOf<Uri?>(null) }
    var uriWaitingReadPermission by remember { mutableStateOf<Uri?>(null) }
    var pendingSyncAll by remember { mutableStateOf(false) }

    fun mediaReadPermissionArgs(): Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
            )
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }

    fun hasMediaRead(): Boolean =
        mediaReadPermissionArgs().all { perm ->
            ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
        }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted ->
        val u = uriWaitingReadPermission
        uriWaitingReadPermission = null
        val allGranted = granted.values.all { it }
        if (allGranted && pendingSyncAll) {
            pendingSyncAll = false
            viewModel.startSyncAll()
            return@rememberLauncherForActivityResult
        }
        if (allGranted && u != null) {
            scope.launch {
                viewModel.selectSinceCaptureTimeInclusive(u)
                pendingAnchorUri = null
            }
        } else if (u != null) {
            scope.launch {
                snackbarHostState.showSnackbar(
                    context.getString(R.string.snackbar_need_media_permission),
                )
            }
        }
        pendingSyncAll = false
    }

    val pickLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(),
    ) { uris ->
        viewModel.addPickedUris(uris)
    }

    val pickAnchorLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            pendingAnchorUri = uri
        }
    }

    val isRunning = syncState is SyncUiState.Running

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.sync_title),
                style = MaterialTheme.typography.headlineSmall,
            )
            OutlinedTextField(
                value = form.host,
                onValueChange = { v -> viewModel.updateForm { f -> f.copy(host = v) } },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.label_host)) },
                singleLine = true,
                enabled = !isRunning,
            )
            OutlinedTextField(
                value = form.port,
                onValueChange = { raw ->
                    viewModel.updateForm { f ->
                        f.copy(port = raw.filter { ch -> ch.isDigit() })
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.label_port)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                enabled = !isRunning,
            )
            OutlinedTextField(
                value = form.username,
                onValueChange = { v -> viewModel.updateForm { f -> f.copy(username = v) } },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.label_username)) },
                singleLine = true,
                enabled = !isRunning,
            )
            OutlinedTextField(
                value = form.password,
                onValueChange = { v -> viewModel.updateForm { f -> f.copy(password = v) } },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.label_password)) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                enabled = !isRunning,
            )
            OutlinedTextField(
                value = form.remotePath,
                onValueChange = { v -> viewModel.updateForm { f -> f.copy(remotePath = v) } },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.label_remote_path)) },
                singleLine = true,
                enabled = !isRunning,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(stringResource(R.string.label_passive))
                Switch(
                    checked = form.passiveMode,
                    onCheckedChange = { checked ->
                        viewModel.updateForm { f -> f.copy(passiveMode = checked) }
                    },
                    enabled = !isRunning,
                )
            }
            Text(
                text = stringResource(R.string.selection_count, selectedUris.size),
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = {
                        pickLauncher.launch(
                            PickVisualMediaRequest(
                                ActivityResultContracts.PickVisualMedia.ImageAndVideo,
                            ),
                        )
                    },
                    enabled = !isRunning,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.action_pick_media))
                }
                TextButton(
                    onClick = { viewModel.clearSelection() },
                    enabled = !isRunning && selectedUris.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.action_clear_selection))
                }
            }
            Button(
                onClick = {
                    pickAnchorLauncher.launch(
                        PickVisualMediaRequest(
                            ActivityResultContracts.PickVisualMedia.ImageAndVideo,
                        ),
                    )
                },
                enabled = !isRunning,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.action_pick_by_time))
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = {
                        viewModel.saveSettings()
                        scope.launch {
                            snackbarHostState.showSnackbar(context.getString(R.string.snackbar_saved))
                        }
                    },
                    enabled = !isRunning,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.action_save))
                }
                Button(
                    onClick = {
                        viewModel.resetSyncMessage()
                        viewModel.startSync()
                    },
                    enabled = !isRunning,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.action_sync))
                }
            }
            Button(
                onClick = {
                    viewModel.resetSyncMessage()
                    if (hasMediaRead()) {
                        viewModel.startSyncAll()
                    } else {
                        pendingSyncAll = true
                        permissionLauncher.launch(mediaReadPermissionArgs())
                    }
                },
                enabled = !isRunning,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.action_sync_all))
            }
            when (val s = syncState) {
                is SyncUiState.Idle -> { }
                is SyncUiState.Running -> {
                    Spacer(modifier = Modifier.height(8.dp))
                    if (s.total > 0) {
                        val p = s.current.toFloat() / s.total.toFloat()
                        LinearProgressIndicator(
                            progress = { p },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    Text(
                        text = stringResource(
                            R.string.sync_progress_format,
                            s.current,
                            s.total,
                            s.fileLabel,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                is SyncUiState.Finished -> {
                    Text(
                        text = stringResource(
                            R.string.sync_done_format,
                            s.uploaded,
                            s.skipped,
                            s.failed,
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                is SyncUiState.Error -> {
                    Text(
                        text = stringResource(R.string.sync_error_prefix) + s.message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }

    pendingAnchorUri?.let { anchor ->
        AlertDialog(
            onDismissRequest = { pendingAnchorUri = null },
            title = { Text(stringResource(R.string.dialog_sync_scope_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.dialog_sync_scope_body))
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            viewModel.selectOnlyThis(anchor)
                            pendingAnchorUri = null
                        },
                    ) {
                        Text(stringResource(R.string.option_sync_only_this))
                    }
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            if (hasMediaRead()) {
                                scope.launch {
                                    viewModel.selectSinceCaptureTimeInclusive(anchor)
                                    pendingAnchorUri = null
                                }
                            } else {
                                uriWaitingReadPermission = anchor
                                permissionLauncher.launch(mediaReadPermissionArgs())
                            }
                        },
                    ) {
                        Text(stringResource(R.string.option_sync_since_this_time))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pendingAnchorUri = null }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }
}

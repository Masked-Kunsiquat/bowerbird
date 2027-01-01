package com.closet.backup

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.closet.R
import org.koin.compose.viewmodel.koinViewModel
import shared.ui.components.ActionRow
import shared.ui.components.ConfirmDialog
import shared.ui.components.SectionCard
import shared.ui.components.SubPageScaffold
import shared.ui.theme.Spacing

@Composable
fun BackupScreen(
    onNavigateUp: () -> Unit,
    viewModel: BackupViewModel = koinViewModel(),
) {
    val progress by viewModel.progress.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    // Pending restore URI — set when the user picks a file, cleared when the dialog
    // is dismissed (user cancels) or after the service starts (user confirms).
    var pendingRestoreUri by rememberSaveable { mutableStateOf<Uri?>(null) }

    // SAF launcher: export — user picks where to save the .hangr file
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        uri?.let { viewModel.startExport(it) }
    }

    // SAF launcher: restore — user picks a .hangr file; shows confirm dialog before starting
    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) pendingRestoreUri = uri
    }

    // Restore confirm dialog
    pendingRestoreUri?.let { uri ->
        ConfirmDialog(
            stringResource(R.string.backup_confirm_title),
            stringResource(R.string.backup_confirm_message),
            stringResource(R.string.backup_confirm_ok),
            onConfirm = {
                viewModel.startRestore(uri)
                pendingRestoreUri = null
            },
            onDismiss = { pendingRestoreUri = null },
        )
    }

    // Export success → snackbar then reset
    val exportSuccessMessage = stringResource(R.string.backup_success_export)
    LaunchedEffect(progress) {
        val p = progress
        if (p is BackupProgress.Success && p.outputUri != null) {
            snackbarHostState.showSnackbar(exportSuccessMessage)
            viewModel.resetProgress()
        }
        if (p is BackupProgress.Error) {
            snackbarHostState.showSnackbar(p.message)
            viewModel.resetProgress()
        }
    }

    val isIdle = progress is BackupProgress.Idle
    SubPageScaffold(
        stringResource(R.string.backup_title),
        onNavigateUp,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(start = Spacing.screen, end = Spacing.screen, bottom = Spacing.screen),
            verticalArrangement = Arrangement.spacedBy(Spacing.screen),
        ) {
            // Shown while an operation is running
            (progress as? BackupProgress.Running)?.let { running ->
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.tight)) {
                    if (running.total > 0) {
                        LinearProgressIndicator(
                            progress = { running.done.toFloat() / running.total },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    Text(running.step, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            SectionCard(null) {
                ActionRow(
                    stringResource(R.string.backup_export),
                    stringResource(R.string.backup_export_action),
                    { exportLauncher.launch(viewModel.exportFileName()) },
                    summary = stringResource(R.string.backup_export_summary),
                    enabled = isIdle,
                )
                ActionRow(
                    stringResource(R.string.backup_restore),
                    stringResource(R.string.backup_confirm_ok),
                    { restoreLauncher.launch(arrayOf("application/octet-stream", "*/*")) },
                    summary = stringResource(R.string.backup_restore_summary),
                    enabled = isIdle,
                )
            }
        }
    }
}

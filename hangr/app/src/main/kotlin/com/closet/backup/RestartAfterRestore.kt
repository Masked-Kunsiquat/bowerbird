package com.closet.backup

import android.content.Intent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.closet.R

/**
 * Asks for the restart that puts a restored backup in place, and can't be dismissed. It lies over the
 * whole app and not only over [BackupScreen]: whatever is added to the old wardrobe after the restore
 * was committed is lost at the next start, and the user may have left that screen while it ran.
 */
@Composable
fun RestartAfterRestore() {
    val progress by BackupForegroundService.progress.collectAsStateWithLifecycle()
    // A finished export has a file it wrote; a finished restore has none.
    val finished = progress as? BackupProgress.Success ?: return
    if (finished.outputUri != null) return
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = {},
        title = { Text(stringResource(R.string.backup_restart_title)) },
        text = { Text(stringResource(R.string.backup_restart_message)) },
        confirmButton = {
            TextButton(onClick = {
                val intent = context.packageManager
                    .getLaunchIntentForPackage(context.packageName)
                    ?.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK) }
                if (intent != null) context.startActivity(intent)
                android.os.Process.killProcess(android.os.Process.myPid())
            }) {
                Text(stringResource(R.string.backup_restart_ok))
            }
        },
    )
}

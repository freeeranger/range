package dev.freeranger.range.ui.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.freeranger.range.ui.R
import dev.freeranger.range.ui.theme.RangeSpace

/** How the update is going. Hiding it doesn't stop the download. */
@Composable
fun UpdateDialog(appName: String, status: UpdateStatus, onClose: () -> Unit) {
    val failed = status is UpdateStatus.Failed
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.range_updates_dialog_title, appName)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(RangeSpace.s3)) {
                val line = if (failed) stringResource(R.string.range_updates_dialog_failed) else status.text()
                if (line != null) Text(line, style = MaterialTheme.typography.bodyMedium)
                when (status) {
                    is UpdateStatus.Downloading -> LinearProgressIndicator(progress = { status.percent / 100f }, modifier = Modifier.fillMaxWidth())
                    UpdateStatus.Checking, UpdateStatus.Installing -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    else -> Unit
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onClose) {
                Text(stringResource(if (failed) R.string.range_updates_close else R.string.range_updates_hide))
            }
        },
    )
}

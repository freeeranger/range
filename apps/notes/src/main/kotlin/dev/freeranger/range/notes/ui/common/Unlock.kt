package dev.freeranger.range.notes.ui.common

import androidx.activity.compose.LocalActivity
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import dev.freeranger.range.notes.LocalAppContainer
import dev.freeranger.range.notes.R
import dev.freeranger.range.notes.data.NoteLock

/**
 * Asks for the fingerprint or phone PIN and then does something, straight away if notes are already
 * unlocked. When they can't be unlocked a dialog says why; [evenIfLost] goes ahead anyway if that's
 * because they never can be again.
 */
@Composable
fun rememberUnlock(evenIfLost: Boolean = false): (then: () -> Unit) -> Unit {
    val lock = LocalAppContainer.current.lock
    val activity = LocalActivity.current
    val title = stringResource(R.string.unlock_title)
    var problem by remember { mutableStateOf<NoteLock.Result?>(null) }
    problem?.let { result ->
        AlertDialog(
            onDismissRequest = { problem = null },
            text = { Text(stringResource(if (result == NoteLock.Result.Lost) R.string.lock_lost else R.string.lock_needs_screen_lock)) },
            confirmButton = { TextButton(onClick = { problem = null }) { Text(stringResource(R.string.dialog_ok)) } },
        )
    }
    return remember(lock, activity, title) {
        { then ->
            if (activity != null) {
                lock.unlock(activity, title) { result ->
                    when (result) {
                        NoteLock.Result.Unlocked -> then()
                        NoteLock.Result.Cancelled -> Unit
                        NoteLock.Result.Lost -> if (evenIfLost) then() else problem = result
                        NoteLock.Result.NoScreenLock -> problem = result
                    }
                }
            }
        }
    }
}

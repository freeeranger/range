package dev.freeranger.range.tasks.ui.common

import android.content.res.Resources
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.freeranger.range.tasks.LocalAppContainer
import dev.freeranger.range.tasks.R
import dev.freeranger.range.tasks.data.Undoable
import kotlinx.coroutines.launch

/**
 * Offers Undo in [snackbar] for the latest tick, skip or deletion, made here or on a task's page.
 * Undoing one offers the one before it, until the snackbar goes by or the page is left.
 */
@Composable
fun OfferUndo(snackbar: SnackbarHostState) {
    val container = LocalAppContainer.current
    val undo = container.undo
    val resources = LocalContext.current.resources
    val undoable by undo.latest.collectAsStateWithLifecycle(null)
    LaunchedEffect(undoable) {
        val latest = undoable ?: return@LaunchedEffect
        val result = snackbar.showSnackbar(resources.describe(latest), actionLabel = resources.getString(R.string.snackbar_undo), duration = SnackbarDuration.Short)
        if (result == SnackbarResult.ActionPerformed) container.scope.launch { undo.undo(latest) } else undo.clear()
    }
    DisposableEffect(undo) { onDispose { undo.clear() } }
}

/** What the snackbar says about something that can be undone. */
private fun Resources.describe(step: Undoable): String = when (step) {
    is Undoable.Delete -> getString(R.string.snackbar_deleted, step.deleted.task.title)
    is Undoable.Skip -> getString(R.string.snackbar_skipped, step.before.title)
    is Undoable.Tick -> {
        val after = step.after
        if (after.doneCount > step.before.doneCount && after.doneCount < after.steps) {
            getString(R.string.snackbar_progress, after.title, after.doneCount, after.steps)
        } else {
            getString(R.string.snackbar_done, after.title)
        }
    }
}

package dev.freeranger.range.tasks.ui.schedule

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.freeranger.range.tasks.R
import dev.freeranger.range.ui.components.RangeCardMargin
import dev.freeranger.range.ui.components.RangeMainButton
import dev.freeranger.range.ui.theme.RangeSpace
import kotlinx.coroutines.launch

/** Which of a task's properties has its sheet open. */
enum class OpenSheet { Date, Reminder, Repeat }

/** Closes a sheet by sliding it down, then runs what follows from it. */
internal typealias CloseSheet = (then: () -> Unit) -> Unit

/**
 * The frame of a sheet that changes one property of a task: its [title], the [content], and Done
 * kept in reach at the bottom however long the content is. Swiping it away changes nothing.
 * Without [onDone], picking something in it is what closes it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PropertySheet(
    title: String,
    onDismiss: () -> Unit,
    onDone: (() -> Unit)? = null,
    content: @Composable ColumnScope.(close: CloseSheet) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val close: CloseSheet = { then ->
        scope.launch { sheetState.hide() }.invokeOnCompletion {
            then()
            onDismiss()
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Text(
            title,
            modifier = Modifier.padding(horizontal = RangeSpace.gutter + RangeSpace.s1).padding(bottom = RangeSpace.s3).semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
        )
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) { content(close) }
        if (onDone != null) {
            RangeMainButton(
                stringResource(R.string.sheet_done),
                onClick = { close(onDone) },
                modifier = Modifier.padding(horizontal = RangeSpace.s4).padding(top = RangeSpace.s6, bottom = RangeSpace.s4),
            )
        }
    }
}

/** A card in a sheet, a shade lighter than the sheet itself. */
@Composable
internal fun SheetCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier.fillMaxWidth().padding(horizontal = RangeCardMargin + RangeSpace.s1),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        // Said outright: this grey is also dark mode's surfaceVariant, whose text Material dims.
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(content = content)
    }
}

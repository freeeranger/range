package dev.freeranger.range.lift.ui.template

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.FabPosition
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.nestedscroll.nestedScroll
import dev.freeranger.range.lift.ui.common.LiftTextInset
import dev.freeranger.range.lift.ui.common.LiftTitle
import dev.freeranger.range.lift.ui.common.LiftTopBar
import dev.freeranger.range.lift.ui.common.animated
import dev.freeranger.range.lift.ui.common.rememberFoldOnScroll
import dev.freeranger.range.ui.components.RangeFloatingButton
import dev.freeranger.range.ui.components.rangeCardItem
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.freeranger.range.lift.LocalAppContainer
import dev.freeranger.range.lift.R
import dev.freeranger.range.lift.data.WorkoutTemplate
import dev.freeranger.range.lift.ui.common.LiftFormat
import dev.freeranger.range.lift.ui.common.NameSheet
import dev.freeranger.range.lift.ui.common.rememberLiftFormat
import dev.freeranger.range.lift.ui.common.rememberNow
import dev.freeranger.range.ui.icons.RangeIcons
import dev.freeranger.range.ui.theme.RangeSpace
import java.time.Instant
import java.time.LocalDate

/** [creating] opens straight onto naming a new template. */
@Composable
fun TemplatesRoute(creating: Boolean, onBack: () -> Unit, onOpen: (Long) -> Unit, onCreated: (Long) -> Unit) {
    val container = LocalAppContainer.current
    val viewModel = viewModel { TemplatesViewModel(container.repository) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    TemplatesScreen(
        state = state,
        now = rememberNow(),
        onBack = onBack,
        onOpen = onOpen,
        onCreate = { name -> viewModel.create(name, onCreated) },
        initiallyCreating = creating,
    )
}

/** Every template, each showing what's in it and when it was last done. Tap one to see it whole, change it or start it. */
@Composable
fun TemplatesScreen(
    state: TemplatesState,
    now: Instant,
    onBack: () -> Unit,
    onOpen: (Long) -> Unit,
    onCreate: (String) -> Unit,
    initiallyCreating: Boolean = false,
    autoFocus: Boolean = true,
) {
    val format = rememberLiftFormat()
    val today = now.atZone(format.zone).toLocalDate()
    var creating by rememberSaveable { mutableStateOf(initiallyCreating) }
    val fold = rememberFoldOnScroll()
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { LiftTopBar(onBack = onBack) },
        floatingActionButtonPosition = FabPosition.Center,
        floatingActionButton = {
            RangeFloatingButton(RangeIcons.Add, stringResource(R.string.template_new), onClick = { creating = true }, expanded = fold.expanded)
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().nestedScroll(fold.connection),
            contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 104.dp),
        ) {
            item(key = "title") { LiftTitle(stringResource(R.string.home_templates), large = false, modifier = Modifier.padding(bottom = RangeSpace.s4)) }
            if (state.loaded && state.templates.isEmpty()) {
                item(key = "empty") {
                    Text(
                        stringResource(R.string.templates_empty),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = LiftTextInset, vertical = RangeSpace.s4),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            itemsIndexed(state.templates, key = { _, it -> it.template.id }) { index, template ->
                TemplateRow(
                    template,
                    state.lastDone[template.template.id],
                    today,
                    format,
                    onClick = { onOpen(template.template.id) },
                    modifier = animated().rangeCardItem(index, state.templates.size, RangeSpace.s4),
                )
            }
        }
    }

    if (creating) {
        NameSheet(
            placeholder = stringResource(R.string.template_new),
            saveLabel = stringResource(R.string.workout_save),
            onSave = onCreate,
            onDismiss = { creating = false },
            autoFocus = autoFocus,
        )
    }
}

/** A template on a row of the card: its name, what's in it, and how many sets and when it was last done. */
@Composable
private fun TemplateRow(template: WorkoutTemplate, lastDone: Instant?, today: LocalDate, format: LiftFormat, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(onClick = onClick)
            .padding(start = RangeSpace.s4, end = RangeSpace.s3, top = RangeSpace.s3, bottom = RangeSpace.s3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = RangeSpace.s3)) {
            Text(template.template.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (template.exercises.isNotEmpty()) {
                Text(
                    template.exercises.joinToString(", ") { format.name(it.exercise) },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            summary(template, lastDone, today, format).takeIf { it.isNotEmpty() }?.let {
                Text(it, modifier = Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
        Icon(RangeIcons.ChevronRight, contentDescription = null, tint = colors.outline, modifier = Modifier.size(18.dp))
    }
}

/** "9 sets · Last done Yesterday"; empty for a template with nothing in it yet. */
@Composable
internal fun summary(template: WorkoutTemplate, lastDone: Instant?, today: LocalDate, format: LiftFormat): String =
    listOfNotNull(
        format.sets(template.sets).takeIf { template.sets > 0 },
        lastDone?.let { stringResource(R.string.template_last, format.day(it, today)) },
    ).joinToString(" · ")

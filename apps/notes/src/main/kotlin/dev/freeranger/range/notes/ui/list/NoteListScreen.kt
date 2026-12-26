package dev.freeranger.range.notes.ui.list

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridItemScope
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.freeranger.range.notes.LocalAppContainer
import dev.freeranger.range.notes.R
import dev.freeranger.range.notes.data.Note
import dev.freeranger.range.notes.ui.common.rememberUnlock
import dev.freeranger.range.ui.components.RangeCardMargin
import dev.freeranger.range.ui.components.RangeFloatingButton
import dev.freeranger.range.ui.components.RangeSectionHeader
import dev.freeranger.range.ui.icons.RangeIcons
import dev.freeranger.range.ui.theme.RangeMotion
import dev.freeranger.range.ui.theme.RangeSpace

/** [deleting] is a note just deleted from its page, to delete here so the snackbar can offer Undo; [onDeleted] says it's done. */
@Composable
fun NoteListRoute(
    onOpen: (id: Long, isNew: Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDeleted: () -> Unit,
    deleting: Long? = null,
    onDeleted: () -> Unit = {},
) {
    val container = LocalAppContainer.current
    val viewModel = viewModel { NoteListViewModel(container.repository) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val resources = LocalContext.current.resources
    val unlock = rememberUnlock(evenIfLost = true)

    LaunchedEffect(viewModel) {
        viewModel.deleted.collect { ids ->
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(
                resources.getQuantityString(R.plurals.notes_deleted, ids.size, ids.size),
                actionLabel = resources.getString(R.string.action_undo),
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) viewModel.undoDelete(ids)
        }
    }
    LaunchedEffect(deleting) {
        if (deleting == null) return@LaunchedEffect
        viewModel.delete(setOf(deleting))
        onDeleted()
    }

    NoteListScreen(
        state = state,
        snackbar = snackbar,
        onOpen = { onOpen(it, false) },
        onCreate = { viewModel.create { onOpen(it, true) } },
        onOpenSettings = onOpenSettings,
        onOpenDeleted = onOpenDeleted,
        onPin = viewModel::setPinned,
        onDelete = { ids ->
            // A locked note is as safe from being deleted here as on its page.
            if (state.notes.any { it.locked && it.id in ids }) unlock { viewModel.delete(ids) } else viewModel.delete(ids)
        },
    )
}

/**
 * Every note as a card in two columns, pinned ones first, under a large title and a search
 * field. New notes start from the button at the bottom, which folds to its icon while the grid
 * scrolls on. Holding a card picks it out, and tapping others then does too; a bar with what can be
 * done with them takes the button's place. Deleted notes are behind an icon at the top, while there are any.
 */
@Composable
fun NoteListScreen(
    state: NoteListState,
    onOpen: (Long) -> Unit,
    /** Starts a text note; it turns into a checklist from inside. */
    onCreate: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenDeleted: () -> Unit = {},
    onPin: (ids: Set<Long>, pinned: Boolean) -> Unit = { _, _ -> },
    onDelete: (ids: Set<Long>) -> Unit = {},
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    initialQuery: String = "",
    initialSelection: Set<Long> = emptySet(),
) {
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    val styles = rememberNoteCardStyles()
    val colors = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    val shown = remember(state.notes, query) { state.notes.filter { it.matches(query) } }
    // Only notes in sight can be picked out, so nothing a search hides is ever deleted along.
    var selection by rememberNoteSelection(shown, initialSelection)
    BackHandler(enabled = selection.isNotEmpty()) { selection = emptySet() }
    val select = { id: Long ->
        focus.clearFocus()
        selection = if (id in selection) selection - id else selection + id
    }
    val card: @Composable (Note, Modifier) -> Unit = { note, cardModifier ->
        NoteCard(
            note,
            styles,
            onClick = { if (selection.isEmpty()) onOpen(note.id) else select(note.id) },
            modifier = cardModifier,
            onLongClick = { select(note.id) },
            selected = note.id in selection,
            query = query,
        )
    }

    // The + button folds to its icon while the grid scrolls on, and opens again going back up.
    var buttonExpanded by remember { mutableStateOf(true) }
    val scrolling = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -1f) buttonExpanded = false else if (available.y > 1f) buttonExpanded = true
                return Offset.Zero
            }
        }
    }

    // A surface, so text on the page takes the theme's colour.
    Surface(modifier.fillMaxSize(), color = colors.background) {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().height(48.dp).padding(horizontal = RangeSpace.s1),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.weight(1f))
                AnimatedVisibility(
                    state.hasDeleted,
                    enter = fadeIn(RangeMotion.fade()) + scaleIn(RangeMotion.slide(), initialScale = 0.8f),
                    exit = fadeOut(RangeMotion.fade()) + scaleOut(RangeMotion.slide(), targetScale = 0.8f),
                ) {
                    IconButton(onClick = onOpenDeleted) {
                        Icon(RangeIcons.RestoreFromTrash, contentDescription = stringResource(R.string.deleted_title))
                    }
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(RangeIcons.Settings, contentDescription = stringResource(R.string.settings_title))
                }
            }
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(2),
                modifier = Modifier.fillMaxSize().nestedScroll(scrolling),
                contentPadding = PaddingValues(
                    start = RangeCardMargin,
                    end = RangeCardMargin,
                    // Leaves room for the + button over the end of the grid.
                    bottom = 112.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(RangeSpace.s2),
                verticalItemSpacing = RangeSpace.s2,
            ) {
                item(key = "title", span = StaggeredGridItemSpan.FullLine) {
                    Text(
                        stringResource(R.string.app_title),
                        modifier = Modifier
                            .padding(horizontal = RangeSpace.s1 + 2.dp)
                            .padding(bottom = RangeSpace.s4)
                            .semantics { heading() },
                        style = MaterialTheme.typography.headlineLarge,
                    )
                }
                if (state.loaded && state.notes.isEmpty()) {
                    item(key = "empty", span = StaggeredGridItemSpan.FullLine) {
                        Text(
                            stringResource(R.string.notes_empty),
                            modifier = animated().padding(horizontal = RangeSpace.s1 + 2.dp, vertical = RangeSpace.s2),
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
                if (state.notes.isNotEmpty()) {
                    item(key = "search", span = StaggeredGridItemSpan.FullLine) {
                        SearchField(query, onChange = { query = it }, modifier = Modifier.padding(bottom = RangeSpace.s1))
                    }
                }
                if (query.isBlank()) {
                    val (pinned, others) = state.notes.partition { it.pinned }
                    if (pinned.isNotEmpty()) {
                        header("pinned", R.string.notes_pinned)
                        cards(pinned, card)
                        if (others.isNotEmpty()) header("others", R.string.notes_others)
                    }
                    cards(others, card)
                } else {
                    if (shown.isEmpty()) {
                        item(key = "none", span = StaggeredGridItemSpan.FullLine) {
                            Text(
                                stringResource(R.string.notes_none_found, query.trim()),
                                modifier = animated().padding(horizontal = RangeSpace.s1 + 2.dp, vertical = RangeSpace.s4),
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    } else {
                        item(key = "found-gap", span = StaggeredGridItemSpan.FullLine) { Spacer(Modifier.height(RangeSpace.s2)) }
                    }
                    cards(shown, card)
                }
            }
        }
        Column(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = RangeSpace.s4),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SnackbarHost(snackbar)
            AnimatedContent(
                selection.isNotEmpty(),
                transitionSpec = {
                    (slideInVertically(RangeMotion.slide()) { it / 2 } + fadeIn(RangeMotion.fade())) togetherWith
                        (slideOutVertically(RangeMotion.slide()) { it / 2 } + fadeOut(RangeMotion.fade())) using
                        SizeTransform(clip = false)
                },
                contentAlignment = Alignment.BottomCenter,
                label = "newOrSelection",
            ) { selecting ->
                if (selecting) {
                    val picked = shown.filter { it.id in selection }
                    // As it leaves, the bar still says what was picked.
                    var last by remember { mutableStateOf(picked) }
                    if (picked.isNotEmpty()) last = picked
                    val unpin = last.all { it.pinned }
                    SelectionBar(last.size, onClose = { selection = emptySet() }) {
                        SelectionAction(RangeIcons.Keep, stringResource(if (unpin) R.string.note_unpin else R.string.note_pin), on = unpin) {
                            onPin(selection, !unpin)
                            selection = emptySet()
                        }
                        SelectionAction(RangeIcons.Delete, stringResource(R.string.note_delete)) { onDelete(selection) }
                    }
                } else {
                    RangeFloatingButton(RangeIcons.Add, stringResource(R.string.note_new), onClick = onCreate, expanded = buttonExpanded)
                }
            }
        }
    }
    }
}

/** A flat grey field rather than Material's outlined pill, as a design tool's search is. */
@Composable
private fun SearchField(query: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    BasicTextField(
        value = query,
        onValueChange = onChange,
        modifier = modifier.fillMaxWidth(),
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
        cursorBrush = SolidColor(colors.primary),
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        decorationBox = { field ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(MaterialTheme.shapes.large)
                    .background(colors.surfaceContainer)
                    .padding(start = RangeSpace.s3, end = RangeSpace.s1),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(RangeIcons.Search, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
                Box(Modifier.weight(1f).padding(horizontal = RangeSpace.s3)) {
                    if (query.isEmpty()) {
                        Text(stringResource(R.string.notes_search), style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant, maxLines = 1)
                    }
                    field()
                }
                AnimatedVisibility(
                    query.isNotEmpty(),
                    enter = fadeIn(RangeMotion.fade()) + scaleIn(RangeMotion.slide(), initialScale = 0.8f),
                    exit = fadeOut(RangeMotion.fade()) + scaleOut(RangeMotion.slide(), targetScale = 0.8f),
                ) {
                    IconButton(onClick = { onChange("") }, modifier = Modifier.size(44.dp)) {
                        Icon(RangeIcons.Close, contentDescription = stringResource(R.string.notes_clear_search), modifier = Modifier.size(20.dp))
                    }
                }
                if (query.isEmpty()) Spacer(Modifier.size(44.dp))
            }
        },
    )
}

/** How cards come, go and make room: springs, so the grid settles rather than snaps. */
internal fun LazyStaggeredGridItemScope.animated(): Modifier =
    Modifier.animateItem(fadeInSpec = tween(220, delayMillis = 60), placementSpec = RangeMotion.placement, fadeOutSpec = tween(160))

private fun LazyStaggeredGridScope.header(key: String, title: Int) {
    item(key = "header $key", span = StaggeredGridItemSpan.FullLine) {
        // The grid already has the cards' margin and the header brings its own, so it reaches out over the grid's.
        RangeSectionHeader(
            stringResource(title),
            modifier = animated().layout { measurable, constraints ->
                val margin = RangeCardMargin.roundToPx()
                val placeable = measurable.measure(constraints.copy(minWidth = constraints.maxWidth + 2 * margin, maxWidth = constraints.maxWidth + 2 * margin))
                layout(constraints.maxWidth, placeable.height) { placeable.place(-margin, 0) }
            },
        )
    }
}

private fun LazyStaggeredGridScope.cards(notes: List<Note>, card: @Composable (Note, Modifier) -> Unit) {
    items(notes, key = { it.id }) { note -> card(note, animated()) }
}

package dev.freeranger.range.notes.ui.list

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.freeranger.range.notes.LocalAppContainer
import dev.freeranger.range.notes.R
import dev.freeranger.range.notes.data.Note
import dev.freeranger.range.notes.ui.common.Markdown
import dev.freeranger.range.notes.ui.common.rememberMarkdownStyles
import dev.freeranger.range.notes.ui.note.NoteImage
import dev.freeranger.range.ui.components.RangeCardMargin
import dev.freeranger.range.ui.components.RangeFloatingButton
import dev.freeranger.range.ui.components.RangeSectionHeader
import dev.freeranger.range.ui.icons.RangeIcons
import dev.freeranger.range.ui.theme.RangeMotion
import dev.freeranger.range.ui.theme.RangeSpace
import dev.freeranger.range.ui.theme.rangePressScale

/** [deleting] is a note just deleted from its page, to delete here so the snackbar can offer Undo; [onDeleted] says it's done. */
@Composable
fun NoteListRoute(onOpen: (id: Long, isNew: Boolean) -> Unit, onOpenSettings: () -> Unit, deleting: Long? = null, onDeleted: () -> Unit = {}) {
    val container = LocalAppContainer.current
    val viewModel = viewModel { NoteListViewModel(container.repository) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val resources = LocalContext.current.resources

    LaunchedEffect(viewModel) {
        viewModel.deleted.collect { note ->
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(
                resources.getString(R.string.note_deleted),
                actionLabel = resources.getString(R.string.action_undo),
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) viewModel.undoDelete(note)
        }
    }
    LaunchedEffect(deleting) {
        if (deleting == null) return@LaunchedEffect
        viewModel.delete(deleting)
        onDeleted()
    }

    NoteListScreen(
        state = state,
        snackbar = snackbar,
        onOpen = { onOpen(it, false) },
        onCreate = { viewModel.create { onOpen(it, true) } },
        onOpenSettings = onOpenSettings,
    )
}

/**
 * Every note as a card in two columns, pinned ones first, under a large title and a search
 * field. New notes start from the button at the bottom, which folds to its icon while the grid
 * scrolls on.
 */
@Composable
fun NoteListScreen(
    state: NoteListState,
    onOpen: (Long) -> Unit,
    /** Starts a text note; it turns into a checklist from inside. */
    onCreate: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    initialQuery: String = "",
) {
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    // Previews stay calm: a heading is only bold, at the preview's own size.
    val noteStyles = rememberMarkdownStyles()
    val styles = remember(noteStyles) { noteStyles.copy(heading = SpanStyle(fontWeight = FontWeight.SemiBold)) }
    val colors = MaterialTheme.colorScheme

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
                        cards(pinned, styles, onOpen)
                        if (others.isNotEmpty()) header("others", R.string.notes_others)
                    }
                    cards(others, styles, onOpen)
                } else {
                    val found = state.notes.filter { it.matches(query) }
                    if (found.isEmpty()) {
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
                    cards(found, styles, onOpen)
                }
            }
        }
        Column(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = RangeSpace.s4),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SnackbarHost(snackbar)
            RangeFloatingButton(RangeIcons.Add, stringResource(R.string.note_new), onClick = onCreate, expanded = buttonExpanded)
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
private fun LazyStaggeredGridItemScope.animated(): Modifier =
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

private fun LazyStaggeredGridScope.cards(notes: List<Note>, styles: Markdown.Styles, onOpen: (Long) -> Unit) {
    items(notes, key = { it.id }) { note -> NoteCard(note, styles, onClick = { onOpen(note.id) }, modifier = animated()) }
}

/** A note's title and the start of its text or unticked items, on a grey card that gives a little when pressed. */
@Composable
private fun NoteCard(note: Note, styles: Markdown.Styles, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val interactions = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        modifier = modifier.rangePressScale(interactions).fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colors.surfaceContainer,
        interactionSource = interactions,
    ) {
      Column {
        // The first picture across the top, as Keep shows them; a locked note's stays hidden.
        val picture = note.images.firstOrNull()?.takeUnless { note.locked }
        if (picture != null) {
            val width = with(LocalDensity.current) { (LocalConfiguration.current.screenWidthDp.dp / 2).roundToPx() }
            NoteImage(picture, width, Modifier.fillMaxWidth().heightIn(max = 160.dp), contentScale = ContentScale.Crop)
        }
        val titleStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
        val hasText = note.locked || note.title.isNotBlank() || note.body.isNotBlank() || note.items.orEmpty().any { it.text.isNotBlank() }
        if (hasText) Column(Modifier.padding(RangeSpace.s4), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (note.locked) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RangeSpace.s2)) {
                    Text(
                        note.title.trim().ifEmpty { stringResource(R.string.note_locked_untitled) },
                        modifier = Modifier.weight(1f, fill = false),
                        style = titleStyle,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Icon(RangeIcons.Lock, contentDescription = stringResource(R.string.note_locked), modifier = Modifier.size(16.dp), tint = colors.onSurfaceVariant)
                }
                return@Column
            }
            if (note.title.isNotBlank()) {
                Text(note.title.trim(), style = titleStyle, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            val items = note.items
            if (items == null) {
                if (note.body.isNotBlank()) {
                    Text(
                        // Blank lines between paragraphs would only spend the card's few lines.
                        Markdown.preview(note.body.trim().replace(BLANK_LINES, "\n"), styles),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        maxLines = MAX_LINES,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                val open = items.filter { !it.checked && it.text.isNotBlank() }
                val ticked = items.count { it.checked && it.text.isNotBlank() }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    open.take(MAX_ITEMS).forEach { item ->
                        Row(horizontalArrangement = Arrangement.spacedBy(RangeSpace.s2)) {
                            // An empty box in the shape of the app's checkbox, small.
                            Box(
                                Modifier
                                    .padding(top = 3.dp)
                                    .size(14.dp)
                                    .border(1.5.dp, colors.onSurfaceVariant, RoundedCornerShape(4.dp)),
                            )
                            Text(item.text, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (open.size > MAX_ITEMS) Text("…", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                    if (ticked > 0) {
                        Text(
                            pluralStringResource(R.plurals.checklist_more_ticked, ticked, ticked),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
            }
        }
      }
    }
}

/** Unticked items a card shows before cutting the list short, and lines of text: so cards stay even. */
private const val MAX_ITEMS = 6
private const val MAX_LINES = 6

private val BLANK_LINES = Regex("\n\\s*\n+")

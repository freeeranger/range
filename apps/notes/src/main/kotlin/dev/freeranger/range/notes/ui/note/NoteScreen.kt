package dev.freeranger.range.notes.ui.note

import android.content.Intent
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.freeranger.range.notes.LocalAppContainer
import dev.freeranger.range.notes.R
import dev.freeranger.range.notes.data.ChecklistItem
import dev.freeranger.range.notes.data.Note
import dev.freeranger.range.notes.data.NoteLock
import dev.freeranger.range.notes.ui.common.Markdown
import dev.freeranger.range.notes.ui.common.rememberMarkdownStyles
import dev.freeranger.range.notes.ui.common.rememberNoteFormat
import dev.freeranger.range.notes.ui.common.rememberNoteImage
import dev.freeranger.range.ui.components.RangeCardMargin
import dev.freeranger.range.ui.components.RangeCheckbox
import dev.freeranger.range.ui.components.RangeDragHandle
import dev.freeranger.range.ui.components.RangeMainButton
import dev.freeranger.range.ui.icons.RangeIcons
import dev.freeranger.range.ui.theme.RangeMotion
import dev.freeranger.range.ui.theme.RangeSpace
import dev.freeranger.range.ui.theme.rangePressScale
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import java.time.LocalDate

@Composable
fun NoteRoute(id: Long, isNew: Boolean, onBack: () -> Unit, onDelete: () -> Unit, onOpenImage: (String) -> Unit) {
    val container = LocalAppContainer.current
    val context = LocalContext.current
    val activity = LocalActivity.current
    val viewModel = viewModel(key = "note-$id") { NoteViewModel(id, container.repository, container.lock, container.images, container.scope) }
    val pickImages = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PICKED)) { uris ->
        if (uris.isNotEmpty()) viewModel.addImages(context.contentResolver, uris)
    }
    val note = viewModel.note ?: return
    var problem by remember { mutableStateOf<NoteLock.Result?>(null) }
    val unlockTitle = stringResource(R.string.unlock_title)
    val unlock = { then: () -> Unit ->
        if (activity != null) {
            container.lock.unlock(activity, unlockTitle) { result ->
                when (result) {
                    NoteLock.Result.Unlocked -> then()
                    NoteLock.Result.Cancelled -> Unit
                    else -> problem = result
                }
            }
        }
    }

    // An open locked note stays out of screenshots and the recent apps screen.
    val secure = note.locked && !viewModel.hidden
    DisposableEffect(activity, secure) {
        if (secure) activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { if (secure) activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }

    problem?.let { result ->
        AlertDialog(
            onDismissRequest = { problem = null },
            text = { Text(stringResource(if (result == NoteLock.Result.Lost) R.string.lock_lost else R.string.lock_needs_screen_lock)) },
            confirmButton = { TextButton(onClick = { problem = null }) { Text(stringResource(R.string.dialog_ok)) } },
        )
    }

    if (viewModel.hidden) {
        // Asks straight away, and again whenever the note locks while it's open.
        LaunchedEffect(Unit) { unlock {} }
        LockedNoteScreen(note, onBack = onBack, onUnlock = { unlock {} })
        return
    }

    NoteScreen(
        note = note,
        today = LocalDate.now(),
        isNew = isNew,
        actions = NoteActions(
            back = onBack,
            setTitle = viewModel::setTitle,
            setBody = viewModel::setBody,
            setItemText = viewModel::setItemText,
            setChecked = viewModel::setChecked,
            removeItem = viewModel::removeItem,
            addItem = viewModel::addItem,
            togglePinned = viewModel::togglePinned,
            toggleChecklist = viewModel::toggleChecklist,
            share = {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, note.shareText())
                if (note.title.isNotBlank()) send.putExtra(Intent.EXTRA_SUBJECT, note.title.trim())
                context.startActivity(Intent.createChooser(send, null))
            },
            delete = { viewModel.delete(then = onDelete) },
            untickAll = viewModel::untickAll,
            removeTicked = viewModel::removeTicked,
            restoreItems = viewModel::restoreItems,
            reorder = viewModel::reorder,
            addImages = {
                // The picker leaves the app for a moment; that shouldn't lock the note it's adding to.
                if (note.locked) container.lock.keepUnlockedThroughNextLeave()
                pickImages.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            removeImage = viewModel::removeImage,
            restoreImage = viewModel::restoreImage,
            openImage = onOpenImage,
            toggleLocked = {
                when {
                    note.locked -> viewModel.setLocked(false)
                    container.lock.isUnlocked -> viewModel.setLocked(true)
                    else -> unlock { viewModel.setLocked(true) }
                }
            },
        ),
    )
}

/** A locked note while notes are locked: its title, and Unlock at the bottom. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LockedNoteScreen(note: Note, onBack: () -> Unit, onUnlock: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Scaffold(
        modifier = modifier,
        containerColor = colors.background,
        topBar = { NoteTopBar(onBack) },
        bottomBar = {
            RangeMainButton(
                stringResource(R.string.note_unlock),
                onClick = onUnlock,
                icon = RangeIcons.LockOpen,
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(horizontal = RangeCardMargin, vertical = RangeSpace.s4),
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (note.title.isNotBlank()) {
                Text(note.title.trim(), modifier = TEXT_PADDING.padding(top = RangeSpace.s1), style = MaterialTheme.typography.headlineMedium)
            }
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .size(72.dp)
                        .clip(MaterialTheme.shapes.large)
                        .background(colors.surfaceContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(RangeIcons.Lock, contentDescription = stringResource(R.string.note_locked), modifier = Modifier.size(32.dp), tint = colors.onSurfaceVariant)
                }
            }
        }
    }
}

/** Back on the left, the page's own [actions] on the right, on the page's colour. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NoteTopBar(onBack: () -> Unit, actions: @Composable () -> Unit = {}) {
    TopAppBar(
        title = {},
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        navigationIcon = {
            IconButton(onClick = onBack) { Icon(RangeIcons.ArrowBack, contentDescription = stringResource(R.string.action_back)) }
        },
        actions = { actions() },
    )
}

/** Everything the note page can ask for. */
data class NoteActions(
    val back: () -> Unit = {},
    val setTitle: (String) -> Unit = {},
    val setBody: (String) -> Unit = {},
    val setItemText: (id: Long, text: String) -> Unit = { _, _ -> },
    val setChecked: (id: Long, checked: Boolean) -> Unit = { _, _ -> },
    val removeItem: (id: Long) -> Unit = {},
    /** Adds an item with [text] after [afterId] (or at the end of the unticked ones) and returns its id. */
    val addItem: (afterId: Long?, text: String) -> Long? = { _, _ -> null },
    val togglePinned: () -> Unit = {},
    val toggleChecklist: () -> Unit = {},
    val share: () -> Unit = {},
    val delete: () -> Unit = {},
    val toggleLocked: () -> Unit = {},
    val untickAll: () -> Unit = {},
    /** Removes ticked items and returns the list as it was, for Undo. */
    val removeTicked: () -> List<ChecklistItem>? = { null },
    val restoreItems: (List<ChecklistItem>) -> Unit = {},
    /** Puts the unticked items in this order, by id. */
    val reorder: (List<Long>) -> Unit = {},
    val addImages: () -> Unit = {},
    /** Takes a picture off and returns where it was, for Undo. */
    val removeImage: (String) -> Int = { -1 },
    val restoreImage: (name: String, at: Int) -> Unit = { _, _ -> },
    val openImage: (String) -> Unit = {},
)

/** Pictures a note can take at once from the picker. */
private const val MAX_PICKED = 10

/** Where a page's text sits: a little in from the cards' edges, as on Tasks' pages. */
private val TEXT_PADDING = Modifier.fillMaxWidth().padding(horizontal = RangeSpace.s4 + 2.dp)

/**
 * A note, shown with its formatting and ready to tick off, until Edit opens it for writing. New
 * notes start out being written. While writing, text notes have a formatting bar over the keyboard.
 * Checklists are a card of items, with ticked ones in their own card below either way.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteScreen(
    note: Note,
    today: LocalDate,
    actions: NoteActions,
    modifier: Modifier = Modifier,
    isNew: Boolean = false,
    initiallyEditing: Boolean = isNew,
    initiallyShowingMenu: Boolean = false,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
) {
    val format = rememberNoteFormat()
    val styles = rememberMarkdownStyles()
    val scope = rememberCoroutineScope()
    val resources = LocalContext.current.resources
    val colors = MaterialTheme.colorScheme
    val offerUndo = { message: String, undo: () -> Unit ->
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(message, actionLabel = resources.getString(R.string.action_undo), duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) undo()
        }
        Unit
    }
    val removeImage = { name: String ->
        val at = actions.removeImage(name)
        offerUndo(resources.getString(R.string.image_removed)) { actions.restoreImage(name, at) }
    }
    val images = @Composable { editingNow: Boolean ->
        NoteImagesBlock(note.images, editingNow, onOpen = actions.openImage, onRemove = removeImage)
    }
    var editing by rememberSaveable { mutableStateOf(initiallyEditing) }
    var menu by remember { mutableStateOf(initiallyShowingMenu) }
    // Back while writing goes back to reading, unless the note was just started.
    BackHandler(enabled = editing && !isNew) { editing = false }
    // The text with its cursor and selection, which formatting works on. Starts over when a checklist becomes text.
    var body by rememberSaveable(note.isChecklist, stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(note.body)) }
    val setBody = { value: TextFieldValue ->
        body = value
        actions.setBody(value.text)
    }

    Scaffold(
        modifier = modifier,
        containerColor = colors.background,
        topBar = {
            NoteTopBar(actions.back) {
                // Edit turns into Done while writing, as the way back to reading.
                AnimatedContent(editing, transitionSpec = { RangeMotion.swap() }, label = "editDone") { writing ->
                    if (writing) {
                        IconButton(onClick = { editing = false }) {
                            Icon(RangeIcons.Check, contentDescription = stringResource(R.string.note_done))
                        }
                    } else {
                        IconButton(onClick = { editing = true }) { Icon(RangeIcons.Edit, contentDescription = stringResource(R.string.note_edit)) }
                    }
                }
                val pinColor by animateColorAsState(if (note.pinned) colors.primary else colors.onSurfaceVariant, RangeMotion.fade(), label = "pin")
                val pinScale by animateFloatAsState(if (note.pinned) 1f else 0.9f, RangeMotion.slide(), label = "pinScale")
                IconButton(onClick = actions.togglePinned) {
                    Icon(
                        RangeIcons.Keep,
                        contentDescription = stringResource(if (note.pinned) R.string.note_unpin else R.string.note_pin),
                        tint = pinColor,
                        modifier = Modifier.graphicsLayer {
                            scaleX = pinScale
                            scaleY = pinScale
                        },
                    )
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(RangeIcons.MoreHoriz, contentDescription = stringResource(R.string.action_more)) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        MenuItem(RangeIcons.Share, stringResource(R.string.note_share)) {
                            menu = false
                            actions.share()
                        }
                        MenuItem(RangeIcons.AddPhotoAlternate, stringResource(R.string.note_add_image)) {
                            menu = false
                            actions.addImages()
                        }
                        if (note.items.orEmpty().any { it.checked }) {
                            MenuItem(RangeIcons.RemoveDone, stringResource(R.string.checklist_untick_all)) {
                                menu = false
                                actions.untickAll()
                            }
                            MenuItem(RangeIcons.DeleteSweep, stringResource(R.string.checklist_remove_ticked)) {
                                menu = false
                                val count = note.items.orEmpty().count { it.checked }
                                actions.removeTicked()?.let { before ->
                                    offerUndo(resources.getQuantityString(R.plurals.checklist_removed_ticked, count, count)) { actions.restoreItems(before) }
                                }
                            }
                        }
                        MenuItem(
                            if (note.isChecklist) RangeIcons.Description else RangeIcons.CheckBox,
                            stringResource(if (note.isChecklist) R.string.note_hide_checkboxes else R.string.note_show_checkboxes),
                        ) {
                            menu = false
                            actions.toggleChecklist()
                        }
                        MenuItem(
                            if (note.locked) RangeIcons.LockOpen else RangeIcons.Lock,
                            stringResource(if (note.locked) R.string.note_remove_lock else R.string.note_lock),
                        ) {
                            menu = false
                            actions.toggleLocked()
                        }
                        HorizontalDivider(Modifier.padding(vertical = RangeSpace.s1), color = colors.outlineVariant)
                        MenuItem(RangeIcons.Delete, stringResource(R.string.note_delete)) {
                            menu = false
                            actions.delete()
                        }
                    }
                }
            }
        },
        bottomBar = {
            Box(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = RangeCardMargin, vertical = RangeSpace.s2),
                contentAlignment = Alignment.Center,
            ) {
                // While writing text, the formatting bar rises over where the date was.
                AnimatedContent(
                    editing && !note.isChecklist,
                    transitionSpec = {
                        (slideInVertically(RangeMotion.slide()) { it / 2 } + fadeIn(RangeMotion.fade())) togetherWith
                            (slideOutVertically(RangeMotion.slide()) { it / 2 } + fadeOut(RangeMotion.fade())) using
                            SizeTransform(clip = false)
                    },
                    contentAlignment = Alignment.Center,
                    label = "bottomBar",
                ) { formatting ->
                    if (formatting) {
                        FormatBar(
                            onHeading = { setBody(Markdown.togglePrefix(body, Markdown.HEADING)) },
                            onBold = { setBody(Markdown.toggleWrap(body, Markdown.BOLD)) },
                            onItalic = { setBody(Markdown.toggleWrap(body, Markdown.ITALIC)) },
                            onBullets = { setBody(Markdown.togglePrefix(body, Markdown.BULLET)) },
                            onChecklist = actions.toggleChecklist,
                            onImage = actions.addImages,
                        )
                    } else if (!note.isBlank) {
                        // The time rolls on as typing saves.
                        AnimatedContent(
                            format.edited(note.editedAt, today),
                            transitionSpec = { RangeMotion.roll(up = true) using SizeTransform(clip = false) },
                            label = "edited",
                        ) { edited ->
                            Text(
                                edited,
                                modifier = Modifier.fillMaxWidth().padding(vertical = RangeSpace.s2),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    } else {
                        Spacer(Modifier.height(1.dp))
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar, Modifier.imePadding()) },
    ) { padding ->
        val items = note.items
        if (items == null) {
            AnimatedContent(editing, Modifier.padding(padding), transitionSpec = { RangeMotion.swap() }, label = "readWrite") { writing ->
                if (!writing) {
                    SelectionContainer(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        Column(Modifier.padding(bottom = RangeSpace.s6)) {
                            images(false)
                            if (note.title.isNotBlank()) {
                                Text(note.title.trim(), modifier = TEXT_PADDING.padding(top = RangeSpace.s1), style = MaterialTheme.typography.headlineMedium)
                            }
                            Text(
                                Markdown.preview(note.body.trimEnd(), styles, links = true),
                                modifier = TEXT_PADDING.padding(top = RangeSpace.s3),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                    }
                } else {
                    val focus = remember { FocusRequester() }
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        images(true)
                        TitleField(note.title, actions.setTitle, TEXT_PADDING.padding(top = RangeSpace.s1))
                        PlainField(
                            value = body,
                            onValueChange = { setBody(Markdown.continueList(body, it)) },
                            placeholder = stringResource(R.string.note_body),
                            style = MaterialTheme.typography.bodyLarge,
                            visualTransformation = remember(styles) { MarkdownTransformation(styles) },
                            // Tall enough that tapping under a short note still lands in it.
                            modifier = TEXT_PADDING.padding(top = RangeSpace.s3).defaultMinSize(minHeight = 320.dp).focusRequester(focus),
                        )
                    }
                    if (isNew) LaunchedEffect(Unit) { focus.requestFocus() }
                }
            }
        } else {
            Checklist(note, items, editing, actions, padding, focusFirst = isNew, styles = styles, images = { images(editing) })
        }
    }
}

/** The formatting bar over the keyboard while writing text: a small floating card of tools. */
@Composable
private fun FormatBar(
    onHeading: () -> Unit,
    onBold: () -> Unit,
    onItalic: () -> Unit,
    onBullets: () -> Unit,
    onChecklist: () -> Unit,
    onImage: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(Modifier.height(52.dp).padding(horizontal = RangeSpace.s1), verticalAlignment = Alignment.CenterVertically) {
            FormatButton(RangeIcons.FormatH1, R.string.format_heading, onHeading)
            FormatButton(RangeIcons.FormatBold, R.string.format_bold, onBold)
            FormatButton(RangeIcons.FormatItalic, R.string.format_italic, onItalic)
            FormatButton(RangeIcons.FormatListBulleted, R.string.format_bullets, onBullets)
            // A hairline between shaping the text and changing what the note is.
            Box(Modifier.padding(horizontal = RangeSpace.s1).width(1.dp).height(24.dp).background(MaterialTheme.colorScheme.outlineVariant))
            FormatButton(RangeIcons.Checklist, R.string.note_show_checkboxes, onChecklist)
            FormatButton(RangeIcons.AddPhotoAlternate, R.string.note_add_image, onImage)
        }
    }
}

@Composable
private fun RowScope.FormatButton(icon: ImageVector, label: Int, onClick: () -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    IconButton(onClick = onClick, modifier = Modifier.weight(1f).rangePressScale(interactions), interactionSource = interactions) {
        Icon(icon, contentDescription = stringResource(label))
    }
}

@Composable
private fun Checklist(
    note: Note,
    items: List<ChecklistItem>,
    editing: Boolean,
    actions: NoteActions,
    padding: PaddingValues,
    focusFirst: Boolean,
    styles: Markdown.Styles,
    images: @Composable () -> Unit,
) {
    val requesters = remember { mutableStateMapOf<Long, FocusRequester>() }
    val haptics = LocalHapticFeedback.current
    // An item to put the cursor in once it's on screen: one just added, or the first of a new checklist.
    var focusing by remember { mutableStateOf(if (focusFirst) items.firstOrNull()?.id else null) }
    var showTicked by rememberSaveable { mutableStateOf(true) }
    val open = items.filter { !it.checked }
    val ticked = items.filter { it.checked }
    val add = { afterId: Long?, text: String -> focusing = actions.addItem(afterId, text) }
    // The unticked items' order on screen, moved as rows are dragged and saved when one is dropped.
    val saved = open.map { it.id }
    var order by remember { mutableStateOf(saved) }
    LaunchedEffect(saved) { order = saved }
    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        val fromIndex = order.indexOf(from.key)
        val toIndex = order.indexOf(to.key)
        if (fromIndex >= 0 && toIndex >= 0) {
            order = order.toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
            haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
        }
    }
    val openById = open.associateBy { it.id }

    LaunchedEffect(focusing, items) {
        val id = focusing ?: return@LaunchedEffect
        requesters[id]?.let {
            it.requestFocus()
            focusing = null
        }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + RangeSpace.s6),
    ) {
        if (note.images.isNotEmpty()) item(key = "images") { images() }
        item(key = "title") {
            if (editing) {
                TitleField(note.title, actions.setTitle, TEXT_PADDING.padding(top = RangeSpace.s1, bottom = RangeSpace.s4))
            } else if (note.title.isNotBlank()) {
                Text(note.title.trim(), modifier = TEXT_PADDING.padding(top = RangeSpace.s1, bottom = RangeSpace.s4), style = MaterialTheme.typography.headlineMedium)
            }
        }
        // While writing, the card ends in a row for adding another item.
        val rows = order.mapNotNull(openById::get)
        val count = rows.size + if (editing) 1 else 0
        itemsIndexed(rows, key = { _, item -> item.id }) { index, item ->
            if (editing) {
                ReorderableItem(reorderState, key = item.id) { dragging ->
                    val handle = Modifier.draggableHandle(
                        onDragStarted = { haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate) },
                        onDragStopped = { actions.reorder(order) },
                    )
                    ItemRow(
                        item,
                        requesters.getOrPut(item.id) { FocusRequester() },
                        actions,
                        add,
                        Modifier.zIndex(if (dragging) 1f else 0f).checklistRow(index, count, lifted = dragging),
                        handle = { RangeDragHandle(handle) },
                    )
                }
            } else {
                ReadItemRow(item, actions, styles, animated().checklistRow(index, count))
            }
        }
        if (editing) item(key = "add") {
            Row(
                animated()
                    .checklistRow(count - 1, count)
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable { add(null, "") }
                    .padding(start = 3.dp, end = RangeSpace.s4),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(RangeIcons.Add, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.checklist_add), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (ticked.isNotEmpty()) {
            item(key = "ticked") {
                TickedHeader(ticked.size, showTicked, onToggle = { showTicked = !showTicked }, modifier = animated())
            }
            if (showTicked) {
                itemsIndexed(ticked, key = { _, item -> item.id }) { index, item ->
                    val row = animated().checklistRow(index, ticked.size)
                    if (editing) {
                        ItemRow(item, requesters.getOrPut(item.id) { FocusRequester() }, actions, add, row, handle = { Spacer(Modifier.size(48.dp)) })
                    } else {
                        ReadItemRow(item, actions, styles, row)
                    }
                }
            }
        }
    }
}

/** How rows come, go and make room: springs, so the list settles rather than snaps. */
private fun LazyItemScope.animated(): Modifier =
    Modifier.animateItem(fadeInSpec = tween(220, delayMillis = 60), placementSpec = RangeMotion.placement, fadeOutSpec = tween(160))

/** Where an item's text starts, for the hairlines between rows. */
private val ROW_TEXT_INSET = 57.dp

/**
 * One row of a checklist's card, the [index]th of [count]: range-ui's card row, except that a
 * [lifted] row, being dragged, comes out of the card whole, rounded and raised over the others.
 */
@Composable
private fun Modifier.checklistRow(index: Int, count: Int, lifted: Boolean = false): Modifier {
    val radius = 12.dp
    fun corner(on: Boolean): Dp = if (on || lifted) radius else 0.dp
    val shape = RoundedCornerShape(
        topStart = corner(index == 0),
        topEnd = corner(index == 0),
        bottomStart = corner(index == count - 1),
        bottomEnd = corner(index == count - 1),
    )
    val colors = MaterialTheme.colorScheme
    val background by animateColorAsState(if (lifted) colors.surfaceContainerHigh else colors.surfaceContainer, RangeMotion.fade(), label = "rowLift")
    val line = colors.outlineVariant
    val scale by animateFloatAsState(if (lifted) 1.02f else 1f, RangeMotion.slide(), label = "rowLiftScale")
    return this
        .padding(horizontal = RangeCardMargin)
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .shadow(if (lifted) 8.dp else 0.dp, shape)
        .clip(shape)
        .background(background)
        .drawWithContent {
            drawContent()
            if (index > 0 && !lifted) {
                val start = ROW_TEXT_INSET.toPx()
                drawLine(line, Offset(start, 0f), Offset(size.width, 0f), strokeWidth = 1.dp.toPx())
            }
        }
}

/** "Ticked (2)", folding the ticked card away and back, as Tasks' Completed header does. */
@Composable
private fun TickedHeader(count: Int, expanded: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, RangeMotion.slide(), label = "chevron")
    val state = stringResource(if (expanded) R.string.state_expanded else R.string.state_collapsed)
    Row(
        modifier
            .padding(horizontal = RangeCardMargin)
            .padding(top = RangeSpace.s4)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onToggle)
            .padding(horizontal = RangeSpace.s1 + 2.dp, vertical = RangeSpace.s2)
            .semantics(mergeDescendants = true) {
                heading()
                stateDescription = state
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            stringResource(R.string.checklist_ticked_section, count),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Icon(
            RangeIcons.ExpandMore,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp).graphicsLayer { rotationZ = rotation },
        )
    }
}

/** A checklist item to tick off while reading: the whole row ticks it. */
@Composable
private fun ReadItemRow(item: ChecklistItem, actions: NoteActions, styles: Markdown.Styles, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val textColor by animateColorAsState(if (item.checked) colors.onSurfaceVariant else colors.onSurface, RangeMotion.fade(), label = "itemText")
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = item.checked, role = Role.Checkbox) { actions.setChecked(item.id, it) }
            .padding(start = 3.dp, end = RangeSpace.s4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RangeCheckbox(
            checked = item.checked,
            onCheckedChange = { actions.setChecked(item.id, it) },
            contentDescription = item.text,
            // The row is the checkbox for accessibility; this is the same switch, drawn.
            modifier = Modifier.clearAndSetSemantics {},
        )
        Spacer(Modifier.width(6.dp))
        Text(
            Markdown.linked(item.text, styles),
            modifier = Modifier.padding(vertical = RangeSpace.s3),
            style = MaterialTheme.typography.bodyLarge,
            color = textColor,
            textDecoration = if (item.checked) TextDecoration.LineThrough else null,
        )
    }
}

/**
 * One checklist item being written. Enter splits it into a new item below; the cross shows while
 * it's being written in, before the drag handle at the end.
 */
@Composable
private fun ItemRow(
    item: ChecklistItem,
    focus: FocusRequester,
    actions: NoteActions,
    add: (afterId: Long?, text: String) -> Unit,
    modifier: Modifier = Modifier,
    /** The drag handle at the end, or room for one. */
    handle: @Composable () -> Unit = {},
) {
    var focused by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 3.dp, end = RangeSpace.s1),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RangeCheckbox(checked = item.checked, onCheckedChange = { actions.setChecked(item.id, it) }, contentDescription = item.text)
        Spacer(Modifier.width(6.dp))
        PlainField(
            value = item.text,
            onValueChange = { text ->
                val newline = text.indexOf('\n')
                if (newline < 0) {
                    actions.setItemText(item.id, text)
                } else {
                    actions.setItemText(item.id, text.substring(0, newline))
                    add(item.id, text.substring(newline + 1).replace("\n", " "))
                }
            },
            style = MaterialTheme.typography.bodyLarge.copy(
                color = if (item.checked) colors.onSurfaceVariant else colors.onSurface,
                textDecoration = if (item.checked) TextDecoration.LineThrough else null,
            ),
            modifier = Modifier.weight(1f).padding(vertical = RangeSpace.s3).focusRequester(focus).onFocusChanged { focused = it.isFocused },
        )
        AnimatedVisibility(
            focused,
            enter = fadeIn(RangeMotion.fade()) + scaleIn(RangeMotion.slide(), initialScale = 0.8f),
            exit = fadeOut(RangeMotion.fade()) + scaleOut(RangeMotion.slide(), targetScale = 0.8f),
        ) {
            IconButton(onClick = { actions.removeItem(item.id) }) {
                Icon(RangeIcons.Close, contentDescription = stringResource(R.string.checklist_remove), modifier = Modifier.size(20.dp))
            }
        }
        handle()
    }
}

@Composable
private fun TitleField(title: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    PlainField(
        value = title,
        onValueChange = { onChange(it.replace("\n", " ")) },
        placeholder = stringResource(R.string.note_title),
        style = MaterialTheme.typography.headlineMedium,
        modifier = modifier,
    )
}

/** A borderless text field, as notes are written straight on the page. */
@Composable
private fun PlainField(
    value: String,
    onValueChange: (String) -> Unit,
    style: TextStyle,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        textStyle = style.copy(color = if (style.color.isSpecified) style.color else MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        decorationBox = { inner -> Placeholder(value.isEmpty(), placeholder, style, inner) },
    )
}

@Composable
private fun PlainField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    style: TextStyle,
    visualTransformation: VisualTransformation,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        textStyle = style.copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        visualTransformation = visualTransformation,
        decorationBox = { inner -> Placeholder(value.text.isEmpty(), placeholder, style, inner) },
    )
}

@Composable
private fun Placeholder(empty: Boolean, placeholder: String?, style: TextStyle, inner: @Composable () -> Unit) {
    Box {
        if (empty && placeholder != null) Text(placeholder, style = style, color = MaterialTheme.colorScheme.outline)
        inner()
    }
}

@Composable
private fun MenuItem(icon: ImageVector, text: String, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(text) }, leadingIcon = { Icon(icon, contentDescription = null) }, onClick = onClick)
}

/** Styles the text as typed, keeping every character where it is so the cursor stays put. */
private class MarkdownTransformation(private val styles: Markdown.Styles) : VisualTransformation {
    override fun filter(text: AnnotatedString) = TransformedText(Markdown.highlight(text.text, styles), OffsetMapping.Identity)
}

/** A note's pictures, full width above it; tapped to see one whole. While writing, each can be taken off. */
@Composable
private fun NoteImagesBlock(names: List<String>, editing: Boolean, onOpen: (String) -> Unit, onRemove: (String) -> Unit) {
    if (names.isEmpty()) return
    val width = with(LocalDensity.current) { LocalConfiguration.current.screenWidthDp.dp.roundToPx() }
    Column(
        Modifier.padding(horizontal = RangeCardMargin).padding(top = RangeSpace.s1, bottom = RangeSpace.s4),
        verticalArrangement = Arrangement.spacedBy(RangeSpace.s2),
    ) {
        names.forEach { name ->
            Box {
                val interactions = remember { MutableInteractionSource() }
                NoteImage(
                    name,
                    width,
                    Modifier
                        .fillMaxWidth()
                        .rangePressScale(interactions, pressed = 0.98f)
                        .clip(MaterialTheme.shapes.large)
                        .clickable(interactions, indication = null) { onOpen(name) },
                )
                RemoveImageButton(editing, onClick = { onRemove(name) }, modifier = Modifier.align(Alignment.TopEnd))
            }
        }
    }
}

/** The cross on a picture while writing: a small dark disc, so it reads on any picture. */
@Composable
private fun RemoveImageButton(visible: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    AnimatedVisibility(
        visible,
        modifier = modifier,
        enter = fadeIn(RangeMotion.fade()) + scaleIn(RangeMotion.slide(), initialScale = 0.8f),
        exit = fadeOut(RangeMotion.fade()) + scaleOut(RangeMotion.slide(), targetScale = 0.8f),
    ) {
        IconButton(onClick = onClick, modifier = Modifier.padding(RangeSpace.s1)) {
            Box(
                Modifier.size(32.dp).clip(CircleShape).background(colors.surfaceContainerHigh.copy(alpha = 0.9f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(RangeIcons.Close, contentDescription = stringResource(R.string.image_remove), modifier = Modifier.size(18.dp), tint = colors.onSurface)
            }
        }
    }
}

/** A picture at its own shape, or a quiet box of about the right size while it loads. */
@Composable
fun NoteImage(name: String, width: Int, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.FillWidth) {
    val image = rememberNoteImage(name, width)
    if (image == null) {
        Box(modifier.height(200.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh))
    } else {
        Image(image, contentDescription = stringResource(R.string.note_image), modifier = modifier, contentScale = contentScale)
    }
}

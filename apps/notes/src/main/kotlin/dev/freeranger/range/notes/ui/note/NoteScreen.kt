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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.selection.rememberSelectionState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.freeranger.range.notes.LocalAppContainer
import dev.freeranger.range.notes.R
import dev.freeranger.range.notes.data.ChecklistItem
import dev.freeranger.range.notes.data.Note
import dev.freeranger.range.notes.ui.common.Markdown
import dev.freeranger.range.notes.ui.common.rememberMarkdownStyles
import dev.freeranger.range.notes.ui.common.rememberNoteFormat
import dev.freeranger.range.notes.ui.common.rememberNoteImage
import dev.freeranger.range.notes.ui.common.rememberUnlock
import dev.freeranger.range.ui.components.RangeCardMargin
import dev.freeranger.range.ui.components.RangeMainButton
import dev.freeranger.range.ui.icons.RangeIcons
import dev.freeranger.range.ui.theme.RangeMotion
import dev.freeranger.range.ui.theme.RangeSpace
import dev.freeranger.range.ui.theme.rangePressScale
import java.time.LocalDate
import kotlinx.coroutines.launch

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
    val unlock = rememberUnlock()

    // An open locked note stays out of screenshots and the recent apps screen.
    val secure = note.locked && !viewModel.hidden
    DisposableEffect(activity, secure) {
        if (secure) activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { if (secure) activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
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
            restoreItem = viewModel::restoreItem,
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
            if (note.title.isNotBlank()) ReadTitle(note.title)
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
internal fun NoteTopBar(onBack: () -> Unit, actions: @Composable () -> Unit = {}) {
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
    /** Takes an item off and returns where it was, for Undo. */
    val removeItem: (id: Long) -> Int = { -1 },
    val restoreItem: (item: ChecklistItem, at: Int) -> Unit = { _, _ -> },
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

/** The width a page's text has. */
private val TEXT_PADDING = Modifier.fillMaxWidth().padding(horizontal = TEXT_INSET)

/**
 * A note, shown with its formatting and ready to tick off, until its words are tapped, which starts
 * writing right there, or Edit is. New notes start out being written. While writing, text notes have
 * a formatting bar over the keyboard. Checklists are a card of items, with ticked ones in their own
 * card below either way.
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
    // Where a tap on the page asked to write, until the field there has taken the keyboard.
    var titleCursor by remember { mutableStateOf<Int?>(null) }
    var focusBody by remember { mutableStateOf(isNew && !note.isChecklist) }
    // How far the page is scrolled, carried between reading and writing so the words stay under the finger.
    val scrolled = remember { intArrayOf(0) }
    // The text with its cursor and selection, which formatting works on. Starts over when a checklist becomes text.
    var body by rememberSaveable(note.isChecklist, stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(note.body)) }
    val setBody = { value: TextFieldValue ->
        body = value
        actions.setBody(value.text)
    }
    val writeTitle = { at: Int ->
        titleCursor = at
        editing = true
    }
    val writeBody = { at: Int ->
        body = body.copy(selection = TextRange(at.coerceIn(0, body.text.length)))
        focusBody = true
        editing = true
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
                            if (note.isChecklist) RangeIcons.Description else RangeIcons.Checklist,
                            stringResource(if (note.isChecklist) R.string.note_to_text else R.string.note_to_checklist),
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
                            onBox = { setBody(Markdown.togglePrefix(body, Markdown.BOX)) },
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
        // The bottom bar is already over the keyboard, and this over the bar.
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val items = note.items
        if (items == null) {
            AnimatedContent(editing, Modifier.padding(padding), transitionSpec = { RangeMotion.swap() }, label = "readWrite") { writing ->
                val scroll = rememberScrollState(scrolled[0])
                LaunchedEffect(scroll) { snapshotFlow { scroll.value }.collect { if (writing == editing) scrolled[0] = it } }
                if (!writing) {
                    val selection = rememberSelectionState()
                    val selecting = { selection.selectedTexts.isNotEmpty() }
                    // Tapping under the words goes on writing after them.
                    SelectionContainer(selection, Modifier.fillMaxSize().onQuietTap(selecting) { writeBody(body.text.length) }.verticalScroll(scroll)) {
                        Column(Modifier.padding(bottom = RangeSpace.s6)) {
                            images(false)
                            if (note.title.isNotBlank()) ReadTitle(note.title, onWrite = writeTitle, selecting = selecting)
                            NoteText(
                                note.body,
                                styles,
                                Modifier.padding(top = RangeSpace.s3),
                                onToggleBox = { setBody(Markdown.toggleBox(body, it)) },
                                onWrite = writeBody,
                                selecting = selecting,
                            )
                        }
                    }
                } else {
                    val focus = remember { FocusRequester() }
                    Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
                        images(true)
                        TitleField(note.title, actions.setTitle, titleCursor, onPlaced = { titleCursor = null }, TEXT_PADDING.padding(top = RangeSpace.s1))
                        Box(TEXT_PADDING.padding(top = RangeSpace.s3)) {
                            var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
                            PlainField(
                                value = body,
                                onValueChange = { setBody(Markdown.typed(body, it)) },
                                placeholder = stringResource(R.string.note_body),
                                style = MaterialTheme.typography.bodyLarge,
                                visualTransformation = remember(styles) { MarkdownTransformation(styles) },
                                onTextLayout = { layout = it },
                                // Tall enough that tapping under a short note still lands in it.
                                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 320.dp).focusRequester(focus),
                            )
                            WrittenBoxes(body.text, layout) { setBody(Markdown.toggleBox(body, it)) }
                        }
                    }
                    LaunchedEffect(focusBody) {
                        if (focusBody) focus.requestFocus()
                        focusBody = false
                    }
                }
            }
        } else {
            Checklist(
                note,
                items,
                editing,
                actions,
                padding,
                focusFirst = isNew,
                styles = styles,
                titleCursor = titleCursor,
                onTitlePlaced = { titleCursor = null },
                onWriteTitle = writeTitle,
                onRemove = { item ->
                    val at = actions.removeItem(item.id)
                    if (item.text.isNotBlank()) offerUndo(resources.getString(R.string.checklist_removed)) { actions.restoreItem(item, at) }
                },
                images = { images(editing) },
            )
        }
    }
}

/** The title while reading; tapped, it's written in where the tap was. */
@Composable
internal fun ReadTitle(title: String, onWrite: ((Int) -> Unit)? = null, bottom: Dp = 0.dp, selecting: () -> Boolean = { false }) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val left = with(LocalDensity.current) { TEXT_INSET.toPx() }
    // The title is kept as typed, spaces before it and all, but shown without them.
    val before = title.length - title.trimStart().length
    Text(
        title.trim(),
        modifier = Modifier
            .fillMaxWidth()
            .onQuietTap(selecting) { at -> layout?.let { onWrite?.invoke(before + it.getOffsetForPosition(at - Offset(left, 0f))) } }
            .padding(horizontal = TEXT_INSET)
            .padding(top = RangeSpace.s1, bottom = bottom),
        style = MaterialTheme.typography.headlineMedium,
        onTextLayout = { layout = it },
    )
}

/** The formatting bar over the keyboard while writing text: a small floating card of tools. */
@Composable
private fun FormatBar(
    onHeading: () -> Unit,
    onBold: () -> Unit,
    onItalic: () -> Unit,
    onBullets: () -> Unit,
    onBox: () -> Unit,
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
            FormatButton(RangeIcons.CheckBox, R.string.format_box, onBox)
            // A hairline between shaping the text and adding to the note.
            Box(Modifier.padding(horizontal = RangeSpace.s1).width(1.dp).height(24.dp).background(MaterialTheme.colorScheme.outlineVariant))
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
internal fun MenuItem(icon: ImageVector, text: String, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(text) }, leadingIcon = { Icon(icon, contentDescription = null) }, onClick = onClick)
}

/** Styles the text as typed, keeping every character where it is so the cursor stays put. */
private class MarkdownTransformation(private val styles: Markdown.Styles) : VisualTransformation {
    override fun filter(text: AnnotatedString) = TransformedText(Markdown.highlight(text.text, styles), OffsetMapping.Identity)
}

/** A note's pictures, full width above it; tapped to see one whole. While writing, each can be taken off. */
@Composable
internal fun NoteImagesBlock(names: List<String>, editing: Boolean, onOpen: (String) -> Unit, onRemove: (String) -> Unit = {}) {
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

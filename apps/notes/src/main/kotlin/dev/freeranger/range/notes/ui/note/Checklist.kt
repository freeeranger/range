package dev.freeranger.range.notes.ui.note

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.freeranger.range.notes.R
import dev.freeranger.range.notes.data.ChecklistItem
import dev.freeranger.range.notes.data.Note
import dev.freeranger.range.notes.ui.common.Markdown
import dev.freeranger.range.ui.components.RangeCardMargin
import dev.freeranger.range.ui.components.RangeCheckbox
import dev.freeranger.range.ui.components.RangeDragHandle
import dev.freeranger.range.ui.icons.RangeIcons
import dev.freeranger.range.ui.theme.RangeMotion
import dev.freeranger.range.ui.theme.RangeSpace
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/** Where the cursor should go once the item is on screen, and an empty item to take away when it's there. */
private data class ItemCursor(val id: Long, val at: Int, val thenRemove: Long? = null)

/**
 * A checklist's page: its title, a card of items to tick off, and ticked ones in a card of their
 * own. The first card ends in a row for adding items, one after another, which works while reading
 * too; while [editing], every item can be rewritten, moved and removed as well.
 */
@Composable
internal fun Checklist(
    note: Note,
    items: List<ChecklistItem>,
    editing: Boolean,
    actions: NoteActions,
    padding: PaddingValues,
    focusFirst: Boolean,
    styles: Markdown.Styles,
    titleCursor: Int?,
    onTitlePlaced: () -> Unit,
    /** Starts writing the title at this offset. */
    onWriteTitle: (Int) -> Unit,
    onRemove: (ChecklistItem) -> Unit,
    images: @Composable () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    // One just added, the one before a removed one, or the first of a new checklist.
    var cursor by remember { mutableStateOf(if (focusFirst) items.firstOrNull()?.let { ItemCursor(it.id, 0) } else null) }
    // The item being typed in the last row while reading: it's in the list from its first letter, but stays in that row until it's done.
    var draft by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(editing) { draft = null }
    var showTicked by rememberSaveable { mutableStateOf(true) }
    val open = items.filter { !it.checked && (editing || it.id != draft) }
    val ticked = items.filter { it.checked }
    val add = { afterId: Long?, text: String -> cursor = actions.addItem(afterId, text)?.let { ItemCursor(it, 0) } }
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
    val rowsBefore = if (note.images.isEmpty()) 1 else 2

    // An item scrolled away has no field to put the cursor in until it's scrolled back.
    LaunchedEffect(cursor) {
        val row = order.indexOf(cursor?.id ?: return@LaunchedEffect)
        val first = listState.layoutInfo.visibleItemsInfo.firstOrNull()?.index ?: return@LaunchedEffect
        if (row >= 0 && row + rowsBefore < first) listState.animateScrollToItem(row + rowsBefore)
    }

    // Backspace in an empty item takes it away and goes on in the one before it, or after it for the first.
    val removeEmpty = { id: Long ->
        val at = order.indexOf(id)
        val neighbour = openById[order.getOrNull(at - 1)] ?: openById[order.getOrNull(at + 1)]
        if (at >= 0 && neighbour != null && cursor == null) {
            // The keyboard moves over first, so it doesn't close and open again.
            cursor = ItemCursor(neighbour.id, if (at > 0) neighbour.text.length else 0, thenRemove = id)
        }
    }
    val placed = {
        cursor?.thenRemove?.let { actions.removeItem(it) }
        cursor = null
    }

    LazyColumn(
        // Ends above the bottom bar and keyboard, so the row being typed in is never under them.
        Modifier.fillMaxSize().padding(bottom = padding.calculateBottomPadding()),
        state = listState,
        contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = RangeSpace.s6),
    ) {
        if (note.images.isNotEmpty()) item(key = "images") { images() }
        item(key = "title") {
            if (editing) {
                TitleField(
                    note.title,
                    actions.setTitle,
                    titleCursor,
                    onTitlePlaced,
                    Modifier.fillMaxWidth().padding(horizontal = TEXT_INSET).padding(top = RangeSpace.s1, bottom = RangeSpace.s4),
                )
            } else if (note.title.isNotBlank()) {
                ReadTitle(note.title, onWrite = onWriteTitle, bottom = RangeSpace.s4)
            }
        }
        // The card ends in the row for adding another item.
        val rows = order.mapNotNull(openById::get)
        val count = rows.size + 1
        itemsIndexed(rows, key = { _, item -> item.id }) { index, item ->
            if (editing) {
                ReorderableItem(reorderState, key = item.id) { dragging ->
                    val handle = Modifier.draggableHandle(
                        onDragStarted = { haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate) },
                        onDragStopped = { actions.reorder(order) },
                    )
                    ItemRow(
                        item,
                        actions,
                        cursor = cursor?.takeIf { it.id == item.id }?.at,
                        onPlaced = placed,
                        add = add,
                        onRemove = onRemove,
                        onRemoveEmpty = removeEmpty,
                        modifier = Modifier.zIndex(if (dragging) 1f else 0f).checklistRow(index, count, lifted = dragging),
                        handle = { RangeDragHandle(handle) },
                    )
                }
            } else {
                ReadItemRow(item, { actions.setChecked(item.id, it) }, styles, animated().checklistRow(index, count))
            }
        }
        item(key = "add") {
            val row = animated().checklistRow(count - 1, count)
            if (editing) {
                AddItemRow(row.clickable { add(null, "") }) {
                    Text(stringResource(R.string.checklist_add), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                AddItemField(
                    text = items.firstOrNull { it.id == draft }?.text.orEmpty(),
                    onText = { typed -> draft = actions.typeItems(draft, typed) },
                    onLeave = { draft = null },
                    // Every item added moves this row down.
                    itemCount = rows.size,
                    modifier = row,
                )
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
                        ItemRow(
                            item,
                            actions,
                            cursor = cursor?.takeIf { it.id == item.id }?.at,
                            onPlaced = placed,
                            add = add,
                            onRemove = onRemove,
                            onRemoveEmpty = removeEmpty,
                            modifier = row,
                            handle = { Spacer(Modifier.size(48.dp)) },
                        )
                    } else {
                        ReadItemRow(item, { actions.setChecked(item.id, it) }, styles, row)
                    }
                }
            }
        }
    }
}

/**
 * Turns what's typed in the row for adding items into items, and returns the one still being typed.
 * The first letter adds it, Enter finishes it, and pasted lines become an item each.
 */
private fun NoteActions.typeItems(draft: Long?, typed: String): Long? {
    var current = draft
    val lines = typed.split('\n')
    lines.forEachIndexed { index, line ->
        val id = current
        when {
            id == null -> if (line.isNotBlank()) current = addItem(null, line)
            line.isBlank() -> {
                removeItem(id)
                current = null
            }
            else -> setItemText(id, line)
        }
        if (index < lines.lastIndex) current = null
    }
    return current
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
internal fun Modifier.checklistRow(index: Int, count: Int, lifted: Boolean = false): Modifier {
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

/** A checklist item to tick off while reading: the whole row ticks it. Without [onCheck] it's only there to read. */
@Composable
internal fun ReadItemRow(item: ChecklistItem, onCheck: ((Boolean) -> Unit)?, styles: Markdown.Styles, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val textColor by animateColorAsState(if (item.checked) colors.onSurfaceVariant else colors.onSurface, RangeMotion.fade(), label = "itemText")
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = item.checked, enabled = onCheck != null, role = Role.Checkbox) { onCheck?.invoke(it) }
            .padding(start = 3.dp, end = RangeSpace.s4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RangeCheckbox(
            checked = item.checked,
            onCheckedChange = { onCheck?.invoke(it) },
            contentDescription = item.text,
            enabled = onCheck != null,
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
 * One checklist item being written. Enter splits it into a new item below, and Backspace takes an
 * empty one away; the cross shows while it's being written in, before the drag handle at the end.
 */
@Composable
private fun ItemRow(
    item: ChecklistItem,
    actions: NoteActions,
    cursor: Int?,
    onPlaced: () -> Unit,
    add: (afterId: Long?, text: String) -> Unit,
    onRemove: (ChecklistItem) -> Unit,
    onRemoveEmpty: (id: Long) -> Unit,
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
        Box(Modifier.weight(1f)) {
            BackspaceWhenEmpty(item.text.isEmpty(), onBackspace = { onRemoveEmpty(item.id) }) { keys ->
                CursorField(
                    text = item.text,
                    onChange = { text ->
                        val newline = text.indexOf('\n')
                        if (newline < 0) {
                            actions.setItemText(item.id, text)
                        } else {
                            actions.setItemText(item.id, text.substring(0, newline))
                            add(item.id, text.substring(newline + 1).replace("\n", " "))
                        }
                    },
                    cursor = cursor,
                    onPlaced = onPlaced,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        color = if (item.checked) colors.onSurfaceVariant else colors.onSurface,
                        textDecoration = if (item.checked) TextDecoration.LineThrough else null,
                    ),
                    modifier = keys.fillMaxWidth().padding(vertical = RangeSpace.s3).onFocusChanged { focused = it.isFocused },
                )
            }
        }
        AnimatedVisibility(
            focused,
            enter = fadeIn(RangeMotion.fade()) + scaleIn(RangeMotion.slide(), initialScale = 0.8f),
            exit = fadeOut(RangeMotion.fade()) + scaleOut(RangeMotion.slide(), targetScale = 0.8f),
        ) {
            IconButton(onClick = { onRemove(item) }) {
                Icon(RangeIcons.Close, contentDescription = stringResource(R.string.checklist_remove), modifier = Modifier.size(20.dp))
            }
        }
        handle()
    }
}

/** The card's last row, with a plus where the others have their checkbox. */
@Composable
private fun AddItemRow(modifier: Modifier, content: @Composable () -> Unit) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 3.dp, end = RangeSpace.s4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Icon(RangeIcons.Add, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(6.dp))
        content()
    }
}

/** The card's last row while reading: typed straight into, Enter starting the next item. */
@Composable
private fun AddItemField(text: String, onText: (String) -> Unit, onLeave: () -> Unit, itemCount: Int, modifier: Modifier = Modifier) {
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val inView = remember { BringIntoViewRequester() }
    var focused by remember { mutableStateOf(false) }
    var field by remember { mutableStateOf(TextFieldValue(text)) }
    val shown = if (field.text == text) field else TextFieldValue(text, TextRange(text.length))
    LeaveWithKeyboard(focused)
    LaunchedEffect(itemCount) { if (focused) inView.bringIntoView() }
    AddItemRow(modifier.bringIntoViewRequester(inView).onQuietTap(selecting = { false }) { focus.requestFocus() }) {
        PlainField(
            value = shown,
            onValueChange = {
                field = it
                // Enter with nothing typed is done adding.
                if (text.isEmpty() && it.text == "\n") focusManager.clearFocus() else if (it.text != text) onText(it.text)
            },
            style = MaterialTheme.typography.bodyLarge,
            placeholder = stringResource(R.string.checklist_add),
            placeholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = RangeSpace.s3)
                .focusRequester(focus)
                .onFocusChanged {
                    if (focused && !it.isFocused) onLeave()
                    focused = it.isFocused
                },
        )
    }
}

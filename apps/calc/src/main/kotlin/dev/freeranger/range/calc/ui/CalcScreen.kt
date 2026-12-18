package dev.freeranger.range.calc.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FabPosition
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.freeranger.range.calc.LocalAppContainer
import dev.freeranger.range.calc.R
import dev.freeranger.range.calc.math.AngleMode
import dev.freeranger.range.calc.math.LineResult
import dev.freeranger.range.calc.math.Quantity
import dev.freeranger.range.calc.math.Rates
import dev.freeranger.range.calc.math.Sheet
import dev.freeranger.range.calc.math.Solution
import dev.freeranger.range.calc.math.Solutions
import dev.freeranger.range.calc.math.UnitTable
import dev.freeranger.range.calc.math.Value
import dev.freeranger.range.ui.components.RangeCardMargin
import dev.freeranger.range.ui.components.RangeFloatingButton
import dev.freeranger.range.ui.components.rangeCardItem
import dev.freeranger.range.ui.icons.RangeIcons
import dev.freeranger.range.ui.theme.RangeMotion
import dev.freeranger.range.ui.theme.RangeSpace
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun CalcRoute(onOpenSettings: () -> Unit) {
    val container = LocalAppContainer.current
    val viewModel = viewModel { CalcViewModel(container.store, container.scope) }
    val rates by container.rates.rates.collectAsStateWithLifecycle()
    if (!viewModel.loaded) return
    CalcScreen(
        lines = viewModel.lines,
        editing = viewModel.editing,
        field = viewModel.field,
        angles = viewModel.angles,
        rates = rates,
        today = LocalDate.now(),
        actions = CalcActions(
            change = viewModel::change,
            edit = viewModel::edit,
            commit = viewModel::commit,
            clear = viewModel::clear,
            restore = viewModel::restore,
            toggleAngles = viewModel::toggleAngles,
            openSettings = onOpenSettings,
        ),
    )
}

/** Everything the calculator can ask for. */
data class CalcActions(
    val change: (TextFieldValue) -> Unit = {},
    val edit: (Int) -> Unit = {},
    val commit: () -> Unit = {},
    /** Starts the sheet over and returns what it had, for Undo. */
    val clear: () -> List<String> = { emptyList() },
    val restore: (List<String>) -> Unit = {},
    val toggleAngles: () -> Unit = {},
    val openSettings: () -> Unit = {},
)

/** Typing on the app's own keypad, or on the phone's keyboard for words, units and names. */
enum class InputMode { Keypad, Keyboard }

/**
 * One page: the sheet above, every line with its answer, and the keypad below for the line
 * being written. = keeps a line and starts the next, so the sheet is also the history. abc swaps
 * the keypad for the keyboard; dragging the keypad down shows the whole sheet, and any line can
 * be tapped to change it.
 *
 * The sheet's lines sit in grey cards, one per block (blank lines split them, as they split
 * `sum`), with a heading that starts a block above its card. The line being written is the last
 * row of its card, big, and its answer rolls as it changes.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
fun CalcScreen(
    lines: List<String>,
    editing: Int,
    field: TextFieldValue,
    angles: AngleMode,
    rates: Rates,
    today: LocalDate,
    actions: CalcActions,
    modifier: Modifier = Modifier,
    initialMode: InputMode = InputMode.Keypad,
    initiallyShowingKeypad: Boolean = true,
    initiallyExpanded: Boolean = false,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
) {
    val format = rememberCalcFormat()
    val units = remember(format, rates) { UnitTable(format.localKrona, rates.perEuro.keys) }
    val results = remember(lines, rates, angles, format, today) {
        Sheet(units, rates, format.decimal, format.grouping, today, angles).evaluate(lines)
    }
    val keys = remember(format) { Keys(format.grouping) }
    var mode by rememberSaveable { mutableStateOf(initialMode) }
    var showingKeypad by rememberSaveable { mutableStateOf(initiallyShowingKeypad) }
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    var inverse by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val clipboard = LocalClipboardManager.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val resources = LocalContext.current.resources
    // The tape above the keypad and the whole sheet scroll apart, so each keeps its place.
    val tapeState = rememberLazyListState()
    val sheetState = rememberLazyListState()
    // Focus goes to the line being written where it shows; a page on its way out gets a spare.
    val spareFocus = remember { FocusRequester() }
    val colors = MaterialTheme.colorScheme
    val change = { value: TextFieldValue -> actions.change(value) }
    // Earlier answers, newest first, to drop into the line being written.
    val answers = remember(results, editing) {
        results.take(editing).mapNotNull { it.value }.reversed().mapNotNull { insertable(it, format) }.distinct().take(3)
    }
    val compact = mode == InputMode.Keypad && showingKeypad
    val listState = if (compact) tapeState else sheetState

    // The tape lists lines from its foot up, so the line being written stays in view however it grows.
    LaunchedEffect(editing, lines.size, compact) { listState.animateScrollToItem(if (compact) lines.lastIndex - editing else editing) }
    // On the whole sheet, the line being written grows when its answer moves under it: keep all of it in view.
    LaunchedEffect(listState, editing) {
        if (compact) return@LaunchedEffect
        snapshotFlow {
            val info = listState.layoutInfo
            info.visibleItemsInfo.firstOrNull { it.index == editing }?.let { it.offset + it.size - info.viewportEndOffset + info.afterContentPadding }
        }.collect { overflow -> if (overflow != null && overflow > 0) listState.animateScrollBy(overflow.toFloat()) }
    }
    LaunchedEffect(editing, mode, showingKeypad) {
        if (mode == InputMode.Keyboard || showingKeypad) {
            runCatching { focus.requestFocus() }
            if (mode == InputMode.Keyboard) keyboard?.show()
        }
    }

    val press = { key: String ->
        haptics.performHapticFeedback(HapticFeedbackType.KeyboardTap)
        val value = field
        when (key) {
            "=" -> actions.commit()
            "AC" -> change(TextFieldValue(""))
            "⌫" -> change(keys.backspace(value))
            "()" -> change(keys.parenthesis(value))
            "+", "−", "×", "÷" -> {
                // An operator on an empty line carries on from the answer above, as on Google's calculator.
                val start = if (value.text.isBlank() && answers.isNotEmpty()) keys.insert(TextFieldValue(""), "ans") else value
                change(keys.operator(start, key.single()))
            }
            else -> change(keys.insert(value, key))
        }
    }

    val menuButton = @Composable {
        Box {
            IconButton(onClick = { menu = true }) { Icon(RangeIcons.MoreHoriz, contentDescription = stringResource(R.string.action_more)) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.menu_clear)) },
                    leadingIcon = { Icon(RangeIcons.DeleteSweep, contentDescription = null) },
                    enabled = lines.any { it.isNotBlank() },
                    onClick = {
                        menu = false
                        val before = actions.clear()
                        scope.launch {
                            val result = snackbar.showSnackbar(
                                resources.getString(R.string.sheet_cleared),
                                actionLabel = resources.getString(R.string.action_undo),
                                duration = SnackbarDuration.Short,
                            )
                            if (result == SnackbarResult.ActionPerformed) actions.restore(before)
                        }
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.settings_title)) },
                    leadingIcon = { Icon(RangeIcons.Settings, contentDescription = null) },
                    onClick = {
                        menu = false
                        actions.openSettings()
                    },
                )
            }
        }
    }

    BoxWithConstraints(modifier) {
        // Turned on its side, the sheet goes left and every key fits on the right, as on Google's calculator.
        val landscape = maxWidth > maxHeight && compact
        val writing = editing.takeIf { mode == InputMode.Keyboard || showingKeypad }
        val places = remember(lines, results, writing) { sheetPlaces(lines, results.map { it.kind }, writing) }
        val open = { index: Int ->
            if (mode == InputMode.Keypad) showingKeypad = true
            actions.edit(index)
        }
        // One line: a row of the tape above the keypad, or of its card on the whole sheet.
        val line = @Composable { index: Int, text: String, inTape: Boolean, active: Boolean, rowModifier: Modifier ->
            val result = results.getOrNull(index) ?: LineResult(LineResult.Kind.Text)
            val answer = result.value?.let { format.format(it) }
            val decimal = result.value?.takeIf { format.isExact(it) }?.let { format.format(it, fractions = false) }
            val copy = {
                result.value?.let {
                    clipboard.setText(AnnotatedString(insertable(it, format) ?: format.format(it)))
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                }
                Unit
            }
            val lineFocus = if (active) focus else spareFocus
            when {
                index == writing && inTape && index == lines.lastIndex -> Display(field, answer, decimal, mode, change, lineFocus, actions.commit, rowModifier)
                index == writing -> EditingRow(field, answer, mode, change, lineFocus, actions.commit, rowModifier)
                else -> LineRow(text, result, answer, dim = inTape, onClick = { open(index) }, onLongClick = copy, modifier = rowModifier)
            }
        }
        // Above the keypad: one card filling the space, the lines settling at its foot like a calculator's tape.
        val tape = @Composable { tapeModifier: Modifier, state: LazyListState, active: Boolean, header: (@Composable () -> Unit)? ->
            Box(tapeModifier.padding(horizontal = RangeCardMargin).clip(MaterialTheme.shapes.large).background(colors.surfaceContainer)) {
                LazyColumn(
                    Modifier.fillMaxSize().padding(top = if (header != null) 48.dp else 0.dp),
                    state = state,
                    reverseLayout = true,
                ) {
                    items(lines.size, key = { lines.lastIndex - it }) { position ->
                        val index = lines.lastIndex - position
                        val text = lines[index]
                        val gap = { i: Int -> lines[i].isBlank() && i != writing }
                        if (gap(index)) {
                            Box(animated().fillMaxWidth().height(RangeSpace.s3).clickable { open(index) })
                        } else {
                            line(index, text, true, active, animated().topHairline(index > 0 && !gap(index - 1), full = (index == writing && index != lines.lastIndex) || index - 1 == writing))
                        }
                    }
                }
                if (header != null) Box(Modifier.align(Alignment.TopEnd)) { header() }
                // A first, empty sheet says what more it can do than the keys show.
                if (lines.size == 1 && field.text.isEmpty()) {
                    Text(
                        stringResource(R.string.sheet_empty),
                        modifier = Modifier.align(Alignment.Center).padding(horizontal = RangeSpace.s8),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        // The whole sheet: a card per block, under its heading, from the top.
        val sheet = @Composable { sheetModifier: Modifier, state: LazyListState, active: Boolean, bottom: Dp ->
            LazyColumn(sheetModifier, state = state, contentPadding = PaddingValues(top = RangeSpace.s2, bottom = bottom)) {
                itemsIndexed(lines, key = { index, _ -> index }) { index, text ->
                    when (val place = places[index]) {
                        Place.Gap -> Box(animated().fillMaxWidth().height(RangeSpace.s4).clickable { open(index) })
                        Place.Title -> Title(text, onClick = { open(index) }, modifier = animated())
                        is Place.Row -> line(index, text, false, active, animated().rangeCardItem(place.index, place.count, dividerInset = if (index == writing || index - 1 == writing) 0.dp else RangeSpace.s4))
                    }
                }
            }
        }
        val chips = @Composable { chipsModifier: Modifier ->
            AnswerChips(answers, onInsert = { change(keys.insert(field, it)) }, modifier = chipsModifier)
        }
        val functions = @Composable { all: Boolean, keyHeight: Dp, gap: Dp ->
            Functions(
                expanded = all || expanded,
                showExpand = !all,
                inverse = inverse,
                angles = angles,
                keyHeight = keyHeight,
                gap = gap,
                onExpand = { expanded = !expanded },
                onInverse = { inverse = !inverse },
                onAngles = actions.toggleAngles,
                onKey = press,
            )
        }
        Scaffold(
            containerColor = colors.background,
            topBar = {
                if (!landscape) {
                    TopAppBar(title = {}, actions = { menuButton() }, colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background))
                }
            },
            snackbarHost = { SnackbarHost(snackbar) },
            floatingActionButtonPosition = FabPosition.Center,
            floatingActionButton = {
                AnimatedVisibility(
                    mode == InputMode.Keypad && !showingKeypad,
                    enter = scaleIn(RangeMotion.slide(), initialScale = 0.8f) + fadeIn(tween(220, delayMillis = 80)),
                    exit = scaleOut(RangeMotion.slide(), targetScale = 0.8f) + fadeOut(tween(120)),
                ) {
                    RangeFloatingButton(RangeIcons.Dialpad, stringResource(R.string.keypad), onClick = { showingKeypad = true })
                }
            },
        ) { padding ->
            if (landscape) {
                Row(
                    Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(vertical = RangeSpace.s2),
                ) {
                    // The ⋯ sits in the tape's corner, so the tape and the keys' panel line up top and bottom.
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(KeyGap)) {
                        tape(Modifier.weight(1f).fillMaxWidth(), tapeState, true, menuButton)
                        chips(Modifier.padding(horizontal = RangeCardMargin))
                    }
                    // Functions beside the keypad, as tall as the height allows, in one panel.
                    val rows = 5
                    val inset = KeyGap
                    val keyHeight = ((this@BoxWithConstraints.maxHeight - RangeSpace.s2 * 2 - inset * 2 - KeyGap * (rows - 1)) / rows).coerceIn(32.dp, 64.dp)
                    Row(
                        Modifier
                            .weight(1.5f)
                            .fillMaxHeight()
                            .padding(end = RangeSpace.s2)
                            .clip(MaterialTheme.shapes.extraLarge)
                            .background(colors.surfaceContainer)
                            .padding(inset),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(RangeSpace.s4),
                    ) {
                        Box(Modifier.weight(1f)) { functions(true, keyHeight, KeyGap) }
                        Box(Modifier.weight(1f)) { Keypad(decimal = format.decimal, keyHeight = keyHeight, gap = KeyGap, onKey = press, onKeyboard = { mode = InputMode.Keyboard }) }
                    }
                }
            } else {
                Column(Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize()) {
                    val sheetOnly = mode == InputMode.Keypad && !showingKeypad
                    AnimatedContent(
                        targetState = compact,
                        modifier = Modifier.weight(1f).fillMaxWidth().then(if (sheetOnly) Modifier.navigationBarsPadding() else Modifier),
                        transitionSpec = { RangeMotion.swap() },
                        label = "sheet",
                    ) { inTape ->
                        if (inTape) {
                            tape(Modifier.fillMaxSize().padding(bottom = RangeSpace.s3), tapeState, inTape == compact, null)
                        } else {
                            // Room for the keypad button over the end of the sheet.
                            sheet(Modifier.fillMaxSize(), sheetState, inTape == compact, if (sheetOnly) 96.dp else RangeSpace.s3)
                        }
                    }
                    if (mode == InputMode.Keyboard) {
                        Accessory(
                            onKeypad = {
                                mode = InputMode.Keypad
                                showingKeypad = true
                                keyboard?.hide()
                            },
                            onKey = press,
                        )
                    }
                    AnimatedVisibility(
                        compact,
                        enter = slideInVertically(RangeMotion.slide()) { it } + fadeIn(RangeMotion.fade()),
                        exit = slideOutVertically(RangeMotion.slide()) { it } + fadeOut(RangeMotion.fade()),
                    ) {
                        KeypadPanel(onHide = { showingKeypad = false }) {
                            chips(Modifier)
                            functions(false, FunctionKeyHeight, KeyGap)
                            Keypad(decimal = format.decimal, keyHeight = DigitKeyHeight, gap = KeyGap, onKey = press, onKeyboard = { mode = InputMode.Keyboard })
                        }
                    }
                }
            }
        }
    }
}

/**
 * A hairline across the top of a tape row, from where its text starts, when [show]; [full] width
 * above and below the raised line being written, so it closes that off cleanly.
 */
@Composable
private fun Modifier.topHairline(show: Boolean, full: Boolean = false): Modifier {
    val line = MaterialTheme.colorScheme.outlineVariant
    return if (!show) this else drawBehind {
        val start = if (full) 0f else RangeSpace.s4.toPx()
        drawLine(line, Offset(start, 0f), Offset(size.width, 0f), strokeWidth = 1.dp.toPx())
    }
}

/**
 * The keypad's panel: a raised grey sheet along the bottom with a grip, which can be dragged down
 * to show the whole sheet.
 */
@Composable
private fun KeypadPanel(onHide: () -> Unit, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.extraLarge.copy(bottomStart = CornerSize(0.dp), bottomEnd = CornerSize(0.dp))
    val line = colors.outlineVariant
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surfaceContainer)
            .drawBehind { drawLine(line, Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = 1.dp.toPx()) }
            .pointerInput(Unit) {
                var dragged = 0f
                detectVerticalDragGestures(
                    onDragStart = { dragged = 0f },
                    onVerticalDrag = { _, amount -> dragged += amount },
                    // Dragged down: the whole sheet shows.
                    onDragEnd = { if (dragged > 120f) onHide() },
                )
            }
            .navigationBarsPadding()
            .padding(start = RangeCardMargin, end = RangeCardMargin, bottom = RangeCardMargin),
        verticalArrangement = Arrangement.spacedBy(KeyGap),
    ) {
        PanelGrip()
        content()
    }
}

/** How lines come and go: new ones fade in as the rest make room, on springs. */
@Composable
private fun LazyItemScope.animated(): Modifier =
    Modifier.animateItem(fadeInSpec = tween(220, delayMillis = 60), placementSpec = RangeMotion.placement, fadeOutSpec = tween(160))

/** Where a line goes among the sheet's cards. */
private sealed interface Place {
    /** A blank line between blocks: the space between two cards. */
    data object Gap : Place

    /** A heading starting a block, above its card. */
    data object Title : Place

    /** The [index]th of [count] rows of a card. */
    data class Row(val index: Int, val count: Int) : Place
}

/**
 * Splits the sheet into cards at blank lines, as `sum` splits it into blocks. The line being
 * [writing] always gets a row, even blank or a heading, so it can be written in place.
 */
private fun sheetPlaces(lines: List<String>, kinds: List<LineResult.Kind>, writing: Int?): List<Place> {
    val places = arrayOfNulls<Place>(lines.size)
    fun gap(i: Int) = lines[i].isBlank() && i != writing
    var i = 0
    while (i < lines.size) {
        if (gap(i)) {
            places[i++] = Place.Gap
            continue
        }
        var end = i
        while (end + 1 < lines.size && !gap(end + 1)) end++
        var first = i
        if (kinds.getOrNull(i) == LineResult.Kind.Heading && i != writing) {
            places[i] = Place.Title
            first = i + 1
        }
        for (j in first..end) places[j] = Place.Row(j - first, end - first + 1)
        i = end + 1
    }
    return places.map { it ?: Place.Gap }
}

/** A heading starting a block, like a section's title above its card. Tapped to change. */
@Composable
private fun Title(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Text(
        text.removePrefix("#").trim(),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = RangeSpace.gutter + 2.dp)
            .padding(top = RangeSpace.s4, bottom = RangeSpace.s2)
            .semantics { heading() },
    )
}

/** The line being written at the bottom of the sheet, big, with its answer under it, and an exact answer's decimal under that. */
@Composable
private fun Display(
    field: TextFieldValue,
    answer: String?,
    decimal: String?,
    mode: InputMode,
    onChange: (TextFieldValue) -> Unit,
    focus: FocusRequester,
    onCommit: () -> Unit,
    modifier: Modifier,
) {
    Column(modifier.fillMaxWidth().padding(horizontal = RangeSpace.s4, vertical = RangeSpace.s3), horizontalAlignment = Alignment.End) {
        // The sum shrinks as it grows longer, smoothly rather than in steps.
        val size by animateFloatAsState(
            when {
                field.text.length > 24 -> 26f
                field.text.length > 14 -> 32f
                else -> 40f
            },
            RangeMotion.grow(),
            label = "displaySize",
        )
        Field(
            field, onChange, mode, focus, onCommit,
            MaterialTheme.typography.displaySmall.copy(fontSize = size.sp, lineHeight = (size * 1.2f).sp, textAlign = TextAlign.End),
        )
        AnimatedContent(
            targetState = answer.orEmpty(),
            modifier = Modifier.fillMaxWidth(),
            transitionSpec = { RangeMotion.roll(up = true) using SizeTransform(clip = false) },
            contentAlignment = Alignment.CenterEnd,
            label = "displayAnswer",
        ) { shown ->
            Text(
                shown,
                // A long answer, like an equation's two roots, steps down a size to stay on one line.
                style = when {
                    shown.length > 32 -> MaterialTheme.typography.titleMedium
                    shown.length > 20 -> MaterialTheme.typography.titleLarge
                    else -> MaterialTheme.typography.headlineSmall
                },
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.End,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (decimal != null) {
            Text(decimal, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** An earlier line being changed, or any line while writing on the keyboard: raised in its card. */
@Composable
private fun EditingRow(
    field: TextFieldValue,
    answer: String?,
    mode: InputMode,
    onChange: (TextFieldValue) -> Unit,
    focus: FocusRequester,
    onCommit: () -> Unit,
    modifier: Modifier,
) {
    Box(
        modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .heightIn(min = 56.dp)
            .padding(horizontal = RangeSpace.s4, vertical = RangeSpace.s3),
        contentAlignment = Alignment.CenterStart,
    ) {
        AnswerLayout(
            Modifier.fillMaxWidth(),
            input = { Field(field, onChange, mode, focus, onCommit, MaterialTheme.typography.bodyLarge) },
            answer = answer?.let { { Text(it, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.End) } },
        )
    }
}

/**
 * The line's text with its answer at the end, or under it, at the right, when the answer would
 * take more than half the width: the line keeps room to be read and written.
 */
@Composable
private fun AnswerLayout(modifier: Modifier, input: @Composable () -> Unit, answer: (@Composable () -> Unit)?) {
    Layout(contents = listOf(input, answer ?: {}), modifier = modifier) { (inputs, answers), constraints ->
        val width = constraints.maxWidth
        val gap = RangeSpace.s3.roundToPx()
        val answerPlaceable = answers.firstOrNull()?.measure(Constraints(maxWidth = width))
        val stacked = answerPlaceable != null && answerPlaceable.width > width * 0.5f
        val inputWidth = if (answerPlaceable == null || stacked) width else (width - answerPlaceable.width - gap).coerceAtLeast(0)
        val inputPlaceable = inputs.first().measure(Constraints(minWidth = inputWidth, maxWidth = inputWidth))
        val height = if (stacked) inputPlaceable.height + answerPlaceable!!.height else maxOf(inputPlaceable.height, answerPlaceable?.height ?: 0)
        layout(width, height) {
            inputPlaceable.place(0, 0)
            answerPlaceable?.place(width - answerPlaceable.width, if (stacked) inputPlaceable.height else 0)
        }
    }
}

/**
 * The text field for the line being written. On the keypad it keeps its cursor but holds the
 * phone's keyboard back; on the keyboard, Enter keeps the line like =.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun Field(
    field: TextFieldValue,
    onChange: (TextFieldValue) -> Unit,
    mode: InputMode,
    focus: FocusRequester,
    onCommit: () -> Unit,
    style: TextStyle,
) {
    val text = @Composable {
        BasicTextField(
            value = field,
            onValueChange = onChange,
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
            textStyle = style.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onCommit() }),
            singleLine = false,
            maxLines = 4,
        )
    }
    if (mode == InputMode.Keypad) InterceptPlatformTextInput(interceptor = { _, _ -> awaitCancellation() }) { text() } else text()
}

/**
 * A line of the sheet, a row of its card with its answer at the end. Tapped to change;
 * long-pressed to copy the answer. Above the keypad the rows are [dim] and shorter, as history.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LineRow(text: String, result: LineResult, answer: String?, dim: Boolean, onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val style = when (result.kind) {
        LineResult.Kind.Heading -> MaterialTheme.typography.titleMedium.copy(color = colors.onSurface)
        LineResult.Kind.Comment -> MaterialTheme.typography.bodyMedium.copy(color = colors.onSurfaceVariant)
        else -> MaterialTheme.typography.bodyLarge.copy(color = if (dim) colors.onSurfaceVariant else colors.onSurface)
    }
    Box(
        modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .heightIn(min = if (dim) 48.dp else 56.dp)
            .padding(horizontal = RangeSpace.s4, vertical = if (dim) RangeSpace.s2 else RangeSpace.s3),
        contentAlignment = Alignment.CenterStart,
    ) {
        AnswerLayout(
            Modifier.fillMaxWidth(),
            input = { Text(text.removePrefix("#").trim().takeIf { result.kind == LineResult.Kind.Heading } ?: text, style = style) },
            answer = answer?.let {
                {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (dim) FontWeight.Normal else FontWeight.Medium,
                        // Named values, which later lines use, in the accent; the rest plain, and grey above the keypad.
                        color = when {
                            result.name != null -> colors.primary
                            dim -> colors.onSurfaceVariant
                            else -> colors.onSurface
                        },
                        textAlign = TextAlign.End,
                    )
                }
            },
        )
    }
}

/** An answer as it can be typed back in: without ≈, and an equation's one solution as just its number. */
private fun insertable(value: Value, format: CalcFormat): String? = when (value) {
    is Quantity -> format.format(value.copy(approx = false))
    is Solution -> (value.solutions as? Solutions.Roots)?.values?.singleOrNull()?.let { format.format(Quantity(it)) }
    else -> format.format(value)
}

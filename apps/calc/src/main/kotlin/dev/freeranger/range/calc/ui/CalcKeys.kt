package dev.freeranger.range.calc.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.freeranger.range.calc.R
import dev.freeranger.range.calc.math.AngleMode
import dev.freeranger.range.ui.icons.RangeIcons
import dev.freeranger.range.ui.theme.RangeMotion
import dev.freeranger.range.ui.theme.RangeSpace
import dev.freeranger.range.ui.theme.rangePressScale

/**
 * The calculator's keys, in the look of a design tool's rather than Material's pills: small even
 * corners on greys inside the keypad's panel, the operators a step raised, = in the accent. Every
 * key gives a little under the thumb and springs back.
 */

/** How far a key gives when pressed: more than a button's, since a keypad is pressed all the time. */
private const val KEY_PRESSED_SCALE = 0.93f

/** One key: [content] centred on [container], shrinking a little while pressed. */
@Composable
internal fun CalcKey(
    onClick: () -> Unit,
    container: Color,
    content: Color,
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.medium,
    description: String? = null,
    label: @Composable BoxScope.() -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    val fill by animateColorAsState(container, RangeMotion.fade(), label = "keyFill")
    Box(
        modifier
            .rangePressScale(interactions, KEY_PRESSED_SCALE)
            .clip(shape)
            .background(fill)
            .clickable(interactions, ripple(color = content), role = Role.Button, onClick = onClick)
            .let { m -> description?.let { d -> m.semantics { contentDescription = d } } ?: m },
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides content) { label() }
    }
}

/** Google's calculator keypad, with abc for the keyboard where its conversion key would be. */
@Composable
internal fun Keypad(decimal: Char, keyHeight: Dp, gap: Dp, onKey: (String) -> Unit, onKeyboard: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(modifier, verticalArrangement = Arrangement.spacedBy(gap)) {
        val rows = listOf(
            listOf("AC", "()", "⌫", "÷"),
            listOf("7", "8", "9", "×"),
            listOf("4", "5", "6", "−"),
            listOf("1", "2", "3", "+"),
            listOf("0", decimal.toString(), "abc", "="),
        )
        // Digits fit the height they get; landscape squeezes the rows.
        val digits = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Normal, fontSize = if (keyHeight < 48.dp) 22.sp else 27.sp)
        val words = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium)
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                row.forEach { key ->
                    val (container, content) = when (key) {
                        "=" -> colors.primary to colors.onPrimary
                        "÷", "×", "−", "+" -> colors.surfaceContainerHighest to colors.onSurface
                        "AC", "()", "⌫", "abc" -> colors.surfaceContainerHigh to colors.onSurfaceVariant
                        else -> colors.surfaceContainerHigh to colors.onSurface
                    }
                    CalcKey(
                        onClick = { if (key == "abc") onKeyboard() else onKey(key) },
                        container = container,
                        content = content,
                        modifier = Modifier.weight(1f).height(keyHeight),
                        description = if (key == "⌫") stringResource(R.string.key_delete) else null,
                    ) {
                        when (key) {
                            "⌫" -> Icon(RangeIcons.Backspace, contentDescription = null, modifier = Modifier.size(24.dp))
                            "()" -> Text("( )", style = words)
                            "abc", "AC" -> Text(key, style = words)
                            else -> Text(key, style = digits)
                        }
                    }
                }
            }
        }
    }
}

/** √ π ^ % above the keypad, and the rest of the scientific functions when opened. */
@Composable
internal fun Functions(
    expanded: Boolean,
    showExpand: Boolean,
    inverse: Boolean,
    angles: AngleMode,
    keyHeight: Dp,
    gap: Dp,
    onExpand: () -> Unit,
    onInverse: () -> Unit,
    onAngles: () -> Unit,
    onKey: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    CompositionLocalProvider(LocalKeyHeight provides keyHeight) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(gap)) {
            AnimatedVisibility(
                expanded,
                enter = expandVertically(RangeMotion.slide(), expandFrom = Alignment.Bottom) + fadeIn(tween(220, delayMillis = 60)),
                exit = shrinkVertically(RangeMotion.slide(), shrinkTowards = Alignment.Bottom) + fadeOut(tween(120)),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                    // The = here is an equation's; the keypad's = keeps the line.
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        FunctionKey("x") { onKey("x") }
                        FunctionKey("y") { onKey("y") }
                        FunctionKey("=") { onKey(" = ") }
                        FunctionKey("mod") { onKey(" mod ") }
                        FunctionKey("|x|") { onKey("abs(") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        FunctionKey("INV", selected = inverse, onClick = onInverse)
                        FunctionKey(if (angles == AngleMode.Degrees) "DEG" else "RAD", onClick = onAngles)
                        FunctionKey(if (inverse) "sin⁻¹" else "sin") { onKey(if (inverse) "asin(" else "sin(") }
                        FunctionKey(if (inverse) "cos⁻¹" else "cos") { onKey(if (inverse) "acos(" else "cos(") }
                        FunctionKey(if (inverse) "tan⁻¹" else "tan") { onKey(if (inverse) "atan(" else "tan(") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        FunctionKey(if (inverse) "eˣ" else "ln") { onKey(if (inverse) "exp(" else "ln(") }
                        FunctionKey(if (inverse) "10ˣ" else "log") { onKey(if (inverse) "10^" else "log(") }
                        FunctionKey("e") { onKey("e") }
                        FunctionKey("!") { onKey("!") }
                        FunctionKey("1/x") { onKey("1 ÷ ") }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                FunctionKey("√") { onKey("√") }
                FunctionKey("π") { onKey("π") }
                FunctionKey("^") { onKey("^") }
                FunctionKey("%") { onKey("%") }
                if (showExpand) {
                    val turn by animateFloatAsState(if (expanded) 180f else 0f, RangeMotion.slide(), label = "expandTurn")
                    FunctionKey(
                        icon = { Icon(RangeIcons.ExpandMore, contentDescription = null, modifier = Modifier.size(20.dp).rotate(turn)) },
                        description = stringResource(if (expanded) R.string.key_fewer else R.string.key_more),
                        onClick = onExpand,
                    )
                } else {
                    FunctionKey("ans") { onKey("ans") }
                }
            }
        }
    }
}

/** How tall the function keys are: short above the keypad, as tall as the keypad's beside it. */
private val LocalKeyHeight = staticCompositionLocalOf { 44.dp }

@Composable
private fun RowScope.FunctionKey(
    label: String? = null,
    icon: (@Composable () -> Unit)? = null,
    description: String? = null,
    selected: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    CalcKey(
        onClick = onClick,
        container = if (selected) colors.primary else colors.surfaceContainerHigh,
        content = if (selected) colors.onPrimary else colors.onSurface,
        modifier = Modifier.weight(1f).height(LocalKeyHeight.current),
        shape = MaterialTheme.shapes.medium,
        description = description,
    ) {
        if (icon != null) {
            icon()
        } else {
            // INV turns sin into sin⁻¹ and back: the labels roll rather than blink.
            AnimatedContent(
                targetState = label.orEmpty(),
                transitionSpec = { RangeMotion.roll(up = true) using SizeTransform(clip = false) },
                label = "functionLabel",
            ) { shown -> Text(shown, style = FunctionText) }
        }
    }
}

private val FunctionText: TextStyle
    @Composable get() = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)

/** The grip at the top of the keypad's panel: dragging it, or the keys, down shows the whole sheet. */
@Composable
internal fun PanelGrip(modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.outline
    Box(
        modifier
            .fillMaxWidth()
            .height(14.dp)
            .drawBehind {
                val width = 32.dp.toPx()
                val y = size.height / 2
                drawLine(color, Offset(size.width / 2 - width / 2, y), Offset(size.width / 2 + width / 2, y), strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
            },
    )
}

/**
 * ans and the last few answers, newest first, to drop into the line being written. A new answer
 * slides in at the front.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AnswerChips(
    answers: List<String>,
    onInsert: (String) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    // Raised inside the keypad's panel; a card's grey when on the page, as beside the keys in landscape.
    container: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
) {
    AnimatedVisibility(
        answers.isNotEmpty(),
        modifier = modifier,
        enter = expandVertically(RangeMotion.slide()) + fadeIn(RangeMotion.fade()),
        exit = shrinkVertically(RangeMotion.slide()) + fadeOut(RangeMotion.fade()),
    ) {
        LazyRow(
            contentPadding = contentPadding,
            horizontalArrangement = Arrangement.spacedBy(RangeSpace.s2),
        ) {
            item(key = "ans") { AnswerChip("ans", dim = true, container = container, onClick = { onInsert("ans") }, modifier = Modifier.animateItem()) }
            items(answers, key = { it }) { text ->
                AnswerChip(
                    text,
                    dim = false,
                    container = container,
                    onClick = { onInsert(text) },
                    modifier = Modifier.animateItem(fadeInSpec = tween(220, delayMillis = 60), placementSpec = RangeMotion.placement, fadeOutSpec = tween(160)),
                )
            }
        }
    }
}

@Composable
private fun AnswerChip(text: String, dim: Boolean, container: Color, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    // A slim chip in a full-height touch target.
    Box(modifier.heightIn(min = 44.dp), contentAlignment = Alignment.Center) {
        CalcKey(
            onClick = onClick,
            container = container,
            content = if (dim) colors.onSurfaceVariant else colors.onSurface,
            modifier = Modifier.height(36.dp).widthIn(min = 52.dp),
            shape = MaterialTheme.shapes.small,
        ) {
            Text(text, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = RangeSpace.s3), maxLines = 1)
        }
    }
}

/** A row of maths keys on top of the phone's keyboard, with the way back to the keypad. */
@Composable
internal fun Accessory(onKeypad: () -> Unit, onKey: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val line = colors.outlineVariant
    Row(
        Modifier
            .fillMaxWidth()
            .background(colors.surfaceContainer)
            .drawBehind { drawLine(line, Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = 1.dp.toPx()) }
            .imePadding()
            .navigationBarsPadding()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = RangeSpace.s2, vertical = RangeSpace.s2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        CalcKey(
            onClick = onKeypad,
            container = colors.surfaceContainerHigh,
            content = colors.onSurface,
            modifier = Modifier.height(44.dp).width(52.dp),
            description = stringResource(R.string.keypad),
        ) {
            Icon(RangeIcons.Dialpad, contentDescription = null, modifier = Modifier.size(22.dp))
        }
        listOf("=", "+", "−", "×", "÷", "()", "%", "^", "in").forEach { key ->
            val (container, content) = when (key) {
                "=" -> colors.primary to colors.onPrimary
                else -> colors.surfaceContainerHigh to colors.onSurface
            }
            CalcKey(
                onClick = { onKey(if (key == "in") " in " else key) },
                container = container,
                content = content,
                modifier = Modifier.height(44.dp).widthIn(min = 48.dp),
            ) {
                Text(if (key == "()") "( )" else key, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium), modifier = Modifier.padding(horizontal = RangeSpace.s3))
            }
        }
    }
}

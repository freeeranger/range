package dev.freeranger.range.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.runtime.getValue
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.freeranger.range.ui.icons.RangeIcons
import dev.freeranger.range.ui.theme.RangeMotion
import dev.freeranger.range.ui.theme.RangeSpace
import dev.freeranger.range.ui.theme.cellOffset
import dev.freeranger.range.ui.theme.cellWidth
import dev.freeranger.range.ui.theme.rangePressScale

/**
 * Range's panel language, in the spirit of a design tool's: content sits in grey cards on the
 * page, rows are split by hairlines, the accent marks only what is selected or primary, and the
 * main actions sit at the bottom within reach of a thumb. Material has no such pieces.
 */

/** How far cards sit in from the screen's edges. */
val RangeCardMargin: Dp = 12.dp

/** A grey card holding rows or a block of content. Rows in it are split with [RangeCardDivider]. */
@Composable
fun RangeCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = modifier.padding(horizontal = RangeCardMargin).fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(content = content)
    }
}

/** A hairline between two rows of a card, starting at [inset] so it lines up with the rows' text. */
@Composable
fun RangeCardDivider(inset: Dp = 0.dp) {
    val color = MaterialTheme.colorScheme.outlineVariant
    Spacer(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .padding(start = inset)
            .background(color),
    )
}

/**
 * One row of a card built from separate list items, as in a LazyColumn: the [index]th of [count].
 * The first and last get the card's rounded corners, and every row after the first a hairline
 * above it from [dividerInset].
 */
@Composable
fun Modifier.rangeCardItem(index: Int, count: Int, dividerInset: Dp = 0.dp): Modifier {
    val radius = 12.dp
    val shape = RoundedCornerShape(
        topStart = if (index == 0) radius else 0.dp,
        topEnd = if (index == 0) radius else 0.dp,
        bottomStart = if (index == count - 1) radius else 0.dp,
        bottomEnd = if (index == count - 1) radius else 0.dp,
    )
    val card = MaterialTheme.colorScheme.surfaceContainer
    val line = MaterialTheme.colorScheme.outlineVariant
    return this
        .padding(horizontal = RangeCardMargin)
        .clip(shape)
        .background(card)
        .drawWithContent {
            drawContent()
            if (index > 0) {
                val start = dividerInset.toPx()
                drawLine(line, Offset(start, 0f), Offset(size.width, 0f), strokeWidth = 1.dp.toPx())
            }
        }
}

/**
 * A row of a card naming one property of something and its value, opening whatever changes it:
 * "Repeat · Every day ›".
 */
@Composable
fun RangePropertyRow(icon: ImageVector, label: String, value: String, onClick: () -> Unit, modifier: Modifier = Modifier, valueColor: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(start = RangeSpace.s4, end = RangeSpace.s3),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
        AnimatedContent(
            targetState = value,
            modifier = Modifier.weight(1f),
            transitionSpec = { RangeMotion.roll(up = true) { it / 3 } using SizeTransform(clip = false) },
            contentAlignment = Alignment.CenterEnd,
            label = "propertyValue",
        ) { shown ->
            Text(
                shown,
                style = MaterialTheme.typography.bodyMedium,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.End,
            )
        }
        Icon(RangeIcons.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(18.dp))
    }
}

/**
 * A segmented control on a grey track: the chosen segment is raised in a lighter grey that slides
 * to whichever is picked. Material's segmented buttons are outlined pills; this is the flatter
 * kind design tools use. A negative [selected] leaves every segment unpicked. On something already
 * grey, like a sheet, pass a lighter [track].
 */
@Composable
fun RangeSegmentedControl(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    track: Color = MaterialTheme.colorScheme.surfaceContainer,
) {
    val colors = MaterialTheme.colorScheme
    val thumb = RoundedCornerShape(8.dp)
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(track)
            .padding(3.dp),
    ) {
        val width = cellWidth(maxWidth, options.size, 0.dp)
        val x by animateDpAsState(cellOffset(maxWidth, options.size, 0.dp, selected.coerceAtLeast(0)), RangeMotion.slide(), label = "segmentThumb")
        if (selected >= 0) {
            Box(
                Modifier
                    .offset(x = x)
                    .width(width)
                    .height(36.dp)
                    .shadow(2.dp, thumb)
                    .background(colors.secondaryContainer, thumb),
            )
        }
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            options.forEachIndexed { index, option ->
                val on = index == selected
                val text by animateColorAsState(
                    if (on) colors.onSecondaryContainer else colors.onSurfaceVariant,
                    RangeMotion.fade(),
                    label = "segmentText",
                )
                Box(
                    Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(thumb)
                        .selectable(selected = on, role = Role.Tab, onClick = { onSelect(index) }),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(option, style = MaterialTheme.typography.labelLarge, color = text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/**
 * A screen's one main action, floating at the bottom in the accent: "+ New task". It folds to
 * just its icon while [expanded] is false, as when the list under it scrolls on.
 */
@Composable
fun RangeFloatingButton(icon: ImageVector, text: String, onClick: () -> Unit, modifier: Modifier = Modifier, expanded: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    val interactions = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier
            .rangePressScale(interactions)
            .shadow(10.dp, shape, ambientColor = colors.primaryFixed, spotColor = colors.primaryFixed)
            .clip(shape)
            .background(colors.primaryFixed)
            .clickable(interactions, ripple(color = colors.onPrimaryFixed), role = Role.Button, onClick = onClick)
            .semantics { contentDescription = text }
            .height(56.dp)
            .animateContentSize(RangeMotion.slide())
            .padding(horizontal = 16.dp),
        // Centred when it's given more width than it needs, as beside a tab bar.
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = colors.onPrimaryFixed, modifier = Modifier.size(24.dp))
        AnimatedVisibility(
            expanded,
            enter = fadeIn(RangeMotion.fade()) + expandHorizontally(RangeMotion.slide(), expandFrom = Alignment.Start),
            exit = fadeOut(RangeMotion.fade()) + shrinkHorizontally(RangeMotion.slide(), shrinkTowards = Alignment.Start),
        ) {
            Text(
                text,
                modifier = Modifier.padding(start = 8.dp, end = 6.dp).clearAndSetSemantics {},
                style = MaterialTheme.typography.titleMedium,
                color = colors.onPrimaryFixed,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** A screen's main action, full width at its bottom: filled, or [outlined] when it takes something back. */
@Composable
fun RangeMainButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    outlined: Boolean = false,
) {
    val shape = MaterialTheme.shapes.large
    val inner: @Composable RowScope.() -> Unit = {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(RangeSpace.s2))
        }
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
    val interactions = remember { MutableInteractionSource() }
    val size = modifier.rangePressScale(interactions).fillMaxWidth().height(52.dp)
    val filled = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primaryFixed, contentColor = MaterialTheme.colorScheme.onPrimaryFixed)
    if (outlined) {
        OutlinedButton(onClick = onClick, modifier = size, enabled = enabled, shape = shape, interactionSource = interactions, content = inner)
    } else {
        Button(onClick = onClick, modifier = size, enabled = enabled, shape = shape, colors = filled, interactionSource = interactions, content = inner)
    }
}

/** Material's snackbar in a card's shape and lifted off the page, for a [RangeFloatingButton] to sit under. */
@Composable
fun RangeSnackbarHost(state: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(state, modifier) { Snackbar(it, shape = MaterialTheme.shapes.large) }
}

/**
 * Draws a design tool's selection around something: an accent outline with a small square handle
 * at each corner. Range marks today with it.
 */
@Composable
fun Modifier.rangeSelectionFrame(corner: Dp = 9.dp): Modifier {
    val accent = MaterialTheme.colorScheme.primary
    val page = MaterialTheme.colorScheme.background
    return drawBehind {
        val gap = 3.dp.toPx()
        val width = 1.5.dp.toPx()
        val handle = 6.dp.toPx()
        drawRoundRect(
            accent,
            topLeft = Offset(-gap, -gap),
            size = Size(size.width + 2 * gap, size.height + 2 * gap),
            cornerRadius = CornerRadius(corner.toPx() + gap),
            style = Stroke(width),
        )
        for (x in listOf(-gap, size.width + gap)) {
            for (y in listOf(-gap, size.height + gap)) {
                val topLeft = Offset(x - handle / 2, y - handle / 2)
                drawRect(page, topLeft, Size(handle, handle))
                drawRect(accent, topLeft, Size(handle, handle), style = Stroke(width))
            }
        }
    }
}

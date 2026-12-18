package dev.freeranger.range.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import dev.freeranger.range.ui.theme.RangeSpace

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
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.End,
        )
        Icon(RangeIcons.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(18.dp))
    }
}

/**
 * A segmented control on a grey track: the chosen segment is raised in a lighter grey. Material's
 * segmented buttons are outlined pills; this is the flatter kind design tools use.
 */
@Composable
fun RangeSegmentedControl(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(colors.surfaceContainer)
            .padding(3.dp)
            .selectableGroup(),
    ) {
        options.forEachIndexed { index, option ->
            val on = index == selected
            Box(
                Modifier
                    .weight(1f)
                    .height(36.dp)
                    .then(
                        if (on) {
                            Modifier
                                .shadow(2.dp, RoundedCornerShape(8.dp))
                                .background(colors.secondaryContainer, RoundedCornerShape(8.dp))
                        } else {
                            Modifier
                        },
                    )
                    .clip(RoundedCornerShape(8.dp))
                    .selectable(selected = on, role = Role.Tab, onClick = { onSelect(index) }),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    option,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (on) colors.onSecondaryContainer else colors.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

/** A floating toolbar at the bottom of a screen, holding [RangeToolbarItem]s and one [RangeToolbarAction]. */
@Composable
fun RangeFloatingToolbar(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier
            .shadow(12.dp, RoundedCornerShape(16.dp))
            .background(colors.surfaceContainer, RoundedCornerShape(16.dp))
            .border(1.dp, colors.outlineVariant, RoundedCornerShape(16.dp))
            .padding(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        content = content,
    )
}

/** A tool in a [RangeFloatingToolbar]: grey, raised when [selected]. */
@Composable
fun RangeToolbarItem(icon: ImageVector, contentDescription: String, onClick: () -> Unit, selected: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) colors.surfaceContainerHigh else Color.Transparent)
            .clickable(role = Role.Button, onClickLabel = contentDescription, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = if (selected) colors.onSurface else colors.onSurfaceVariant)
    }
}

/** The toolbar's main action, filled with the accent: adding something. */
@Composable
fun RangeToolbarAction(icon: ImageVector, contentDescription: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .padding(horizontal = 4.dp)
            .width(56.dp)
            .height(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.primary)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = colors.onPrimary)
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
    val size = modifier.fillMaxWidth().height(52.dp)
    if (outlined) {
        OutlinedButton(onClick = onClick, modifier = size, enabled = enabled, shape = shape, content = inner)
    } else {
        Button(onClick = onClick, modifier = size, enabled = enabled, shape = shape, colors = ButtonDefaults.buttonColors(), content = inner)
    }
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

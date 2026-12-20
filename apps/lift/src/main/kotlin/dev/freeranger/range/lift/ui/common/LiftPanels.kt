package dev.freeranger.range.lift.ui.common

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.freeranger.range.lift.R
import dev.freeranger.range.ui.components.RangeCardMargin
import dev.freeranger.range.ui.icons.RangeIcons
import dev.freeranger.range.ui.theme.RangeMotion
import dev.freeranger.range.ui.theme.RangeSpace

/*
 * Lift's pieces of Range's panel language that range-ui has no shared version of yet: the large
 * page title under a row of icon buttons, the tab bar, a card row that adds something, and the
 * motion helpers its lists share.
 */

/** Where a page's title and text start, lined up with the rows of the cards below. */
val LiftTextInset = RangeSpace.s4 + 2.dp

/**
 * A main screen's header, as in Tasks: a 48dp row of icon buttons at the top right, then a large
 * [title] with an optional [subtitle] under it. The title rolls when it changes.
 */
@Composable
fun LiftPageHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    navigation: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Column(modifier.fillMaxWidth().statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().height(48.dp).padding(horizontal = RangeSpace.s1),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            navigation?.invoke()
            Spacer(Modifier.weight(1f))
            actions()
        }
        LiftTitle(title, subtitle)
    }
}

/** A page's large title and the line under it; changing either rolls the new one in. */
@Composable
fun LiftTitle(title: String, subtitle: String? = null, modifier: Modifier = Modifier, large: Boolean = true) {
    AnimatedContent(
        title to subtitle,
        modifier = modifier,
        transitionSpec = { RangeMotion.roll(up = true) { it / 3 } using SizeTransform(clip = false) },
        label = "pageTitle",
    ) { (shown, under) ->
        Column(Modifier.fillMaxWidth().padding(horizontal = LiftTextInset)) {
            Text(
                shown,
                modifier = Modifier.semantics { heading() },
                style = if (large) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.headlineMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (under != null) {
                Text(
                    under,
                    modifier = Modifier.padding(top = 2.dp),
                    style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** A page's top bar off the main screens: back on the left, [actions] on the right, no title (the page carries its own). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiftTopBar(onBack: () -> Unit, backIcon: ImageVector = RangeIcons.ArrowBack, backDescription: String = stringResource(R.string.action_back), actions: @Composable RowScope.() -> Unit = {}) {
    TopAppBar(
        title = {},
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background, scrolledContainerColor = MaterialTheme.colorScheme.background),
        navigationIcon = { IconButton(onClick = onBack) { Icon(backIcon, contentDescription = backDescription) } },
        actions = actions,
    )
}

/** One of the tab bar's destinations. */
data class LiftTab(val icon: ImageVector, val label: String)

/**
 * The navigation between Lift's three tabs, floating at the bottom like a design tool's toolbar:
 * a raised grey pill of icons with a hairline edge, the chosen one in the accent on a thumb that
 * slides between them, as in [dev.freeranger.range.ui.components.RangeSegmentedControl]. It sits
 * beside the screen's floating button and matches its height and corners.
 */
/** One tab's width in [LiftTabBar]; the bar is that per tab plus its 4dp inset on each side. */
val LiftTabCell = 48.dp

/** How wide [LiftTabBar] is with [tabs] tabs, for laying things out beside it. */
fun liftTabBarWidth(tabs: Int) = LiftTabCell * tabs + 8.dp

@Composable
fun LiftTabBar(tabs: List<LiftTab>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    val thumb = RoundedCornerShape(12.dp)
    val cell = LiftTabCell
    val x by animateDpAsState(cell * selected, RangeMotion.slide(), label = "tabThumb")
    Box(
        modifier
            .shadow(10.dp, shape)
            .clip(shape)
            .background(colors.surfaceContainerHigh)
            .border(1.dp, colors.outlineVariant, shape)
            .padding(4.dp),
    ) {
        Box(
            Modifier
                .offset(x = x)
                .size(cell, 48.dp)
                .background(colors.secondaryContainer, thumb),
        )
        Row(Modifier.selectableGroup()) {
            tabs.forEachIndexed { index, tab ->
                val on = index == selected
                val tint by animateColorAsState(if (on) colors.primary else colors.onSurfaceVariant, RangeMotion.fade(), label = "tabTint")
                Box(
                    Modifier
                        .size(cell, 48.dp)
                        .clip(thumb)
                        .selectable(selected = on, role = Role.Tab, onClick = { onSelect(index) })
                        .semantics { contentDescription = tab.label },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(tab.icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
                }
            }
        }
    }
}

/**
 * A card's last row that adds something to it, or a card of its own: "+ Add exercise" in the
 * accent. [modifier] carries the card's shape and background.
 */
@Composable
fun AddRow(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = RangeSpace.s4),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(RangeIcons.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
    }
}

/** How rows come, go and make room: springs, so the list settles rather than snaps. */
fun LazyItemScope.animated(): Modifier =
    Modifier.animateItem(fadeInSpec = tween(220, delayMillis = 60), placementSpec = RangeMotion.placement, fadeOutSpec = tween(160))

/**
 * Whether a floating button over a list should be open: it folds to its icon while the list
 * scrolls on and opens again going back up. Put [connection] on the list's parent with nestedScroll.
 */
class FoldOnScroll {
    var expanded by mutableStateOf(true)
    val connection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (available.y < -1f) expanded = false else if (available.y > 1f) expanded = true
            return Offset.Zero
        }
    }
}

@Composable
fun rememberFoldOnScroll(): FoldOnScroll = remember { FoldOnScroll() }

/**
 * Squishes what it's on a little while a finger is down on it, for tappables that keep their
 * interactions to themselves (like range-ui's number check). It only watches, so taps still land.
 */
@Composable
fun Modifier.pressSquish(): Modifier {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        if (pressed) RangeMotion.PRESSED_SCALE - 0.04f else 1f,
        androidx.compose.animation.core.spring(dampingRatio = if (pressed) 1f else 0.5f, stiffness = if (pressed) 1400f else 600f),
        label = "squish",
    )
    return this
        .pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                pressed = true
                waitForUpOrCancellation(PointerEventPass.Initial)
                pressed = false
            }
        }
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
}

/** A grey card's look for one block of content that isn't a list of rows: [RangeCard]'s margin, shape and grey. */
@Composable
fun Modifier.liftCard(): Modifier = this
    .padding(horizontal = RangeCardMargin)
    .fillMaxWidth()
    .clip(MaterialTheme.shapes.large)
    .background(MaterialTheme.colorScheme.surfaceContainer)

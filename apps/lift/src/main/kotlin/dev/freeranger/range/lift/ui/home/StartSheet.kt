package dev.freeranger.range.lift.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.freeranger.range.lift.R
import dev.freeranger.range.lift.data.WorkoutTemplate
import dev.freeranger.range.lift.ui.common.rememberLiftFormat
import dev.freeranger.range.ui.components.RangeCardDivider
import dev.freeranger.range.ui.components.RangeMainButton
import dev.freeranger.range.ui.components.RangeSectionHeader
import dev.freeranger.range.ui.icons.RangeIcons
import dev.freeranger.range.ui.theme.RangeSpace
import dev.freeranger.range.ui.theme.rangePressScale
import kotlinx.coroutines.launch

/**
 * What to start: an empty workout, or a template, tapped to start it as it is. With no templates
 * yet, it offers making one.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StartSheet(templates: List<WorkoutTemplate>, actions: HomeActions, onDismiss: () -> Unit, expanded: Boolean = false) {
    val format = rememberLiftFormat()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = expanded)
    val scope = rememberCoroutineScope()
    // The sheet slides away first, then the next screen opens.
    val then = { action: () -> Unit ->
        scope.launch { sheetState.hide() }.invokeOnCompletion {
            onDismiss()
            action()
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = RangeSpace.s4).padding(bottom = RangeSpace.s4)) {
            Text(stringResource(R.string.workout_start), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(start = 2.dp, bottom = RangeSpace.s2))
            if (templates.isNotEmpty()) {
                RangeSectionHeader(stringResource(R.string.home_templates), modifier = Modifier.padding(start = 0.dp))
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Column {
                        templates.forEachIndexed { index, template ->
                            if (index > 0) RangeCardDivider(inset = 64.dp)
                            StartRow(
                                icon = RangeIcons.PlayArrow,
                                title = template.template.name,
                                detail = template.exercises.joinToString(", ") { format.name(it.exercise) },
                                onClick = { then { actions.startTemplate(template.template.id) } },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(RangeSpace.s4))
                RangeMainButton(stringResource(R.string.start_empty), onClick = { then(actions.start) }, icon = RangeIcons.Add, outlined = true)
            } else {
                // No templates yet: an empty workout is the way in, and making one the way to more.
                Surface(Modifier.padding(top = RangeSpace.s2), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    StartRow(RangeIcons.BookmarkAdd, stringResource(R.string.template_new), null, onClick = { then { actions.openTemplates(true) } })
                }
                Spacer(Modifier.height(RangeSpace.s4))
                RangeMainButton(stringResource(R.string.start_empty), onClick = { then(actions.start) }, icon = RangeIcons.Add)
            }
        }
    }
}

/** A way to start, as a row of the sheet's card: an icon tile, a name and what's in it. */
@Composable
private fun StartRow(icon: ImageVector, title: String, detail: String?, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val interactions = remember { MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(interactions, ripple(), role = Role.Button, onClick = onClick)
            .padding(horizontal = RangeSpace.s3, vertical = RangeSpace.s2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(RangeSpace.s3),
    ) {
        Box(
            Modifier.rangePressScale(interactions, pressed = 0.9f).size(40.dp).clip(MaterialTheme.shapes.medium).background(colors.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!detail.isNullOrEmpty()) {
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Icon(RangeIcons.ChevronRight, contentDescription = null, tint = colors.outline, modifier = Modifier.size(18.dp))
    }
}

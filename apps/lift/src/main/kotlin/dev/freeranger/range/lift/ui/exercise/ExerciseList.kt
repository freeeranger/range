package dev.freeranger.range.lift.ui.exercise

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.freeranger.range.lift.R
import dev.freeranger.range.lift.data.Exercise
import dev.freeranger.range.lift.data.WorkoutSet
import dev.freeranger.range.lift.ui.common.LiftTextInset
import dev.freeranger.range.lift.ui.common.LiftTitle
import dev.freeranger.range.lift.ui.common.animated
import dev.freeranger.range.lift.ui.common.rememberLiftFormat
import dev.freeranger.range.ui.components.RangeCardMargin
import dev.freeranger.range.ui.components.RangeSectionHeader
import dev.freeranger.range.ui.components.rangeCardItem
import dev.freeranger.range.ui.icons.RangeIcons
import dev.freeranger.range.ui.theme.RangeMotion
import dev.freeranger.range.ui.theme.RangeSpace

/**
 * The exercise library, searchable and grouped by muscle in cards, each with its best set so far.
 * Removed exercises are left out. [recent] ones come first, unless searching. With [selected],
 * tapping picks exercises instead, numbered in the order they'll be added. A [title] goes above
 * the search, for pages that have no header of their own.
 */
@Composable
fun ExerciseList(
    exercises: List<Exercise>,
    bests: Map<Long, WorkoutSet>,
    onClick: (Exercise) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    recent: List<Exercise> = emptyList(),
    selected: List<Long>? = null,
    /** Says so when the library is empty, once it has loaded. */
    showEmpty: Boolean = false,
    title: String? = null,
) {
    val format = rememberLiftFormat()
    var query by rememberSaveable { mutableStateOf("") }
    val groups = remember(exercises, query, format) {
        exercises
            .filterNot { it.archived }
            .map { it to format.name(it) }
            .filter { (_, name) -> name.contains(query.trim(), ignoreCase = true) }
            .sortedWith(compareBy<Pair<Exercise, String>> { it.first.muscle.ordinal }.thenBy(format.byName) { it.second })
            .groupBy { it.first.muscle }
    }

    @Composable
    fun Row(exercise: Exercise, name: String, modifier: Modifier) {
        val best = bests[exercise.id]?.let { stringResource(R.string.exercise_best, format.set(it, exercise)) }
        val supporting = listOfNotNull(format.kind(exercise), best).joinToString(" · ")
        val order = selected?.indexOf(exercise.id)?.takeIf { it >= 0 }
        ExerciseRow(name, supporting.takeIf { it.isNotEmpty() }, picking = selected != null, order = order, onClick = { onClick(exercise) }, modifier = modifier)
    }

    LazyColumn(modifier.fillMaxSize(), contentPadding = contentPadding) {
        if (title != null) item(key = "title") { LiftTitle(title, large = false, modifier = Modifier.padding(bottom = RangeSpace.s4)) }
        // Nothing to search in an empty library.
        if (exercises.any { !it.archived }) item(key = "search") {
            SearchField(query, onChange = { query = it })
        }
        if (showEmpty && exercises.none { !it.archived }) {
            item(key = "empty") {
                Text(
                    stringResource(R.string.exercises_empty),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = LiftTextInset, vertical = RangeSpace.s8),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (groups.isEmpty() && query.isNotBlank()) {
            item(key = "none") {
                Text(
                    stringResource(R.string.exercises_none_found, query.trim()),
                    modifier = animated().padding(horizontal = LiftTextInset, vertical = RangeSpace.s6),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (query.isBlank() && recent.isNotEmpty()) {
            item(key = "recent") { RangeSectionHeader(stringResource(R.string.exercises_recent), animated()) }
            itemsIndexed(recent, key = { _, it -> "recent ${it.id}" }) { index, exercise ->
                Row(exercise, format.name(exercise), animated().rangeCardItem(index, recent.size, RangeSpace.s4))
            }
        }
        groups.forEach { (muscle, entries) ->
            item(key = "muscle $muscle") { RangeSectionHeader(format.muscle(muscle), animated()) }
            itemsIndexed(entries, key = { _, it -> it.first.id }) { index, (exercise, name) ->
                Row(exercise, name, animated().rangeCardItem(index, entries.size, RangeSpace.s4))
            }
        }
    }
}

/** The search box: a grey field on the page, with a clear button once something is typed. */
@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    BasicTextField(
        value = query,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth().padding(horizontal = RangeCardMargin, vertical = RangeSpace.s1),
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
        cursorBrush = SolidColor(colors.primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        decorationBox = { field ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(MaterialTheme.shapes.large)
                    .background(colors.surfaceContainer)
                    .padding(start = RangeSpace.s3),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(RangeIcons.Search, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
                Box(Modifier.weight(1f).padding(horizontal = RangeSpace.s3)) {
                    if (query.isEmpty()) {
                        Text(stringResource(R.string.exercises_search), style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant, maxLines = 1)
                    }
                    field()
                }
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onChange("") }) {
                        Icon(RangeIcons.Close, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    }
                }
            }
        },
    )
}

/**
 * One exercise in a card: its name and what it is, then a chevron to its page, or, when
 * [picking], a ring that fills with the [order] it'll be added in.
 */
@Composable
private fun ExerciseRow(name: String, supporting: String?, picking: Boolean, order: Int?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = if (picking) Role.Checkbox else Role.Button, onClick = onClick)
            .padding(start = RangeSpace.s4, end = RangeSpace.s3, top = RangeSpace.s2, bottom = RangeSpace.s2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = RangeSpace.s3)) {
            Text(name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (supporting != null) {
                Text(supporting, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (picking) {
            SelectedNumber(order?.plus(1))
        } else {
            Icon(RangeIcons.ChevronRight, contentDescription = null, tint = colors.outline, modifier = Modifier.size(18.dp))
        }
    }
}

/** The order a picked exercise will be added in, in an accent circle; an empty ring while not picked. */
@Composable
private fun SelectedNumber(number: Int?) {
    val colors = MaterialTheme.colorScheme
    val ring by animateColorAsState(if (number != null) colors.primary else colors.outline, RangeMotion.fade(), label = "pickRing")
    val fill by animateColorAsState(if (number != null) colors.primary else Color.Transparent, RangeMotion.fade(), label = "pickFill")
    Box(
        Modifier
            .size(26.dp)
            .background(fill, CircleShape)
            .border(1.5.dp, ring, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            number,
            transitionSpec = { (fadeIn(RangeMotion.fade()) + scaleIn(RangeMotion.slide(), initialScale = 0.6f)) togetherWith (fadeOut(RangeMotion.fade()) + scaleOut(targetScale = 0.6f)) },
            label = "pickNumber",
        ) { shown ->
            if (shown != null) Text(shown.toString(), style = MaterialTheme.typography.labelLarge, color = colors.onPrimary)
        }
    }
}

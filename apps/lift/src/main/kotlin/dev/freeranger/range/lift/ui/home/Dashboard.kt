package dev.freeranger.range.lift.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.freeranger.range.lift.R
import dev.freeranger.range.lift.data.Muscle
import dev.freeranger.range.lift.data.WeekCount
import dev.freeranger.range.lift.data.averagePerWeek
import dev.freeranger.range.lift.data.weekSetsByMuscle
import dev.freeranger.range.lift.data.weekTotals
import dev.freeranger.range.lift.data.weeklyWorkouts
import dev.freeranger.range.lift.ui.common.LiftFormat
import dev.freeranger.range.lift.ui.common.Stat
import dev.freeranger.range.lift.ui.common.StatsCard
import dev.freeranger.range.lift.ui.common.animated
import dev.freeranger.range.lift.ui.common.liftCard
import dev.freeranger.range.ui.components.RangeCard
import dev.freeranger.range.ui.components.RangeCardDivider
import dev.freeranger.range.ui.components.RangeColumnChart
import dev.freeranger.range.ui.components.RangePropertyRow
import dev.freeranger.range.ui.icons.RangeIcons
import dev.freeranger.range.ui.components.RangeSectionHeader
import dev.freeranger.range.ui.theme.RangeMotion
import dev.freeranger.range.ui.theme.RangeMotion.rollBy
import dev.freeranger.range.ui.theme.RangeSpace
import java.time.Instant
import java.time.LocalDate

/**
 * Where the app opens: this week's totals, the places Lift keeps, then sets per muscle and how
 * often workouts have happened week by week.
 */
@Composable
fun Dashboard(state: HomeState, now: Instant, format: LiftFormat, actions: HomeActions, contentPadding: PaddingValues) {
    val today = now.atZone(format.zone).toLocalDate()
    val week = remember(state.logs, today, format) { weekTotals(state.logs, today, format.firstDayOfWeek, format.zone) }
    val weeks = remember(state.logs, today, format) { weeklyWorkouts(state.logs, today, format.firstDayOfWeek, format.zone) }
    val muscles = remember(state.logs, today, format) { weekSetsByMuscle(state.logs, today, format.firstDayOfWeek, format.zone) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
        item(key = "week") {
            StatsCard(
                listOf(
                    Stat(stringResource(R.string.stat_workouts), week.workouts.toString()),
                    Stat(stringResource(R.string.stat_sets), week.sets.toString()),
                    Stat(stringResource(R.string.stat_volume), format.volume(week.volume)),
                ),
                modifier = animated().padding(top = RangeSpace.s2),
            )
        }
        item(key = "places") { PlacesCard(state, today, format, actions, animated().padding(top = RangeSpace.s4)) }
        if (state.history.isNotEmpty()) {
            item(key = "muscles") { MuscleSetsCard(muscles, format, animated()) }
            item(key = "frequency") { FrequencyCard(weeks, format, animated()) }
        }
    }
}

/**
 * The pages a step away, as rows of a card: the workout log with the day of the last one, the
 * exercise library and templates with how many there are, and the tools.
 */
@Composable
private fun PlacesCard(state: HomeState, today: LocalDate, format: LiftFormat, actions: HomeActions, modifier: Modifier = Modifier) {
    val last = state.history.maxOfOrNull { it.workout.startedAt }
    RangeCard(modifier) {
        RangePropertyRow(RangeIcons.History, stringResource(R.string.tab_workouts), last?.let { format.day(it, today) }.orEmpty(), onClick = actions.openWorkouts)
        RangeCardDivider(PlacesDividerInset)
        RangePropertyRow(RangeIcons.FitnessCenter, stringResource(R.string.tab_exercises), state.exercises.count { !it.archived }.toString(), onClick = actions.openExercises)
        RangeCardDivider(PlacesDividerInset)
        RangePropertyRow(RangeIcons.Bookmarks, stringResource(R.string.home_templates), state.templates.size.toString(), onClick = { actions.openTemplates(false) })
        RangeCardDivider(PlacesDividerInset)
        RangePropertyRow(RangeIcons.Handyman, stringResource(R.string.tools_title), "", onClick = actions.openTools)
    }
}

/** Lines the hairlines up with the rows' text, past their 22dp icons. */
private val PlacesDividerInset = RangeSpace.s4 + 22.dp + 14.dp

/** This week's sets for each muscle, every one listed so the ones left out show too. */
@Composable
private fun MuscleSetsCard(sets: Map<Muscle, Int>, format: LiftFormat, modifier: Modifier = Modifier) {
    val most = sets.values.maxOrNull()?.coerceAtLeast(1) ?: 1
    val colors = MaterialTheme.colorScheme
    Column(modifier) {
        RangeSectionHeader(stringResource(R.string.home_muscle_sets))
        Column(Modifier.liftCard().padding(horizontal = RangeSpace.s4, vertical = RangeSpace.s3), verticalArrangement = Arrangement.spacedBy(RangeSpace.s1)) {
            sets.forEach { (muscle, count) ->
                val name = format.muscle(muscle)
                Row(
                    Modifier.height(36.dp).clearAndSetSemantics { contentDescription = "$name, $count" },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(RangeSpace.s3),
                ) {
                    Text(name, Modifier.width(104.dp), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    // Each bar grows to its share as the week's sets come in.
                    val fill by animateFloatAsState(count.toFloat() / most, RangeMotion.grow(), label = "muscleBar")
                    Box(
                        Modifier
                            .weight(1f)
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(colors.surfaceContainerHigh),
                    ) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(fill).clip(RoundedCornerShape(4.dp)).background(colors.primary))
                    }
                    AnimatedContent(count, Modifier.width(24.dp), transitionSpec = { rollBy() }, contentAlignment = Alignment.CenterEnd, label = "muscleCount") { shown ->
                        Text(
                            shown.toString(),
                            style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
                            color = if (shown == 0) colors.onSurfaceVariant else colors.onSurface,
                            textAlign = TextAlign.End,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

/** A bar per week for the number of workouts in it, with the usual number a week. */
@Composable
private fun FrequencyCard(weeks: List<WeekCount>, format: LiftFormat, modifier: Modifier = Modifier) {
    val average = remember(weeks) { averagePerWeek(weeks) }
    val counts = weeks.map { it.workouts }
    Column(modifier) {
        RangeSectionHeader(stringResource(R.string.home_frequency))
        Column(Modifier.liftCard().padding(RangeSpace.s4), verticalArrangement = Arrangement.spacedBy(RangeSpace.s3)) {
            average?.let {
                Text(
                    stringResource(R.string.home_frequency_average, format.average(it)),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val workouts = weeks.map { pluralStringResource(R.plurals.exercise_workouts, it.workouts, it.workouts) }
            RangeColumnChart(
                values = counts,
                xLabel = { i -> weeks.getOrNull(i)?.let { format.shortDate(it.start) }.orEmpty() },
                markerLabel = { i -> weeks.getOrNull(i)?.let { format.labelled(workouts[i], format.shortDate(it.start)) }.orEmpty() },
                description = stringResource(R.string.home_frequency_description, counts.joinToString(", ")),
                modifier = Modifier.height(160.dp),
            )
        }
    }
}

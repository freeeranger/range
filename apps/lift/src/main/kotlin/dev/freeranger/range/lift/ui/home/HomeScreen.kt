package dev.freeranger.range.lift.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.freeranger.range.lift.LocalAppContainer
import dev.freeranger.range.lift.R
import dev.freeranger.range.lift.ui.common.LiftPageHeader
import dev.freeranger.range.lift.ui.common.rememberFoldOnScroll
import dev.freeranger.range.lift.ui.common.rememberLiftFormat
import dev.freeranger.range.lift.ui.common.rememberNow
import dev.freeranger.range.ui.components.RangeFloatingButton
import dev.freeranger.range.ui.icons.RangeIcons
import dev.freeranger.range.ui.theme.RangeSpace
import java.time.Instant
import java.time.temporal.TemporalAdjusters

@Composable
fun HomeRoute(
    onOpenWorkout: (Long) -> Unit,
    onOpenWorkouts: () -> Unit,
    onOpenExercises: () -> Unit,
    onOpenTemplates: (creating: Boolean) -> Unit,
    onOpenTools: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val container = LocalAppContainer.current
    val viewModel = viewModel { HomeViewModel(container.repository) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    HomeScreen(
        state = state,
        now = rememberNow(),
        actions = HomeActions(
            start = { viewModel.start(onOpenWorkout) },
            startTemplate = { viewModel.startTemplate(it, onOpenWorkout) },
            openWorkouts = onOpenWorkouts,
            openExercises = onOpenExercises,
            openTemplates = onOpenTemplates,
            openTools = onOpenTools,
            openWorkout = onOpenWorkout,
            openSettings = onOpenSettings,
        ),
    )
}

/** Everything the home screen and the workout log can ask for. */
data class HomeActions(
    /** Starts an empty workout. */
    val start: () -> Unit = {},
    val startTemplate: (templateId: Long) -> Unit = {},
    /** The workout log. */
    val openWorkouts: () -> Unit = {},
    /** The exercise library. */
    val openExercises: () -> Unit = {},
    /** The templates page, [creating] a new one straight away. */
    val openTemplates: (creating: Boolean) -> Unit = {},
    val openTools: () -> Unit = {},
    val openWorkout: (id: Long) -> Unit = {},
    val openSettings: () -> Unit = {},
)

/**
 * Where the app opens, laid out like Tasks' list: Settings at the top right, this week's numbers
 * under a large title, a card of the places Lift keeps (the workout log, exercises, templates,
 * tools), and the one main action, starting a workout, floating at the bottom. Starting offers an
 * empty workout or a template.
 */
@Composable
fun HomeScreen(
    state: HomeState,
    now: Instant,
    actions: HomeActions,
    modifier: Modifier = Modifier,
    initiallyStarting: Boolean = false,
) {
    val format = rememberLiftFormat()
    val today = now.atZone(format.zone).toLocalDate()
    var starting by rememberSaveable { mutableStateOf(initiallyStarting) }
    val fold = rememberFoldOnScroll()
    val weekStart = today.with(TemporalAdjusters.previousOrSame(format.firstDayOfWeek))

    // A surface, so text on the page takes the theme's colour.
    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().nestedScroll(fold.connection)) {
                LiftPageHeader(
                    stringResource(R.string.home_this_week),
                    subtitle = stringResource(R.string.history_week_range, format.shortDate(weekStart), format.shortDate(weekStart.plusDays(6))),
                ) {
                    IconButton(onClick = actions.openSettings) {
                        Icon(RangeIcons.Settings, contentDescription = stringResource(R.string.settings_title))
                    }
                }
                // Leaves room for the button over the end of the list.
                Dashboard(state, now, format, actions, PaddingValues(top = RangeSpace.s2, bottom = 112.dp))
            }
            val inProgress = state.inProgress
            RangeFloatingButton(
                if (inProgress != null) RangeIcons.PlayArrow else RangeIcons.FitnessCenter,
                stringResource(if (inProgress != null) R.string.workout_continue else R.string.workout_start),
                onClick = { inProgress?.let { actions.openWorkout(it.workout.id) } ?: run { starting = true } },
                expanded = fold.expanded,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = RangeSpace.s4),
            )
        }
    }

    if (starting) {
        StartSheet(state.templates.filter { it.exercises.isNotEmpty() }, actions, onDismiss = { starting = false })
    }
}

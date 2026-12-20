package dev.freeranger.range.lift.ui.exercise

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.FabPosition
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.freeranger.range.lift.LocalAppContainer
import dev.freeranger.range.lift.R
import dev.freeranger.range.lift.ui.common.LiftTopBar
import dev.freeranger.range.lift.ui.common.rememberFoldOnScroll
import dev.freeranger.range.lift.ui.home.HomeState
import dev.freeranger.range.lift.ui.home.HomeViewModel
import dev.freeranger.range.ui.components.RangeFloatingButton
import dev.freeranger.range.ui.icons.RangeIcons

@Composable
fun ExercisesRoute(onBack: () -> Unit, onOpen: (Long) -> Unit, onNew: () -> Unit) {
    val container = LocalAppContainer.current
    val viewModel = viewModel { HomeViewModel(container.repository) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    ExercisesScreen(state, onBack, onOpen, onNew)
}

/** The exercise library on its own page, as Templates is: back at the top, + New exercise floating at the bottom. */
@Composable
fun ExercisesScreen(state: HomeState, onBack: () -> Unit, onOpen: (Long) -> Unit, onNew: () -> Unit) {
    val fold = rememberFoldOnScroll()
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { LiftTopBar(onBack = onBack) },
        floatingActionButtonPosition = FabPosition.Center,
        floatingActionButton = {
            RangeFloatingButton(RangeIcons.Add, stringResource(R.string.exercise_new), onClick = onNew, expanded = fold.expanded)
        },
    ) { padding ->
        ExerciseList(
            exercises = state.exercises,
            bests = state.bests,
            onClick = { onOpen(it.id) },
            contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 104.dp),
            modifier = Modifier.fillMaxSize().nestedScroll(fold.connection),
            showEmpty = state.loaded,
            title = stringResource(R.string.tab_exercises),
        )
    }
}

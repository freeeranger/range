package dev.freeranger.range.lift.ui.tools

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.freeranger.range.lift.R
import dev.freeranger.range.lift.ui.common.LiftTitle
import dev.freeranger.range.lift.ui.common.LiftTopBar
import dev.freeranger.range.ui.components.RangeCard
import dev.freeranger.range.ui.components.RangePropertyRow
import dev.freeranger.range.ui.icons.RangeIcons
import dev.freeranger.range.ui.theme.RangeSpace

/** Every tool, each a row of a card opening its own page. */
@Composable
fun ToolsScreen(onBack: () -> Unit, onOpenRepMax: () -> Unit) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { LiftTopBar(onBack = onBack) },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding())) {
            item(key = "title") { LiftTitle(stringResource(R.string.tools_title), large = false, modifier = Modifier.padding(bottom = RangeSpace.s4)) }
            item(key = "rep max") {
                RangeCard {
                    RangePropertyRow(RangeIcons.Calculate, stringResource(R.string.rep_max_title), "", onClick = onOpenRepMax)
                }
            }
        }
    }
}

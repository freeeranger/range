package dev.freeranger.range.ui.update

import android.app.Application
import androidx.compose.runtime.Composable
import dev.freeranger.range.ui.theme.RangeAccent

/** F-Droid updates the apps itself and doesn't allow apps that do, so this build has no updater. */
object RangeUpdates {
    @Suppress("UNUSED_PARAMETER")
    fun start(application: Application, app: String, accent: RangeAccent) = Unit
}

@Composable
fun rememberRangeUpdates(): RangeUpdatesUi? = null

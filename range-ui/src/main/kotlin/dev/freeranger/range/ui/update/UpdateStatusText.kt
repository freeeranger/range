package dev.freeranger.range.ui.update

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.freeranger.range.ui.R

/** One line saying what the updater is doing, or null when there's nothing to say. */
@Composable
fun UpdateStatus.text(): String? = when (this) {
    UpdateStatus.Idle -> null
    UpdateStatus.Checking -> stringResource(R.string.range_updates_checking)
    UpdateStatus.UpToDate -> stringResource(R.string.range_updates_up_to_date)
    is UpdateStatus.Available -> stringResource(R.string.range_updates_ready, version)
    is UpdateStatus.Downloading -> stringResource(R.string.range_updates_downloading, version, percent)
    UpdateStatus.Installing -> stringResource(R.string.range_updates_installing)
    is UpdateStatus.Ahead -> stringResource(R.string.range_updates_ahead, stableVersion)
    UpdateStatus.Failed -> stringResource(R.string.range_updates_failed)
}

/** Whether a check or download is underway, so another can't be started. */
val UpdateStatus.isBusy: Boolean
    get() = this is UpdateStatus.Checking || this is UpdateStatus.Downloading || this is UpdateStatus.Installing

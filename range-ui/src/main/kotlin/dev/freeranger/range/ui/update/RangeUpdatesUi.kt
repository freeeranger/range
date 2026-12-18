package dev.freeranger.range.ui.update

/** Where updates come from: none, tagged releases, or a build of every change on main. */
enum class UpdateChannel { Off, Stable, Nightly }

/** Whether a found update waits for a tap on its notification or installs by itself. */
enum class UpdateInstall { Ask, Automatic }

/** What the updater is doing, for the status line in Settings and the update dialog. */
sealed interface UpdateStatus {
    /** Not checked since the app started, or updates are off. */
    data object Idle : UpdateStatus

    data object Checking : UpdateStatus

    data object UpToDate : UpdateStatus

    data class Available(val version: String, val changes: List<String>) : UpdateStatus

    data class Downloading(val version: String, val percent: Int) : UpdateStatus

    data object Installing : UpdateStatus

    /** On Stable after Nightly: this build is newer than the latest release, which can't install over it. */
    data class Ahead(val stableVersion: String) : UpdateStatus

    data object Failed : UpdateStatus
}

/**
 * What Settings shows and can do about updates. Builds without the updater (F-Droid's, which
 * updates apps itself) have none, and Settings leaves the section out.
 */
class RangeUpdatesUi(
    val version: String,
    val channel: UpdateChannel,
    val install: UpdateInstall,
    val status: UpdateStatus,
    val onChannelChange: (UpdateChannel) -> Unit,
    val onInstallChange: (UpdateInstall) -> Unit,
    val onCheck: () -> Unit,
    val onUpdate: () -> Unit,
)

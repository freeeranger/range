package dev.freeranger.range.ui.update

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch

/** The update settings and status for Settings, backed by [RangeUpdates]. */
@Composable
fun rememberRangeUpdates(): RangeUpdatesUi? {
    val context = LocalContext.current
    val store = remember(context) { UpdateStore(context) }
    val version = remember(context) { installedVersion(context) }
    val channel by store.channel.collectAsState(store.defaultChannel)
    val install by store.install.collectAsState(UpdateInstall.Ask)
    val status by RangeUpdates.status.collectAsState()
    val scope = rememberCoroutineScope()
    // Ask first works through a notification, so make sure the app may post one.
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    fun askForNotifications() {
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    return RangeUpdatesUi(
        version = version,
        channel = channel,
        install = install,
        status = status,
        onChannelChange = {
            scope.launch {
                store.setChannel(it)
                RangeUpdates.reset()
                if (it != UpdateChannel.Off) {
                    askForNotifications()
                    RangeUpdates.checkNow(context)
                }
            }
        },
        onInstallChange = {
            scope.launch { store.setInstall(it) }
            if (it == UpdateInstall.Ask) askForNotifications()
        },
        onCheck = { RangeUpdates.checkNow(context) },
        onUpdate = { RangeUpdates.updateNow(context) },
    )
}

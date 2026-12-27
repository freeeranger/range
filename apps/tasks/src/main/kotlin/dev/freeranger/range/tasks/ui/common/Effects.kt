package dev.freeranger.range.tasks.ui.common

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** The current time, updated on each minute, so "overdue" and "Today" stay right while the app is open. */
@Composable
fun rememberNow(): LocalDateTime {
    val now by produceState(LocalDateTime.now()) {
        while (true) {
            value = LocalDateTime.now()
            val nextMinute = value.truncatedTo(ChronoUnit.MINUTES).plusMinutes(1)
            delay(Duration.between(value, nextMinute).toMillis() + 50)
        }
    }
    return now
}

/**
 * Returns a function that asks for notification permission if the app doesn't have it yet.
 * Called when a task that will remind is saved, so the request comes with an obvious reason. Use it
 * from a whole page, never a sheet: the answer goes back to whatever asked, which must still be there.
 */
@Composable
fun rememberNotificationPermissionRequest(): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    return remember(context, launcher) {
        { if (!context.canNotify) launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }
    }
}

/**
 * Asks for notification permission once per launch while [hasReminders] and it has never been
 * answered: after restoring a backup or moving to a new phone, tasks would otherwise stay silent.
 * Someone who said no is left alone.
 */
@Composable
fun AskToNotifyOnLaunch(hasReminders: Boolean) {
    val ask = rememberNotificationPermissionRequest()
    val activity = LocalActivity.current
    var asked by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(hasReminders) {
        if (!hasReminders || asked) return@LaunchedEffect
        asked = true
        if (activity?.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) == false) ask()
    }
}

private val Context.canNotify: Boolean
    get() = ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

package dev.freeranger.range.ui.update

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import dev.freeranger.range.ui.theme.RangeAccent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File

/**
 * Keeps a GitHub build up to date from the repository's releases: Stable follows tagged
 * releases, Nightly the build of every change on main. It checks when the app starts (if it
 * hasn't in a while) and once a day in the background, then notifies, or with Automatic
 * installs, through Android's own installer.
 */
object RangeUpdates {
    internal lateinit var app: String
        private set
    internal lateinit var accent: RangeAccent
        private set

    /** Outlives screens, so a download started from Settings carries on after leaving it. */
    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _status = MutableStateFlow<UpdateStatus>(UpdateStatus.Idle)
    internal val status: StateFlow<UpdateStatus> = _status.asStateFlow()

    /** The update found by the last check, if any. */
    private var found: UpdateManifest? = null
    private var running: Job? = null
    private var resumed = 0

    /** Whether one of the app's screens is showing, so the installer's prompt can open straight away. */
    internal val inForeground: Boolean get() = resumed > 0

    /** Call from Application.onCreate. [app] is the app's folder name, which its releases are tagged with. */
    fun start(application: Application, app: String, accent: RangeAccent) {
        this.app = app
        this.accent = accent
        application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: Activity) {
                resumed++
            }

            override fun onActivityPaused(activity: Activity) {
                resumed--
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
        UpdateNotifications.createChannel(application)
        UpdateJobService.schedule(application)
    }

    /** Checks now, from Settings. */
    internal fun checkNow(context: Context) {
        if (running?.isActive == true) return
        running = scope.launch { check(context.applicationContext) }
    }

    /** Downloads and installs the update found, checking first if there isn't one yet. */
    internal fun updateNow(context: Context) {
        if (running?.isActive == true) return
        running = scope.launch {
            val manifest = found ?: check(context.applicationContext) ?: return@launch
            install(context.applicationContext, manifest)
        }
    }

    /** Forgets what the last check found, when the channel changes. */
    internal fun reset() {
        found = null
        _status.value = UpdateStatus.Idle
    }

    /**
     * The background check: on Automatic, installs what it finds; on Ask first, announces it
     * once with a notification whose tap installs it.
     */
    internal suspend fun checkInBackground(context: Context) {
        val store = UpdateStore(context)
        if (store.channel.first() == UpdateChannel.Off || running?.isActive == true) return
        val manifest = check(context) ?: return
        if (store.install.first() == UpdateInstall.Automatic) {
            install(context, manifest)
        } else if (store.notified() < manifest.versionCode) {
            store.setNotified(manifest.versionCode)
            UpdateNotifications.ready(context, manifest.versionName, manifest.changesSince(installedCode(context)))
        }
    }

    /** Whether it's been long enough since the last check to check again on launch. */
    internal suspend fun isStale(context: Context): Boolean =
        System.currentTimeMillis() - UpdateStore(context).lastCheck() > STALE_AFTER_MS

    /** Looks for a newer build on the chosen channel and returns it, or null if there's none. */
    private suspend fun check(context: Context): UpdateManifest? {
        val store = UpdateStore(context)
        val channel = store.channel.first()
        if (channel == UpdateChannel.Off) {
            reset()
            return null
        }
        _status.value = UpdateStatus.Checking
        val manifest = runCatching { UpdateSource.latest(app, channel) }.getOrElse {
            _status.value = UpdateStatus.Failed
            return null
        }
        store.setLastCheck(System.currentTimeMillis())
        val installed = installedCode(context)
        found = manifest?.takeIf { it.versionCode > installed }
        _status.value = when {
            manifest == null -> UpdateStatus.UpToDate
            manifest.versionCode > installed -> UpdateStatus.Available(manifest.versionName, manifest.changesSince(installed))
            // Android won't install an older version over a newer one.
            manifest.versionCode < installed && channel == UpdateChannel.Stable -> UpdateStatus.Ahead(manifest.versionName)
            else -> UpdateStatus.UpToDate
        }
        return found
    }

    private suspend fun install(context: Context, manifest: UpdateManifest) {
        val apk = File(context.cacheDir, "updates/$app-${manifest.versionCode}.apk")
        val downloaded = runCatching {
            UpdateSource.download(manifest, apk) { _status.value = UpdateStatus.Downloading(manifest.versionName, it) }
        }
        if (downloaded.isFailure) {
            _status.value = UpdateStatus.Failed
            return
        }
        _status.value = UpdateStatus.Installing
        runCatching { UpdateInstaller.install(context, apk) }.onFailure { installFailed() }
    }

    /** The installer gave up or was cancelled: offer the update again. */
    internal fun installFailed() {
        _status.value = found?.let { UpdateStatus.Available(it.versionName, emptyList()) } ?: UpdateStatus.Failed
    }

    private const val STALE_AFTER_MS = 6 * 60 * 60 * 1000L
}

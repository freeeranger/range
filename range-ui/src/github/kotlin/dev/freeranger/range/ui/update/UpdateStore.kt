package dev.freeranger.range.ui.update

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.rangeUpdates by preferencesDataStore(name = "range_updates")

/** The update settings and the updater's own bookkeeping, per app. */
internal class UpdateStore(context: Context) {
    private val store = context.applicationContext.rangeUpdates

    /** Until one is picked: the channel this build came from, so a nightly keeps getting nightlies. */
    val defaultChannel: UpdateChannel = if (installedVersion(context).contains("nightly")) UpdateChannel.Nightly else UpdateChannel.Stable

    val channel: Flow<UpdateChannel> = store.data.map { prefs ->
        prefs[CHANNEL]?.let { name -> UpdateChannel.entries.firstOrNull { it.name == name } } ?: defaultChannel
    }

    val install: Flow<UpdateInstall> = store.data.map { prefs ->
        prefs[INSTALL]?.let { name -> UpdateInstall.entries.firstOrNull { it.name == name } } ?: UpdateInstall.Ask
    }

    suspend fun setChannel(channel: UpdateChannel) = store.edit { it[CHANNEL] = channel.name }

    suspend fun setInstall(install: UpdateInstall) = store.edit { it[INSTALL] = install.name }

    suspend fun lastCheck(): Long = store.data.first()[LAST_CHECK] ?: 0L

    suspend fun setLastCheck(at: Long) = store.edit { it[LAST_CHECK] = at }

    /** The version last announced in a notification, so each one is announced once. */
    suspend fun notified(): Long = store.data.first()[NOTIFIED] ?: 0L

    suspend fun setNotified(versionCode: Long) = store.edit { it[NOTIFIED] = versionCode }

    private companion object {
        val CHANNEL = stringPreferencesKey("channel")
        val INSTALL = stringPreferencesKey("install")
        val LAST_CHECK = longPreferencesKey("last_check")
        val NOTIFIED = longPreferencesKey("notified")
    }
}

internal fun installedVersion(context: Context): String =
    context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()

internal fun installedCode(context: Context): Long =
    context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode

package com.jay.glossy.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okio.IOException
import okio.Path.Companion.toPath

/**
 * Platform-dependent location of the shared settings file.
 *
 * Android keeps the existing `filesDir/datastore/settings.preferences_pb` path
 * so current installs keep their preferences. Desktop and iOS store the same
 * format under their own application data directory.
 */
expect object GlossySettingsPlatform {
    fun settingsFilePath(): String
}

/**
 * Process-wide DataStore used by every platform. The file format is the
 * standard Preferences protobuf store, so the Android app and the desktop/iOS
 * targets read and write the same keys.
 */
object GlossyDataStore {
    /** Receives write failures instead of crashing the caller. */
    var errorReporter: ((Throwable) -> Unit)? = null

    private val store: DataStore<Preferences> by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        PreferenceDataStoreFactory.createWithPath(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
            produceFile = { GlossySettingsPlatform.settingsFilePath().toPath() },
        )
    }

    val dataStore: DataStore<Preferences>
        get() = store

    suspend fun edit(transform: suspend (MutablePreferences) -> Unit): Boolean =
        try {
            dataStore.edit(transform)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            errorReporter?.invoke(e)
            false
        } catch (e: Exception) {
            errorReporter?.invoke(e)
            false
        }
}

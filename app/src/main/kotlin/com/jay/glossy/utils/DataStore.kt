/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.utils

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import com.jay.glossy.extensions.toEnum
import com.jay.glossy.settings.GlossyDataStore
import kotlin.properties.ReadOnlyProperty

/**
 * Android view of the shared KMP settings store. The actual DataStore creation,
 * reading, writing and Compose preference helpers live in `:shared`; this
 * property only keeps the existing `context.dataStore` call sites working.
 */
val Context.dataStore: DataStore<Preferences>
    get() = GlossyDataStore.dataStore

suspend fun Context.safeDataStoreEdit(
    transform: suspend (MutablePreferences) -> Unit,
): Boolean = GlossyDataStore.edit(transform)

fun <T> preference(
    context: Context,
    key: Preferences.Key<T>,
    defaultValue: T,
) = ReadOnlyProperty<Any?, T> { _, _ -> context.dataStore[key] ?: defaultValue }

inline fun <reified T : Enum<T>> enumPreference(
    context: Context,
    key: Preferences.Key<String>,
    defaultValue: T,
) = ReadOnlyProperty<Any?, T> { _, _ -> context.dataStore[key].toEnum(defaultValue) }

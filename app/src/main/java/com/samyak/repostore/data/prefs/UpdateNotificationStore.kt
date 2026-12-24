package com.samyak.repostore.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import java.util.Collections
import java.util.WeakHashMap

private val Context.updateNotifiedDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "update_notified_store",
    produceMigrations = { context ->
        listOf(SharedPreferencesMigration(context, UpdateNotificationStore.LEGACY_PREFS_NAME))
    }
)

/**
 * Tracks the last release tag notified per installed package to deduplicate background update alerts,
 * as well as the user-configured background update check schedule.
 */
class UpdateNotificationStore(
    private val dataStore: DataStore<Preferences>
) {
    val intervalHoursFlow: Flow<Int> = dataStore.data.map { prefs ->
        normalizeIntervalHours(prefs[KEY_CHECK_INTERVAL_HOURS] ?: DEFAULT_INTERVAL_HOURS)
    }

    suspend fun getIntervalHours(): Int = intervalHoursFlow.first()

    fun getIntervalHoursBlocking(): Int = runBlocking { getIntervalHours() }

    suspend fun setIntervalHours(hours: Int) {
        val valid = normalizeIntervalHours(hours)
        dataStore.edit { it[KEY_CHECK_INTERVAL_HOURS] = valid }
    }

    suspend fun getLastNotifiedTag(packageName: String): String? {
        val prefs = dataStore.data.first()
        return prefs[stringPreferencesKey(packageName)]
    }

    suspend fun setLastNotifiedTag(packageName: String, tagName: String) {
        dataStore.edit { it[stringPreferencesKey(packageName)] = tagName }
    }

    suspend fun clearPackage(packageName: String) {
        dataStore.edit { it.remove(stringPreferencesKey(packageName)) }
    }

    companion object {
        const val LEGACY_PREFS_NAME = "update_notified_tags"

        const val INTERVAL_DISABLED = 0
        const val INTERVAL_6_HOURS = 6
        const val INTERVAL_12_HOURS = 12
        const val INTERVAL_24_HOURS = 24
        const val INTERVAL_WEEKLY = 168
        const val DEFAULT_INTERVAL_HOURS = INTERVAL_6_HOURS

        val SUPPORTED_INTERVALS: List<Int> = listOf(
            INTERVAL_DISABLED,
            INTERVAL_6_HOURS,
            INTERVAL_12_HOURS,
            INTERVAL_24_HOURS,
            INTERVAL_WEEKLY
        )

        private val KEY_CHECK_INTERVAL_HOURS = intPreferencesKey("check_interval_hours")

        fun normalizeIntervalHours(hours: Int): Int {
            return if (hours in SUPPORTED_INTERVALS) hours else DEFAULT_INTERVAL_HOURS
        }

        private val instances = Collections.synchronizedMap(WeakHashMap<Context, UpdateNotificationStore>())

        fun getInstance(context: Context): UpdateNotificationStore {
            val appContext = context.applicationContext ?: context
            return synchronized(instances) {
                instances.getOrPut(appContext) {
                    UpdateNotificationStore(appContext.updateNotifiedDataStore)
                }
            }
        }
    }
}

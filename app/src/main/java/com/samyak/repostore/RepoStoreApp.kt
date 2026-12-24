package com.samyak.repostore

import android.app.Application
import android.util.Log
import androidx.work.Configuration
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.samyak.repostore.data.auth.GitHubAuth
import com.samyak.repostore.data.auth.SecureTokenStorage
import com.samyak.repostore.di.AppContainer
import com.samyak.repostore.worker.UpdateCheckWorker
import java.util.concurrent.TimeUnit

class RepoStoreApp : Application(), Configuration.Provider {

    companion object {
        private const val TAG = "RepoStoreApp"
        internal const val UPDATE_CHECK_WORK = "periodic_update_check"
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setMinimumLoggingLevel(Log.INFO)
            .build()

    val container: AppContainer by lazy { AppContainer(this) }

    val database get() = container.database
    val cachedRepoDao get() = container.cachedRepoDao
    val repository get() = container.repository
    val favoriteAppDao get() = container.favoriteAppDao
    val installedAppMappingDao get() = container.installedAppMappingDao

    override fun onCreate() {
        super.onCreate()

        // Apply saved theme preference from DataStore
        container.themeSettingsStore.applySavedTheme()

        // Initialize networking (Retrofit + OkHttp cache)
        container.initNetworking()

        // Schedule (or cancel) periodic background checks according to saved user preference
        applyUpdateCheckSchedule(replaceExisting = false)
    }

    /**
     * Apply the user's background update check interval (0 = disabled / manual only).
     */
    fun applyUpdateCheckSchedule(
        intervalHours: Int = container.updateNotificationStore.getIntervalHoursBlocking(),
        replaceExisting: Boolean = true
    ) {
        try {
            if (!WorkManager.isInitialized()) {
                WorkManager.initialize(this, workManagerConfiguration)
            }
            val workManager = WorkManager.getInstance(this)
            val normalized = com.samyak.repostore.data.prefs.UpdateNotificationStore
                .normalizeIntervalHours(intervalHours)

            if (normalized <= 0) {
                workManager.cancelUniqueWork(UPDATE_CHECK_WORK)
                return
            }

            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(normalized.toLong(), TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()

            val policy = if (replaceExisting) {
                ExistingPeriodicWorkPolicy.UPDATE
            } else {
                ExistingPeriodicWorkPolicy.KEEP
            }

            workManager.enqueueUniquePeriodicWork(UPDATE_CHECK_WORK, policy, request)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to schedule background update checks", e)
        }
    }

    fun getStoredToken(): String? {
        return GitHubAuth.getToken(this)
    }

    fun setGitHubToken(token: String?) {
        if (token.isNullOrBlank()) {
            SecureTokenStorage.signOut(this)
        } else {
            SecureTokenStorage.saveToken(this, token)
        }
        container.refreshAuth()
    }

    fun refreshAuth() {
        container.refreshAuth()
    }
}

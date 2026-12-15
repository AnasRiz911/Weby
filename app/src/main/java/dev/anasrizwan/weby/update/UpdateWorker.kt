package dev.anasrizwan.weby.update

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.anasrizwan.weby.BuildConfig
import dev.anasrizwan.weby.core.Prefs
import dev.anasrizwan.weby.service.Notifs
import java.util.concurrent.TimeUnit

/** Every 6 hours: if a newer release exists, notify the user once per version. */
class UpdateWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        return try {
            val info = UpdateController.latest()
            if (info != null && info.versionCode > BuildConfig.VERSION_CODE && Prefs.lastNotifiedUpdate < info.versionCode) {
                Notifs.updateAvailable(applicationContext, info)
                Prefs.lastNotifiedUpdate = info.versionCode
            }
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        fun schedule(ctx: Context) {
            val request = PeriodicWorkRequestBuilder<UpdateWorker>(6, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(
                "weby-update-check", ExistingPeriodicWorkPolicy.KEEP, request,
            )
        }
    }
}

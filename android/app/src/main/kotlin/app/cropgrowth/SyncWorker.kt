package app.cropgrowth

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * Sends waiting work with the app closed. Android runs it once the phone has a network,
 * even after the officer has put the phone away, and tries again later if anything is left.
 */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val graph = AppGraph.get(applicationContext)
        if (!graph.session.signedIn.value || graph.store.pendingCount() == 0) return Result.success()
        graph.sync.sync()
        return when {
            graph.store.pendingCount() == 0 -> Result.success()
            runAttemptCount >= MAX_TRIES -> Result.failure()     // stop nagging; the next save or app open tries again
            else -> Result.retry()
        }
    }

    companion object {
        private const val MAX_TRIES = 8
        /** Safe to call often: if a job is already waiting, this does nothing. */
        fun schedule(context: Context) {
            val request = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork("sync", ExistingWorkPolicy.KEEP, request)
        }
    }
}

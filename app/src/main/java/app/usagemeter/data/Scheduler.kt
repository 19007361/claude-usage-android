package app.usagemeter.data

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/** Background refresh. Android does not allow periodic work more often than every 15 minutes. */
object Scheduler {
    private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    fun schedule(context: Context, minutes: Int, replace: Boolean = false) {
        val request = PeriodicWorkRequestBuilder<UsageWorker>(minutes.coerceAtLeast(15).toLong(), TimeUnit.MINUTES)
            .setConstraints(online)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "usage_periodic",
            if (replace) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    fun runOnce(context: Context) {
        val request = OneTimeWorkRequestBuilder<UsageWorker>().setConstraints(online).build()
        WorkManager.getInstance(context).enqueueUniqueWork("usage_once", ExistingWorkPolicy.REPLACE, request)
    }
}

class UsageWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val repo = UsageRepository.get(applicationContext)
        if (repo.state.value.signedIn) repo.refresh(force = true)
        return Result.success()
    }
}

package com.example.data

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.firebase.configureAppCheck
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import java.util.concurrent.TimeUnit

private const val WORKER_TAG = "AutonomousSyncWorker"
private const val UNIQUE_PERIODIC_WORK_NAME = "isosync_autonomous_30m_sync"

object AutonomousSyncScheduler {

    fun schedulePeriodicSync(context: Context, enabled: Boolean) {
        val workManager = WorkManager.getInstance(context.applicationContext)
        if (!enabled) {
            workManager.cancelUniqueWork(UNIQUE_PERIODIC_WORK_NAME)
            Log.d(WORKER_TAG, "Cancelled 30-minute autonomous sync work.")
            return
        }

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .setRequiresBatteryNotLow(true)
            .build()

        val request = PeriodicWorkRequestBuilder<AutonomousSyncWorker>(
            repeatInterval = 30L,
            repeatIntervalTimeUnit = TimeUnit.MINUTES
        )
            .setConstraints(constraints)
            .build()

        workManager.enqueueUniquePeriodicWork(
            UNIQUE_PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
        Log.d(WORKER_TAG, "Scheduled 30-minute periodic autonomous sync work.")
    }
}

class AutonomousSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        configureAppCheck(applicationContext, null)
        val store = WatchedFolderStore(applicationContext)
        val localState = store.getSnapshot()
        if (!localState.engineEnabled) {
            return Result.success()
        }
        if (Firebase.auth.currentUser == null) {
            Log.d(WORKER_TAG, "No authenticated session; skipping background sweep.")
            return Result.success()
        }
        if (localState.watchedFolders.isEmpty()) {
            return Result.success()
        }

        val orchestrator = AutonomousPipelineOrchestrator(
            context = applicationContext,
            repository = IsoSyncRepository(applicationContext),
            aiService = IsomorphicAiService(),
            folderStore = store
        )

        val sweepResult = orchestrator.runSweep(
            triggerLabel = "30m Background Sweep",
            forceIntelligenceRefresh = false
        )
        return sweepResult.fold(
            onSuccess = { outcome ->
                Log.d(WORKER_TAG, "Background sweep completed: ${outcome.summary}")
                Result.success()
            },
            onFailure = { err ->
                Log.w(WORKER_TAG, "Background sweep encountered error: ${err.message}")
                if (runAttemptCount < 2) Result.retry() else Result.success()
            }
        )
    }
}

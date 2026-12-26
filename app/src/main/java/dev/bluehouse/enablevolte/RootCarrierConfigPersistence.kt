package dev.bluehouse.enablevolte

import dev.bluehouse.enablevolte.builtin.BuiltInStartWorker
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** Reapplies every saved per-SIM profile through whichever privilege mode is active. */
internal object CarrierConfigPersistence {
    fun reapplyAll(context: Context): Boolean {
        val ready = when (PrivilegeManager.activeMode) {
            PrivilegeMode.ROOT -> PrivilegeManager.isRootReady()
            PrivilegeMode.SHIZUKU -> ShizukuBootReapply.isEnabled(context) && checkShizukuGrantedQuietly()
        }
        if (!ready) return false
        val carrierModer = CarrierModer(context)
        return carrierModer.subscriptions
            .filter { RootCarrierConfigStore(context).hasProfile(it.subscriptionId) }
            // Every SIM gets its turn: one that refuses must not cost the other its settings.
            .map { sim ->
                runCatching { SubscriptionModer(context, sim.subscriptionId).reapplyPersistedCarrierConfig() }
                    .onFailure { android.util.Log.w("CarrierConfigPersistence", "Reapply failed for one SIM", it) }
                    .getOrDefault(false)
            }
            .all { it }
    }

    /** Unlike checkShizukuPermission, never raises a permission prompt from the background. */
    private fun checkShizukuGrantedQuietly(): Boolean =
        runCatching {
            rikka.shizuku.Shizuku.pingBinder() &&
                rikka.shizuku.Shizuku.checkSelfPermission() == android.content.pm.PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
}

internal object RootCarrierConfigPersistence {
    fun reapplyAll(context: Context): Boolean =
        PrivilegeManager.activeMode == PrivilegeMode.ROOT && CarrierConfigPersistence.reapplyAll(context)

    fun schedule(context: Context, delaySeconds: Long) {
        if (PrivilegeManager.selectedMode(context) != PrivilegeMode.ROOT) return
        val request = OneTimeWorkRequestBuilder<RootCarrierConfigPersistenceWorker>()
            .setInitialDelay(delaySeconds, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    private const val WORK_NAME = "root_carrier_config_persistence"
}

class RootCarrierConfigPersistenceWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : Worker(appContext, workerParams) {
    override fun doWork(): Result {
        if (PrivilegeManager.selectedMode(applicationContext) != PrivilegeMode.ROOT) return Result.success()
        // Runs without HomeActivity, which is where the exemptions are normally added;
        // without them the hidden telephony interfaces fail to load at boot.
        HiddenApiAccess.ensure()
        PrivilegeManager.activate(applicationContext, PrivilegeMode.ROOT)

        val completed = CountDownLatch(1)
        val connected = AtomicBoolean(false)
        val applied = AtomicBoolean(false)
        PrivilegeManager.connectRoot(applicationContext, reapplyPersistedConfig = false) { ready, _ ->
            connected.set(ready)
            completed.countDown()
        }
        if (!completed.await(60, TimeUnit.SECONDS)) return Result.retry()
        if (connected.get()) {
            // Not in the callback: that runs on the main thread.
            applied.set(RootCarrierConfigPersistence.reapplyAll(applicationContext))
            ImsStatusBarController.apply(applicationContext)
        }
        return if (applied.get()) Result.success() else if (runAttemptCount < 2) Result.retry() else Result.failure()
    }
}

class RootCarrierConfigBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        NewYearGreeting.update(context)
        // Android lets a restart or an update start this service; a worker later on may not.
        if (ImsStatusBarController.isShellEnabled(context)) ImsStatusService.start(context.applicationContext)
        val delay = if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) 3L else 20L
        RootCarrierConfigPersistence.schedule(context.applicationContext, delay)
        ShizukuBootReapply.schedule(context.applicationContext, delay)
        BuiltInStartWorker.schedule(context.applicationContext, delay)
    }
}

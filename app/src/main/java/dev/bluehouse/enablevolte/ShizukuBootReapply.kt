package dev.bluehouse.enablevolte

import dev.bluehouse.enablevolte.builtin.BuiltInAccess
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import rikka.shizuku.Shizuku
import java.util.concurrent.TimeUnit

/**
 * "Reapply after reboot" for Shizuku mode (issue #6), on unless the user turns it off.
 *
 * Shizuku overrides are session-only: the platform drops them on reboot. VoLTE
 * itself is kept by the subscription database (see [SubscriptionModer.setVoLteOptIn]);
 * everything else, such as VoNR, Wi-Fi calling and the LTE+ icon, needs this. With
 * it on, SIM Config changes are saved per SIM exactly as Root mode saves
 * them, and a worker reapplies them once Shizuku comes back after boot. Shizuku
 * (or a fork that starts on boot) has to be running; the worker waits for it
 * with backoff rather than failing on the first try.
 */
object ShizukuBootReapply {
    private const val PREFS = "pixel_ims_boot"
    private const val KEY = "shizuku_reapply_on_boot"
    private const val KEY_LAST_BOOT = "shizuku_last_reapplied_boot"
    private const val WORK_NAME = "shizuku_carrier_config_reapply"

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, enabled).apply()
    }

    /**
     * Applies the saved profiles once per boot. The worker gives up after about ten minutes, and
     * on most unrooted phones Shizuku is started by hand later than that, so opening the app has
     * to do it too. Blocking: call it off the main thread.
     */
    @Synchronized
    fun reapplyOncePerBoot(context: Context): Boolean {
        if (appliedThisBoot(context)) return true
        val applied = CarrierConfigPersistence.reapplyAll(context)
        if (applied) context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_LAST_BOOT, bootCount(context)).apply()
        return applied
    }

    private fun bootCount(context: Context) = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)

    private fun appliedThisBoot(context: Context): Boolean {
        val boot = bootCount(context)
        return boot >= 0 && context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_LAST_BOOT, -1) == boot
    }

    /** Whether saved settings are waiting to be applied after the last restart. */
    fun isPending(context: Context): Boolean =
        isEnabled(context) && !appliedThisBoot(context) && RootCarrierConfigStore(context).hasAnyProfile()

    fun schedule(context: Context, delaySeconds: Long) {
        if (PrivilegeManager.selectedMode(context) != PrivilegeMode.SHIZUKU || !isEnabled(context)) return
        // The built-in helper's own worker reapplies once it has started the helper.
        if (BuiltInAccess.isSelected(context)) return
        val request = OneTimeWorkRequestBuilder<ShizukuReapplyWorker>()
            .setInitialDelay(delaySeconds, TimeUnit.SECONDS)
            .setBackoffCriteria(BackoffPolicy.LINEAR, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
    }
}

class ShizukuReapplyWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : Worker(appContext, workerParams) {
    override fun doWork(): Result {
        val context = applicationContext
        if (PrivilegeManager.selectedMode(context) != PrivilegeMode.SHIZUKU || !ShizukuBootReapply.isEnabled(context)) {
            return Result.success()
        }
        // This runs without HomeActivity, which is where the exemptions are normally added.
        HiddenApiAccess.ensure()
        PrivilegeManager.activate(context, PrivilegeMode.SHIZUKU)

        // Shizuku may still be starting; about ten minutes of linear backoff covers a slow boot.
        if (!Shizuku.pingBinder()) {
            return if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()
        }
        if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) return Result.failure()

        val applied = runCatching { ShizukuBootReapply.reapplyOncePerBoot(context) }
            .onFailure { Log.w(TAG, "Unable to reapply the saved Shizuku SIM profile", it) }
            .getOrDefault(false)
        return when {
            applied -> Result.success()
            runAttemptCount < MAX_ATTEMPTS -> Result.retry()
            else -> Result.failure()
        }
    }

    private companion object {
        const val TAG = "ShizukuReapplyWorker"
        const val MAX_ATTEMPTS = 6
    }
}

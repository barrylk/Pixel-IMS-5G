package dev.bluehouse.enablevolte.builtin

import android.app.ActivityManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import dev.bluehouse.enablevolte.HiddenApiAccess
import dev.bluehouse.enablevolte.HomeActivity
import dev.bluehouse.enablevolte.PrivilegeManager
import dev.bluehouse.enablevolte.PrivilegeMode
import dev.bluehouse.enablevolte.R
import dev.bluehouse.enablevolte.ShizukuBootReapply
import java.util.concurrent.TimeUnit

/** Starts the built-in helper after a reboot or update, once Wi-Fi is there, and reapplies the saved settings. */
class BuiltInStartWorker(
    appContext: Context,
    params: WorkerParameters,
) : Worker(appContext, params) {
    override fun doWork(): Result {
        val context = applicationContext
        if (!wanted(context)) return Result.success()
        HiddenApiAccess.ensure()
        PrivilegeManager.activate(context, PrivilegeMode.SHIZUKU)
        if (!BuiltInAccess.ensureRunning(context)) {
            if (!BuiltInAccess.canSwitchDebugging(context)) {
                if (ShizukuBootReapply.isPending(context)) remind(context)
                return Result.success()
            }
            return if (runAttemptCount < MAX_ATTEMPTS && BuiltInAccess.isPaired(context)) Result.retry() else Result.success()
        }
        runCatching { ShizukuBootReapply.reapplyOncePerBoot(context) }
            .onFailure { Log.w("BuiltInStartWorker", "Unable to reapply the saved settings", it) }
        // Nothing needs the helper now unless the user has the app open.
        val process = ActivityManager.RunningAppProcessInfo().also(ActivityManager::getMyMemoryState)
        if (process.importance > ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE) BuiltInAccess.restoreDebugging(context)
        return Result.success()
    }

    /** After a restart on Android 18: the settings other than VoLTE come back only with the user's help. */
    private fun remind(context: Context) {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Settings to restore after a restart", NotificationManager.IMPORTANCE_LOW),
        )
        val text = "VoLTE is still on. To bring back your other settings, such as VoNR and the LTE+ icon, " +
            "turn on Wireless debugging and open Pixel IMS 5G."
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Restore your 5G settings")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    context,
                    0,
                    Intent(context, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            .build()
        runCatching { manager.notify(REMINDER_ID, notification) }
            .onFailure { Log.w("BuiltInStartWorker", "Unable to show the reminder", it) }
    }

    companion object {
        private const val CHANNEL = "builtin_restore"
        private const val REMINDER_ID = 7303
        private const val WORK = "builtin_helper_start"
        private const val MAX_ATTEMPTS = 8

        private fun wanted(context: Context) =
            PrivilegeManager.selectedMode(context) == PrivilegeMode.SHIZUKU && BuiltInAccess.isSelected(context) && BuiltInAccess.isPaired(context)

        fun schedule(context: Context, delaySeconds: Long) {
            if (!wanted(context)) return
            val request = OneTimeWorkRequestBuilder<BuiltInStartWorker>()
                .setInitialDelay(delaySeconds, TimeUnit.SECONDS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.LINEAR, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK, ExistingWorkPolicy.REPLACE, request)
        }
    }
}

package dev.bluehouse.enablevolte

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.ServiceManager
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.android.internal.statusbar.IStatusBarService
import dev.bluehouse.enablevolte.builtin.BuiltInAccess
import rikka.shizuku.ShizukuBinderWrapper
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/**
 * Keeps the VoLTE and VoWiFi icons right without root, also after the app is swiped away.
 *
 * It holds no screens and no caches: Android 18 limits the memory of background processes, this
 * kind of service included. The notification always tells the live state, even while the helper is
 * away and the icons cannot be changed.
 */
class ImsStatusService : Service() {
    private var worker: ScheduledExecutorService? = null
    private var subscriptionIds = intArrayOf()
    private var lastSimRead = 0L
    private var lastHelperTry = 0L
    private var lastText: String? = null

    private val icons by lazy {
        ImsStatusIcons(packageName) {
            val direct = ServiceManager.getService(Context.STATUS_BAR_SERVICE) ?: error("Status-bar service is unavailable")
            IStatusBarService.Stub.asInterface(ShizukuBinderWrapper(direct))
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Android expects the notification within seconds of every start, even one that is refused.
        val started = runCatching { showForeground(lastText ?: "Checking…") }
            .onFailure { Log.w(TAG, "Android did not let the status service start", it) }
            .isSuccess
        if (!started || !ImsStatusBarController.isShellEnabled(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (worker == null) {
            HiddenApiAccess.ensure()
            PrivilegeManager.activate(applicationContext, PrivilegeMode.SHIZUKU)
            worker = Executors.newSingleThreadScheduledExecutor().apply {
                scheduleWithFixedDelay(::tick, 0, POLL_SECONDS, TimeUnit.SECONDS)
            }
        }
        return START_STICKY
    }

    /** Never throws: an exception would silently end the schedule. */
    private fun tick() {
        runCatching {
            // Nobody sees the icons with the screen off.
            if (getSystemService(PowerManager::class.java)?.isInteractive == false) return
            val connected = PrivilegeManager.isAccessReady() || tryHelper()
            if (connected) readSims()
            if (subscriptionIds.isEmpty()) {
                notifyText(if (connected) "No active SIM" else NOT_CONNECTED)
                return
            }
            val state = ImsRegistrationReader.read(subscriptionIds)
            if (state == null) {
                notifyText("The phone service did not answer. Trying again.")
                return
            }
            if (connected) icons.show(state)
            val now = if (state.volte || state.voWifi) "${state.label} on" else "Not registered for VoLTE or VoWiFi"
            notifyText(if (connected) now else "$now. $NOT_CONNECTED")
        }.onFailure { Log.w(TAG, "Status update failed", it) }
    }

    private fun readSims() {
        val now = SystemClock.elapsedRealtime()
        if (subscriptionIds.isNotEmpty() && now - lastSimRead < SIM_INTERVAL_MS) return
        runCatching { CarrierModer(applicationContext).subscriptions.map { it.subscriptionId }.toIntArray() }
            .onSuccess {
                subscriptionIds = it
                lastSimRead = now
            }
            .onFailure { Log.w(TAG, "The SIMs could not be read", it) }
    }

    /** Brings the built-in helper back, for example after Wi-Fi returned. Shizuku comes back by itself. */
    private fun tryHelper(): Boolean {
        if (!BuiltInAccess.isSelected(this)) return false
        val now = SystemClock.elapsedRealtime()
        if (lastHelperTry != 0L && now - lastHelperTry < HELPER_RETRY_MS) return false
        lastHelperTry = now
        return BuiltInAccess.ensureRunning(applicationContext)
    }

    private fun notifyText(text: String) {
        if (text == lastText) return
        lastText = text
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(text))
    }

    private fun showForeground(text: String) {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "VoLTE and VoWiFi status", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Shown while the app keeps the VoLTE and VoWiFi icons in the status bar"
                setShowBadge(false)
            },
        )
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(text), type)
    }

    private fun notification(text: String): Notification = NotificationCompat.Builder(this, CHANNEL)
        .setSmallIcon(R.drawable.ic_launcher_foreground)
        .setContentTitle("Calling status")
        .setContentText(text)
        .setStyle(NotificationCompat.BigTextStyle().bigText(text))
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setShowWhen(false)
        .setSilent(true)
        .setContentIntent(
            PendingIntent.getActivity(this, 0, Intent(this, HomeActivity::class.java), PendingIntent.FLAG_IMMUTABLE),
        )
        .build()

    override fun onDestroy() {
        val running = worker
        worker = null
        running?.shutdownNow()
        // On another thread: this is the main one, and the call goes through the helper.
        if (running != null && PrivilegeManager.isAccessReady()) {
            Thread {
                runCatching { running.awaitTermination(5, TimeUnit.SECONDS) }
                runCatching { icons.clear() }.onFailure { Log.w(TAG, "Unable to remove the icons", it) }
            }.start()
        }
        super.onDestroy()
    }

    companion object {
        private const val TAG = "ImsStatusService"
        private const val CHANNEL = "ims_status"
        private const val NOTIFICATION_ID = 7304
        private const val POLL_SECONDS = 4L
        private const val SIM_INTERVAL_MS = 60_000L
        private const val HELPER_RETRY_MS = 5 * 60_000L
        private const val NOT_CONNECTED = "Access is not connected, so the status-bar icon may be out of date. Open the app to connect."

        /** Allowed with the app open, after a restart and after an update. */
        fun start(context: Context) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, ImsStatusService::class.java)) }
                .onFailure { Log.w(TAG, "Android did not let the status service start from here", it) }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ImsStatusService::class.java))
        }
    }
}

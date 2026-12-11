package dev.bluehouse.enablevolte.builtin

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import dev.bluehouse.enablevolte.HomeActivity
import dev.bluehouse.enablevolte.R
import java.net.NetworkInterface
import kotlin.concurrent.thread

/**
 * Waits, while the user is in Settings, for the "Pair device with pairing code" dialog, then takes
 * the code through a notification: the dialog closes as soon as Settings is left, so the code
 * cannot be typed into the app itself.
 */
class BuiltInPairingService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private var nsd: NsdManager? = null
    private var listener: NsdManager.DiscoveryListener? = null

    @Volatile
    private var busy = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val code = intent?.let(RemoteInput::getResultsFromIntent)?.getCharSequence(KEY_CODE)?.filter { it.isDigit() }?.toString()
        when {
            intent?.action == ACTION_STOP -> {
                BuiltInAccess.report(BuiltInPhase.IDLE)
                finish()
            }
            code != null -> submit(intent.getIntExtra(EXTRA_PORT, 0), code)
            else -> {
                show(searching())
                BuiltInAccess.report(BuiltInPhase.SEARCHING)
                search()
            }
        }
        return START_NOT_STICKY
    }

    private fun submit(port: Int, code: String) {
        if (busy) return
        if (code.length != CODE_LENGTH) {
            show(askForCode(port, "The code has $CODE_LENGTH digits. Try again."))
            return
        }
        busy = true
        show(base("Connecting…", "Pairing with this phone").setProgress(0, 0, true).build())
        thread(name = "builtin-pair") {
            val ok = BuiltInAccess.pairAndStart(applicationContext, port, code)
            main.post {
                busy = false
                result(ok)
                finish()
            }
        }
    }

    private fun search() {
        if (listener != null) return
        val manager = getSystemService(NsdManager::class.java)
        val found = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(type: String) = Unit

            override fun onDiscoveryStopped(type: String) = Unit

            override fun onStartDiscoveryFailed(type: String, error: Int) {
                Log.w(TAG, "Discovery did not start: $error")
                BuiltInAccess.report(BuiltInPhase.FAILED, "This phone could not look for the pairing dialog. Check that Wi-Fi is connected and try again.")
                main.post(::finish)
            }

            override fun onStopDiscoveryFailed(type: String, error: Int) = Unit

            override fun onServiceFound(info: NsdServiceInfo) = resolve(manager, info)

            override fun onServiceLost(info: NsdServiceInfo) {
                main.post {
                    // The dialog was closed before the code was sent; its port is gone with it.
                    if (!busy && listener != null) {
                        BuiltInAccess.report(BuiltInPhase.SEARCHING)
                        show(searching())
                    }
                }
            }
        }
        nsd = manager
        listener = found
        manager.discoverServices(PAIRING_SERVICE, NsdManager.PROTOCOL_DNS_SD, found)
    }

    @Suppress("DEPRECATION") // Its replacement needs API 34.
    private fun resolve(manager: NsdManager, info: NsdServiceInfo) {
        manager.resolveService(
            info,
            object : NsdManager.ResolveListener {
                override fun onResolveFailed(info: NsdServiceInfo, error: Int) {
                    Log.w(TAG, "Could not resolve the pairing service: $error")
                }

                override fun onServiceResolved(info: NsdServiceInfo) {
                    // Another phone on the same Wi-Fi may be pairing too.
                    if (!isThisPhone(info)) return
                    main.post {
                        if (busy || listener == null) return@post
                        BuiltInAccess.report(BuiltInPhase.NEEDS_CODE)
                        show(askForCode(info.port, "Pull down and type the 6-digit code shown in Settings."))
                    }
                }
            },
        )
    }

    private fun isThisPhone(info: NsdServiceInfo): Boolean {
        @Suppress("DEPRECATION")
        val host = info.host ?: return false
        return runCatching {
            NetworkInterface.getNetworkInterfaces().asSequence().any { nic -> nic.inetAddresses.asSequence().any { it == host } }
        }.getOrDefault(false)
    }

    private fun base(title: String, text: String) = NotificationCompat.Builder(this, CHANNEL)
        .setSmallIcon(R.drawable.ic_launcher_foreground)
        .setContentTitle(title)
        .setContentText(text)
        .setStyle(NotificationCompat.BigTextStyle().bigText(text))
        .setOngoing(true)
        .setContentIntent(openApp(this))

    private fun stopAction() = NotificationCompat.Action(
        0,
        "Cancel",
        PendingIntent.getService(this, 2, Intent(this, javaClass).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE),
    )

    private fun searching(): Notification =
        base("Waiting for the pairing code", "In Wireless debugging, tap Pair device with pairing code.")
            .setOnlyAlertOnce(true)
            .addAction(stopAction())
            .build()

    private fun askForCode(port: Int, text: String): Notification {
        val intent = PendingIntent.getService(
            this,
            1,
            Intent(this, javaClass).setAction(ACTION_CODE).putExtra(EXTRA_PORT, port),
            // The system writes the typed code into this intent.
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val reply = NotificationCompat.Action.Builder(0, "Enter code", intent)
            .addRemoteInput(RemoteInput.Builder(KEY_CODE).setLabel("6-digit pairing code").build())
            .setAllowGeneratedReplies(false)
            .build()
        return base("Enter the pairing code", text).addAction(reply).addAction(stopAction()).build()
    }

    private fun result(ok: Boolean) {
        val message = if (ok) "Access is ready. Tap to go back to Pixel IMS 5G." else BuiltInAccess.state.value.message ?: "Something went wrong."
        val notification = base(if (ok) "Connected" else "Not connected", message).setOngoing(false).setAutoCancel(true).build()
        runCatching { getSystemService(NotificationManager::class.java).notify(RESULT_ID, notification) }
    }

    private fun show(notification: Notification) {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE else 0
        runCatching { ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type) }
            .onFailure { Log.w(TAG, "Unable to show the pairing notification", it) }
    }

    private fun finish() {
        listener?.let { runCatching { nsd?.stopServiceDiscovery(it) } }
        listener = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /** Android allows this kind of service about three minutes. */
    override fun onTimeout(startId: Int) {
        BuiltInAccess.report(BuiltInPhase.FAILED, "No code was entered in time. Start again when you are ready.")
        finish()
    }

    override fun onDestroy() {
        listener?.let { runCatching { nsd?.stopServiceDiscovery(it) } }
        listener = null
        super.onDestroy()
    }

    companion object {
        private const val TAG = "BuiltInPairing"
        private const val PAIRING_SERVICE = "_adb-tls-pairing._tcp"
        private const val CHANNEL = "builtin_setup"
        private const val NOTIFICATION_ID = 7301
        private const val RESULT_ID = 7302
        private const val ACTION_STOP = "stop"
        private const val ACTION_CODE = "code"
        private const val EXTRA_PORT = "port"
        private const val KEY_CODE = "code"
        private const val CODE_LENGTH = 6

        fun start(context: Context) {
            val channel = NotificationChannel(CHANNEL, "Built-in access setup", NotificationManager.IMPORTANCE_HIGH)
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
            manager.cancel(RESULT_ID)
            ContextCompat.startForegroundService(context, Intent(context, BuiltInPairingService::class.java))
        }

        private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

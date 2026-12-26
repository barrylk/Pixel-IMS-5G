package dev.bluehouse.enablevolte

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * One notification when 2027 begins, at midnight where the user is. The phone schedules it by
 * itself: no server and no internet are involved.
 */
object NewYearGreeting {
    private const val TAG = "NewYearGreeting"
    private const val PREFS = "pixel_ims_notices"
    private const val KEY_SENT = "new_year_2027_sent"
    private const val CHANNEL = "greetings"
    private const val NOTIFICATION_ID = 2027

    enum class Step { WAIT, SEND, NOTHING }

    fun midnight(zone: ZoneId): Instant = LocalDate.of(2027, 1, 1).atStartOfDay(zone).toInstant()

    /** A phone that was off at midnight still gets it, until the end of 2 January. */
    fun stepAt(now: Instant, zone: ZoneId, sent: Boolean): Step = when {
        sent -> Step.NOTHING
        now < midnight(zone) -> Step.WAIT
        now < LocalDate.of(2027, 1, 3).atStartOfDay(zone).toInstant() -> Step.SEND
        else -> Step.NOTHING
    }

    /** Safe to call often: at each start of the app, after a restart, an update or a clock change. */
    fun update(context: Context) {
        val app = context.applicationContext
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val zone = ZoneId.systemDefault()
        runCatching {
            when (stepAt(Instant.now(), zone, prefs.getBoolean(KEY_SENT, false))) {
                Step.WAIT -> schedule(app, midnight(zone).toEpochMilli())
                Step.SEND -> if (send(app)) prefs.edit().putBoolean(KEY_SENT, true).apply()
                Step.NOTHING -> Unit
            }
        }.onFailure { Log.w(TAG, "The New Year greeting could not be prepared", it) }
    }

    private fun schedule(context: Context, at: Long) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, NewYearReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        // On the minute where Android allows it, which includes unrestricted battery use; otherwise
        // shortly after midnight, when Android lets the phone wake.
        if (alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        }
    }

    /** False when notifications are off, so it can still be sent if they are allowed in time. */
    @SuppressLint("MissingPermission")
    private fun send(context: Context): Boolean {
        val notifications = NotificationManagerCompat.from(context)
        if (!notifications.areNotificationsEnabled()) return false
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Greetings", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "A New Year wish from the developer"
            },
        )
        val text = "Wishing you and your family health, happiness and strong signal all year long. " +
            "Thank you for using Pixel IMS 5G. — Nadeeja"
        val open = PendingIntent.getActivity(context, NOTIFICATION_ID, Intent(context, HomeActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        notifications.notify(
            NOTIFICATION_ID,
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle("Happy New Year 2027! 🎉")
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build(),
        )
        return true
    }
}

/** The alarm at midnight, and changes of the clock or the time zone. */
class NewYearReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = NewYearGreeting.update(context)
}

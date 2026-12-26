package dev.bluehouse.enablevolte

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import android.util.Log

/** The "Unrestricted" battery setting, without which Android may stop the app in the background. */
object BatteryAccess {
    private const val PREFS = "pixel_ims_notices"
    private const val KEY_ASKED = "battery_unrestricted_asked"

    fun isUnrestricted(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true

    /** Asked once by itself; the switch stays available in About. */
    fun shouldAsk(context: Context): Boolean =
        !isUnrestricted(context) && !context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ASKED, false)

    fun markAsked(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ASKED, true).apply()
    }

    /** Opens Android's own question; the app cannot allow it by itself. */
    @SuppressLint("BatteryLife")
    fun request(context: Context) {
        val app = Uri.parse("package:${context.packageName}")
        val screens = listOf(
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, app),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app),
        )
        for (screen in screens) {
            if (runCatching { context.startActivity(screen) }.onFailure { Log.w("BatteryAccess", "Not available here", it) }.isSuccess) return
        }
    }
}

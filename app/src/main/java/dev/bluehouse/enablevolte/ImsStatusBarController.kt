package dev.bluehouse.enablevolte

import android.content.Context
import android.util.Log
import dev.bluehouse.enablevolte.builtin.BuiltInAccess

/**
 * The VoLTE and VoWiFi status-bar icons, in every access mode.
 *
 * Root: the root service draws them and runs apart from the app, so they stay when the app is
 * swiped away. On unless switched off.
 *
 * Shizuku and built-in access: [ImsStatusService] keeps them up to date, with its own notification.
 * Off until the user asks, because it needs that notification, and with built-in access it also
 * keeps the helper, and so Wireless debugging, running.
 */
object ImsStatusBarController {
    private const val TAG = "ImsStatusBar"
    private const val PREFS = "ims_status_indicator"
    private const val ENABLED_ROOT = "enabled"
    private const val ENABLED_SHELL = "enabled_shell"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun isRoot(context: Context) = PrivilegeManager.selectedMode(context) == PrivilegeMode.ROOT

    fun isEnabled(context: Context): Boolean =
        if (isRoot(context)) isRootEnabled(context) else isShellEnabled(context)

    fun isRootEnabled(context: Context): Boolean = prefs(context).getBoolean(ENABLED_ROOT, true)

    /** Whether [ImsStatusService] should be running. */
    fun isShellEnabled(context: Context): Boolean =
        PrivilegeManager.selectedMode(context) == PrivilegeMode.SHIZUKU && prefs(context).getBoolean(ENABLED_SHELL, false)

    /** The built-in helper has to stay up for the icons, so nothing may switch debugging off under it. */
    fun needsBuiltInHelper(context: Context): Boolean = isShellEnabled(context) && BuiltInAccess.isSelected(context)

    /** Blocking in root mode: call it off the main thread. */
    fun setEnabled(context: Context, enabled: Boolean) {
        val app = context.applicationContext
        prefs(app).edit().putBoolean(if (isRoot(app)) ENABLED_ROOT else ENABLED_SHELL, enabled).commit()
        if (isRoot(app) && PrivilegeManager.isRootReady() && PrivilegeManager.rootIsDaemon != enabled) {
            // The service outlives the app only for the icons, so it starts again in the other form.
            app.mainExecutor.execute {
                PrivilegeManager.restartRoot(app) { ready -> if (ready) Thread { apply(app) }.start() }
            }
        } else {
            apply(app)
        }
    }

    /** Brings what runs in line with the setting. Blocking in root mode. */
    fun apply(context: Context) {
        if (isRoot(context)) {
            ImsStatusService.stop(context)
            if (!PrivilegeManager.isRootReady()) return
            val enabled = isRootEnabled(context)
            val ids = if (enabled) {
                runCatching { CarrierModer(context).subscriptions.map { it.subscriptionId }.toIntArray() }
                    .onFailure { Log.w(TAG, "Unable to read the SIMs for the status icons", it) }
                    .getOrNull() ?: return
            } else {
                intArrayOf()
            }
            PrivilegeManager.setRootImsStatusBarMonitoring(enabled, ids)
        } else if (isShellEnabled(context)) {
            ImsStatusService.start(context)
        } else {
            ImsStatusService.stop(context)
        }
    }
}

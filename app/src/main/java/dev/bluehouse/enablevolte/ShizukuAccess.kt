package dev.bluehouse.enablevolte

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import rikka.shizuku.Shizuku

/** What stands between this app and Shizuku, or the built-in helper that takes its place. */
enum class ShizukuIssue {
    NOT_INSTALLED,

    /** Installed, but it has not handed this app its connection: stopped, or still on its way. */
    NOT_CONNECTED,

    /** Connected; the permission prompt can be shown. */
    NOT_ALLOWED,

    /** Denied for good: Shizuku will not show the prompt again, only its own app can undo it. */
    DENIED,

    /** The built-in helper is chosen but has never been paired. */
    BUILT_IN_NOT_SET_UP,

    /** The built-in helper is paired but not running, usually after a reboot without Wi-Fi. */
    BUILT_IN_STOPPED,

    /** Paired, but only the user can switch Wireless debugging on (Android 18 and newer). */
    BUILT_IN_NEEDS_DEBUGGING,
}

/** One state of the Shizuku connection, with the words and the button the user needs for it. */
data class ShizukuProblem(
    val issue: ShizukuIssue,
    /** Official Shizuku 13.6 or older on Android 17 or newer: its app list stays empty. */
    val outdatedForAndroid17: Boolean,
    /** Android 18 (its betas included), where Shizuku itself may not start. */
    val android18: Boolean = false,
) {
    val title: String get() = when (issue) {
        ShizukuIssue.NOT_INSTALLED -> "Install Shizuku"
        ShizukuIssue.NOT_CONNECTED -> "Waiting for Shizuku"
        ShizukuIssue.NOT_ALLOWED, ShizukuIssue.DENIED -> "Allow access in Shizuku"
        ShizukuIssue.BUILT_IN_NOT_SET_UP -> "Set up built-in access"
        ShizukuIssue.BUILT_IN_STOPPED -> "Built-in access is off"
        ShizukuIssue.BUILT_IN_NEEDS_DEBUGGING -> "Turn on Wireless debugging"
    }

    val detail: String get() {
        val main = when (issue) {
            ShizukuIssue.NOT_INSTALLED ->
                "Shizuku mode needs the Shizuku app. Install it, start it, then come back here."
            ShizukuIssue.NOT_CONNECTED ->
                "Shizuku has not connected to this app yet. Open Shizuku and check that it says it is running, then come back. " +
                    "If it is running, close Pixel IMS 5G from recent apps and open it again."
            ShizukuIssue.NOT_ALLOWED ->
                "Shizuku is running. Tap Allow access, then choose Allow all the time."
            ShizukuIssue.DENIED ->
                "Access was denied before, so Shizuku no longer asks. Open Shizuku, go to Authorized applications and turn on Pixel IMS 5G."
            ShizukuIssue.BUILT_IN_NOT_SET_UP ->
                "Pair the app once with your phone's Wireless debugging. No root and no other app needed; it takes about a minute."
            ShizukuIssue.BUILT_IN_STOPPED ->
                "It starts by itself when Wi-Fi is connected. If it does not, tap Start."
            ShizukuIssue.BUILT_IN_NEEDS_DEBUGGING ->
                "The app needs it to read and change settings, and Android 18 lets only you turn it on. " +
                    "Come back afterwards and the app connects by itself. VoLTE stays on without it."
        }
        val advice = if (outdatedForAndroid17) "$main $ANDROID_17_NOTE" else main
        val shizukuFails = issue == ShizukuIssue.NOT_CONNECTED || issue == ShizukuIssue.DENIED
        return if (android18 && shizukuFails) "$advice $ANDROID_18_NOTE" else advice
    }

    val action: String get() = when {
        issue == ShizukuIssue.NOT_INSTALLED -> "Get Shizuku"
        issue == ShizukuIssue.NOT_ALLOWED -> "Allow access"
        issue == ShizukuIssue.BUILT_IN_NOT_SET_UP -> "Set up"
        issue == ShizukuIssue.BUILT_IN_STOPPED -> "Start"
        issue == ShizukuIssue.BUILT_IN_NEEDS_DEBUGGING -> "Open Wireless debugging"
        // Its list is empty, so opening this Shizuku leads nowhere.
        issue == ShizukuIssue.DENIED && outdatedForAndroid17 -> "Get updated Shizuku"
        else -> "Open Shizuku"
    }

    companion object {
        private const val ANDROID_18_NOTE =
            "If Shizuku does not start on Android 18, use this app's built-in access instead: About, Change access mode."
        private const val ANDROID_17_NOTE =
            "Your Shizuku version does not fully support Android 17: its list of apps stays empty (0 applications) and it can connect late. " +
                "An updated community build fixes this. Uninstall the old Shizuku before installing it."
    }
}

object ShizukuAccess {
    const val PACKAGE = "moe.shizuku.privileged.api"
    const val OFFICIAL_URL = "https://shizuku.rikka.app/download/"

    /** Community build with Android 17 support (13.7.0); the official app has not been updated since 13.6.0. */
    const val ANDROID_17_URL = "https://github.com/thedjchi/Shizuku/releases/latest"

    /** versionCode of official 13.6.0, the newest official release, which predates Android 17. */
    private const val LAST_OFFICIAL_VERSION = 1086L
    private const val ANDROID_17 = 37
    private const val ANDROID_18 = 38

    fun downloadUrl(sdk: Int = Build.VERSION.SDK_INT): String = if (sdk >= ANDROID_17) ANDROID_17_URL else OFFICIAL_URL

    /** Null when Shizuku is connected and allowed. [version] is null when Shizuku is not installed. */
    fun evaluate(
        version: Long?,
        connected: Boolean,
        granted: Boolean,
        deniedForGood: Boolean,
        sdk: Int,
    ): ShizukuProblem? {
        val issue = when {
            connected && granted -> return null
            connected && deniedForGood -> ShizukuIssue.DENIED
            connected -> ShizukuIssue.NOT_ALLOWED
            // A Sui or renamed build has no such package but does connect, so this comes last.
            version == null -> ShizukuIssue.NOT_INSTALLED
            else -> ShizukuIssue.NOT_CONNECTED
        }
        return ShizukuProblem(
            issue,
            outdatedForAndroid17 = sdk >= ANDROID_17 && version != null && version <= LAST_OFFICIAL_VERSION,
            android18 = sdk >= ANDROID_18,
        )
    }

    /** Reads the current state without ever showing a prompt. */
    fun check(context: Context): ShizukuProblem? {
        val version = runCatching { context.packageManager.getPackageInfo(PACKAGE, 0).longVersionCode }
            .getOrNull()
        // The binder can die between these calls; each then counts as not available.
        val connected = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        val granted = connected &&
            runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }.getOrDefault(false)
        val denied = connected && !granted &&
            runCatching { Shizuku.shouldShowRequestPermissionRationale() }.getOrDefault(false)
        return evaluate(version, connected, granted, denied, Build.VERSION.SDK_INT)
    }
}

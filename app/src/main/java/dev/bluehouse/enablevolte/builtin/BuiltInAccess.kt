package dev.bluehouse.enablevolte.builtin

import dev.bluehouse.enablevolte.ShizukuProblem
import dev.bluehouse.enablevolte.ShizukuIssue
import android.os.IBinder
import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Process
import android.provider.Settings
import android.util.Log
import dev.bluehouse.enablevolte.HiddenApiAccess
import io.github.muntashirakon.adb.AdbPairingRequiredException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import rikka.shizuku.Shizuku
import java.io.IOException
import java.util.UUID
import kotlin.random.Random

enum class BuiltInPhase { IDLE, SEARCHING, NEEDS_CODE, PAIRING, STARTING, RUNNING, FAILED }

data class BuiltInState(
    val phase: BuiltInPhase = BuiltInPhase.IDLE,
    /** Why the last step failed, in words for the user. */
    val message: String? = null,
)

/**
 * Privileged access without any other app: pairs once with this phone's Wireless debugging, then
 * starts [BuiltInServer] through it. Everything here blocks; call it off the main thread.
 */
object BuiltInAccess {
    const val PROVIDER_SUFFIX = ".builtin"
    const val METHOD_ATTACH = "attach"
    const val EXTRA_BINDER = "binder"

    private const val TAG = "BuiltInAccess"
    private const val PREFS = "pixel_ims_builtin"
    private const val KEY_SELECTED = "selected"
    private const val KEY_PAIRED = "paired"
    private const val KEY_PORT = "port"
    private const val KEY_TOKEN = "token"
    private const val KEY_SWITCHED_ON = "switched_debugging_on"
    private const val KEY_SWITCH_REFUSED = "switch_refused_by"
    private const val ADB_WIFI = "adb_wifi_enabled"
    private const val NOT_ANSWERING = "Wireless debugging did not answer. Check that it is on and that Wi-Fi is connected."

    /** Set by the app's only activity. Android reports a background job as visible, so it cannot be asked. */
    @Volatile
    var appOnScreen = false

    private val _state = MutableStateFlow(BuiltInState())
    val state: StateFlow<BuiltInState> = _state.asStateFlow()

    internal fun report(phase: BuiltInPhase, message: String? = null) {
        _state.value = BuiltInState(phase, message)
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Whether the built-in helper, rather than the Shizuku app, provides non-root access. */
    fun isSelected(context: Context): Boolean = prefs(context).getBoolean(KEY_SELECTED, false)

    fun select(context: Context, selected: Boolean) {
        prefs(context).edit().putBoolean(KEY_SELECTED, selected).apply()
    }

    fun isPaired(context: Context): Boolean = prefs(context).getBoolean(KEY_PAIRED, false)

    /** The helper's own binder; Shizuku's may be plugged in instead when both exist. */
    @Volatile
    private var helper: IBinder? = null

    internal fun attach(context: Context, binder: IBinder) {
        helper = binder
        Shizuku.onBinderReceived(binder, context.packageName)
    }

    fun isRunning(): Boolean = runCatching { helper?.pingBinder() == true && Shizuku.getBinder() === helper }.getOrDefault(false)

    /** What to tell the user while the helper is not there; null when it is. */
    fun problem(context: Context): ShizukuProblem? = when {
        isRunning() -> null
        isPaired(context) ->
            ShizukuProblem(if (canSwitchDebugging(context)) ShizukuIssue.BUILT_IN_STOPPED else ShizukuIssue.BUILT_IN_NEEDS_DEBUGGING, false)
        else -> ShizukuProblem(ShizukuIssue.BUILT_IN_NOT_SET_UP, false)
    }

    @Synchronized
    private fun port(context: Context): Int = prefs(context).run {
        getInt(KEY_PORT, 0).takeIf { it > 0 } ?: Random.nextInt(42_000, 58_000).also { edit().putInt(KEY_PORT, it).commit() }
    }

    @Synchronized
    private fun token(context: Context): String = prefs(context).run {
        getString(KEY_TOKEN, null) ?: UUID.randomUUID().toString().also { edit().putString(KEY_TOKEN, it).commit() }
    }

    private fun waitFor(timeoutMs: Long, condition: () -> Boolean): Boolean {
        val end = System.nanoTime() + timeoutMs * 1_000_000
        while (!condition()) {
            if (System.nanoTime() > end) return false
            Thread.sleep(100)
        }
        return true
    }

    /** Reconnects to a helper that is already running, for example after the app was closed. */
    fun reconnect(context: Context): Boolean {
        if (!isRunning() && HelperLink.knock(port(context), token(context))) waitFor(4_000, ::isRunning)
        return isRunning().also { if (it) report(BuiltInPhase.RUNNING) }
    }

    /**
     * Only a hint: root-hiding modules report these switches as off to every app, so false means
     * "not known to be on" and nothing may be refused because of it.
     */
    fun developerOptionsOn(context: Context): Boolean =
        Settings.Global.getInt(context.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1 || wirelessDebuggingOn(context)

    /** A hint too, see [developerOptionsOn]. */
    fun wirelessDebuggingOn(context: Context): Boolean =
        Settings.Global.getInt(context.contentResolver, ADB_WIFI, 0) == 1 || tlsPort() > 0

    fun onWifi(context: Context): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        return manager.allNetworks.any {
            manager.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        }
    }

    /**
     * Whether the app may switch Wireless debugging on by itself. The helper grants
     * WRITE_SECURE_SETTINGS on its first start, which is enough up to Android 17. Android 18 wants a
     * permission only system apps get and refuses, so there the user has to do it. That permission
     * exists on older versions too, so only the refusal itself tells; it is remembered per system build.
     */
    fun canSwitchDebugging(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED &&
            prefs(context).getString(KEY_SWITCH_REFUSED, null) != Build.FINGERPRINT

    private fun switchDebuggingOn(context: Context): Boolean = runCatching { Settings.Global.putInt(context.contentResolver, ADB_WIFI, 1) }
        .onFailure {
            Log.w(TAG, "Unable to switch Wireless debugging on", it)
            if (it is SecurityException) prefs(context).edit().putString(KEY_SWITCH_REFUSED, Build.FINGERPRINT).apply()
        }
        .isSuccess

    /** Pairs with the port and code of the open "Pair device with pairing code" dialog, then starts the helper. */
    fun pairAndStart(context: Context, pairingPort: Int, code: String): Boolean {
        HiddenApiAccess.ensure()
        report(BuiltInPhase.PAIRING)
        val paired = runCatching { LocalAdb(context).use { it.pair(LocalAdb.HOST, pairingPort, code) } }
            .onFailure { Log.w(TAG, "Pairing failed", it) }
            .getOrDefault(false)
        if (!paired) {
            report(BuiltInPhase.FAILED, "The code was not accepted. Open Pair device with pairing code again and type the new code.")
            return false
        }
        prefs(context).edit().putBoolean(KEY_PAIRED, true).apply()
        return start(context)
    }

    /**
     * Makes sure the helper runs: reconnects, or starts it, switching Wireless debugging on for that
     * when it may. Quiet about the ordinary reasons it cannot (no Wi-Fi, debugging off, never paired).
     */
    @Synchronized
    fun ensureRunning(context: Context): Boolean {
        if (reconnect(context)) return true
        if (!isPaired(context) || !onWifi(context)) return false
        if (wirelessDebuggingOn(context)) return start(context)
        if (canSwitchDebugging(context)) {
            if (switchDebuggingOn(context)) {
                prefs(context).edit().putBoolean(KEY_SWITCHED_ON, true).apply()
                return start(context)
            }
        }
        // It looks off, but that may be a module hiding it, so have one short look without complaining.
        return start(context, searchMs = 3_000, quiet = true)
    }

    /**
     * Switches Wireless debugging off again if the app had switched it on. The helper ends with it,
     * unless USB debugging is on, and is started again the next time it is needed.
     */
    fun restoreDebugging(context: Context) {
        val prefs = prefs(context)
        if (!prefs.getBoolean(KEY_SWITCHED_ON, false)) return
        runCatching { Settings.Global.putInt(context.contentResolver, ADB_WIFI, 0) }
            .onFailure { Log.w(TAG, "Unable to switch Wireless debugging off", it) }
        prefs.edit().remove(KEY_SWITCHED_ON).apply()
    }

    @Synchronized
    fun start(context: Context, searchMs: Long = 15_000, quiet: Boolean = false): Boolean {
        if (reconnect(context)) return true
        HiddenApiAccess.ensure()
        if (!quiet) report(BuiltInPhase.STARTING)
        val outcome = runCatching {
            LocalAdb(context).use { adb ->
                check(connect(context, adb, searchMs)) { NOT_ANSWERING }
                val info = context.applicationInfo
                val command = HelperLink.startCommand(info.sourceDir, context.packageName, Process.myUid(), port(context), token(context))
                // Closing the session hangs up on everything in it. The helper ignores that signal and gets
                // a second to detach; without both it was sometimes gone before it had begun.
                val output = adb.shell(
                    "trap '' HUP; pm grant ${context.packageName} ${Manifest.permission.WRITE_SECURE_SETTINGS}; $command sleep 1; echo started",
                    timeoutMs = 20_000,
                    done = ::isRunning,
                )
                checkNotNull(output) { "The helper was started but did not connect. Try again." }
                Log.i(TAG, "Helper connected ${output.trim()}")
            }
        }
        val error = outcome.exceptionOrNull()
        if (error != null) {
            Log.w(TAG, "Unable to start the helper", error)
            if (error is AdbPairingRequiredException) prefs(context).edit().putBoolean(KEY_PAIRED, false).apply()
            if (quiet) return false
            report(
                BuiltInPhase.FAILED,
                when (error) {
                    is AdbPairingRequiredException -> "This phone no longer knows the app. Pair it again."
                    // The search for the daemon gives up with one of these.
                    is InterruptedException, is IOException -> NOT_ANSWERING
                    else -> error.message ?: NOT_ANSWERING
                },
            )
            return false
        }
        // It is on already, so this changes nothing, but it shows now whether this Android allows it later.
        if (canSwitchDebugging(context)) switchDebuggingOn(context)
        report(BuiltInPhase.RUNNING)
        return true
    }

    private fun connect(context: Context, adb: LocalAdb, searchMs: Long): Boolean {
        // The quick way, up to Android 17. Android 18 leaves this property empty, so do not wait for it.
        val port = tlsPort()
        if (port > 0) return adb.connect(LocalAdb.HOST, port)
        // The announcement on the local network; it also covers the moment after switching debugging on.
        return DebuggingPort.tryEach(context, searchMs) { found ->
            try {
                adb.connect(LocalAdb.HOST, found)
            } catch (e: AdbPairingRequiredException) {
                throw e
            } catch (e: IOException) {
                Log.i(TAG, "Port $found does not answer: ${e.message}")
                false
            }
        }
    }

    @SuppressLint("PrivateApi")
    private fun tlsPort(): Int = runCatching {
        Class.forName("android.os.SystemProperties")
            .getMethod("get", String::class.java)
            .invoke(null, "service.adb.tls.port")
            .toString()
            .toInt()
    }.getOrDefault(0)

    /** Stops the helper and leaves the pairing in place. */
    fun stop(context: Context) {
        HelperLink.stop(port(context), token(context))
        restoreDebugging(context)
        report(BuiltInPhase.IDLE)
    }
}

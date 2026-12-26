package dev.bluehouse.enablevolte

import dev.bluehouse.enablevolte.builtin.BuiltInAccess
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.net.wifi.IWifiManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.ServiceManager
import android.os.DeadObjectException
import android.os.Parcel
import android.os.ParcelFileDescriptor
import android.util.Log
import com.topjohnwu.superuser.Shell
import com.topjohnwu.superuser.ipc.RootService
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuBinderWrapper
import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit

enum class PrivilegeMode {
    SHIZUKU,
    ROOT,
}

object PrivilegeManager {
    private const val TAG = "PrivilegeManager"
    private const val PREFS = "pixel_ims_privilege"
    private const val MODE = "mode"
    private const val ROOT_BIND_TIMEOUT_MS = 20_000L
    private const val ROOT_RESTART_PAUSE_MS = 500L

    @Volatile
    private var rootBridge: IPrivilegedService? = null
    private var rootConnection: ServiceConnection? = null
    private val rootRequests = RootRequestQueue<RootConnectionResult>()

    private data class RootConnectionResult(
        val ready: Boolean,
        val error: String?,
    )

    @Volatile
    var activeMode: PrivilegeMode = PrivilegeMode.SHIZUKU
        private set

    fun selectedMode(context: Context): PrivilegeMode? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(MODE, null)
            ?.let { runCatching { PrivilegeMode.valueOf(it) }.getOrNull() }

    fun activate(context: Context, mode: PrivilegeMode) {
        activeMode = mode
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(MODE, mode.name).apply()
        InterfaceCache.cache.clear()
    }

    /** The access mode's name for the user. */
    fun modeName(context: Context): String = when {
        activeMode == PrivilegeMode.ROOT -> "Root"
        BuiltInAccess.isSelected(context) -> "Built-in"
        else -> "Shizuku"
    }

    fun clearMode(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(MODE).apply()
        disconnectRoot(context)
        ImsStatusService.stop(context)
        InterfaceCache.cache.clear()
    }

    fun isRootReady(): Boolean = runCatching { rootBridge?.serviceUid == 0 }.getOrDefault(false)

    fun getRootSystemProperty(name: String): String? =
        if (activeMode == PrivilegeMode.ROOT && isRootReady()) {
            runCatching { rootBridge?.getAllowedSystemProperty(name) }.getOrNull()
        } else {
            null
        }

    fun setRootSystemProperty(name: String, value: String): Boolean =
        activeMode == PrivilegeMode.ROOT &&
            isRootReady() &&
            runCatching { rootBridge?.setAllowedSystemProperty(name, value) == true }.getOrDefault(false)

    fun getRootTelephonyDiagnostic(kind: String): String? {
        if (activeMode != PrivilegeMode.ROOT || !isRootReady()) return null
        return try {
            rootBridge?.getTelephonyDiagnosticSnapshot(kind)
        } catch (error: Throwable) {
            Log.w(TAG, "Root diagnostic '$kind' failed", error)
            // One failed reading is not a lost root service; only a dead one is dropped.
            if (error is DeadObjectException) {
                rootBridge = null
                rootConnection = null
                InterfaceCache.cache.clear()
            }
            null
        }
    }

    /** Whether the chosen access mode can be used right now. Never shows a prompt. */
    fun isAccessReady(): Boolean = if (activeMode == PrivilegeMode.ROOT) isRootReady() else isShellReady()

    private fun isShellReady(): Boolean = runCatching {
        Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    /** Whether the connected root service outlives the app. */
    @Volatile
    var rootIsDaemon = false
        private set

    /** Set once this Android build refuses the dump to the shell, so it is not asked every few seconds. */
    @Volatile
    private var registryRefused = false

    /** The carriers the modem uses now, in any access mode; blank or null when they cannot be read. */
    fun readLivePhysicalChannels(): String? = when {
        activeMode == PrivilegeMode.ROOT -> getRootTelephonyDiagnostic("physical-live")
        registryRefused || !isShellReady() -> null
        else -> runCatching { dumpRegistryAsShell() }
            .onFailure {
                Log.w(TAG, "Current carriers could not be read through the shell", it)
                if (it is SecurityException) registryRefused = true
            }
            .getOrNull()
    }

    /**
     * `dumpsys telephony.registry` without a command: the shell may dump it, and Shizuku and the
     * built-in helper forward the call. The service writes into a pipe, read here at the same time
     * because a full pipe would block it.
     */
    private fun dumpRegistryAsShell(): String {
        val service = ServiceManager.getService("telephony.registry") ?: error("The telephony registry is unavailable")
        val (readEnd, writeEnd) = ParcelFileDescriptor.createPipe()
        val result = FutureTask {
            ParcelFileDescriptor.AutoCloseInputStream(readEnd).bufferedReader().use { reader ->
                var refused = false
                val text = readLivePhysicalRegistry(reader.lineSequence().onEach { if (it.startsWith("Permission Denial")) refused = true })
                if (refused) throw SecurityException("The telephony registry refused the shell")
                text
            }
        }
        Thread(result, "registry-dump").start()
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            writeEnd.use {
                data.writeFileDescriptor(it.fileDescriptor)
                data.writeStringArray(emptyArray())
                ShizukuBinderWrapper(service).transact(IBinder.DUMP_TRANSACTION, data, reply, 0)
            }
            reply.readException()
        } finally {
            data.recycle()
            reply.recycle()
        }
        return try {
            result.get(3, TimeUnit.SECONDS)
        } catch (error: ExecutionException) {
            throw error.cause ?: error
        }
    }

    fun getRegionalModemPatchStatus(): RegionalModemPatchStatus =
        rootRegionalPatchCall { it.getRegionalModemPatchStatus() }

    fun installRegionalModemPatch(): RegionalModemPatchStatus =
        rootRegionalPatchCall { it.installRegionalModemPatch() }

    fun scheduleRegionalModemPatchRemoval(): RegionalModemPatchStatus =
        rootRegionalPatchCall { it.scheduleRegionalModemPatchRemoval() }

    /** [simPlmns] are MCC+MNC strings such as "41302". */
    fun getCapabilityPatchStatus(simPlmns: List<String>): CapabilityPatchStatus =
        rootCapabilityCall { it.getCapabilityPatchStatus(simPlmns.joinToString(",")) }

    fun installCapabilityPatch(mccs: List<String>, simPlmns: List<String>): CapabilityPatchStatus =
        rootCapabilityCall { it.installCapabilityPatch(mccs.joinToString(","), simPlmns.joinToString(",")) }

    fun scheduleCapabilityPatchRemoval(simPlmns: List<String>): CapabilityPatchStatus =
        rootCapabilityCall { it.scheduleCapabilityPatchRemoval(simPlmns.joinToString(",")) }

    private fun rootCapabilityCall(call: (IPrivilegedService) -> String): CapabilityPatchStatus {
        if (activeMode != PrivilegeMode.ROOT || !isRootReady()) {
            return CapabilityPatchStatus.unavailable("Root mode is required to read the modem's capability table.")
        }
        return runCatching {
            CapabilityPatchStatus.fromJson(call(requireNotNull(rootBridge)))
        }.getOrElse {
            Log.w(TAG, "Capability patch operation failed", it)
            CapabilityPatchStatus.unavailable(it.message ?: "Root service operation failed.")
        }
    }

    /**
     * Writes a ZIP of radio logs into [output] from the root service. Root only: the vendor
     * RIL and modem log directories are not readable through Shizuku.
     */
    fun captureRadioLogs(
        output: android.os.ParcelFileDescriptor,
        redact: Boolean,
        includeModem: Boolean,
        modemSinceMs: Long = 0L,
    ): String {
        if (activeMode != PrivilegeMode.ROOT || !isRootReady()) {
            return org.json.JSONObject()
                .put("ok", false)
                .put("message", "Root access is required to read the RIL and modem logs.")
                .toString()
        }
        return requireNotNull(rootBridge) { "Root service is not connected" }
            .captureRadioLogs(output, redact, includeModem, modemSinceMs)
    }

    /** Airplane mode on for [offSeconds], then off, so the modem re-attaches. Root only. */
    fun cycleAirplaneMode(offSeconds: Int): String = rootModemLoggingCall { it.cycleAirplaneMode(offSeconds) }

    /** Shannon modem diagnostic logging state, as JSON from the root service. Root only. */
    fun getModemLoggingStatus(): String = rootModemLoggingCall { it.getModemLoggingStatus() }

    /** Asks the vendor logger to start or stop; the result reports what it actually did. Root only. */
    fun setModemLogging(enable: Boolean): String = rootModemLoggingCall { it.setModemLogging(enable) }

    private fun rootModemLoggingCall(block: (IPrivilegedService) -> String): String {
        val bridge = rootBridge
        if (activeMode != PrivilegeMode.ROOT || !isRootReady() || bridge == null) {
            return org.json.JSONObject()
                .put("ok", false)
                .put("state", "UNSUPPORTED")
                .put("message", "Root access is required to control modem logging.")
                .toString()
        }
        return block(bridge)
    }

    fun getRootVoWifiStatus(subscriptionId: Int): RootVoWifiStatus =
        rootVoWifiCall(subscriptionId) { it.getRootVoWifiStatus(subscriptionId) }

    fun applyRootVoWifiRepair(subscriptionId: Int): RootVoWifiStatus =
        rootVoWifiCall(subscriptionId) { it.applyRootVoWifiRepair(subscriptionId) }

    fun restoreRootVoWifiRepair(subscriptionId: Int): RootVoWifiStatus =
        rootVoWifiCall(subscriptionId) { it.restoreRootVoWifiRepair(subscriptionId) }

    fun setRootImsStatusBarMonitoring(
        enabled: Boolean,
        subscriptionIds: IntArray,
    ): Boolean =
        activeMode == PrivilegeMode.ROOT &&
            isRootReady() &&
            runCatching {
                rootBridge?.setImsStatusBarMonitoring(enabled, subscriptionIds) == true
            }.onFailure {
                Log.w(TAG, "Unable to update root IMS status-bar monitoring", it)
            }.getOrDefault(false)

    private fun rootVoWifiCall(
        subscriptionId: Int,
        call: (IPrivilegedService) -> String,
    ): RootVoWifiStatus {
        if (activeMode != PrivilegeMode.ROOT || !isRootReady()) {
            return RootVoWifiStatus.unavailable(subscriptionId, "Root mode is required.")
        }
        return runCatching {
            RootVoWifiStatus.fromJson(call(requireNotNull(rootBridge)))
        }.getOrElse {
            Log.w(TAG, "Root VoWiFi operation failed", it)
            RootVoWifiStatus.unavailable(subscriptionId, it.message ?: "Root service operation failed.")
        }
    }

    private fun rootRegionalPatchCall(call: (IPrivilegedService) -> String): RegionalModemPatchStatus {
        if (activeMode != PrivilegeMode.ROOT || !isRootReady()) {
            return RegionalModemPatchStatus.unavailable("Root mode is required.")
        }
        return runCatching {
            RegionalModemPatchStatus.fromJson(call(requireNotNull(rootBridge)))
        }.getOrElse {
            Log.w(TAG, "Regional modem patch operation failed", it)
            RegionalModemPatchStatus.unavailable(it.message ?: "Root service operation failed.")
        }
    }

    fun connectRoot(
        context: Context,
        reapplyPersistedConfig: Boolean = true,
        result: (Boolean, String?) -> Unit,
    ) {
        val shouldStart = rootRequests.enqueue { connectionResult ->
            result(connectionResult.ready, connectionResult.error)
        }
        if (!shouldStart) {
            return
        }
        if (isRootReady()) {
            completeRootConnection(context, reapplyPersistedConfig)
            return
        }
        // Verify a root shell before queuing a RootService bind. KernelSU authorizes the app
        // UID in its manager; a denied shell must not leave libsu's service bind pending.
        requestRootShell(context, reapplyPersistedConfig, daemon = ImsStatusBarController.isRootEnabled(context))
    }

    /** As a daemon the root service outlives the app, which is what keeps the status-bar icons up. */
    private fun rootServiceIntent(context: Context, daemon: Boolean) =
        Intent(context, PrivilegedService::class.java).apply {
            if (daemon) addCategory(RootService.CATEGORY_DAEMON_MODE)
        }

    private fun requestRootShell(
        context: Context,
        reapplyPersistedConfig: Boolean,
        daemon: Boolean,
    ) {
        Thread {
            val opened = runCatching {
                Shell.Builder.create()
                    .setContext(context.applicationContext)
                    .setTimeout(30)
                    .build(*rootShellCommand())
            }
            context.mainExecutor.execute {
                val shell = opened.getOrNull()
                if (shell?.isRoot != true) {
                    Thread { runCatching { shell?.waitAndClose(2, TimeUnit.SECONDS) } }.start()
                    Log.w(TAG, "Root shell startup failed", opened.exceptionOrNull())
                    finishRootConnection(
                        ready = false,
                        error = "Root shell could not start. Enable Superuser for Pixel IMS 5G in your root " +
                            "manager and retry. " + (opened.exceptionOrNull()?.message ?: "su did not return UID 0"),
                    )
                    return@execute
                }
                bindRootService(context, reapplyPersistedConfig, shell, daemon)
            }
        }.start()
    }

    private fun bindRootService(
        context: Context,
        reapplyPersistedConfig: Boolean,
        shell: Shell,
        daemon: Boolean,
    ) {
        val connection = object : ServiceConnection {
            /** An answer that comes after this connection was given up must not disturb the next one. */
            private fun isCurrent() = rootConnection === this

            override fun onServiceConnected(name: ComponentName, service: IBinder) {
                if (!isCurrent()) return
                rootIsDaemon = daemon
                rootBridge = IPrivilegedService.Stub.asInterface(service)
                val ready = isRootReady()
                Log.i(TAG, "Root service connected: component=$name ready=$ready")
                if (!ready) rootBridge = null
                if (ready) {
                    completeRootConnection(context, reapplyPersistedConfig)
                } else {
                    finishRootConnection(false, "The root service did not start as UID 0")
                }
            }

            override fun onServiceDisconnected(name: ComponentName) {
                if (!isCurrent()) return
                Log.w(TAG, "Root service disconnected: $name")
                rootBridge = null
                rootConnection = null
                InterfaceCache.cache.clear()
                finishRootConnection(false, "Root service disconnected before setup completed")
            }

            override fun onNullBinding(name: ComponentName) {
                if (!isCurrent()) return
                rootBridge = null
                rootConnection = null
                finishRootConnection(
                    false,
                    "The root shell was verified, but the root service returned no Binder. Check the root manager " +
                        "profile and service startup logs.",
                )
            }

            override fun onBindingDied(name: ComponentName) {
                if (!isCurrent()) return
                Log.w(TAG, "Root service binding died: $name")
                rootBridge = null
                rootConnection = null
                InterfaceCache.cache.clear()
                finishRootConnection(false, "Root service binding died before setup completed")
            }
        }
        rootConnection = connection

        /** Main thread. Gives up on this connection, once. */
        fun failed(reason: String) {
            if (rootConnection !== connection || rootBridge != null) return
            Log.w(TAG, "$reason (daemon=$daemon)")
            runCatching { RootService.unbind(connection) }
            rootConnection = null
            if (daemon) {
                // Some root setups refuse a detached service; the ordinary one still does everything
                // else, only the icons then end with the app.
                requestRootShell(context, reapplyPersistedConfig, daemon = false)
            } else {
                finishRootConnection(false, reason)
            }
        }
        // Without this a root service that never answers left the app on "Connecting" for good.
        Handler(Looper.getMainLooper()).postDelayed(
            { failed("The root service did not answer. Check Pixel IMS 5G in your root manager and try again.") },
            ROOT_BIND_TIMEOUT_MS,
        )
        runCatching {
            val intent = rootServiceIntent(context, daemon)
            // Execute the launch task on the verified shell; RootService.bind() would create
            // another main shell using libsu's direct Runtime.exec("su") path.
            val task = RootService.bindOrTask(intent, context.mainExecutor, connection)
            Thread {
                try {
                    if (task != null) shell.execTask(task)
                } catch (error: Exception) {
                    Log.w(TAG, "Root service launch failed", error)
                    context.mainExecutor.execute { failed("Root service launch failed: ${error.message}") }
                } finally {
                    runCatching { shell.waitAndClose(2, TimeUnit.SECONDS) }
                }
            }.start()
        }.onFailure {
            Thread { runCatching { shell.waitAndClose(2, TimeUnit.SECONDS) } }.start()
            Log.w(TAG, "Unable to bind root service", it)
            rootConnection = null
            finishRootConnection(false, it.message ?: "Unable to request root access")
        }
    }

    private fun completeRootConnection(
        context: Context,
        reapplyPersistedConfig: Boolean,
    ) {
        if (!reapplyPersistedConfig) {
            finishRootConnection(true, null)
            return
        }
        Thread {
            val reapplied = runCatching {
                RootCarrierConfigPersistence.reapplyAll(context.applicationContext)
            }.onFailure {
                Log.w(TAG, "Unable to reapply the saved Root CarrierConfig profile", it)
            }.getOrDefault(false)
            context.mainExecutor.execute {
                finishRootConnection(
                    true,
                    if (reapplied) null else "The saved Root SIM profile could not be fully reapplied",
                )
            }
        }.start()
    }

    private fun finishRootConnection(ready: Boolean, error: String?) {
        if (!ready) {
            rootBridge = null
            rootConnection = null
            InterfaceCache.cache.clear()
        }
        val connectionResult = RootConnectionResult(ready, error)
        rootRequests.complete(connectionResult).forEach { callback -> callback(connectionResult) }
    }

    /** Ends the root service too, which would otherwise keep running with its icons. Main thread. */
    fun disconnectRoot(context: Context) {
        if (rootBridge != null) {
            runCatching { rootBridge?.setImsStatusBarMonitoring(false, intArrayOf()) }
        }
        val connection = rootConnection
        // Cleared first, so that the callbacks of the ending service are recognised as old.
        rootConnection = null
        // Only over the open connection: stopping a daemon that is not connected would ask for root again.
        if (rootBridge != null && rootIsDaemon) {
            runCatching { RootService.stop(rootServiceIntent(context, daemon = true)) }
                .onFailure { Log.w(TAG, "Unable to stop the root service", it) }
        }
        connection?.let { runCatching { RootService.unbind(it) } }
        rootBridge = null
        rootIsDaemon = false
        finishRootConnection(false, "Root service was disconnected")
    }

    /** Starts the root service again in the form the icon setting needs. Main thread. */
    fun restartRoot(context: Context, result: (Boolean) -> Unit) {
        disconnectRoot(context)
        Handler(Looper.getMainLooper()).postDelayed({
            connectRoot(context, reapplyPersistedConfig = false) { ready, _ -> result(ready) }
        }, ROOT_RESTART_PAUSE_MS)
    }

    fun getPrivilegedWifiState(): Int =
        when (activeMode) {
            PrivilegeMode.ROOT ->
                requireNotNull(rootBridge) { "Root service is not connected" }.wifiEnabledState
            PrivilegeMode.SHIZUKU ->
                shizukuWifiService().wifiEnabledState
        }

    fun setPrivilegedWifiEnabled(enabled: Boolean): Boolean =
        when (activeMode) {
            PrivilegeMode.ROOT ->
                requireNotNull(rootBridge) { "Root service is not connected" }.setWifiEnabled(enabled)
            PrivilegeMode.SHIZUKU ->
                shizukuWifiService().setWifiEnabled("com.android.shell", enabled)
        }

    private fun shizukuWifiService(): IWifiManager {
        val directBinder = ServiceManager.getService(Context.WIFI_SERVICE)
            ?: error("Wi-Fi service is unavailable")
        return IWifiManager.Stub.asInterface(ShizukuBinderWrapper(directBinder))
    }

    fun wrapService(name: String, directBinder: IBinder): IBinder =
        when (activeMode) {
            PrivilegeMode.ROOT ->
                rootBridge?.getSystemService(name)
                    ?: error("Root service is not connected")
            PrivilegeMode.SHIZUKU -> ShizukuBinderWrapper(directBinder)
        }
}

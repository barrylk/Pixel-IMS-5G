package dev.bluehouse.enablevolte

import android.annotation.SuppressLint
import android.content.Intent
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.wifi.IWifiManager
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.Parcel
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.ServiceManager
import android.telephony.ims.ImsMmTelManager
import android.util.Log
import com.android.internal.statusbar.IStatusBarService
import com.android.internal.telephony.ITelephony
import com.topjohnwu.superuser.ipc.RootService
import org.lsposed.hiddenapibypass.HiddenApiBypass
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.function.Consumer

/**
 * Minimal root-side Binder bridge. Calls are forwarded from UID 0 so system_server sees root as
 * the caller. Only the fixed set of telephony-related services used by this app is exposed.
 */
class PrivilegedService : RootService() {
    private val forwardedServices = ConcurrentHashMap<String, IBinder>()
    private val iconMonitorLock = Any()
    private var iconMonitor: ScheduledExecutorService? = null
    @Volatile
    private var monitoredSubscriptionIds = intArrayOf()

    private val binder = object : IPrivilegedService.Stub() {
        override fun getSystemService(name: String): IBinder? {
            if (name !in ALLOWED_SERVICES) return null
            return forwardedServices.getOrPut(name) {
                ForwardingBinder(ServiceManager.getService(name) ?: error("Service $name is unavailable"))
            }
        }

        override fun getServiceUid(): Int = Process.myUid()

        override fun getAllowedSystemProperty(name: String): String? {
            if (name !in ALLOWED_PROPERTIES) return null
            return runCommand("/system/bin/getprop", name).takeIf { it.exitCode == 0 }?.output?.trim()
        }

        override fun setAllowedSystemProperty(name: String, value: String): Boolean {
            if (name !in ALLOWED_PROPERTIES || value !in ALLOWED_PROPERTY_VALUES) return false
            return runCommand("/system/bin/setprop", name, value).exitCode == 0
        }

        override fun getTelephonyDiagnosticSnapshot(kind: String): String {
            Log.i(TAG, "Reading root telephony diagnostic: $kind")
            if (kind == "overlay") return readRegionalOverlayEvidence()
            val command = DIAGNOSTIC_COMMANDS[kind] ?: return "Unsupported diagnostic source"
            val result = runCommand(*command)
            if (result.exitCode != 0) return "Diagnostic source failed (${result.exitCode})"
            return runCatching {
                when (kind) {
                    "physical-live" -> livePhysicalRegistry(result.output)
                    "physical" -> extractPhysicalChannels(result.output)
                    "properties" -> extractRadioProperties(result.output)
                    "carrier" -> extractCarrierConfig(result.output)
                    else -> sanitizeDiagnostic(result.output)
                }
            }.getOrElse {
                Log.w(TAG, "Diagnostic parser failed for $kind", it)
                "Diagnostic parser failed: ${it.javaClass.simpleName}"
            }
        }

        override fun getRegionalModemPatchStatus(): String =
            regionalPatchStatus(message = regionalPatchStatusMessage()).toString()

        override fun installRegionalModemPatch(): String =
            runCatching { installRegionalPatch() }
                .getOrElse {
                    Log.e(TAG, "Regional modem patch installation failed", it)
                    regionalPatchStatus(message = it.message ?: "Patch installation failed.").toString()
                }

        override fun scheduleRegionalModemPatchRemoval(): String =
            runCatching {
                val moduleDir = File(REGIONAL_MODULE_DIR)
                check(moduleDir.isDirectory) { "The regional modem patch is not installed." }
                File(moduleDir, "remove").apply {
                    check(createNewFile() || isFile) { "Unable to create the Magisk removal marker." }
                }
                regionalPatchStatus(
                    rebootRequired = true,
                    message = "Removal scheduled. Reboot to restore the stock modem carrier database.",
                ).toString()
            }.getOrElse {
                Log.e(TAG, "Unable to schedule regional modem patch removal", it)
                regionalPatchStatus(message = it.message ?: "Unable to schedule removal.").toString()
            }

        override fun getWifiEnabledState(): Int =
            IWifiManager.Stub.asInterface(
                ServiceManager.getService("wifi") ?: error("Wi-Fi service is unavailable"),
            ).wifiEnabledState

        override fun setWifiEnabled(enabled: Boolean): Boolean =
            IWifiManager.Stub.asInterface(
                ServiceManager.getService("wifi") ?: error("Wi-Fi service is unavailable"),
            ).setWifiEnabled("com.android.shell", enabled)

        override fun getRootVoWifiStatus(subscriptionId: Int): String =
            readRootVoWifiStatus(subscriptionId).toString()

        override fun applyRootVoWifiRepair(subscriptionId: Int): String =
            runCatching {
                validateSubscriptionId(subscriptionId)
                val before = readRootVoWifiStatus(subscriptionId)
                check(before.optBoolean("available")) {
                    before.optString("message", "Unable to read the IMS Wi-Fi calling service.")
                }
                val snapshot = voWifiSnapshotFile(subscriptionId)
                if (!snapshot.isFile) {
                    snapshot.parentFile?.let { parent ->
                        check(parent.mkdirs() || parent.isDirectory) { "Unable to create the VoWiFi snapshot directory." }
                    }
                    snapshot.writeText(
                        JSONObject()
                            .put("settingEnabled", before.optBoolean("settingEnabled"))
                            .put("roamingEnabled", before.optBoolean("roamingEnabled"))
                            .put("mode", before.optInt("mode", -1))
                            .put("roamingMode", before.optInt("roamingMode", -1))
                            .toString(),
                    )
                }

                val manager = ImsMmTelManager.createForSubscriptionId(subscriptionId)
                invokeImsSetter(manager, "setVoWiFiSettingEnabled", true)
                invokeImsSetter(manager, "setVoWiFiRoamingSettingEnabled", true)
                invokeImsSetter(manager, "setVoWiFiModeSetting", WIFI_MODE_WIFI_PREFERRED)
                invokeImsSetter(manager, "setVoWiFiRoamingModeSetting", WIFI_MODE_WIFI_PREFERRED)

                readRootVoWifiStatus(
                    subscriptionId,
                    operationSucceeded = true,
                    message = "VoWiFi is enabled and Wi-Fi preferred. Connect to Wi-Fi and refresh to verify IWLAN.",
                ).toString()
            }.getOrElse {
                Log.e(TAG, "Root VoWiFi repair failed", it)
                readRootVoWifiStatus(
                    subscriptionId,
                    operationSucceeded = false,
                    message = it.message ?: "Root VoWiFi repair failed.",
                ).toString()
            }

        override fun restoreRootVoWifiRepair(subscriptionId: Int): String =
            runCatching {
                validateSubscriptionId(subscriptionId)
                val snapshot = voWifiSnapshotFile(subscriptionId)
                check(snapshot.isFile) { "No pre-repair VoWiFi snapshot is available for this SIM." }
                val original = JSONObject(snapshot.readText())
                val manager = ImsMmTelManager.createForSubscriptionId(subscriptionId)
                invokeImsSetter(manager, "setVoWiFiSettingEnabled", original.optBoolean("settingEnabled"))
                invokeImsSetter(manager, "setVoWiFiRoamingSettingEnabled", original.optBoolean("roamingEnabled"))
                original.optInt("mode", -1).takeIf { it >= 0 }?.let {
                    invokeImsSetter(manager, "setVoWiFiModeSetting", it)
                }
                original.optInt("roamingMode", -1).takeIf { it >= 0 }?.let {
                    invokeImsSetter(manager, "setVoWiFiRoamingModeSetting", it)
                }
                check(snapshot.delete()) { "Settings were restored, but the snapshot could not be removed." }
                readRootVoWifiStatus(
                    subscriptionId,
                    operationSucceeded = true,
                    message = "The pre-repair VoWiFi user settings were restored.",
                ).toString()
            }.getOrElse {
                Log.e(TAG, "Root VoWiFi restore failed", it)
                readRootVoWifiStatus(
                    subscriptionId,
                    operationSucceeded = false,
                    message = it.message ?: "Root VoWiFi restore failed.",
                ).toString()
            }

        override fun setImsStatusBarMonitoring(
            enabled: Boolean,
            subscriptionIds: IntArray,
        ): Boolean =
            runCatching {
                subscriptionIds.forEach(::validateSubscriptionId)
                synchronized(iconMonitorLock) {
                    monitoredSubscriptionIds = subscriptionIds.distinct().toIntArray()
                    Log.i(
                        TAG,
                        "IMS status-bar monitor enabled=$enabled subscriptions=${monitoredSubscriptionIds.contentToString()}",
                    )
                    if (!enabled || monitoredSubscriptionIds.isEmpty()) {
                        iconMonitor?.shutdownNow()
                        iconMonitor = null
                        clearImsStatusBarIcons()
                    } else {
                        if (iconMonitor?.isShutdown != false) {
                            iconMonitor = Executors.newSingleThreadScheduledExecutor().apply {
                                scheduleWithFixedDelay(
                                    { updateImsStatusBarIcons() },
                                    0,
                                    STATUS_ICON_POLL_SECONDS,
                                    TimeUnit.SECONDS,
                                )
                            }
                        } else {
                            updateImsStatusBarIcons()
                        }
                    }
                }
                true
            }.onFailure {
                Log.e(TAG, "Unable to configure IMS status-bar monitor", it)
            }.getOrDefault(false)

        override fun getModemLoggingStatus(): String =
            runCatching { modemLoggingStatus().toString() }
                .getOrElse { JSONObject().put("ok", false).put("state", "UNSUPPORTED").put("message", it.message).toString() }

        override fun setModemLogging(enable: Boolean): String =
            runCatching { switchModemLogging(enable).toString() }
                .getOrElse {
                    Log.e(TAG, "Modem logging switch failed", it)
                    JSONObject().put("ok", false).put("state", "UNSUPPORTED").put("message", it.message).toString()
                }

        override fun cycleAirplaneMode(offSeconds: Int): String =
            runCatching { airplaneCycle(offSeconds.coerceIn(3, 30)).toString() }
                .getOrElse {
                    Log.e(TAG, "Airplane-mode cycle failed", it)
                    // Never leave the phone offline because the cycle threw half way.
                    runCommand(CMD, "connectivity", "airplane-mode", "disable")
                    JSONObject().put("ok", false).put("message", it.message ?: "Airplane-mode cycle failed.").toString()
                }

        override fun getCapabilityPatchStatus(simPlmns: String): String =
            runCatching { capabilityPatchStatus(parsePlmns(simPlmns)).toString() }
                .getOrElse {
                    Log.e(TAG, "Capability check failed", it)
                    JSONObject().put("message", it.message ?: "The capability table could not be read.").toString()
                }

        override fun installCapabilityPatch(mccs: String, simPlmns: String): String =
            runCatching { installCapabilityModule(mccs.split(',').map { it.trim() }.filter { it.isNotEmpty() }, parsePlmns(simPlmns)) }
                .getOrElse {
                    Log.e(TAG, "Capability patch installation failed", it)
                    capabilityPatchStatus(parsePlmns(simPlmns), message = it.message ?: "Capability patch installation failed.").toString()
                }

        override fun scheduleCapabilityPatchRemoval(simPlmns: String): String =
            runCatching {
                val moduleDir = File(CAPABILITY_MODULE_DIR)
                check(moduleDir.isDirectory) { "The 5G band capability patch is not installed." }
                File(moduleDir, "remove").apply {
                    check(createNewFile() || isFile) { "Unable to create the module removal marker." }
                }
                capabilityPatchStatus(
                    parsePlmns(simPlmns),
                    rebootRequired = true,
                    message = "Removal scheduled. Reboot to restore the stock capability table.",
                ).toString()
            }.getOrElse {
                Log.e(TAG, "Unable to schedule capability patch removal", it)
                capabilityPatchStatus(parsePlmns(simPlmns), message = it.message ?: "Unable to schedule removal.").toString()
            }

        override fun captureRadioLogs(
            output: ParcelFileDescriptor,
            redact: Boolean,
            includeModem: Boolean,
            modemSinceMs: Long,
        ): String =
            runCatching { writeRadioLogArchive(output, redact, includeModem, modemSinceMs) }
                .getOrElse {
                    Log.e(TAG, "Radio log capture failed", it)
                    runCatching { output.close() }
                    JSONObject()
                        .put("ok", false)
                        .put("message", it.message ?: "Radio log capture failed.")
                        .toString()
                }
    }

    override fun onBind(intent: Intent): IBinder {
        runCatching {
            HiddenApiBypass.addHiddenApiExemptions(
                "Landroid/telephony/",
                "Landroid/telephony/ims/",
                "Landroid/os/TelephonyServiceManager",
            )
        }.onFailure { Log.w(TAG, "Hidden API exemptions were refused on this Android build", it) }
        runCatching { bootstrapTelephonyFramework() }
            .onFailure { Log.w(TAG, "Unable to bootstrap the root telephony framework", it) }
        // RootService runs in a fresh app_process where the telephony framework registerers are
        // not necessarily bootstrapped yet. Resolve both services before ImsMmTelManager is used.
        getSystemService(Context.TELEPHONY_SERVICE)
        getSystemService(Context.TELEPHONY_IMS_SERVICE)
        return binder
    }

    override fun onDestroy() {
        synchronized(iconMonitorLock) {
            iconMonitor?.shutdownNow()
            iconMonitor = null
            clearImsStatusBarIcons()
        }
        super.onDestroy()
    }

    private fun updateImsStatusBarIcons() {
        val subscriptions = monitoredSubscriptionIds
        if (subscriptions.isEmpty()) {
            clearImsStatusBarIcons()
            return
        }
        val phone = ITelephony.Stub.asInterface(
            ServiceManager.getService(Context.TELEPHONY_SERVICE)
                ?: error("Telephony service is unavailable"),
        )
        var volteActive = false
        var vowifiActive = false
        subscriptions.forEach { subscriptionId ->
            val registered = runCatching { phone.isImsRegistered(subscriptionId) }.getOrDefault(false)
            if (!registered) return@forEach
            val technology = runCatching {
                phone.getImsRegTechnologyForMmTel(subscriptionId)
            }.getOrDefault(-1)
            when (technology) {
                IMS_REGISTRATION_TECH_LTE,
                IMS_REGISTRATION_TECH_NR,
                -> volteActive = true
                IMS_REGISTRATION_TECH_IWLAN -> vowifiActive = true
            }
        }
        Log.d(TAG, "IMS status-bar state VoLTE=$volteActive VoWiFi=$vowifiActive")
        val statusBar = statusBarService()
        updateStatusBarIcon(
            statusBar = statusBar,
            slot = STATUS_SLOT_VOLTE,
            visible = volteActive,
            drawable = R.drawable.ic_status_volte,
            description = "VoLTE active",
        )
        updateStatusBarIcon(
            statusBar = statusBar,
            slot = STATUS_SLOT_VOWIFI,
            visible = vowifiActive,
            drawable = R.drawable.ic_status_vowifi,
            description = "VoWiFi active",
        )
    }

    private fun clearImsStatusBarIcons() {
        runCatching {
            statusBarService().apply {
                setIconVisibility(STATUS_SLOT_VOLTE, false)
                setIconVisibility(STATUS_SLOT_VOWIFI, false)
                removeIcon(STATUS_SLOT_VOLTE)
                removeIcon(STATUS_SLOT_VOWIFI)
            }
        }.onFailure { Log.w(TAG, "Unable to remove IMS status-bar icons", it) }
    }

    private fun statusBarService(): IStatusBarService =
        IStatusBarService.Stub.asInterface(
            ServiceManager.getService(Context.STATUS_BAR_SERVICE)
                ?: error("Status-bar service is unavailable"),
        )

    private fun updateStatusBarIcon(
        statusBar: IStatusBarService,
        slot: String,
        visible: Boolean,
        drawable: Int,
        description: String,
    ) {
        if (visible) {
            statusBar.setIcon(slot, packageName, drawable, 0, description)
            statusBar.setIconVisibility(slot, true)
        } else {
            statusBar.setIconVisibility(slot, false)
            statusBar.removeIcon(slot)
        }
    }

    private class ForwardingBinder(
        private val target: IBinder,
    ) : Binder() {
        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean =
            withClearedBinderIdentity(
                clearIdentity = Binder::clearCallingIdentity,
                restoreIdentity = Binder::restoreCallingIdentity,
            ) {
                target.transact(code, data, reply, flags)
            }
    }

    companion object {
        private const val TAG = "PrivilegedService"
        private data class CommandResult(val exitCode: Int, val output: String)

        private const val WIFI_MODE_WIFI_PREFERRED = 2
        private const val VOWIFI_SNAPSHOT_DIR = "/data/local/tmp/pixelims5g"
        private const val STATUS_ICON_POLL_SECONDS = 3L
        private const val STATUS_SLOT_VOLTE = "pixelims_volte"
        private const val STATUS_SLOT_VOWIFI = "pixelims_vowifi"
        private const val IMS_REGISTRATION_TECH_LTE = 0
        private const val IMS_REGISTRATION_TECH_IWLAN = 1
        private const val IMS_REGISTRATION_TECH_NR = 3

        @SuppressLint("BlockedPrivateApi")
        private fun bootstrapTelephonyFramework() {
            val initializer = Class.forName("android.telephony.TelephonyFrameworkInitializer")
            val getManager = initializer.getDeclaredMethod("getTelephonyServiceManager").apply {
                isAccessible = true
            }
            if (getManager.invoke(null) != null) return
            val managerClass = Class.forName("android.os.TelephonyServiceManager")
            val manager = managerClass.getDeclaredConstructor().apply { isAccessible = true }.newInstance()
            initializer.getDeclaredMethod("setTelephonyServiceManager", managerClass)
                .apply { isAccessible = true }
                .invoke(null, manager)
        }

        private fun validateSubscriptionId(subscriptionId: Int) {
            require(subscriptionId in 0..9999) { "Invalid subscription ID." }
        }

        private fun voWifiSnapshotFile(subscriptionId: Int): File {
            validateSubscriptionId(subscriptionId)
            return File(VOWIFI_SNAPSHOT_DIR, "vowifi-$subscriptionId.json")
        }

        private fun invokeImsSetter(manager: ImsMmTelManager, name: String, value: Any) {
            val parameter = when (value) {
                is Boolean -> Boolean::class.javaPrimitiveType
                is Int -> Int::class.javaPrimitiveType
                else -> error("Unsupported IMS setting type.")
            }
            val method = manager.javaClass.getDeclaredMethod(name, parameter).apply { isAccessible = true }
            method.invoke(manager, value)
        }

        private fun readRootVoWifiStatus(
            subscriptionId: Int,
            operationSucceeded: Boolean = false,
            message: String = "",
        ): JSONObject {
            return runCatching {
                validateSubscriptionId(subscriptionId)
                val manager = ImsMmTelManager.createForSubscriptionId(subscriptionId)
                val registrationState = AtomicInteger(-1)
                val transportType = AtomicInteger(-1)
                val latch = CountDownLatch(2)
                val directExecutor = java.util.concurrent.Executor { command -> command.run() }
                runCatching {
                    manager.getRegistrationState(
                        directExecutor,
                        Consumer {
                            registrationState.set(it)
                            latch.countDown()
                        },
                    )
                }.onFailure { latch.countDown() }
                runCatching {
                    manager.getRegistrationTransportType(
                        directExecutor,
                        Consumer {
                            transportType.set(it)
                            latch.countDown()
                        },
                    )
                }.onFailure { latch.countDown() }
                latch.await(2, TimeUnit.SECONDS)

                val roamingMode = runCatching {
                    manager.javaClass.getDeclaredMethod("getVoWiFiRoamingModeSetting")
                        .apply { isAccessible = true }
                        .invoke(manager) as Int
                }.getOrDefault(-1)
                val wifiState = runCatching {
                    IWifiManager.Stub.asInterface(
                        ServiceManager.getService("wifi") ?: error("Wi-Fi service is unavailable"),
                    ).wifiEnabledState
                }.getOrDefault(0)
                JSONObject()
                    .put("available", true)
                    .put("subscriptionId", subscriptionId)
                    .put("settingEnabled", manager.isVoWiFiSettingEnabled)
                    .put("roamingEnabled", manager.isVoWiFiRoamingSettingEnabled)
                    .put("mode", manager.voWiFiModeSetting)
                    .put("roamingMode", roamingMode)
                    .put("registrationState", registrationState.get())
                    .put("transportType", transportType.get())
                    .put("wifiState", wifiState)
                    .put("snapshotAvailable", voWifiSnapshotFile(subscriptionId).isFile)
                    .put("operationSucceeded", operationSucceeded)
                    .put("failureReason", recentVoWifiFailure(subscriptionId))
                    .put("message", message)
            }.getOrElse {
                Log.w(TAG, "Unable to read root VoWiFi status for subId=$subscriptionId", it)
                JSONObject()
                    .put("available", false)
                    .put("subscriptionId", subscriptionId)
                    .put("settingEnabled", false)
                    .put("roamingEnabled", false)
                    .put("mode", -1)
                    .put("roamingMode", -1)
                    .put("registrationState", -1)
                    .put("transportType", -1)
                    .put("wifiState", 0)
                    .put("snapshotAvailable", voWifiSnapshotFile(subscriptionId).isFile)
                    .put("operationSucceeded", false)
                    .put("failureReason", recentVoWifiFailure(subscriptionId))
                    .put("message", message.ifBlank { it.message ?: "Unable to read root VoWiFi status." })
            }
        }

        private fun recentVoWifiFailure(subscriptionId: Int): String {
            val radio = runCommand(
                "/system/bin/logcat",
                "-b",
                "radio",
                "-d",
                "-v",
                "brief",
                "-t",
                "1800",
            ).takeIf { it.exitCode == 0 }?.output.orEmpty()
            val selectedSubHasNoProfile = Regex(
                "NO_SUITABLE_DATA_PROFILE[\\s\\S]{0,1400}mSubId\\s*=\\s*$subscriptionId\\b",
                RegexOption.IGNORE_CASE,
            ).containsMatchIn(radio)
            return when {
                selectedSubHasNoProfile ->
                    "Selected-SIM evidence: Android found no suitable IMS data profile for IWLAN " +
                        "(NO_SUITABLE_DATA_PROFILE). The user setting is open, but the active carrier " +
                        "provisioning/APN profile cannot create the VoWiFi IMS bearer."
                radio.contains("IWLAN_IKE_INIT_TIMEOUT", ignoreCase = true) ->
                    "Recent modem-wide evidence: ePDG IKE tunnel setup timed out (IWLAN_IKE_INIT_TIMEOUT). " +
                        "Try another Wi-Fi network, turn off VPN/Private DNS, and confirm the carrier permits VoWiFi. " +
                        "The app cannot make an unreachable carrier ePDG answer."
                radio.contains("IWLAN_IKE_AUTH_FAILED", ignoreCase = true) ||
                    radio.contains("IKE_AUTH_FAILED", ignoreCase = true) ->
                    "Recent modem-wide evidence: the carrier ePDG rejected IKE authentication. " +
                        "SIM VoWiFi entitlement or carrier credentials are the likely blocker."
                radio.contains("IWLAN_DNS_RESOLUTION_NAME_FAILURE", ignoreCase = true) ->
                    "Recent modem-wide evidence: the carrier ePDG hostname could not be resolved. " +
                        "Turn off Private DNS/VPN and test a different Wi-Fi network."
                radio.contains("NO_SUITABLE_DATA_PROFILE", ignoreCase = true) ->
                    "Recent modem-wide evidence: Android found no suitable IMS profile for IWLAN. " +
                        "Carrier provisioning or the IMS APN/profile is incomplete."
                else -> ""
            }
        }

        private fun detectModuleManager(): ModuleManager? = when {
            findExecutable(MAGISK_CANDIDATES) != null -> ModuleManager.MAGISK
            File(KSUD).canExecute() -> ModuleManager.KERNELSU
            File(APD).canExecute() -> ModuleManager.APATCH
            else -> null
        }

        /** The domain this root service runs in, e.g. `magisk` or `su`. */
        private fun currentSelinuxDomain(): String? =
            runCatching { File("/proc/self/attr/current").readText().trim().trimEnd('\u0000') }
                .getOrNull()
                ?.split(':')
                ?.getOrNull(2)
                ?.takeIf { it.matches(Regex("[a-z0-9_]+")) }

        /**
         * SQLiteDatabase reads a Settings.Global flag through the app's content
         * resolver the first time it opens anything. This service has no app
         * identity, so on some builds that lookup throws "Unable to find app for
         * caller" and the patch never installs (issue #15). Initialising the
         * flags with no value marks them read and skips the lookup.
         */
        private fun disableSqliteGlobalSettingsLookup() {
            val walFlags = "android.database.sqlite.SQLiteCompatibilityWalFlags"
            runCatching {
                Class.forName(walFlags).getMethod("init", String::class.java).invoke(null, null)
            }.recoverCatching {
                HiddenApiBypass.invoke(Class.forName(walFlags), null, "init", null)
            }.onFailure { Log.w(TAG, "Unable to pre-initialise SQLite compatibility flags", it) }
        }

        /**
         * Read-only capture of the radio evidence that explains an EN-DC decision: the
         * vendor RIL logs (which record `ENDCCapaInd` cause codes), the modem's UE-capability
         * logs, extended radio logs, the radio log buffer and the telephony registry.
         *
         * Only fixed directories under /data/vendor/radio are read, symlinks are skipped and
         * sizes are capped. Nothing is enabled or changed: if RIL logging is off, the summary
         * says so. With [redact], text is passed through [RadioLogDigest.redact] and binary
         * RIL files, which cannot be redacted, are listed as skipped instead of copied.
         */
        private fun writeRadioLogArchive(
            output: ParcelFileDescriptor,
            redact: Boolean,
            includeModem: Boolean,
            modemSinceMs: Long = 0L,
        ): String {
            var modemFileCount = 0
            var modemBytes = 0L
            val modemLogging = modemLoggingStatus()
            val files = JSONArray()
            val skipped = JSONArray()
            val endcEvents = mutableListOf<String>()
            val uecap = JSONArray()
            var total = 0L
            val rilDir = radioLogDirectory()
            var rilFileCount = 0
            val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
            // /proc/uptime gives seconds since boot; the modem's capability logs are judged
            // against this, to tell logs written since boot from older ones.
            val uptimeMs = runCatching {
                (File("/proc/uptime").readText().trim().substringBefore(' ').toDouble() * 1000).toLong()
            }.getOrDefault(0L)
            val bootAtMs = if (uptimeMs > 0) System.currentTimeMillis() - uptimeMs else 0L

            ZipOutputStream(BufferedOutputStream(ParcelFileDescriptor.AutoCloseOutputStream(output))).use { zip ->
                fun put(name: String, bytes: ByteArray, redacted: Boolean) {
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(bytes)
                    zip.closeEntry()
                    total += bytes.size
                    files.put(JSONObject().put("name", name).put("bytes", bytes.size).put("redacted", redacted))
                }
                fun putText(name: String, text: String) =
                    put(name, (if (redact) RadioLogDigest.redact(text) else text).toByteArray(), redact)
                fun skip(name: String, reason: String) {
                    skipped.put(JSONObject().put("name", name).put("reason", reason))
                }

                // Vendor RIL logs.
                for (file in radioFiles(rilDir)) {
                    val name = "sit-ril/${file.relativeTo(rilDir).path}"
                    if (total >= RADIO_LOG_TOTAL_LIMIT) {
                        skip(name, "size limit reached")
                        continue
                    }
                    val bytes = readTail(file, RADIO_LOG_FILE_LIMIT)
                    rilFileCount++
                    if (RadioLogDigest.isProbablyText(bytes.copyOf(minOf(bytes.size, 4096)))) {
                        val text = String(bytes, Charsets.UTF_8)
                        endcEvents += RadioLogDigest.endcEvents(text)
                        putText(name, text)
                    } else if (redact) {
                        skip(name, "binary log; cannot be redacted")
                    } else {
                        put(name, bytes, false)
                    }
                }

                // Modem UE-capability logs: band combinations only, no subscriber identifiers.
                radioFiles(File(UECAP_LOG_DIR), maxDepth = 1)
                    .filter { it.name.startsWith("uecap_log_file") }
                    .sortedBy { it.lastModified() }
                    .forEach { file ->
                        val bytes = readTail(file, RADIO_LOG_FILE_LIMIT)
                        put("modem-uecap/${file.name}", bytes, false)
                        val described = RadioLogDigest.decodeUecapLog(bytes)?.describe() ?: "unreadable"
                        val relation = RadioLogDigest.bootRelation(file.lastModified(), bootAtMs)
                        uecap.put("${stamp.format(Date(file.lastModified()))} [$relation]  ${file.name}: $described")
                    }

                // Extended radio logs (text).
                radioFiles(File(EXTENDED_LOG_DIR), maxDepth = 1).forEach { file ->
                    val bytes = readTail(file, RADIO_LOG_FILE_LIMIT)
                    if (RadioLogDigest.isProbablyText(bytes.copyOf(minOf(bytes.size, 4096)))) {
                        putText("extended_logs/${file.name}", String(bytes, Charsets.UTF_8))
                    }
                }

                // Android-side radio state at the time of capture.
                val radioBuffer = runCommand("/system/bin/logcat", "-b", "radio", "-d", "-v", "threadtime").output
                endcEvents += RadioLogDigest.nrTimeline(radioBuffer)
                putText("logcat-radio.txt", radioBuffer)
                putText("telephony-registry.txt", runCommand("/system/bin/dumpsys", "telephony.registry").output)
                put("radio-properties.txt", extractRadioProperties(runCommand("/system/bin/getprop").output).toByteArray(), true)

                // Shannon DM logs, only when asked: binary, unredactable, decoded offline (scat).
                // The live directory holds the file being recorded (often still 0 bytes: dmd
                // buffers in memory); finished files are moved to the logger's log_path.
                // [modemSinceMs] keeps only files touched since then, so one run's capture
                // does not carry every older recording.
                if (includeModem) {
                    modemLogDirectories().flatMap { dir ->
                        radioFiles(dir, maxDepth = 3, allowedRoot = VENDOR_DATA_ROOT, limit = MODEM_LOG_FILE_COUNT_LIMIT)
                            .filter { it.lastModified() >= modemSinceMs && it.length() > 0 }
                            .map { dir to it }
                    }
                        .forEach { (modemDir, file) ->
                            val name = "modem-dm/${modemDir.name}/${file.relativeTo(modemDir).path}"
                            // The logger may still be appending: copy the length seen now.
                            val length = file.length()
                            when {
                                length > MODEM_LOG_FILE_LIMIT -> skip(name, "modem log larger than 128 MB")
                                modemBytes + length > MODEM_LOG_TOTAL_LIMIT -> skip(name, "modem log size limit reached")
                                else -> {
                                    zip.putNextEntry(ZipEntry(name))
                                    file.inputStream().use { input ->
                                        val buffer = ByteArray(64 * 1024)
                                        var left = length
                                        while (left > 0) {
                                            val n = input.read(buffer, 0, minOf(buffer.size.toLong(), left).toInt())
                                            if (n < 0) break
                                            zip.write(buffer, 0, n)
                                            left -= n
                                        }
                                    }
                                    zip.closeEntry()
                                    modemFileCount++
                                    modemBytes += length
                                    files.put(JSONObject().put("name", name).put("bytes", length).put("redacted", false))
                                }
                            }
                        }
                }

                val events = endcEvents.distinct().takeLast(60).map { if (redact) RadioLogDigest.redact(it) else it }
                val summary = buildString {
                    appendLine("Pixel IMS 5G radio log capture")
                    appendLine("Captured: ${stamp.format(Date())}")
                    appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE}), Android ${Build.VERSION.RELEASE}")
                    appendLine("Baseband: ${runCommand("/system/bin/getprop", "gsm.version.baseband").output.trim()}")
                    appendLine("Redacted: $redact")
                    appendLine(
                        if (bootAtMs > 0) {
                            "Last boot: ${stamp.format(Date(bootAtMs))} (up ${"%.1f".format(Locale.US, uptimeMs / 3_600_000.0)} h)"
                        } else {
                            "Last boot: unknown"
                        },
                    )
                    appendLine()
                    appendLine("Vendor RIL log directory: ${rilDir.path}")
                    appendLine(
                        if (rilFileCount == 0) {
                            "  No RIL log files found. RIL logging may be disabled on this build; nothing was changed."
                        } else {
                            "  $rilFileCount file(s) read."
                        },
                    )
                    appendLine()
                    appendLine("Modem diagnostic (DM) logging: ${modemLogging.optString("state")} at ${modemLogging.optString("directory")}")
                    appendLine(
                        if (includeModem) {
                            "  $modemFileCount modem log file(s), ${modemBytes / 1024} KiB, in modem-dm/. " +
                                "NOT redacted: they contain subscriber identifiers. Decode offline (for example with scat)."
                        } else {
                            "  Not included in this capture."
                        },
                    )
                    appendLine()
                    appendLine("5G / EN-DC timeline (changes only, newest last):")
                    if (events.isEmpty()) appendLine("  none found") else events.forEach { appendLine("  $it") }
                    appendLine()
                    appendLine("Modem UE-capability logs (oldest first; a table-only log is not an empty capability):")
                    if (uecap.length() == 0) appendLine("  none found")
                    for (i in 0 until uecap.length()) appendLine("  ${uecap.getString(i)}")
                    if (skipped.length() > 0) {
                        appendLine()
                        appendLine("Skipped:")
                        for (i in 0 until skipped.length()) {
                            val s = skipped.getJSONObject(i)
                            appendLine("  ${s.getString("name")}: ${s.getString("reason")}")
                        }
                    }
                }
                put("00-summary.txt", summary.toByteArray(), redact)

                return JSONObject()
                    .put("ok", true)
                    .put("message", "Captured ${files.length()} file(s).")
                    .put("bytes", total + modemBytes)
                    .put("modemFiles", modemFileCount)
                    .put("modemBytes", modemBytes)
                    .put("modemState", modemLogging.optString("state"))
                    .put("rilFiles", rilFileCount)
                    .put("rilDirectory", rilDir.path)
                    .put("files", files)
                    .put("skipped", skipped)
                    .put("endcEvents", JSONArray(events))
                    .put("bootTime", if (bootAtMs > 0) stamp.format(Date(bootAtMs)) else "")
                    .put("uecap", uecap)
                    .toString()
            }
        }

        private fun prop(name: String): String = runCommand("/system/bin/getprop", name).output.trim()

        private fun vendorDirOrNull(path: String): File? {
            if (path.isBlank()) return null
            val canonical = runCatching { File(path).canonicalPath }.getOrNull() ?: return null
            return if (canonical.startsWith("$VENDOR_DATA_ROOT/")) File(canonical) else null
        }

        /** Where dmd records live (the file stays 0 bytes until a block is flushed), inside /data/vendor. */
        private fun modemLogDirectory(): File =
            vendorDirOrNull(prop(MODEM_LOG_LOCATION_PROP)) ?: File(DEFAULT_MODEM_LOG_DIR)

        /**
         * Where finished recordings go. On Pixel 10 (verified 2026-12-02) dmd keeps the log in
         * memory and, when logging stops or restarts, moves the completed file from the live
         * directory to `vendor.sys.modem.logging.log_path` (/data/vendor/radio/logs/always-on).
         */
        private fun finishedModemLogDirectory(): File =
            vendorDirOrNull(prop(MODEM_LOG_PATH_PROP)) ?: File(DEFAULT_FINISHED_MODEM_LOG_DIR)

        private fun modemLogDirectories(): List<File> =
            listOf(finishedModemLogDirectory(), modemLogDirectory()).distinctBy { it.path }

        /** Root-only airplane-mode off/on so the modem re-attaches and resends its capability report. */
        private fun airplaneCycle(offSeconds: Int): JSONObject {
            val before = runCommand(SETTINGS, "get", "global", "airplane_mode_on").output.trim()
            if (before == "1") {
                return JSONObject().put("ok", false).put("message", "Airplane mode is already on; leaving it alone.")
            }
            val on = runCommand(CMD, "connectivity", "airplane-mode", "enable")
            check(on.exitCode == 0) { "Airplane mode could not be turned on: ${on.output.trim().take(200)}" }
            val startedAt = System.currentTimeMillis()
            try {
                Thread.sleep(offSeconds * 1000L)
            } finally {
                runCommand(CMD, "connectivity", "airplane-mode", "disable")
            }
            val after = runCommand(SETTINGS, "get", "global", "airplane_mode_on").output.trim()
            val ok = after != "1"
            return JSONObject()
                .put("ok", ok)
                .put("offMs", System.currentTimeMillis() - startedAt)
                .put("message", if (ok) "Airplane mode cycled for ${offSeconds}s." else "Airplane mode is still on; turn it off by hand.")
        }

        /**
         * Shannon DM logging as the vendor properties and the log directory show it. Reads only;
         * the file listing gives the size the next capture would include.
         */
        private fun modemLoggingStatus(): JSONObject {
            val persist = prop(MODEM_LOGGING_PERSIST_PROP)
            val live = prop("vendor.sys.modem.logging.enable")
            val status = prop("vendor.sys.modem.logging.status")
            val location = prop(MODEM_LOG_LOCATION_PROP)
            val state = RadioLogDigest.modemLoggingState(persist, live, status, location)
            val dir = finishedModemLogDirectory()
            val logs = modemLogDirectories().flatMap {
                radioFiles(it, maxDepth = 3, allowedRoot = VENDOR_DATA_ROOT, limit = MODEM_LOG_FILE_COUNT_LIMIT)
            }
            val newestFinished = radioFiles(dir, maxDepth = 3, allowedRoot = VENDOR_DATA_ROOT, limit = MODEM_LOG_FILE_COUNT_LIMIT)
                .firstOrNull()
            return JSONObject()
                .put("liveDirectory", modemLogDirectory().path)
                .put("latestModified", newestFinished?.lastModified() ?: 0L)
                .put("latestBytes", newestFinished?.length() ?: 0L)
                .put("ok", state != RadioLogDigest.ModemLoggingState.UNSUPPORTED)
                .put("state", state.name)
                .put("requested", persist)
                .put("live", live)
                .put("status", status)
                .put("directory", dir.path)
                .put("ringBuffers", prop("persist.vendor.sys.modem.logging.br_num"))
                .put("files", logs.size)
                .put("bytes", logs.sumOf { it.length() })
        }

        /**
         * Flips only `persist.vendor.sys.modem.logging.enable`, the switch the vendor init
         * watches, then waits briefly for the logger to report back. Nothing else is written;
         * if the logger does not start, the result says so instead of assuming it did.
         */
        private fun switchModemLogging(enable: Boolean): JSONObject {
            val before = modemLoggingStatus()
            if (before.getString("state") == RadioLogDigest.ModemLoggingState.UNSUPPORTED.name) {
                return before.put("ok", false).put("message", "This build does not expose Shannon modem logging properties.")
            }
            val set = runCommand("/system/bin/setprop", MODEM_LOGGING_PERSIST_PROP, enable.toString())
            if (set.exitCode != 0) {
                return before.put("ok", false).put("message", "setprop was refused: ${set.output.trim().take(200)}")
            }
            val target = if (enable) RadioLogDigest.ModemLoggingState.RUNNING else RadioLogDigest.ModemLoggingState.OFF
            var now = modemLoggingStatus()
            val deadline = System.currentTimeMillis() + MODEM_LOGGING_SETTLE_MS
            while (now.getString("state") != target.name && System.currentTimeMillis() < deadline) {
                Thread.sleep(500)
                now = modemLoggingStatus()
            }
            val reached = now.getString("state") == target.name
            val message = when {
                reached && enable -> "Modem logging is running."
                reached -> "Modem logging is off."
                enable -> "Requested, but the vendor logger has not reported running yet. Check again in a minute; " +
                    "if it stays this way, this build ignores the switch."
                else -> "Requested off, but the vendor logger still reports running."
            }
            return now.put("ok", reached).put("message", message)
        }

        /** The RIL's configured log directory, accepted only inside /data/vendor/radio. */
        private fun radioLogDirectory(): File {
            val configured = runCommand("/system/bin/getprop", "persist.vendor.ril.log.base_dir").output.trim()
            val candidate = File(configured.ifBlank { DEFAULT_RIL_LOG_DIR })
            val canonical = runCatching { candidate.canonicalPath }.getOrNull()
            return if (canonical != null && canonical.startsWith("$RADIO_DATA_ROOT/")) File(canonical) else File(DEFAULT_RIL_LOG_DIR)
        }

        /** Regular files under [root], newest first, never following symlinks out of it. */
        private fun radioFiles(
            root: File,
            maxDepth: Int = 3,
            allowedRoot: String = RADIO_DATA_ROOT,
            limit: Int = RADIO_LOG_FILE_COUNT_LIMIT,
        ): List<File> {
            val base = runCatching { root.canonicalFile }.getOrNull() ?: return emptyList()
            if (!base.isDirectory || !base.path.startsWith("$allowedRoot/")) return emptyList()
            return base.walkTopDown()
                .maxDepth(maxDepth)
                .filter { it.isFile && !java.nio.file.Files.isSymbolicLink(it.toPath()) }
                .filter { runCatching { it.canonicalPath.startsWith(base.path + "/") }.getOrDefault(false) }
                .sortedByDescending { it.lastModified() }
                .take(limit)
                .toList()
        }

        /** The newest [limit] bytes of [file]: logs append, so the tail is the recent part. */
        private fun readTail(file: File, limit: Int): ByteArray =
            RandomAccessFile(file, "r").use { raf ->
                val length = raf.length()
                val start = (length - limit).coerceAtLeast(0)
                val bytes = ByteArray((length - start).toInt())
                raf.seek(start)
                raf.readFully(bytes)
                bytes
            }

        private fun runCommand(vararg command: String): CommandResult =
            runCatching {
                val process = ProcessBuilder(*command).redirectErrorStream(true).start()
                val output = process.inputStream.bufferedReader().use { it.readText() }
                CommandResult(process.waitFor(), output)
            }.getOrElse { CommandResult(-1, it.message.orEmpty()) }

        private fun installRegionalPatch(): String {
            val device = Build.DEVICE.lowercase()
            check(device in TENSOR_DEVICES) {
                "Unsupported device '$device'. This patch is limited to known Google Tensor Pixels."
            }
            val manager = detectModuleManager()
                ?: error("No module manager (Magisk, KernelSU or APatch) was detected. The modem database patch needs one.")
            val singleFileMount = manager == ModuleManager.KERNELSU
            val source = File(REGIONAL_SOURCE_DB)
            check(source.isFile) { "The Tensor carrier database was not found at $REGIONAL_SOURCE_DB." }

            // Each manager runs this service in its own SELinux domain and ships its
            // own live-policy tool, so the read rule is written for whichever is here.
            val readRule = "allow ${currentSelinuxDomain() ?: manager.defaultDomain} vendor_fw_file file { getattr open read map }"
            val policyApplied = when (manager) {
                ModuleManager.KERNELSU -> runCommand(KSUD, "sepolicy", "patch", readRule).exitCode == 0
                else -> findExecutable(MAGISK_POLICY_CANDIDATES)?.let { runCommand(it, "--live", readRule).exitCode == 0 } == true
            }
            if (!policyApplied) Log.w(TAG, "Live SELinux rule not applied for ${manager.label}; trying the read anyway")
            check(source.canRead()) {
                "SELinux refused read access to the stock carrier database under ${manager.label}."
            }

            val workDir = File(cacheDirectory(), "regional-modem-patch").apply {
                deleteRecursively()
                check(mkdirs()) { "Unable to create the patch staging directory." }
            }
            val stagedDatabase = File(workDir, "cfg.db")
            source.copyTo(stagedDatabase, overwrite = true)
            val sourceSha = stagedDatabase.sha256()

            patchAndValidateCarrierDatabase(stagedDatabase)
            val patchedSha = stagedDatabase.sha256()
            check(sourceSha != patchedSha) {
                "The database already uses the requested wildcard profile; no patch was staged."
            }

            val pendingModule = File("$REGIONAL_MODULE_DIR.new").apply {
                deleteRecursively()
                check(mkdirs()) { "Unable to create the Magisk module staging directory." }
            }
            File(pendingModule, "module.prop").writeText(
                """
                id=pixelims5g_region
                name=Pixel IMS 5G Regional Modem Compatibility
                version=${if (singleFileMount) 2 else 1}
                versionCode=${if (singleFileMount) 2 else 1}
                author=Nadeeja Nirmala
                description=Systemless, reversible Tensor cfg.db wildcard/PTCRB compatibility mapping.
                """.trimIndent() + "\n",
            )
            File(pendingModule, "service.sh").writeText(
                """
                #!/system/bin/sh
                rm -f /data/adb/modules/pixelims5g_region/.pending_reboot
                """.trimIndent() + "\n",
            )
            File(pendingModule, ".pending_reboot").writeText("")
            File(pendingModule, "source.sha256").writeText("$sourceSha\n")
            File(pendingModule, "patched.sha256").writeText("$patchedSha\n")
            if (singleFileMount) {
                // This module owns only a file bind; never expose a system/ tree to a
                // metamodule, even if the user later installs a global mounter.
                File(pendingModule, "skip_mount").writeText("")
                File(pendingModule, "mount_method").writeText("single-file-bind\n")
                val bootScript = File(pendingModule, "post-fs-data.sh")
                bootScript.writeText(regionalSingleFileBootScript())
                check(runCommand("/system/bin/chmod", "0755", bootScript.path).exitCode == 0) {
                    "Unable to make the single-file boot mount executable."
                }
            }
            val targetDatabase = File(
                pendingModule,
                if (singleFileMount) "files/cfg.db" else "system/vendor/firmware/carrierconfig/cfg.db",
            ).apply {
                check(parentFile?.mkdirs() == true || parentFile?.isDirectory == true) {
                    "Unable to create the systemless vendor overlay."
                }
            }
            stagedDatabase.copyTo(targetDatabase, overwrite = true)

            // magisk_file only exists in Magisk's policy; KernelSU and APatch label
            // their module tree themselves.
            if (manager == ModuleManager.MAGISK) {
                check(
                    runCommand(
                        "/system/bin/chcon",
                        "-R",
                        "u:object_r:magisk_file:s0",
                        pendingModule.path,
                    ).exitCode == 0,
                ) {
                    "Unable to assign the Magisk module SELinux label."
                }
            }
            check(runCommand("/system/bin/chmod", "0755", File(pendingModule, "service.sh").path).exitCode == 0) {
                "Unable to make the module boot service executable."
            }
            check(runCommand("/system/bin/chmod", "0644", targetDatabase.path).exitCode == 0) {
                "Unable to set modem database permissions."
            }
            // OverlayFS exposes the highest directory's metadata. A single correctly labelled
            // cfg.db is insufficient if its firmware ancestors retain data/adb labels.
            // Copy labels only onto the staged module, never onto the live vendor tree.
            val copyLabel: (String, String) -> Boolean = { reference, stagedPath ->
                val context = readFileSelinuxContext(reference)
                context != null &&
                    runCommand("/system/bin/chcon", context, stagedPath).exitCode == 0 &&
                    readFileSelinuxContext(stagedPath) == context
            }
            if (singleFileMount) {
                check(copyLabel(REGIONAL_SOURCE_DB, targetDatabase.path)) {
                    "Unable to preserve the live database SELinux label; no module was activated."
                }
            } else {
                applyRegionalOverlayLabels(pendingModule.path, copyLabel = copyLabel)
            }

            val moduleDir = File(REGIONAL_MODULE_DIR)
            if (moduleDir.exists()) {
                check(moduleDir.canonicalPath == REGIONAL_MODULE_DIR) { "Unsafe module target path." }
                check(moduleDir.deleteRecursively()) { "Unable to replace the previous regional patch." }
            }
            check(pendingModule.renameTo(moduleDir)) { "Unable to activate the staged Magisk module." }
            workDir.deleteRecursively()

            return regionalPatchStatus(
                rebootRequired = true,
                message = if (singleFileMount) {
                    "Verified single-file modem module installed. Reboot to bind only cfg.db. No metamodule is required."
                } else {
                    "Validated systemless modem patch installed. Reboot to load it."
                },
            ).toString()
        }

        private fun parsePlmns(csv: String): List<Pair<String, String>> =
            csv.split(',').map { it.trim() }
                .filter { it.length in 5..6 && it.all(Char::isDigit) }
                .distinct()
                .map { it.substring(0, 3) to it.substring(3) }

        /** Lets this root service read vendor firmware files, as the regional patch does. */
        private fun allowVendorFirmwareRead(manager: ModuleManager) {
            val rule = "allow ${currentSelinuxDomain() ?: manager.defaultDomain} vendor_fw_file file { getattr open read map }"
            val applied = when (manager) {
                ModuleManager.KERNELSU -> runCommand(KSUD, "sepolicy", "patch", rule).exitCode == 0
                else -> findExecutable(MAGISK_POLICY_CANDIDATES)?.let { runCommand(it, "--live", rule).exitCode == 0 } == true
            }
            if (!applied) Log.w(TAG, "Live SELinux read rule not applied for ${manager.label}")
        }

        private fun ByteArray.sha256(): String =
            MessageDigest.getInstance("SHA-256").digest(this).joinToString("") { "%02x".format(it) }

        /**
         * Which capability profile the modem gives each SIM's network. A network the table does
         * not list falls back to the platform default; on the Pixel 10 that default reports no
         * EN-DC 5G bands, so the tower never offers 5G. Phones without the table build their
         * capability report themselves.
         */
        private fun capabilityPatchStatus(
            sims: List<Pair<String, String>>,
            rebootRequired: Boolean? = null,
            message: String? = null,
        ): JSONObject {
            val device = Build.DEVICE.lowercase()
            val table = File(CAPABILITY_TABLE)
            val manager = detectModuleManager()
            if (manager != null && table.exists() && !table.canRead()) allowVendorFirmwareRead(manager)
            val liveBytes = runCatching { table.readBytes() }.getOrNull()
            val module = File(CAPABILITY_MODULE_DIR)
            val method = File(module, "mount_method").readSmallText()
            val patchedSha = File(module, "patched.sha256").readSmallText()
            val active = liveBytes != null && patchedSha.isNotBlank() && liveBytes.sha256().equals(patchedSha, ignoreCase = true)
            val stockCopy = File(module, "stock.binarypb")
            val stockBytes = if (active && stockCopy.isFile) runCatching { stockCopy.readBytes() }.getOrNull() else liveBytes
            val liveEntries = liveBytes?.let { runCatching { UeCapabilityMap.parse(it) }.getOrNull() }
            val stockEntries = stockBytes?.let { runCatching { UeCapabilityMap.parse(it) }.getOrNull() }
            val installed = File(module, "files/ap_plmn_mapping.binarypb").isFile ||
                File(module, "system/vendor/firmware/uecapconfig/ap_plmn_mapping.binarypb").isFile
            val removalPending = File(module, "remove").isFile
            val pendingReboot = File(module, ".pending_reboot").isFile
            val simArray = JSONArray()
            sims.forEach { (mcc, mnc) ->
                simArray.put(
                    JSONObject()
                        .put("plmn", mcc + mnc)
                        .put("stockProfile", stockEntries?.let { UeCapabilityMap.profileFor(it, mcc, mnc)?.name }.orEmpty())
                        .put("liveProfile", liveEntries?.let { UeCapabilityMap.profileFor(it, mcc, mnc)?.name }.orEmpty()),
                )
            }
            val defaultMessage = when {
                !table.exists() -> "This phone has no network-to-capability table; its modem reports its 5G bands itself."
                liveEntries == null -> "The capability table could not be read."
                removalPending -> "Removal is scheduled. Reboot to restore the stock capability table."
                pendingReboot -> "Capability patch installed. Reboot so the modem reads it."
                active -> "The 5G band capability patch is mounted."
                installed -> "The capability patch is installed but not mounted. Boot result: " +
                    File(module, "bind.status").readSmallText().ifBlank { "none" } + "."
                else -> "Capability table read."
            }
            return JSONObject()
                .put("supported", device in TENSOR_DEVICES && liveEntries != null)
                .put("tablePresent", table.exists())
                .put("tableReadable", liveEntries != null)
                .put("managerAvailable", manager != null)
                .put("rootManager", manager?.label.orEmpty())
                .put("installed", installed)
                .put("active", active)
                .put("mountMethod", method)
                .put("bootMountStatus", File(module, "bind.status").readSmallText())
                .put("removalPending", removalPending)
                .put("rebootRequired", rebootRequired ?: (pendingReboot || removalPending))
                .put("patchedMccs", File(module, "mccs").readSmallText())
                .put("targetProfileAvailable", liveEntries?.any { it.name == UeCapabilityMap.TARGET_PROFILE } == true)
                .put("device", device)
                .put("sims", simArray)
                .put("message", message ?: defaultMessage)
        }

        private fun installCapabilityModule(mccs: List<String>, sims: List<Pair<String, String>>): String {
            val device = Build.DEVICE.lowercase()
            check(device in TENSOR_DEVICES) { "Unsupported device '$device'. This patch is limited to known Google Tensor Pixels." }
            check(mccs.isNotEmpty() && mccs.all { it.length == 3 && it.all(Char::isDigit) }) { "No valid country code was given." }
            val manager = detectModuleManager()
                ?: error("No module manager (Magisk, KernelSU or APatch) was detected. The capability patch needs one.")
            val table = File(CAPABILITY_TABLE)
            check(table.isFile) {
                "This phone has no network-to-capability table, so its modem already reports its own 5G bands. This patch is not needed."
            }
            allowVendorFirmwareRead(manager)
            check(table.canRead()) { "SELinux refused read access to the capability table under ${manager.label}." }

            val module = File(CAPABILITY_MODULE_DIR)
            val liveBytes = table.readBytes()
            val oursActive = File(module, "patched.sha256").readSmallText().let { it.isNotBlank() && it.equals(liveBytes.sha256(), true) }
            val savedStock = File(module, "stock.binarypb")
            // When our patch is mounted the live file is the patched one; rebuild from the saved stock table.
            val stock = if (oursActive && savedStock.isFile) savedStock.readBytes() else liveBytes
            val patched = UeCapabilityMap.withCountries(stock, mccs)
            val singleFileMount = manager == ModuleManager.KERNELSU

            val pending = File("$CAPABILITY_MODULE_DIR.new").apply {
                deleteRecursively()
                check(mkdirs()) { "Unable to create the module staging directory." }
            }
            File(pending, "module.prop").writeText(
                """
                id=pixelims5g_uecap
                name=Pixel IMS 5G Band Capability
                version=1
                versionCode=1
                author=Nadeeja Nirmala
                description=Systemless, reversible: lists ${mccs.joinToString(",")} under the ${UeCapabilityMap.TARGET_PROFILE} 5G capability profile so the modem reports its 5G bands.
                """.trimIndent() + "\n",
            )
            File(pending, "service.sh").writeText("#!/system/bin/sh\nrm -f $CAPABILITY_MODULE_DIR/.pending_reboot\n")
            File(pending, ".pending_reboot").writeText("")
            File(pending, "source.sha256").writeText("${stock.sha256()}\n")
            File(pending, "patched.sha256").writeText("${patched.sha256()}\n")
            File(pending, "mccs").writeText(mccs.joinToString(",") + "\n")
            File(pending, "stock.binarypb").writeBytes(stock)
            if (singleFileMount) {
                File(pending, "skip_mount").writeText("")
                File(pending, "mount_method").writeText("single-file-bind\n")
                val bootScript = File(pending, "post-fs-data.sh")
                bootScript.writeText(regionalSingleFileBootScript(CAPABILITY_TABLE, "ap_plmn_mapping.binarypb"))
                check(runCommand("/system/bin/chmod", "0755", bootScript.path).exitCode == 0) {
                    "Unable to make the single-file boot mount executable."
                }
            }
            val target = File(
                pending,
                if (singleFileMount) "files/ap_plmn_mapping.binarypb" else "system/vendor/firmware/uecapconfig/ap_plmn_mapping.binarypb",
            ).apply {
                check(parentFile?.mkdirs() == true || parentFile?.isDirectory == true) { "Unable to create the module file tree." }
            }
            target.writeBytes(patched)
            if (manager == ModuleManager.MAGISK) {
                check(runCommand("/system/bin/chcon", "-R", "u:object_r:magisk_file:s0", pending.path).exitCode == 0) {
                    "Unable to assign the Magisk module SELinux label."
                }
            }
            check(runCommand("/system/bin/chmod", "0755", File(pending, "service.sh").path).exitCode == 0) {
                "Unable to make the module boot service executable."
            }
            check(runCommand("/system/bin/chmod", "0644", target.path).exitCode == 0) { "Unable to set the table's permissions." }
            val copyLabel: (String, String) -> Boolean = { reference, stagedPath ->
                val context = readFileSelinuxContext(reference)
                context != null &&
                    runCommand("/system/bin/chcon", context, stagedPath).exitCode == 0 &&
                    readFileSelinuxContext(stagedPath) == context
            }
            if (singleFileMount) {
                check(copyLabel(CAPABILITY_TABLE, target.path)) {
                    "Unable to preserve the live table's SELinux label; no module was activated."
                }
            } else {
                applyRegionalOverlayLabels(pending.path, capabilityOverlayLabelPaths, copyLabel = copyLabel)
            }
            if (module.exists()) {
                check(module.canonicalPath == CAPABILITY_MODULE_DIR) { "Unsafe module target path." }
                check(module.deleteRecursively()) { "Unable to replace the previous capability patch." }
            }
            check(pending.renameTo(module)) { "Unable to activate the staged module." }
            return capabilityPatchStatus(
                sims,
                rebootRequired = true,
                message = "5G band capability patch installed for ${mccs.joinToString(", ")}. Reboot so the modem reads it.",
            ).toString()
        }

        private fun patchAndValidateCarrierDatabase(databaseFile: File) {
            disableSqliteGlobalSettingsLookup()
            val database = SQLiteDatabase.openDatabase(
                databaseFile.path,
                null,
                SQLiteDatabase.OPEN_READWRITE,
            )
            try {
                check(database.rawQuery("PRAGMA integrity_check", null).use { it.moveToFirst() && it.getString(0) == "ok" }) {
                    "The stock carrier database failed SQLite integrity checking."
                }
                val tableNames = database.rawQuery(
                    "SELECT name FROM sqlite_master WHERE type='table' AND name IN ('confnames','confmap')",
                    null,
                ).use { cursor ->
                    buildSet {
                        while (cursor.moveToNext()) add(cursor.getString(0))
                    }
                }
                check(tableNames == setOf("confnames", "confmap")) {
                    "Unsupported carrier database schema: required tables are missing."
                }
                val profileExists = database.rawQuery(
                    "SELECT COUNT(*) FROM confmap WHERE carrier_id=(" +
                        "SELECT carrier_id FROM confnames WHERE name='it_iliad' LIMIT 1)",
                    null,
                ).use { it.moveToFirst() && it.getInt(0) == 1 }
                check(profileExists) {
                    "This firmware has no validated permissive Tensor carrier profile (it_iliad)."
                }

                database.beginTransaction()
                try {
                    val profile = "(SELECT confman FROM confmap WHERE carrier_id=(" +
                        "SELECT carrier_id FROM confnames WHERE name='it_iliad' LIMIT 1))"
                    database.execSQL(
                        "UPDATE confmap SET confman=$profile WHERE carrier_id IN (0,20001,20005)",
                    )
                    database.execSQL(
                        "INSERT OR IGNORE INTO confmap (carrier_id,confman) VALUES (20001,$profile)",
                    )
                    database.execSQL(
                        "INSERT OR IGNORE INTO confmap (carrier_id,confman) VALUES (20005,$profile)",
                    )
                    val mapped = database.rawQuery(
                        "SELECT COUNT(*) FROM confmap WHERE carrier_id IN (0,20001,20005) " +
                            "AND confman=$profile",
                        null,
                    ).use { it.moveToFirst() && it.getInt(0) == 3 }
                    check(mapped) { "The wildcard/PTCRB carrier mappings were not retained." }
                    database.setTransactionSuccessful()
                } finally {
                    database.endTransaction()
                }
                check(database.rawQuery("PRAGMA integrity_check", null).use { it.moveToFirst() && it.getString(0) == "ok" }) {
                    "The patched carrier database failed SQLite integrity checking."
                }
            } finally {
                database.close()
            }
        }

        private fun regionalPatchStatus(
            rebootRequired: Boolean? = null,
            message: String,
        ): JSONObject {
            val device = Build.DEVICE.lowercase()
            val module = File(REGIONAL_MODULE_DIR)
            val method = File(module, "mount_method").readSmallText()
            val database = regionalModuleDatabase(module)
            val manager = detectModuleManager()
            val removalPending = File(module, "remove").isFile
            val pendingReboot = File(module, ".pending_reboot").isFile
            val patchedSha = File(module, "patched.sha256").readSmallText()
            val liveSha = runCatching {
                File(REGIONAL_SOURCE_DB).takeIf { it.isFile && patchedSha.isNotBlank() }?.sha256().orEmpty()
            }.getOrDefault("")
            val active = patchedSha.isNotBlank() && liveSha.equals(patchedSha, ignoreCase = true)
            val mountingReady = method == "single-file-bind" ||
                manager != ModuleManager.KERNELSU || File(KERNELSU_METAMODULE).exists()
            return JSONObject()
                .put("supported", device in TENSOR_DEVICES)
                .put("magiskAvailable", manager != null)
                .put("rootManager", manager?.label.orEmpty())
                .put("sourceAvailable", File(REGIONAL_SOURCE_DB).isFile)
                .put("installed", database.isFile)
                .put("active", active)
                .put("mountingReady", mountingReady)
                .put("mountMethod", method)
                .put("bootMountStatus", File(module, "bind.status").readSmallText())
                .put("removalPending", removalPending)
                .put("rebootRequired", rebootRequired ?: (pendingReboot || removalPending))
                .put("device", device)
                .put("sourceSha256", File(module, "source.sha256").readSmallText())
                .put("patchedSha256", patchedSha)
                .put("message", message)
        }

        private fun regionalPatchStatusMessage(): String {
            val device = Build.DEVICE.lowercase()
            val module = File(REGIONAL_MODULE_DIR)
            val database = regionalModuleDatabase(module)
            val method = File(module, "mount_method").readSmallText()
            val bootStatus = File(module, "bind.status").readSmallText()
            val manager = detectModuleManager()
            val patchedSha = File(module, "patched.sha256").readSmallText()
            val active = runCatching {
                patchedSha.isNotBlank() && File(REGIONAL_SOURCE_DB).sha256().equals(patchedSha, ignoreCase = true)
            }.getOrDefault(false)
            return when {
                device !in TENSOR_DEVICES -> "This device is not in the validated Tensor Pixel list."
                manager == null ->
                    "A module manager (Magisk, KernelSU or APatch) is required; Shizuku cannot overlay vendor firmware."
                !File(REGIONAL_SOURCE_DB).isFile -> "The Tensor carrier database was not found on this firmware."
                File(module, "remove").isFile -> "Removal is scheduled. Reboot to restore the stock modem database."
                File(module, ".pending_reboot").isFile -> "Patch installed. Reboot is required before it becomes active."
                database.isFile && active && bootStatus == "active-late-load" ->
                    "The patched regional carrier database was mounted after boot by KernelSU late-load " +
                        "(temporary root). The modem read the stock database at boot, so toggle airplane mode " +
                        "or reinsert the SIM before judging the result. Temporary root must be applied again " +
                        "after every reboot."
                database.isFile && active ->
                    "The patched regional carrier database is mounted."
                database.isFile && method == "single-file-bind" ->
                    "Single-file boot mount is inactive. " + if (bootStatus.isNotBlank()) {
                        "Boot result: $bootStatus."
                    } else {
                        "Confirm the module is enabled in KernelSU and reboot. No metamodule is required."
                    }
                database.isFile && manager == ModuleManager.KERNELSU && !File(KERNELSU_METAMODULE).exists() ->
                    "The old overlay module is inactive. Tap Revalidate for this firmware to replace it with " +
                        "a single-file boot mount, then reboot. The replacement needs no metamodule."
                database.isFile ->
                    "The patch module is installed, but the live modem database does not match it. Reboot and check " +
                        "that your root manager is mounting system modules."
                else -> "Ready for schema validation and systemless installation."
            }
        }

        private fun cacheDirectory(): File =
            File("/data/local/tmp/pixelims5g").apply {
                check(mkdirs() || isDirectory) { "Unable to access the root staging directory." }
            }

        private fun regionalModuleDatabase(module: File): File =
            if (File(module, "mount_method").readSmallText() == "single-file-bind") {
                File(module, "files/cfg.db")
            } else {
                File(module, "system/vendor/firmware/carrierconfig/cfg.db")
            }

        private fun readFileSelinuxContext(path: String): String? {
            val listing = runCommand("/system/bin/ls", "-Zd", path)
            if (listing.exitCode != 0) return null
            return listing.output.split(Regex("\\s+")).firstOrNull {
                it.matches(Regex("u:object_r:[a-zA-Z0-9_]+:s0(?::[a-zA-Z0-9_,.-]+)?"))
            }
        }

        /** Read-only evidence; collecting it does not mount, relabel, install or enable anything. */
        private fun readRegionalOverlayEvidence(): String = buildString {
            val module = File(REGIONAL_MODULE_DIR)
            appendLine("rootManager=${detectModuleManager()?.label.orEmpty()}")
            appendLine("metamodulePresent=${File(KERNELSU_METAMODULE).exists()}")
            appendLine("moduleDisabled=${File(module, "disable").exists()}")
            appendLine("moduleRemovalPending=${File(module, "remove").exists()}")
            appendLine("moduleSkipMount=${File(module, "skip_mount").exists()}")
            appendLine("mountMethod=${File(module, "mount_method").readSmallText()}")
            appendLine("bootMountStatus=${File(module, "bind.status").readSmallText()}")
            appendLine("singleFileSourceLabel=${readFileSelinuxContext(File(module, "files/cfg.db").path)}")
            regionalOverlayLabelPaths.forEach { (reference, relative) ->
                appendLine("$reference: live=${readFileSelinuxContext(reference) ?: "unreadable"}, " +
                    "staged=${readFileSelinuxContext("$REGIONAL_MODULE_DIR/$relative") ?: "unreadable"}")
            }
            listOf("/proc/self/mountinfo", "/proc/1/mountinfo").forEach { path ->
                appendLine("[$path vendor/system/overlay mounts]")
                runCatching {
                    File(path).useLines { lines ->
                        lines.filter {
                            it.contains("/vendor") || it.contains("/system") ||
                                it.contains("mountify") || it.contains(" - overlay ")
                        }.take(40).forEach { appendLine(it) }
                    }
                }.onFailure { appendLine("Unavailable: ${it.javaClass.simpleName}") }
            }
        }

        private fun findExecutable(paths: List<String>): String? =
            paths.firstOrNull { File(it).canExecute() }

        private fun File.readSmallText(): String =
            runCatching { if (isFile && length() < 512) readText().trim() else "" }.getOrDefault("")

        private fun File.sha256(): String {
            val digest = MessageDigest.getInstance("SHA-256")
            inputStream().buffered().use { input ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }

        private val ALLOWED_SERVICES = setOf(
            "carrier_config",
            "phone",
            "iphonesubinfo",
            "isub",
            "power",
            "activity",
            "wifi",
            "statusbar",
            "telephony.oem.oemrilhook",
        )

        private val ALLOWED_PROPERTIES = setOf(
            "persist.dbg.ims_volte_enable",
            "persist.dbg.volte_avail_ovr",
            "persist.dbg.wfc_avail_ovr",
            "persist.dbg.vt_avail_ovr",
            "persist.radio.is_vonr_enabled_0",
            "persist.radio.is_vonr_enabled_1",
        )
        private val ALLOWED_PROPERTY_VALUES = setOf("", "0", "1", "false", "true")

        private const val REGIONAL_SOURCE_DB = "/vendor/firmware/carrierconfig/cfg.db"
        private const val REGIONAL_MODULE_DIR = "/data/adb/modules/pixelims5g_region"
        private const val CAPABILITY_TABLE = "/vendor/firmware/uecapconfig/ap_plmn_mapping.binarypb"
        private const val CAPABILITY_MODULE_DIR = "/data/adb/modules/pixelims5g_uecap"
        private const val KERNELSU_METAMODULE = "/data/adb/metamodule"
        private val MAGISK_CANDIDATES = listOf(
            "/system_ext/bin/magisk",
            "/sbin/magisk",
            "/data/adb/magisk/magisk",
        )
        private val MAGISK_POLICY_CANDIDATES = listOf(
            "/system_ext/bin/magiskpolicy",
            "/sbin/magiskpolicy",
            "/data/adb/magisk/magiskpolicy",
            "/data/adb/ap/bin/magiskpolicy",
        )
        private const val RADIO_DATA_ROOT = "/data/vendor/radio"
        private const val DEFAULT_RIL_LOG_DIR = "$RADIO_DATA_ROOT/sit-ril"
        private const val UECAP_LOG_DIR = "$RADIO_DATA_ROOT/modem_temp_file"
        private const val EXTENDED_LOG_DIR = "$RADIO_DATA_ROOT/extended_logs"
        private const val RADIO_LOG_FILE_LIMIT = 16 * 1024 * 1024
        private const val RADIO_LOG_TOTAL_LIMIT = 64L * 1024 * 1024
        private const val RADIO_LOG_FILE_COUNT_LIMIT = 40
        private const val VENDOR_DATA_ROOT = "/data/vendor"
        private const val DEFAULT_MODEM_LOG_DIR = "$VENDOR_DATA_ROOT/slog"
        private const val DEFAULT_FINISHED_MODEM_LOG_DIR = "$VENDOR_DATA_ROOT/radio/logs/always-on"
        private const val MODEM_LOG_LOCATION_PROP = "ro.vendor.sys.modem.logging.loc"
        private const val MODEM_LOG_PATH_PROP = "vendor.sys.modem.logging.log_path"
        private const val CMD = "/system/bin/cmd"
        private const val SETTINGS = "/system/bin/settings"
        private const val MODEM_LOGGING_PERSIST_PROP = "persist.vendor.sys.modem.logging.enable"
        private const val MODEM_LOGGING_SETTLE_MS = 8_000L
        private const val MODEM_LOG_FILE_COUNT_LIMIT = 60

        // Binary DM logs are copied whole (a cut file does not decode); larger ones are skipped.
        private const val MODEM_LOG_FILE_LIMIT = 128L * 1024 * 1024
        private const val MODEM_LOG_TOTAL_LIMIT = 512L * 1024 * 1024
        private const val KSUD = "/data/adb/ksud"
        private const val APD = "/data/adb/apd"
        private val TENSOR_DEVICES = setOf(
            "oriole", "raven", "bluejay",
            "panther", "cheetah", "lynx", "tangorpro", "felix",
            "shiba", "husky", "akita",
            "tokay", "caiman", "komodo", "comet", "tegu",
            "frankel", "mustang", "blazer", "rango", "stallion",
        )

        private val DIAGNOSTIC_COMMANDS = mapOf(
            "physical-live" to arrayOf("/system/bin/dumpsys", "telephony.registry"),
            "registry" to arrayOf("/system/bin/dumpsys", "telephony.registry"),
            "physical" to arrayOf("/system/bin/dumpsys", "telephony.registry"),
            "phone" to arrayOf("/system/bin/dumpsys", "activity", "service", "com.android.phone"),
            "carrier" to arrayOf("/system/bin/dumpsys", "carrier_config"),
            "properties" to arrayOf("/system/bin/getprop"),
            "radio" to arrayOf("/system/bin/logcat", "-b", "radio", "-d", "-v", "threadtime", "-t", "1200"),
        )
        private val DIAGNOSTIC_TERMS = Regex(
            "nr|5g|endc|en-dc|dcnr|dual.?connect|scg|secondary.?cell|reject|fail|cause|" +
                "registration|servicestate|physicalchannel|carrier.?aggregation|iwlan|wfc|" +
                "vowifi|epdg|ike|qns|ims",
            RegexOption.IGNORE_CASE,
        )
        private val LONG_IDENTIFIER = Regex("(?<![A-Za-z])\\+?\\d[\\d -]{8,}\\d")
        private val SENSITIVE_FIELD = Regex(
            "(?i)\\b(m?iccid|m?imsi|imei|meid|msisdn|phoneNumber|line1Number|" +
                "subscriberId)\\s*[=:]\\s*[^,\\s}]+",
        )
        private val IPV4 = Regex("\\b(?:\\d{1,3}\\.){3}\\d{1,3}\\b")
        private val IPV6 = Regex("\\b(?:[0-9a-fA-F]{1,4}:){2,}[0-9a-fA-F:]{0,39}\\b")
        private val RADIO_PROPERTY = Regex(
            "(?i)^\\[(?:gsm\\.(?:operator|sim\\.operator)\\.(?:numeric|iso-country)|" +
                "gsm\\.version\\.baseband|persist\\.(?:radio|vendor\\.radio|vendor\\.ril|vendor\\.modem)\\.|" +
                "ro\\.(?:baseband|build\\.expect\\.baseband|carrier|vendor\\.config\\.build_carrier)|" +
                "vendor\\.ril\\.(?:modem\\.cfg|sim)\\.carrier_id|vendor\\.radio\\.|ril\\.)",
        )
        private val CARRIER_CONFIG_DIAGNOSTIC = Regex(
            "(?i)5g|\\bnr[_ -]|endc|en-dc|dcnr|vonr|volte|wfc|wifi.?call|ims|" +
                "carrier.?id|subscription|sub.?id|config.?package|lte.?plus|lte_ca|" +
                "advanced.?band|unmetered.?nr|rrc",
        )

        /**
         * Root radio output can contain subscriber identifiers. Return only relevant lines and
         * redact long numeric values before the data enters the app process or a shared report.
         */
        private fun sanitizeDiagnostic(raw: String): String =
            raw.lineSequence()
                .filter { DIAGNOSTIC_TERMS.containsMatchIn(it) }
                .flatMap { line ->
                    if (line.length <= 700) {
                        sequenceOf(line)
                    } else {
                        DIAGNOSTIC_TERMS.findAll(line).take(12).map { match ->
                            line.substring(
                                (match.range.first - 140).coerceAtLeast(0),
                                (match.range.last + 320).coerceAtMost(line.length),
                            )
                        }
                    }
                }
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
                .take(260)
                .joinToString("\n") {
                    IPV6.replace(
                        IPV4.replace(
                            SENSITIVE_FIELD.replace(
                                LONG_IDENTIFIER.replace(it, "[redacted-id]"),
                            ) { match -> "${match.groupValues[1]}=[redacted]" },
                            "[redacted-ip]",
                        ),
                        "[redacted-ip]",
                    )
                }
                .take(180_000)

        private fun extractRadioProperties(raw: String): String =
            raw.lineSequence()
                .map(String::trim)
                .filter(RADIO_PROPERTY::containsMatchIn)
                .map { line ->
                    SENSITIVE_FIELD.replace(LONG_IDENTIFIER.replace(line, "[redacted-id]")) { match ->
                        "${match.groupValues[1]}=[redacted]"
                    }
                }
                .distinct()
                .sorted()
                .take(180)
                .joinToString("\n")
                .ifBlank { "No matching modem/carrier properties were exposed." }

        private fun extractCarrierConfig(raw: String): String =
            raw.lineSequence()
                .map(String::trim)
                .filter { it.isNotBlank() && CARRIER_CONFIG_DIAGNOSTIC.containsMatchIn(it) }
                .map { line ->
                    SENSITIVE_FIELD.replace(LONG_IDENTIFIER.replace(line, "[redacted-id]")) { match ->
                        "${match.groupValues[1]}=[redacted]"
                    }
                }
                .distinct()
                .take(500)
                .joinToString("\n")
                .take(180_000)
                .ifBlank { "No matching active CarrierConfig evidence was exposed." }

        private fun extractPhysicalChannels(raw: String): String {
            val scope = "scope=device-global TelephonyRegistry; subscription/phone provenance is not exposed by this API"
            val entries = Regex("\\{mConnectionStatus=[^}]+\\}")
                .findAll(raw)
                .map { it.value }
                .distinct()
                .toList()
            if (entries.isEmpty()) return "$scope\nNo active PhysicalChannelConfig entries were reported."
            fun field(entry: String, name: String): String =
                Regex("$name=([^,}]+)").find(entry)?.groupValues?.get(1)?.trim().orEmpty().ifBlank { "—" }
            return scope + "\n" + entries.mapIndexed { index, entry ->
                listOf(
                    "entry=${index + 1}",
                    "status=${field(entry, "mConnectionStatus")}",
                    "RAT=${field(entry, "mNetworkType")}",
                    "band=${field(entry, "mBand")}",
                    "PCI=${field(entry, "mPhysicalCellId")}",
                    "DL-channel=${field(entry, "mDownlinkChannelNumber")}",
                    "UL-channel=${field(entry, "mUplinkChannelNumber")}",
                    "DL-kHz=${field(entry, "mCellBandwidthDownlinkKhz")}",
                    "UL-kHz=${field(entry, "mCellBandwidthUplinkKhz")}",
                    "DL-frequency-kHz=${field(entry, "mDownlinkFrequency")}",
                    "UL-frequency-kHz=${field(entry, "mUplinkFrequency")}",
                ).joinToString(", ")
            }.joinToString("\n")
        }
    }
}

/** The root solutions that can mount a systemless module from /data/adb/modules. */
private enum class ModuleManager(val label: String, val defaultDomain: String) {
    MAGISK("Magisk", "magisk"),
    KERNELSU("KernelSU", "su"),
    APATCH("APatch", "su"),
}

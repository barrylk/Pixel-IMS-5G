package dev.bluehouse.enablevolte

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Work that changes the phone; each one is confirmed in a dialog first. */
enum class FiveGFixAction {
    AUTO,
    CARRIER_PATCH,
    CAPABILITY_PATCH,
    BOTH_PATCHES,
    REMOVE_CARRIER_PATCH,
    REMOVE_CAPABILITY_PATCH,
    REBOOT,
}

data class FiveGFixUiState(
    val loading: Boolean = true,
    val busy: FiveGFixAction? = null,
    val rootMode: Boolean = false,
    val plmn: String? = null,
    val capability: CapabilityPatchStatus? = null,
    val carrier: RegionalModemPatchStatus? = null,
    val plan: FiveGPlan? = null,
    val confirming: FiveGFixAction? = null,
    /** Result lines of the last run, kept until dismissed. */
    val outcome: List<String> = emptyList(),
    val rebootNeeded: Boolean = false,
)

/**
 * Runs "Fix 5G on this device": first reads whether the phone tells the tower its 5G bands,
 * then applies the carrier settings and only the modem patches this phone needs.
 */
class FiveGFixViewModel(
    application: Application,
    private val subId: Int,
    private val plmn: String?,
    private val allPlmns: List<String>,
) : AndroidViewModel(application) {
    private val moder = SubscriptionModer(application, subId)
    private val _state = MutableStateFlow(FiveGFixUiState(plmn = plmn))
    val state: StateFlow<FiveGFixUiState> = _state.asStateFlow()
    private var work: Job? = null

    init {
        refresh()
    }

    private fun rootReady() = PrivilegeManager.activeMode == PrivilegeMode.ROOT && PrivilegeManager.isRootReady()

    fun refresh() {
        if (work?.isActive == true) return
        work = viewModelScope.launch { reload() }
    }

    private suspend fun reload() {
        _state.value = _state.value.copy(loading = _state.value.plan == null)
        val root = rootReady()
        val (capability, carrier) = withContext(Dispatchers.IO) {
            if (root) {
                PrivilegeManager.getCapabilityPatchStatus(allPlmns.ifEmpty { listOfNotNull(plmn) }) to
                    PrivilegeManager.getRegionalModemPatchStatus()
            } else {
                null to null
            }
        }
        _state.value = _state.value.copy(
            loading = false,
            rootMode = root,
            capability = capability,
            carrier = carrier,
            plan = FiveGFixPlanner.plan(capability, carrier, plmn),
            rebootNeeded = _state.value.rebootNeeded || capability?.rebootRequired == true || carrier?.rebootRequired == true,
        )
    }

    fun request(action: FiveGFixAction) {
        if (_state.value.busy == null) _state.value = _state.value.copy(confirming = action)
    }

    fun cancel() {
        _state.value = _state.value.copy(confirming = null)
    }

    fun dismissOutcome() {
        _state.value = _state.value.copy(outcome = emptyList())
    }

    fun confirm() {
        val action = _state.value.confirming ?: return
        _state.value = _state.value.copy(confirming = null)
        if (work?.isActive == true) return
        _state.value = _state.value.copy(busy = action)
        work = viewModelScope.launch {
            val lines = withContext(Dispatchers.IO) {
                runCatching { perform(action) }.getOrElse { listOf("Stopped: ${it.message ?: "the phone refused the change"}") }
            }
            _state.value = _state.value.copy(busy = null, outcome = lines)
            if (action != FiveGFixAction.REBOOT) reload()
        }
    }

    private suspend fun perform(action: FiveGFixAction): List<String> {
        val lines = mutableListOf<String>()
        val sims = allPlmns.ifEmpty { listOfNotNull(plmn) }
        val mcc = plmn?.take(3)
        fun installCarrier() {
            val current = PrivilegeManager.getRegionalModemPatchStatus()
            if (current.installed && !ReadinessRules.canRevalidatePatch(current)) {
                lines += "Carrier database fix: already installed."
                return
            }
            if (!ReadinessRules.canInstallPatch(current) && !ReadinessRules.canRevalidatePatch(current)) {
                lines += "Carrier database fix: not available on this phone. ${current.message}".trim()
                return
            }
            val result = PrivilegeManager.installRegionalModemPatch()
            lines += "Carrier database fix: ${result.message.ifBlank { if (result.installed) "installed" else "not installed" }}"
            if (result.installed && result.rebootRequired) markReboot()
        }
        fun installCapability() {
            if (mcc == null) {
                lines += "5G band patch: no SIM network to add."
                return
            }
            val current = PrivilegeManager.getCapabilityPatchStatus(sims)
            if (current.checked && !current.tablePresent) {
                lines += "5G band patch: this phone has no band table, so there is nothing to install. " +
                    "Its modem already tells the tower its 5G bands; the carrier database fix is the one it needs."
                return
            }
            if (FiveGFixPlanner.reportFor(current, plmn) == BandReport.CARRIER_PROFILE) {
                lines += "5G band patch: your network is already in this phone's band table."
                return
            }
            val result = PrivilegeManager.installCapabilityPatch(listOf(mcc), sims)
            lines += "5G band patch: ${result.message}"
            if (result.installed && result.rebootRequired) markReboot()
        }
        when (action) {
            FiveGFixAction.AUTO -> {
                val result = moder.applyFiveGSettings()
                lines += "VoLTE: ${onOff(result.volte)}" + if (result.volteKept) ", and it stays on after a reboot" else ""
                lines += if (result.imsRegistered) {
                    "Calling: registered with your network"
                } else {
                    "Calling: your network has not registered this SIM yet. Restart the phone once. If it still does not register, " +
                        "ask your carrier whether VoLTE is active on your SIM and plan."
                }
                lines += "Wi-Fi calling (VoWiFi): " + if (result.wifiCalling) {
                    "on. It connects only if your carrier offers it on your plan"
                } else {
                    "could not be confirmed"
                }
                result.vonr?.let { lines += "VoNR: ${onOff(it)}" }
                lines += "5G (NSA + SA): ${onOff(result.nrModes)}"
                result.nrAllowed?.let { lines += "LTE and 5G allowed on this SIM: ${if (it) "yes" else "the phone refused the change"}" }
                result.endc?.let { lines += "5G next to LTE (EN-DC): ${onOff(it)}" }
                lines += "LTE+ icon: ${onOff(result.ltePlusIcon)}"
                lines += "LTE+ carrier aggregation: " + when (result.lteCa) {
                    true -> "on"
                    false -> "the modem refused it"
                    null -> "not reported by this modem"
                }
                if (!rootReady()) {
                    lines += FiveGFixPlanner.shizukuMessage(FiveGFixPlanner.shizukuNote(android.os.Build.DEVICE, plmn))
                    return lines
                }
                val plan = FiveGFixPlanner.plan(
                    PrivilegeManager.getCapabilityPatchStatus(sims),
                    PrivilegeManager.getRegionalModemPatchStatus(),
                    plmn,
                )
                lines += plan.explanation
                if (plan.needsCarrierPatch) installCarrier() else lines += "Carrier database fix: nothing to do."
                when {
                    plan.needsCapabilityPatch -> installCapability()
                    plan.capabilityMcc != null && !plan.capabilityValidated ->
                        lines += "5G band patch: not applied automatically for MCC ${plan.capabilityMcc}. Use Manual patches if you want to try it."
                    else -> lines += "5G band patch: not needed on this phone."
                }
            }
            FiveGFixAction.CARRIER_PATCH -> installCarrier()
            FiveGFixAction.CAPABILITY_PATCH -> installCapability()
            FiveGFixAction.BOTH_PATCHES -> {
                installCarrier()
                installCapability()
            }
            FiveGFixAction.REMOVE_CARRIER_PATCH -> {
                val result = PrivilegeManager.scheduleRegionalModemPatchRemoval()
                lines += "Carrier database fix: ${result.message}"
                if (result.removalPending) markReboot()
            }
            FiveGFixAction.REMOVE_CAPABILITY_PATCH -> {
                val result = PrivilegeManager.scheduleCapabilityPatchRemoval(sims)
                lines += "5G band patch: ${result.message}"
                if (result.removalPending) markReboot()
            }
            FiveGFixAction.REBOOT -> {
                CarrierModer(getApplication()).reboot("Pixel IMS 5G: load modem patches")
                lines += "Rebooting…"
            }
        }
        if (_state.value.rebootNeeded && action != FiveGFixAction.REBOOT) {
            lines += "Reboot to finish: the modem reads these files only when it starts."
        }
        return lines
    }

    private fun markReboot() {
        _state.value = _state.value.copy(rebootNeeded = true)
    }

    private fun onOff(value: Boolean) = if (value) "on" else "could not be confirmed"

    companion object {
        fun factory(application: Application, subId: Int, plmn: String?, allPlmns: List<String>): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    FiveGFixViewModel(application, subId, plmn, allPlmns) as T
            }
    }
}

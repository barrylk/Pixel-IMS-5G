package dev.bluehouse.enablevolte

import org.json.JSONObject

/** One SIM's network as the modem's capability table sees it. */
data class SimCapability(
    val plmn: String,
    /** Profile in the stock table; blank means the network falls back to the platform default. */
    val stockProfile: String,
    /** Profile the modem uses now (with any mounted patch). */
    val liveProfile: String,
) {
    val mcc: String get() = plmn.take(3)
}

data class CapabilityPatchStatus(
    /** False when the root service could not be asked at all. */
    val checked: Boolean,
    val supported: Boolean,
    val tablePresent: Boolean,
    val tableReadable: Boolean,
    val managerAvailable: Boolean,
    val rootManager: String,
    val installed: Boolean,
    val active: Boolean,
    val mountMethod: String,
    val bootMountStatus: String,
    val removalPending: Boolean,
    val rebootRequired: Boolean,
    val patchedMccs: List<String>,
    val targetProfileAvailable: Boolean,
    val sims: List<SimCapability>,
    val message: String,
) {
    companion object {
        fun fromJson(value: String): CapabilityPatchStatus {
            val json = JSONObject(value)
            val sims = json.optJSONArray("sims")
            return CapabilityPatchStatus(
                checked = json.has("tablePresent"),
                supported = json.optBoolean("supported"),
                tablePresent = json.optBoolean("tablePresent"),
                tableReadable = json.optBoolean("tableReadable"),
                managerAvailable = json.optBoolean("managerAvailable"),
                rootManager = json.optString("rootManager"),
                installed = json.optBoolean("installed"),
                active = json.optBoolean("active"),
                mountMethod = json.optString("mountMethod"),
                bootMountStatus = json.optString("bootMountStatus"),
                removalPending = json.optBoolean("removalPending"),
                rebootRequired = json.optBoolean("rebootRequired"),
                patchedMccs = json.optString("patchedMccs").split(',').map { it.trim() }.filter { it.isNotEmpty() },
                targetProfileAvailable = json.optBoolean("targetProfileAvailable"),
                sims = (0 until (sims?.length() ?: 0)).map { i ->
                    val sim = sims!!.getJSONObject(i)
                    SimCapability(sim.optString("plmn"), sim.optString("stockProfile"), sim.optString("liveProfile"))
                },
                message = json.optString("message"),
            )
        }

        fun unavailable(message: String) = CapabilityPatchStatus(
            checked = false, supported = false, tablePresent = false, tableReadable = false, managerAvailable = false,
            rootManager = "", installed = false, active = false, mountMethod = "", bootMountStatus = "",
            removalPending = false, rebootRequired = false, patchedMccs = emptyList(),
            targetProfileAvailable = false, sims = emptyList(), message = message,
        )
    }
}

/** What the phone tells the tower about 5G for one SIM. */
enum class BandReport {
    /** No capability table: the modem builds its own report with every 5G band (Pixel 6 to 8). */
    OWN_REPORT,
    /** The network has its own profile, so the carrier's 5G bands are reported. */
    CARRIER_PROFILE,
    /** The network is missing from the table: the default profile reports no 5G bands. */
    HIDDEN,
    /** Our capability patch is mounted and the network now gets the 5G profile. */
    FIXED_BY_PATCH,
    /** Installed but needs a reboot before the modem reads it. */
    FIX_PENDING_REBOOT,
    /** Could not be read (no root, unreadable table). */
    UNKNOWN,
}

data class FiveGPlan(
    val report: BandReport,
    /** The original cfg.db regional patch (it_iliad wildcard mapping) should be installed. */
    val needsCarrierPatch: Boolean,
    /** The new 5G band capability patch should be installed for [capabilityMcc]. */
    val needsCapabilityPatch: Boolean,
    /** Country that is missing from the table, when the phone hides its 5G bands. */
    val capabilityMcc: String?,
    /** The country was verified on air; other countries are offered only as a manual option. */
    val capabilityValidated: Boolean,
    val explanation: String,
)

/** What a user without root (built-in access or Shizuku) should know about the modem half of Fix 5G on this phone. */
enum class ShizukuFiveGNote {
    /** Pixel 6 to 8 on a Sri Lankan SIM: 5G needs the carrier database (cfg.db) patch. */
    NEEDS_ROOT_FOR_CARRIER_PATCH,
    /** Pixel 9 / 10 on a Sri Lankan SIM: 5G needs the carrier database patch and the 5G band patch. */
    NEEDS_ROOT_FOR_BOTH_PATCHES,
    /** Pixel 6 to 8 elsewhere: the carrier may or may not have a 5G profile in cfg.db. */
    ROOT_MAY_BE_NEEDED,
    /** Pixel 9 / 10 elsewhere: the network may also be missing from the modem's 5G band table; only root can check. */
    ROOT_TO_CHECK,
    /** A device this app does not know. */
    UNKNOWN_DEVICE,
    ;

    /** 5G is known not to work without root here, rather than only possibly needing it. */
    val needsRoot: Boolean get() = this == NEEDS_ROOT_FOR_CARRIER_PATCH || this == NEEDS_ROOT_FOR_BOTH_PATCHES
}

object FiveGFixPlanner {
    /** Pixel 6 to 8 (and Tablet/Fold): verified on a Pixel 7 Pro to have no network-to-capability table. */
    private val OWN_REPORT_DEVICES = setOf(
        "oriole", "raven", "bluejay", "panther", "cheetah", "lynx", "tangorpro", "felix", "shiba", "husky", "akita",
    )

    /** Pixel 10 family: verified to pick its 5G bands from the table (Pixel 10 Pro XL, 2026-12-03). */
    private val TABLE_DEVICES_VERIFIED = setOf("frankel", "blazer", "mustang", "rango", "stallion")

    /** Pixel 9 family: same modem generation; a Sri Lankan SIM needs both patches here too. */
    private val TABLE_DEVICES_LIKELY = setOf("tokay", "caiman", "komodo", "comet", "tegu")

    /**
     * Countries whose carriers have no profile of their own in cfg.db. They fall back to the `wildcard`
     * profile, which has no 5G, so no Pixel gets 5G there without the carrier database patch.
     * Sri Lanka: 413-01, 413-02, 413-05 and 413-08; confirmed by field tests.
     */
    private val MCCS_WITHOUT_CARRIER_PROFILE = setOf("413")

    /** Without root the modem's files cannot be read, so this works from the model and the SIM's country only. */
    fun shizukuNote(device: String, plmn: String?): ShizukuFiveGNote {
        val d = device.lowercase()
        val noCarrierProfile = plmn?.take(3) in MCCS_WITHOUT_CARRIER_PROFILE
        return when (d) {
            in OWN_REPORT_DEVICES ->
                if (noCarrierProfile) ShizukuFiveGNote.NEEDS_ROOT_FOR_CARRIER_PATCH else ShizukuFiveGNote.ROOT_MAY_BE_NEEDED
            in TABLE_DEVICES_VERIFIED, in TABLE_DEVICES_LIKELY ->
                if (noCarrierProfile) ShizukuFiveGNote.NEEDS_ROOT_FOR_BOTH_PATCHES else ShizukuFiveGNote.ROOT_TO_CHECK
            else -> ShizukuFiveGNote.UNKNOWN_DEVICE
        }
    }

    fun shizukuTitle(note: ShizukuFiveGNote): String =
        if (note.needsRoot) "5G on this phone needs root" else "5G may need root on this phone"

    fun shizukuMessage(note: ShizukuFiveGNote): String = when (note) {
        ShizukuFiveGNote.NEEDS_ROOT_FOR_CARRIER_PATCH ->
            "With a Sri Lankan SIM, 5G on a Pixel 6, 7 or 8 needs root (KernelSU, Magisk or APatch) for the carrier database (cfg.db) patch: " +
                "the modem has no 5G profile for Sri Lankan networks. VoLTE and LTE+ still work without root."
        ShizukuFiveGNote.NEEDS_ROOT_FOR_BOTH_PATCHES ->
            "With a Sri Lankan SIM, 5G on a Pixel 9 or 10 needs root (KernelSU, Magisk or APatch) for two patches: " +
                "the carrier database (cfg.db) patch and the 5G band patch. VoLTE and LTE+ still work without root."
        ShizukuFiveGNote.ROOT_MAY_BE_NEEDED ->
            "These settings may not be enough for 5G. If 5G does not appear, the modem may have no 5G profile for your carrier; " +
                "the carrier database (cfg.db) patch may help, and it needs root."
        ShizukuFiveGNote.ROOT_TO_CHECK ->
            "These settings may not be enough for 5G. If 5G does not appear, the modem may have no 5G profile for your carrier " +
                "or may be hiding its 5G bands; checking that and installing the patches needs root."
        ShizukuFiveGNote.UNKNOWN_DEVICE ->
            "These settings may not be enough for 5G. Checking the modem and installing its patches needs root."
    }

    /**
     * Whether "Install both patches" has anything to do. Every supported Tensor Pixel qualifies:
     * the carrier database patch exists for all of them, and the 5G band patch is added where the
     * modem uses a band table (Pixel 9 and 10).
     */
    fun canInstallBoth(carrier: RegionalModemPatchStatus?, capability: CapabilityPatchStatus?, plmn: String?): Boolean {
        val carrierPossible = carrier != null &&
            (ReadinessRules.canInstallPatch(carrier) || ReadinessRules.canRevalidatePatch(carrier))
        return carrierPossible || canInstallBandPatch(capability, plmn)
    }

    fun canInstallBandPatch(capability: CapabilityPatchStatus?, plmn: String?): Boolean =
        !plmn.isNullOrBlank() && capability?.tablePresent == true && capability.targetProfileAvailable && capability.managerAvailable

    fun reportFor(status: CapabilityPatchStatus?, plmn: String?): BandReport {
        if (status == null || !status.checked || plmn.isNullOrBlank()) return BandReport.UNKNOWN
        if (!status.tablePresent) return BandReport.OWN_REPORT
        if (!status.tableReadable) return BandReport.UNKNOWN
        val sim = status.sims.firstOrNull { it.plmn == plmn } ?: return BandReport.UNKNOWN
        val coveredByPatch = sim.mcc in status.patchedMccs
        return when {
            sim.stockProfile.isNotBlank() -> BandReport.CARRIER_PROFILE
            status.active && coveredByPatch && sim.liveProfile.isNotBlank() && !status.removalPending -> BandReport.FIXED_BY_PATCH
            status.installed && coveredByPatch && !status.removalPending && !status.active -> BandReport.FIX_PENDING_REBOOT
            sim.liveProfile.isNotBlank() && !status.removalPending -> BandReport.CARRIER_PROFILE
            else -> BandReport.HIDDEN
        }
    }

    /**
     * A phone that reports its 5G bands needs only the original carrier-database fix; a phone
     * that hides them also needs the 5G band capability patch.
     */
    fun plan(
        capability: CapabilityPatchStatus?,
        carrier: RegionalModemPatchStatus?,
        plmn: String?,
    ): FiveGPlan {
        val report = reportFor(capability, plmn)
        val needsCarrier = carrier != null && carrier.supported && carrier.magiskAvailable &&
            carrier.sourceAvailable && !carrier.installed
        val mcc = plmn?.take(3)?.takeIf { it.length == 3 }
        val hidden = report == BandReport.HIDDEN && capability?.targetProfileAvailable == true && capability.managerAvailable
        val validated = mcc != null && mcc in UeCapabilityMap.VALIDATED_MCCS
        val explanation = when (report) {
            BandReport.OWN_REPORT ->
                "This phone builds its own 5G capability report, so the tower already sees its 5G bands. The carrier settings and the original carrier-database fix are enough."
            BandReport.CARRIER_PROFILE ->
                "This network has a 5G profile on this phone, so the tower already sees its 5G bands. The carrier settings and the original carrier-database fix are enough."
            BandReport.FIXED_BY_PATCH -> "The 5G band patch is active: this phone now tells the tower its 5G bands."
            BandReport.FIX_PENDING_REBOOT -> "The 5G band patch is installed. Reboot so the modem reads it."
            BandReport.HIDDEN -> when {
                capability?.targetProfileAvailable != true ->
                    "This phone does not tell the tower it has 5G bands on this network, and this firmware has no 5G profile to borrow."
                validated ->
                    "This phone does not tell the tower it has 5G bands on this network: the network is missing from the modem's capability table. It needs the 5G band patch together with the original fix."
                else ->
                    "This phone does not tell the tower it has 5G bands on this network. The 5G band patch is verified only in Sri Lanka, so for your country it is offered as a manual option."
            }
            BandReport.UNKNOWN -> "The modem's capability table could not be checked. Root access is needed to read it."
        }
        return FiveGPlan(
            report = report,
            needsCarrierPatch = needsCarrier,
            needsCapabilityPatch = hidden && validated,
            capabilityMcc = if (hidden) mcc else null,
            capabilityValidated = validated,
            explanation = explanation,
        )
    }
}

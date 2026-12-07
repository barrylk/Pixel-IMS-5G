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

/** What a Shizuku user should know about the modem half of Fix 5G on this phone. */
enum class ShizukuFiveGNote {
    /** Pixel 6 to 8: the modem reports its own 5G bands, so the settings Shizuku applies are the fix. */
    SETTINGS_ENOUGH,
    /** Pixel 10 on a Sri Lankan SIM: the phone hides its 5G bands; only the root 5G band patch fixes it. */
    NEEDS_ROOT_FOR_5G_BANDS,
    /** Pixel 9 / 10 elsewhere: the network may or may not be in the modem's table; only root can check. */
    ROOT_TO_CHECK,
    /** A device this app does not know. */
    UNKNOWN_DEVICE,
}

object FiveGFixPlanner {
    /** Pixel 6 to 8 (and Tablet/Fold): verified on a Pixel 7 Pro to have no network-to-capability table. */
    private val OWN_REPORT_DEVICES = setOf(
        "oriole", "raven", "bluejay", "panther", "cheetah", "lynx", "tangorpro", "felix", "shiba", "husky", "akita",
    )

    /** Pixel 10 family: verified to pick its 5G bands from the table (Pixel 10 Pro XL, 2026-12-03). */
    private val TABLE_DEVICES_VERIFIED = setOf("frankel", "blazer", "mustang", "rango", "stallion")

    /** Pixel 9 family: same modem generation, table not yet verified on hardware. */
    private val TABLE_DEVICES_LIKELY = setOf("tokay", "caiman", "komodo", "comet", "tegu")

    /** Shizuku cannot read the modem's table, so this works from the model and the SIM's country only. */
    fun shizukuNote(device: String, plmn: String?): ShizukuFiveGNote {
        val d = device.lowercase()
        val mcc = plmn?.take(3)
        return when {
            d in OWN_REPORT_DEVICES -> ShizukuFiveGNote.SETTINGS_ENOUGH
            d in TABLE_DEVICES_VERIFIED && mcc != null && mcc in UeCapabilityMap.VALIDATED_MCCS -> ShizukuFiveGNote.NEEDS_ROOT_FOR_5G_BANDS
            d in TABLE_DEVICES_VERIFIED || d in TABLE_DEVICES_LIKELY -> ShizukuFiveGNote.ROOT_TO_CHECK
            else -> ShizukuFiveGNote.UNKNOWN_DEVICE
        }
    }

    fun shizukuMessage(note: ShizukuFiveGNote): String = when (note) {
        ShizukuFiveGNote.SETTINGS_ENOUGH ->
            "Shizuku is enough for 5G on this phone: its modem reports its own 5G bands, so Fix 5G's carrier settings do the work. " +
                "The original carrier database fix needs root and helps only on some networks."
        ShizukuFiveGNote.NEEDS_ROOT_FOR_5G_BANDS ->
            "On a Pixel 10 in Sri Lanka, Fix 5G's settings are not enough on their own: the modem hides its 5G bands from the tower. " +
                "The 5G band patch fixes that, and it needs root (KernelSU, Magisk or APatch). Shizuku cannot mount modem files."
        ShizukuFiveGNote.ROOT_TO_CHECK ->
            "Fix 5G applies the carrier settings with Shizuku. If 5G still does not appear, this phone may be hiding its 5G bands " +
                "on your network; only root can check the modem's table and install the 5G band patch."
        ShizukuFiveGNote.UNKNOWN_DEVICE ->
            "Fix 5G applies the carrier settings with Shizuku. Checking the modem and installing its patches needs root."
    }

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

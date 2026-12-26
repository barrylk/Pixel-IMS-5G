package dev.bluehouse.enablevolte

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FiveGFixPlannerTest {
    private fun capability(
        tablePresent: Boolean = true,
        stock: String = "",
        live: String = stock,
        installed: Boolean = false,
        active: Boolean = false,
        patched: List<String> = emptyList(),
        target: Boolean = true,
        plmn: String = "41302",
    ) = CapabilityPatchStatus(
        checked = true, supported = true, tablePresent = tablePresent, tableReadable = tablePresent,
        managerAvailable = true, rootManager = "KernelSU", installed = installed, active = active,
        mountMethod = "", bootMountStatus = "", removalPending = false, rebootRequired = installed && !active,
        patchedMccs = patched, targetProfileAvailable = target,
        sims = if (tablePresent) listOf(SimCapability(plmn, stock, live)) else emptyList(), message = "",
    )

    private fun carrier(installed: Boolean = false) = RegionalModemPatchStatus(
        supported = true, magiskAvailable = true, sourceAvailable = true, installed = installed, active = installed,
        mountingReady = true, removalPending = false, rebootRequired = false, device = "mustang",
        sourceSha256 = "", patchedSha256 = "", message = "",
    )

    @Test
    fun pixel10InSriLankaNeedsBothPatches() {
        val plan = FiveGFixPlanner.plan(capability(), carrier(), "41302")
        assertEquals(BandReport.HIDDEN, plan.report)
        assertTrue(plan.needsCapabilityPatch)
        assertTrue(plan.needsCarrierPatch)
        assertEquals("413", plan.capabilityMcc)
    }

    @Test
    fun phonesWithoutTheTableNeedOnlyTheOriginalFix() {
        val plan = FiveGFixPlanner.plan(capability(tablePresent = false), carrier(), "41302")
        assertEquals(BandReport.OWN_REPORT, plan.report)
        assertFalse(plan.needsCapabilityPatch)
        assertTrue(plan.needsCarrierPatch)
    }

    @Test
    fun aListedNetworkAlreadyReportsItsBands() {
        val plan = FiveGFixPlanner.plan(capability(stock = "IN_GEN", plmn = "40420"), carrier(installed = true), "40420")
        assertEquals(BandReport.CARRIER_PROFILE, plan.report)
        assertFalse(plan.needsCapabilityPatch)
        assertFalse(plan.needsCarrierPatch)
    }

    @Test
    fun anActivePatchIsRecognisedAndNotReinstalled() {
        val status = capability(live = "IN_GEN", installed = true, active = true, patched = listOf("413"))
        assertEquals(BandReport.FIXED_BY_PATCH, FiveGFixPlanner.reportFor(status, "41302"))
        assertFalse(FiveGFixPlanner.plan(status, carrier(installed = true), "41302").needsCapabilityPatch)
    }

    @Test
    fun anInstalledPatchWaitsForReboot() {
        val status = capability(installed = true, patched = listOf("413"))
        assertEquals(BandReport.FIX_PENDING_REBOOT, FiveGFixPlanner.reportFor(status, "41302"))
    }

    @Test
    fun unvalidatedCountriesAreOnlyOfferedManually() {
        val plan = FiveGFixPlanner.plan(capability(plmn = "47001"), carrier(), "47001")
        assertEquals(BandReport.HIDDEN, plan.report)
        assertFalse(plan.needsCapabilityPatch)
        assertEquals("470", plan.capabilityMcc)
        assertFalse(plan.capabilityValidated)
    }

    @Test
    fun firmwareWithoutTheTargetProfileGetsNoCapabilityPatch() {
        val plan = FiveGFixPlanner.plan(capability(target = false), carrier(), "41302")
        assertFalse(plan.needsCapabilityPatch)
        assertNull(plan.capabilityMcc)
    }

    @Test
    fun bothPatchesAreOfferedOnEveryPixelThatCanTakeOne() {
        // Pixel 6 to 8: no band table, the carrier database is the part that changes something.
        assertTrue(FiveGFixPlanner.canInstallBoth(carrier(), capability(tablePresent = false), "41302"))
        assertFalse(FiveGFixPlanner.canInstallBandPatch(capability(tablePresent = false), "41302"))
        // Pixel 9 and 10 take the band patch even when the carrier part is already there.
        assertTrue(FiveGFixPlanner.canInstallBandPatch(capability(), "41302"))
        // Neither without root or without a SIM network.
        assertFalse(FiveGFixPlanner.canInstallBoth(null, CapabilityPatchStatus.unavailable("Root mode is required."), "41302"))
        assertFalse(FiveGFixPlanner.canInstallBandPatch(capability(), null))
    }

    @Test
    fun withoutRootNothingIsClaimed() {
        val plan = FiveGFixPlanner.plan(CapabilityPatchStatus.unavailable("Root mode is required."), null, "41302")
        assertEquals(BandReport.UNKNOWN, plan.report)
        assertFalse(plan.needsCapabilityPatch)
        assertFalse(plan.needsCarrierPatch)
    }

    private val pixel6To8 = listOf(
        "oriole", "raven", "bluejay", "panther", "cheetah", "lynx", "tangorpro", "felix", "shiba", "husky", "akita",
    )
    private val pixel9And10 = listOf(
        "tokay", "caiman", "komodo", "comet", "tegu", "frankel", "blazer", "mustang", "rango", "stallion",
    )

    @Test
    fun withASriLankanSimEveryPixelNeedsRootFor5G() {
        for (plmn in listOf("41301", "41302", "41305", "41308")) {
            for (device in pixel6To8) {
                assertEquals(device, ShizukuFiveGNote.NEEDS_ROOT_FOR_CARRIER_PATCH, FiveGFixPlanner.shizukuNote(device, plmn))
            }
            for (device in pixel9And10) {
                assertEquals(device, ShizukuFiveGNote.NEEDS_ROOT_FOR_BOTH_PATCHES, FiveGFixPlanner.shizukuNote(device, plmn))
            }
        }
    }

    @Test
    fun elsewhereOrWithoutASimRootMayBeNeeded() {
        for (plmn in listOf("40420", "", null)) {
            for (device in pixel6To8) {
                assertEquals(device, ShizukuFiveGNote.ROOT_MAY_BE_NEEDED, FiveGFixPlanner.shizukuNote(device, plmn))
            }
            for (device in pixel9And10) {
                assertEquals(device, ShizukuFiveGNote.ROOT_TO_CHECK, FiveGFixPlanner.shizukuNote(device, plmn))
            }
        }
        assertEquals(ShizukuFiveGNote.ROOT_TO_CHECK, FiveGFixPlanner.shizukuNote("MUSTANG", null))
        assertEquals(ShizukuFiveGNote.UNKNOWN_DEVICE, FiveGFixPlanner.shizukuNote("generic", "41302"))
    }

    @Test
    fun sriLankanMessagesNameThePatchesAndWhatWorksWithoutRoot() {
        val carrierOnly = FiveGFixPlanner.shizukuMessage(ShizukuFiveGNote.NEEDS_ROOT_FOR_CARRIER_PATCH)
        val both = FiveGFixPlanner.shizukuMessage(ShizukuFiveGNote.NEEDS_ROOT_FOR_BOTH_PATCHES)
        for (message in listOf(carrierOnly, both)) {
            assertTrue(message, message.contains("needs root"))
            assertTrue(message, message.contains("cfg.db"))
            assertTrue(message, message.contains("VoLTE and LTE+ still work without root"))
        }
        assertFalse(carrierOnly.contains("5G band patch"))
        assertTrue(both.contains("5G band patch"))
    }

    @Test
    fun noNoteClaimsTheSettingsAloneAreEnough() {
        for (note in ShizukuFiveGNote.values()) {
            val title = FiveGFixPlanner.shizukuTitle(note)
            val message = FiveGFixPlanner.shizukuMessage(note)
            assertEquals(if (note.needsRoot) "5G on this phone needs root" else "5G may need root on this phone", title)
            assertTrue(message, message.contains("needs root"))
            if (!note.needsRoot) assertTrue(message, message.contains("may not be enough for 5G"))
        }
    }

    @Test
    fun statusJsonRoundTrips() {
        val json = """{"supported":true,"tablePresent":true,"tableReadable":true,"managerAvailable":true,
            "rootManager":"KernelSU","installed":true,"active":true,"patchedMccs":"413","targetProfileAvailable":true,
            "sims":[{"plmn":"41302","stockProfile":"","liveProfile":"IN_GEN"}],"message":"ok"}"""
        val status = CapabilityPatchStatus.fromJson(json)
        assertTrue(status.checked)
        assertEquals(listOf("413"), status.patchedMccs)
        assertEquals("IN_GEN", status.sims.single().liveProfile)
        assertEquals(BandReport.FIXED_BY_PATCH, FiveGFixPlanner.reportFor(status, "41302"))
    }
}

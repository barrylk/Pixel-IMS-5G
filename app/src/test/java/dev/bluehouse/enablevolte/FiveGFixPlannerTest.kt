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
    fun withoutRootNothingIsClaimed() {
        val plan = FiveGFixPlanner.plan(CapabilityPatchStatus.unavailable("Root mode is required."), null, "41302")
        assertEquals(BandReport.UNKNOWN, plan.report)
        assertFalse(plan.needsCapabilityPatch)
        assertFalse(plan.needsCarrierPatch)
    }

    @Test
    fun shizukuNoteFollowsModelAndCountry() {
        assertEquals(ShizukuFiveGNote.SETTINGS_ENOUGH, FiveGFixPlanner.shizukuNote("cheetah", "41302"))
        assertEquals(ShizukuFiveGNote.NEEDS_ROOT_FOR_5G_BANDS, FiveGFixPlanner.shizukuNote("mustang", "41302"))
        assertEquals(ShizukuFiveGNote.ROOT_TO_CHECK, FiveGFixPlanner.shizukuNote("mustang", "40420"))
        assertEquals(ShizukuFiveGNote.ROOT_TO_CHECK, FiveGFixPlanner.shizukuNote("tokay", "41302"))
        assertEquals(ShizukuFiveGNote.UNKNOWN_DEVICE, FiveGFixPlanner.shizukuNote("generic", "41302"))
        assertEquals(ShizukuFiveGNote.ROOT_TO_CHECK, FiveGFixPlanner.shizukuNote("MUSTANG", null))
        assertTrue(FiveGFixPlanner.shizukuMessage(ShizukuFiveGNote.NEEDS_ROOT_FOR_5G_BANDS).contains("needs root"))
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

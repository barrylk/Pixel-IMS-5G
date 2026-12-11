package dev.bluehouse.enablevolte

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShizukuAccessTest {
    private val official = 1086L
    private val updated = 1361L

    private fun evaluate(
        version: Long? = updated,
        connected: Boolean = false,
        granted: Boolean = false,
        denied: Boolean = false,
        sdk: Int = 37,
    ) = ShizukuAccess.evaluate(version, connected, granted, denied, sdk)

    @Test
    fun connectedAndAllowedIsNoProblem() {
        assertNull(evaluate(connected = true, granted = true))
        // Even official Shizuku works on Android 17 once the prompt has been accepted.
        assertNull(evaluate(version = official, connected = true, granted = true))
    }

    @Test
    fun eachStateHasItsOwnIssue() {
        assertEquals(ShizukuIssue.NOT_INSTALLED, evaluate(version = null)?.issue)
        assertEquals(ShizukuIssue.NOT_CONNECTED, evaluate()?.issue)
        assertEquals(ShizukuIssue.NOT_ALLOWED, evaluate(connected = true)?.issue)
        assertEquals(ShizukuIssue.DENIED, evaluate(connected = true, denied = true)?.issue)
    }

    @Test
    fun suiWithoutTheShizukuPackageStillConnects() {
        assertEquals(ShizukuIssue.NOT_ALLOWED, evaluate(version = null, connected = true)?.issue)
    }

    @Test
    fun officialShizukuIsCalledOutdatedOnlyOnAndroid17() {
        assertTrue(evaluate(version = official)!!.outdatedForAndroid17)
        assertTrue(evaluate(version = official)!!.detail.contains("0 applications"))
        assertFalse(evaluate(version = official, sdk = 36)!!.outdatedForAndroid17)
        assertFalse(evaluate(version = updated)!!.outdatedForAndroid17)
    }

    @Test
    fun deniedInAnEmptyListLeadsToTheUpdatedBuild() {
        assertEquals("Get updated Shizuku", evaluate(version = official, connected = true, denied = true)?.action)
        assertEquals("Open Shizuku", evaluate(connected = true, denied = true)?.action)
    }

    @Test
    fun downloadLinkFollowsTheAndroidVersion() {
        assertEquals(ShizukuAccess.ANDROID_17_URL, ShizukuAccess.downloadUrl(37))
        assertEquals(ShizukuAccess.OFFICIAL_URL, ShizukuAccess.downloadUrl(36))
    }
}

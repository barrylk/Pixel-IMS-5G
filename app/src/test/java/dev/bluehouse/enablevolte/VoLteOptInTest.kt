package dev.bluehouse.enablevolte

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoLteOptInTest {
    private class Phone(
        var optIn: Boolean = false,
        var callingSwitch: Boolean = false,
        val switchWorks: Boolean = true,
        val writeFails: Boolean = false,
        val readFails: Boolean = false,
    ) {
        var claimed: Boolean? = null
        private val optInControl = VoLteOptIn(
            readOptIn = { if (readFails) error("unsupported") else optIn },
            writeOptIn = { if (writeFails) throw SecurityException("refused") else optIn = it },
            turnOnCallingSwitch = {
                if (switchWorks) callingSwitch = true
                callingSwitch
            },
        )

        fun set(enabled: Boolean) = optInControl.set(enabled) { claimed = it }
    }

    @Test
    fun turningOnAlsoTurnsOnTheCallingSwitch() {
        val phone = Phone()
        assertTrue(phone.set(true))
        assertTrue(phone.optIn)
        assertTrue(phone.callingSwitch)
        assertEquals(true, phone.claimed)
    }

    @Test
    fun optInIsTakenBackWhenTheCallingSwitchStaysOff() {
        val phone = Phone(switchWorks = false)
        assertFalse(phone.set(true))
        assertFalse(phone.optIn)
        assertNull(phone.claimed)
    }

    @Test
    fun existingOptInIsNotClaimed() {
        val phone = Phone(optIn = true)
        assertTrue(phone.set(true))
        assertEquals(false, phone.claimed)
    }

    @Test
    fun turningOffKeepsTheUsersCallingSwitch() {
        val phone = Phone(optIn = true, callingSwitch = true)
        assertTrue(phone.set(false))
        assertFalse(phone.optIn)
        assertTrue(phone.callingSwitch)
    }

    @Test
    fun refusedOrUnsupportedCallsReportFailure() {
        assertFalse(Phone(writeFails = true).set(true))
        assertFalse(Phone(readFails = true).set(true))
    }
}

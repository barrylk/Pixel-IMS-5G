package dev.bluehouse.enablevolte

import org.junit.Assert.*
import org.junit.Test

class WifiCallingTest {
    private class Phone(var on: Boolean, var mode: Int, val modeSticks: Boolean = true) {
        val steps = mutableListOf<String>()
        fun fix() = turnOnWifiCalling(
            isOn = { on },
            mode = { mode },
            setMode = { steps += "mode"; if (modeSticks) mode = it },
            turnOn = { steps += "on"; on = true },
        )
    }

    @Test fun prefersTheMobileNetworkBeforeTurningOn() {
        val phone = Phone(on = false, mode = 2)
        assertTrue(phone.fix())
        assertEquals(listOf("mode", "on"), phone.steps)
        assertEquals(WFC_MOBILE_PREFERRED, phone.mode)
    }

    @Test fun staysOffWhenThePreferenceIsRefused() {
        val phone = Phone(on = false, mode = 2, modeSticks = false)
        assertFalse(phone.fix())
        assertFalse(phone.on)
    }

    @Test fun keepsTheChoiceOfSomeoneWhoAlreadyUsesIt() {
        val phone = Phone(on = true, mode = 2)
        assertTrue(phone.fix())
        assertTrue(phone.steps.isEmpty())
        assertEquals(2, phone.mode)
    }
}

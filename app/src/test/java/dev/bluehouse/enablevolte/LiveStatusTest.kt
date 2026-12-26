package dev.bluehouse.enablevolte

import org.junit.Assert.*
import org.junit.Test

class LiveStatusTest {
    @Test fun registrationIsCombinedOverBothSims() {
        val both = ImsRegistration.of(listOf(true to ImsRegistration.TECH_LTE, true to ImsRegistration.TECH_IWLAN))
        assertTrue(both.volte && both.voWifi)
        assertEquals("VoLTE and VoWiFi", both.label)
        // A SIM that is not registered may still report the technology it used last.
        assertEquals(ImsRegistration.NONE, ImsRegistration.of(listOf(false to ImsRegistration.TECH_LTE)))
        assertEquals("VoNR", ImsRegistration.of(listOf(true to ImsRegistration.TECH_NR)).label)
    }

    @Test fun liveRegistryStopsBeforeTheHistory() {
        val dump = sequenceOf(
            "  Phone Id=0",
            "    mSignalStrength=x",
            "    mPhysicalChannelConfigs=[{mConnectionStatus=PrimaryServing, mNetworkType=LTE, mBand=3, mPhysicalCellId=62, mDownlinkChannelNumber=1725, mCellBandwidthDownlinkKhz=20000}]",
            "  local logs:",
            "    mPhysicalChannelConfigs=[{mConnectionStatus=SecondaryServing, mNetworkType=NR, mBand=78}]",
        ) + sequence { error("the history must not be read") }
        val raw = readLivePhysicalRegistry(dump)
        assertEquals(listOf(3), parseLivePhysicalChannels(raw, 0).map { it.band })
        assertTrue(describeLivePhysicalChannels(raw).contains("B3"))
        assertFalse(raw.contains("mBand=78"))
    }
}

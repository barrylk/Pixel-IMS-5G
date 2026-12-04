package dev.bluehouse.enablevolte

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

class UeCapabilityMapTest {
    private val table = UeCapabilityMap.encode(
        listOf(
            UeCapabilityMap.Entry(listOf(UeCapabilityMap.encodePlmn("262", "01")), 16, "DT_DE"),
            UeCapabilityMap.Entry(listOf(UeCapabilityMap.encodePlmn("405", "840"), UeCapabilityMap.encodePlmn("404", "20")), 72, "IN_GEN"),
            UeCapabilityMap.Entry(listOf(UeCapabilityMap.encodePlmn("502", null)), 83, "MY_COMMON"),
        ),
    )

    @Test
    fun plmnsUseTheModemBcdLayout() {
        assertEquals(0x14F3FFL, UeCapabilityMap.encodePlmn("413", null))
        assertEquals(0x14F320L, UeCapabilityMap.encodePlmn("413", "02"))
        assertEquals("413-FFF", UeCapabilityMap.describePlmn(0x14F3FF))
        assertEquals("413-02", UeCapabilityMap.describePlmn(0x14F320))
        assertEquals("405-840", UeCapabilityMap.describePlmn(UeCapabilityMap.encodePlmn("405", "840")))
    }

    @Test
    fun wildcardsCoverEveryNetworkInTheCountryOnly() {
        val sriLanka = UeCapabilityMap.encodePlmn("413", null)
        assertTrue(UeCapabilityMap.matches(sriLanka, UeCapabilityMap.encodePlmn("413", "02")))
        assertTrue(UeCapabilityMap.matches(sriLanka, UeCapabilityMap.encodePlmn("413", "05")))
        assertFalse(UeCapabilityMap.matches(sriLanka, UeCapabilityMap.encodePlmn("414", "02")))
        assertFalse(UeCapabilityMap.matches(UeCapabilityMap.encodePlmn("262", "01"), UeCapabilityMap.encodePlmn("262", "02")))
    }

    @Test
    fun lookupFindsListedNetworksAndMissesUnlistedOnes() {
        val entries = UeCapabilityMap.parse(table)
        assertEquals("IN_GEN", UeCapabilityMap.profileFor(entries, "404", "20")?.name)
        assertEquals("MY_COMMON", UeCapabilityMap.profileFor(entries, "502", "16")?.name)
        assertNull(UeCapabilityMap.profileFor(entries, "413", "02"))
    }

    @Test
    fun addingACountryKeepsEverythingElseByteForByte() {
        val patched = UeCapabilityMap.withCountries(table, listOf("413"))
        val entries = UeCapabilityMap.parse(patched)
        assertEquals("IN_GEN", UeCapabilityMap.profileFor(entries, "413", "02")?.name)
        assertEquals(UeCapabilityMap.parse(table)[0], entries[0])
        assertEquals(UeCapabilityMap.parse(table)[2], entries[2])
        assertEquals(table.size + 4, patched.size)
    }

    @Test(expected = IllegalStateException::class)
    fun aCountryAlreadyListedIsNotAddedTwice() {
        UeCapabilityMap.withCountries(UeCapabilityMap.withCountries(table, listOf("413")), listOf("413"))
    }

    @Test(expected = IllegalStateException::class)
    fun firmwareWithoutTheTargetProfileIsRefused() {
        UeCapabilityMap.withCountries(table, listOf("413"), profile = "NOT_THERE")
    }

    /** Uses the Pixel 10 table pulled for the investigation when it is present locally (never committed). */
    @Test
    fun reproducesTheFieldVerifiedPixel10Table() {
        val stock = File("../build/ksu-next/uecap/stock/ap_plmn_mapping.binarypb")
        assumeTrue(stock.isFile)
        val bytes = stock.readBytes()
        assertArrayEquals(bytes, UeCapabilityMap.encode(UeCapabilityMap.parse(bytes)))
        assertNull(UeCapabilityMap.profileFor(UeCapabilityMap.parse(bytes), "413", "02"))
        val patched = UeCapabilityMap.withCountries(bytes, listOf("413"))
        val sha = MessageDigest.getInstance("SHA-256").digest(patched).joinToString("") { "%02x".format(it) }
        assertEquals("21cbd6ec2ec8355c40cd5bbf227dbeca500e75c51954c7114dcce8d9e3eb96e5", sha)
    }
}

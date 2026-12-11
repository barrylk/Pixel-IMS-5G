package dev.bluehouse.enablevolte

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class CommunityVoteTest {
    @Test
    fun sendsOnlyWhatThePrivacyNoteLists() {
        val sent = JSONObject(CommunityVote.payload("id-1", VoteChoice.DONATE, "Pixel 7 Pro", "17", "2.4.1-liquid-preview"))
        assertEquals(setOf("id", "choice", "model", "android", "app"), sent.keySet())
        assertEquals("donate", sent.getString("choice"))
        assertEquals("2.4.1", sent.getString("app"))
    }

    @Test
    fun namesTheAndroidVersion() {
        assertEquals("17", CommunityVote.androidName("17", 37, 0))
        assertEquals("16", CommunityVote.androidName("16.1", 36, 0))
        assertEquals("18 Beta", CommunityVote.androidName("17", 37, 3801))
    }
}

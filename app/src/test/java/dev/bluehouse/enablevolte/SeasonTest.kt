package dev.bluehouse.enablevolte

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class SeasonTest {
    private val colombo = ZoneId.of("Asia/Colombo")

    @Test fun christmasTurnsIntoNewYearAndThenEnds() {
        assertNull(Festivity.seasonOn(LocalDate.of(2026, 11, 30)))
        assertEquals(Season(Festival.CHRISTMAS, 2027), Festivity.seasonOn(LocalDate.of(2026, 12, 27)))
        assertEquals(Season(Festival.NEW_YEAR, 2027), Festivity.seasonOn(LocalDate.of(2026, 12, 31)))
        assertEquals(Season(Festival.NEW_YEAR, 2027), Festivity.seasonOn(LocalDate.of(2027, 1, 7)))
        assertNull(Festivity.seasonOn(LocalDate.of(2027, 1, 8)))
    }

    @Test fun greetingWaitsForMidnightWhereTheUserIs() {
        // Midnight in Colombo is 18:30 UTC the day before.
        assertEquals(Instant.parse("2026-12-31T18:30:00Z"), NewYearGreeting.midnight(colombo))
        val before = Instant.parse("2026-12-31T18:29:59Z")
        val after = Instant.parse("2026-12-31T18:30:00Z")
        assertEquals(NewYearGreeting.Step.WAIT, NewYearGreeting.stepAt(before, colombo, sent = false))
        assertEquals(NewYearGreeting.Step.SEND, NewYearGreeting.stepAt(after, colombo, sent = false))
        assertEquals(NewYearGreeting.Step.WAIT, NewYearGreeting.stepAt(after, ZoneId.of("Europe/London"), sent = false))
    }

    @Test fun greetingIsSentOnceAndNeverLate() {
        val newYearsDay = Instant.parse("2027-01-01T06:00:00Z")
        assertEquals(NewYearGreeting.Step.NOTHING, NewYearGreeting.stepAt(newYearsDay, colombo, sent = true))
        assertEquals(NewYearGreeting.Step.NOTHING, NewYearGreeting.stepAt(Instant.parse("2027-01-05T06:00:00Z"), colombo, sent = false))
    }
}

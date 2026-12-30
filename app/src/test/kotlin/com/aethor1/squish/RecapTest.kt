package com.aethor1.squish

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Month
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecapTest {
    private fun run(from: LocalDate, vararg moods: Int) =
        moods.withIndex().associate { (i, mood) -> from.plusDays(i.toLong()) to Day(mood) }

    @Test
    fun needsAWeekOfDays() {
        assertNull(Recap.of(2026, emptyMap()))
        assertNull(Recap.of(2026, run(LocalDate.of(2026, 1, 1), 3, 3, 3, 3, 3, 3)))
        assertNotNull(Recap.of(2026, run(LocalDate.of(2026, 1, 1), 3, 3, 3, 3, 3, 3, 3)))
        assertNull(Recap.of(2025, run(LocalDate.of(2026, 1, 1), 3, 3, 3, 3, 3, 3, 3)))
    }

    @Test
    fun streaksNeedDaysInARow() {
        val days = run(LocalDate.of(2026, 1, 1), 5, 5, 2, 4, 4, 4) + run(LocalDate.of(2026, 1, 8), 6, 6)
        val streak = Recap.of(2026, days)!!.streak!!
        assertEquals(LocalDate.of(2026, 1, 4), streak.from)
        assertEquals(LocalDate.of(2026, 1, 6), streak.to)
        assertEquals(3, streak.length)
        assertNull(Recap.of(2026, run(LocalDate.of(2026, 1, 1), 1, 4, 1, 4, 1, 4, 1))!!.streak)
    }

    @Test
    fun comebackIsAHardWeekThenAGoodOne() {
        val days = run(LocalDate.of(2026, 3, 1), 0, 0, 1, 1, 0, 1, 1, 3, 3, 4, 5, 4, 5, 5, 5)
        val recap = Recap.of(2026, days)!!
        assertEquals(LocalDate.of(2026, 3, 1), recap.comeback!!.from)
        assertEquals("The comeback year", recap.title)
        assertNull(Recap.of(2026, run(LocalDate.of(2026, 3, 1), 0, 0, 0, 0, 0, 0, 0, 0, 0))!!.comeback)
    }

    @Test
    fun monthsAndWeekdaysAreCompared() {
        val days = run(LocalDate.of(2026, 1, 1), 1, 1, 1, 1) + run(LocalDate.of(2026, 6, 1), 6, 6, 6, 6)
        val recap = Recap.of(2026, days)!!
        assertEquals(Month.JUNE, recap.bestMonth)
        assertEquals(Month.JANUARY, recap.toughMonth)
        assertNull(recap.months[1])
        val fridays = (0 until 21).associate { i ->
            val date = LocalDate.of(2026, 5, 1).plusDays(i.toLong())
            date to Day(if (date.dayOfWeek == DayOfWeek.FRIDAY) 6 else 2)
        }
        assertEquals(DayOfWeek.FRIDAY, Recap.of(2026, fridays)!!.bestWeekday)
    }

    @Test
    fun photosFollowTheFourAmDay() {
        val zone = ZoneId.of("America/New_York")
        val hours = photoHours(LocalDate.of(2026, 12, 29), zone)
        fun at(day: Int, hour: Int) = LocalDateTime.of(2026, 12, day, hour, 0).atZone(zone).toInstant().toEpochMilli()
        assertTrue(at(30, 1) in hours)
        assertTrue(at(29, 4) in hours)
        assertFalse(at(29, 3) in hours)
        assertFalse(at(30, 4) in hours)
    }

    @Test
    fun promptKeepsStrongDaysAndStaysSmall() {
        val start = LocalDate.of(2026, 1, 1)
        val days = (0 until 300).associate { i -> start.plusDays(i.toLong()) to Day(3, "ordinary ".repeat(20)) } +
            (LocalDate.of(2026, 11, 20) to Day(6, "graduated"))
        val prompt = storyPrompt(Recap.of(2026, days)!!)
        assertTrue("graduated" in prompt)
        assertTrue(prompt.length < 7000)
    }

    @Test
    fun photoDatesWithoutATimeZoneAreLocal() {
        val zone = ZoneId.of("America/New_York")
        val taken = readExifTime("2026:12:30 01:30:00", zone)!!
        assertTrue(taken in photoHours(LocalDate.of(2026, 12, 29), zone))
        listOf(null, "", "0000:00:00 00:00:00", "    :  :     :  :  ").forEach { assertNull(readExifTime(it, zone)) }
    }
}

package com.aethor1.squish

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DaysTest {
    @Test
    fun lateNightStillCountsAsTheDayBefore() {
        assertEquals(LocalDate.of(2026, 12, 31), squishDay(LocalDateTime.of(2027, 1, 1, 1, 30)))
        assertEquals(LocalDate.of(2026, 12, 31), squishDay(LocalDateTime.of(2027, 1, 1, 3, 59)))
        assertEquals(LocalDate.of(2027, 1, 1), squishDay(LocalDateTime.of(2027, 1, 1, 4, 0)))
        assertEquals(LocalDate.of(2028, 2, 29), squishDay(LocalDateTime.of(2028, 3, 1, 2, 0)))
    }

    @Test
    fun reminderIsAlwaysAhead() {
        val nine = LocalTime.of(21, 0)
        assertEquals(LocalDateTime.of(2026, 12, 30, 21, 0), nextReminder(LocalDateTime.of(2026, 12, 30, 20, 59), nine))
        assertEquals(LocalDateTime.of(2027, 1, 1, 21, 0), nextReminder(LocalDateTime.of(2026, 12, 31, 21, 0), nine))
    }

    @Test
    fun reminderComesUntilThereIsANote() {
        assertTrue(needsReminder(null))
        assertTrue(needsReminder(Day(4)))
        assertTrue(needsReminder(Day(4, "  ")))
        assertEquals(false, needsReminder(Day(4, "Tacos")))
    }

    @Test
    fun everyTileFindsItsOwnDate() {
        for ((width, height) in listOf(1000f to 2000f, 2000f to 900f)) {
            val board = BoardLayout(width, height, 8f)
            for (year in listOf(2026, 2028)) {
                var date = LocalDate.of(year, 1, 1)
                while (date.year == year) {
                    val x = board.left(date.monthValue, date.dayOfMonth) + board.tileWidth / 2
                    val y = board.top(date.monthValue, date.dayOfMonth) + board.tileHeight / 2
                    assertEquals(date, board.dateAt(year, x, y))
                    date = date.plusDays(1)
                }
            }
        }
    }

    @Test
    fun missingDaysSnapToTheEndOfTheMonth() {
        val board = BoardLayout(1000f, 2000f, 8f)
        val x = board.left(2, 1) + 1
        assertEquals(LocalDate.of(2026, 2, 28), board.dateAt(2026, x, 2000f))
        assertEquals(LocalDate.of(2028, 2, 29), board.dateAt(2028, x, 2000f))
    }

    @Test
    fun touchesOutsideTheBoardStayOnIt() {
        val board = BoardLayout(1000f, 2000f, 8f)
        assertEquals(LocalDate.of(2026, 1, 1), board.dateAt(2026, -50f, -50f))
        assertEquals(LocalDate.of(2026, 12, 31), board.dateAt(2026, 5000f, 5000f))
    }

    @Test
    fun backupsSurviveARoundTrip() {
        val days = mapOf(
            LocalDate.of(2026, 3, 3) to Day(0, "it \"ended\" 💔\nnew line"),
            LocalDate.of(2028, 2, 29) to Day(6),
        )
        assertEquals(days, decodeDays(encodeDays(days)))
        assertTrue(decodeDays(encodeDays(emptyMap())).isEmpty())
    }

    @Test
    fun brokenBackupsAreRefused() {
        val bad = listOf(
            "",
            "not json",
            "{}",
            """{"days":{"2026-01-01":{"mood":1}}}""",
            """{"app":"squish","version":1,"days":{"2026-01-01":{"mood":7}}}""",
            """{"app":"squish","version":1,"days":{"2026-02-30":{"mood":1}}}""",
        )
        bad.forEach { text -> assertThrows(text, Exception::class.java) { decodeDays(text) } }
    }

    @Test
    fun longNotesAreTrimmedOnLoad() {
        val text = encodeDays(mapOf(LocalDate.of(2026, 1, 1) to Day(3, "a".repeat(5000))))
        assertEquals(NOTE_LIMIT, decodeDays(text).values.single().note.length)
    }
}

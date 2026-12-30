package com.aethor1.squish

import java.time.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonArray
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScriptTest {
    private val start = LocalDate.of(2026, 1, 1)
    private fun year(vararg days: Day) = days.withIndex().associate { (i, day) -> start.plusDays(i.toLong()) to day }
    private fun scenes(days: Map<LocalDate, Day>, photos: Set<LocalDate> = emptySet()) = script(Recap.of(2026, days)!!, photos)

    @Test
    fun aYearWithoutNotesStillTellsAStory() {
        val scenes = scenes(year(*Array(7) { Day(3) }))
        assertEquals(Show.Board, scenes.first().show)
        assertEquals(Show.Ending, scenes.last().show)
        assertTrue(scenes.all { it.note == null && it.title.isNotBlank() })
    }

    @Test
    fun itUsesTheirOwnWordsOnce() {
        val days = year(
            Day(5, "Snow on the roof"), Day(0, "We broke up"), Day(0), Day(1), Day(0), Day(1), Day(1), Day(1), Day(2),
            Day(5), Day(5), Day(6), Day(5), Day(5), Day(6, "Beach with Maya"), Day(5), Day(3, "Made soup"),
        )
        val scenes = scenes(days)
        val quoted = scenes.mapNotNull { it.note }
        assertEquals(quoted.toSet().size, quoted.size)
        assertTrue(scenes.any { it.title == "Then came January 2." })
        assertTrue(scenes.any { it.show == Show.OneDay && it.from == start.plusDays(14) })
        assertTrue("Beach with Maya" in letter(Recap.of(2026, days)!!))
    }

    @Test
    fun hardYearsGetGentleWords() {
        val recap = Recap.of(2026, year(*Array(20) { Day(it % 2) }))!!
        val words = script(recap, emptySet()).joinToString { it.title + it.lines.joinToString() } + letter(recap)
        listOf("unstoppable", "My cheeks hurt", "how good you looked", "more times for this").forEach { assertFalse(it, it in words) }
        assertTrue("I'm proud of you" in words)
    }

    @Test
    fun wordOfTheYearSkipsTinyWords() {
        val days = year(Day(4, "Really good practice"), Day(4, "really good PRACTICE again"), Day(4, "practice, practice"), Day(4, "Maya"))
        assertEquals("practice" to 3, wordOfTheYear(days))
        assertNull(wordOfTheYear(year(Day(4, "one"), Day(4, "two"))))
    }

    @Test
    fun weekdaysOnlyShowWithARealGap() {
        val even = (0 until 28).associate { start.plusDays(it.toLong()) to Day(4) }
        assertFalse(scenes(even).any { it.show == Show.Weekdays })
        val fridays = even.mapValues { (date, day) -> if (date.dayOfWeek == java.time.DayOfWeek.FRIDAY) Day(6) else day }
        assertTrue(scenes(fridays).any { "Fridays" in it.title })
    }

    @Test
    fun theAppAndTheSiteTellTheSameStory() {
        val cases = Json.parseToJsonElement(javaClass.getResource("/recaps.json")!!.readText()).jsonArray.map { it.jsonObject }
        assertTrue(cases.isNotEmpty())
        for (one in cases) {
            fun text(key: String) = one.getValue(key).jsonPrimitive.content
            fun words(key: String) = one.getValue(key).jsonArray.map { it.jsonPrimitive.content }
            val notes = one.getValue("notes").jsonObject
            val days = text("moods").withIndex().filter { it.value != '-' }.associate { (i, mood) ->
                val date = LocalDate.parse(text("from")).plusDays(i * text("every").toLong())
                date to Day(mood.digitToInt(), notes["$date"]?.jsonPrimitive?.content.orEmpty())
            }
            val recap = Recap.of(2026, days)!!
            val scenes = script(recap, words("photos").map(LocalDate::parse).toSet()).map {
                buildJsonArray {
                    add(it.show.name.lowercase())
                    add(it.color)
                    add(it.face)
                    add(it.title)
                    addJsonArray { it.lines.forEach(::add) }
                    add(it.note?.toString())
                    add(it.from?.toString())
                    add(it.length)
                }
            }
            assertEquals(text("name"), one.getValue("scenes").jsonArray.joinToString("\n"), scenes.joinToString("\n"))
            assertEquals(text("name"), words("letter").joinToString("\n\n").replace("Love,\n\n", "Love,\n"), letter(recap))
            assertEquals(text("name"), words("lines"), recapLines(recap))
        }
    }

    @Test
    fun photosSpanTheWholeYear() {
        assertEquals(listOf(1, 34, 67, 100), spread((1..100).toList(), 4))
        assertEquals(listOf(1, 2, 3), spread(listOf(1, 2, 3), 4))
        assertEquals(listOf(1, 2, 3, 5), spread((1..5).toList(), 4))
    }
}

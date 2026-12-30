package com.aethor1.squish

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

const val NOTE_LIMIT = 280
const val DAY_ENDS_AT_HOUR = 4
val FIRST_DAY: LocalDate = LocalDate.of(2000, 1, 1)

enum class Mood(val word: String) {
    Awful("Awful"),
    Rough("Rough"),
    Meh("Meh"),
    Okay("Okay"),
    Good("Good"),
    Great("Great"),
    Amazing("Amazing"),
}

@Serializable
data class Day(val mood: Int, val note: String = "")

@Serializable
private data class Backup(val app: String = "", val version: Int = 0, val days: Map<String, Day> = emptyMap())

private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

fun squishDay(now: LocalDateTime): LocalDate = now.minusHours(DAY_ENDS_AT_HOUR.toLong()).toLocalDate()

fun encodeDays(days: Map<LocalDate, Day>): String =
    json.encodeToString(Backup.serializer(), Backup("squish", 1, days.toSortedMap().mapKeys { it.key.toString() }))

fun decodeDays(text: String): Map<LocalDate, Day> {
    val backup = json.decodeFromString(Backup.serializer(), text)
    require(backup.app == "squish" && backup.version == 1)
    return backup.days.entries.associate { (key, day) ->
        require(day.mood in Mood.entries.indices)
        LocalDate.parse(key) to day.copy(note = day.note.take(NOTE_LIMIT))
    }
}

class BoardLayout(val width: Float, val height: Float, val gap: Float, val sideways: Boolean = width > height) {
    private val columns = if (sideways) 31 else 12
    private val rows = if (sideways) 12 else 31
    val tileWidth = (width - gap * (columns - 1)) / columns
    val tileHeight = (height - gap * (rows - 1)) / rows

    fun left(month: Int, day: Int) = (if (sideways) day - 1 else month - 1) * (tileWidth + gap)
    fun top(month: Int, day: Int) = (if (sideways) month - 1 else day - 1) * (tileHeight + gap)

    fun dateAt(year: Int, x: Float, y: Float): LocalDate {
        val column = ((x + gap / 2) / (tileWidth + gap)).toInt().coerceIn(0, columns - 1)
        val row = ((y + gap / 2) / (tileHeight + gap)).toInt().coerceIn(0, rows - 1)
        val month = YearMonth.of(year, (if (sideways) row else column) + 1)
        return month.atDay(((if (sideways) column else row) + 1).coerceAtMost(month.lengthOfMonth()))
    }
}

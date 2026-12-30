package com.aethor1.squish

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month

const val RECAP_NEEDS = 7
private const val GOOD = 4

class Stretch(val from: LocalDate, val to: LocalDate, val length: Int)

class Recap(
    val year: Int,
    val days: Map<LocalDate, Day>,
    val topMood: Int,
    val topMoodDays: Int,
    val streak: Stretch?,
    val months: List<Float?>,
    val bestMonth: Month?,
    val toughMonth: Month?,
    val weekdays: List<Float?>,
    val bestWeekday: DayOfWeek?,
    val comeback: Stretch?,
    val bestDays: List<LocalDate>,
) {
    val title: String = when {
        comeback != null -> "The comeback year"
        (streak?.length ?: 0) >= 14 -> "The good streak year"
        days.values.maxOf { it.mood } - days.values.minOf { it.mood } <= 2 -> "The steady year"
        days.values.map { it.mood }.average() >= 4.5 -> "The bright year"
        else -> "The colorful year"
    }

    companion object {
        fun of(year: Int, all: Map<LocalDate, Day>): Recap? {
            val days = all.filterKeys { it.year == year }.toSortedMap()
            if (days.size < RECAP_NEEDS) return null
            val byMood = days.values.groupingBy { it.mood }.eachCount()
            val top = byMood.entries.maxWith(compareBy({ it.value }, { it.key }))
            val months = (1..12).map { month ->
                days.filterKeys { it.monthValue == month }.values.takeIf { it.size >= 3 }?.map { it.mood }?.average()?.toFloat()
            }
            val ranked = months.withIndex().filter { it.value != null }.sortedBy { it.value }
            val weekdays = days.entries.groupBy({ it.key.dayOfWeek }, { it.value.mood }).filterValues { it.size >= 2 }
            return Recap(
                year = year,
                days = days,
                topMood = top.key,
                topMoodDays = top.value,
                streak = longestStreak(days),
                months = months,
                bestMonth = ranked.lastOrNull()?.takeIf { ranked.size > 1 }?.let { Month.of(it.index + 1) },
                toughMonth = ranked.firstOrNull()?.takeIf { ranked.size > 1 }?.let { Month.of(it.index + 1) },
                weekdays = DayOfWeek.entries.map { weekdays[it]?.average()?.toFloat() },
                bestWeekday = weekdays.takeIf { it.size > 1 }?.maxByOrNull { it.value.average() }?.key,
                comeback = comeback(days),
                bestDays = days.entries
                    .filter { it.value.mood >= GOOD }
                    .sortedWith(compareByDescending<Map.Entry<LocalDate, Day>> { it.value.mood }.thenByDescending { it.value.note.isNotBlank() })
                    .map { it.key },
            )
        }

        private fun longestStreak(days: Map<LocalDate, Day>): Stretch? {
            var best: Stretch? = null
            var start: LocalDate? = null
            var last: LocalDate? = null
            for ((date, day) in days) {
                if (day.mood < GOOD) {
                    start = null
                    continue
                }
                if (start == null || last != date.minusDays(1)) start = date
                last = date
                val length = (date.toEpochDay() - start.toEpochDay() + 1).toInt()
                if (length > (best?.length ?: 1)) best = Stretch(start, date, length)
            }
            return best
        }

        private fun comeback(days: Map<LocalDate, Day>): Stretch? {
            val weeks = days.entries.toList().windowed(7)
            val low = weeks.minByOrNull { week -> week.sumOf { it.value.mood } } ?: return null
            if (low.map { it.value.mood }.average() > 2.2) return null
            val back = weeks.drop(weeks.indexOf(low) + 1).firstOrNull { week -> week.map { it.value.mood }.average() >= GOOD } ?: return null
            val from = low.first().key
            val to = back.first().key
            return Stretch(from, to, (to.toEpochDay() - from.toEpochDay()).toInt())
        }
    }
}

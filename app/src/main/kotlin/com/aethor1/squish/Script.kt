package com.aethor1.squish

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

enum class Show { Board, Moods, Days, Weekdays, OneDay, Photos, Letter, Ending, Nothing }

class Scene(
    val show: Show,
    val color: Int?,
    val face: Int,
    val title: String,
    val lines: List<String>,
    val note: LocalDate? = null,
    val from: LocalDate? = null,
    val length: Int = 0,
)

private val tinyWords = (
    "about after again also always another around back been before being best came come could days didn does doing done down even ever every " +
        "felt finally first from gave getting give goes going gone good great have having here into just kind know last later like little long " +
        "made make many more morning most much need never next nice night nothing okay only other over people pretty really same says some " +
        "something still stuff such than that their them then there these they thing things think this time today told took tomorrow tonight " +
        "very want wanted week well went were what when where which while will with without woke work would year yesterday your bad day " +
        "feel feeling because until whole again though through they're it's didn't wasn't couldn't don't"
    ).split(" ").toSet()

private fun name(day: DayOfWeek) = day.getDisplayName(TextStyle.FULL, Locale.ENGLISH) + "s"
private fun times(count: Int) = if (count == 1) "once" else "$count times"
private fun dayCount(count: Int) = if (count == 1) "1 day" else "$count days"

fun <T> spread(items: List<T>, count: Int): List<T> =
    if (items.size <= count) items else List(count) { items[it * (items.size - 1) / (count - 1)] }

fun wordOfTheYear(days: Map<LocalDate, Day>): Pair<String, Int>? = days.values
    .flatMap { day -> Regex("[\\p{L}']+").findAll(day.note.lowercase(Locale.ENGLISH)).map { it.value.trim('\'') }.toSet() }
    .filter { it.length >= 4 && it !in tinyWords }
    .groupingBy { it }.eachCount()
    .filterValues { it >= 3 }
    .maxWithOrNull(compareBy({ it.value }, { it.key.length }))
    ?.toPair()

fun dayToKeep(recap: Recap, photographed: Set<LocalDate>): LocalDate? = recap.days.entries
    .filter { it.value.mood >= 5 && (it.value.note.isNotBlank() || it.key in photographed) }
    .maxWithOrNull(
        compareBy({ it.value.note.isNotBlank() }, { it.key in photographed }, { it.value.mood }, { it.value.note.length }),
    )?.key

fun script(recap: Recap, photographed: Set<LocalDate>): List<Scene> = buildList {
    val days = recap.days
    val said = days.filterValues { it.note.isNotBlank() }
    val used = mutableSetOf<LocalDate>()
    val heavy = days.values.map { it.mood }.average() < 2.5

    val first = days.keys.first()
    val opening = days.getValue(first)
    add(
        Scene(
            Show.Board, null, if (heavy) 4 else 5, "Hey. Sit with me a minute.",
            listOf("You came to see me ${times(days.size)} in ${recap.year}.", "I kept every single one."),
        ),
    )

    val keep = dayToKeep(recap, photographed)
    if (first in said && first != keep) {
        used += first
        add(
            Scene(
                Show.Nothing, opening.mood, opening.mood, "The first thing you told me this year.",
                listOf(if (opening.mood >= 4) "What a way to walk in." else "Not the easiest start. You wrote it down anyway."), first,
            ),
        )
    }

    val top = recap.topMoodDays
    val (moodTitle, moodLine) = when (recap.topMood) {
        0 -> "This year was heavy." to "You told me Awful ${times(top)}. Thank you for telling me at all."
        1 -> "So much of it was uphill." to "${dayCount(top)} were Rough, and you got through every one."
        2 -> "A lot of days were just days." to "You told me Meh ${times(top)}. Those count too."
        3 -> "You kept it steady." to "Okay, ${times(top)}. There's something brave about an ordinary day."
        4 -> "Mostly? You were good." to "${dayCount(top)} of plain, honest Good. That's rarer than people think."
        5 -> "You know what I heard most? Great." to "You slid me there ${times(top)}. I started leaning that way on my own."
        else -> "You had an amazing year. I was there." to "You pushed me all the way to the end ${times(top)}. My cheeks hurt."
    }
    add(Scene(Show.Moods, recap.topMood, if (recap.topMood <= 1) 3 else recap.topMood, moodTitle, listOf(moodLine)))

    val back = recap.comeback
    if (back != null) {
        val stretch = days.filterKeys { it >= back.from && it < back.to }
        val low = stretch.count { it.value.mood <= 2 }
        val quote = stretch.filter { (date, day) -> date in said && date !in used && day.mood <= 2 }
            .minByOrNull { (date, day) -> if (date == back.from) -1 else day.mood }?.key
        quote?.let { used += it }
        add(
            Scene(
                Show.Nothing, 1, 1, "Then came ${back.from.format(monthDay)}.",
                listOf(
                    "The days after it were heavy. $low of the next ${back.length} days were hard ones.",
                    "You still came back and told me the truth, ${times(stretch.size)}.",
                ),
                quote,
            ),
        )
        add(
            Scene(
                Show.Days, 3, 5, "And then, ${back.to.format(monthDay)}.",
                listOf("Your first good week in ${back.length} days.", "You might not have noticed it turning. I did."),
                from = back.from, length = back.length + 7,
            ),
        )
    } else {
        said.entries.filter { it.value.mood <= 1 && it.key !in used }.minByOrNull { it.value.mood }?.key?.let {
            used += it
            add(Scene(Show.Nothing, 1, 2, "I remember this one.", listOf("You didn't have to tell me. I'm glad you did."), it))
        }
    }

    recap.streak?.takeIf { it.length >= 3 }?.let { streak ->
        val size = when {
            streak.length >= 60 -> "That's a whole season of good."
            streak.length >= 28 -> "That's a month of good, back to back."
            streak.length >= 14 -> "Two weeks and more without a bad one."
            streak.length >= 7 -> "A full week where nothing knocked you over."
            else -> "Small, but I was cheering the whole time."
        }
        add(
            Scene(
                Show.Days, 6, 6, if (streak.length >= 14) "You were unstoppable." else "Look at you go.",
                listOf(
                    "${streak.length} good days in a row, ${streak.from.format(monthDay)} to ${streak.to.format(monthDay)}.",
                    size,
                ),
                from = streak.from, length = streak.length,
            ),
        )
    }

    val ranked = DayOfWeek.entries.mapNotNull { day -> recap.weekdays[day.ordinal]?.let { day to it } }
    val best = ranked.maxByOrNull { it.second }
    val worst = ranked.minByOrNull { it.second }
    if (best != null && worst != null && best.second >= GOOD && best.second - worst.second >= 0.6f) {
        add(
            Scene(
                Show.Weekdays, 5, 5, "Can we talk about you and ${name(best.first)}?",
                listOf("You light up. Every other day is competing for second.", "${name(worst.first)} came last. We don't have to discuss it."),
            ),
        )
    }

    wordOfTheYear(days)?.let { (word, count) ->
        add(Scene(Show.Nothing, 4, 5, "\u201C${word.replaceFirstChar { it.titlecase(Locale.ENGLISH) }}.\u201D", listOf("That word showed up on $count different days.", "It must matter to you.")))
    }

    said.entries.filter { it.key !in used && it.value.mood in 2..4 }.maxByOrNull { it.value.note.length }?.key?.let {
        used += it
        add(Scene(Show.Nothing, days.getValue(it).mood, 4, "Not every day was big.", listOf("I liked the small ones too. This one stuck with me."), it))
    }

    if (keep != null) {
        add(
            Scene(
                Show.OneDay, 6, 6, "If I could keep one day, it'd be ${keep.format(monthDay)}.",
                listOf(if (keep in said) "Read it again. That happened. To you." else "Look at it. You were really there."),
                keep.takeIf { it in said }, from = keep,
            ),
        )
    }
    if ((photographed - setOfNotNull(keep)).isNotEmpty()) {
        add(Scene(Show.Photos, 3, 6, "I went through your good days.", listOf("I couldn't pick, so here.")))
    }
    add(Scene(Show.Letter, null, 5, "I wrote you something.", emptyList()))
    add(
        Scene(
            Show.Ending, recap.topMood.coerceAtLeast(3), if (heavy) 4 else 6, recap.title + ".",
            listOf(if (heavy) "You made it here. I'm proud of you. See you tomorrow night?" else "I'd get squished ${days.size} more times for this. See you tomorrow night?"),
        ),
    )
}

fun letter(recap: Recap): String = buildList {
    val said = recap.days.filterValues { it.note.isNotBlank() }
    fun quote(date: LocalDate): String {
        val note = recap.days.getValue(date).note.trim()
        return "\u201C$note${if (note.last().isLetterOrDigit()) "." else ""}\u201D"
    }
    add("Dear you,")
    val back = recap.comeback
    add(
        when {
            back != null -> "Around ${back.from.format(monthDay)} I wasn't sure what to say, so I just stayed. Then one evening you slid me toward the good side again, and I knew you were going to be okay."
            recap.topMood <= 1 -> "This wasn't a gentle year. You carried a lot of it quietly, and then you came here and said it out loud. That takes more than people know."
            recap.topMood <= 3 -> "This was a year of ordinary days, and you showed up for ${recap.days.size} of them. Most of a life is made of days like that. You took care of yours."
            else -> "I hope you know how good you looked this year. Not every day. But so many of them that I lost count, and counting is my whole job."
        },
    )
    dayToKeep(recap, emptySet())?.takeIf { it in said }?.let {
        add("When next year gets loud, come back to ${it.format(monthDay)}. ${quote(it)} You get to keep that forever.")
    }
    recap.lightMonth?.let { add("And remember ${it.getDisplayName(TextStyle.FULL, Locale.ENGLISH)}. You were so light in ${it.getDisplayName(TextStyle.FULL, Locale.ENGLISH)}.") }
    add("There's a blank tile waiting for tomorrow. I can't wait to see what color it is.")
    add("Love,\nSquish")
}.joinToString("\n\n")

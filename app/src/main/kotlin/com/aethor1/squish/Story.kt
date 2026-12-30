package com.aethor1.squish

import android.util.Log
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

private const val TAG = "Squish"
private const val NOTES_IN_PROMPT = 5000

val monthDay: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM d", Locale.ENGLISH)

enum class Step { Done, Writing, NeedsDownload, Downloading }

data class Story(val text: String, val byAi: Boolean = false, val step: Step = Step.Done)

fun plainStory(recap: Recap): String = buildList {
    add("You colored ${recap.days.size} days of ${recap.year}, and ${recap.topMoodDays} of them were ${Mood.entries[recap.topMood].word}.")
    recap.lightMonth?.let { add("${it.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} was your brightest month.") }
    recap.streak?.let { add("Your longest good run was ${it.length} days, starting ${it.from.format(monthDay)}.") }
    recap.comeback?.let { add("${it.from.format(monthDay)} started a rough patch, and you found your way back.") }
}.joinToString(" ")

fun storyPrompt(recap: Recap): String {
    val notes = recap.days.entries
        .filter { it.value.note.isNotBlank() }
        .sortedByDescending { kotlin.math.abs(it.value.mood - 3) }
    var room = NOTES_IN_PROMPT
    val kept = notes.takeWhile { (_, day) ->
        room -= day.note.length + 30
        room > 0
    }.sortedBy { it.key }
    return buildString {
        appendLine("You are Squish, a small soft tile with a face. Someone told you how each day of ${recap.year} felt, and you care about them a lot.")
        appendLine("Write them a short, heartfelt letter about their year. Speak to them as \"you\". Sound like a close friend: warm, a little funny, never cheesy.")
        appendLine("Write 3 short paragraphs of 2 sentences each. Mention three specific moments from their notes, in the order they happened.")
        appendLine("Be gentle about hard days. Use only the facts and notes below. Do not invent anything, give advice, or guess at their health.")
        appendLine("Start with \"Dear you,\" and end with \"Love,\" and \"Squish\" on the last lines. No emojis, headings or lists.")
        appendLine()
        appendLine("Facts: ${plainStory(recap)}")
        appendLine("Notes:")
        kept.forEach { (date, day) ->
            appendLine("- ${date.format(monthDay)} (${Mood.entries[day.mood].word}): ${day.note.replace('\n', ' ')}")
        }
    }
}

object StoryWriter {
    suspend fun write(recap: Recap): Story {
        val plain = Story(letter(recap))
        if (recap.days.values.none { it.note.isNotBlank() }) return plain
        return withModel { model ->
            val status = model.checkStatus()
            Log.i(TAG, "On-device AI status $status")
            when (status) {
                FeatureStatus.AVAILABLE -> {
                    val reply = withTimeoutOrNull(60_000) { model.generateContent(storyPrompt(recap)) }
                    val text = reply?.candidates?.firstOrNull()?.text?.trim().orEmpty()
                    if (text.length < 80) plain else Story(text.take(1600), byAi = true)
                }
                FeatureStatus.DOWNLOADABLE -> plain.copy(step = Step.NeedsDownload)
                FeatureStatus.DOWNLOADING -> plain.copy(step = Step.Downloading)
                else -> plain
            }
        } ?: plain
    }

    suspend fun download(recap: Recap): Story {
        val end = withModel { model ->
            model.download().first { it is DownloadStatus.DownloadCompleted || it is DownloadStatus.DownloadFailed }
        }
        return if (end is DownloadStatus.DownloadCompleted) write(recap) else Story(letter(recap))
    }

    private suspend fun <T> withModel(work: suspend (GenerativeModel) -> T): T? = try {
        val model = Generation.getClient()
        try {
            work(model)
        } finally {
            model.close()
        }
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        Log.w(TAG, "On-device AI failed", error)
        null
    }
}

suspend fun bestPhotos(context: android.content.Context, recap: Recap): List<Pair<LocalDate, DayPhoto>> = buildList {
    for (date in recap.bestDays) {
        Photos.on(context, date).firstOrNull()?.let { add(date to it) }
    }
}.sortedBy { it.first }

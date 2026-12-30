package com.aethor1.squish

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

private const val NOTES_IN_PROMPT = 5000

val monthDay: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM d", Locale.ENGLISH)

sealed interface Story {
    data object Writing : Story
    data object NeedsDownload : Story
    data object Downloading : Story
    data class Written(val text: String, val byAi: Boolean) : Story
}

fun plainStory(recap: Recap): String = buildList {
    add("You colored ${recap.days.size} days of ${recap.year}, and ${recap.topMoodDays} of them were ${Mood.entries[recap.topMood].word}.")
    recap.bestMonth?.let { add("${it.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} was your brightest month.") }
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
        appendLine("Write the last page of someone's mood diary for ${recap.year}, speaking to them as \"you\".")
        appendLine("Write exactly 3 short, warm, plain sentences. Mention two or three specific moments from their notes.")
        appendLine("Use only the facts and notes below. Do not invent anything, give advice, or guess at their health.")
        appendLine("No emojis, headings or lists.")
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
        val plain = Story.Written(plainStory(recap), false)
        if (recap.days.values.none { it.note.isNotBlank() }) return plain
        return withModel { model ->
            when (model.checkStatus()) {
                FeatureStatus.AVAILABLE -> {
                    val reply = withTimeoutOrNull(60_000) { model.generateContent(storyPrompt(recap)) }
                    val text = reply?.candidates?.firstOrNull()?.text?.trim().orEmpty()
                    if (text.isEmpty()) plain else Story.Written(text.take(600), true)
                }
                FeatureStatus.DOWNLOADABLE -> Story.NeedsDownload
                FeatureStatus.DOWNLOADING -> Story.Downloading
                else -> plain
            }
        } ?: plain
    }

    suspend fun download(recap: Recap): Story {
        val end = withModel { model ->
            model.download().first { it is DownloadStatus.DownloadCompleted || it is DownloadStatus.DownloadFailed }
        }
        return if (end is DownloadStatus.DownloadCompleted) write(recap) else Story.Written(plainStory(recap), false)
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
        null
    }
}

suspend fun bestPhotos(context: android.content.Context, recap: Recap): List<Pair<LocalDate, DayPhoto>> = buildList {
    for (date in recap.bestDays.take(60)) {
        Photos.on(context, date).firstOrNull()?.let { add(date to it) }
        if (size == 4) break
    }
}.sortedBy { it.first }

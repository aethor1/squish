package com.aethor1.squish

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.LocalDate
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class DayStore(private val folder: File, private val drafts: SharedPreferences, private val onSaved: () -> Unit) {
    private val file = File(folder, "days.json")
    private val part = File(folder, "days.json.part")
    private val writer = Executors.newSingleThreadExecutor()
    private val state = MutableStateFlow<Map<LocalDate, Day>>(emptyMap())
    private val failed = MutableStateFlow<String?>(null)

    val days: StateFlow<Map<LocalDate, Day>> = state
    val problem: StateFlow<String?> = failed

    init {
        File(folder, "days.json.bak").renameTo(file)
        if (file.exists()) {
            try {
                state.value = decodeDays(file.readText())
            } catch (error: Exception) {
                val copy = File(folder, "days-unreadable-${System.currentTimeMillis()}.json")
                runCatching { file.copyTo(copy) }.onFailure { file.renameTo(copy) }
                failed.value = "Squish couldn't read your saved days. The old file is kept, and you can load a backup from the menu."
            }
        }
    }

    fun set(date: LocalDate, day: Day?) = replace(if (day == null) state.value - date else state.value + (date to day))

    fun setMood(date: LocalDate, mood: Int) {
        set(date, Day(mood, state.value[date]?.note ?: draft(date).orEmpty()))
        drafts.edit { remove("$date") }
    }

    fun setNote(date: LocalDate, note: String) {
        val day = state.value[date]
        if (day == null) drafts.edit { clear().putString("$date", note) } else set(date, day.copy(note = note))
    }

    fun draft(date: LocalDate): String? = drafts.getString("$date", null)

    fun afterSaving(done: () -> Unit) = writer.execute(done)

    fun merge(loaded: Map<LocalDate, Day>) = replace(state.value + loaded)

    fun dismissProblem() {
        failed.value = null
    }

    private fun replace(days: Map<LocalDate, Day>) {
        state.value = days
        writer.execute {
            if (state.value != days) return@execute
            try {
                FileOutputStream(part).use {
                    it.write(encodeDays(days).encodeToByteArray())
                    it.fd.sync()
                }
                Files.move(part.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE)
            } catch (error: IOException) {
                failed.value = SAVE_FAILED
            }
            onSaved()
        }
    }

    companion object {
        private const val SAVE_FAILED = "That change didn't save. Free up some storage and try again."

        @Volatile
        private var shared: DayStore? = null

        fun get(context: Context): DayStore = shared ?: synchronized(this) {
            val app = context.applicationContext
            shared ?: DayStore(app.filesDir, app.getSharedPreferences("drafts", Context.MODE_PRIVATE)) { YearWidget.refresh(app) }.also { shared = it }
        }
    }
}

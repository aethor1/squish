package com.aethor1.squish

import android.content.Context
import android.util.AtomicFile
import androidx.core.content.edit
import java.io.File
import java.time.LocalDate
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class DayStore private constructor(private val context: Context) {
    private val file = AtomicFile(File(context.filesDir, "days.json"))
    private val drafts = context.getSharedPreferences("drafts", Context.MODE_PRIVATE)
    private val writer = Executors.newSingleThreadExecutor()
    private val state = MutableStateFlow<Map<LocalDate, Day>>(emptyMap())
    private val failed = MutableStateFlow<String?>(null)

    val days: StateFlow<Map<LocalDate, Day>> = state
    val problem: StateFlow<String?> = failed

    init {
        if (file.baseFile.exists() || File(file.baseFile.path + ".bak").exists()) {
            try {
                state.value = decodeDays(file.readFully().decodeToString())
            } catch (error: Exception) {
                val copy = File(context.filesDir, "days-unreadable-${System.currentTimeMillis()}.json")
                file.baseFile.copyTo(copy)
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
            val stream = try {
                file.startWrite()
            } catch (error: java.io.IOException) {
                failed.value = SAVE_FAILED
                return@execute
            }
            try {
                stream.write(encodeDays(days).encodeToByteArray())
                file.finishWrite(stream)
            } catch (error: java.io.IOException) {
                file.failWrite(stream)
                failed.value = SAVE_FAILED
            }
            YearWidget.refresh(context)
        }
    }

    companion object {
        private const val SAVE_FAILED = "That change didn't save. Free up some storage and try again."

        @Volatile
        private var shared: DayStore? = null

        fun get(context: Context): DayStore = shared ?: synchronized(this) {
            shared ?: DayStore(context.applicationContext).also { shared = it }
        }
    }
}

package com.aethor1.squish

import android.content.SharedPreferences
import java.io.File
import java.lang.reflect.Proxy
import java.time.LocalDate
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DayStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val day = LocalDate.of(2026, 12, 30)
    private val saved = mutableMapOf<String, String>()

    private inline fun <reified T> fake(crossinline answer: (String, Array<out Any?>, Any) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { self, method, args -> answer(method.name, args.orEmpty(), self) } as T

    private val drafts = fake<SharedPreferences> { name, args, _ ->
        when (name) {
            "getString" -> saved[args[0]] ?: args[1]
            "edit" -> fake<SharedPreferences.Editor> { change, values, editor ->
                when (change) {
                    "putString" -> saved["${values[0]}"] = "${values[1]}"
                    "remove" -> saved.remove(values[0])
                    "clear" -> saved.clear()
                }
                if (change == "apply") null else editor
            }
            else -> error(name)
        }
    }

    private fun open() = DayStore(folder.root, drafts) {}

    private fun DayStore.settle() = CountDownLatch(1).let {
        afterSaving(it::countDown)
        assertTrue(it.await(5, TimeUnit.SECONDS))
    }

    @Test
    fun daysAreThereAfterARestart() {
        val store = open()
        store.setMood(day, 5)
        store.setNote(day, "Beach with Maya")
        store.setMood(day.minusDays(1), 2)
        store.set(day.minusDays(1), null)
        store.settle()
        assertEquals(mapOf(day to Day(5, "Beach with Maya")), open().days.value)
    }

    @Test
    fun aNoteWaitsForItsColor() {
        open().setNote(day, "Long day")
        val store = open()
        assertTrue(store.days.value.isEmpty())
        assertEquals("Long day", store.draft(day))
        store.setMood(day, 1)
        store.settle()
        assertNull(store.draft(day))
        assertEquals(Day(1, "Long day"), open().days.value[day])
    }

    @Test
    fun changingTheColorKeepsTheNote() {
        val store = open()
        store.set(day, Day(1, "Long day"))
        store.setMood(day, 4)
        assertEquals(Day(4, "Long day"), store.days.value[day])
    }

    @Test
    fun aFailedSaveSaysSoAndKeepsTheOldFile() {
        open().run {
            setMood(day, 5)
            settle()
        }
        File(folder.root, "days.json.part").mkdir()
        val store = open()
        store.setMood(day, 1)
        store.settle()
        assertNotNull(store.problem.value)
        assertEquals(Day(5), open().days.value[day])
    }

    @Test
    fun aDamagedFileIsKeptAndSavingStillWorks() {
        File(folder.root, "days.json").writeText("{\"app\":\"squi")
        val store = open()
        assertNotNull(store.problem.value)
        store.setMood(day, 3)
        store.settle()
        assertEquals("{\"app\":\"squi", folder.root.listFiles()!!.single { it.name.startsWith("days-unreadable") }.readText())
        assertEquals(mapOf(day to Day(3)), open().days.value)
    }
}

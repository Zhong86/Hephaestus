package com.hephaestus.app.data

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FileSearchTest {
    private val jakarta = TimeZone.getTimeZone("Asia/Jakarta")

    private fun time(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0) =
        Calendar.getInstance(jakarta).apply { clear(); set(year, month - 1, day, hour, minute) }.timeInMillis

    private fun file(name: String, modified: Long) = FileEntry("/sdcard/$name", 1, modified, FileCategory.IMAGE)

    private val files = listOf(
        file("Beach Trip.jpg", time(2024, 6, 15, 0, 5)),
        file("IMG_0615.jpg", time(2024, 6, 30, 23, 55)),
        file("birthday.mp4", time(2023, 8, 15, 12)),
        file("notes-2024.png", time(2022, 1, 2, 12)),
    )

    private fun search(query: String, days: LongRange? = null, locale: Locale = Locale.ENGLISH) =
        FileSearch(query, days, jakarta, locale).let { s -> files.filter(s::matches).map { it.name } }

    @Test
    fun `finds by part of the name in any case`() {
        assertEquals(listOf("Beach Trip.jpg"), search("BEACH"))
        assertEquals(listOf("Beach Trip.jpg", "IMG_0615.jpg"), search(".jpg"))
    }

    @Test
    fun `finds by date in the usual ways of writing it`() {
        for (q in listOf("2024-06-15", "15/06/2024", "15/6/2024", "15.06.2024", "15 june 2024", "jun 15 2024", "15/6")) {
            assertEquals(q, listOf("Beach Trip.jpg"), search(q))
        }
        for (q in listOf("2024-06", "06/2024", "june", "Jun 2024")) {
            assertEquals(q, listOf("Beach Trip.jpg", "IMG_0615.jpg"), search(q))
        }
        assertEquals(listOf("Beach Trip.jpg", "IMG_0615.jpg", "notes-2024.png"), search("2024"))
    }

    @Test
    fun `understands month names in the phone's language`() =
        assertEquals(listOf("birthday.mp4"), search("15 agustus", locale = Locale.forLanguageTag("id")))

    @Test
    fun `needs every word to match`() {
        assertEquals(listOf("Beach Trip.jpg"), search("trip june"))
        assertEquals(emptyList<String>(), search("trip august"))
    }

    @Test
    fun `a bare number only looks at names`() = assertEquals(listOf("IMG_0615.jpg"), search("15"))

    @Test
    fun `date range includes both ends in local time`() {
        fun day(y: Int, m: Int, d: Int) = FileSearch.dayNumber(time(y, m, d, 12), jakarta)
        assertEquals(listOf("Beach Trip.jpg", "IMG_0615.jpg"), search("", day(2024, 6, 15)..day(2024, 6, 30)))
        assertEquals(emptyList<String>(), search("", day(2024, 6, 16)..day(2024, 6, 29)))
        assertEquals(listOf("IMG_0615.jpg"), search("img", day(2024, 6, 1)..day(2024, 6, 30)))
    }

    @Test
    fun `an empty search matches everything`() {
        assertTrue(FileSearch("  ").isEmpty)
        assertEquals(files.size, search("  ").size)
    }
}

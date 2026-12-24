package com.hephaestus.app.data.compress

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Mp4DatesTest {
    private val june2024 = 1_718_451_000_000L

    private fun box(type: String, body: ByteArray) = ByteArrayOutputStream().also {
        DataOutputStream(it).apply { writeInt(body.size + 8); writeBytes(type); write(body) }
    }.toByteArray()

    private fun movie(version: Int): File {
        val header = ByteArray(100).also { it[0] = version.toByte() }
        val bytes = box("ftyp", ByteArray(12)) + box("mdat", ByteArray(500) { 7 }) +
            box("moov", box("udta", ByteArray(20)) + box("mvhd", header))
        return File.createTempFile("mp4dates", ".mp4").apply { deleteOnExit(); writeBytes(bytes) }
    }

    @Test
    fun `writes and reads back the date in both header versions`() {
        for (version in 0..1) {
            val file = movie(version)
            val before = file.readBytes()
            assertNull(Mp4Dates.read(file))
            assertTrue(Mp4Dates.write(file, june2024))
            assertEquals(june2024, Mp4Dates.read(file))
            // Nothing but the header's two date fields may change.
            val datesAt = before.size - 100 + 4
            val after = file.readBytes()
            assertEquals(before.size, after.size)
            assertArrayEquals(before.copyOf(datesAt), after.copyOf(datesAt))
            val end = datesAt + if (version == 1) 16 else 8
            assertArrayEquals(before.copyOfRange(end, before.size), after.copyOfRange(end, after.size))
        }
    }

    @Test
    fun `leaves files without a movie header alone`() {
        val file = File.createTempFile("mp4dates", ".mkv").apply { deleteOnExit(); writeBytes(ByteArray(300) { 0x42 }) }
        assertNull(Mp4Dates.read(file))
        assertFalse(Mp4Dates.write(file, june2024))
        assertArrayEquals(ByteArray(300) { 0x42 }, file.readBytes())
    }
}

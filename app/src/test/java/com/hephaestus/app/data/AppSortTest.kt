package com.hephaestus.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class AppSortTest {
    private fun app(label: String, bytes: Long, lastUsed: Long?) = InstalledApp(label, label, false, bytes, lastUsed)

    private val apps = listOf(app("banking", 50, 900), app("Atlas", 10, null), app("Chat", 200, 1000), app("Demo", 30, null))

    private fun order(sort: AppSort) = apps.sortedFor(sort).map { it.label }

    @Test
    fun `sorts by size, last use and name`() {
        assertEquals(listOf("Chat", "banking", "Demo", "Atlas"), order(AppSort.SIZE))
        assertEquals(listOf("Demo", "Atlas", "banking", "Chat"), order(AppSort.UNUSED))
        assertEquals(listOf("Atlas", "banking", "Chat", "Demo"), order(AppSort.NAME))
    }
}

package com.hephaestus.app.data

import java.text.DateFormatSymbols
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * Finds files by name or date. Every word typed must match the file's name or its date, so
 * "beach june 2024" works. Dates can be a year, a month name (English or the phone's
 * language), "15 june", "2024-06", "2024-06-15" or "15/06/2024".
 */
class FileSearch(
    query: String,
    /** Days to include, counted from 1970-01-01, or null for any date. */
    private val days: LongRange? = null,
    private val zone: TimeZone = TimeZone.getDefault(),
    locale: Locale = Locale.getDefault(),
) {
    private class Day(val year: Int, val month: Int, val day: Int)
    private class Term(val matchesName: (String) -> Boolean, val matchesDate: (Day) -> Boolean)

    private val monthNames: List<List<String>> = (0..11).map { month ->
        listOf(Locale.ENGLISH, locale).map { DateFormatSymbols(it).months[month].lowercase(locale) }
    }
    private val terms: List<Term>
    private val calendar = Calendar.getInstance(zone)
    // Many photos share a day, so each day is only worked out once.
    private val dayCache = HashMap<Long, Day>()

    init {
        val words = query.trim().lowercase(locale).split(Regex("\\s+")).filter { it.isNotEmpty() }
        val hasMonth = words.any { monthsNamed(it).isNotEmpty() }
        terms = words.map { Term(nameMatcher(it, hasMonth), dateMatcher(it, hasMonth)) }
    }

    val isEmpty: Boolean get() = terms.isEmpty() && days == null

    fun matches(file: FileEntry): Boolean {
        val dayNumber = dayNumber(file.modified, zone)
        if (days != null && dayNumber !in days) return false
        return terms.all { term ->
            term.matchesName(file.name) || term.matchesDate(dayOf(dayNumber, file.modified))
        }
    }

    private fun dayOf(dayNumber: Long, time: Long) = dayCache.getOrPut(dayNumber) {
        calendar.timeInMillis = time
        Day(calendar[Calendar.YEAR], calendar[Calendar.MONTH] + 1, calendar[Calendar.DAY_OF_MONTH])
    }

    private fun monthsNamed(word: String): List<Int> =
        if (word.length < 3) emptyList() else (1..12).filter { m -> monthNames[m - 1].any { it.startsWith(word) } }

    private fun nameMatcher(word: String, hasMonth: Boolean): (String) -> Boolean {
        // In "15 june" the 15 is a day, so don't also find it inside "IMG_0615".
        if (hasMonth && word.length <= 2 && word.all { it.isDigit() }) {
            val alone = Regex("(?<!\\d)$word(?!\\d)")
            return { alone.containsMatchIn(it) }
        }
        return { it.contains(word, ignoreCase = true) }
    }

    private fun dateMatcher(word: String, hasMonth: Boolean): (Day) -> Boolean {
        val months = monthsNamed(word)
        if (months.isNotEmpty()) return { it.month in months }

        val parts = word.split('-', '/', '.')
        val numbers = parts.map { it.toIntOrNull() ?: return { false } }
        val yearFirst = parts.first().length == 4
        val yearLast = parts.last().length == 4
        return when (numbers.size) {
            1 -> when {
                yearFirst -> { day -> day.year == numbers[0] }
                // A bare "15" is only a day when a month is named too; otherwise it's noise.
                hasMonth -> { day -> day.day == numbers[0] }
                else -> { _ -> false }
            }
            2 -> when {
                yearFirst -> { day -> day.year == numbers[0] && day.month == numbers[1] }
                yearLast -> { day -> day.month == numbers[0] && day.year == numbers[1] }
                else -> { day -> day.day == numbers[0] && day.month == numbers[1] }
            }
            3 -> {
                val (a, month, c) = numbers
                when {
                    yearFirst -> { day -> day.year == a && day.month == month && day.day == c }
                    yearLast -> { day -> day.day == a && day.month == month && day.year == c }
                    else -> { _ -> false }
                }
            }
            else -> { _ -> false }
        }
    }

    companion object {
        const val DAY_MS = 86_400_000L

        /** The local calendar day a moment falls on, counted from 1970-01-01. */
        fun dayNumber(time: Long, zone: TimeZone): Long = Math.floorDiv(time + zone.getOffset(time), DAY_MS)
    }
}

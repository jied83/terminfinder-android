package de.jied.terminfinder.domain

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DateSelectionTest {
    private val today = LocalDate(2027, 1, 15)

    @Test
    fun lastDayIsTheLatestPickedDayOrTheRangeEnd() {
        assertEquals(LocalDate(2027, 1, 20), DateSelection(days = listOf("2027-01-20", "2027-01-03")).lastDay)
        assertEquals(LocalDate(2027, 2, 1), DateSelection(from = "2027-01-01", to = "2027-02-01").lastDay)
    }

    @Test
    fun anInvalidSelectionHasNoLastDayAndNeverExpires() {
        val reversed = DateSelection(from = "2027-01-10", to = "2027-01-01")

        assertEquals(null, reversed.lastDay)
        assertFalse(reversed.isExpired(today))
    }

    @Test
    fun expiresOnlyOnceTheLastDayIsBeforeToday() {
        assertTrue(DateSelection(days = listOf("2027-01-14")).isExpired(today))
        assertFalse(DateSelection(days = listOf("2027-01-15")).isExpired(today))
        assertFalse(DateSelection(days = listOf("2027-01-10", "2027-01-16")).isExpired(today))
    }

    @Test
    fun aTaskWithoutDatesNeverExpires() {
        assertFalse(MonitorTask(1, 120686, emptyList(), 2).datesExpired(today))
    }
}

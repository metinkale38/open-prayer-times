package dev.metinkale.openprayertimes.server

import dev.metinkale.openprayertimes.server.provider.nvcDate
import dev.metinkale.openprayertimes.server.utils.endOfYearOrNextYear
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class DateRangeTest {

    @Test
    fun decemberIncludesNextYear() {
        assertEquals(
            LocalDate.of(2027, 12, 31),
            LocalDate.of(2026, 12, 20).endOfYearOrNextYear()
        )
    }

    @Test
    fun otherMonthsEndAtEndOfYear() {
        assertEquals(
            LocalDate.of(2026, 12, 31),
            LocalDate.of(2026, 11, 30).endOfYearOrNextYear()
        )
    }

    @Test
    fun nextJanuaryCanBeExcluded() {
        assertEquals(
            LocalDate.of(2026, 12, 31),
            LocalDate.of(2026, 12, 20).endOfYearOrNextYear(includeNextYear = false)
        )
    }

    @Test
    fun nvcYearWindowMapsDatesAcrossBoundaries() {
        assertEquals(kotlinx.datetime.LocalDate(2025, 12, 31), nvcDate(2026, 0))
        assertEquals(kotlinx.datetime.LocalDate(2026, 1, 1), nvcDate(2026, 1))
        assertEquals(kotlinx.datetime.LocalDate(2026, 12, 31), nvcDate(2026, 365))
        assertEquals(kotlinx.datetime.LocalDate(2027, 1, 1), nvcDate(2026, 366))
        assertEquals(kotlinx.datetime.LocalDate(2027, 1, 2), nvcDate(2026, 367))
    }
}

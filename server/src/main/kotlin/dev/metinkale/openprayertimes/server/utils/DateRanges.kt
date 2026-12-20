package dev.metinkale.openprayertimes.server.utils

import java.time.LocalDate

internal fun LocalDate.endOfYearOrNextYear(includeNextYear: Boolean = true): LocalDate =
    if (monthValue == 12 && includeNextYear) LocalDate.of(year + 1, 12, 31)
    else LocalDate.of(year, 12, 31)

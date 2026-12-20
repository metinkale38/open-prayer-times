package dev.metinkale.openprayertimes.server

import dev.metinkale.openprayertimes.server.provider.DiyanetProvider
import dev.metinkale.openprayertimes.server.provider.IGMGProvider
import dev.metinkale.openprayertimes.server.provider.LondonProvider
import dev.metinkale.openprayertimes.server.provider.NVCProvider
import dev.metinkale.openprayertimes.server.provider.SemerkandProvider
import kotlinx.coroutines.runBlocking
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Local live smoke tests for provider APIs and December next-year ranges.
 *
 * These tests are skipped automatically when the required credentials are not present.
 * Provide the environment variables manually before running:
 *
 * DIYANET_USER, DIYANET_PASSWORD, IGMG_API_KEY, LONDON_PRAYER_TIMES_API_KEY
 */
class LiveProviderRangeTest {
    private val currentYear = LocalDate.now().year
    private val nextYear = currentYear + 1

    @Test
    fun diyanetReturnsNextYear() = runBlocking {
        val times = if (hasEnv("DIYANET_USER", "DIYANET_PASSWORD")) {
            DiyanetProvider.getPrayerTimes("11002")
        } else {
            println("SKIPPED diyanetReturnsNextYear: DIYANET_USER/DIYANET_PASSWORD not set")
            return@runBlocking
        }
        assertContainsDateIn(times, LocalDate.of(nextYear, 1, 1))
        assertContainsDateIn(times, LocalDate.of(nextYear, 12, 31))
    }

    @Test
    fun igmgCanReturnNextYear() = runBlocking {
        val times = if (hasEnv("IGMG_API_KEY")) {
            IGMGProvider.getPrayerTimes("20015")
        } else {
            println("SKIPPED igmgCanReturnNextYear: IGMG_API_KEY not set")
            return@runBlocking
        }
        assertContainsDateIn(times, LocalDate.of(nextYear, 1, 1))
    }

    @Test
    fun londonCanReturnNextYear() = runBlocking {
        val times = if (hasEnv("LONDON_PRAYER_TIMES_API_KEY")) {
            LondonProvider.getPrayerTimes("london")
        } else {
            println("SKIPPED londonCanReturnNextYear: LONDON_PRAYER_TIMES_API_KEY not set")
            return@runBlocking
        }
        assertContainsDateIn(times, LocalDate.of(nextYear, 1, 1))
    }

    @Test
    fun semerkandReturnsFullNextYear() = runBlocking {
        val times = SemerkandProvider.getPrayerTimes("c95")
        assertContainsDateIn(times, LocalDate.of(nextYear, 1, 1))
        assertContainsDateIn(times, LocalDate.of(nextYear, 12, 31))
    }

    @Test
    fun nvcReturnsCurrentWindow() = runBlocking {
        val times = NVCProvider.getPrayerTimes("5789")
        assertContainsDateIn(times, LocalDate.of(currentYear, 1, 1))
        assertContainsDateIn(times, LocalDate.of(currentYear, 12, 31))
    }

    private fun hasEnv(vararg names: String): Boolean =
        names.all { !System.getenv(it).isNullOrBlank() }

    private fun assertContainsDateIn(times: List<dev.metinkale.openprayertimes.DayTimes>, date: LocalDate) {
        assertTrue(
            times.any { it.date.toString() == date.toString() },
            "Expected $date in ${times.size} fetched days (${times.firstOrNull()?.date}..${times.lastOrNull()?.date})"
        )
    }
}

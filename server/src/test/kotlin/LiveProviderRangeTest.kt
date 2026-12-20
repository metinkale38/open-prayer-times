package dev.metinkale.openprayertimes.server

import dev.metinkale.diyanet.client.DiyanetApiClient
import dev.metinkale.openprayertimes.server.provider.LondonProvider
import dev.metinkale.openprayertimes.server.provider.IGMGProvider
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
            val result = DiyanetApiClient(System.getenv("DIYANET_USER"), System.getenv("DIYANET_PASSWORD"))
                .prayerTimes.getYearly(11002)
            println("DIANET response success=${result.success} message=${result.message} dataSize=${result.data?.size}")
            println("DIANET first=${result.data?.firstOrNull()?.gregorianDateShort} last=${result.data?.lastOrNull()?.gregorianDateShort}")
            result.data.orEmpty().map { it.gregorianDateShort }.also {
                println("DIANET contains ${nextYear}-01-01=${it.any { d -> d.endsWith(".01.${nextYear}") }}")
                println("DIANET contains ${nextYear}-12-31=${it.any { d -> d == "31.12.${nextYear}" }}")
            }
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
            println("LONDON fetching next-year range for london")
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

    private fun assertContainsDateIn(times: List<*>, date: LocalDate) {
        val dates = times.mapNotNull { item ->
            when (item) {
                is dev.metinkale.openprayertimes.DayTimes -> item.date.toString()
                is kotlinx.datetime.LocalDate -> item.toString()
                is String -> item.split(".").let { d -> if (d.size == 3) "${d[2]}-${d[1].padStart(2, '0')}-${d[0].padStart(2, '0')}" else item }
                else -> null
            }
        }
        assertTrue(
            dates.any { it == date.toString() },
            "Expected $date in ${dates.size} fetched days (${dates.firstOrNull()}..${dates.lastOrNull()})"
        )
    }
}

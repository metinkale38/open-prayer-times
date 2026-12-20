package dev.metinkale.openprayertimes.server.provider

import dev.metinkale.openprayertimes.DayTimes
import io.ktor.client.request.*
import io.ktor.client.statement.*
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.plus

object NVCProvider : PrayerTimesFetcher {
    // XML.php only returns the current year (plus the first two days of next January).
    override val supportsNextYearInDecember = false

    override suspend fun getPrayerTimes(key: String): List<DayTimes> {
        val year = java.time.LocalDate.now().year
        return httpClient.get("https://namazvakti.com/XML.php?cityID=$key").bodyAsText().lines()
            .filter { "<prayertimes" in it }
            .map {
                val date = it.split("\"").let {
                    val dayOfYear = it[1].toInt()
                    nvcDate(year, dayOfYear)
                }

                val times = it.split(">")[1].split("<")[0].split("\t")


                DayTimes(
                    date = date,
                    fajr = times[0].parseTime(),
                    sabah = times[1].parseTime(),
                    sun = times[2].parseTime(),
                    // Ishrak
                    // Karahat
                    dhuhr = times[5].parseTime(),
                    asr = times[6].parseTime(),
                    asrHanafi = times[7].parseTime(),
                    // isfirar
                    maghrib = times[9].parseTime(),
                    // ishtibak
                    ishaa = times[11].parseTime(),
                    // ishaa thani
                    // Qibla Time
                    isFajrEstimated = times[0].startsWith("*"),
                    isSabahEstimated = times[1].startsWith("*"),
                    isIshaaEstimated = times[11].startsWith("*")
                )
            }
    }


    // toLocalTime() seems not to work so we do it here
    private fun String.parseTime() =
        replace("*", "").split(":").let { LocalTime(it[0].toInt(), it[1].toInt()) }
}

internal fun nvcDate(year: Int, dayOfYear: Int): LocalDate =
    LocalDate(year - 1, 12, 31).plus(dayOfYear, DateTimeUnit.DAY)
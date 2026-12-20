package dev.metinkale.openprayertimes.server.provider

import dev.metinkale.openprayertimes.DayTimes
import io.ktor.client.request.*
import io.ktor.client.statement.*
import kotlinx.coroutines.CancellationException
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory

object LondonProvider : PrayerTimesFetcher {
    private val json = Json { ignoreUnknownKeys = true }
    private val logger = LoggerFactory.getLogger("LondonProvider")

    override suspend fun getPrayerTimes(key: String): List<DayTimes> {
        val now = java.time.LocalDate.now()
        val currentYear = fetch(now.year)
        if (now.monthValue != 12) return currentYear

        val nextYear = try {
            fetch(now.year + 1).also {
                println("LONDON fetched nextYear=${it.size} first=${it.firstOrNull()?.date} last=${it.lastOrNull()?.date}")
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            println("LONDON failed year=${now.year + 1} error=${e::class.qualifiedName}: ${e.message}")
            logger.warn("Could not fetch ${now.year + 1} prayer times", e)
            emptyList()
        }
        return currentYear + nextYear
    }

    private suspend fun fetch(year: Int, month: Int? = null): List<DayTimes> {
        val monthParam = month?.let { "&month=$it" }.orEmpty()
        val url = "https://www.londonprayertimes.com/api/times/?format=json&key=${System.getenv("LONDON_PRAYER_TIMES_API_KEY")}&year=$year$monthParam"
        val body = httpClient.get(url).bodyAsText()
        println("LONDON request year=$year hasKey=${!System.getenv("LONDON_PRAYER_TIMES_API_KEY").isNullOrBlank()} body=${body.take(500)}")
        val response = json.decodeFromString(Result.serializer(), body)

        return response.times?.values?.map {
            val date = LocalDate.parse(it.date!!)
            val times = mutableListOf(
                LocalTime.parse(it.fajr!!),
                LocalTime.parse(it.sunrise!!),
                LocalTime.parse(it.dhuhr!!),
                LocalTime.parse(it.asr!!),
                LocalTime.parse(it.asr_2!!),
                LocalTime.parse(it.magrib!!),
                LocalTime.parse(it.isha!!),
            )

            var last: LocalTime? = null
            times.forEachIndexed { index, time ->
                val previous = last
                if (previous != null && previous > time) {
                    times[index] = LocalTime(time.hour + 12, time.minute)
                }
                last = times[index]
            }

            DayTimes(
                date,
                fajr = times[0],
                sun = times[1],
                dhuhr = times[2],
                asr = times[3],
                asrHanafi = times[4],
                maghrib = times[5],
                ishaa = times[6]
            )
        } ?: emptyList()
    }

    @Serializable
    private data class Result(
        val times: Map<String, Times>? = null
    )

    @Serializable
    private data class Times(
        val date: String? = null,
        val fajr: String? = null,
        val sunrise: String? = null,
        val dhuhr: String? = null,
        val asr: String? = null,
        val asr_2: String? = null,
        val magrib: String? = null,
        val isha: String? = null
    )
}

package dev.metinkale.openprayertimes.server.api

import dev.metinkale.openprayertimes.City
import dev.metinkale.openprayertimes.DayTimes
import dev.metinkale.openprayertimes.Provider
import dev.metinkale.openprayertimes.hijri.now
import dev.metinkale.openprayertimes.server.db.table.TimesTable
import dev.metinkale.openprayertimes.server.feature.ListableProvider
import dev.metinkale.openprayertimes.server.provider.PrayerTimesFetcher
import dev.metinkale.openprayertimes.server.utils.endOfYearOrNextYear
import io.ktor.http.*
import io.ktor.server.plugins.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toKotlinLocalDate

private val today get() = LocalDate.now()

private suspend fun outputEnd(provider: Provider): LocalDate =
    today.toJavaLocalDate()
        .endOfYearOrNextYear(PrayerTimesFetcher.find(provider).supportsNextYearInDecember)
        .toKotlinLocalDate()

private suspend fun resolveCity(path: List<String>): City {
    return ListableProvider.getCity(path.map { it.replace("+", " ") }) ?: throw NotFoundException("City not found")
}

private fun City.requireProvider(): Provider =
    Provider.entries.firstOrNull { it.name == provider } ?: throw NotFoundException("Provider not found")

suspend fun RoutingContext.handleCSV(path: List<String>) {
    val city = resolveCity(path)
    val times = getPrayerTimes(city.requireProvider(), city.id, today, outputEnd(city.requireProvider()))

    val csv = (listOf("Date;Fajr;Shuruq;Dhuhr;Asr;Maghrib;Ishaa")
            + times.map { "${it.date};${it.fajr};${it.sun};${it.dhuhr};${it.asr};${it.maghrib};${it.ishaa}" }
            ).joinToString("\n")
    call.response.header(HttpHeaders.ContentDisposition, "inline; filename=\"${city.names.first()}}.csv\"")
    call.respondText(csv, contentType = ContentType.Text.CSV)
}

suspend fun RoutingContext.handleJSON(path: List<String>) {
    val city = resolveCity(path)
    val times = getPrayerTimes(city.requireProvider(), city.id, today, outputEnd(city.requireProvider()))
    call.respond(times)
}

suspend fun RoutingContext.handleToday(path: List<String>) {
    val city = resolveCity(path)
    val times = getPrayerTimes(city.requireProvider(), city.id, today, today)
    call.respond(times)
}

suspend fun RoutingContext.handleDate(path: List<String>, date: String) {
    val city = resolveCity(path)
    val date = LocalDate.parse(date)
    val times = getPrayerTimes(city.requireProvider(), city.id, date, date)
    call.respond(times)

}

private suspend fun getPrayerTimes(
    provider: Provider,
    key: String,
    from: LocalDate,
    to: LocalDate
): List<DayTimes> {

    var times = TimesTable.get(provider, key, from, to)
    if (times.size < from.daysUntil(to) + 1) {
        // do not try again and again if fetching did not work last time
        if (requestedLastHours.contains(provider.name + key)) {
            if (times.isNotEmpty()) return times
            throw RuntimeException("Could not fetch prayer times for this city, please try later again.")
        }
        requestedLastHours.add(provider.name + key)
        times = PrayerTimesFetcher.find(provider).getPrayerTimes(key)
            .also { TimesTable.save(provider, key, it) }
            .filter { it.date >= from && (it.date <= to) }
    }
    return times.sortedBy { it.date }
}


private val requestedLastHours = SimpleTimedSet<String>(60 * 60 * 1000)

class SimpleTimedSet<T>(private val ttlMillis: Long) {
    private val map = mutableMapOf<T, Long>()

    fun add(key: T) {
        map[key] = System.currentTimeMillis() + ttlMillis
    }

    operator fun contains(key: T): Boolean {
        val expireTime = map[key] ?: return false
        if (System.currentTimeMillis() > expireTime) {
            map.remove(key)
            return false
        }
        return true
    }

    val size: Int
        get() {
            return map.size
        }
}
package dev.metinkale.openprayertimes

import io.ktor.client.HttpClient
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import kotlinx.serialization.json.Json
import java.net.URI
import java.net.URISyntaxException
import java.net.URLEncoder
import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException


object OpenPrayerTimes {
    const val DEFAULT_BASE_URL = "https://opt.mk38.de"

    @Volatile
    private var currentBaseUrl = DEFAULT_BASE_URL

    /**
     * Tolerates new response fields and drops unknowns; provider additions must still be
     * released in a client version because [City.provider] is a typed enum.
     */
    internal val clientJson = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    internal fun createHttpClient(): HttpClient = HttpClient {
        install(ContentNegotiation) {
            json(clientJson)
        }
    }

    @Volatile
    internal var httpClient: HttpClient = createHttpClient()

    val client: HttpClient
        get() = httpClient

    fun configure(baseUrl: String) {
        currentBaseUrl = normalizeBaseUrl(baseUrl)
    }

    fun baseUrl(): String = currentBaseUrl

    private fun normalizeBaseUrl(value: String): String {
        val trimmed = value.trim()
        require(trimmed.isNotEmpty()) { "Base URL must not be blank" }

        val normalized = trimmed.removeSuffix("/")
        val uri = try {
            URI(normalized)
        } catch (e: URISyntaxException) {
            throw IllegalArgumentException("Invalid base URL: $value", e)
        }

        require(uri.scheme.equals("http", true) || uri.scheme.equals("https", true)) {
            "Base URL must use http or https: $value"
        }
        require(!uri.host.isNullOrBlank()) { "Base URL must contain a host: $value" }
        require(uri.query == null && uri.fragment == null) {
            "Base URL must not contain a query or fragment: $value"
        }

        return normalized
    }

    private fun endpoint(path: String): String = "${currentBaseUrl.trimEnd('/')}/$path"

    private const val MAX_ERROR_BODY_SNIPPET = 512

    private suspend fun HttpResponse.requireSuccessBody(): String {
        if (status.isSuccess()) return bodyAsText()

        val snippet = bodyAsText().trim().takeIf { it.isNotEmpty() }
            ?.let { if (it.length > MAX_ERROR_BODY_SNIPPET) it.take(MAX_ERROR_BODY_SNIPPET) + "…" else it }
        val retryAfterSeconds = headers[HttpHeaders.RetryAfter]?.let(::parseRetryAfterSeconds)
        val description = status.description

        if (status == HttpStatusCode.TooManyRequests) {
            throw TooManyRequestsException(retryAfterSeconds, snippet)
        }
        throw HttpStatusException(status.value, description, retryAfterSeconds, snippet)
    }

    private fun parseRetryAfterSeconds(value: String): Long? {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return null
        trimmed.toLongOrNull()?.let { return it.takeIf { seconds -> seconds >= 0 } }
        return try {
            val retryAt = ZonedDateTime.parse(trimmed, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant()
            (retryAt.epochSecond - Instant.now().epochSecond).coerceAtLeast(0)
        } catch (_: DateTimeParseException) {
            null
        }
    }

    private suspend fun getJsonBody(path: String): String = client.get(endpoint(path)).requireSuccessBody()

    suspend fun search(latitude: Double, longitude: Double): List<City> {
        return clientJson.decodeFromString(getJsonBody("search?lat=$latitude&lng=$longitude"))
    }

    suspend fun list(path: List<String>): Pair<List<String>?, City?> {
        val body = getJsonBody(path.joinToString("/"))
        return when (body.trimStart().firstOrNull()) {
            '[' -> clientJson.decodeFromString<List<String>>(body) to null
            else -> null to clientJson.decodeFromString<City>(body)
        }
    }

    suspend fun search(query: String): List<City> {
        return clientJson.decodeFromString(getJsonBody("search?q=${URLEncoder.encode(query, "UTF-8")}"))
    }

    suspend fun fetch(provider: Provider, key: String): List<DayTimes> = fetch(provider.name, key)

    suspend fun fetch(provider: String, key: String): List<DayTimes> {
        return clientJson.decodeFromString(getJsonBody("$provider/$key/json"))
    }
}

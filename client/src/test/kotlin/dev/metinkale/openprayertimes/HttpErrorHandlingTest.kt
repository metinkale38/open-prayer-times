package dev.metinkale.openprayertimes

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.SerializationException
import java.io.IOException
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HttpErrorHandlingTest {

    @BeforeTest
    fun setUp() {
        OpenPrayerTimes.configure(OpenPrayerTimes.DEFAULT_BASE_URL)
        OpenPrayerTimes.httpClient = OpenPrayerTimes.createHttpClient()
    }

    @AfterTest
    fun tearDown() {
        OpenPrayerTimes.httpClient.close()
        OpenPrayerTimes.httpClient = OpenPrayerTimes.createHttpClient()
        OpenPrayerTimes.configure(OpenPrayerTimes.DEFAULT_BASE_URL)
    }

    private fun installMock(engine: MockEngine) {
        OpenPrayerTimes.httpClient = HttpClient(engine) {
            install(ContentNegotiation) {
                json(OpenPrayerTimes.clientJson)
            }
        }
    }

    private fun jsonHeaders() = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    private fun textHeaders() = headersOf(HttpHeaders.ContentType, ContentType.Text.Plain.toString())

    private val cityJson =
        """[{"id":"1","lat":1.0,"lng":2.0,"country":"XY","names":["Test"],"provider":"Calc","timezone":"UTC"}]"""

    private val timesJson =
        """[{"date":"2026-01-01","fajr":"05:00","sun":"06:00","dhuhr":"12:00","asr":"15:00","maghrib":"18:00","ishaa":"19:00"}]"""

    @Test
    fun testSuccessForAllEndpoints() = runBlocking {
        val engine = MockEngine { request ->
            val path = request.url.encodedPath
            when {
                path.endsWith("/search") -> respond(cityJson, HttpStatusCode.OK, jsonHeaders())
                path.endsWith("/Diyanet/Berlin") -> respond("""["Berlin","Bern"]""", HttpStatusCode.OK, jsonHeaders())
                path.endsWith("/json") -> respond(timesJson, HttpStatusCode.OK, jsonHeaders())
                else -> error("Unexpected path: $path")
            }
        }
        installMock(engine)

        assertEquals("1", OpenPrayerTimes.search("Test").single().id)
        assertEquals("1", OpenPrayerTimes.search(1.0, 2.0).single().id)
        assertEquals(listOf("Berlin", "Bern"), OpenPrayerTimes.list(listOf("Diyanet", "Berlin")).first)
        assertEquals(1, OpenPrayerTimes.fetch(Provider.Diyanet, "Berlin").size)
        assertEquals(1, OpenPrayerTimes.fetch("Diyanet", "Berlin").size)
    }

    @Test
    fun test429WithRetryAfter() = runBlocking {
        installMock(MockEngine {
            respond(
                content = "Too Many Requests",
                status = HttpStatusCode.TooManyRequests,
                headers = headersOf(
                    HttpHeaders.ContentType to listOf(ContentType.Text.Plain.toString()),
                    HttpHeaders.RetryAfter to listOf("42")
                )
            )
        })

        val error = assertFailsWith<TooManyRequestsException> {
            OpenPrayerTimes.search("Berlin")
        }

        assertIs<HttpStatusException>(error)
        assertIs<IOException>(error)
        assertEquals(429, error.statusCode)
        assertEquals("Too Many Requests", error.statusDescription)
        assertEquals(42L, error.retryAfterSeconds)
        assertEquals("Too Many Requests", error.bodySnippet)
        assertTrue(error.isRateLimit)
        assertTrue(error.message!!.contains("429"))
        assertTrue(error.message!!.contains("42"))
    }

    @Test
    fun test429WithoutRetryAfter() = runBlocking {
        installMock(MockEngine {
            respond(
                content = "Too Many Requests",
                status = HttpStatusCode.TooManyRequests,
                headers = textHeaders()
            )
        })

        val error = assertFailsWith<TooManyRequestsException> {
            OpenPrayerTimes.fetch(Provider.Diyanet, "Berlin")
        }

        assertNull(error.retryAfterSeconds)
        assertEquals(429, error.statusCode)
        assertTrue(error.isRateLimit)
    }

    @Test
    fun test429WithHttpDateRetryAfter() = runBlocking {
        val retryAt = Instant.now().plusSeconds(120)
        val header = DateTimeFormatter.RFC_1123_DATE_TIME.format(retryAt.atZone(ZoneOffset.UTC))
        installMock(MockEngine {
            respond(
                content = "Too Many Requests",
                status = HttpStatusCode.TooManyRequests,
                headers = headersOf(
                    HttpHeaders.ContentType to listOf(ContentType.Text.Plain.toString()),
                    HttpHeaders.RetryAfter to listOf(header)
                )
            )
        })

        val error = assertFailsWith<TooManyRequestsException> {
            OpenPrayerTimes.list(listOf("Diyanet", "Berlin"))
        }

        val retryAfter = error.retryAfterSeconds
        assertTrue(retryAfter != null && retryAfter in 110..120, "Unexpected Retry-After: $retryAfter")
    }

    @Test
    fun test500PlaintextIsTypedHttpError() = runBlocking {
        installMock(MockEngine {
            respond(
                content = "Internal Server Error",
                status = HttpStatusCode.InternalServerError,
                headers = textHeaders()
            )
        })

        val error = assertFailsWith<HttpStatusException> {
            OpenPrayerTimes.search(52.5, 13.4)
        }

        assertFalse(error is TooManyRequestsException)
        assertEquals(500, error.statusCode)
        assertEquals("Internal Server Error", error.statusDescription)
        assertEquals("Internal Server Error", error.bodySnippet)
        assertNull(error.retryAfterSeconds)
        assertFalse(error.isRateLimit)
    }

    @Test
    fun test404PlaintextIsTypedHttpError() = runBlocking {
        installMock(MockEngine {
            respond(
                content = "Not Found",
                status = HttpStatusCode.NotFound,
                headers = textHeaders()
            )
        })

        val error = assertFailsWith<HttpStatusException> {
            OpenPrayerTimes.list(listOf("Unknown", "City"))
        }

        assertEquals(404, error.statusCode)
        assertEquals("Not Found", error.bodySnippet)
    }

    @Test
    fun testInvalidJsonOnSuccessStillFailsAsSerializationError() = runBlocking {
        installMock(MockEngine {
            respond(
                content = "Too Many Requests",
                status = HttpStatusCode.OK,
                headers = textHeaders()
            )
        })

        assertFailsWith<SerializationException> {
            OpenPrayerTimes.search("Berlin")
        }
        Unit
    }

    @Test
    fun testErrorBodySnippetIsTruncated() = runBlocking {
        val longBody = "x".repeat(2000)
        installMock(MockEngine {
            respond(
                content = longBody,
                status = HttpStatusCode.BadGateway,
                headers = textHeaders()
            )
        })

        val error = assertFailsWith<HttpStatusException> {
            OpenPrayerTimes.search("Berlin")
        }

        val snippet = error.bodySnippet!!
        assertEquals(513, snippet.length)
        assertTrue(snippet.endsWith("…"))
    }
}

package dev.metinkale.openprayertimes

import java.io.IOException

/**
 * Thrown when the open-prayer-times API responds with a non-2xx HTTP status.
 *
 * Extends [IOException] so existing callers that handle network failures via
 * `IOException` keep working, while typed consumers can inspect [statusCode],
 * [retryAfterSeconds] and [bodySnippet].
 */
open class HttpStatusException(
    val statusCode: Int,
    val statusDescription: String,
    val retryAfterSeconds: Long? = null,
    val bodySnippet: String? = null,
    cause: Throwable? = null,
) : IOException(buildMessage(statusCode, statusDescription, retryAfterSeconds, bodySnippet), cause) {

    val isRateLimit: Boolean
        get() = statusCode == 429

    companion object {
        private fun buildMessage(
            statusCode: Int,
            statusDescription: String,
            retryAfterSeconds: Long?,
            bodySnippet: String?,
        ): String = buildString {
            append("HTTP ").append(statusCode)
            if (statusDescription.isNotBlank()) append(' ').append(statusDescription)
            if (retryAfterSeconds != null) append(" (Retry-After: ").append(retryAfterSeconds).append('s', ')')
            if (!bodySnippet.isNullOrBlank()) append(": ").append(bodySnippet)
        }
    }
}

/** Specialized [HttpStatusException] for HTTP 429 "Too Many Requests" responses. */
class TooManyRequestsException(
    retryAfterSeconds: Long? = null,
    bodySnippet: String? = null,
) : HttpStatusException(
    statusCode = 429,
    statusDescription = "Too Many Requests",
    retryAfterSeconds = retryAfterSeconds,
    bodySnippet = bodySnippet,
)

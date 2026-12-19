package com.example.network

import java.io.IOException
import java.net.SocketTimeoutException

internal data class ClassifiedError(val code: String, val message: String)

internal object ErrorClassifier {
    fun fromHttp(status: Int, body: String): ClassifiedError {
        val text = body.lowercase()
        val invalidKey = listOf("invalid api key", "invalid_api_key", "incorrect api key", "invalid token", "invalid credential").any(text::contains)
        val quota = listOf("quota exceeded", "insufficient quota", "billing hard limit", "out of credits", "credit balance").any(text::contains)
        val unsupported = listOf("not supported", "unsupported model", "does not support", "not available for this model", "method not allowed").any(text::contains)
        return when {
            status == 401 && invalidKey -> ClassifiedError("INVALID_API_KEY", "Provider explicitly rejected the API key.")
            status == 401 -> ClassifiedError("UNAUTHORIZED", "Authentication was rejected (HTTP 401).")
            status == 403 && quota -> ClassifiedError("QUOTA_EXCEEDED", "Provider reported an exhausted quota or account balance.")
            status == 403 -> ClassifiedError("FORBIDDEN", "Provider denied access (HTTP 403).")
            status == 404 -> ClassifiedError("NOT_FOUND", "Requested endpoint or resource was not found (HTTP 404).")
            status == 429 && quota -> ClassifiedError("QUOTA_EXCEEDED", "Provider reported an exhausted quota.")
            status == 429 -> ClassifiedError("RATE_LIMITED", "Provider rate limit was reached (HTTP 429).")
            status == 400 && unsupported -> ClassifiedError("UNSUPPORTED", "Provider explicitly reported this capability as unsupported.")
            status == 400 -> ClassifiedError("BAD_REQUEST", "Provider rejected the request (HTTP 400).")
            status == 405 || status == 501 -> ClassifiedError("UNSUPPORTED", "Provider explicitly does not support this operation (HTTP $status).")
            status in 400..499 -> ClassifiedError("BAD_REQUEST", "Provider rejected the request (HTTP $status).")
            status in 500..599 -> ClassifiedError("SERVER_ERROR", "Provider server failed (HTTP $status).")
            status in 200..299 -> ClassifiedError("OK", "HTTP request succeeded.")
            else -> ClassifiedError("UNKNOWN", "Unexpected HTTP status $status.")
        }
    }

    fun fromThrowable(error: Throwable): ClassifiedError = when (error) {
        is SocketTimeoutException -> ClassifiedError("TIMEOUT", "Request timed out.")
        is IOException -> ClassifiedError("NETWORK_ERROR", error.localizedMessage ?: "Network request failed.")
        else -> ClassifiedError("UNKNOWN", error.localizedMessage ?: "Unexpected request failure.")
    }
}

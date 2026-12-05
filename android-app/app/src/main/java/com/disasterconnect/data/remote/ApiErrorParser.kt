package com.disasterconnect.data.remote

import com.disasterconnect.data.remote.dto.ApiErrorResponse
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import retrofit2.HttpException

data class ParsedApiError(
    val code: String?,
    val message: String,
    val isUnauthorized: Boolean = false,
    val isNetworkError: Boolean = false
)

@Singleton
class ApiErrorParser @Inject constructor(
    private val json: Json
) {
    fun parse(throwable: Throwable): ParsedApiError = when (throwable) {
        is HttpException -> parseHttpBody(
            statusCode = throwable.code(),
            rawBody = throwable.response()?.errorBody()?.string()
        )
        is IOException -> ParsedApiError(
            code = "NETWORK_UNAVAILABLE",
            message = "Unable to reach the server. Your changes are saved locally.",
            isNetworkError = true
        )
        else -> ParsedApiError(
            code = "UNKNOWN_ERROR",
            message = throwable.localizedMessage ?: "An unexpected error occurred."
        )
    }

    fun parseHttpBody(statusCode: Int, rawBody: String?): ParsedApiError {
        val parsed = rawBody?.let { body ->
            runCatching { json.decodeFromString<ApiErrorResponse>(body) }.getOrNull()
        }
        val code = parsed?.error?.code
        val message = parsed?.error?.message ?: when (statusCode) {
            400 -> "Invalid request. Please check your inputs."
            401 -> "Session expired. Please sign in again."
            403 -> "You are not permitted to perform this action."
            404 -> "Requested resource was not found."
            409 -> "This resource conflicts with an existing record."
            413 -> "Uploaded file exceeds the 5 MB size limit."
            415 -> "Unsupported file format. Only JPEG, PNG, and WebP are allowed."
            429 -> "Too many requests. Please wait a moment and try again."
            503 -> "Server database is temporarily unavailable."
            else -> "Request failed (HTTP $statusCode)."
        }
        return ParsedApiError(
            code = code,
            message = message,
            isUnauthorized = statusCode == 401
        )
    }
}

package com.sharemeal.app.data.api

import com.sharemeal.app.core.common.AppError
import com.sharemeal.app.core.common.AppResult
import java.io.IOException
import java.util.Locale
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import retrofit2.HttpException
import retrofit2.Response

internal val apiJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    encodeDefaults = true
}

internal val json: Json get() = apiJson

suspend inline fun <T : Any> executeApi(
    crossinline call: suspend () -> Response<T>
): AppResult<T> = try {
    val response = call()
    if (!response.isSuccessful) {
        AppResult.Failure(mapApiResponseError(response))
    } else {
        val body = response.body()
        if (body != null) {
            AppResult.Success(body)
        } else {
            AppResult.Failure(AppError.Unknown("The server returned an empty response."))
        }
    }
} catch (error: IOException) {
    AppResult.Failure(mapApiThrowable(error))
} catch (error: HttpException) {
    AppResult.Failure(mapApiThrowable(error))
} catch (error: AppError) {
    AppResult.Failure(error)
} catch (error: Exception) {
    AppResult.Failure(mapApiThrowable(error))
}

fun mapApiThrowable(throwable: Throwable): AppError = when (throwable) {
    is AppError -> throwable
    is IOException -> AppError.Network(
        throwable.message?.takeIf(String::isNotBlank) ?: "Network unavailable.",
        throwable
    )
    is HttpException -> throwable.response()?.let(::mapApiResponseError)
        ?: AppError.Unknown(throwable.message ?: "Request failed.", throwable)
    else -> AppError.Unknown(
        throwable.message?.takeIf(String::isNotBlank) ?: "Something went wrong.",
        throwable
    )
}

fun mapApiError(code: String, message: String, details: List<ApiErrorDetailDto>?): AppError {
    val normalized = code.trim().uppercase(Locale.US)
    return when (normalized) {
        "UNAUTHORIZED" -> AppError.Unauthorized(message)
        "FORBIDDEN" -> AppError.Forbidden(message)
        "NOT_FOUND" -> AppError.NotFound(message)
        "VALIDATION_ERROR", "BAD_REQUEST", "INVALID_INPUT", "UNPROCESSABLE" -> AppError.Validation(
            fieldErrors = details.orEmpty().mapNotNull { detail ->
                val path = detail.path?.takeIf(String::isNotBlank) ?: return@mapNotNull null
                path to (detail.message?.takeIf(String::isNotBlank) ?: message)
            }.toMap(),
            message = message
        )
        in conflictCodes -> AppError.Conflict(message)
        "UNAVAILABLE", "RATE_LIMITED" -> AppError.Unknown(message)
        else -> AppError.Unknown(message)
    }
}

fun mapApiResponseError(response: Response<*>): AppError {
    val raw = runCatching { response.errorBody()?.string() }.getOrNull().orEmpty()
    if (raw.isNotBlank()) {
        val envelope = runCatching {
            apiJson.decodeFromString<ApiErrorEnvelope>(raw)
        }.getOrNull()
        if (envelope != null) {
            return mapApiError(envelope.error.code, envelope.error.message, envelope.error.details)
        }
        val loose = parseLooseError(raw, response.code())
        if (loose != null) return loose
    }
    val code = httpErrorCode(response.code())
    return mapApiError(code, httpErrorMessage(response.code()), null)
}

private val conflictCodes = setOf(
    "CONFLICT",
    "INVALID_TRANSITION",
    "DUPLICATE_REQUEST",
    "DONATION_NOT_REQUESTABLE",
    "SAFETY_BLOCKED",
    "QUANTITY_EXCEEDED",
    "DUPLICATE_PICKUP",
    "PICKUP_EXISTS",
    "PICKUP_QUANTITY_INVALID",
    "COLLECTION_REQUIRED",
    "DISTRIBUTION_EXISTS"
)

private fun parseLooseError(raw: String, httpStatus: Int): AppError? {
    val root = runCatching { apiJson.parseToJsonElement(raw) }.getOrNull() as? JsonObject ?: return null
    val error = root["error"] as? JsonObject ?: root
    val code = error.string("code") ?: return null
    val message = error.string("message") ?: httpErrorMessage(httpStatus)
    return mapApiError(code, message, error["details"]?.toErrorDetails())
}

private fun JsonElement.toErrorDetails(): List<ApiErrorDetailDto> = when (this) {
    is JsonArray -> runCatching {
        apiJson.decodeFromJsonElement<List<ApiErrorDetailDto>>(this)
    }.getOrDefault(emptyList())
    is JsonObject -> entries.map { (key, value) ->
        ApiErrorDetailDto(
            path = key,
            message = (value as? JsonPrimitive)?.content ?: value.toString()
        )
    }
    else -> emptyList()
}

private fun JsonObject.string(name: String): String? =
    (this[name] as? JsonPrimitive)?.content?.takeIf(String::isNotBlank)

private fun httpErrorCode(status: Int): String = when (status) {
    400 -> "VALIDATION_ERROR"
    401 -> "UNAUTHORIZED"
    403 -> "FORBIDDEN"
    404 -> "NOT_FOUND"
    409 -> "CONFLICT"
    429 -> "RATE_LIMITED"
    in 500..599 -> "UNAVAILABLE"
    else -> "HTTP_$status"
}

private fun httpErrorMessage(status: Int): String = "The server returned HTTP $status."

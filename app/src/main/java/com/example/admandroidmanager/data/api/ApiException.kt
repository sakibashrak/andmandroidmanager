package com.example.admandroidmanager.data.api

/**
 * A failed request. [status] is the HTTP status, or 0 when the backend couldn't
 * be reached. [code] is the backend's opaque error code (e.g. "EW9L8"), if it
 * sent one: show it, never interpret it.
 */
class ApiException(val status: Int, val code: String?, message: String) : Exception(message)

/** What an error alert shows: the message and, when the backend sent one, its code. */
data class ErrorInfo(val message: String, val code: String? = null, val status: Int? = null) {
    /** One-line form for alerts and snackbars: "message (EW9L8)". */
    val text: String get() = if (code != null) "$message ($code)" else message
}

/** Per-call wording by HTTP status, e.g. mapOf(409 to "That email is already in use."). */
typealias StatusMessages = Map<Int, String>

fun Throwable.errorInfo(messages: StatusMessages = emptyMap()): ErrorInfo =
    if (this is ApiException) ErrorInfo(messages[status] ?: message.orEmpty(), code, status)
    else ErrorInfo(message ?: toString())

/** Wording by HTTP status. Error bodies say nothing about the cause, so the status picks the message. */
internal val STATUS_MESSAGES: StatusMessages = mapOf(
    400 to "The server rejected the request.",
    401 to "Your session has ended. Log in again.",
    403 to "You don't have permission to do that.",
    404 to "Not found.",
    409 to "That conflicts with the current state.",
    502 to "Firebase rejected the push.",
    503 to "The server isn't configured. Contact the operator.",
)

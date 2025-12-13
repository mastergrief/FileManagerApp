package com.filemanager.util

import com.filemanager.data.repository.FileError
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.io.FileNotFoundException
import java.io.IOException

/**
 * Sealed class representing application-level errors.
 */
sealed class AppError {
    data class FileOperation(val operation: String, val path: String, val cause: String) : AppError()
    data class Permission(val permission: String) : AppError()
    data class Terminal(val message: String) : AppError()
    data class Generic(val message: String, val recoverable: Boolean = true) : AppError()

    /**
     * Converts the error to a user-friendly message.
     */
    fun toUserMessage(): String = when (this) {
        is FileOperation -> "Failed to $operation: $cause"
        is Permission -> "Missing permission: $permission"
        is Terminal -> "Terminal error: $message"
        is Generic -> message
    }
}

/**
 * Centralized error handler for the application.
 * Provides a SharedFlow for error events that can be observed by UI components.
 */
object ErrorHandler {
    private val _errors = MutableSharedFlow<AppError>(extraBufferCapacity = 10)
    val errors: SharedFlow<AppError> = _errors.asSharedFlow()

    /**
     * Reports an application error.
     *
     * @param error The error to report
     */
    fun reportError(error: AppError) {
        _errors.tryEmit(error)
        Logger.e("ErrorHandler", error.toUserMessage())
    }

    /**
     * Reports a file operation error.
     *
     * @param error The file error
     * @param operation The operation that failed
     * @param path The file path involved
     */
    fun reportFileError(error: FileError, operation: String = "access", path: String = "") {
        val appError = AppError.FileOperation(operation, path, error.toUserMessage())
        reportError(appError)
    }

    /**
     * Handles an exception and converts it to an AppError.
     *
     * @param e The exception to handle
     * @param context Additional context about where the error occurred
     * @return The converted AppError
     */
    fun handleException(e: Exception, context: String = ""): AppError {
        val error = when (e) {
            is SecurityException -> AppError.Permission(context.ifEmpty { "storage" })
            is FileNotFoundException -> AppError.FileOperation("access", context, "File not found")
            is IOException -> AppError.FileOperation("access", context, e.message ?: "I/O error")
            else -> AppError.Generic(e.message ?: "Unknown error occurred")
        }
        reportError(error)
        return error
    }

    /**
     * Maps an exception to a FileError type.
     *
     * @param e The exception to map
     * @return The corresponding FileError
     */
    fun mapExceptionToFileError(e: Exception): FileError {
        return when (e) {
            is SecurityException -> FileError.PermissionDenied
            is FileNotFoundException -> FileError.FileNotFound
            is IOException -> FileError.IOError(e.message ?: "Unknown I/O error")
            else -> FileError.Unknown(e.message ?: "Unknown error")
        }
    }
}

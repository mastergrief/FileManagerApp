package com.filemanager.data.repository

/**
 * Sealed class representing the result of a file operation.
 * Provides type-safe error handling for file system operations.
 */
sealed class FileOperationResult<out T> {
    data class Success<T>(val data: T) : FileOperationResult<T>()
    data class Error(val error: FileError) : FileOperationResult<Nothing>()

    /**
     * Returns the data if successful, null otherwise.
     */
    fun getOrNull(): T? = when (this) {
        is Success -> data
        is Error -> null
    }

    /**
     * Returns the data if successful, default value otherwise.
     */
    fun getOrDefault(default: @UnsafeVariance T): T = when (this) {
        is Success -> data
        is Error -> default
    }

    /**
     * Maps the success value to a new type.
     */
    inline fun <R> map(transform: (T) -> R): FileOperationResult<R> = when (this) {
        is Success -> Success(transform(data))
        is Error -> this
    }

    /**
     * Executes the action if this is a Success.
     */
    inline fun onSuccess(action: (T) -> Unit): FileOperationResult<T> {
        if (this is Success) action(data)
        return this
    }

    /**
     * Executes the action if this is an Error.
     */
    inline fun onError(action: (FileError) -> Unit): FileOperationResult<T> {
        if (this is Error) action(error)
        return this
    }

    /**
     * Returns true if this is a Success.
     */
    val isSuccess: Boolean get() = this is Success

    /**
     * Returns true if this is an Error.
     */
    val isError: Boolean get() = this is Error
}

/**
 * Sealed class representing different types of file operation errors.
 */
sealed class FileError {
    object PermissionDenied : FileError()
    object FileNotFound : FileError()
    object FileAlreadyExists : FileError()
    object InsufficientStorage : FileError()
    object ReadOnly : FileError()
    object AccessDenied : FileError()
    object NotADirectory : FileError()
    object DirectoryNotEmpty : FileError()
    object InvalidPath : FileError()
    object OperationCancelled : FileError()

    // Root-specific errors
    object RootNotAvailable : FileError()
    object RootAccessDenied : FileError()
    object SELinuxDenied : FileError()
    object RootRequired : FileError()

    data class IOError(val message: String) : FileError()
    data class Unknown(val message: String) : FileError()

    /**
     * Converts the error to a user-friendly message.
     */
    fun toUserMessage(): String = when (this) {
        PermissionDenied -> "Permission denied. Please grant storage access."
        FileNotFound -> "File or folder not found."
        FileAlreadyExists -> "A file with this name already exists."
        InsufficientStorage -> "Not enough storage space available."
        ReadOnly -> "This location is read-only."
        AccessDenied -> "Access denied to this location."
        NotADirectory -> "The path is not a directory."
        DirectoryNotEmpty -> "Directory is not empty."
        InvalidPath -> "Invalid file path."
        OperationCancelled -> "Operation was cancelled."
        RootNotAvailable -> "Root access is not available on this device."
        RootAccessDenied -> "Root access was denied. Please grant superuser permission."
        SELinuxDenied -> "Operation blocked by SELinux security policy."
        RootRequired -> "This operation requires root access."
        is IOError -> "I/O error: $message"
        is Unknown -> message
    }

    /**
     * Returns true if this error is related to root access issues.
     */
    fun isRootRelated(): Boolean = when (this) {
        RootNotAvailable, RootAccessDenied, SELinuxDenied, RootRequired -> true
        else -> false
    }
}

/**
 * Conflict resolution options for file operations.
 */
enum class ConflictResolution {
    SKIP,
    OVERWRITE,
    RENAME,
    CANCEL
}

/**
 * Represents a file conflict during copy/move operations.
 */
data class FileConflict(
    val sourceName: String,
    val destinationPath: String,
    val isDirectory: Boolean
)

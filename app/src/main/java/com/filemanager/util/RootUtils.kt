package com.filemanager.util

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader

/**
 * Utility class for managing root access and executing privileged operations.
 * Provides detection, validation, and execution of root commands.
 */
object RootUtils {
    private const val TAG = "RootUtils"

    // Common su binary locations
    private val SU_PATHS = listOf(
        "/system/bin/su",
        "/system/xbin/su",
        "/sbin/su",
        "/su/bin/su",
        "/magisk/.core/bin/su",
        "/data/local/xbin/su",
        "/data/local/bin/su",
        "/data/local/su"
    )

    // Cached root availability status
    @Volatile
    private var cachedRootAvailable: Boolean? = null

    // Path to the detected su binary
    @Volatile
    private var suBinaryPath: String? = null

    /**
     * Result of a root command execution.
     */
    sealed class RootResult<out T> {
        data class Success<T>(val data: T) : RootResult<T>()
        data class Error(val error: RootError) : RootResult<Nothing>()
    }

    /**
     * Types of root-related errors.
     */
    sealed class RootError {
        object RootNotAvailable : RootError()
        object RootAccessDenied : RootError()
        object SELinuxDenied : RootError()
        object Timeout : RootError()
        data class CommandFailed(val exitCode: Int, val message: String) : RootError()
        data class Exception(val message: String) : RootError()

        fun toUserMessage(): String = when (this) {
            RootNotAvailable -> "Root access is not available on this device."
            RootAccessDenied -> "Root access was denied. Please grant superuser permission."
            SELinuxDenied -> "Operation blocked by SELinux policy."
            Timeout -> "Root command timed out."
            is CommandFailed -> "Command failed (exit code $exitCode): $message"
            is Exception -> "Error: $message"
        }
    }

    /**
     * Checks if root access is available on the device.
     * Results are cached for performance.
     *
     * @param forceRecheck If true, ignores cached result and rechecks
     * @return true if root is available, false otherwise
     */
    suspend fun isRootAvailable(forceRecheck: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        if (!forceRecheck && cachedRootAvailable != null) {
            return@withContext cachedRootAvailable!!
        }

        // Check if su binary exists
        val suPath = findSuBinary()
        if (suPath == null) {
            Logger.d(TAG, "No su binary found")
            cachedRootAvailable = false
            return@withContext false
        }

        suBinaryPath = suPath
        Logger.d(TAG, "Found su binary at: $suPath")

        // Test if su actually works
        val testResult = testRootAccess()
        cachedRootAvailable = testResult

        if (testResult) {
            Logger.i(TAG, "Root access is available")
        } else {
            Logger.w(TAG, "Root access test failed")
        }

        testResult
    }

    /**
     * Finds the su binary on the system.
     *
     * @return Path to su binary, or null if not found
     */
    private fun findSuBinary(): String? {
        for (path in SU_PATHS) {
            val file = File(path)
            if (file.exists() && file.canExecute()) {
                return path
            }
        }

        // Also try using 'which' command
        try {
            val process = Runtime.getRuntime().exec(arrayOf("which", "su"))
            val reader = BufferedReader(InputStreamReader(process.inputStream))
            val result = reader.readLine()
            process.waitFor()
            reader.close()

            if (!result.isNullOrBlank() && File(result).exists()) {
                return result
            }
        } catch (e: Exception) {
            Logger.d(TAG, "which su failed: ${e.message}")
        }

        return null
    }

    /**
     * Tests if root access can actually be obtained.
     *
     * @return true if root access works, false otherwise
     */
    private fun testRootAccess(): Boolean {
        return try {
            val process = Runtime.getRuntime().exec(arrayOf(getSuPath(), "-c", "id"))
            val reader = BufferedReader(InputStreamReader(process.inputStream))
            val output = reader.readText()
            val exitCode = process.waitFor()
            reader.close()

            // Check if output contains uid=0 (root)
            exitCode == 0 && output.contains("uid=0")
        } catch (e: Exception) {
            Logger.e(TAG, "Root access test failed", e)
            false
        }
    }

    /**
     * Gets the path to the su binary.
     *
     * @return Path to su, defaults to /system/bin/su
     */
    fun getSuPath(): String = suBinaryPath ?: "/system/bin/su"

    /**
     * Executes a command with root privileges.
     *
     * @param command The command to execute
     * @param timeoutMs Maximum time to wait for command completion (default 30 seconds)
     * @return RootResult containing output string or error
     */
    suspend fun executeRootCommand(
        command: String,
        timeoutMs: Long = 30000
    ): RootResult<String> = withContext(Dispatchers.IO) {
        if (!isRootAvailable()) {
            return@withContext RootResult.Error(RootError.RootNotAvailable)
        }

        try {
            Logger.d(TAG, "Executing root command: $command")

            val process = Runtime.getRuntime().exec(arrayOf(getSuPath(), "-c", command))

            // Read output
            val outputReader = BufferedReader(InputStreamReader(process.inputStream))
            val errorReader = BufferedReader(InputStreamReader(process.errorStream))

            val output = StringBuilder()
            val errorOutput = StringBuilder()

            // Start reading threads
            val outputThread = Thread {
                try {
                    outputReader.forEachLine { output.appendLine(it) }
                } catch (e: Exception) { /* ignore */ }
            }
            val errorThread = Thread {
                try {
                    errorReader.forEachLine { errorOutput.appendLine(it) }
                } catch (e: Exception) { /* ignore */ }
            }

            outputThread.start()
            errorThread.start()

            // Wait with timeout
            val completed = process.waitFor(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS)

            if (!completed) {
                process.destroyForcibly()
                Logger.w(TAG, "Root command timed out")
                return@withContext RootResult.Error(RootError.Timeout)
            }

            outputThread.join(1000)
            errorThread.join(1000)

            outputReader.close()
            errorReader.close()

            val exitCode = process.exitValue()

            if (exitCode == 0) {
                Logger.d(TAG, "Root command succeeded")
                RootResult.Success(output.toString().trim())
            } else {
                val errorMsg = errorOutput.toString().trim().ifEmpty { output.toString().trim() }
                Logger.w(TAG, "Root command failed with exit code $exitCode: $errorMsg")

                // Check for SELinux denial
                if (errorMsg.contains("Permission denied") &&
                    (errorMsg.contains("selinux") || errorMsg.contains("avc:"))) {
                    RootResult.Error(RootError.SELinuxDenied)
                } else {
                    RootResult.Error(RootError.CommandFailed(exitCode, errorMsg))
                }
            }
        } catch (e: SecurityException) {
            Logger.e(TAG, "Security exception executing root command", e)
            RootResult.Error(RootError.RootAccessDenied)
        } catch (e: Exception) {
            Logger.e(TAG, "Exception executing root command", e)
            RootResult.Error(RootError.Exception(e.message ?: "Unknown error"))
        }
    }

    /**
     * Lists files in a directory using root access.
     *
     * @param path Directory path
     * @param showHidden Whether to include hidden files
     * @return RootResult containing list of file paths or error
     */
    suspend fun listFilesAsRoot(
        path: String,
        showHidden: Boolean = false
    ): RootResult<List<RootFileInfo>> = withContext(Dispatchers.IO) {
        // Use ls with detailed output format
        val flags = if (showHidden) "-la" else "-l"
        val result = executeRootCommand("ls $flags \"$path\" 2>/dev/null")

        when (result) {
            is RootResult.Success -> {
                try {
                    val files = parseLsOutput(path, result.data, showHidden)
                    RootResult.Success(files)
                } catch (e: Exception) {
                    Logger.e(TAG, "Error parsing ls output", e)
                    RootResult.Error(RootError.Exception("Failed to parse directory listing"))
                }
            }
            is RootResult.Error -> result
        }
    }

    /**
     * Parses ls -l output to extract file information.
     */
    private fun parseLsOutput(basePath: String, output: String, showHidden: Boolean): List<RootFileInfo> {
        val files = mutableListOf<RootFileInfo>()
        val lines = output.lines().filter { it.isNotBlank() }

        for (line in lines) {
            // Skip total line and empty lines
            if (line.startsWith("total ") || line.isBlank()) continue

            // Parse ls -l format: permissions links owner group size month day time/year name
            // Example: drwxr-xr-x 2 root root 4096 Jan 1 00:00 dirname
            val parts = line.split(Regex("\\s+"), limit = 9)
            if (parts.size < 9) continue

            val permissions = parts[0]
            val size = parts[4].toLongOrNull() ?: 0L
            val name = parts[8]

            // Skip . and .. entries
            if (name == "." || name == "..") continue

            // Skip hidden files if not requested
            if (!showHidden && name.startsWith(".")) continue

            val isDirectory = permissions.startsWith("d")
            val isSymlink = permissions.startsWith("l")
            val fullPath = if (basePath == "/") "/$name" else "$basePath/$name"

            files.add(RootFileInfo(
                name = name,
                path = fullPath,
                isDirectory = isDirectory,
                isSymlink = isSymlink,
                size = size,
                permissions = permissions,
                isReadable = permissions.contains("r"),
                isWritable = permissions.contains("w"),
                isExecutable = permissions.contains("x")
            ))
        }

        return files.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
    }

    /**
     * Checks if a path exists using root access.
     */
    suspend fun existsAsRoot(path: String): Boolean {
        val result = executeRootCommand("test -e \"$path\" && echo 'exists'")
        return result is RootResult.Success && result.data.contains("exists")
    }

    /**
     * Checks if a path is a directory using root access.
     */
    suspend fun isDirectoryAsRoot(path: String): Boolean {
        val result = executeRootCommand("test -d \"$path\" && echo 'yes'")
        return result is RootResult.Success && result.data.contains("yes")
    }

    /**
     * Checks if a path is readable using root access.
     */
    suspend fun isReadableAsRoot(path: String): Boolean {
        val result = executeRootCommand("test -r \"$path\" && echo 'yes'")
        return result is RootResult.Success && result.data.contains("yes")
    }

    /**
     * Deletes a file or directory using root access.
     */
    suspend fun deleteAsRoot(path: String, recursive: Boolean = false): RootResult<Boolean> {
        val flags = if (recursive) "-rf" else "-f"
        val result = executeRootCommand("rm $flags \"$path\"")
        return when (result) {
            is RootResult.Success -> RootResult.Success(true)
            is RootResult.Error -> result
        }
    }

    /**
     * Creates a directory using root access.
     */
    suspend fun mkdirAsRoot(path: String, parents: Boolean = false): RootResult<Boolean> {
        val flags = if (parents) "-p" else ""
        val result = executeRootCommand("mkdir $flags \"$path\"")
        return when (result) {
            is RootResult.Success -> RootResult.Success(true)
            is RootResult.Error -> result
        }
    }

    /**
     * Creates an empty file using root access.
     */
    suspend fun touchAsRoot(path: String): RootResult<Boolean> {
        val result = executeRootCommand("touch \"$path\"")
        return when (result) {
            is RootResult.Success -> RootResult.Success(true)
            is RootResult.Error -> result
        }
    }

    /**
     * Copies a file or directory using root access.
     */
    suspend fun copyAsRoot(
        source: String,
        destination: String,
        recursive: Boolean = false
    ): RootResult<Boolean> {
        val flags = if (recursive) "-r" else ""
        val result = executeRootCommand("cp $flags \"$source\" \"$destination\"")
        return when (result) {
            is RootResult.Success -> RootResult.Success(true)
            is RootResult.Error -> result
        }
    }

    /**
     * Moves a file or directory using root access.
     */
    suspend fun moveAsRoot(source: String, destination: String): RootResult<Boolean> {
        val result = executeRootCommand("mv \"$source\" \"$destination\"")
        return when (result) {
            is RootResult.Success -> RootResult.Success(true)
            is RootResult.Error -> result
        }
    }

    /**
     * Renames a file or directory using root access.
     */
    suspend fun renameAsRoot(path: String, newName: String): RootResult<Boolean> {
        val parent = File(path).parent ?: return RootResult.Error(
            RootError.Exception("Invalid path")
        )
        val newPath = "$parent/$newName"
        return moveAsRoot(path, newPath)
    }

    /**
     * Gets file size using root access.
     */
    suspend fun getFileSizeAsRoot(path: String): Long {
        val result = executeRootCommand("stat -c %s \"$path\" 2>/dev/null || stat -f %z \"$path\" 2>/dev/null")
        return when (result) {
            is RootResult.Success -> result.data.trim().toLongOrNull() ?: 0L
            is RootResult.Error -> 0L
        }
    }

    /**
     * Clears the cached root availability status.
     * Call this if the device root status might have changed.
     */
    fun clearCache() {
        cachedRootAvailable = null
        suBinaryPath = null
    }
}

/**
 * File information retrieved via root access.
 */
data class RootFileInfo(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val isSymlink: Boolean = false,
    val size: Long = 0L,
    val permissions: String = "",
    val isReadable: Boolean = true,
    val isWritable: Boolean = false,
    val isExecutable: Boolean = false
)

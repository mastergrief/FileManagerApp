package com.filemanager.data.repository

import android.content.Context
import com.filemanager.data.model.FileItem
import com.filemanager.util.Logger
import com.filemanager.util.PermissionUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Repository for file system operations.
 * Provides a data access layer for file operations with proper error handling.
 *
 * @param context Optional application context for permission checks
 */
class FileRepository(private val context: Context? = null) {

    companion object {
        private const val TAG = "FileRepository"
        private const val BUFFER_SIZE = 8192
    }

    /**
     * Lists files in a directory.
     *
     * @param path Directory path to list
     * @param showHidden Whether to include hidden files
     * @return FileOperationResult containing list of FileItems or error
     */
    suspend fun listFiles(path: String, showHidden: Boolean = false): FileOperationResult<List<FileItem>> =
        withContext(Dispatchers.IO) {
            Logger.d(TAG, "Listing files in: $path")

            if (!hasStoragePermission()) {
                Logger.w(TAG, "Storage permission denied")
                return@withContext FileOperationResult.Error(FileError.PermissionDenied)
            }

            val directory = File(path)

            checkReadAccess(directory)?.let { error ->
                return@withContext FileOperationResult.Error(error)
            }

            if (!directory.isDirectory) {
                return@withContext FileOperationResult.Error(FileError.NotADirectory)
            }

            try {
                val files = directory.listFiles()
                    ?.filter { showHidden || !it.isHidden }
                    ?.map { FileItem.fromFile(it) }
                    ?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
                    ?: emptyList()

                Logger.d(TAG, "Listed ${files.size} files")
                FileOperationResult.Success(files)
            } catch (e: SecurityException) {
                Logger.e(TAG, "Security exception listing files", e)
                FileOperationResult.Error(FileError.PermissionDenied)
            } catch (e: Exception) {
                Logger.e(TAG, "Error listing files", e)
                FileOperationResult.Error(FileError.IOError(e.message ?: "Unknown error"))
            }
        }

    /**
     * Deletes a file or directory.
     *
     * @param path Path to delete
     * @return FileOperationResult with success boolean or error
     */
    suspend fun deleteFile(path: String): FileOperationResult<Boolean> = withContext(Dispatchers.IO) {
        Logger.d(TAG, "Deleting: $path")

        val file = File(path)

        checkWriteAccess(file)?.let { error ->
            return@withContext FileOperationResult.Error(error)
        }

        try {
            val result = if (file.isDirectory) {
                file.deleteRecursively()
            } else {
                file.delete()
            }

            if (result) {
                Logger.i(TAG, "Successfully deleted: $path")
                FileOperationResult.Success(true)
            } else {
                Logger.w(TAG, "Failed to delete: $path")
                FileOperationResult.Error(FileError.Unknown("Failed to delete file"))
            }
        } catch (e: SecurityException) {
            Logger.e(TAG, "Security exception deleting file", e)
            FileOperationResult.Error(FileError.PermissionDenied)
        } catch (e: Exception) {
            Logger.e(TAG, "Error deleting file", e)
            FileOperationResult.Error(FileError.IOError(e.message ?: "Unknown error"))
        }
    }

    /**
     * Renames a file or directory.
     *
     * @param oldPath Current path
     * @param newName New name for the file
     * @return FileOperationResult with success boolean or error
     */
    suspend fun renameFile(oldPath: String, newName: String): FileOperationResult<Boolean> =
        withContext(Dispatchers.IO) {
            Logger.d(TAG, "Renaming: $oldPath to $newName")

            val file = File(oldPath)
            val newFile = File(file.parent, newName)

            checkWriteAccess(file)?.let { error ->
                return@withContext FileOperationResult.Error(error)
            }

            if (newFile.exists()) {
                return@withContext FileOperationResult.Error(FileError.FileAlreadyExists)
            }

            try {
                val result = file.renameTo(newFile)
                if (result) {
                    Logger.i(TAG, "Successfully renamed to: ${newFile.path}")
                    FileOperationResult.Success(true)
                } else {
                    Logger.w(TAG, "Failed to rename: $oldPath")
                    FileOperationResult.Error(FileError.Unknown("Failed to rename file"))
                }
            } catch (e: SecurityException) {
                Logger.e(TAG, "Security exception renaming file", e)
                FileOperationResult.Error(FileError.PermissionDenied)
            } catch (e: Exception) {
                Logger.e(TAG, "Error renaming file", e)
                FileOperationResult.Error(FileError.IOError(e.message ?: "Unknown error"))
            }
        }

    /**
     * Creates a new folder.
     *
     * @param parentPath Parent directory path
     * @param name Name of the new folder
     * @return FileOperationResult with success boolean or error
     */
    suspend fun createFolder(parentPath: String, name: String): FileOperationResult<Boolean> =
        withContext(Dispatchers.IO) {
            Logger.d(TAG, "Creating folder: $parentPath/$name")

            val parent = File(parentPath)
            checkWriteAccess(parent)?.let { error ->
                return@withContext FileOperationResult.Error(error)
            }

            val folder = File(parentPath, name)
            if (folder.exists()) {
                return@withContext FileOperationResult.Error(FileError.FileAlreadyExists)
            }

            try {
                val result = folder.mkdir()
                if (result) {
                    Logger.i(TAG, "Successfully created folder: ${folder.path}")
                    FileOperationResult.Success(true)
                } else {
                    Logger.w(TAG, "Failed to create folder: ${folder.path}")
                    FileOperationResult.Error(FileError.Unknown("Failed to create folder"))
                }
            } catch (e: SecurityException) {
                Logger.e(TAG, "Security exception creating folder", e)
                FileOperationResult.Error(FileError.PermissionDenied)
            } catch (e: Exception) {
                Logger.e(TAG, "Error creating folder", e)
                FileOperationResult.Error(FileError.IOError(e.message ?: "Unknown error"))
            }
        }

    /**
     * Creates a new file.
     *
     * @param parentPath Parent directory path
     * @param name Name of the new file
     * @return FileOperationResult with success boolean or error
     */
    suspend fun createFile(parentPath: String, name: String): FileOperationResult<Boolean> =
        withContext(Dispatchers.IO) {
            Logger.d(TAG, "Creating file: $parentPath/$name")

            val parent = File(parentPath)
            checkWriteAccess(parent)?.let { error ->
                return@withContext FileOperationResult.Error(error)
            }

            val file = File(parentPath, name)
            if (file.exists()) {
                return@withContext FileOperationResult.Error(FileError.FileAlreadyExists)
            }

            try {
                val result = file.createNewFile()
                if (result) {
                    Logger.i(TAG, "Successfully created file: ${file.path}")
                    FileOperationResult.Success(true)
                } else {
                    Logger.w(TAG, "Failed to create file: ${file.path}")
                    FileOperationResult.Error(FileError.Unknown("Failed to create file"))
                }
            } catch (e: SecurityException) {
                Logger.e(TAG, "Security exception creating file", e)
                FileOperationResult.Error(FileError.PermissionDenied)
            } catch (e: Exception) {
                Logger.e(TAG, "Error creating file", e)
                FileOperationResult.Error(FileError.IOError(e.message ?: "Unknown error"))
            }
        }

    /**
     * Copies a file or directory to a destination.
     *
     * @param sourcePath Source file/directory path
     * @param destPath Destination directory path
     * @param onConflict Callback to handle file conflicts
     * @param onProgress Callback for copy progress (0-100)
     * @return FileOperationResult with success boolean or error
     */
    suspend fun copyFile(
        sourcePath: String,
        destPath: String,
        onConflict: suspend (FileConflict) -> ConflictResolution = { ConflictResolution.RENAME },
        onProgress: (Int) -> Unit = {}
    ): FileOperationResult<Boolean> = withContext(Dispatchers.IO) {
        Logger.d(TAG, "Copying: $sourcePath to $destPath")

        val source = File(sourcePath)
        checkReadAccess(source)?.let { error ->
            return@withContext FileOperationResult.Error(error)
        }

        val destDir = File(destPath)
        checkWriteAccess(destDir)?.let { error ->
            return@withContext FileOperationResult.Error(error)
        }

        var dest = File(destPath, source.name)

        // Handle conflict if destination exists
        if (dest.exists()) {
            val conflict = FileConflict(
                sourceName = source.name,
                destinationPath = dest.absolutePath,
                isDirectory = source.isDirectory
            )

            when (onConflict(conflict)) {
                ConflictResolution.SKIP -> {
                    Logger.d(TAG, "Skipping copy due to conflict")
                    return@withContext FileOperationResult.Success(false)
                }
                ConflictResolution.CANCEL -> {
                    Logger.d(TAG, "Copy cancelled due to conflict")
                    return@withContext FileOperationResult.Error(FileError.OperationCancelled)
                }
                ConflictResolution.OVERWRITE -> {
                    Logger.d(TAG, "Overwriting existing file")
                    // Continue with copy, will overwrite
                }
                ConflictResolution.RENAME -> {
                    dest = generateUniqueName(dest)
                    Logger.d(TAG, "Renamed to: ${dest.name}")
                }
            }
        }

        try {
            if (source.isDirectory) {
                source.copyRecursively(dest, overwrite = true)
                Logger.i(TAG, "Successfully copied directory")
            } else {
                val totalBytes = source.length()
                var copiedBytes = 0L

                FileInputStream(source).use { input ->
                    FileOutputStream(dest).use { output ->
                        val buffer = ByteArray(BUFFER_SIZE)
                        var bytesRead: Int
                        while (input.read(buffer).also { bytesRead = it } != -1) {
                            output.write(buffer, 0, bytesRead)
                            copiedBytes += bytesRead
                            if (totalBytes > 0) {
                                onProgress(((copiedBytes * 100) / totalBytes).toInt())
                            }
                        }
                    }
                }
                Logger.i(TAG, "Successfully copied file")
            }
            FileOperationResult.Success(true)
        } catch (e: SecurityException) {
            Logger.e(TAG, "Security exception copying file", e)
            FileOperationResult.Error(FileError.PermissionDenied)
        } catch (e: Exception) {
            Logger.e(TAG, "Error copying file", e)
            FileOperationResult.Error(FileError.IOError(e.message ?: "Unknown error"))
        }
    }

    /**
     * Moves a file or directory to a destination.
     *
     * @param sourcePath Source file/directory path
     * @param destPath Destination directory path
     * @return FileOperationResult with success boolean or error
     */
    suspend fun moveFile(sourcePath: String, destPath: String): FileOperationResult<Boolean> =
        withContext(Dispatchers.IO) {
            Logger.d(TAG, "Moving: $sourcePath to $destPath")

            val source = File(sourcePath)
            checkWriteAccess(source)?.let { error ->
                return@withContext FileOperationResult.Error(error)
            }

            val destDir = File(destPath)
            checkWriteAccess(destDir)?.let { error ->
                return@withContext FileOperationResult.Error(error)
            }

            val dest = File(destPath, source.name)
            if (dest.exists()) {
                return@withContext FileOperationResult.Error(FileError.FileAlreadyExists)
            }

            try {
                val result = source.renameTo(dest)
                if (result) {
                    Logger.i(TAG, "Successfully moved to: ${dest.path}")
                    FileOperationResult.Success(true)
                } else {
                    Logger.w(TAG, "Failed to move: $sourcePath")
                    FileOperationResult.Error(FileError.Unknown("Failed to move file"))
                }
            } catch (e: SecurityException) {
                Logger.e(TAG, "Security exception moving file", e)
                FileOperationResult.Error(FileError.PermissionDenied)
            } catch (e: Exception) {
                Logger.e(TAG, "Error moving file", e)
                FileOperationResult.Error(FileError.IOError(e.message ?: "Unknown error"))
            }
        }

    /**
     * Gets file information.
     *
     * @param path File path
     * @return FileOperationResult with FileItem or error
     */
    suspend fun getFileInfo(path: String): FileOperationResult<FileItem> = withContext(Dispatchers.IO) {
        Logger.d(TAG, "Getting file info: $path")

        val file = File(path)
        checkReadAccess(file)?.let { error ->
            return@withContext FileOperationResult.Error(error)
        }

        try {
            FileOperationResult.Success(FileItem.fromFile(file))
        } catch (e: Exception) {
            Logger.e(TAG, "Error getting file info", e)
            FileOperationResult.Error(FileError.IOError(e.message ?: "Unknown error"))
        }
    }

    /**
     * Searches for files matching a query.
     *
     * @param path Starting directory for search
     * @param query Search query (case-insensitive)
     * @return FileOperationResult with list of matching FileItems or error
     */
    suspend fun searchFiles(path: String, query: String): FileOperationResult<List<FileItem>> =
        withContext(Dispatchers.IO) {
            Logger.d(TAG, "Searching for: $query in $path")

            val directory = File(path)
            checkReadAccess(directory)?.let { error ->
                return@withContext FileOperationResult.Error(error)
            }

            try {
                val results = mutableListOf<FileItem>()

                fun searchRecursive(dir: File) {
                    dir.listFiles()?.forEach { file ->
                        if (file.name.contains(query, ignoreCase = true)) {
                            results.add(FileItem.fromFile(file))
                        }
                        if (file.isDirectory && file.canRead()) {
                            searchRecursive(file)
                        }
                    }
                }

                searchRecursive(directory)
                Logger.d(TAG, "Found ${results.size} results")
                FileOperationResult.Success(results)
            } catch (e: SecurityException) {
                Logger.e(TAG, "Security exception during search", e)
                FileOperationResult.Error(FileError.PermissionDenied)
            } catch (e: Exception) {
                Logger.e(TAG, "Error during search", e)
                FileOperationResult.Error(FileError.IOError(e.message ?: "Unknown error"))
            }
        }

    // ========== Helper Methods ==========

    /**
     * Checks if storage permission is granted.
     */
    private fun hasStoragePermission(): Boolean {
        return context?.let { PermissionUtils.hasStoragePermission(it) } ?: true
    }

    /**
     * Checks read access for a file.
     *
     * @return FileError if access denied, null if accessible
     */
    private fun checkReadAccess(file: File): FileError? {
        if (!file.exists()) return FileError.FileNotFound
        if (!file.canRead()) return FileError.AccessDenied
        return null
    }

    /**
     * Checks write access for a file or its parent.
     *
     * @return FileError if access denied, null if accessible
     */
    private fun checkWriteAccess(file: File): FileError? {
        if (!file.exists()) {
            val parent = file.parentFile ?: return FileError.InvalidPath
            if (!parent.canWrite()) return FileError.AccessDenied
        } else {
            if (!file.canWrite()) return FileError.AccessDenied
        }
        return null
    }

    /**
     * Generates a unique filename by appending a number.
     * Example: file.txt -> file (1).txt -> file (2).txt
     *
     * @param file Original file
     * @return File with unique name
     */
    private fun generateUniqueName(file: File): File {
        val parent = file.parentFile ?: return file
        val name = file.nameWithoutExtension
        val extension = file.extension
        var counter = 1
        var newFile: File

        do {
            val newName = if (extension.isNotEmpty()) {
                "$name ($counter).$extension"
            } else {
                "$name ($counter)"
            }
            newFile = File(parent, newName)
            counter++
        } while (newFile.exists())

        return newFile
    }

    // ========== Legacy Methods (for backward compatibility) ==========

    /**
     * Legacy listFiles method that returns raw List.
     * @deprecated Use listFiles that returns FileOperationResult
     */
    @Deprecated("Use listFiles that returns FileOperationResult")
    suspend fun listFilesLegacy(path: String, showHidden: Boolean = false): List<FileItem> {
        return listFiles(path, showHidden).getOrDefault(emptyList())
    }
}

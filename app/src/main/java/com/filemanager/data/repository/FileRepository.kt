package com.filemanager.data.repository

import android.content.Context
import com.filemanager.data.model.FileItem
import com.filemanager.util.Logger
import com.filemanager.util.PermissionUtils
import com.filemanager.util.RootFileInfo
import com.filemanager.util.RootUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Repository for file system operations.
 * Provides a data access layer for file operations with proper error handling.
 * Supports both standard file operations and root-privileged operations.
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
     * Uses root access when enabled and normal access fails.
     *
     * @param path Directory path to list
     * @param showHidden Whether to include hidden files
     * @param useRoot Whether to use root access for listing
     * @return FileOperationResult containing list of FileItems or error
     */
    suspend fun listFiles(
        path: String,
        showHidden: Boolean = false,
        useRoot: Boolean = false
    ): FileOperationResult<List<FileItem>> = withContext(Dispatchers.IO) {
        Logger.d(TAG, "Listing files in: $path (root: $useRoot)")

        val directory = File(path)

        // First, try standard access
        if (!useRoot) {
            if (!hasStoragePermission()) {
                Logger.w(TAG, "Storage permission denied")
                return@withContext FileOperationResult.Error(FileError.PermissionDenied)
            }

            checkReadAccess(directory)?.let { error ->
                // If standard access fails and root is not enabled, return error
                return@withContext FileOperationResult.Error(error)
            }
        }

        // Try standard Java file listing first (even in root mode if accessible)
        if (directory.exists() && directory.canRead()) {
            try {
                val files = directory.listFiles()
                    ?.filter { showHidden || !it.isHidden }
                    ?.map { FileItem.fromFile(it) }
                    ?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
                    ?: emptyList()

                Logger.d(TAG, "Listed ${files.size} files via standard access")
                return@withContext FileOperationResult.Success(files)
            } catch (e: SecurityException) {
                Logger.w(TAG, "Security exception with standard access, trying root if enabled")
                if (!useRoot) {
                    return@withContext FileOperationResult.Error(FileError.PermissionDenied)
                }
            }
        }

        // If root mode is enabled and standard access failed, try root
        if (useRoot) {
            Logger.d(TAG, "Attempting root file listing")
            return@withContext listFilesWithRoot(path, showHidden)
        }

        // Directory doesn't exist or can't be read
        if (!directory.exists()) {
            FileOperationResult.Error(FileError.FileNotFound)
        } else {
            FileOperationResult.Error(FileError.AccessDenied)
        }
    }

    /**
     * Lists files using root access.
     */
    private suspend fun listFilesWithRoot(
        path: String,
        showHidden: Boolean
    ): FileOperationResult<List<FileItem>> {
        if (!RootUtils.isRootAvailable()) {
            Logger.w(TAG, "Root access not available")
            return FileOperationResult.Error(FileError.RootNotAvailable)
        }

        return when (val result = RootUtils.listFilesAsRoot(path, showHidden)) {
            is RootUtils.RootResult.Success -> {
                val fileItems = result.data.map { rootFileInfo ->
                    FileItem(
                        name = rootFileInfo.name,
                        path = rootFileInfo.path,
                        isDirectory = rootFileInfo.isDirectory,
                        size = rootFileInfo.size,
                        lastModified = 0L, // Not available from ls output
                        isHidden = rootFileInfo.name.startsWith("."),
                        extension = if (rootFileInfo.isDirectory) "" else rootFileInfo.name.substringAfterLast(".", ""),
                        mimeType = null,
                        isReadable = rootFileInfo.isReadable,
                        isWritable = rootFileInfo.isWritable
                    )
                }
                Logger.d(TAG, "Listed ${fileItems.size} files via root access")
                FileOperationResult.Success(fileItems)
            }
            is RootUtils.RootResult.Error -> {
                val fileError = rootErrorToFileError(result.error)
                Logger.e(TAG, "Root listing failed: ${result.error.toUserMessage()}")
                FileOperationResult.Error(fileError)
            }
        }
    }

    /**
     * Deletes a file or directory.
     *
     * @param path Path to delete
     * @param useRoot Whether to use root access
     * @return FileOperationResult with success boolean or error
     */
    suspend fun deleteFile(
        path: String,
        useRoot: Boolean = false
    ): FileOperationResult<Boolean> = withContext(Dispatchers.IO) {
        Logger.d(TAG, "Deleting: $path (root: $useRoot)")

        val file = File(path)

        // Try standard deletion first
        if (!useRoot || file.canWrite()) {
            val error = checkWriteAccess(file)
            if (error == null) {
                try {
                    val result = if (file.isDirectory) {
                        file.deleteRecursively()
                    } else {
                        file.delete()
                    }

                    if (result) {
                        Logger.i(TAG, "Successfully deleted: $path")
                        return@withContext FileOperationResult.Success(true)
                    } else {
                        Logger.w(TAG, "Failed to delete: $path")
                        if (!useRoot) {
                            return@withContext FileOperationResult.Error(FileError.Unknown("Failed to delete file"))
                        }
                    }
                } catch (e: SecurityException) {
                    Logger.e(TAG, "Security exception deleting file", e)
                    if (!useRoot) {
                        return@withContext FileOperationResult.Error(FileError.PermissionDenied)
                    }
                }
            } else if (!useRoot) {
                return@withContext FileOperationResult.Error(error)
            }
        }

        // Try root deletion
        if (useRoot) {
            Logger.d(TAG, "Attempting root delete")
            return@withContext deleteWithRoot(path, file.isDirectory)
        }

        FileOperationResult.Error(FileError.AccessDenied)
    }

    /**
     * Deletes using root access.
     */
    private suspend fun deleteWithRoot(path: String, isDirectory: Boolean): FileOperationResult<Boolean> {
        if (!RootUtils.isRootAvailable()) {
            return FileOperationResult.Error(FileError.RootNotAvailable)
        }

        return when (val result = RootUtils.deleteAsRoot(path, recursive = isDirectory)) {
            is RootUtils.RootResult.Success -> {
                Logger.i(TAG, "Successfully deleted via root: $path")
                FileOperationResult.Success(true)
            }
            is RootUtils.RootResult.Error -> {
                Logger.e(TAG, "Root delete failed: ${result.error.toUserMessage()}")
                FileOperationResult.Error(rootErrorToFileError(result.error))
            }
        }
    }

    /**
     * Renames a file or directory.
     *
     * @param oldPath Current path
     * @param newName New name for the file
     * @param useRoot Whether to use root access
     * @return FileOperationResult with success boolean or error
     */
    suspend fun renameFile(
        oldPath: String,
        newName: String,
        useRoot: Boolean = false
    ): FileOperationResult<Boolean> = withContext(Dispatchers.IO) {
        Logger.d(TAG, "Renaming: $oldPath to $newName (root: $useRoot)")

        val file = File(oldPath)
        val newFile = File(file.parent, newName)

        // Check if destination already exists (don't allow overwrite on rename)
        if (newFile.exists() || (useRoot && RootUtils.existsAsRoot(newFile.absolutePath))) {
            return@withContext FileOperationResult.Error(FileError.FileAlreadyExists)
        }

        // Try standard rename first
        if (!useRoot || file.canWrite()) {
            val error = checkWriteAccess(file)
            if (error == null) {
                try {
                    val result = file.renameTo(newFile)
                    if (result) {
                        Logger.i(TAG, "Successfully renamed to: ${newFile.path}")
                        return@withContext FileOperationResult.Success(true)
                    } else {
                        Logger.w(TAG, "Failed to rename: $oldPath")
                        if (!useRoot) {
                            return@withContext FileOperationResult.Error(FileError.Unknown("Failed to rename file"))
                        }
                    }
                } catch (e: SecurityException) {
                    Logger.e(TAG, "Security exception renaming file", e)
                    if (!useRoot) {
                        return@withContext FileOperationResult.Error(FileError.PermissionDenied)
                    }
                }
            } else if (!useRoot) {
                return@withContext FileOperationResult.Error(error)
            }
        }

        // Try root rename
        if (useRoot) {
            Logger.d(TAG, "Attempting root rename")
            return@withContext renameWithRoot(oldPath, newName)
        }

        FileOperationResult.Error(FileError.AccessDenied)
    }

    /**
     * Renames using root access.
     */
    private suspend fun renameWithRoot(path: String, newName: String): FileOperationResult<Boolean> {
        if (!RootUtils.isRootAvailable()) {
            return FileOperationResult.Error(FileError.RootNotAvailable)
        }

        return when (val result = RootUtils.renameAsRoot(path, newName)) {
            is RootUtils.RootResult.Success -> {
                Logger.i(TAG, "Successfully renamed via root")
                FileOperationResult.Success(true)
            }
            is RootUtils.RootResult.Error -> {
                Logger.e(TAG, "Root rename failed: ${result.error.toUserMessage()}")
                FileOperationResult.Error(rootErrorToFileError(result.error))
            }
        }
    }

    /**
     * Creates a new folder.
     *
     * @param parentPath Parent directory path
     * @param name Name of the new folder
     * @param useRoot Whether to use root access
     * @return FileOperationResult with success boolean or error
     */
    suspend fun createFolder(
        parentPath: String,
        name: String,
        useRoot: Boolean = false
    ): FileOperationResult<Boolean> = withContext(Dispatchers.IO) {
        Logger.d(TAG, "Creating folder: $parentPath/$name (root: $useRoot)")

        val parent = File(parentPath)
        val folder = File(parentPath, name)

        if (folder.exists() || (useRoot && RootUtils.existsAsRoot(folder.absolutePath))) {
            return@withContext FileOperationResult.Error(FileError.FileAlreadyExists)
        }

        // Try standard creation first
        if (!useRoot || parent.canWrite()) {
            val error = checkWriteAccess(parent)
            if (error == null) {
                try {
                    val result = folder.mkdir()
                    if (result) {
                        Logger.i(TAG, "Successfully created folder: ${folder.path}")
                        return@withContext FileOperationResult.Success(true)
                    } else {
                        Logger.w(TAG, "Failed to create folder: ${folder.path}")
                        if (!useRoot) {
                            return@withContext FileOperationResult.Error(FileError.Unknown("Failed to create folder"))
                        }
                    }
                } catch (e: SecurityException) {
                    Logger.e(TAG, "Security exception creating folder", e)
                    if (!useRoot) {
                        return@withContext FileOperationResult.Error(FileError.PermissionDenied)
                    }
                }
            } else if (!useRoot) {
                return@withContext FileOperationResult.Error(error)
            }
        }

        // Try root creation
        if (useRoot) {
            Logger.d(TAG, "Attempting root mkdir")
            return@withContext createFolderWithRoot(folder.absolutePath)
        }

        FileOperationResult.Error(FileError.AccessDenied)
    }

    /**
     * Creates folder using root access.
     */
    private suspend fun createFolderWithRoot(path: String): FileOperationResult<Boolean> {
        if (!RootUtils.isRootAvailable()) {
            return FileOperationResult.Error(FileError.RootNotAvailable)
        }

        return when (val result = RootUtils.mkdirAsRoot(path)) {
            is RootUtils.RootResult.Success -> {
                Logger.i(TAG, "Successfully created folder via root: $path")
                FileOperationResult.Success(true)
            }
            is RootUtils.RootResult.Error -> {
                Logger.e(TAG, "Root mkdir failed: ${result.error.toUserMessage()}")
                FileOperationResult.Error(rootErrorToFileError(result.error))
            }
        }
    }

    /**
     * Creates a new file.
     *
     * @param parentPath Parent directory path
     * @param name Name of the new file
     * @param useRoot Whether to use root access
     * @return FileOperationResult with success boolean or error
     */
    suspend fun createFile(
        parentPath: String,
        name: String,
        useRoot: Boolean = false
    ): FileOperationResult<Boolean> = withContext(Dispatchers.IO) {
        Logger.d(TAG, "Creating file: $parentPath/$name (root: $useRoot)")

        val parent = File(parentPath)
        val file = File(parentPath, name)

        if (file.exists() || (useRoot && RootUtils.existsAsRoot(file.absolutePath))) {
            return@withContext FileOperationResult.Error(FileError.FileAlreadyExists)
        }

        // Try standard creation first
        if (!useRoot || parent.canWrite()) {
            val error = checkWriteAccess(parent)
            if (error == null) {
                try {
                    val result = file.createNewFile()
                    if (result) {
                        Logger.i(TAG, "Successfully created file: ${file.path}")
                        return@withContext FileOperationResult.Success(true)
                    } else {
                        Logger.w(TAG, "Failed to create file: ${file.path}")
                        if (!useRoot) {
                            return@withContext FileOperationResult.Error(FileError.Unknown("Failed to create file"))
                        }
                    }
                } catch (e: SecurityException) {
                    Logger.e(TAG, "Security exception creating file", e)
                    if (!useRoot) {
                        return@withContext FileOperationResult.Error(FileError.PermissionDenied)
                    }
                }
            } else if (!useRoot) {
                return@withContext FileOperationResult.Error(error)
            }
        }

        // Try root creation
        if (useRoot) {
            Logger.d(TAG, "Attempting root touch")
            return@withContext createFileWithRoot(file.absolutePath)
        }

        FileOperationResult.Error(FileError.AccessDenied)
    }

    /**
     * Creates file using root access.
     */
    private suspend fun createFileWithRoot(path: String): FileOperationResult<Boolean> {
        if (!RootUtils.isRootAvailable()) {
            return FileOperationResult.Error(FileError.RootNotAvailable)
        }

        return when (val result = RootUtils.touchAsRoot(path)) {
            is RootUtils.RootResult.Success -> {
                Logger.i(TAG, "Successfully created file via root: $path")
                FileOperationResult.Success(true)
            }
            is RootUtils.RootResult.Error -> {
                Logger.e(TAG, "Root touch failed: ${result.error.toUserMessage()}")
                FileOperationResult.Error(rootErrorToFileError(result.error))
            }
        }
    }

    /**
     * Copies a file or directory to a destination.
     *
     * @param sourcePath Source file/directory path
     * @param destPath Destination directory path
     * @param onConflict Callback to handle file conflicts
     * @param onProgress Callback for copy progress (0-100)
     * @param useRoot Whether to use root access
     * @return FileOperationResult with success boolean or error
     */
    suspend fun copyFile(
        sourcePath: String,
        destPath: String,
        onConflict: suspend (FileConflict) -> ConflictResolution = { ConflictResolution.RENAME },
        onProgress: (Int) -> Unit = {},
        useRoot: Boolean = false
    ): FileOperationResult<Boolean> = withContext(Dispatchers.IO) {
        Logger.d(TAG, "Copying: $sourcePath to $destPath (root: $useRoot)")

        val source = File(sourcePath)
        val destDir = File(destPath)
        var dest = File(destPath, source.name)

        // Handle conflict if destination exists
        val destExists = dest.exists() || (useRoot && RootUtils.existsAsRoot(dest.absolutePath))
        if (destExists) {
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
                }
                ConflictResolution.RENAME -> {
                    dest = generateUniqueName(dest, useRoot)
                    Logger.d(TAG, "Renamed to: ${dest.name}")
                }
            }
        }

        // Try standard copy first
        if (!useRoot || (source.canRead() && destDir.canWrite())) {
            val sourceError = checkReadAccess(source)
            val destError = checkWriteAccess(destDir)

            if (sourceError == null && destError == null) {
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
                    return@withContext FileOperationResult.Success(true)
                } catch (e: SecurityException) {
                    Logger.e(TAG, "Security exception copying file", e)
                    if (!useRoot) {
                        return@withContext FileOperationResult.Error(FileError.PermissionDenied)
                    }
                } catch (e: Exception) {
                    Logger.e(TAG, "Error copying file", e)
                    if (!useRoot) {
                        return@withContext FileOperationResult.Error(FileError.IOError(e.message ?: "Unknown error"))
                    }
                }
            } else if (!useRoot) {
                return@withContext FileOperationResult.Error(sourceError ?: destError!!)
            }
        }

        // Try root copy
        if (useRoot) {
            Logger.d(TAG, "Attempting root copy")
            return@withContext copyWithRoot(sourcePath, dest.absolutePath, source.isDirectory)
        }

        FileOperationResult.Error(FileError.AccessDenied)
    }

    /**
     * Copies using root access.
     */
    private suspend fun copyWithRoot(
        source: String,
        destination: String,
        isDirectory: Boolean
    ): FileOperationResult<Boolean> {
        if (!RootUtils.isRootAvailable()) {
            return FileOperationResult.Error(FileError.RootNotAvailable)
        }

        return when (val result = RootUtils.copyAsRoot(source, destination, recursive = isDirectory)) {
            is RootUtils.RootResult.Success -> {
                Logger.i(TAG, "Successfully copied via root")
                FileOperationResult.Success(true)
            }
            is RootUtils.RootResult.Error -> {
                Logger.e(TAG, "Root copy failed: ${result.error.toUserMessage()}")
                FileOperationResult.Error(rootErrorToFileError(result.error))
            }
        }
    }

    /**
     * Moves a file or directory to a destination.
     *
     * @param sourcePath Source file/directory path
     * @param destPath Destination directory path
     * @param useRoot Whether to use root access
     * @return FileOperationResult with success boolean or error
     */
    suspend fun moveFile(
        sourcePath: String,
        destPath: String,
        useRoot: Boolean = false
    ): FileOperationResult<Boolean> = withContext(Dispatchers.IO) {
        Logger.d(TAG, "Moving: $sourcePath to $destPath (root: $useRoot)")

        val source = File(sourcePath)
        val destDir = File(destPath)
        val dest = File(destPath, source.name)

        if (dest.exists() || (useRoot && RootUtils.existsAsRoot(dest.absolutePath))) {
            return@withContext FileOperationResult.Error(FileError.FileAlreadyExists)
        }

        // Try standard move first
        if (!useRoot || (source.canWrite() && destDir.canWrite())) {
            val sourceError = checkWriteAccess(source)
            val destError = checkWriteAccess(destDir)

            if (sourceError == null && destError == null) {
                try {
                    val result = source.renameTo(dest)
                    if (result) {
                        Logger.i(TAG, "Successfully moved to: ${dest.path}")
                        return@withContext FileOperationResult.Success(true)
                    } else {
                        Logger.w(TAG, "Failed to move: $sourcePath")
                        if (!useRoot) {
                            return@withContext FileOperationResult.Error(FileError.Unknown("Failed to move file"))
                        }
                    }
                } catch (e: SecurityException) {
                    Logger.e(TAG, "Security exception moving file", e)
                    if (!useRoot) {
                        return@withContext FileOperationResult.Error(FileError.PermissionDenied)
                    }
                }
            } else if (!useRoot) {
                return@withContext FileOperationResult.Error(sourceError ?: destError!!)
            }
        }

        // Try root move
        if (useRoot) {
            Logger.d(TAG, "Attempting root move")
            return@withContext moveWithRoot(sourcePath, dest.absolutePath)
        }

        FileOperationResult.Error(FileError.AccessDenied)
    }

    /**
     * Moves using root access.
     */
    private suspend fun moveWithRoot(source: String, destination: String): FileOperationResult<Boolean> {
        if (!RootUtils.isRootAvailable()) {
            return FileOperationResult.Error(FileError.RootNotAvailable)
        }

        return when (val result = RootUtils.moveAsRoot(source, destination)) {
            is RootUtils.RootResult.Success -> {
                Logger.i(TAG, "Successfully moved via root")
                FileOperationResult.Success(true)
            }
            is RootUtils.RootResult.Error -> {
                Logger.e(TAG, "Root move failed: ${result.error.toUserMessage()}")
                FileOperationResult.Error(rootErrorToFileError(result.error))
            }
        }
    }

    /**
     * Gets file information.
     *
     * @param path File path
     * @param useRoot Whether to use root access
     * @return FileOperationResult with FileItem or error
     */
    suspend fun getFileInfo(
        path: String,
        useRoot: Boolean = false
    ): FileOperationResult<FileItem> = withContext(Dispatchers.IO) {
        Logger.d(TAG, "Getting file info: $path (root: $useRoot)")

        val file = File(path)

        // Try standard access first
        if (file.exists() && file.canRead()) {
            try {
                return@withContext FileOperationResult.Success(FileItem.fromFile(file))
            } catch (e: Exception) {
                Logger.e(TAG, "Error getting file info", e)
                if (!useRoot) {
                    return@withContext FileOperationResult.Error(FileError.IOError(e.message ?: "Unknown error"))
                }
            }
        }

        // Try root access
        if (useRoot) {
            val exists = RootUtils.existsAsRoot(path)
            if (!exists) {
                return@withContext FileOperationResult.Error(FileError.FileNotFound)
            }

            val isDirectory = RootUtils.isDirectoryAsRoot(path)
            val size = RootUtils.getFileSizeAsRoot(path)

            return@withContext FileOperationResult.Success(
                FileItem(
                    name = file.name,
                    path = path,
                    isDirectory = isDirectory,
                    size = size,
                    lastModified = 0L,
                    isHidden = file.name.startsWith("."),
                    extension = if (isDirectory) "" else file.name.substringAfterLast(".", ""),
                    mimeType = null,
                    isReadable = true,
                    isWritable = true
                )
            )
        }

        if (!file.exists()) {
            FileOperationResult.Error(FileError.FileNotFound)
        } else {
            FileOperationResult.Error(FileError.AccessDenied)
        }
    }

    /**
     * Searches for files matching a query.
     *
     * @param path Starting directory for search
     * @param query Search query (case-insensitive)
     * @param useRoot Whether to use root access
     * @return FileOperationResult with list of matching FileItems or error
     */
    suspend fun searchFiles(
        path: String,
        query: String,
        useRoot: Boolean = false
    ): FileOperationResult<List<FileItem>> = withContext(Dispatchers.IO) {
        Logger.d(TAG, "Searching for: $query in $path (root: $useRoot)")

        val directory = File(path)

        // Try standard search first
        if (!useRoot && directory.exists() && directory.canRead()) {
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
                return@withContext FileOperationResult.Success(results)
            } catch (e: SecurityException) {
                Logger.e(TAG, "Security exception during search", e)
                if (!useRoot) {
                    return@withContext FileOperationResult.Error(FileError.PermissionDenied)
                }
            } catch (e: Exception) {
                Logger.e(TAG, "Error during search", e)
                if (!useRoot) {
                    return@withContext FileOperationResult.Error(FileError.IOError(e.message ?: "Unknown error"))
                }
            }
        }

        // Try root search
        if (useRoot) {
            Logger.d(TAG, "Attempting root search")
            return@withContext searchWithRoot(path, query)
        }

        checkReadAccess(directory)?.let { error ->
            FileOperationResult.Error(error)
        } ?: FileOperationResult.Error(FileError.AccessDenied)
    }

    /**
     * Searches using root access.
     */
    private suspend fun searchWithRoot(path: String, query: String): FileOperationResult<List<FileItem>> {
        if (!RootUtils.isRootAvailable()) {
            return FileOperationResult.Error(FileError.RootNotAvailable)
        }

        // Use find command with root
        val findCommand = "find \"$path\" -iname \"*$query*\" 2>/dev/null | head -500"
        return when (val result = RootUtils.executeRootCommand(findCommand, timeoutMs = 60000)) {
            is RootUtils.RootResult.Success -> {
                val results = result.data.lines()
                    .filter { it.isNotBlank() }
                    .map { foundPath ->
                        val file = File(foundPath)
                        val isDir = RootUtils.isDirectoryAsRoot(foundPath)
                        FileItem(
                            name = file.name,
                            path = foundPath,
                            isDirectory = isDir,
                            size = 0L,
                            lastModified = 0L,
                            isHidden = file.name.startsWith("."),
                            extension = if (isDir) "" else file.name.substringAfterLast(".", ""),
                            mimeType = null,
                            isReadable = true,
                            isWritable = true
                        )
                    }
                Logger.d(TAG, "Found ${results.size} results via root search")
                FileOperationResult.Success(results)
            }
            is RootUtils.RootResult.Error -> {
                Logger.e(TAG, "Root search failed: ${result.error.toUserMessage()}")
                FileOperationResult.Error(rootErrorToFileError(result.error))
            }
        }
    }

    /**
     * Checks if a path requires root access to browse.
     *
     * @param path The path to check
     * @return true if the path requires root access
     */
    fun requiresRootAccess(path: String): Boolean {
        val file = File(path)
        if (!file.exists()) {
            // Check if parent exists and is readable
            val parent = file.parentFile
            return parent == null || !parent.canRead()
        }
        return !file.canRead()
    }

    /**
     * Checks if a path is a system directory that typically requires root.
     *
     * @param path The path to check
     * @return true if the path is a known system directory
     */
    fun isSystemDirectory(path: String): Boolean {
        val systemPaths = listOf(
            "/system",
            "/data",
            "/proc",
            "/sys",
            "/dev",
            "/vendor",
            "/apex",
            "/odm",
            "/oem",
            "/product"
        )
        return systemPaths.any { path.startsWith(it) }
    }

    // ========== Helper Methods ==========

    /**
     * Converts RootUtils.RootError to FileError.
     */
    private fun rootErrorToFileError(rootError: RootUtils.RootError): FileError {
        return when (rootError) {
            RootUtils.RootError.RootNotAvailable -> FileError.RootNotAvailable
            RootUtils.RootError.RootAccessDenied -> FileError.RootAccessDenied
            RootUtils.RootError.SELinuxDenied -> FileError.SELinuxDenied
            RootUtils.RootError.Timeout -> FileError.IOError("Operation timed out")
            is RootUtils.RootError.CommandFailed -> FileError.IOError(rootError.message)
            is RootUtils.RootError.Exception -> FileError.Unknown(rootError.message)
        }
    }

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
     * @param useRoot Whether to check existence with root
     * @return File with unique name
     */
    private suspend fun generateUniqueName(file: File, useRoot: Boolean = false): File {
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
        } while (newFile.exists() || (useRoot && RootUtils.existsAsRoot(newFile.absolutePath)))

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

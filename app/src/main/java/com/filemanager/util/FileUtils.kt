package com.filemanager.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.File

object FileUtils {

    fun openFile(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.provider",
            file
        )
        val mimeType = getMimeType(file.extension) ?: "*/*"

        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        try {
            context.startActivity(Intent.createChooser(intent, "Open with"))
        } catch (e: Exception) {
            // No app to handle this file type
        }
    }

    fun shareFile(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.provider",
            file
        )
        val mimeType = getMimeType(file.extension) ?: "*/*"

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        context.startActivity(Intent.createChooser(intent, "Share"))
    }

    fun shareFiles(context: Context, files: List<File>) {
        val uris = ArrayList<Uri>()
        files.forEach { file ->
            uris.add(
                FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.provider",
                    file
                )
            )
        }

        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "*/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        context.startActivity(Intent.createChooser(intent, "Share"))
    }

    fun getMimeType(extension: String): String? {
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension.lowercase())
    }

    fun formatSize(size: Long): String {
        return when {
            size < 1024 -> "$size B"
            size < 1024 * 1024 -> String.format("%.1f KB", size / 1024.0)
            size < 1024 * 1024 * 1024 -> String.format("%.2f MB", size / (1024.0 * 1024.0))
            else -> String.format("%.2f GB", size / (1024.0 * 1024.0 * 1024.0))
        }
    }

    fun isTextFile(extension: String): Boolean {
        return extension.lowercase() in listOf(
            "txt", "log", "md", "json", "xml", "html", "css", "js", "ts",
            "kt", "java", "py", "c", "cpp", "h", "sh", "bash", "yml", "yaml",
            "properties", "gradle", "pro", "gitignore", "dockerfile"
        )
    }

    fun isImageFile(extension: String): Boolean {
        return extension.lowercase() in listOf(
            "jpg", "jpeg", "png", "gif", "bmp", "webp", "svg", "ico"
        )
    }

    fun isVideoFile(extension: String): Boolean {
        return extension.lowercase() in listOf(
            "mp4", "mkv", "avi", "mov", "wmv", "flv", "webm", "3gp"
        )
    }

    fun isAudioFile(extension: String): Boolean {
        return extension.lowercase() in listOf(
            "mp3", "wav", "flac", "aac", "ogg", "wma", "m4a"
        )
    }

    fun getDirectorySize(directory: File): Long {
        var size = 0L
        directory.walkTopDown().forEach { file ->
            if (file.isFile) {
                size += file.length()
            }
        }
        return size
    }

    fun countItems(directory: File): Int {
        return directory.listFiles()?.size ?: 0
    }
}

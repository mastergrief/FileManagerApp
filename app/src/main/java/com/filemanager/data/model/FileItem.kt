package com.filemanager.data.model

import java.io.File

data class FileItem(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val size: Long,
    val lastModified: Long,
    val isHidden: Boolean,
    val extension: String,
    val mimeType: String?
) {
    companion object {
        fun fromFile(file: File): FileItem {
            return FileItem(
                name = file.name,
                path = file.absolutePath,
                isDirectory = file.isDirectory,
                size = if (file.isDirectory) 0L else file.length(),
                lastModified = file.lastModified(),
                isHidden = file.isHidden,
                extension = file.extension.lowercase(),
                mimeType = getMimeType(file.extension)
            )
        }

        private fun getMimeType(extension: String): String? {
            return when (extension.lowercase()) {
                "txt", "log", "md" -> "text/plain"
                "html", "htm" -> "text/html"
                "json" -> "application/json"
                "xml" -> "application/xml"
                "pdf" -> "application/pdf"
                "jpg", "jpeg" -> "image/jpeg"
                "png" -> "image/png"
                "gif" -> "image/gif"
                "mp3" -> "audio/mpeg"
                "mp4" -> "video/mp4"
                "apk" -> "application/vnd.android.package-archive"
                "zip" -> "application/zip"
                else -> null
            }
        }
    }
}

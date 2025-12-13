package com.filemanager.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.filemanager.data.model.FileItem
import com.filemanager.ui.theme.*

@Composable
fun FileIcon(
    fileItem: FileItem,
    modifier: Modifier = Modifier
) {
    val (icon, color) = getIconAndColor(fileItem)

    Box(
        modifier = modifier
            .size(48.dp)
            .background(color.copy(alpha = 0.15f), RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(28.dp)
        )
    }
}

private fun getIconAndColor(fileItem: FileItem): Pair<ImageVector, Color> {
    if (fileItem.isDirectory) {
        return Icons.Default.Folder to FolderColor
    }

    return when (fileItem.extension) {
        "jpg", "jpeg", "png", "gif", "bmp", "webp" -> Icons.Default.Image to ImageColor
        "mp4", "mkv", "avi", "mov", "webm" -> Icons.Default.VideoFile to VideoColor
        "mp3", "wav", "flac", "aac", "ogg" -> Icons.Default.AudioFile to AudioColor
        "pdf" -> Icons.Default.PictureAsPdf to DocumentColor
        "doc", "docx", "txt", "rtf" -> Icons.Default.Description to DocumentColor
        "xls", "xlsx", "csv" -> Icons.Default.TableChart to DocumentColor
        "ppt", "pptx" -> Icons.Default.Slideshow to DocumentColor
        "kt", "java", "py", "js", "ts", "html", "css", "xml", "json" -> Icons.Default.Code to CodeColor
        "zip", "rar", "7z", "tar", "gz" -> Icons.Default.FolderZip to ArchiveColor
        "apk" -> Icons.Default.Android to ApkColor
        else -> Icons.Default.InsertDriveFile to DefaultFileColor
    }
}

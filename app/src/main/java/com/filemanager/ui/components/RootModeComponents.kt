package com.filemanager.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.filemanager.viewmodel.RootModeStatus
import com.filemanager.viewmodel.SystemDirectory

/**
 * Root mode indicator chip displayed in the toolbar.
 * Shows current root mode status with appropriate icon and color.
 */
@Composable
fun RootModeIndicator(
    status: RootModeStatus,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (icon, text, containerColor, contentColor) = when (status) {
        RootModeStatus.ENABLED -> {
            listOf(
                Icons.Default.Security,
                "ROOT",
                MaterialTheme.colorScheme.error,
                MaterialTheme.colorScheme.onError
            )
        }
        RootModeStatus.AVAILABLE -> {
            listOf(
                Icons.Default.AdminPanelSettings,
                "Root Available",
                MaterialTheme.colorScheme.secondaryContainer,
                MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
        RootModeStatus.NOT_AVAILABLE -> {
            listOf(
                Icons.Default.Lock,
                "No Root",
                MaterialTheme.colorScheme.surfaceVariant,
                MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        RootModeStatus.CHECKING -> {
            listOf(
                Icons.Default.HourglassEmpty,
                "Checking...",
                MaterialTheme.colorScheme.surfaceVariant,
                MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        RootModeStatus.DISABLED -> {
            listOf(
                Icons.Default.ShieldMoon,
                "Root Off",
                MaterialTheme.colorScheme.surfaceVariant,
                MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    AssistChip(
        onClick = onClick,
        label = { Text(text as String, fontSize = 11.sp) },
        leadingIcon = {
            Icon(
                imageVector = icon as androidx.compose.ui.graphics.vector.ImageVector,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
        },
        colors = AssistChipDefaults.assistChipColors(
            containerColor = containerColor as Color,
            labelColor = contentColor as Color,
            leadingIconContentColor = contentColor
        ),
        modifier = modifier
    )
}

/**
 * Root mode warning dialog shown when user first enables root mode.
 */
@Composable
fun RootModeWarningDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                Icons.Default.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(48.dp)
            )
        },
        title = {
            Text(
                "Enable Root Mode?",
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "Root mode grants access to the entire Linux filesystem, including system directories that are normally protected.",
                    style = MaterialTheme.typography.bodyMedium
                )

                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "Warning:",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            "Modifying or deleting system files can brick your device or cause apps to malfunction. Only proceed if you understand the risks.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }

                Text(
                    "With root mode enabled, you can:",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )

                Column(modifier = Modifier.padding(start = 8.dp)) {
                    BulletPoint("Browse /system, /data, /proc, and other protected directories")
                    BulletPoint("Modify system files with superuser privileges")
                    BulletPoint("Access app private data directories")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error
                )
            ) {
                Text("Enable Root Mode")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun BulletPoint(text: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            "\u2022",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * System directories navigation drawer/sheet.
 * Shows quick access to common system directories when root mode is enabled.
 */
@Composable
fun SystemDirectoriesSheet(
    directories: List<SystemDirectory>,
    isRootEnabled: Boolean,
    currentPath: String,
    onDirectorySelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
    ) {
        Text(
            "System Directories",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        if (!isRootEnabled) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        "Enable root mode to access protected system directories.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(directories) { directory ->
                val isSelected = currentPath == directory.path
                val isAccessible = isRootEnabled || directory.path in listOf("/sdcard", "/storage/emulated/0")

                SystemDirectoryItem(
                    directory = directory,
                    isSelected = isSelected,
                    isAccessible = isAccessible,
                    onClick = {
                        if (isAccessible) {
                            onDirectorySelected(directory.path)
                            onDismiss()
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun SystemDirectoryItem(
    directory: SystemDirectory,
    isSelected: Boolean,
    isAccessible: Boolean,
    onClick: () -> Unit
) {
    val backgroundColor = when {
        isSelected -> MaterialTheme.colorScheme.primaryContainer
        !isAccessible -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        else -> Color.Transparent
    }

    val contentColor = when {
        isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
        !isAccessible -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        else -> MaterialTheme.colorScheme.onSurface
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = isAccessible, onClick = onClick),
        color = backgroundColor,
        shape = RoundedCornerShape(8.dp)
    ) {
        Row(
            modifier = Modifier
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = getDirectoryIcon(directory.path),
                contentDescription = null,
                tint = contentColor
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    directory.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    color = contentColor
                )
                Text(
                    directory.path,
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor.copy(alpha = 0.7f)
                )
            }

            if (!isAccessible) {
                Icon(
                    Icons.Default.Lock,
                    contentDescription = "Requires root",
                    tint = contentColor,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

private fun getDirectoryIcon(path: String): androidx.compose.ui.graphics.vector.ImageVector {
    return when {
        path == "/" -> Icons.Default.Storage
        path.startsWith("/system") -> Icons.Default.Android
        path.startsWith("/data") -> Icons.Default.FolderSpecial
        path.startsWith("/proc") -> Icons.Default.Memory
        path.startsWith("/sys") -> Icons.Default.Settings
        path.startsWith("/dev") -> Icons.Default.Devices
        path.startsWith("/vendor") -> Icons.Default.Business
        path.startsWith("/sdcard") || path.startsWith("/storage") -> Icons.Default.SdCard
        else -> Icons.Default.Folder
    }
}

/**
 * Root mode toggle in settings/menu.
 */
@Composable
fun RootModeToggle(
    status: RootModeStatus,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val isEnabled = status == RootModeStatus.ENABLED
    val isAvailable = status == RootModeStatus.AVAILABLE || status == RootModeStatus.ENABLED

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isEnabled) Icons.Default.Security else Icons.Default.AdminPanelSettings,
                contentDescription = null,
                tint = if (isEnabled) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            )
            Column {
                Text(
                    "Root Mode",
                    style = MaterialTheme.typography.bodyLarge
                )
                Text(
                    when (status) {
                        RootModeStatus.ENABLED -> "Active - Full filesystem access"
                        RootModeStatus.AVAILABLE -> "Available - Tap to enable"
                        RootModeStatus.NOT_AVAILABLE -> "Not available on this device"
                        RootModeStatus.CHECKING -> "Checking availability..."
                        RootModeStatus.DISABLED -> "Disabled"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Switch(
            checked = isEnabled,
            onCheckedChange = onToggle,
            enabled = isAvailable,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.error,
                checkedTrackColor = MaterialTheme.colorScheme.errorContainer
            )
        )
    }
}

/**
 * System path indicator banner.
 * Shows a warning when browsing system directories.
 */
@Composable
fun SystemPathBanner(
    isSystemPath: Boolean,
    isRootEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    if (isSystemPath && isRootEnabled) {
        Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            modifier = modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    "System directory - Modifications may affect device stability",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
    }
}

package com.filemanager.ui.screens.files

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.filemanager.data.repository.ConflictResolution
import com.filemanager.data.repository.FileConflict

/**
 * Dialog displayed when a file conflict occurs during copy/move operations.
 * Allows user to choose how to handle the conflict.
 *
 * @param conflict The file conflict details
 * @param onResolution Callback when user selects a resolution (resolution, applyToAll)
 * @param onDismiss Callback when dialog is dismissed
 */
@Composable
fun FileConflictDialog(
    conflict: FileConflict,
    onResolution: (ConflictResolution, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var applyToAll by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("File Already Exists") },
        text = {
            Column {
                Text(
                    if (conflict.isDirectory) {
                        "The folder \"${conflict.sourceName}\" already exists in the destination."
                    } else {
                        "The file \"${conflict.sourceName}\" already exists in the destination."
                    }
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "Destination: ${conflict.destinationPath}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = applyToAll,
                        onCheckedChange = { applyToAll = it }
                    )
                    Text(
                        "Apply to all conflicts",
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            }
        },
        confirmButton = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextButton(onClick = { onResolution(ConflictResolution.SKIP, applyToAll) }) {
                    Text("Skip")
                }
                TextButton(onClick = { onResolution(ConflictResolution.RENAME, applyToAll) }) {
                    Text("Keep Both")
                }
                Button(onClick = { onResolution(ConflictResolution.OVERWRITE, applyToAll) }) {
                    Text("Replace")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { onResolution(ConflictResolution.CANCEL, false) }) {
                Text("Cancel")
            }
        }
    )
}

/**
 * State holder for file conflict dialog.
 */
@Composable
fun rememberFileConflictDialogState(): FileConflictDialogState {
    return remember { FileConflictDialogState() }
}

/**
 * Manages the state of the file conflict dialog.
 */
class FileConflictDialogState {
    var isVisible by mutableStateOf(false)
        private set

    var currentConflict by mutableStateOf<FileConflict?>(null)
        private set

    var applyToAllResolution by mutableStateOf<ConflictResolution?>(null)
        private set

    private var onResolutionCallback: ((ConflictResolution) -> Unit)? = null

    /**
     * Shows the conflict dialog for a file conflict.
     *
     * @param conflict The conflict to display
     * @param onResolution Callback when resolution is selected
     */
    fun show(conflict: FileConflict, onResolution: (ConflictResolution) -> Unit) {
        // If we have an "apply to all" resolution, use it immediately
        applyToAllResolution?.let {
            onResolution(it)
            return
        }

        currentConflict = conflict
        onResolutionCallback = onResolution
        isVisible = true
    }

    /**
     * Handles resolution selection from the dialog.
     */
    fun onResolution(resolution: ConflictResolution, applyToAll: Boolean) {
        if (applyToAll) {
            applyToAllResolution = resolution
        }
        onResolutionCallback?.invoke(resolution)
        hide()
    }

    /**
     * Hides the dialog.
     */
    fun hide() {
        isVisible = false
        currentConflict = null
        onResolutionCallback = null
    }

    /**
     * Resets the "apply to all" state.
     */
    fun resetApplyToAll() {
        applyToAllResolution = null
    }
}

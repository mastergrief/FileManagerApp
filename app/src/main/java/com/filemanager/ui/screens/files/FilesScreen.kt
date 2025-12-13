package com.filemanager.ui.screens.files

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.filemanager.ui.components.PathBreadcrumb
import com.filemanager.ui.components.TabBar
import com.filemanager.viewmodel.FilesViewModel
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilesScreen(
    viewModel: FilesViewModel = viewModel(),
    onOpenTerminal: (String) -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    var showCreateDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showSortDialog by remember { mutableStateOf(false) }
    var showPropertiesDialog by remember { mutableStateOf<com.filemanager.data.model.FileItem?>(null) }
    var showRenameDialog by remember { mutableStateOf<com.filemanager.data.model.FileItem?>(null) }
    var showMoreMenu by remember { mutableStateOf(false) }

    BackHandler(enabled = uiState.isSelectionMode || uiState.currentPath != "/") {
        if (uiState.isSelectionMode) {
            viewModel.clearSelection()
        } else {
            viewModel.navigateUp()
        }
    }

    Scaffold(
        topBar = {
            if (uiState.isSelectionMode) {
                TopAppBar(
                    title = { Text("${uiState.selectedFiles.size} selected") },
                    navigationIcon = {
                        IconButton(onClick = { viewModel.clearSelection() }) {
                            Icon(Icons.Default.Close, "Clear selection")
                        }
                    },
                    actions = {
                        IconButton(onClick = { viewModel.selectAll() }) {
                            Icon(Icons.Default.SelectAll, "Select all")
                        }
                        IconButton(onClick = { viewModel.copySelected() }) {
                            Icon(Icons.Default.ContentCopy, "Copy")
                        }
                        IconButton(onClick = { viewModel.cutSelected() }) {
                            Icon(Icons.Default.ContentCut, "Cut")
                        }
                        IconButton(onClick = { showDeleteDialog = true }) {
                            Icon(Icons.Default.Delete, "Delete")
                        }
                        if (uiState.selectedFiles.size == 1) {
                            val selectedFile = uiState.files.find { it.path == uiState.selectedFiles.first() }
                            IconButton(onClick = { showRenameDialog = selectedFile }) {
                                Icon(Icons.Default.Edit, "Rename")
                            }
                            IconButton(onClick = { showPropertiesDialog = selectedFile }) {
                                Icon(Icons.Default.Info, "Properties")
                            }
                        }
                    }
                )
            } else {
                TopAppBar(
                    title = { Text("Files") },
                    actions = {
                        if (uiState.clipboard != null) {
                            IconButton(onClick = { viewModel.paste() }) {
                                Icon(Icons.Default.ContentPaste, "Paste")
                            }
                        }
                        IconButton(onClick = { showCreateDialog = true }) {
                            Icon(Icons.Default.CreateNewFolder, "Create new")
                        }
                        IconButton(onClick = { onOpenTerminal(uiState.currentPath) }) {
                            Icon(Icons.Default.Terminal, "Open terminal here")
                        }
                        Box {
                            IconButton(onClick = { showMoreMenu = true }) {
                                Icon(Icons.Default.MoreVert, "More options")
                            }
                            DropdownMenu(
                                expanded = showMoreMenu,
                                onDismissRequest = { showMoreMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(if (uiState.showHidden) "Hide hidden files" else "Show hidden files") },
                                    onClick = {
                                        viewModel.toggleShowHidden()
                                        showMoreMenu = false
                                    },
                                    leadingIcon = {
                                        Icon(
                                            if (uiState.showHidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            null
                                        )
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Sort") },
                                    onClick = {
                                        showSortDialog = true
                                        showMoreMenu = false
                                    },
                                    leadingIcon = { Icon(Icons.Default.Sort, null) }
                                )
                                DropdownMenuItem(
                                    text = { Text("Refresh") },
                                    onClick = {
                                        viewModel.loadFiles()
                                        showMoreMenu = false
                                    },
                                    leadingIcon = { Icon(Icons.Default.Refresh, null) }
                                )
                            }
                        }
                    }
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            TabBar(
                tabs = uiState.tabs,
                selectedTabId = uiState.selectedTabId,
                onTabSelected = { viewModel.selectTab(it) },
                onTabClosed = { viewModel.closeTab(it) },
                onAddTab = { viewModel.addTab() }
            )

            PathBreadcrumb(
                currentPath = uiState.currentPath,
                onPathClick = { viewModel.loadFiles(it) }
            )

            if (uiState.isLoading) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else if (uiState.error != null) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.Error, "Error", tint = MaterialTheme.colorScheme.error)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(uiState.error ?: "Unknown error")
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(onClick = { viewModel.loadFiles() }) {
                            Text("Retry")
                        }
                    }
                }
            } else if (uiState.files.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Default.FolderOpen,
                            "Empty folder",
                            modifier = Modifier.size(64.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            "Empty folder",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(uiState.files, key = { it.path }) { file ->
                        FileListItem(
                            file = file,
                            isSelected = uiState.selectedFiles.contains(file.path),
                            onClick = {
                                if (uiState.isSelectionMode) {
                                    viewModel.toggleSelection(file)
                                } else if (file.isDirectory) {
                                    viewModel.openFile(file)
                                } else {
                                    // Open file with default app
                                    try {
                                        val uri = FileProvider.getUriForFile(
                                            context,
                                            "${context.packageName}.provider",
                                            File(file.path)
                                        )
                                        val intent = Intent(Intent.ACTION_VIEW).apply {
                                            setDataAndType(uri, file.mimeType ?: "*/*")
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(intent)
                                    } catch (e: Exception) {
                                        // Handle error
                                    }
                                }
                            },
                            onLongClick = { viewModel.toggleSelection(file) }
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }

    // Dialogs
    if (showCreateDialog) {
        CreateNewDialog(
            onDismiss = { showCreateDialog = false },
            onCreateFolder = { viewModel.createFolder(it) },
            onCreateFile = { viewModel.createFile(it) }
        )
    }

    if (showDeleteDialog) {
        DeleteConfirmDialog(
            count = uiState.selectedFiles.size,
            onDismiss = { showDeleteDialog = false },
            onConfirm = { viewModel.deleteSelected() }
        )
    }

    if (showSortDialog) {
        SortDialog(
            currentSort = uiState.sortBy,
            ascending = uiState.sortAscending,
            onDismiss = { showSortDialog = false },
            onSortSelected = { viewModel.setSortBy(it) },
            onToggleOrder = { viewModel.toggleSortOrder() }
        )
    }

    showPropertiesDialog?.let { file ->
        FilePropertiesDialog(
            file = file,
            onDismiss = { showPropertiesDialog = null }
        )
    }

    showRenameDialog?.let { file ->
        RenameDialog(
            currentName = file.name,
            onDismiss = { showRenameDialog = null },
            onRename = { viewModel.renameFile(file.path, it) }
        )
    }
}
